package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.store.reality.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path
import kotlin.coroutines.startCoroutine

/** Internal trusted owner grant; a previously approved review alone cannot mint one. */
class Sql16DevSmartCompraGrant(
    val chat: ConversationId,
    val requestId: String,
    val command: Sql16DevSmartCompraCommand,
    val epoch: Long,
    private val currentEpoch: () -> Long,
    private val foreground: () -> Boolean,
    val receiptOnly: Boolean,
    val fence: ProductChatCommitFence,
    val nowMs: () -> Long = System::currentTimeMillis,
    val sourceReviewId: String? = null,
) {
    init {
        require(chat.value == Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_CHAT)
        require(requestId.length in 1..128 && requestId.none { it.isWhitespace() || it.isISOControl() })
        require(command.generation == Sql16DevSmartCompraWriteAdmission.GENERATION &&
            command.principal == Sql16DevSmartCompraWriteAdmission.PRINCIPAL && epoch > 0L)
        require(command.epoch > 0L && (receiptOnly || command.epoch == epoch))
        require(when (command) {
            is Sql16DevSmartCompraCommand.Purchase -> sourceReviewId == null
            is Sql16DevSmartCompraCommand.Receive -> sourceReviewId?.matches(Regex("smartcompra:[a-f0-9]{64}")) == true
            is Sql16DevSmartCompraCommand.Undo -> sourceReviewId == command.intent.sourceReview.reviewId &&
                command.intent.sourceReview.conversationId == chat && requestId == command.undoIntentKey &&
                sourceReviewId?.matches(Regex("smartcompra:[a-f0-9]{64}")) == true
        })
    }
    fun isCurrent() = currentEpoch() == epoch && foreground()
}

/** Only this narrow action/result is exposed to the trusted ProductFirst composition. */
enum class Sql16DevSmartCompraGesture { SUBMIT, APPROVE, APPLY, RECOVER }
enum class Sql16DevSmartCompraStatus { REVIEW, APPROVED, COMMITTED, DENIED, UNKNOWN }
data class Sql16DevSmartCompraResult(
    val status: Sql16DevSmartCompraStatus,
    val review: ConversationPlanReviewSnapshot? = null,
    val receipt: ExecutionReceipt? = null,
)

internal fun smartCompraCanonicalReviews(workspace: ConversationWorkspaceStore): List<ConversationPlanReviewSnapshot> {
    var result: Result<List<ConversationPlanReviewSnapshot>>? = null
    val read: suspend () -> List<ConversationPlanReviewSnapshot> = {
        workspace.reviews(ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_CHAT))
    }
    read.startCoroutine(object : kotlin.coroutines.Continuation<List<ConversationPlanReviewSnapshot>> {
        override val context = kotlin.coroutines.EmptyCoroutineContext
        override fun resumeWith(value: Result<List<ConversationPlanReviewSnapshot>>) { result = value }
    })
    return checkNotNull(result) { "SmartCompra Workspace read suspended" }.getOrThrow()
}

internal fun smartCompraHasBlockingReview(workspace: ConversationWorkspaceStore, except: String? = null,
    provenCommitted: Set<String>? = null): Boolean {
    val rows = smartCompraCanonicalReviews(workspace)
    return rows.size >= 128 || rows.any {
        it.reviewId != except && (it.state in setOf(ConversationPlanReviewState.APPROVED,
            ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN) ||
            (provenCommitted != null && it.state == ConversationPlanReviewState.COMMITTED && it.reviewId !in provenCommitted))
    }
}

internal interface Sql16DevSmartCompraHost {
    fun submit(): ConversationPlanReviewSnapshot?
    fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot?
    fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    fun recover(): ReviewedConversationApplyResult
}

