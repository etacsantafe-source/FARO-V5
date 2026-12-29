package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.BetaPlanningAction
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisPlanningCreateDev

/** DEV local explicit confirmations. No launcher/provider or owner activity on resume. */
internal class FaroV5BetaAndroidPlanningCreateAuthority private constructor(
    private val activity: ComponentActivity,
    private val planning: BetaGenesisPlanningCreateDev,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    private fun requireForeground() {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
    }
    init { mainThread(); activity.lifecycle.addObserver(this) }

    override fun onResume(owner: LifecycleOwner) { if (!closed) planning.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { planning.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { planning.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }

    fun confirmWorkspaceGesture(action: BetaPlanningAction, validForMillis: Long = 120_000L) {
        requireForeground(); planning.confirmWorkspaceGestureDev(action, validForMillis)
    }
    fun confirmObjectiveGesture(action: BetaPlanningAction, validForMillis: Long = 120_000L) {
        requireForeground(); planning.confirmObjectiveGestureDev(action, validForMillis)
    }
    fun confirmMatterGesture(action: BetaPlanningAction, validForMillis: Long = 120_000L) {
        requireForeground(); planning.confirmMatterGestureDev(action, validForMillis)
    }
    fun confirmReminderGesture(action: BetaPlanningAction, validForMillis: Long = 120_000L) {
        requireForeground(); planning.confirmReminderGestureDev(action, validForMillis)
    }
    fun confirmReminderMatterLink(action: BetaPlanningAction, matter: String, validForMillis: Long = 120_000L) {
        requireForeground(); planning.confirmReminderMatterLinkDev(action, matter, validForMillis)
    }
    fun revokeReminderMatterLinks() { mainThread(); planning.revokeReminderMatterLinksDev() }
    fun execute(action: BetaPlanningAction) = planning.execute(action)
    fun revokeWorkspace() { mainThread(); planning.revokeWorkspaceDev() }
    fun revokeOwner() { mainThread(); planning.revokeOwnerDev() }
    override fun close() {
        mainThread()
        if (!closed) { closed = true; planning.close(); activity.lifecycle.removeObserver(this) }
    }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidPlanningCreateAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidPlanningCreateAuthority(activity, BetaGenesisPlanningCreateDev.openAndroidDev(platform, gate))
        }
    }
}
