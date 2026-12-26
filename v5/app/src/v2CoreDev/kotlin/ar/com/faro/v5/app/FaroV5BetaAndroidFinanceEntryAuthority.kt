package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.BetaFinanceEntryAction
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisFinanceEntryDev

/** DEV local explicit confirmations. No launcher/provider or financial activity on resume. */
internal class FaroV5BetaAndroidFinanceEntryAuthority private constructor(
    private val activity: ComponentActivity,
    private val finance: BetaGenesisFinanceEntryDev,
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    private fun requireForeground() {
        mainThread()
        check(!closed && activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.isFinishing)
    }
    init { mainThread(); activity.lifecycle.addObserver(this) }

    override fun onResume(owner: LifecycleOwner) { if (!closed) finance.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { finance.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { finance.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }

    fun confirmWorkspaceGesture(action: BetaFinanceEntryAction, validForMillis: Long = 120_000L) {
        requireForeground(); finance.confirmWorkspaceGestureDev(action, validForMillis)
    }
    fun confirmFinanceGesture(action: BetaFinanceEntryAction, validForMillis: Long = 120_000L) {
        requireForeground(); finance.confirmFinanceGestureDev(action, validForMillis)
    }
    fun execute(action: BetaFinanceEntryAction) = finance.execute(action)
    fun revokeWorkspace() { mainThread(); finance.revokeWorkspaceDev() }
    fun revokeFinance() { mainThread(); finance.revokeFinanceDev() }
    override fun close() {
        mainThread()
        if (!closed) { closed = true; finance.close(); activity.lifecycle.removeObserver(this) }
    }
    companion object {
        fun openDev(activity: ComponentActivity, expected: BetaGenesisInstallRequest,
            gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidFinanceEntryAuthority {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.lifecycle.currentState != Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform = FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext, expected)
            return FaroV5BetaAndroidFinanceEntryAuthority(activity, BetaGenesisFinanceEntryDev.openAndroidDev(platform, gate))
        }
    }
}
