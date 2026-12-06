package ar.com.faro.v5.app

import android.content.pm.ApplicationInfo
import android.os.Looper
import android.os.SystemClock
import android.widget.Button
import android.view.View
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
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Separate DEV native decisions over an explicitly supplied, technical root context.
 * Confirmation alone is not a source grant, it does not mount a store or expose data.
 */
internal class FaroV5W09Sql16NativeRadarReadConsent private constructor(
    private val activity: FaroV5V2CoreDevActivity,
    private val witness: FaroV5AndroidSandboxPrincipal,
    private val initial: AndroidSandboxTechnicalEvidence,
    private val selections: Selections,
    private val active: AtomicBoolean,
) : AutoCloseable {
    sealed interface Selection {
        data class Finance(val account: FinanceAccountId, val currency: FinanceCurrencyCode) : Selection
        data class Need(val id: HouseholdNeedId) : Selection
        data class Product(val key: CommercialProductKey) : Selection
        data class Objective(val id: String) : Selection
        data class Matter(val id: String) : Selection
        data class Kitchen(val principal: String) : Selection
    }

    data class Selections(
        val finance: Selection.Finance, val need: Selection.Need, val product: Selection.Product,
        val objective: Selection.Objective? = null, val matter: Selection.Matter? = null,
        val kitchen: Selection.Kitchen? = null,
    )

    /** Reference equality with the owning session is required in addition to the exact selection. */
    class Confirmation internal constructor(val selection: Selection, internal val issuedAt: Long)

    /** Safe on the read worker: no UI methods, data, or operation grant is captured. */
    class ReadFence internal constructor(
        val selection: Selection, val principalHash: String, val epoch: String,
        private val allowed: () -> Boolean,
    ) {
        fun isCurrent(): Boolean = allowed()
    }

    private val decisions = AtomicReference<Map<Selection, Confirmation>>(emptyMap())
    private val views = mutableMapOf<Selection, Button>()
    private val observers = mutableMapOf<Selection, View.OnAttachStateChangeListener>()
    private var bound = false
    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) close()
    }

    private val revokeOnTopLoss: () -> Unit = ::close

    init {
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
    }

    fun bind(
        approveFinance: Button, approveNeed: Button, approveProduct: Button,
        planning: Map<Selection, Button> = emptyMap(),
    ): Boolean {
        assertMain()
        if (planning.keys != setOfNotNull(selections.objective, selections.matter, selections.kitchen)) return false
        return bindButtons(mapOf<Selection, Button>(
            selections.finance to approveFinance, selections.need to approveNeed, selections.product to approveProduct,
        ) + planning)
    }

    fun bindFinanceOnly(button: Button): Boolean {
        assertMain()
        return bindButtons(mapOf(selections.finance to button))
    }

    fun bindKitchenOnly(button: Button): Boolean {
        assertMain()
        val kitchen = selections.kitchen ?: return false
        return bindButtons(mapOf(kitchen to button))
    }

    fun bindObjectiveOnly(button: Button): Boolean {
        assertMain()
        val objective = selections.objective ?: return false
        return bindButtons(mapOf(objective to button))
    }

    fun bindMatterOnly(button: Button): Boolean {
        assertMain()
        val matter = selections.matter ?: return false
        return bindButtons(mapOf(matter to button))
    }

    private fun bindButtons(requested: Map<Selection, Button>): Boolean {
        if (!live() || bound || requested.values.toSet().size != requested.size ||
            requested.values.any { !valid(it) }) return false
        bound = true
        views.putAll(requested)
        for ((selection, button) in requested) {
            val attachment = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) {
                    if (view !== views[selection]) return
                    decisions.set(decisions.get() - selection)
                    button.setOnClickListener(null)
                    button.removeOnAttachStateChangeListener(this)
                    views.remove(selection)
                    observers.remove(selection)
                }
            }
            observers[selection] = attachment
            button.addOnAttachStateChangeListener(attachment)
            button.setOnClickListener { clicked ->
                if (clicked === views[selection] && valid(button) && live()) {
                    decisions.set(decisions.get() + (selection to Confirmation(selection, SystemClock.elapsedRealtime())))
                }
            }
        }
        return true
    }

    fun current(selection: Selection): Confirmation? {
        assertMain()
        if (!live()) return null
        val decision = decisions.get()[selection] ?: return null
        if (views[selection]?.let(::valid) != true ||
            SystemClock.elapsedRealtime() - decision.issuedAt !in 0L until 30_000L
        ) {
            decisions.set(decisions.get() - selection)
            return null
        }
        return decision
    }

    fun captureReadFence(selection: Selection): ReadFence? {
        val token = current(selection) ?: return null
        val published = decisions
        val isActive = active
        val reader = witness
        val expected = initial
        val principal = MessageDigest.getInstance("SHA-256")
            .digest(("${expected.sessionNonce}:${expected.applicationId}:${expected.applicationUid}").toByteArray())
            .joinToString("") { "%02x".format(it) }
        return ReadFence(selection, principal, expected.sessionNonce) {
            fun stillCurrent() =
                isActive.get() && activity.hasSyntheticTopFocus() && published.get()[selection] === token &&
                    SystemClock.elapsedRealtime() - token.issuedAt in 0L until 30_000L
            stillCurrent() && reader.currentEvidenceOrNull() == expected && stillCurrent()
        }
    }

    private fun valid(button: Button): Boolean =
        button.context === activity && button.isAttachedToWindow && button.isShown &&
            button.windowToken != null && button.windowToken == activity.window.decorView.windowToken

    private fun live(): Boolean {
        if (!active.get()) return false
        if (!activity.hasSyntheticTopFocus() || activity.isFinishing || activity.isDestroyed ||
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
        if (!active.compareAndSet(true, false)) return
        decisions.set(emptyMap())
        for ((selection, button) in views) {
            observers[selection]?.let { button.removeOnAttachStateChangeListener(it) }
            button.setOnClickListener(null)
        }
        observers.clear()
        views.clear()
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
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
            if (!FaroV5V2CoreDevPackagePolicy.acceptsSyntheticEnrollment(app.packageName) ||
                (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 ||
                FaroV5HostCertification.V2_ACTIVE_ENABLED ||
                !activity.hasSyntheticTopFocus() || activity.isFinishing || activity.isDestroyed ||
                !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) return null
            val rootValid = runCatching {
                privateRoot.parent == app.noBackupFilesDir.toPath().toRealPath() &&
                    privateRoot.fileName.toString().startsWith("faro-p2-sql16-") &&
                    Files.isDirectory(privateRoot, NOFOLLOW_LINKS) && privateRoot.toRealPath() == privateRoot
            }.getOrDefault(false)
            if (!rootValid) return null
            val epoch = UUID.randomUUID().toString()
            val active = AtomicBoolean(true)
            val proof = FaroV5AndroidSandboxPrincipal(
                app.packageName, selected, FileActiveGenerationPointer(privateRoot), epoch,
                { epoch.takeIf { active.get() } },
                AndroidPlatformSandboxFactsReader(app),
            )
            val initial = proof.currentEvidenceOrNull()
            if (initial == null) {
                proof.close()
                return null
            }
            return FaroV5W09Sql16NativeRadarReadConsent(activity, proof, initial, selections, active)
        }
    }
}
