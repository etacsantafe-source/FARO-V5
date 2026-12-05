package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Scoped DEV composition; this never mounts in a productive graph or selects a generation. */
class RealityW06DevUndoAuthenticatedSession(
    private val witness: FileDevRootLease.W06UndoStageWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val selection: FileDevRootLease.W06UndoStageSelection,
    private val workspace: TrustedConversationApplyReviewPort,
    private val history: TrustedCommittedConversationPlanReadPort,
    private val catalog: OperationContractLookupPort,
    private val decode: (ByteArray) -> PreparedPlanView,
    private val isSelected: (ConversationId) -> Boolean,
    private val archiveSha256: String,
    private val manifestSha256: String,
    private val readySha256: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    class OriginHandle internal constructor(
        internal val session: Any, internal val source: RealityW06DevUndoReviewedHost.Source,
        internal val returnReader: (() -> RealityW07CashReturn?)? = null,
    )
    data class Draft(val key: IdempotencyKey, val nodes: List<ApplyPlanNode>, val summary: String)
    data class HouseholdPermission(val receipt: ExecutionReceipt, val fingerprint: PlanFingerprint,
        val target: HouseholdReviewGeneration, val principal: String, val purchaseRef: String, val revision: Long)
    data class FinancePermission(val receipt: ExecutionReceipt, val fingerprint: PlanFingerprint,
        val target: HouseholdReviewGeneration, val principal: String, val expenseId: String, val accountId: String,
        val currency: String, val amountMinor: Long, val revision: Long)
    data class OwnerChecks(val household: (HouseholdPermission) -> Boolean, val finance: (FinancePermission) -> Boolean)
    data class Projection(val purchaseRef: String, val purchaseVoided: Boolean, val expenseId: String, val accountId: String,
        val currency: String, val reversedMinor: Long, val netExpenseMinor: Long,
        val originalReceipt: ReceiptId, val undoReceipt: ReceiptId)
    sealed interface Result {
        data class Committed(val receipt: ExecutionReceipt, val review: ConversationPlanReviewSnapshot, val projection: Projection) : Result
        data class Denied(val code: String) : Result
        data object RecoveryRequired : Result
    }

    private val source = HouseholdReviewGeneration(selection.sourceGeneration, selection.sourceSequence)
    private val target = HouseholdReviewGeneration(selection.targetGeneration, selection.targetSequence)
    private val session = Any()
    private val builder = RealityW06DevUndoReview(catalog)

    /** Verify first; only then can this root's Workspace reflect the source COMMIT. */
    fun observeOriginal(principal: String, context: ConversationPlanReviewContext): OriginHandle? =
        observeSource(principal, context, null)

    /** DEV-only returned-money proof is read independently from Finance, not supplied by the Review. */
    fun observeReturnedCash(principal: String, context: ConversationPlanReviewContext,
                            readReturn: () -> RealityW07CashReturn?): OriginHandle? =
        observeSource(principal, context, readReturn)

    private fun observeSource(principal: String, context: ConversationPlanReviewContext,
                              readReturn: (() -> RealityW07CashReturn?)?): OriginHandle? {
        if (!current(context.conversationId)) return null
        val returned = readReturn?.let { it() ?: return null }
        val prior = history.loadCommitted(context)
        if (prior != null) {
            if (prior.review.context() != context) return null
            val loaded = RealityW06DevUndoReviewedHost.Source(principal, prior.review, prior.envelope(), returned)
            return OriginHandle(session, loaded, readReturn).takeIf { inspectFacts(it) != null }
        }
        val pending = workspace.load(context) ?: return null
        val old = pending.review
        if (old.context() != context || old.state !in setOf(
                ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)) return null
        val tx = old.transactionId ?: return null
        val envelope = pending.envelope()
        val receipt = database { db ->
            val exact = db.prepare("""
                SELECT r.receipt_id FROM execution_receipt r
                JOIN apply_attempt a ON a.transaction_id=r.transaction_id AND a.plan_fingerprint=r.plan_fingerprint
                WHERE r.transaction_id=? AND r.plan_fingerprint=? AND a.state='COMMITTED'
            """.trimIndent()).use { st ->
                st.bindText(1, tx.value); st.bindText(2, old.planFingerprint.value)
                if (!st.step()) null else ReceiptId(st.getText(0)).also { check(!st.step()) }
            } ?: return@database null
            val r = ExecutionReceipt(exact, tx, old.planFingerprint)
            val hypothetical = old.copy(state = ConversationPlanReviewState.COMMITTED, receipt = r)
            val verified = RealityW06DevUndoOriginReader(db, ::live, decode).read(source, principal, hypothetical, envelope,
                cashReturn = returned, now = returned?.let { clock() })
            r.takeIf { verified != null }
        } ?: return null
        val fresh = workspace.load(context)
        if (!current(context.conversationId) || fresh == null || fresh.review != old ||
            !fresh.envelope().contentEquals(envelope) || (returned != null && readReturn?.invoke() != returned)) return null
        val attempt = ApplyAttemptSnapshot(tx, receipt.planFingerprint, ApplyAttemptJournalState.COMMITTED)
        val key = IdempotencyKey("w06.undo.observe-source:" + CanonicalHashBuilder.domain("faro.w06.undo.source-review.v1")
            .string("review", context.reviewId).string("receipt", receipt.receiptId.value)
            .string("revision", context.expectedRevision.toString()).sha256Hex())
        val observed = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt), key,
            ApplyAttemptLookupPort { if (it == tx) attempt else null },
            ExecutionReceiptLookupPort { if (it == tx) receipt else null },
        ) as? ConversationReviewDecision.Saved ?: return null
        val review = observed.review
        if (review.receipt != receipt || review.state != ConversationPlanReviewState.COMMITTED ||
            review.context() != context.copy(expectedRevision = Math.addExact(context.expectedRevision, 1L))) return null
        val committed = history.loadCommitted(review.context()) ?: return null
        if (committed.review != review || !committed.envelope().contentEquals(envelope)) return null
        return OriginHandle(session, RealityW06DevUndoReviewedHost.Source(principal, review, envelope, returned), readReturn)
            .takeIf { inspectFacts(it) != null }
    }

    fun draft(origin: OriginHandle): Draft? {
        val facts = inspectFacts(origin) ?: return null
        val draft = builder.prepare(facts.origin, facts.household, facts.finance) ?: return null
        return Draft(draft.key, draft.nodes.toList(), draft.reviewText)
    }

    fun apply(origin: OriginHandle, context: ConversationPlanReviewContext, owners: OwnerChecks): Result {
        if (!current(context.conversationId)) return Result.Denied("not_selected")
        val review = workspace.load(context) ?: return Result.Denied("review_unavailable")
        if (review.review.context() != context || review.review.state != ConversationPlanReviewState.APPROVED)
            return Result.Denied("review_not_approved")
        val facts = inspectFacts(origin) ?: return Result.Denied("unproven_origin")
        val plan = try { decode(review.envelope()) } catch (_: Exception) { return Result.Denied("invalid_envelope") }
        val draft = builder.verify(plan, context.planFingerprint, facts.origin, facts.household, facts.finance)
            ?.takeIf { it.key.value == context.reviewId } ?: return Result.Denied("changed_facts")
        val terms = RealityW06DevUndoTransaction.Terms(draft.key, facts.origin.receipt, plan.planFingerprint)
        val grants = RealityW06DevUndoOwnerGrants(witness, gate, selection, clock,
            { (t, f) -> owners.household(HouseholdPermission(t.original, t.fingerprint, f.target, f.principal, f.purchaseRef, f.revision)) },
            { (t, f) -> owners.finance(FinancePermission(t.original, t.fingerprint, f.target, f.principal,
                f.expenseId, f.accountId, f.currency.value, f.amountMinor, f.revision)) })
        val expires = Math.addExact(clock(), 5_000L)
        val h = grants.issueHousehold(RealityW06DevUndoOwnerGrants.HouseholdScope(terms, facts.household), expires)
            ?: return Result.Denied("household_permission_missing")
        val f = grants.issueFinance(RealityW06DevUndoOwnerGrants.FinanceScope(terms, facts.finance), expires)
            ?: return Result.Denied("finance_permission_missing")
        val host = RealityW06DevUndoReviewedHost(witness, gate, selection, workspace, catalog, decode, ::current)
        return when (val done = grants.withClaims(h, f) { host.apply(origin.source, context, it.copy(currentReturn = origin.returnReader)) }) {
            is ReviewedConversationApplyResult.Committed -> {
                val effect = project(facts.origin, done.receipt) ?: return Result.RecoveryRequired
                Result.Committed(done.receipt, done.review, effect)
            }
            is ReviewedConversationApplyResult.Denied -> Result.Denied(done.reason)
            null -> Result.Denied("owner_permission_stale")
            ReviewedConversationApplyResult.RecoveryRequired -> Result.RecoveryRequired
        }
    }

    /** Observes an already-started return, never issues another grant or executes a new attempt. */
    fun recoverReturnedCash(
        principal: String, originalContext: ConversationPlanReviewContext, undoContext: ConversationPlanReviewContext,
    ): ReviewedConversationApplyResult {
        val denied = ReviewedConversationApplyResult.Denied("w07_return_context")
        if (originalContext.conversationId != undoContext.conversationId || !current(undoContext.conversationId)) return denied
        val original = history.loadCommitted(originalContext) ?: return denied
        val pending = workspace.load(undoContext) ?: return denied
        if (original.review.context() != originalContext || pending.review.context() != undoContext ||
            pending.review.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)) return denied
        val plan = try { decode(pending.envelope()) } catch (_: Exception) { return denied }
        if (plan.planFingerprint != undoContext.planFingerprint || RealityW07CashReturn.sealedReturn(plan, undoContext.reviewId) == null)
            return denied
        return RealityW06DevUndoReviewedHost(witness, gate, selection, workspace, catalog, decode, ::current)
            .reconcile(RealityW06DevUndoReviewedHost.Source(principal, original.review, original.envelope()), undoContext)
    }

    /** Reads the paired projection again after close/reopen without minting grants. */
    fun readCommittedProjection(
        principal: String, originalContext: ConversationPlanReviewContext, undoContext: ConversationPlanReviewContext,
    ): Projection? {
        if (originalContext.conversationId != undoContext.conversationId || !current(undoContext.conversationId)) return null
        val original = history.loadCommitted(originalContext) ?: return null
        val undo = history.loadCommitted(undoContext) ?: return null
        val receipt = undo.review.receipt ?: return null
        if (!Regex("w06-undo:[0-9a-f]{64}").matches(undoContext.reviewId)) return null
        val suffix = undoContext.reviewId.removePrefix("w06-undo:")
        if (receipt.receiptId.value != "w06-undo-receipt:" + suffix ||
            receipt.transactionId.value != "w06-undo-tx:" + suffix) return null
        if (original.review.context() != originalContext || undo.review.context() != undoContext) return null
        val plan = try { decode(undo.envelope()) } catch (_: Exception) { return null }
        if (plan.planFingerprint != receipt.planFingerprint) return null
        val seal = RealityW07CashReturn.sealedReturn(plan, undoContext.reviewId)
        val o = database { db ->
            RealityW06DevUndoOriginReader(db, ::live, decode)
                .read(source, principal, original.review, original.envelope(), receipt, historicalReturnSeal = seal)
        } ?: return null
        return project(o, receipt)
    }

    private data class Facts(val origin: RealityW06DevUndoOriginReader.Origin, val household: RealityW06DevUndoReview.HouseholdFact,
                             val finance: RealityW06DevUndoReview.FinanceFact)

    private fun inspectFacts(handle: OriginHandle): Facts? {
        if (handle.session !== session ||
            (handle.source.cashReturn != null && handle.returnReader?.invoke() != handle.source.cashReturn)) return null
        return database { db ->
            val original = handle.source
            val origin = RealityW06DevUndoOriginReader(db, ::live, decode)
                .read(source, original.principal, original.review, original.envelope, cashReturn = original.cashReturn,
                    now = original.cashReturn?.let { clock() }) ?: return@database null
            val hp = db.prepare("SELECT revision FROM household_confirmed_purchase WHERE purchase_ref=?").use {
                it.bindText(1, origin.purchaseRef); check(it.step()); it.getLong(0).also { _ -> check(!it.step()) }
            }
            val fp = db.prepare("SELECT revision FROM finance_state WHERE singleton_id=1").use {
                check(it.step()); it.getLong(0).also { _ -> check(!it.step()) }
            }
            Facts(origin, RealityW06DevUndoReview.HouseholdFact(target, origin.principal, origin.purchaseRef, hp),
                RealityW06DevUndoReview.FinanceFact(target, origin.principal, origin.expenseId, origin.accountId,
                    origin.currency, origin.amountMinor, fp))
        }
    }

    private fun project(o: RealityW06DevUndoOriginReader.Origin, receipt: ExecutionReceipt): Projection? = database { db ->
        db.prepare("""
            SELECT h.purchase_ref,f.expense_id,f.account_id,f.currency_code,f.amount_minor
            FROM w06_undo_bundle b
            JOIN w06_undo_household h ON h.undo_receipt_id=b.undo_receipt_id AND h.purchase_ref=b.purchase_ref
            JOIN w06_undo_finance f ON f.undo_receipt_id=b.undo_receipt_id AND f.expense_id=b.expense_id
            JOIN execution_receipt r ON r.receipt_id=b.undo_receipt_id
            JOIN apply_attempt a ON a.transaction_id=r.transaction_id AND a.plan_fingerprint=r.plan_fingerprint
            WHERE b.original_receipt_id=? AND r.receipt_id=? AND r.transaction_id=? AND r.plan_fingerprint=? AND a.state='COMMITTED'
              AND NOT EXISTS (SELECT 1 FROM household_stock_receipt s WHERE s.purchase_ref=h.purchase_ref)
        """.trimIndent()).use { st ->
            st.bindText(1, o.receipt.receiptId.value); st.bindText(2, receipt.receiptId.value)
            st.bindText(3, receipt.transactionId.value); st.bindText(4, receipt.planFingerprint.value)
            if (!st.step() || st.getText(0) != o.purchaseRef || st.getText(1) != o.expenseId ||
                st.getText(2) != o.accountId || st.getText(3) != o.currency.value || st.getLong(4) != o.amountMinor || st.step())
                null else Projection(o.purchaseRef, true, o.expenseId, o.accountId, o.currency.value, o.amountMinor, 0L,
                o.receipt.receiptId, receipt.receiptId)
        }
    }

    private fun current(chat: ConversationId): Boolean {
        live()
        return isSelected(chat)
    }

    private fun live() {
        witness.requireReadyStage(gate, selection, archiveSha256, manifestSha256, readySha256)
    }

    private fun <T> database(block: (SQLiteConnection) -> T): T {
        live()
        val file = witness.requireCurrentRealityFile(gate, selection)
        val db = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
        var failure: Throwable? = null
        try {
            live()
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("PRAGMA query_only=ON")
            RealityW06DevUndoLedgerSchema.requireDefinitions(db)
            return block(db).also { live() }
        } catch (t: Throwable) {
            failure = t
            throw t
        } finally {
            try { db.close() } catch (close: Throwable) {
                try { witness.retainAfterUnverifiedClose(gate, close) } catch (quarantine: Throwable) {
                    if (quarantine !== close) close.addSuppressed(quarantine)
                }
                val before = failure
                if (before == null) throw close
                if (before !== close) before.addSuppressed(close)
            }
        }
    }
}
