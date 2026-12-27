package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Only a live W06 DEV root witness can open this narrow session; no store or SQLite handle escapes. */
class RealityW06Sql16PinnedCore private constructor(
    private val store: RealityStore,
    private val requireLive: () -> Unit,
    private val clock: () -> Long,
    private val afterCommitFixture: () -> Unit,
    private val w07PaidMode: Boolean,
    private val w07FinancedMode: Boolean,
    private val beta: Boolean = false,
    private val betaWritable: Boolean = true,
    private val betaCreditMode: Boolean = false,
    private val betaAdminFence: ProductChatCommitFence? = null,
) : AutoCloseable {
    data class AccountFact(val account: FinanceAccountSnapshot, val revision: Long)
    sealed interface PolicyChange {
        data class Admit(val expectedRevokedEpoch: Long?, val expiresAt: Long) : PolicyChange
        data class Revoke(val expectedEpoch: Long) : PolicyChange
    }

    fun account(account: FinanceAccountId): AccountFact? {
        requireLive()
        val snapshot = store.financePersistence.read()
        requireLive()
        return snapshot.accounts.singleOrNull { it.accountId == account }?.let { AccountFact(it, snapshot.revision) }
    }

    fun changePolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: PolicyChange,
        hasIndependentAdminLease: () -> Boolean,
    ): Long? {
        requireLive()
        if (beta && (betaCreditMode || !betaWritable || betaAdminFence == null || !hasIndependentAdminLease())) return null
        val command = when (change) {
            is PolicyChange.Admit -> RealityW06Sql16FinancePolicyOwner.Change.Admit(change.expectedRevokedEpoch, change.expiresAt)
            is PolicyChange.Revoke -> RealityW06Sql16FinancePolicyOwner.Change.Revoke(change.expectedEpoch)
        }
        fun transition() = store.withW06FinancePolicy(account, currency, { hasIndependentAdminLease() }, clock) { it.transition(command) }
        if (!beta) return transition()
        var result: Long? = null
        checkNotNull(betaAdminFence).commitWhileCurrent {
            requireLive(); check(hasIndependentAdminLease()); result = transition()
        }
        return result
    }

    fun applyReviewed(
        context: ConversationPlanReviewContext, workspace: TrustedConversationApplyReviewPort,
        decode: (ByteArray) -> PreparedPlanView, selected: (ConversationId) -> Boolean,
        account: FinanceAccountId, currency: FinanceCurrencyCode, amountMinor: Long,
        quoteRevision: Long, financeRevision: Long,
        financeLeaseAllows: () -> Boolean,
        paidTermsSeal: String? = null,
        scheduleTermsSeal: String? = null,
        expectedBetaPolicyEpoch: Long? = null,
        householdLeaseAllows: (HouseholdManualPurchaseReview) -> Boolean,
    ): ReviewedConversationApplyResult {
        requireLive()
        if (beta && (betaCreditMode || !betaWritable || betaAdminFence != null))
            return ReviewedConversationApplyResult.Denied("beta_w06_read_or_admin_only")
        if (w07PaidMode != (paidTermsSeal != null) || w07FinancedMode != (scheduleTermsSeal != null))
            return ReviewedConversationApplyResult.Denied("dev_tender_mode_mismatch")
        if (!financeLeaseAllows()) return ReviewedConversationApplyResult.Denied("w06_finance_runtime_lease_unavailable")
        val epoch = store.withW06FinancePolicy(account, currency, { false }, clock) { it.currentEpoch() }
            ?: return ReviewedConversationApplyResult.Denied("w06_finance_policy_unavailable")
        if (beta && (!betaWritable || betaAdminFence != null || expectedBetaPolicyEpoch != epoch))
            return ReviewedConversationApplyResult.Denied("beta_w06_exact_policy_unavailable")
        val now = clock()
        val grantId = "w06:" + CanonicalHashBuilder.domain("faro.w06.pinned-grant.v1")
            .string("review", context.reviewId).string("plan", context.planFingerprint.value)
            .string("epoch", epoch.toString()).sha256Hex()
        val approval = RealityW06Sql16Authorization(context.planFingerprint, currency, amountMinor, quoteRevision,
            financeRevision, epoch, grantId, now, Math.addExact(now, if (beta) 30_000L else 5_000L), householdLeaseAllows, clock, financeLeaseAllows,
            paidTermsSeal, account.takeIf { w07FinancedMode }, scheduleTermsSeal)
        return RealityW06Sql16ReviewedApply(store, workspace, decode, selected).apply(context, approval, afterCommitFixture)
    }

    fun reconcileReviewed(
        context: ConversationPlanReviewContext, workspace: TrustedConversationApplyReviewPort,
        decode: (ByteArray) -> PreparedPlanView, selected: (ConversationId) -> Boolean,
        expectedBetaScheduleAccount: FinanceAccountId? = null,
    ): ReviewedConversationApplyResult {
        requireLive()
        if (beta && (betaCreditMode || betaWritable || w07FinancedMode != (expectedBetaScheduleAccount != null)))
            return ReviewedConversationApplyResult.Denied("beta_w06_recovery_scope")
        val reviewed = RealityW06Sql16ReviewedApply(store, workspace, decode, selected)
        return if (beta && w07FinancedMode) reviewed.reconcile(context) { plan, key, tx ->
            store.findHistoricalW06Sql16Commit(plan, key, tx, checkNotNull(expectedBetaScheduleAccount))
        } else reviewed.reconcile(context)
    }

    fun canReviewBetaPurchase(plan: PreparedPlanView, currency: FinanceCurrencyCode, revision: Long,
        account: FinanceAccountId? = null): Boolean {
        requireLive()
        return beta && !betaCreditMode && store.canReviewBetaW06Purchase(plan, currency, revision, account)
    }

    fun proveBetaCommitted(
        context: ConversationPlanReviewContext, history: TrustedCommittedConversationPlanReadPort,
        decode: (ByteArray) -> PreparedPlanView, expectedBetaScheduleAccount: FinanceAccountId? = null,
    ): ExecutionReceipt? {
        requireLive()
        if (!beta || betaCreditMode || betaWritable || w07PaidMode || w07FinancedMode != (expectedBetaScheduleAccount != null)) return null
        val loaded = history.loadCommitted(context) ?: return null
        val review = loaded.review
        val receipt = review.receipt ?: return null
        if (review.context() != context || review.state != ConversationPlanReviewState.COMMITTED ||
            review.transactionId != receipt.transactionId || receipt.planFingerprint != context.planFingerprint) return null
        val plan = decode(loaded.envelope())
        if (plan.planFingerprint != context.planFingerprint) return null
        return receipt.takeIf { store.findHistoricalW06Sql16Commit(plan, context.reviewId, receipt.transactionId, expectedBetaScheduleAccount) == it }
    }

    fun changeCreditPolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: PolicyChange, independentlyAllowed: () -> Boolean,
    ): Long? {
        requireLive()
        if (!w07PaidMode || (beta && (!betaCreditMode || !betaWritable || betaAdminFence == null || !independentlyAllowed()))) return null
        val ask = when (change) {
            is PolicyChange.Admit -> RealityW06Sql16FinancePolicyOwner.Change.Admit(change.expectedRevokedEpoch, change.expiresAt)
            is PolicyChange.Revoke -> RealityW06Sql16FinancePolicyOwner.Change.Revoke(change.expectedEpoch)
        }
        fun transition() = store.withW07CreditPolicy(account, currency, { independentlyAllowed() }, clock) { it.transition(ask) }
        if (!beta) return transition()
        var result: Long? = null
        checkNotNull(betaAdminFence).commitWhileCurrent {
            requireLive(); check(independentlyAllowed()); result = transition()
        }
        return result
    }

    fun applyCredit(
        context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext, credit: RealityW07AfterSaleCredit,
        seal: String, workspace: TrustedConversationApplyReviewPort, history: TrustedCommittedConversationPlanReadPort,
        decode: (ByteArray) -> PreparedPlanView, selected: (ConversationId) -> Boolean,
        expectedBetaPolicyEpoch: Long? = null, current: () -> Boolean,
    ): ReviewedConversationApplyResult {
        requireLive()
        fun deny(reason: String) = ReviewedConversationApplyResult.Denied(reason)
        if (!w07PaidMode || (beta && (!betaCreditMode || !betaWritable || betaAdminFence != null)) ||
            origin.conversationId != context.conversationId || !selected(context.conversationId) ||
            !current() || proveCashOrigin(origin, history, decode, seal) != credit.original) return deny("w07_credit_origin")
        val source = history.loadCommitted(origin) ?: return deny("w07_credit_origin")
        val plan = decode(source.envelope())
        val epoch = store.withW07CreditPolicy(credit.scope.account, credit.scope.currency, { false }, clock) { it.currentEpoch() }
            ?: return deny("w07_credit_policy_unavailable")
        if (beta && expectedBetaPolicyEpoch != epoch) return deny("beta_w07_exact_credit_policy_unavailable")
        val now = clock()
        return RealityW06Sql16ReviewedApply(store, workspace, decode, selected).applyCanonical(context, context.planFingerprint,
            "w07-credit", ":credit",
            { approved, before -> store.applyW07Credit(approved, credit, plan, origin.reviewId, epoch, now, clock, current, before) },
            { approved, receipt -> store.findW07Credit(approved, context.reviewId, receipt.transactionId, plan, origin.reviewId,
                credit.original) == receipt }, afterCommitFixture)
    }

    fun reconcileCredit(
        context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext,
        workspace: TrustedConversationApplyReviewPort, history: TrustedCommittedConversationPlanReadPort,
        decode: (ByteArray) -> PreparedPlanView, selected: (ConversationId) -> Boolean,
    ): ReviewedConversationApplyResult {
        requireLive()
        fun deny() = ReviewedConversationApplyResult.Denied("w07_credit_origin")
        if (!w07PaidMode || (beta && (!betaCreditMode || betaWritable)) || origin.conversationId != context.conversationId || !selected(context.conversationId)) return deny()
        val source = history.loadCommitted(origin) ?: return deny()
        val original = source.review.receipt ?: return deny()
        if (source.review.context() != origin || source.review.state != ConversationPlanReviewState.COMMITTED) return deny()
        val p = try { decode(source.envelope()) } catch (_: Exception) { return deny() }
        if (p.planFingerprint != original.planFingerprint ||
            p.applyPlan.nodesInTopologicalOrder().firstOrNull()?.preparedOperation?.dependencyStamps?.asCanonicalList()
                ?.none { it.authorityBoundary.value == "w07-paid-terms" && it.dependencyKey.value == origin.reviewId + ":settled" } != false ||
            store.findHistoricalW06Sql16Commit(p, origin.reviewId, original.transactionId) != original) return deny()
        return RealityW06Sql16ReviewedApply(store, workspace, decode, selected).reconcile(context) { plan, key, tx ->
            store.findW07Credit(plan, key, tx, p, origin.reviewId, original)
        }
    }

    /** Read-only origin proof from an exact COMMITTED paid Review and its two durable Reality rows. */
    fun proveW07CashOrigin(
        context: ConversationPlanReviewContext,
        history: TrustedCommittedConversationPlanReadPort,
        decode: (ByteArray) -> PreparedPlanView,
        expectedTermsSeal: String,
    ): ExecutionReceipt? {
        requireLive()
        if (beta && betaWritable) return null
        return proveCashOrigin(context, history, decode, expectedTermsSeal)
    }

    fun canReviewBetaCredit(credit: RealityW07AfterSaleCredit): Boolean {
        requireLive()
        return beta && betaCreditMode && !betaWritable && store.canReviewBetaW07Credit(credit)
    }

    fun proveBetaCreditCommitted(
        context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext,
        credit: RealityW07AfterSaleCredit, seal: String, history: TrustedCommittedConversationPlanReadPort,
        creditHistory: TrustedCommittedConversationPlanReadPort, decode: (ByteArray) -> PreparedPlanView,
    ): ExecutionReceipt? {
        requireLive()
        if (!beta || !betaCreditMode || betaWritable || context.conversationId != origin.conversationId ||
            proveCashOrigin(origin, history, decode, seal) != credit.original) return null
        val source = history.loadCommitted(origin) ?: return null
        val loaded = creditHistory.loadCommitted(context) ?: return null
        val review = loaded.review
        val receipt = review.receipt ?: return null
        if (review.context() != context || review.state != ConversationPlanReviewState.COMMITTED ||
            review.transactionId != receipt.transactionId || receipt.planFingerprint != context.planFingerprint ||
            context.reviewId != credit.key) return null
        val plan = decode(loaded.envelope())
        if (plan.planFingerprint != context.planFingerprint) return null
        return receipt.takeIf { store.findW07Credit(plan, context.reviewId, receipt.transactionId,
            decode(source.envelope()), origin.reviewId, credit.original) == it }
    }

    private fun proveCashOrigin(
        context: ConversationPlanReviewContext, history: TrustedCommittedConversationPlanReadPort,
        decode: (ByteArray) -> PreparedPlanView, expectedTermsSeal: String,
    ): ExecutionReceipt? {
        requireLive()
        if (!w07PaidMode || !Regex("[0-9a-f]{64}").matches(expectedTermsSeal)) return null
        val proof = history.loadCommitted(context) ?: return null
        val review = proof.review
        val receipt = review.receipt ?: return null
        if (review.context() != context || review.state != ConversationPlanReviewState.COMMITTED ||
            review.transactionId != receipt.transactionId || receipt.planFingerprint != context.planFingerprint) return null
        val plan = try { decode(proof.envelope()) } catch (_: Exception) { return null }
        if (plan.planFingerprint != receipt.planFingerprint) return null
        val first = plan.applyPlan.nodesInTopologicalOrder().firstOrNull() ?: return null
        val required = DependencyStamp(AuthorityBoundaryId("w07-paid-terms"), DependencyKey(context.reviewId + ":settled"),
            DependencyStampValue(expectedTermsSeal))
        if (first.nodeId.value != "w06.purchase" || required !in first.preparedOperation.dependencyStamps.asCanonicalList()) return null
        val found = store.findHistoricalW06Sql16Commit(plan, context.reviewId, receipt.transactionId)
        requireLive()
        return receipt.takeIf { found == it }
    }

    override fun close() = store.close()

    companion object {
        fun openBeta(
            witness: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: HouseholdReviewGeneration, principal: String, clock: () -> Long,
            current: () -> Unit, quarantine: (Throwable) -> Unit,
            reservationFence: ProductChatCommitFence? = null, commitFence: ProductChatCommitFence? = null,
            adminFence: ProductChatCommitFence? = null,
            beforeFinanceFixture: () -> Unit = {}, beforeCommitFixture: () -> Unit = {},
            afterCommitFixture: () -> Unit = {},
            w07PaidMode: Boolean = false, w07FinancedMode: Boolean = false, betaCreditMode: Boolean = false,
        ): RealityW06Sql16PinnedCore {
            check(!w07PaidMode || !w07FinancedMode)
            check(!betaCreditMode || (w07PaidMode && !w07FinancedMode))
            check((reservationFence == null) == (commitFence == null))
            check(adminFence == null || (commitFence == null && (!w07PaidMode || betaCreditMode)))
            check(principal.matches(Regex("[0-9a-f]{64}")))
            val file = witness.requireRealityFile(gate, generation.id, generation.sequence)
            fun requireLive() {
                current()
                check(witness.requireRealityFile(gate, generation.id, generation.sequence) == file)
                current()
            }
            val writable = commitFence != null || adminFence != null
            // An administrative session opens Reality writable but cannot reserve an Apply.
            val reservation = reservationFence ?: adminFence
            val commit = commitFence ?: adminFence
            requireLive()
            val store = RealityStore(file.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { requireLive(); true },
                w06AtomicDev = RealityW06Sql16AtomicAdmission(generation, principal, { requireLive(); true },
                    historicalSeal = true, beforeCommitFixture = beforeCommitFixture, quarantine = quarantine,
                    financedMode = w07FinancedMode, beta = true, betaCreditMode = betaCreditMode, writable = writable, betaReservationFence = reservation,
                    betaCommitFence = commit, beforeFinanceFixture = beforeFinanceFixture),
                receiptClockEpochMillis = clock)
            return try {
                val health = store.maintenance.inspect()
                check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                requireLive()
                RealityW06Sql16PinnedCore(store, ::requireLive, clock, afterCommitFixture, w07PaidMode, w07FinancedMode,
                    beta = true, betaWritable = writable, betaCreditMode = betaCreditMode, betaAdminFence = adminFence)
            } catch (failure: Throwable) {
                failure.suppressResourceClose(store)
                throw failure
            }
        }

        fun open(
            witness: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: HouseholdReviewGeneration, principal: String, clock: () -> Long,
            quarantine: (Throwable) -> Unit,
            beforeCommitFixture: () -> Unit = {},
            afterCommitFixture: () -> Unit = {},
            w07PaidMode: Boolean = false,
            w07FinancedMode: Boolean = false,
        ): RealityW06Sql16PinnedCore {
            require(!(w07PaidMode && w07FinancedMode))
            val file = witness.requireRealityFile(gate, generation.id, generation.sequence)
            fun requireLive() { check(witness.requireRealityFile(gate, generation.id, generation.sequence) == file) }
            val store = RealityStore(file.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { requireLive(); true },
                w06AtomicDev = RealityW06Sql16AtomicAdmission(generation, principal, { requireLive(); true },
                    historicalSeal = true, beforeCommitFixture = beforeCommitFixture, quarantine = quarantine, financedMode = w07FinancedMode),
                receiptClockEpochMillis = clock)
            return try {
                val health = store.maintenance.inspect()
                check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                requireLive()
                RealityW06Sql16PinnedCore(store, ::requireLive, clock, afterCommitFixture, w07PaidMode, w07FinancedMode)
            } catch (failure: Throwable) {
                failure.suppressResourceClose(store)
                throw failure
            }
        }
    }
}
