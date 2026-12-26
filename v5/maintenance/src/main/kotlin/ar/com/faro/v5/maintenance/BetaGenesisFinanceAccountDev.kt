package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevFinanceAccountCreateAdmission
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path
import java.util.UUID

/** One local zero-opening cash account. No actual movement of money. */
data class BetaFinanceAccountIntent(val requestId: String, val chat: ConversationId,
    val command: FinanceAccountCreate, val expectedFinanceRevision: Long) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE)
        require(command.openingBalanceMinor == 0L && command.currency == FinanceCurrencyCode.of("ARS") &&
            command.nature == FinanceAccountNature.CASH)
    }
}
enum class BetaFinanceGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaFinanceAction(val intent: BetaFinanceAccountIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}
data class BetaFinanceDisplay(val context: ConversationPlanReviewContext, val workspaceRevision: Long,
    val state: ConversationPlanReviewState, val receipt: ExecutionReceipt? = null)
sealed interface BetaFinanceResult {
    data class Observed(val display: BetaFinanceDisplay) : BetaFinanceResult
    data object Denied : BetaFinanceResult
    data object Unavailable : BetaFinanceResult
    data object Unknown : BetaFinanceResult
}

/** Exclusive authenticated C2 phase borrow; only the typed Finance account host
 * receives these two private handles. No generic mutable graph. */
