package ar.com.faro.v5.app

import android.content.pm.ApplicationInfo
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.UUID

/**
 * Separate DEV native decisions over an explicitly supplied, technical root context.
 * Confirmation alone is not a source grant, it does not mount a store or expose data.
 */
internal class FaroV5W09Sql16NativeRadarReadConsent private constructor(
    private val activity: FaroV5V2CoreDevActivity,
    private val witness: FaroV5AndroidSandboxPrincipal,
    private val initial: AndroidSandboxTechnicalEvidence,
    private val selections: Selections,
) : AutoCloseable {
    sealed interface Selection {
        data class Finance(val account: FinanceAccountId, val currency: FinanceCurrencyCode) : Selection
        data class Need(val id: HouseholdNeedId) : Selection
        data class Product(val key: CommercialProductKey) : Selection
    }

    data class Selections(val finance: Selection.Finance, val need: Selection.Need, val product: Selection.Product)

    /** Reference equality with the owning session is required in addition to the exact selection. */
    class Confirmation internal constructor(val selection: Selection, internal val issuedAt: Long)

    private val decisions = mutableMapOf<Selection, Confirmation>()
    private val views = mutableMapOf<Selection, Button>()
    private var closed = false
    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) close()
    }

    init { activity.lifecycle.addObserver(observer) }

    fun bind(approveFinance: Button, approveNeed: Button, approveProduct: Button): Boolean {
        assertMain()
        val requested = mapOf<Selection, Button>(
            selections.finance to approveFinance, selections.need to approveNeed, selections.product to approveProduct,
        )
        if (!live() || views.isNotEmpty() || requested.values.toSet().size != 3 ||
            requested.values.any { !valid(it) }) return false
        views.putAll(requested)
        for ((selection, button) in requested) {
            button.setOnClickListener { clicked ->
                if (clicked === views[selection] && valid(button) && live()) {
                    decisions[selection] = Confirmation(selection, SystemClock.elapsedRealtime())
                }
            }
        }
        return true
    }

    fun current(selection: Selection): Confirmation? {
        assertMain()
        if (!live()) return null
        val decision = decisions[selection] ?: return null
        if (views[selection]?.let(::valid) != true ||
            SystemClock.elapsedRealtime() - decision.issuedAt !in 0L until 30_000L
        ) {
            decisions.remove(selection)
            return null
        }
        return decision
    }

    private fun valid(button: Button): Boolean =
        button.context === activity && button.isAttachedToWindow && button.isShown &&
            button.windowToken != null && button.windowToken == activity.window.decorView.windowToken

    private fun live(): Boolean {
        if (closed) return false
        if (activity.isFinishing || activity.isDestroyed ||
            !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            witness.currentEvidenceOrNull() != initial
        ) {
            close()
            return false
        }
        return true
    }

    override fun close() {
        assertMain()
        if (closed) return
        closed = true
        decisions.clear()
        views.values.forEach { it.setOnClickListener(null) }
        views.clear()
        activity.lifecycle.removeObserver(observer)
        witness.close()
    }

    companion object {
        private fun assertMain() = check(Looper.myLooper() == Looper.getMainLooper())

        /** Technical liveness only. No issuer of persistent ACLs, Apply or owner read tickets. */
        fun open(
            activity: FaroV5V2CoreDevActivity,
            privateRoot: Path,
            selected: ActiveGenerationPointer,
            selections: Selections,
        ): FaroV5W09Sql16NativeRadarReadConsent? {
            assertMain()
            val app = activity.application
            if (app.packageName != "ar.com.faro.alpha.v2coredev" ||
                (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 ||
                FaroV5HostCertification.V2_ACTIVE_ENABLED ||
                activity.isFinishing || activity.isDestroyed ||
                !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) return null
            val rootValid = runCatching {
                privateRoot.parent == app.noBackupFilesDir.toPath().toRealPath() &&
                    privateRoot.fileName.toString().startsWith("faro-p2-sql16-") &&
                    Files.isDirectory(privateRoot, NOFOLLOW_LINKS) && privateRoot.toRealPath() == privateRoot
            }.getOrDefault(false)
            if (!rootValid) return null
            val epoch = UUID.randomUUID().toString()
            val proof = FaroV5AndroidSandboxPrincipal(
                app.packageName, selected, FileActiveGenerationPointer(privateRoot), epoch,
                { epoch.takeIf { activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) } },
                AndroidPlatformSandboxFactsReader(app),
            )
            val initial = proof.currentEvidenceOrNull()
            if (initial == null) {
                proof.close()
                return null
            }
            return FaroV5W09Sql16NativeRadarReadConsent(activity, proof, initial, selections)
        }
    }
}
