package ar.com.faro.v5.app

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*

/** Explicit foreground confirmations only. Never dispatches Android notifications. */
internal class FaroV5BetaAndroidReminderNoticeAuthority private constructor(
    private val activity: ComponentActivity, private val authority: BetaGenesisReminderNoticeDev
) : DefaultLifecycleObserver, AutoCloseable {
    private var closed = false
    private fun mainThread() { check(Looper.myLooper() == Looper.getMainLooper()) }
    private fun foreground() {
        mainThread();check(!closed && activity.lifecycle.currentState==Lifecycle.State.RESUMED && !activity.isFinishing)
    }
    init { mainThread();activity.lifecycle.addObserver(this) }
    override fun onResume(owner: LifecycleOwner) { if(!closed) authority.foregroundEnteredDev() }
    override fun onPause(owner: LifecycleOwner) { authority.foregroundLostDev() }
    override fun onStop(owner: LifecycleOwner) { authority.foregroundLostDev() }
    override fun onDestroy(owner: LifecycleOwner) { close() }
    fun confirm(action: BetaReminderNoticeAction,scope: BetaReminderNoticeGrant,lifetime: Long=120_000L) {
        foreground();authority.confirmDev(action,scope,lifetime)
    }
    fun confirmMatter(action: BetaReminderNoticeAction,id: String,lifetime: Long=120_000L) {
        foreground();authority.confirmLinkDev(action,id,lifetime)
    }
    fun revoke(scope: BetaReminderNoticeGrant) { mainThread();authority.revokeDev(scope) }
    fun revokeLinks() { mainThread();authority.revokeLinksDev() }
    fun execute(action: BetaReminderNoticeAction) = authority.execute(action)
    override fun close() {
        mainThread()
        if(!closed){closed=true;authority.close();activity.lifecycle.removeObserver(this)}
    }
    companion object {
        fun openDev(activity: ComponentActivity,expected: BetaGenesisInstallRequest,gate: SingleProcessMaterialWriteGate): FaroV5BetaAndroidReminderNoticeAuthority {
            check(Looper.myLooper()==Looper.getMainLooper() && activity.lifecycle.currentState!=Lifecycle.State.DESTROYED && !activity.isFinishing)
            val platform=FaroV5BetaAndroidGenesisIdentity.platformDev(activity.applicationContext,expected)
            return FaroV5BetaAndroidReminderNoticeAuthority(activity,BetaGenesisReminderNoticeDev.openAndroidDev(platform,gate))
        }
    }
}
