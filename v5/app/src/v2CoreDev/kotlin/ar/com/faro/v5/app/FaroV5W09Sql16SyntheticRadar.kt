package ar.com.faro.v5.app

import android.os.SystemClock
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment as Enrollment
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as Projection
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import ar.com.faro.v5.surface.*
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Scoped to the mounted Home or exact active Chat composition, never a destination or message API. */
@Composable
internal fun faroV5W09SyntheticRadar(
    activity: FaroV5V2CoreDevActivity,
    sessionCurrent: () -> Boolean,
): FaroV5RadarUiPort {
    val scope = rememberCoroutineScope()
    val current = rememberUpdatedState(sessionCurrent)
    val controller = remember(activity) { SyntheticRadarControls(activity, scope) { current.value() } }
    DisposableEffect(controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) controller.revoke()
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            controller.close()
        }
    }
    AndroidView(factory = { controller.create() }, modifier = Modifier.fillMaxWidth())
    return controller
}

private class SyntheticRadarControls(
    private val activity: FaroV5V2CoreDevActivity,
    private val scope: CoroutineScope,
    private val sessionCurrent: () -> Boolean,
) : FaroV5RadarUiPort, AutoCloseable {
    private val selections = FaroV5W09Sql16NativeRadarReadConsent.Selections(
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Finance(
            FinanceAccountId.of(Enrollment.DEMO_ACCOUNT), FinanceCurrencyCode.of(Enrollment.DEMO_CURRENCY)),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Need(HouseholdNeedId(Enrollment.DEMO_NEED)),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Product(CommercialProductKey(Enrollment.DEMO_PRODUCT)),
    )
    private var generation = 0L
    private var closed = false
    private var owner: FaroV5W09Sql16NativeRadarReadConsent? = null
    private var enrollment: FaroV5W09Sql16SyntheticSetup.Enrolled? = null
    private var liveQuery: SyntheticRadarQuery? = null
    private var controls: LinearLayout? = null
    private var status: TextView? = null
    private var prepareButton: Button? = null

    fun create() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val root = this
        val info = TextView(activity).apply { text = "Radar DEV · sólo datos sintéticos" }
        status = info
        val switches = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        controls = switches
        val prepare = Button(activity).apply {
            text = "Elegir fuentes sintéticas"
            setOnClickListener {
                if (!foreground() || !root.isAttachedToWindow || !isEnabled) return@setOnClickListener
                revoke()
                isEnabled = false
                info.text = "Verificando copia sintética…"
                val request = generation
                scope.launch {
                    val copy = withContext(Dispatchers.IO) {
                        FaroV5W09Sql16SyntheticSetup.existing(activity.applicationContext)
                    }
                    if (request != generation || !foreground() || !root.isAttachedToWindow) return@launch
                    isEnabled = true
                    val selected = copy?.let {
                        FaroV5W09Sql16NativeRadarReadConsent.open(activity, it.root, it.expected.pointer, selections)
                    }
                    if (selected == null) {
                        info.text = "Sin copia sintética verificada. Fuentes no disponibles."
                        return@launch
                    }
                    val f = add(switches, "Permitir cuenta demo ARS")
                    val n = add(switches, "Permitir necesidad demo")
                    val p = add(switches, "Permitir producto demo")
                    owner = selected
                    enrollment = copy
                    switches.post {
                        if (request != generation || !foreground() || owner !== selected) return@post
                        if (!selected.bind(f, n, p)) revoke()
                        else info.text = "Confirmá cada fuente que quieras consultar."
                    }
                }
            }
        }
        prepareButton = prepare
        addView(prepare)
        addView(info)
        addView(switches)
    }

    private fun add(target: LinearLayout, label: String): Button =
        Button(activity).apply { text = label }.also { target.addView(it) }

    private fun foreground(): Boolean = !closed && sessionCurrent() && !activity.isFinishing &&
        !activity.isDestroyed && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (!foreground() || context is FaroV5RadarContext.Matter) return null
        liveQuery?.close()
        val f = owner?.captureReadFence(selections.finance)
        val n = owner?.captureReadFence(selections.need)
        val p = owner?.captureReadFence(selections.product)
        val query = SyntheticRadarQuery(activity.applicationContext, context, enrollment, f,
            n.takeIf { p != null }, p.takeIf { n != null })
        liveQuery = query
        scope.launch {
            while (query.live.value) {
                delay(250)
                if (!foreground() || !withContext(Dispatchers.IO) { query.valid() }) query.close()
            }
        }
        return query
    }

    fun revoke() {
        generation++
        liveQuery?.close()
        liveQuery = null
        owner?.close()
        owner = null
        enrollment = null
        controls?.removeAllViews()
        prepareButton?.isEnabled = true
        status?.text = "Radar DEV · sólo datos sintéticos"
    }

    override fun close() { closed = true; revoke() }
}

