package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleAction
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import ar.com.faro.v5.owner.household.api.HouseholdKitchenPreparationReview
import ar.com.faro.v5.owner.household.api.HouseholdPreparedFoodReview

/** Exact beta-only admission from the physical Kitchen scope. Never broadens legacy recipe hosts. */
class BetaKitchenMenuGate(
    internal val operation: OperationId, internal val payload: CanonicalPayload, internal val writable: Boolean,
    internal val reserveFence: ProductChatCommitFence?, internal val commitFence: ProductChatCommitFence?,
    internal val beforeCommit: () -> Unit,
) {
    init {
        require(operation == HouseholdRecipeSaveReview.OPERATION ||
            HouseholdKitchenLifecycleAction.entries.any { it.operationId == operation } ||
            (operation==HouseholdKitchenPreparationReview.OPERATION && HouseholdKitchenPreparationReview.decode(payload)!=null) ||
            HouseholdPreparedFoodReview.decode(payload)?.action?.operation==operation)
        require(writable == (reserveFence != null) && writable == (commitFence != null))
    }
    internal var reserved: ApplyAttemptIdentity? = null
        private set
    internal fun remember(identity: ApplyAttemptIdentity) { check(writable && reserved == null); reserved=identity }
    internal fun checkPlan(plan: PreparedPlanView) {
        val node=plan.applyPlan.nodesInTopologicalOrder().single()
        check(node.dependsOn.isEmpty() && node.preparedOperation.contract.operationId==operation &&
            node.preparedOperation.payload==payload)
    }
}

/** Trusted DEV host binding. This is not a plan approval or a production grant. */
class Household16RecipeDevWriteAdmission(
    val principal: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    private val requireLive: () -> Unit,
    internal val betaMenu: BetaKitchenMenuGate?,
) {
    constructor(principal: String, generation: HouseholdReviewGeneration, epoch: Long, requireLive: () -> Unit) :
        this(principal,generation,epoch,requireLive,null)
    init { require(principal.isNotBlank() && epoch > 0L) }

    internal fun checkLive() = requireLive()
    internal fun matches(review: HouseholdRecipeSaveReview): Boolean =
        review.principal == principal && review.generation == generation && review.epoch == epoch &&
            (betaMenu == null || betaMenu.payload == review.payload)
    internal fun matches(review: HouseholdKitchenLifecycleReview): Boolean =
        review.principal == principal && review.generation == generation && review.epoch == epoch &&
            (betaMenu == null || betaMenu.payload == review.payload)
}

internal class RealityHousehold16RecipeSave(private val db: SQLiteConnection) {
    fun canSave(review: HouseholdRecipeSaveReview): Boolean {
        val recipe = review.recipe
        return db.prepare(
            "SELECT revision,event_type FROM household_kitchen_recipe_revision " +
                "WHERE principal=? AND recipe_ref=? ORDER BY revision DESC LIMIT 1",
        ).use {
            it.bindText(1, review.principal)
            it.bindText(2, recipe.id.value)
            if (!it.step()) recipe.revision == 0L
            else it.getLong(0) == recipe.revision && it.getText(1) == "SAVE"
        }
    }

    /** Must run in the real Apply transaction. The deferred FK rejects a no-receipt commit. */
    fun insert(review: HouseholdRecipeSaveReview, transaction: TransactionId): Boolean {
        if (!canSave(review)) return false
        val recipe = review.recipe
        val event = "recipe-save-" + CanonicalHashBuilder.domain("w05.household.recipe.save.event.v1")
            .string("principal", review.principal).string("transaction", transaction.value).sha256Hex()
        db.prepare(
            "INSERT INTO household_kitchen_recipe_revision " +
                "(event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref) " +
                "VALUES (?,?,?,?,'SAVE',?,?,?)",
        ).use {
            it.bindText(1, event)
            it.bindText(2, recipe.id.value)
            it.bindText(3, review.principal)
            it.bindLong(4, Math.addExact(recipe.revision, 1L))
            it.bindText(5, recipe.name)
            it.bindLong(6, recipe.baseServings.toLong())
            it.bindText(7, transaction.value)
            it.step()
        }
        db.prepare(
            "INSERT INTO household_kitchen_recipe_ingredient " +
                "(recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref) " +
                "VALUES (?,?,'SAVE',?,?,?,?,?)",
        ).use { insert ->
            recipe.ingredients.forEachIndexed { index, line ->
                insert.bindText(1, event)
                insert.bindText(2, review.principal)
                insert.bindLong(3, index.toLong())
                insert.bindText(4, line.stockItemRef.value)
                insert.bindText(5, line.quantity.unit.name)
                insert.bindLong(6, line.quantity.thousandths)
                val source = line.sourceRef
                if (source == null) insert.bindNull(7) else insert.bindText(7, source.value)
                insert.step()
                insert.reset()
            }
        }
        return true
    }

