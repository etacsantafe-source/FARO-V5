package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview

/** The Financing fact is acquired independently from Finance. A command only identifies the purchase/account. */
internal object Sql16DevW07FinancedTerms {
    data class Review(val schedule: D.PlannedInstallments, val seal: String, val description: String)

    fun review(
        purchase: HouseholdManualPurchaseReview, account: FinanceAccountId, quote: Sql16DevW06HouseholdAuthority.Quote,
        terms: D.Financing, now: Long,
    ): Review? {
        if (quote.offer != null || quote.revision < 0L || quote.totalMinor != terms.totalMinor ||
            purchase.purchaseRef != terms.purchase.reference || now < 0L || terms.expiresAt <= now ||
            terms.expiresAt - now > 900_000L) return null
        val scope = D.Scope(purchase.principal, purchase.generation.id, purchase.generation.sequence, account, quote.currency)
        val planned = D.plan(terms, scope, now) ?: return null
        val schedule = planned.installments
        val seal = CanonicalHashBuilder.domain("faro.w07.financed-terms.v1")
            .string("purchase", purchase.purchaseRef).string("principal", scope.principal)
            .string("generation", scope.generation).string("sequence", scope.sequence.toString())
            .string("account", account.value).string("currency", scope.currency.value)
            .string("quote-revision", quote.revision.toString()).string("total", planned.totalMinor.toString())
            .string("source", planned.proof.source).string("revision", planned.proof.revision.toString())
            .string("observed", planned.proof.at.toString()).string("expires", terms.expiresAt.toString())
            .string("accepted", terms.acceptedPeriod.toString()).string("first", schedule.startPeriod.toString())
            .string("count", terms.installments.toString()).string("minor", schedule.installmentMinor.toString()).sha256Hex()
        return Review(planned, seal, "Compra " + purchase.itemRef + ": " + scope.currency.value + " " +
            planned.totalMinor + " en " + terms.installments + " cuotas de " + schedule.installmentMinor +
            " desde " + schedule.startPeriod + ", cuenta " + account.value +
            " (unidades menores). Registra una obligación; no se debita ni se paga.")
    }
}
