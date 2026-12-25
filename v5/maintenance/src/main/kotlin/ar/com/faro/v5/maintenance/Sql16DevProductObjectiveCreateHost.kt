package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult

/** Private Product DEV composition only; this is not a general Objective port. */
object Sql16DevProductObjectiveCreateHost {
    /** One local JVM workspace with a gate we own. Not a wrapper around a caller's store. */
    internal class CanonicalWorkspace private constructor(
        private val gate: SingleProcessMaterialWriteGate,
        private val store: ConversationWorkspaceStore,
    ) : AutoCloseable {
        fun <T> exclusively(block: (ConversationWorkspaceStore) -> T): T =
            gate.withQuiescedMaterialWrites { block(store) }

        override fun close() = gate.withQuiescedMaterialWrites { store.close() }

        companion object {
            fun openFresh(path: java.nio.file.Path): CanonicalWorkspace {
                check(java.nio.file.Files.notExists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                val gate = SingleProcessMaterialWriteGate()
                val store = ConversationWorkspaceStore.withPlanVerifier(path.toString(),
                    ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate)
                return CanonicalWorkspace(gate, store)
            }
        }
    }

    enum class Gesture { OPEN, APPROVE, DISCARD, APPLY, RECOVER }

    internal data class Grant(
        val principal: String,
        val epoch: Long,
        val form: ObjectiveReviewedEdit?,
        val expectedRevision: Long,
        val isCurrent: () -> Boolean,
    ) {
        init {
            require(principal.isNotBlank() && epoch > 0L && expectedRevision >= 0L)
            require(expectedRevision == 0L)
        }
    }

    data class Proof(
        val reviewId: String,
        val workspaceIdentity: String,
        val transaction: String,
        val fingerprint: String,
        val receipt: String,
        val realityDigest: String,
    )

    data class Display(val title: String, val context: ConversationPlanReviewContext,
        val workspaceRevision: Long, val state: ConversationPlanReviewState, val intent: ObjectiveEditIntent, val receiptId: String? = null)

    private val catalog = BuiltInContractCatalog.create()
    private val operation = ObjectiveReviewOperations.CREATE
    internal val contract = checkNotNull(catalog.current(operation)).also {
        check(ObjectiveReviewOperations.allows(it))
    }

    internal fun execute(
        workspace: ConversationWorkspaceStore, workspaceIdentity: String, mounted: RealityStore?,
        custody: String, grant: Grant, action: Gesture, previous: Display?, proof: Proof?,
        freshness: () -> Unit, fence: ProductChatCommitFence, setProofScope: (String, String) -> Unit,
        afterCommit: () -> Unit,
        android: Boolean = false,
    ): Display? {
        freshness()
        val before = workspace.snapshot()
        val chat = before.workspace.activeConversationId ?: return null
        val title = before.workspace.conversations.singleOrNull { it.id == chat && !it.archived }?.title ?: return null
        val reviewId = "objetivos-m4b1:" +
            CanonicalHashBuilder.domain("faro.product.objective.create.review.v1")
            .string("workspace", workspaceIdentity).string("objective", custody).string("principal", grant.principal)
            .string("epoch", grant.epoch.toString()).string("target", Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET)
            .string("revision", grant.expectedRevision.toString()).string("chat", chat.value).sha256Hex()
        val (token, existing) = workspace.snapshotSelectedPlanReview(chat, reviewId, before.revision) ?: return null
        val scope = CanonicalHashBuilder.domain("faro.product.objective.create.workspace.v1")
            .string("workspace", workspaceIdentity).string("token", token).sha256Hex()
        setProofScope(reviewId, scope)
        // The owner holds the gate created with this Workspace across selection
        // and transition; the ordinary host-only trusted port checks the journal.
        // Do not reuse the p004c2-only entry point or namespace.
        fun advanceSelected(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
            attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort, revision: Long,
        ): ConversationReviewDecision {
            if (android) {
                freshness()
                return workspace.advanceProductObjectiveCreate(intent, key, attempts, receipts, revision, fence)
            }
            var result: ConversationReviewDecision? = null
            fence.commitWhileCurrent {
                check(result == null)
                freshness()
                val selected = workspace.snapshotSelectedPlanReview(chat, reviewId, revision)
                result = if (selected?.second?.context() == intent.context)
                    workspace.advance(intent, key, attempts, receipts)
                else ConversationReviewDecision.StaleOrUnavailable
            }
            return checkNotNull(result)
        }
        fun decode(row: ConversationPlanReviewSnapshot, revision: Long): ObjectiveEditIntent? {
            val bytes = workspace.productObjectiveCreateEnvelope(row.context(), revision) ?: return null
            val plan = PreparedPlanEnvelopeCodec.decode(bytes)
            val node = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
            val p = node.preparedOperation
            val intent = ObjectiveEditPayload.decode(p.payload) ?: return null
            return intent.takeIf { plan.planFingerprint == row.planFingerprint &&
                p.contract == contract && node.dependsOn.isEmpty() && p.dependencyStamps == DependencyStampSet.empty() &&
                p.idempotencyKey == IdempotencyKey(reviewId) && it.form.id.value == Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET &&
                it.expectedRevision == 0L }
        }
        fun display(row: ConversationPlanReviewSnapshot, revision: Long, receipt: ExecutionReceipt? = null): Display? =
            decode(row, revision)?.let { Display(title, row.context(), revision, row.state, it, receipt?.receiptId?.value) }
        if (proof != null) {
            val reality = checkNotNull(mounted)
            if (action != Gesture.OPEN && action != Gesture.RECOVER || proof.reviewId != reviewId ||
                proof.workspaceIdentity != scope || reality.productObjectiveCreateDigestDevOnly() != proof.realityDigest) return null
            val row = existing ?: return null
            val intent = decode(row, before.revision) ?: return null
            val snapshot = reality.objectivePersistence.read()
            if (snapshot.revision != 1L || snapshot.objectives.singleOrNull() != Sql16DevObjectiveCreateAdmission.createdRecord(intent)) return null
            val tx = row.transactionId ?: return null
            val receipt = reality.executionReceiptLookup.find(tx) ?: return null
            val attempt = reality.applyAttemptLookup.find(tx) ?: return null
            if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.transactionId != tx ||
                attempt.planFingerprint != row.planFingerprint || receipt.planFingerprint != row.planFingerprint ||
                tx.value != proof.transaction || row.planFingerprint.value != proof.fingerprint ||
                receipt.receiptId.value != proof.receipt || receipt.transactionId != tx) return null
            if (row.state == ConversationPlanReviewState.COMMITTED)
                return display(row, before.revision, receipt)?.takeIf { row.receipt == receipt }
            if (row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)) return null
            if (action != Gesture.RECOVER) return display(row, before.revision)
            freshness()
            val ack = advanceSelected(
                ConversationPlanReviewIntent.ObserveCommitted(row.context(), receipt),
                IdempotencyKey("$reviewId:ack"), reality.applyAttemptLookup, reality.executionReceiptLookup,
                before.revision,
            ) as? ConversationReviewDecision.Saved ?: return null
            return display(ack.review, workspace.snapshot().revision, receipt)?.takeIf {
                ack.review.state == ConversationPlanReviewState.COMMITTED && ack.review.receipt == receipt
            }
        }
        if (action == Gesture.RECOVER) return null
        if (action == Gesture.OPEN) {
            if (existing != null) return display(existing, before.revision)?.takeIf { existing.receipt == null }
            if (before.workspace.conversations.any { it.hasPendingReview }) return null
            val form = grant.form ?: return null
            check(form.id.value == Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET)
            val intent = ObjectiveEditIntent(0L, System.currentTimeMillis(), form)
            val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId("product-exact-objective-create"),
                PreparedOperation(contract, ObjectiveEditPayload.encode(intent), DependencyStampSet.empty(),
                    IdempotencyKey(reviewId)), emptySet()))
            val envelope = PreparedPlanEnvelopeCodec.encode(plan)
            val result = workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(
                chat, reviewId, token, before.revision, plan.planFingerprint,
                "Crear objetivo sintético DEV: " + form.title.value, envelope, IdempotencyKey("$reviewId:create"),
            ), fence) as? WorkspacePlanReviewWriteResult.Saved ?: return null
            return display(result.review, workspace.snapshot().revision)
        }
        val row = existing ?: return null
        val c = row.context()
        val intent = decode(row, before.revision) ?: return null
        if (previous == null || previous.context != c || previous.workspaceRevision != before.revision ||
            previous.intent != intent) return null
        if (action == Gesture.APPROVE || action == Gesture.DISCARD) {
            val transition = if (action == Gesture.APPROVE) ConversationPlanReviewIntent.Approve(c)
                else ConversationPlanReviewIntent.Discard(c)
            val result = workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(
                transition, IdempotencyKey("$reviewId:${action.name}:${c.expectedRevision}"),
            ), before.revision, fence) as? WorkspacePlanReviewWriteResult.Saved ?: return null
            return display(result.review, workspace.snapshot().revision)
        }
        if (action != Gesture.APPLY || row.state != ConversationPlanReviewState.APPROVED) return null
        val envelope = workspace.productObjectiveCreateEnvelope(c, before.revision) ?: return null
        if (workspace.load(c)?.envelope()?.contentEquals(envelope) != true) return null
        val plan = PreparedPlanEnvelopeCodec.decode(envelope)
        val reality = checkNotNull(mounted)
        if (reality.objectivePersistence.read() != ObjectiveSnapshot(0L, emptyList())) return null
        val exact = plan.applyPlan.nodesInTopologicalOrder().single()
        val binding = ObjectiveReviewedEditBinding(operation, reality.objectivePersistence, catalog)
        val revalidator = object : OperationRevalidationPort {
            override val operationId = operation
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                freshness()
                return if (preparedOperation == exact.preparedOperation && binding.revalidate(preparedOperation) == OperationRevalidationResult.Valid)
                    OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "product_objective_create_stale")
            }
        }
        var revision = before.revision
        var promoted: ApplyAttemptIdentity? = null
        val identityPort = ApplyAttemptIdentityPort { candidate ->
            freshness()
            check(candidate.planFingerprint == plan.planFingerprint)
            reality.applyAttemptIdentities.resolve(candidate)
        }
        val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, scopeTx ->
            freshness()
            candidate.planFingerprint == plan.planFingerprint && identity == promoted &&
                node == exact && scopeTx.transactionId == identity.transactionId
        }
        val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, tx ->
            nodes.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                receipt.planFingerprint == plan.planFingerprint && authorize.isAuthorized(candidate, identity, exact, tx)
        }
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                freshness()
                if (intent is ConversationPlanReviewIntent.ObserveCommitted) afterCommit()
                val result = advanceSelected(intent, key, attempts, receipts, revision)
                if (result is ConversationReviewDecision.Saved) revision = workspace.snapshot().revision
                return result
            }
        }
        val result = ReviewedConversationApplyCoordinator(
            trusted, PreparedPlanEnvelopeCodec::decode, ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
            ApplyPreflightGate(catalog, reality, listOf(revalidator)), ApplyBindingResolutionGate(listOf(binding)),
            ApplyTransactionExecutor(reality, reality, authorize, final),
            reality.applyAttemptLookup, reality.executionReceiptLookup,
        ) { applying, identity ->
            freshness()
            val ok = applying.reviewId == reviewId && applying.transactionId == identity.transactionId &&
                applying.planFingerprint == plan.planFingerprint && applying.state == ConversationPlanReviewState.APPLYING &&
                workspace.snapshotSelectedPlanReview(chat, reviewId, revision)?.second == applying
            if (ok) { reality.promoteSql16ObjectiveCreateDevOnly(identity); promoted = identity }
            ok
        }.apply(c)
        return when (result) {
            is ReviewedConversationApplyResult.Committed -> display(result.review, revision, result.receipt)
            else -> workspace.snapshotSelectedPlanReview(chat, reviewId, revision)?.second?.let { display(it, revision) }
        }
    }
}
