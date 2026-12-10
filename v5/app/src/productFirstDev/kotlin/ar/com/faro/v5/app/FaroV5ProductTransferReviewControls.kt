package ar.com.faro.v5.app

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceTransferHost.Display
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceTransferHost.Gesture
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A separately identified DEV-only transfer, not the read-only projection or the budget. */
internal class FaroV5ProductTransferReviewControls(
    context: Context,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val commitMonitor: Any,
    private val visible: () -> Boolean,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : LinearLayout(context) {
    private class Token
    private val current = AtomicReference<Token?>()
    private var scope: CoroutineScope? = null
    private val status = TextView(context).apply {
        tag = "p004d3-status"
        text = IDLE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val actions = LinearLayout(context).apply { orientation = VERTICAL }
    private val open = button("Revisar transferencia ficticia DEV · ARS 8,50", "p004d3-open") {
        act(Gesture.OPEN, null, null)
    }

    init {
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
        open.isEnabled = true
        status.text = IDLE
        actions.removeAllViews()
    }

    private fun visibleNow() = isAttachedToWindow && isShown && visible()
    private fun live(t: Token) = current.get() === t && hostLive()

    private fun act(action: Gesture, previous: Display?, prior: Token?) {
        if ((prior != null && !live(prior)) || !visibleNow() || !foregroundGesture() || !hostLive()) return
        if (prior == null && !open.isEnabled) return
        val work = scope ?: return
        val token = Token()
        synchronized(commitMonitor) {
            if (prior != null && current.get() !== prior) return
            current.set(token)
        }
        open.isEnabled = false
        actions.removeAllViews()
        status.text = "Verificando la transferencia ficticia…"
        val fence = ProductChatCommitFence { commit ->
            synchronized(commitMonitor) { check(live(token)); commit() }
        }
        val app = context.applicationContext
        work.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    session.withExactProductTransferWorkspace(fence, { live(token) }) { owner, identity, commit, current ->
                        FaroV5ProductFinanceSyntheticRead.exactTransfer(app, owner, identity, action, previous, commit, current)
                    }
                }.onFailure {
                    val frames = it.stackTrace.filter { frame -> frame.className.startsWith("ar.com.faro.") }
                        .take(8).joinToString(" ← ") { frame ->
                            frame.className.substringAfterLast('.') + "." + frame.methodName + ":" + frame.lineNumber
                        }
                    android.util.Log.w("FaroP004D3", "Transfer unavailable (${it.javaClass.simpleName}): $frames")
                }.getOrNull()
            }
            if (current.get() !== token) return@launch
            if (!live(token) || !visibleNow()) { revoke(); return@launch }
            open.isEnabled = true
            if (result == null) {
                status.text = "No se confirmó ningún resultado. No vuelvas a aplicar sin verificar."
                return@launch
            }
            val detail = when (result.state) {
                ConversationPlanReviewState.PENDING -> "Revisión pendiente."
                ConversationPlanReviewState.APPROVED -> "Revisión confirmada. Todavía no se registró el gasto."
                ConversationPlanReviewState.COMMITTED -> "Recibo confirmado: ${checkNotNull(result.receiptId)}"
                ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN ->
                    "Resultado pendiente de verificar. No se volverá a aplicar."
                ConversationPlanReviewState.DISCARDED -> "Revisión descartada."
                ConversationPlanReviewState.REJECTED -> "Revisión rechazada."
            }
            status.text = "Chat: ${result.title}\nTransferencia ficticia DEV · ARS 8,50. Caja origen DEV → Caja destino DEV. No mueve dinero.\n$detail"
            fun control(text: String, tag: String, next: Gesture) =
                actions.addView(button(text, tag) { act(next, result, token) })
            when (result.state) {
                ConversationPlanReviewState.PENDING -> control("Confirmar transferencia ficticia", "p004d3-approve", Gesture.APPROVE)
                ConversationPlanReviewState.APPROVED -> control("Aplicar transferencia ficticia", "p004d3-apply", Gesture.APPLY)
                ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN ->
                    control("Verificar recibo sin reaplicar", "p004d3-recover", Gesture.RECOVER)
                else -> Unit
            }
            if (result.state in setOf(ConversationPlanReviewState.PENDING, ConversationPlanReviewState.APPROVED))
                control("Descartar transferencia ficticia", "p004d3-discard", Gesture.DISCARD)
        }
    }

    private fun button(label: String, key: String, click: () -> Unit) = Button(context).apply {
        minHeight = (48 * resources.displayMetrics.density).toInt()
        text = label
        tag = key
        isAllCaps = false
        setOnClickListener { click() }
    }

    private companion object {
        const val IDLE = "Transferencia ficticia separada. No cambia tus saldos."
    }
}
