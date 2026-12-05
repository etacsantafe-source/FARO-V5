package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Source
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Price
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Immediate
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Deferred
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Eligibility
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Decision
import ar.com.faro.v5.owner.household.api.W07EconomicQuote.Reason
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class W07EconomicQuoteTest {
    private val priceSource = Source("price:1", 2L, 10L, 10L, 100L)
    private val promoSource = Source("offer:1", 4L, 10L, 12L, 90L)
    private val price = Price("quote-1", "ARS", 100_000L, priceSource)
    private val immediate = Immediate("quote-1", "ARS", 20_000L, "scope:1", promoSource)
    private val deferred = Deferred("quote-1", "ARS", 20_000L, "scope:1", "subject-to-accreditation",
        promoSource.copy(reference = "benefit:1"))
    private val eligibility = Eligibility("scope:1", promoSource.copy(reference = "owner:proof"))

    @Test fun immediateDiscountReducesOnlyQuotedDueAndRetainsFacts() {
        val result = W07EconomicQuote.evaluate(price, 20L, immediate, eligibility = eligibility) as Decision.Quoted
        assertEquals(80_000L, result.quote.quotedDueMinor)
        assertEquals(price, result.quote.price)
        assertEquals(immediate, result.quote.immediate)
        assertEquals(eligibility, result.quote.scopedEligibility)
        assertEquals(20L, result.quote.asOf)
        assertNull(result.quote.deferred)
    }

    @Test fun deferredBenefitIsSeparateAndDoesNotReduceQuotedDue() {
        val result = W07EconomicQuote.evaluate(price, 20L, deferred = deferred, eligibility = eligibility) as Decision.Quoted
        assertEquals(100_000L, result.quote.quotedDueMinor)
        assertEquals(deferred, result.quote.deferred)
        assertNull(result.quote.immediate)
        val both = W07EconomicQuote.evaluate(price, 20L, immediate, deferred, eligibility) as Decision.Quoted
        assertEquals(80_000L, both.quote.quotedDueMinor)
        assertEquals(deferred, both.quote.deferred)
    }

    @Test fun staleTermsAndIneligibleInstrumentDeny() {
        val stale = Decision.Denied(Reason.STALE_TERMS)
        val denied = Decision.Denied(Reason.INELIGIBLE)
        for (time in listOf(11L, 90L)) assertEquals(stale,
            W07EconomicQuote.evaluate(price, time, immediate, eligibility = eligibility))
        assertEquals(stale, W07EconomicQuote.evaluate(price, 20L,
            immediate.copy(source = promoSource.copy(observedAt = 21L)), eligibility = eligibility))
        assertInstanceOf(Decision.Quoted::class.java,
            W07EconomicQuote.evaluate(price, 12L, immediate, eligibility = eligibility))
        assertEquals(denied, W07EconomicQuote.evaluate(price, 20L, immediate))
        assertEquals(denied, W07EconomicQuote.evaluate(price, 20L, immediate,
            eligibility = eligibility.copy(scope = "different")))
        assertEquals(denied, W07EconomicQuote.evaluate(price, 20L, immediate,
            eligibility = eligibility.copy(source = promoSource.copy(validUntil = 20L))))
    }

    @Test fun incompatibleAmountsCurrencyIdentityAndSourcesFailClosed() {
        val invalid = Decision.Denied(Reason.INVALID_BENEFIT)
        val mismatch = Decision.Denied(Reason.MISMATCHED_TERMS)
        assertEquals(mismatch, W07EconomicQuote.evaluate(price, 20L, immediate.copy(currency = "USD"), eligibility = eligibility))
        assertEquals(mismatch, W07EconomicQuote.evaluate(price, 20L, immediate.copy(quoteId = "other"), eligibility = eligibility))
        assertEquals(invalid, W07EconomicQuote.evaluate(price, 20L, immediate.copy(amountMinor = Long.MAX_VALUE), eligibility = eligibility))
        assertEquals(invalid, W07EconomicQuote.evaluate(price, 20L, immediate,
            deferred.copy(amountMinor = 90_000L), eligibility))
        assertEquals(invalid, W07EconomicQuote.evaluate(price, 20L,
            deferred = deferred.copy(condition = " "), eligibility = eligibility))
        assertEquals(Decision.Denied(Reason.INVALID_PRICE),
            W07EconomicQuote.evaluate(price.copy(source = priceSource.copy(reference = "")), 20L))
        val large = W07EconomicQuote.evaluate(price.copy(baseMinor = Long.MAX_VALUE), 20L,
            immediate.copy(amountMinor = 1L), eligibility = eligibility) as Decision.Quoted
        assertEquals(Long.MAX_VALUE - 1L, large.quote.quotedDueMinor)
    }
}
