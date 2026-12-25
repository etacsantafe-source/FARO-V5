package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.Sql16DevProductObjectiveCreateHost
import ar.com.faro.v5.maintenance.Sql16DevProductObjectiveCreateHost.Gesture
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.surface.*
import java.time.LocalDate
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Independent foreground gestures, not the read/Radar grant. */
internal class FaroV5ProductObjectiveCreateController(
    private val context: Context,
    private val executor: Executor,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val commitMonitor: Any,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5ObjectiveCreatePort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    private val visible = AtomicBoolean()
    private val mutable = MutableStateFlow<FaroV5ObjectiveCreateState>(FaroV5ObjectiveCreateState.Inactive)
    override val state: StateFlow<FaroV5ObjectiveCreateState> = mutable
    private var previous: Sql16DevProductObjectiveCreateHost.Display? = null
    override fun enter() { visible.set(true); revoke() }
    override fun leave() { synchronized(commitMonitor) { visible.set(false) }; revoke() }
    fun revoke() {
        synchronized(commitMonitor) { epoch.incrementAndGet() }
        previous = null
        mutable.value = if (visible.get()) FaroV5ObjectiveCreateState.Idle else FaroV5ObjectiveCreateState.Inactive
    }

    override fun open(form: FaroV5ObjectiveCreateForm) {
        val parsed = runCatching {
            val metric = if (form.metricKind == "NONE") {
                require(form.amount.isBlank() && form.unit.isBlank()); null
            } else {
                val kind = ObjectiveMetricUnit.Kind.valueOf(form.metricKind)
                val amount = form.amount.trim().toLong()
                ObjectiveMetric(amount, ObjectiveMetricUnit(kind, form.unit.trim()))
            }
            ObjectiveReviewedEdit(ObjectiveId.of(ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET),
                ObjectiveTitle.of(form.title), ObjectiveDetail.of(form.detail), metric,
                form.due.trim().takeIf(String::isNotEmpty)?.let(LocalDate::parse),
                ObjectivePriority.valueOf(form.priority.name))
        }.getOrNull()
        if (parsed == null) {
            android.util.Log.w("FaroObjectiveM4B1", "Form rejected by canonical types")
            mutable.value = FaroV5ObjectiveCreateState.Error("Completá título, fecha válida (AAAA-MM-DD) y meta/unidad válidas.")
            return
        }
        android.util.Log.d("FaroObjectiveM4B1", "Canonical form accepted; opening Review")
        run(Gesture.OPEN, parsed)
    }
    override fun createReviewChat() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (mutable.value != FaroV5ObjectiveCreateState.NeedsChat || !visible.get() || !foregroundGesture() || !hostLive()) return
        val ticket = synchronized(commitMonitor) { epoch.incrementAndGet() }
        val started = SystemClock.elapsedRealtime()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            SystemClock.elapsedRealtime() - started in 0L until 60_000L
        val fence = ProductChatCommitFence { commit -> synchronized(commitMonitor) { check(live()); commit() } }
        previous = null
        mutable.value = FaroV5ObjectiveCreateState.Busy
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 60_000L)
        try {
            executor.execute {
                val ready = runCatching {
                    session.withExactProductObjectiveCreateWorkspace(fence, ::live) { owner, _, guarded, current ->
                        val before = owner.snapshot().workspace
                        if (before.activeConversationId != null) {
                            return@withExactProductObjectiveCreateWorkspace before.conversations.any {
                                it.id == before.activeConversationId && !it.archived && !it.hasPendingReview
                            }
                        }
                        if (before.conversations.any { it.hasPendingReview } || !current())
                            return@withExactProductObjectiveCreateWorkspace false
                        // User pressed Crear chat de revisión; never create an automatic chat on startup or OPEN.
                        val nonce = java.util.UUID.randomUUID().toString()
                        val proposed = ConversationId("p0-chat-$nonce")
                        val result = owner.createProductChat(proposed, System.currentTimeMillis(),
                            IdempotencyKey("objetivos-m4b1-chat:$nonce"), guarded)
                        result is ConversationSelectionResult.Saved && current() &&
                            owner.snapshot().workspace.activeConversationId == proposed
                    }
                }.onFailure { android.util.Log.w("FaroObjectiveM4B1", "Chat creation denied: ${it.javaClass.simpleName}") }.getOrNull()
                main.post {
                    if (epoch.get() != ticket) return@post
                    if (!live() || !foregroundGesture()) { revoke(); return@post }
                    mutable.value = if (ready == true) FaroV5ObjectiveCreateState.ChatReady
                        else FaroV5ObjectiveCreateState.Error("No se pudo seleccionar un chat de revisión. No se creó ningún objetivo.")
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }

    override fun consult() = run(Gesture.OPEN)
    override fun approve() = run(Gesture.APPROVE)
    override fun discard() = run(Gesture.DISCARD)
    override fun apply() = run(Gesture.APPLY)
    override fun recover() = run(Gesture.RECOVER)

    private fun run(action: Gesture, form: ObjectiveReviewedEdit? = null) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) {
            android.util.Log.w("FaroObjectiveM4B1", "Gesture denied: destination/foreground/session not current")
            revoke()
            return
        }
        if (mutable.value == FaroV5ObjectiveCreateState.Busy) return
        val prior = previous
        if (action in setOf(Gesture.APPROVE, Gesture.DISCARD, Gesture.APPLY) && prior == null) return
        val ticket = synchronized(commitMonitor) { epoch.incrementAndGet() }
        val started = SystemClock.elapsedRealtime()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            SystemClock.elapsedRealtime() - started in 0L until 60_000L
        val fence = ProductChatCommitFence { commit ->
            synchronized(commitMonitor) { check(live()); commit() }
        }
        android.util.Log.d("FaroObjectiveM4B1", "Gesture admitted: ${action.name}")
        mutable.value = FaroV5ObjectiveCreateState.Busy
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 60_000L)
        try {
            executor.execute {
                if (action == Gesture.OPEN && form != null) {
                    val selected = runCatching {
                        session.withExactProductObjectiveCreateWorkspace(
                            ProductChatCommitFence { error("Selection check is read-only") }, ::live,
                        ) { owner, _, _, current ->
                            val snapshot = owner.snapshot().workspace
                            current() && snapshot.conversations.any { it.id == snapshot.activeConversationId && !it.archived }
                        }
                    }.getOrNull()
                    if (selected != true) {
                        android.util.Log.d("FaroObjectiveM4B1", "Selection before enrollment: ${if (selected == false) "EMPTY" else "UNAVAILABLE"}")
                        main.post {
                            if (epoch.get() != ticket) return@post
                            if (!live() || !foregroundGesture()) { revoke(); return@post }
                            previous = null
                            mutable.value = if (selected == false) FaroV5ObjectiveCreateState.NeedsChat
                                else FaroV5ObjectiveCreateState.Error("No se pudo comprobar el chat seleccionado.")
                        }
                        return@execute
                    }
                }
                val result = runCatching {
                    FaroV5ProductObjectiveWriteEnrollment.action(context, session, action, form, prior, fence, ::live)
                }.onFailure { android.util.Log.w("FaroObjectiveM4B1", "Objetivos action denied: ${it.javaClass.simpleName}") }.getOrNull()
                android.util.Log.d("FaroObjectiveM4B1", "Owner result: ${result?.state?.name ?: "UNAVAILABLE"}")
                main.post {
                    if (epoch.get() != ticket) {
                        android.util.Log.w("FaroObjectiveM4B1", "Result revoked before presentation")
                        return@post
                    }
                    if (!live() || !foregroundGesture()) { revoke(); return@post }
                    previous = result
                    val intent = result?.intent
                    val created = intent?.form
                    mutable.value = if (result == null || intent == null || created == null)
                        FaroV5ObjectiveCreateState.Error("Resultado no verificado. No se reenviará Apply; consultá o recuperá.")
                    else FaroV5ObjectiveCreateState.Review(
                        FaroV5ObjectiveCreateForm(created.title.value, created.detail.value,
                            FaroV5ObjectiveSamplePriority.valueOf(created.priority.name),
                            created.dueDate?.toString().orEmpty(),
                            created.target?.unit?.kind?.name ?: "NONE",
                            created.target?.value?.toString().orEmpty(),
                            created.target?.unit?.label.orEmpty()),
                        result.state.name, result.receiptId, result.title,
                    )
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }
}
