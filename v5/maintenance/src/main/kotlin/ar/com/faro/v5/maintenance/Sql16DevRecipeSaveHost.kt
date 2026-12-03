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
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.Household16RecipeDevWriteAdmission
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path

/** Trusted foreground binding, never derived from text, a persisted plan or SQLite state. */
internal class Sql16DevRecipeActor(
    val principal: String,
    val epoch: Long,
    val currentEpoch: () -> Long,
    val foreground: () -> Boolean,
    val maySave: (HouseholdRecipeId) -> Boolean,
) {
    init { require(principal.isNotBlank() && epoch > 0L) }
}

internal interface Sql16DevRecipeSaveHost {
    suspend fun submit(chat: ConversationId, requestId: String, recipe: HouseholdRecipe): ConversationPlanReviewSnapshot?
    suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot?
    suspend fun reviews(chat: ConversationId): List<ConversationPlanReviewSnapshot>
    fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
}

internal fun <T> useSql16DevRecipeSaveHost(
    directory: Path,
    expected: ActiveGenerationPointer,
    gate: SingleProcessMaterialWriteGate,
    actor: Sql16DevRecipeActor,
    requireFresh: () -> Unit,
    quarantine: (Throwable) -> Unit,
    afterRealityCommitFixture: () -> Unit,
    block: (Sql16DevRecipeSaveHost) -> T,
): T {
    val resources = mutableListOf<AutoCloseable>()
    val thread = Thread.currentThread()
    var live = true
    var primary: Throwable? = null
    fun requireHost() {
        check(Thread.currentThread() === thread && live) { "Recipe custody expired or belongs to another thread" }
        requireFresh()
    }
    fun <R : AutoCloseable> retain(open: () -> R): R = try {
        open().also { resources.add(it) }
    } catch (failure: Throwable) {
        if (failure.suppressed.isNotEmpty()) {
            try { quarantine(failure) } catch (close: Throwable) {
                if (close !== failure) failure.addSuppressed(close)
            }
        }
        throw failure
    }
    try {
        val generation = HouseholdReviewGeneration(expected.generationId.value, expected.sequence)
        val native = BundledSQLiteDriver()
        for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot {
            it == GenerationStoreFiles.REALITY || it == GenerationStoreFiles.WORKSPACE
        }) {
            requireHost()
            val db = retain {
                native.open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW)
            }
            Sql16DevOfflineStageValidation.requireHealthyDatabase(
                db, Sql16DevOfflineStageValidation.expectedVersion(name, target = true),
            )
        }
        requireHost()
        val workspace = retain {
            ConversationWorkspaceStore.openSql16RecipeDevExisting(
                directory.resolve(GenerationStoreFiles.WORKSPACE).toString(),
                CanonicalPreparedPlanEnvelopeVerifier, gate, ::requireHost,
            )
        }
        requireHost()
        val reality = retain {
            RealityStore(
                directory.resolve(GenerationStoreFiles.REALITY).toString(),
                planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { requireHost(); true },
                householdRecipeSaveWriteDev = Household16RecipeDevWriteAdmission(
                    actor.principal, generation, actor.epoch, ::requireHost,
                ),
            )
        }
        val health = reality.maintenance.inspect()
        check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
        requireHost()
        return block(RecipeHost(workspace, reality, actor, generation, ::requireHost, afterRealityCommitFixture))
            .also { requireHost() }
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        live = false
        closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
    }
}

