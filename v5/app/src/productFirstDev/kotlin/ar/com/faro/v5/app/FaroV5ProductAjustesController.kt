package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Looper
import ar.com.faro.v5.control.PresentationPreferenceStore
import ar.com.faro.v5.control.PresentationSnapshot
import ar.com.faro.v5.control.PresentationThemeMode
import ar.com.faro.v5.control.ThemeSetRequest
import ar.com.faro.v5.control.ThemeSetOutcome
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.surface.FaroV5AjustesPort
import ar.com.faro.v5.surface.FaroV5AjustesTheme
import ar.com.faro.v5.surface.FaroV5AjustesThemeState
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Only N-039; private auxiliary presentation data, no owner or Reality access. */
internal class FaroV5ProductAjustesController(
    context: Context,
    override val appliedTheme: FaroV5AjustesTheme,
    private val foregroundGesture: () -> Boolean,
    private val resolved: (FaroV5AjustesTheme) -> Unit,
) : FaroV5AjustesPort, AutoCloseable {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow<FaroV5AjustesThemeState>(FaroV5AjustesThemeState.Loading)
    override val state: StateFlow<FaroV5AjustesThemeState> = mutable
    private var closed = false

    fun load() {
        scope.launch {
            recover(null)
        }
    }

    override fun requestTheme(mode: FaroV5AjustesTheme, expectedRevision: Long) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val previous = mutable.value as? FaroV5AjustesThemeState.Ready ?: return
        if (closed || !foregroundGesture() || previous.revision != expectedRevision || previous.mode == mode) return
        mutable.value = FaroV5AjustesThemeState.Saving(previous)
        val request = ThemeSetRequest(mode.toStored(), expectedRevision, IdempotencyKey("product-theme:${UUID.randomUUID()}"))
        scope.launch {
            try {
                val outcome = lock.withLock {
                    if (closed || !foregroundGesture()) null else store(app).setTheme(request)
                }
                when (outcome) {
                    is ThemeSetOutcome.Committed -> accept(outcome.snapshot)
                    is ThemeSetOutcome.RejectedStale -> accept(outcome.current, "La preferencia cambió. Revisá la selección.")
                    is ThemeSetOutcome.RejectedIdentityConflict -> accept(outcome.current, "Solicitud rechazada. Revisá la selección.")
                    null -> recover("Cambio no admitido fuera de la pantalla activa.")
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { recover("No se confirmó el cambio; se leyó la preferencia disponible.") }
        }
    }

    private suspend fun recover(warning: String?) {
        try { accept(lock.withLock { store(app).read() }, warning) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            cached = FaroV5AjustesTheme.SYSTEM
            mutable.value = FaroV5AjustesThemeState.Unavailable
            if (!closed) resolved(FaroV5AjustesTheme.SYSTEM)
        }
    }

    private fun accept(snapshot: PresentationSnapshot, warning: String? = null) {
        if (closed) return
        val mode = when (snapshot.themeMode) {
            PresentationThemeMode.SYSTEM -> FaroV5AjustesTheme.SYSTEM
            PresentationThemeMode.DAY -> FaroV5AjustesTheme.LIGHT
            PresentationThemeMode.NIGHT -> FaroV5AjustesTheme.DARK
        }
        cached = mode
        mutable.value = FaroV5AjustesThemeState.Ready(mode, snapshot.revision, warning)
        resolved(mode)
    }
    override fun close() { closed = true; scope.cancel() }

    private fun FaroV5AjustesTheme.toStored() = when (this) {
        FaroV5AjustesTheme.SYSTEM -> PresentationThemeMode.SYSTEM
        FaroV5AjustesTheme.LIGHT -> PresentationThemeMode.DAY
        FaroV5AjustesTheme.DARK -> PresentationThemeMode.NIGHT
    }

    companion object {
        private val lock = Mutex()
        private var preferenceStore: PresentationPreferenceStore? = null
        @Volatile private var cached = FaroV5AjustesTheme.SYSTEM

        private fun allowed(context: Context) =
            !FaroV5HostCertification.V2_ACTIVE_ENABLED && (
                (context.packageName == "ar.com.faro.alpha.productfirstdev" &&
                    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) ||
                (context.packageName == "ar.com.faro.alpha.productbeta" &&
                    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0)
            )

        // Called only under process-wide lock. DataStore must not be duplicated on recreation.
        private fun store(context: Context): PresentationPreferenceStore {
            check(allowed(context))
            return preferenceStore ?: PresentationPreferenceStore(
                context.noBackupFilesDir.resolve("faro-product-presentation.preferences_pb")
            ).also { preferenceStore = it }
        }

        fun cachedTheme(context: Context) = if (allowed(context)) cached else FaroV5AjustesTheme.SYSTEM

        fun contextFor(context: Context, mode: FaroV5AjustesTheme): Context {
            if (!allowed(context)) return context
            val dark = mode.darkOverride ?: return context
            // Override only night bits. No persisted Android mode, no global system setting,
            // no font scale/locale/density override. Native views use the same Activity resources.
            val config = Configuration()
            config.uiMode = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            return context.createConfigurationContext(config)
        }
    }
}
