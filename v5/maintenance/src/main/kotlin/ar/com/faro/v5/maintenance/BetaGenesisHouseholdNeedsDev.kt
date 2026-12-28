package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Path
import java.util.UUID

/** Only an exact local N033 intent, and subsequently its sealed canonical payload. */
enum class BetaHouseholdNeedsGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaHouseholdNeedsAction(
    val requestId: String, val chat: ConversationId, val operation: HouseholdNeedReviewAction,
    val gesture: BetaHouseholdNeedsGesture, val expectedWorkspaceRevision: Long,
    val expectedNeedsRevision: Long, val request: HouseholdNeedReviewRequest? = null,
    val payload: CanonicalPayload? = null, val reviewContext: ConversationPlanReviewContext? = null,
) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) &&
            expectedWorkspaceRevision >= 0L && expectedNeedsRevision >= 0L)
        if (gesture == BetaHouseholdNeedsGesture.OPEN_REVIEW) {
            require(request != null && payload == null && reviewContext == null)
            require(operation == when(request) {
                is HouseholdNeedReviewRequest.Add -> HouseholdNeedReviewAction.ADD
                is HouseholdNeedReviewRequest.Edit -> HouseholdNeedReviewAction.UPDATE
                is HouseholdNeedReviewRequest.Complete -> HouseholdNeedReviewAction.COMPLETE
                is HouseholdNeedReviewRequest.Remove -> HouseholdNeedReviewAction.REMOVE
            })
        } else {
            require(request == null && payload != null && reviewContext?.conversationId == chat)
            val review = requireNotNull(HouseholdNeedReview.decode(payload))
            require(review.action == operation && review.expectedRevision == expectedNeedsRevision)
        }
    }
}
data class BetaHouseholdNeedsDisplay(val context: ConversationPlanReviewContext,
    val workspaceRevision: Long, val state: ConversationPlanReviewState,
    val payload: CanonicalPayload, val summary: String, val receipt: ExecutionReceipt? = null)
sealed interface BetaHouseholdNeedsResult {
    data class Observed(val display: BetaHouseholdNeedsDisplay) : BetaHouseholdNeedsResult
    data object Denied : BetaHouseholdNeedsResult
    data object Unknown : BetaHouseholdNeedsResult
    data object Unavailable : BetaHouseholdNeedsResult
}

internal class BetaGenesisHouseholdNeedsMaterialScope(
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
    internal fun execute(a: BetaHouseholdNeedsAction, current: () -> Unit,
        workspaceFence: ProductChatCommitFence, reserveFence: ProductChatCommitFence,
        realityFence: ProductChatCommitFence, afterBegin: () -> Unit, beforeCommit: () -> Unit,
        afterCommit: () -> Unit): BetaHouseholdNeedsResult {
        requireLive(); current(); check(!used); used = true
        val id="beta-needs:"+CanonicalHashBuilder.domain("faro.beta.needs.review.v1")
            .string("principal",principal).string("chat",a.chat.value)
            .string("generation",generation.id).string("sequence",generation.sequence.toString())
            .string("request",a.requestId).sha256Hex()
        fun bound() { physicalCurrent();current() }
        return useSql16DevHouseholdNeedsHost(directory,gate,physical,a,generation,id,::bound,quarantine,
            workspaceFence,reserveFence,realityFence,afterBegin,beforeCommit,afterCommit).also { requireLive();current() }
    }
}

/** Independent, ephemeral Workspace and Household grants. Never an owner of data. */
class BetaGenesisHouseholdNeedsDev private constructor(
    private val platform: BetaGenesisAndroidPlatform, private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var session = UUID.randomUUID()
    private var foreground = false
    private var closed = false
    private var running = false
    private data class Grant(val action: BetaHouseholdNeedsAction, val session: UUID,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspace: Grant? = null
    private var household: Grant? = null
    private class Revoked : IllegalStateException("Beta exact household needs authority lost")
    internal enum class Edge { AFTER_BEGIN, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT }
    private fun reset() { session = UUID.randomUUID(); workspace = null; household = null }
    fun foregroundEnteredDev() = synchronized(mutex) { check(!closed); if (!foreground) { reset(); foreground = true } }
    fun foregroundLostDev() = synchronized(mutex) { foreground = false; reset() }
    override fun close() = synchronized(mutex) { closed = true; foreground = false; reset() }
    private fun issue(a: BetaHouseholdNeedsAction, millis: Long): Grant {
        check(!closed && foreground && !running); require(millis in 1L..120_000L)
        return Grant(a,session,phase,System.nanoTime(),millis*1_000_000L)
    }
    private fun valid(g: Grant?, a: BetaHouseholdNeedsAction) = g != null && !closed && foreground &&
        g.session==session && g.phase==phase && g.action==a && (System.nanoTime()-g.issued) in 0L until g.lifetime
    fun confirmWorkspaceGestureDev(a: BetaHouseholdNeedsAction,millis: Long=120_000L) = synchronized(mutex) { workspace=issue(a,millis) }
    fun confirmHouseholdGestureDev(a: BetaHouseholdNeedsAction,millis: Long=120_000L) = synchronized(mutex) { household=issue(a,millis) }
    fun revokeWorkspaceDev() = synchronized(mutex) { workspace=null }
    fun revokeHouseholdDev() = synchronized(mutex) { household=null }

    fun execute(a: BetaHouseholdNeedsAction) = executeForTest(a){}
    internal fun executeForTest(a: BetaHouseholdNeedsAction, fault: (Edge)->Unit): BetaHouseholdNeedsResult {
        val grants = synchronized(mutex) {
            if(running || !valid(workspace,a) || !valid(household,a)) return BetaHouseholdNeedsResult.Denied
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
            var result: BetaHouseholdNeedsResult=BetaHouseholdNeedsResult.Unavailable
            BetaGenesisMaterialAdmission.borrowHouseholdNeedsAndroidDev(platform,gate) { material ->
                check(material.evidence==phase);current()
                val wf=ProductChatCommitFence { c -> synchronized(mutex) {
                    current();material.requireLive();current();touched=true;c()
                } }
                val rf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaHouseholdNeedsGesture.APPLY && !reserved)
                    current();material.requireLive();current();reserved=true;c()
                } }
                val cf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaHouseholdNeedsGesture.APPLY && reserved && !committed)
                    current();material.requireLive();current();c();committed=true
                } }
                result=material.execute(a,::current,wf,rf,cf,
                    { fault(Edge.AFTER_BEGIN) },{ fault(Edge.BEFORE_REALITY_COMMIT) },
                    { check(committed);fault(Edge.AFTER_REALITY_COMMIT) })
                current()
            }
            if(reserved && result==BetaHouseholdNeedsResult.Denied) BetaHouseholdNeedsResult.Unknown else result
        } catch(_:Revoked) {
            if(touched || reserved || committed) BetaHouseholdNeedsResult.Unknown else BetaHouseholdNeedsResult.Denied
        } catch(_:Exception) {
            if(touched || reserved || committed) BetaHouseholdNeedsResult.Unknown else BetaHouseholdNeedsResult.Unavailable
        } finally {
            synchronized(mutex) { if(workspace===grants.first)workspace=null;if(household===grants.second)household=null;running=false }
        }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform,gate: SingleProcessMaterialWriteGate) =
            BetaGenesisHouseholdNeedsDev(platform,gate,BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate))
    }
}
