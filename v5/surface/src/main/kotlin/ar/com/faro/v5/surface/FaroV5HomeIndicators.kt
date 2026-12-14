package ar.com.faro.v5.surface

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.path
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onStart

/**
 * S3 Inicio: four user-approved indicators. The owner supplies real counts.
 * A missing/failed read is UNKNOWN, never a fabricated zero.
 */
enum class FaroV5HomeIndicator(
    val label: String,
    val destination: FaroV5ShellDestination,
) {
    PENDIENTES("Pendientes", FaroV5ShellDestination.ASUNTOS),
    AVISOS("Avisos", FaroV5ShellDestination.AVISOS),
    ACTIVIDAD_RECIENTE("Actividad reciente", FaroV5ShellDestination.ACTIVIDAD),
    GUARDADOS("Guardados", FaroV5ShellDestination.GUARDADOS),
}

data class FaroV5HomeCount(
    val count: Int,
    val asOfEpochMillis: Long,
    val canonicalSource: String,
) {
    init {
        require(count >= 0)
        require(asOfEpochMillis >= 0)
        require(canonicalSource.isNotBlank())
    }
}

/** Read-only adapter for N-022 home.read. No new operation or source of truth. */
interface FaroV5HomeReadPort {
    suspend fun readIndicators(): Map<FaroV5HomeIndicator, FaroV5HomeCount>

    /**
     * Canonical owner generation/ACL changes must invalidate already rendered
     * counters; the empty compatibility default does not provide that guarantee.
     */
    val invalidations: Flow<Unit> get() = emptyFlow()
}

internal fun faroV5HomeCountText(count: FaroV5HomeCount?): String =
    count?.count?.toString() ?: "No disponible"

/** Spoken label is explicit: a missing owner must not be announced as zero. */
internal fun faroV5HomeIndicatorAnnouncement(
    indicator: FaroV5HomeIndicator,
    count: FaroV5HomeCount?,
): String = "${indicator.label}: ${faroV5HomeCountText(count)}"

