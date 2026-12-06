package ar.com.faro.v5.app

import android.os.SystemClock
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.generation.KitchenPlanningPreview
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment as Enrollment
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as Projection
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import ar.com.faro.v5.surface.*
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Native controller scoped to the mounted Home or exact Chat composition; wrapping lives in :surface. */
internal class SyntheticRadarControls(
    private val activity: FaroV5V2CoreDevActivity,
    private val sessionCurrent: () -> Boolean,
    private val onlyMatter: Boolean = false,
    private val onlyKitchen: Boolean = false,
    private val onlyGoal: Boolean = false,
) : FaroV5RadarNativeControls {
    init { require(listOf(onlyMatter, onlyKitchen, onlyGoal).count { it } <= 1) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val selections = FaroV5W09Sql16NativeRadarReadConsent.Selections(
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Finance(
            FinanceAccountId.of(Enrollment.DEMO_ACCOUNT), FinanceCurrencyCode.of(Enrollment.DEMO_CURRENCY)),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Need(HouseholdNeedId(Enrollment.DEMO_NEED)),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Product(CommercialProductKey(Enrollment.DEMO_PRODUCT)),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Objective(Enrollment.DEMO_OBJECTIVE),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Matter(Enrollment.DEMO_MATTER),
        FaroV5W09Sql16NativeRadarReadConsent.Selection.Kitchen(Enrollment.DEMO_KITCHEN),
    )
    private var generation = 0L
    private var closed = false
    private val revokeOnTopLoss: () -> Unit = ::revoke

    init { activity.onSyntheticFocusLoss(revokeOnTopLoss) }
    private var owner: FaroV5W09Sql16NativeRadarReadConsent? = null
    private var enrollment: FaroV5W09Sql16SyntheticSetup.Enrolled? = null
    private var liveQuery: SyntheticRadarQuery? = null
    private var controls: LinearLayout? = null
    private var scroller: ScrollView? = null
    private var status: TextView? = null
    private var prepareButton: Button? = null

    override fun create() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val root = this
        val info = TextView(activity).apply { text = sectionLabel() }
        status = info
        val switches = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        controls = switches
        val scrolling = ScrollView(activity).apply {
            visibility = View.GONE
            isNestedScrollingEnabled = true
            addView(switches)
        }
        scroller = scrolling
        val prepare = Button(activity).apply {
            text = when {
                onlyKitchen -> "Preparar lectura de Cocina"
                onlyGoal -> "Preparar lectura de Objetivos"
                else -> "Elegir fuentes sintéticas"
            }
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
                    val bind: () -> Boolean = if (onlyGoal) {
                        val o = add(switches, "Permitir objetivo seleccionado")
                        val attach = { selected.bindObjectiveOnly(o) }
                        attach
                    } else if (onlyKitchen) {
                        val k = add(switches, "Permitir Cocina demo")
                        val attach = { selected.bindKitchenOnly(k) }
                        attach
                    } else if (onlyMatter) {
                        val m = add(switches, "Permitir este asunto demo")
                        val attach = { selected.bindMatterOnly(m) }
                        attach
                    } else {
                        val f = add(switches, "Permitir cuenta demo ARS")
                        val n = add(switches, "Permitir necesidad demo")
                        val p = add(switches, "Permitir producto demo")
                        val o = add(switches, "Permitir objetivo demo")
                        val m = add(switches, "Permitir asunto demo")
                        val k = add(switches, "Permitir cocina demo")
                        val attach = {
                            selected.bind(f, n, p, mapOf(
                                checkNotNull(selections.objective) to o, checkNotNull(selections.matter) to m,
                                checkNotNull(selections.kitchen) to k,
                            ))
                        }
                        attach
                    }
                    scrolling.visibility = View.VISIBLE
                    owner = selected
                    enrollment = copy
                    switches.post {
                        if (request != generation || !foreground() || owner !== selected) return@post
                        if (!bind()) revoke()
                        else info.text = when {
                            onlyKitchen -> "Confirmá la lectura de Cocina antes de consultar."
                            onlyGoal -> "Confirmá el objetivo seleccionado antes de consultar."
                            else -> "Confirmá cada fuente que quieras consultar."
                        }
                    }
                }
            }
        }
        prepareButton = prepare
        addView(prepare)
        addView(info)
        addView(scrolling, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ((if (onlyMatter || onlyKitchen || onlyGoal) 72 else 160) * resources.displayMetrics.density).toInt()))
    }

    private fun add(target: LinearLayout, label: String): Button =
        Button(activity).apply { text = label }.also { target.addView(it) }

    private fun foreground(): Boolean = !closed && activity.hasSyntheticTopFocus() &&
        sessionCurrent() && !activity.isFinishing &&
        !activity.isDestroyed && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (!foreground() || onlyKitchen || onlyGoal || onlyMatter != (context is FaroV5RadarContext.Matter)) return null
        if (context is FaroV5RadarContext.Matter && context.matterId != Enrollment.DEMO_MATTER) return null
        liveQuery?.close()
        val f = owner?.captureReadFence(selections.finance)
        val n = owner?.captureReadFence(selections.need)
        val p = owner?.captureReadFence(selections.product)
        val objective = selections.objective?.let { owner?.captureReadFence(it) }
        val matter = selections.matter?.let { owner?.captureReadFence(it) }
        val kitchen = selections.kitchen?.let { owner?.captureReadFence(it) }
        val query = SyntheticRadarQuery(activity.applicationContext, context, enrollment, f,
            n.takeIf { p != null }, p.takeIf { n != null }, objective, matter, kitchen)
        liveQuery = query
        scope.launch {
            while (query.live.value) {
                delay(250)
                if (!foreground() || !withContext(Dispatchers.IO) { query.valid() }) query.close()
            }
        }
        return query
    }

    fun beginKitchen(): SyntheticKitchenScopedQuery? {
        if (!onlyKitchen || !foreground()) return null
        val copy = enrollment ?: return null
        val selection = selections.kitchen ?: return null
        val fence = owner?.captureReadFence(selection) ?: return null
        return SyntheticKitchenScopedQuery(activity.applicationContext, copy, fence)
    }

    fun beginGoal(): SyntheticObjectiveScopedQuery? {
        if (!onlyGoal || !foreground()) return null
        val copy = enrollment ?: return null
        val selection = selections.objective ?: return null
        val fence = owner?.captureReadFence(selection) ?: return null
        return SyntheticObjectiveScopedQuery(activity.applicationContext, copy, fence)
    }

    private fun sectionLabel() = when {
        onlyKitchen -> "Cocina DEV · sólo datos sintéticos"
        onlyGoal -> "Objetivo demo · sólo datos sintéticos"
        else -> "Radar DEV · sólo datos sintéticos"
    }

    override fun revoke() {
        generation++
        liveQuery?.close()
        liveQuery = null
        owner?.close()
        owner = null
        enrollment = null
        controls?.removeAllViews()
        scroller?.scrollTo(0, 0)
        scroller?.visibility = View.GONE
        prepareButton?.isEnabled = true
        status?.text = sectionLabel()
    }

    override fun close() {
        if (closed) return
        closed = true
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        revoke()
        scope.cancel()
    }
}

