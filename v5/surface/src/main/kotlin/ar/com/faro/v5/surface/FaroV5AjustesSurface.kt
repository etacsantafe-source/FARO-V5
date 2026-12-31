package ar.com.faro.v5.surface

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

/** Presentation-only: theme preference is the sole explicit local mutation. */
@Composable
internal fun FaroV5AjustesSurface() = AjustesPresentation(null)

enum class FaroV5AjustesPreview { NO_UPDATE, NEW_VERSION_EXAMPLE }

enum class FaroV5AjustesTheme(val label: String, val darkOverride: Boolean?) {
    SYSTEM("Sistema", null), LIGHT("Claro", false), DARK("Oscuro", true)
}
sealed interface FaroV5AjustesThemeState {
    data object Loading : FaroV5AjustesThemeState
    data class Ready(val mode: FaroV5AjustesTheme, val revision: Long, val warning: String? = null) : FaroV5AjustesThemeState
    data class Saving(val previous: Ready) : FaroV5AjustesThemeState
    data object Unavailable : FaroV5AjustesThemeState
}
enum class FaroV5AlphaUpdatePhase {
    IDLE, CHECKING, CURRENT, AVAILABLE, VERIFYING, VERIFIED, INSTALLING, WAITING_ANDROID, BLOCKED, ERROR
}
data class FaroV5AlphaUpdateUi(
    val phase: FaroV5AlphaUpdatePhase = FaroV5AlphaUpdatePhase.IDLE,
    val message: String = "Sin comprobación",
    val version: String? = null,
    val canInstall: Boolean = false,
    val installPermissionRequired: Boolean = false,
    val notificationsRequired: Boolean = false,
)
interface FaroV5AlphaUpdatePort {
    val state: StateFlow<FaroV5AlphaUpdateUi>
    fun check()
    fun verifyDownload()
    fun install()
    fun openInstallPermission()
    fun openNotificationPermission()
}
interface FaroV5AjustesPort {
    val alphaUpdate: FaroV5AlphaUpdatePort? get() = null
    fun openAlphaAiSettings() {}
    val state: StateFlow<FaroV5AjustesThemeState>
    val appliedTheme: FaroV5AjustesTheme
    fun requestTheme(mode: FaroV5AjustesTheme, expectedRevision: Long)
}
internal val LocalFaroV5AjustesPort = staticCompositionLocalOf<FaroV5AjustesPort?> { null }

@Composable
private fun AjustesPresentation(preview: FaroV5AjustesPreview?) {
    val port = if (preview == null) LocalFaroV5AjustesPort.current else null
    val state = port?.state?.collectAsState()?.value ?: FaroV5AjustesThemeState.Unavailable
    var previewMode by remember(preview) { mutableStateOf(FaroV5AjustesTheme.SYSTEM) }
    val mode = if (preview != null) previewMode else when (state) {
        is FaroV5AjustesThemeState.Ready -> state.mode
        is FaroV5AjustesThemeState.Saving -> state.previous.mode
        else -> port?.appliedTheme ?: FaroV5AjustesTheme.SYSTEM
    }
    val selectedDark = if (preview != null) mode.darkOverride ?: isSystemInDarkTheme()
        else LocalFaroV5ProductThemeOverride.current ?: isSystemInDarkTheme()
    FaroV5PresentationTheme(productVisual = true, darkTheme = selectedDark) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            AjustesContent(preview, mode, state, if (LocalFaroV5PrivateAlphaVisual.current) port?.alphaUpdate else null, { port?.openAlphaAiSettings() }) { next ->
                if (preview != null) previewMode = next
                else if (state is FaroV5AjustesThemeState.Ready) port?.requestTheme(next, state.revision)
            }
        }
    }
}

