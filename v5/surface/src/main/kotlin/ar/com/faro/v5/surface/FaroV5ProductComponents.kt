package ar.com.faro.v5.surface

import androidx.compose.foundation.BorderStroke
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
            .border(FaroV5ProductGeometry.delicateStrokeDp.dp, border, shape)
            .padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
        content = content,
    )
}

@Composable
fun FaroV5ProductSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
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
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minWidth = FaroV5Minimums.interactiveTarget,
            minHeight = FaroV5Minimums.interactiveTarget,
        ),
        enabled = enabled,
    ) { Text(label) }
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
