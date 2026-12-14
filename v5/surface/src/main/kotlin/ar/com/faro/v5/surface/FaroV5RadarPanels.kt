package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedCard
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Only a native, explicit foreground click should open a read query. */
fun interface FaroV5RadarUiPort {
    fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery?
    fun supports(context: FaroV5RadarContext): Boolean = true
    fun homeOnlyDisclosure(): Boolean = false
}

interface FaroV5RadarUiQuery : AutoCloseable {
    val live: StateFlow<Boolean>
    fun read(): FaroV5RadarResult?
    /** Called off-main only by the opt-in, Home-only DEV presentation. */
    fun revalidateDisplayed(): Boolean = true
}

/** Native owner controls are provided by the host; only :surface owns their Compose lifecycle. */
interface FaroV5RadarNativeControls : FaroV5RadarUiPort, AutoCloseable {
    fun create(): View
    fun revoke()
}

/** A presentation binding only; selection and owner checks still belong to the DEV host. */
class FaroV5ExactMatterRadarMount(val id: String, val factory: () -> FaroV5RadarNativeControls) {
    init { require(id.isNotBlank() && id.length <= 128) }
}

private val NoRadarQueryLive: StateFlow<Boolean> = MutableStateFlow(false)

internal val LocalFaroV5RadarPortFactory =
    staticCompositionLocalOf<(() -> FaroV5RadarNativeControls)?> { null }
internal val LocalFaroV5RadarUiPort = staticCompositionLocalOf<FaroV5RadarUiPort?> { null }
internal val LocalFaroV5OwnerRadarNavigation = staticCompositionLocalOf<(() -> Boolean)?> { null }
internal val LocalFaroV5ShowRadarWithoutSources = staticCompositionLocalOf { false }

internal val LocalProductMatterHomeQuery = staticCompositionLocalOf<(() -> FaroV5RadarUiQuery?)?> { null }
internal val LocalProductMatterNavigation = staticCompositionLocalOf<((String) -> Boolean)?> { null }

fun faroV5RadarCoverageText(result: FaroV5RadarResult): String {
    val label = when (result.coverage) {
        FaroV5RadarCoverage.UNAVAILABLE -> "Cobertura no disponible"
        FaroV5RadarCoverage.STALE -> "Cobertura desactualizada"
        FaroV5RadarCoverage.PARTIAL -> "Cobertura parcial"
        FaroV5RadarCoverage.COMPLETE -> "Cobertura completa"
    }
    val observed = result.sources.values.count {
        it.coverage == FaroV5RadarCoverage.COMPLETE || it.coverage == FaroV5RadarCoverage.PARTIAL
    }
    return "$label · $observed de ${result.sources.size} fuentes vigentes"
}

fun faroV5RadarTraceText(finding: FaroV5RadarFinding): String {
    val source = when (finding.source) {
        FaroV5RadarSource.W01_FINANCE -> "Finanzas"
        FaroV5RadarSource.W02_OBJECTIVES -> "Objetivos"
        FaroV5RadarSource.W03_MATTERS -> "Asuntos"
        FaroV5RadarSource.W04_COMMERCE -> "SmartCompra"
        FaroV5RadarSource.W05_KITCHEN -> "Cocina"
        FaroV5RadarSource.W08_PROJECTION -> "Proyección de saldos"
    }
    val certainty = when (finding.fact.certainty) {
        FaroV5RadarCertainty.OBSERVED -> "Observado"
        FaroV5RadarCertainty.CONDITIONAL -> "Condicional"
    }
    return "$source · $certainty · ${finding.fact.rule}\n" +
        "Consulta: ${finding.observedAt} · Evidencia: ${finding.fact.canonicalEvidenceRef}"
}