@Composable
private fun AjustesContent(preview: FaroV5AjustesPreview?, mode: FaroV5AjustesTheme,
    state: FaroV5AjustesThemeState, update: FaroV5AlphaUpdatePort?, openAi: () -> Unit, setMode: (FaroV5AjustesTheme) -> Unit) {
    val context = LocalContext.current
    val alpha = LocalFaroV5PrivateAlphaVisual.current
    val updateState = update?.state?.collectAsState()?.value
    val font = LocalDensity.current.fontScale
    val packageInfo = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val noInternet = remember(context) { context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED }
    var detail by remember(preview) { mutableStateOf<String?>(null) }
    fun toggle(key: String) { detail = if (detail == key) null else key }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().testTag("ajustes-m3").background(colors.background)
            .verticalScroll(rememberScrollState()).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        if (preview != null) Text("Vista de prueba · Controles de muestra, sin cambios guardados.",
            Modifier.testTag("ajustes-preview"), color = colors.primary, style = MaterialTheme.typography.bodySmall)
        Text("Tu FARO, a tu manera", style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() })
        Text("Apariencia, privacidad y estado de la app.", color = colors.onSurfaceVariant)
        FaroV5ProductSectionTitle("Apariencia")
        FaroV5ProductCard(Modifier.testTag("ajustes-appearance")) {
            val ready = state as? FaroV5AjustesThemeState.Ready
            val subtitle = when {
                preview != null && mode != FaroV5AjustesTheme.SYSTEM -> "${mode.label} · vista previa"
                preview != null -> "Según el dispositivo"
                ready == null -> "Preferencia no confirmada"
                mode == FaroV5AjustesTheme.SYSTEM -> "Según el dispositivo"
                else -> "${mode.label} · guardado"
            }
            AjustesRow(Icons.Default.Settings, "Tema", subtitle, "ajustes-theme")
            if (preview != null || ready != null) {
                FaroV5ProductTabs(FaroV5AjustesTheme.entries.map { it.label }, mode.ordinal,
                    { setMode(FaroV5AjustesTheme.entries[it]) },
                    tagPrefix = if (preview != null) "ajustes-preview-theme" else "ajustes-theme-choice")
                if (ready != null && preview == null) {
                    Text(ready.warning ?: "Preferencia guardada", Modifier.testTag("ajustes-theme-status"),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (font >= 1.5f || maxWidth < 300.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                            FaroV5AjustesTheme.entries.forEach { m -> FaroV5ProductAction(m.label, {}, Modifier.fillMaxWidth()
                                .testTag("ajustes-theme-disabled-${m.ordinal}"), primary = m == mode, enabled = false) }
                        }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                        FaroV5AjustesTheme.entries.forEach { m -> FaroV5ProductAction(m.label, {}, Modifier.weight(1f)
                            .testTag("ajustes-theme-disabled-${m.ordinal}"), primary = m == mode, enabled = false) }
                    }
                }
                Text(when (state) {
                    FaroV5AjustesThemeState.Loading -> "Leyendo preferencia…"
                    is FaroV5AjustesThemeState.Saving -> if (alpha) "Guardando… Se actualizará la apariencia." else "Guardando… Se volverá a abrir Chat."
                    else -> "Preferencia no disponible. Volvé a abrir FARO."
                }, Modifier.testTag("ajustes-theme-status"), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
            AjustesRow(Icons.Default.Info, "Tamaño de texto", "Respeta el tamaño de Android", "ajustes-text")
            FaroV5ProductDetailLink(if (detail == "text") "Cerrar detalle" else "Ver accesibilidad", { toggle("text") },
                Modifier.testTag("ajustes-text-detail"))
            if (detail == "text") Text("Tamaño actual: ${(font*100).toInt()} %. Se cambia desde Android.",
                Modifier.testTag("ajustes-text-open"), color = colors.onSurfaceVariant)
        }
        FaroV5ProductSectionTitle("Privacidad y datos")
        FaroV5ProductCard(Modifier.testTag("ajustes-privacy")) {
            AjustesRow(Icons.Default.Lock, if (alpha) "Datos locales" else "Datos de prueba",
                if (alpha) "Alfa visual · sin operaciones habilitadas" else "Entorno DEV aislado", "ajustes-data")
            FaroV5ProductStatusLabel(if(alpha && !noInternet) "Internet: actualizaciones e IA con consentimiento" else if(noInternet) "LOCAL · Internet no autorizado" else "Conectividad disponible · no consultada",
                if(noInternet) FaroV5ProductIndicatorTone.NEUTRAL else FaroV5ProductIndicatorTone.UNAVAILABLE)
            HorizontalDivider()
            AjustesRow(Icons.Default.Lock, "Fuentes y permisos", "Autorización por cada módulo", "ajustes-permissions")
            FaroV5ProductDetailLink(if(detail=="permissions") "Cerrar detalle" else "Ver fuentes y permisos", { toggle("permissions") },
                Modifier.testTag("ajustes-permissions-detail"))
            if(detail=="permissions") Text("Ajustes no consulta datos ni concede permisos. Cada módulo solicita su propia autorización; una fuente no consultada no significa que esté vacía.",
                Modifier.testTag("ajustes-permissions-open"), color=colors.onSurfaceVariant)
        }
        FaroV5ProductSectionTitle("Inteligencia y automatización")
        FaroV5ProductCard(Modifier.testTag("ajustes-intelligence")) {
            AjustesRow(Icons.Default.Star, "IA remota", if (alpha) "Groq · requiere clave y plan Free" else "No disponible en esta versión DEV", "ajustes-ai")
            if (alpha) FaroV5ProductDetailLink("Configurar IA", openAi, Modifier.testTag("ajustes-ai-configure"))
            else FaroV5ProductStatusLabel("OFF · sin activación",FaroV5ProductIndicatorTone.UNAVAILABLE)
            HorizontalDivider()
            AjustesRow(Icons.Default.DateRange, "Automatización", "Sin ejecución en segundo plano", "ajustes-automation")
            FaroV5ProductStatusLabel("OFF · sin activación",FaroV5ProductIndicatorTone.UNAVAILABLE)
        }
        FaroV5ProductSectionTitle("Acerca de FARO")
        FaroV5ProductCard(Modifier.testTag("ajustes-about")) {
            AjustesRow(Icons.Default.Info, "FARO V5", packageInfo?.versionName ?: "Versión no disponible", "ajustes-version")
            FaroV5ProductDetailLink(if(detail=="about") "Cerrar detalle" else "Acerca de esta versión", { toggle("about") },
                Modifier.testTag("ajustes-about-detail"))
            if(detail=="about") Column(Modifier.testTag("ajustes-about-open")) {
                Text("Paquete: ${context.packageName}")
                Text(packageInfo?.let { "Versión instalada: ${it.versionName} · código ${if(android.os.Build.VERSION.SDK_INT>=28) it.longVersionCode else it.versionCode.toLong()}" } ?: "No se pudo leer la versión instalada.")
                Text(if (alpha) "Alfa visual privado · sin operaciones de datos habilitadas." else "Compilación Producto DEV · no acredita una beta productiva.",color=colors.onSurfaceVariant)
            }
            HorizontalDivider()
            AjustesRow(Icons.Default.Refresh, "Buscar actualizaciones",
                if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE) "Ejemplo · versión nueva" else if (alpha) updateState?.message ?: "Actualizador no disponible" else "Sin comprobación · DEV aislado", "ajustes-update")
            if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
                FaroV5ProductStatusLabel("Nueva versión · ejemplo",FaroV5ProductIndicatorTone.NEUTRAL,Modifier.testTag("ajustes-update-example"))
            FaroV5ProductDetailLink(if(detail=="update") "Cerrar detalle" else "Ver actualización", { toggle("update") },
                Modifier.testTag("ajustes-update-detail"))
            if(detail=="update") Column(Modifier.testTag("ajustes-update-open"),verticalArrangement=Arrangement.spacedBy(FaroV5Spacing.compact)) {
                if (alpha && update != null && updateState != null) {
                    Text(updateState.message, Modifier.testTag("alpha-update-status"))
                    updateState.version?.let { Text("Versión: $it") }
                    val busy = updateState.phase in setOf(FaroV5AlphaUpdatePhase.CHECKING, FaroV5AlphaUpdatePhase.VERIFYING, FaroV5AlphaUpdatePhase.INSTALLING, FaroV5AlphaUpdatePhase.WAITING_ANDROID)
                    FaroV5ProductAction("Comprobar", update::check, Modifier.fillMaxWidth().testTag("alpha-update-check"), enabled=!busy && !updateState.canInstall)
                    if (updateState.phase == FaroV5AlphaUpdatePhase.AVAILABLE) {
                        FaroV5ProductAction("Descargar y verificar", update::verifyDownload, Modifier.fillMaxWidth().testTag("alpha-update-verify"),primary=true)
                    }
                    if (updateState.installPermissionRequired) FaroV5ProductAction("Permitir instalación",update::openInstallPermission,Modifier.fillMaxWidth().testTag("alpha-update-install-permission"))
                    if (updateState.notificationsRequired) FaroV5ProductAction("Permitir avisos de instalación",update::openNotificationPermission,Modifier.fillMaxWidth().testTag("alpha-update-notification-permission"))
                    if(updateState.canInstall) {
                        Text("Se comprobó firma, paquete, versión y hash. Android solicitará tu confirmación.")
                        FaroV5ProductAction("Instalar actualización",update::install,Modifier.fillMaxWidth().testTag("alpha-update-install"),primary=true)
                    }
                } else {
                    Text(if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
                        "Ejemplo de aviso confirmado · no hay descarga real." else if (alpha) "El actualizador aún no está habilitado en este alfa." else "Actualización no disponible en este DEV aislado.")
                    Text("Una versión futura deberá comprobar paquete, firma, versión y hash antes de ofrecer la instalación. Android puede pedir confirmación.",
                        color=colors.onSurfaceVariant)
                    FaroV5ProductAction("Actualizar", {},Modifier.fillMaxWidth().testTag("ajustes-install-disabled"),primary=true,enabled=false)
                }
            }
        }
    }
}

