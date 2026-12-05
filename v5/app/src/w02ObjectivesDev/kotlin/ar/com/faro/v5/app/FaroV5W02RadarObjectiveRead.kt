package ar.com.faro.v5.app

import ar.com.faro.v5.owner.objectives.api.ObjectiveStatus
import ar.com.faro.v5.surface.*
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.StateFlow

/** Uses only the W02 canonical snapshot, not any linked Finance or Matter owner. */
internal class FaroV5W02RadarObjectiveRead(
    private val actions: S4W02ObjectiveSessionActions,
    private val clock: Clock = Clock.systemDefaultZone(),
) : FaroV5RadarUiPort {
    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (context is FaroV5RadarContext.Matter) return null
        val lease = actions.openRadarObjectiveRead() ?: return null
        val binding = FaroV5RadarBinding(Duration.ofMinutes(1), { lease.stamp() }) {
            val snapshot = lease.snapshot() ?: return@FaroV5RadarBinding null
            val now = clock.instant()
            val day = now.atZone(clock.zone).toLocalDate()
            val until = day.plusDays(1).atStartOfDay(clock.zone).toInstant()
            val facts = snapshot.objectives.asSequence()
                .filter { it.status == ObjectiveStatus.ACTIVE || it.status == ObjectiveStatus.PLANNED }
                .mapNotNull { row ->
                    val deadline = row.details.dueDate ?: return@mapNotNull null
                    if (deadline > day) return@mapNotNull null
                    val overdue = deadline < day
                    FaroV5RadarFact(
                        factKey = "objective-due:${row.id.value}",
                        canonicalEvidenceRef = "objective:${row.id.value}:snapshot:${snapshot.revision}",
                        rule = if (overdue) "Fecha objetivo anterior al día civil" else "Fecha objetivo en el día civil",
                        explanation = (if (overdue) "Objetivo vencido: " else "Objetivo que vence hoy: ") + row.title.value,
                        eventAt = Instant.ofEpochMilli(row.updatedAtEpochMillis),
                        validUntil = until,
                        certainty = FaroV5RadarCertainty.OBSERVED,
                        priority = if (overdue) FaroV5RadarPriority.URGENT else FaroV5RadarPriority.ATTENTION,
                    )
                }.sortedWith(compareByDescending<FaroV5RadarFact> { it.priority }.thenBy { it.factKey })
                .take(65).toList()
            FaroV5RadarSourceSnapshot(now, facts.size <= 64, facts.take(64))
        }
        val radar = FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W02_OBJECTIVES to binding), clock)
        return object : FaroV5RadarUiQuery {
            override val live: StateFlow<Boolean> get() = lease.live
            override fun read(): FaroV5RadarResult? = radar.read(context).takeIf { lease.stamp() != null }
            override fun close() = lease.close()
        }
    }
}
