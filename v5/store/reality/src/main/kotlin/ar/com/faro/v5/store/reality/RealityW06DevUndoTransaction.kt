package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/**
 * Internal atomic core for an already verified inactive DEV stage only. No host,
 * grant issuer, Review transition, version-16 mount or stock/Outbox binding.
 * Its trusted future caller must hold and serialize both scoped owner leases.
 */
internal object RealityW06DevUndoTransaction {
    data class Candidate(
        val principal: String,
        val sourceReview: ConversationPlanReviewSnapshot,
        val sourceEnvelope: ByteArray,
        val approvedUndo: ConversationPlanReviewSnapshot,
        val undoEnvelope: ByteArray,
        val cashReturn: RealityW07CashReturn? = null,
    )
    data class Terms(val key: IdempotencyKey, val original: ExecutionReceipt, val fingerprint: PlanFingerprint)
    data class Authorizations(
        val issuedAt: Long,
        val expiresAt: Long,
        val clock: () -> Long,
        val household: (Terms, RealityW06DevUndoReview.HouseholdFact) -> Boolean,
        val finance: (Terms, RealityW06DevUndoReview.FinanceFact) -> Boolean,
        val finalScopeCurrent: () -> Boolean = { true },
        val currentReturn: (() -> RealityW07CashReturn?)? = null,
    ) {
        init {
            require(issuedAt >= 0L && expiresAt > issuedAt && expiresAt - issuedAt <= 30_000L)
        }
        fun current() = clock() in issuedAt until expiresAt
    }

    private data class Checked(
        val origin: RealityW06DevUndoOriginReader.Origin,
        val household: RealityW06DevUndoReview.HouseholdFact,
        val finance: RealityW06DevUndoReview.FinanceFact,
        val draft: RealityW06DevUndoReview.Draft,
    )

    private val active = ThreadLocal<Boolean>()

