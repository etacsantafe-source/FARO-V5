package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisReadGrantOwner
import ar.com.faro.v5.maintenance.BetaGenesisReadScope
import ar.com.faro.v5.maintenance.BetaGenesisReadResult
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.owner.household.api.HouseholdNeed
import ar.com.faro.v5.generation.FaroV5StockCoverage
import ar.com.faro.v5.generation.FaroV5StockPosition
import ar.com.faro.v5.generation.SmartCompraPurchaseHistory
import ar.com.faro.v5.generation.FaroV5StockHistoryEntry
import ar.com.faro.v5.generation.projectSmartCompraStockAndHistory
import ar.com.faro.v5.generation.projectKitchenProductRead
import ar.com.faro.v5.generation.KitchenMenuPreview
import ar.com.faro.v5.generation.KitchenIngredientForecast
import ar.com.faro.v5.generation.KitchenProductRecipe
import ar.com.faro.v5.generation.KitchenProductPrepared
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductQuery
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductReadSnapshot
import java.time.ZoneId
import ar.com.faro.v5.maintenance.BetaGenesisSearchCut
import ar.com.faro.v5.control.search.CanonicalSearchCoordinator
import ar.com.faro.v5.control.search.FederatedCanonicalSearchCoordinator
import ar.com.faro.v5.control.search.SearchAuthorityStamp
import ar.com.faro.v5.control.search.SearchCanonicalDocument
import ar.com.faro.v5.control.search.SearchCanonicalReadPort
import ar.com.faro.v5.control.search.SearchCanonicalSnapshot
import ar.com.faro.v5.control.search.SearchProjectionKey

/** Safe display metadata only: no owner ID, body, native store, grant or navigation capability. */
internal data class FaroV5BetaSearchHit(val key:SearchProjectionKey,val title:String,
    val kind:SearchCanonicalDocument.Kind,val ownerRevision:Long,val sourceStamp:String,
    val asOfMs:Long,val match:CanonicalSearchCoordinator.MatchField)
internal data class FaroV5BetaSearchRead(val hits:List<FaroV5BetaSearchHit>,
    val coverage:CanonicalSearchCoordinator.Coverage,
    val coverageBySource:Map<String,CanonicalSearchCoordinator.Coverage>)

/** Inert kitchen projection, not the raw workspace/Reality store or a stock write grant. */
internal data class FaroV5BetaKitchenProductRead(
    val pointer:ActiveGenerationPointer,val asOfMs:Long,val ledgerRevision:Long,
    val coverage:FaroV5StockCoverage,val menus:List<KitchenMenuPreview>,
    val ingredients:List<KitchenIngredientForecast>,val recipes:List<KitchenProductRecipe>,
    val stock:List<FaroV5StockPosition>,val prepared:List<KitchenProductPrepared>,
)

/** Inert product read only. Coverage distinguishes authenticated empty lists
 * from denial/unavailability in the enclosing result. */
internal data class FaroV5BetaSmartCompraProductRead(
    val pointer: ActiveGenerationPointer, val asOfMs: Long, val needsRevision: Long, val stockRevision: Long,
    val needs: List<HouseholdNeed>, val stock: List<FaroV5StockPosition>,
    val purchases: List<SmartCompraPurchaseHistory>, val movements: List<FaroV5StockHistoryEntry>,
) {
    private fun coverage(rows: List<*>) =
        if (rows.isEmpty()) FaroV5StockCoverage.EMPTY_CONFIRMED else FaroV5StockCoverage.READY
    val needsCoverage get() = coverage(needs)
    val stockCoverage get() = coverage(stock)
    val purchaseCoverage get() = coverage(purchases)
}

/** DEV only, deliberately unmounted from the launcher. Only explicit local
 * confirmation in this controller can enter an owner grant; lifecycle alone cannot. */
