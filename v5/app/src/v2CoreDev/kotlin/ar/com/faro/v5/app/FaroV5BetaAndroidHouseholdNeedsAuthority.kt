package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*

/** No automatic household needs action, grant or network activity on resume. */
internal class FaroV5BetaAndroidHouseholdNeedsAuthority private constructor(
    private val activity: ComponentActivity, private val owner: BetaGenesisHouseholdNeedsDev,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun main() = check(Looper.myLooper() == Looper.getMainLooper())
    private fun foreground() { main(); check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing) }
    init { main(); activity.lifecycle.addObserver(this) }
    override fun onResume(owner: LifecycleOwner) { if (!closed) this.owner.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }
    fun confirmWorkspace(a: BetaHouseholdNeedsAction) { foreground(); owner.confirmWorkspaceGestureDev(a) }
    fun confirmHousehold(a: BetaHouseholdNeedsAction) { foreground(); owner.confirmHouseholdGestureDev(a) }
    fun execute(a: BetaHouseholdNeedsAction) = owner.execute(a)
    fun revokeWorkspace() { main(); owner.revokeWorkspaceDev() }
    fun revokeHousehold() { main(); owner.revokeHouseholdDev() }
    override fun close() { main(); if (!closed) { closed = true; owner.close(); activity.lifecycle.removeObserver(this) } }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidHouseholdNeedsAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidHouseholdNeedsAuthority(activity, BetaGenesisHouseholdNeedsDev.openAndroidDev(platform,gate))
        }
    }
}