@Composable
private fun AjustesRow(icon: ImageVector, title: String, subtitle: String, tag: String) {
    Row(Modifier.fillMaxWidth().testTag(tag),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(FaroV5Spacing.small)) {
        FaroV5ProductIconBadge { tint -> Icon(icon,contentDescription=null,tint=tint) }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(FaroV5Spacing.compact)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Synthetic visual host for instrumentation only; no launcher entry or authority port. */
class FaroV5AjustesPreviewTestHost private constructor(private val activity: ComponentActivity, initial: FaroV5AjustesPreview) {
    private val preview = mutableStateOf(initial)
    fun show(next: FaroV5AjustesPreview) { verify(activity); preview.value = next }
    companion object {
        @JvmStatic
        fun install(activity: ComponentActivity, initial: FaroV5AjustesPreview): FaroV5AjustesPreviewTestHost {
            verify(activity)
            val host=FaroV5AjustesPreviewTestHost(activity,initial)
            activity.setContent { Box(Modifier.fillMaxSize().safeDrawingPadding()) { AjustesPresentation(host.preview.value) } }
            return host
        }
        private fun verify(activity: ComponentActivity) {
            check(Looper.myLooper()==Looper.getMainLooper())
            check(activity.packageName=="ar.com.faro.alpha.productfirstdev" &&
                (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0 && !activity.isFinishing && !activity.isDestroyed)
        }
    }
}