    private data class LifecycleRow(
        val event: String, val revision: Long, val type: String, val recipeEvent: String = "",
        val day: Long = 0L, val servings: Int = 0,
    )

    private fun recipeHead(principal: String, ref: String): LifecycleRow? = db.prepare(
        "SELECT event_ref,revision,event_type FROM household_kitchen_recipe_revision " +
            "WHERE principal=? AND recipe_ref=? ORDER BY revision DESC LIMIT 1",
    ).use {
        it.bindText(1, principal)
        it.bindText(2, ref)
        if (!it.step()) null else LifecycleRow(it.getText(0), it.getLong(1), it.getText(2))
    }

    private fun mealHead(principal: String, ref: String): LifecycleRow? = db.prepare(
        "SELECT event_ref,revision,event_type,recipe_event_ref,meal_day,servings FROM household_kitchen_meal_event " +
            "WHERE principal=? AND meal_ref=? ORDER BY revision DESC LIMIT 1",
    ).use {
        it.bindText(1, principal)
        it.bindText(2, ref)
        if (!it.step()) null else LifecycleRow(
            it.getText(0), it.getLong(1), it.getText(2), it.getText(3), it.getLong(4), it.getLong(5).toInt(),
        )
    }

    private fun activeMenuReferences(principal: String, ref: String): Boolean =
        db.prepare(
            "SELECT 1 FROM household_kitchen_meal_event m " +
                "JOIN household_kitchen_recipe_revision r ON r.event_ref=m.recipe_event_ref AND r.principal=m.principal " +
                "WHERE m.principal=? AND r.recipe_ref=? AND m.event_type='PLAN' AND NOT EXISTS (" +
                "SELECT 1 FROM household_kitchen_meal_event n WHERE n.principal=m.principal " +
                "AND n.meal_ref=m.meal_ref AND n.revision>m.revision) LIMIT 1",
        ).use {
            it.bindText(1, principal)
            it.bindText(2, ref)
            it.step()
        }

    private fun resolveLifecycle(review: HouseholdKitchenLifecycleReview, today: Long): LifecycleRow? {
        val change = review.change
        val principal = review.principal
        return when (change.action) {
            HouseholdKitchenLifecycleAction.DELETE_RECIPE ->
                recipeHead(principal, change.ref)?.takeIf {
                    it.type == "SAVE" && it.revision == change.expectedRevision && !activeMenuReferences(principal, change.ref)
                }
            HouseholdKitchenLifecycleAction.PLAN_MEAL -> {
                val existing = mealHead(principal, change.ref)
                val day = checkNotNull(change.day)
                if ((existing?.revision ?: 0L) != change.expectedRevision || day < today) return null
                recipeHead(principal, checkNotNull(change.recipe).value)?.takeIf {
                    it.type == "SAVE" && it.revision == change.recipeRevision
                }?.let { recipe ->
                    LifecycleRow("", change.expectedRevision, "PLAN", recipe.event, day, checkNotNull(change.servings))
                }
            }
            HouseholdKitchenLifecycleAction.CANCEL_MEAL ->
                mealHead(principal, change.ref)?.takeIf { it.type == "PLAN" && it.revision == change.expectedRevision }
        }
    }

    fun canChange(review: HouseholdKitchenLifecycleReview, today: Long): Boolean =
        resolveLifecycle(review, today) != null

    /** Uses the same deferred receipt FK and authoritative Apply transaction as SAVE. */
    fun change(review: HouseholdKitchenLifecycleReview, today: Long, transaction: TransactionId): Boolean {
        val row = resolveLifecycle(review, today) ?: return false
        val change = review.change
        val event = "kitchen-change-" + CanonicalHashBuilder.domain("w05.household.kitchen.lifecycle.event.v1")
            .string("principal", review.principal).string("transaction", transaction.value).sha256Hex()
        val next = Math.addExact(change.expectedRevision, 1L)
        if (change.action == HouseholdKitchenLifecycleAction.DELETE_RECIPE) {
            db.prepare(
                "INSERT INTO household_kitchen_recipe_revision " +
                    "(event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref) " +
                    "VALUES (?,?,?,?,'DELETE',NULL,NULL,?)",
            ).use {
                it.bindText(1, event)
                it.bindText(2, change.ref)
                it.bindText(3, review.principal)
                it.bindLong(4, next)
                it.bindText(5, transaction.value)
                it.step()
            }
        } else {
            db.prepare(
                "INSERT INTO household_kitchen_meal_event " +
                    "(event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,recipe_event_type,meal_day,servings,transaction_ref) " +
                    "VALUES (?,?,?,?,?,?,'SAVE',?,?,?)",
            ).use {
                it.bindText(1, event)
                it.bindText(2, change.ref)
                it.bindText(3, review.principal)
                it.bindLong(4, next)
                it.bindText(5, if (change.action == HouseholdKitchenLifecycleAction.PLAN_MEAL) "PLAN" else "CANCEL")
                it.bindText(6, row.recipeEvent)
                it.bindLong(7, row.day)
                it.bindLong(8, row.servings.toLong())
                it.bindText(9, transaction.value)
                it.step()
            }
        }
        return true
    }

