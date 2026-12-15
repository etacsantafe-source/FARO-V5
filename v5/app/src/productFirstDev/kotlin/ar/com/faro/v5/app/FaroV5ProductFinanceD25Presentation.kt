package ar.com.faro.v5.app

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * D25 approved reconstruction, presentation only. All aggregate/daily values
 * remain unavailable until their canonical, authorized owners are connected.
 * No owner, persistence, permission, navigation host or operation dependency.
 */
internal class FaroV5ProductFinanceD25Presentation(private val context: Context) {
    private val cfg = context.resources.configuration
    private val dark = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val ink = if (dark) Color.rgb(239, 235, 249) else Color.rgb(34, 34, 48)
    private val muted = if (dark) Color.rgb(196, 190, 215) else Color.rgb(91, 87, 109)
    private val cardFill = if (dark) Color.rgb(34, 31, 48) else Color.WHITE
    private val accent = if (dark) Color.rgb(194, 168, 255) else Color.rgb(93, 71, 151)
    private val neutral = if (dark) Color.rgb(196, 190, 215) else Color.rgb(91, 87, 109)
    private val critical = if (dark) Color.rgb(255, 156, 162) else Color.rgb(164, 29, 31)
    private val stacked = cfg.fontScale >= 1.5f || cfg.screenWidthDp < 340
    private fun dp(n: Int) = (n * context.resources.displayMetrics.density + 0.5f).toInt()
    private fun text(value: String, size: Float = 14f, color: Int = ink, heading: Boolean = false) =
        TextView(context).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            if (heading) {
                setTypeface(typeface, Typeface.BOLD)
                isAccessibilityHeading = true
            }
            setPadding(0, dp(2), 0, dp(2))
        }
    fun note(value: String) = text(value, color = muted)

    private fun column() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun card(id: String) = column().apply {
        tag = id
        background = GradientDrawable().apply {
            setColor(cardFill)
            cornerRadius = dp(16).toFloat()
        }
        setPadding(dp(12), dp(7), dp(12), dp(7))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
    }

    fun action(value: String, onClick: () -> Unit) = Button(context).apply {
        text = value
        isAllCaps = false
        minHeight = dp(48)
        minimumHeight = dp(48)
        setTextColor(ink)
        backgroundTintList = ColorStateList.valueOf(
            if (dark) Color.rgb(49, 44, 69) else Color.rgb(230, 225, 242))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    fun header(onNavigate: () -> Unit) = LinearLayout(context).apply {
        tag = "d25-header"
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        // The certified shell already supplies the single Finance title.
        // Keep the DEV disclosure visible and the local shortcut compact.
        val disclosure = note("Datos sintéticos de desarrollo. No representan tu dinero.")
            .apply { tag = "d25-dev-disclosure" }
        if (stacked) addView(disclosure) else addView(disclosure,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            })
        val go = action("Ir a", onNavigate)
        if (stacked) addView(go) else addView(go,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun balance(title: String, caption: String, id: String) = card(id).apply {
        addView(text(title, 15f, ink, true))
        addView(text("No disponible", 19f, neutral, true).apply { tag = "$id-value" })
        addView(note(caption))
    }

    fun balances() = LinearLayout(context).apply {
        tag = "d25-balances"
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        // Horizontal LinearLayout measures the natural tallest child first,
        // then remeasures MATCH_PARENT children to the common row height.
        isBaselineAligned = false
        val total = balance("Saldo total", "Saldo global sin fuente disponible", "d25-total")
        val free = balance("Dinero libre", "Próximos 30 días", "d25-free")
        if (stacked) {
            addView(total)
            addView(free)
        } else {
            addView(total, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(4); bottomMargin = dp(7)
            })
            addView(free, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(4); bottomMargin = dp(7)
            })
        }
    }

    fun evolution(onAnnual: () -> Unit) = card("d25-evolution").apply {
        addView(text("Evolución financiera", 18f, ink, true))
        addView(note("30 días · 10 pasados / 20 futuros"))
        addView(column().apply {
            tag = "d25-daily-unavailable"
            gravity = android.view.Gravity.CENTER
            minimumHeight = dp(if (stacked) 96 else 72)
            addView(text("Serie diaria no disponible", 16f, neutral, true))
            addView(note("No se muestran importes ni proyecciones sin una fuente autorizada."))
        })
        addView(action("Consultar análisis anual por cuenta", onAnnual))
    }

    // The only live call uses the unknown default; a critical sample is rendered
    // in isolation by the test, never mounted as live owner information.
    fun attention(criticalSample: Boolean = false) = card("d25-attention").apply {
        addView(text("Atención y revisiones", 18f, ink, true))
        if (criticalSample) {
            addView(text("Crítica · ejemplo sintético de prueba", 16f, critical, true)
                .apply { tag = "d25-attention-state" })
        } else {
            addView(text("Estado global: No disponible", 14f, neutral)
                .apply { tag = "d25-attention-state" })
            addView(note("Las revisiones disponibles permanecen en sus secciones."))
        }
    }

    // A local presentation of the already admitted selected account. No
    // reference to the owner, no stored model and no independent lifetime.
    fun selectedAccountPanel() = card("m4a-selected-account").apply {
        addView(text("Cuenta seleccionada", 15f, ink, true).apply { tag = "m4a-account-title" })
        addView(text("No disponible", 19f, neutral, true).apply {
            tag = "m4a-account-value"
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        addView(note("Elegí una cuenta para consultar.").apply { tag = "m4a-account-detail" })
    }

    fun showSelectedAccount(panel: LinearLayout, title: String = "Cuenta seleccionada",
                            amount: String? = null, detail: String = "Elegí una cuenta para consultar.") {
        panel.findViewWithTag<TextView>("m4a-account-title").text = title
        panel.findViewWithTag<TextView>("m4a-account-value").apply {
            text = amount ?: "No disponible"
            setTextColor(if (amount == null) neutral else ink)
        }
        panel.findViewWithTag<TextView>("m4a-account-detail").text = detail
    }

    fun section(title: String, id: String) = card(id).apply {
        addView(text(title, 18f, accent, true))
    }
}