internal fun <T> useSql16DevSmartCompraHost(
    directory: Path, gate: SingleProcessMaterialWriteGate, physical: FileDevRootLease.W06RealityWitness,
    grant: Sql16DevSmartCompraGrant, requireFresh: () -> Unit, quarantine: (Throwable) -> Unit,
    afterCommit: () -> Unit, block: (Sql16DevSmartCompraHost) -> T,
): T {
    val resources = mutableListOf<AutoCloseable>()
    val thread = Thread.currentThread()
    var live = true
    var primary: Throwable? = null
    fun requireHost() {
        check(live && Thread.currentThread() === thread && grant.isCurrent())
        requireFresh()
        check(physical.requireRealityFile(gate, grant.command.generation.id, grant.command.generation.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    fun <R : AutoCloseable> retain(open: () -> R): R = try {
        open().also { resources.add(it) }
    } catch (failure: Throwable) {
        if (failure.suppressed.isNotEmpty()) runCatching { quarantine(failure) }
        throw failure
    }
    val fence = ProductChatCommitFence { write ->
        var invoked = false
        grant.fence.commitWhileCurrent {
            check(!invoked); requireHost(); write(); invoked = true
        }
        check(invoked)
    }
    try {
        requireHost()
        val native = BundledSQLiteDriver()
        for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot {
            it == GenerationStoreFiles.REALITY || it == GenerationStoreFiles.WORKSPACE
        }) {
            val db = retain { native.open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW) }
            Sql16DevOfflineStageValidation.requireHealthyDatabase(db,
                Sql16DevOfflineStageValidation.expectedVersion(name, target = true))
        }
        val catalog = BuiltInContractCatalog.create()
        val contract = checkNotNull(catalog.current(grant.command.operation))
        val reviewId = "smartcompra:" + CanonicalHashBuilder.domain("faro.smartcompra.review.v1")
            .string("principal", grant.command.principal).string("chat", grant.chat.value)
            .string("generation", grant.command.generation.id).string("sequence", grant.command.generation.sequence.toString())
            .string("request", grant.requestId).string("source", grant.sourceReviewId.orEmpty()).sha256Hex()
        val admission = Sql16DevSmartCompraWriteAdmission(physical, gate, grant.command, contract, reviewId,
            ::requireHost, quarantine, if (grant.receiptOnly) null else fence)
        val workspace = retain { ConversationWorkspaceStore.openSql16SmartCompraDevExisting(
            directory.resolve(GenerationStoreFiles.WORKSPACE).toString(),
            CanonicalPreparedPlanEnvelopeVerifier, gate, ::requireHost) }
        val reality = retain { RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
            planningStage8 = true, materialWriteGate = gate, householdActive16DevReadOnly = { requireHost(); true },
            smartCompraSql16Dev = admission) }
        val health = reality.maintenance.inspect()
        check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
        requireHost()
        return block(ExactSmartCompraHost(workspace, reality, grant, catalog, contract, reviewId,
            fence, ::requireHost, afterCommit)).also { requireHost() }
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        live = false
        closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
    }
}

