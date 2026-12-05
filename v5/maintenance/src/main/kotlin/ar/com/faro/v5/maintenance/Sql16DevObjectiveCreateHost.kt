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
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path

/** Exactly one synthetic Objective; authenticated host ownership, never inferred from enrollment or review text. */
class Sql16DevObjectiveCreateGrant(
    internal val principal: String, internal val epoch: Long, private val currentEpoch: () -> Long,
    private val foreground: () -> Boolean, internal val chat: ConversationId, internal val form: ObjectiveReviewedEdit,
    internal val receiptOnly: Boolean = false,
) {
    init {
        require(principal.isNotBlank() && epoch > 0L && form.id.value == "w10-objective-fixed-dev" &&
            form.target == null && form.dueDate == null)
    }

    internal fun live(): Boolean = currentEpoch() == epoch && foreground()
}

data class Sql16DevObjectiveCreateProof(
    val record: ObjectiveRecord, val receipt: ExecutionReceipt, val generation: ActiveGenerationPointer,
)

interface Sql16DevObjectiveCreateHost {
    suspend fun submit(requestId: String, editedAt: Long): ConversationPlanReviewSnapshot?
    suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot?
    fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    suspend fun observe(): Sql16DevObjectiveCreateProof?
}

internal fun <T> useSql16DevObjectiveCreateHost(
    directory: Path, root: Path, operation: MaintenanceOperationId, pointer: ActiveGenerationPointer, pin: String,
    gate: SingleProcessMaterialWriteGate, grant: Sql16DevObjectiveCreateGrant,
    requireFresh: () -> Unit, quarantine: (Throwable) -> Unit, block: (Sql16DevObjectiveCreateHost) -> T,
): T {
    val opened = mutableListOf<AutoCloseable>()
    val ownerThread = Thread.currentThread()
    var valid = true
    var primary: Throwable? = null
    fun current() {
        check(valid && Thread.currentThread() === ownerThread && grant.live())
        requireFresh()
    }
    fun <R : AutoCloseable> retain(open: () -> R): R = try {
        open().also(opened::add)
    } catch (failure: Throwable) {
        if (failure.suppressed.isNotEmpty()) {
            try { quarantine(failure) } catch (close: Throwable) {
                if (close !== failure) failure.addSuppressed(close)
            }
        }
        throw failure
    }
    try {
        val native = BundledSQLiteDriver()
        for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot {
            it == GenerationStoreFiles.WORKSPACE || it == GenerationStoreFiles.REALITY
        }) {
            current()
            val db = retain { native.open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW) }
            Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, target = true))
        }
        current()
        val workspace = retain { ConversationWorkspaceStore.openExistingWithPlanVerifier(
            directory.resolve(GenerationStoreFiles.WORKSPACE).toString(), CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate,
        ) }
        current()
        val reality = retain { RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
            planningStage8 = true, materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
            objectiveCreateSql16Dev = if (grant.receiptOnly) null
                else Sql16DevObjectiveCreateAdmission(grant.form, { current(); true }, quarantine),
        ) }
        val health = reality.maintenance.inspect()
        check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
        val ownerKey = CanonicalHashBuilder.domain("w10.objective.create.owner.v1")
            .string("principal", grant.principal).string("root", root.toString()).string("operation", operation.value)
            .string("generation", pointer.generationId.value).string("sequence", pointer.sequence.toString())
            .string("pin", pin).string("objective", grant.form.id.value).sha256Hex().take(24)
        current()
        return block(ObjectiveCreateHost(workspace, reality, grant, pointer, "w10obj:$ownerKey:", ::current)).also { current() }
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        valid = false
        closePinnedHouseholdStoresDevOnly(opened, primary, quarantine)
    }
}

