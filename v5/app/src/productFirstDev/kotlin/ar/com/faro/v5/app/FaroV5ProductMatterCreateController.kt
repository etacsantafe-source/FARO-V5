package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.Sql16DevProductMatterCreateHost
import ar.com.faro.v5.maintenance.Sql16DevProductMatterCreateHost.Gesture
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.surface.*
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Independent foreground gestures, not the read/Radar grant. */
internal class FaroV5ProductMatterCreateController(
    private val context: Context,
    private val executor: Executor,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val commitMonitor: Any,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5MatterCreatePort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    private val visible = AtomicBoolean()
    private val mutable = MutableStateFlow<FaroV5MatterCreateState>(FaroV5MatterCreateState.Inactive)
    override val state: StateFlow<FaroV5MatterCreateState> = mutable
    private var previous: Sql16DevProductMatterCreateHost.Display? = null
    override fun enter() { visible.set(true); revoke() }
    override fun leave() { synchronized(commitMonitor) { visible.set(false) }; revoke() }
    fun revoke() {
        synchronized(commitMonitor) { epoch.incrementAndGet() }
        previous = null
        mutable.value = if (visible.get()) FaroV5MatterCreateState.Idle else FaroV5MatterCreateState.Inactive
    }

    private fun date(value: String): Long? = value.trim().takeIf(String::isNotEmpty)?.let {
        LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    private fun parse(form: FaroV5MatterCreateForm) = MatterReviewForm(MatterTitle.of(form.title), MatterDetail.of(form.detail),
        MatterPriority.valueOf(form.priority.name), form.review.trim().takeIf(String::isNotEmpty)?.let(LocalDate::parse), date(form.due))
    override fun open(form: FaroV5MatterCreateForm) {
        val parsed = runCatching { parse(form) }.getOrNull()
        if (parsed == null) {
            android.util.Log.w("FaroMatterM4B1", "Form rejected by canonical types")
            mutable.value = FaroV5MatterCreateState.Error("Completá título y fechas válidas (AAAA-MM-DD).")
            return
        }
        android.util.Log.d("FaroMatterM4B1", "Canonical form accepted; opening Review")
        run(Gesture.OPEN, parsed)
    }
    override fun createReviewChat() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (mutable.value != FaroV5MatterCreateState.NeedsChat || !visible.get() || !foregroundGesture() || !hostLive()) return
        val ticket = synchronized(commitMonitor) { epoch.incrementAndGet() }
        val started = SystemClock.elapsedRealtime()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            SystemClock.elapsedRealtime() - started in 0L until 60_000L
        val fence = ProductChatCommitFence { commit -> synchronized(commitMonitor) { check(live()); commit() } }
        previous = null
        mutable.value = FaroV5MatterCreateState.Busy
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 60_000L)
        try {
            executor.execute {
                val ready = runCatching {
                    session.withExactProductMatterCreateWorkspace(fence, ::live) { owner, _, guarded, current ->
                        val before = owner.snapshot().workspace
                        if (before.activeConversationId != null) {
                            return@withExactProductMatterCreateWorkspace before.conversations.any {
                                it.id == before.activeConversationId && !it.archived && !it.hasPendingReview
                            }
                        }
                        if (before.conversations.any { it.hasPendingReview } || !current())
                            return@withExactProductMatterCreateWorkspace false
                        // User pressed Crear chat de revisión; never create an automatic chat on startup or OPEN.
                        val nonce = java.util.UUID.randomUUID().toString()
                        val proposed = ConversationId("p0-chat-$nonce")
                        val result = owner.createProductChat(proposed, System.currentTimeMillis(),
                            IdempotencyKey("asuntos-m4b1-chat:$nonce"), guarded)
                        result is ConversationSelectionResult.Saved && current() &&
                            owner.snapshot().workspace.activeConversationId == proposed
                    }
                }.onFailure { android.util.Log.w("FaroMatterM4B1", "Chat creation denied: ${it.javaClass.simpleName}") }.getOrNull()
                main.post {
                    if (epoch.get() != ticket) return@post
                    if (!live() || !foregroundGesture()) { revoke(); return@post }
                    mutable.value = if (ready == true) FaroV5MatterCreateState.ChatReady
                        else FaroV5MatterCreateState.Error("No se pudo seleccionar un chat de revisión. No se creó ningún asunto.")
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }

    override fun mutate(request: FaroV5MatterMutationRequest) {
        val displayed = previous ?: return
        if (displayed.state != ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.COMMITTED) return
        val record = displayed.record ?: return
        val parsed = runCatching {
            when (request) {
                is FaroV5MatterMutationRequest.Edit -> Sql16DevProductMatterCreateHost.MutationRequest(
                    MatterReviewChange.Edit(parse(request.form), request.reason.trim()))
                is FaroV5MatterMutationRequest.Transition -> Sql16DevProductMatterCreateHost.MutationRequest(
                    MatterReviewChange.Transition(record.status, MatterStatus.valueOf(request.status), request.reason.trim()))
                is FaroV5MatterMutationRequest.Snooze -> Sql16DevProductMatterCreateHost.MutationRequest(
                    MatterReviewChange.Snooze(date(request.due), request.reason.trim()))
                FaroV5MatterMutationRequest.Undo -> {
                    check(displayed.canUndo)
                    Sql16DevProductMatterCreateHost.MutationRequest(undo = true)
                }
            }
        }.getOrNull()
        if (parsed == null) {
            mutable.value = FaroV5MatterCreateState.Error("Cambio inválido. Revisá los campos y consultá nuevamente.")
            return
        }
        run(Gesture.OPEN, mutation = parsed)
    }
    override fun consult() = run(Gesture.OPEN)
    override fun approve() = run(Gesture.APPROVE)
    override fun discard() = run(Gesture.DISCARD)
    override fun apply() = run(Gesture.APPLY)
    override fun recover() = run(Gesture.RECOVER)

    private fun run(action: Gesture, form: MatterReviewForm? = null, mutation: Sql16DevProductMatterCreateHost.MutationRequest? = null) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) {
            android.util.Log.w("FaroMatterM4B1", "Gesture denied: destination/foreground/session not current")
            revoke()
            return
        }
        if (mutable.value == FaroV5MatterCreateState.Busy) return
        val prior = previous
        if (action in setOf(Gesture.APPROVE, Gesture.DISCARD, Gesture.APPLY) && prior == null) return
        val ticket = synchronized(commitMonitor) { epoch.incrementAndGet() }
        val started = SystemClock.elapsedRealtime()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            SystemClock.elapsedRealtime() - started in 0L until 60_000L
        val fence = ProductChatCommitFence { commit ->
            synchronized(commitMonitor) { check(live()); commit() }
        }
        android.util.Log.d("FaroMatterM4B1", "Gesture admitted: ${action.name}")
        mutable.value = FaroV5MatterCreateState.Busy
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 60_000L)
        try {
            executor.execute {
                if (action == Gesture.OPEN && form != null) {
                    val selected = runCatching {
                        session.withExactProductMatterCreateWorkspace(
                            ProductChatCommitFence { error("Selection check is read-only") }, ::live,
                        ) { owner, _, _, current ->
                            val snapshot = owner.snapshot().workspace
                            current() && snapshot.conversations.any { it.id == snapshot.activeConversationId && !it.archived }
                        }
                    }.getOrNull()
                    if (selected != true) {
                        android.util.Log.d("FaroMatterM4B1", "Selection before enrollment: ${if (selected == false) "EMPTY" else "UNAVAILABLE"}")
                        main.post {
                            if (epoch.get() != ticket) return@post
                            if (!live() || !foregroundGesture()) { revoke(); return@post }
                            previous = null
                            mutable.value = if (selected == false) FaroV5MatterCreateState.NeedsChat
                                else FaroV5MatterCreateState.Error("No se pudo comprobar el chat seleccionado.")
                        }
                        return@execute
                    }
                }
                val result = runCatching {
                    FaroV5ProductMatterWriteEnrollment.action(context, session, action, form, prior, fence, ::live, mutation)
                }.onFailure { android.util.Log.w("FaroMatterM4B1", "Asuntos action denied: ${it.javaClass.simpleName}") }.getOrNull()
                android.util.Log.d("FaroMatterM4B1", "Owner result: ${result?.state?.name ?: "UNAVAILABLE"}")
                main.post {
                    if (epoch.get() != ticket) {
                        android.util.Log.w("FaroMatterM4B1", "Result revoked before presentation")
                        return@post
                    }
                    if (!live() || !foregroundGesture()) { revoke(); return@post }
                    previous = result
                    val intent = result?.intent
                    val record = result?.record
                    val created = record?.let { MatterReviewForm(it.title, it.detail, it.details.priority, it.details.reviewDate, it.dueAtEpochMillis) }
                        ?: (intent?.change as? MatterReviewChange.Create)?.form
                    mutable.value = if (result == null || intent == null || created == null)
                        FaroV5MatterCreateState.Error("Resultado no verificado. No se reenviará Apply; consultá o recuperá.")
                    else FaroV5MatterCreateState.Review(
                        FaroV5MatterCreateForm(created.title.value, created.detail.value,
                            FaroV5MatterSamplePriority.valueOf(created.priority.name),
                            created.reviewDate?.toString().orEmpty(),
                            created.dueAtEpochMillis?.let { java.time.Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString() }.orEmpty()),
                        result.state.name, result.receiptId, result.title,
                        record?.status?.name ?: MatterStatus.OPEN.name, intent.operation.value,
                        if (intent.undoOfSequence != null) "Deshacer #${intent.undoOfSequence}" else when (val change = intent.change) {
                            is MatterReviewChange.Create -> "Crear asunto"
                            is MatterReviewChange.Edit -> "Editar: ${change.reason}"
                            is MatterReviewChange.Transition -> "${change.before.name} → ${change.after.name}: ${change.reason}"
                            is MatterReviewChange.Snooze -> "Posponer: ${change.reason}"
                        }, result.receipts, result.canUndo,
                        if (record == null) emptyList() else nextMatterStates(record.status).map { it.name },
                    )
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }
}
