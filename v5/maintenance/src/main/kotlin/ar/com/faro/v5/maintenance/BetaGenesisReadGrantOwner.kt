package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.store.reality.RealitySmartCompraReadSnapshot
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductQuery
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductReadSnapshot
import java.time.ZoneId
import ar.com.faro.v5.owner.objectives.api.ObjectiveSnapshot
import ar.com.faro.v5.owner.matters.api.MatterSnapshot
import ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot
import ar.com.faro.v5.workspace.BetaWorkspaceSelectedReadback
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.store.reality.RealityTimedReceiptQuery
import ar.com.faro.v5.store.reality.RealityTimedReceiptPage
import ar.com.faro.v5.workspace.WorkspaceHistoryQuery
import ar.com.faro.v5.workspace.WorkspaceHistoryPage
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

/** Cut stamps are inert, scope-specific and only valid for the original live grant. */
class BetaGenesisFinanceProductReadCut internal constructor(
    val rows:RealityBetaFinanceProductReadSnapshot,
    val pointer:ActiveGenerationPointer,
    internal val phase:BetaGenesisMaterialAdmission.Evidence,
    internal val stamp:UUID,
)
class BetaGenesisKitchenProductReadCut internal constructor(
    val rows:RealityHousehold16PlanningSnapshot,
    val pointer:ActiveGenerationPointer,
    val principal:String,
    val asOfMs:Long,
    internal val phase:BetaGenesisMaterialAdmission.Evidence,
    internal val stamp:UUID,
)

/** Opaque grant identity is bound to original scope and root, not transferable authority. */
class BetaGenesisSearchCut internal constructor(
    val scope:BetaGenesisReadScope,val rows:BetaGenesisSearchRows,val pointer:ActiveGenerationPointer,
    internal val phase:BetaGenesisMaterialAdmission.Evidence,internal val nonce:UUID,
) {
    val aclEpoch:String get()=nonce.toString()
}