@Composable
internal fun FaroV5HomeScreen(
    readPort: FaroV5HomeReadPort?,
    onNavigate: (FaroV5ShellDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val counts by produceState<Map<FaroV5HomeIndicator, FaroV5HomeCount>?>(
        initialValue = null,
        key1 = readPort,
    ) {
        if (readPort == null) {
            value = null
        } else {
            // Identity alone cannot reflect revocation while the port lives.
            // Fail closed on an owner-emitted invalidation before reading again.
            readPort.invalidations.onStart { emit(Unit) }.collectLatest {
                value = null
                value = try {
                    withContext(Dispatchers.IO) { readPort.readIndicators() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    if (LocalFaroV5ProductVisual.current) {
        FaroV5ProductHome(counts, onNavigate, modifier)
        return
    }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(FaroV5Spacing.large),
    ) {
        Text(
            "Inicio",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        FaroV5RadarPanel(inChat = false)
        FaroV5DevRecipeReceiptPeek(FaroV5ShellDestination.INICIO)
        FaroV5HomeIndicator.entries.forEach { indicator ->
            val value = faroV5HomeCountText(counts?.get(indicator))
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { onNavigate(indicator.destination) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = faroV5HomeIndicatorAnnouncement(
                            indicator, counts?.get(indicator)
                        )
                    }
                    .padding(vertical = FaroV5Spacing.medium),
            ) {
                Text(indicator.label, style = MaterialTheme.typography.titleMedium)
                Text(value, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** ProductFirst Inicio: visual composition only; canonical routes and read states are unchanged. */
@Composable
private fun FaroV5ProductHome(
    counts: Map<FaroV5HomeIndicator, FaroV5HomeCount>?,
    onNavigate: (FaroV5ShellDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val standard = LocalDensity.current.fontScale <= 1.2f &&
        LocalConfiguration.current.screenWidthDp >= 345
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp).testTag("home-product"),
        verticalArrangement = Arrangement.spacedBy(if (standard) 4.dp else 8.dp),
    ) {
        FaroV5HomeHero(onNavigate)
        FaroV5HomeTiles(
            listOf(
                FaroV5HomeTile("cocina", "Cocina", HomeKitchenIcon, null),
                FaroV5HomeTile("finance", "Finanzas", HomeChartIcon, FaroV5ShellDestination.FINANZAS),
                FaroV5HomeTile("tasks", "Tareas", Icons.Default.List, FaroV5ShellDestination.ASUNTOS),
                FaroV5HomeTile("plan", "Planificar", Icons.Default.DateRange, null),
            ), onNavigate,
        )
        Column(verticalArrangement = Arrangement.spacedBy(if (standard) 2.dp else 3.dp)) {
            FaroV5RadarPanel(inChat = false,
                homeHeading = { FaroV5HomeSection("Prioridades", HomeTargetIcon) })
        }
        FaroV5DevRecipeReceiptPeek(FaroV5ShellDestination.INICIO)
        val incomplete = counts == null || FaroV5HomeIndicator.entries.any { counts[it] == null }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FaroV5HomeSection("Panorama", HomeChartIcon, if (incomplete) "Panorama incompleto" else null)
            FaroV5HomeFinancialOverview(onNavigate)
            FaroV5HomeTiles(
                listOf(
                    FaroV5HomeTile("kitchen-summary", "Cocina", HomeKitchenIcon, null),
                    FaroV5HomeTile("shopping-summary", "Compras", Icons.Default.ShoppingCart, FaroV5ShellDestination.SMART_COMPRA),
                    FaroV5HomeTile("agenda-summary", "Agenda", Icons.Default.DateRange, null),
                ), onNavigate, summary = true,
            )
        }
        val activity = FaroV5HomeIndicator.ACTIVIDAD_RECIENTE
        Column(verticalArrangement = Arrangement.spacedBy(if (standard) 0.dp else 5.dp)) {
            if (!standard) FaroV5HomeSection("Actividad reciente", HomeClockIcon)
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.outlinedCardColors(containerColor = faroV5HomeCardTone()),
                shape = RoundedCornerShape(13.dp),
            ) {
                FaroV5ProductHomeCount(activity, counts?.get(activity), onNavigate,
                    modifier = Modifier.testTag("home-activity"), showActivityLabel = standard)
            }
        }
        // Keep every original indicator and route, but secondary to the approved overview.
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = faroV5HomeCardTone()),
        ) {
            FaroV5HomeIndicator.entries.filterNot { it == activity }.forEach { indicator ->
                FaroV5ProductHomeCount(indicator, counts?.get(indicator), onNavigate)
            }
        }
    }
}

@Composable
internal fun faroV5HomeCardTone(): Color = lerp(
    MaterialTheme.colorScheme.surfaceContainerLow,
    MaterialTheme.colorScheme.primaryContainer, .42f,
)

@Composable
private fun FaroV5HomeSection(label: String, icon: ImageVector, status: String? = null) {
    val largeText = LocalDensity.current.fontScale > 1.2f
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp))
            Text(label, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() })
            if (!largeText && status != null) Text(status, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (largeText && status != null) Text(status, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FaroV5HomeHero(onNavigate: (FaroV5ShellDestination) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val standard = LocalDensity.current.fontScale <= 1.2f
    Column(Modifier.fillMaxWidth().testTag("home-chat-hero"),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = if (standard) 54.dp else 58.dp).clip(RoundedCornerShape(14.dp))) {
            if (standard) FaroV5HomeLighthouse(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(start = 3.dp, end = if (standard) 105.dp else 3.dp,
                top = 3.dp, bottom = 4.dp)) {
                Text("Hola", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                Text("¿En qué querés trabajar hoy?", style = MaterialTheme.typography.bodyMedium)
            }
        }
        OutlinedButton(
            onClick = { onNavigate(FaroV5ShellDestination.CHAT) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home-chat-cta"),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, colors.primary),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                containerColor = faroV5HomeCardTone(), contentColor = colors.onSurface),
        ) {
            Icon(ProductChatIcon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("Preguntale a FARO", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall)
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = colors.primary)
        }
    }
}

/** Landscape integrated with the greeting. Local vector gradients, no authority or asset dependency. */
@Composable
private fun FaroV5HomeLighthouse(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val accent = if (dark) Color(0xFFB278FF) else Color(0xFF8851D4)
    val glow = if (dark) Color(0xFFDBB5FF) else Color(0xFFE9D7FF)
    val coast = if (dark) Color(0xFF382052) else Color(0xFFB9A2E4)
    val foreground = if (dark) Color(0xFF20142E) else Color(0xFF9C7DD9)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        fun hill(start: Float, ridge: Float, base: Float, tone: Color) {
            val shape = Path().apply {
                moveTo(w * start, h)
                cubicTo(w * .52f, h * base, w * .64f, h * ridge, w * .73f, h * base)
                cubicTo(w * .84f, h * .99f, w * .92f, h * ridge, w, h * .64f)
                lineTo(w, h); close()
            }
            drawPath(shape, brush = Brush.horizontalGradient(
                listOf(Color.Transparent, tone.copy(alpha = .26f), tone), startX = w * start, endX = w))
        }
        drawRect(brush = Brush.radialGradient(
            listOf(accent.copy(alpha = if (dark) .45f else .24f), Color.Transparent),
            center = Offset(w * .86f, h * .40f), radius = w * .39f))
        hill(.35f, .24f, .75f, coast.copy(alpha = .55f))
        hill(.42f, .53f, .88f, coast)
        val light = Offset(w * .855f, h * .27f)
        drawPath(Path().apply {
            moveTo(light.x, light.y); lineTo(w * .34f, h * .02f)
            lineTo(w * .34f, h * .63f); close()
        }, brush = Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = .18f), glow.copy(alpha = .92f)),
            startX = w * .34f, endX = light.x))
        val tower = Path().apply {
            moveTo(w * .81f, h * .86f); lineTo(w * .833f, h * .35f)
            lineTo(w * .877f, h * .35f); lineTo(w * .903f, h * .86f); close()
        }
        drawPath(tower, brush = Brush.horizontalGradient(listOf(glow, accent, foreground),
            startX = w * .81f, endX = w * .903f))
        drawRect(foreground, Offset(w * .825f, h * .20f), Size(w * .060f, h * .15f))
        drawRect(glow, Offset(w * .831f, h * .22f), Size(w * .048f, h * .10f))
        drawLine(foreground, Offset(w * .855f, h * .21f), Offset(w * .855f, h * .34f), 1.dp.toPx())
        drawPath(Path().apply {
            moveTo(w * .817f, h * .20f); lineTo(w * .855f, h * .08f)
            lineTo(w * .893f, h * .20f); close()
        }, brush = Brush.horizontalGradient(listOf(accent, foreground), startX = w * .817f, endX = w * .893f))
        drawRect(foreground.copy(alpha = .8f), Offset(w * .852f, h * .48f), Size(w * .012f, h * .10f))
        drawRect(foreground.copy(alpha = .8f), Offset(w * .851f, h * .72f), Size(w * .017f, h * .14f))
        drawCircle(brush = Brush.radialGradient(listOf(glow.copy(alpha = .9f), Color.Transparent),
            center = light, radius = h * .22f), radius = h * .22f, center = light)
        hill(.48f, .78f, .96f, foreground)
        if (dark) listOf(.47f to .17f, .59f to .32f, .69f to .08f, .94f to .20f, .97f to .43f).forEach { (x,y) ->
            drawCircle(glow.copy(alpha = .65f), .8.dp.toPx(), Offset(w*x,h*y))
        }
    }
}

private val HomeKitchenIcon = ImageVector.Builder("Cocina",24.dp,24.dp,24f,24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(11f,3f); lineTo(13f,3f); lineTo(13f,5f)
        curveTo(18f,5.7f,21f,9f,21f,15f); lineTo(23f,15f); lineTo(23f,17f)
        lineTo(1f,17f); lineTo(1f,15f); lineTo(3f,15f)
        curveTo(3f,9f,6f,5.7f,11f,5f); close()
        moveTo(5f,15f); lineTo(19f,15f); curveTo(19f,10.5f,16f,7f,12f,7f)
        curveTo(8f,7f,5f,10.5f,5f,15f); close()
        moveTo(3f,19f); lineTo(21f,19f); lineTo(21f,21f); lineTo(3f,21f); close()
    }
}.build()

