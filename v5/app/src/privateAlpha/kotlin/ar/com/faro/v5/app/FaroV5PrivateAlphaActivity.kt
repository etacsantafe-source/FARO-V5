package ar.com.faro.v5.app

import android.content.Context
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import ar.com.faro.v5.surface.FaroV5AjustesPort
import ar.com.faro.v5.surface.FaroV5AlphaUpdatePort
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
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
    companion object {
        const val PACKAGE_ID = "ar.com.faro.alpha.productbeta"
    }
    private var theme = FaroV5AjustesTheme.SYSTEM
    private var controller: FaroV5ProductAjustesController? = null
    private var financeController: FaroV5PrivateAlphaFinanceController? = null
    private var chatController: FaroV5PrivateAlphaChatController? = null
    private val alphaWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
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
        val updates = (application as FaroV5PrivateAlphaApplication).updates
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                updates.state.collect {
                    if (foreground()) announceUpdate(updates)
                }
            }
        }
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
            val finance = FaroV5PrivateAlphaFinanceController(this, ::foreground, alphaWorker)
            financeController = finance
            val chat = FaroV5PrivateAlphaChatController(this, ::foreground, alphaWorker, finance)
            chatController = chat
            chat.refreshAvailable()
            FaroV5SurfaceHost.install(
                activity = this, s4NavigationMode = true,
                assistantRequestMode = FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                showRadarWithoutSources = true, ajustesPort = ajustesPort(checkNotNull(controller)),
                alphaChatPort = chat,
                syntheticFinanceViewFactory = { destination ->
                    FaroV5ProductFinanceReadView(this, reviewSession = null, reviewCommitMonitor = Any(),
                        visibleDestination = { authorized && !destroyed && destination() },
                        verifyForegroundOnGesture = { false }, hostLive = { false }, alphaFinance = finance)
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
    private fun ajustesPort(preference: FaroV5ProductAjustesController): FaroV5AjustesPort {
        val updates = (application as FaroV5PrivateAlphaApplication).updates
        val port = object : FaroV5AlphaUpdatePort {
            override val state = updates.state
            override fun check() { if (foreground()) updates.check() }
            override fun verifyDownload() { if (foreground()) updates.verifyDownload() }
            override fun install() { if (foreground()) updates.install(::foreground) }
            override fun openInstallPermission() {
                if (foreground()) startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            }
            override fun openNotificationPermission() {
                if (!foreground()) return
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 702)
                } else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
        }
        return object : FaroV5AjustesPort by preference {
            override val alphaUpdate = port
            override fun openAlphaAiSettings() {
                if (foreground()) startActivity(Intent(this@FaroV5PrivateAlphaActivity, FaroV5AiSettingsActivity::class.java))
            }
        }
    }
    private fun announceUpdate(updates: FaroV5PrivateAlphaUpdateController) {
        updates.takeNotice()?.let {
            Toast.makeText(this, "Nueva versión $it disponible. Abrí Ajustes para verificarla.", Toast.LENGTH_LONG).show()
        }
    }
    private fun checkUpdatesIfForeground() {
        if (!foreground()) return
        val updates = (application as FaroV5PrivateAlphaApplication).updates
        updates.checkOnce()
        announceUpdate(updates)
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) { checkUpdatesIfForeground(); chatController?.refreshAvailable() } else {
            financeController?.revoke()
            chatController?.revoke()
        }
    }
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        topResumed = isTopResumedActivity
        if (topResumed) { checkUpdatesIfForeground(); chatController?.refreshAvailable() } else {
            financeController?.revoke()
            chatController?.revoke()
        }
    }
    override fun onPause() {
        chatController?.revoke()
        financeController?.revoke()
        super.onPause()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 703) {
            chatController?.permissionResult(grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED)
        }
    }
    override fun onDestroy() {
        destroyed = true
        financeController?.close()
        financeController = null
        chatController?.close()
        chatController = null
        alphaWorker.shutdown()
        controller?.close()
        controller = null
        super.onDestroy()
    }
}
