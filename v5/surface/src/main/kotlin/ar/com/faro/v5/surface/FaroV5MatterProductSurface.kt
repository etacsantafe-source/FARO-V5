package ar.com.faro.v5.surface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Pure presentation fixture. It is never enrollment, owner state, permission or authority. */
enum class FaroV5MatterSamplePriority(val label: String) {
    HIGH("alta"), NORMAL("normal"), LOW("baja"), UNKNOWN("no disponible")
}
enum class FaroV5MatterSampleStatus(val label: String) {
    OPEN("Abierto"), IN_PROGRESS("En curso"), WAITING("En espera"),
    RESOLVED("Resuelto"), ARCHIVED("Archivado")
}
data class FaroV5MatterSampleRow(
    val id: String,
    val title: String,
    val detail: String,
    val status: FaroV5MatterSampleStatus,
    val priority: FaroV5MatterSamplePriority,
    val due: String?,
    val review: String?,
    val history: String,
)
sealed interface FaroV5MatterProductPreview {
    data object Denied : FaroV5MatterProductPreview
    data object Unavailable : FaroV5MatterProductPreview
    data class Sample(val rows: List<FaroV5MatterSampleRow>) : FaroV5MatterProductPreview
}

/**
 * M3 only. Ordinary ProductFirst does not receive a data source here. No query,
 * writes, Review initiation, or Chat context handoff occurs from fixtures.
 * M4 must supply an independently authorized real source and operation ports.
 */