private class ObjectiveCreateHost(
    private val workspace: ConversationWorkspaceStore, private val reality: RealityStore,
    private val grant: Sql16DevObjectiveCreateGrant, private val generation: ActiveGenerationPointer,
    private val ownerPrefix: String, private val current: () -> Unit,
) : Sql16DevObjectiveCreateHost {
    private val prefix = ownerPrefix + grant.epoch + ":"
    private val catalog = BuiltInContractCatalog.create()
    private val operation = ObjectiveReviewOperations.CREATE
    private val contract = checkNotNull(catalog.current(operation)).also { check(ObjectiveReviewOperations.allows(it)) }
    private val binding = ObjectiveReviewedEditBinding(operation, reality.objectivePersistence, catalog)
    private fun selected(): Boolean {
        current()
        return workspace.snapshot().workspace.activeConversationId == grant.chat
    }

    private fun owns(context: ConversationPlanReviewContext): Boolean = selected() &&
        context.conversationId == grant.chat && context.reviewId.startsWith(prefix)

    override suspend fun submit(requestId: String, editedAt: Long): ConversationPlanReviewSnapshot? {
        if (grant.receiptOnly || !selected() || !requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) || editedAt < 0L) return null
        val objective = reality.objectivePersistence.read()
        if (objective.objectives.any { it.id == grant.form.id }) return null
        val reviewId = prefix + CanonicalHashBuilder.domain("w10.objective.request.v1")
            .string("chat", grant.chat.value).string("request", requestId).sha256Hex()
        val prepared = PreparedOperation(contract, ObjectiveEditPayload.encode(ObjectiveEditIntent(objective.revision,
            editedAt, grant.form)), DependencyStampSet.empty(), IdempotencyKey(reviewId))
        if (binding.revalidate(prepared) != OperationRevalidationResult.Valid) return null
        val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId("w10-objective-create"), prepared, emptySet()))
        val history = workspace.reviews(grant.chat)
        if (history.any { it.reviewId.startsWith(ownerPrefix) &&
                (it.state == ConversationPlanReviewState.APPLYING || it.state == ConversationPlanReviewState.RECOVERING_UNKNOWN) }) return null
        history.firstOrNull { it.reviewId == reviewId }?.let {
            return it.takeIf { it.planFingerprint == plan.planFingerprint && selected() }
        }
        val snapshot = workspace.snapshot()
        val timeline = workspace.readTimeline(grant.chat) ?: return null
        if (!selected() || snapshot.revision != timeline.revision) return null
        val result = workspace.createPlanReview(WorkspacePlanReviewCreateRequest(
            grant.chat, reviewId, timeline.authorityToken, snapshot.revision, plan.planFingerprint,
            "Crear objetivo sintético: " + grant.form.title.value,
            PreparedPlanEnvelopeCodec.encode(plan), IdempotencyKey("draft:" + reviewId),
        ))
        return (result as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    override suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot? {
        if (grant.receiptOnly || !owns(context)) return null
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + context.reviewId)) as? ConversationReviewDecision.Saved)?.review
    }

    private fun node(context: ConversationPlanReviewContext, envelope: ByteArray): ApplyPlanNode? {
        val plan = runCatching { PreparedPlanEnvelopeCodec.decode(envelope) }.getOrNull() ?: return null
        if (plan.planFingerprint != context.planFingerprint) return null
        val candidate = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
        val p = candidate.preparedOperation
        return candidate.takeIf {
            it.dependsOn.isEmpty() && p.contract == contract && p.dependencyStamps == DependencyStampSet.empty() &&
                p.idempotencyKey == IdempotencyKey(context.reviewId) && ObjectiveEditPayload.decode(p.payload)?.form == grant.form
        }
    }

    private fun committed(context: ConversationPlanReviewContext): ReviewedConversationApplyResult.Committed? {
        if (!selected() || context.conversationId != grant.chat || !context.reviewId.startsWith(ownerPrefix)) return null
        val result = workspace.loadCommitted(context) ?: return null
        node(context, result.envelope()) ?: return null
        val receipt = result.review.receipt ?: return null
        val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return null
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != receipt.planFingerprint ||
            reality.executionReceiptLookup.find(receipt.transactionId) != receipt || !selected()) return null
        return ReviewedConversationApplyResult.Committed(receipt, result.review)
    }

    override suspend fun observe(): Sql16DevObjectiveCreateProof? {
        if (!selected()) return null
        val exact = workspace.reviews(grant.chat).filter {
            it.reviewId.startsWith(ownerPrefix) && it.state == ConversationPlanReviewState.COMMITTED
        }.singleOrNull() ?: return null
        val receipt = committed(exact.context())?.receipt ?: return null
        val record = reality.objectivePersistence.read().objectives.singleOrNull { it.id == grant.form.id } ?: return null
        if (record.title != grant.form.title || record.detail != grant.form.detail || !selected()) return null
        return Sql16DevObjectiveCreateProof(record, receipt, generation)
    }

    override fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        val denied = ReviewedConversationApplyResult.Denied("sql16_objective_create_not_admitted")
        if (grant.receiptOnly || !owns(context)) return denied
        committed(context)?.let { return it }
        val loaded = workspace.load(context) ?: return denied
        val envelope = loaded.envelope()
        val exact = node(context, envelope) ?: return denied
        if (loaded.review.state != ConversationPlanReviewState.APPROVED) return denied
        var promoted: ApplyAttemptIdentity? = null
        val identityPort = ApplyAttemptIdentityPort { plan ->
            check(owns(context) && plan.planFingerprint == context.planFingerprint)
            val approved = checkNotNull(workspace.load(context))
            check(approved.review.state == ConversationPlanReviewState.APPROVED && approved.envelope().contentEquals(envelope))
            reality.applyAttemptIdentities.resolve(plan)
        }
        val auth = ApplyTransactionAuthorizationPort { plan, identity, checked, scope ->
            owns(context) && promoted == identity && plan.planFingerprint == context.planFingerprint &&
                checked == exact && scope.transactionId == identity.transactionId
        }
        val final = ApplyTransactionFinalCommitGate { plan, identity, receipt, checked, scope ->
            checked.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                receipt.planFingerprint == plan.planFingerprint && auth.isAuthorized(plan, identity, exact, scope)
        }
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                current()
                return workspace.load(context)
            }
            override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                current()
                return workspace.advance(intent, key, attempts, receipts)
            }
        }
        return ReviewedConversationApplyCoordinator(
            trusted, PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
            ApplyPreflightGate(catalog, reality, listOf(binding)), ApplyBindingResolutionGate(listOf(binding)),
            ApplyTransactionExecutor(reality, reality, auth, final),
            reality.applyAttemptLookup, reality.executionReceiptLookup,
        ) { applying, identity ->
            val persisted = workspace.load(applying.context())
            val ok = owns(context) && applying.reviewId == context.reviewId &&
                applying.state == ConversationPlanReviewState.APPLYING && applying.transactionId == identity.transactionId &&
                applying.planFingerprint == context.planFingerprint && persisted?.review == applying &&
                persisted.envelope().contentEquals(envelope)
            if (ok) { reality.promoteSql16ObjectiveCreateDevOnly(identity); promoted = identity }
            ok
        }.apply(context)
    }
}
