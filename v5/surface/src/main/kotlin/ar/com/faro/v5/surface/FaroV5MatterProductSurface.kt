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
import kotlinx.coroutines.flow.StateFlow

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

/** Read projection carries only the exact data already admitted by the Asuntos owner source. */
data class FaroV5MatterReadRow(
    val id: String, val title: String, val detail: String, val status: FaroV5MatterSampleStatus,
    val priority: FaroV5MatterSamplePriority, val due: String?, val review: String?, val history: List<String>,
)
data class FaroV5MatterReadSnapshot(val revision: Long, val rows: List<FaroV5MatterReadRow>) {
    init { require(revision >= 0 && rows.size == 6 && rows.map { it.id }.distinct().size == 6) }
}
sealed interface FaroV5MatterReadState {
    data object Inactive : FaroV5MatterReadState
    data object Idle : FaroV5MatterReadState
    data object Loading : FaroV5MatterReadState
    data object Unavailable : FaroV5MatterReadState
    data class Ready(val data: FaroV5MatterReadSnapshot) : FaroV5MatterReadState
}
interface FaroV5MatterReadPort {
    val state: StateFlow<FaroV5MatterReadState>
    fun enter()
    fun leave()
    fun consult()
}

/** Ordinary ProductFirst reads only through its separately confirmed port.
 * Visual test fixtures are never a port, grant, Review or Chat handoff.
 */
