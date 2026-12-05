package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.apply.ApplyTransactionExecution
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease

/**
 * Internal DEV Review bridge. Its caller owns the staged Workspace and both
 * owner leases; this host neither selects it globally nor issues any grant.
 */
internal class RealityW06DevUndoReviewedHost(
    private val witness: FileDevRootLease.W06UndoStageWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val selection: FileDevRootLease.W06UndoStageSelection,
    private val workspace: TrustedConversationApplyReviewPort,
    private val catalog: OperationContractLookupPort,
    private val decode: (ByteArray) -> PreparedPlanView,
    private val selected: (ConversationId) -> Boolean,
) {
    data class Source(
        val principal: String, val review: ConversationPlanReviewSnapshot, val envelope: ByteArray,
        val cashReturn: RealityW07CashReturn? = null,
    )

    fun apply(
        source: Source, context: ConversationPlanReviewContext, auth: RealityW06DevUndoTransaction.Authorizations,
        afterHouseholdFixture: () -> Unit = {}, afterCommitFixture: () -> Unit = {},
        beforeCommitFixture: () -> Unit = {}, afterSqlCommitFixture: () -> Unit = {},
    ): ReviewedConversationApplyResult {
        val recovery = ReviewedConversationApplyResult.RecoveryRequired
        return try {
            if (!current(context)) return denied("w06_undo_conversation_not_selected")
            val approved = workspace.load(context) ?: return denied("w06_undo_approval_missing")
            if (approved.review.context() != context) return denied("w06_undo_review_mismatch")
            if (approved.review.state in startedStates) return recovery
            if (approved.review.state != ConversationPlanReviewState.APPROVED) return denied("w06_undo_approval_missing")
            val envelope = approved.envelope()
            var start: ConversationPlanReviewSnapshot? = null
            val result = RealityW06DevUndoTransaction.execute(witness, gate, selection,
                candidate(source, approved.review, envelope), catalog, decode, auth,
                afterHouseholdFixture = afterHouseholdFixture,
                beforeCommitFixture = beforeCommitFixture, afterSqlCommitFixture = afterSqlCommitFixture,
                onPrepared = begin@{ attempt, attempts, receipts ->
                    if (!current(context)) return@begin false
                    val reload = workspace.load(context) ?: return@begin false
                    if (reload.review != approved.review || !reload.envelope().contentEquals(envelope)) return@begin false
                    val saved = workspace.advance(
                        ConversationPlanReviewIntent.BeginApply(context, attempt),
                        key("begin", context, attempt.transactionId), attempts, receipts,
                    ) as? ConversationReviewDecision.Saved ?: return@begin false
                    val applying = saved.review
                    if (saved.replayed || applying.state != ConversationPlanReviewState.APPLYING ||
                        applying.transactionId != attempt.transactionId || !successor(context, applying)) return@begin false
                    start = applying
                    val entered = workspace.load(applying.context())
                    current(applying.context()) && entered != null && entered.review == applying &&
                        entered.envelope().contentEquals(envelope)
                })
            val applying = start
            if (applying == null) {
                val code = (result as? ApplyTransactionExecution.Rejected)?.code
                return if (code != null) denied(code) else recovery
            }
            if (result is ApplyTransactionExecution.Completed) {
                afterCommitFixture()
                observe(source, applying.context(), result.receipt)
            } else observe(source, applying.context(), null)
        } catch (_: Exception) {
            recovery
        }
    }

    /** Observe only; no current grant required and never launches a new attempt. */
    fun reconcile(source: Source, context: ConversationPlanReviewContext): ReviewedConversationApplyResult =
        try { observe(source, context, null) } catch (_: Exception) { ReviewedConversationApplyResult.RecoveryRequired }

    private fun observe(source: Source, context: ConversationPlanReviewContext,
                        reported: ExecutionReceipt?): ReviewedConversationApplyResult {
        val recovery = ReviewedConversationApplyResult.RecoveryRequired
        if (!current(context)) return denied("w06_undo_conversation_not_selected")
        val loaded = workspace.load(context) ?: return denied("w06_undo_recovery_context_missing")
        if (loaded.review.context() != context || loaded.review.state !in startedStates)
            return denied("w06_undo_recovery_not_started")
        val envelope = loaded.envelope()
        val proof = RealityW06DevUndoTransaction.inspectStarted(witness, gate, selection,
            candidate(source, loaded.review, envelope), catalog, decode) ?: return recovery
        val fresh = workspace.load(context)
        if (!current(context) || fresh == null || fresh.review != loaded.review ||
            !fresh.envelope().contentEquals(envelope)) return recovery
        val attempt = proof.attempt
        val attempts = ApplyAttemptLookupPort { if (it == attempt.transactionId) attempt else null }
        val receipt = proof.receipt
        val receipts = ExecutionReceiptLookupPort { if (it == attempt.transactionId) receipt else null }
        if (receipt == null) {
            if (reported == null && attempt.state == ApplyAttemptJournalState.PREPARED &&
                loaded.review.state == ConversationPlanReviewState.APPLYING) {
                workspace.advance(ConversationPlanReviewIntent.MarkRecovering(context),
                    key("unknown", context, attempt.transactionId), attempts, receipts)
            }
            return recovery
        }
        if (reported != null && reported != receipt) return recovery
        val saved = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt),
            key("commit", context, receipt.transactionId), attempts, receipts) as? ConversationReviewDecision.Saved ?: return recovery
        val done = saved.review
        return if (done.state == ConversationPlanReviewState.COMMITTED && done.receipt == receipt && successor(context, done))
            ReviewedConversationApplyResult.Committed(receipt, done) else recovery
    }

    private fun current(context: ConversationPlanReviewContext): Boolean {
        witness.requireCurrentStage(gate, selection)
        return selected(context.conversationId)
    }

    private fun candidate(source: Source, undo: ConversationPlanReviewSnapshot, envelope: ByteArray) =
        RealityW06DevUndoTransaction.Candidate(source.principal, source.review, source.envelope, undo, envelope, source.cashReturn)

    private fun successor(before: ConversationPlanReviewContext, after: ConversationPlanReviewSnapshot): Boolean =
        after.context() == before.copy(expectedRevision = Math.addExact(before.expectedRevision, 1L))

    private fun key(action: String, context: ConversationPlanReviewContext, tx: TransactionId) =
        IdempotencyKey("w06.undo.transition:" + CanonicalHashBuilder.domain("faro.w06.undo.review-transition.v1")
            .string("action", action).string("conversation", context.conversationId.value).string("review", context.reviewId)
            .string("authority", context.authorityToken).string("revision", context.expectedRevision.toString())
            .string("fingerprint", context.planFingerprint.value).string("transaction", tx.value).sha256Hex())

    private fun denied(code: String) = ReviewedConversationApplyResult.Denied(code)

    private companion object {
        val startedStates = setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)
    }
}
