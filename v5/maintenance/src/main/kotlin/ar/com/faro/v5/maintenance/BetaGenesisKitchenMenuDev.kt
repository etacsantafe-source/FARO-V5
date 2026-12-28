package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.BetaKitchenMenuGate
import java.nio.file.Path
import java.util.UUID

/** Typed local declaration. Recipe/menu, preparation and measured food only; no general stock, Finance or Undo. */
sealed interface BetaKitchenMenuCommand {
    data class Save(val recipe: HouseholdRecipe) : BetaKitchenMenuCommand
    data class Change(val change: HouseholdKitchenLifecycleChange) : BetaKitchenMenuCommand
    data class FoodMeasure(val prepRef: String, val prepTransactionRef: String, val expectedRevision: Long,
        val unit: HouseholdNeedUnit, val thousandths: Int) : BetaKitchenMenuCommand
    data class FoodUse(val prepRef: String, val prepTransactionRef: String, val expectedRevision: Long,
        val unit: HouseholdNeedUnit, val thousandths: Int, val sourceRef: String) : BetaKitchenMenuCommand
    /** Immutable lot allocation declaration, copied before issuing either grant. */
    class Prepare(val recipe: HouseholdRecipeId, val recipeRevision: Long, val servings: Int,
        val mealRef: String?, val mealRevision: Long?, val ledgerRevision: Long,
        allocations: List<HouseholdPreparationAllocation>) : BetaKitchenMenuCommand {
        val allocations: List<HouseholdPreparationAllocation> = java.util.Collections.unmodifiableList(
            allocations.sortedWith(compareBy({it.item.value},{it.quantity.unit.name},{it.lot.value})))
        init {
            require(recipeRevision>0L && servings>0 && ledgerRevision>=0L && (mealRef==null)==(mealRevision==null))
            require(mealRevision==null || mealRevision>0L)
            require(this.allocations.size in 1..64 && this.allocations.distinctBy {
                Triple(it.item,it.quantity.unit,it.lot)
            }.size==this.allocations.size)
        }
        private fun key()=listOf(recipe,recipeRevision,servings,mealRef,mealRevision,ledgerRevision,allocations)
        override fun equals(other:Any?)=other is Prepare && key()==other.key()
        override fun hashCode()=key().hashCode()
    }
}
enum class BetaKitchenMenuGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaKitchenMenuAction(
    val requestId: String, val chat: ConversationId, val command: BetaKitchenMenuCommand,
    val gesture: BetaKitchenMenuGesture, val expectedWorkspaceRevision: Long,
    val reviewContext: ConversationPlanReviewContext? = null,
) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && expectedWorkspaceRevision >= 0L)
        require((gesture == BetaKitchenMenuGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == chat)
    }
}
data class BetaKitchenMenuDisplay(val context: ConversationPlanReviewContext,
    val workspaceRevision: Long, val state: ConversationPlanReviewState, val receipt: ExecutionReceipt? = null)
sealed interface BetaKitchenMenuResult {
    data class Observed(val display: BetaKitchenMenuDisplay) : BetaKitchenMenuResult
    data object Denied : BetaKitchenMenuResult
    data object Unknown : BetaKitchenMenuResult
    data object Unavailable : BetaKitchenMenuResult
}

/** One action bound to an authenticated root. The canonical payload includes all
 * recipe ingredients or lifecycle facts, not merely the object identifier. */
internal class BetaKitchenMenuReviewScope(
    val action: BetaKitchenMenuAction, val payload: CanonicalPayload, val operation: OperationId,
    val workspaceFence: ProductChatCommitFence, val realityGate: BetaKitchenMenuGate,
    val afterBegin: () -> Unit,
) {
    var revision = action.expectedWorkspaceRevision
        private set
    fun advanced(current: Long) { check(current > revision); revision = current }
}

