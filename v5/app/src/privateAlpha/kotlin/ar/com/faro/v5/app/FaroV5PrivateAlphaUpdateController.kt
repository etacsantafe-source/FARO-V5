package ar.com.faro.v5.app

import ar.com.faro.v5.maintenance.UpdateEligibility
import ar.com.faro.v5.maintenance.UpdateManifestCandidate
import ar.com.faro.v5.maintenance.VerifiedStagedUpdate
import ar.com.faro.v5.maintenance.UpdateLifecycleTransitionPolicy
import ar.com.faro.v5.platform.android.update.AndroidUpdateInstallReadiness
import ar.com.faro.v5.surface.FaroV5AlphaUpdatePhase as Phase
import ar.com.faro.v5.surface.FaroV5AlphaUpdateUi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Process-local update UI only. All irreversible actions use the existing durable installer. */
internal class FaroV5PrivateAlphaUpdateController(
    private val runtime: FaroV5UpdateRuntime,
    private val recovery: Deferred<*>,
    private val scope: CoroutineScope,
) {
    companion object {
        const val CHANNEL = "faro-alpha"
        const val RELEASE_ROOT = "https://github.com/etacsantafe-source/FARO-V5/releases/download/faro-alpha-channel/"
        fun configuration() = FaroV5UpdateConfiguration(
            RELEASE_ROOT + "manifest.properties", CHANNEL,
            setOf("github.com", "release-assets.githubusercontent.com"),
        )
    }
    private val config = configuration()
    private val mutable = MutableStateFlow(FaroV5AlphaUpdateUi())
    val state: StateFlow<FaroV5AlphaUpdateUi> = mutable
    private var candidate: UpdateManifestCandidate? = null
    private var staged: VerifiedStagedUpdate? = null
    private var checked = false
    private var notifiedVersion: String? = null
    private var running = false

    fun checkOnce() {
        if (!checked) check()
        else if (!running && state.value.phase == Phase.WAITING_ANDROID) {
            launch(FaroV5AlphaUpdateUi(Phase.CHECKING,"Comprobando instalación…")) {
                val pending = withContext(Dispatchers.IO) { recovery.await(); runtime.reconcilePending() }
                if (pending.any { !UpdateLifecycleTransitionPolicy.isTerminal(it.phase) })
                    FaroV5AlphaUpdateUi(Phase.WAITING_ANDROID,"Hay una instalación pendiente de Android.")
                else FaroV5AlphaUpdateUi(Phase.IDLE,"Volvé a comprobar la versión instalada.")
            }
        }
    }
    fun takeNotice(): String? {
        val s = state.value
        val value = s.version ?: return null
        if (s.phase != Phase.AVAILABLE || notifiedVersion == value) return null
        notifiedVersion = value
        return value
    }

    fun check() {
        if (running || staged != null || state.value.phase == Phase.WAITING_ANDROID) return
        checked = true; candidate = null
        launch(FaroV5AlphaUpdateUi(Phase.CHECKING, "Comprobando versión…")) {
            val pending = withContext(Dispatchers.IO) { recovery.await(); runtime.reconcilePending() }
            if(pending.any { !UpdateLifecycleTransitionPolicy.isTerminal(it.phase) })
                return@launch FaroV5AlphaUpdateUi(Phase.WAITING_ANDROID,"Hay una instalación pendiente de Android.")
            val eligibility = withContext(Dispatchers.IO) { runtime.check(config) }
            when (eligibility) {
                is UpdateEligibility.Available -> {
                    val found = eligibility.candidate
                    require(found.sourceIdentity == config.manifestUrl &&
                        found.artifactUri == RELEASE_ROOT + "FARO-alpha-" + found.versionCode + ".apk") {
                        "Unexpected alpha artifact path"
                    }
                    candidate = found
                    FaroV5AlphaUpdateUi(Phase.AVAILABLE, "Nueva versión disponible para verificar", found.versionName)
                }
                UpdateEligibility.UpToDate -> FaroV5AlphaUpdateUi(Phase.CURRENT, "Tenés la última versión")
                is UpdateEligibility.Rejected -> FaroV5AlphaUpdateUi(Phase.ERROR, "Versión no admitida. No se descargó.")
                null -> FaroV5AlphaUpdateUi(Phase.CURRENT, "Sin actualización disponible")
            }
        }
    }
    fun verifyDownload() {
        val selected = candidate ?: return
        if (running || state.value.phase != Phase.AVAILABLE) return
        launch(FaroV5AlphaUpdateUi(Phase.VERIFYING, "Descargando y comprobando…", selected.versionName)) {
            val verified = withContext(Dispatchers.IO) { recovery.await(); runtime.stage(config, selected) }
            staged = verified
            FaroV5AlphaUpdateUi(Phase.VERIFIED, "Actualización verificada", selected.versionName, canInstall = true)
        }
    }
    fun install(isForeground: () -> Boolean) {
        val verified = staged ?: return
        if (running || !isForeground()) return
        launch(FaroV5AlphaUpdateUi(Phase.INSTALLING, "Preparando instalación…", verified.candidate.versionName)) {
            val readiness = withContext(Dispatchers.IO) { recovery.await(); runtime.readiness() }
            if (!isForeground()) {
                return@launch FaroV5AlphaUpdateUi(Phase.VERIFIED, "Volvé a pulsar Instalar en FARO.", verified.candidate.versionName, canInstall = true)
            }
            if (readiness != AndroidUpdateInstallReadiness.BlockReason.NONE) return@launch blocked(readiness, verified)
            // Foreground authorization was checked on the main thread immediately before handoff.
            when (val result = withContext(Dispatchers.IO) { runtime.install(config, verified) }) {
                is FaroV5UpdateInstallResult.Blocked -> blocked(result.reason, verified)
                FaroV5UpdateInstallResult.ExistingPendingOperation ->
                    FaroV5AlphaUpdateUi(Phase.WAITING_ANDROID, "Hay una instalación pendiente de Android.", verified.candidate.versionName)
                is FaroV5UpdateInstallResult.Attempted -> {
                    staged = null; candidate = null
                    FaroV5AlphaUpdateUi(Phase.WAITING_ANDROID, "Android debe confirmar la instalación.", verified.candidate.versionName)
                }
            }
        }
    }
    private fun blocked(reason: AndroidUpdateInstallReadiness.BlockReason, verified: VerifiedStagedUpdate): FaroV5AlphaUpdateUi =
        FaroV5AlphaUpdateUi(Phase.BLOCKED, "Android requiere autorización para instalar.", verified.candidate.versionName,
            canInstall = true,
            installPermissionRequired = reason == AndroidUpdateInstallReadiness.BlockReason.INSTALL_SOURCE_NOT_ALLOWED,
            notificationsRequired = reason == AndroidUpdateInstallReadiness.BlockReason.NOTIFICATION_PERMISSION_DENIED ||
                reason == AndroidUpdateInstallReadiness.BlockReason.NOTIFICATIONS_DISABLED)

    private fun launch(initial: FaroV5AlphaUpdateUi, block: suspend () -> FaroV5AlphaUpdateUi) {
        if (running) return
        running = true; mutable.value = initial
        scope.launch {
            try { mutable.value = block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                val existing = staged
                mutable.value = FaroV5AlphaUpdateUi(Phase.ERROR, "No se confirmó la actualización. No se instalará automáticamente.",
                    existing?.candidate?.versionName ?: candidate?.versionName, canInstall = existing != null)
            } finally { running = false }
        }
    }
}
