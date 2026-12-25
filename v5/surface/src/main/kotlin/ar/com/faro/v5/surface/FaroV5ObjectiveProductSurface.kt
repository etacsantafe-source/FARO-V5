package ar.com.faro.v5.surface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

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
    val detail: String? = null, val detailsRecorded: Boolean = true,
)
sealed interface FaroV5ObjectiveProductPreview {
    data object Denied : FaroV5ObjectiveProductPreview
    data object Unavailable : FaroV5ObjectiveProductPreview
    data class Sample(val rows: List<FaroV5ObjectiveSampleRow>) : FaroV5ObjectiveProductPreview
}

data class FaroV5ObjectiveReadSnapshot(val revision: Long, val row: FaroV5ObjectiveSampleRow) {
    init { require(revision >= 0 && row.id == "p002b-demo-objective") }
}
sealed interface FaroV5ObjectiveReadState {
    data object Inactive : FaroV5ObjectiveReadState
    data object Idle : FaroV5ObjectiveReadState
    data object Loading : FaroV5ObjectiveReadState
    data object Unavailable : FaroV5ObjectiveReadState
    data class Ready(val snapshot: FaroV5ObjectiveReadSnapshot) : FaroV5ObjectiveReadState
}
interface FaroV5ObjectiveReadPort {
    val state: StateFlow<FaroV5ObjectiveReadState>
    fun enter()
    fun leave()
    fun consult()
}

