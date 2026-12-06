package ar.com.faro.v5.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment as Enrollment
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The projection only reads its independently admitted synthetic account; the optional DEV Review has its own grant. */
internal class FaroV5W10SyntheticFinanceView(
    private val activity: FaroV5V2CoreDevActivity,
    private val sessionCurrent: () -> Boolean,
    reviewControls: View? = null,
) : ScrollView(activity) {
    private val chosen = FaroV5W09Sql16NativeRadarReadConsent.Selection.Finance(
        FinanceAccountId.of(Enrollment.DEMO_ACCOUNT), FinanceCurrencyCode.of(Enrollment.DEMO_CURRENCY),
    )
    private val columns = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val controls = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val status = label("Sin autorización de lectura para esta vista.")
    private var scope: CoroutineScope? = null
    private var pending: Job? = null
    private var freshness: Job? = null
    private var serial = 0L
    private var consent: FaroV5W09Sql16NativeRadarReadConsent? = null
    private var enrolled: FaroV5W09Sql16SyntheticSetup.Enrolled? = null
    private val revokeOnTopLoss: () -> Unit = ::revoke

    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) revoke()
    }

    init {
        addView(columns)
        columns.setPadding(dp(16), dp(12), dp(16), dp(16))
        columns.addView(label("Finanzas DEV · datos exclusivamente sintéticos", heading = true))
        columns.addView(button("Preparar lectura de Finanzas", ::prepare))
        columns.addView(controls)
        columns.addView(button("Consultar proyección de Finanzas", ::consult))
        columns.addView(status)
        columns.addView(rows)
        if (reviewControls != null) columns.addView(reviewControls)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
    }

    override fun onDetachedFromWindow() {
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        revoke()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun foreground() = activity.hasSyntheticTopFocus() && isAttachedToWindow && isShown && sessionCurrent() &&
        !activity.isDestroyed && !activity.isFinishing &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private fun clearResults() {
        serial++
        pending?.cancel()
        freshness?.cancel()
        rows.removeAllViews()
    }

    private fun revoke() {
        clearResults()
        consent?.close()
        consent = null
        enrolled = null
        controls.removeAllViews()
        status.text = "Sin autorización de lectura para esta vista."
    }

    private fun prepare() {
        if (!foreground()) return
        revoke()
        val attempt = serial
        status.text = "Verificando la copia sintética…"
        pending = scope?.launch {
            val copy = withContext(Dispatchers.IO) {
                FaroV5W09Sql16SyntheticSetup.existing(activity.applicationContext)
            }
            if (!foreground() || attempt != serial) return@launch
            val witness = copy?.let {
                FaroV5W09Sql16NativeRadarReadConsent.open(
                    activity, it.root, it.expected.pointer, FaroV5W09Sql16NativeRadarReadConsent.Selections(
                        chosen, FaroV5W09Sql16NativeRadarReadConsent.Selection.Need(HouseholdNeedId(Enrollment.DEMO_NEED)),
                        FaroV5W09Sql16NativeRadarReadConsent.Selection.Product(CommercialProductKey(Enrollment.DEMO_PRODUCT)),
                    ),
                )
            }
            if (witness == null) {
                status.text = "Copia SQL16 sintética no disponible."
                return@launch
            }
            consent = witness
            enrolled = copy
            val approve = button("Permitir cuenta demo ARS") {}
            controls.addView(approve)
            approve.post {
                if (!foreground() || attempt != serial || consent !== witness) return@post
                if (!witness.bindFinanceOnly(approve)) revoke()
                else status.text = "Confirmá la cuenta demo antes de consultar."
            }
        }
    }

    private fun consult() {
        if (!foreground()) return
        val copy = enrolled
        val fence = consent?.captureReadFence(chosen)
        if (copy == null || fence == null) {
            clearResults()
            status.text = "Sin autorización de lectura para esta vista."
            return
        }
        clearResults()
        val attempt = serial
        val asOf = System.currentTimeMillis()
        val started = SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        fun valid(): Boolean {
            val elapsed = SystemClock.elapsedRealtime() - started
            return elapsed in 0L until 30_000L &&
                abs((System.currentTimeMillis() - asOf) - elapsed) < 2_000L && fence.isCurrent()
        }
        status.text = "Consultando la cuenta sintética…"
        pending = scope?.launch {
            val model = withContext(Dispatchers.IO) {
                if (!valid()) null else FaroV5W09Sql16SyntheticSetup.readRadar(
                    activity.applicationContext, copy,
                    Enrollment.ReadScope(fence.principalHash, fence.epoch, ::valid),
                    null, null, zone, asOf, null, null, null,
                )?.owners?.finance?.takeIf { valid() }
            }
            if (!foreground() || attempt != serial) return@launch
            val stamp = model?.stamp
            if (model == null || stamp == null || model.selection != W.Selection(chosen.currency, chosen.account) ||
                stamp.generation != copy.expected.pointer.generationId.value ||
                stamp.sequence != copy.expected.pointer.sequence || stamp.asOfMillis != asOf || model.chart.size != 12) {
                status.text = "Proyección no disponible; no se muestran importes."
                return@launch
            }
            val format = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-AR")).withZone(zone)
            status.text = "Cuenta demo ARS · corte ${format.format(Instant.ofEpochMilli(stamp.asOfMillis))}"
            rows.addView(label("Gráfico anual de saldos", heading = true))
            rows.addView(label("Línea de cero; rojo debajo de cero, trazos discontinuos para estimaciones."))
            addExpandableChart(model.chart, attempt, ::valid)
            rows.addView(label("Tabla anual de saldos · 12 meses", heading = true))
            val month = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es-AR"))
            for (point in model.chart) {
                val amount = point.valueMinor?.let { "ARS " + BigDecimal.valueOf(it, 2).toPlainString() }
                    ?: "Importe no disponible"
                val certainty = when (point.certainty) {
                    W.Certainty.REAL -> "Observado"
                    W.Certainty.ESTIMATED -> "Estimado"
                    W.Certainty.COMMITTED -> "Comprometido"
                    W.Certainty.SIMULATED -> "Simulado"
                }
                val coverage = when (point.coverage) {
                    W.Coverage.COMPLETE -> "completa"
                    W.Coverage.PARTIAL -> "parcial"
                    W.Coverage.NO_DATA -> "sin datos"
                    W.Coverage.NOT_AUTHORIZED -> "no autorizada"
                }
                rows.addView(label("${month.format(point.period)} · $amount · $certainty · cobertura $coverage").apply {
                    tag = "faro-w10-finance-month"
                })
            }
            freshness = scope?.launch {
                while (attempt == serial && foreground()) {
                    delay(200)
                    val live = withContext(Dispatchers.IO) { valid() }
                    if (attempt == serial && (!live || !foreground())) {
                        rows.removeAllViews()
                        status.text = "Sin autorización de lectura para esta vista."
                        break
                    }
                }
            }
        }
    }

    private fun addExpandableChart(points: List<W.Point>, attempt: Long, isLive: () -> Boolean) {
        val chart = ProjectionChart(activity, points).apply { tag = "faro-w10-finance-chart" }
        var expanded = false
        val size = button("Ampliar gráfico anual") {}
        size.setOnClickListener {
            val activeScope = scope ?: return@setOnClickListener
            if (attempt != serial || !foreground() || !size.isEnabled) return@setOnClickListener
            size.isEnabled = false
            activeScope.launch {
                val allowed = withContext(Dispatchers.IO) { isLive() }
                if (attempt != serial || !foreground()) return@launch
                if (!allowed) {
                    revoke()
                    return@launch
                }
                expanded = !expanded
                chart.layoutParams = chart.layoutParams.apply { height = dp(if (expanded) 280 else 145) }
                size.text = if (expanded) "Reducir gráfico anual" else "Ampliar gráfico anual"
                size.isEnabled = true
            }
        }
        rows.addView(size)
        rows.addView(chart, LinearLayout.LayoutParams(-1, dp(145)))
    }

    private fun label(value: String, heading: Boolean = false) = TextView(activity).apply {
        text = value
        if (heading) isAccessibilityHeading = true
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun button(value: String, action: () -> Unit) = Button(activity).apply {
        text = value
        minHeight = dp(48)
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

/** Display only; accessibility uses the equivalent textual table. Geometry comes from the W08 model. */
private class ProjectionChart(activity: FaroV5V2CoreDevActivity, private val points: List<W.Point>) : View(activity) {
    private val graph = W.chart(points)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val dash = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.WHITE)
        val left = 25f * density
        val top = 10f * density
        val w = (width - left - top).coerceAtLeast(1f)
        val h = (height - 2 * top).coerceAtLeast(1f)
        fun x(v: Double) = left + w * v.toFloat()
        fun y(v: Double) = top + h * ((graph.upper - v) / (graph.upper - graph.lower)).toFloat()
        paint.color = Color.DKGRAY
        paint.strokeWidth = density
        paint.textSize = 13f * density
        canvas.drawLine(left, y(0.0), x(1.0), y(0.0), paint)
        canvas.drawText("0", 4f * density, y(0.0) + 4f * density, paint)
        graph.segments.forEach {
            paint.color = if (it.belowZero) Color.rgb(164, 29, 31) else Color.rgb(17, 84, 90)
            paint.strokeWidth = 2.5f * density
            paint.pathEffect = if (it.estimated) dash else null
            canvas.drawLine(x(it.from.x), y(it.from.minor), x(it.to.x), y(it.to.minor), paint)
        }
        paint.pathEffect = null
        val span = (points.size - 1).coerceAtLeast(1)
        points.forEachIndexed { index, point ->
            val value = point.valueMinor ?: return@forEachIndexed
            paint.color = if (value < 0L) Color.rgb(164, 29, 31) else Color.rgb(17, 84, 90)
            paint.style = if (point.certainty == W.Certainty.REAL) Paint.Style.FILL else Paint.Style.STROKE
            canvas.drawCircle(x(index.toDouble() / span), y(value.toDouble()), 2.5f * density, paint)
        }
        paint.style = Paint.Style.FILL
    }
}
