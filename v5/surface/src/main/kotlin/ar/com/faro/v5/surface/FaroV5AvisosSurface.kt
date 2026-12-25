package ar.com.faro.v5.surface

import android.content.pm.ApplicationInfo
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

/** S3.A4 read-only projection. Only the canonical Auxiliary owner supplies items. */
enum class FaroV5AvisoImportance { REQUIERE_ATENCION, INFORMATIVO }

data class FaroV5AvisoItem(
    val opaqueId: String,
    val summary: String,
    val importance: FaroV5AvisoImportance,
    val ownerRevision: Long? = null,
    /** Current canonical owner attention; exposed only in authorized W03 DEV. */
    val ownerSeen: Boolean? = null,
) {
    init {
        require(opaqueId.isNotBlank())
        require(summary.isNotBlank())
        require(summary.length <= 512)
    }
}

data class FaroV5AvisosPage(
    val items: List<FaroV5AvisoItem>,
    val complete: Boolean,
) {
    init {
        require(items.size <= 100)
        require(items.map { it.opaqueId }.distinct().size == items.size)
    }
}

interface FaroV5AvisosReadPort {
    val invalidations: Flow<Unit>
    /** null is UNAVAILABLE, not empty. No read can mutate attention or OS delivery. */
    suspend fun readNotices(): FaroV5AvisosPage?
    /** No mutation in standard Avisos. W03 explicitly installs a reviewed click port. */
    val supportsReviewedAttention: Boolean get() = false
    suspend fun actAfterReviewedClick(id: String, revision: Long, seen: Boolean): String? = null
}

sealed interface FaroV5ProductAvisosState {
    data object Idle : FaroV5ProductAvisosState
    data object Reading : FaroV5ProductAvisosState
    data object Unavailable : FaroV5ProductAvisosState
    data class Admitted(val page: FaroV5AvisosPage, val revision: Long) : FaroV5ProductAvisosState
}

/** ProductFirst never consults on composition. Explicit gestures are scoped to this screen. */
interface FaroV5ProductExplicitAvisosReadPort : FaroV5AvisosReadPort {
    val productState: StateFlow<FaroV5ProductAvisosState>
    fun requestRead()
    fun revoke()
}

object FaroV5AvisosSurfacePolicy {
    @JvmStatic
    fun message(page: FaroV5AvisosPage): String = when {
        !page.complete -> "Cobertura parcial: pueden existir más avisos."
        page.items.isEmpty() -> "No hay avisos abiertos."
        else -> "Avisos abiertos de la fuente autorizada."
    }

    /**
     * An explicit local summary of the CURRENT admitted page, not an AI summary.
     * No item text, opaque identifiers, timestamps or new owner reads escape.
     */
    @JvmStatic
    fun summary(page: FaroV5AvisosPage): String {
        val urgent = page.items.count {
            it.importance == FaroV5AvisoImportance.REQUIERE_ATENCION
        }
        val other = page.items.size - urgent
        val coverage = if (page.complete)
            "Cobertura completa de la fuente autorizada."
        else
            "Cobertura parcial: pueden existir más avisos."
        return "Resumen solicitado: $urgent requieren atención y " +
            "$other informativos en la página autorizada. $coverage"
    }
}

/** Each owner invalidation changes this epoch even when the next page equals the old page. */
private data class FaroV5AvisosReadState(
    val page: FaroV5AvisosPage?,
    val authorizationEpoch: Long,
)