    fun provesExactMenuEffect(beta: BetaKitchenMenuGate, transaction: TransactionId): Boolean {
        val food=HouseholdPreparedFoodReview.decode(beta.payload)
        if(food!=null) return beta.operation==food.action.operation &&
            RealityHousehold16PreparedFoodApplyPort(db).provesExactFood(food,transaction)
        if(beta.operation==HouseholdKitchenPreparationReview.OPERATION) {
            val prepare=HouseholdKitchenPreparationReview.decode(beta.payload) ?: return false
            return RealityHousehold16KitchenPreparationApplyPort(db).provesExactPreparation(prepare,transaction)
        }
        val rows = RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val recipes = rows.recipes.filter { it.transactionRef == transaction.value }
        val meals = rows.meals.filter { it.transactionRef == transaction.value }
        if (rows.preparations.any { it.transactionRef == transaction.value } ||
            rows.preparedFood.any { it.transactionRef == transaction.value }) return false
        val save = HouseholdRecipeSaveReview.decode(beta.payload)
        if (save != null) {
            if (beta.operation != HouseholdRecipeSaveReview.OPERATION || meals.isNotEmpty()) return false
            val r = recipes.singleOrNull() ?: return false
            val recipe = save.recipe
            val event = "recipe-save-" + CanonicalHashBuilder.domain("w05.household.recipe.save.event.v1")
                .string("principal",save.principal).string("transaction",transaction.value).sha256Hex()
            return r == KitchenRecipeRow(event,recipe.id.value,save.principal,Math.addExact(recipe.revision,1L),
                KitchenRecipeChange.SAVE,recipe.name,recipe.baseServings,transaction.value) &&
                rows.ingredients.filter { it.recipeEventRef==event }.sortedBy { it.line } ==
                recipe.ingredients.mapIndexed { index, i -> KitchenIngredientRow(event,save.principal,index,i.stockItemRef.value,
                    i.quantity.unit,i.quantity.thousandths.toInt(),i.sourceRef?.value) }
        }
        val review=HouseholdKitchenLifecycleReview.decode(beta.payload) ?: return false
        val c=review.change
        if(c.action.operationId!=beta.operation)return false
        val event="kitchen-change-"+CanonicalHashBuilder.domain("w05.household.kitchen.lifecycle.event.v1")
            .string("principal",review.principal).string("transaction",transaction.value).sha256Hex()
        val next=Math.addExact(c.expectedRevision,1L)
        if(c.action==HouseholdKitchenLifecycleAction.DELETE_RECIPE) {
            return meals.isEmpty() && recipes.singleOrNull()==KitchenRecipeRow(event,c.ref,review.principal,next,
                KitchenRecipeChange.DELETE,null,null,transaction.value) &&
                rows.ingredients.none { it.recipeEventRef==event }
        }
        if(recipes.isNotEmpty())return false
        val meal=meals.singleOrNull() ?: return false
        if(c.action==HouseholdKitchenLifecycleAction.PLAN_MEAL) {
            val recipe=rows.recipes.singleOrNull{it.principal==review.principal &&
                it.recipeRef==c.recipe?.value && it.revision==c.recipeRevision && it.type==KitchenRecipeChange.SAVE} ?: return false
            return meal==KitchenMealRow(event,c.ref,review.principal,next,KitchenMealChange.PLAN,
                recipe.eventRef,checkNotNull(c.day),checkNotNull(c.servings),transaction.value)
        }
        val old=rows.meals.singleOrNull { it.principal==review.principal && it.mealRef==c.ref &&
             it.revision==c.expectedRevision && it.type==KitchenMealChange.PLAN } ?: return false
        return meal==KitchenMealRow(event,c.ref,review.principal,next,KitchenMealChange.CANCEL,
            old.recipeEventRef,old.day,old.servings,transaction.value)
    }
}