internal class SyntheticKitchenScopedQuery(
    private val app: android.content.Context,
    private val copy: FaroV5W09Sql16SyntheticSetup.Enrolled,
    private val fence: FaroV5W09Sql16NativeRadarReadConsent.ReadFence,
) {
    private val asOf = System.currentTimeMillis()
    private val started = SystemClock.elapsedRealtime()
    val zone: ZoneId = ZoneId.systemDefault()

    fun valid(): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - started
        return elapsed in 0L until 30_000L && ZoneId.systemDefault() == zone &&
            abs((System.currentTimeMillis() - asOf) - elapsed) < 2_000L && fence.isCurrent()
    }

    fun read(): KitchenPlanningPreview.Verified? {
        if (!valid()) return null
        val scope = Enrollment.ReadScope(fence.principalHash, fence.epoch, ::valid)
        return FaroV5W09Sql16SyntheticSetup.readRadar(app, copy, null, null, null,
            zone, asOf, null, null, scope)?.kitchen?.takeIf {
            valid() && it.pointer == copy.expected.pointer && it.asOfMs == asOf
        }
    }
}

internal class SyntheticObjectiveScopedQuery(
    private val app: android.content.Context,
    private val copy: FaroV5W09Sql16SyntheticSetup.Enrolled,
    private val fence: FaroV5W09Sql16NativeRadarReadConsent.ReadFence,
) {
    private val asOf = System.currentTimeMillis()
    private val started = SystemClock.elapsedRealtime()
    private val zone = ZoneId.systemDefault()
    val civilDay: LocalDate = Instant.ofEpochMilli(asOf).atZone(zone).toLocalDate()

    fun valid(): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - started
        return elapsed in 0L until 30_000L && ZoneId.systemDefault() == zone &&
            abs((System.currentTimeMillis() - asOf) - elapsed) < 2_000L && fence.isCurrent()
    }

    fun read(): Enrollment.Deadline? {
        if (!valid()) return null
        val scope = Enrollment.ReadScope(fence.principalHash, fence.epoch, ::valid)
        return FaroV5W09Sql16SyntheticSetup.readRadar(app, copy, null, null, null,
            zone, asOf, scope, null, null)?.owners?.objective?.takeIf {
            valid() && it.id == Enrollment.DEMO_OBJECTIVE && it.updatedAtMillis <= asOf
        }
    }
}

