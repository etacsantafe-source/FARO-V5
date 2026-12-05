package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/**
 * Internal, in-memory DEV owner grants. An authenticated stage host must supply
 * the two independent owners; a UI Review/receipt is not an issuer. Grants do
 * not survive a root borrow and can be used only once, even on an uncertain result.
 */
internal class RealityW06DevUndoOwnerGrants(
    private val witness: FileDevRootLease.W06UndoStageWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val selection: FileDevRootLease.W06UndoStageSelection,
    private val now: () -> Long,
    private val householdOwnerAllows: (HouseholdScope) -> Boolean,
    private val financeOwnerAllows: (FinanceScope) -> Boolean,
) {
    data class HouseholdScope(val terms: RealityW06DevUndoTransaction.Terms, val fact: RealityW06DevUndoReview.HouseholdFact)
    data class FinanceScope(val terms: RealityW06DevUndoTransaction.Terms, val fact: RealityW06DevUndoReview.FinanceFact)

    class HouseholdGrant internal constructor(val epoch: Long, val scope: HouseholdScope, val from: Long, val until: Long)
    class FinanceGrant internal constructor(val epoch: Long, val scope: FinanceScope, val from: Long, val until: Long)

    private val household = Slot<HouseholdGrant>()
    private val finance = Slot<FinanceGrant>()
    private val target = HouseholdReviewGeneration(selection.targetGeneration, selection.targetSequence)
    private var lastClock = -1L
    private var assigning = false

    private class Slot<G : Any> {
        var epoch = 0L
        var current: G? = null
        var consumed = false
        fun issue(grant: (Long) -> G): G {
            epoch = Math.addExact(epoch, 1L)
            val new = grant(epoch)
            current = new
            consumed = false
            return new
        }
        fun revoke(grant: G): Boolean {
            if (current !== grant) return false
            epoch = Math.addExact(epoch, 1L)
            current = null
            consumed = true
            return true
        }
    }

    private fun live() = witness.requireCurrentStage(gate, selection)

    private fun clock(): Long {
        live()
        val reading = now()
        check(reading >= 0L && reading >= lastClock) { "Undo grant clock regressed" }
        lastClock = reading
        return reading
    }

    private fun validTerms(terms: RealityW06DevUndoTransaction.Terms): Boolean =
        Regex("w06-undo:[0-9a-f]{64}").matches(terms.key.value) &&
            Regex("[0-9a-f]{64}").matches(terms.fingerprint.value)

    fun issueHousehold(scope: HouseholdScope, expiresAt: Long): HouseholdGrant? {
        val issued = clock()
        if (assigning || scope.fact.target != target || !validTerms(scope.terms) ||
            expiresAt <= issued || expiresAt - issued > 30_000L) return null
        val epoch = household.epoch
        if (!householdOwnerAllows(scope) || clock() >= expiresAt || household.epoch != epoch) return null
        return household.issue { HouseholdGrant(it, scope, issued, expiresAt) }
    }

    fun issueFinance(scope: FinanceScope, expiresAt: Long): FinanceGrant? {
        val issued = clock()
        if (assigning || scope.fact.target != target || !validTerms(scope.terms) ||
            expiresAt <= issued || expiresAt - issued > 30_000L) return null
        val epoch = finance.epoch
        if (!financeOwnerAllows(scope) || clock() >= expiresAt || finance.epoch != epoch) return null
        return finance.issue { FinanceGrant(it, scope, issued, expiresAt) }
    }

    fun revokeHousehold(grant: HouseholdGrant): Boolean {
        live()
        return household.revoke(grant)
    }

    fun revokeFinance(grant: FinanceGrant): Boolean {
        live()
        return finance.revoke(grant)
    }

    /**
     * The same synchronous root borrow serializes inspection, claim and use.
     * The role's owner can revoke from inside its own boundary; an old grant
     * object or restored epoch will not become current again.
     */
    fun <T> withClaims(h: HouseholdGrant, f: FinanceGrant,
                       block: (RealityW06DevUndoTransaction.Authorizations) -> T): T? {
        if (assigning || h.scope.terms != f.scope.terms || h.scope.fact.principal != f.scope.fact.principal) return null
        val issued = maxOf(h.from, f.from)
        val expires = minOf(h.until, f.until)
        fun sameHouse() = household.current === h && household.epoch == h.epoch
        fun sameFinance() = finance.current === f && finance.epoch == f.epoch
        val entered = clock()
        if (entered !in issued until expires || household.consumed || finance.consumed || !sameHouse() || !sameFinance()) return null
        assigning = true
        try {
            if (!householdOwnerAllows(h.scope) || !financeOwnerAllows(f.scope) ||
                clock() !in issued until expires || !sameHouse() || !sameFinance()) return null
            household.consumed = true
            finance.consumed = true
            var active = true
            val grantingThread = Thread.currentThread()
            val auth = RealityW06DevUndoTransaction.Authorizations(issued, expires, ::clock,
                { terms, fact ->
                    Thread.currentThread() === grantingThread && active && terms == h.scope.terms && fact == h.scope.fact &&
                        clock() in h.from until h.until && sameHouse() && householdOwnerAllows(h.scope) && sameHouse() && sameFinance()
                },
                { terms, fact ->
                    Thread.currentThread() === grantingThread && active && terms == f.scope.terms && fact == f.scope.fact &&
                        clock() in f.from until f.until && sameFinance() && financeOwnerAllows(f.scope) && sameFinance() && sameHouse()
                }, finalScopeCurrent = {
                    Thread.currentThread() === grantingThread && active && sameHouse() && sameFinance()
                })
            return try { block(auth) } finally { active = false }
        } finally {
            assigning = false
        }
    }
}
