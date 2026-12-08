package ar.com.faro.v5.app

import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.surface.FaroV5AssistantRequestMode
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Independent, non-technical G0 entry. Never exports owner grants, model ports, Apply
 * or W11 synthetic controls. All persisted data lives within this new Android UID.
 */
class FaroV5ProductFirstDevActivity : ComponentActivity() {
    companion object {
        internal const val PACKAGE_ID = "ar.com.faro.alpha.productfirstdev"
        internal const val PRIVATE_ROOT = "faro-product-first-dev-root"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val opening = AtomicBoolean(false)
    private val generation = AtomicLong(0L)
    private var session: FaroV5V2CoreDevAuthority.Session? = null
    @Volatile private var destroyed = false
    @Volatile private var quarantined = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (packageName != PACKAGE_ID ||
            (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 ||
            FaroV5HostCertification.V2_ACTIVE_ENABLED) {
            quarantined = true
            showStatus("FARO Producto DEV no autorizado", "Identidad o configuración inválida. No se abrieron datos.")
            return
        }
        showStatus("FARO", "Abriendo Chat local…")
    }

    override fun onResume() {
        super.onResume()
        if (!quarantined && !destroyed) openWorkspaceOnly()
    }

    private fun openWorkspaceOnly() {
        if (!opening.compareAndSet(false, true)) return
        val ticket = generation.incrementAndGet()
        showStatus("FARO", "Abriendo Chat local…")
        executor.execute {
            // This is intentionally a new private root; never copy/adopt any W11, W01 or V4 store.
            val candidate = runCatching {
                val privateParent = noBackupFilesDir.toPath().toRealPath()
                FaroV5V2CoreDevAuthority(
                    privateParent.resolve(PRIVATE_ROOT),
                    searchMode = FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY,
                ).open()
            }
            runOnUiThread {
                opening.set(false)
                val current = !destroyed && !isFinishing && !isDestroyed && !quarantined &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    generation.get() == ticket
                if (!current) {
                    // Close a stale result before any new launch. A failed close quarantines G0.
                    candidate.getOrNull()?.let { closeVerified(it) }
                    if (!quarantined && !destroyed && !isFinishing &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        openWorkspaceOnly()
                    }
                } else {
                    val opened = candidate.getOrNull()
                    if (opened == null) {
                        quarantined = true
                        showStatus("Chat no disponible", "No se pudo verificar el almacenamiento local. No se cambiaron los datos.")
                    } else {
                        session = opened
                        // Only Workspace-backed Chat and Search; missing module ports are unavailable.
                        FaroV5SurfaceHost.install(
                            activity = this,
                            workspaceReadPort = opened.workspaceReadPort,
                            timelineReadPort = opened.timelineReadPort,
                            selectionPort = opened.selectionPort,
                            composerPort = opened.composerPort,
                            searchReadPort = opened.searchReadPort,
                            assistantRequestMode = FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                            reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                            s4NavigationMode = true,
                        )
                    }
                }
            }
        }
    }

    private fun closeVerified(active: FaroV5V2CoreDevAuthority.Session) {
        try {
            active.revokeSearchReadingOnPause()
            active.close()
        } catch (_: Throwable) {
            // An unverified close is not safe to retry or replace with a new lease.
            quarantined = true
        }
    }

    override fun onPause() {
        generation.incrementAndGet()
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        showStatus("FARO", if (quarantined) "Sesión bloqueada. Volvé a revisar los datos locales." else "Chat local en pausa")
        super.onPause()
    }

    override fun onDestroy() {
        destroyed = true
        generation.incrementAndGet()
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        executor.shutdown()
        super.onDestroy()
    }

    private fun showStatus(title: String, description: String) {
        setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().padding(24.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                    Text(description, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
