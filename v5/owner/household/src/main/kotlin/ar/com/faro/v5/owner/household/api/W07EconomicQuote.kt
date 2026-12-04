package ar.com.faro.v5.owner.household.api

/**
 * Household's W07 quote math. No auth, payment, ledger, redemption or checkout.
 * A trusted caller is responsible for acquiring current terms and scoped eligibility.
 */
object W07EconomicQuote {
    data class Source(
        val reference: String, val revision: Long, val observedAt: Long,
        val validFrom: Long, val validUntil: Long,
    )
    data class Price(val quoteId: String, val currency: String, val baseMinor: Long, val source: Source)
    data class Immediate(
        val quoteId: String, val currency: String, val amountMinor: Long,
        val requiredScope: String, val source: Source,
    )
    data class Deferred(
        val quoteId: String, val currency: String, val amountMinor: Long,
        val requiredScope: String, val condition: String, val source: Source,
    )
    // Opaque eligibility, no payment data. This value alone is not proof of authority.
    data class Eligibility(val scope: String, val source: Source)
    class Quote internal constructor(
        val price: Price, val immediate: Immediate?, val deferred: Deferred?,
        val scopedEligibility: Eligibility?, val asOf: Long, val quotedDueMinor: Long,
    )
    enum class Reason { INVALID_PRICE, STALE_TERMS, MISMATCHED_TERMS, INELIGIBLE, INVALID_BENEFIT }
    sealed interface Decision {
        data class Quoted(val quote: Quote) : Decision
        data class Denied(val reason: Reason) : Decision
    }

    fun evaluate(
        price: Price,
        asOf: Long,
        immediate: Immediate? = null,
        deferred: Deferred? = null,
        eligibility: Eligibility? = null,
    ): Decision {
        if (asOf < 0L || price.baseMinor <= 0L || !literal(price.quoteId) ||
            !currency.matches(price.currency) || !validSource(price.source))
            return Decision.Denied(Reason.INVALID_PRICE)
        if (!current(price.source, asOf)) return Decision.Denied(Reason.STALE_TERMS)

        fun eligible(scope: String): Boolean = literal(scope) && eligibility?.let {
            it.scope == scope && validSource(it.source) && current(it.source, asOf)
        } == true

        if (immediate != null) {
            if (immediate.quoteId != price.quoteId || immediate.currency != price.currency)
                return Decision.Denied(Reason.MISMATCHED_TERMS)
            if (immediate.amountMinor !in 1L..price.baseMinor || !validSource(immediate.source))
                return Decision.Denied(Reason.INVALID_BENEFIT)
            if (!current(immediate.source, asOf)) return Decision.Denied(Reason.STALE_TERMS)
            if (!eligible(immediate.requiredScope)) return Decision.Denied(Reason.INELIGIBLE)
        }
        val due = price.baseMinor - (immediate?.amountMinor ?: 0L)
        if (deferred != null) {
            if (deferred.quoteId != price.quoteId || deferred.currency != price.currency)
                return Decision.Denied(Reason.MISMATCHED_TERMS)
            if (deferred.amountMinor !in 1L..due || !literal(deferred.condition) || !validSource(deferred.source))
                return Decision.Denied(Reason.INVALID_BENEFIT)
            if (!current(deferred.source, asOf)) return Decision.Denied(Reason.STALE_TERMS)
            if (!eligible(deferred.requiredScope)) return Decision.Denied(Reason.INELIGIBLE)
        }
        return Decision.Quoted(Quote(price, immediate, deferred,
            eligibility.takeIf { immediate != null || deferred != null }, asOf, due))
    }

    private val currency = Regex("[A-Z]{3}")
    private fun literal(s: String) = s.length in 1..160 && s.isNotBlank() && s == s.trim() &&
        s.none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(s)
    private fun validSource(s: Source) = literal(s.reference) && s.revision >= 0L &&
        s.observedAt >= 0L && s.validFrom >= 0L && s.validUntil > s.validFrom
    private fun current(s: Source, now: Long) = s.observedAt <= now && now >= s.validFrom && now < s.validUntil
}