private val HomeChartIcon = ImageVector.Builder("Panorama",24.dp,24.dp,24f,24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(2f,12f); lineTo(7f,12f); lineTo(7f,22f); lineTo(2f,22f); close()
        moveTo(4f,14f); lineTo(5f,14f); lineTo(5f,20f); lineTo(4f,20f); close()
        moveTo(9.5f,7f); lineTo(14.5f,7f); lineTo(14.5f,22f); lineTo(9.5f,22f); close()
        moveTo(11.5f,9f); lineTo(12.5f,9f); lineTo(12.5f,20f); lineTo(11.5f,20f); close()
        moveTo(17f,2f); lineTo(22f,2f); lineTo(22f,22f); lineTo(17f,22f); close()
        moveTo(19f,4f); lineTo(20f,4f); lineTo(20f,20f); lineTo(19f,20f); close()
    }
}.build()

private val HomeTargetIcon = ImageVector.Builder("Prioridades",24.dp,24.dp,24f,24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(12f,2f); curveTo(17.5f,2f,22f,6.5f,22f,12f); curveTo(22f,17.5f,17.5f,22f,12f,22f)
        curveTo(6.5f,22f,2f,17.5f,2f,12f); curveTo(2f,6.5f,6.5f,2f,12f,2f); close()
        moveTo(12f,4f); curveTo(7.6f,4f,4f,7.6f,4f,12f); curveTo(4f,16.4f,7.6f,20f,12f,20f)
        curveTo(16.4f,20f,20f,16.4f,20f,12f); curveTo(20f,7.6f,16.4f,4f,12f,4f); close()
        moveTo(12f,7f); curveTo(14.8f,7f,17f,9.2f,17f,12f); curveTo(17f,14.8f,14.8f,17f,12f,17f)
        curveTo(9.2f,17f,7f,14.8f,7f,12f); curveTo(7f,9.2f,9.2f,7f,12f,7f); close()
        moveTo(12f,9f); curveTo(10.3f,9f,9f,10.3f,9f,12f); curveTo(9f,13.7f,10.3f,15f,12f,15f)
        curveTo(13.7f,15f,15f,13.7f,15f,12f); curveTo(15f,10.3f,13.7f,9f,12f,9f); close()
    }
}.build()

