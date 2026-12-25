package ar.com.faro.v5.surface

import android.content.pm.ApplicationInfo
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.StateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// Navigation targets and scope labels are not data grants.
enum class FaroV5AgendaSource(val label: String, val destination: FaroV5ShellDestination) {
    MATTER("Asuntos", FaroV5ShellDestination.ASUNTOS),
    KITCHEN("Cocina", FaroV5ShellDestination.COCINA),
    FINANCE("Finanzas", FaroV5ShellDestination.FINANZAS),
    OBJECTIVE("Objetivos", FaroV5ShellDestination.OBJETIVOS),
}
private val agendaLocale = Locale("es", "AR")
private val agendaDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' uuuu", agendaLocale)
private val agendaShortDate = DateTimeFormatter.ofPattern("d MMM uuuu", agendaLocale)
internal fun faroAgendaWeek(date: LocalDate): List<LocalDate> {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(7) { monday.plusDays(it.toLong()) }
}

enum class FaroV5AgendaPriority { HIGH, NORMAL, LOW, UNKNOWN, NONE }
data class FaroV5AgendaOccurrence(
    val source: FaroV5AgendaSource, val id: String, val date: LocalDate, val time: LocalTime?,
    val title: String, val status: String, val priority: FaroV5AgendaPriority = FaroV5AgendaPriority.NONE,
) {
    init {
        require(id.isNotBlank() && id.length <= 512)
        require(title.isNotBlank() && title.length <= 512)
        require(status.isNotBlank() && status.length <= 160)
    }
}
data class FaroV5AgendaPage(
    val source: FaroV5AgendaSource, val week: LocalDate, val covered: Set<LocalDate>,
    val scope: String, val rows: List<FaroV5AgendaOccurrence>,
) {
    init {
        require(week.dayOfWeek == DayOfWeek.MONDAY && covered.all { it in faroAgendaWeek(week) })
        require(scope.isNotBlank() && scope.length <= 240)
        require(rows.size <= 200 && rows.all { it.source == source && it.date in covered })
        require(rows.map { it.id }.distinct().size == rows.size)
    }
}
sealed interface FaroV5AgendaReadState {
    data object NotConsulted : FaroV5AgendaReadState
    data object Loading : FaroV5AgendaReadState
    data object Unavailable : FaroV5AgendaReadState
    data object Revoked : FaroV5AgendaReadState
    data class Ready(val page: FaroV5AgendaPage) : FaroV5AgendaReadState
}
interface FaroV5AgendaReadPort {
    val state: StateFlow<Map<FaroV5AgendaSource, FaroV5AgendaReadState>>
    fun enter(week: LocalDate)
    fun leave()
    fun consult(source: FaroV5AgendaSource, week: LocalDate)
    fun revoke(source: FaroV5AgendaSource)
    fun revokeAll()
}
fun faroAgendaTimedDate(epochMillis: Long, zone: ZoneId): Pair<LocalDate, LocalTime> =
    Instant.ofEpochMilli(epochMillis).atZone(zone).let { it.toLocalDate() to it.toLocalTime() }

fun faroAgendaVisibleRows(states: Map<FaroV5AgendaSource, FaroV5AgendaReadState>, week: LocalDate): List<FaroV5AgendaOccurrence> =
    states.mapNotNull { (source, state) ->
        (state as? FaroV5AgendaReadState.Ready)?.page?.takeIf { it.week == week && it.source == source }
    }.flatMap { it.rows }.sortedWith(compareBy<FaroV5AgendaOccurrence> { it.date }
        .thenBy { it.time ?: LocalTime.MAX }.thenBy { it.source.ordinal }.thenBy { it.id })

fun faroAgendaCoveredDay(state: FaroV5AgendaReadState?, week: LocalDate, date: LocalDate): Boolean =
    (state as? FaroV5AgendaReadState.Ready)?.page?.let { it.week == week && date in it.covered } == true


