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

    /** Historical, transaction-bound proof: later receipts or consumption do not
     * invalidate an original PREPARED event. Never re-resolve a live meal to prove history. */
    fun provesExactPreparation(review: HouseholdKitchenPreparationReview, transaction: TransactionId): Boolean {
        val kitchen=RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val stock=RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db)
        val recipe=kitchen.recipes.singleOrNull { it.principal==review.principal && it.recipeRef==review.recipe.value &&
            it.revision==review.recipeRevision && it.type==KitchenRecipeChange.SAVE } ?: return false
        val meal=if(review.mealRef==null)null else {
            kitchen.meals.singleOrNull {
                it.principal==review.principal && it.mealRef==review.mealRef && it.revision==review.mealRevision &&
                    it.type==KitchenMealChange.PLAN && it.recipeEventRef==recipe.eventRef && it.servings==review.servings
            } ?: return false
        }
        val event="kit-prep-"+CanonicalHashBuilder.domain("w05.kitchen.batch.preparation.v1")
            .string("transaction",transaction.value).sha256Hex()
        val actual=kitchen.preparations.singleOrNull { it.transactionRef==transaction.value } ?: return false
        if(actual!=KitchenPreparationRow(event,review.principal,KitchenPreparationChange.PREPARED,recipe.eventRef,
                meal?.eventRef,null,review.servings,transaction.value) ||
            kitchen.recipes.any { it.transactionRef==transaction.value } ||
            kitchen.meals.any { it.transactionRef==transaction.value } ||
            kitchen.preparedFood.any { it.transactionRef==transaction.value })return false
        val expected=review.allocations.mapIndexed { i,a ->
            val id="kit-consume-"+CanonicalHashBuilder.domain("w05.kitchen.batch.consumption.v1")
                .string("transaction",transaction.value).string("index",i.toString()).sha256Hex()
            val row=stock.consumptions.singleOrNull { it.eventId==id } ?: return false
            if(row.type!=RealityHousehold15ConsumptionType.CONSUME || row.intentKey!=id || row.consumptionRef!=id ||
                row.principal!=review.principal || row.sourceRef!=a.lot.value || row.stockItemRef!=a.item.value ||
                row.unit!=a.quantity.unit.name || row.quantityThousandths.toLong()!=a.quantity.thousandths ||
                row.reservationRef!=null || row.revision!=Math.addExact(review.ledgerRevision,i.toLong()+1L) ||
                row.occurredAtMs!=row.recordedAtMs || row.recordedAtMs<0L)return false
            KitchenConsumptionLink(id,event,review.principal,KitchenPreparationChange.PREPARED)
        }.toSet()
        return kitchen.consumptionLinks.filter { it.preparationEventRef==event }.toSet()==expected
    }

    private data class UndoSelection(
        val prep: KitchenPreparationRow,
        val linked: List<RealityHousehold15ConsumptionRow>,
        val stock: RealityHousehold15ConsumptionRows,
        val revision: Long,
    )

    private fun undoSelection(review: HouseholdKitchenUndoReview): UndoSelection? {
        val kitchen = RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val origin = kitchen.preparations.singleOrNull {
            it.principal == review.principal && it.type == KitchenPreparationChange.PREPARED &&
                it.transactionRef == review.receipt.transactionId.value
        } ?: return null
        val recipe = kitchen.recipes.singleOrNull { it.eventRef == origin.recipeEventRef && it.principal == review.principal }
            ?: return null
        if (recipe.recipeRef != review.target || kitchen.preparations.any { it.originRef == origin.eventRef } ||
            kitchen.preparedFood.any { it.preparationEventRef == origin.eventRef }) return null
        val stock = RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db)
        val events = stock.consumptions.associateBy { it.eventId }
        val linked = kitchen.consumptionLinks.filter {
            it.preparationEventRef == origin.eventRef && it.principal == review.principal &&
                it.type == KitchenPreparationChange.PREPARED
        }.map { events[it.stockEventRef] ?: return null }.sortedBy { it.revision }
        if (linked.isEmpty() || linked.any { line ->
            line.type != RealityHousehold15ConsumptionType.CONSUME || line.principal != review.principal ||
                stock.consumptions.any { it.type == RealityHousehold15ConsumptionType.CONSUME_UNDO && it.consumptionRef == line.eventId }
        }) return null
        val history = stock.historical
        val purchases = history.historical.historical
        for ((lot, lines) in linked.groupBy { it.sourceRef }) {
            val sample = lines.first()
            val purchase = purchases.purchases.singleOrNull { it.purchaseRef == lot } ?: return null
            if (purchase.confirmedBy != review.principal || lines.any {
                it.stockItemRef != purchase.stockItemRef || it.unit != purchase.unit
            }) return null
            val received = purchases.receipts.receipts.filter { it.purchaseRef == lot }.sumOf { it.quantityThousandths.toLong() } -
                history.historical.compensations.filter { it.purchaseRef == lot }.sumOf { it.quantityThousandths.toLong() }
            val spent = stock.consumptions.filter { it.sourceRef == lot && it.principal == sample.principal }
                .sumOf { if (it.type == RealityHousehold15ConsumptionType.CONSUME) it.quantityThousandths.toLong()
                    else -it.quantityThousandths.toLong() }
            if (spent < lines.sumOf { it.quantityThousandths.toLong() } || spent > received) return null
        }
        val revision = maxOf(purchases.receipts.revision,
            history.reservations.lastOrNull()?.revision ?: 0L, stock.consumptions.lastOrNull()?.revision ?: 0L)
        if (revision > Long.MAX_VALUE - linked.size) return null
        return UndoSelection(origin, linked, stock, revision)
    }

    fun canUndoPreparation(review: HouseholdKitchenUndoReview): Boolean = undoSelection(review) != null

    fun undoPreparation(
        review: HouseholdKitchenUndoReview, transaction: TransactionId, at: Long, fence: () -> Unit,
    ): Boolean {
        val from = undoSelection(review) ?: return false
        val latestAt = from.stock.consumptions.lastOrNull()?.recordedAtMs ?: 0L
        if (at < latestAt || from.linked.any { at < it.recordedAtMs }) return false
        val events = from.linked.mapIndexed { i, old ->
            val ref = "kit-undo-line-" + CanonicalHashBuilder.domain("w05.kitchen.batch.undo.consume.v1")
                .string("transaction", transaction.value).string("source", old.eventId).sha256Hex()
            old.copy(eventId = ref, intentKey = ref, type = RealityHousehold15ConsumptionType.CONSUME_UNDO,
                consumptionRef = old.eventId, occurredAtMs = at, recordedAtMs = at, revision = from.revision + i + 1)
        }
        db.prepare("INSERT INTO household_stock_consumption_event (event_id,intent_key,event_type,consumption_ref," +
            "stock_item_ref,unit,quantity_thousandths,principal,source_ref,reservation_ref,occurred_at_ms,recorded_at_ms,revision) " +
            "VALUES (?,?,'CONSUME_UNDO',?,?,?,?,?,?,NULL,?,?,?)").use { sql ->
            for (row in events) {
                fence()
                sql.bindText(1, row.eventId); sql.bindText(2, row.intentKey); sql.bindText(3, row.consumptionRef)
                sql.bindText(4, row.stockItemRef); sql.bindText(5, row.unit); sql.bindLong(6, row.quantityThousandths.toLong())
                sql.bindText(7, row.principal); sql.bindText(8, row.sourceRef)
                sql.bindLong(9, row.occurredAtMs); sql.bindLong(10, row.recordedAtMs); sql.bindLong(11, row.revision)
                sql.step(); sql.reset()
            }
        }
        val stock = RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db)
        check(stock.historical == from.stock.historical && stock.consumptions == from.stock.consumptions + events)
        val event = "kit-prep-undo-" + CanonicalHashBuilder.domain("w05.kitchen.batch.undo.v1")
            .string("transaction", transaction.value).sha256Hex()
        db.prepare("INSERT INTO household_kitchen_preparation_event " +
            "(event_ref,principal,event_type,recipe_event_ref,recipe_event_type,meal_event_ref,meal_event_type," +
            "origin_ref,origin_type,servings,transaction_ref) VALUES (?,?,'UNDO',?,'SAVE',?,'PLAN',?,'PREPARED',?,?)").use {
            it.bindText(1, event); it.bindText(2, review.principal); it.bindText(3, from.prep.recipeEventRef)
            val meal = from.prep.mealEventRef
            if (meal == null) it.bindNull(4) else it.bindText(4, meal)
            it.bindText(5, from.prep.eventRef); it.bindLong(6, from.prep.servings.toLong()); it.bindText(7, transaction.value)
            it.step()
        }
        db.prepare("INSERT INTO household_kitchen_preparation_consumption " +
            "(stock_event_ref,preparation_event_ref,principal,preparation_event_type) VALUES (?,?,?,'UNDO')").use { sql ->
            for (row in events) {
                sql.bindText(1, row.eventId); sql.bindText(2, event); sql.bindText(3, review.principal)
                sql.step(); sql.reset()
            }
        }
        fence()
        return true
    }
}
