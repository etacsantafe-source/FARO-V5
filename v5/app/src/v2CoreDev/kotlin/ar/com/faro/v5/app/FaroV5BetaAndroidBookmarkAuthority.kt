package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisBookmarkDev
import ar.com.faro.v5.maintenance.BetaBookmarkAction

/** Dormant native DEV authority, separate exact Workspace and Guardados gestures. */
internal class FaroV5BetaAndroidBookmarkAuthority private constructor(
    private val activity: ComponentActivity, private val owner: BetaGenesisBookmarkDev,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    private fun requireForeground() {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
    }
    init { mainThread(); activity.lifecycle.addObserver(this) }
    override fun onResume(owner: LifecycleOwner) { if (!closed) this.owner.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }
    fun confirmWorkspace(action: BetaBookmarkAction) { requireForeground(); owner.confirmWorkspaceDev(action) }
    fun confirmBookmarks(action: BetaBookmarkAction) { requireForeground(); owner.confirmBookmarksDev(action) }
    fun execute(action: BetaBookmarkAction) = owner.execute(action)
    fun revokeWorkspace() { mainThread(); owner.revokeWorkspaceDev() }
    fun revokeBookmarks() { mainThread(); owner.revokeBookmarksDev() }
    override fun close() {
        mainThread()
        if (!closed) { closed = true; owner.close(); activity.lifecycle.removeObserver(this) }
    }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidBookmarkAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidBookmarkAuthority(activity, BetaGenesisBookmarkDev.openAndroidDev(platform, gate))
        }
    }
}
