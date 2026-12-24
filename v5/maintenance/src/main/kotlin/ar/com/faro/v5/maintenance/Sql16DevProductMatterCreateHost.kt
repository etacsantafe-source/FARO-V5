package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult

/** Private Product DEV composition only; this is not a general Matter port. */
object Sql16DevProductMatterCreateHost {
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
        val form: MatterReviewForm?,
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
        val workspaceRevision: Long, val state: ConversationPlanReviewState, val intent: MatterReviewIntent, val receiptId: String? = null,
        val record: MatterRecord? = null, val before: MatterSnapshot? = null,
        val receipts: List<String> = emptyList(), val canUndo: Boolean = false)

    /** A fresh UI gesture requests a change; Undo is derived from authenticated history, not a caller payload. */
    data class MutationRequest(val change: MatterReviewChange? = null, val undo: Boolean = false) {
        init { require((change != null) != undo && change !is MatterReviewChange.Create) }
    }

    private val catalog = BuiltInContractCatalog.create()
    private val operation = MatterReviewOperations.CREATE
    internal val contract = checkNotNull(catalog.current(operation)).also {
        check(MatterReviewOperations.allows(it))
    }

    internal fun execute(
        workspace: ConversationWorkspaceStore, workspaceIdentity: String, mounted: RealityStore?,
        custody: String, grant: Grant, action: Gesture, previous: Display?, proof: Proof?,
        freshness: () -> Unit, fence: ProductChatCommitFence, setProofScope: (String, String) -> Unit,
        afterCommit: () -> Unit,
        android: Boolean = false,
        mutation: MutationRequest? = null, chain: List<Proof> = emptyList(),
    ): Display? {
        freshness()
        val before = workspace.snapshot()
        val chat = before.workspace.activeConversationId ?: return null
        val title = before.workspace.conversations.singleOrNull { it.id == chat && !it.archived }?.title ?: return null
        val reviewId = "asuntos-m4b1:" +
            CanonicalHashBuilder.domain("faro.product.matter.create.review.v1")
            .string("workspace", workspaceIdentity).string("matter", custody).string("principal", grant.principal)
            .string("epoch", grant.epoch.toString()).string("target", Sql16DevMatterCreateAdmission.PRODUCT_TARGET)
            .string("revision", grant.expectedRevision.toString()).string("chat", chat.value).sha256Hex()
        val (token, existing) = workspace.snapshotSelectedPlanReview(chat, reviewId, before.revision) ?: return null
        val scope = CanonicalHashBuilder.domain("faro.product.matter.create.workspace.v1")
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
                return workspace.advanceProductMatterCreate(intent, key, attempts, receipts, revision, fence)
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
        fun decode(row: ConversationPlanReviewSnapshot, revision: Long): MatterReviewIntent? {
            val bytes = workspace.productMatterCreateEnvelope(row.context(), revision) ?: return null
            val plan = PreparedPlanEnvelopeCodec.decode(bytes)
            val node = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
            val p = node.preparedOperation
            val intent = MatterReviewPayload.decode(p.payload) ?: return null
            return intent.takeIf { plan.planFingerprint == row.planFingerprint &&
                p.contract == contract && node.dependsOn.isEmpty() && p.dependencyStamps == DependencyStampSet.empty() &&
                p.idempotencyKey == IdempotencyKey(reviewId) && it.id.value == Sql16DevMatterCreateAdmission.PRODUCT_TARGET &&
                it.expectedRevision == 0L && it.change is MatterReviewChange.Create && it.undoOfSequence == null }
        }
        fun display(row: ConversationPlanReviewSnapshot, revision: Long, receipt: ExecutionReceipt? = null): Display? =
            decode(row, revision)?.let { intent ->
                Display(title, row.context(), revision, row.state, intent, receipt?.receiptId?.value,
                    intent.applyOn(MatterSnapshot(0L, emptyList())),
                    if (receipt != null) MatterSnapshot(1L, listOf(checkNotNull(intent.applyOn(MatterSnapshot(0L, emptyList())))))
                    else MatterSnapshot(0L, emptyList()), listOfNotNull(receipt?.receiptId?.value))
            }
        if (proof != null) {
            return executeChained(workspace, checkNotNull(mounted), title, before.revision, chat, token,
                custody, scope, reviewId, grant, action, previous, proof, chain, mutation, freshness, fence,
                setProofScope, afterCommit, android)
        }
        if (mutation != null || chain.isNotEmpty()) return null
        if (action == Gesture.RECOVER) return null
        if (action == Gesture.OPEN) {
            if (existing != null) return display(existing, before.revision)?.takeIf { existing.receipt == null }
            if (before.workspace.conversations.any { it.hasPendingReview }) return null
            val form = grant.form ?: return null
            val intent = MatterReviewIntent(MatterId.of(Sql16DevMatterCreateAdmission.PRODUCT_TARGET), 0L,
                System.currentTimeMillis(), MatterReviewChange.Create(form))
            val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId("product-exact-matter-create"),
                PreparedOperation(contract, MatterReviewPayload.encode(intent), DependencyStampSet.empty(),
                    IdempotencyKey(reviewId)), emptySet()))
            val envelope = PreparedPlanEnvelopeCodec.encode(plan)
            val result = workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(
                chat, reviewId, token, before.revision, plan.planFingerprint,
                "Crear asunto sintético DEV: " + form.title.value, envelope, IdempotencyKey("$reviewId:create"),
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
        val envelope = workspace.productMatterCreateEnvelope(c, before.revision) ?: return null
        if (workspace.load(c)?.envelope()?.contentEquals(envelope) != true) return null
        val plan = PreparedPlanEnvelopeCodec.decode(envelope)
        val reality = checkNotNull(mounted)
        if (reality.matterPersistence.read() != MatterSnapshot(0L, emptyList())) return null
        val exact = plan.applyPlan.nodesInTopologicalOrder().single()
        val binding = MatterReviewBinding(operation, reality.matterPersistence, catalog)
        val revalidator = object : OperationRevalidationPort {
            override val operationId = operation
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                freshness()
                return if (preparedOperation == exact.preparedOperation && binding.revalidate(preparedOperation) == OperationRevalidationResult.Valid)
                    OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "product_matter_create_stale")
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
            if (ok) { reality.promoteSql16MatterCreateDevOnly(identity); promoted = identity }
            ok
        }.apply(c)
        return when (result) {
            is ReviewedConversationApplyResult.Committed -> display(result.review, revision, result.receipt)
            else -> workspace.snapshotSelectedPlanReview(chat, reviewId, revision)?.second?.let { display(it, revision) }
        }
    }
    private fun inverse(last: MatterReviewIntent, prior: MatterRecord?, current: MatterRecord): MatterReviewChange? {
        if (last.undoOfSequence != null || prior == null) return null
        val reason = "Deshacer último cambio"
        return when (last.change) {
            is MatterReviewChange.Create -> null
            is MatterReviewChange.Edit -> MatterReviewChange.Edit(
                MatterReviewForm(prior.title, prior.detail, prior.details.priority, prior.details.reviewDate, prior.dueAtEpochMillis), reason)
            is MatterReviewChange.Snooze -> MatterReviewChange.Snooze(prior.dueAtEpochMillis, reason)
            is MatterReviewChange.Transition -> if (prior.status in nextMatterStates(current.status))
                MatterReviewChange.Transition(current.status, prior.status, reason) else null
        }
    }

    private fun executeChained(
        workspace: ConversationWorkspaceStore, reality: RealityStore, title: String, initialRevision: Long,
        chat: ConversationId, token: String, custody: String, scope: String, createId: String,
        grant: Grant, action: Gesture, previous: Display?, anchor: Proof, chain: List<Proof>, request: MutationRequest?,
        freshness: () -> Unit, fence: ProductChatCommitFence, setProofScope: (String, String) -> Unit,
        afterCommit: () -> Unit, android: Boolean,
    ): Display? {
        if (chain.size > 63 || anchor.reviewId != createId) return null
        val all = listOf(anchor) + chain
        if (all.any { it.workspaceIdentity != scope } ||
            all.map { it.reviewId }.toSet().size != all.size ||
            all.map { it.transaction }.toSet().size != all.size ||
            all.map { it.receipt }.toSet().size != all.size) return null
        val rows = workspace.productMatterMutationReviews(chat, initialRevision) ?: return null
        val original = workspace.snapshotSelectedPlanReview(chat, createId, initialRevision)?.second ?: return null
        fun envelope(row: ConversationPlanReviewSnapshot, revision: Long): ByteArray? =
            if (row.reviewId == createId) workspace.productMatterCreateEnvelope(row.context(), revision)
            else workspace.productMatterMutationEnvelope(row.context(), revision)
        fun plan(row: ConversationPlanReviewSnapshot, revision: Long): PreparedPlan? {
            val p = PreparedPlanEnvelopeCodec.decode(envelope(row, revision) ?: return null)
            val n = p.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
            val o = n.preparedOperation
            val intent = MatterReviewPayload.decode(o.payload) ?: return null
            val idOk = if (row.reviewId == createId) intent.change is MatterReviewChange.Create
                else intent.change !is MatterReviewChange.Create
            return p.takeIf { idOk && p.planFingerprint == row.planFingerprint &&
                catalog.current(intent.operation) == o.contract && MatterReviewOperations.allows(o.contract) &&
                n.dependsOn.isEmpty() && o.dependencyStamps == DependencyStampSet.empty() &&
                o.idempotencyKey == IdempotencyKey(row.reviewId) &&
                intent.id.value == Sql16DevMatterCreateAdmission.PRODUCT_TARGET }
        }
        fun intent(row: ConversationPlanReviewSnapshot, revision: Long): MatterReviewIntent? =
            plan(row, revision)?.applyPlan?.nodesInTopologicalOrder()?.single()?.preparedOperation?.payload?.let(MatterReviewPayload::decode)
        var snapshot = MatterSnapshot(0L, emptyList())
        var lastPrior: MatterRecord? = null
        var lastIntent: MatterReviewIntent? = null
        var lastRow: ConversationPlanReviewSnapshot? = null
        var lastReceipt: ExecutionReceipt? = null
        val receipts = mutableListOf<String>()
        fun legal(i: MatterReviewIntent): MatterRecord? {
            if (i.undoOfSequence != null) {
                val old = snapshot.matters.singleOrNull() ?: return null
                val last = lastIntent ?: return null
                if (i.undoOfSequence != old.details.history.last().sequence ||
                    i.change != inverse(last, lastPrior, old)) return null
            }
            return i.applyOn(snapshot)
        }
        for ((index, proof) in all.withIndex()) {
            freshness()
            val row = if (index == 0) original else rows.singleOrNull { it.reviewId == proof.reviewId } ?: return null
            val i = intent(row, initialRevision) ?: return null
            if (i.expectedRevision != index.toLong()) return null
            val next = legal(i) ?: return null
            val tx = row.transactionId ?: return null
            val receipt = reality.executionReceiptLookup.find(tx) ?: return null
            val attempt = reality.applyAttemptLookup.find(tx) ?: return null
            if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.transactionId != tx ||
                attempt.planFingerprint != row.planFingerprint || receipt.planFingerprint != row.planFingerprint ||
                tx.value != proof.transaction || row.planFingerprint.value != proof.fingerprint ||
                receipt.receiptId.value != proof.receipt || receipt.transactionId != tx) return null
            if (row.state == ConversationPlanReviewState.COMMITTED) {
                if (row.receipt != receipt) return null
            } else if (index != all.lastIndex || row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)) return null
            lastPrior = snapshot.matters.singleOrNull()
            lastIntent = i
            snapshot = MatterSnapshot(index + 1L, listOf(next))
            lastRow = row
            lastReceipt = receipt
            receipts += receipt.receiptId.value
        }
        if (reality.matterPersistence.read() != snapshot ||
            reality.productMatterCreateDigestDevOnly() != all.last().realityDigest) return null
        val latest = checkNotNull(lastRow)
        val latestIntent = checkNotNull(lastIntent)
        val record = snapshot.matters.single()
        val undo = inverse(latestIntent, lastPrior, record)
        val unlinked = rows.filter { row -> all.none { it.reviewId == row.reviewId } && row.state != ConversationPlanReviewState.DISCARDED }
        if (unlinked.size > 1 || unlinked.any { it.state == ConversationPlanReviewState.COMMITTED }) return null
        var revision = initialRevision
        fun advanceSelected(i: ConversationPlanReviewIntent, key: IdempotencyKey,
            attempts: ApplyAttemptLookupPort, receiptPort: ExecutionReceiptLookupPort): ConversationReviewDecision {
            freshness()
            if (android) return if (i.context.reviewId == createId)
                workspace.advanceProductMatterCreate(i, key, attempts, receiptPort, revision, fence)
            else workspace.advanceProductMatterMutation(i, key, attempts, receiptPort, revision, fence)
            var result: ConversationReviewDecision? = null
            fence.commitWhileCurrent {
                freshness()
                val selected = workspace.snapshotSelectedPlanReview(chat, i.context.reviewId, revision)
                result = if (selected?.second?.context() == i.context) workspace.advance(i, key, attempts, receiptPort)
                    else ConversationReviewDecision.StaleOrUnavailable
            }
            return checkNotNull(result)
        }
        fun shown(row: ConversationPlanReviewSnapshot, i: MatterReviewIntent, displayed: MatterRecord,
            verifiedReceipt: ExecutionReceipt? = null, historical: List<String> = receipts): Display =
            Display(title, row.context(), revision, row.state, i, verifiedReceipt?.receiptId?.value, displayed, snapshot,
                historical.toList(), row.state == ConversationPlanReviewState.COMMITTED && undo != null)
        if (latest.state != ConversationPlanReviewState.COMMITTED) {
            if (unlinked.isNotEmpty() || request != null || action !in setOf(Gesture.OPEN, Gesture.RECOVER)) return null
            if (action == Gesture.OPEN) return shown(latest, latestIntent, record).copy(canUndo = false)
            val receipt = checkNotNull(lastReceipt)
            val ack = advanceSelected(ConversationPlanReviewIntent.ObserveCommitted(latest.context(), receipt),
                IdempotencyKey("${latest.reviewId}:ack"), reality.applyAttemptLookup, reality.executionReceiptLookup)
                as? ConversationReviewDecision.Saved ?: return null
            revision = workspace.snapshot().revision
            if (ack.review.state != ConversationPlanReviewState.COMMITTED || ack.review.receipt != receipt) return null
            return shown(ack.review, latestIntent, record, receipt)
        }
        // A pending/unacknowledged review with no authentic matching proof blocks further mutation.
        val pending = unlinked.singleOrNull()
        if (pending == null) {
            if (action == Gesture.RECOVER || (action == Gesture.OPEN && request == null))
                return shown(latest, latestIntent, record, lastReceipt)
            if (action != Gesture.OPEN || request == null || snapshot.revision >= 64L || rows.size >= 128 ||
                previous == null || previous.context != latest.context() || previous.workspaceRevision != revision ||
                previous.state != ConversationPlanReviewState.COMMITTED || previous.before != snapshot ||
                workspace.snapshot().workspace.conversations.any { it.hasPendingReview }) return null
            val change = if (request.undo) undo ?: return null else request.change ?: return null
            val i = MatterReviewIntent(record.id, snapshot.revision, maxOf(System.currentTimeMillis(), record.updatedAtEpochMillis + 1L),
                change, if (request.undo) record.details.history.last().sequence else null)
            val next = legal(i) ?: return null
            if (next.detail.value.length > 400) return null
            val contract = checkNotNull(catalog.current(i.operation))
            val id = "asuntos-m4b2:" + CanonicalHashBuilder.domain("faro.product.matter.mutation.review.v1")
                .string("root", custody).string("workspace", scope).string("principal", grant.principal)
                .string("epoch", grant.epoch.toString()).string("chat", chat.value).string("previous", all.last().receipt)
                .string("revision", snapshot.revision.toString()).string("ordinal", rows.size.toString())
                .string("operation", i.operation.value)
                .string("intent", CanonicalHashBuilder.domain("faro.product.matter.mutation.intent.v1")
                    .string("canonical", java.util.Base64.getEncoder().encodeToString(MatterReviewPayload.encode(i).copyBytes())).sha256Hex()).sha256Hex()
            val p = PreparedPlan.of(ApplyPlanNode(PlanNodeId("product-exact-matter-mutation"),
                PreparedOperation(contract, MatterReviewPayload.encode(i), DependencyStampSet.empty(), IdempotencyKey(id)), emptySet()))
            val result = workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(chat, id, token, revision,
                p.planFingerprint, "Asunto DEV · ${i.operation.value} · ${next.id.value} · revisión ${i.expectedRevision}\n" +
                    "${next.title.value} · ${next.status.name} · ${next.details.priority.name}\n${next.detail.value}\n" +
                    "Revisión: ${next.details.reviewDate ?: "sin fecha"} · Vence: ${next.dueAtEpochMillis ?: "sin fecha"}\n" +
                    next.details.history.last().reason + (i.undoOfSequence?.let { " · Deshacer #$it" } ?: ""),
                PreparedPlanEnvelopeCodec.encode(p), IdempotencyKey("$id:create")), fence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return null
            revision = workspace.snapshot().revision
            return shown(result.review, i, next)
        }
        val i = intent(pending, revision) ?: return null
        val next = legal(i) ?: return null
        if (request != null) return null
        if (action == Gesture.OPEN) return shown(pending, i, next)
        if (action == Gesture.RECOVER) return null
        val c = pending.context()
        if (previous == null || previous.context != c || previous.workspaceRevision != revision || previous.intent != i ||
            previous.before != snapshot) return null
        if (action == Gesture.APPROVE || action == Gesture.DISCARD) {
            val transition = if (action == Gesture.APPROVE) ConversationPlanReviewIntent.Approve(c)
                else ConversationPlanReviewIntent.Discard(c)
            val result = workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(
                transition, IdempotencyKey("${pending.reviewId}:${action.name}:${c.expectedRevision}")), revision, fence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return null
            revision = workspace.snapshot().revision
            return if (result.review.state == ConversationPlanReviewState.DISCARDED) shown(latest, latestIntent, record, lastReceipt)
                else shown(result.review, i, next)
        }
        if (action != Gesture.APPLY || pending.state != ConversationPlanReviewState.APPROVED) return null
        val p = plan(pending, revision) ?: return null
        val bytes = envelope(pending, revision) ?: return null
        if (workspace.load(c)?.envelope()?.contentEquals(bytes) != true) return null
        val exact = p.applyPlan.nodesInTopologicalOrder().single()
        val binding = MatterReviewBinding(i.operation, reality.matterPersistence, catalog)
        val revalidator = object : OperationRevalidationPort {
            override val operationId = i.operation
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                freshness()
                return if (preparedOperation == exact.preparedOperation && binding.revalidate(preparedOperation) == OperationRevalidationResult.Valid)
                    OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "product_matter_mutation_stale")
            }
        }
        setProofScope(pending.reviewId, scope)
        var promoted: ApplyAttemptIdentity? = null
        val identityPort = ApplyAttemptIdentityPort { candidate ->
            freshness(); check(candidate.planFingerprint == p.planFingerprint); reality.applyAttemptIdentities.resolve(candidate)
        }
        val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, tx ->
            freshness()
            candidate.planFingerprint == p.planFingerprint && identity == promoted &&
                node == exact && tx.transactionId == identity.transactionId
        }
        val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, tx ->
            nodes.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                receipt.planFingerprint == p.planFingerprint && authorize.isAuthorized(candidate, identity, exact, tx)
        }
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                freshness()
                if (intent is ConversationPlanReviewIntent.ObserveCommitted) afterCommit()
                val result = advanceSelected(intent, key, attempts, receipts)
                if (result is ConversationReviewDecision.Saved) revision = workspace.snapshot().revision
                return result
            }
        }
        val outcome = ReviewedConversationApplyCoordinator(trusted, PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup), ApplyPreflightGate(catalog, reality, listOf(revalidator)),
            ApplyBindingResolutionGate(listOf(binding)), ApplyTransactionExecutor(reality, reality, authorize, final),
            reality.applyAttemptLookup, reality.executionReceiptLookup) { applying, identity ->
            freshness()
            val ok = applying.reviewId == pending.reviewId && applying.transactionId == identity.transactionId &&
                applying.planFingerprint == p.planFingerprint && applying.state == ConversationPlanReviewState.APPLYING &&
                workspace.snapshotSelectedPlanReview(chat, pending.reviewId, revision)?.second == applying
            if (ok) { reality.promoteSql16MatterCreateDevOnly(identity); promoted = identity }
            ok
        }.apply(c)
        return when (outcome) {
            is ReviewedConversationApplyResult.Committed -> shown(outcome.review, i, next, outcome.receipt, receipts + outcome.receipt.receiptId.value)
                .copy(before = MatterSnapshot(snapshot.revision + 1L, listOf(next)), canUndo = inverse(i, record, next) != null)
            else -> workspace.snapshotSelectedPlanReview(chat, pending.reviewId, revision)?.second?.let { shown(it, i, next) }
        }
    }

}
