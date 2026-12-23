package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.generation.KitchenProductRead
import ar.com.faro.v5.generation.SmartCompraHistory
import ar.com.faro.v5.generation.FaroV5StockHistoryEntry
import ar.com.faro.v5.surface.FaroV5SmartCompraPurchaseRow
import ar.com.faro.v5.surface.FaroV5SmartCompraMovement
import ar.com.faro.v5.generation.projectKitchenSupply
import ar.com.faro.v5.surface.FaroV5SmartCompraReadPort
import ar.com.faro.v5.surface.FaroV5SmartCompraReadSnapshot
import ar.com.faro.v5.surface.FaroV5SmartCompraReadState
import ar.com.faro.v5.surface.FaroV5SmartCompraStockRow
import ar.com.faro.v5.surface.FaroV5SmartCompraNeedRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Narrow immutable presentation of the already verified Household planning cut.
 * No raw rows, authority, recipes, business receipts or root handles escape.
 */
private fun FaroV5StockHistoryEntry.toSmartCompraMovement() = FaroV5SmartCompraMovement(
    eventId, originEventId, stockItemRef, unit, type.name, quantityThousandths,
    Instant.ofEpochMilli(recordedAtMs).toString(), revision,
)
internal fun KitchenProductRead.smartCompraProjection(history: SmartCompraHistory): FaroV5SmartCompraReadSnapshot {
    check(history.asOfMs == plan.asOfMs)
    val positions = stock.map {
        FaroV5SmartCompraStockRow(it.stockItemRef, it.unit, it.physicalThousandths,
            it.reservedThousandths, it.availableThousandths, it.pendingReceiptThousandths)
    }
    val needs = projectKitchenSupply(plan).map {
        FaroV5SmartCompraNeedRow(it.item, it.unit.name, it.required, it.available, it.missingNow,
            it.pendingReceipt, it.missingIfReceived, it.requiresLotValidation)
    }
    check(positions.map { it.item to it.unit }.distinct().size == positions.size)
    check(needs.map { it.item to it.unit }.distinct().size == needs.size)
    check(positions.all { it.item.isNotBlank() && it.unit.isNotBlank() &&
        it.physical >= 0 && it.reserved in 0..it.physical &&
        it.available == it.physical - it.reserved && it.pending >= 0 })
    check(needs.all { it.item.isNotBlank() && it.unit.isNotBlank() && it.missingNow > 0 &&
        it.available >= 0 && it.required > it.available && it.required - it.available == it.missingNow &&
        it.pending >= 0 && it.missingAfterReceipt == (it.missingNow - it.pending.coerceAtMost(it.missingNow)) })
    return FaroV5SmartCompraReadSnapshot(Instant.ofEpochMilli(plan.asOfMs).toString(),
        positions.toList(), needs.toList(),
        history.purchases.map { FaroV5SmartCompraPurchaseRow(it.ref, it.item, it.unit, it.purchased,
            it.received, it.pending, Instant.ofEpochMilli(it.confirmedAtMs).toString(),
            it.events.map { event -> event.toSmartCompraMovement() }) },
        history.movements.map { it.toSmartCompraMovement() })
}

/** Independent SmartCompra destination gesture. Technical enrollment is not a grant. */
internal class FaroV5ProductSmartCompraReadController(
    private val context: Context,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5SmartCompraReadPort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong(0L)
    private val visible = AtomicBoolean(false)
    private val mutable = MutableStateFlow<FaroV5SmartCompraReadState>(FaroV5SmartCompraReadState.Inactive)
    override val state: StateFlow<FaroV5SmartCompraReadState> = mutable

    override fun enter() {
        visible.set(true)
        revoke()
    }
    override fun leave() {
        visible.set(false)
        revoke()
    }
    fun revoke() {
        epoch.incrementAndGet()
        mutable.value = if (visible.get()) FaroV5SmartCompraReadState.Idle else FaroV5SmartCompraReadState.Inactive
    }
    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) { revoke(); return }
        if (mutable.value == FaroV5SmartCompraReadState.Loading) return
        val ticket = epoch.incrementAndGet()
        val deadline = SystemClock.elapsedRealtime() + 30_000L
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            SystemClock.elapsedRealtime() < deadline
        mutable.value = FaroV5SmartCompraReadState.Loading
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 30_000L)
        try {
            executor.execute {
                val result = runCatching { FaroV5ProductKitchenSyntheticRead.readSmartCompra(context, ::live) }.getOrNull()
                main.post {
                    if (epoch.get() == ticket) {
                        if (!live() || !foregroundGesture()) revoke()
                        else mutable.value = result?.let { FaroV5SmartCompraReadState.Ready(it) }
                            ?: FaroV5SmartCompraReadState.Unavailable
                    }
                }
            }
        } catch (_: RejectedExecutionException) { revoke() }
    }
}
