package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.ReceiptId
import java.time.YearMonth

/**
 * Finance terms and candidate identities for W07 DEV. These values neither authorize
 * a mutation nor prove that the caller actually consulted the owner or the ledger.
 */
object W07DeferredFinance {
    data class Scope(
        val principal: String, val generation: String, val sequence: Long,
        val account: FinanceAccountId, val currency: FinanceCurrencyCode,
    )
    data class Purchase(val scope: Scope, val reference: String)
    data class Observation(val source: String, val revision: Long, val at: Long)
    data class Financing(
        val purchase: Purchase, val totalMinor: Long, val installments: Int, val financingObserved: Observation,
        val acceptedPeriod: YearMonth, val firstDuePeriod: YearMonth, val expiresAt: Long,
    )
    data class PlannedInstallments(
        val totalMinor: Long, val installments: FinanceCommitmentCreate.Schedule, val proof: Observation,
    )
    data class PaidOrigin(val purchase: Purchase, val receipt: ReceiptId, val paidMinor: Long, val paidAt: Long)
    data class Benefit(
        val origin: PaidOrigin, val campaign: String, val condition: String, val expectedMinor: Long,
        val earliestAt: Long, val deadlineExclusive: Long,
    )
    data class Accreditation(
        val origin: PaidOrigin, val campaign: String, val amountMinor: Long, val receivedAt: Long,
        val evidence: Observation,
    )
    sealed interface BenefitAssessment {
        data object Denied : BenefitAssessment
        data class Expected(val benefit: Benefit) : BenefitAssessment
        data class AccreditedCandidate(val key: String, val fact: Accreditation) : BenefitAssessment
    }

    sealed interface CreditHistory {
        data object Unknown : CreditHistory
        data class VerifiedNone(val origin: PaidOrigin, val checked: Observation) : CreditHistory
        data class LinkedCredit(val origin: PaidOrigin, val receipt: ReceiptId) : CreditHistory
    }
    data class ReturnFact(
        val origin: PaidOrigin, val returnedMinor: Long, val returnedAt: Long, val evidence: Observation,
    )
    data class ReversalCandidate(val key: String, val fact: ReturnFact, val noCreditEvidence: Observation)

    fun plan(terms: Financing, current: Scope, now: Long): PlannedInstallments? {
        if (!valid(terms.purchase, current) || !known(terms.financingObserved, now) ||
            now >= terms.expiresAt || terms.totalMinor <= 0L || terms.installments !in 2..120 ||
            terms.totalMinor % terms.installments != 0L ||
            terms.acceptedPeriod.year !in 1..9999 || terms.firstDuePeriod.year !in 1..9999 ||
            terms.firstDuePeriod <= terms.acceptedPeriod ||
            terms.firstDuePeriod.plusMonths(terms.installments - 1L).year > 9999
        ) return null
        val key = id("w07-installments", terms.purchase)
        val schedule = FinanceCommitmentCreate.Schedule(
            FinanceCommitmentId(key), null, current.currency, terms.totalMinor / terms.installments,
            terms.firstDuePeriod, FinanceScheduleRecurrence.MONTHLY, terms.installments, terms.financingObserved.at,
        )
        return PlannedInstallments(terms.totalMinor, schedule, terms.financingObserved)
    }

    fun benefit(term: Benefit, current: Scope, now: Long, accreditation: Accreditation? = null): BenefitAssessment {
        val origin = term.origin
        if (!valid(origin, current, now) || !literal(term.campaign) || !literal(term.condition) ||
            term.expectedMinor !in 1L..origin.paidMinor || term.earliestAt < origin.paidAt ||
            term.deadlineExclusive <= term.earliestAt
        ) return BenefitAssessment.Denied
        if (accreditation == null) return if (now < term.deadlineExclusive) BenefitAssessment.Expected(term)
            else BenefitAssessment.Denied
        if (accreditation.origin != origin || accreditation.campaign != term.campaign ||
            accreditation.amountMinor != term.expectedMinor ||
            accreditation.receivedAt !in term.earliestAt until term.deadlineExclusive ||
            !known(accreditation.evidence, now) || accreditation.evidence.at < accreditation.receivedAt ||
            accreditation.evidence.source == origin.receipt.value
        ) return BenefitAssessment.Denied
        return BenefitAssessment.AccreditedCandidate(id("w07-credit", origin.purchase, origin.receipt), accreditation)
    }

    /** Never cancels or edits an original. Only a candidate for the no-linked-credit profile. */
    fun reversal(fact: ReturnFact, history: CreditHistory, current: Scope, now: Long): ReversalCandidate? {
        val none = history as? CreditHistory.VerifiedNone ?: return null
        val origin = fact.origin
        if (!valid(origin, current, now) || none.origin != origin || !known(none.checked, now) ||
            !known(fact.evidence, now) || fact.returnedAt <= origin.paidAt || fact.returnedAt > fact.evidence.at ||
            none.checked.at < fact.returnedAt || fact.returnedMinor != origin.paidMinor ||
            fact.evidence.source == origin.receipt.value
        ) return null
        return ReversalCandidate(id("w07-reversal", origin.purchase, origin.receipt), fact, none.checked)
    }

    private fun id(tag: String, purchase: Purchase, receipt: ReceiptId? = null): String =
        tag + ":" + CanonicalHashBuilder.domain("faro." + tag + ".v1")
            .string("principal", purchase.scope.principal).string("generation", purchase.scope.generation)
            .string("sequence", purchase.scope.sequence.toString()).string("purchase", purchase.reference)
            .string("receipt", receipt?.value.orEmpty()).sha256Hex()

    private fun valid(origin: PaidOrigin, current: Scope, now: Long) =
        valid(origin.purchase, current) && literal(origin.receipt.value) && origin.paidMinor > 0L && origin.paidAt in 0L..now

    private fun valid(purchase: Purchase, current: Scope) =
        purchase.scope == current && literal(purchase.reference) && literal(current.principal) &&
            literal(current.generation) && current.sequence > 0L

    private fun known(o: Observation, now: Long) = literal(o.source) && o.revision >= 0L && o.at in 0L..now
    private fun literal(x: String) = x.length in 1..160 && x.isNotBlank() && x == x.trim() &&
        x.none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(x)
}
