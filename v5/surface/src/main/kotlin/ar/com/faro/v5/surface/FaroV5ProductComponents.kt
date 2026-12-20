package ar.com.faro.v5.surface

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * ProductFirst Compose primitives. Callers supply real content and actions;
 * they do not read owners, invent state, navigate or execute operations.
 * These primitives are not mounted until the consuming module is authorized.
 */
@Composable
fun FaroV5ProductCard(
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = FaroV5ProductCard(modifier, featured, dense = false, content = content)

/** Opt-in dense card. Existing callers preserve the certified default. */
@Composable
fun FaroV5ProductCard(
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    dense: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = LocalFaroV5ProductDarkTheme.current
    val product = LocalFaroV5ProductVisual.current
    val shape = RoundedCornerShape(FaroV5Corner.card)
    val palette = FaroV5ProductPalette
    val colors = MaterialTheme.colorScheme
    val start = if (product) Color(palette.card.resolve(dark)) else colors.surface
    val end = if (product) Color((if (featured) palette.elevatedEnd else palette.cardEnd).resolve(dark)) else start
    val border = if (product) Color((if (featured) palette.featuredOutline else palette.outline).resolve(dark)) else colors.outlineVariant
    Column(
        modifier = modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(start, end)))
            .border((if (dense && product) FaroV5ProductGeometry.standardStrokeDp else FaroV5ProductGeometry.delicateStrokeDp).dp, border, shape)
            .padding(if (dense) FaroV5Spacing.small else FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(if (dense) FaroV5Spacing.compact else FaroV5Spacing.small),
        content = content,
    )
}

@Composable
fun FaroV5ProductSectionTitle(title: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    Text(
        text = title,
        modifier = modifier.semantics { heading() },
        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
fun FaroV5ProductAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val dark = LocalFaroV5ProductDarkTheme.current
    val palette = FaroV5ProductPalette
    val product = LocalFaroV5ProductVisual.current
    val scheme = MaterialTheme.colorScheme
    val fill = if (product) Color((if (primary) palette.primaryContainer else palette.low).resolve(dark))
        else if (primary) scheme.primaryContainer else scheme.surface
    val ink = if (primary) scheme.onPrimaryContainer else scheme.primary
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minWidth = FaroV5Minimums.interactiveTarget,
            minHeight = FaroV5Minimums.interactiveTarget,
        ),
        enabled = enabled,
        shape = RoundedCornerShape(FaroV5ProductGeometry.buttonRadiusDp.dp),
        colors = ButtonDefaults.buttonColors(containerColor = fill, contentColor = ink),
        border = BorderStroke(
            FaroV5ProductGeometry.standardStrokeDp.dp,
            if (product) Color(palette.outline.resolve(dark)) else scheme.outlineVariant,
        ),
    ) { Text(label) }
}

@Composable
fun FaroV5ProductDetailLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minWidth = FaroV5Minimums.interactiveTarget,
            minHeight = FaroV5Minimums.interactiveTarget,
        ),
        enabled = enabled,
        contentPadding = if (compact) PaddingValues(horizontal = FaroV5Spacing.compact, vertical = FaroV5Spacing.small)
            else ButtonDefaults.TextButtonContentPadding,
    ) { Text(label) }
}

/** Decorative identity/priority badge; the adjacent label carries meaning. */
@Composable
fun FaroV5ProductIconBadge(
    modifier: Modifier = Modifier,
    tone: FaroV5ProductIndicatorTone? = null,
    icon: @Composable (Color) -> Unit,
) {
    val product = LocalFaroV5ProductVisual.current
    val dark = LocalFaroV5ProductDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val tint = if (product && tone != null) Color(tone.color(dark)) else scheme.primary
    val fill = if (tone == null || tone == FaroV5ProductIndicatorTone.NEUTRAL) scheme.primaryContainer
        else tint.copy(alpha = 0.14f)
    Box(
        modifier.size(FaroV5Spacing.hero).clip(RoundedCornerShape(FaroV5Corner.control)).background(fill),
        contentAlignment = Alignment.Center,
    ) { icon(tint) }
}

/** A visible text label is required; tone never encodes meaning by itself. */
@Composable
fun FaroV5ProductStatusLabel(
    label: String,
    tone: FaroV5ProductIndicatorTone,
    modifier: Modifier = Modifier,
    icon: @Composable ((Color) -> Unit)? = null,
) {
    val product = LocalFaroV5ProductVisual.current
    val dark = LocalFaroV5ProductDarkTheme.current
    val color = if (product) Color(tone.color(dark)) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.invoke(color)
        Text(text = label, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** Shared, accessible ProductFirst local tabs. At large font or narrow width they reflow. */
@Composable
fun FaroV5ProductTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "product-tab",
) {
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val stack = LocalDensity.current.fontScale >= 1.5f || maxWidth < 300.dp
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                labels.forEachIndexed { index, label ->
                    FaroV5ProductTab(label, index == selectedIndex, { onSelect(index) },
                        Modifier.fillMaxWidth().testTag("$tagPrefix-$index"))
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                labels.forEachIndexed { index, label ->
                    FaroV5ProductTab(label, index == selectedIndex, { onSelect(index) },
                        Modifier.weight(1f).testTag("$tagPrefix-$index"))
                }
            }
        }
    }
}

@Composable
private fun FaroV5ProductTab(
    label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier,
) {
    val product = LocalFaroV5ProductVisual.current
    val dark = LocalFaroV5ProductDarkTheme.current
    val palette = FaroV5ProductPalette
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(FaroV5ProductGeometry.chipRadiusDp.dp)
    val fill = if (product) Color((if (selected) palette.selectedChip else palette.low).resolve(dark))
        else if (selected) scheme.primaryContainer else scheme.surface
    val ink = if (product && selected) Color(palette.selectedInk.resolve(dark))
        else if (selected) scheme.onPrimaryContainer else scheme.onSurface
    val outline = if (product) Color(palette.outline.resolve(dark)) else scheme.outlineVariant
    Box(
        modifier = modifier.heightIn(min = FaroV5Minimums.interactiveTarget)
            .clip(shape).background(fill).border(FaroV5ProductGeometry.delicateStrokeDp.dp, outline, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = FaroV5Spacing.compact, vertical = FaroV5Spacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Decorative ring paired with caller's visible text. Null/invalid is not zero. */
@Composable
fun FaroV5ProductRing(
    proportion: Float?,
    modifier: Modifier = Modifier,
) {
    val product = LocalFaroV5ProductVisual.current
    val dark = LocalFaroV5ProductDarkTheme.current
    val scheme = MaterialTheme.colorScheme
    val track = if (product) Color(FaroV5ProductPalette.outline.resolve(dark)) else scheme.outlineVariant
    val accent = scheme.primary
    val known = proportion?.takeIf { it.isFinite() && it in 0f..1f }
    Canvas(modifier.size(54.dp)) {
        val stroke = 5.dp.toPx()
        val diameter = size.minDimension - stroke
        val start = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
        val extent = Size(diameter, diameter)
        drawArc(track, -90f, 360f, false, start, extent, style = Stroke(stroke))
        if (known != null && known > 0f) {
            drawArc(accent, -90f, known * 360f, false, start, extent,
                style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