// Synthetic preview only. No production type, owner, port, receipt or data read.
enum class FaroV5AgendaPreview { PARTIAL, COMPLETE_EMPTY, UNAVAILABLE }
private data class AgendaExample(
    val id: String, val date: LocalDate, val time: LocalTime?, val source: FaroV5AgendaSource,
    val title: String, val status: String, val tone: FaroV5ProductIndicatorTone,
)
private val exampleToday = LocalDate.of(2026, 12, 25)
private fun agendaExamples() = listOf(
    AgendaExample("matter", exampleToday, LocalTime.of(9,0), FaroV5AgendaSource.MATTER,
        "Revisar un asunto pendiente", "Requiere atención", FaroV5ProductIndicatorTone.PREVENTIVE),
    AgendaExample("menu", exampleToday, LocalTime.of(13,0), FaroV5AgendaSource.KITCHEN,
        "Menú del día", "Planificado", FaroV5ProductIndicatorTone.NEUTRAL),
    AgendaExample("finance", exampleToday, null, FaroV5AgendaSource.FINANCE,
        "Cuota próxima a vencer", "Vencimiento registrado", FaroV5ProductIndicatorTone.NEUTRAL),
    AgendaExample("objective", exampleToday.plusDays(1), null, FaroV5AgendaSource.OBJECTIVE,
        "Revisar avance de objetivo", "Revisión prevista", FaroV5ProductIndicatorTone.NEUTRAL),
    AgendaExample("prep", exampleToday.plusDays(2), LocalTime.of(12,30), FaroV5AgendaSource.KITCHEN,
        "Preparación sin confirmar", "Planificado", FaroV5ProductIndicatorTone.NEUTRAL),
).sortedWith(compareBy<AgendaExample> { it.date }.thenBy { it.time ?: LocalTime.MAX }.thenBy { it.id })

@Composable
internal fun FaroV5AgendaSurface(onNavigate: (FaroV5ShellDestination) -> Unit, readPort: FaroV5AgendaReadPort? = null) =
    FaroV5AgendaPresentation(null, onNavigate, readPort)

@Composable
private fun FaroV5AgendaPresentation(preview: FaroV5AgendaPreview?, onNavigate: ((FaroV5ShellDestination) -> Unit)?, readPort: FaroV5AgendaReadPort? = null) {
    require(preview == null || readPort == null)
    require((preview == null) == (onNavigate != null))
    FaroV5PresentationTheme(productVisual = true) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            AgendaContent(preview, onNavigate, readPort)
        }
    }
}

