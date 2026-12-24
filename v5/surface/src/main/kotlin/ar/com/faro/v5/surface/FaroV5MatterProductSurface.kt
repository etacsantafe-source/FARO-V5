package ar.com.faro.v5.surface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
fun FaroV5MatterProductSurface(preview: FaroV5MatterProductPreview? = null, readPort: FaroV5MatterReadPort? = null, createPort: FaroV5MatterCreatePort? = null) {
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
            if (preview == null && createPort != null) MatterCreatePanel(createPort)
            else FaroV5ProductAction("+ Nuevo asunto", {}, Modifier.fillMaxWidth().testTag("asuntos-new"),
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

data class FaroV5MatterCreateForm(val title: String, val detail: String, val priority: FaroV5MatterSamplePriority,
    val review: String, val due: String)

sealed interface FaroV5MatterCreateState {
    data object Inactive : FaroV5MatterCreateState
    data object Idle : FaroV5MatterCreateState
    data object Busy : FaroV5MatterCreateState
    data object NeedsChat : FaroV5MatterCreateState
    data object ChatReady : FaroV5MatterCreateState
    data class Error(val message: String) : FaroV5MatterCreateState
    data class Review(val form: FaroV5MatterCreateForm, val status: String, val receipt: String?, val chat: String,
        val matterStatus: String = "OPEN", val operation: String = "matter.create", val summary: String = "Crear asunto",
        val receipts: List<String> = emptyList(), val canUndo: Boolean = false, val transitions: List<String> = emptyList()) :
        FaroV5MatterCreateState
}
sealed interface FaroV5MatterMutationRequest {
    data class Edit(val form: FaroV5MatterCreateForm, val reason: String) : FaroV5MatterMutationRequest
    data class Transition(val status: String, val reason: String) : FaroV5MatterMutationRequest
    data class Snooze(val due: String, val reason: String) : FaroV5MatterMutationRequest
    data object Undo : FaroV5MatterMutationRequest
}

interface FaroV5MatterCreatePort {
    val state: StateFlow<FaroV5MatterCreateState>
    fun enter()
    fun leave()
    fun open(form: FaroV5MatterCreateForm)
    fun createReviewChat()
    fun consult()
    fun approve()
    fun discard()
    fun apply()
    fun recover()
    fun mutate(request: FaroV5MatterMutationRequest)
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun MatterCreatePanel(port: FaroV5MatterCreatePort) {
    val state = port.state.collectAsState().value
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state) {
        if (state == FaroV5MatterCreateState.Inactive || state is FaroV5MatterCreateState.Review) expanded = false
    }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(FaroV5MatterSamplePriority.NORMAL) }
    var review by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    if (state == FaroV5MatterCreateState.Inactive) return
    FaroV5ProductAction("+ Nuevo asunto", { expanded = true }, Modifier.fillMaxWidth().testTag("asuntos-new"),
        primary = true, enabled = state != FaroV5MatterCreateState.Busy && state !is FaroV5MatterCreateState.Review)
    FaroV5ProductAction("Consultar creación DEV", port::consult, Modifier.fillMaxWidth().testTag("asuntos-create-consult"),
        enabled = state != FaroV5MatterCreateState.Busy)
    when (val value = state) {
        FaroV5MatterCreateState.Busy -> Text("Verificando operación…", Modifier.testTag("asuntos-create-busy"))
        FaroV5MatterCreateState.NeedsChat -> FaroV5ProductCard(Modifier.testTag("asuntos-create-needs-chat")) {
            Text("No hay un chat seleccionado para la Review. El formulario no se ha enviado.")
            FaroV5ProductAction("Crear chat de revisión", port::createReviewChat,
                Modifier.fillMaxWidth().testTag("asuntos-create-chat"), primary = true)
        }
        FaroV5MatterCreateState.ChatReady -> Text("Chat de revisión listo. Prepará la Review para continuar.",
            Modifier.testTag("asuntos-create-chat-ready"))
        is FaroV5MatterCreateState.Error -> {
            Text(value.message, Modifier.testTag("asuntos-create-error"))
            FaroV5ProductAction("Recuperar resultado", port::recover, Modifier.fillMaxWidth().testTag("asuntos-create-recover"))
        }
        is FaroV5MatterCreateState.Review -> FaroV5ProductCard(Modifier.testTag("asuntos-create-review")) {
            Text(if (value.operation == "matter.create") "Alta sintética DEV · raíz independiente" else "Cambio sintético DEV · raíz independiente", style = MaterialTheme.typography.labelMedium)
            Text(value.summary, Modifier.testTag("asuntos-mutation-summary"))
            Text(value.matterStatus, Modifier.testTag("asuntos-mutation-matter-status"))
            Text(value.form.title, Modifier.testTag("asuntos-create-title"), style = MaterialTheme.typography.titleLarge)
            Text(value.form.detail)
            MatterPriority(value.form.priority, "asuntos-create-priority", true)
            Text("Revisión: ${value.form.review.ifEmpty { "sin fecha" }} · Vence: ${value.form.due.ifEmpty { "sin fecha" }}")
            Text("Chat: ${value.chat}")
            Text(value.status, Modifier.testTag("asuntos-create-status"))
            when (value.status) {
                "PENDING" -> {
                    FaroV5ProductAction("Aprobar Review", port::approve, Modifier.fillMaxWidth().testTag("asuntos-create-approve"), primary = true)
                    FaroV5ProductAction("Descartar", port::discard, Modifier.fillMaxWidth().testTag("asuntos-create-discard"))
                }
                "APPROVED" -> {
                    FaroV5ProductAction(if (value.operation == "matter.create") "Aplicar alta DEV" else "Aplicar cambio DEV", port::apply, Modifier.fillMaxWidth().testTag("asuntos-create-apply"), primary = true)
                    FaroV5ProductAction("Descartar", port::discard, Modifier.fillMaxWidth().testTag("asuntos-create-discard"))
                }
                "COMMITTED" -> {
                    Text("Recibo: ${value.receipt ?: "no verificado"}", Modifier.testTag("asuntos-create-receipt"))
                    if (value.receipt != null) {
                        Text("Historial: ${value.receipts.size} recibos verificados", Modifier.testTag("asuntos-mutation-history"))
                        value.receipts.forEachIndexed { i, receipt -> Text("${i+1}. $receipt", Modifier.testTag("asuntos-mutation-receipt-$i")) }
                        MatterMutationControls(value, port)
                    }
                }
                "APPLYING", "RECOVERING_UNKNOWN" ->
                    FaroV5ProductAction("Recuperar resultado", port::recover, Modifier.fillMaxWidth().testTag("asuntos-create-recover"))
            }
        }
        else -> Unit
    }
    if (expanded && state !is FaroV5MatterCreateState.Review) {
        val editable = state != FaroV5MatterCreateState.Busy
        FaroV5ProductCard(Modifier.testTag("asuntos-create-form")) {
            Text("Nuevo asunto ficticio (DEV). No usar datos reales.")
            OutlinedTextField(title, { if (editable) title = it.take(160) }, enabled = editable, label = { Text("Título") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-create-input-title"))
            OutlinedTextField(detail, { if (editable) detail = it.take(400) }, enabled = editable, label = { Text("Detalle") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-create-input-detail"))
            FaroV5ProductTabs(listOf("Baja", "Normal", "Alta"), listOf(FaroV5MatterSamplePriority.LOW,
                FaroV5MatterSamplePriority.NORMAL, FaroV5MatterSamplePriority.HIGH).indexOf(priority),
                { if (editable) priority = listOf(FaroV5MatterSamplePriority.LOW, FaroV5MatterSamplePriority.NORMAL, FaroV5MatterSamplePriority.HIGH)[it] },
                tagPrefix = "asuntos-create-priority-tab")
            OutlinedTextField(review, { if (editable) review = it.take(10) }, enabled = editable, label = { Text("Revisión AAAA-MM-DD (opcional)") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-create-input-review"))
            OutlinedTextField(due, { if (editable) due = it.take(10) }, enabled = editable, label = { Text("Vence AAAA-MM-DD (opcional)") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-create-input-due"))
            FaroV5ProductAction("Preparar Review", {
                val submitted = FaroV5MatterCreateForm(title, detail, priority, review, due)
                focus.clearFocus()
                keyboard?.hide()
                port.open(submitted)
            }, Modifier.fillMaxWidth().testTag("asuntos-create-submit"), primary = true, enabled = editable && title.isNotBlank() && state != FaroV5MatterCreateState.NeedsChat)
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun MatterMutationControls(value: FaroV5MatterCreateState.Review, port: FaroV5MatterCreatePort) {
    var mode by remember(value.receipt) { mutableStateOf("") }
    var title by remember(value.receipt) { mutableStateOf(value.form.title) }
    var detail by remember(value.receipt) { mutableStateOf(value.form.detail) }
    var priority by remember(value.receipt) { mutableStateOf(value.form.priority) }
    var review by remember(value.receipt) { mutableStateOf(value.form.review) }
    var due by remember(value.receipt) { mutableStateOf(value.form.due) }
    var target by remember(value.receipt) { mutableStateOf("") }
    var reason by remember(value.receipt) { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    FaroV5ProductAction("Editar asunto", { mode = "edit" }, Modifier.fillMaxWidth().testTag("asuntos-mutation-edit"))
    FaroV5ProductAction("Cambiar estado", { mode = "state" }, Modifier.fillMaxWidth().testTag("asuntos-mutation-transition"), enabled = value.transitions.isNotEmpty())
    FaroV5ProductAction("Posponer vencimiento", { mode = "snooze" }, Modifier.fillMaxWidth().testTag("asuntos-mutation-snooze"))
    if (value.canUndo) FaroV5ProductAction("Deshacer último cambio", {
        port.mutate(FaroV5MatterMutationRequest.Undo)
    }, Modifier.fillMaxWidth().testTag("asuntos-mutation-undo"))
    if (mode.isNotEmpty()) {
        when (mode) {
            "edit" -> {
                OutlinedTextField(title, { title = it.take(160) }, label = { Text("Título") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-mutation-title"))
                OutlinedTextField(detail, { detail = it.take(400) }, label = { Text("Detalle") }, modifier = Modifier.fillMaxWidth().testTag("asuntos-mutation-detail"))
                val priorities = listOf(FaroV5MatterSamplePriority.LOW, FaroV5MatterSamplePriority.NORMAL, FaroV5MatterSamplePriority.HIGH)
                FaroV5ProductTabs(listOf("Baja", "Normal", "Alta"), priorities.indexOf(priority), { priority = priorities[it] }, tagPrefix="asuntos-mutation-priority")
                OutlinedTextField(review, { review = it.take(10) }, label={ Text("Revisión AAAA-MM-DD") }, modifier=Modifier.fillMaxWidth().testTag("asuntos-mutation-review"))
            }
            "state" -> value.transitions.forEach { status ->
                FaroV5ProductAction(if (target == status) "✓ $status" else status, { target = status },
                    Modifier.fillMaxWidth().testTag("asuntos-mutation-target-$status"))
            }
        }
        if (mode != "state") OutlinedTextField(due, { due = it.take(10) }, label={ Text("Vence AAAA-MM-DD") },
            modifier=Modifier.fillMaxWidth().testTag("asuntos-mutation-due"))
        OutlinedTextField(reason, { reason = it.take(400) }, label={ Text("Motivo") },
            modifier=Modifier.fillMaxWidth().testTag("asuntos-mutation-reason"))
        FaroV5ProductAction("Preparar Review del cambio", {
            val request = when (mode) {
                "edit" -> FaroV5MatterMutationRequest.Edit(FaroV5MatterCreateForm(title, detail, priority, review, due), reason)
                "state" -> FaroV5MatterMutationRequest.Transition(target, reason)
                else -> FaroV5MatterMutationRequest.Snooze(due, reason)
            }
            focus.clearFocus(); keyboard?.hide(); port.mutate(request)
        }, Modifier.fillMaxWidth().testTag("asuntos-mutation-submit"), primary = true,
            enabled = reason.isNotBlank() && (mode != "edit" || title.isNotBlank()) && (mode != "state" || target in value.transitions))
    }
}
