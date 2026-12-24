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

/** Presentation-only, explicit instrumentation examples. Never evidence or owner authority. */
enum class FaroV5ObjectiveSampleStatus(val label: String) {
    PLANNED("Planificado"), ACTIVE("En curso"), PAUSED("En pausa"), COMPLETED("Completado"), ARCHIVED("Archivado")
}
enum class FaroV5ObjectiveSamplePriority(val label: String) {
    HIGH("alta"), NORMAL("normal"), LOW("baja"), UNKNOWN("no disponible")
}
data class FaroV5ObjectiveSampleMetric(val measured: Long?, val target: Long, val unit: String) {
    init { require(target > 0 && (measured == null || measured >= 0) && unit.isNotBlank()) }
    val ratio: Double? get() = measured?.let { it.toDouble() / target }
}
data class FaroV5ObjectiveSampleRow(
    val id: String, val title: String, val status: FaroV5ObjectiveSampleStatus,
    val priority: FaroV5ObjectiveSamplePriority, val due: String?,
    val metric: FaroV5ObjectiveSampleMetric?, val nextStep: String?,
    val plan: List<String>, val history: List<String>,
)
sealed interface FaroV5ObjectiveProductPreview {
    data object Denied : FaroV5ObjectiveProductPreview
    data object Unavailable : FaroV5ObjectiveProductPreview
    data class Sample(val rows: List<FaroV5ObjectiveSampleRow>) : FaroV5ObjectiveProductPreview
}

