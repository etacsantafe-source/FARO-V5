package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisWorkspaceMutationDev
import ar.com.faro.v5.workspace.BetaWorkspaceIntent

/** Dormant DEV local authority. No shipping launcher, AI provider or Apply.
 * A foreground event alone never authorizes an operation. */
internal class FaroV5BetaAndroidWorkspaceAuthority private constructor(
    private val activity: ComponentActivity,
    private val mutations: BetaGenesisWorkspaceMutationDev,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    init { mainThread(); activity.lifecycle.addObserver(this) }

    override fun onResume(owner: LifecycleOwner) { if (!closed) mutations.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { mutations.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { mutations.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }

    fun confirmLocalMutation(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false, validForMillis: Long = 60_000L) {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
        mutations.confirmLocalMutationDev(intent, recoveryOnly, validForMillis)
    }
    fun execute(intent: BetaWorkspaceIntent, recoveryOnly: Boolean = false) = mutations.execute(intent, recoveryOnly)
    fun revoke() { mainThread(); mutations.revokeDev() }
    override fun close() {
        mainThread()
        if (!closed) { closed = true; mutations.close(); activity.lifecycle.removeObserver(this) }
    }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidWorkspaceAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidWorkspaceAuthority(activity, BetaGenesisWorkspaceMutationDev.openAndroidDev(platform, gate))
        }
    }
}
