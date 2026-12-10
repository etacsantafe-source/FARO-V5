package ar.com.faro.v5.app

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.Space
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.surface.FaroV5RadarBinding
import ar.com.faro.v5.surface.FaroV5RadarCertainty
import ar.com.faro.v5.surface.FaroV5RadarContext
import ar.com.faro.v5.surface.FaroV5RadarFact
import ar.com.faro.v5.surface.FaroV5RadarNativeControls
import ar.com.faro.v5.surface.FaroV5RadarPriority
import ar.com.faro.v5.surface.FaroV5RadarReadCoordinator
import ar.com.faro.v5.surface.FaroV5RadarResult
import ar.com.faro.v5.surface.FaroV5RadarSource
import ar.com.faro.v5.surface.FaroV5RadarSourceSnapshot
import ar.com.faro.v5.surface.FaroV5RadarUiQuery
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A foreground gesture opens only its own exact read; routing never transfers a query or authority. */
internal class FaroV5ProductMatterRadarControls(
    private val app: Context,
    private val exact: String?,
    private val gesture: () -> Boolean,
    private val foreground: () -> Boolean,
) : FaroV5RadarNativeControls {
    private val active = AtomicReference<Query?>(null)
    private val allowed get() = Sql16DevSyntheticEnrollment.productMatterIds

    override fun supports(context: FaroV5RadarContext): Boolean =
        if (exact == null) context == FaroV5RadarContext.Home
        else exact in allowed && context == FaroV5RadarContext.Matter(exact)

    // Both Home and exact Matter need the presentation's regular authenticity check.
    override fun homeOnlyDisclosure(): Boolean = true
    override fun create(): View = Space(app)
    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        check(Looper.myLooper() == Looper.getMainLooper())
        revoke()
        if (!supports(context) || !gesture() || !foreground()) return null
        return Query(context, exact?.let { listOf(it) } ?: allowed).also { active.set(it) }
    }
    override fun revoke() { active.getAndSet(null)?.close() }
    override fun close() = revoke()

    private inner class Query(
        private val context: FaroV5RadarContext,
        private val ids: List<String>,
    ) : FaroV5RadarUiQuery {
        private val state = MutableStateFlow(true)
        private val clock = Clock.systemDefaultZone()
        private val day = LocalDate.now(clock)
        private val stamp = UUID.randomUUID().toString()
        private val start = SystemClock.elapsedRealtime()
        override val live: StateFlow<Boolean> get() = state
        private fun admitted() = state.value && active.get() === this && foreground() &&
            LocalDate.now(clock) == day && SystemClock.elapsedRealtime() - start in 0L until 60_000L
        override fun revalidateDisplayed(): Boolean =
            admitted() && FaroV5ProductMatterSyntheticEnrollment.isStillVerified(app, ::admitted)

        override fun read(): FaroV5RadarResult? {
            val binding = FaroV5RadarBinding(Duration.ofMinutes(1),
                { wanted -> stamp.takeIf { wanted == context && admitted() } },
            ) {
                val rows = FaroV5ProductMatterSyntheticEnrollment.read(app, ids, ::admitted)
                    ?: return@FaroV5RadarBinding null
                if (!admitted()) return@FaroV5RadarBinding null
                val observed = clock.instant()
                val facts = rows.flatMap { row ->
                    val due = row.due?.let { Instant.ofEpochMilli(it).atZone(clock.zone).toLocalDate() }
                    if (!row.open || (exact == null && (due == null || due > day))) return@flatMap emptyList()
                    val past = due != null && due < day
                    val item = FaroV5RadarFact(
                        factKey = "p0c-matter:${row.id}",
                        canonicalEvidenceRef = "matter:${row.id}:snapshot:${row.revision}",
                        rule = if (past) "Vencimiento pendiente" else "Seguimiento del Asunto",
                        explanation = (if (exact != null) "Asunto seleccionado: " else "Asunto vencido: ") + row.title,
                        eventAt = Instant.ofEpochMilli(row.updatedAtMillis),
                        validUntil = day.plusDays(1).atStartOfDay(clock.zone).toInstant(),
                        certainty = FaroV5RadarCertainty.OBSERVED,
                        priority = FaroV5RadarPriority.ATTENTION,
                        matterId = row.id,
                    )
                    // The same actual overdue item matches reminder and escalation; the stable key
                    // asks the common coordinator to keep only the highest priority observation.
                    if (exact == null && past && ChronoUnit.DAYS.between(checkNotNull(due), day) >= 7)
                        listOf(item, item.copy(rule = "Vencido hace al menos siete días", priority = FaroV5RadarPriority.URGENT))
                    else listOf(item)
                }
                android.util.Log.i("FaroP0CMatter", "Pinned read: rows=${rows.size} candidates=${facts.size} distinct=${facts.map { it.factKey }.distinct().size}")
                FaroV5RadarSourceSnapshot(observed, true, facts)
            }
            val result = FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W03_MATTERS to binding), clock).read(context)
            return result.takeIf { admitted() }
        }

        override fun close() {
            state.value = false
            active.compareAndSet(this, null)
        }
    }
}