/** Inert two-source snapshot, tied to the exact owner session and canonical cut. */
class BetaGenesisHistoryCut internal constructor(
    val pointer: ActiveGenerationPointer,
    val workspace: WorkspaceHistoryPage,
    val reality: RealityTimedReceiptPage,
    val workspaceQuery: WorkspaceHistoryQuery,
    val realityQuery: RealityTimedReceiptQuery,
    val realityIdentity: String,
    internal val phase: BetaGenesisMaterialAdmission.Evidence,
    internal val workspaceNonce: UUID,
    internal val realityNonce: UUID,
) {
    val workspaceEpoch get() = workspaceNonce.toString()
    val realityEpoch get() = realityNonce.toString()
}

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
        val nonce: UUID, val issuedNanos: Long, val lifetimeNanos: Long,
        val currency: FinanceCurrencyCode? = null, val zone: ZoneId? = null,
        val transaction: TransactionId? = null)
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
        require(scope != BetaGenesisReadScope.FINANCE_PRODUCT_READ) { "Finance product confirmation must bind currency and zone" }
        require(scope != BetaGenesisReadScope.HISTORY_RECEIPT) { "Receipt confirmation must bind exact transaction" }
        grants[scope] = Grant(scope, session, phase, principal, UUID.randomUUID(), System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun confirmFinanceProductReadDev(currency:FinanceCurrencyCode,zone:ZoneId,validForMillis:Long=30_000L):Unit = synchronized(mutex) {
        check(!closed && foreground)
        require(currency.value in setOf("ARS","USD") && validForMillis in 1..60_000L)
        val scope=BetaGenesisReadScope.FINANCE_PRODUCT_READ
        grants[scope]=Grant(scope,session,phase,principal,UUID.randomUUID(),System.nanoTime(),validForMillis*1_000_000L,currency,zone)
    }
    fun confirmReceiptReadDev(transaction: TransactionId, validForMillis: Long = 30_000L): Unit = synchronized(mutex) {
        check(!closed && foreground)
        require(validForMillis in 1..60_000L)
        val scope = BetaGenesisReadScope.HISTORY_RECEIPT
        grants[scope] = Grant(scope, session, phase, principal, UUID.randomUUID(), System.nanoTime(),
            validForMillis * 1_000_000L, transaction=transaction)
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
        } catch (failure: Exception) {
            if (platform.isAlphaFinance) {
                val frame = failure.stackTrace.firstOrNull { it.className.startsWith("ar.com.faro.v5.") }
                System.err.println("FARO_ALPHA_READ_FAILURE " + scope.name + " " + failure.javaClass.simpleName + " @" + frame?.className + ":" + frame?.lineNumber)
            }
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

    fun financeProductCut(query:RealityBetaFinanceProductQuery):BetaGenesisReadResult<BetaGenesisFinanceProductReadCut> =
        financeProductCutImpl(query) {}
    private fun financeProductCutImpl(query:RealityBetaFinanceProductQuery,
        fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit):BetaGenesisReadResult<BetaGenesisFinanceProductReadCut> {
        val scope=BetaGenesisReadScope.FINANCE_PRODUCT_READ
        val grant=synchronized(mutex){grants[scope]} ?: return BetaGenesisReadResult.Denied
        if(grant.currency!=query.currency || grant.zone!=query.zone) return BetaGenesisReadResult.Denied
        return read(scope,{ readers -> BetaGenesisFinanceProductReadCut(readers.financeProduct(query),
            phase.material.pointer,phase,grant.nonce) },fault,grant)
    }
    fun kitchenProductCut():BetaGenesisReadResult<BetaGenesisKitchenProductReadCut> = kitchenProductCutImpl {}
    private fun kitchenProductCutImpl(fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit):
        BetaGenesisReadResult<BetaGenesisKitchenProductReadCut> {
        val scope=BetaGenesisReadScope.KITCHEN_PRODUCT_READ
        val grant=synchronized(mutex){grants[scope]} ?: return BetaGenesisReadResult.Denied
        return read(scope,{ readers ->
            val rows=readers.kitchenProduct()
            fun <T> frozen(values:List<T>):List<T> = java.util.Collections.unmodifiableList(ArrayList(values))
            val k=rows.kitchen
            val r14=rows.stock.historical; val r13=r14.historical; val r12=r13.historical
            val immutable=rows.copy(kitchen=k.copy(recipes=frozen(k.recipes),ingredients=frozen(k.ingredients),
                meals=frozen(k.meals),preparations=frozen(k.preparations),consumptionLinks=frozen(k.consumptionLinks),
                preparedFood=frozen(k.preparedFood)),
                stock=rows.stock.copy(consumptions=frozen(rows.stock.consumptions),
                    historical=r14.copy(reservations=frozen(r14.reservations),
                        historical=r13.copy(compensations=frozen(r13.compensations),
                            historical=r12.copy(purchases=frozen(r12.purchases),
                                receipts=r12.receipts.copy(receipts=frozen(r12.receipts.receipts)))))))
            BetaGenesisKitchenProductReadCut(immutable,phase.material.pointer,smartCompraPrincipal,
                System.currentTimeMillis(),phase,grant.nonce)
        },fault,grant)
    }
    private fun validateProductStamp(scope:BetaGenesisReadScope,stamp:UUID,observedPhase:BetaGenesisMaterialAdmission.Evidence,
        pointer:ActiveGenerationPointer,query:RealityBetaFinanceProductQuery?=null,kitchenPrincipal:String?=null):BetaGenesisReadResult<Unit> {
        val grant=synchronized(mutex){grants[scope]} ?: return BetaGenesisReadResult.Denied
        if(stamp!=grant.nonce || observedPhase!=phase || pointer!=phase.material.pointer ||
            (query!=null && (grant.currency!=query.currency || grant.zone!=query.zone)) ||
            (kitchenPrincipal!=null && kitchenPrincipal!=smartCompraPrincipal) || !admitted(scope,grant))
            return BetaGenesisReadResult.Denied
        return try {
            if(BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate)!=phase) {
                foregroundLostDev(); BetaGenesisReadResult.Unavailable
            } else if(!admitted(scope,grant)) BetaGenesisReadResult.Denied
            else BetaGenesisReadResult.Available(Unit)
        } catch (_:Exception) {
            foregroundLostDev(); BetaGenesisReadResult.Unavailable
        }
    }
    fun validateFinanceProduct(cut:BetaGenesisFinanceProductReadCut):BetaGenesisReadResult<Unit> =
        validateProductStamp(BetaGenesisReadScope.FINANCE_PRODUCT_READ,cut.stamp,cut.phase,cut.pointer,query=cut.rows.query)
    fun validateKitchenProduct(cut:BetaGenesisKitchenProductReadCut):BetaGenesisReadResult<Unit> =
        validateProductStamp(BetaGenesisReadScope.KITCHEN_PRODUCT_READ,cut.stamp,cut.phase,cut.pointer,kitchenPrincipal=cut.principal)
    internal fun financeProductCutForTest(query:RealityBetaFinanceProductQuery,fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit) =
        financeProductCutImpl(query,fault)
    internal fun kitchenProductCutForTest(fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit) = kitchenProductCutImpl(fault)

    /** Only explicitly granted search scopes are consulted. Missing scopes stay absent;
     * a revoked grant mid-cut fails the whole cut closed, not an apparent empty result. */
    fun searchCuts(scopes:Set<BetaGenesisReadScope>):BetaGenesisReadResult<List<BetaGenesisSearchCut>> =
        searchCutsImpl(scopes) {}

    private fun searchCutsImpl(scopes:Set<BetaGenesisReadScope>,fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit):
        BetaGenesisReadResult<List<BetaGenesisSearchCut>> {
        val wanted=scopes.toSet()
        if(wanted.isEmpty() || !wanted.all { it in BetaGenesisCanonicalReadGraph.searchScopes }) return BetaGenesisReadResult.Denied
        val selected=synchronized(mutex) {
            wanted.sortedBy { it.ordinal }.mapNotNull { scope ->
                grants[scope]?.takeIf { admitted(scope,it) }?.let { scope to it }
            }.toMap()
        }
        if(selected.isEmpty()) return BetaGenesisReadResult.Denied
        fun current() = synchronized(mutex) { if(!selected.all { (scope,g) -> admitted(scope,g) }) throw Revoked() }
        return try {
            current()
            var cuts:List<BetaGenesisSearchCut>?=null
            BetaGenesisMaterialAdmission.borrowAndroidDev(platform,gate) { material ->
                current();check(material.evidence==phase)
                cuts=BetaGenesisCanonicalReadGraph.readSearch(material,selected.keys,::current,fault) { readers ->
                    selected.map { (scope,g) ->
                        BetaGenesisSearchCut(scope,readers.searchRows(scope),phase.material.pointer,phase,g.nonce)
                    }
                }
                current()
            }
            current()
            BetaGenesisReadResult.Available(java.util.Collections.unmodifiableList(ArrayList(checkNotNull(cuts))))
        } catch(_:Revoked) { BetaGenesisReadResult.Denied }
        catch(_:Exception) { foregroundLostDev();BetaGenesisReadResult.Unavailable }
    }

    /** Re-read all original native revisions together under the authenticated lease,
     * with a group fence before/after and final atomic check of the original grant nonces. */
    fun validateSearchCuts(original:List<BetaGenesisSearchCut>):BetaGenesisReadResult<Unit> {
        val cuts=original.toList()
        if(cuts.isEmpty() || cuts.size>4 || cuts.map { it.scope }.distinct().size!=cuts.size ||
            cuts.any { it.scope !in BetaGenesisCanonicalReadGraph.searchScopes ||
                it.pointer!=phase.material.pointer || it.phase!=phase }) return BetaGenesisReadResult.Denied
        val selected=synchronized(mutex) {
            cuts.mapNotNull { c -> grants[c.scope]?.takeIf { it.nonce==c.nonce && admitted(c.scope,it) }
                ?.let { c.scope to it } }.toMap()
        }
        if(selected.size!=cuts.size) return BetaGenesisReadResult.Denied
        fun current() = synchronized(mutex) { if(!selected.all { (scope,g) -> admitted(scope,g) }) throw Revoked() }
        return try {
            current()
            var same=false
            BetaGenesisMaterialAdmission.borrowAndroidDev(platform,gate) { material ->
                current();check(material.evidence==phase)
                same=BetaGenesisCanonicalReadGraph.readSearch(material,selected.keys,::current) { readers ->
                    cuts.map { c -> readers.searchRevision(c.scope)==c.rows.revision }.all { it }
                }
                current()
            }
            current()
            if(same) BetaGenesisReadResult.Available(Unit) else BetaGenesisReadResult.Unavailable
        } catch(_:Revoked) { BetaGenesisReadResult.Denied }
        catch(_:Exception) { foregroundLostDev();BetaGenesisReadResult.Unavailable }
    }

    internal fun searchCutsForTest(scopes:Set<BetaGenesisReadScope>,fault:(BetaGenesisCanonicalReadGraph.Edge)->Unit) =
        searchCutsImpl(scopes,fault)

    fun exactHistoryReceipt(transaction: TransactionId): BetaGenesisReadResult<ExecutionReceipt?> {
        val scope = BetaGenesisReadScope.HISTORY_RECEIPT
        val grant = synchronized(mutex) { grants[scope] } ?: return BetaGenesisReadResult.Denied
        if (grant.transaction != transaction) return BetaGenesisReadResult.Denied
        return read(scope, { it.exactHistoryReceipt(transaction) }, expectedGrant=grant)
    }

    private class HistoryCutChanged : IllegalStateException("Canonical history cut changed")

    private fun <T> historyRead(expected: BetaGenesisHistoryCut? = null,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit = {},
        block: (BetaGenesisCanonicalReadGraph.Readers, UUID, UUID) -> T): BetaGenesisReadResult<T> {
        val ws = BetaGenesisReadScope.WORKSPACE_HISTORY
        val rs = BetaGenesisReadScope.REALITY_HISTORY
        val selected = synchronized(mutex) {
            val w = grants[ws] ?: return BetaGenesisReadResult.Denied
            val r = grants[rs] ?: return BetaGenesisReadResult.Denied
            if (expected != null && (expected.phase != phase || expected.pointer != phase.material.pointer ||
                expected.workspaceNonce != w.nonce || expected.realityNonce != r.nonce)) return BetaGenesisReadResult.Denied
            w to r
        }
        fun current() = synchronized(mutex) {
            if (!admitted(ws, selected.first) || !admitted(rs, selected.second)) throw Revoked()
        }
        return try {
            current()
            var result: BetaGenesisReadResult<T> = BetaGenesisReadResult.Unavailable
            BetaGenesisMaterialAdmission.borrowAndroidDev(platform,gate) { material ->
                current(); check(material.evidence == phase)
                val value = BetaGenesisCanonicalReadGraph.readHistory(material, ::current, fault) { readers ->
                    block(readers, selected.first.nonce, selected.second.nonce)
                }
                current()
                result = BetaGenesisReadResult.Available(value)
            }
            current()
            result
        } catch (_: Revoked) { BetaGenesisReadResult.Denied }
        catch (_: HistoryCutChanged) { BetaGenesisReadResult.Unavailable }
        catch (_: Exception) { foregroundLostDev(); BetaGenesisReadResult.Unavailable }
    }

    fun historyCut(workspaceQuery: WorkspaceHistoryQuery, realityQuery: RealityTimedReceiptQuery): BetaGenesisReadResult<BetaGenesisHistoryCut> =
        historyCutImpl(workspaceQuery, realityQuery) {}

    private fun historyCutImpl(workspaceQuery: WorkspaceHistoryQuery, realityQuery: RealityTimedReceiptQuery,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit): BetaGenesisReadResult<BetaGenesisHistoryCut> =
        historyRead(fault=fault) { readers, wNonce, rNonce ->
            val w = readers.workspaceHistory(workspaceQuery)
            val r = readers.realityHistory(realityQuery)
            val identity = readers.realityHistoryIdentity()
            freezeHistoryCut(workspaceQuery,realityQuery,w,r,identity,wNonce,rNonce)
        }

    private fun freezeHistoryCut(workspaceQuery: WorkspaceHistoryQuery, realityQuery: RealityTimedReceiptQuery,
        w: WorkspaceHistoryPage, r: RealityTimedReceiptPage, identity: String, wNonce: UUID, rNonce: UUID) =
        BetaGenesisHistoryCut(phase.material.pointer,
            w.copy(events=java.util.Collections.unmodifiableList(ArrayList(w.events))),
            r.copy(receipts=java.util.Collections.unmodifiableList(ArrayList(r.receipts))),
            workspaceQuery, realityQuery, identity, phase, wNonce, rNonce)

    /** A bounded pure projection over frozen owner pages, with the original
     * grants/root and a pre/post native cut inside ONE physical material lease.
     * No native handle, grant, path or mutation port is handed to the projector.
     * The trusted Android controller performs only its existing canonical merge;
     * do not make network calls or enter another material lease in the callback. */
    fun <T> projectHistoryCut(workspaceQuery: WorkspaceHistoryQuery, realityQuery: RealityTimedReceiptQuery,
        previous: BetaGenesisHistoryCut?, project: (BetaGenesisHistoryCut) -> T): BetaGenesisReadResult<T> =
        historyRead(previous) { readers,wNonce,rNonce ->
            val identity = readers.realityHistoryIdentity()
            if (previous != null && (previous.realityIdentity != identity ||
                previous.workspace.ownerRevision != readers.workspaceHistoryRevision())) throw HistoryCutChanged()
            val w = readers.workspaceHistory(workspaceQuery)
            val r = readers.realityHistory(realityQuery)
            if (previous != null && w.ownerRevision != previous.workspace.ownerRevision) throw HistoryCutChanged()
            val cut = freezeHistoryCut(workspaceQuery,realityQuery,w,r,identity,wNonce,rNonce)
            val output = project(cut)
            if (readers.workspaceHistoryRevision() != w.ownerRevision ||
                readers.realityHistoryIdentity() != identity) throw HistoryCutChanged()
            output
        }

    fun validateHistoryCut(cut: BetaGenesisHistoryCut): BetaGenesisReadResult<Unit> =
        when (val same = historyRead(cut) { readers, _, _ ->
            readers.workspaceHistoryRevision() == cut.workspace.ownerRevision &&
                readers.realityHistoryIdentity() == cut.realityIdentity
        }) {
            is BetaGenesisReadResult.Available -> if (same.value) BetaGenesisReadResult.Available(Unit)
                else BetaGenesisReadResult.Unavailable
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }

    internal fun historyCutForTest(workspaceQuery: WorkspaceHistoryQuery, realityQuery: RealityTimedReceiptQuery,
        fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit) = historyCutImpl(workspaceQuery,realityQuery,fault)

    internal fun workspaceForTest(fault: (BetaGenesisCanonicalReadGraph.Edge) -> Unit) =
        read(BetaGenesisReadScope.WORKSPACE_READ, { it.workspace() }, fault)

    companion object {
        /** No new material admission, no auto-re-enrollment, Android DEV only. */
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisReadGrantOwner {
            check(!platform.isAlphaFinance)
            return BetaGenesisReadGrantOwner(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
        }
        internal fun openAlphaFinanceDelegate(platform: BetaGenesisAlphaFinancePlatform,
            gate: SingleProcessMaterialWriteGate): BetaGenesisReadGrantOwner =
            BetaGenesisReadGrantOwner(platform.protectedPlatform, gate,
                BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(platform, gate))
    }
}

/** No non-Finance read API is exported to the Alpha controller. */
class BetaGenesisAlphaFinanceRead private constructor(private val owner: BetaGenesisReadGrantOwner) : AutoCloseable {
    fun foregroundEntered() = owner.foregroundEnteredDev()
    fun foregroundLost() = owner.foregroundLostDev()
    fun confirm() {
        owner.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ)
        owner.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ)
    }
    fun finance(): BetaGenesisReadResult<FinanceSnapshot> = owner.finance()
    fun financeWorkspace(): BetaGenesisReadResult<WorkspaceRevisionSnapshot> = when (val r = owner.workspace()) {
        is BetaGenesisReadResult.Available -> if (r.value.workspace.conversations.all { it.id == ALPHA_FINANCE_WORKSPACE || isAlphaChatId(it.id) })
            r else BetaGenesisReadResult.Denied
        BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
        BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
    }
    /** Explicit month/currency/zone grant; returned data remains from the authentic single native cut. */
    fun financeProduct(query: RealityBetaFinanceProductQuery): BetaGenesisReadResult<RealityBetaFinanceProductReadSnapshot> {
        require(query.currency.value == "ARS" && query.includeMonthClose && query.from == query.through)
        val offset = java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.now(query.zone),query.from)
        require(offset in 0L..12L)
        query.budgetKey?.let { require(it.period==query.from && it.currency==query.currency &&
            it.category.value.isNotBlank() && it.category.value.length<=160) }
        val catalog=ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create()
        for(op in listOf(ar.com.faro.v5.owner.finance.api.FinanceOperations.BUDGET_READ,
            ar.com.faro.v5.owner.finance.api.FinanceOperations.RECONCILIATION_READ,
            ar.com.faro.v5.owner.finance.api.FinanceOperations.SAVINGS_FLOOR_READ,
            ar.com.faro.v5.owner.finance.api.FinanceOperations.SAFE_CAPACITY_READ)) {
            val d=checkNotNull(catalog.current(op))
            check(d.capabilityId.value=="N-029" && d.canonicalExecutor.value=="finance" &&
                d.executionProfile==ar.com.faro.v5.kernel.contracts.ExecutionProfile.READ_ONLY)
        }
        owner.confirmFinanceProductReadDev(query.currency, query.zone, 60_000L)
        return when (val r = owner.financeProductCut(query)) {
            is BetaGenesisReadResult.Available -> if (owner.validateFinanceProduct(r.value) is BetaGenesisReadResult.Available &&
                (r.value.rows.credit?.revision?.let{it==r.value.rows.dashboard.stamp.revision}?:true))
                BetaGenesisReadResult.Available(r.value.rows) else BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }
    override fun close() = owner.close()
    companion object {
        fun open(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisAlphaFinanceRead(BetaGenesisReadGrantOwner.openAlphaFinanceDelegate(platform, gate))
    }
}

