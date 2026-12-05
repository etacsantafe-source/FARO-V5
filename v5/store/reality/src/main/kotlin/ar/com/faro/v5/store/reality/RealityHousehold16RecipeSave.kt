package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleAction
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Trusted DEV host binding. This is not a plan approval or a production grant. */
class Household16RecipeDevWriteAdmission(
    val principal: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    private val requireLive: () -> Unit,
) {
    init { require(principal.isNotBlank() && epoch > 0L) }

    internal fun checkLive() = requireLive()
    internal fun matches(review: HouseholdRecipeSaveReview): Boolean =
        review.principal == principal && review.generation == generation && review.epoch == epoch
    internal fun matches(review: HouseholdKitchenLifecycleReview): Boolean =
        review.principal == principal && review.generation == generation && review.epoch == epoch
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
}
