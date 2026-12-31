package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.ConversationTimelineWriteRequest
import ar.com.faro.v5.kernel.contracts.ConversationTimelineWriteResult
import ar.com.faro.v5.kernel.contracts.ConversationTimelineIntent
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.workspace.BetaWorkspaceIntent
import ar.com.faro.v5.workspace.BetaWorkspaceMutationResult
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.nio.file.Path
import java.util.UUID

/** Distinct from the read graph. The custodian passes only its authenticated original
 * Workspace path privately, never a generic mutable generation or Reality handle. */
internal class BetaGenesisWorkspaceMaterialScope(
    private val workspaceFile: Path,
    private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val thread = Thread.currentThread()
    private var live = true
    private var used = false
    fun requireLive() { check(live && Thread.currentThread() === thread); fence() }
    fun invalidate() { check(Thread.currentThread() === thread); live = false }

    internal fun alphaTimeline(request: ConversationTimelineWriteRequest, current: () -> Unit,
        fence: ProductChatCommitFence): ConversationTimelineWriteResult {
        requireLive(); check(!used); used = true; current()
        val handle = ConversationWorkspaceStore.openBetaMutationExistingDev(workspaceFile.toString(),
            CanonicalPreparedPlanEnvelopeVerifier, gate, ::requireLive, false)
        var primary: Throwable? = null
        try {
            requireLive(); current()
            return handle.alphaTimeline(request, fence).also { requireLive(); current() }
        } catch (failure: Throwable) { primary = failure; throw failure }
        finally {
            try { handle.close() } catch (failure: Throwable) {
                val uncertain = StoreCloseUnverified(failure, handle)
                try { quarantine(uncertain) } catch (x: Throwable) { if (x !== uncertain) uncertain.addSuppressed(x) }
                if (primary == null) throw uncertain else primary.addSuppressed(uncertain)
            }
        }
    }

    internal fun execute(intent: BetaWorkspaceIntent, recoveryOnly: Boolean, current: () -> Unit,
        commitFence: ProductChatCommitFence, blockAlphaFinanceReview: Boolean, beforeClose: () -> Unit): BetaWorkspaceMutationResult {
        requireLive(); check(!used); used = true
        current()
        val handle = try {
            ConversationWorkspaceStore.openBetaMutationExistingDev(workspaceFile.toString(),
                CanonicalPreparedPlanEnvelopeVerifier, gate, ::requireLive, recoveryOnly)
        } catch (failure: Throwable) {
            if (failure.suppressed.isNotEmpty()) {
                try { quarantine(failure) } catch (retention: Throwable) {
                    if (retention !== failure) failure.addSuppressed(retention)
                }
            }
            throw failure
        }
        var primary: Throwable? = null
        try {
            requireLive(); current()
            val result = if (recoveryOnly) handle.reconcile(intent) else handle.execute(intent, commitFence, blockAlphaFinanceReview)
            requireLive(); current()
            beforeClose()
            return result
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            try { handle.close() } catch (failure: Throwable) {
                val uncertain = StoreCloseUnverified(failure, handle)
                try { quarantine(uncertain) } catch (retention: Throwable) {
                    if (retention !== uncertain) uncertain.addSuppressed(retention)
                }
                if (primary == null) throw uncertain
                primary.addSuppressed(uncertain)
            }
            try { requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}

/** Explicit local one-operation grant. Never derived from read consent, foreground,
 * a model, a Review or an external intent. No owner-domain authority. */
class BetaGenesisWorkspaceMutationDev private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var closed = false
    private var foreground = false
    private var session = UUID.randomUUID()
    private class Grant(val session: UUID, val principal: String,
        val phase: BetaGenesisMaterialAdmission.Evidence, val intent: BetaWorkspaceIntent,
        val recoveryOnly: Boolean, val issuedNanos: Long, val lifetimeNanos: Long) {
        var running = false
    }
    private var active: Grant? = null
    private val principal = phase.material.platformIdentitySha256
    private class Revoked : IllegalStateException("Local Workspace operation is not current")
    internal enum class Edge { BEFORE_COMMIT, AFTER_COMMIT, BEFORE_CLOSE }

    fun foregroundEnteredDev(): Unit = synchronized(mutex) {
        check(!closed)
        if (!foreground) {
            session = UUID.randomUUID()
            foreground = true
            active = null
        }
    }
    fun foregroundLostDev(): Unit = synchronized(mutex) {
        foreground = false; session = UUID.randomUUID(); active = null
    }
    /** Called by the local foreground controller after explicit confirmation.
     * Recovery requires a separate confirmation for the exact original request. */
    fun confirmLocalMutationDev(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false,
        validForMillis: Long = 60_000L): Unit = synchronized(mutex) {
        check(!closed && foreground)
        require(validForMillis in 1L..60_000L)
        active = Grant(session, principal, phase, intent, recoveryOnly,
            System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun revokeDev(): Unit = synchronized(mutex) { active = null }
    override fun close(): Unit = synchronized(mutex) {
        closed = true; foreground = false; active = null; session = UUID.randomUUID()
    }
    private fun valid(grant: Grant): Boolean {
        val age = System.nanoTime() - grant.issuedNanos
        return !closed && foreground && active === grant && grant.session == session &&
            grant.principal == principal && grant.phase == phase && age >= 0 && age < grant.lifetimeNanos
    }

    fun execute(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false): BetaWorkspaceMutationResult =
        executeInternal(intent, recoveryOnly) {}

    internal fun executeForTest(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false,
        fault: (Edge) -> Unit): BetaWorkspaceMutationResult = executeInternal(intent, recoveryOnly, fault)

    private fun executeInternal(intent: BetaWorkspaceIntent, recoveryOnly: Boolean,
        fault: (Edge) -> Unit): BetaWorkspaceMutationResult {
        val grant = synchronized(mutex) {
            val g = active ?: return BetaWorkspaceMutationResult.Denied
            if (!valid(g) || g.running || g.intent != intent || g.recoveryOnly != recoveryOnly)
                return BetaWorkspaceMutationResult.Denied
            g.running = true
            g
        }
        fun current() = synchronized(mutex) { if (!valid(grant)) throw Revoked() }
        var commitAttempted = false
        var result: BetaWorkspaceMutationResult = BetaWorkspaceMutationResult.Unavailable
        return try {
            current()
            BetaGenesisMaterialAdmission.borrowWorkspaceMutationAndroidDev(platform, gate) { material ->
                check(material.evidence == phase)
                current()
                val commit = ProductChatCommitFence { action ->
                    fault(Edge.BEFORE_COMMIT)
                    synchronized(mutex) {
                        if (!valid(grant)) throw Revoked()
                        check(!recoveryOnly && !commitAttempted)
                        material.requireLive()
                        if (!valid(grant)) throw Revoked()
                        commitAttempted = true
                        action()
                    }
                    fault(Edge.AFTER_COMMIT)
                }
                result = material.execute(intent, recoveryOnly, ::current, commit, platform.isAlphaFinance && isAlphaChatId(intent.target)) { fault(Edge.BEFORE_CLOSE) }
                current()
            }
            current()
            result
        } catch (_: Revoked) {
            if (commitAttempted) BetaWorkspaceMutationResult.Unknown else BetaWorkspaceMutationResult.Denied
        } catch (failure: Exception) {
            if (platform.isAlphaFinance) {
                val frame = failure.stackTrace.firstOrNull { it.className.startsWith("ar.com.faro.v5.") }
                System.err.println("FARO_ALPHA_CONTEXT_FAILURE " + failure.javaClass.simpleName + " @" + frame?.className + ":" + frame?.lineNumber)
            }
            if (commitAttempted) BetaWorkspaceMutationResult.Unknown else BetaWorkspaceMutationResult.Unavailable
        } finally {
            synchronized(mutex) { if (active === grant) active = null }
        }
    }

    /** One exact foreground timeline transition. No AcceptUser or cross-namespace write. */
    internal fun alphaTimeline(request: ConversationTimelineWriteRequest, live: () -> Boolean): ConversationTimelineWriteResult {
        if (!platform.isAlphaFinance || !isAlphaChatId(request.conversationId) ||
            request.intent is ConversationTimelineIntent.AcceptUser) return ConversationTimelineWriteResult.Unavailable
        val startSession = synchronized(mutex) {
            check(!closed && foreground); session
        }
        fun current() = synchronized(mutex) { check(!closed && foreground && session == startSession && live()) }
        return try {
            current()
            var result: ConversationTimelineWriteResult = ConversationTimelineWriteResult.Unavailable
            BetaGenesisMaterialAdmission.borrowWorkspaceMutationAndroidDev(platform, gate) { material ->
                check(material.evidence == phase); current()
                result = material.alphaTimeline(request, ::current, ProductChatCommitFence { action ->
                    synchronized(mutex) { current(); material.requireLive(); current(); action() }
                })
            }
            current(); result
        } catch (_: Exception) { ConversationTimelineWriteResult.Unavailable }
    }

    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisWorkspaceMutationDev {
            check(!platform.isAlphaFinance)
            return BetaGenesisWorkspaceMutationDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
        }
        internal fun openAlphaFinanceDelegate(platform: BetaGenesisAlphaFinancePlatform,
            gate: SingleProcessMaterialWriteGate): BetaGenesisWorkspaceMutationDev =
            BetaGenesisWorkspaceMutationDev(platform.protectedPlatform, gate,
                BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(platform, gate))
    }
}

/** Only a reserved local Finance review context may be created. Never general Chat mutation. */
class BetaGenesisAlphaFinanceWorkspace private constructor(private val owner: BetaGenesisWorkspaceMutationDev) : AutoCloseable {
    fun foregroundEntered() = owner.foregroundEnteredDev()
    fun foregroundLost() = owner.foregroundLostDev()
    fun confirmCreate(intent: BetaWorkspaceIntent.Create) {
        check(intent.target == ALPHA_FINANCE_WORKSPACE && intent.context.revision == 0L &&
            intent.context.selected == null && !intent.distinct && intent.key.value == "alpha-finance-workspace-create-v1")
        owner.confirmLocalMutationDev(intent)
    }
    fun create(intent: BetaWorkspaceIntent.Create): BetaWorkspaceMutationResult {
        check(intent.target == ALPHA_FINANCE_WORKSPACE && intent.context.revision == 0L &&
            intent.context.selected == null && !intent.distinct && intent.key.value == "alpha-finance-workspace-create-v1")
        return owner.execute(intent)
    }
    fun confirmSelect(intent: BetaWorkspaceIntent.Select) {
        check(intent.target == ALPHA_FINANCE_WORKSPACE)
        owner.confirmLocalMutationDev(intent)
    }
    fun select(intent: BetaWorkspaceIntent.Select): BetaWorkspaceMutationResult {
        check(intent.target == ALPHA_FINANCE_WORKSPACE)
        return owner.execute(intent)
    }
    override fun close() = owner.close()
    companion object {
        fun open(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisAlphaFinanceWorkspace(BetaGenesisWorkspaceMutationDev.openAlphaFinanceDelegate(platform, gate))
    }
}

/** Alpha-only namespace. Never grant generic DEV mutations, Send, or Finance Review authority. */
fun isAlphaChatId(id: ConversationId): Boolean {
    val value = id.value
    if (!value.startsWith("alpha-chat-")) return false
    val suffix = value.removePrefix("alpha-chat-")
    return runCatching { UUID.fromString(suffix).toString() == suffix }.getOrDefault(false)
}
class BetaGenesisAlphaChatWorkspace private constructor(
    private val owner: BetaGenesisWorkspaceMutationDev
) : AutoCloseable {
    private fun allowed(intent: BetaWorkspaceIntent): Boolean =
        isAlphaChatId(intent.target) && when(intent) {
            is BetaWorkspaceIntent.Create -> intent.distinct
            is BetaWorkspaceIntent.Select, is BetaWorkspaceIntent.Save, is BetaWorkspaceIntent.Send -> true
            else -> false
        }
    fun foregroundEntered() = owner.foregroundEnteredDev()
    fun foregroundLost() = owner.foregroundLostDev()
    fun confirm(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false) {
        check(allowed(intent))
        owner.confirmLocalMutationDev(intent, recoveryOnly)
    }
    fun execute(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false): BetaWorkspaceMutationResult {
        if (!allowed(intent)) return BetaWorkspaceMutationResult.Denied
        return owner.execute(intent, recoveryOnly)
    }
    fun timeline(request: ConversationTimelineWriteRequest, live: () -> Boolean) = owner.alphaTimeline(request,live)
    override fun close() = owner.close()
    companion object {
        fun open(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisAlphaChatWorkspace(BetaGenesisWorkspaceMutationDev.openAlphaFinanceDelegate(platform, gate))
    }
}
