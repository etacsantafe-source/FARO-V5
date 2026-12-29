package ar.com.faro.v5.app

import android.app.Application
import android.content.pm.ApplicationInfo
import java.io.File
import kotlinx.coroutines.*

/** Update-only application. Never creates the owner composition root. */
class FaroV5PrivateAlphaApplication : Application() {
    internal lateinit var updateRuntime: FaroV5UpdateRuntime
        private set
    internal lateinit var updates: FaroV5PrivateAlphaUpdateController
        private set
    internal val updateRoot by lazy { File(noBackupFilesDir, "faro-alpha-update-control").toPath() }
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        check(packageName == FaroV5PrivateAlphaActivity.PACKAGE_ID &&
            (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 &&
            !FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val tracker = FaroV5ActivityForegroundTracker()
        registerActivityLifecycleCallbacks(tracker)
        updateRuntime = FaroV5UpdateRuntime(this, updateRoot, android.R.drawable.stat_sys_download_done)
        updateRuntime.installProcessBridges(tracker)
        val recovery = processScope.async(Dispatchers.IO) {
            updateRuntime.reconcilePending()
        }
        updates = FaroV5PrivateAlphaUpdateController(updateRuntime, recovery, processScope)
    }
}