private class RecipeHost(
    private val workspace: ConversationWorkspaceStore,
    private val reality: RealityStore,
    private val actor: Sql16DevRecipeActor,
    private val generation: HouseholdReviewGeneration,
    private val requireHost: () -> Unit,
    private val afterRealityCommitFixture: () -> Unit,
) : Sql16DevRecipeSaveHost {
    private val catalog = BuiltInContractCatalog.create()
    private val op = HouseholdRecipeSaveReview.OPERATION
    private val contract = checkNotNull(catalog.current(op)).also {
        check(it.capabilityId == CapabilityId("N-037") && it.canonicalExecutor == ExecutorId("household") &&
            it.executionProfile == ExecutionProfile.REALITY_MUTATION && it.exposure == ContractExposure.BINDABLE)
    }
    private val prefix = "recipe:" + CanonicalHashBuilder.domain("w05.recipe.principal.v1")
        .string("principal", actor.principal).sha256Hex().take(24) + ":"

    private fun selected(chat: ConversationId): Boolean {
        requireHost()
        return workspace.snapshot().workspace.activeConversationId == chat
    }

    private fun owns(context: ConversationPlanReviewContext) =
        context.reviewId.startsWith(prefix) && selected(context.conversationId)

    override suspend fun submit(
        chat: ConversationId, requestId: String, recipe: HouseholdRecipe,
    ): ConversationPlanReviewSnapshot? {
        if (!selected(chat) || !actor.maySave(recipe.id)) return null
        val command = runCatching {
            HouseholdRecipeSaveReview(actor.principal, chat.value, generation, actor.epoch, requestId, recipe)
        }.getOrNull() ?: return null
        val reviewId = prefix + CanonicalHashBuilder.domain("w05.recipe.review.v1")
            .string("chat", chat.value).string("request", requestId).sha256Hex()
        val node = ApplyPlanNode(PlanNodeId("household-recipe-save"),
            PreparedOperation(contract, command.payload, DependencyStampSet.empty(), IdempotencyKey(reviewId)),
            emptySet())
        val plan = PreparedPlan.of(node)
        val previous = workspace.reviews(chat).firstOrNull { it.reviewId == reviewId }
        if (previous != null) return previous.takeIf { it.planFingerprint == plan.planFingerprint && selected(chat) }
        if (!reality.canSaveHousehold16RecipeDev(command)) return null
        val snapshot = workspace.snapshot()
        val timeline = workspace.readTimeline(chat) ?: return null
        if (!selected(chat) || timeline.revision != snapshot.revision ||
            workspace.snapshot().revision != snapshot.revision) return null
        val saved = workspace.createPlanReview(WorkspacePlanReviewCreateRequest(
            chat, reviewId, timeline.authorityToken, snapshot.revision, plan.planFingerprint,
            "Guardar receta: " + recipe.name, PreparedPlanEnvelopeCodec.encode(plan),
            IdempotencyKey("draft:" + reviewId),
        ))
        return (saved as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    override suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot? {
        if (!owns(context)) return null
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + context.reviewId)) as? ConversationReviewDecision.Saved)?.review
    }

    override suspend fun reviews(chat: ConversationId): List<ConversationPlanReviewSnapshot> =
        if (!selected(chat)) emptyList() else workspace.reviews(chat).filter { it.reviewId.startsWith(prefix) }

    private data class Decoded(val node: ApplyPlanNode, val review: HouseholdRecipeSaveReview)

    private fun decode(context: ConversationPlanReviewContext, bytes: ByteArray, exactEpoch: Boolean): Decoded? {
        val plan = runCatching { PreparedPlanEnvelopeCodec.decode(bytes) }.getOrNull() ?: return null
        if (plan.planFingerprint != context.planFingerprint) return null
        val node = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
        if (node.dependsOn.isNotEmpty() || node.preparedOperation.contract != contract ||
            node.preparedOperation.idempotencyKey != IdempotencyKey(context.reviewId) ||
            node.preparedOperation.dependencyStamps != DependencyStampSet.empty()) return null
        val review = HouseholdRecipeSaveReview.decode(node.preparedOperation.payload) ?: return null
        if (review.principal != actor.principal || review.conversation != context.conversationId.value ||
            review.generation != generation || (exactEpoch && review.epoch != actor.epoch) ||
            !actor.maySave(review.recipe.id)) return null
        return Decoded(node, review)
    }

    private fun denied() = ReviewedConversationApplyResult.Denied("recipe_save_not_admitted")

    override fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        if (!owns(context)) return denied()
        workspace.loadCommitted(context)?.let { closed ->
            decode(context, closed.envelope(), exactEpoch = false) ?: return denied()
            val receipt = closed.review.receipt ?: return denied()
            val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return denied()
            if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != receipt.planFingerprint ||
                reality.executionReceiptLookup.find(receipt.transactionId) != receipt || !selected(context.conversationId)) return denied()
            return ReviewedConversationApplyResult.Committed(receipt, closed.review)
        }
        val loaded = workspace.load(context) ?: return denied()
        if (loaded.review.state != ConversationPlanReviewState.APPROVED) return reconcile(context)
        val decoded = decode(context, loaded.envelope(), exactEpoch = true) ?: return denied()
        if (!reality.canSaveHousehold16RecipeDev(decoded.review)) return denied()
        return coordinator(context, decoded, loaded.envelope()).apply(context)
    }

    override fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        if (!owns(context)) return denied()
        val loaded = workspace.load(context) ?: return denied()
        val decoded = decode(context, loaded.envelope(), exactEpoch = false) ?: return denied()
        return coordinator(context, decoded, loaded.envelope()).reconcileCommittedOnly(context)
    }

    private fun coordinator(
        context: ConversationPlanReviewContext, decoded: Decoded, envelope: ByteArray,
    ): ReviewedConversationApplyCoordinator {
        var promoted: ApplyAttemptIdentity? = null
        var consumed = false
        fun exactPermission() = actor.maySave(decoded.review.recipe.id).also { requireHost() }
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun advance(
                intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort,
            ): ConversationReviewDecision {
                requireHost()
                if (intent is ConversationPlanReviewIntent.ObserveCommitted) afterRealityCommitFixture()
                return workspace.advance(intent, key, attempts, receipts)
            }
        }
        val binding = object : OperationBindingPort, OperationRevalidationPort {
            override val operationId = op
            override val descriptor = OperationBindingDescriptor(op, ExecutorId("household"), ExecutionProfile.REALITY_MUTATION)
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult =
                if (preparedOperation == decoded.node.preparedOperation && exactPermission() &&
                    reality.canSaveHousehold16RecipeDev(decoded.review)) OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "recipe_stale")
            override fun execute(
                preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope,
            ): OperationBindingExecutionResult =
                if (preparedOperation == decoded.node.preparedOperation && exactPermission() &&
                    reality.saveHousehold16RecipeDev(decoded.review, transactionScope)) OperationBindingExecutionResult.Completed
                else OperationBindingExecutionResult.Rejected("recipe_stale")
        }
        val authorized = ApplyTransactionAuthorizationPort { plan, identity, node, scope ->
            !consumed && promoted == identity && plan.planFingerprint == context.planFingerprint &&
                scope.transactionId == identity.transactionId && node == decoded.node && exactPermission()
        }
        val final = ApplyTransactionFinalCommitGate { plan, identity, receipt, nodes, scope ->
            (nodes.singleOrNull() == decoded.node && receipt.transactionId == identity.transactionId &&
                receipt.planFingerprint == plan.planFingerprint &&
                authorized.isAuthorized(plan, identity, decoded.node, scope)).also { if (it) consumed = true }
        }
        val identityPort = ApplyAttemptIdentityPort { plan ->
            check(plan.planFingerprint == context.planFingerprint && selected(context.conversationId) && exactPermission())
            val current = workspace.load(context)
            check(current?.review?.state == ConversationPlanReviewState.APPROVED && current.envelope().contentEquals(envelope))
            reality.applyAttemptIdentities.resolve(plan)
        }
        return ReviewedConversationApplyCoordinator(
            trusted, PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
            ApplyPreflightGate(catalog, reality, listOf(binding)), ApplyBindingResolutionGate(listOf(binding)),
            ApplyTransactionExecutor(reality, reality, authorized, final),
            reality.applyAttemptLookup, reality.executionReceiptLookup,
        ) { applying, identity ->
            val current = workspace.load(applying.context())
            val ok = applying.state == ConversationPlanReviewState.APPLYING &&
                applying.transactionId == identity.transactionId && applying.planFingerprint == context.planFingerprint &&
                current?.review == applying && current.envelope().contentEquals(envelope) &&
                selected(context.conversationId) && exactPermission()
            if (ok) promoted = identity
            ok
        }
    }
}
