package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceEntryKind
import ar.com.faro.v5.owner.finance.api.FinanceEntryRecord
import ar.com.faro.v5.owner.finance.api.FinanceEntryRecordPayload
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Two DEV intake ports, not Apply or permission issuers. */
internal class Sql16DevW06Intake(
    private val host: Sql16DevW06PinnedHost,
    private val resolveSmartCompra: (Selection) -> HouseholdManualPurchaseReview?,
) {
    data class ChatProposal(val purchase: CanonicalPayload, val expense: CanonicalPayload, val paymentRef: String? = null)
    data class Selection(val target: HouseholdReviewGeneration, val principal: String, val purchaseRef: String)

    suspend fun fromChat(chat: ConversationId, proposal: ChatProposal): ConversationPlanReviewSnapshot? {
        val purchase = HouseholdManualPurchaseReview.decode(proposal.purchase) ?: return null
        val expense = FinanceEntryRecordPayload.decode(proposal.expense) ?: return null
        if (purchase.payload != proposal.purchase || FinanceEntryRecordPayload.payload(expense) != proposal.expense ||
            expense.kind != FinanceEntryKind.EXPENSE || expense.provenanceLabel != null) return null
        return host.submit(chat, Sql16DevW06PurchaseExpense(purchase, expense, proposal.paymentRef))
    }

    suspend fun fromSmartCompra(chat: ConversationId, selection: Selection, expense: FinanceEntryRecord, paymentRef: String? = null): ConversationPlanReviewSnapshot? {
        if (selection.purchaseRef.isBlank() || expense.kind != FinanceEntryKind.EXPENSE || expense.provenanceLabel != null) return null
        val purchase = resolveSmartCompra(selection)?.takeIf { it.generation == selection.target && it.principal == selection.principal &&
            it.purchaseRef == selection.purchaseRef } ?: return null
        return host.submit(chat, Sql16DevW06PurchaseExpense(purchase, expense, paymentRef))
    }
}