private class ExactSmartCompraHost(
    private val workspace: ConversationWorkspaceStore,
    private val reality: RealityStore,
    private val grant: Sql16DevSmartCompraGrant,
    private val catalog: OperationContractLookupPort,
    contract: OperationContractDescriptor,
    private val reviewId: String,
    private val fence: ProductChatCommitFence,
    private val requireHost: () -> Unit,
    private val afterCommit: () -> Unit,
) : Sql16DevSmartCompraHost {
    private val exact = ApplyPlanNode(PlanNodeId("smartcompra-exact"),
        PreparedOperation(contract, grant.command.payload, DependencyStampSet.empty(), grant.command.exactIdempotencyKey(reviewId)), emptySet())
    private val plan = PreparedPlan.of(exact)
    private val envelope = PreparedPlanEnvelopeCodec.encode(plan)
    private fun denied() = ReviewedConversationApplyResult.Denied("smartcompra_exact_admission")
    private fun selected(): Boolean {
        requireHost()
        return workspace.snapshot().workspace.activeConversationId == grant.chat
    }
    private fun current(): Pair<Long, ConversationPlanReviewSnapshot?>? {
        if (!selected()) return null
        val revision = workspace.snapshot().revision
        val row = workspace.snapshotSelectedPlanReview(grant.chat, reviewId, revision) ?: return null
        if (row.second?.planFingerprint?.let { it != plan.planFingerprint } == true) return null
        return revision to row.second
    }
    private fun undoOrigin(intent: UndoExecuteIntent): HouseholdStockUndoCommittedOrigin? {
        requireHost()
        val command = grant.command as? Sql16DevSmartCompraCommand.Undo ?: return null
        if (intent != command.intent || !selected()) return null
        val source = workspace.snapshotSelectedPlanReview(grant.chat, intent.sourceReview.reviewId,
            workspace.snapshot().revision)?.second ?: return null
        if (source.state != ConversationPlanReviewState.COMMITTED || source.context() != intent.sourceReview ||
            source.receipt != intent.sourceReceipt) return null
        val closed = workspace.loadCommitted(source.context()) ?: return null
        val node = runCatching { PreparedPlanEnvelopeCodec.decode(closed.envelope()).applyPlan.nodesInTopologicalOrder().single() }
            .getOrNull() ?: return null
        val op = node.preparedOperation
        if (node.nodeId != PlanNodeId("smartcompra-exact") || node.dependsOn.isNotEmpty() ||
            op.contract != catalog.current(HouseholdStockReceiveReview.OPERATION) ||
            op.idempotencyKey != IdempotencyKey(source.reviewId) ||
            op.payload != intent.originalCreatePayload || op.payload != command.source.payload) return null
        val receipt = intent.sourceReceipt
        val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return null
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != source.planFingerprint ||
            receipt.planFingerprint != source.planFingerprint ||
            reality.executionReceiptLookup.find(receipt.transactionId) != receipt ||
            !reality.smartCompraUndoSourceMatches()) return null
        return HouseholdStockUndoCommittedOrigin(source.context(), receipt, command.source)
    }

    private fun undoReady(command: Sql16DevSmartCompraCommand.Undo): Boolean {
        if (grant.receiptOnly) return false
        fun currentContext(): HouseholdStockReceiveDevContext? =
            if (grant.isCurrent()) HouseholdStockReceiveDevContext(command.principal, command.epoch,
                command.generation, isolatedDev = true, foreground = true) else null
        val context = currentContext() ?: return false
        val admission = HouseholdStockUndoDevAdmission(catalog, ::currentContext,
            TrustedStockUndoCommittedOriginPort(::undoOrigin),
            TrustedStockUndoPositionPort { id ->
                if (id != command.intent.targetObjectId) null else reality.smartCompraUndoPosition()?.let { row ->
                    HouseholdStockUndoCurrentPosition(row.generation, row.principal, row.receiptId,
                        row.purchaseRef, row.stockItemRef, HouseholdNeedQuantity(row.quantityThousandths.toLong(),
                            HouseholdNeedUnit.valueOf(row.unit)), row.ledgerRevision, row.netReceivedThousandths, row.receivedAtMs)
                }
            },
            HouseholdStockUndoDevConsentPort { request ->
                !grant.receiptOnly && grant.isCurrent() && request.intent == command.intent &&
                    request.undoIntentKey == command.undoIntentKey && request.expectedLedgerRevision == command.ledgerRevision
            })
        return admission.review(HouseholdStockUndoDevRequest(context, command.intent,
            command.undoIntentKey, command.ledgerRevision)) is HouseholdStockUndoDevDecision.ReviewOnly
    }

    /** New Undo must revalidate provenance and current position. Recovery checks immutable origin only. */
    private fun readyForApply(): Boolean {
        val command = grant.command
        return (if (command is Sql16DevSmartCompraCommand.Undo) undoReady(command) else sourceProven()) &&
            reality.canApplyExactSmartCompraDevOnly()
    }

    private fun sourceProven(): Boolean {
        if (grant.command is Sql16DevSmartCompraCommand.Undo)
            return undoOrigin(grant.command.intent) != null
        val receive = grant.command as? Sql16DevSmartCompraCommand.Receive ?: return true
        val sourceId = checkNotNull(grant.sourceReviewId)
        val source = workspace.snapshotSelectedPlanReview(grant.chat, sourceId, workspace.snapshot().revision)?.second
            ?: return false
        if (source.state != ConversationPlanReviewState.COMMITTED) return false
        val closed = workspace.loadCommitted(source.context()) ?: return false
        val node = runCatching { PreparedPlanEnvelopeCodec.decode(closed.envelope()).applyPlan.nodesInTopologicalOrder().single() }
            .getOrNull() ?: return false
        val operation = node.preparedOperation
        if (operation.contract != catalog.current(ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview.OPERATION) ||
            operation.idempotencyKey != IdempotencyKey(sourceId)) return false
        val purchase = ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview.decode(operation.payload) ?: return false
        val req = receive.review.request
        if (purchase.generation != receive.generation || purchase.principal != receive.principal ||
            purchase.purchaseRef != req.purchaseReference || purchase.itemRef != req.stockItem ||
            purchase.quantity.unit != req.quantity.unit || req.purchaseRevision != 1L) return false
        val receipt = source.receipt ?: return false
        val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return false
        return attempt.state == ApplyAttemptJournalState.COMMITTED && attempt.planFingerprint == source.planFingerprint &&
            receipt.planFingerprint == source.planFingerprint && reality.executionReceiptLookup.find(receipt.transactionId) == receipt &&
            reality.smartCompraSourceMatches(purchase)
    }

    override fun submit(): ConversationPlanReviewSnapshot? {
        if (grant.receiptOnly || !selected() || smartCompraHasBlockingReview(workspace, reviewId)) return null
        val before = workspace.snapshot()
        val (token, previous) = workspace.snapshotSelectedPlanReview(grant.chat, reviewId, before.revision) ?: return null
        if (previous != null) return previous.takeIf { it.planFingerprint == plan.planFingerprint }
        if (!readyForApply()) return null
        val text = when (val c = grant.command) {
            is Sql16DevSmartCompraCommand.Purchase -> "Registrar compra DEV de " +
                java.math.BigDecimal.valueOf(c.review.quantity.thousandths, 3).stripTrailingZeros().toPlainString() + " " + c.review.quantity.unit.name + " de " + c.review.itemRef +
                " · " + c.review.purchaseRef + " · No aumenta stock ni registra pago"
            is Sql16DevSmartCompraCommand.Receive -> "Registrar recepción DEV de " +
                java.math.BigDecimal.valueOf(c.review.request.quantity.thousandths, 3).stripTrailingZeros().toPlainString() + " " + c.review.request.quantity.unit.name +
                " · " + c.review.request.stockItem + " · " + c.review.request.purchaseReference
            is Sql16DevSmartCompraCommand.Undo -> "Deshacer recepción DEV de " +
                java.math.BigDecimal.valueOf(c.source.request.quantity.thousandths, 3).stripTrailingZeros().toPlainString() +
                " " + c.source.request.quantity.unit.name + " de " + c.source.request.stockItem +
                " · Recibo original: " + c.intent.sourceReceipt.receiptId.value + " · Resta stock recibido; no cancela compra ni paga"
        }
        val saved = workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(
            grant.chat, reviewId, token, before.revision, plan.planFingerprint, text,
            envelope, IdempotencyKey("draft:$reviewId")), fence)
        return (saved as? WorkspacePlanReviewWriteResult.Saved)?.review
    }
    override fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot? {
        if (grant.receiptOnly || smartCompraHasBlockingReview(workspace, reviewId)) return null
        val (revision, candidate) = current() ?: return null
        if (candidate == null || candidate.context() != context || candidate.state != ConversationPlanReviewState.PENDING ||
            !readyForApply()) return null
        return (workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(
            ConversationPlanReviewIntent.Approve(context), IdempotencyKey("approve:$reviewId")), revision, fence)
            as? WorkspacePlanReviewWriteResult.Saved)?.review
    }
    override fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        if (grant.receiptOnly || smartCompraHasBlockingReview(workspace, reviewId)) return denied()
        val (_, row) = current() ?: return denied()
        if (row == null || row.context() != context) return denied()
        if (row.state != ConversationPlanReviewState.APPROVED) return recover()
        if (workspace.load(context)?.envelope()?.contentEquals(envelope) != true ||
            !readyForApply()) return denied()
        return try { coordinator(context).apply(context) } catch (_: IllegalStateException) {
            ReviewedConversationApplyResult.RecoveryRequired
        }
    }
    override fun recover(): ReviewedConversationApplyResult {
        val (_, row) = current() ?: return denied()
        row ?: return ReviewedConversationApplyResult.RecoveryRequired
        val context = row.context()
        val savedEnvelope = if (row.state == ConversationPlanReviewState.COMMITTED) workspace.loadCommitted(context)?.envelope()
            else workspace.load(context)?.envelope()
        if (savedEnvelope?.contentEquals(envelope) != true) return denied()
        if (row.state !in setOf(ConversationPlanReviewState.COMMITTED, ConversationPlanReviewState.APPLYING,
                ConversationPlanReviewState.RECOVERING_UNKNOWN)) return ReviewedConversationApplyResult.RecoveryRequired
        val tx = row.transactionId ?: return ReviewedConversationApplyResult.RecoveryRequired
        val attempt = reality.applyAttemptLookup.find(tx) ?: return ReviewedConversationApplyResult.RecoveryRequired
        val receipt = reality.executionReceiptLookup.find(tx) ?: return ReviewedConversationApplyResult.RecoveryRequired
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || receipt.transactionId != tx ||
            attempt.planFingerprint != plan.planFingerprint || receipt.planFingerprint != plan.planFingerprint ||
            !sourceProven() || !reality.smartCompraEffectMatches()) return ReviewedConversationApplyResult.RecoveryRequired
        requireHost()
        return if (row.state == ConversationPlanReviewState.COMMITTED && row.receipt == receipt)
            ReviewedConversationApplyResult.Committed(receipt, row)
        else coordinator(context).reconcileCommittedOnly(context)
    }
    private fun coordinator(context: ConversationPlanReviewContext): ReviewedConversationApplyCoordinator {
        var promoted: ApplyAttemptIdentity? = null
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                requireHost()
                if (intent is ConversationPlanReviewIntent.ObserveCommitted) afterCommit()
                var result: ConversationReviewDecision? = null
                fence.commitWhileCurrent {
                    if (selected() && intent.context.reviewId == reviewId)
                        result = workspace.advance(intent, key, attempts, receipts)
                    else result = ConversationReviewDecision.StaleOrUnavailable
                }
                return checkNotNull(result)
            }
        }
        val binding = object : OperationBindingPort, OperationRevalidationPort {
            override val operationId = exact.preparedOperation.contract.operationId
            override val descriptor = OperationBindingDescriptor(operationId, exact.preparedOperation.contract.canonicalExecutor, ExecutionProfile.REALITY_MUTATION)
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                requireHost()
                return if (!grant.receiptOnly && preparedOperation == exact.preparedOperation &&
                    reality.canApplyExactSmartCompraDevOnly()) OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "smartcompra_stale")
            }
            override fun execute(preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope): OperationBindingExecutionResult {
                requireHost()
                return if (!grant.receiptOnly && preparedOperation == exact.preparedOperation &&
                    reality.applyExactSmartCompraDevOnly(transactionScope, grant.nowMs()))
                    OperationBindingExecutionResult.Completed else OperationBindingExecutionResult.Rejected("smartcompra_stale")
            }
        }
        val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, scope ->
            requireHost()
            !grant.receiptOnly && candidate.planFingerprint == plan.planFingerprint && identity == promoted &&
                node == exact && scope.transactionId == identity.transactionId
        }
        val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, scope ->
            nodes.singleOrNull() == exact && receipt.planFingerprint == plan.planFingerprint &&
                receipt.transactionId == identity.transactionId && authorize.isAuthorized(candidate, identity, exact, scope)
        }
        val identities = ApplyAttemptIdentityPort { candidate ->
            requireHost()
            val loaded = workspace.load(context)
            check(!grant.receiptOnly && selected() && candidate.planFingerprint == plan.planFingerprint &&
                loaded?.review?.state == ConversationPlanReviewState.APPROVED && loaded.envelope().contentEquals(envelope))
            reality.applyAttemptIdentities.resolve(candidate)
        }
        return ReviewedConversationApplyCoordinator(trusted, PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identities, reality.executionReceiptLookup), ApplyPreflightGate(catalog, reality, listOf(binding)),
            ApplyBindingResolutionGate(listOf(binding)), ApplyTransactionExecutor(reality, reality, authorize, final),
            reality.applyAttemptLookup, reality.executionReceiptLookup) { applying, identity ->
            requireHost()
            val loaded = workspace.load(applying.context())
            val ok = !grant.receiptOnly && selected() && readyForApply() && applying.state == ConversationPlanReviewState.APPLYING &&
                applying.reviewId == reviewId && applying.planFingerprint == plan.planFingerprint &&
                applying.transactionId == identity.transactionId && loaded?.review == applying &&
                loaded.envelope().contentEquals(envelope)
            if (ok) { reality.promoteSql16SmartCompraDevOnly(identity); promoted = identity }
            ok
        }
    }
}

