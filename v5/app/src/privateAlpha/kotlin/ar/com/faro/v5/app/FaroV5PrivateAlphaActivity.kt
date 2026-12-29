package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.surface.FaroV5AjustesTheme
import ar.com.faro.v5.surface.FaroV5AssistantRequestMode
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.util.concurrent.Executor

/** A1: presentation, navigation and local theme only, no owner or fixture mount. */
class FaroV5PrivateAlphaActivity : ComponentActivity() {
    companion object { const val PACKAGE_ID = "ar.com.faro.alpha.productbeta" }
    private var theme = FaroV5AjustesTheme.SYSTEM
    private var controller: FaroV5ProductAjustesController? = null
    private var topResumed = false
    private var destroyed = false
    private var authorized = false
    private var installed = false

    override fun attachBaseContext(newBase: Context) {
        theme = FaroV5ProductAjustesController.cachedTheme(newBase)
        super.attachBaseContext(FaroV5ProductAjustesController.contextFor(newBase, theme))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        authorized = packageName == PACKAGE_ID &&
            (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 &&
            !FaroV5HostCertification.V2_ACTIVE_ENABLED
        if (!authorized) {
            setContentView(TextView(this).apply { text = "FARO Alfa no autorizado. No se abrieron datos." })
            return
        }
        setContentView(TextView(this).apply { text = "FARO · Leyendo apariencia local…" })
        val preference = FaroV5ProductAjustesController(applicationContext, theme,
            foregroundGesture = ::foreground, resolved = ::reconcileTheme)
        controller = preference
        preference.load()
    }
    private fun foreground(): Boolean = authorized && !destroyed && topResumed &&
        hasWindowFocus() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    private fun reconcileTheme(mode: FaroV5AjustesTheme) {
        if (destroyed || !authorized || isFinishing) return
        if (mode != theme) {
            controller?.close()
            controller = null
            recreate()
        } else if (!installed) {
            installed = true
            FaroV5SurfaceHost.install(
                activity = this, s4NavigationMode = true,
                assistantRequestMode = FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                showRadarWithoutSources = true, ajustesPort = checkNotNull(controller),
                syntheticFinanceViewFactory = { destination ->
                    FaroV5ProductFinanceReadView(this, reviewSession = null, reviewCommitMonitor = Any(),
                        visibleDestination = { authorized && !destroyed && destination() },
                        verifyForegroundOnGesture = { false }, hostLive = { false })
                },
                productBookmarksViewFactory = { current, _ ->
                    FaroV5ProductBookmarksControls(this, session = null,
                        executor = Executor { error("Visual alpha cannot execute Guardados") },
                        foregroundGesture = { false }, hostLive = { false }, destinationCurrent = current,
                        onSource = { _, _ -> error("Visual alpha cannot open a Guardados source") })
                },
            )
        }
    }
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        topResumed = isTopResumedActivity
    }
    override fun onDestroy() {
        destroyed = true
        controller?.close()
        controller = null
        super.onDestroy()
    }
}
