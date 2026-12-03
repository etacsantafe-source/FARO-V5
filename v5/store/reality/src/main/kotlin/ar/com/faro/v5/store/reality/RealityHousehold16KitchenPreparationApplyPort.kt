package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.*

/** All SQL here executes on the existing Reality transaction, not a series of Apply calls. */
internal class RealityHousehold16KitchenPreparationApplyPort(private val db: SQLiteConnection) {
    private data class Item(val ref: String, val unit: HouseholdNeedUnit)
    private data class Lot(val item: Item, val source: String)
    private data class Selection(val recipeEvent: String, val mealEvent: String?)
    private fun stock(review: HouseholdKitchenPreparationReview) =
        RealityHousehold15ConsumptionSqlWriter(db, review.principal, review.generation, forKitchenSql16 = true)

    private fun request(
        review: HouseholdKitchenPreparationReview, line: HouseholdPreparationAllocation, key: String, revision: Long,
    ) = HouseholdStockConsumptionDevRequest(
        HouseholdStockReceiveDevContext(review.principal, review.epoch, review.generation,
            isolatedDev = true, foreground = true),
        line.item.value, line.quantity, line.lot.value, key, revision,
    )

    private fun resolve(review: HouseholdKitchenPreparationReview): Selection? {
        val snapshot = RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val row = snapshot.recipes.filter { it.principal == review.principal && it.recipeRef == review.recipe.value }
            .maxByOrNull { it.revision } ?: return null
        if (row.type != KitchenRecipeChange.SAVE || row.revision != review.recipeRevision) return null
        val meal = if (review.mealRef == null) null else {
            val current = snapshot.meals.filter { it.principal == review.principal && it.mealRef == review.mealRef }
                .maxByOrNull { it.revision } ?: return null
            if (current.type != KitchenMealChange.PLAN || current.revision != review.mealRevision ||
                current.recipeEventRef != row.eventRef || current.servings != review.servings) return null
            if (snapshot.preparations.any { prep ->
                prep.principal == review.principal && prep.mealEventRef == current.eventRef &&
                    prep.type == KitchenPreparationChange.PREPARED && snapshot.preparations.none {
                        it.originRef == prep.eventRef && it.type == KitchenPreparationChange.UNDO
                    }
            }) return null
            current.eventRef
        }
        val lines = snapshot.ingredients.filter { it.principal == review.principal && it.recipeEventRef == row.eventRef }
        if (lines.isEmpty()) return null
        val model = HouseholdRecipe(review.recipe, checkNotNull(row.title), checkNotNull(row.baseServings), lines.map {
            HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(it.stockItemRef),
                HouseholdNeedQuantity(it.thousandths.toLong(), it.unit), it.sourceRef?.let(::HouseholdRecipeSourceRef))
        }, row.revision)
        val required = mutableMapOf<Item, Long>()
        val pinned = mutableMapOf<Lot, Long>()
        for (line in model.preview(review.servings).ingredients) {
            val item = Item(line.stockItemRef.value, line.quantity.unit)
            required[item] = Math.addExact(required[item] ?: 0L, line.quantity.thousandths)
            line.sourceRef?.let {
                val lot = Lot(item, it.value)
                pinned[lot] = Math.addExact(pinned[lot] ?: 0L, line.quantity.thousandths)
            }
        }
        val total = mutableMapOf<Item, Long>()
        val allocated = mutableMapOf<Lot, Long>()
        for (line in review.allocations) {
            val item = Item(line.item.value, line.quantity.unit)
            total[item] = Math.addExact(total[item] ?: 0L, line.quantity.thousandths)
            allocated[Lot(item, line.lot.value)] = line.quantity.thousandths
        }
        if (required != total || pinned.any { (lot, qty) -> (allocated[lot] ?: 0L) < qty }) return null
        val writer = stock(review)
        for (line in review.allocations) {
            val position = writer.position(request(review, line, "kitchen-preflight", review.ledgerRevision)) ?: return null
            val lot = position.source ?: return null
            val item = Item(line.item.value, line.quantity.unit)
            if (position.revision != review.ledgerRevision || lot.remainingThousandths < line.quantity.thousandths ||
                position.physicalThousandths - position.reservedThousandths < total.getValue(item)) return null
        }
        return Selection(row.eventRef, meal)
    }

    fun canPrepare(review: HouseholdKitchenPreparationReview): Boolean = resolve(review) != null

    fun prepare(
        review: HouseholdKitchenPreparationReview, transaction: TransactionId, at: Long,
        fence: () -> Unit, afterLineFixture: (Int) -> Unit,
    ): Boolean {
        val selected = resolve(review) ?: return false
        val writer = stock(review)
        val events = mutableListOf<String>()
        review.allocations.forEachIndexed { index, allocation ->
            fence()
            val event = "kit-consume-" + CanonicalHashBuilder.domain("w05.kitchen.batch.consumption.v1")
                .string("transaction", transaction.value).string("index", index.toString()).sha256Hex()
            val revision = Math.addExact(review.ledgerRevision, index.toLong())
            if (!writer.apply(HouseholdStockConsumptionReview(request(review, allocation, event, revision)), at))
                return false
            events.add(event)
            afterLineFixture(index + 1)
        }
        fence()
        val event = "kit-prep-" + CanonicalHashBuilder.domain("w05.kitchen.batch.preparation.v1")
            .string("transaction", transaction.value).sha256Hex()
        db.prepare("INSERT INTO household_kitchen_preparation_event " +
            "(event_ref,principal,event_type,recipe_event_ref,recipe_event_type,meal_event_ref,meal_event_type," +
            "origin_ref,origin_type,servings,transaction_ref) VALUES (?,?,'PREPARED',?,'SAVE',?,'PLAN',NULL,'PREPARED',?,?)").use {
            it.bindText(1, event)
            it.bindText(2, review.principal)
            it.bindText(3, selected.recipeEvent)
            if (selected.mealEvent == null) it.bindNull(4) else it.bindText(4, selected.mealEvent)
            it.bindLong(5, review.servings.toLong())
            it.bindText(6, transaction.value)
            it.step()
        }
        db.prepare("INSERT INTO household_kitchen_preparation_consumption " +
            "(stock_event_ref,preparation_event_ref,principal,preparation_event_type) VALUES (?,?,?,'PREPARED')").use { sql ->
            for (stockEvent in events) {
                sql.bindText(1, stockEvent)
                sql.bindText(2, event)
                sql.bindText(3, review.principal)
                sql.step()
                sql.reset()
            }
        }
        fence()
        return true
    }
}
