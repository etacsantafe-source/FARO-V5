package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D

/** Pure reconstruction. The supplied proof must consult the pinned root and committed Workspace. */
internal object Sql16DevW07AfterSaleTerms {
    fun inspect(
        command: Sql16DevW06PurchaseExpense, archived: Sql16DevW07PaidTerms.Offer,
        confirmed: Sql16DevW07PaidTerms.ConfirmedLocal, now: Long,
        proveOriginal: (String) -> ExecutionReceipt?,
    ): D.Benefit? {
        val window = archived.accrualWindow ?: return null
        val benefit = archived.deferred ?: return null
        val ref = command.paymentRef ?: return null
        if (confirmed.paidAt !in 0L..now) return null
        // Unsupported if historical sources can't be authenticated at payment. Never repair a seal with today's quote.
        val historical = Sql16DevW07PaidTerms.review(command.purchase, command.expense, ref, archived, confirmed,
            confirmed.paidAt) ?: return null
        val receipt = proveOriginal(historical.seal) ?: return null
        val scope = D.Scope(confirmed.principal, confirmed.generation.id, confirmed.generation.sequence,
            confirmed.account, confirmed.currency)
        val origin = D.PaidOrigin(D.Purchase(scope, confirmed.purchaseRef), receipt.receiptId, confirmed.amountMinor, confirmed.paidAt)
        return D.Benefit(origin, window.campaign, benefit.condition, benefit.amountMinor, window.earliestAt, window.deadlineExclusive)
    }
}