internal class FaroV5BetaAndroidReadAuthority private constructor(
    private val activity: ComponentActivity,
    private val owner: BetaGenesisReadGrantOwner,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    init { mainThread(); activity.lifecycle.addObserver(this) }

    override fun onResume(owner: LifecycleOwner) { if (!closed) this.owner.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }

    fun confirmLocalRead(scope: BetaGenesisReadScope, validForMillis: Long = 30_000L) {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
        owner.confirmLocalReadDev(scope, validForMillis)
    }
    fun confirmFinanceProductRead(currency:FinanceCurrencyCode,zone:ZoneId,validForMillis:Long=30_000L) {
        mainThread()
        check(!closed && activity.lifecycle.currentState==Lifecycle.State.RESUMED && !activity.isFinishing)
        owner.confirmFinanceProductReadDev(currency,zone,validForMillis)
    }
    fun revoke(scope: BetaGenesisReadScope) { mainThread(); owner.revokeDev(scope) }
    fun workspace() = owner.workspace()
    fun selectedReadback(target: ConversationId, expectedRevision: Long) = owner.selectedReadback(target,expectedRevision)
    fun finance() = owner.finance()
    fun household() = owner.household()
    fun objectives() = owner.objectives()
    fun matters() = owner.matters()
    fun smartCompra(): BetaGenesisReadResult<FaroV5BetaSmartCompraProductRead> = smartCompraImpl {}

    private fun smartCompraImpl(afterProjection: () -> Unit): BetaGenesisReadResult<FaroV5BetaSmartCompraProductRead> {
        val cut = when (val r = owner.smartCompraCut()) {
            is BetaGenesisReadResult.Available -> r.value
            BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
        }
        // No source identity, principal, timestamp or root from the caller.
        val projected = projectSmartCompraStockAndHistory(cut.rows.stock,cut.principal,cut.pointer,cut.rows.asOfMs)
            ?: return BetaGenesisReadResult.Unavailable
        val display = FaroV5BetaSmartCompraProductRead(cut.pointer,cut.rows.asOfMs,cut.rows.needs.revision,
            projected.ledgerRevision, cut.rows.needs.needs,projected.positions,
            projected.history.purchases,projected.history.movements)
        afterProjection()
        return when (owner.validateSmartCompraProjection(cut)) {
            is BetaGenesisReadResult.Available -> BetaGenesisReadResult.Available(display)
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }

    internal fun smartCompraForTest(afterProjection: () -> Unit) = smartCompraImpl(afterProjection)
    fun financeProduct(query:RealityBetaFinanceProductQuery):BetaGenesisReadResult<RealityBetaFinanceProductReadSnapshot> =
        financeProductImpl(query) {}
    private fun financeProductImpl(query:RealityBetaFinanceProductQuery,
        beforePublication:()->Unit):BetaGenesisReadResult<RealityBetaFinanceProductReadSnapshot> {
        val cut=when(val result=owner.financeProductCut(query)) {
            is BetaGenesisReadResult.Available -> result.value
            BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
        }
        beforePublication()
        return when(owner.validateFinanceProduct(cut)) {
            is BetaGenesisReadResult.Available -> BetaGenesisReadResult.Available(cut.rows)
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }
    fun kitchenProduct(from:Long,through:Long):BetaGenesisReadResult<FaroV5BetaKitchenProductRead> =
        kitchenProductImpl(from,through) {}
    private fun kitchenProductImpl(from:Long,through:Long,afterProjection:()->Unit):
        BetaGenesisReadResult<FaroV5BetaKitchenProductRead> {
        if(from !in -719162L..2932896L || through !in from..2932896L || through-from>=31L)
            return BetaGenesisReadResult.Unavailable
        val cut=when(val result=owner.kitchenProductCut()) {
            is BetaGenesisReadResult.Available -> result.value
            BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
        }
        val projected=projectKitchenProductRead(cut.rows,cut.principal,cut.pointer,cut.asOfMs,from,through)
            ?: return BetaGenesisReadResult.Unavailable
        fun <T> frozen(rows:List<T>):List<T> = java.util.Collections.unmodifiableList(ArrayList(rows))
        val display=FaroV5BetaKitchenProductRead(cut.pointer,cut.asOfMs,projected.plan.ledgerRevision,
            projected.plan.coverage,frozen(projected.plan.menus),frozen(projected.plan.ingredients),
            frozen(projected.recipes),frozen(projected.stock),frozen(projected.prepared))
        afterProjection()
        return when(owner.validateKitchenProduct(cut)) {
            is BetaGenesisReadResult.Available -> BetaGenesisReadResult.Available(display)
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }
    internal fun financeProductForTest(query:RealityBetaFinanceProductQuery,beforePublication:()->Unit) =
        financeProductImpl(query,beforePublication)
    internal fun kitchenProductForTest(from:Long,through:Long,afterProjection:()->Unit) =
        kitchenProductImpl(from,through,afterProjection)
    private data class SearchKind(val scope:BetaGenesisReadScope,val namespace:String,val prefix:String,
        val kind:SearchCanonicalDocument.Kind)
    private val searchKinds get()=listOf(
        SearchKind(BetaGenesisReadScope.WORKSPACE_SEARCH,FaroV5WorkspaceSearchReadSource.NAMESPACE,"c:",SearchCanonicalDocument.Kind.CONVERSATION),
        SearchKind(BetaGenesisReadScope.FINANCE_SEARCH,FaroV5FinanceSearchReadSource.NAMESPACE,"f:",SearchCanonicalDocument.Kind.FINANCE_ENTRY),
        SearchKind(BetaGenesisReadScope.OBJECTIVE_SEARCH,FaroV5ObjectivesSearchReadSource.NAMESPACE,"o:",SearchCanonicalDocument.Kind.OBJECTIVE),
        SearchKind(BetaGenesisReadScope.MATTER_SEARCH,FaroV5MattersSearchReadSource.NAMESPACE,"m:",SearchCanonicalDocument.Kind.MATTER))

    fun conversationSearch(query:String,limit:Int=20):BetaGenesisReadResult<FaroV5BetaSearchRead> =
        searchImpl(query,limit,searchKinds.take(1)) {}
    fun federatedSearch(query:String,limit:Int=20):BetaGenesisReadResult<FaroV5BetaSearchRead> =
        searchImpl(query,limit,searchKinds) {}

    private fun searchImpl(query:String,limit:Int,kinds:List<SearchKind>,beforePublication:()->Unit):
        BetaGenesisReadResult<FaroV5BetaSearchRead> {
        if(query.isBlank() || query.trim().length>256 || limit !in 1..50) return BetaGenesisReadResult.Unavailable
        val cuts=when(val r=owner.searchCuts(kinds.map { it.scope }.toSet())) {
            is BetaGenesisReadResult.Available -> r.value
            BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
        }
        val byScope=cuts.associateBy { it.scope }
        val sources=kinds.map { k ->
            val cut=byScope[k.scope]
            val snapshot=if(cut==null) null else runCatching {
                projectSearchRows(k.namespace,k.prefix,k.kind,
                    SearchAuthorityStamp(cut.pointer.generationId.value,cut.aclEpoch,cut.rows.revision),cut.rows)
            }.getOrNull()
            // Immutable in-memory port for the coordinator. No live owner/ACL is delegated.
            // All contributing cuts are revalidated as one native revision/grant group below.
            val port=object:SearchCanonicalReadPort {
                override fun authorityStamp():SearchAuthorityStamp?=snapshot?.authority
                override fun readAuthorized(namespace:String,maxDocuments:Int):SearchCanonicalSnapshot {
                    check(namespace==k.namespace && maxDocuments==500)
                    return checkNotNull(snapshot)
                }
            }
            FederatedCanonicalSearchCoordinator.Source(k.namespace,port,null)
        }
        val response=FederatedCanonicalSearchCoordinator(sources).search(query,limit)
        val revisions=kinds.mapNotNull { k -> byScope[k.scope]?.let { k.namespace to it.rows.revision } }.toMap()
        val result=FaroV5BetaSearchRead(
            java.util.Collections.unmodifiableList(response.hits.map { h ->
                FaroV5BetaSearchHit(h.key,h.title,h.kind,checkNotNull(revisions[h.key.namespace]),h.sourceStamp,h.asOfEpochMillis,h.matchField)
            }),response.coverage,java.util.Collections.unmodifiableMap(LinkedHashMap(response.coverageBySource)))
        beforePublication()
        return when(owner.validateSearchCuts(cuts)) {
            is BetaGenesisReadResult.Available -> BetaGenesisReadResult.Available(result)
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }
    internal fun federatedSearchForTest(query:String,limit:Int=20,beforePublication:()->Unit) =
        searchImpl(query,limit,searchKinds,beforePublication)
    internal fun conversationSearchForTest(query:String,limit:Int=20,beforePublication:()->Unit) =
        searchImpl(query,limit,searchKinds.take(1),beforePublication)

    override fun close() {
        mainThread()
        if (!closed) { closed = true; owner.close(); activity.lifecycle.removeObserver(this) }
    }

    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidReadAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidReadAuthority(activity, BetaGenesisReadGrantOwner.openAndroidDev(platform, gate))
        }
    }
}