internal class BetaGenesisFinanceMaterialScope(
    private val directory: Path,
    private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    internal val physical: FileDevRootLease.BetaRealityWitness,
    private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val ownerThread = Thread.currentThread()
    private var live = true
    private var used = false
    private val pointer = evidence.material.pointer
    internal fun requirePhysical() {
        check(live && Thread.currentThread() === ownerThread)
        check(physical.requireRealityFile(gate, pointer.generationId.value, pointer.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    internal fun requireLive() { requirePhysical(); fence(); requirePhysical() }
    internal fun invalidate() { check(Thread.currentThread() === ownerThread); live = false }

    companion object {
        private val catalog = BuiltInContractCatalog.create()
        private val operation = FinanceOperations.ACCOUNT_CREATE
        private val contract = checkNotNull(catalog.current(operation)).also {
            check(it.capabilityId == FinanceOperations.CAPABILITY_ID && it.canonicalExecutor == FinanceOperations.EXECUTOR_ID &&
                it.executionProfile == ExecutionProfile.REALITY_MUTATION)
        }
    }

    private fun reviewId(intent: BetaFinanceAccountIntent): String =
        "beta-finance-account:" + CanonicalHashBuilder.domain("faro.beta.finance.account.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId)
            .string("revision", intent.expectedFinanceRevision.toString())
            .bytes("account", FinanceAccountCreatePayload.encodeBytes(intent.command)).sha256Hex()

    internal fun execute(action: BetaFinanceAction, grantCurrent: () -> Unit,
        workspaceFence: ProductChatCommitFence, realityFence: ProductChatCommitFence,
        onAttempt: () -> Unit, afterBegin: () -> Unit, afterCommitBeforeAck: () -> Unit,
        beforeClose: () -> Unit): BetaFinanceResult {
        requireLive(); check(!used); used = true
        grantCurrent()
        val requested = action.intent
        val id = reviewId(requested)
        val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId("beta-finance-account-create"),
            PreparedOperation(contract, FinanceAccountCreatePayload.payload(requested.command),
                DependencyStampSet.empty(), IdempotencyKey(id)), emptySet()))
        val envelope = PreparedPlanEnvelopeCodec.encode(plan)
        val exact = plan.applyPlan.nodesInTopologicalOrder().single()
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        fun current() { grantCurrent(); requirePhysical() }
        fun fullCurrent() { current(); requireLive(); grantCurrent() }
        fun <R : AutoCloseable> opened(factory: () -> R): R {
            fullCurrent()
            val resource = try { factory() } catch (failure: Throwable) {
                if (failure.suppressed.isNotEmpty()) {
                    try { quarantine(failure) } catch (retention: Throwable) {
                        if (retention !== failure) failure.addSuppressed(retention)
                    }
                }
                throw failure
            }
            resources.add(AutoCloseable {
                var boundary: Throwable? = null
                try { requirePhysical() } catch (failure: Throwable) { boundary = failure }
                try { resource.close() } catch (failure: Throwable) {
                    val uncertain = StoreCloseUnverified(failure, resource)
                    boundary?.let { uncertain.addSuppressed(it) }
                    throw uncertain
                }
                requirePhysical()
                boundary?.let { throw it }
            })
            fullCurrent()
            return resource
        }
        try {
            val workspace = opened {
                ConversationWorkspaceStore.openBetaFinanceReviewExistingDev(
                    directory.resolve(GenerationStoreFiles.WORKSPACE).toString(), CanonicalPreparedPlanEnvelopeVerifier,
                    gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
            }
            // Open the writable Reality profile only for a fresh exact APPLY. A genuine
            // recovery, an approval or a review is physically read-only on Reality.
            val selected = workspace.selected(requested.chat, id, action.expectedWorkspaceRevision)
                ?: return BetaFinanceResult.Denied
            val token = selected.first
            val prior = selected.second
            if (prior != null && prior.planFingerprint != plan.planFingerprint) return BetaFinanceResult.Denied
            if (action.gesture != BetaFinanceGesture.OPEN_REVIEW) {
                val supplied = checkNotNull(action.reviewContext)
                if (prior == null || supplied.reviewId != id || supplied.authorityToken != token ||
                    supplied.planFingerprint != plan.planFingerprint ||
                    (action.gesture != BetaFinanceGesture.RECOVER && supplied != prior.context()))
                    return BetaFinanceResult.Denied
            }
            val writable = action.gesture == BetaFinanceGesture.APPLY && prior?.state == ConversationPlanReviewState.APPROVED
            val writeAdmission = if (writable) Sql16DevFinanceAccountCreateAdmission.betaDev(
                physical, gate, pointer.generationId.value, pointer.sequence, contract, requested.command,
                requested.expectedFinanceRevision, ::current, quarantine,
                Sql16DevFinanceAccountCreateAdmission.oneCommit(realityFence) { receipt, digest ->
                    fullCurrent()
                    check(receipt.planFingerprint == plan.planFingerprint && digest.matches(Regex("[a-f0-9]{64}")))
                }) else null
            val reality = opened {
                RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
                    planningStage8 = true, materialWriteGate = gate,
                    householdActive16DevReadOnly = { requirePhysical(); true },
                    financeAccountSql16Dev = writeAdmission)
            }
            val inspection = reality.maintenance.inspect()
            check(inspection.schemaVersion == 16 && inspection.integrityHealthy && inspection.foreignKeysHealthy)
            fullCurrent()
            fun observed(row: ConversationPlanReviewSnapshot, receipt: ExecutionReceipt? = null): BetaFinanceResult {
                fullCurrent()
                return BetaFinanceResult.Observed(BetaFinanceDisplay(row.context(), workspace.snapshot().revision, row.state, receipt))
            }
            fun validEffect(receipt: ExecutionReceipt, row: ConversationPlanReviewSnapshot): Boolean {
                val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return false
                val currentLedger = reality.financePersistence.read()
                val command = requested.command
                val account = currentLedger.accounts.singleOrNull { it.accountId == command.accountId } ?: return false
                return row.transactionId == receipt.transactionId && receipt.planFingerprint == plan.planFingerprint &&
                    attempt.state == ApplyAttemptJournalState.COMMITTED && attempt.transactionId == receipt.transactionId &&
                    attempt.planFingerprint == plan.planFingerprint &&
                    currentLedger.revision >= Math.addExact(requested.expectedFinanceRevision, 1L) &&
                    account.displayName == command.displayName && account.currency == command.currency &&
                    account.nature == command.nature && account.openingBalanceMinor == 0L &&
                    reality.executionReceiptLookup.find(receipt.transactionId) == receipt
            }
            if (action.gesture == BetaFinanceGesture.OPEN_REVIEW) {
                if (prior != null) {
                    // Do not manufacture a committed receipt in the Review lane.
                    return if (prior.state == ConversationPlanReviewState.COMMITTED)
                        BetaFinanceResult.Denied else observed(prior)
                }
                val ledger = reality.financePersistence.read()
                if (ledger.revision != requested.expectedFinanceRevision || ledger.accounts.any { it.accountId == requested.command.accountId })
                    return BetaFinanceResult.Denied
                val created = workspace.create(WorkspacePlanReviewCreateRequest(
                    requested.chat, id, token, action.expectedWorkspaceRevision, plan.planFingerprint,
                    "Crear cuenta local " + requested.command.displayName.value + " (ARS 0). Sin movimiento de dinero.",
                    envelope, IdempotencyKey(id + ":create")), workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaFinanceResult.Denied
                beforeClose()
                return observed(created.review)
            }
            val row = checkNotNull(prior)
            val context = row.context()
            if (action.gesture == BetaFinanceGesture.APPROVE || action.gesture == BetaFinanceGesture.DISCARD) {
                val transition = if (action.gesture == BetaFinanceGesture.APPROVE)
                    ConversationPlanReviewIntent.Approve(context) else ConversationPlanReviewIntent.Discard(context)
                val saved = workspace.transition(WorkspacePlanReviewTransitionRequest(transition,
                    IdempotencyKey(id + ":" + action.gesture.name + ":" + context.expectedRevision)),
                    action.expectedWorkspaceRevision, workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaFinanceResult.Denied
                beforeClose()
                return observed(saved.review)
            }
            if (action.gesture == BetaFinanceGesture.RECOVER) {
                // No identity resolution, executor or writable Reality on this lane.
                if (row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN,
                        ConversationPlanReviewState.COMMITTED)) return BetaFinanceResult.Unknown
                val originalEnvelope = if (row.state == ConversationPlanReviewState.COMMITTED)
                    workspace.loadCommitted(context)?.envelope() else workspace.load(context)?.envelope()
                if (originalEnvelope?.contentEquals(envelope) != true) return BetaFinanceResult.Unknown
                val tx = row.transactionId ?: return BetaFinanceResult.Unknown
                val receipt = reality.executionReceiptLookup.find(tx) ?: return BetaFinanceResult.Unknown
                if (!validEffect(receipt, row)) return BetaFinanceResult.Unknown
                fullCurrent()
                if (row.state == ConversationPlanReviewState.COMMITTED)
                    return if (row.receipt == receipt) observed(row, receipt) else BetaFinanceResult.Unknown
                val approved = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt),
                    IdempotencyKey(id + ":recover"), reality.applyAttemptLookup, reality.executionReceiptLookup,
                    action.expectedWorkspaceRevision, workspaceFence) as? ConversationReviewDecision.Saved
                    ?: return BetaFinanceResult.Unknown
                beforeClose()
                return if (approved.review.state == ConversationPlanReviewState.COMMITTED && approved.review.receipt == receipt)
                    observed(approved.review, receipt) else BetaFinanceResult.Unknown
            }
            if (!writable || row.state != ConversationPlanReviewState.APPROVED ||
                workspace.load(context)?.envelope()?.contentEquals(envelope) != true)
                return BetaFinanceResult.Unknown
            if (!reality.canCreateExactSql16FinanceAccount(requested.command)) return BetaFinanceResult.Denied
            val binding = FinanceAccountCreateBinding(reality.financePersistence)
            val revalidator = object : OperationRevalidationPort {
                override val operationId = operation
                override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                    fullCurrent()
                    return if (preparedOperation == exact.preparedOperation &&
                        reality.canCreateExactSql16FinanceAccount(requested.command)) OperationRevalidationResult.Valid
                    else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "beta_account_stale")
                }
            }
            var revision = action.expectedWorkspaceRevision
            var promoted: ApplyAttemptIdentity? = null
            val identityPort = ApplyAttemptIdentityPort { candidate ->
                fullCurrent()
                check(candidate.planFingerprint == plan.planFingerprint)
                onAttempt()
                reality.applyAttemptIdentities.resolve(candidate)
            }
            val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, scopeTx ->
                fullCurrent()
                candidate.planFingerprint == plan.planFingerprint && identity == promoted &&
                    node == exact && scopeTx.transactionId == identity.transactionId
            }
            val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, tx ->
                nodes.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                    receipt.planFingerprint == plan.planFingerprint && authorize.isAuthorized(candidate, identity, exact, tx)
            }
            val trusted = object : TrustedConversationApplyReviewPort {
                override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                    fullCurrent()
                    if (context.reviewId != id || workspace.selected(requested.chat, id, revision)?.second?.context() != context)
                        return null
                    return workspace.load(context)
                }
                override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                    attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                    fullCurrent()
                    if (intent.context.reviewId != id) return ConversationReviewDecision.Rejected
                    // The SQLite transaction has returned successfully. Inject loss
                    // ONLY at the canonical acknowledgement boundary, never inside
                    // RealityStore's COMMIT/rollback scope or quarantine path.
                    if (intent is ConversationPlanReviewIntent.ObserveCommitted) {
                        check(receipts.find(intent.receipt.transactionId) == intent.receipt)
                        val committedAttempt = checkNotNull(attempts.find(intent.receipt.transactionId))
                        check(committedAttempt.state == ApplyAttemptJournalState.COMMITTED &&
                            committedAttempt.planFingerprint == intent.receipt.planFingerprint &&
                            committedAttempt.transactionId == intent.receipt.transactionId)
                        afterCommitBeforeAck()
                        fullCurrent()
                    }
                    val result = workspace.advance(intent, key, attempts, receipts, revision, workspaceFence)
                    if (result is ConversationReviewDecision.Saved) revision = workspace.snapshot().revision
                    return result
                }
            }
            val execution = ReviewedConversationApplyCoordinator(
                trusted, PreparedPlanEnvelopeCodec::decode, ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
                ApplyPreflightGate(catalog, reality, listOf(revalidator)), ApplyBindingResolutionGate(listOf(binding)),
                ApplyTransactionExecutor(reality, reality, authorize, final),
                reality.applyAttemptLookup, reality.executionReceiptLookup,
            ) { applying, identity ->
                fullCurrent()
                afterBegin()
                fullCurrent()
                val ok = applying.reviewId == id && applying.transactionId == identity.transactionId &&
                    applying.planFingerprint == plan.planFingerprint && applying.state == ConversationPlanReviewState.APPLYING &&
                    workspace.selected(requested.chat, id, revision)?.second == applying
                if (ok) { reality.promoteSql16FinanceAccountDevOnly(identity); promoted = identity }
                ok
            }.apply(context)
            beforeClose()
            return when (execution) {
                is ReviewedConversationApplyResult.Committed ->
                    if (validEffect(execution.receipt, execution.review)) observed(execution.review, execution.receipt)
                    else BetaFinanceResult.Unknown
                is ReviewedConversationApplyResult.Denied -> BetaFinanceResult.Denied
                ReviewedConversationApplyResult.RecoveryRequired -> BetaFinanceResult.Unknown
            }
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
            try { requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}