@Composable
private fun AgendaContent(preview: FaroV5AgendaPreview?, onNavigate: ((FaroV5ShellDestination) -> Unit)?, readPort: FaroV5AgendaReadPort?) {
    val today = if (preview == null) LocalDate.now() else exampleToday
    var date by remember(preview) { mutableStateOf(today) }
    var filter by remember(preview) { mutableStateOf(0) }
    var sourcesExpanded by remember(preview) { mutableStateOf(false) }
    var planExpanded by remember(preview) { mutableStateOf(false) }
    var exampleDetail by remember(preview, date, filter) { mutableStateOf<String?>(null) }
    val days = faroAgendaWeek(date)
    val week = days.first()
    val sources = FaroV5AgendaSource.entries
    val states = if (readPort != null) readPort.state.collectAsState().value else emptyMap()
    DisposableEffect(readPort,week) {
        readPort?.enter(week)
        onDispose { readPort?.leave() }
    }
    val realRows = faroAgendaVisibleRows(states,week)
    val shownReal = realRows.filter { it.date == date && (filter == 0 || it.source == sources[filter-1]) }
    val selectedSources = if (filter == 0) sources.toList() else listOf(sources[filter-1])
    val selectedCovered = selectedSources.count { faroAgendaCoveredDay(states[it],week,date) }
    val anyReady = states.values.any { it is FaroV5AgendaReadState.Ready && it.page.week == week }
    val anyLoading = states.values.any { it == FaroV5AgendaReadState.Loading }
    fun shift(next: LocalDate) { readPort?.revokeAll(); date = next }

    val examples = if (preview == FaroV5AgendaPreview.PARTIAL) agendaExamples() else emptyList()
    val shown = examples.filter { it.date == date && (filter == 0 || it.source == sources[filter-1]) }
    val coverage = when (preview) {
        FaroV5AgendaPreview.PARTIAL -> "Cobertura parcial · ejemplo"
        FaroV5AgendaPreview.COMPLETE_EMPTY -> "Cobertura completa · ejemplo"
        else -> when { anyReady -> "Cobertura parcial · fuentes autorizadas"; anyLoading -> "Consultando fuente"; else -> "Cobertura no disponible" }
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(FaroV5Spacing.medium).testTag("agenda-m3"),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (preview != null) Text("Vista de prueba · datos de ejemplo", Modifier.testTag("agenda-preview"),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        Text("Organizá tu semana", style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground)
        Text("Tus compromisos y vencimientos, en un solo lugar.", color = MaterialTheme.colorScheme.onBackground)
        FaroV5ProductCard(Modifier.testTag("agenda-week"), featured = true) {
            FaroV5ProductSectionTitle("${days.first().format(agendaShortDate)} – ${days.last().format(agendaShortDate)}",
                Modifier.testTag("agenda-week-label"))
            if (LocalDensity.current.fontScale >= 1.5f) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FaroV5ProductAction("Anterior", { shift(days.first().minusWeeks(1)) },
                        Modifier.fillMaxWidth().testTag("agenda-prev"))
                    FaroV5ProductAction("Siguiente", { shift(days.first().plusWeeks(1)) },
                        Modifier.fillMaxWidth().testTag("agenda-next"))
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FaroV5ProductAction("Anterior", { shift(days.first().minusWeeks(1)) },
                    Modifier.weight(1f).testTag("agenda-prev"))
                FaroV5ProductAction("Siguiente", { shift(days.first().plusWeeks(1)) },
                    Modifier.weight(1f).testTag("agenda-next"))
            }
            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                val columns = if (LocalDensity.current.fontScale >= 1.5f) 2 else if (maxWidth >= 360.dp) 7 else 4
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { day ->
                                val dark = LocalFaroV5ProductDarkTheme.current
                                val palette = FaroV5ProductPalette
                                val selected = day == date
                                Box(Modifier.weight(1f).heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(FaroV5ProductGeometry.chipRadiusDp.dp))
                                    .background(Color((if (selected) palette.selectedChip else palette.low).resolve(dark)))
                                    .border(1.dp, Color(palette.outline.resolve(dark)),
                                        RoundedCornerShape(FaroV5ProductGeometry.chipRadiusDp.dp))
                                    .selectable(selected, role = Role.Tab, onClick = { date = day })
                                    .semantics { contentDescription = day.format(agendaDate) }
                                    .testTag("agenda-day-$day").padding(4.dp),
                                    contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(day.format(DateTimeFormatter.ofPattern("EEE", agendaLocale)) + "\n" + day.dayOfMonth,
                                            color = if (selected) Color(palette.selectedInk.resolve(dark))
                                                else MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                                        if (examples.any { it.date == day }) Text("•",
                                            Modifier.testTag("agenda-example-dot-$day"),
                                            color = if (selected) Color(palette.selectedInk.resolve(dark)) else MaterialTheme.colorScheme.primary)
                                        if (realRows.any { it.date == day }) Text("•",
                                            Modifier.testTag("agenda-real-dot-$day"),
                                            color = if (selected) Color(palette.selectedInk.resolve(dark)) else MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Text(date.format(agendaDate), Modifier.testTag("agenda-selected-date"),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val labels = listOf("Todos") + sources.map { it.label }
        FaroV5ProductTabs(labels.take(3), if (filter < 3) filter else -1, { filter = it }, tagPrefix = "agenda-filter")
        FaroV5ProductTabs(labels.drop(3), filter - 3, { filter = it + 3 }, tagPrefix = "agenda-filter-extra")
        FaroV5ProductCard {
            FaroV5ProductStatusLabel(coverage, FaroV5ProductIndicatorTone.UNAVAILABLE, Modifier.testTag("agenda-coverage"))
            FaroV5ProductDetailLink(if (sourcesExpanded) "Ocultar fuentes" else "Ver fuentes",
                { sourcesExpanded = !sourcesExpanded }, Modifier.testTag("agenda-sources-toggle"))
            if (sourcesExpanded) {
                sources.forEach { source ->
                    val sourceCoverage = when (preview) {
                        FaroV5AgendaPreview.COMPLETE_EMPTY -> "Ejemplo sin compromisos"
                        FaroV5AgendaPreview.PARTIAL -> if (examples.any { it.source == source }) "Ejemplos · alcance parcial" else "No consultada"
                        else -> when (val state = states[source]) {
                            FaroV5AgendaReadState.Loading -> "Consultando"
                            FaroV5AgendaReadState.Unavailable -> "No disponible o no autorizada"
                            FaroV5AgendaReadState.Revoked -> "Consulta revocada"
                            is FaroV5AgendaReadState.Ready -> if (state.page.week != week) "No consultada"
                                else if (!faroAgendaCoveredDay(state,week,date)) "Fecha fuera del alcance consultado"
                                else if (state.page.rows.none { it.date == date }) "Sin compromisos en este alcance"
                                else "Consultada · alcance acotado"
                            else -> "No consultada"
                        }
                    }
                    Text("${source.label}: $sourceCoverage", Modifier.testTag("agenda-source-${source.name}"),
                        color = MaterialTheme.colorScheme.onSurface)
                    if (preview == null && readPort != null) {
                        val ready = (states[source] as? FaroV5AgendaReadState.Ready)?.page?.takeIf { it.week == week }
                        if (ready != null) Text(ready.scope, Modifier.testTag("agenda-scope-${source.name}"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val label = if (source == FaroV5AgendaSource.FINANCE) "Consultar Finanzas · pesos · mes actual"
                            else "Consultar ${source.label}"
                        FaroV5ProductAction(label,{ readPort.consult(source,week) },
                            Modifier.fillMaxWidth().testTag("agenda-consult-${source.name}"),
                            enabled = states[source] != FaroV5AgendaReadState.Loading)
                        if (ready != null || states[source] == FaroV5AgendaReadState.Loading)
                            FaroV5ProductDetailLink("Revocar ${source.label}",{ readPort.revoke(source) },
                                Modifier.testTag("agenda-revoke-${source.name}"))
                    }
                }
            }
        }
        FaroV5ProductSectionTitle(if (date == today) "Para hoy" else "Compromisos del día")
        FaroV5ProductDetailLink(if (planExpanded) "Cerrar planificación" else "Planificar",
            { planExpanded = !planExpanded }, Modifier.testTag("agenda-plan"))
        if (planExpanded) FaroV5ProductCard {
            Text("Elegí el módulo de origen. Cada uno mantiene su autorización y revisión.")
            sources.forEach { source ->
                FaroV5ProductAction("Ir a ${source.label}", { onNavigate?.invoke(source.destination) },
                    Modifier.fillMaxWidth().testTag("agenda-plan-${source.name}"), enabled = onNavigate != null)
            }
        }
        if (shown.isEmpty() && shownReal.isEmpty()) FaroV5ProductCard(Modifier.testTag("agenda-empty")) {
            Text(when (preview) {
                FaroV5AgendaPreview.COMPLETE_EMPTY -> "No hay compromisos en este ejemplo."
                FaroV5AgendaPreview.PARTIAL -> "No hay ejemplos visibles. La cobertura sigue siendo parcial."
                else -> when {
                    !anyReady && !anyLoading -> "No hay información verificada para mostrar. Consultá una fuente."
                    anyLoading && !anyReady -> "Consultando. Todavía no hay información verificada."
                    selectedCovered == 0 -> "Fecha o fuente fuera del alcance consultado. Cobertura parcial."
                    else -> "Sin compromisos en el alcance consultado para este día. Cobertura parcial."
                }
            }, color = MaterialTheme.colorScheme.onSurface)
        }
        shown.forEach { item ->
            FaroV5ProductCard(Modifier.testTag("agenda-row-${item.id}")) {
                Text(item.source.label + " · " + (item.time?.toString() ?: "Todo el día"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                FaroV5ProductStatusLabel(item.status, item.tone, Modifier.testTag("agenda-priority-${item.id}"))
                FaroV5ProductDetailLink("Ver origen (ejemplo)", { exampleDetail = if (exampleDetail == item.id) null else item.id },
                    Modifier.testTag("agenda-detail-${item.id}"))
                if (exampleDetail == item.id) Text("Ejemplo de ${item.source.label}. El detalle real necesita su propia autorización.",
                    Modifier.testTag("agenda-detail-open"), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        shownReal.forEach { item ->
            FaroV5ProductCard(Modifier.testTag("agenda-real-row-${item.id}")) {
                Text(item.source.label + " · " + (item.time?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "Todo el día"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                FaroV5ProductStatusLabel(item.status,FaroV5ProductIndicatorTone.NEUTRAL)
                if(item.priority != FaroV5AgendaPriority.NONE) {
                    val dark=LocalFaroV5ProductDarkTheme.current
                    val color=when(item.priority) {
                        FaroV5AgendaPriority.HIGH -> Color(FaroV5ProductPalette.critical.resolve(dark))
                        FaroV5AgendaPriority.NORMAL -> Color(FaroV5ProductPalette.attention.resolve(dark))
                        FaroV5AgendaPriority.LOW -> LocalFaroV5SemanticColors.current.onSuccessContainer
                        else -> Color(FaroV5ProductPalette.unavailable.resolve(dark))
                    }
                    val label=when(item.priority) {
                        FaroV5AgendaPriority.HIGH -> "Alta"
                        FaroV5AgendaPriority.NORMAL -> "Normal"
                        FaroV5AgendaPriority.LOW -> "Baja"
                        else -> "No registrada"
                    }
                    Text("Prioridad: $label", color=color, modifier=Modifier.testTag("agenda-real-priority-${item.id}"))
                }
                FaroV5ProductDetailLink("Abrir ${item.source.label}",{ onNavigate?.invoke(item.source.destination) },
                    Modifier.testTag("agenda-real-origin-${item.id}"),enabled=onNavigate!=null)
            }
        }
        Text("Lectura de agenda · editar y confirmar desde el módulo de origen.",
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodySmall)
    }
}

/** Debug-only test fixture host. The launcher cannot supply a preview. */
class FaroV5AgendaPreviewTestHost private constructor(
    private val activity: ComponentActivity, initial: FaroV5AgendaPreview,
) {
    private val preview = mutableStateOf(initial)
    fun show(next: FaroV5AgendaPreview) { verify(activity); preview.value = next }
    companion object {
        @JvmStatic
        fun install(activity: ComponentActivity, initial: FaroV5AgendaPreview): FaroV5AgendaPreviewTestHost {
            verify(activity)
            val host = FaroV5AgendaPreviewTestHost(activity, initial)
            activity.setContent {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    FaroV5AgendaPresentation(host.preview.value, null)
                }
            }
            return host
        }
        private fun verify(activity: ComponentActivity) {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                !activity.isFinishing && !activity.isDestroyed)
        }
    }
}
