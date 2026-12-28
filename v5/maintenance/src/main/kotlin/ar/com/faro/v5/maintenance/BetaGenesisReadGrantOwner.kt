package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.store.reality.RealitySmartCompraReadSnapshot
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.owner.objectives.api.ObjectiveSnapshot
import ar.com.faro.v5.owner.matters.api.MatterSnapshot
import ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot
import ar.com.faro.v5.workspace.BetaWorkspaceSelectedReadback
import ar.com.faro.v5.kernel.contracts.ConversationId
import java.util.UUID

/** Read-scoped, inert frozen cut. The internal stamp can only be checked by
 * its original owner; it does not authorize another read or any write. */
class BetaGenesisSmartCompraReadCut internal constructor(
    val rows: RealitySmartCompraReadSnapshot,
    val pointer: ActiveGenerationPointer,
    val principal: String,
    internal val phase: BetaGenesisMaterialAdmission.Evidence,
    internal val stamp: UUID,
)

/** Scoped in-memory local decisions for one authenticated Android installation.
 * All grants die on foreground loss, session close, or expiry. No persisted grant,
 * no transferable bearer, and no authority to Apply or to select another root. */
class BetaGenesisReadGrantOwner private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var closed = false
    private var foreground = false
    private var session = UUID.randomUUID()
    private data class Grant(val scope: BetaGenesisReadScope, val session: UUID,
        val phase: BetaGenesisMaterialAdmission.Evidence, val principal: String,
        val nonce: UUID, val issuedNanos: Long, val lifetimeNanos: Long)
    private val grants = mutableMapOf<BetaGenesisReadScope, Grant>()
    private val principal = phase.material.platformIdentitySha256
    private val smartCompraPrincipal = CanonicalHashBuilder.domain("faro.beta.w06.principal.v1")
        .string("installation", phase.material.request.installationId)
        .string("platform", phase.material.platformIdentitySha256)
        .string("phase", phase.phaseSha256).sha256Hex()

    /** Only the isolated trusted Android controller calls these lifecycle entries.
     * Resume never restores previously approved grants. */
    fun foregroundEnteredDev(): Unit = synchronized(mutex) {
        check(!closed)
        if (!foreground) { session = UUID.randomUUID(); grants.clear(); foreground = true }
    }
    fun foregroundLostDev() = synchronized(mutex) {
        foreground = false; grants.clear(); session = UUID.randomUUID()
    }
    /** Explicit typed, local owner choice after confirmation. No discovery-based grant. */
    fun confirmLocalReadDev(scope: BetaGenesisReadScope, validForMillis: Long = 30_000L): Unit = synchronized(mutex) {
        check(!closed && foreground)
        require(validForMillis in 1..60_000L)
        grants[scope] = Grant(scope, session, phase, principal, UUID.randomUUID(), System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun revokeDev(scope: BetaGenesisReadScope) = synchronized(mutex) { grants.remove(scope); Unit }
    override fun close() = synchronized(mutex) {
        closed = true; foreground = false; grants.clear(); session = UUID.randomUUID()
    }

    private fun admitted(scope: BetaGenesisReadScope, grant: Grant): Boolean = synchronized(mutex) {
        val elapsed = System.nanoTime() - grant.issuedNanos
        val valid = !closed && foreground && grants[scope] === grant &&
            grant.scope == scope && grant.session == session && grant.principal == principal &&
            grant.phase == phase && elapsed >= 0 && elapsed < grant.lifetimeNanos
        if (!valid && grants[scope] === grant) grants.remove(scope)
        valid
    }
    private class Revoked : IllegalStateException("Local read authority denied")
    private fun <T> read(scope: BetaGenesisReadScope, select: (BetaGenesisCanonicalReadGraph.Readers) -> T,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit = {},
        expectedGrant: Grant? = null): BetaGenesisReadResult<T> {
        val grant = expectedGrant ?: synchronized(mutex) { grants[scope] } ?: return BetaGenesisReadResult.Denied
        fun requireAuthorized() { if (!admitted(scope, grant)) throw Revoked() }
        if (!admitted(scope, grant)) return BetaGenesisReadResult.Denied
        var result: BetaGenesisReadResult<T> = BetaGenesisReadResult.Unavailable
        return try {
            BetaGenesisMaterialAdmission.borrowAndroidDev(platform, gate) { material ->
                requireAuthorized()
                check(material.evidence == phase)
                val value = BetaGenesisCanonicalReadGraph.read(material, scope, ::requireAuthorized, fault, select)
                requireAuthorized()
                result = BetaGenesisReadResult.Available(value)
            }
            requireAuthorized()
            result
        } catch (_: Revoked) {
            BetaGenesisReadResult.Denied
        } catch (_: Exception) {
            // Corrupt/missing/foreign material is not empty data. Revoke all grants
            // so an uncertain read never implicitly re-enters a new root or session.
            foregroundLostDev()
            BetaGenesisReadResult.Unavailable
        }
    }
    fun workspace(): BetaGenesisReadResult<WorkspaceRevisionSnapshot> = read(BetaGenesisReadScope.WORKSPACE_READ, { it.workspace() })
    fun selectedReadback(target: ConversationId, expectedRevision: Long): BetaGenesisReadResult<BetaWorkspaceSelectedReadback> =
        selectedReadbackImpl(target,expectedRevision) {}

    private fun selectedReadbackImpl(target: ConversationId, expectedRevision: Long,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit): BetaGenesisReadResult<BetaWorkspaceSelectedReadback> {
        require(expectedRevision>=0)
        return when(val result=read(BetaGenesisReadScope.WORKSPACE_READ,
            { it.selectedReadback(target,expectedRevision) },fault)) {
            is BetaGenesisReadResult.Available -> result.value?.let { BetaGenesisReadResult.Available(it) }
                ?: BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }

    internal fun selectedReadbackForTest(target: ConversationId, expectedRevision: Long,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit) = selectedReadbackImpl(target,expectedRevision,fault)

    fun finance(): BetaGenesisReadResult<FinanceSnapshot> = read(BetaGenesisReadScope.FINANCE_LEDGER_READ, { it.finance() })
    fun household(): BetaGenesisReadResult<RealityHousehold16PlanningSnapshot> = read(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ, { it.household() })
    fun objectives(): BetaGenesisReadResult<ObjectiveSnapshot> = read(BetaGenesisReadScope.OBJECTIVE_READ, { it.objectives() })
    fun matters(): BetaGenesisReadResult<MatterSnapshot> = read(BetaGenesisReadScope.MATTER_READ, { it.matters() })

    fun smartCompraCut(): BetaGenesisReadResult<BetaGenesisSmartCompraReadCut> = smartCompraCutImpl {}
    private fun smartCompraCutImpl(fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit):
        BetaGenesisReadResult<BetaGenesisSmartCompraReadCut> {
        val scope = BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ
        val grant = synchronized(mutex) { grants[scope] } ?: return BetaGenesisReadResult.Denied
        return read(scope, { readers -> BetaGenesisSmartCompraReadCut(readers.smartCompra(),
            phase.material.pointer, smartCompraPrincipal, phase, grant.nonce) }, fault, grant)
    }

    /** After pure projection, confirm the original grant/session/root again.
     * A foreign or stale stamp is denied before any material access. */
    fun validateSmartCompraProjection(cut: BetaGenesisSmartCompraReadCut): BetaGenesisReadResult<Unit> {
        val scope = BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ
        val grant = synchronized(mutex) { grants[scope] } ?: return BetaGenesisReadResult.Denied
        if (cut.stamp != grant.nonce || cut.phase != phase || cut.pointer != phase.material.pointer ||
            cut.principal != smartCompraPrincipal || !admitted(scope,grant)) return BetaGenesisReadResult.Denied
        return try {
            if (BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate) != phase) {
                foregroundLostDev(); BetaGenesisReadResult.Unavailable
            } else if (!admitted(scope,grant)) BetaGenesisReadResult.Denied
            else BetaGenesisReadResult.Available(Unit)
        } catch (_: Exception) {
            foregroundLostDev(); BetaGenesisReadResult.Unavailable
        }
    }

    internal fun smartCompraCutForTest(fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit) =
        smartCompraCutImpl(fault)

    internal fun workspaceForTest(fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit) =
        read(BetaGenesisReadScope.WORKSPACE_READ, { it.workspace() }, fault)

    companion object {
        /** No new material admission, no auto-re-enrollment, Android DEV only. */
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisReadGrantOwner =
            BetaGenesisReadGrantOwner(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
    }
}
