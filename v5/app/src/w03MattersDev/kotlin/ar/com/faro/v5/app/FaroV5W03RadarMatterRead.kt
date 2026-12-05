package ar.com.faro.v5.app

import ar.com.faro.v5.owner.matters.api.MatterStatus
import ar.com.faro.v5.surface.*
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.StateFlow

/** Same civil calendar as the native Asuntos editor. No other application or owner is read here. */
internal class FaroV5W03RadarMatterRead(
    private val actions: S4W03OwnerSessionActions,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: ZoneId = ZoneId.of("America/Argentina/Cordoba"),
) : FaroV5RadarUiPort {
    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (context is FaroV5RadarContext.Matter && context.matterId.isBlank()) return null
        val lease = actions.openRadarMatterRead() ?: return null
        val binding = FaroV5RadarBinding(Duration.ofMinutes(1), { lease.stamp() }) {
            val snapshot = lease.snapshot() ?: return@FaroV5RadarBinding null
            val now = clock.instant()
            val today = now.atZone(zone).toLocalDate()
            val validUntil = today.plusDays(1).atStartOfDay(zone).toInstant()
            val rows = snapshot.matters.asSequence()
                .filter { context !is FaroV5RadarContext.Matter || context.matterId == it.id.value }
                .filter { it.status !in setOf(MatterStatus.RESOLVED, MatterStatus.ARCHIVED) }
                .mapNotNull { item ->
                    val due = item.dueAtEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                        ?: return@mapNotNull null
                    if (due > today) return@mapNotNull null
                    val overdue = due < today
                    FaroV5RadarFact(
                        factKey = "matter-due:${item.id.value}",
                        canonicalEvidenceRef = "matter:${item.id.value}:snapshot:${snapshot.revision}",
                        rule = if (overdue) "Vencimiento anterior al día civil de Asuntos" else "Vencimiento en el día civil de Asuntos",
                        explanation = (if (overdue) "Asunto vencido: " else "Asunto que vence hoy: ") + item.title.value,
                        eventAt = Instant.ofEpochMilli(item.updatedAtEpochMillis),
                        validUntil = validUntil,
                        certainty = FaroV5RadarCertainty.OBSERVED,
                        priority = if (overdue) FaroV5RadarPriority.URGENT else FaroV5RadarPriority.ATTENTION,
                        matterId = item.id.value,
                    )
                }.sortedWith(compareByDescending<FaroV5RadarFact> { it.priority }
                    .thenBy { it.factKey }).take(65).toList()
            FaroV5RadarSourceSnapshot(now, rows.size <= 64, rows.take(64))
        }
        val radar = FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W03_MATTERS to binding), clock)
        return object : FaroV5RadarUiQuery {
            override val live: StateFlow<Boolean> get() = lease.live
            override fun read(): FaroV5RadarResult? =
                radar.read(context).takeIf { lease.stamp() != null }
            override fun close() = lease.close()
        }
    }
}
