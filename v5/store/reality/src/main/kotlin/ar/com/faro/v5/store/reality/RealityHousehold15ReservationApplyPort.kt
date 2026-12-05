package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.RealityTransactionScope
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import ar.com.faro.v5.owner.household.api.HouseholdStockReservationAction
import ar.com.faro.v5.owner.household.api.HouseholdStockReservationReview

/**
 * DEV-only SQL15 reservation and release writer. The legacy SQL14 table and triggers
 * remain unchanged. All reads and writes share RealityStore's BEGIN IMMEDIATE
 * transaction, full generation fence and material write gate.
 */
internal class RealityHousehold15ReservationSqlWriter(
    private val db: SQLiteConnection,
    private val principal: String,
    private val generation: HouseholdReviewGeneration,
) {
    private fun valid(value: String) = value.codePointCount(0, value.length) in 1..128 &&
        value.none { it <= '\u0020' || it == '\u007f' } &&
        value.toByteArray(Charsets.UTF_8).let {
            it.size <= 384 && it.toString(Charsets.UTF_8) == value
        }

    fun position(item: String, unit: String): RealityHousehold14ReservationPosition? {
        if (!valid(principal) || !valid(item) || unit !in UNITS) return null
        return position(item, unit, RealityHousehold15ConsumptionRowsPort.captureConnection(db))
    }

    private fun position(
        item: String, unit: String, rows: RealityHousehold15ConsumptionRows,
    ): RealityHousehold14ReservationPosition? {
        val purchases = rows.historical.historical.historical.purchases.filter {
            it.stockItemRef == item && it.unit == unit && it.confirmedBy == principal &&
                it.provenance == "MANUAL_EXPLICIT"
        }.associateBy { it.purchaseRef }
        if (purchases.isEmpty()) return null
        val receiptRows = rows.historical.historical.historical.receipts.receipts
        val undoRows = rows.historical.historical.compensations
        val reservations = rows.historical.reservations
        val physical = receiptRows.filter { it.purchaseRef in purchases }
            .sumOf { it.quantityThousandths.toLong() } -
            undoRows.filter { it.purchaseRef in purchases }
                .sumOf { it.quantityThousandths.toLong() } +
            rows.consumptions.filter {
                it.principal == principal && it.stockItemRef == item && it.unit == unit
            }.sumOf {
                if (it.type == RealityHousehold15ConsumptionType.CONSUME)
                    -it.quantityThousandths.toLong() else it.quantityThousandths.toLong()
            }
        val remaining = linkedMapOf<String, Long>()
        for (event in reservations) {
            if (event.principal != principal || event.stockItemRef != item || event.unit != unit) continue
            when (event.type) {
                RealityHousehold14ReservationType.RESERVE ->
                    remaining[event.eventId] = event.quantityThousandths.toLong()
                RealityHousehold14ReservationType.RELEASE ->
                    remaining[event.reservationRef] =
                        checkNotNull(remaining[event.reservationRef]) - event.quantityThousandths
            }
        }
        val reserved = remaining.values.sum()
        check(physical >= 0L && reserved in 0L..physical) { "SQL15 inconsistent stock balance" }
        val revision = maxOf(
            rows.historical.historical.historical.receipts.revision,
            undoRows.lastOrNull()?.revision ?: 0L,
            reservations.lastOrNull()?.revision ?: 0L,
            rows.consumptions.lastOrNull()?.revision ?: 0L,
        )
        return RealityHousehold14ReservationPosition(
            generation, principal, item, unit, revision, physical, reserved,
            remaining.filterValues { it > 0L }.toMap(),
        )
    }

    /** No independent SQL BEGIN/COMMIT; caller owns RealityTransactionScope. */
    fun apply(review: HouseholdStockReservationReview, recordedAtMs: Long): Boolean {
        val request = review.request
        val reservationRef = request.reservationRef
        if (!valid(principal) || !valid(request.stockItem) || !valid(request.intentKey) ||
            !request.context.isolatedDev || !request.context.foreground ||
            request.context.hostEpoch <= 0L || request.context.principal != principal ||
            request.context.activePointer != generation ||
            request.quantity.unit.name !in UNITS ||
            request.quantity.thousandths !in 1L..Int.MAX_VALUE.toLong() ||
            recordedAtMs < 0L ||
            (reservationRef != null && !valid(reservationRef)) ||
            HouseholdStockReservationReview.decode(review.payload) != review) return false
        val before = RealityHousehold15ConsumptionRowsPort.captureConnection(db)
        val old = before.historical
        if (old.reservations.size >= 8_192) return false
        val intent = request.intentKey
        if (old.historical.historical.receipts.receipts.any {
                it.receiptId == intent || it.intentKey == intent
            } || old.historical.compensations.any {
                it.compensationId == intent || it.intentKey == intent
            } || old.reservations.any {
                it.eventId == intent || it.intentKey == intent
            } || before.consumptions.any {
                it.eventId == intent || it.intentKey == intent
            }) return false
        if (recordedAtMs < maxOf(old.reservations.lastOrNull()?.recordedAtMs ?: 0L,
                before.consumptions.lastOrNull()?.recordedAtMs ?: 0L)) return false
        val observed = position(request.stockItem, request.quantity.unit.name, before) ?: return false
        if (observed.ledgerRevision != request.ledgerRevision ||
            observed.ledgerRevision == Long.MAX_VALUE) return false
        val quantity = request.quantity.thousandths
        val type = when (request.action) {
            HouseholdStockReservationAction.RESERVE -> {
                if (request.reservationRef != null ||
                    quantity > observed.physicalNetThousandths - observed.reservedThousandths) return false
                RealityHousehold14ReservationType.RESERVE
            }
            HouseholdStockReservationAction.RELEASE -> {
                val origin = request.reservationRef ?: return false
                if (origin == intent || quantity > (observed.remainingByReservation[origin] ?: 0L)) return false
                RealityHousehold14ReservationType.RELEASE
            }
        }
        val row = RealityHousehold14ReservationRow(
            intent, intent, type,
            if (type == RealityHousehold14ReservationType.RESERVE) intent
            else checkNotNull(request.reservationRef),
            request.stockItem, request.quantity.unit.name, quantity.toInt(), principal,
            recordedAtMs, observed.ledgerRevision + 1L,
        )
        db.prepare("INSERT INTO household_stock_reservation_event(" +
            "event_id,intent_key,event_type,reservation_ref,stock_item_ref,unit," +
            "quantity_thousandths,principal,recorded_at_ms,revision) VALUES(?,?,?,?,?,?,?,?,?,?)").use { stmt ->
            stmt.bindText(1, row.eventId)
            stmt.bindText(2, row.intentKey)
            stmt.bindText(3, row.type.name)
            stmt.bindText(4, row.reservationRef)
            stmt.bindText(5, row.stockItemRef)
            stmt.bindText(6, row.unit)
            stmt.bindLong(7, row.quantityThousandths.toLong())
            stmt.bindText(8, row.principal)
            stmt.bindLong(9, row.recordedAtMs)
            stmt.bindLong(10, row.revision)
            stmt.step()
        }
        val after = RealityHousehold15ConsumptionRowsPort.captureConnection(db)
        check(after.historical.historical == old.historical &&
            after.historical.reservations == old.reservations + row &&
            after.consumptions == before.consumptions) {
            "SQL15 reservation Apply changed historic stores or consumption ledger"
        }
        return true
    }

    private companion object {
        val UNITS = setOf("UNIT", "PACKAGE", "GRAM", "KILOGRAM", "MILLILITER", "LITER")
    }
}
