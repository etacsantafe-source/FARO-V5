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
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.surface.FaroV5CommerceState
import ar.com.faro.v5.surface.FaroV5HistoricalBasketRow
import ar.com.faro.v5.evidence.CommercialPresentationUnit
import ar.com.faro.v5.evidence.CommercialPaymentMethod
import ar.com.faro.v5.owner.household.api.HouseholdNeedStatus
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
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

/** Compare only the selected historical basket in this root, never another plan's cost. */
internal fun projectHistoricalCommerce(
    selected: List<String>, rows: List<Sql16DevSyntheticEnrollment.ProductCommerceLine>,
): FaroV5CommerceState {
    check(selected.size in 1..2 && rows.size == selected.size)
    check(rows.map { it.revision }.distinct().size == 1)
    val cut = rows.map { it.historical.asOfEpochMillis }.distinct().single()
    val watermark = rows.map { it.historical.sourceWatermark }.distinct().single()
    check(watermark.matches(Regex("[0-9a-f]{64}")))
    data class Key(val merchant: String, val currency: String, val locality: String, val payment: String)
    data class Value(val total: Long, val sources: List<String>)
    val totals = mutableMapOf<Key, Value>()
    val labels = mutableListOf<String>()
    for ((item, line) in selected.zip(rows)) {
        val need = line.need
        val history = line.historical
        check(need.id.value == "m4c-need-$item" && history.productKey.value == "m4c-product-$item")
        check(need.status == HouseholdNeedStatus.OPEN && need.quantity.unit == HouseholdNeedUnit.UNIT &&
            need.quantity.thousandths % 1000L == 0L && !history.truncated)
        val qty = need.quantity.thousandths / 1000L
        labels += "${need.name.value}: $qty unid."
        val group = history.groups.singleOrNull {
            it.key.currencyCode == "ARS" && it.key.localityCode == "AR-SF" &&
            it.key.presentationUnit == CommercialPresentationUnit.UNIT &&
            it.key.presentationQuantityThousandths == 1000L && it.key.packCount == 1 &&
            it.key.paymentMethod == CommercialPaymentMethod.CASH
        } ?: continue
        for (entry in group.merchantEntries) {
            val obs = entry.item.observation
            val terms = checkNotNull(entry.item.terms)
            val key = Key(obs.merchant, obs.currencyCode, group.key.localityCode, group.key.paymentMethod.name)
            val previous = totals[key]
            val amount = Math.multiplyExact(obs.amountMinor, qty)
            val source = "${need.name.value} · ${Instant.ofEpochMilli(checkNotNull(obs.observedAtEpochMillis))} · ${obs.sourceRef} · válido hasta ${Instant.ofEpochMilli(checkNotNull(terms.validUntilEpochMillis))}"
            totals[key] = Value(Math.addExact(previous?.total ?: 0L, amount), previous?.sources.orEmpty() + source)
        }
    }
    return FaroV5CommerceState(selected=selected.toList(), needConfirmed=true, evidenceConfirmed=true,
        products=labels.toList(), rows=totals.map { (key,value) ->
            FaroV5HistoricalBasketRow(key.merchant,value.total,value.sources.size,key.locality,key.currency,key.payment,value.sources)
        }.sortedBy { it.merchant }, watermark=watermark, asOfUtc=Instant.ofEpochMilli(cut).toString())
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

    private val commerce = MutableStateFlow(FaroV5CommerceState())
    private val commerceEpoch = AtomicLong(0L)
    private val householdDeadline = AtomicLong(0L)
    private val evidenceDeadline = AtomicLong(0L)
    override val commerceState: StateFlow<FaroV5CommerceState>?
        get() = commerce.takeIf { FaroV5ProductKitchenSyntheticRead.commerceIsOffered(context) }

    override fun clearCommerce() {
        commerceEpoch.incrementAndGet()
        householdDeadline.set(0L); evidenceDeadline.set(0L)
        commerce.value = FaroV5CommerceState(selected=commerce.value.selected)
    }
    override fun selectCommerce(items: List<String>) {
        clearCommerce()
        if (items.distinct().size == items.size && items.all { it in listOf("arroz","porotos") })
            commerce.value = FaroV5CommerceState(selected=items.toList())
    }
    override fun confirmCommerceNeed() = confirmCommerce(true)
    override fun confirmCommerceEvidence() = confirmCommerce(false)
    private fun confirmCommerce(household: Boolean) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (commerceState == null || !visible.get() || !foregroundGesture() || !hostLive() ||
            mutable.value !is FaroV5SmartCompraReadState.Ready || commerce.value.selected.isEmpty()) {
            clearCommerce(); return
        }
        if (commerce.value.loading) return
        // Any new confirmation revokes a prior in-flight publication, but the other
        // fresh, independently made decision for exactly this selection can remain.
        val token = commerceEpoch.incrementAndGet()
        val selection = commerce.value.selected.toList()
        val now = SystemClock.elapsedRealtime()
        if (household) householdDeadline.set(now + 30_000L) else evidenceDeadline.set(now + 30_000L)
        val h = householdDeadline.get()
        val e = evidenceDeadline.get()
        val hOk = h > now; val eOk = e > now
        commerce.value = FaroV5CommerceState(selected=selection,needConfirmed=hOk,evidenceConfirmed=eOk,
            loading=hOk && eOk)
        val deadline = listOf(h,e).filter { it > now }.minOrNull() ?: now
        main.postDelayed({ if (commerceEpoch.get() == token) clearCommerce() }, (deadline-now).coerceAtLeast(0L))
        if (!hOk || !eOk) return
        fun common() = visible.get() && hostLive() && commerceEpoch.get() == token
        fun hLive() = common() && householdDeadline.get() == h && SystemClock.elapsedRealtime() < h
        fun eLive() = common() && evidenceDeadline.get() == e && SystemClock.elapsedRealtime() < e
        try {
            executor.execute {
                val result = runCatching {
                    FaroV5ProductKitchenSyntheticRead.readCommerce(context, selection,
                        "m4c-" + java.util.UUID.randomUUID().toString(), ::hLive, ::eLive)
                        ?.let { projectHistoricalCommerce(selection,it) }
                }.getOrNull()
                main.post {
                    if (commerceEpoch.get() == token) {
                        if (!hLive() || !eLive() || !foregroundGesture()) clearCommerce()
                        else commerce.value = result ?: FaroV5CommerceState(selected=selection,unavailable=true)
                    }
                }
            }
        } catch (_: RejectedExecutionException) { clearCommerce() }
    }


    override fun enter() {
        visible.set(true)
        revoke()
    }
    override fun leave() {
        visible.set(false)
        revoke()
    }
    fun revoke() {
        clearCommerce()
        epoch.incrementAndGet()
        mutable.value = if (visible.get()) FaroV5SmartCompraReadState.Idle else FaroV5SmartCompraReadState.Inactive
    }
    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) { revoke(); return }
        if (mutable.value == FaroV5SmartCompraReadState.Loading) return
        clearCommerce()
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
