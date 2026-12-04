package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.apply.ApplyTransactionExecution
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*

/** Internal DEV handoff. The root host must hold physical custody and both owner gates. */
internal class RealityW06Sql16ReviewedApply(
    private val reality: RealityStore,
    private val workspace: TrustedConversationApplyReviewPort,
    private val decodeCanonical: (ByteArray) -> PreparedPlanView,
    private val isSelected: (ConversationId) -> Boolean,
) {
    fun apply(
        context: ConversationPlanReviewContext, approval: RealityW06Sql16Authorization,
        afterCommitFixture: () -> Unit = {},
    ): ReviewedConversationApplyResult = applyCanonical(context, approval.fingerprint, "w06", ":purchase",
        { plan, before -> reality.applyW06Sql16Atomic(plan, approval, before) },
        { plan, receipt -> reality.hasExactW06Sql16Commit(plan, approval, receipt) }, afterCommitFixture)

    internal fun applyCanonical(
        context: ConversationPlanReviewContext, fingerprint: PlanFingerprint, prefix: String, suffix: String,
        execute: (PreparedPlanView, (ApplyAttemptIdentity) -> Boolean) -> ApplyTransactionExecution,
        verify: (PreparedPlanView, ExecutionReceipt) -> Boolean, afterCommitFixture: () -> Unit,
    ): ReviewedConversationApplyResult {
        val recovery = ReviewedConversationApplyResult.RecoveryRequired
        fun denied(code: String) = ReviewedConversationApplyResult.Denied(code)
        fun selected() = isSelected(context.conversationId)
        if (!selected()) return denied("w06_conversation_not_selected")
        val loaded = workspace.load(context) ?: return denied("w06_approval_unavailable")
        val approved = loaded.review
        if (approved.context() != context) return denied("w06_review_context_mismatch")
        if (approved.state == ConversationPlanReviewState.APPLYING ||
            approved.state == ConversationPlanReviewState.RECOVERING_UNKNOWN) return recovery
        if (approved.state != ConversationPlanReviewState.APPROVED) return denied("w06_approval_unavailable")

        val envelope = loaded.envelope()
        val plan = try { decodeCanonical(envelope.copyOf()) } catch (_: Exception) {
            return denied("w06_envelope_invalid")
        }
        val intentKey = plan.applyPlan.nodesInTopologicalOrder().firstOrNull()
            ?.preparedOperation?.idempotencyKey?.value?.takeIf { it.endsWith(suffix) }?.removeSuffix(suffix)
        if (intentKey != context.reviewId || !Regex(prefix + ":[0-9a-f]{64}").matches(context.reviewId) ||
            fingerprint != context.planFingerprint || plan.planFingerprint != context.planFingerprint)
            return denied("w06_review_intent_mismatch")

        var applying: ConversationPlanReviewSnapshot? = null
        val outcome = try {
            execute(plan) { identity ->
                val fresh = workspace.load(context)
                if (!selected() || fresh == null || fresh.review != approved || !fresh.envelope().contentEquals(envelope))
                    return@execute false
                val begun = workspace.advance(
                    ConversationPlanReviewIntent.BeginApply(context, identity), key("begin", context, identity.transactionId),
                    reality.applyAttemptLookup, reality.executionReceiptLookup,
                ) as? ConversationReviewDecision.Saved ?: return@execute false
                val start = begun.review
                if (begun.replayed || start.state != ConversationPlanReviewState.APPLYING ||
                    start.transactionId != identity.transactionId || !successor(context, start)) return@execute false
                applying = start
                val registered = workspace.load(start.context())
                selected() && registered != null && registered.review == start && registered.envelope().contentEquals(envelope)
            }
        } catch (_: Exception) { return recovery }
        val start = applying
        if (start == null) {
            val code = (outcome as? ApplyTransactionExecution.Rejected)?.code
            return if (code == null || code in setOf("w06_prior_attempt_requires_reconciliation", "w06_existing_reservation"))
                recovery else denied(code)
        }
        return try {
            if (outcome is ApplyTransactionExecution.Completed &&
                outcome.receipt.transactionId == start.transactionId && outcome.receipt.planFingerprint == start.planFingerprint &&
                verify(plan, outcome.receipt) && selected()) {
                afterCommitFixture()
                val observed = workspace.advance(
                    ConversationPlanReviewIntent.ObserveCommitted(start.context(), outcome.receipt),
                    key("commit", start.context(), outcome.receipt.transactionId),
                    reality.applyAttemptLookup, reality.executionReceiptLookup,
                ) as? ConversationReviewDecision.Saved
                val finished = observed?.review
                if (finished != null && finished.state == ConversationPlanReviewState.COMMITTED &&
                    finished.receipt == outcome.receipt && successor(start.context(), finished))
                    ReviewedConversationApplyResult.Committed(outcome.receipt, finished)
                else recovery
            } else {
                workspace.advance(
                    ConversationPlanReviewIntent.MarkRecovering(start.context()),
                    key("recover", start.context(), checkNotNull(start.transactionId)),
                    reality.applyAttemptLookup, reality.executionReceiptLookup,
                )
                recovery
            }
        } catch (_: Exception) { recovery }
    }

    /** Reconcile only an already-started exact canonical review; never reserve or execute Apply. */
    fun reconcile(
        context: ConversationPlanReviewContext,
        find: (PreparedPlanView, String, TransactionId) -> ExecutionReceipt? = reality::findHistoricalW06Sql16Commit,
    ): ReviewedConversationApplyResult {
        val recovery = ReviewedConversationApplyResult.RecoveryRequired
        return try {
            if (!isSelected(context.conversationId)) return ReviewedConversationApplyResult.Denied("w06_conversation_not_selected")
            val loaded = workspace.load(context) ?: return ReviewedConversationApplyResult.Denied("w06_recovery_context_unavailable")
            val review = loaded.review
            if (review.context() != context || review.state !in setOf(
                    ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN))
                return ReviewedConversationApplyResult.Denied("w06_recovery_not_started")
            val plan = decodeCanonical(loaded.envelope())
            if (plan.planFingerprint != context.planFingerprint) return recovery
            val receipt = find(plan, context.reviewId, review.transactionId ?: return recovery)
                ?: return recovery
            if (!isSelected(context.conversationId)) return recovery
            val observed = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt),
                key("commit", context, receipt.transactionId), reality.applyAttemptLookup, reality.executionReceiptLookup,
            ) as? ConversationReviewDecision.Saved
            val done = observed?.review ?: return recovery
            if (done.state == ConversationPlanReviewState.COMMITTED && done.receipt == receipt && successor(context, done))
                ReviewedConversationApplyResult.Committed(receipt, done)
            else recovery
        } catch (_: Exception) { recovery }
    }

    private fun successor(before: ConversationPlanReviewContext, after: ConversationPlanReviewSnapshot) =
        after.reviewId == before.reviewId && after.conversationId == before.conversationId &&
            after.authorityToken == before.authorityToken && after.planFingerprint == before.planFingerprint &&
            after.revision == Math.addExact(before.expectedRevision, 1L)

    private fun key(action: String, context: ConversationPlanReviewContext, tx: TransactionId) =
        IdempotencyKey("w06.review." + CanonicalHashBuilder.domain("faro.w06.review-transition.v1")
            .string("action", action).string("conversation", context.conversationId.value).string("review", context.reviewId)
            .string("authority", context.authorityToken).string("revision", context.expectedRevision.toString())
            .string("plan", context.planFingerprint.value).string("transaction", tx.value).sha256Hex())
}
