package ar.com.faro.v5.surface

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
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
import android.widget.Button
import android.widget.TextView

/** Native adapter for the shared ProductFirst visual system. No business states. */
open class FaroV5ProductNativeStyle(context: Context) {
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val page = FaroV5ProductPalette.page.resolve(dark)
    val pageEnd = FaroV5ProductPalette.pageEnd.resolve(dark)
    val ink = FaroV5ProductPalette.ink.resolve(dark)
    val muted = FaroV5ProductPalette.muted.resolve(dark)
    val card = FaroV5ProductPalette.card.resolve(dark)
    val cardEnd = FaroV5ProductPalette.cardEnd.resolve(dark)
    val elevatedEnd = FaroV5ProductPalette.elevatedEnd.resolve(dark)
    val low = FaroV5ProductPalette.low.resolve(dark)
    val primary = FaroV5ProductPalette.primary.resolve(dark)
    val primaryContainer = FaroV5ProductPalette.primaryContainer.resolve(dark)
    val onPrimaryContainer = FaroV5ProductPalette.onPrimaryContainer.resolve(dark)
    val outline = FaroV5ProductPalette.outline.resolve(dark)
    private val featuredOutline = FaroV5ProductPalette.featuredOutline.resolve(dark)
    val selectedChip = FaroV5ProductPalette.selectedChip.resolve(dark)
    val selectedInk = FaroV5ProductPalette.selectedInk.resolve(dark)
    val critical = FaroV5ProductPalette.critical.resolve(dark)
    val attention = FaroV5ProductPalette.attention.resolve(dark)
    val unavailable = FaroV5ProductPalette.unavailable.resolve(dark)
    private val density = context.resources.displayMetrics.density
    fun dp(n: Int) = (n * density + 0.5f).toInt()

    fun shape(fill: Int, border: Int = outline, radius: Int = FaroV5ProductGeometry.shapeRadiusDp, strokeDp: Float = FaroV5ProductGeometry.standardStrokeDp) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            setStroke((density * strokeDp + .5f).toInt().coerceAtLeast(1), border)
        }

    // Shared premium surface treatments; no state/authority dependency.
    fun pageSurface() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(page, pageEnd))

    fun cardSurface(featured: Boolean = false) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(card, if (featured) elevatedEnd else cardEnd)).apply {
            cornerRadius = dp(FaroV5ProductGeometry.cardRadiusDp).toFloat()
            setStroke((density * FaroV5ProductGeometry.delicateStrokeDp + .5f).toInt().coerceAtLeast(1), if (featured) featuredOutline else outline)
        }

    fun chipSurface(checked: Boolean, compact: Boolean = false): Drawable {
        val chip = if (checked) shape(selectedChip, primary, FaroV5ProductGeometry.chipRadiusDp, FaroV5ProductGeometry.delicateStrokeDp) else shape(low, outline, FaroV5ProductGeometry.chipRadiusDp, FaroV5ProductGeometry.delicateStrokeDp)
        // The visible pill is smaller than the native 48dp checkbox hit target.
        return if (compact) InsetDrawable(chip, 0, dp(FaroV5ProductGeometry.chipInsetDp), 0, dp(FaroV5ProductGeometry.chipInsetDp)) else chip
    }

    fun button(view: Button, primaryAction: Boolean = false, symbol: String? = null) {
        val active = if (primaryAction) primaryContainer else low
        val disabled = shape(low, outline, FaroV5ProductGeometry.buttonRadiusDp)
        val normal = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(active, if (primaryAction) elevatedEnd else cardEnd)).apply {
            cornerRadius = dp(FaroV5ProductGeometry.buttonRadiusDp).toFloat()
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
        view.minHeight = dp(FaroV5ProductGeometry.targetDp)
        view.minimumHeight = dp(FaroV5ProductGeometry.targetDp)
        view.minWidth = dp(FaroV5ProductGeometry.targetDp)
        view.minimumWidth = dp(FaroV5ProductGeometry.targetDp)
        view.isAllCaps = false
        view.textSize = FaroV5ProductGeometry.buttonTextSp
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        view.setTextColor(ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(muted, if (primaryAction) onPrimaryContainer else primary)))
        view.setPadding(dp(8), dp(5), dp(8), dp(5))
        view.gravity = android.view.Gravity.CENTER
        if (symbol != null) decorate(view, symbol, FaroV5ProductGeometry.iconDp)
    }

    fun decorate(view: TextView, symbol: String, size: Int = FaroV5ProductGeometry.iconDp, tint: Int = primary, badge: Boolean = false) {
        val extent = if (badge) size + FaroV5ProductGeometry.badgeExtraDp else size
        val icon = FaroV5ProductLineIcon(symbol, tint, badge).apply { setBounds(0, 0, dp(extent), dp(extent)) }
        view.setCompoundDrawablesRelative(icon, null, null, null)
        view.compoundDrawablePadding = dp(FaroV5ProductGeometry.iconGapDp)
    }
}

// Lightweight line icons drawn at the same scale as the Home navigation.
// Decorative only; the associated native text/button is the accessible label.
class FaroV5ProductLineIcon(private val symbol: String, private val tint: Int, private val badge: Boolean = false) : Drawable() {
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