/** Independent local Workspace and Finance decisions, both exact and one-shot.
 * Foreground is necessary, never sufficient. A Review approval cannot issue a Finance grant. */
class BetaGenesisFinanceAccountDev private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var closed = false
    private var foreground = false
    private var session = UUID.randomUUID()
    private data class Grant(val action: BetaFinanceAction, val session: UUID, val principal: String,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspaceGrant: Grant? = null
    private var financeGrant: Grant? = null
    private var running = false
    private class Revoked : IllegalStateException("Exact local Finance or Workspace grant revoked")
    internal enum class Edge { AFTER_BEGIN, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT, BEFORE_CLOSE }

    private val principal = phase.material.platformIdentitySha256
    private fun newGrant(action: BetaFinanceAction, validForMillis: Long): Grant {
        check(!closed && foreground && !running)
        require(validForMillis in 1L..120_000L)
        return Grant(action, session, principal, phase, System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun foregroundEnteredDev(): Unit = synchronized(mutex) {
        check(!closed)
        if (!foreground) { foreground = true; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null }
    }
    fun foregroundLostDev(): Unit = synchronized(mutex) {
        foreground = false; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null
    }
    fun confirmWorkspaceGestureDev(action: BetaFinanceAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) { workspaceGrant = newGrant(action, validForMillis) }
    fun confirmFinanceGestureDev(action: BetaFinanceAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) { require(action.requiresFinance); financeGrant = newGrant(action, validForMillis) }
    fun revokeWorkspaceDev(): Unit = synchronized(mutex) { workspaceGrant = null }
    fun revokeFinanceDev(): Unit = synchronized(mutex) { financeGrant = null }
    override fun close(): Unit = synchronized(mutex) {
        closed = true; foreground = false; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null
    }
    private fun valid(g: Grant, action: BetaFinanceAction): Boolean {
        val age = System.nanoTime() - g.issued
        return !closed && foreground && g.session == session && g.principal == principal &&
            g.phase == phase && g.action == action && age >= 0L && age < g.lifetime
    }
    fun execute(action: BetaFinanceAction): BetaFinanceResult = executeInternal(action) {}
    internal fun executeForTest(action: BetaFinanceAction, fault: (Edge) -> Unit): BetaFinanceResult = executeInternal(action, fault)
    private fun executeInternal(action: BetaFinanceAction, fault: (Edge) -> Unit): BetaFinanceResult {
        val grants = synchronized(mutex) {
            if (running) return BetaFinanceResult.Denied
            val w = workspaceGrant ?: return BetaFinanceResult.Denied
            val f = if (action.requiresFinance) financeGrant ?: return BetaFinanceResult.Denied else null
            if (!valid(w, action) || (f != null && !valid(f, action))) return BetaFinanceResult.Denied
            running = true
            w to f
        }
        var started = false
        var workspaceCommitAttempted = false
        var realityCommitAttempted = false
        var acknowledgementLost = false
        fun checkCurrent() {
            if (acknowledgementLost || workspaceGrant !== grants.first || !valid(grants.first, action) ||
                (grants.second != null && (financeGrant !== grants.second || !valid(checkNotNull(grants.second), action))))
                throw Revoked()
        }
        fun current() = synchronized(mutex) { checkCurrent() }
        var result: BetaFinanceResult = BetaFinanceResult.Unavailable
        return try {
            current()
            BetaGenesisMaterialAdmission.borrowFinanceAccountAndroidDev(platform, gate) { material ->
                check(material.evidence == phase)
                current()
                val workspaceFence = ProductChatCommitFence { commit ->
                    synchronized(mutex) {
                        checkCurrent(); material.requireLive(); checkCurrent(); workspaceCommitAttempted = true; commit()
                    }
                }
                val realityFence = ProductChatCommitFence { commit ->
                    fault(Edge.BEFORE_REALITY_COMMIT)
                    synchronized(mutex) {
                        check(action.gesture == BetaFinanceGesture.APPLY && !realityCommitAttempted)
                        checkCurrent(); material.requireLive(); checkCurrent()
                        realityCommitAttempted = true
                        commit()
                    }
                }
                result = material.execute(action, ::current, workspaceFence, realityFence,
                    { started = true }, { fault(Edge.AFTER_BEGIN) }, {
                        check(realityCommitAttempted)
                        try { fault(Edge.AFTER_REALITY_COMMIT) } catch (failure: Throwable) {
                            acknowledgementLost = true
                            throw failure
                        }
                    }, { fault(Edge.BEFORE_CLOSE) })
                current()
            }
            current()
            if (started && result == BetaFinanceResult.Denied) BetaFinanceResult.Unknown else result
        } catch (_: Revoked) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaFinanceResult.Unknown else BetaFinanceResult.Denied
        } catch (_: Exception) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaFinanceResult.Unknown else BetaFinanceResult.Unavailable
        } finally {
            synchronized(mutex) {
                if (workspaceGrant === grants.first) workspaceGrant = null
                if (financeGrant === grants.second) financeGrant = null
                running = false
            }
        }
    }

    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceAccountDev =
            BetaGenesisFinanceAccountDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
    }
}