@Composable
fun FaroV5MatterProductSurface(preview: FaroV5MatterProductPreview? = null) {
    val scroll = rememberScrollState()
    var tab by remember(preview) { mutableIntStateOf(0) }
    var selectedId by remember(preview) { mutableStateOf<String?>(null) }
    val rows = (preview as? FaroV5MatterProductPreview.Sample)?.rows?.takeIf { all ->
        all.all { it.id.isNotBlank() && it.title.isNotBlank() } &&
            all.map { it.id }.distinct().size == all.size
    }
    val selected = rows?.singleOrNull { it.id == selectedId }
    LaunchedEffect(tab, selectedId) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().testTag("asuntos-m3").verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (preview != null) Text("Vista de prueba · Datos sintéticos. No representan tus asuntos.",
            Modifier.testTag("asuntos-preview"), style = MaterialTheme.typography.bodySmall)
        if (selected != null) {
            FaroV5ProductDetailLink("‹ Asuntos", { selectedId = null }, Modifier.testTag("asuntos-detail-back"))
            Text(selected.title, Modifier.testTag("asuntos-detail-title"), style = MaterialTheme.typography.headlineSmall)
            Text(selected.detail, style = MaterialTheme.typography.bodyMedium)
            FaroV5ProductCard(Modifier.testTag("asuntos-detail")) {
                Text("Estado · prioridad", style = MaterialTheme.typography.labelMedium)
                Text(selected.status.label, style = MaterialTheme.typography.titleMedium)
                MatterPriority(selected.priority, "asuntos-detail-priority")
                Text("Fecha límite", style = MaterialTheme.typography.labelMedium)
                Text(selected.due ?: "Sin fecha", style = MaterialTheme.typography.titleMedium)
                Text("Próxima revisión", style = MaterialTheme.typography.labelMedium)
                Text(selected.review ?: "Sin fecha", style = MaterialTheme.typography.titleMedium)
            }
            FaroV5ProductSectionTitle("Historial")
            FaroV5ProductCard { Text(selected.history, style = MaterialTheme.typography.bodyMedium) }
            FaroV5ProductSectionTitle("Acciones")
            FaroV5ProductAction("Consultar en Chat", {}, Modifier.fillMaxWidth().testTag("asuntos-chat"), primary = true, enabled = false)
            FaroV5ProductAction("Editar", {}, Modifier.fillMaxWidth().testTag("asuntos-edit"), enabled = false)
            FaroV5ProductAction("Cambiar estado", {}, Modifier.fillMaxWidth().testTag("asuntos-change-status"), enabled = false)
            Text("Conexión funcional pendiente. Toda modificación requiere Review.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Seguimiento de lo que importa.", style = MaterialTheme.typography.bodyMedium)
            FaroV5ProductAction("+ Nuevo asunto", {}, Modifier.fillMaxWidth().testTag("asuntos-new"),
                primary = true, enabled = false)
            if (rows == null) {
                FaroV5ProductCard(Modifier.testTag("asuntos-source"), featured = true) {
                    if (preview == FaroV5MatterProductPreview.Denied) {
                        FaroV5ProductSectionTitle("Consulta no autorizada")
                        Text("No se muestran asuntos ni cantidades.")
                    } else {
                        FaroV5ProductSectionTitle("Asuntos no disponibles")
                        Text("Conexión pendiente · No hay una fuente de Asuntos verificada.")
                    }
                    Text("No se puede determinar si hay pendientes.", style = MaterialTheme.typography.bodySmall)
                }
                Text("Las acciones requieren conexión y autorización propias.", style = MaterialTheme.typography.bodySmall)
            } else {
                val pending = rows.filter { it.status != FaroV5MatterSampleStatus.RESOLVED &&
                    it.status != FaroV5MatterSampleStatus.ARCHIVED }
                val completed = rows.filter { it.status == FaroV5MatterSampleStatus.RESOLVED }
                FaroV5ProductCard(Modifier.testTag("asuntos-summary"), featured = true) {
                    Text("Asuntos abiertos", style = MaterialTheme.typography.titleSmall)
                    Text(pending.size.toString(), style = MaterialTheme.typography.headlineLarge)
                    Text(listOf(
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.HIGH }} alta",
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.NORMAL }} normal",
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.LOW }} baja",
                        ).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    val unknown = pending.count { it.priority == FaroV5MatterSamplePriority.UNKNOWN }
                    if (unknown > 0) Text("$unknown sin prioridad disponible", style = MaterialTheme.typography.bodySmall)
                }
                FaroV5ProductTabs(listOf("Pendientes", "Resueltos", "Todos"), tab, { tab = it }, tagPrefix = "asuntos-tab")
                val shown = when (tab) { 0 -> pending; 1 -> completed; else -> rows }
                if (shown.isEmpty()) FaroV5ProductCard(Modifier.testTag("asuntos-empty")) {
                    Text(if (rows.isEmpty()) "No hay asuntos registrados" else "No hay asuntos en esta categoría")
                }
                shown.forEach { item ->
                    FaroV5ProductCard(
                        Modifier.testTag("asuntos-row-${item.id}").heightIn(min = FaroV5Minimums.interactiveTarget)
                            .clickable { selectedId = item.id },
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                            MatterPriorityDot(item.priority, Modifier.padding(top = 5.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(item.due?.let { "Vence $it" } ?: "Sin vencimiento", style = MaterialTheme.typography.bodySmall)
                                Text(item.status.label, style = MaterialTheme.typography.labelMedium)
                                Text("Prioridad ${item.priority.label}", Modifier.testTag("asuntos-priority-${item.id}"),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            Text("›", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Text("Prioridad registrada, no deducida por la fecha.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Ordinal priority ONLY, not a Radar severity, outcome or authorization. */
@Composable
private fun MatterPriorityDot(priority: FaroV5MatterSamplePriority, modifier: Modifier = Modifier) {
    val dark = LocalFaroV5ProductDarkTheme.current
    val color = when (priority) {
        FaroV5MatterSamplePriority.HIGH -> Color(FaroV5ProductPalette.critical.resolve(dark))
        FaroV5MatterSamplePriority.NORMAL -> Color(FaroV5ProductPalette.attention.resolve(dark))
        FaroV5MatterSamplePriority.LOW -> LocalFaroV5SemanticColors.current.onSuccessContainer
        FaroV5MatterSamplePriority.UNKNOWN -> Color(FaroV5ProductPalette.unavailable.resolve(dark))
    }
    Canvas(modifier.size(12.dp)) { drawCircle(color) }
}

@Composable
private fun MatterPriority(priority: FaroV5MatterSamplePriority, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
        MatterPriorityDot(priority)
        Text("Prioridad ${priority.label}", Modifier.testTag(tag), style = MaterialTheme.typography.labelLarge)
    }
}
