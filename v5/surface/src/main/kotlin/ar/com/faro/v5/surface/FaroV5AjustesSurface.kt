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

/** Presentation-only: never reads an owner, initiates a download, or sets an app preference. */
@Composable
internal fun FaroV5AjustesSurface() = AjustesPresentation(null)

enum class FaroV5AjustesPreview { NO_UPDATE, NEW_VERSION_EXAMPLE }

private enum class AjustesTheme(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Oscuro") }

@Composable
private fun AjustesPresentation(preview: FaroV5AjustesPreview?) {
    val systemDark = isSystemInDarkTheme()
    var mode by remember(preview) { mutableStateOf(AjustesTheme.SYSTEM) }
    val selectedDark = when (mode) {
        AjustesTheme.SYSTEM -> systemDark
        AjustesTheme.LIGHT -> false
        AjustesTheme.DARK -> true
    }
    FaroV5PresentationTheme(productVisual = true, darkTheme = selectedDark) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            AjustesContent(preview, mode, { mode = it })
        }
    }
}

@Composable
private fun AjustesContent(preview: FaroV5AjustesPreview?, mode: AjustesTheme, setMode: (AjustesTheme) -> Unit) {
    val context = LocalContext.current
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
            AjustesRow(Icons.Default.Settings, "Tema", if (preview == null || mode == AjustesTheme.SYSTEM)
                "Según el dispositivo" else "${mode.label} · vista previa", "ajustes-theme")
            if (preview == null) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (font >= 1.5f || maxWidth < 300.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                            AjustesTheme.entries.forEach { m -> FaroV5ProductAction(m.label, {}, Modifier.fillMaxWidth()
                                .testTag("ajustes-theme-disabled-${m.ordinal}"), primary = m == AjustesTheme.SYSTEM, enabled = false) }
                        }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                        AjustesTheme.entries.forEach { m -> FaroV5ProductAction(m.label, {}, Modifier.weight(1f)
                            .testTag("ajustes-theme-disabled-${m.ordinal}"), primary = m == AjustesTheme.SYSTEM, enabled = false) }
                    }
                }
                Text("Tema propio aún no conectado.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else FaroV5ProductTabs(AjustesTheme.entries.map { it.label }, mode.ordinal,
                { setMode(AjustesTheme.entries[it]) }, tagPrefix = "ajustes-preview-theme")
            HorizontalDivider()
            AjustesRow(Icons.Default.Info, "Tamaño de texto", "Respeta el tamaño de Android", "ajustes-text")
            FaroV5ProductDetailLink(if (detail == "text") "Cerrar detalle" else "Ver accesibilidad", { toggle("text") },
                Modifier.testTag("ajustes-text-detail"))
            if (detail == "text") Text("Tamaño actual: ${(font*100).toInt()} %. Se cambia desde Android.",
                Modifier.testTag("ajustes-text-open"), color = colors.onSurfaceVariant)
        }
        FaroV5ProductSectionTitle("Privacidad y datos")
        FaroV5ProductCard(Modifier.testTag("ajustes-privacy")) {
            AjustesRow(Icons.Default.Lock, "Datos de prueba", "Entorno DEV aislado", "ajustes-data")
            FaroV5ProductStatusLabel(if(noInternet) "LOCAL · Internet no autorizado" else "Conectividad disponible · no consultada",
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
            AjustesRow(Icons.Default.Star, "IA remota", "No disponible en esta versión DEV", "ajustes-ai")
            FaroV5ProductStatusLabel("OFF · sin activación",FaroV5ProductIndicatorTone.UNAVAILABLE)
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
                Text("Compilación Producto DEV · no acredita una beta productiva.",color=colors.onSurfaceVariant)
            }
            HorizontalDivider()
            AjustesRow(Icons.Default.Refresh, "Buscar actualizaciones",
                if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE) "Ejemplo · versión nueva" else "Sin comprobación · DEV aislado", "ajustes-update")
            if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
                FaroV5ProductStatusLabel("Nueva versión · ejemplo",FaroV5ProductIndicatorTone.NEUTRAL,Modifier.testTag("ajustes-update-example"))
            FaroV5ProductDetailLink(if(detail=="update") "Cerrar detalle" else "Ver actualización", { toggle("update") },
                Modifier.testTag("ajustes-update-detail"))
            if(detail=="update") Column(Modifier.testTag("ajustes-update-open"),verticalArrangement=Arrangement.spacedBy(FaroV5Spacing.compact)) {
                Text(if(preview==FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
                    "Ejemplo de aviso confirmado · no hay descarga real." else "Actualización no disponible en este DEV aislado.")
                Text("Una versión futura deberá comprobar paquete, firma, versión y hash antes de ofrecer la instalación. Android puede pedir confirmación.",
                    color=colors.onSurfaceVariant)
                FaroV5ProductAction("Actualizar", {},Modifier.fillMaxWidth().testTag("ajustes-install-disabled"),primary=true,enabled=false)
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