/** Never render cached notices across generation, readiness or owner changes. */
@Composable
fun FaroV5AvisosScreen(readPort: FaroV5AvisosReadPort?) {
    val readState by produceState(
        initialValue = FaroV5AvisosReadState(null, 0L),
        key1 = readPort,
    ) {
        if (readPort != null) {
            var epoch = 0L
            readPort.invalidations.onStart { emit(Unit) }.collectLatest {
                epoch += 1L
                value = FaroV5AvisosReadState(null, epoch)
                val currentPage = try {
                    withContext(Dispatchers.IO) { readPort.readNotices() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                value = FaroV5AvisosReadState(currentPage, epoch)
            }
        }
    }
    val current = readState.page
    val scope = rememberCoroutineScope()
    var reviewed by remember(readPort, current, readState.authorizationEpoch) {
        mutableStateOf<Pair<String, Boolean>?>(null)
    }
    var receipt by remember(readPort, current, readState.authorizationEpoch) {
        mutableStateOf<String?>(null)
    }
    // Consent never survives an invalidation, even if the new page is equal by value.
    var summaryRequested by remember(readPort, current, readState.authorizationEpoch) {
        mutableStateOf(false)
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(FaroV5Spacing.large),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium),
    ) {
        Text(
            "Avisos",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        if (current == null) {
            Text("Avisos no disponibles. No se consultaron datos.")
        } else {
            Text(FaroV5AvisosSurfacePolicy.message(current))
            Button(onClick = { summaryRequested = true }) {
                Text("Ver resumen local")
            }
            if (summaryRequested) {
                Text(FaroV5AvisosSurfacePolicy.summary(current))
            }
            receipt?.let { Text(it) }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
            ) {
                items(current.items, key = { it.opaqueId }) { item ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = FaroV5Spacing.small)) {
                        Text(
                            if (item.importance == FaroV5AvisoImportance.REQUIERE_ATENCION)
                                "Requiere atención" else "Informativo",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(item.summary, style = MaterialTheme.typography.bodyLarge)
                        item.ownerSeen?.let { seen -> Text(if (seen) "Visto" else "Sin leer") }
                        val port = readPort
                        val revision = item.ownerRevision
                        if (port?.supportsReviewedAttention == true && revision != null) {
                            for (seen in listOf(true, false)) {
                                val request = item.opaqueId to seen
                                if (reviewed == request) {
                                    Text(if (seen) "Revisar: marcar visto" else "Revisar: descartar aviso")
                                    Button(onClick = {
                                        reviewed = null
                                        scope.launch {
                                            val result = try {
                                                withContext(Dispatchers.IO) {
                                                    port.actAfterReviewedClick(item.opaqueId, revision, seen)
                                                }
                                            } catch (cancel: CancellationException) {
                                                throw cancel
                                            } catch (_: Exception) { null }
                                            receipt = result ?: "Acción no confirmada. Volvé a consultar."
                                        }
                                    }) { Text(if (seen) "Confirmar visto" else "Confirmar descarte") }
                                    Button(onClick = { reviewed = null }) { Text("Cancelar") }
                                } else if (reviewed == null) {
                                    Button(onClick = { reviewed = request }) {
                                        Text(if (seen) "Revisar visto" else "Revisar descarte")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


/** Presentation-only M3 samples. No grant, owner, receipt, or real data. */
sealed interface FaroV5AvisosProductPreview {
    data object Denied : FaroV5AvisosProductPreview
    data object Unavailable : FaroV5AvisosProductPreview
    data class Sample(val page: FaroV5AvisosPage) : FaroV5AvisosProductPreview
}

/**
 * ProductFirst surface: actual admission must be explicit. Synthetic preview
 * stays completely separate and cannot receive a port or trigger owner reads.
 * Legacy FaroV5AvisosScreen and its reviewed-attention path remain unchanged.
 */
@Composable
fun FaroV5ProductAvisosSurface(
    preview: FaroV5AvisosProductPreview? = null,
    readPort: FaroV5ProductExplicitAvisosReadPort? = null,
) {
    require(preview == null || readPort == null)
    val state = if (readPort != null) readPort.productState.collectAsState().value
        else FaroV5ProductAvisosState.Idle
    FaroV5PresentationTheme(productVisual = true) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            FaroV5ProductAvisosContent(preview, state, readPort?.let { { it.requestRead() } })
        }
    }
}

@Composable
private fun FaroV5ProductAvisosContent(
    preview: FaroV5AvisosProductPreview?,
    state: FaroV5ProductAvisosState,
    request: (() -> Unit)?,
) {
    val page = (preview as? FaroV5AvisosProductPreview.Sample)?.page
        ?: (state as? FaroV5ProductAvisosState.Admitted)?.page
    var filter by remember(preview, state) { mutableStateOf(0) }
    var summaryRequested by remember(preview, state) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // Page changes, including revocation, discard both filter and local summary.
    Column(
        Modifier.fillMaxSize().testTag("avisos-m3")
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (preview is FaroV5AvisosProductPreview.Sample) Text(
            "Vista de prueba · Datos sintéticos. No representan tus avisos.",
            modifier = Modifier.testTag("avisos-preview"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text("Tu bandeja de avisos", style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() })
        Text("Lo que FARO necesita comunicarte, en un solo lugar.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (page == null) {
            FaroV5ProductCard(Modifier.testTag("avisos-unavailable"), featured = true) {
                FaroV5ProductStatusLabel(
                    when {
                        state == FaroV5ProductAvisosState.Reading -> "Consultando"
                        preview == FaroV5AvisosProductPreview.Denied -> "Consulta no autorizada"
                        state == FaroV5ProductAvisosState.Unavailable -> "Consulta no autorizada o no disponible"
                        else -> "Avisos no disponibles"
                    },
                    FaroV5ProductIndicatorTone.UNAVAILABLE,
                    Modifier.testTag("avisos-source"),
                ) { color -> Box(Modifier.size(8.dp).background(color, CircleShape)) }
                Text(when (state) {
                    FaroV5ProductAvisosState.Reading -> "Consultando la fuente autorizada…"
                    FaroV5ProductAvisosState.Unavailable -> "No se pudo verificar la consulta."
                    else -> "No se consultaron avisos."
                }, style = MaterialTheme.typography.titleMedium)
                Text("Esto no significa que no haya avisos pendientes.",
                    style = MaterialTheme.typography.bodyMedium)
                FaroV5ProductAction("Consultar avisos", { request?.invoke() }, Modifier.fillMaxWidth().testTag("avisos-consult"),
                    primary = true, enabled = request != null && state != FaroV5ProductAvisosState.Reading)
            }
        } else {
            if (request != null) {
                Text("Fuente autorizada · Avisos abiertos", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("avisos-source"))
            }
            val attention = page.items.count { it.importance == FaroV5AvisoImportance.REQUIERE_ATENCION }
            val info = page.items.size - attention
            FaroV5ProductCard(Modifier.testTag("avisos-summary"), featured = true) {
                FaroV5ProductSectionTitle("Resumen local")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (LocalDensity.current.fontScale >= 1.5f || maxWidth < 300.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                            AvisosCount(attention, "Requieren atención", FaroV5ProductIndicatorTone.PREVENTIVE, "attention")
                            AvisosCount(info, "Informativos", FaroV5ProductIndicatorTone.NEUTRAL, "info")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium)) {
                            Column(Modifier.weight(1f)) {
                                AvisosCount(attention, "Requieren atención", FaroV5ProductIndicatorTone.PREVENTIVE, "attention")
                            }
                            Column(Modifier.weight(1f)) {
                                AvisosCount(info, "Informativos", FaroV5ProductIndicatorTone.NEUTRAL, "info")
                            }
                        }
                    }
                }
                Text(if (page.complete) "Cobertura completa de la fuente autorizada."
                    else "Cobertura parcial: pueden existir más avisos.",
                    Modifier.testTag("avisos-coverage"), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FaroV5ProductTabs(listOf("Todos", "Atención", "Informativos"), filter, { filter = it },
                tagPrefix = "avisos-tab")
            FaroV5ProductSectionTitle("Avisos abiertos")
            FaroV5ProductDetailLink(if (summaryRequested) "Cerrar resumen" else "Ver resumen local",
                { summaryRequested = !summaryRequested }, Modifier.testTag("avisos-summary-toggle"))
            if (summaryRequested) FaroV5ProductCard(Modifier.testTag("avisos-local-summary")) {
                Text(FaroV5AvisosSurfacePolicy.summary(page))
            }
            val shown = page.items.filter {
                filter == 0 || (filter == 1 && it.importance == FaroV5AvisoImportance.REQUIERE_ATENCION) ||
                    (filter == 2 && it.importance == FaroV5AvisoImportance.INFORMATIVO)
            }
            if (shown.isEmpty()) FaroV5ProductCard(Modifier.testTag("avisos-empty")) {
                Text(when {
                    page.items.isEmpty() && page.complete -> "No hay avisos abiertos en la fuente autorizada."
                    page.items.isEmpty() -> "No hay avisos en la página consultada. Cobertura parcial."
                    else -> "No hay avisos de este tipo en la página."
                })
            }
            // Preserve the canonical page order; never infer a chronology.
            shown.forEach { item ->
                val needsAttention = item.importance == FaroV5AvisoImportance.REQUIERE_ATENCION
                FaroV5ProductCard(Modifier.testTag("avisos-row-${item.opaqueId}")) {
                    FaroV5ProductStatusLabel(
                        if (needsAttention) "Requiere atención" else "Informativo",
                        if (needsAttention) FaroV5ProductIndicatorTone.PREVENTIVE else FaroV5ProductIndicatorTone.NEUTRAL,
                        Modifier.testTag("avisos-priority-${item.opaqueId}"),
                    ) { color -> Box(Modifier.size(8.dp).background(color, CircleShape)) }
                    Text(item.summary, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text("Sólo lectura · no marca avisos como vistos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AvisosCount(count: Int, label: String, tone: FaroV5ProductIndicatorTone, key: String) {
    Text(count.toString(), Modifier.testTag("avisos-count-$key"), style = MaterialTheme.typography.headlineMedium)
    FaroV5ProductStatusLabel(label, tone) { color -> Box(Modifier.size(8.dp).background(color, CircleShape)) }
}

/**
 * Explicit synthetic visual test host for the isolated ProductFirst DEV package.
 * Compose implementation stays in :surface; app instrumentations do not depend
 * on the Compose compiler or foundation/activity-compose. The normal shell
 * never invokes this host. No owner/port or grant is accepted.
 */
class FaroV5AvisosPreviewTestHost private constructor(
    private val activity: ComponentActivity,
    initial: FaroV5AvisosProductPreview,
) {
    private val preview = mutableStateOf(initial)

    fun show(next: FaroV5AvisosProductPreview) {
        checkPreviewHost(activity)
        preview.value = next
    }

    companion object {
        @JvmStatic
        fun install(activity: ComponentActivity, initial: FaroV5AvisosProductPreview): FaroV5AvisosPreviewTestHost {
            checkPreviewHost(activity)
            val host = FaroV5AvisosPreviewTestHost(activity, initial)
            activity.setContent {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    FaroV5ProductAvisosSurface(preview = host.preview.value)
                }
            }
            return host
        }

        private fun checkPreviewHost(activity: ComponentActivity) {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                !activity.isFinishing && !activity.isDestroyed)
        }
    }
}