private class SyntheticRadarQuery(
    private val app: android.content.Context,
    private val context: FaroV5RadarContext,
    private val copy: FaroV5W09Sql16SyntheticSetup.Enrolled?,
    private val finance: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val need: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val product: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val objective: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val matter: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
    private val kitchen: FaroV5W09Sql16NativeRadarReadConsent.ReadFence?,
) : FaroV5RadarUiQuery {
    private val state = MutableStateFlow(true)
    override val live: StateFlow<Boolean> get() = state
    private val opened = SystemClock.elapsedRealtime()
    private val wall = System.currentTimeMillis()
    private val zone = ZoneId.systemDefault()
    private val fences = listOfNotNull(finance, need, product, objective, matter, kitchen)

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
            FaroV5W09Sql16SyntheticSetup.readRadar(app, it, permit(finance), permit(need), permit(product), zone, wall,
                permit(objective), permit(matter), permit(kitchen))
        }
        if (!valid()) { close(); return null }
        val moment = Instant.ofEpochMilli(wall)
        val sources = linkedMapOf<FaroV5RadarSource, FaroV5RadarBinding>()
        fun add(source: FaroV5RadarSource, evidence: String, complete: Boolean, facts: List<FaroV5RadarFact>) {
            sources[source] = FaroV5RadarBinding(Duration.ofSeconds(30),
                { evidence.takeIf { valid() } }, { FaroV5RadarSourceSnapshot(moment, complete, facts) })
        }
        rows?.owners?.finance?.let { raw ->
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
        rows?.owners?.commerce?.let { row ->
            val evidence = "sql16-commerce:${row.revision}:${row.evidenceRef}"
            val expired = row.validUntilMillis?.let { it <= wall } == true
            val facts = if (expired) listOf(FaroV5RadarFact(
                "synthetic-need-product-expired", evidence, "Vigencia comercial DEV",
                "Evidencia demo de SmartCompra vencida. No hay precio vigente.",
                moment, moment.plusSeconds(30), FaroV5RadarCertainty.OBSERVED, FaroV5RadarPriority.ATTENTION,
            )) else emptyList()
            add(FaroV5RadarSource.W04_COMMERCE, evidence, false, facts)
        }
        fun deadline(row: Enrollment.Deadline, isMatter: Boolean) {
            val civilZone = if (isMatter) ZoneId.of("America/Argentina/Cordoba") else zone
            val day = moment.atZone(civilZone).toLocalDate()
            val due = row.due?.let {
                if (isMatter) Instant.ofEpochMilli(it).atZone(civilZone).toLocalDate() else LocalDate.ofEpochDay(it)
            }
            val evidence = "sql16-${if (isMatter) "matter" else "objective"}:${row.id}:${row.revision}"
            val overdue = due != null && due < day
            val facts = if (row.open && due != null && due <= day && row.updatedAtMillis <= wall) {
                val kind = if (isMatter) "Asunto" else "Objetivo"
                listOf(FaroV5RadarFact(
                    evidence, evidence, "Fecha civil de ${kind.lowercase()}",
                    "$kind demo ${if (overdue) "vencido" else "vence hoy"}: ${row.title}",
                    Instant.ofEpochMilli(row.updatedAtMillis), minOf(moment.plusSeconds(30),
                        day.plusDays(1).atStartOfDay(civilZone).toInstant()),
                    FaroV5RadarCertainty.OBSERVED,
                    if (overdue) FaroV5RadarPriority.URGENT else FaroV5RadarPriority.ATTENTION,
                    row.id.takeIf { isMatter },
                ))
            } else emptyList()
            add(if (isMatter) FaroV5RadarSource.W03_MATTERS else FaroV5RadarSource.W02_OBJECTIVES,
                evidence, due != null && row.updatedAtMillis <= wall, facts)
        }
        rows?.owners?.objective?.let { deadline(it, false) }
        rows?.owners?.matter?.let { deadline(it, true) }
        rows?.kitchen?.let { forecast ->
            val evidence = "sql16-kitchen:${forecast.pointer.sequence}:${forecast.ledgerRevision}"
            val facts = forecast.ingredients.filter { it.missing > 0L }.take(65).map {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(("${it.unit.name}:${it.item}").toByteArray())
                    .joinToString("") { b -> "%02x".format(b) }
                val amount = BigDecimal.valueOf(it.missing, 3).stripTrailingZeros().toPlainString()
                val unit = when (it.unit.name) { "UNIT" -> "unidades"; "GRAM" -> "g"; else -> it.unit.name }
                FaroV5RadarFact(
                    "demo-kitchen:$digest", "$evidence:$digest", "Inventario sintético y menú de siete días",
                    "Faltante demo: ${it.item} · $amount $unit", moment, moment.plusSeconds(30),
                    FaroV5RadarCertainty.CONDITIONAL, FaroV5RadarPriority.ATTENTION,
                )
            }
            add(FaroV5RadarSource.W05_KITCHEN, evidence,
                forecast.menus.isNotEmpty() && facts.size <= 64, facts.take(64))
        }
        val output = FaroV5RadarReadCoordinator(sources, Clock.systemUTC()).read(context)
        if (!valid()) { close(); return null }
        return output
    }
}
