package ar.com.faro.v5.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.os.Build
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort.Account
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

/** Detached together with the admitting Finance9 loan. No projection amounts are retained outside the view. */
internal class FaroV5W08FinancePanel(
    private val container: LinearLayout, private val owner: S4W01F2FinanceSessionActions,
    private val execute: (() -> Unit) -> Unit, private val deliver: (() -> Unit) -> Unit,
) : AutoCloseable {
    private val context get() = container.context
    private val date = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-AR"))
    private var serial = 0L
    private var closed = false

    init { invalidate() }

    fun invalidate() {
        ++serial
        container.removeAllViews()
        if (!closed) container.addView(button("Proyección mensual") { open() })
    }

    override fun close() {
        closed = true
        invalidate()
    }

    private fun open() {
        val request = ++serial
        container.removeAllViews()
        container.addView(text("Consultando proyección local…"))
        execute {
            val accounts = owner.projectionAccounts()
            deliver { if (!closed && request == serial) {
                if (!owner.projectionDisplayAdmitted() || accounts.isNullOrEmpty()) {
                    invalidate()
                    container.addView(text("Proyección no disponible. Volvé a consultar con una lectura autorizada."))
                } else pick(accounts)
            } }
        }
    }

    private data class Choice(val label: String, val scope: W.Selection)

    private fun pick(accounts: List<Account>) {
        container.removeAllViews()
        container.addView(text("Proyección mensual de Finanzas", true))
        container.addView(text("Los importes previstos no equivalen a dinero disponible."))
        val choices = accounts.groupBy { it.currency }.toSortedMap(compareBy { it.value }).flatMap { (currency, list) ->
            listOf(Choice(currency.value + " · todas las cuentas", W.Selection(currency))) +
                list.map { Choice(currency.value + " · " + it.name.value, W.Selection(currency, it.id)) }
        }
        val selector = Spinner(context).apply {
            id = View.generateViewId()
            minimumHeight = dp(48)
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, choices.map { it.label })
        }
        container.addView(text("Moneda y cuenta para proyección").apply { labelFor = selector.id })
        container.addView(selector)
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        container.addView(body)
        var chosen = -1
        var offset = 0
        fun query() {
            val choice = choices[chosen]
            val range = offset
            val request = ++serial
            body.removeAllViews()
            body.addView(text("Verificando lectura local…"))
            execute {
                val result = owner.projectMonth(choice.scope, range)
                deliver { if (!closed && request == serial) {
                    if (!owner.projectionDisplayAdmitted() || result == null || result.selection != choice.scope) {
                        invalidate()
                        container.addView(text("Se perdió la autorización o la fuente. Ninguna cifra queda visible."))
                    } else {
                        body.removeAllViews()
                        render(body, result, choice)
                        body.addView(button("Seis meses anteriores") {
                            if (offset >= 6) { offset -= 6; query() }
                        }.apply { isEnabled = range >= 6 })
                        body.addView(button("Seis meses siguientes") {
                            if (offset <= 108) { offset += 6; query() }
                        }.apply { isEnabled = range <= 108 })
                        body.addView(button("Actualizar proyección") { query() })
                    }
                } }
            }
        }
        fun select(index: Int) {
            if (index != chosen && index in choices.indices) { chosen = index; offset = 0; query() }
        }
        selector.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = select(position)
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        select(0)
    }

    private fun render(body: LinearLayout, model: W.Result, choice: Choice) {
        val money: (Long?) -> String = { n ->
            if (n == null) "Sin dato" else FaroV5W01FinanceForms.money(n, choice.scope.currency)
        }
        fun line(p: W.Point): String {
            val certainty = if (p.certainty == W.Certainty.REAL) "Real" else "Estimado"
            val sign = if ((p.valueMinor ?: 0L) < 0L) " · saldo negativo" else ""
            return date.format(p.period) + " · " + certainty + " · " + money(p.valueMinor) + sign +
                if (p.valueMinor == null) " · " + p.note else ""
        }
        body.addView(text("Saldo al corte: " + money(model.chart[6].valueMinor), true))
        body.addView(text("Cierre del mes estimado: " + money(model.presentClose.valueMinor)))
        model.stamp?.let {
            val time = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault())
            body.addView(text("Finance9 local · revisión " + it.revision + " · corte " + time.format(Instant.ofEpochMilli(it.asOfMillis))))
        }
        body.addView(W08ChartView(context, model.chart), LinearLayout.LayoutParams(-1,dp(135)))
        body.addView(text("Tabla anual de saldos", true))
        body.addView(text("Cero es la referencia del gráfico. Trazo punteado: estimado. «Sin dato» no significa cero."))
        model.chart.forEach { p -> body.addView(text(line(p)).apply { tag = "w08-mes" }) }
        body.addView(text("Detalle: " + date.format(model.details.first().point.period) + " a " +
            date.format(model.details.last().point.period), true).apply { tag = "w08-rango" })
        model.details.forEach { month ->
            val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            val label = "Detalle " + date.format(month.point.period)
            body.addView(button(label) {
                rows.visibility = if (rows.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            })
            body.addView(rows)
            rows.addView(text(line(month.point)))
            if (month.obligations.isEmpty()) rows.addView(text("No hay compromisos verificados en esta vista."))
            month.obligations.forEach { item ->
                val certainty = when (item.certainty) {
                    W.Certainty.REAL -> "Real"
                    W.Certainty.ESTIMATED -> "Estimado"
                    W.Certainty.SIMULATED -> "Simulado"
                    W.Certainty.COMMITTED -> when (item.state) {
                        W.CommitmentState.PAID -> "Pago vinculado"
                        W.CommitmentState.CANCELLED -> "Cancelado"
                        W.CommitmentState.UNKNOWN -> "Estado sin verificar"
                        W.CommitmentState.PENDING -> if (item.paidEntries.isEmpty()) "Comprometido" else "Comprometido, pago parcial vinculado"
                    }
                }
                val whenDue = if (item.exactDueDay) item.due.toString() else date.format(item.due) + " (día no confirmado)"
                rows.addView(text(whenDue + " · " + certainty + " · " + money(item.minor) +
                    if (item.account == null) " · sin cuenta asignada" else ""))
            }
        }
    }

    private fun text(value: String, heading: Boolean = false) = TextView(context).apply {
        text = value
        textSize = if (heading) 17f else 15f
        setPadding(dp(2),dp(4),dp(2),dp(4))
        if (heading && Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }
    private fun button(label: String, tap: () -> Unit) = Button(context).apply {
        text = label
        minimumHeight = dp(48)
        setAllCaps(false)
        setOnClickListener { tap() }
    }
    private fun dp(value: Int) = ceil(value * context.resources.displayMetrics.density).toInt()
}