internal class BetaGenesisKitchenMenuMaterialScope(
    private val directory: Path, private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val fence: () -> Unit, private val quarantine: (Throwable) -> Unit,
) {
    private var live = true
    private var used = false
    private val thread = Thread.currentThread()
    private val pointer = evidence.material.pointer
    private val generation = HouseholdReviewGeneration(pointer.generationId.value, pointer.sequence)
    // Same Household principal as the authenticated combined-purchase graph, no new owner.
    private val principal = CanonicalHashBuilder.domain("faro.beta.w06.principal.v1")
        .string("installation", evidence.material.request.installationId)
        .string("platform", evidence.material.platformIdentitySha256)
        .string("phase", evidence.phaseSha256).sha256Hex()
    private fun physicalCurrent() {
        check(live && Thread.currentThread() === thread)
        check(physical.requireRealityFile(gate, generation.id, generation.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    internal fun requireLive() { physicalCurrent(); fence(); physicalCurrent() }
    internal fun invalidate() { check(Thread.currentThread() === thread); live = false }
    internal fun execute(a: BetaKitchenMenuAction, current: () -> Unit, workspaceFence: ProductChatCommitFence,
        reserveFence: ProductChatCommitFence, realityFence: ProductChatCommitFence,
        afterBegin: () -> Unit, afterLine: (Int) -> Unit, beforeCommit: () -> Unit, afterCommit: () -> Unit): BetaKitchenMenuResult {
        requireLive(); current(); check(!used); used = true
        val command = a.command
        val operation: OperationId
        val payload: CanonicalPayload
        // Epoch is the stable material generation for canonical reconstruction;
        // ephemeral grants are separately bound to session, action and expiry.
        val epoch = generation.sequence
        when (command) {
            is BetaKitchenMenuCommand.Save -> {
                operation = HouseholdRecipeSaveReview.OPERATION
                payload = HouseholdRecipeSaveReview(principal, a.chat.value, generation, epoch, a.requestId, command.recipe).payload
            }
            is BetaKitchenMenuCommand.Change -> {
                operation = command.change.action.operationId
                payload = HouseholdKitchenLifecycleReview(principal, a.chat.value, generation, epoch, a.requestId, command.change).payload
            }
            is BetaKitchenMenuCommand.Prepare -> {
                operation = HouseholdKitchenPreparationReview.OPERATION
                payload = HouseholdKitchenPreparationReview(principal,a.chat.value,generation,epoch,
                    command.recipe,command.recipeRevision,command.servings,command.mealRef,command.mealRevision,
                    command.ledgerRevision,command.allocations).payload
            }
            is BetaKitchenMenuCommand.FoodMeasure -> {
                val r=HouseholdPreparedFoodReview(HouseholdPreparedFoodAction.CONFIRM_LEFTOVER,
                    principal,a.chat.value,generation,epoch,command.prepRef,command.prepTransactionRef,
                    command.expectedRevision,command.unit,command.thousandths)
                operation=r.action.operation;payload=r.payload
            }
            is BetaKitchenMenuCommand.FoodUse -> {
                val r=HouseholdPreparedFoodReview(HouseholdPreparedFoodAction.USE,
                    principal,a.chat.value,generation,epoch,command.prepRef,command.prepTransactionRef,
                    command.expectedRevision,command.unit,command.thousandths,command.sourceRef)
                operation=r.action.operation;payload=r.payload
            }
        }
        val writable = a.gesture == BetaKitchenMenuGesture.APPLY
        val realityGate = BetaKitchenMenuGate(operation, payload, writable,
            reserveFence.takeIf { writable }, realityFence.takeIf { writable }, beforeCommit)
        val review = BetaKitchenMenuReviewScope(a,payload,operation,workspaceFence,realityGate,afterBegin)
        val actor = Sql16DevRecipeActor(principal,epoch,{ current(); epoch },{ current(); true },
            { id -> current(); command is BetaKitchenMenuCommand.Save && id == command.recipe.id },
            { op, ref -> current(); op==operation && when(command) {
                is BetaKitchenMenuCommand.Change -> ref==command.change.ref
                is BetaKitchenMenuCommand.Prepare -> ref==command.recipe.value
                is BetaKitchenMenuCommand.FoodUse -> ref==command.prepRef
                else -> false
            } },
            afterBatchLineFixture = afterLine,
            mayMeasureLeftover = { ref -> current(); command is BetaKitchenMenuCommand.FoodMeasure && ref==command.prepRef },
            betaMenu = review)
        return useSql16DevRecipeSaveHost(directory,pointer,gate,actor,{ physicalCurrent(); current() },quarantine,
            afterCommit) { host -> host.executeBetaMenu(a) }.also { requireLive(); current() }
    }
}

/** Independent, ephemeral Workspace and Household grants. Never an owner of data. */
class BetaGenesisKitchenMenuDev private constructor(
    private val platform: BetaGenesisAndroidPlatform, private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var session = UUID.randomUUID()
    private var foreground = false
    private var closed = false
    private var running = false
    private data class Grant(val action: BetaKitchenMenuAction, val session: UUID,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspace: Grant? = null
    private var household: Grant? = null
    private class Revoked : IllegalStateException("Beta exact kitchen/menu authority lost")
    internal enum class Edge { AFTER_BEGIN, AFTER_PREPARATION_LINE, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT }
    private fun reset() { session = UUID.randomUUID(); workspace = null; household = null }
    fun foregroundEnteredDev() = synchronized(mutex) { check(!closed); if (!foreground) { reset(); foreground = true } }
    fun foregroundLostDev() = synchronized(mutex) { foreground = false; reset() }
    override fun close() = synchronized(mutex) { closed = true; foreground = false; reset() }
    private fun issue(a: BetaKitchenMenuAction, millis: Long): Grant {
        check(!closed && foreground && !running); require(millis in 1L..120_000L)
        return Grant(a,session,phase,System.nanoTime(),millis*1_000_000L)
    }
    private fun valid(g: Grant?, a: BetaKitchenMenuAction) = g != null && !closed && foreground &&
        g.session==session && g.phase==phase && g.action==a && (System.nanoTime()-g.issued) in 0L until g.lifetime
    fun confirmWorkspaceGestureDev(a: BetaKitchenMenuAction,millis: Long=120_000L) = synchronized(mutex) { workspace=issue(a,millis) }
    fun confirmHouseholdGestureDev(a: BetaKitchenMenuAction,millis: Long=120_000L) = synchronized(mutex) { household=issue(a,millis) }
    fun revokeWorkspaceDev() = synchronized(mutex) { workspace=null }
    fun revokeHouseholdDev() = synchronized(mutex) { household=null }

    fun execute(a: BetaKitchenMenuAction) = executeForTest(a){}
    internal fun executeForTest(a: BetaKitchenMenuAction, fault: (Edge)->Unit): BetaKitchenMenuResult {
        val grants = synchronized(mutex) {
            if(running || !valid(workspace,a) || !valid(household,a)) return BetaKitchenMenuResult.Denied
            running=true; workspace to household
        }
        var touched=false
        var reserved=false
        var committed=false
        fun current()=synchronized(mutex) {
            if(workspace !== grants.first || household !== grants.second ||
                !valid(grants.first,a) || !valid(grants.second,a)) throw Revoked()
        }
        return try {
            var result: BetaKitchenMenuResult=BetaKitchenMenuResult.Unavailable
            BetaGenesisMaterialAdmission.borrowKitchenMenuAndroidDev(platform,gate) { material ->
                check(material.evidence==phase);current()
                val wf=ProductChatCommitFence { c -> synchronized(mutex) {
                    current();material.requireLive();current();touched=true;c()
                } }
                val rf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaKitchenMenuGesture.APPLY && !reserved)
                    current();material.requireLive();current();reserved=true;c()
                } }
                val cf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaKitchenMenuGesture.APPLY && reserved && !committed)
                    current();material.requireLive();current();c();committed=true
                } }
                result=material.execute(a,::current,wf,rf,cf,
                    { fault(Edge.AFTER_BEGIN) },{ fault(Edge.AFTER_PREPARATION_LINE) },{ fault(Edge.BEFORE_REALITY_COMMIT) },
                    { check(committed);fault(Edge.AFTER_REALITY_COMMIT) })
                current()
            }
            if(reserved && result==BetaKitchenMenuResult.Denied) BetaKitchenMenuResult.Unknown else result
        } catch(_:Revoked) {
            if(touched || reserved || committed) BetaKitchenMenuResult.Unknown else BetaKitchenMenuResult.Denied
        } catch(_:Exception) {
            if(touched || reserved || committed) BetaKitchenMenuResult.Unknown else BetaKitchenMenuResult.Unavailable
        } finally {
            synchronized(mutex) { if(workspace===grants.first)workspace=null;if(household===grants.second)household=null;running=false }
        }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform,gate: SingleProcessMaterialWriteGate) =
            BetaGenesisKitchenMenuDev(platform,gate,BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate))
    }
}
