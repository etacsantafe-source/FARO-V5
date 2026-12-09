package ar.com.faro.v5.app

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ProductFirst only; there is intentionally no path from these controls to Apply. */
internal class FaroV5ProductBudgetReviewControls(
    context: Context,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val commitMonitor: Any,
    private val visible: () -> Boolean,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : LinearLayout(context) {
    private class Gesture
    private val current = AtomicReference<Gesture?>()
    private var scope: CoroutineScope? = null
    private val status = TextView(context).apply {
        tag = "p004b-status"
        text = IDLE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val actions = LinearLayout(context).apply { orientation = VERTICAL }
    private val open = button("Abrir revisión de presupuesto de prueba") { start(null, null) }.apply {
        tag = "p004b-open"
    }

    init {
        tag = "p004b-controls"
        orientation = VERTICAL
        addView(open)
        addView(status)
        addView(actions)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    override fun onDetachedFromWindow() {
        revoke()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    fun revoke() {
        synchronized(commitMonitor) { current.set(null) }
        status.text = IDLE
        actions.removeAllViews()
        open.isEnabled = true
    }

    private fun visibleNow() = isAttachedToWindow && isShown && visible()
    private fun live(gesture: Gesture) = current.get() === gesture && hostLive()

    private fun start(
        existing: FaroV5V2CoreDevAuthority.Session.BudgetPreview?,
        prior: Gesture?,
        confirm: Boolean = true,
    ) {
        if (prior != null && !live(prior)) return
        if (prior == null && !open.isEnabled) return
        if (!visibleNow() || !foregroundGesture() || !hostLive()) {
            revoke()
            return
        }
        val work = scope ?: return
        val gesture = Gesture()
        synchronized(commitMonitor) {
            if (prior != null && current.get() !== prior) return
            current.set(gesture)
        }
        open.isEnabled = false
        actions.removeAllViews()
        status.text = "Verificando revisión de prueba…"
        val fence = ProductChatCommitFence { commit ->
            synchronized(commitMonitor) {
                check(live(gesture)) { "Product preview gesture no longer active" }
                commit()
            }
        }
        work.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (existing == null) session.openBudgetPreview(fence) { live(gesture) }
                    else session.decideBudgetPreview(existing, confirm, fence) { live(gesture) }
                }.onFailure {
                    android.util.Log.w("FaroP004BDev", "Preview unavailable (${it.javaClass.simpleName})")
                }.getOrNull()
            }
            if (current.get() !== gesture) return@launch
            if (!live(gesture) || !visibleNow()) {
                revoke()
                return@launch
            }
            open.isEnabled = true
            if (result == null) {
                status.text = "Revisión no disponible. Seleccioná un Chat y volvé a abrirla."
                return@launch
            }
            status.text = "Chat: ${result.chatTitle}\nPresupuesto ficticio ARS 123,45. No aplica cambios.\n" +
                when (result.state) {
                    ConversationPlanReviewState.PENDING -> "Pendiente de revisión."
                    ConversationPlanReviewState.APPROVED -> "Revisión confirmada. No se aplicó nada."
                    ConversationPlanReviewState.DISCARDED -> "Revisión descartada."
                    else -> error("Unsupported preview state")
                }
            if (result.state == ConversationPlanReviewState.PENDING) {
                actions.addView(button("Confirmar revisión") { start(result, gesture) }.apply { tag = "p004b-confirm" })
            }
            if (result.state == ConversationPlanReviewState.PENDING || result.state == ConversationPlanReviewState.APPROVED) {
                actions.addView(button("Descartar revisión") { start(result, gesture, false) }.apply { tag = "p004b-discard" })
            }
        }
    }

    private fun button(label: String, click: () -> Unit) = Button(context).apply {
        minHeight = (48 * resources.displayMetrics.density).toInt()
        text = label
        isAllCaps = false
        setOnClickListener { click() }
    }

    private companion object {
        const val IDLE = "Revisión de prueba. No aplica cambios."
    }
}
