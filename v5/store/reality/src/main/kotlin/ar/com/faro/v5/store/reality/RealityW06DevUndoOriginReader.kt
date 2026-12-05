package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.PreparedPlanView
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/**
 * Only supplies facts for a possible new Undo Review on a quarantined stage.
 * A trusted caller must provide closed-stage custody and the canonical envelope
 * decoder. This neither checks current owner grants nor authorizes a write.
 */
internal class RealityW06DevUndoOriginReader(
    private val db: SQLiteConnection,
    private val assertClosedStageCustody: () -> Unit,
    private val decodeCanonical: (ByteArray) -> PreparedPlanView,
) {
    data class Origin(
        val source: HouseholdReviewGeneration,
        val sourceReviewId: String,
        val receipt: ExecutionReceipt,
        val principal: String,
        val purchaseRef: String,
        val expenseId: String,
        val accountId: String,
        val currency: FinanceCurrencyCode,
        val amountMinor: Long,
        val committedAtMs: Long,
        val returnSeal: String? = null,
    )

    fun read(
        source: HouseholdReviewGeneration,
        principal: String,
        review: ConversationPlanReviewSnapshot,
        originalEnvelope: ByteArray,
        observedUndoReceipt: ExecutionReceipt? = null,
        cashReturn: RealityW07CashReturn? = null,
        now: Long? = null,
        historicalReturnSeal: String? = null,
    ): Origin? {
        assertClosedStageCustody()
        RealityW06DevUndoLedgerSchema.requireDefinitions(db)
        val receipt = review.receipt ?: return null
        if (review.state != ConversationPlanReviewState.COMMITTED ||
            review.transactionId != receipt.transactionId || review.planFingerprint != receipt.planFingerprint) return null
        val plan = try {
            decodeCanonical(originalEnvelope.copyOf())
        } catch (_: Exception) {
            return null
        }
        if (plan.planFingerprint != review.planFingerprint) return null
        val shape = RealityW06Sql16Shape.fromCanonicalPlan(plan, source, principal) ?: return null
        if (shape.intent != review.reviewId) return null
        val purchase = shape.purchase
        val expense = shape.expense
        val paidStamps = shape.nodes.first().preparedOperation.dependencyStamps.asCanonicalList()
            .filter { it.authorityBoundary.value == "w07-paid-terms" }
        val w07 = paidStamps.isNotEmpty()
        if (w07 && (paidStamps.size != 1 || paidStamps.single().dependencyKey.value != shape.intent + ":settled" ||
                !Regex("[0-9a-f]{64}").matches(paidStamps.single().observedValue.value))) return null
        if (!w07 && (cashReturn != null || historicalReturnSeal != null)) return null
        if (w07 && cashReturn == null && historicalReturnSeal == null) return null
        val result = db.prepare("""
            SELECT r.commit_recorded_at_epoch_millis, p.stock_item_ref, p.quantity_thousandths, p.unit,
                   p.confirmed_by, p.confirmed_at_ms, p.provenance, p.revision,
                   f.account_id, f.amount_minor, f.kind, f.currency_code, f.concept, f.category,
                   f.effective_at_epoch_millis, f.recorded_at_epoch_millis, f.provenance_label
            FROM execution_receipt r JOIN apply_attempt t
                ON t.transaction_id=r.transaction_id AND t.plan_fingerprint=r.plan_fingerprint
            CROSS JOIN household_confirmed_purchase p
            CROSS JOIN finance_entry f
            JOIN finance_account account ON account.account_id=f.account_id AND account.currency_code=f.currency_code
            WHERE r.receipt_id=?1 AND r.transaction_id=?2 AND r.plan_fingerprint=?3 AND t.state='COMMITTED'
              AND p.purchase_ref=?4 AND f.entry_id=?5
              AND NOT EXISTS (SELECT 1 FROM household_stock_receipt s WHERE s.purchase_ref=p.purchase_ref)
              AND NOT EXISTS (SELECT 1 FROM finance_transfer x
                  WHERE x.debit_entry_id=f.entry_id OR x.credit_entry_id=f.entry_id)
              AND NOT EXISTS (SELECT 1 FROM finance_plan_item_payment x WHERE x.entry_id=f.entry_id)
              AND NOT EXISTS (SELECT 1 FROM w06_undo_bundle u
                  WHERE (u.original_receipt_id=r.receipt_id OR u.purchase_ref=p.purchase_ref OR u.expense_id=f.entry_id)
                    AND (?6 IS NULL OR u.undo_receipt_id<>?6))
        """.trimIndent()).use { row ->
            row.bindText(1, receipt.receiptId.value)
            row.bindText(2, receipt.transactionId.value)
            row.bindText(3, receipt.planFingerprint.value)
            row.bindText(4, purchase.purchaseRef)
            row.bindText(5, expense.entryId.value)
            if (observedUndoReceipt == null) row.bindNull(6)
            else row.bindText(6, observedUndoReceipt.receiptId.value)
            if (!row.step() || row.isNull(0) || row.isNull(16)) return@use null
            val committedAt = row.getLong(0)
            val confirmedAt = row.getLong(5)
            val rawCurrency = row.getText(11)
            val currency = try { FinanceCurrencyCode.of(rawCurrency) } catch (_: IllegalArgumentException) { return@use null }
            if (currency.value != rawCurrency || confirmedAt < 0L || committedAt < confirmedAt ||
                row.getText(1) != purchase.itemRef || row.getLong(2) != purchase.quantity.thousandths ||
                row.getText(3) != purchase.quantity.unit.name || row.getText(4) != principal ||
                row.getText(6) != HouseholdManualPurchaseReview.PROVENANCE || row.getLong(7) != 1L ||
                row.getText(8) != expense.accountId.value || row.getLong(9) != expense.amountMinor ||
                row.getText(10) != expense.kind.name || row.getText(12) != expense.concept.value ||
                row.getText(13) != expense.category.value || row.getLong(14) != expense.effectiveAtEpochMillis ||
                row.getLong(15) != expense.recordedAtEpochMillis ||
                row.getText(16) != shape.historicalSeal(receipt, currency, confirmedAt, committedAt) || row.step())
                return@use null
            Origin(source, shape.intent, receipt, principal, purchase.purchaseRef, expense.entryId.value,
                expense.accountId.value, currency, expense.amountMinor, committedAt)
        } ?: return null
        val proven = if (!w07) result else {
            if (RealityW07CashReturn.hasCredit(db, result)) return null
            val seal = when {
                cashReturn != null && now != null && historicalReturnSeal == null -> cashReturn.seal(db, result, expense.effectiveAtEpochMillis, now)
                cashReturn == null && historicalReturnSeal != null && Regex("[0-9a-f]{64}").matches(historicalReturnSeal) -> historicalReturnSeal
                else -> null
            } ?: return null
            result.copy(returnSeal = seal)
        }
        assertClosedStageCustody()
        return proven
    }
}
