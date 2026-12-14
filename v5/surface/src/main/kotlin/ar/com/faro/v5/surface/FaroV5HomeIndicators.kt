package ar.com.faro.v5.surface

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
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp).testTag("home-product"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FaroV5HomeHero(onNavigate)
        FaroV5HomeTiles(
            listOf(
                FaroV5HomeTile("cocina", "Cocina", Icons.Default.Favorite, null),
                FaroV5HomeTile("finance", "Finanzas", ProductWalletIcon, FaroV5ShellDestination.FINANZAS),
                FaroV5HomeTile("tasks", "Tareas", Icons.Default.List, FaroV5ShellDestination.ASUNTOS),
                FaroV5HomeTile("plan", "Planificar", Icons.Default.DateRange, null),
            ), onNavigate,
        )
        FaroV5HomeSection("Prioridades", Icons.Default.Star)
        FaroV5RadarPanel(inChat = false)
        FaroV5DevRecipeReceiptPeek(FaroV5ShellDestination.INICIO)
        FaroV5HomeSection("Panorama", ProductWalletIcon)
        if (counts == null || FaroV5HomeIndicator.entries.any { counts[it] == null })
            Text("Panorama incompleto", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        FaroV5HomeFinancialOverview(onNavigate)
        FaroV5HomeTiles(
            listOf(
                FaroV5HomeTile("kitchen-summary", "Cocina", Icons.Default.Favorite, null),
                FaroV5HomeTile("shopping-summary", "Compras", Icons.Default.ShoppingCart, FaroV5ShellDestination.SMART_COMPRA),
                FaroV5HomeTile("agenda-summary", "Agenda", Icons.Default.DateRange, null),
            ), onNavigate, summary = true,
        )
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            FaroV5HomeIndicator.entries.filterNot { it == FaroV5HomeIndicator.ACTIVIDAD_RECIENTE }.forEach { indicator ->
                FaroV5ProductHomeCount(indicator, counts?.get(indicator), onNavigate)
            }
        }
        FaroV5HomeSection("Actividad reciente", Icons.Default.DateRange)
        val activity = FaroV5HomeIndicator.ACTIVIDAD_RECIENTE
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            FaroV5ProductHomeCount(activity, counts?.get(activity), onNavigate,
                modifier = Modifier.testTag("home-activity"))
        }
    }
}

@Composable
private fun FaroV5HomeSection(label: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() })
    }
}

@Composable
private fun FaroV5HomeHero(onNavigate: (FaroV5ShellDestination) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().testTag("home-chat-hero"),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Hola", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() })
                    Text("¿En qué querés trabajar hoy?", style = MaterialTheme.typography.bodyMedium)
                }
                if (LocalDensity.current.fontScale <= 1.3f) FaroV5HomeLighthouse()
            }
            OutlinedButton(
                onClick = { onNavigate(FaroV5ShellDestination.CHAT) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home-chat-cta"),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, colors.primary),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
            ) {
                Icon(ProductChatIcon, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Preguntale a FARO", modifier = Modifier.weight(1f))
                Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}

/** Decorative local vector: no bitmap, network, data or touch target. */
@Composable
private fun FaroV5HomeLighthouse() {
    val accent = MaterialTheme.colorScheme.primary
    val sky = MaterialTheme.colorScheme.primaryContainer
    val dark = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(Modifier.size(width = 96.dp, height = 70.dp)) {
        val w = size.width
        val h = size.height
        drawCircle(sky, radius = h * .46f, center = Offset(w * .71f, h * .46f))
        val beam = Path().apply {
            moveTo(w * .73f, h * .24f)
            lineTo(w * .02f, h * .04f)
            lineTo(w * .02f, h * .50f)
            close()
        }
        drawPath(beam, brush = Brush.horizontalGradient(listOf(accent.copy(alpha = .06f), accent.copy(alpha = .75f))))
        drawPath(Path().apply {
            moveTo(0f, h * .84f); lineTo(w * .33f, h * .60f)
            lineTo(w * .54f, h * .80f); lineTo(w * .83f, h * .64f)
            lineTo(w, h * .84f); lineTo(w, h); lineTo(0f, h); close()
        }, color = accent.copy(alpha = .30f))
        drawPath(Path().apply {
            moveTo(w * .62f, h * .84f); lineTo(w * .68f, h * .31f)
            lineTo(w * .78f, h * .31f); lineTo(w * .85f, h * .84f); close()
        }, color = accent)
        drawRect(dark, topLeft = Offset(w * .665f, h * .21f), size = Size(w * .13f, h * .12f))
        drawRect(sky, topLeft = Offset(w * .70f, h * .23f), size = Size(w * .06f, h * .075f))
        drawPath(Path().apply {
            moveTo(w * .63f, h * .21f); lineTo(w * .73f, h * .10f)
            lineTo(w * .83f, h * .21f); close()
        }, color = dark)
        drawRect(dark.copy(alpha = .8f), topLeft = Offset(w * .72f, h * .67f), size = Size(w * .045f, h * .17f))
        drawCircle(accent, radius = 1.8.dp.toPx(), center = Offset(w * .14f, h * .10f))
        drawCircle(accent.copy(alpha = .7f), radius = 1.3.dp.toPx(), center = Offset(w * .37f, h * .24f))
    }
}

private data class FaroV5HomeTile(
    val key: String, val label: String, val icon: ImageVector, val destination: FaroV5ShellDestination?,
)

@Composable
private fun FaroV5HomeTiles(
    tiles: List<FaroV5HomeTile>, onNavigate: (FaroV5ShellDestination) -> Unit, summary: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (LocalDensity.current.fontScale <= 1.2f && maxWidth >= 320.dp) tiles.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { tile ->
                        val target = tile.destination
                        OutlinedCard(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 76.dp)
                                    .testTag("home-quick-" + tile.key)
                                    .clickable(enabled = target != null, role = Role.Button) { target?.let(onNavigate) }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            ) {
                                Icon(tile.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(23.dp))
                                Text(tile.label, textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelLarge)
                                if (target == null || summary) Text(
                                    if (target == null) "Sin acceso" else "Ver",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                )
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
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home-finance-overview")
                .clickable(role = Role.Button) { onNavigate(FaroV5ShellDestination.FINANZAS) }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (LocalDensity.current.fontScale <= 1.2f) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FaroV5HomeFinanceValue("Saldo total", Modifier.weight(1f))
                    FaroV5HomeFinanceValue("Dinero libre", Modifier.weight(1f))
                }
            } else {
                FaroV5HomeFinanceValue("Saldo total")
                FaroV5HomeFinanceValue("Dinero libre")
            }
            Text("Consultar en Finanzas", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun FaroV5HomeFinanceValue(label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("No disponible", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FaroV5ProductHomeCount(
    indicator: FaroV5HomeIndicator, count: FaroV5HomeCount?,
    onNavigate: (FaroV5ShellDestination) -> Unit, modifier: Modifier = Modifier,
) {
    val icon = when (indicator) {
        FaroV5HomeIndicator.PENDIENTES -> Icons.Default.List
        FaroV5HomeIndicator.AVISOS -> Icons.Default.Notifications
        FaroV5HomeIndicator.ACTIVIDAD_RECIENTE -> Icons.Default.DateRange
        FaroV5HomeIndicator.GUARDADOS -> Icons.Default.Star
    }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(role = Role.Button) { onNavigate(indicator.destination) }
        .semantics(mergeDescendants = true) {
            contentDescription = faroV5HomeIndicatorAnnouncement(indicator, count)
        }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(indicator.label, style = MaterialTheme.typography.titleSmall)
            Text(faroV5HomeCountText(count), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
    }
}
