package ar.com.faro.v5.app

import android.os.SystemClock
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort as P
import ar.com.faro.v5.surface.*
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** Owner-local ephemeral projection. No result reaches the launcher, Chat history or a write API. */
internal class FaroV5W09FinanceRadarPanel(
    private val host: LinearLayout,
    private val owner: S4W09FinanceRadarRead,
    private val execute: (() -> Unit) -> Unit,
    private val deliver: (() -> Unit) -> Unit,
) : AutoCloseable {
    private var serial = 0L
    private var closed = false
    private val context get() = host.context
    private val inputLifetime = Duration.ofSeconds(30)

    init { invalidate() }

    fun invalidate() {
        ++serial
        host.removeAllViews()
        if (!closed) host.addView(button("Consultar Radar de esta cuenta", ::chooseAccount))
    }

    override fun close() {
        closed = true
        invalidate()
    }

    private fun chooseAccount() {
        if (closed) return
        val request = ++serial
        val stamp = owner.stamp() ?: return
        host.removeAllViews()
        host.addView(text("Consultando cuentas locales…"))
        execute {
            val accounts = owner.source.accounts()
            deliver {
                if (!closed && request == serial) {
                    if (owner.stamp() != stamp || accounts.isNullOrEmpty()) {
                        invalidate()
                        host.addView(text("Radar sin cuentas verificables."))
                    } else select(accounts)
                }
            }
        }
    }

    private fun select(accounts: List<P.Account>) {
        host.removeAllViews()
        val selector = Spinner(context).apply {
            id = View.generateViewId()
            minimumHeight = dp(48)
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item,
                listOf("Elegí moneda y cuenta") + accounts.map { "${it.currency.value} · ${it.name.value}" })
        }
        val result = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        host.addView(text("Moneda y cuenta para Radar").apply { labelFor = selector.id })
        host.addView(selector)
        val query = button("Ver señales de la cuenta") {
            accounts.getOrNull(selector.selectedItemPosition - 1)?.let { read(it, result) }
        }.apply { isEnabled = false }
        host.addView(query)
        host.addView(button("Cerrar consulta Radar", ::invalidate))
        host.addView(result)
        selector.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                clear()
                query.isEnabled = position > 0
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {
                clear()
                query.isEnabled = false
            }
            private fun clear() { ++serial; result.removeAllViews() }
        }
    }

    private fun read(account: P.Account, target: LinearLayout) {
        if (closed) return
        val ticket = ++serial
        target.removeAllViews()
        val admission = owner.stamp() ?: return
        val selection = W.Selection(account.currency, account.id)
        val started = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val observed = Instant.ofEpochMilli(wall)
        val zone = ZoneId.systemDefault()
        val month = YearMonth.from(observed.atZone(zone))
        fun current(): Boolean {
            val age = SystemClock.elapsedRealtime() - started
            return owner.stamp() == admission && age >= 0 && age < inputLifetime.toMillis() &&
                abs((System.currentTimeMillis() - wall) - age) < 2_000L && ZoneId.systemDefault() == zone
        }
        execute {
            val raw = owner.source.observe(P.Request(selection, zone, wall))
            val origin = raw?.stamp
            val valid = raw?.takeIf {
                it.selection == selection && origin != null && origin.generation == owner.pin.generationId.value &&
                    origin.sequence == owner.pin.sequence && origin.asOfMillis == wall && current()
            }
            val balance = valid?.chart?.getOrNull(6)?.takeIf { it.period == month && it.certainty == W.Certainty.REAL }
            val forecast = valid?.presentClose?.takeIf { it.period == month && it.certainty == W.Certainty.ESTIMATED }
            fun binding(point: W.Point?, label: String, observedFact: Boolean): FaroV5RadarBinding =
                FaroV5RadarBinding(inputLifetime, { admission.takeIf { current() } }) {
                    val complete = point != null && point.coverage == W.Coverage.COMPLETE && point.valueMinor != null
                    val minor = point?.valueMinor
                    val facts = if (complete && minor != null && minor < 0 && origin != null) {
                        val key = CanonicalHashBuilder.domain("faro-w09-finance-context-v1")
                            .string("account", account.id.value).string("currency", account.currency.value)
                            .string("month", month.toString()).string("rule", label).sha256Hex()
                        listOf(FaroV5RadarFact(key, "Finance9:${origin.sequence}:${origin.revision}:${origin.asOfMillis}",
                            label, "$label: ${FaroV5W01FinanceForms.money(minor, account.currency)}",
                            observed, observed.plus(inputLifetime),
                            if (observedFact) FaroV5RadarCertainty.OBSERVED else FaroV5RadarCertainty.CONDITIONAL,
                            FaroV5RadarPriority.ATTENTION))
                    } else emptyList()
                    valid?.let { FaroV5RadarSourceSnapshot(observed, complete, facts) }
                }
            val result = FaroV5RadarReadCoordinator(mapOf(
                FaroV5RadarSource.W01_FINANCE to binding(balance, "Radar al corte real", true),
                FaroV5RadarSource.W08_PROJECTION to binding(forecast, "Radar cierre estimado", false),
            ), Clock.systemUTC()).read(FaroV5RadarContext.Chat())
            deliver {
                if (closed || ticket != serial) return@deliver
                if (!current()) {
                    invalidate()
                    return@deliver
                }
                target.removeAllViews()
                target.addView(text("Cobertura parcial: esta cuenta de Finanzas, no el resto de FARO."))
                result.findings.forEach { finding ->
                    target.addView(text(finding.fact.explanation).apply { tag = "w09-finance-fact" })
                    target.addView(text("${finding.fact.canonicalEvidenceRef} · ${finding.observedAt.atZone(zone)}"))
                }
                if (balance?.valueMinor == null || forecast?.valueMinor == null)
                    target.addView(text("Faltan datos del corte o de la proyección. Sin dato no significa cero."))
                else if (result.findings.isEmpty())
                    target.addView(text("No se observó saldo negativo en los dos puntos consultados."))
                fun verifyVisibility() {
                    if (closed || ticket != serial) return
                    if (!current()) invalidate()
                    else target.postDelayed({ verifyVisibility() }, 1_000L)
                }
                verifyVisibility()
            }
        }
    }

    private fun text(content: String) = TextView(context).apply { text = content; textSize = 16f }
    private fun button(label: String, tap: () -> Unit) = Button(context).apply {
        text = label
        minimumHeight = dp(48)
        setAllCaps(false)
        setOnClickListener { tap() }
    }
    private fun dp(value: Int) = kotlin.math.ceil(value * context.resources.displayMetrics.density).toInt()
}
