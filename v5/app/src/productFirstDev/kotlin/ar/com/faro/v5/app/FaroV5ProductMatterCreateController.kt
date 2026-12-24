package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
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

    override fun open(form: FaroV5MatterCreateForm) {
        val parsed = runCatching {
            MatterReviewForm(MatterTitle.of(form.title), MatterDetail.of(form.detail), MatterPriority.valueOf(form.priority.name),
                form.review.trim().takeIf(String::isNotEmpty)?.let(LocalDate::parse),
                form.due.trim().takeIf(String::isNotEmpty)?.let {
                    LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                })
        }.getOrNull()
        if (parsed == null) {
            android.util.Log.w("FaroMatterM4B1", "Form rejected by canonical types")
            mutable.value = FaroV5MatterCreateState.Error("Completá título y fechas válidas (AAAA-MM-DD).")
            return
        }
        android.util.Log.d("FaroMatterM4B1", "Canonical form accepted; opening Review")
        run(Gesture.OPEN, parsed)
    }
    override fun consult() = run(Gesture.OPEN)
    override fun approve() = run(Gesture.APPROVE)
    override fun discard() = run(Gesture.DISCARD)
    override fun apply() = run(Gesture.APPLY)
    override fun recover() = run(Gesture.RECOVER)

    private fun run(action: Gesture, form: MatterReviewForm? = null) {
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
                val result = runCatching {
                    FaroV5ProductMatterWriteEnrollment.action(context, session, action, form, prior, fence, ::live)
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
                    val created = (intent?.change as? MatterReviewChange.Create)?.form
                    mutable.value = if (result == null || intent == null || created == null)
                        FaroV5MatterCreateState.Error("Resultado no verificado. No se reenviará Apply; consultá o recuperá.")
                    else FaroV5MatterCreateState.Review(
                        FaroV5MatterCreateForm(created.title.value, created.detail.value,
                            FaroV5MatterSamplePriority.valueOf(created.priority.name),
                            created.reviewDate?.toString().orEmpty(),
                            created.dueAtEpochMillis?.let { java.time.Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString() }.orEmpty()),
                        result.state.name, result.receiptId, result.title,
                    )
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }
}
