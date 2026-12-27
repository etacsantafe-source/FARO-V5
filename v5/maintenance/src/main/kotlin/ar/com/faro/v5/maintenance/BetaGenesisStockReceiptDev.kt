package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.store.reality.Sql16DevSmartCompraCommand
import java.nio.file.Path
import java.util.UUID

/** N035 exact local DEV receipt. Origin is a canonical committed purchase, not a UI assertion. */
enum class BetaStockReceiptGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaStockReceiptAction(
    val requestId: String, val chat: ConversationId, val sourceContext: ConversationPlanReviewContext,
    val sourceReceipt: ReceiptId, val purchaseRef: String, val itemRef: String,
    val quantity: HouseholdNeedQuantity, val expectedLedgerRevision: Long,
    val gesture: BetaStockReceiptGesture, val expectedWorkspaceRevision: Long,
    val reviewContext: ConversationPlanReviewContext? = null,
    val sourceScheduleAccount: FinanceAccountId? = null,
) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && expectedWorkspaceRevision >= 0L &&
            expectedLedgerRevision >= 0L && sourceContext.conversationId == chat &&
            sourceContext.reviewId.matches(Regex("w06:[a-f0-9]{64}")))
        require(purchaseRef.matches(Regex("beta-w06:[a-f0-9]{64}")))
        require(itemRef.length in 1..128 && itemRef.none { it.isWhitespace() || it.isISOControl() })
        require((gesture == BetaStockReceiptGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == chat)
    }
}
data class BetaStockReceiptDisplay(val context: ConversationPlanReviewContext,
    val workspaceRevision: Long, val state: ConversationPlanReviewState, val receipt: ExecutionReceipt? = null)
sealed interface BetaStockReceiptResult {
    data class Observed(val display: BetaStockReceiptDisplay) : BetaStockReceiptResult
    data object Denied : BetaStockReceiptResult
    data object Unknown : BetaStockReceiptResult
    data object Unavailable : BetaStockReceiptResult
}

internal class BetaGenesisStockReceiptMaterialScope(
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
    internal fun execute(a: BetaStockReceiptAction, current: () -> Unit,
        workspaceFence: ProductChatCommitFence, reserveFence: ProductChatCommitFence,
        realityFence: ProductChatCommitFence, afterBegin: () -> Unit, beforeCommit: () -> Unit,
        afterCommit: () -> Unit): BetaStockReceiptResult {
        requireLive(); current(); check(!used); used = true
        val id="beta-stock-receipt:"+CanonicalHashBuilder.domain("faro.beta.stock.receipt.v1")
            .string("principal",principal).string("chat",a.chat.value)
            .string("generation",generation.id).string("sequence",generation.sequence.toString())
            .string("request",a.requestId).sha256Hex()
        val request=HouseholdStockReceiveDevRequest(HouseholdStockReceiveReview.OPERATION,
            HouseholdStockReceiveDevContext(principal,generation.sequence,generation,true,true),
            a.itemRef,a.purchaseRef,1L,id,a.quantity)
        val command=Sql16DevSmartCompraCommand.Receive(HouseholdStockReceiveReview(request,a.expectedLedgerRevision))
        fun bound() { physicalCurrent();current() }
        return useBetaStockReceiptHost(directory,gate,physical,a,command,id,::bound,quarantine,
            workspaceFence,reserveFence,realityFence,afterBegin,beforeCommit,afterCommit).also { requireLive();current() }
    }
}

/** Independent, ephemeral Workspace and Household grants. Never an owner of data. */
class BetaGenesisStockReceiptDev private constructor(
    private val platform: BetaGenesisAndroidPlatform, private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var session = UUID.randomUUID()
    private var foreground = false
    private var closed = false
    private var running = false
    private data class Grant(val action: BetaStockReceiptAction, val session: UUID,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspace: Grant? = null
    private var household: Grant? = null
    private class Revoked : IllegalStateException("Beta exact stock receipt authority lost")
    internal enum class Edge { AFTER_BEGIN, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT }
    private fun reset() { session = UUID.randomUUID(); workspace = null; household = null }
    fun foregroundEnteredDev() = synchronized(mutex) { check(!closed); if (!foreground) { reset(); foreground = true } }
    fun foregroundLostDev() = synchronized(mutex) { foreground = false; reset() }
    override fun close() = synchronized(mutex) { closed = true; foreground = false; reset() }
    private fun issue(a: BetaStockReceiptAction, millis: Long): Grant {
        check(!closed && foreground && !running); require(millis in 1L..120_000L)
        return Grant(a,session,phase,System.nanoTime(),millis*1_000_000L)
    }
    private fun valid(g: Grant?, a: BetaStockReceiptAction) = g != null && !closed && foreground &&
        g.session==session && g.phase==phase && g.action==a && (System.nanoTime()-g.issued) in 0L until g.lifetime
    fun confirmWorkspaceGestureDev(a: BetaStockReceiptAction,millis: Long=120_000L) = synchronized(mutex) { workspace=issue(a,millis) }
    fun confirmHouseholdGestureDev(a: BetaStockReceiptAction,millis: Long=120_000L) = synchronized(mutex) { household=issue(a,millis) }
    fun revokeWorkspaceDev() = synchronized(mutex) { workspace=null }
    fun revokeHouseholdDev() = synchronized(mutex) { household=null }

    fun execute(a: BetaStockReceiptAction) = executeForTest(a){}
    internal fun executeForTest(a: BetaStockReceiptAction, fault: (Edge)->Unit): BetaStockReceiptResult {
        val grants = synchronized(mutex) {
            if(running || !valid(workspace,a) || !valid(household,a)) return BetaStockReceiptResult.Denied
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
            var result: BetaStockReceiptResult=BetaStockReceiptResult.Unavailable
            BetaGenesisMaterialAdmission.borrowStockReceiptAndroidDev(platform,gate) { material ->
                check(material.evidence==phase);current()
                val wf=ProductChatCommitFence { c -> synchronized(mutex) {
                    current();material.requireLive();current();touched=true;c()
                } }
                val rf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaStockReceiptGesture.APPLY && !reserved)
                    current();material.requireLive();current();reserved=true;c()
                } }
                val cf=ProductChatCommitFence { c -> synchronized(mutex) {
                    check(a.gesture==BetaStockReceiptGesture.APPLY && reserved && !committed)
                    current();material.requireLive();current();c();committed=true
                } }
                result=material.execute(a,::current,wf,rf,cf,
                    { fault(Edge.AFTER_BEGIN) },{ fault(Edge.BEFORE_REALITY_COMMIT) },
                    { check(committed);fault(Edge.AFTER_REALITY_COMMIT) })
                current()
            }
            if(reserved && result==BetaStockReceiptResult.Denied) BetaStockReceiptResult.Unknown else result
        } catch(_:Revoked) {
            if(touched || reserved || committed) BetaStockReceiptResult.Unknown else BetaStockReceiptResult.Denied
        } catch(_:Exception) {
            if(touched || reserved || committed) BetaStockReceiptResult.Unknown else BetaStockReceiptResult.Unavailable
        } finally {
            synchronized(mutex) { if(workspace===grants.first)workspace=null;if(household===grants.second)household=null;running=false }
        }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform,gate: SingleProcessMaterialWriteGate) =
            BetaGenesisStockReceiptDev(platform,gate,BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate))
    }
}