private class W08ChartView(context: Context, private val points: List<W.Point>) : View(context) {
    private val chart = W.chart(points)
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 26f * density
        val top = 10f * density
        val spanX = (width - left - top).coerceAtLeast(1f)
        val spanY = (height - 2 * top).coerceAtLeast(1f)
        fun x(f: Double) = left + spanX * f.toFloat()
        fun y(n: Double) = top + spanY * ((chart.upper - n) / (chart.upper - chart.lower)).toFloat()
        val dark = Color.rgb(55,55,55)
        canvas.drawColor(Color.WHITE)
        paint.color = dark
        paint.strokeWidth = density
        paint.style = Paint.Style.FILL
        paint.textSize = 13f * density
        canvas.drawLine(left, y(0.0), x(1.0), y(0.0), paint)
        canvas.drawText("0", 5f * density, y(0.0) + 4f * density, paint)
        val red = Color.rgb(164,29,31)
        val normal = Color.rgb(17,84,90)
        val dash = DashPathEffect(floatArrayOf(6f*density,4f*density),0f)
        chart.segments.forEach { s ->
            paint.color = if (s.belowZero) red else normal
            paint.strokeWidth = 2.5f * density
            paint.pathEffect = if (s.estimated) dash else null
            canvas.drawLine(x(s.from.x),y(s.from.minor),x(s.to.x),y(s.to.minor),paint)
        }
        paint.pathEffect = null
        val n = (points.size - 1).coerceAtLeast(1)
        points.forEachIndexed { i,p ->
            val v = p.valueMinor ?: return@forEachIndexed
            paint.color = if (v < 0L) red else normal
            paint.style = if (p.certainty == W.Certainty.REAL) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = 1.5f * density
            canvas.drawCircle(x(i.toDouble() / n),y(v.toDouble()),2.5f*density,paint)
        }
    }
}
