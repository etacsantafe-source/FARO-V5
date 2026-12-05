package ar.com.faro.v5.app

import android.content.Context
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ar.com.faro.v5.app.S4W04CommercialLiveReadRecheck.Coverage
import ar.com.faro.v5.app.S4W04CommercialReviewPresentation.Decision
import ar.com.faro.v5.app.S4W04DeferredCommercialBenefitNotes.BenefitKind
import ar.com.faro.v5.evidence.CommercialObservedHistoryEntry
import ar.com.faro.v5.surface.FaroV5RadarFinding
import ar.com.faro.v5.surface.FaroV5RadarSource
import ar.com.faro.v5.surface.faroV5RadarTraceText
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Text-only Android presentation of an ALREADY-verified D4 decision.
 * No owner, network, checkout, priced quote, Apply or real snapshot is opened.
 */
internal class FaroV5W04CommercialReviewPanel(context: Context) : ScrollView(context) {
    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (16 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        )
    }

    init {
        isFillViewport = true
        addView(root)
        clearForRevocation()
    }

    /** Caller in W04-F must independently establish foreground and BOTH owner grants. */
    internal fun renderAuthorized(decision: Decision?, authorizedNow: () -> Boolean) {
        clearForRevocation()
        if (decision !is Decision.Display || !runCatching(authorizedNow).getOrDefault(false)) return
        renderDisplay(decision)
        // Fail closed if source authorization changed during native view creation.
        if (!runCatching(authorizedNow).getOrDefault(false)) clearForRevocation()
    }

    /**
     * F2C1B1B1B1B — native, EXPLICIT historical observation chooser.
     * This is a view over an already owner-authorized F1 candidate list;
     * only a real onClick triggers the historical D4/E review. No auto price.
     */
    internal fun renderExplicitHistoricalChoices(
        entries: List<CommercialObservedHistoryEntry>,
        authorizedNow: () -> Boolean,
        onSelected: (CommercialObservedHistoryEntry) -> Unit,
    ): Boolean {
        clearForRevocation()
        if (entries.isEmpty() || entries.size > 200 ||
            !runCatching(authorizedNow).getOrDefault(false)
        ) return false
        val unsafe = entries.any {
            val o = it.item.observation
            !safeLiteralChoice(o.merchant) || !safeLiteralChoice(o.sourceRef) ||
                o.currencyCode.length != 3 ||
                o.currencyCode.any { letter -> letter !in 'A'..'Z' } ||
                o.amountMinor <= 0L
        }
        if (unsafe) return false
        root.removeAllViews()
        heading("Elegí una observación histórica")
        text("Importes registrados en el pasado; NO son precios vigentes.")
        text("Seleccioná explícitamente un registro. Ningún precio se elige automáticamente.")
        entries.forEachIndexed { index, item ->
            val observation = item.item.observation
            root.addView(Button(context).apply {
                tag = "faro.w04.historical.choice.$index"
                isAllCaps = false
                text = "Seleccionar histórico: " + observation.merchant +
                    " · " + money(observation.currencyCode, observation.amountMinor) +
                    " · " + observation.sourceRef
                contentDescription = text
                setOnClickListener {
                    if (!runCatching(authorizedNow).getOrDefault(false)) {
                        clearForRevocation()
                    } else {
                        runCatching { onSelected(item) }
                            .onFailure { clearForRevocation() }
                    }
                }
            })
        }
        if (!runCatching(authorizedNow).getOrDefault(false)) {
            clearForRevocation()
            return false
        }
        return true
    }

    /**
     * F3A: trusted DEV host provides the action only after admission.
     * This entry point exposes no observations until an explicit native tap.
     * onOpen is the existing real-source F2C1B1B1B1B chooser, not a mock.
     */
    internal fun renderTrustedHistoricalEntry(
        authorizedNow: () -> Boolean,
        onOpen: () -> Boolean,
    ): Boolean {
        clearForRevocation()
        if (!runCatching(authorizedNow).getOrDefault(false)) return false
        root.removeAllViews()
        heading("SmartCompra · historial autorizado")
        text("Primero abrí el historial y después elegí un registro histórico.")
        text("No se muestra ni se elige automáticamente ningún precio.")
        root.addView(Button(context).apply {
            tag = "faro.w04.historical.open"
            isAllCaps = false
            text = "Abrir revisión histórica"
            contentDescription =
                "Abrir observaciones históricas; todavía no se selecciona ningún precio"
            setOnClickListener {
                if (!runCatching(authorizedNow).getOrDefault(false) ||
                    !runCatching(onOpen).getOrDefault(false)
                ) clearForRevocation()
            }
        })
        if (!runCatching(authorizedNow).getOrDefault(false)) {
            clearForRevocation()
            return false
        }
        return true
    }

    /** No stale price or approval accompanies the exact selected validity notice. */
    internal fun renderSelectedRadarValidity(finding: FaroV5RadarFinding?, authorizedNow: () -> Boolean) {
        clearForRevocation()
        if (finding == null || finding.source != FaroV5RadarSource.W04_COMMERCE ||
            !runCatching(authorizedNow).getOrDefault(false)) return
        root.removeAllViews()
        heading("Radar · condición comercial vencida")
        val sentinel = TextView(context).apply {
            tag = "faro.w04.radar.validity"
            text = finding.fact.explanation
            textSize = 16f
        }
        root.addView(sentinel)
        text("Cobertura parcial: sólo la observación elegida. No es un precio actual.")
        text(faroV5RadarTraceText(finding))
        fun verify() {
            if (sentinel.parent !== root) return
            if (!runCatching(authorizedNow).getOrDefault(false)) {
                if (sentinel.parent === root) clearForRevocation()
            } else {
                sentinel.postDelayed({ verify() }, 1_000L)
            }
        }
        verify()
    }

    private fun safeLiteralChoice(value: String): Boolean =
        value.isNotBlank() && value.length <= 1024 &&
            Charsets.UTF_8.newEncoder().canEncode(value) &&
            value.none {
                it.isISOControl() || it in '\u202A'..'\u202E' ||
                    it in '\u2066'..'\u2069'
            }

    fun clearForRevocation() {
        root.removeAllViews()
        heading("SmartCompra · revisión comercial")
        text("Sin revisión comercial autorizada.")
        text("Los datos se mostrarán solamente después de una lectura local validada.")
        text("No hay precios actuales, compras, pagos ni movimientos de stock.")
    }

    private fun renderDisplay(display: Decision.Display) {
        root.removeAllViews()
        heading("Revisión comercial histórica · solo lectura")
        text("No es una cotización vigente ni una autorización de compra.")
        text("Corte histórico: " + formatEpoch(display.asOfEpochMillis))
        text("Lectura revisada: " + formatEpoch(display.checkedAtEpochMillis))
        text("Cobertura: " + if (display.coverage == Coverage.PARTIAL) "PARCIAL" else "Observaciones seleccionadas")
        text("Necesidades sin precio comparable: " + display.missingNeedIds.size)
        text("Necesidades sin promoción modelada: " + display.unmodeledNeedIds.size)
        text("Importes por comercio y moneda. Nunca se suman ARS y USD.")
        for (group in display.groups) {
            val key = group.key
            heading(key.merchant + " · " + key.currencyCode)
            text("Localidad registrada: " + key.localityCode)
            text("Medio de pago declarado: " + key.paymentMethod.name)
            text("Importe HISTÓRICO observado: " +
                money(key.currencyCode, group.observedHistoricalSubtotalMinor))
            group.scenario?.let { scenario ->
                heading("Escenario WHAT_IF hipotético")
                text("Base modelada: " + money(key.currencyCode, scenario.modeledBaseMinor))
                text("Descuento hipotético: " +
                    money(key.currencyCode, scenario.hypotheticalDiscountMinor))
                text("Después del supuesto descuento: " +
                    money(key.currencyCode, scenario.hypotheticalAfterMinor))
                text("Cobertura del escenario: " + scenario.scope.name +
                    ". No es un precio pagado ni un descuento confirmado.")
            } ?: text("Sin escenario promocional modelado para este grupo.")
            if (group.unverifiedBenefits.isNotEmpty()) {
                heading("Condiciones y beneficios NO verificados")
                group.unverifiedBenefits.forEach { note ->
                    val name = when (note.kind) {
                        BenefitKind.CASHBACK_FUTURE -> "Reintegro futuro"
                        BenefitKind.INSTALLMENT_CONDITION -> "Condición de cuotas"
                        BenefitKind.BANK_ELIGIBILITY -> "Elegibilidad bancaria"
                        BenefitKind.OTHER_UNVERIFIED -> "Otra condición"
                    }
                    text(name + " · declarada, sin verificar. No es dinero recibido.")
                    note.details?.let { text("Detalle literal: " + it) }
                    note.sourceRef?.let { text("Referencia literal: " + it) }
                }
            }
            group.lines.forEachIndexed { index, line ->
                heading("Artículo del carrito " + (index + 1))
                text("Cantidad: " + line.requestedPackCount + " paquetes. Nombre no verificado en esta vista.")
                text("Importe histórico de la línea: " + money(key.currencyCode, line.estimatedMinor))
                text("Observado: " + formatEpoch(line.observedAtEpochMillis))
                text("Fuente histórica literal: " + line.sourceRef)
            }
        }
        heading("Advertencias importantes")
        text("Historial y promociones hipotéticas NO son precios actuales.")
        text("Reintegros, bancos y cuotas declarados NO son beneficios confirmados.")
        text("Este resumen no modifica Finanzas ni el inventario.")
        text("Antes de cualquier acción se requiere nueva validación y revisión humana.")
    }

    private fun heading(value: String) {
        root.addView(TextView(context).apply {
            text = value
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            isAccessibilityHeading = true
            setPadding(0, dp(14), 0, dp(5))
            autoLinkMask = 0
            linksClickable = false
        })
    }

    private fun text(value: String) {
        root.addView(TextView(context).apply {
            text = value
            textSize = 16f
            setPadding(0, dp(4), 0, dp(4))
            autoLinkMask = 0
            linksClickable = false
        })
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun money(currency: String, minor: Long): String =
        if (currency == "ARS" || currency == "USD") {
            currency + " " + BigDecimal.valueOf(minor, 2).toPlainString()
        } else {
            currency + " " + minor + " unidades menores (escala no certificada)"
        }

    private fun formatEpoch(epoch: Long): String = runCatching {
        Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
    }.getOrDefault("Fecha no representable")
}
