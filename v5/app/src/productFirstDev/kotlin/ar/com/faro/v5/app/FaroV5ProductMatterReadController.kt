package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.owner.matters.api.MatterPriority
import ar.com.faro.v5.owner.matters.api.MatterStatus
import ar.com.faro.v5.owner.matters.api.MatterHistoryKind
import ar.com.faro.v5.surface.*
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A distinct permission lifetime for the generic ProductFirst Asuntos destination only. */
internal class FaroV5ProductMatterReadController(
    private val context: Context,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5MatterReadPort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    private val visible = AtomicBoolean()
    private val mutable = MutableStateFlow<FaroV5MatterReadState>(FaroV5MatterReadState.Inactive)
    override val state: StateFlow<FaroV5MatterReadState> = mutable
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
        mutable.value = if (visible.get()) FaroV5MatterReadState.Idle else FaroV5MatterReadState.Inactive
    }

    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) { revoke(); return }
        if (mutable.value is FaroV5MatterReadState.Loading) return
        val ticket = epoch.incrementAndGet()
        val createdAt = SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        fun live() = visible.get() && epoch.get() == ticket && hostLive() &&
            ZoneId.systemDefault() == zone && SystemClock.elapsedRealtime() - createdAt in 0L until 30_000L
        mutable.value = FaroV5MatterReadState.Loading
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 30_000L)
        try {
            executor.execute {
                val original = runCatching { FaroV5ProductMatterSyntheticEnrollment.readDetails(context, ::live) }.getOrNull()
                val mapped = original?.let { runCatching { projection(it, zone) }.getOrNull() }
                // Authentication and exact snapshot must still hold immediately before publication.
                val verified = original != null && mapped != null && live() &&
                    FaroV5ProductMatterSyntheticEnrollment.verifyDetails(context, original, ::live)
                main.post {
                    if (epoch.get() != ticket) return@post
                    if (!live() || !foregroundGesture()) revoke()
                    else if (!verified || original == null || mapped == null) {
                        mutable.value = FaroV5MatterReadState.Unavailable
                    } else {
                        mutable.value = FaroV5MatterReadState.Ready(mapped)
                        recheck(ticket, original, ::live)
                    }
                }
            }
        } catch (_: RejectedExecutionException) { revoke() }
    }

    /** Revalidate the original disclosure; never replace it with different data automatically.
     * An overdue worker is also a revocation, not permission to retain a stale snapshot.
     */
    private fun recheck(ticket: Long, original: Sql16DevSyntheticEnrollment.ProductMatterSnapshot, live: () -> Boolean) {
        main.postDelayed({
            if (epoch.get() != ticket) return@postDelayed
            if (!live() || !foregroundGesture()) { revoke(); return@postDelayed }
            val returned = AtomicBoolean(false)
            main.postDelayed({ if (epoch.get() == ticket && !returned.get()) revoke() }, 4_000L)
            try {
                executor.execute {
                    val ok = runCatching { live() && FaroV5ProductMatterSyntheticEnrollment.verifyDetails(context, original, live) }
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

    private fun projection(original: Sql16DevSyntheticEnrollment.ProductMatterSnapshot, zone: ZoneId): FaroV5MatterReadSnapshot =
        FaroV5MatterReadSnapshot(original.revision, original.rows.map { selected ->
            val r = selected.record
            val priority = if (!selected.priorityRecorded) FaroV5MatterSamplePriority.UNKNOWN else when (r.details.priority) {
                MatterPriority.HIGH -> FaroV5MatterSamplePriority.HIGH
                MatterPriority.NORMAL -> FaroV5MatterSamplePriority.NORMAL
                MatterPriority.LOW -> FaroV5MatterSamplePriority.LOW
            }
            val status = when (r.status) {
                MatterStatus.OPEN -> FaroV5MatterSampleStatus.OPEN
                MatterStatus.IN_PROGRESS -> FaroV5MatterSampleStatus.IN_PROGRESS
                MatterStatus.WAITING -> FaroV5MatterSampleStatus.WAITING
                MatterStatus.RESOLVED -> FaroV5MatterSampleStatus.RESOLVED
                MatterStatus.ARCHIVED -> FaroV5MatterSampleStatus.ARCHIVED
            }
            val date: (Long) -> String = { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() }
            val history = r.details.history.map { h ->
                val kind = when (h.kind) {
                    MatterHistoryKind.CREATED -> "Creado"
                    MatterHistoryKind.EDITED -> "Editado"
                    MatterHistoryKind.STATUS_CHANGED -> "Estado cambiado"
                }
                "#${h.sequence} · $kind · ${h.resultingStatus.name} · ${date(h.recordedAtEpochMillis)}" +
                    if (h.reason.isNotBlank()) " · ${h.reason}" else ""
            }
            FaroV5MatterReadRow(r.id.value, r.title.value, r.detail.value, status, priority,
                r.dueAtEpochMillis?.let(date), r.details.reviewDate?.toString(), history)
        })
}
