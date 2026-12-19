package ar.com.faro.v5.app

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.CheckBox
import android.view.MotionEvent
import android.graphics.DashPathEffect
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import kotlin.math.roundToInt

/**
 * D25 approved reconstruction, presentation only. All aggregate/daily values
 * remain unavailable until their canonical, authorized owners are connected.
 * No owner, persistence, permission, navigation host or operation dependency.
 */
// Native bridge to the frozen ProductFirst Material3 visual tokens in FaroV5Theme.kt.
// Local presentation only: no changes to shared theme, shell, owners or grants.
// Presentation states only; no synthetic URGENT, critical or favorable owner facts.
internal enum class D25IconState(val label: String) {
    UNAVAILABLE("Información no disponible"), NORMAL("Sin prioridad confirmada"), ATTENTION("Atención preventiva")
}

internal class FinanceProductStyle(context: Context) {
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private fun tone(darkHex: String, lightHex: String) =
        Color.parseColor(if (dark) darkHex else lightHex)
    val page = tone("#141217", "#FAF8FC")
    val pageEnd = tone("#21192C", "#F2EDF8")
    val ink = tone("#F1EDF4", "#221E27")
    val muted = tone("#D1CBD7", "#544C5B")
    val card = tone("#241F2C", "#FFFFFF")
    val cardEnd = tone("#211B2A", "#F8F4FD")
    val elevatedEnd = tone("#30253C", "#F1E8FD")
    val low = tone("#1B191E", "#F6F2F8")
    val primary = tone("#D0B9FF", "#60438F")
    val primaryContainer = tone("#382A50", "#EDE2FC")
    val onPrimaryContainer = tone("#F5ECFF", "#2C1950")
    val outline = tone("#42394E", "#DED4E8")
    private val featuredOutline = tone("#66537E", "#CBB8E5")
    val selectedChip = tone("#C4A0FA", "#E9D9FC")
    val selectedInk = tone("#20132D", "#2C1950")
    val critical = tone("#FFB4AB", "#B3261E")
    val attention = tone("#F5C66A", "#805500")
    val unavailable = tone("#A6A0AD", "#736B79")
    fun iconColor(state: D25IconState) = when (state) {
        D25IconState.NORMAL -> primary
        D25IconState.ATTENTION -> attention
        D25IconState.UNAVAILABLE -> unavailable
    }
    private val density = context.resources.displayMetrics.density
    fun dp(n: Int) = (n * density + 0.5f).toInt()

    fun shape(fill: Int, border: Int = outline, radius: Int = 13, strokeDp: Float = 1f) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            setStroke((density * strokeDp + .5f).toInt().coerceAtLeast(1), border)
        }

    // Local surface treatments; no shared theme or state/authority dependency.
    fun pageSurface() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(page, pageEnd))

    fun cardSurface(featured: Boolean = false) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(card, if (featured) elevatedEnd else cardEnd)).apply {
            cornerRadius = dp(16).toFloat()
            setStroke((density * .65f + .5f).toInt().coerceAtLeast(1), if (featured) featuredOutline else outline)
        }

    fun chipSurface(checked: Boolean, compact: Boolean = false): Drawable {
        val chip = if (checked) shape(selectedChip, primary, 18, .65f) else shape(low, outline, 18, .65f)
        // The visible pill is smaller than the native 48dp checkbox hit target.
        return if (compact) InsetDrawable(chip, 0, dp(6), 0, dp(6)) else chip
    }

    fun button(view: Button, primaryAction: Boolean = false, symbol: String? = null) {
        val active = if (primaryAction) primaryContainer else low
        val disabled = shape(low, outline, 24)
        val normal = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(active, if (primaryAction) elevatedEnd else cardEnd)).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1).coerceAtLeast(1), outline)
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), disabled)
            addState(intArrayOf(), normal)
        }
        view.backgroundTintList = null
        view.background = RippleDrawable(ColorStateList.valueOf(
            (primary and 0x00FFFFFF) or 0x22000000), states, null)
        view.stateListAnimator = null
        view.elevation = 0f
        view.minHeight = dp(48)
        view.minimumHeight = dp(48)
        view.minWidth = dp(48)
        view.minimumWidth = dp(48)
        view.isAllCaps = false
        view.textSize = 13f
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        view.setTextColor(ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(muted, if (primaryAction) onPrimaryContainer else primary)))
        view.setPadding(dp(8), dp(5), dp(8), dp(5))
        view.gravity = android.view.Gravity.CENTER
        if (symbol != null) decorate(view, symbol, 18)
    }

    fun decorate(view: TextView, symbol: String, size: Int = 18, tint: Int = primary, badge: Boolean = false) {
        val extent = if (badge) size + 4 else size
        val icon = FinanceLineIcon(symbol, tint, badge).apply { setBounds(0, 0, dp(extent), dp(extent)) }
        view.setCompoundDrawablesRelative(icon, null, null, null)
        view.compoundDrawablePadding = dp(5)
    }
}