@Composable
fun FaroV5ObjectiveProductSurface(preview: FaroV5ObjectiveProductPreview? = null,
    readPort: FaroV5ObjectiveReadPort? = null, createPort: FaroV5ObjectiveCreatePort? = null) {
    val state = readPort?.state?.collectAsState()?.value
    val authenticated = if (preview == null) (state as? FaroV5ObjectiveReadState.Ready)?.snapshot else null
    val rows = (if (authenticated != null) listOf(authenticated.row)
        else (preview as? FaroV5ObjectiveProductPreview.Sample)?.rows)?.takeIf { all ->
        all.all { it.id.isNotBlank() && it.title.isNotBlank() } && all.map { it.id }.distinct().size == all.size
    }
    var tab by remember(preview, authenticated) { mutableIntStateOf(0) }
    var selectedId by remember(preview, authenticated) { mutableStateOf<String?>(null) }
    val selected = rows?.singleOrNull { it.id == selectedId }
    val scroll = rememberScrollState()
    LaunchedEffect(selectedId, tab) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().testTag("objetivos-m3").verticalScroll(scroll).padding(FaroV5Spacing.large),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (authenticated != null) Text("Sólo ProductFirst DEV · 1 objetivo de la selección autorizada; cobertura parcial.",
            Modifier.testTag("objetivos-m4a-coverage"), style = MaterialTheme.typography.bodySmall)
        else if (rows != null) Text("Vista de prueba · Datos sintéticos. No representan tus objetivos.",
            style = MaterialTheme.typography.bodySmall)
        if (selected != null) {
            FaroV5ProductDetailLink("‹ Objetivos", { selectedId = null }, Modifier.testTag("objetivos-detail-back"))
            Text(selected.title, Modifier.testTag("objetivos-detail-title"), style = MaterialTheme.typography.headlineSmall)
            if (authenticated != null) selected.detail?.takeIf { it.isNotBlank() }?.let { Text(it) }
            FaroV5ProductCard(Modifier.testTag("objetivos-detail"), featured = true) {
                Text(selected.status.label, style = MaterialTheme.typography.titleMedium)
                ObjectivePriority(selected.priority, "objetivos-detail-priority")
                Text(selected.due?.let { "Vence $it" } ?: if (selected.detailsRecorded) "Sin vencimiento" else "Vencimiento no disponible")
                ObjectiveProgress(selected)
            }
            FaroV5ProductSectionTitle("Próximo paso")
            FaroV5ProductCard { Text(selected.nextStep ?: if (selected.detailsRecorded) "Sin próximo paso registrado" else "Próximo paso no disponible") }
            FaroV5ProductSectionTitle("Plan")
            FaroV5ProductCard {
                if (selected.plan.isEmpty()) Text(if (selected.detailsRecorded) "Sin pasos registrados" else "Plan no disponible")
                else selected.plan.forEach { Text(it) }
            }
            FaroV5ProductSectionTitle("Historial")
            FaroV5ProductCard {
                if (selected.history.isEmpty()) Text(if (selected.detailsRecorded) "Sin eventos registrados" else "Historial no disponible")
                else selected.history.forEach { Text(it) }
            }
            FaroV5ProductSectionTitle("Acciones")
            for ((label,tag) in listOf("Registrar avance" to "progress", "Editar objetivo" to "edit", "Consultar en Chat" to "chat")) {
                FaroV5ProductAction(label, {}, Modifier.fillMaxWidth().testTag("objetivos-$tag"), enabled = false)
            }
            Text(if (authenticated != null) "Sólo lectura autorizada · toda modificación requiere Review." else "Conexión funcional pendiente · toda modificación requiere Review.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Avanzá hacia lo que importa.", style = MaterialTheme.typography.bodyMedium)
            if (preview == null && createPort != null) ObjectiveCreatePanel(createPort)
            else FaroV5ProductAction("+ Nuevo objetivo", {}, Modifier.fillMaxWidth().testTag("objetivos-new"), primary = true, enabled = false)
            if (rows == null) {
                FaroV5ProductCard(Modifier.testTag("objetivos-source"), featured = true) {
                    FaroV5ProductSectionTitle(when {
                        preview == FaroV5ObjectiveProductPreview.Denied -> "Consulta no autorizada"
                        preview != null || readPort == null || state == FaroV5ObjectiveReadState.Unavailable -> "Objetivos no disponibles"
                        state == FaroV5ObjectiveReadState.Loading -> "Verificando selección"
                        else -> "Objetivos no disponibles"
                    })
                    Text("No hay una fuente de Objetivos verificada. No se muestran objetivos ni cantidades.")
                    if (preview == null && readPort != null && state != FaroV5ObjectiveReadState.Loading &&
                        state != FaroV5ObjectiveReadState.Unavailable) Text("Consulta no autorizada")
                    if (preview == null && readPort != null) FaroV5ProductAction("Consultar objetivo DEV",
                        readPort::consult, Modifier.fillMaxWidth().testTag("objetivos-m4a-consult"),
                        enabled = state != FaroV5ObjectiveReadState.Loading && state != FaroV5ObjectiveReadState.Inactive)
                }
                Text("Las acciones requieren conexión y autorización propias.", style = MaterialTheme.typography.bodySmall)
            } else {
                FaroV5ProductCard(Modifier.testTag("objetivos-summary"), featured = true) {
                    FaroV5ProductSectionTitle(if (authenticated != null) "Objetivos de la selección" else "Tus objetivos")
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
        Text(if (metric == null) (if(row.detailsRecorded) "Sin meta cuantitativa" else "Meta no disponible") else "Sin avance medido", Modifier.testTag("objetivos-progress-${row.id}"))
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

data class FaroV5ObjectiveCreateForm(val title: String, val detail: String, val priority: FaroV5ObjectiveSamplePriority,
    val due: String, val metricKind: String = "NONE", val amount: String = "", val unit: String = "")

sealed interface FaroV5ObjectiveCreateState {
    data object Inactive : FaroV5ObjectiveCreateState
    data object Idle : FaroV5ObjectiveCreateState
    data object Busy : FaroV5ObjectiveCreateState
    data object NeedsChat : FaroV5ObjectiveCreateState
    data object ChatReady : FaroV5ObjectiveCreateState
    data class Error(val message: String) : FaroV5ObjectiveCreateState
    data class Review(val form: FaroV5ObjectiveCreateForm, val status: String, val receipt: String?, val chat: String) :
        FaroV5ObjectiveCreateState
}
interface FaroV5ObjectiveCreatePort {
    val state: StateFlow<FaroV5ObjectiveCreateState>
    fun enter()
    fun leave()
    fun open(form: FaroV5ObjectiveCreateForm)
    fun createReviewChat()
    fun consult()
    fun approve()
    fun discard()
    fun apply()
    fun recover()
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ObjectiveCreatePanel(port: FaroV5ObjectiveCreatePort) {
    val state = port.state.collectAsState().value
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state) {
        if (state == FaroV5ObjectiveCreateState.Inactive || state is FaroV5ObjectiveCreateState.Review) expanded = false
    }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(FaroV5ObjectiveSamplePriority.NORMAL) }
    var metricKind by remember { mutableStateOf("NONE") }
    var amount by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    if (state == FaroV5ObjectiveCreateState.Inactive) return
    FaroV5ProductAction("+ Nuevo objetivo", { expanded = true }, Modifier.fillMaxWidth().testTag("objetivos-new"),
        primary = true, enabled = state != FaroV5ObjectiveCreateState.Busy && state !is FaroV5ObjectiveCreateState.Review)
    FaroV5ProductAction("Consultar creación DEV", port::consult, Modifier.fillMaxWidth().testTag("objetivos-create-consult"),
        enabled = state != FaroV5ObjectiveCreateState.Busy)
    when (val value = state) {
        FaroV5ObjectiveCreateState.Busy -> Text("Verificando operación…", Modifier.testTag("objetivos-create-busy"))
        FaroV5ObjectiveCreateState.NeedsChat -> FaroV5ProductCard(Modifier.testTag("objetivos-create-needs-chat")) {
            Text("No hay un chat seleccionado para la Review. El formulario no se ha enviado.")
            FaroV5ProductAction("Crear chat de revisión", port::createReviewChat,
                Modifier.fillMaxWidth().testTag("objetivos-create-chat"), primary = true)
        }
        FaroV5ObjectiveCreateState.ChatReady -> Text("Chat de revisión listo. Prepará la Review para continuar.",
            Modifier.testTag("objetivos-create-chat-ready"))
        is FaroV5ObjectiveCreateState.Error -> {
            Text(value.message, Modifier.testTag("objetivos-create-error"))
            FaroV5ProductAction("Recuperar resultado", port::recover, Modifier.fillMaxWidth().testTag("objetivos-create-recover"))
        }
        is FaroV5ObjectiveCreateState.Review -> FaroV5ProductCard(Modifier.testTag("objetivos-create-review")) {
            Text("Alta sintética DEV · raíz independiente", style = MaterialTheme.typography.labelMedium)
            Text(value.form.title, Modifier.testTag("objetivos-create-title"), style = MaterialTheme.typography.titleLarge)
            Text(value.form.detail)
            ObjectivePriority(value.form.priority, "objetivos-create-priority")
            Text("Vence: ${value.form.due.ifEmpty { "sin fecha" }}")
            Text(if (value.form.metricKind == "NONE") "Sin meta cuantitativa"
                else "Meta: ${value.form.amount} ${value.form.unit}" +
                    if (value.form.metricKind == "MONETARY") " (unidades monetarias menores)" else "")
            Text("Estado inicial: Planificado")
            Text("Chat: ${value.chat}")
            Text(value.status, Modifier.testTag("objetivos-create-status"))
            when (value.status) {
                "PENDING" -> {
                    FaroV5ProductAction("Aprobar Review", port::approve, Modifier.fillMaxWidth().testTag("objetivos-create-approve"), primary = true)
                    FaroV5ProductAction("Descartar", port::discard, Modifier.fillMaxWidth().testTag("objetivos-create-discard"))
                }
                "APPROVED" -> {
                    FaroV5ProductAction("Aplicar alta DEV", port::apply, Modifier.fillMaxWidth().testTag("objetivos-create-apply"), primary = true)
                    FaroV5ProductAction("Descartar", port::discard, Modifier.fillMaxWidth().testTag("objetivos-create-discard"))
                }
                "COMMITTED" -> Text("Recibo: ${value.receipt ?: "no verificado"}", Modifier.testTag("objetivos-create-receipt"))
                "APPLYING", "RECOVERING_UNKNOWN" ->
                    FaroV5ProductAction("Recuperar resultado", port::recover, Modifier.fillMaxWidth().testTag("objetivos-create-recover"))
            }
        }
        else -> Unit
    }
    if (expanded && state !is FaroV5ObjectiveCreateState.Review) {
        val editable = state != FaroV5ObjectiveCreateState.Busy
        FaroV5ProductCard(Modifier.testTag("objetivos-create-form")) {
            Text("Nuevo objetivo ficticio (DEV). No usar datos reales.")
            OutlinedTextField(title, { if (editable) title = it.take(160) }, enabled = editable, label = { Text("Título") }, modifier = Modifier.fillMaxWidth().testTag("objetivos-create-input-title"))
            OutlinedTextField(detail, { if (editable) detail = it.take(400) }, enabled = editable, label = { Text("Detalle") }, modifier = Modifier.fillMaxWidth().testTag("objetivos-create-input-detail"))
            FaroV5ProductTabs(listOf("Baja", "Normal", "Alta"), listOf(FaroV5ObjectiveSamplePriority.LOW,
                FaroV5ObjectiveSamplePriority.NORMAL, FaroV5ObjectiveSamplePriority.HIGH).indexOf(priority),
                { if (editable) priority = listOf(FaroV5ObjectiveSamplePriority.LOW, FaroV5ObjectiveSamplePriority.NORMAL, FaroV5ObjectiveSamplePriority.HIGH)[it] },
                tagPrefix = "objetivos-create-priority-tab")
            FaroV5ProductTabs(listOf("Sin meta", "Cantidad", "Monetaria"),
                listOf("NONE","QUANTITY","MONETARY").indexOf(metricKind), { if (editable) {
                    metricKind = listOf("NONE","QUANTITY","MONETARY")[it]; amount = ""; unit = ""
                } }, tagPrefix = "objetivos-create-metric-kind")
            if (metricKind != "NONE") {
                OutlinedTextField(amount, { if (editable) amount = it.take(19) }, enabled = editable,
                    label = { Text(if (metricKind == "MONETARY") "Meta en unidades menores" else "Cantidad positiva") },
                    modifier = Modifier.fillMaxWidth().testTag("objetivos-create-input-amount"))
                OutlinedTextField(unit, { if (editable) unit = it.take(40) }, enabled = editable,
                    label = { Text(if (metricKind == "MONETARY") "Moneda (ARS, USD…)" else "Unidad") },
                    modifier = Modifier.fillMaxWidth().testTag("objetivos-create-input-unit"))
            }
            OutlinedTextField(due, { if (editable) due = it.take(10) }, enabled = editable, label = { Text("Vence AAAA-MM-DD (opcional)") }, modifier = Modifier.fillMaxWidth().testTag("objetivos-create-input-due"))
            FaroV5ProductAction("Preparar Review", {
                val submitted = FaroV5ObjectiveCreateForm(title, detail, priority, due, metricKind, amount, unit)
                focus.clearFocus()
                keyboard?.hide()
                port.open(submitted)
            }, Modifier.fillMaxWidth().testTag("objetivos-create-submit"), primary = true, enabled = editable && title.isNotBlank() && state != FaroV5ObjectiveCreateState.NeedsChat)
        }
    }
}