@Composable
fun FaroV5MatterProductSurface(preview: FaroV5MatterProductPreview? = null, readPort: FaroV5MatterReadPort? = null) {
    val scroll = rememberScrollState()
    val state = if (preview == null) readPort?.state?.collectAsState()?.value else null
    val ready = state as? FaroV5MatterReadState.Ready
    var tab by remember(preview, ready) { mutableIntStateOf(0) }
    var selectedId by remember(preview, ready) { mutableStateOf<String?>(null) }
    val real = preview == null && ready != null
    val sample = (preview as? FaroV5MatterProductPreview.Sample)?.rows?.takeIf { all ->
        all.all { it.id.isNotBlank() && it.title.isNotBlank() } &&
            all.map { it.id }.distinct().size == all.size
    }
    val rows = if (real) ready?.data?.rows else sample?.map {
        FaroV5MatterReadRow(it.id, it.title, it.detail, it.status, it.priority, it.due, it.review, listOf(it.history))
    }
    val selected = rows?.singleOrNull { it.id == selectedId }
    LaunchedEffect(tab, selectedId) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().testTag("asuntos-m3").verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (preview != null) Text("Vista de prueba · Datos sintéticos. No representan tus asuntos.",
            Modifier.testTag("asuntos-preview"), style = MaterialTheme.typography.bodySmall)
        if (real) Text("6 asuntos sintéticos de la selección autorizada · revisión ${ready?.data?.revision}",
            Modifier.testTag("asuntos-m4a-coverage"), style = MaterialTheme.typography.bodySmall)
        if (selected != null) {
            FaroV5ProductDetailLink("‹ Asuntos", { selectedId = null }, Modifier.testTag("asuntos-detail-back"))
            Text(selected.title, Modifier.testTag("asuntos-detail-title"), style = MaterialTheme.typography.headlineSmall)
            Text(selected.detail, style = MaterialTheme.typography.bodyMedium)
            FaroV5ProductCard(Modifier.testTag("asuntos-detail")) {
                Text("Estado · prioridad", style = MaterialTheme.typography.labelMedium)
                Text(selected.status.label, style = MaterialTheme.typography.titleMedium)
                MatterPriority(selected.priority, "asuntos-detail-priority", real)
                Text("Fecha límite", style = MaterialTheme.typography.labelMedium)
                Text(selected.due ?: "Sin fecha", style = MaterialTheme.typography.titleMedium)
                Text("Próxima revisión", style = MaterialTheme.typography.labelMedium)
                Text(selected.review ?: "Sin fecha", style = MaterialTheme.typography.titleMedium)
            }
            FaroV5ProductSectionTitle("Historial")
            FaroV5ProductCard {
                if (selected.history.isEmpty()) Text("Sin eventos registrados", style = MaterialTheme.typography.bodyMedium)
                else selected.history.forEach { entry -> Text(entry, style = MaterialTheme.typography.bodyMedium) }
            }
            FaroV5ProductSectionTitle("Acciones")
            FaroV5ProductAction("Consultar en Chat", {}, Modifier.fillMaxWidth().testTag("asuntos-chat"), primary = true, enabled = false)
            FaroV5ProductAction("Editar", {}, Modifier.fillMaxWidth().testTag("asuntos-edit"), enabled = false)
            FaroV5ProductAction("Cambiar estado", {}, Modifier.fillMaxWidth().testTag("asuntos-change-status"), enabled = false)
            Text("Conexión funcional pendiente. Toda modificación requiere Review.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Seguimiento de lo que importa.", style = MaterialTheme.typography.bodyMedium)
            FaroV5ProductAction("+ Nuevo asunto", {}, Modifier.fillMaxWidth().testTag("asuntos-new"),
                primary = true, enabled = false)
            if (preview == null && readPort != null) {
                FaroV5ProductAction(if (real) "Consultar de nuevo" else "Consultar Asuntos DEV",
                    readPort::consult, Modifier.fillMaxWidth().testTag("asuntos-m4a-consult"),
                    enabled = state != FaroV5MatterReadState.Loading)
            }
            if (rows == null) {
                FaroV5ProductCard(Modifier.testTag("asuntos-source"), featured = true) {
                    if (state == FaroV5MatterReadState.Loading) {
                        FaroV5ProductSectionTitle("Consultando Asuntos DEV")
                        Text("Verificando raíz, identidad y permiso.")
                    } else if (preview == FaroV5MatterProductPreview.Denied ||
                        state == FaroV5MatterReadState.Idle || state == FaroV5MatterReadState.Inactive) {
                        FaroV5ProductSectionTitle("Consulta no autorizada")
                        Text("No se muestran asuntos ni cantidades.")
                    } else {
                        FaroV5ProductSectionTitle("Asuntos no disponibles")
                        Text(if (readPort != null && preview == null) "La raíz, la identidad o el permiso no se pudieron verificar."
                            else "Conexión pendiente · No hay una fuente de Asuntos verificada.")
                    }
                    Text("No se puede determinar si hay pendientes.", style = MaterialTheme.typography.bodySmall)
                }
                Text("Las acciones requieren conexión y autorización propias.", style = MaterialTheme.typography.bodySmall)
            } else {
                val pending = rows.filter { it.status != FaroV5MatterSampleStatus.RESOLVED &&
                    it.status != FaroV5MatterSampleStatus.ARCHIVED }
                val completed = rows.filter { it.status == FaroV5MatterSampleStatus.RESOLVED }
                FaroV5ProductCard(Modifier.testTag("asuntos-summary"), featured = true) {
                    Text(if (real) "Asuntos abiertos de la selección" else "Asuntos abiertos", style = MaterialTheme.typography.titleSmall)
                    Text(pending.size.toString(), style = MaterialTheme.typography.headlineLarge)
                    Text(listOf(
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.HIGH }} alta",
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.NORMAL }} normal",
                        "${pending.count { it.priority == FaroV5MatterSamplePriority.LOW }} baja",
                        ).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    val unknown = pending.count { it.priority == FaroV5MatterSamplePriority.UNKNOWN }
                    if (unknown > 0) Text(if (real) "$unknown sin prioridad registrada" else "$unknown sin prioridad disponible",
                        style = MaterialTheme.typography.bodySmall)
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
                                Text(priorityLabel(item.priority, real), Modifier.testTag("asuntos-priority-${item.id}"),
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
private fun MatterPriority(priority: FaroV5MatterSamplePriority, tag: String, real: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
        MatterPriorityDot(priority)
        Text(priorityLabel(priority, real), Modifier.testTag(tag), style = MaterialTheme.typography.labelLarge)
    }
}

private fun priorityLabel(priority: FaroV5MatterSamplePriority, real: Boolean): String =
    if (real && priority == FaroV5MatterSamplePriority.UNKNOWN) "Prioridad no registrada"
    else "Prioridad ${priority.label}"
