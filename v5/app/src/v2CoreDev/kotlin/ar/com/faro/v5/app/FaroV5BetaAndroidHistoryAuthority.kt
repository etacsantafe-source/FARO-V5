package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.RealityTimedReceiptHistoryReadPort
import ar.com.faro.v5.store.reality.RealityTimedReceiptQuery
import ar.com.faro.v5.workspace.WorkspaceHistoryQuery

/** In-memory cursor: identity must be the previously issued instance from this authority.
 * Neither it nor the canonical internal locator is a UI string or a grant. */
internal class FaroBetaHistoryCursor internal constructor(
    internal val native: FaroV5FederatedHistoryCursor,
    internal val cut: BetaGenesisHistoryCut,
)
internal class FaroBetaHistoryPage internal constructor(
    val items: List<FaroV5ActivityItem>,
    val next: FaroBetaHistoryCursor?,
    val completeWithinTwoSources: Boolean,
    val legacyUndatedReality: Boolean,
) {
    val canonicalSources get() = setOf("reality.execution_receipt", "workspace.message")
    val globallyComplete get() = false
}

/** DEV only, not mounted in launcher. Two separately confirmed read scopes
 * form the Activity view; an independent exact receipt consent never inherits them. */
internal class FaroV5BetaAndroidHistoryAuthority private constructor(
    private val activity: ComponentActivity, private val owner: BetaGenesisReadGrantOwner,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private var issued: FaroBetaHistoryCursor? = null
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    private fun resumed(): Boolean = !closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED &&
        !activity.isFinishing
    private fun requireForeground() { mainThread(); check(resumed()) }
    init { mainThread(); activity.lifecycle.addObserver(this) }
    override fun onResume(owner: LifecycleOwner) { if (!closed) this.owner.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { issued = null; this.owner.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { issued = null; this.owner.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }
    fun confirmWorkspaceHistory(validForMillis: Long = 30_000L) {
        requireForeground(); issued = null
        owner.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_HISTORY,validForMillis)
    }
    fun confirmRealityHistory(validForMillis: Long = 30_000L) {
        requireForeground(); issued = null
        owner.confirmLocalReadDev(BetaGenesisReadScope.REALITY_HISTORY,validForMillis)
    }
    fun confirmReceipt(transaction: TransactionId, validForMillis: Long = 30_000L) {
        requireForeground(); owner.confirmReceiptReadDev(transaction,validForMillis)
    }
    fun revokeWorkspace() { mainThread(); issued = null; owner.revokeDev(BetaGenesisReadScope.WORKSPACE_HISTORY) }
    fun revokeReality() { mainThread(); issued = null; owner.revokeDev(BetaGenesisReadScope.REALITY_HISTORY) }
    fun revokeReceipt() { mainThread(); owner.revokeDev(BetaGenesisReadScope.HISTORY_RECEIPT) }

    fun receipt(transaction: TransactionId): BetaGenesisReadResult<ExecutionReceipt?> {
        mainThread()
        if (!resumed()) return BetaGenesisReadResult.Denied
        return owner.exactHistoryReceipt(transaction)
    }

    fun history(limit: Int = 50, before: FaroBetaHistoryCursor? = null): BetaGenesisReadResult<FaroBetaHistoryPage> =
        historyImpl(limit,before) {}

    private fun historyImpl(limit: Int, before: FaroBetaHistoryCursor?, beforePublication: () -> Unit):
        BetaGenesisReadResult<FaroBetaHistoryPage> {
        mainThread()
        if (!resumed() || limit !in 1..100 || (before != null && before !== issued)) return BetaGenesisReadResult.Denied
        issued = null
        if (before != null) {
            when (owner.validateHistoryCut(before.cut)) {
                is BetaGenesisReadResult.Available -> Unit
                BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
                BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
            }
        }
        val wq = WorkspaceHistoryQuery(before=before?.native?.workspaceBefore,limit=limit)
        val rq = RealityTimedReceiptQuery(before=before?.native?.realityBefore,limit=limit)
        val cut = when (val read = owner.historyCut(wq,rq)) {
            is BetaGenesisReadResult.Available -> read.value
            BetaGenesisReadResult.Denied -> return BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> return BetaGenesisReadResult.Unavailable
        }
        if (before != null && (before.cut.pointer != cut.pointer ||
                before.cut.workspaceEpoch != cut.workspaceEpoch || before.cut.realityEpoch != cut.realityEpoch ||
                before.cut.workspace.ownerRevision != cut.workspace.ownerRevision ||
                before.cut.realityIdentity != cut.realityIdentity)) return BetaGenesisReadResult.Unavailable
        // The existing federator remains the only merger. Each frozen adapter accepts
        // only its exact captured query; both were acquired under one material lease.
        val generation = cut.pointer.generationId.value
        val pointerEpoch = cut.pointer.sequence.toString()
        val merged = FaroV5FederatedHistoryReadSource(generation,
            RealityTimedReceiptHistoryReadPort { request -> check(request == cut.realityQuery); cut.reality },
            FaroV5WorkspaceHistoryReadPort { request -> check(request == cut.workspaceQuery); cut.workspace },
            { generation }, { true }, { pointerEpoch }, { cut.realityEpoch }, { cut.workspaceEpoch },
            { true }, { true }).readAuthorized(limit,before?.native) ?: return BetaGenesisReadResult.Unavailable
        beforePublication()
        if (!resumed()) return BetaGenesisReadResult.Denied
        return when (owner.validateHistoryCut(cut)) {
            is BetaGenesisReadResult.Available -> {
                val next=merged.nextCursor?.let { FaroBetaHistoryCursor(it,cut) }
                issued=next
                BetaGenesisReadResult.Available(FaroBetaHistoryPage(
                    java.util.Collections.unmodifiableList(ArrayList(merged.items)),next,
                    merged.completeWithinTwoSources,merged.legacyUndatedReality))
            }
            BetaGenesisReadResult.Denied -> BetaGenesisReadResult.Denied
            BetaGenesisReadResult.Unavailable -> BetaGenesisReadResult.Unavailable
        }
    }
    internal fun historyForTest(limit: Int = 50, before: FaroBetaHistoryCursor? = null,
        beforePublication: () -> Unit) = historyImpl(limit,before,beforePublication)

    override fun close() {
        mainThread()
        if (!closed) {
            closed = true; issued = null; owner.close(); activity.lifecycle.removeObserver(this)
        }
    }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidHistoryAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform=FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext,expected)
            return FaroV5BetaAndroidHistoryAuthority(activity,BetaGenesisReadGrantOwner.openAndroidDev(platform,gate))
        }
    }
}
