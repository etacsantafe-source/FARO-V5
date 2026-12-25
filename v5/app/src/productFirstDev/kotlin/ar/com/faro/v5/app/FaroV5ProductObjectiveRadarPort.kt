package ar.com.faro.v5.app

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.Space
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSnapshot
import ar.com.faro.v5.surface.FaroV5RadarNativeControls
import ar.com.faro.v5.surface.FaroV5RadarBinding
import ar.com.faro.v5.surface.FaroV5RadarCertainty
import ar.com.faro.v5.surface.FaroV5RadarContext
import ar.com.faro.v5.surface.FaroV5RadarFact
import ar.com.faro.v5.surface.FaroV5RadarPriority
import ar.com.faro.v5.surface.FaroV5RadarReadCoordinator
import ar.com.faro.v5.surface.FaroV5RadarResult
import ar.com.faro.v5.surface.FaroV5RadarSource
import ar.com.faro.v5.surface.FaroV5RadarSourceSnapshot
import ar.com.faro.v5.surface.FaroV5RadarUiPort
import ar.com.faro.v5.surface.FaroV5RadarUiQuery
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Local DEV disclosure, not a reusable owner or generation grant. */
internal class FaroV5ProductObjectiveRadarPort(
    private val app: Context,
    private val refreshFocusOnGesture: (() -> Boolean)? = null,
    private val matter: FaroV5ProductMatterRadarControls? = null,
    private val objectiveAvailable: Boolean = true,
    private val foreground: () -> Boolean,
) : FaroV5RadarUiPort {
    private val current = AtomicReference<Query?>(null)

    override fun supports(context: FaroV5RadarContext): Boolean = context == FaroV5RadarContext.Home

    override fun homeOnlyDisclosure(): Boolean = true

    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (!supports(context) || !objectiveAvailable) return null
        matter?.revoke()
        check(Looper.myLooper() == Looper.getMainLooper())
        if (refreshFocusOnGesture?.invoke() == false || !foreground()) {
            revoke()
            Log.d("FaroP002BDev", "Objective gesture denied: not foreground")
            return null
        }
        val query = Query()
        current.getAndSet(query)?.close()
        return query
    }

    fun beginMatters(): FaroV5RadarUiQuery? {
        current.getAndSet(null)?.close()
        return matter?.begin(FaroV5RadarContext.Home)
    }

    fun revoke() {
        current.getAndSet(null)?.close()
        matter?.revoke()
    }

    private inner class Query : FaroV5RadarUiQuery {
        private val state = MutableStateFlow(true)
        private val clock = Clock.systemDefaultZone()
        private val openedDay = LocalDate.now(clock)
        private val stamp = UUID.randomUUID().toString()
        private val start = SystemClock.elapsedRealtime()
        override val live: StateFlow<Boolean> get() = state

        private fun admitted(): Boolean = state.value && current.get() === this && foreground() &&
            SystemClock.elapsedRealtime() - start < 60_000L

        override fun read(): FaroV5RadarResult? {
            val binding = FaroV5RadarBinding(Duration.ofMinutes(1), {
                stamp.takeIf { admitted() }
            }) {
                val row = FaroV5ProductObjectiveSyntheticEnrollment.read(app, ::admitted)
                    ?: return@FaroV5RadarBinding null
                Log.d("FaroP002BDev", "Pinned Objective read completed")
                val now = clock.instant()
                val day = now.atZone(clock.zone).toLocalDate()
                if (day != openedDay) return@FaroV5RadarBinding null
                val due = row.due?.let(LocalDate::ofEpochDay)
                val facts = if (row.open && due != null && due <= day) listOf(FaroV5RadarFact(
                    factKey = "objective-due:${row.id}",
                    canonicalEvidenceRef = "objective:${row.id}:snapshot:${row.revision}",
                    rule = if (due < day) "Fecha objetivo anterior al día civil" else "Fecha objetivo en el día civil",
                    explanation = (if (due < day) "Objetivo vencido: " else "Objetivo que vence hoy: ") + row.title,
                    eventAt = Instant.ofEpochMilli(row.updatedAtMillis),
                    validUntil = day.plusDays(1).atStartOfDay(clock.zone).toInstant(),
                    certainty = FaroV5RadarCertainty.OBSERVED,
                    priority = if (due < day) FaroV5RadarPriority.URGENT else FaroV5RadarPriority.ATTENTION,
                )) else emptyList()
                FaroV5RadarSourceSnapshot(now, true, facts)
            }
            return FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W02_OBJECTIVES to binding), clock)
                .read(FaroV5RadarContext.Home).takeIf { admitted() }
        }

        override fun revalidateDisplayed(): Boolean =
            admitted() && LocalDate.now(clock) == openedDay &&
                FaroV5ProductObjectiveSyntheticEnrollment.isStillVerified(app, ::admitted)

        override fun close() {
            state.value = false
            current.compareAndSet(this, null)
        }
    }
}