    fun execute(
        witness: FileDevRootLease.W06UndoStageWitness,
        gate: SingleProcessMaterialWriteGate,
        selection: FileDevRootLease.W06UndoStageSelection,
        candidate: Candidate,
        catalog: OperationContractLookupPort,
        decode: (ByteArray) -> PreparedPlanView,
        auth: Authorizations,
        afterHouseholdFixture: () -> Unit = {},
        beforeCommitFixture: () -> Unit = {},
        afterSqlCommitFixture: () -> Unit = {},
        onPrepared: (ApplyAttemptIdentity, ApplyAttemptLookupPort, ExecutionReceiptLookupPort) -> Boolean = { _, _, _ -> true },
    ): ApplyTransactionExecution {
        val review = candidate.approvedUndo
        if (review.state != ConversationPlanReviewState.APPROVED || review.transactionId != null || review.receipt != null ||
            !Regex("w06-undo:[0-9a-f]{64}").matches(review.reviewId)) return denied("w06_undo_review_not_approved")
        val suffix = review.reviewId.removePrefix("w06-undo:")
        val identity = ApplyAttemptIdentity(TransactionId("w06-undo-tx:" + suffix), review.planFingerprint)
        val receipt = ExecutionReceipt(ReceiptId("w06-undo-receipt:" + suffix), identity.transactionId, identity.planFingerprint)
        if (active.get() == true) return denied("w06_undo_nested_admission")
        active.set(true)
        try {
            val file = witness.requireCurrentRealityFile(gate, selection)
            fun live() { check(witness.requireCurrentRealityFile(gate, selection) == file) }
            val db = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
            var cause: Throwable? = null
            try {
                live()
                db.execSQL("PRAGMA foreign_keys=ON")
                db.prepare("PRAGMA journal_mode").use { check(it.step() && it.getText(0) == "wal" && !it.step()) }
                db.execSQL("PRAGMA synchronous=FULL")
                RealityW06DevUndoLedgerSchema.requireDefinitions(db)
                db.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) }
                db.prepare("PRAGMA foreign_key_check").use { check(!it.step()) }
                val source = HouseholdReviewGeneration(selection.sourceGeneration, selection.sourceSequence)
                val target = HouseholdReviewGeneration(selection.targetGeneration, selection.targetSequence)
                val plan = try { decode(candidate.undoEnvelope.copyOf()) } catch (_: Exception) {
                    return denied("w06_undo_envelope_invalid")
                }
                if (plan.planFingerprint != review.planFingerprint) return denied("w06_undo_review_plan_mismatch")
                if (db.exists("SELECT 1 FROM apply_attempt WHERE transaction_id=? OR plan_fingerprint=?") {
                        bindText(1, identity.transactionId.value); bindText(2, identity.planFingerprint.value)
                    }) return recovery(identity)
                val originReader = RealityW06DevUndoOriginReader(db, ::live, decode)
                val reviews = RealityW06DevUndoReview(catalog)
                fun verify(): Checked? {
                    if (candidate.cashReturn != null && auth.currentReturn?.invoke() != candidate.cashReturn) return null
                    val o = originReader.read(source, candidate.principal, candidate.sourceReview, candidate.sourceEnvelope,
                        cashReturn = candidate.cashReturn, now = candidate.cashReturn?.let { auth.clock() }) ?: return null
                    val h = db.singleLong("SELECT revision FROM household_confirmed_purchase WHERE purchase_ref=?", o.purchaseRef)
                    val f = db.singleLong("SELECT revision FROM finance_state WHERE singleton_id=1")
                    val household = RealityW06DevUndoReview.HouseholdFact(target, o.principal, o.purchaseRef, h)
                    val finance = RealityW06DevUndoReview.FinanceFact(target, o.principal, o.expenseId, o.accountId,
                        o.currency, o.amountMinor, f)
                    val draft = reviews.verify(plan, review.planFingerprint, o, household, finance)
                        ?.takeIf { it.key.value == review.reviewId } ?: return null
                    return Checked(o, household, finance, draft)
                }

                val checked = verify() ?: return denied("w06_undo_current_facts_mismatch")
                val terms = Terms(checked.draft.key, checked.origin.receipt, identity.planFingerprint)
                fun allowed(node: ApplyPlanNode): Boolean {
                    live()
                    if (!auth.current() || (candidate.cashReturn != null && auth.currentReturn?.invoke() != candidate.cashReturn)) return false
                    return when (node) {
                        checked.draft.nodes[0] -> auth.household(terms, checked.household)
                        checked.draft.nodes[1] -> auth.finance(terms, checked.finance)
                        else -> false
                    }
                }
                fun both() = checked.draft.nodes.all(::allowed)
                if (!both()) return denied("w06_undo_owner_denied")
                db.inTransaction {
                    live()
                    check(both())
                    db.change("INSERT INTO apply_attempt(transaction_id,plan_fingerprint,state) VALUES (?,?,'PREPARED')") {
                        bindText(1, identity.transactionId.value); bindText(2, identity.planFingerprint.value)
                    }
                    check(both())
                    live()
                    true to Unit
                }
                val durable = ApplyAttemptSnapshot(identity.transactionId, identity.planFingerprint, ApplyAttemptJournalState.PREPARED)
                var callbackLive = true
                val callbackThread = Thread.currentThread()
                val attempts = ApplyAttemptLookupPort { id ->
                    if (!callbackLive || Thread.currentThread() !== callbackThread || id != identity.transactionId) null
                    else {
                        live()
                        durable.takeIf {
                            db.exists("SELECT 1 FROM apply_attempt WHERE transaction_id=? AND plan_fingerprint=? AND state='PREPARED'") {
                                bindText(1, id.value); bindText(2, identity.planFingerprint.value)
                            }
                        }
                    }
                }
                val receipts = ExecutionReceiptLookupPort { id ->
                    if (callbackLive && Thread.currentThread() === callbackThread && id == identity.transactionId) {
                        live()
                        check(!db.exists("SELECT 1 FROM execution_receipt WHERE transaction_id=?") { bindText(1, id.value) })
                    }
                    null
                }
                val entered = try { onPrepared(identity, attempts, receipts) } finally { callbackLive = false }
                if (!entered) return recovery(identity)
                val result = runAtomically(db, identity, receipt, plan, checked, ::verify, ::live, ::allowed, auth,
                    afterHouseholdFixture, beforeCommitFixture)
                if (result is ApplyTransactionExecution.Completed) afterSqlCommitFixture()
                live()
                return result
            } catch (failure: Throwable) {
                cause = failure
                throw failure
            } finally {
                closeVerified(db, witness, gate, cause)
            }
        } catch (_: Exception) {
            return recovery(identity)
        } finally {
            active.remove()
        }
    }

    data class Proof(val attempt: ApplyAttemptSnapshot, val receipt: ExecutionReceipt?)

    /** Exact historical proof, not a reservation. Does not issue or check new owner grants. */
    fun inspectStarted(
        witness: FileDevRootLease.W06UndoStageWitness,
        gate: SingleProcessMaterialWriteGate,
        selection: FileDevRootLease.W06UndoStageSelection,
        candidate: Candidate,
        catalog: OperationContractLookupPort,
        decode: (ByteArray) -> PreparedPlanView,
    ): Proof? {
        val review = candidate.approvedUndo
        if (review.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN) ||
            review.receipt != null || !Regex("w06-undo:[0-9a-f]{64}").matches(review.reviewId)) return null
        val suffix = review.reviewId.removePrefix("w06-undo:")
        val tx = TransactionId("w06-undo-tx:" + suffix)
        if (tx != review.transactionId) return null
        val path = witness.requireCurrentRealityFile(gate, selection)
        fun live() { check(witness.requireCurrentRealityFile(gate, selection) == path) }
        val db = BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
        var cause: Throwable? = null
        try {
            live()
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("PRAGMA query_only=ON")
            RealityW06DevUndoLedgerSchema.requireDefinitions(db)
            val state = db.prepare("SELECT state FROM apply_attempt WHERE transaction_id=? AND plan_fingerprint=?").use { st ->
                st.bindText(1, tx.value); st.bindText(2, review.planFingerprint.value)
                if (!st.step()) return null
                ApplyAttemptJournalState.valueOf(st.getText(0)).also { check(!st.step()) }
            }
            val plan = try { decode(candidate.undoEnvelope.copyOf()) } catch (_: Exception) { return null }
            if (plan.planFingerprint != review.planFingerprint) return null
            val attempt = ApplyAttemptSnapshot(tx, plan.planFingerprint, state)
            val expected = ExecutionReceipt(ReceiptId("w06-undo-receipt:" + suffix), tx, plan.planFingerprint)
            val restoring = if (state == ApplyAttemptJournalState.COMMITTED) expected else null
            val source = HouseholdReviewGeneration(selection.sourceGeneration, selection.sourceSequence)
            val target = HouseholdReviewGeneration(selection.targetGeneration, selection.targetSequence)
            val origin = RealityW06DevUndoOriginReader(db, ::live, decode)
                .read(source, candidate.principal, candidate.sourceReview, candidate.sourceEnvelope, restoring,
                    historicalReturnSeal = RealityW07CashReturn.sealedReturn(plan, review.reviewId)) ?: return null
            val h = db.singleLong("SELECT revision FROM household_confirmed_purchase WHERE purchase_ref=?", origin.purchaseRef)
            val f = db.singleLong("SELECT revision FROM finance_state WHERE singleton_id=1")
            val draft = RealityW06DevUndoReview(catalog).verify(plan, review.planFingerprint, origin,
                RealityW06DevUndoReview.HouseholdFact(target, origin.principal, origin.purchaseRef, h),
                RealityW06DevUndoReview.FinanceFact(target, origin.principal, origin.expenseId, origin.accountId,
                    origin.currency, origin.amountMinor, f)) ?: return null
            if (draft.key.value != review.reviewId) return null
            if (restoring == null) {
                if (db.exists("SELECT 1 FROM execution_receipt WHERE transaction_id=? OR receipt_id=?") {
                        bindText(1, tx.value); bindText(2, expected.receiptId.value)
                    }) return null
                live()
                return Proof(attempt, null)
            }
            val matches = db.prepare("""
                SELECT r.commit_recorded_at_epoch_millis FROM execution_receipt r
                JOIN w06_undo_bundle b ON b.undo_receipt_id=r.receipt_id
                JOIN w06_undo_household h ON h.undo_receipt_id=r.receipt_id AND h.purchase_ref=b.purchase_ref
                JOIN w06_undo_finance f ON f.undo_receipt_id=r.receipt_id AND f.expense_id=b.expense_id
                WHERE r.receipt_id=? AND r.transaction_id=? AND r.plan_fingerprint=?
                  AND b.original_receipt_id=? AND h.purchase_ref=? AND f.expense_id=?
                  AND f.account_id=? AND f.currency_code=? AND f.amount_minor=?
            """.trimIndent()).use { st ->
                st.bindText(1, expected.receiptId.value); st.bindText(2, tx.value); st.bindText(3, plan.planFingerprint.value)
                st.bindText(4, origin.receipt.receiptId.value); st.bindText(5, origin.purchaseRef); st.bindText(6, origin.expenseId)
                st.bindText(7, origin.accountId); st.bindText(8, origin.currency.value); st.bindLong(9, origin.amountMinor)
                st.step() && !st.isNull(0) && st.getLong(0) >= origin.committedAtMs && !st.step()
            }
            live()
            return if (matches) Proof(attempt, expected) else null
        } catch (failure: Throwable) {
            cause = failure
            throw failure
        } finally {
            closeVerified(db, witness, gate, cause)
        }
    }

    private fun closeVerified(db: SQLiteConnection, witness: FileDevRootLease.W06UndoStageWitness,
                              gate: SingleProcessMaterialWriteGate, cause: Throwable?) {
        try { db.close() } catch (close: Throwable) {
            try { witness.retainAfterUnverifiedClose(gate, close) } catch (quarantine: Throwable) {
                if (quarantine !== close) close.addSuppressed(quarantine)
            }
            if (cause == null) throw close
            if (cause !== close) cause.addSuppressed(close)
        }
    }

    private fun runAtomically(
        db: SQLiteConnection,
        identity: ApplyAttemptIdentity,
        receipt: ExecutionReceipt,
        plan: PreparedPlanView,
        checked: Checked,
        verify: () -> Checked?,
        live: () -> Unit,
        allowed: (ApplyPlanNode) -> Boolean,
        auth: Authorizations,
        afterHouseholdFixture: () -> Unit,
        beforeCommitFixture: () -> Unit,
    ): ApplyTransactionExecution {
        val nodes = checked.draft.nodes
        val origin = checked.origin
        val scope = object : RealityTransactionScope { override val transactionId = identity.transactionId }
        var running = false
        var completed = false
        fun requireScope(actual: RealityTransactionScope) {
            check(running && actual === scope)
            live()
        }
        val transaction = object : AtomicApplyTransactionPort {
            override fun <T> run(transactionId: TransactionId, block: (RealityTransactionScope) -> AtomicApplyTransactionDecision<T>): T {
                check(transactionId == identity.transactionId && !running)
                return db.inTransaction {
                    live()
                    check(verify() == checked)
                    running = true
                    try {
                        when (val decision = block(scope)) {
                            is AtomicApplyTransactionDecision.Rollback -> false to decision.value
                            is AtomicApplyTransactionDecision.Commit -> {
                                check(completed)
                                beforeCommitFixture()
                                check(nodes.all(allowed) && auth.current() && auth.finalScopeCurrent())
                                live()
                                true to decision.value
                            }
                        }
                    } finally { running = false }
                }
            }
        }
        val expectedIdentity = identity
        val commits = object : ApplyCommitPort {
            override fun commit(transactionScope: RealityTransactionScope, identity: ApplyAttemptIdentity,
                                outboxIntents: List<OutboxEffectIntent>): ExecutionReceipt {
                requireScope(transactionScope)
                check(identity == expectedIdentity && outboxIntents.isEmpty())
                val at = auth.clock()
                check(at in auth.issuedAt until auth.expiresAt && at >= origin.committedAtMs)
                db.change("""
                    INSERT INTO execution_receipt(receipt_id,transaction_id,plan_fingerprint,commit_recorded_at_epoch_millis)
                    SELECT ?,transaction_id,plan_fingerprint,? FROM apply_attempt
                    WHERE transaction_id=? AND plan_fingerprint=? AND state='PREPARED'
                """.trimIndent()) {
                    bindText(1, receipt.receiptId.value); bindLong(2, at)
                    bindText(3, identity.transactionId.value); bindText(4, identity.planFingerprint.value)
                }
                db.change("UPDATE apply_attempt SET state='COMMITTED' WHERE transaction_id=? AND plan_fingerprint=? AND state='PREPARED'") {
                    bindText(1, identity.transactionId.value); bindText(2, identity.planFingerprint.value)
                }
                return receipt
            }
        }
        fun binding(node: ApplyPlanNode, write: () -> Unit) = ResolvedApplyBinding(node.nodeId, object : OperationBindingPort {
            override val descriptor = node.preparedOperation.contract.let {
                OperationBindingDescriptor(it.operationId, it.canonicalExecutor, it.executionProfile)
            }
            override fun execute(preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope): OperationBindingExecutionResult {
                requireScope(transactionScope)
                check(preparedOperation == node.preparedOperation)
                write()
                return OperationBindingExecutionResult.Completed
            }
        })
        val h = binding(nodes[0]) {
            db.change("INSERT INTO w06_undo_household(undo_receipt_id,purchase_ref) VALUES (?,?)") {
                bindText(1, receipt.receiptId.value); bindText(2, origin.purchaseRef)
            }
            afterHouseholdFixture()
        }
        val f = binding(nodes[1]) {
            db.change("INSERT INTO w06_undo_finance(undo_receipt_id,expense_id,account_id,currency_code,amount_minor) VALUES (?,?,?,?,?)") {
                bindText(1, receipt.receiptId.value); bindText(2, origin.expenseId); bindText(3, origin.accountId)
                bindText(4, origin.currency.value); bindLong(5, origin.amountMinor)
            }
        }
        val gate = ApplyTransactionAuthorizationPort { p, attempt, node, actual ->
            requireScope(actual)
            p === plan && attempt == identity && allowed(node)
        }
        val finalGate = ApplyTransactionFinalCommitGate { p, attempt, r, confirmed, actual ->
            requireScope(actual)
            if (p !== plan || attempt != identity || r != receipt || confirmed != nodes) false
            else {
                db.change("INSERT INTO w06_undo_bundle(undo_receipt_id,original_receipt_id,purchase_ref,expense_id) VALUES (?,?,?,?)") {
                    bindText(1, r.receiptId.value); bindText(2, origin.receipt.receiptId.value)
                    bindText(3, origin.purchaseRef); bindText(4, origin.expenseId)
                }
                completed = true
                true
            }
        }
        return ApplyTransactionExecutor(transaction, commits, gate, finalGate)
            .execute(plan, identity, ApplyBindingResolution.Resolved(listOf(h, f)))
    }

    private fun SQLiteConnection.change(sql: String, bind: SQLiteStatement.() -> Unit) {
        prepare(sql).use { it.bind(); check(!it.step()) }
        check(singleLong("SELECT changes()") == 1L)
    }

    private fun SQLiteConnection.exists(sql: String, bind: SQLiteStatement.() -> Unit): Boolean =
        prepare(sql).use { it.bind(); it.step() }

    private fun SQLiteConnection.singleLong(sql: String, key: String? = null): Long =
        prepare(sql).use { row ->
            if (key != null) row.bindText(1, key)
            check(row.step() && !row.isNull(0)); row.getLong(0).also { check(!row.step()) }
        }

    private fun <T> SQLiteConnection.inTransaction(block: () -> Pair<Boolean, T>): T {
        execSQL("BEGIN IMMEDIATE")
        try {
            val (commit, value) = block()
            execSQL(if (commit) "COMMIT" else "ROLLBACK")
            return value
        } catch (failure: Throwable) {
            try { execSQL("ROLLBACK") } catch (rollback: Throwable) {
                if (rollback !== failure) failure.addSuppressed(rollback)
            }
            throw failure
        }
    }

    private fun denied(code: String) =
        ApplyTransactionExecution.Rejected(ApplyTransactionRejection.AUTHORIZATION_REJECTED, code = code)

    private fun recovery(attempt: ApplyAttemptIdentity) =
        ApplyTransactionExecution.RecoveryRequired(attempt.transactionId, ApplyTransactionRecoveryReason.TRANSACTION_EXECUTION_UNCERTAIN)
}
