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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// M3 only. These sources are navigation targets, not data grants.
internal enum class FaroV5AgendaSource(val label: String, val destination: FaroV5ShellDestination) {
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
internal fun FaroV5AgendaSurface(onNavigate: (FaroV5ShellDestination) -> Unit) =
    FaroV5AgendaPresentation(null, onNavigate)

@Composable
private fun FaroV5AgendaPresentation(preview: FaroV5AgendaPreview?, onNavigate: ((FaroV5ShellDestination) -> Unit)?) {
    require((preview == null) == (onNavigate != null))
    FaroV5PresentationTheme(productVisual = true) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            AgendaContent(preview, onNavigate)
        }
    }
}

@Composable
private fun AgendaContent(preview: FaroV5AgendaPreview?, onNavigate: ((FaroV5ShellDestination) -> Unit)?) {
    val today = if (preview == null) LocalDate.now() else exampleToday
    var date by remember(preview) { mutableStateOf(today) }
    var filter by remember(preview) { mutableStateOf(0) }
    var sourcesExpanded by remember(preview) { mutableStateOf(false) }
    var planExpanded by remember(preview) { mutableStateOf(false) }
    var exampleDetail by remember(preview, date, filter) { mutableStateOf<String?>(null) }
    val days = faroAgendaWeek(date)
    val sources = FaroV5AgendaSource.entries
    val examples = if (preview == FaroV5AgendaPreview.PARTIAL) agendaExamples() else emptyList()
    val shown = examples.filter { it.date == date && (filter == 0 || it.source == sources[filter-1]) }
    val coverage = when (preview) {
        FaroV5AgendaPreview.PARTIAL -> "Cobertura parcial · ejemplo"
        FaroV5AgendaPreview.COMPLETE_EMPTY -> "Cobertura completa · ejemplo"
        else -> "Cobertura no disponible"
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
                    FaroV5ProductAction("Anterior", { date = days.first().minusWeeks(1) },
                        Modifier.fillMaxWidth().testTag("agenda-prev"))
                    FaroV5ProductAction("Siguiente", { date = days.first().plusWeeks(1) },
                        Modifier.fillMaxWidth().testTag("agenda-next"))
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FaroV5ProductAction("Anterior", { date = days.first().minusWeeks(1) },
                    Modifier.weight(1f).testTag("agenda-prev"))
                FaroV5ProductAction("Siguiente", { date = days.first().plusWeeks(1) },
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
                        else -> "No consultada"
                    }
                    Text("${source.label}: $sourceCoverage", Modifier.testTag("agenda-source-${source.name}"),
                        color = MaterialTheme.colorScheme.onSurface)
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
        if (shown.isEmpty()) FaroV5ProductCard(Modifier.testTag("agenda-empty")) {
            Text(when (preview) {
                FaroV5AgendaPreview.COMPLETE_EMPTY -> "No hay compromisos en este ejemplo."
                FaroV5AgendaPreview.PARTIAL -> "No hay ejemplos visibles. La cobertura sigue siendo parcial."
                else -> "No se consultaron fuentes. No hay información verificada para mostrar."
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