/** A selected Chat opens its own ephemeral exact P002B read, never a Home or write grant. */
internal class FaroV5ProductObjectiveChatRadarControls(
    private val app: Context,
    private val gesture: () -> Boolean,
    private val foreground: () -> Boolean,
    private val chat: ConversationId,
    private val selectedWorkspace: () -> ConversationWorkspaceSnapshot?,
) : FaroV5RadarNativeControls {
    private val active = AtomicReference<Query?>(null)
    override fun supports(context: FaroV5RadarContext) = context == FaroV5RadarContext.Chat()
    override fun homeOnlyDisclosure() = true
    override fun create(): View = Space(app)
    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        check(Looper.myLooper() == Looper.getMainLooper())
        revoke()
        if (!supports(context) || !gesture() || !foreground()) return null
        return Query(context).also { active.set(it) }
    }
    override fun revoke() { active.getAndSet(null)?.close() }
    override fun close() = revoke()

    private inner class Query(private val context: FaroV5RadarContext) : FaroV5RadarUiQuery {
        private val state = MutableStateFlow(true)
        private val clock = Clock.systemDefaultZone()
        private val openedDay = LocalDate.now(clock)
        private val stamp = UUID.randomUUID().toString()
        private val start = SystemClock.elapsedRealtime()
        private val anchor = AtomicReference<ConversationWorkspaceSnapshot?>(null)
        private val original = AtomicReference<ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot?>(null)
        override val live: StateFlow<Boolean> get() = state
        private fun admitted() = state.value && active.get() === this && foreground() &&
            LocalDate.now(clock) == openedDay && SystemClock.elapsedRealtime() - start in 0L until 60_000L
        private fun selected(): Boolean {
            val previous = anchor.get() ?: return false
            val now = selectedWorkspace() ?: return false
            return now == previous && now.activeConversationId == chat &&
                now.conversations.any { it.id == chat && !it.archived }
        }
        private fun authorized() = admitted() && selected() && admitted()
        override fun revalidateDisplayed(): Boolean {
            val expected = original.get() ?: return false
            return authorized() && FaroV5ProductObjectiveSyntheticEnrollment.verifyDetails(app, expected, ::admitted) && authorized()
        }

        override fun read(): FaroV5RadarResult? {
            check(Looper.myLooper() != Looper.getMainLooper())
            if (!admitted()) return null
            val initial = selectedWorkspace() ?: return null
            if (initial.activeConversationId != chat || initial.conversations.none { it.id == chat && !it.archived }) return null
            if (!anchor.compareAndSet(null, initial) || !authorized()) return null
            val binding = FaroV5RadarBinding(Duration.ofMinutes(1),
                { wanted -> stamp.takeIf { wanted == context && authorized() } },
            ) {
                // The checkpointed read-only profile must not open the original Reality in WAL mode.
                // Reuse the independently sealed detail observation and disclose only its deadline fact.
                val snapshot = FaroV5ProductObjectiveSyntheticEnrollment.readDetails(app, ::admitted)
                    ?: return@FaroV5RadarBinding null
                if (!authorized() || !original.compareAndSet(null, snapshot)) return@FaroV5RadarBinding null
                val row = snapshot.record
                if (!snapshot.detailsRecorded) return@FaroV5RadarBinding null
                val open = row.status == ar.com.faro.v5.owner.objectives.api.ObjectiveStatus.ACTIVE ||
                    row.status == ar.com.faro.v5.owner.objectives.api.ObjectiveStatus.PLANNED
                val now = clock.instant()
                val day = now.atZone(clock.zone).toLocalDate()
                if (day != openedDay) return@FaroV5RadarBinding null
                val due = row.details.dueDate
                val facts = if (open && due != null && due <= day) listOf(FaroV5RadarFact(
                    factKey = "objective-due:${row.id.value}",
                    canonicalEvidenceRef = "objective:${row.id.value}:snapshot:${snapshot.revision}",
                    rule = if (due < day) "Fecha objetivo anterior al día civil" else "Fecha objetivo en el día civil",
                    explanation = (if (due < day) "Objetivo vencido: " else "Objetivo que vence hoy: ") + row.title.value,
                    eventAt = Instant.ofEpochMilli(row.updatedAtEpochMillis),
                    validUntil = day.plusDays(1).atStartOfDay(clock.zone).toInstant(),
                    certainty = FaroV5RadarCertainty.OBSERVED,
                    priority = if (due < day) FaroV5RadarPriority.URGENT else FaroV5RadarPriority.ATTENTION,
                )) else emptyList()
                FaroV5RadarSourceSnapshot(now, true, facts)
            }
            return FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W02_OBJECTIVES to binding), clock)
                .read(context).takeIf { authorized() }
        }
        override fun close() {
            state.value = false
            active.compareAndSet(this, null)
        }
    }
}