private class SyntheticRadarQuery(
    private val app: android.content.Context,
    private val context: FaroV5RadarContext,
    private val copy: FaroV5W09Sql16SyntheticSetup.Enrolled?,
    private val finance: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val need: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val product: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
) : FaroV5RadarUiQuery {
    private val state = MutableStateFlow(true)
    override val live: StateFlow<Boolean> get() = state
    private val opened = SystemClock.elapsedRealtime()
    private val wall = System.currentTimeMillis()
    private val zone = ZoneId.systemDefault()
    private val fences = listOfNotNull(finance, need, product)

    fun valid(): Boolean {
        val age = SystemClock.elapsedRealtime() - opened
        return state.value && age in 0L until 30_000L && abs((System.currentTimeMillis() - wall) - age) < 2_000 &&
            ZoneId.systemDefault() == zone && fences.all { it.isCurrent() } && state.value
    }

    override fun close() { state.value = false }

    override fun read(): FaroV5RadarResult? {
        if (!valid()) return null
        fun permit(f: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?) = f?.let {
            Enrollment.ReadScope(it.principalHash, it.epoch) { state.value && it.isCurrent() }
        }
        val rows = copy?.takeIf { fences.isNotEmpty() }?.let {
            FaroV5W09Sql16SyntheticSetup.readRadar(app, it, permit(finance), permit(need), permit(product), zone, wall)
        }
        if (!valid()) { close(); return null }
        val moment = Instant.ofEpochMilli(wall)
        val sources = linkedMapOf<FaroV5RadarSource, FaroV5RadarBinding>()
        fun add(source: FaroV5RadarSource, evidence: String, complete: Boolean, facts: List<FaroV5RadarFact>) {
            sources[source] = FaroV5RadarBinding(Duration.ofSeconds(30),
                { evidence.takeIf { valid() } }, { FaroV5RadarSourceSnapshot(moment, complete, facts) })
        }
        rows?.finance?.let { raw ->
            val stamp = raw.stamp ?: return@let
            if (stamp.asOfMillis != wall) return@let
            val month = YearMonth.from(moment.atZone(zone))
            fun point(source: FaroV5RadarSource, point: Projection.Point?, real: Boolean) {
                val value = point?.takeIf {
                    it.period == month && it.certainty == (if (real) Projection.Certainty.REAL else Projection.Certainty.ESTIMATED)
                }
                val complete = value != null && value.coverage == Projection.Coverage.COMPLETE && value.valueMinor != null
                val minor = value?.valueMinor
                val evidence = "sql16-finance:${stamp.sequence}:${stamp.revision}:${stamp.asOfMillis}"
                val label = if (real) "Saldo demo al corte" else "Cierre demo estimado"
                val facts = if (complete && minor != null && minor < 0) listOf(FaroV5RadarFact(
                    "demo-finance:$source:$month", evidence, label,
                    "$label: ARS ${BigDecimal.valueOf(minor, 2).toPlainString()}", moment, moment.plusSeconds(30),
                    if (real) FaroV5RadarCertainty.OBSERVED else FaroV5RadarCertainty.CONDITIONAL,
                    FaroV5RadarPriority.ATTENTION,
                )) else emptyList()
                add(source, evidence, complete, facts)
            }
            point(FaroV5RadarSource.W01_FINANCE, raw.chart.getOrNull(6), true)
            point(FaroV5RadarSource.W08_PROJECTION, raw.presentClose, false)
        }
        rows?.commerce?.let { row ->
            val evidence = "sql16-commerce:${row.revision}:${row.evidenceRef}"
            val expired = row.validUntilMillis?.let { it <= wall } == true
            val facts = if (expired) listOf(FaroV5RadarFact(
                "synthetic-need-product-expired", evidence, "Vigencia comercial DEV",
                "Evidencia demo de SmartCompra vencida. No hay precio vigente.",
                moment, moment.plusSeconds(30), FaroV5RadarCertainty.OBSERVED, FaroV5RadarPriority.ATTENTION,
            )) else emptyList()
            add(FaroV5RadarSource.W04_COMMERCE, evidence, false, facts)
        }
        val output = FaroV5RadarReadCoordinator(sources, Clock.systemUTC()).read(context)
        if (!valid()) { close(); return null }
        return output
    }
}
