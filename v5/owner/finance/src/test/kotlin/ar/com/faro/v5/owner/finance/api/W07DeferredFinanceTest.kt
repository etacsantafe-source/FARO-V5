package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.ReceiptId
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class W07DeferredFinanceTest {
    private val scope = D.Scope("actor", "stage", 2L, FinanceAccountId.of("local-account"), FinanceCurrencyCode.of("ARS"))
    private val purchase = D.Purchase(scope, "purchase-1")
    private val observed = D.Observation("finance-offer", 3L, 20L)
    private val financing = D.Financing(purchase, 120_000L, 3, observed,
        YearMonth.of(2026,12), YearMonth.of(2027,1), 90L)
    private val origin = D.PaidOrigin(purchase, ReceiptId("receipt-original"), 100_000L, 20L)
    private val expected = D.Benefit(origin, "campaign", "requiere acreditación", 20_000L, 40L, 100L)
    private val accredited = D.Accreditation(origin, "campaign", 20_000L, 50L, D.Observation("credit-local", 1L, 51L))

    @Test fun principalBecomesOneExactFutureScheduleNotAnExpense() {
        val planned = checkNotNull(D.plan(financing, scope, 30L))
        val again = checkNotNull(D.plan(financing, scope, 70L))
        assertEquals(planned, again)
        assertEquals(120_000L, planned.totalMinor)
        assertEquals(40_000L, planned.installments.installmentMinor)
        assertEquals(3, planned.installments.totalCount)
        assertEquals(FinanceScheduleRecurrence.MONTHLY, planned.installments.recurrence)
        assertEquals(YearMonth.of(2027,1), planned.installments.startPeriod)
        assertEquals(observed, planned.proof)
    }

    @Test fun financingRejectsPartialTermsStaleOfferAndChangedScope() {
        assertNull(D.plan(financing.copy(totalMinor=120_001L), scope, 30L))
        assertNull(D.plan(financing.copy(installments=1), scope, 30L))
        assertNull(D.plan(financing, scope, 90L))
        assertNull(D.plan(financing.copy(firstDuePeriod=financing.acceptedPeriod), scope, 30L))
        assertNull(D.plan(financing.copy(firstDuePeriod=YearMonth.of(9999,12)), scope, 30L))
        assertNull(D.plan(financing, scope.copy(sequence=3L), 30L))
    }

    @Test fun expectedBenefitRemainsConditionalNotAnAccreditation() {
        val assessment = D.benefit(expected, scope, 60L) as D.BenefitAssessment.Expected
        assertEquals(20_000L, assessment.benefit.expectedMinor)
        assertEquals(100_000L, assessment.benefit.origin.paidMinor)
        assertEquals(D.BenefitAssessment.Denied, D.benefit(expected, scope, 100L))
    }

    @Test fun actualLinkedAccreditationHasStableCandidateKeyAcrossObservations() {
        val first = D.benefit(expected, scope, 60L, accredited) as D.BenefitAssessment.AccreditedCandidate
        val later = D.benefit(expected, scope, 350L,
            accredited.copy(evidence=accredited.evidence.copy(revision=2L, at=300L))) as D.BenefitAssessment.AccreditedCandidate
        assertEquals(first.key, later.key)
        assertEquals(20_000L, first.fact.amountMinor)
        assertEquals(origin.receipt, first.fact.origin.receipt)
        assertEquals(100_000L, later.fact.origin.paidMinor)
    }

    @Test fun unverifiableOrOutOfWindowAccreditationsAreDenied() {
        val denied = D.BenefitAssessment.Denied
        assertEquals(denied, D.benefit(expected, scope, 60L, accredited.copy(amountMinor=20_001L)))
        assertEquals(denied, D.benefit(expected, scope, 60L, accredited.copy(receivedAt=39L)))
        assertEquals(denied, D.benefit(expected, scope, 60L, accredited.copy(evidence=accredited.evidence.copy(at=61L))))
        assertEquals(denied, D.benefit(expected, scope, 60L, accredited.copy(campaign="another")))
        assertEquals(denied, D.benefit(expected, scope, 60L, accredited.copy(origin=origin.copy(receipt=ReceiptId("receipt-other")))))
    }

    @Test fun reversalRequiresCurrentNoCreditFactAndCannotOverwriteReceipt() {
        val ret = D.ReturnFact(origin, 100_000L, 60L, D.Observation("return-local", 1L, 61L))
        val noCredit = D.CreditHistory.VerifiedNone(origin, D.Observation("finance-history", 4L, 62L))
        val candidate = checkNotNull(D.reversal(ret, noCredit, scope, 65L))
        assertEquals(origin.receipt, candidate.fact.origin.receipt)
        assertEquals(candidate.key, D.reversal(ret, noCredit, scope, 75L)?.key)
        assertNull(D.reversal(ret, D.CreditHistory.Unknown, scope, 65L))
        assertNull(D.reversal(ret, D.CreditHistory.LinkedCredit(origin, ReceiptId("credit-receipt")), scope, 65L))
        assertNull(D.reversal(ret, noCredit.copy(checked=noCredit.checked.copy(at=59L)), scope, 65L))
        assertNull(D.reversal(ret.copy(returnedMinor=90_000L), noCredit, scope, 65L))
        assertNull(D.reversal(ret.copy(evidence=ret.evidence.copy(source=origin.receipt.value)), noCredit, scope, 65L))
    }
}