/** Beta N035 uses the existing SQL16 receiver and exact AtomicApply path.
 * The independently pinned W06/W07 read core proves the original compound
 * receipt before the narrow stock admission is opened under the same lease. */
internal fun useBetaStockReceiptHost(
    directory: Path, gate: SingleProcessMaterialWriteGate, physical: FileDevRootLease.BetaRealityWitness,
    action: BetaStockReceiptAction, command: Sql16DevSmartCompraCommand.Receive, reviewId: String,
    requireHost: () -> Unit, quarantine: (Throwable) -> Unit,
    workspaceFence: ProductChatCommitFence, reserveFence: ProductChatCommitFence,
    realityFence: ProductChatCommitFence, afterBegin: () -> Unit, beforeCommit: () -> Unit,
    afterCommit: () -> Unit,
): BetaStockReceiptResult {
    val resources=mutableListOf<AutoCloseable>()
    var primary:Throwable?=null
    fun <R:AutoCloseable> opened(open:()->R):R {
        requireHost()
        val r=open();resources.add(r);requireHost();return r
    }
    fun retire(r:AutoCloseable) {
        resources.remove(r);closePinnedHouseholdStoresDevOnly(listOf(r),null,quarantine)
        requireHost()
    }
    try {
        val catalog=BuiltInContractCatalog.create()
        val workspaceFile=directory.resolve(GenerationStoreFiles.WORKSPACE).toString()
        val origin=action.sourceContext
        val historyHandle=opened {
            ConversationWorkspaceStore.openBetaCombinedPurchaseReviewExistingDev(workspaceFile,
                CanonicalPreparedPlanEnvelopeVerifier,gate,requireHost,action.chat,origin.reviewId,origin.planFingerprint)
        }
        val originPlan=historyHandle.loadCommitted(origin) ?: return BetaStockReceiptResult.Denied
        val receipt=originPlan.review.receipt ?: return BetaStockReceiptResult.Denied
        if(receipt.receiptId!=action.sourceReceipt || originPlan.review.context()!=origin ||
            originPlan.review.state!=ConversationPlanReviewState.COMMITTED ||
            originPlan.review.transactionId!=receipt.transactionId || receipt.planFingerprint!=origin.planFingerprint)
            return BetaStockReceiptResult.Denied
        val plan=PreparedPlanEnvelopeCodec.decode(originPlan.envelope())
        if(plan.planFingerprint!=origin.planFingerprint)return BetaStockReceiptResult.Denied
        val nodes=plan.applyPlan.nodesInTopologicalOrder()
        val purchaseNode=nodes.singleOrNull { it.nodeId==PlanNodeId("w06.purchase") } ?: return BetaStockReceiptResult.Denied
        val op=purchaseNode.preparedOperation
        if(op.contract!=catalog.current(HouseholdManualPurchaseReview.OPERATION))return BetaStockReceiptResult.Denied
        val purchase=HouseholdManualPurchaseReview.decode(op.payload) ?: return BetaStockReceiptResult.Denied
        val request=command.review.request
        if(purchase.generation!=command.generation || purchase.principal!=command.principal ||
            purchase.purchaseRef!=request.purchaseReference || purchase.itemRef!=request.stockItem ||
            purchase.quantity.unit!=request.quantity.unit || request.quantity.thousandths>purchase.quantity.thousandths)
            return BetaStockReceiptResult.Denied
        val paid=op.dependencyStamps.asCanonicalList().singleOrNull {
            it.authorityBoundary.value=="w07-paid-terms" && it.dependencyKey.value==origin.reviewId+":settled"
        }
        val financed=nodes.any { it.preparedOperation.contract.operationId.value=="finance.schedule.create" }
        if(financed!=(action.sourceScheduleAccount!=null) || (financed && paid!=null))
            return BetaStockReceiptResult.Denied
        val core=opened { RealityW06Sql16PinnedCore.openBeta(physical,gate,command.generation,command.principal,
            System::currentTimeMillis,requireHost,quarantine,w07PaidMode=paid!=null,w07FinancedMode=financed) }
        val history=TrustedCommittedConversationPlanReadPort {
            supplied -> requireHost()
            if(supplied!=origin)null else historyHandle.loadCommitted(supplied)?.takeIf {
                it.envelope().contentEquals(originPlan.envelope()) && it.review.receipt==receipt
            }
        }
        val proved=if(paid==null)core.proveBetaCommitted(origin,history,PreparedPlanEnvelopeCodec::decode,action.sourceScheduleAccount)
            else core.proveW07CashOrigin(origin,history,PreparedPlanEnvelopeCodec::decode,paid.observedValue.value)
        if(proved!=receipt)return BetaStockReceiptResult.Denied
        retire(core);retire(historyHandle)
        val contract=checkNotNull(catalog.current(command.operation))
        val writable=action.gesture==BetaStockReceiptGesture.APPLY
        val admission=Sql16DevSmartCompraWriteAdmission(null,gate,command,contract,reviewId,requireHost,quarantine,
            realityFence.takeIf { writable },betaPhysical=physical,betaReservationFence=reserveFence.takeIf { writable },
            betaBeforeCommit=beforeCommit)
        val workspace=opened { ConversationWorkspaceStore.openSql16SmartCompraDevExisting(workspaceFile,
            CanonicalPreparedPlanEnvelopeVerifier,gate,requireHost) }
        val reality=opened { RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),planningStage8=true,
            materialWriteGate=gate,householdActive16DevReadOnly={requireHost();true},smartCompraSql16Dev=admission) }
        val health=reality.maintenance.inspect()
        check(health.schemaVersion==16 && health.integrityHealthy && health.foreignKeysHealthy)
        if(!reality.smartCompraSourceMatches(purchase))return BetaStockReceiptResult.Denied
        var revision=action.expectedWorkspaceRevision
        val node=ApplyPlanNode(PlanNodeId("smartcompra-exact"),
            PreparedOperation(contract,command.payload,DependencyStampSet.empty(),command.exactIdempotencyKey(reviewId)),emptySet())
        val canonical=PreparedPlan.of(node)
        val envelope=PreparedPlanEnvelopeCodec.encode(canonical)
        fun selected():Boolean {
            requireHost();val snap=workspace.snapshot()
            return snap.revision==revision && snap.workspace.activeConversationId==action.chat
        }
        fun canApply()=reality.smartCompraSourceMatches(purchase) && reality.canApplyExactSmartCompraDevOnly()
        if(!selected())return BetaStockReceiptResult.Denied
        val selected=workspace.snapshotSelectedPlanReview(action.chat,reviewId,revision) ?: return BetaStockReceiptResult.Denied
        val token=selected.first
        val previous=selected.second
        fun observed(row:ConversationPlanReviewSnapshot,r:ExecutionReceipt?=null):BetaStockReceiptResult {
            requireHost()
            return BetaStockReceiptResult.Observed(BetaStockReceiptDisplay(row.context(),workspace.snapshot().revision,row.state,r))
        }
        if(action.gesture==BetaStockReceiptGesture.OPEN_REVIEW) {
            if(previous!=null)return if(previous.planFingerprint==canonical.planFingerprint &&
                previous.state in setOf(ConversationPlanReviewState.PENDING,ConversationPlanReviewState.APPROVED))
                observed(previous) else BetaStockReceiptResult.Denied
            if(!canApply())return BetaStockReceiptResult.Denied
            val label="Recepción DEV de "+java.math.BigDecimal.valueOf(request.quantity.thousandths,3)
                .stripTrailingZeros().toPlainString()+" "+request.quantity.unit.name+" de "+request.stockItem+
                " · Compra "+request.purchaseReference+" · Sin movimiento financiero"
            val saved=workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(action.chat,reviewId,token,revision,
                canonical.planFingerprint,label,envelope,IdempotencyKey("draft:"+reviewId)),workspaceFence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return BetaStockReceiptResult.Denied
            return observed(saved.review)
        }
        val row=previous ?: return BetaStockReceiptResult.Denied
        val ctx=row.context()
        val supplied=checkNotNull(action.reviewContext)
        if(supplied.reviewId!=reviewId || supplied.authorityToken!=token || supplied.planFingerprint!=canonical.planFingerprint ||
            row.planFingerprint!=canonical.planFingerprint ||
            (action.gesture!=BetaStockReceiptGesture.RECOVER && supplied!=ctx))return BetaStockReceiptResult.Denied
        if(action.gesture==BetaStockReceiptGesture.APPROVE || action.gesture==BetaStockReceiptGesture.DISCARD) {
            if(row.state!=ConversationPlanReviewState.PENDING ||
                (action.gesture==BetaStockReceiptGesture.APPROVE && !canApply()))return BetaStockReceiptResult.Denied
            val transition=if(action.gesture==BetaStockReceiptGesture.APPROVE)ConversationPlanReviewIntent.Approve(ctx)
                else ConversationPlanReviewIntent.Discard(ctx)
            val changed=workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(transition,
                IdempotencyKey("beta-stock:"+CanonicalHashBuilder.domain("faro.beta.stock.transition.v1")
                    .string("gesture",action.gesture.name).string("id",reviewId)
                    .string("revision",ctx.expectedRevision.toString()).sha256Hex())),revision,workspaceFence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return BetaStockReceiptResult.Denied
            return observed(changed.review)
        }
        val verified=ExecutionReceiptLookupPort { tx -> reality.proveBetaStockReceipt(tx,canonical.planFingerprint) }
        val saved=if(row.state==ConversationPlanReviewState.COMMITTED) workspace.loadCommitted(ctx)?.envelope()
            else workspace.load(ctx)?.envelope()
        if(saved?.contentEquals(envelope)!=true)return BetaStockReceiptResult.Denied
        if(action.gesture==BetaStockReceiptGesture.RECOVER && row.state==ConversationPlanReviewState.COMMITTED) {
            val original=row.receipt ?: return BetaStockReceiptResult.Unknown
            return if(verified.find(original.transactionId)==original)observed(row,original)else BetaStockReceiptResult.Unknown
        }
        if(action.gesture==BetaStockReceiptGesture.RECOVER &&
            row.state !in setOf(ConversationPlanReviewState.APPLYING,ConversationPlanReviewState.RECOVERING_UNKNOWN))
            return BetaStockReceiptResult.Unknown
        if(writable && (row.state!=ConversationPlanReviewState.APPROVED || !canApply()))
            return BetaStockReceiptResult.Denied
        var promoted:ApplyAttemptIdentity?=null
        var finalized=false
        val trusted=object:TrustedConversationApplyReviewPort by workspace {
            override fun load(context:ConversationPlanReviewContext):TrustedApprovedConversationPlan? {
                if(!selected() || context.reviewId!=reviewId)return null
                return workspace.load(context)?.takeIf { it.envelope().contentEquals(envelope) }
            }
            override fun advance(intent:ConversationPlanReviewIntent,key:IdempotencyKey,
                attempts:ApplyAttemptLookupPort,receipts:ExecutionReceiptLookupPort):ConversationReviewDecision {
                requireHost()
                if(!selected() || intent.context.reviewId!=reviewId)return ConversationReviewDecision.StaleOrUnavailable
                if(intent is ConversationPlanReviewIntent.ObserveCommitted && writable)afterCommit()
                val result=workspace.advanceBetaStockReceipt(intent,key,attempts,receipts,revision,workspaceFence)
                if(result is ConversationReviewDecision.Saved && !result.replayed) {
                    val newRevision=workspace.snapshot().revision;check(newRevision>revision);revision=newRevision
                    if(intent is ConversationPlanReviewIntent.BeginApply)afterBegin()
                }
                return result
            }
        }
        val binding=object:OperationBindingPort,OperationRevalidationPort {
            override val operationId=command.operation
            override val descriptor=OperationBindingDescriptor(operationId,contract.canonicalExecutor,ExecutionProfile.REALITY_MUTATION)
            override fun revalidate(preparedOperation:PreparedOperation):OperationRevalidationResult {
                requireHost()
                return if(writable && preparedOperation==node.preparedOperation && canApply())OperationRevalidationResult.Valid
                    else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED,"beta_stock_stale")
            }
            override fun execute(preparedOperation:PreparedOperation,transactionScope:RealityTransactionScope):OperationBindingExecutionResult {
                requireHost()
                return if(writable && preparedOperation==node.preparedOperation &&
                    reality.applyExactSmartCompraDevOnly(transactionScope,System.currentTimeMillis()))OperationBindingExecutionResult.Completed
                    else OperationBindingExecutionResult.Rejected("beta_stock_stale")
            }
        }
        val authorize=ApplyTransactionAuthorizationPort { candidate,identity,n,scope ->
            requireHost();writable && !finalized && promoted==identity && candidate.planFingerprint==canonical.planFingerprint &&
                n==node && scope.transactionId==identity.transactionId
        }
        val final=ApplyTransactionFinalCommitGate { candidate,identity,r,nodesInScope,scope ->
            (nodesInScope.singleOrNull()==node && r.transactionId==identity.transactionId &&
                r.planFingerprint==candidate.planFingerprint && authorize.isAuthorized(candidate,identity,node,scope))
                .also { if(it)finalized=true }
        }
        val identities=ApplyAttemptIdentityPort { candidate ->
            check(writable && selected() && candidate.planFingerprint==canonical.planFingerprint && canApply())
            val current=workspace.load(ctx);check(current?.review?.state==ConversationPlanReviewState.APPROVED &&
                current.envelope().contentEquals(envelope))
            reality.reserveBetaStockReceipt(candidate)
        }
        val coordinator=ReviewedConversationApplyCoordinator(trusted,PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identities,verified),ApplyPreflightGate(catalog,reality,listOf(binding)),
            ApplyBindingResolutionGate(listOf(binding)),ApplyTransactionExecutor(reality,reality,authorize,final),
            reality.applyAttemptLookup,verified) { applying,identity ->
            requireHost()
            val loaded=workspace.load(applying.context())
            val ok=writable && selected() && canApply() && applying.state==ConversationPlanReviewState.APPLYING &&
                applying.transactionId==identity.transactionId && applying.planFingerprint==canonical.planFingerprint &&
                loaded?.review==applying && loaded.envelope().contentEquals(envelope)
            if(ok){reality.promoteSql16SmartCompraDevOnly(identity);promoted=identity};ok
        }
        return when(val r=if(writable)coordinator.apply(ctx) else coordinator.reconcileCommittedOnly(ctx)) {
            is ReviewedConversationApplyResult.Committed -> observed(r.review,r.receipt)
            is ReviewedConversationApplyResult.Denied -> BetaStockReceiptResult.Denied
            ReviewedConversationApplyResult.RecoveryRequired -> BetaStockReceiptResult.Unknown
        }
    } catch(failure:Throwable) { primary=failure;throw failure }
    finally { closePinnedHouseholdStoresDevOnly(resources,primary,quarantine) }
}
