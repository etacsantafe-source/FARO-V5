package ar.com.faro.v5.app

import android.os.FileObserver
import ar.com.faro.v5.generation.KitchenPlanningPreview
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.surface.*
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.LinkOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** No store, scheduler or material capability. A query borrows an admitted plan snapshot only. */
internal class FaroV5W05KitchenRadarRead(
    private val ticket: () -> FaroV5KitchenDevTicket?,
    private val watchTicket: (Runnable) -> AutoCloseable?,
    private val plan: (FaroV5KitchenDevTicket, () -> Boolean, Instant, LocalDate) -> KitchenPlanningPreview.Verified?,
    private val zone: () -> ZoneId,
) : FaroV5RadarUiPort, AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val active = ConcurrentHashMap.newKeySet<Lease>()

    override fun begin(context: FaroV5RadarContext): FaroV5RadarUiQuery? {
        if (context != FaroV5RadarContext.Home || closed.get()) return null
        val selected = ticket() ?: return null
        val directory = selected.root.resolve("bootstrap/active")
        if (!runCatching {
            Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS) && directory.toRealPath() == directory
        }.getOrDefault(false)) return null
        val lease = Lease(selected, directory.toFile())
        active.add(lease)
        if (!lease.start()) {
            lease.close()
            return null
        }
        return lease
    }

    override fun close() {
        closed.set(true)
        active.toList().forEach { it.close() }
    }

    private inner class Lease(
        private val admitted: FaroV5KitchenDevTicket,
        activeDirectory: java.io.File,
    ) : FaroV5RadarUiQuery {
        private val visible = MutableStateFlow(true)
        override val live: StateFlow<Boolean> get() = visible
        private val nonce = UUID.randomUUID().toString()
        private var ticketWatch: AutoCloseable? = null
        private val recordsWatch = object : FileObserver(activeDirectory, MUTATING_EVENTS) {
            override fun onEvent(event: Int, path: String?) { close() }
        }

        @Synchronized fun start(): Boolean {
            if (!current()) return false
            return runCatching {
                ticketWatch = watchTicket(Runnable { close() })
                if (ticketWatch == null) return false
                // Invalidates only; it neither authenticates nor supplies any pointer value.
                recordsWatch.startWatching()
                current()
            }.getOrDefault(false)
        }

        private fun current() = !closed.get() && visible.value && ticket() === admitted

        override fun read(): FaroV5RadarResult? {
            if (!current()) return null
            val dayZone = zone()
            val clock = java.time.Clock.system(dayZone)
            val binding = FaroV5RadarBinding(java.time.Duration.ofSeconds(30), { nonce.takeIf { current() } }) {
                val now = clock.instant()
                val day = now.atZone(dayZone).toLocalDate()
                val data = plan(admitted, ::current, now, day) ?: return@FaroV5RadarBinding null
                if (!current() || data.pointer != admitted.pointer) return@FaroV5RadarBinding null
                val until = day.plusDays(1).atStartOfDay(dayZone).toInstant()
                val rows = data.ingredients.asSequence().filter { it.missing > 0L }.take(65).map {
                    val key = java.security.MessageDigest.getInstance("SHA-256")
                        .digest((it.unit.name + ":" + it.item).toByteArray(Charsets.UTF_8))
                        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
                    FaroV5RadarFact(
                        factKey = "kitchen-shortage:" + key,
                        canonicalEvidenceRef = "kitchen-seven-days:${data.pointer.sequence}:${data.ledgerRevision}:$key",
                        rule = "Demanda de menús vigentes menos disponibilidad local para los próximos siete días",
                        explanation = "Faltante estimado: ${it.item} · ${amount(it.missing, it.unit)}",
                        eventAt = Instant.ofEpochMilli(data.asOfMs),
                        validUntil = until,
                        certainty = FaroV5RadarCertainty.CONDITIONAL,
                        priority = FaroV5RadarPriority.ATTENTION,
                    )
                }.toList()
                FaroV5RadarSourceSnapshot(Instant.ofEpochMilli(data.asOfMs), rows.size <= 64, rows.take(64))
            }
            return try {
                // A permission mismatch never becomes a remembered amount.
                FaroV5RadarReadCoordinator(mapOf(FaroV5RadarSource.W05_KITCHEN to binding), clock)
                    .read(FaroV5RadarContext.Home).takeIf { current() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

        @Synchronized override fun close() {
            if (!visible.value) return
            visible.value = false
            try {
                recordsWatch.stopWatching()
            } finally {
                try { ticketWatch?.close() } finally {
                    ticketWatch = null
                    active.remove(this)
                }
            }
        }
    }

    private companion object {
        val MUTATING_EVENTS = FileObserver.CREATE or FileObserver.DELETE or FileObserver.CLOSE_WRITE or
            FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF or
            FileObserver.ATTRIB

        fun amount(value: Long, unit: HouseholdNeedUnit): String =
            BigDecimal.valueOf(value, 3).stripTrailingZeros().toPlainString() + " " + when (unit) {
                HouseholdNeedUnit.UNIT -> "unidades"
                HouseholdNeedUnit.PACKAGE -> "paquetes"
                HouseholdNeedUnit.GRAM -> "g"
                HouseholdNeedUnit.KILOGRAM -> "kg"
                HouseholdNeedUnit.MILLILITER -> "ml"
                HouseholdNeedUnit.LITER -> "l"
            }
    }
}