// Lightweight line icons drawn at the same scale as the Home navigation.
// Decorative only; the associated native text/button is the accessible label.
private class FinanceLineIcon(private val symbol: String, private val tint: Int, private val badge: Boolean = false) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeWidth = 1.55f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
        if (badge) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (tint and 0x00FFFFFF) or 0x24000000 }
            canvas.drawRoundRect(RectF(0f, 0f, 24f, 24f), 7f, 7f, fill)
            canvas.translate(3f, 3f)
            canvas.scale(.75f, .75f)
        }
        fun line(x: Float, y: Float, a: Float, b: Float) = canvas.drawLine(x,y,a,b,p)
        fun path(vararg xy: Float) {
            val path = Path()
            path.moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) path.lineTo(xy[i], xy[i+1])
            canvas.drawPath(path,p)
        }
        when (symbol) {
            "coins" -> {
                canvas.drawOval(RectF(4f,3f,20f,9f),p)
                line(4f,6f,4f,18f); line(20f,6f,20f,18f)
                for (y in listOf(6f,10f,14f)) canvas.drawArc(RectF(4f,y,20f,y+7f),0f,180f,false,p)
            }
            "wallet" -> {
                canvas.drawRoundRect(RectF(3f,5f,20f,20f),3f,3f,p)
                canvas.drawRoundRect(RectF(15f,10f,22f,16f),2f,2f,p)
                canvas.drawCircle(18f,13f,.6f,p)
            }
            "chart" -> {
                line(3f,21f,22f,21f)
                canvas.drawRect(4f,12f,8f,18f,p)
                canvas.drawRect(10f,8f,14f,18f,p)
                canvas.drawRect(16f,3f,20f,18f,p)
            }
            "attention" -> {
                canvas.drawCircle(12f,12f,9f,p); line(12f,6f,12f,13f)
                canvas.drawCircle(12f,17f,.7f,p)
            }
            "bank" -> {
                path(2f,9f,12f,3f,22f,9f,2f,9f)
                for (x in listOf(5f,12f,19f)) line(x,11f,x,18f)
                line(3f,19f,21f,19f); line(2f,22f,22f,22f)
            }
            "movement" -> {
                path(3f,7f,21f,7f,17f,3f); path(21f,7f,17f,11f)
                path(21f,17f,3f,17f,7f,13f); path(3f,17f,7f,21f)
            }
            "plus" -> { line(12f,5f,12f,19f); line(5f,12f,19f,12f) }
            "calendar" -> {
                canvas.drawRoundRect(RectF(3f,5f,21f,21f),2f,2f,p)
                line(7f,3f,7f,7f); line(17f,3f,17f,7f); line(3f,10f,21f,10f)
                line(8f,15f,12f,15f)
            }
            "faro" -> {
                path(8f,20f,10f,9f,14f,9f,16f,20f,8f,20f)
                path(8f,9f,8f,6f,12f,3f,16f,6f,16f,9f,8f,9f)
                line(12f,14f,12f,17f); line(2f,20f,22f,20f)
                line(3f,5f,6f,7f); line(18f,7f,21f,5f)
            }
            else -> path(9f,5f,16f,12f,9f,19f)
        }
        canvas.restore()
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// Decorative local lighthouse, not a financial indicator or a new destination.
private class FinanceLighthouseArt(private val tint: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var opacity = 255
    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 64f, bounds.height() / 40f)
        fun fill(alpha: Int) {
            p.color = tint
            p.alpha = alpha * opacity / 255
            p.style = Paint.Style.FILL
        }
        fun polygon(vararg xy: Float) {
            val path = Path().apply {
                moveTo(xy[0], xy[1])
                for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i+1])
                close()
            }
            canvas.drawPath(path, p)
        }
        fill(45); polygon(0f,2f,43f,10f,43f,15f,0f,26f)
        fill(95); polygon(8f,7f,43f,11f,43f,14f,8f,20f)
        fill(210); polygon(36f,36f,41f,16f,51f,16f,56f,36f)
        fill(250); canvas.drawRoundRect(RectF(39f,8f,53f,17f), 2f, 2f, p)
        fill(180); polygon(36f,8f,46f,2f,56f,8f)
        fill(110); canvas.drawRect(32f,36f,60f,38f,p)
        canvas.restore()
    }
    override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class FaroV5ProductFinanceD25Presentation(private val context: Context) {
    private val cfg = context.resources.configuration
    private val dark = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val style = FinanceProductStyle(context)
    private val ink = style.ink
    private val muted = style.muted
    private val accent = style.primary
    private val neutral = style.muted
    private val critical = style.critical
    private val stacked = cfg.fontScale >= 1.5f || cfg.screenWidthDp < 340
    private fun dp(n: Int) = (n * context.resources.displayMetrics.density + 0.5f).toInt()
    private fun text(value: String, size: Float = 14f, color: Int = ink, heading: Boolean = false) =
        TextView(context).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            includeFontPadding = false
            if (heading) {
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                isAccessibilityHeading = true
            }
            setPadding(0, dp(2), 0, dp(2))
        }
    fun note(value: String) = text(value, 13f, muted)

    private fun column() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun card(id: String) = column().apply {
        tag = id
        background = style.cardSurface()
        setPadding(dp(9), dp(if(stacked) 8 else 5), dp(9), dp(if(stacked) 8 else 5))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
    }

    fun action(value: String, onClick: () -> Unit) = Button(context).apply {
        text = value
        val symbol = when {
            value.contains("análisis", true) -> "chart"
            value.contains("Cuentas") -> "bank"
            value.contains("Movimientos") -> "movement"
            value.contains("Plan") || value.contains("obligaciones") -> "calendar"
            value == "Cargar movimiento" -> "plus"
            else -> null
        }
        style.button(this, symbol = symbol)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) }
    }

    fun actions(vararg buttons: Button) = LinearLayout(context).apply {
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        isBaselineAligned = false
        buttons.forEachIndexed { index, button ->
            if (stacked) addView(button) else addView(button,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (index > 0) marginStart = dp(4)
                    topMargin = dp(3)
                })
        }
    }

    // Compact DEV banner. The illustration is decorative; no financial data is implied.
    fun header(onNavigate: () -> Unit) = LinearLayout(context).apply {
        tag = "d25-header"
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(style.card, style.primaryContainer, style.elevatedEnd)).apply {
            cornerRadius = dp(13).toFloat()
        }
        setPadding(dp(8), dp(if(stacked) 6 else 2), dp(6), dp(if(stacked) 6 else 2))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
        val copy = column().apply {
            addView(text("Vista previa DEV", 13f, style.onPrimaryContainer, true).apply {
                tag = "d25-dev-badge"
                style.decorate(this, "faro", 16)
                background = style.shape(style.primaryContainer, Color.TRANSPARENT, 12)
                setPadding(dp(6), dp(2), dp(6), dp(2))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            addView(text("Datos sintéticos de desarrollo. No representan tu dinero.", if(stacked) 12f else 11f,
                ink).apply { tag = "d25-dev-disclosure" })
        }
        if (stacked) addView(copy) else addView(copy,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val go = rowAction("Ir a", "next", onNavigate).apply {
            textSize = 12f
            val art = FinanceLighthouseArt(accent).apply { setBounds(0, 0, dp(44), dp(34)) }
            setCompoundDrawablesRelative(null, null, art, null)
            compoundDrawablePadding = dp(4)
        }
        if (stacked) addView(go) else addView(go,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    // A lightweight text-and-icon row, with a full 48dp interactive target.
    fun rowAction(value: String, symbol: String, onClick: () -> Unit) = Button(context).apply {
        text = value
        style.button(this, symbol = symbol)
        background = RippleDrawable(ColorStateList.valueOf(
            (style.primary and 0x00FFFFFF) or 0x22000000),
            GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(8).toFloat() }, null)
        gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
        setPadding(dp(5), dp(4), dp(5), dp(4))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT)
        setOnClickListener { onClick() }
    }

    fun shortcutBar() = column().apply {
        tag = "d25-shortcuts"
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
    }

    private fun heading(value: String, symbol: String, size: Float = 15f) =
        text(value, size, ink, true).apply { style.decorate(this, symbol) }

    fun iconState(title: TextView?, symbol: String, state: D25IconState, size: Int = 18) {
        if (title == null) return
        style.decorate(title, symbol, size, style.iconColor(state), badge = true)
        title.contentDescription = "${title.text} · ${state.label}"
    }

    private fun balance(title: String, caption: String, id: String) = card(id).apply {
        background=style.cardSurface(featured = true)
        addView(heading(title, if (id == "d25-total") "coins" else "wallet", 14f).apply {
            tag = "$id-title"
            iconState(this, if (id == "d25-total") "coins" else "wallet", D25IconState.UNAVAILABLE)
        })
        addView(text("No disponible", if (stacked) 21f else 20f, neutral, true).apply {
            tag = "$id-value"
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        })
        addView(text(caption, 12f, muted).apply { tag = "$id-caption" })
    }

    fun balances() = LinearLayout(context).apply {
        tag = "d25-balances"
        orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        // Horizontal LinearLayout measures the natural tallest child first,
        // then remeasures MATCH_PARENT children to the common row height.
        isBaselineAligned = false
        val total = balance("Saldo total", "Todos los fondos", "d25-total")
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

    data class InventoryRow(val title: String, val amount: String?, val minor: Long?,
                            val open: (() -> Unit)? = null)
    data class InventoryCurrency(val code: String, val amount: String?, val rows: List<InventoryRow>, val donut: Boolean)

    fun showInventory(
        balances: LinearLayout, panel: LinearLayout, groups: List<InventoryCurrency>?,
        status: String = "Distribución del dinero: No disponible.",
        canInteract: () -> Boolean = { false },
    ) {
        val total = balances.findViewWithTag<TextView>("d25-total-value")
        total.text = when {
            groups == null -> "No disponible"
            groups.isEmpty() -> "Sin cuentas"
            else -> groups.joinToString("\n") { it.amount ?: "${it.code}: No disponible" }
        }
        iconState(balances.findViewWithTag<TextView>("d25-total-title"), "coins",
            if (groups != null && groups.isNotEmpty() && groups.all { it.amount != null })
                D25IconState.NORMAL else D25IconState.UNAVAILABLE)
        total.setTextColor(if (groups != null && groups.any { it.amount != null }) ink else neutral)
        total.textSize = if ((groups?.size ?: 0) > 1) 16f else if (stacked) 21f else 20f
        panel.removeAllViews()
        panel.addView(note(status).apply {
            tag = "m4b-status"
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        if (groups == null) return
        if (groups.isEmpty()) {
            panel.addView(note("Inventario vacío verificado.").apply { tag = "m4b-empty" })
            return
        }
        val detail = column()
        fun color(index: Int, count: Int): Int {
            val f = if (count <= 1) 0f else (index.toFloat() / (count - 1)) * .65f
            val base = style.primary
            val other = style.primaryContainer
            fun blend(a: Int, b: Int) = (a * (1f - f) + b * f).toInt()
            return Color.rgb(blend(Color.red(base), Color.red(other)),
                blend(Color.green(base), Color.green(other)), blend(Color.blue(base), Color.blue(other)))
        }
        fun display(group: InventoryCurrency) {
            detail.removeAllViews()
            detail.addView(text(group.amount ?: "${group.code} · Cobertura parcial", 14f, ink, true)
                .apply { tag = "m4b-distribution-total" })
            val composition = LinearLayout(context).apply {
                tag = "d25-inventory-layout"
                orientation = if (!stacked && cfg.screenWidthDp >= 360 && group.donut)
                    LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                isBaselineAligned = false
            }
            val accountRows = column()
            detail.addView(composition, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT))
            if (group.donut && group.rows.all { it.minor != null && it.minor >= 0L }) {
                val sum = group.rows.sumOf { checkNotNull(it.minor).toDouble() }
                if (sum > 0.0) {
                    val ring = object : View(context) {
                        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
                        override fun onDraw(canvas: Canvas) {
                            super.onDraw(canvas)
                            val stroke = dp(15).toFloat()
                            paint.style=Paint.Style.STROKE
                            paint.strokeWidth = stroke
                            val radius = (minOf(width, height) - stroke) / 2f - dp(4)
                            if (radius <= 0f) return
                            val cx = width / 2f
                            val cy = height / 2f
                            val rect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                            var angle = -90f
                            group.rows.forEachIndexed { i, row ->
                                val sweep = (checkNotNull(row.minor).toDouble() / sum * 360).toFloat()
                                paint.color = color(i, group.rows.size)
                                canvas.drawArc(rect, angle, sweep, false, paint)
                                angle += sweep
                            }
                            // Same canonical formatted total as the accessible text above.
                            // Do not shrink below a readable size or omit the external total.
                            val amount=group.amount
                            if(amount!=null) {
                                val space=2f*(radius-stroke/2f)-dp(8)
                                paint.style=Paint.Style.FILL
                                paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                                paint.textAlign=Paint.Align.CENTER
                                paint.textSize=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,12f,resources.displayMetrics)
                                if(paint.measureText(amount)>space) {
                                    paint.textSize=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,10f,resources.displayMetrics)
                                }
                                if(paint.measureText(amount)<=space && paint.textSize*3<space) {
                                    paint.color=ink
                                    canvas.drawText(amount,cx,cy-(paint.ascent()+paint.descent())/2f-dp(5),paint)
                                    paint.color=muted
                                    canvas.drawText("Total",cx,cy+paint.textSize,paint)
                                }
                                paint.textAlign=Paint.Align.LEFT
                                paint.style=Paint.Style.STROKE
                            }
                        }
                    }.apply { tag = "m4b-donut"; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
                    val sideBySide = composition.orientation == LinearLayout.HORIZONTAL
                    composition.addView(ring, LinearLayout.LayoutParams(
                        if (sideBySide) dp(116) else ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(if (sideBySide) 116 else if(stacked) 152 else 116)))
                }
            } else accountRows.addView(note("Distribución no disponible para esta moneda."))
            group.rows.forEachIndexed { index, row ->
                val label = "${row.title}\n${row.amount ?: "Saldo no disponible"}"
                val open = row.open
                val item: TextView = if (open != null && row.amount != null)
                    rowAction(label, "next") { if (canInteract()) open() }.apply {
                        setTextColor(ink)
                        setSingleLine(false)
                    } else text(label, 14f, ink)
                item.apply {
                    tag = "m4b-row"
                    // Preserve one native accessible row/action and the actual amount.
                    // Right-align the amount paragraph instead of truncating an account name.
                    val start=label.indexOf('\n')+1
                    text=android.text.SpannableString(label).apply {
                        setSpan(android.text.style.AlignmentSpan.Standard(android.text.Layout.Alignment.ALIGN_OPPOSITE),
                            start,length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(android.text.style.StyleSpan(Typeface.BOLD),start,length,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    textSize=if(stacked) 14f else 12.5f
                    includeFontPadding=false
                    setPadding(dp(3),dp(4),dp(3),dp(4))
                    val dot = if (group.donut) GradientDrawable().apply {
                        setColor(color(index, group.rows.size)); shape = GradientDrawable.OVAL
                        setBounds(0, 0, dp(10), dp(10))
                    } else null
                    val arrow = if (open != null && row.amount != null)
                        FinanceLineIcon("next", accent).apply { setBounds(0, 0, dp(18), dp(18)) }
                    else null
                    setCompoundDrawablesRelative(dot, null, arrow, null)
                    compoundDrawablePadding = dp(6)
                }
                accountRows.addView(item)
                if(index<group.rows.lastIndex) accountRows.addView(dashboardDivider())
            }
            if (composition.orientation == LinearLayout.HORIZONTAL && composition.childCount > 0)
                composition.addView(accountRows, LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
            else composition.addView(accountRows)
        }
        if (groups.size > 1) {
            panel.addView(note("Distribución por moneda"))
            val selectors = groups.map { group -> action(group.code) {
                if (canInteract()) display(group)
            }.apply { tag = "m4b-currency-${group.code}" } }
            if (stacked || selectors.size > 3) selectors.forEach { panel.addView(it) }
            else panel.addView(actions(*selectors.toTypedArray()))
        }
        panel.addView(detail)
        display(groups.first())
    }

    fun showDashboardFree(balances: LinearLayout, value: String?, dashboard: Boolean) {
        balances.findViewWithTag<TextView>("d25-free-value").apply {
            text=value ?: "No disponible"
            setTextColor(if(value==null) neutral else ink)
        }
        iconState(balances.findViewWithTag<TextView>("d25-free-title"), "wallet",
            if (value == null) D25IconState.UNAVAILABLE else D25IconState.NORMAL)
        balances.findViewWithTag<TextView>("d25-free-caption").text =
            if(dashboard) "Próximos 30 días · según compromisos registrados" else "Próximos 30 días"
    }

    private fun dashboardDivider() = View(context).apply {
        setBackgroundColor(style.outline)
        layoutParams=LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(1))
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun dashboardAttentionRow(value: String, state: D25IconState = D25IconState.NORMAL, symbol: String = "attention"): LinearLayout = column().apply {
        val title=value.substringBefore(" · ")
        val detail=value.substringAfter(" · ","")
        // The caller supplies the state from admitted typed facts, never from display text.
        addView(text(title,14f,ink,true).apply {
            tag="d25-dashboard-attention-row"
            iconState(this, symbol, state, 18)
            setPadding(dp(3),dp(5),dp(3),dp(2))
        })
        if(detail.isNotEmpty()) addView(note(
            (if (state == D25IconState.ATTENTION) "Atención preventiva · " else "") + detail
        ).apply { setPadding(dp(30),0,dp(3),dp(4)) })
        addView(dashboardDivider())
    }

    fun dashboardMovementRow(title: String, amount: String, subtitle: String, income: Boolean,
                             transfer: Boolean): LinearLayout = column().apply {
        val body=LinearLayout(context).apply {
            orientation=if(stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity=android.view.Gravity.CENTER_VERTICAL
            isBaselineAligned=false
        }
        val description=column().apply {
            addView(text(title,14f,ink,true).apply {
                tag="d25-dashboard-movement-title"
                style.decorate(this,"movement",18, badge = true)
            })
            addView(note(subtitle).apply { setPadding(dp(27),0,0,dp(3)) })
        }
        val amountView=text(amount,14f,if(income && !transfer)
            Color.parseColor(if(dark) "#80D9C2" else "#126B5A") else ink,true).apply {
            tag="d25-dashboard-movement-amount"
            gravity=if(stacked) android.view.Gravity.START else android.view.Gravity.END
        }
        if(stacked) {
            body.addView(description)
            body.addView(amountView)
        } else {
            body.addView(description,LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
            body.addView(amountView,LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart=dp(6) })
        }
        addView(body)
        addView(dashboardDivider())
    }

    /** Real owner points only. Gaps stay gaps; exact monetary values live in the text alternative. */
    fun showDaily(panel: LinearLayout, points: List<W.DailyPoint>, format: (Long) -> String, live: () -> Boolean) {
        panel.removeAllViews()
        if(points.isEmpty()) return
        val labels=listOf("Saldo","Libre","Compromisos")
        val layers=booleanArrayOf(true,false,false)
        var selected=points.indexOfFirst { it.balance.certainty==W.Certainty.REAL &&
            it.free.certainty==W.Certainty.COMMITTED }.takeIf { it>=0 } ?: 10.coerceAtMost(points.lastIndex)
        val detail=text("",13f,ink).apply { tag="d25-daily-detail"; accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val scale=text("",if(stacked) 13f else 11f,muted).apply { tag="d25-daily-scale" }
        fun values(point: W.DailyPoint)=listOf(point.balance,point.free,point.commitments)
        fun refresh() {
            val row=points[selected]
            val descriptions=values(row).mapIndexedNotNull { i,v ->
                if(!layers[i]) null else {
                    val certainty=when(v.certainty) {
                        W.Certainty.REAL -> if(selected<10) "reconstruido" else "real al corte"
                        W.Certainty.COMMITTED -> "según compromisos"
                        else -> "escenario estimado"
                    }
                    "${labels[i]}: ${v.minor?.let(format) ?: "No disponible"} · $certainty"
                }
            }
            detail.text=row.date.toString()+"\n"+descriptions.joinToString("\n")
            val all=points.flatMap { p -> values(p).mapIndexedNotNull { i,v -> v.minor.takeIf { layers[i] } } }
            scale.text=if(all.isEmpty()) "Escala no disponible" else "Escala: ${format(minOf(0L,all.minOrNull()!!))} — ${format(maxOf(0L,all.maxOrNull()!!))}"
        }
        val chart=object: View(context) {
            val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            val layerColors=intArrayOf(accent,
                Color.parseColor(if(dark) "#80D9C2" else "#126B5A"),
                Color.parseColor(if(dark) "#F5C66A" else "#8A5800"))
            val dash=DashPathEffect(floatArrayOf(dp(6).toFloat(),dp(4).toFloat()),0f)
            var plotLeft=0f
            var plotRight=1f
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val all=points.flatMap { p -> values(p).mapIndexedNotNull { i,v -> v.minor.takeIf { layers[i] } } }
                if(all.isEmpty()) return
                val min=minOf(0.0,all.minOrNull()!!.toDouble())
                val max=maxOf(0.0,all.maxOrNull()!!.toDouble())
                val span=(max-min).coerceAtLeast(1.0)
                paint.textSize=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,10f,resources.displayMetrics)
                val ticks=(0..4).map { i -> (max-span*i/4.0).toLong() }
                val tickWidth=ticks.maxOf { paint.measureText(format(it)) }
                val axisFits=tickWidth+dp(14)<width*.43f
                val left=if(axisFits) tickWidth+dp(10) else dp(8).toFloat()
                val right=(width-dp(8)).toFloat().coerceAtLeast(left+1)
                plotLeft=left;plotRight=right
                val top=paint.textSize+dp(15)
                val bottom=(height-paint.textSize-dp(8)).coerceAtLeast(top+1)
                fun x(i:Int)=left+(right-left)*i.toFloat()/points.lastIndex.coerceAtLeast(1)
                fun y(n:Long)=top+(bottom-top)*((max-n.toDouble())/span).toFloat()
                paint.style=Paint.Style.STROKE
                paint.strokeWidth=dp(1).toFloat()
                paint.color=style.outline
                for(i in 0..4) {
                    val yy=top+(bottom-top)*i/4f
                    paint.pathEffect=DashPathEffect(floatArrayOf(dp(2).toFloat(), dp(4).toFloat()),0f)
                    canvas.drawLine(left,yy,right,yy,paint)
                    paint.pathEffect=null
                    if(axisFits && (!stacked || i%2==0)) {
                        paint.style=Paint.Style.FILL;paint.color=style.muted
                        canvas.drawText(format(ticks[i]),dp(2).toFloat(),yy+paint.textSize*.3f,paint)
                        paint.style=Paint.Style.STROKE;paint.color=style.outline
                    }
                }
                canvas.drawLine(left,y(0),right,y(0),paint)
                for(k in layers.indices) {
                    if(!layers[k]) continue
                    paint.color=layerColors[k]
                    paint.strokeWidth=dp(2).toFloat()
                    paint.strokeCap=Paint.Cap.ROUND
                    for(i in 1..points.lastIndex) {
                        val a=values(points[i-1])[k]
                        val b=values(points[i])[k]
                        val av=a.minor ?: continue
                        val bv=b.minor ?: continue
                        val estimated=a.certainty==W.Certainty.ESTIMATED || b.certainty==W.Certainty.ESTIMATED
                        if(k==0 && !estimated) {
                            val area=Path().apply {
                                moveTo(x(i-1),y(0));lineTo(x(i-1),y(av));lineTo(x(i),y(bv))
                                lineTo(x(i),y(0));close()
                            }
                            paint.style=Paint.Style.FILL;paint.pathEffect=null
                            paint.shader=android.graphics.LinearGradient(0f,top,0f,bottom,
                                (accent and 0x00FFFFFF) or 0x48000000,accent and 0x00FFFFFF,
                                android.graphics.Shader.TileMode.CLAMP)
                            canvas.drawPath(area,paint)
                            paint.shader=null;paint.style=Paint.Style.STROKE
                        }
                        paint.pathEffect=if(estimated) dash else null
                        canvas.drawLine(x(i-1),y(av),x(i),y(bv),paint)
                    }
                    paint.pathEffect=null
                    paint.style=Paint.Style.FILL
                    values(points[selected])[k].minor?.let {
                        canvas.drawCircle(x(selected),y(it),dp(3).toFloat(),paint)
                        paint.color=style.ink
                        paint.style=Paint.Style.STROKE
                        paint.strokeWidth=dp(1).toFloat()
                        canvas.drawCircle(x(selected),y(it),dp(3).toFloat(),paint)
                    }
                    paint.style=Paint.Style.STROKE
                }
                paint.color=style.muted
                paint.strokeWidth=dp(1).toFloat()
                canvas.drawLine(x(selected),top,x(selected),bottom,paint)
                paint.style=Paint.Style.FILL
                val selectedLayer=layers.indices.firstOrNull { layers[it] && values(points[selected])[it].minor!=null }
                selectedLayer?.let { k ->
                    val label=format(checkNotNull(values(points[selected])[k].minor))
                    val w=paint.measureText(label)+dp(12)
                    if(w<=width-dp(4)) {
                        val l=(x(selected)-w/2).coerceIn(dp(2).toFloat(),width-w-dp(2))
                        val r=RectF(l,dp(2).toFloat(),l+w,top-dp(3))
                        paint.color=style.selectedChip
                        canvas.drawRoundRect(r,dp(6).toFloat(),dp(6).toFloat(),paint)
                        paint.color=style.selectedInk
                        canvas.drawText(label,l+dp(6),r.centerY()-(paint.ascent()+paint.descent())/2,paint)
                    }
                }
                paint.color=style.muted
                for(i in (if(stacked) listOf(0,points.lastIndex) else listOf(0,10,20,points.lastIndex)).distinct().filter { it<=points.lastIndex }) {
                    val date=points[i].date
                    val label="${date.dayOfMonth}/${date.monthValue}"
                    val xx=(x(i)-paint.measureText(label)/2).coerceIn(0f,(width-paint.measureText(label)).coerceAtLeast(0f))
                    canvas.drawText(label,xx,height-dp(5).toFloat(),paint)
                }
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if(!live()) return false
                when(event.actionMasked) {
                    MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP -> {
                        parent?.requestDisallowInterceptTouchEvent(event.actionMasked!=MotionEvent.ACTION_UP)
                        selected=((event.x-plotLeft)/(plotRight-plotLeft).coerceAtLeast(1f)*points.lastIndex).roundToInt().coerceIn(0,points.lastIndex)
                        refresh(); invalidate()
                        if(event.actionMasked==MotionEvent.ACTION_UP) performClick()
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> { parent?.requestDisallowInterceptTouchEvent(false);return true }
                }
                return false
            }
            override fun performClick(): Boolean { super.performClick();return true }
        }.apply {
            tag="d25-daily-chart"
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams=LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(if(stacked) 180 else 118))
        }
        val controls=LinearLayout(context).apply {
            orientation=if(stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        labels.forEachIndexed { i,label ->
            val chip=CheckBox(context).apply {
                textSize=12f
                minHeight=dp(48);minimumHeight=dp(48)
                buttonDrawable=null
                gravity=android.view.Gravity.CENTER
                setPadding(dp(4),dp(6),dp(4),dp(6))
                tag="d25-daily-layer-$i";isChecked=layers[i]
                contentDescription=label
                fun paintChip(checked:Boolean) {
                    text=if(checked) "✓ $label" else label
                    setTextColor(if(checked) style.selectedInk else ink)
                    background=style.chipSurface(checked, compact = !stacked)
                }
                paintChip(isChecked)
                setOnCheckedChangeListener { _,checked ->
                    if(live()){layers[i]=checked;paintChip(checked);refresh();chart.invalidate()}
                }
            }
            if(stacked) controls.addView(chip) else controls.addView(chip,LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,if(i==2) 1.65f else 1f).apply { if(i>0) marginStart=dp(4) })
        }
        panel.addView(controls)
        panel.addView(scale)
        panel.addView(chart)
        panel.addView(detail)
        val more=column().apply { tag="d25-daily-more"; visibility=View.GONE }
        more.addView(actions(action("Día anterior") {
            if(live()){selected=(selected-1).coerceAtLeast(0);refresh();chart.invalidate()}
        },action("Día siguiente") {
            if(live()){selected=(selected+1).coerceAtMost(points.lastIndex);refresh();chart.invalidate()}
        }))
        more.addView(text("Historial reconstruido al corte. Futuro condicionado; sin interpolar faltantes.",if(stacked) 13f else 11f,muted))
        panel.addView(more)
        refresh()
    }

    fun evolution(onAnnual: () -> Unit) = card("d25-evolution").apply {
        val title = heading("Evolución", "chart").apply {
            tag = "d25-evolution-title"
            iconState(this, "chart", D25IconState.UNAVAILABLE)
        }
        val horizon = text("30 días · 10 pasados / 20 futuros", 11f, muted)
        addView(LinearLayout(context).apply {
            orientation = if (stacked || cfg.screenWidthDp < 400) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            if (orientation == LinearLayout.VERTICAL) {
                addView(title)
                addView(horizon)
            } else {
                addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(horizon)
            }
        })
        // Real layer selectors require a daily source. These are explicitly
        // unavailable labels, not enabled controls or synthetic plotted values.
        addView(LinearLayout(context).apply {
            tag = "d25-layer-labels"
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            isBaselineAligned = false
            listOf("Saldo", "Libre", "Compromisos").forEachIndexed { i, name ->
                val chip = text(name, 12f, muted).apply {
                    gravity = android.view.Gravity.CENTER
                    background = style.shape(style.low, style.outline, 16)
                    setPadding(dp(6), dp(5), dp(6), dp(5))
                    contentDescription = "$name: no disponible"
                }
                if (stacked) addView(chip, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
                else addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, if(i==2) 1.65f else 1f).apply {
                    if (i > 0) marginStart = dp(4)
                })
            }
        })
        addView(LinearLayout(context).apply {
            tag = "d25-daily-unavailable"
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(4))
            minimumHeight = dp(65)
            val unavailable = text("Serie diaria no disponible", 13f, neutral)
            val link = rowAction("Por cuenta", "chart", onAnnual)
            if (stacked) {
                addView(unavailable)
                addView(link)
            } else {
                addView(unavailable, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(link, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        })
    }

    // The only live call uses the unknown default; a critical sample is rendered
    // in isolation by the test, never mounted as live owner information.
    fun attention(criticalSample: Boolean = false, onAll: (() -> Unit)? = null) = card("d25-attention").apply {
        if (onAll != null) addView(sectionHeader("Atención", "d25-attention", "attention", "Ver todas", onAll))
        else addView(heading("Atención", "attention").apply {
            tag = "d25-attention-title"
            iconState(this, "attention", D25IconState.UNAVAILABLE)
        })
        if (criticalSample) {
            addView(text("Crítica · ejemplo sintético de prueba", 16f, critical, true)
                .apply { tag = "d25-attention-state" })
        } else {
            addView(text("Estado global: No disponible", 14f, neutral)
                .apply { tag = "d25-attention-state" })
            // Unknown is not an alert or a claim that everything is fine.
        }
    }

    // A local presentation of the already admitted selected account. No
    // reference to the owner, no stored model and no independent lifetime.
    fun selectedAccountPanel() = card("m4a-selected-account").apply {
        background = style.shape(style.card, Color.TRANSPARENT, 8)
        setPadding(dp(3), dp(4), dp(3), dp(4))
        addView(heading("Cuenta seleccionada", "wallet", 14f).apply { tag = "m4a-account-title" })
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

    // Only the active local page is displayed; the link does not read another owner.
    private fun sectionHeader(title: String, id: String, symbol: String, linkLabel: String,
                              onClick: () -> Unit): LinearLayout {
        val titleView = heading(title, symbol).apply {
            tag = "$id-title"
            iconState(this, symbol, D25IconState.UNAVAILABLE)
        }
        val link = rowAction(linkLabel, "next", onClick).apply {
            tag = "$id-link"
            textSize = 12f
            gravity = android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL
            val arrow = FinanceLineIcon("next", accent).apply { setBounds(0, 0, dp(16), dp(16)) }
            setCompoundDrawablesRelative(null, null, arrow, null)
            compoundDrawablePadding = dp(4)
        }
        return LinearLayout(context).apply {
            orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            if (stacked) {
                addView(titleView)
                addView(link)
            } else {
                addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(link, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    fun summarySection(title: String, id: String, description: String,
                       linkLabel: String, onClick: () -> Unit) = card(id).apply {
        val symbol = if (id == "d25-accounts") "bank" else "movement"
        addView(sectionHeader(title, id, symbol, linkLabel, onClick))
        addView(note(description))
    }

    fun section(title: String, id: String) = card(id).apply {
        val symbol = when (id) {
            "d25-accounts", "d25-account-detail" -> "bank"
            "d25-movements", "d25-movement-detail" -> "movement"
            "d25-plan" -> "calendar"
            "d25-analysis" -> "chart"
            else -> "next"
        }
        addView(heading(title, symbol))
    }
}
