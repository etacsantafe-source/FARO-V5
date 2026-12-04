package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceEntryRecord
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import ar.com.faro.v5.owner.household.api.W07EconomicQuote as E

/** Trusted local DEV snapshots only. This never initiates money movement. */
internal object Sql16DevW07PaidTerms {
    data class BenefitWindow(val campaign: String, val earliestAt: Long, val deadlineExclusive: Long)
    data class Offer(
        val price: E.Price, val immediate: E.Immediate? = null, val deferred: E.Deferred? = null,
        val accrualWindow: BenefitWindow? = null,
    )

    /** Acquired from the separate Finance owner; never decoded from a proposal. */
    data class ConfirmedLocal(
        val paymentRef: String, val purchaseRef: String, val principal: String,
        val generation: HouseholdReviewGeneration, val account: FinanceAccountId,
        val currency: FinanceCurrencyCode, val amountMinor: Long, val paidAt: Long,
        val validUntil: Long, val eligibility: E.Eligibility,
    )

    data class Review(val seal: String, val quotedDueMinor: Long, val description: String)

    fun review(
        purchase: HouseholdManualPurchaseReview, expense: FinanceEntryRecord, ref: String,
        offer: Offer, fact: ConfirmedLocal, now: Long,
    ): Review? {
        // Single-outlay profile: one payment identity for one canonical purchase key.
        if (ref != purchase.purchaseRef || fact.paymentRef != ref || fact.purchaseRef != purchase.purchaseRef ||
            offer.price.quoteId != purchase.purchaseRef || fact.principal != purchase.principal ||
            fact.generation != purchase.generation || fact.account != expense.accountId ||
            fact.currency.value != offer.price.currency || fact.amountMinor <= 0L ||
            fact.amountMinor != expense.amountMinor || fact.paidAt != expense.effectiveAtEpochMillis ||
            fact.paidAt < 0L || fact.paidAt > now || now >= fact.validUntil ||
            !current(fact.eligibility.source, now) || !current(fact.eligibility.source, fact.paidAt) ||
            !literal(fact.eligibility.scope)
        ) return null

        fun validate(at: Long) = (E.evaluate(offer.price, at, offer.immediate, offer.deferred, fact.eligibility)
            as? E.Decision.Quoted)?.quote
        val quote = validate(now) ?: return null
        if (validate(fact.paidAt)?.quotedDueMinor != quote.quotedDueMinor ||
            quote.quotedDueMinor != fact.amountMinor
        ) return null

        val window = offer.accrualWindow
        if (window != null && (offer.deferred == null || !literal(window.campaign) || window.earliestAt < fact.paidAt ||
                window.deadlineExclusive <= window.earliestAt)) return null

        val h = CanonicalHashBuilder.domain("faro.w07.local-settled-terms.v1")
            .string("purchase", purchase.purchaseRef).string("payment", ref).string("principal", purchase.principal)
            .string("target", purchase.generation.id).string("sequence", purchase.generation.sequence.toString())
            .string("account", fact.account.value).string("currency", fact.currency.value)
            .string("paid-at", fact.paidAt.toString()).string("payment-valid-until", fact.validUntil.toString())
            .string("price", offer.price.baseMinor.toString()).string("due", quote.quotedDueMinor.toString())
            .string("eligibility", fact.eligibility.scope)
        h.source("price", offer.price.source)
        h.source("eligibility", fact.eligibility.source)
        h.string("immediate-present", (offer.immediate != null).toString())
        offer.immediate?.let {
            h.string("immediate", it.amountMinor.toString()).string("immediate-scope", it.requiredScope)
            h.source("immediate", it.source)
        }
        h.string("deferred-present", (offer.deferred != null).toString())
        offer.deferred?.let {
            h.string("deferred", it.amountMinor.toString()).string("deferred-scope", it.requiredScope)
                .string("deferred-condition", it.condition)
            h.source("deferred", it.source)
        }
        // No metadata leaves the original W07 evidence format and fingerprint unchanged.
        window?.let {
            h.string("after-sale-campaign", it.campaign).string("after-sale-earliest", it.earliestAt.toString())
                .string("after-sale-deadline", it.deadlineExclusive.toString())
        }
        val message = buildString {
            append("Compra ").append(purchase.itemRef).append(": base ").append(offer.price.baseMinor)
            append(", descuento inmediato ").append(offer.immediate?.amountMinor ?: 0L)
            append(". Finance: registrar pago local ya confirmado ").append(fact.currency.value)
            append(" ").append(fact.amountMinor).append(" en ").append(fact.account.value)
            append(" (unidades menores; no se envía dinero)")
            offer.deferred?.let {
                append(". Reintegro condicionado esperado ").append(it.amountMinor)
                append(", no acreditado: ").append(it.condition)
                window?.let { period -> append(" (campaña ").append(period.campaign).append(")") }
            }
        }
        return Review(h.sha256Hex(), quote.quotedDueMinor, message)
    }

    private fun literal(s: String) = s.length in 1..160 && s.isNotBlank() && s == s.trim() &&
        s.none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(s)
    private fun current(s: E.Source, at: Long) = literal(s.reference) && s.revision >= 0L &&
        s.validFrom >= 0L && s.observedAt in 0L..at && at >= s.validFrom && at < s.validUntil
    private fun CanonicalHashBuilder.source(label: String, s: E.Source) {
        string(label + "-ref", s.reference).string(label + "-revision", s.revision.toString())
            .string(label + "-observed", s.observedAt.toString()).string(label + "-from", s.validFrom.toString())
            .string(label + "-until", s.validUntil.toString())
    }
}
