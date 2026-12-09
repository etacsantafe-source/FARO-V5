package ar.com.faro.v5.app

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.surface.FaroV5AssistantRequestMode
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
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
    // Only lock final admission + COMMIT, not host opening, reads or lifecycle close.
    private val commitMonitor = Any()
    private data class ColdStart(val id: String, val time: Long)
    private val pendingStartup = AtomicReference<ColdStart?>()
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
        if (savedInstanceState == null) {
            pendingStartup.set(ColdStart(UUID.randomUUID().toString(), System.currentTimeMillis()))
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
                val fence = ProductChatCommitFence { commit ->
                    synchronized(commitMonitor) {
                        check(!destroyed && !quarantined && generation.get() == ticket) {
                            "Product Chat lost its resumed session before commit"
                        }
                        commit()
                    }
                }
                val opened = FaroV5V2CoreDevAuthority(
                    privateParent.resolve(PRIVATE_ROOT),
                    searchMode = FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY,
                    productChatCommit = fence,
                ).open()
                try {
                    val launch = synchronized(commitMonitor) {
                        if (generation.get() == ticket && !destroyed && !quarantined) pendingStartup.getAndSet(null)
                        else null
                    }
                    if (launch != null) {
                        // Not issued twice on resume or recreation; read canonical state after reopening.
                        val result = opened.resolveProductColdStart(ConversationId("p0-chat-${launch.id}"),
                            launch.time, IdempotencyKey("p0:d08:${launch.id}"))
                        check(result is ConversationSelectionResult.Saved)
                    }
                    opened
                } catch (e: Throwable) {
                    closeVerified(opened)
                    throw e
                }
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
                            showRadarWithoutSources = true,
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
        synchronized(commitMonitor) { generation.incrementAndGet() }
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        showStatus("FARO", if (quarantined) "Sesión bloqueada. Volvé a revisar los datos locales." else "Chat local en pausa")
        super.onPause()
    }

    override fun onDestroy() {
        destroyed = true
        synchronized(commitMonitor) { generation.incrementAndGet() }
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        executor.shutdown()
        super.onDestroy()
    }

    private fun showStatus(title: String, description: String) {
        // The app module deliberately does not depend on activity-compose.
        // The real Chat shell is installed by :surface after verified Workspace admission.
        setContentView(TextView(this).apply {
            text = title + "\n\n" + description
            textSize = 18f
            val p = (24 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        })
    }
}