@Composable
fun FaroV5ObjectiveProductSurface(preview: FaroV5ObjectiveProductPreview? = null) {
    val rows = (preview as? FaroV5ObjectiveProductPreview.Sample)?.rows?.takeIf { all ->
        all.all { it.id.isNotBlank() && it.title.isNotBlank() } && all.map { it.id }.distinct().size == all.size
    }
    var tab by remember(preview) { mutableIntStateOf(0) }
    var selectedId by remember(preview) { mutableStateOf<String?>(null) }
    val selected = rows?.singleOrNull { it.id == selectedId }
    val scroll = rememberScrollState()
    LaunchedEffect(selectedId, tab) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().testTag("objetivos-m3").verticalScroll(scroll).padding(FaroV5Spacing.large),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (rows != null) Text("Vista de prueba · Datos sintéticos. No representan tus objetivos.",
            style = MaterialTheme.typography.bodySmall)
        if (selected != null) {
            FaroV5ProductDetailLink("‹ Objetivos", { selectedId = null }, Modifier.testTag("objetivos-detail-back"))
            Text(selected.title, Modifier.testTag("objetivos-detail-title"), style = MaterialTheme.typography.headlineSmall)
            FaroV5ProductCard(Modifier.testTag("objetivos-detail"), featured = true) {
                Text(selected.status.label, style = MaterialTheme.typography.titleMedium)
                ObjectivePriority(selected.priority, "objetivos-detail-priority")
                Text(selected.due?.let { "Vence $it" } ?: "Sin vencimiento")
                ObjectiveProgress(selected)
            }
            FaroV5ProductSectionTitle("Próximo paso")
            FaroV5ProductCard { Text(selected.nextStep ?: "Sin próximo paso registrado") }
            FaroV5ProductSectionTitle("Plan")
            FaroV5ProductCard {
                if (selected.plan.isEmpty()) Text("Sin pasos registrados")
                else selected.plan.forEach { Text(it) }
            }
            FaroV5ProductSectionTitle("Historial")
            FaroV5ProductCard {
                if (selected.history.isEmpty()) Text("Sin eventos registrados")
                else selected.history.forEach { Text(it) }
            }
            FaroV5ProductSectionTitle("Acciones")
            for ((label,tag) in listOf("Registrar avance" to "progress", "Editar objetivo" to "edit", "Consultar en Chat" to "chat")) {
                FaroV5ProductAction(label, {}, Modifier.fillMaxWidth().testTag("objetivos-$tag"), enabled = false)
            }
            Text("Conexión funcional pendiente · toda modificación requiere Review.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Avanzá hacia lo que importa.", style = MaterialTheme.typography.bodyMedium)
            FaroV5ProductAction("+ Nuevo objetivo", {}, Modifier.fillMaxWidth().testTag("objetivos-new"), primary = true, enabled = false)
            if (rows == null) {
                FaroV5ProductCard(Modifier.testTag("objetivos-source"), featured = true) {
                    FaroV5ProductSectionTitle(if (preview == FaroV5ObjectiveProductPreview.Denied) "Consulta no autorizada" else "Objetivos no disponibles")
                    Text("No hay una fuente de Objetivos verificada. No se muestran objetivos ni cantidades.")
                }
                Text("Las acciones requieren conexión y autorización propias.", style = MaterialTheme.typography.bodySmall)
            } else {
                FaroV5ProductCard(Modifier.testTag("objetivos-summary"), featured = true) {
                    FaroV5ProductSectionTitle("Tus objetivos")
                    Text("${rows.size} registrados", style = MaterialTheme.typography.headlineSmall)
                    val active = rows.count { it.status == FaroV5ObjectiveSampleStatus.ACTIVE }
                    val planned = rows.count { it.status == FaroV5ObjectiveSampleStatus.PLANNED }
                    val completed = rows.count { it.status == FaroV5ObjectiveSampleStatus.COMPLETED }
                    Text("$active en curso · $planned planificados · $completed completados")
                    val paused = rows.count { it.status == FaroV5ObjectiveSampleStatus.PAUSED }
                    val archived = rows.count { it.status == FaroV5ObjectiveSampleStatus.ARCHIVED }
                    if (paused > 0 || archived > 0) Text("$paused en pausa · $archived archivados")
                }
                FaroV5ProductTabs(listOf("Todos", "En curso", "Planificados", "Completados"), tab, { tab = it }, tagPrefix = "objetivos-tab")
                val shown = when (tab) {
                    1 -> rows.filter { it.status == FaroV5ObjectiveSampleStatus.ACTIVE }
                    2 -> rows.filter { it.status == FaroV5ObjectiveSampleStatus.PLANNED }
                    3 -> rows.filter { it.status == FaroV5ObjectiveSampleStatus.COMPLETED }
                    else -> rows
                }
                if (shown.isEmpty()) FaroV5ProductCard(Modifier.testTag("objetivos-empty")) {
                    Text(if (rows.isEmpty()) "No hay objetivos registrados" else "No hay objetivos en esta categoría")
                }
                shown.forEach { row ->
                    FaroV5ProductCard(Modifier.testTag("objetivos-row-${row.id}").heightIn(min = FaroV5Minimums.interactiveTarget).clickable { selectedId = row.id }) {
                        Text(row.title, style = MaterialTheme.typography.titleMedium)
                        Text(row.status.label + (row.due?.let { " · Vence $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                        ObjectivePriority(row.priority, "objetivos-priority-${row.id}")
                        ObjectiveProgress(row)
                        Text(row.nextStep?.let { "Próximo paso: $it" } ?: "Sin próximo paso registrado",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
@Composable
private fun ObjectivePriority(priority: FaroV5ObjectiveSamplePriority, tag: String) {
    val dark = LocalFaroV5ProductDarkTheme.current
    val color = when (priority) {
        FaroV5ObjectiveSamplePriority.HIGH -> Color(FaroV5ProductPalette.critical.resolve(dark))
        FaroV5ObjectiveSamplePriority.NORMAL -> Color(FaroV5ProductPalette.attention.resolve(dark))
        FaroV5ObjectiveSamplePriority.LOW -> LocalFaroV5SemanticColors.current.onSuccessContainer
        FaroV5ObjectiveSamplePriority.UNKNOWN -> Color(FaroV5ProductPalette.unavailable.resolve(dark))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
        Canvas(Modifier.size(12.dp)) { drawCircle(color) }
        Text("Prioridad ${priority.label}", Modifier.testTag(tag), style = MaterialTheme.typography.labelLarge)
    }
}
@Composable
private fun ObjectiveProgress(row: FaroV5ObjectiveSampleRow) {
    val metric = row.metric
    val ratio = metric?.ratio
    if (metric == null || ratio == null) {
        Text(if (metric == null) "Sin meta cuantitativa" else "Sin avance medido", Modifier.testTag("objetivos-progress-${row.id}"))
        if (metric != null) Text("Meta: ${metric.target} ${metric.unit}")
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
            FaroV5ProductRing(ratio.coerceIn(0.0,1.0).toFloat())
            Column(Modifier.weight(1f)) {
                Text("${java.math.BigDecimal.valueOf(requireNotNull(metric.measured)).multiply(java.math.BigDecimal.valueOf(100)).divide(java.math.BigDecimal.valueOf(metric.target), 0, java.math.RoundingMode.HALF_UP).toPlainString()} %", Modifier.testTag("objetivos-progress-${row.id}"),
                    style = MaterialTheme.typography.titleLarge)
                Text("${metric.measured} / ${metric.target} ${metric.unit}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