/** A local Chat cut on the existing Alpha root. Neither Finance data nor authority is exposed. */
class BetaGenesisAlphaChatRead private constructor(private val owner: BetaGenesisReadGrantOwner) : AutoCloseable {
    fun foregroundEntered() = owner.foregroundEnteredDev()
    fun foregroundLost() = owner.foregroundLostDev()
    fun confirm() = owner.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ)
    // Includes reserved metadata only so the controller can fail closed on pending Review.
    // Never pass the reserved entry to the surface.
    fun workspace(): BetaGenesisReadResult<WorkspaceRevisionSnapshot> = when(val r=owner.workspace()) {
        is BetaGenesisReadResult.Available -> if (r.value.workspace.conversations.all { it.id == ALPHA_FINANCE_WORKSPACE || isAlphaChatId(it.id) })
            r else BetaGenesisReadResult.Denied
        BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
        BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
    }
    fun selected(target: ConversationId, revision: Long): BetaGenesisReadResult<BetaWorkspaceSelectedReadback> =
        if (isAlphaChatId(target)) owner.selectedReadback(target,revision) else BetaGenesisReadResult.Denied
    /** Same authenticated selected cut, no widening to Finance or unselected history. */
    fun timeline(target: ConversationId, revision: Long): ar.com.faro.v5.kernel.contracts.ConversationTimelineSnapshot? =
        (selected(target, revision) as? BetaGenesisReadResult.Available<BetaWorkspaceSelectedReadback>)?.value?.timeline

    override fun close() = owner.close()
    companion object {
        fun open(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisAlphaChatRead(BetaGenesisReadGrantOwner.openAlphaFinanceDelegate(platform, gate))
    }
}