private val HomeClockIcon = ImageVector.Builder("Actividad",24.dp,24.dp,24f,24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(12f,2f); curveTo(17.5f,2f,22f,6.5f,22f,12f); curveTo(22f,17.5f,17.5f,22f,12f,22f)
        curveTo(6.5f,22f,2f,17.5f,2f,12f); curveTo(2f,6.5f,6.5f,2f,12f,2f); close()
        moveTo(12f,4f); curveTo(7.6f,4f,4f,7.6f,4f,12f); curveTo(4f,16.4f,7.6f,20f,12f,20f)
        curveTo(16.4f,20f,20f,16.4f,20f,12f); curveTo(20f,7.6f,16.4f,4f,12f,4f); close()
        moveTo(11f,6f); lineTo(13f,6f); lineTo(13f,11f); lineTo(17f,14f)
        lineTo(15.8f,15.6f); lineTo(11f,12.5f); close()
    }
}.build()

private data class FaroV5HomeTile(
    val key: String, val label: String, val icon: ImageVector, val destination: FaroV5ShellDestination?,
)

@Composable
private fun FaroV5HomeTiles(
    tiles: List<FaroV5HomeTile>, onNavigate: (FaroV5ShellDestination) -> Unit, summary: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val standard = LocalDensity.current.fontScale <= 1.2f && maxWidth >= 320.dp
        val columns = if (standard) tiles.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(if (standard) 4.dp else 6.dp)) {
            tiles.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(if (standard) 4.dp else 6.dp)) {
                    group.forEach { tile ->
                        val target = tile.destination
                        OutlinedCard(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.outlinedCardColors(containerColor = faroV5HomeCardTone()),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .23f)),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = if (standard && summary) 48.dp else if (standard) 56.dp else 76.dp)
                                    .testTag("home-quick-" + tile.key)
                                    .clickable(enabled = target != null, role = Role.Button) { target?.let(onNavigate) }
                                    .padding(horizontal = 3.dp, vertical = if (standard) 3.dp else 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (standard) 1.dp else 4.dp, Alignment.CenterVertically),
                            ) {
                                if (standard && summary) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(tile.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp))
                                        Column {
                                            Text(tile.label, style = MaterialTheme.typography.labelMedium)
                                            Text(if (target == null) "Sin acceso" else "Ver",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                } else {
                                    Icon(tile.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(if (standard) 19.dp else 23.dp))
                                    Text(tile.label, textAlign = TextAlign.Center,
                                        style = if (standard) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                                    if (target == null || summary) Text(
                                        if (target == null) "Sin acceso" else "Ver",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FaroV5HomeFinancialOverview(onNavigate: (FaroV5ShellDestination) -> Unit) {
    // Home has no authorized finance snapshot. Never show illustrative balances or a fake chart.
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = faroV5HomeCardTone()),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .23f)),
        shape = RoundedCornerShape(13.dp),
    ) {
        val standard = LocalDensity.current.fontScale <= 1.2f
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home-finance-overview")
                .clickable(role = Role.Button) { onNavigate(FaroV5ShellDestination.FINANZAS) }
                .semantics { contentDescription = "Consultar en Finanzas" }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (standard) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FaroV5HomeFinanceValue("Saldo total", HomeChartIcon, Modifier.weight(1f))
                    Spacer(Modifier.width(1.dp).height(30.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    FaroV5HomeFinanceValue("Dinero libre", ProductWalletIcon, Modifier.weight(1f))
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                }
            } else {
                FaroV5HomeFinanceValue("Saldo total", HomeChartIcon)
                FaroV5HomeFinanceValue("Dinero libre", ProductWalletIcon)
                Text("Consultar en Finanzas", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun FaroV5HomeFinanceValue(label: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column {
            Text("No disponible", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FaroV5ProductHomeCount(
    indicator: FaroV5HomeIndicator, count: FaroV5HomeCount?,
    onNavigate: (FaroV5ShellDestination) -> Unit, modifier: Modifier = Modifier,
    showActivityLabel: Boolean = false,
) {
    val icon = when (indicator) {
        FaroV5HomeIndicator.PENDIENTES -> Icons.Default.List
        FaroV5HomeIndicator.AVISOS -> Icons.Default.Notifications
        FaroV5HomeIndicator.ACTIVIDAD_RECIENTE -> HomeClockIcon
        FaroV5HomeIndicator.GUARDADOS -> Icons.Default.Star
    }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(role = Role.Button) { onNavigate(indicator.destination) }
        .semantics(mergeDescendants = true) {
            contentDescription = faroV5HomeIndicatorAnnouncement(indicator, count)
        }.padding(horizontal = 12.dp, vertical = if (showActivityLabel) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            if (indicator != FaroV5HomeIndicator.ACTIVIDAD_RECIENTE || count != null || showActivityLabel)
                Text(indicator.label, style = MaterialTheme.typography.titleSmall)
            Text(faroV5HomeCountText(count), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
    }
}
