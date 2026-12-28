package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisReadGrantOwner
import ar.com.faro.v5.maintenance.BetaGenesisReadScope

/** DEV only, deliberately unmounted from the launcher. Only explicit local
 * confirmation in this controller can enter an owner grant; lifecycle alone cannot. */
internal class FaroV5BetaAndroidReadAuthority private constructor(
    private val activity: ComponentActivity,
    private val owner: BetaGenesisReadGrantOwner,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    init { mainThread(); activity.lifecycle.addObserver(this) }

    override fun onResume(owner: LifecycleOwner) { if (!closed) this.owner.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { this.owner.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }

    fun confirmLocalRead(scope: BetaGenesisReadScope, validForMillis: Long = 30_000L) {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
        owner.confirmLocalReadDev(scope, validForMillis)
    }
    fun revoke(scope: BetaGenesisReadScope) { mainThread(); owner.revokeDev(scope) }
    fun workspace() = owner.workspace()
    fun selectedReadback(target: ConversationId, expectedRevision: Long) = owner.selectedReadback(target,expectedRevision)
    fun finance() = owner.finance()
    fun household() = owner.household()
    fun objectives() = owner.objectives()
    fun matters() = owner.matters()
    override fun close() {
        mainThread()
        if (!closed) { closed = true; owner.close(); activity.lifecycle.removeObserver(this) }
    }

    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidReadAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidReadAuthority(activity, BetaGenesisReadGrantOwner.openAndroidDev(platform, gate))
        }
    }
}
