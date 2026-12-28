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
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import java.nio.file.Path

/** Trusted foreground binding, never derived from text, a persisted plan or SQLite state. */
internal class Sql16DevRecipeActor(
    val principal: String,
    val epoch: Long,
    val currentEpoch: () -> Long,
    val foreground: () -> Boolean,
    val maySave: (HouseholdRecipeId) -> Boolean,
    val mayChange: (OperationId, String) -> Boolean = { _, _ -> false },
    val todayEpochDay: () -> Long = { java.time.LocalDate.now(java.time.Clock.systemUTC()).toEpochDay() },
    val confirmationMs: () -> Long = System::currentTimeMillis,
    val afterBatchLineFixture: (Int) -> Unit = {},
    val mayMeasureLeftover: (String) -> Boolean = { false },
    val productFoodTarget: Sql16DevFoodTarget? = null,
    val productFoodReceiptOnly: Boolean = false,
    val betaMenu: BetaKitchenMenuReviewScope? = null,
) {
    init { require(principal.isNotBlank() && epoch > 0L) }
}

internal interface Sql16DevRecipeSaveHost {
    fun executeBetaMenu(action: BetaKitchenMenuAction): BetaKitchenMenuResult
    suspend fun submit(chat: ConversationId, requestId: String, recipe: HouseholdRecipe): ConversationPlanReviewSnapshot?
    suspend fun submitLifecycle(chat: ConversationId, requestId: String, change: HouseholdKitchenLifecycleChange): ConversationPlanReviewSnapshot?
    suspend fun submitUndo(source: ConversationPlanReviewContext, requestId: String): ConversationPlanReviewSnapshot?
    suspend fun submitBoundPreparationUndo(
        source: ConversationPlanReviewContext, expectedRecipe: String, requestId: String,
    ): ConversationPlanReviewSnapshot?
    suspend fun submitBoundFoodUndo(source: ConversationPlanReviewContext, target: Sql16DevFoodTarget, requestId: String): ConversationPlanReviewSnapshot?
    suspend fun submitPreparation(chat: ConversationId, requestId: String, review: HouseholdKitchenPreparationReview): ConversationPlanReviewSnapshot?
    suspend fun submitPreparedFood(chat: ConversationId, requestId: String, review: HouseholdPreparedFoodReview): ConversationPlanReviewSnapshot?
    suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot?
    suspend fun reviews(chat: ConversationId): List<ConversationPlanReviewSnapshot>
    fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    suspend fun checkExactFoodReceipt(chat: ConversationId, key: Sql16DevFoodReceiptKey): ReviewedConversationApplyResult
    suspend fun checkExactPrepReceipt(chat: ConversationId, key: Sql16DevPrepReceiptKey): ReviewedConversationApplyResult
    suspend fun checkExactMenuReceipt(chat: ConversationId, key: Sql16DevMenuReceiptKey): ReviewedConversationApplyResult
    suspend fun observeExactRecipeReceipt(chat: ConversationId, recipe: HouseholdRecipeId): ReviewedConversationApplyResult
    suspend fun reconcileExactRecipeReceipt(chat: ConversationId, recipe: HouseholdRecipeId): ReviewedConversationApplyResult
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
                    actor.principal, generation, actor.epoch, ::requireHost, actor.betaMenu?.realityGate,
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
        val snapshot = workspace.snapshot()
        return snapshot.workspace.activeConversationId == chat && (actor.betaMenu?.let { snapshot.revision == it.revision } ?: true)
    }

    private fun owns(context: ConversationPlanReviewContext) =
        context.reviewId.startsWith(prefix) && selected(context.conversationId)

    /** Uses the existing canonical review builder, command decoder and Apply coordinator.
     * All beta actions reconstruct the exact immutable payload and context. Legacy recipe APIs unchanged. */
    override fun executeBetaMenu(action: BetaKitchenMenuAction): BetaKitchenMenuResult {
        val beta=actor.betaMenu ?: return BetaKitchenMenuResult.Denied
        requireHost()
        if(action!=beta.action || !selected(action.chat))return BetaKitchenMenuResult.Denied
        val descriptor=descriptor(beta.operation) ?: return BetaKitchenMenuResult.Denied
        val id=prefix+CanonicalHashBuilder.domain("w05.recipe.review.v1")
            .string("chat",action.chat.value).string("request",action.requestId).sha256Hex()
        val plan=draftPlan(descriptor,beta.payload,id)
        val envelope=PreparedPlanEnvelopeCodec.encode(plan)
        val selected=workspace.snapshotSelectedPlanReview(action.chat,id,beta.revision) ?: return BetaKitchenMenuResult.Denied
        val token=selected.first
        val prior=selected.second
        fun observed(row:ConversationPlanReviewSnapshot,receipt:ExecutionReceipt?=null):BetaKitchenMenuResult {
            requireHost()
            return BetaKitchenMenuResult.Observed(BetaKitchenMenuDisplay(row.context(),workspace.snapshot().revision,row.state,receipt))
        }
        if(action.gesture==BetaKitchenMenuGesture.OPEN_REVIEW) {
            if(prior!=null) return if(prior.planFingerprint==plan.planFingerprint && prior.state in setOf(
                    ConversationPlanReviewState.PENDING,ConversationPlanReviewState.APPROVED)) observed(prior)
                else BetaKitchenMenuResult.Denied
            val ctx=ConversationPlanReviewContext(action.chat,id,token,0L,plan.planFingerprint)
            val decoded=decode(ctx,envelope,exactEpoch=true) ?: return BetaKitchenMenuResult.Denied
            if(!canApply(decoded)) return BetaKitchenMenuResult.Denied
            val label=decoded.save?.let { "Guardar receta: "+it.recipe.name }
                ?: decoded.preparation?.let { "Preparar "+it.recipe.value+" · "+it.servings+" porciones · "+
                    it.allocations.size+" lotes · consumo confirmado y sin movimiento financiero" }
                ?: decoded.food?.let {
                    val title=if(it.action==HouseholdPreparedFoodAction.CONFIRM_LEFTOVER) "Confirmar sobrante medido" else "Usar preparado"
                    title+" · "+it.thousandths+" milésimas "+it.unit.name+" · preparación "+it.prepRef
                }
                ?: checkNotNull(decoded.lifecycle).change.let {
                when(it.action) {
                    HouseholdKitchenLifecycleAction.DELETE_RECIPE -> "Eliminar receta: "
                    HouseholdKitchenLifecycleAction.PLAN_MEAL -> "Planificar menú: "
                    HouseholdKitchenLifecycleAction.CANCEL_MEAL -> "Cancelar menú: "
                }+it.ref
            }
            val created=workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(action.chat,id,token,beta.revision,
                plan.planFingerprint,label,envelope,IdempotencyKey("draft:"+id)),beta.workspaceFence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return BetaKitchenMenuResult.Denied
            return observed(created.review)
        }
        val row=prior ?: return BetaKitchenMenuResult.Denied
        val supplied=checkNotNull(action.reviewContext)
        val ctx=row.context()
        if(supplied.reviewId!=id || supplied.authorityToken!=token || supplied.planFingerprint!=plan.planFingerprint ||
            row.planFingerprint!=plan.planFingerprint || (action.gesture!=BetaKitchenMenuGesture.RECOVER && supplied!=ctx))
            return BetaKitchenMenuResult.Denied
        val decoded=decode(ctx,envelope,exactEpoch=true) ?: return BetaKitchenMenuResult.Denied
        if(action.gesture==BetaKitchenMenuGesture.APPROVE || action.gesture==BetaKitchenMenuGesture.DISCARD) {
            if(row.state!=ConversationPlanReviewState.PENDING ||
                (action.gesture==BetaKitchenMenuGesture.APPROVE && !canApply(decoded)))return BetaKitchenMenuResult.Denied
            val transition=if(action.gesture==BetaKitchenMenuGesture.APPROVE) ConversationPlanReviewIntent.Approve(ctx)
                else ConversationPlanReviewIntent.Discard(ctx)
            val result=workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(transition,
                IdempotencyKey("beta-menu:"+CanonicalHashBuilder.domain("faro.beta.menu.transition.v1")
                    .string("gesture",action.gesture.name).string("id",id).string("revision",ctx.expectedRevision.toString()).sha256Hex())),beta.revision,beta.workspaceFence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return BetaKitchenMenuResult.Denied
            return observed(result.review)
        }
        fun convert(result:ReviewedConversationApplyResult):BetaKitchenMenuResult=when(result) {
            is ReviewedConversationApplyResult.Committed -> observed(result.review,result.receipt)
            is ReviewedConversationApplyResult.Denied -> BetaKitchenMenuResult.Denied
            ReviewedConversationApplyResult.RecoveryRequired -> BetaKitchenMenuResult.Unknown
        }
        if(action.gesture==BetaKitchenMenuGesture.RECOVER) {
            if(row.state==ConversationPlanReviewState.COMMITTED) {
                val loaded=workspace.loadCommitted(ctx) ?: return BetaKitchenMenuResult.Unknown
                val r=loaded.review.receipt ?: return BetaKitchenMenuResult.Unknown
                if(!loaded.envelope().contentEquals(envelope) ||
                    reality.proveBetaKitchenMenuReceipt(r.transactionId,plan.planFingerprint)!=r) return BetaKitchenMenuResult.Unknown
                return observed(row,r)
            }
            if(row.state !in setOf(ConversationPlanReviewState.APPLYING,ConversationPlanReviewState.RECOVERING_UNKNOWN))
                return BetaKitchenMenuResult.Unknown
            val loaded=workspace.load(ctx) ?: return BetaKitchenMenuResult.Unknown
            if(!loaded.envelope().contentEquals(envelope))return BetaKitchenMenuResult.Denied
            return convert(coordinator(ctx,decoded,envelope).reconcileCommittedOnly(ctx))
        }
        if(row.state!=ConversationPlanReviewState.APPROVED)return BetaKitchenMenuResult.Unknown
        val loaded=workspace.load(ctx) ?: return BetaKitchenMenuResult.Denied
        if(!loaded.envelope().contentEquals(envelope) || !canApply(decoded)) return BetaKitchenMenuResult.Denied
        return convert(coordinator(ctx,decoded,envelope).apply(ctx))
    }

    override suspend fun submit(
        chat: ConversationId, requestId: String, recipe: HouseholdRecipe,
    ): ConversationPlanReviewSnapshot? {
        if (!selected(chat) || !actor.maySave(recipe.id)) return null
        val command = runCatching {
            HouseholdRecipeSaveReview(actor.principal, chat.value, generation, actor.epoch, requestId, recipe)
        }.getOrNull() ?: return null
        return draft(chat, requestId, contract, command.payload, "Guardar receta: " + recipe.name) {
            reality.canSaveHousehold16RecipeDev(command)
        }
    }

    override suspend fun submitLifecycle(
        chat: ConversationId, requestId: String, change: HouseholdKitchenLifecycleChange,
    ): ConversationPlanReviewSnapshot? {
        if (!selected(chat) || !actor.mayChange(change.action.operationId, change.ref)) return null
        val descriptor = descriptor(change.action.operationId) ?: return null
        val command = runCatching {
            HouseholdKitchenLifecycleReview(actor.principal, chat.value, generation, actor.epoch, requestId, change)
        }.getOrNull() ?: return null
        val text = when (change.action) {
            HouseholdKitchenLifecycleAction.DELETE_RECIPE -> "Eliminar receta: "
            HouseholdKitchenLifecycleAction.PLAN_MEAL -> "Planificar menú: "
            HouseholdKitchenLifecycleAction.CANCEL_MEAL -> "Cancelar menú: "
        } + change.ref
        return draft(chat, requestId, descriptor, command.payload, text) {
            reality.canChangeHousehold16KitchenDev(command, actor.todayEpochDay())
        }
    }

    private data class Origin(val operation: OperationId, val ref: String, val digest: String, val receipt: ExecutionReceipt,
        val food: HouseholdPreparedFoodReview?)

    private fun origin(context: ConversationPlanReviewContext): Origin? {
        if (!owns(context)) return null
        val committed = workspace.loadCommitted(context) ?: return null
        val r = committed.review.receipt ?: return null
        val checked = decode(context, committed.envelope(), exactEpoch = false, enforceGrant = false, allowUndo = false)
            ?: return null
        val prepared = checked.node.preparedOperation
        val operation = prepared.contract.operationId
        if (operation !in HouseholdKitchenUndoReview.SOURCES) return null
        val ref = checked.save?.recipe?.id?.value ?: checked.lifecycle?.change?.ref ?: checked.preparation?.recipe?.value ?: checked.food?.prepRef ?: return null
        val attempt = reality.applyAttemptLookup.find(r.transactionId) ?: return null
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != r.planFingerprint ||
            reality.executionReceiptLookup.find(r.transactionId) != r) return null
        return Origin(operation, ref, HouseholdKitchenUndoReview.sourceDigest(prepared.payload), r, checked.food)
    }

    private fun verifiedUndo(review: HouseholdKitchenUndoReview): Boolean {
        val source = origin(review.source) ?: return false
        return source.operation == review.originalOperation && source.ref == review.target &&
            source.digest == review.sourcePayloadSha256 && source.receipt == review.receipt &&
            (actor.productFoodTarget?.let { target ->
                source.food?.let { target.matchesOrigin(it, source.receipt.transactionId.value) } == true
            } ?: true)
    }

    override suspend fun submitBoundPreparationUndo(
        source: ConversationPlanReviewContext, expectedRecipe: String, requestId: String,
    ): ConversationPlanReviewSnapshot? {
        val o = origin(source) ?: return null
        if (o.operation != HouseholdKitchenPreparationReview.OPERATION || o.ref != expectedRecipe || o.food != null) return null
        return submitUndo(source, requestId)
    }

    override suspend fun submitBoundFoodUndo(
        source: ConversationPlanReviewContext, target: Sql16DevFoodTarget, requestId: String,
    ): ConversationPlanReviewSnapshot? {
        if (actor.productFoodReceiptOnly || actor.productFoodTarget != target) return null
        val o = origin(source) ?: return null
        if (o.food?.let { target.matchesOrigin(it, o.receipt.transactionId.value) } != true) return null
        return submitUndo(source, requestId)
    }

    override suspend fun submitUndo(source: ConversationPlanReviewContext, requestId: String): ConversationPlanReviewSnapshot? {
        val o = origin(source) ?: return null
        if (actor.productFoodReceiptOnly || actor.productFoodTarget?.let { target ->
                o.food?.let { target.matchesOrigin(it, o.receipt.transactionId.value) } != true
            } == true || !actor.mayChange(HouseholdKitchenUndoReview.OPERATION, o.ref) ||
            requestId.length !in 1..128 || requestId.any { it <= ' ' || it.code == 127 }) return null
        val descriptor = descriptor(HouseholdKitchenUndoReview.OPERATION) ?: return null
        val review = HouseholdKitchenUndoReview(actor.principal, generation, actor.epoch, source,
            o.receipt, o.operation, o.ref, o.digest)
        return draft(source.conversationId, requestId, descriptor, review.payload, "Deshacer cambio de Cocina: " + o.ref) {
            reality.canUndoHousehold16KitchenDev(review, actor.todayEpochDay())
        }
    }

    override suspend fun submitPreparation(
        chat: ConversationId, requestId: String, review: HouseholdKitchenPreparationReview,
    ): ConversationPlanReviewSnapshot? {
        val operation = HouseholdKitchenPreparationReview.OPERATION
        if (actor.productFoodTarget != null || !selected(chat) || review.principal != actor.principal || review.chat != chat.value ||
            review.generation != generation || review.epoch != actor.epoch ||
            requestId.length !in 1..128 || requestId.any { it <= ' ' || it.code == 127 } ||
            !actor.mayChange(operation, review.recipe.value)) return null
        val descriptor = descriptor(operation) ?: return null
        return draft(chat, requestId, descriptor, review.payload, "Confirmar preparación: " + review.recipe.value) {
            reality.canPrepareHousehold16KitchenDev(review)
        }
    }

    private fun foodAllowed(r: HouseholdPreparedFoodReview): Boolean =
        actor.productFoodTarget?.matchesFood(r) != false &&
            (if (r.action == HouseholdPreparedFoodAction.CONFIRM_LEFTOVER)
                actor.mayMeasureLeftover(r.prepRef)
            else actor.mayChange(r.action.operation, r.prepRef))

    override suspend fun submitPreparedFood(
        chat: ConversationId, requestId: String, review: HouseholdPreparedFoodReview,
    ): ConversationPlanReviewSnapshot? {
        if (actor.productFoodReceiptOnly || !selected(chat) || review.principal != actor.principal || review.chat != chat.value ||
            review.generation != generation || review.epoch != actor.epoch ||
            requestId.length !in 1..128 || requestId.any { it <= ' ' || it.code == 127 } ||
            !foodAllowed(review)) return null
        val descriptor = descriptor(review.action.operation) ?: return null
        val label = if (review.action == HouseholdPreparedFoodAction.CONFIRM_LEFTOVER) "Confirmar sobrante medido" else "Usar preparado"
        return draft(chat, requestId, descriptor, review.payload, label + ": " + review.thousandths + " milésimas " + review.unit.name) {
            reality.canWriteHousehold16PreparedFoodDev(review)
        }
    }

    private suspend fun draft(
        chat: ConversationId, requestId: String, descriptor: OperationContractDescriptor,
        payload: CanonicalPayload, description: String, allowed: () -> Boolean,
    ): ConversationPlanReviewSnapshot? {
        val reviewId = prefix + CanonicalHashBuilder.domain("w05.recipe.review.v1")
            .string("chat", chat.value).string("request", requestId).sha256Hex()
        val plan = draftPlan(descriptor, payload, reviewId)
        val previous = workspace.reviews(chat).firstOrNull { it.reviewId == reviewId }
        if (previous != null) return previous.takeIf { it.planFingerprint == plan.planFingerprint && selected(chat) }
        if (!allowed()) return null
        val snapshot = workspace.snapshot()
        val timeline = workspace.readTimeline(chat) ?: return null
        if (!selected(chat) || timeline.revision != snapshot.revision ||
            workspace.snapshot().revision != snapshot.revision) return null
        val saved = workspace.createPlanReview(WorkspacePlanReviewCreateRequest(
            chat, reviewId, timeline.authorityToken, snapshot.revision, plan.planFingerprint,
            description, PreparedPlanEnvelopeCodec.encode(plan), IdempotencyKey("draft:" + reviewId),
        ))
        return (saved as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    private fun draftPlan(
        descriptor: OperationContractDescriptor, payload: CanonicalPayload, reviewId: String,
    ): PreparedPlan {
        val id = if (descriptor.operationId == op) "household-recipe-save" else "household-kitchen-mutation"
        return PreparedPlan.of(ApplyPlanNode(PlanNodeId(id),
            PreparedOperation(descriptor, payload, DependencyStampSet.empty(), IdempotencyKey(reviewId)),
            emptySet()))
    }

    /** Rebuild the exact expected payload from the independently admitted gesture, not UI text. */
    private suspend fun expectedFoodApprovalPayload(
        context: ConversationPlanReviewContext, target: Sql16DevFoodTarget,
    ): CanonicalPayload? {
        if (target.kind != Sql16DevFoodKind.UNDO) {
            return runCatching {
                HouseholdPreparedFoodReview(
                    if (target.kind == Sql16DevFoodKind.MEASURE) HouseholdPreparedFoodAction.CONFIRM_LEFTOVER
                    else HouseholdPreparedFoodAction.USE,
                    actor.principal, context.conversationId.value, generation, actor.epoch,
                    target.prepRef, target.prepReceipt, target.revision, target.unit,
                    target.thousandths, target.lotRef,
                ).payload
            }.getOrNull()
        }
        val source = reviews(context.conversationId).singleOrNull {
            it.state == ConversationPlanReviewState.COMMITTED &&
                it.receipt?.transactionId?.value == target.originReceipt
        }?.context() ?: return null
        val o = origin(source) ?: return null
        if (o.food?.let { target.matchesOrigin(it, o.receipt.transactionId.value) } != true) return null
        return HouseholdKitchenUndoReview(actor.principal, generation, actor.epoch, source,
            o.receipt, o.operation, o.ref, o.digest).payload
    }

    override suspend fun approve(context: ConversationPlanReviewContext): ConversationPlanReviewSnapshot? {
        if (actor.productFoodReceiptOnly || !owns(context)) return null
        actor.productFoodTarget?.let { target ->
            // load() is deliberately APPROVED/APPLYING/RECOVERING_UNKNOWN only.
            // Verify the sealed PENDING snapshot, then independently reconstruct its expected plan.
            val pending = workspace.snapshotSelectedPlanReview(
                context.conversationId, context.reviewId, workspace.snapshot().revision,
            )?.second ?: return null
            if (pending.context() != context || pending.state != ConversationPlanReviewState.PENDING) return null
            val descriptor = descriptor(target.operation) ?: return null
            val payload = expectedFoodApprovalPayload(context, target) ?: return null
            val expected = draftPlan(descriptor, payload, context.reviewId)
            if (expected.planFingerprint != pending.planFingerprint) return null
            val decoded = decode(context, PreparedPlanEnvelopeCodec.encode(expected), exactEpoch = true) ?: return null
            if (!canApply(decoded)) return null
        }
        // The canonical decision still atomically rechecks the context and PENDING state.
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + context.reviewId)) as? ConversationReviewDecision.Saved)?.review
    }

    override suspend fun reviews(chat: ConversationId): List<ConversationPlanReviewSnapshot> =
        if (!selected(chat)) emptyList() else workspace.reviews(chat).filter { it.reviewId.startsWith(prefix) }

    private data class Decoded(
        val node: ApplyPlanNode, val save: HouseholdRecipeSaveReview?, val lifecycle: HouseholdKitchenLifecycleReview?,
        val undo: HouseholdKitchenUndoReview? = null,
        val preparation: HouseholdKitchenPreparationReview? = null,
        val food: HouseholdPreparedFoodReview? = null,
    )

    private fun descriptor(operation: OperationId) = catalog.current(operation)?.takeIf {
        val undo = operation == HouseholdKitchenUndoReview.OPERATION
        it.capabilityId == CapabilityId(if (undo) "N-016" else "N-037") &&
            it.canonicalExecutor == ExecutorId(if (undo) "undo-coordinator" else "household") &&
            it.executionProfile == ExecutionProfile.REALITY_MUTATION && it.exposure == ContractExposure.BINDABLE
    }

    private fun decode(
        context: ConversationPlanReviewContext, bytes: ByteArray, exactEpoch: Boolean,
        enforceGrant: Boolean = true, allowUndo: Boolean = true,
    ): Decoded? {
        val plan = runCatching { PreparedPlanEnvelopeCodec.decode(bytes) }.getOrNull() ?: return null
        if (plan.planFingerprint != context.planFingerprint) return null
        val node = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
        val prepared = node.preparedOperation
        val operation = prepared.contract.operationId
        actor.betaMenu?.let { if (operation!=it.operation || prepared.payload!=it.payload) return null }
        if (node.dependsOn.isNotEmpty() || prepared.contract != descriptor(operation) ||
            prepared.idempotencyKey != IdempotencyKey(context.reviewId) ||
            prepared.dependencyStamps != DependencyStampSet.empty()) return null
        HouseholdPreparedFoodReview.decode(prepared.payload)?.let { r ->
            if (r.action.operation != operation || r.principal != actor.principal || r.chat != context.conversationId.value ||
                r.generation != generation || (exactEpoch && r.epoch != actor.epoch) || (enforceGrant && !foodAllowed(r))) return null
            return Decoded(node, null, null, food = r)
        }
        if (operation == HouseholdKitchenPreparationReview.OPERATION) {
            val r = HouseholdKitchenPreparationReview.decode(prepared.payload) ?: return null
            if (r.principal != actor.principal || r.chat != context.conversationId.value || r.generation != generation ||
                (exactEpoch && r.epoch != actor.epoch) ||
                (enforceGrant && (actor.productFoodTarget != null || !actor.mayChange(operation, r.recipe.value)))) return null
            // Undo verifies a historical COMMITTED preparation without granting another preparation.
            // Every live preparation decoder still uses enforceGrant=true and rechecks the current grant.
            return Decoded(node, null, null, preparation = r)
        }
        if (operation == HouseholdKitchenUndoReview.OPERATION) {
            if (!allowUndo) return null
            val r = HouseholdKitchenUndoReview.decode(prepared.payload) ?: return null
            if (r.principal != actor.principal || r.source.conversationId != context.conversationId || r.generation != generation ||
                (exactEpoch && r.epoch != actor.epoch) || !actor.mayChange(operation, r.target) || !verifiedUndo(r)) return null
            return Decoded(node, null, null, r)
        }
        if (operation == op) {
            val r = HouseholdRecipeSaveReview.decode(prepared.payload) ?: return null
            if (r.principal != actor.principal || r.conversation != context.conversationId.value ||
                r.generation != generation || (exactEpoch && r.epoch != actor.epoch) || (enforceGrant && !actor.maySave(r.recipe.id))) return null
            return Decoded(node, r, null)
        }
        val r = HouseholdKitchenLifecycleReview.decode(prepared.payload) ?: return null
        if (r.change.action.operationId != operation || r.principal != actor.principal ||
            r.chat != context.conversationId.value || r.generation != generation ||
            (exactEpoch && r.epoch != actor.epoch) || (enforceGrant && !actor.mayChange(operation, r.change.ref))) return null
        return Decoded(node, null, r)
    }

    private fun canApply(decoded: Decoded): Boolean =
        decoded.save?.let(reality::canSaveHousehold16RecipeDev)
            ?: decoded.preparation?.let(reality::canPrepareHousehold16KitchenDev)
            ?: decoded.food?.let(reality::canWriteHousehold16PreparedFoodDev)
            ?: decoded.undo?.let { reality.canUndoHousehold16KitchenDev(it, actor.todayEpochDay()) }
            ?: reality.canChangeHousehold16KitchenDev(checkNotNull(decoded.lifecycle), actor.todayEpochDay())

    private fun mutate(decoded: Decoded, scope: RealityTransactionScope): Boolean =
        decoded.save?.let { reality.saveHousehold16RecipeDev(it, scope) }
            ?: decoded.preparation?.let { reality.prepareHousehold16KitchenDev(it, scope,
                actor.confirmationMs(), actor.afterBatchLineFixture) }
            ?: decoded.food?.let { reality.writeHousehold16PreparedFoodDev(it, scope) }
            ?: decoded.undo?.let { reality.undoHousehold16KitchenDev(it, actor.todayEpochDay(), scope, actor.confirmationMs()) }
            ?: reality.changeHousehold16KitchenDev(checkNotNull(decoded.lifecycle), actor.todayEpochDay(), scope)

    private fun denied() = ReviewedConversationApplyResult.Denied("recipe_save_not_admitted")

    override fun apply(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        if (actor.productFoodReceiptOnly || !owns(context)) return denied()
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
        if (!canApply(decoded)) return denied()
        return coordinator(context, decoded, loaded.envelope()).apply(context)
    }

    override fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult {
        if (!owns(context)) return denied()
        val loaded = workspace.load(context) ?: return denied()
        val decoded = decode(context, loaded.envelope(), exactEpoch = false) ?: return denied()
        return coordinator(context, decoded, loaded.envelope()).reconcileCommittedOnly(context)
    }

    /** Recovery by exact canonical identity; never enter Apply even for COMMITTED. */
    override suspend fun checkExactMenuReceipt(chat: ConversationId, key: Sql16DevMenuReceiptKey): ReviewedConversationApplyResult {
        if (!selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch) return denied()
        val snapshot = reviews(chat).singleOrNull {
            it.reviewId == key.reviewId && it.planFingerprint == key.fingerprint
        } ?: return ReviewedConversationApplyResult.RecoveryRequired
        val context = snapshot.context()
        val closed = if (snapshot.state == ConversationPlanReviewState.COMMITTED) workspace.loadCommitted(context) else null
        val envelope = closed?.envelope() ?: workspace.load(context)?.envelope()
            ?: return ReviewedConversationApplyResult.RecoveryRequired
        val decoded = decode(context, envelope, exactEpoch = false, allowUndo = false) ?: return denied()
        val target = decoded.save?.recipe?.id?.value ?: decoded.lifecycle?.change?.ref ?: return denied()
        if (decoded.node.preparedOperation.contract.operationId != key.target.operation || target != key.target.ref)
            return denied()
        if (closed != null) {
            val receipt = closed.review.receipt ?: return ReviewedConversationApplyResult.RecoveryRequired
            val attempt = reality.applyAttemptLookup.find(receipt.transactionId)
            if (attempt == null || attempt.state != ApplyAttemptJournalState.COMMITTED ||
                attempt.transactionId != receipt.transactionId || attempt.planFingerprint != key.fingerprint ||
                reality.executionReceiptLookup.find(receipt.transactionId) != receipt ||
                !selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch)
                return ReviewedConversationApplyResult.RecoveryRequired
            return ReviewedConversationApplyResult.Committed(receipt, closed.review)
        }
        if (snapshot.state != ConversationPlanReviewState.APPLYING &&
            snapshot.state != ConversationPlanReviewState.RECOVERING_UNKNOWN)
            return ReviewedConversationApplyResult.RecoveryRequired
        return reconcile(context)
    }

    /** Recovery by exact canonical identity; never enter Apply even for COMMITTED. */
    override suspend fun checkExactFoodReceipt(chat: ConversationId, key: Sql16DevFoodReceiptKey): ReviewedConversationApplyResult {
        if (!actor.productFoodReceiptOnly || actor.productFoodTarget != key.target || !selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch) return denied()
        val snapshot = reviews(chat).singleOrNull {
            it.reviewId == key.reviewId && it.planFingerprint == key.fingerprint
        } ?: return ReviewedConversationApplyResult.RecoveryRequired
        val context = snapshot.context()
        val closed = if (snapshot.state == ConversationPlanReviewState.COMMITTED) workspace.loadCommitted(context) else null
        val envelope = closed?.envelope() ?: workspace.load(context)?.envelope()
            ?: return ReviewedConversationApplyResult.RecoveryRequired
        val decoded = decode(context, envelope, exactEpoch = false) ?: return denied()
        val matches = decoded.food?.let { key.target.matchesFood(it) }
            ?: decoded.undo?.let { undo ->
                key.target.kind == Sql16DevFoodKind.UNDO && undo.target == key.target.prepRef &&
                    undo.receipt.transactionId.value == key.target.originReceipt && verifiedUndo(undo)
            } ?: false
        if (!matches || decoded.node.preparedOperation.contract.operationId != key.target.operation) return denied()
        if (closed != null) {
            val receipt = closed.review.receipt ?: return ReviewedConversationApplyResult.RecoveryRequired
            val attempt = reality.applyAttemptLookup.find(receipt.transactionId)
            if (attempt == null || attempt.state != ApplyAttemptJournalState.COMMITTED ||
                attempt.transactionId != receipt.transactionId || attempt.planFingerprint != key.fingerprint ||
                reality.executionReceiptLookup.find(receipt.transactionId) != receipt ||
                !selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch)
                return ReviewedConversationApplyResult.RecoveryRequired
            return ReviewedConversationApplyResult.Committed(receipt, closed.review)
        }
        if (snapshot.state != ConversationPlanReviewState.APPLYING &&
            snapshot.state != ConversationPlanReviewState.RECOVERING_UNKNOWN)
            return ReviewedConversationApplyResult.RecoveryRequired
        return reconcile(context)
    }

    /** Recovery by exact canonical identity; never enter Apply even for COMMITTED. */
    override suspend fun checkExactPrepReceipt(chat: ConversationId, key: Sql16DevPrepReceiptKey): ReviewedConversationApplyResult {
        if (!selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch) return denied()
        val snapshot = reviews(chat).singleOrNull {
            it.reviewId == key.reviewId && it.planFingerprint == key.fingerprint
        } ?: return ReviewedConversationApplyResult.RecoveryRequired
        val context = snapshot.context()
        val closed = if (snapshot.state == ConversationPlanReviewState.COMMITTED) workspace.loadCommitted(context) else null
        val envelope = closed?.envelope() ?: workspace.load(context)?.envelope()
            ?: return ReviewedConversationApplyResult.RecoveryRequired
        val decoded = decode(context, envelope, exactEpoch = false) ?: return denied()
        val matches = decoded.preparation?.let { key.target.matches(it) }
            ?: decoded.undo?.let { key.target.matches(it) && origin(it.source)?.food == null } ?: false
        if (!matches || decoded.node.preparedOperation.contract.operationId != key.target.operation) return denied()
        if (closed != null) {
            val receipt = closed.review.receipt ?: return ReviewedConversationApplyResult.RecoveryRequired
            val attempt = reality.applyAttemptLookup.find(receipt.transactionId)
            if (attempt == null || attempt.state != ApplyAttemptJournalState.COMMITTED ||
                attempt.transactionId != receipt.transactionId || attempt.planFingerprint != key.fingerprint ||
                reality.executionReceiptLookup.find(receipt.transactionId) != receipt ||
                !selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch)
                return ReviewedConversationApplyResult.RecoveryRequired
            return ReviewedConversationApplyResult.Committed(receipt, closed.review)
        }
        if (snapshot.state != ConversationPlanReviewState.APPLYING &&
            snapshot.state != ConversationPlanReviewState.RECOVERING_UNKNOWN)
            return ReviewedConversationApplyResult.RecoveryRequired
        return reconcile(context)
    }

    override suspend fun observeExactRecipeReceipt(chat: ConversationId, recipe: HouseholdRecipeId): ReviewedConversationApplyResult {
        if (!selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch || !actor.maySave(recipe)) return denied()
        // This principal belongs exclusively to one recipe.save. Unknown is not absence.
        val history = workspace.reviews(chat).filter { it.reviewId.startsWith(prefix) }
        if (history.any { it.state == ConversationPlanReviewState.APPLYING ||
                it.state == ConversationPlanReviewState.RECOVERING_UNKNOWN }) return ReviewedConversationApplyResult.RecoveryRequired
        val final = history.filter { it.state == ConversationPlanReviewState.COMMITTED }
        if (final.size > 1) return ReviewedConversationApplyResult.RecoveryRequired
        val snapshot = final.singleOrNull() ?: return denied()
        val context = snapshot.context()
        val closed = workspace.loadCommitted(context) ?: return ReviewedConversationApplyResult.RecoveryRequired
        val exact = decode(context, closed.envelope(), exactEpoch = false)?.save
        if (exact == null || exact.recipe.id != recipe || exact.recipe.revision != 0L) return ReviewedConversationApplyResult.RecoveryRequired
        val receipt = closed.review.receipt ?: return ReviewedConversationApplyResult.RecoveryRequired
        val attempt = reality.applyAttemptLookup.find(receipt.transactionId)
        if (attempt == null || attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != receipt.planFingerprint ||
            reality.executionReceiptLookup.find(receipt.transactionId) != receipt) return ReviewedConversationApplyResult.RecoveryRequired
        if (!selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch) return denied()
        return ReviewedConversationApplyResult.Committed(receipt, closed.review)
    }

    override suspend fun reconcileExactRecipeReceipt(chat: ConversationId, recipe: HouseholdRecipeId): ReviewedConversationApplyResult {
        val observed = observeExactRecipeReceipt(chat, recipe)
        if (observed != ReviewedConversationApplyResult.RecoveryRequired) return observed
        if (!selected(chat) || !actor.foreground() || actor.currentEpoch() != actor.epoch || !actor.maySave(recipe)) return denied()
        val history = workspace.reviews(chat).filter { it.reviewId.startsWith(prefix) }
        if (history.any { it.state == ConversationPlanReviewState.COMMITTED })
            return ReviewedConversationApplyResult.RecoveryRequired
        val interrupted = history.filter { it.state == ConversationPlanReviewState.APPLYING ||
            it.state == ConversationPlanReviewState.RECOVERING_UNKNOWN }.singleOrNull()
            ?: return ReviewedConversationApplyResult.RecoveryRequired
        val context = interrupted.context()
        val loaded = workspace.load(context) ?: return ReviewedConversationApplyResult.RecoveryRequired
        val exact = decode(context, loaded.envelope(), exactEpoch = false)?.save
        if (exact == null || exact.recipe.id != recipe || exact.recipe.revision != 0L) return denied()
        // This coordinator path verifies a previously committed Reality attempt; it cannot execute a binding.
        return reconcile(context)
    }

    private fun coordinator(
        context: ConversationPlanReviewContext, decoded: Decoded, envelope: ByteArray,
    ): ReviewedConversationApplyCoordinator {
        var promoted: ApplyAttemptIdentity? = null
        var consumed = false
        val operation = decoded.node.preparedOperation.contract.operationId
        fun exactPermission(): Boolean {
            requireHost()
            return decoded.food?.let(::foodAllowed) ?: decoded.save?.let { actor.maySave(it.recipe.id) }
                ?: actor.mayChange(operation, decoded.undo?.target ?: decoded.preparation?.recipe?.value ?: checkNotNull(decoded.lifecycle).change.ref)
        }
        val beta=actor.betaMenu
        val verifiedReceipts=if(beta==null) reality.executionReceiptLookup else ExecutionReceiptLookupPort { tx ->
            reality.proveBetaKitchenMenuReceipt(tx,context.planFingerprint)
        }
        val trusted = object : TrustedConversationApplyReviewPort by workspace {
            override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                if(beta!=null) { requireHost(); if(!selected(context.conversationId))return null }
                return workspace.load(context)?.takeIf { beta==null || it.envelope().contentEquals(envelope) }
            }
            override fun advance(
                intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort,
            ): ConversationReviewDecision {
                requireHost()
                if (intent is ConversationPlanReviewIntent.ObserveCommitted &&
                    (beta==null || beta.action.gesture==BetaKitchenMenuGesture.APPLY)) afterRealityCommitFixture()
                if(beta==null)return workspace.advance(intent,key,attempts,receipts)
                val result=workspace.advanceBetaKitchenMenu(intent,key,attempts,receipts,beta.revision,beta.workspaceFence)
                if(result is ConversationReviewDecision.Saved && !result.replayed) {
                    beta.advanced(workspace.snapshot().revision)
                    if(intent is ConversationPlanReviewIntent.BeginApply)beta.afterBegin()
                }
                return result
            }
        }
        val binding = object : OperationBindingPort, OperationRevalidationPort {
            override val operationId = operation
            override val descriptor = OperationBindingDescriptor(operation,
                decoded.node.preparedOperation.contract.canonicalExecutor, ExecutionProfile.REALITY_MUTATION)
            override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult =
                if (preparedOperation == decoded.node.preparedOperation && exactPermission() &&
                    canApply(decoded)) OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "recipe_stale")
            override fun execute(
                preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope,
            ): OperationBindingExecutionResult =
                if (preparedOperation == decoded.node.preparedOperation && exactPermission() &&
                    mutate(decoded, transactionScope)) OperationBindingExecutionResult.Completed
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
            check(decoded.undo?.let(::verifiedUndo) != false)
            if(beta==null) reality.applyAttemptIdentities.resolve(plan) else reality.reserveBetaKitchenMenu(plan)
        }
        return ReviewedConversationApplyCoordinator(
            trusted, PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identityPort, verifiedReceipts),
            ApplyPreflightGate(catalog, reality, listOf(binding)), ApplyBindingResolutionGate(listOf(binding)),
            ApplyTransactionExecutor(reality, reality, authorized, final),
            reality.applyAttemptLookup, verifiedReceipts,
        ) { applying, identity ->
            val current = workspace.load(applying.context())
            val ok = applying.state == ConversationPlanReviewState.APPLYING &&
                applying.transactionId == identity.transactionId && applying.planFingerprint == context.planFingerprint &&
                current?.review == applying && current.envelope().contentEquals(envelope) &&
                selected(context.conversationId) && exactPermission() && (decoded.undo?.let(::verifiedUndo) != false)
            if (ok) promoted = identity
            ok
        }
    }
}
