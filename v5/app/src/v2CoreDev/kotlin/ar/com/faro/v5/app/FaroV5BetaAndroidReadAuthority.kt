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
