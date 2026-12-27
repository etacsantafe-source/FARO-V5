package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.RealityTransactionScope
import ar.com.faro.v5.owner.household.api.*
import java.time.LocalDate

data class RealityHousehold12StockReceiptPosition(
    val purchase: ConfirmedStockPurchaseLine,
    val ledgerRevision: Long,
    val pendingThousandths: Long,
)

interface RealityHousehold12StockReceiveApplyPort {
    fun position(purchaseRef: String): RealityHousehold12StockReceiptPosition?

    fun receive(
        review: HouseholdStockReceiveReview,
        receivedDay: Long,
        recordedAtMs: Long,
        scope: RealityTransactionScope,
    ): Boolean
}

internal class RealityHousehold12StockReceiveRows(
    private val db: SQLiteConnection,
    private val principal: String,
    private val generation: HouseholdReviewGeneration,
    private val exactSmartCompra16: Boolean = false,
    private val betaStockReceipt16: Boolean = false,
) {
    private val purchases = RealityHousehold12PurchaseRowsWriter(db)

    private fun compensationHistory(): RealityHousehold13CompensationRows? =
        if (exactSmartCompra16 || betaStockReceipt16) {
            check(!exactSmartCompra16 || (principal == Sql16DevSmartCompraWriteAdmission.PRINCIPAL &&
                generation == Sql16DevSmartCompraWriteAdmission.GENERATION))
            check(!betaStockReceipt16 || (!exactSmartCompra16 && principal.matches(Regex("[a-f0-9]{64}"))))
            RealityHousehold13CompensationRowsPort.captureHistoryOnSixteen(db).also {
                if (betaStockReceipt16) check(it.compensations.isEmpty())
            }
        } else null

    /** The receipt state CAS remains its own revision. Only canonical beta
     * takes the chronological high-water across receipts and consumption. */
    private fun globalRevision(ledger: RealityHousehold11ReceiptRows): Long {
        if(!betaStockReceipt16)return ledger.revision
        val rows=RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db)
        check(rows.historical.historical.historical.receipts==ledger &&
            rows.historical.historical.compensations.isEmpty() && rows.historical.reservations.isEmpty() &&
            rows.consumptions.all { it.principal==principal && it.type==RealityHousehold15ConsumptionType.CONSUME })
        return maxOf(ledger.revision,rows.consumptions.lastOrNull()?.revision ?: 0L)
    }

    fun position(purchaseRef: String): RealityHousehold12StockReceiptPosition? {
        val history = compensationHistory()
        val ledger=history?.historical?.receipts ?: Household11ReceiptRowsSql.readRows(db)
        return position(purchaseRef,ledger,history?.compensations.orEmpty())
            ?.copy(ledgerRevision=globalRevision(ledger))
    }

    private fun position(
        purchaseRef: String,
        ledger: RealityHousehold11ReceiptRows,
        compensations: List<RealityHousehold13CompensationRow>,
    ): RealityHousehold12StockReceiptPosition? {
        val row = purchases.find(purchaseRef)?.takeIf {
            it.confirmedBy == principal && it.provenance == HouseholdManualPurchaseReview.PROVENANCE
        } ?: return null
        val purchased = HouseholdNeedQuantity(row.quantityThousandths.toLong(), HouseholdNeedUnit.valueOf(row.unit))
        val matching = ledger.receipts.filter { it.purchaseRef == purchaseRef }
        check(matching.all { it.stockItemRef == row.stockItemRef && it.unit == row.unit })
        val received = Math.subtractExact(matching.sumOf { it.quantityThousandths.toLong() },
            compensations.filter { it.purchaseRef == purchaseRef }.sumOf { it.quantityThousandths.toLong() })
        check(received in 0L..purchased.thousandths)
        val purchase = ConfirmedStockPurchaseLine(
            principal, generation, row.stockItemRef, row.purchaseRef, row.revision, purchased, received,
        )
        return RealityHousehold12StockReceiptPosition(purchase, ledger.revision, purchased.thousandths - received)
    }

    fun receive(review: HouseholdStockReceiveReview, day: Long, atMs: Long): Boolean {
        val request = review.request
        if (request.context.principal != principal || request.context.activePointer != generation ||
            day !in DAYS || atMs < 0) return false
        val history = compensationHistory()
        val ledger = history?.historical?.receipts ?: Household11ReceiptRowsSql.readRows(db)
        val compensations = history?.compensations.orEmpty()
        val currentRevision=globalRevision(ledger)
        if (currentRevision != review.ledgerRevision || currentRevision == Long.MAX_VALUE ||
            ledger.receipts.any { it.intentKey == request.intentKey || it.receiptId == request.intentKey } ||
            compensations.any { it.intentKey == request.intentKey || it.compensationId == request.intentKey }) return false
        val purchase = position(request.purchaseReference, ledger, compensations)?.purchase ?: return false
        if (purchase.revision != request.purchaseRevision || purchase.stockItem != request.stockItem) return false
        val preview = HouseholdStockReceiptPreview.calculate(HouseholdStockReceiptInput(
            purchase.purchaseReference, purchase.purchased, purchase.receivedThousandths, request.quantity,
        ))
        if (preview !is HouseholdStockReceiptDecision.Ready) return false
        val next = Math.addExact(currentRevision,1L)
        val row = RealityHousehold11ReceiptRow(
            request.intentKey, request.intentKey, request.purchaseReference, request.stockItem,
            request.quantity.thousandths.toInt(), request.quantity.unit.name, day, atMs, next,
        )
        val candidate = RealityHousehold11ReceiptRows(next, (ledger.receipts + row).sortedBy { it.receiptId })
        if (runCatching { Household11ReceiptRowsSql.validate(candidate) }.isFailure) return false
        db.prepare("UPDATE household_stock_receipt_state SET revision=? WHERE singleton_id=1 AND revision=?").use {
            it.bindLong(1, next)
            it.bindLong(2, ledger.revision)
            it.step()
        }
        val changed = db.prepare("SELECT changes()").use { check(it.step()); it.getLong(0) }
        if (changed != 1L) return false
        db.prepare("INSERT INTO household_stock_receipt(" + Household11ReceiptRowsSql.COLUMNS +
            ") VALUES(?,?,?,?,?,?,?,?,?)").use {
            it.bindText(1, row.receiptId)
            it.bindText(2, row.intentKey)
            it.bindText(3, row.purchaseRef)
            it.bindText(4, row.stockItemRef)
            it.bindLong(5, row.quantityThousandths.toLong())
            it.bindText(6, row.unit)
            it.bindLong(7, row.receivedEpochDay)
            it.bindLong(8, row.recordedAtMs)
            it.bindLong(9, row.revision)
            it.step()
        }
        if (exactSmartCompra16 || betaStockReceipt16) checkNotNull(compensationHistory())
        if(betaStockReceipt16)check(globalRevision(candidate)==next)
        return true
    }

    private companion object {
        val DAYS = LocalDate.of(1, 1, 1).toEpochDay()..LocalDate.of(9999, 12, 31).toEpochDay()
    }
}
