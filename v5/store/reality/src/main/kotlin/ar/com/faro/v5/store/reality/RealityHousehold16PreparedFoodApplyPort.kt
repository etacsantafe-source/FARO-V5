package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.*

/** Read-only projection of a single, revision-ordered prepared-food ledger.
 * The writer and authenticated product presentation use the identical fold. */
data class Household16PreparedBalance internal constructor(val lot: KitchenPreparedFoodRow?, val remaining: Long)

fun projectHousehold16PreparedBalance(rows: List<KitchenPreparedFoodRow>): Household16PreparedBalance {
    var lot: KitchenPreparedFoodRow? = null
    var remaining = 0L
    var revision = 0L
    val uses = mutableMapOf<String, KitchenPreparedFoodRow>()
    for (row in rows) {
        check(row.revision == Math.addExact(revision, 1L))
        revision = row.revision
        val quantity = row.thousandths.toLong()
        when (row.type) {
            KitchenFoodChange.CONFIRM_LEFTOVER -> {
                check(lot == null && row.originRef == null && uses.isEmpty())
                lot = row
                remaining = quantity
            }
            KitchenFoodChange.USE -> {
                val active = checkNotNull(lot)
                check(row.originRef == active.eventRef && row.unit == active.unit && remaining >= quantity)
                remaining -= quantity
                check(uses.put(row.eventRef, row) == null)
            }
            KitchenFoodChange.UNDO -> {
                val active = checkNotNull(lot)
                check(row.unit == active.unit)
                if (row.originRef == active.eventRef) {
                    check(uses.isEmpty() && remaining == active.thousandths.toLong() && remaining == quantity)
                    lot = null
                    remaining = 0
                } else {
                    val use = checkNotNull(uses.remove(checkNotNull(row.originRef)))
                    check(use.thousandths == row.thousandths)
                    remaining = Math.addExact(remaining, quantity)
                    check(remaining <= active.thousandths)
                }
            }
        }
    }
    return Household16PreparedBalance(lot, remaining)
}

/** Native prepared-food ledger. Does not invoke or update the inventory of ingredients. */
internal class RealityHousehold16PreparedFoodApplyPort(private val db: SQLiteConnection) {
    private data class View(val prep: KitchenPreparationRow, val rows: List<KitchenPreparedFoodRow>)

    private fun view(ref: String, principal: String): View? {
        val kitchen = RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val prep = kitchen.preparations.singleOrNull {
            it.eventRef == ref && it.principal == principal && it.type == KitchenPreparationChange.PREPARED
        } ?: return null
        if (kitchen.preparations.any { it.originRef == prep.eventRef }) return null
        return View(prep, kitchen.preparedFood.filter { it.preparationEventRef == prep.eventRef && it.principal == principal }
            .sortedBy { it.revision })
    }

    private fun resolve(r: HouseholdPreparedFoodReview): View? {
        val v = view(r.prepRef, r.principal) ?: return null
        if (v.prep.transactionRef != r.prepTransactionRef || (v.rows.lastOrNull()?.revision ?: 0L) != r.expectedRevision) return null
        val b = projectHousehold16PreparedBalance(v.rows)
        return when (r.action) {
            HouseholdPreparedFoodAction.CONFIRM_LEFTOVER -> v.takeIf { b.lot == null }
            HouseholdPreparedFoodAction.USE -> v.takeIf {
                b.lot?.eventRef == r.sourceRef && b.lot?.unit == r.unit && b.remaining >= r.thousandths
            }
        }
    }

    fun canWrite(r: HouseholdPreparedFoodReview): Boolean = resolve(r) != null

    fun write(r: HouseholdPreparedFoodReview, transaction: TransactionId): Boolean {
        val v = resolve(r) ?: return false
        val kind = if (r.action == HouseholdPreparedFoodAction.CONFIRM_LEFTOVER) "CONFIRM_LEFTOVER" else "USE"
        append(v.prep.eventRef, r.principal, kind, r.sourceRef, r.unit, r.thousandths,
            r.expectedRevision + 1L, transaction)
        return true
    }