@Composable
internal fun FaroV5RadarPanel(inChat: Boolean, exactMatter: FaroV5ExactMatterRadarMount? = null) {
    val factory = if (exactMatter != null) exactMatter.factory else LocalFaroV5RadarPortFactory.current
    val native = remember(factory, exactMatter?.id) { factory?.invoke() }
    val context = when {
        exactMatter != null -> FaroV5RadarContext.Matter(exactMatter.id)
        inChat -> FaroV5RadarContext.Chat()
        else -> FaroV5RadarContext.Home
    }
    val port = (native ?: if (exactMatter == null) LocalFaroV5RadarUiPort.current else null)
        ?.takeIf { it.supports(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (native != null) {
        DisposableEffect(native, lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) native.revoke()
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                native.close()
            }
        }
    }
    if (port == null) {
        if (exactMatter != null) return
        val open = LocalFaroV5OwnerRadarNavigation.current
        if (open == null) {
            // Presentation only: no placeholder query or synthetic result may grant a source.
            if (LocalFaroV5ShowRadarWithoutSources.current) {
                Text("Radar", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Text("Sin fuentes habilitadas")
            }
            return
        }
        var unavailable by remember(open, inChat) { mutableStateOf(false) }
        TextButton(
            onClick = {
                unavailable = !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || !open()
            },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(if (inChat) "Radar de Finanzas desde Chat" else "Radar de Finanzas desde Inicio") }
        if (unavailable) Text("Radar de Finanzas no disponible.")
        return
    }
    var query by remember(port, inChat) { mutableStateOf<FaroV5RadarUiQuery?>(null) }
    var attempted by remember(port, inChat) { mutableStateOf(false) }
    var result by remember(port, inChat) { mutableStateOf<FaroV5RadarResult?>(null) }
    var finished by remember(port, inChat) { mutableStateOf(false) }
    fun clear() {
        query?.close()
        query = null
        attempted = false
        result = null
        finished = false
    }
    val currentQuery by rememberUpdatedState(query)
    DisposableEffect(port, inChat, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) {
                // Invalidate admission immediately; the retained composition observes live=false.
                currentQuery?.close()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            // The view state is being discarded. Do not write Compose state during teardown.
            currentQuery?.close()
        }
    }
    val q = query
    // A fresh query must not inherit NoRadarQueryLive's cached false value.
    val live = if (port.homeOnlyDisclosure()) key(q) {
        (q?.live ?: NoRadarQueryLive).collectAsState().value
    } else (q?.live ?: NoRadarQueryLive).collectAsState().value
    LaunchedEffect(q) {
        if (q == null) return@LaunchedEffect
        try {
            val value = withContext(Dispatchers.IO) {
                try { q.read() } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { null }
            }
            if (query === q && q.live.value && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                result = value
                finished = true
            }
            // A visible temporal observation is never a session-long cache.
            if (port.homeOnlyDisclosure() && value != null &&
                (value.coverage == FaroV5RadarCoverage.PARTIAL || exactMatter != null)) {
                repeat(60) {
                    delay(1_000)
                    val verified = withContext(Dispatchers.IO) { q.revalidateDisplayed() }
                    if (!verified) {
                        if (query === q) clear()
                        return@LaunchedEffect
                    }
                }
            } else delay(60_000)
            if (query === q) clear()
        } finally {
            q.close()
        }
    }
    LaunchedEffect(q, live) {
        if (q != null && !live && query === q &&
            (!port.homeOnlyDisclosure() || !q.live.value)
        ) clear()
    }

    val compact = !inChat && exactMatter == null && LocalFaroV5ProductVisual.current
    if (!inChat && !compact) Text("Radar", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (native != null) AndroidView(factory = { native.create() }, modifier = Modifier.fillMaxWidth())
    TextButton(
        onClick = {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                clear()
                query = port.begin(context)
                attempted = true
                finished = query == null
            }
        },
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(when {
            exactMatter != null -> "Consultar Radar de este asunto"
            inChat -> "Consultar Radar en Chat"
            port.homeOnlyDisclosure() -> "Consultar Objetivos en Inicio"
            else -> "Consultar Radar en Inicio"
        })
    }
    val matterQuery = if (!inChat && exactMatter == null) LocalProductMatterHomeQuery.current else null
    if (matterQuery != null) TextButton(
        onClick = {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                clear()
                query = matterQuery()
                attempted = true
                finished = query == null
            }
        },
        modifier = Modifier.heightIn(min = 48.dp),
    ) { Text("Consultar Asuntos en Inicio") }
    if (!attempted) {
        if (compact) Text("Consultá las fuentes para ver tus prioridades.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val visible = if (q != null && live && q.live.value &&
        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    ) result else null
    if (inChat) {
        // Keep the authorized disclosure inside the current Chat composition.
        Text("Radar contextual", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Column(Modifier.fillMaxWidth().heightIn(max = 176.dp).verticalScroll(rememberScrollState())) {
            FaroV5RadarResults(visible, finished, showTrace = true)
        }
        TextButton(onClick = { clear() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cerrar consulta") }
    } else {
        val navigate = if (matterQuery != null) LocalProductMatterNavigation.current else null
        // Expansion belongs to this live query only and never grants admission.
        key(q) {
            FaroV5RadarResults(visible, finished,
                showTrace = exactMatter != null || port.homeOnlyDisclosure(), compactHome = compact,
                openMatter = if (navigate == null) null else { id ->
                    if (q != null && query === q && q.live.value &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && navigate(id)) clear()
                })
        }
    }
}

@Composable
private fun FaroV5RadarResults(value: FaroV5RadarResult?, finished: Boolean, showTrace: Boolean,
    openMatter: ((String) -> Unit)? = null,
    compactHome: Boolean = false,
) {
    if (value == null) {
        Text(if (finished) "Radar no disponible" else "Consultando fuentes locales…")
        return
    }
    Text(faroV5RadarCoverageText(value),
        style = if (compactHome) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge)
    if (value.findings.isEmpty()) Text(
        if (value.coverage == FaroV5RadarCoverage.UNAVAILABLE || value.coverage == FaroV5RadarCoverage.STALE) {
            "No hay una lectura vigente para evaluar."
        } else "Sin hallazgos en las fuentes consultadas.",
    )
    var expanded by remember(value) { mutableStateOf(false) }
    val visibleFindings = if (compactHome && !expanded) value.findings.take(2) else value.findings
    visibleFindings.forEachIndexed { index, it ->
        if (compactHome) {
            FaroV5HomeFindingCard(index, it, showTrace, openMatter)
        } else Column(Modifier.fillMaxWidth()) {
            Text(it.fact.explanation, style = MaterialTheme.typography.bodyLarge)
            if (showTrace) Text(faroV5RadarTraceText(it))
            val id = it.fact.matterId
            if (openMatter != null && it.source == FaroV5RadarSource.W03_MATTERS && id != null) {
                TextButton(onClick = { openMatter(id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Abrir ${it.fact.explanation.removePrefix("Asunto vencido: ")}")
                }
            }
        }
    }
    if (compactHome && value.findings.size > 2) TextButton(
        onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp),
    ) { Text(if (expanded) "Ver menos" else "Ver todas (${value.findings.size})") }
}

/** Visual detail only; the canonical observation stays under the same live-query gate. */
@Composable
private fun FaroV5HomeFindingCard(
    index: Int, finding: FaroV5RadarFinding, showTrace: Boolean, openMatter: ((String) -> Unit)?,
) {
    var traceOpen by remember(finding) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val overdue = finding.fact.explanation.startsWith("Asunto vencido: ") ||
        finding.fact.explanation.startsWith("Objetivo vencido: ")
    val accent = if (overdue) colors.error else colors.primary
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("home-priority-" + index),
        colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceContainerLow),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    if (index < 2) Text(
                        if (index == 0) "Prioridad principal" else "Prioridad secundaria",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(finding.fact.explanation, style = MaterialTheme.typography.titleSmall)
                    if (overdue) Text("Vencido", color = accent, style = MaterialTheme.typography.labelSmall)
                }
            }
            val id = finding.fact.matterId
            val matter = openMatter != null && finding.source == FaroV5RadarSource.W03_MATTERS && id != null
            val openAction: @Composable () -> Unit = {
                if (matter && id != null) TextButton(onClick = { openMatter?.invoke(id) },
                    modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Abrir " + finding.fact.explanation.removePrefix("Asunto vencido: "))
                }
            }
            val traceAction: @Composable () -> Unit = {
                if (showTrace) TextButton(onClick = { traceOpen = !traceOpen },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home-priority-evidence-" + index)) {
                    Text(if (traceOpen) "Ocultar evidencia" else "Ver evidencia")
                }
            }
            // Distinct buttons retain the exact matter selection gesture and the trace disclosure.
            if (matter && showTrace && LocalDensity.current.fontScale <= 1.2f) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { openAction() }
                    traceAction()
                }
            } else {
                openAction()
                traceAction()
            }
            if (showTrace && traceOpen) Text(faroV5RadarTraceText(finding),
                modifier = Modifier.testTag("home-priority-trace-" + index),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
