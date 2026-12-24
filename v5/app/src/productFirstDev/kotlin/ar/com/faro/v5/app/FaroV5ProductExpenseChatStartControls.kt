package ar.com.faro.v5.app

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceExpenseHost.Gesture
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ProductFirst DEV has an explicit OPEN gesture here; only Finanzas exposes Approve and Apply. */
internal class FaroV5ProductExpenseChatStartControls(
    context: Context,
    private val chat: ConversationId,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val commitMonitor: Any,
    private val destinationCurrent: () -> Boolean,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : LinearLayout(context) {
    private val style = FaroV5ProductNativeStyle(context)
    private class Ticket

    private data class SelectedStamp(val revision: Long, val pending: Boolean)

    private sealed interface Result {
        data class Rearm(val revision: Long) : Result
        data object ExistingPending : Result
        data object Pending : Result
        data object OtherState : Result
    }

    private val ongoing = AtomicReference<Ticket?>(null)
    private var scope: CoroutineScope? = null
    private var stamp: Long? = null
    private var message = ""
    private var started = false
    private var readMessage = ""
    private val status = TextView(context).apply {
        tag = "p004d4-chat-status"
        setTextColor(style.ink)
        textSize = 14f
        setPadding(style.dp(12), style.dp(2), style.dp(12), style.dp(2))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val prepare = Button(context).apply {
        text = "Iniciar gasto ficticio · ARS 12,34"
        tag = "p004d4-chat-start"
        isAllCaps = false
        minHeight = (48 * resources.displayMetrics.density).toInt()
        isEnabled = false
        style.button(this, primaryAction = true, symbol = "plus")
        setOnClickListener { start() }
    }

    private val consult = Button(context).apply {
        text = "Consultar estado del gasto"
        tag = "chat-m4b-expense-consult"
        isAllCaps = false
        minHeight = (48 * resources.displayMetrics.density).toInt()
        style.button(this, symbol = null)
        setOnClickListener { consultStatus() }
    }
    private val readStatus = TextView(context).apply {
        tag = "chat-m4b-expense-status"
        setTextColor(style.ink)
        textSize = 14f
        setPadding(style.dp(12), style.dp(2), style.dp(12), style.dp(2))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    init {
        orientation = VERTICAL
        setPadding(style.dp(12), style.dp(2), style.dp(12), style.dp(2))
        addView(prepare, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(status)
        addView(consult, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = style.dp(4)
        })
        addView(readStatus)
        render()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        post { render(); refresh() }
    }
    override fun onDetachedFromWindow() {
        revoke()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        // These callbacks may arrive while the parent is reattaching.
        if (scope == null) return
        if (isVisible) refresh() else revoke()
    }

    fun revoke() {
        synchronized(commitMonitor) { ongoing.set(null) }
        stamp = null
        message = ""
        readMessage = ""
        started = false
        render()
    }

    fun refresh() {
        val work = scope ?: return
        if (!visible() || !hostLive() || ongoing.get() != null || stamp != null || started) return
        val ticket = Ticket()
        ongoing.set(ticket)
        render()
        work.launch {
            val selected = withContext(Dispatchers.IO) {
                runCatching {
                    // A read for the ephemeral view only: no asset enrollment and no Review.
                    session.withExactProductExpenseWorkspace(
                        ProductChatCommitFence { error("Chat stamp may not write") }, { live(ticket) },
                    ) { owner, _, _, _ ->
                        val snapshot = owner.snapshot()
                        if (snapshot.workspace.activeConversationId != chat) return@withExactProductExpenseWorkspace null
                        val row = snapshot.workspace.conversations.singleOrNull { it.id == chat && !it.archived }
                            ?: return@withExactProductExpenseWorkspace null
                        SelectedStamp(snapshot.revision, row.hasPendingReview)
                    }
                }.getOrNull()
            }
            if (!ongoing.compareAndSet(ticket, null)) return@launch
            if (visible() && hostLive()) {
                // The canonical pending flag is only generic Workspace metadata.
                // No owner lookup, receipt inference or automatic recovery.
                if (selected?.pending == true) {
                    stamp = null
                    started = true
                    message = PENDING_NOTICE
                } else {
                    stamp = selected?.revision
                }
                render()
            }
        }
    }

    private fun start() {
        val work = scope ?: return
        val expected = stamp ?: return
        if (!prepare.isEnabled || !visible() || !foregroundGesture() || !hostLive()) return
        val ticket = Ticket()
        synchronized(commitMonitor) {
            if (ongoing.get() != null) return
            ongoing.set(ticket)
        }
        stamp = null
        readMessage = ""
        message = "Preparando revisión…"
        render()
        val app = context.applicationContext
        val actionFence = ProductChatCommitFence { commit ->
            synchronized(commitMonitor) { check(live(ticket)); commit() }
        }
        work.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    session.withExactProductExpenseWorkspace(actionFence, { live(ticket) }) { owner, identity, fence, current ->
                        // The same canonical gate stays held through OPEN and Workspace's own CAS.
                        val snapshot = owner.snapshot()
                        if (snapshot.workspace.activeConversationId != chat) return@withExactProductExpenseWorkspace null
                        val row = snapshot.workspace.conversations.singleOrNull { it.id == chat && !it.archived }
                            ?: return@withExactProductExpenseWorkspace null
                        // A stale armed gesture cannot OPEN while a review is unresolved.
                        if (row.hasPendingReview) return@withExactProductExpenseWorkspace Result.ExistingPending
                        if (snapshot.revision != expected) return@withExactProductExpenseWorkspace Result.Rearm(snapshot.revision)
                        val review = FaroV5ProductFinanceSyntheticRead.exactExpense(
                            app, owner, identity, Gesture.OPEN, null, fence, current,
                        ) ?: return@withExactProductExpenseWorkspace null
                        check(review.context.conversationId == chat)
                        if (review.state == ConversationPlanReviewState.PENDING) Result.Pending else Result.OtherState
                    }
                }.onFailure {
                    android.util.Log.w("FaroP004D4", "Expense start unavailable (${it.javaClass.simpleName})")
                }.getOrNull()
            }
            if (!ongoing.compareAndSet(ticket, null)) return@launch
            if (!visible() || !hostLive()) { revoke(); return@launch }
            when (result) {
                is Result.Rearm -> {
                    stamp = result.revision
                    message = "El chat cambió. Volvé a tocar para preparar la revisión."
                }
                Result.ExistingPending -> {
                    started = true
                    message = PENDING_NOTICE
                }
                Result.Pending -> {
                    started = true
                    message = "Revisión pendiente en Finanzas. No se registró ningún gasto."
                }
                Result.OtherState -> {
                    started = true
                    message = "Consultá Finanzas para ver el estado de la revisión."
                }
                null -> {
                    message = "No se pudo preparar la revisión."
                    refresh()
                }
            }
            render()
        }
    }

    private fun consultStatus() {
        val work = scope ?: return
        if (!consult.isEnabled || !visible() || !foregroundGesture() || !hostLive()) return
        val ticket = Ticket()
        synchronized(commitMonitor) {
            if (ongoing.get() != null) return
            ongoing.set(ticket)
        }
        readMessage = "Consultando la revisión registrada en el Chat…"
        render()
        work.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { session.readProductExpenseReviewForSelectedChat(chat) { live(ticket) } }
                    .getOrNull()
            }
            if (ongoing.get() !== ticket || !visible() || !hostLive()) {
                // Never let an obsolete callback revoke a later, independently authorized gesture.
                if (ongoing.compareAndSet(ticket, null)) revoke()
                return@launch
            }
            if (!ongoing.compareAndSet(ticket, null)) return@launch
            if (!visible() || !hostLive()) { revoke(); return@launch }
            // An explicit observation may discover pending work after the stamp was armed.
            // Keep OPEN closed until a fresh destination/session reads canonical metadata.
            if (result == null || result.state in setOf(
                    ConversationPlanReviewState.PENDING, ConversationPlanReviewState.APPROVED,
                    ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN)) {
                stamp = null
                if (result != null) {
                    started = true
                    if (message.isEmpty()) message = PENDING_NOTICE
                }
            }
            readMessage = if (result == null) {
                "Estado no disponible. No se consultó Finanzas."
            } else when (result.state) {
                null -> "No hay revisión de gasto registrada en este Chat. No se consultó Finanzas."
                ConversationPlanReviewState.PENDING -> "Revisión pendiente en el Chat. No se registró un recibo en el Chat."
                ConversationPlanReviewState.APPROVED -> "Revisión confirmada en el Chat. Todavía sin recibo registrado."
                ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN ->
                    "Resultado pendiente de verificar. No vuelvas a aplicar. Consultá Finanzas."
                ConversationPlanReviewState.REJECTED -> "Revisión rechazada en el Chat. Consultá Finanzas para verificar."
                ConversationPlanReviewState.DISCARDED -> "Revisión descartada en el Chat."
                ConversationPlanReviewState.COMMITTED ->
                    "Recibo registrado en el Chat: ${checkNotNull(result.receiptId)}. Consultá Finanzas para verificarlo."
            }
            render()
            if (result != null && result.state == null && !started && stamp == null) refresh()
        }
    }

    private fun visible() = isAttachedToWindow && isShown && destinationCurrent()
    private fun live(ticket: Ticket) = ongoing.get() === ticket && hostLive() && destinationCurrent()

    private companion object {
        const val PENDING_NOTICE = "Hay cambios pendientes en este Chat. Consultá su estado antes de iniciar otro gasto."
    }

    private fun render() {
        prepare.isEnabled = stamp != null && ongoing.get() == null && !started
        status.text = message
        status.visibility = if (message.isEmpty()) GONE else VISIBLE
        consult.isEnabled = ongoing.get() == null && scope != null
        readStatus.text = readMessage
        readStatus.visibility = if (readMessage.isEmpty()) GONE else VISIBLE
    }
}