    /** Historical typed proof is independent of the current balance. A later consumption
     * never invalidates the original measurement receipt or authorizes replay. */
    fun provesExactFood(r: HouseholdPreparedFoodReview, transaction: TransactionId): Boolean {
        val v=view(r.prepRef,r.principal) ?: return false
        if(v.prep.transactionRef!=r.prepTransactionRef)return false
        val kitchen=RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(db)
        val row=kitchen.preparedFood.singleOrNull { it.transactionRef==transaction.value } ?: return false
        val event="kitchen-food-"+CanonicalHashBuilder.domain("w05.kitchen.prepared.food.event.v1")
            .string("transaction",transaction.value).sha256Hex()
        val kind=if(r.action==HouseholdPreparedFoodAction.CONFIRM_LEFTOVER) KitchenFoodChange.CONFIRM_LEFTOVER else KitchenFoodChange.USE
        if(row!=KitchenPreparedFoodRow(event,r.prepRef,r.principal,kind,r.sourceRef,r.unit,
                r.thousandths,Math.addExact(r.expectedRevision,1L),transaction.value) ||
            kitchen.recipes.any { it.transactionRef==transaction.value } ||
            kitchen.meals.any { it.transactionRef==transaction.value } ||
            kitchen.preparations.any { it.transactionRef==transaction.value })return false
        val prior=v.rows.filter { it.revision < row.revision }
        if((prior.lastOrNull()?.revision ?: 0L)!=r.expectedRevision)return false
        val b=projectHousehold16PreparedBalance(prior)
        return when(r.action) {
            HouseholdPreparedFoodAction.CONFIRM_LEFTOVER -> b.lot==null
            HouseholdPreparedFoodAction.USE -> b.lot?.eventRef==r.sourceRef && b.lot?.unit==r.unit &&
                b.remaining>=r.thousandths
        }
    }

    fun isFoodOrigin(undo: HouseholdKitchenUndoReview): Boolean =
        view(undo.target, undo.principal)?.rows?.any { it.transactionRef == undo.receipt.transactionId.value } == true

    private fun undoOrigin(undo: HouseholdKitchenUndoReview): KitchenPreparedFoodRow? {
        val v = view(undo.target, undo.principal) ?: return null
        val row = v.rows.lastOrNull() ?: return null
        if (row.transactionRef != undo.receipt.transactionId.value || row.revision == Long.MAX_VALUE) return null
        val b = projectHousehold16PreparedBalance(v.rows)
        return when (row.type) {
            KitchenFoodChange.CONFIRM_LEFTOVER -> row.takeIf {
                undo.originalOperation == HouseholdPreparedFoodAction.CONFIRM_LEFTOVER.operation &&
                    b.lot?.eventRef == row.eventRef && b.remaining == row.thousandths.toLong()
            }
            KitchenFoodChange.USE -> row.takeIf { undo.originalOperation == HouseholdPreparedFoodAction.USE.operation }
            KitchenFoodChange.UNDO -> null
        }
    }

    fun canUndo(undo: HouseholdKitchenUndoReview): Boolean = undoOrigin(undo) != null

    fun undo(undo: HouseholdKitchenUndoReview, transaction: TransactionId): Boolean {
        val row = undoOrigin(undo) ?: return false
        append(row.preparationEventRef, row.principal, "UNDO", row.eventRef, row.unit,
            row.thousandths, row.revision + 1L, transaction)
        return true
    }

    private fun append(
        prep: String, principal: String, kind: String, origin: String?, unit: HouseholdNeedUnit, quantity: Int,
        revision: Long, transaction: TransactionId,
    ) {
        val event = "kitchen-food-" + CanonicalHashBuilder.domain("w05.kitchen.prepared.food.event.v1")
            .string("transaction", transaction.value).sha256Hex()
        db.prepare("INSERT INTO household_kitchen_prepared_food_event " +
            "(event_ref,preparation_event_ref,principal,preparation_event_type,event_type,origin_ref,unit," +
            "quantity_thousandths,revision,transaction_ref) VALUES (?,?,?,'PREPARED',?,?,?,?,?,?)").use {
            it.bindText(1, event); it.bindText(2, prep); it.bindText(3, principal); it.bindText(4, kind)
            if (origin == null) it.bindNull(5) else it.bindText(5, origin)
            it.bindText(6, unit.name); it.bindLong(7, quantity.toLong()); it.bindLong(8, revision)
            it.bindText(9, transaction.value); it.step()
        }
    }
}
