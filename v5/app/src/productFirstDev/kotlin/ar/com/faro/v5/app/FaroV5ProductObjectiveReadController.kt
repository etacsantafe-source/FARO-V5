package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.surface.*
import java.time.ZoneId
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A distinct permission lifetime for the generic ProductFirst Objetivos destination only. */
internal class FaroV5ProductObjectiveReadController(
    private val context: Context,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5ObjectiveReadPort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    private val visible = AtomicBoolean()
    private val mutable = MutableStateFlow<FaroV5ObjectiveReadState>(FaroV5ObjectiveReadState.Inactive)
    override val state: StateFlow<FaroV5ObjectiveReadState> = mutable
    override fun enter() {
        visible.set(true)
        revoke()
    }
    override fun leave() {
        visible.set(false)
        revoke()
    }
    fun revoke() {
        epoch.incrementAndGet()
        mutable.value = if (visible.get()) FaroV5ObjectiveReadState.Idle else FaroV5ObjectiveReadState.Inactive
    }

    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) { revoke(); return }
        if (mutable.value is FaroV5ObjectiveReadState.Loading) return
        val ticket = epoch.incrementAndGet()
        val createdAt = SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            ZoneId.systemDefault() == zone && SystemClock.elapsedRealtime() - createdAt in 0L until 30_000L
        mutable.value = FaroV5ObjectiveReadState.Loading
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 30_000L)
        try {
            executor.execute {
                val original = runCatching { FaroV5ProductObjectiveSyntheticEnrollment.readDetails(context, ::live) }.getOrNull()
                val mapped = original?.let { runCatching { projection(it) }.getOrNull() }
                // Authentication and exact snapshot must still hold immediately before publication.
                val verified = original != null && mapped != null && live() &&
                    FaroV5ProductObjectiveSyntheticEnrollment.verifyDetails(context, original, ::live)
                main.post {
                    if (epoch.get() != ticket) return@post
                    if (!live() || !foregroundGesture()) revoke()
                    else if (!verified || original == null || mapped == null) {
                        mutable.value = FaroV5ObjectiveReadState.Unavailable
                    } else {
                        mutable.value = FaroV5ObjectiveReadState.Ready(mapped)
                        recheck(ticket, original, ::live)
                    }
                }
            }
        } catch (_: RejectedExecutionException) { revoke() }
    }

    /** Revalidate the original disclosure; never replace it with different data automatically.
     * An overdue worker is also a revocation, not permission to retain a stale snapshot.
     */
    private fun recheck(ticket: Long, original: Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot, live: () -> Boolean) {
        main.postDelayed({
            if (epoch.get() != ticket) return@postDelayed
            if (!live() || !foregroundGesture()) { revoke(); return@postDelayed }
            val returned = AtomicBoolean(false)
            main.postDelayed({ if (epoch.get() == ticket && !returned.get()) revoke() }, 4_000L)
            try {
                executor.execute {
                    val ok = runCatching { live() && FaroV5ProductObjectiveSyntheticEnrollment.verifyDetails(context, original, live) }
                        .getOrDefault(false)
                    main.post {
                        returned.set(true)
                        if (epoch.get() != ticket) return@post
                        if (!ok || !live() || !foregroundGesture()) revoke()
                        else recheck(ticket, original, live)
                    }
                }
            } catch (_: RejectedExecutionException) { revoke() }
        }, 2_000L)
    }

    private fun projection(original: Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot): FaroV5ObjectiveReadSnapshot {
        val r = original.record
        val details = r.details
        val priority = if (!original.detailsRecorded) FaroV5ObjectiveSamplePriority.UNKNOWN
            else FaroV5ObjectiveSamplePriority.valueOf(details.priority.name)
        val status = FaroV5ObjectiveSampleStatus.valueOf(r.status.name)
        val progress = r.confirmedProgress()
        val metric = details.target?.let { target ->
            val unit = if (target.unit.kind == ObjectiveMetricUnit.Kind.MONETARY)
                "${target.unit.label} (unidades menores)" else target.unit.label
            FaroV5ObjectiveSampleMetric(progress?.observed, target.value, unit)
        }
        val plan = details.plan.steps.map {
            (if (it.done) "Hecho: " else "Pendiente: ") + it.title +
                (it.dueDate?.let { d -> " · $d" } ?: "")
        }
        // Links are not resolved by this owner selection, and no other IDs are disclosed.
        val history = details.history.map { h ->
            val label = when (val change = h.change) {
                is ObjectiveHistoryChange.Progress -> "Avance · ${change.report.localDate} · ${change.report.explanation}"
                is ObjectiveHistoryChange.Correction -> "Corrección de avance #${change.originalSequence} · ${change.replacement.localDate} · ${change.explanation}"
                is ObjectiveHistoryChange.Lifecycle -> "Estado · ${change.after.name} · ${change.explanation}"
            }
            "#${h.sequence} · $label"
        }
        return FaroV5ObjectiveReadSnapshot(original.revision, FaroV5ObjectiveSampleRow(
            r.id.value, r.title.value, status, priority, details.dueDate?.toString(), metric,
            details.plan.steps.firstOrNull { !it.done }?.title, plan, history, r.detail.value,
            original.detailsRecorded,
        ))
    }
}
