package ar.com.faro.v5.surface

import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

enum class FaroV5RadarSource { W01_FINANCE, W02_OBJECTIVES, W03_MATTERS, W04_COMMERCE, W05_KITCHEN, W08_PROJECTION }
enum class FaroV5RadarCoverage { UNAVAILABLE, STALE, PARTIAL, COMPLETE }
enum class FaroV5RadarCertainty { CONDITIONAL, OBSERVED }
enum class FaroV5RadarPriority { ATTENTION, URGENT }

sealed interface FaroV5RadarContext {
    data object Home : FaroV5RadarContext
    data class Chat(val factKey: String? = null) : FaroV5RadarContext
    data class Matter(val matterId: String) : FaroV5RadarContext
}

/** Owner adapter supplies an explicit stable fact identity, not a title-based heuristic. */
data class FaroV5RadarFact(
    val factKey: String,
    val canonicalEvidenceRef: String,
    val rule: String,
    val explanation: String,
    val eventAt: Instant,
    val validUntil: Instant,
    val certainty: FaroV5RadarCertainty,
    val priority: FaroV5RadarPriority,
    val matterId: String? = null,
)

data class FaroV5RadarSourceSnapshot(
    val observedAt: Instant,
    val complete: Boolean,
    val facts: List<FaroV5RadarFact>,
)

/** No write or grant-issuance API. Stamp is null on denial, and must change on every regrant or session change. */
class FaroV5RadarBinding(
    val maxAge: Duration,
    val admittedStamp: (FaroV5RadarContext) -> String?,
    val read: (FaroV5RadarContext) -> FaroV5RadarSourceSnapshot?,
) {
    init {
        require(!maxAge.isNegative && !maxAge.isZero)
    }
}

data class FaroV5RadarSourceStatus(val coverage: FaroV5RadarCoverage, val observedAt: Instant? = null)
data class FaroV5RadarFinding(val source: FaroV5RadarSource, val observedAt: Instant, val fact: FaroV5RadarFact)
data class FaroV5RadarResult(
    val coverage: FaroV5RadarCoverage,
    val sources: Map<FaroV5RadarSource, FaroV5RadarSourceStatus>,
    val findings: List<FaroV5RadarFinding>,
)

/**
 * Ephemeral read-model. Call on an IO worker with independently authorized bindings.
 * A result conveys no grant; callers must discard it on pause, navigation or owner invalidation.
 */
class FaroV5RadarReadCoordinator(
    bindings: Map<FaroV5RadarSource, FaroV5RadarBinding>,
    private val clock: Clock,
) {
    private val bindings = bindings.toMap()

    fun read(context: FaroV5RadarContext): FaroV5RadarResult {
        val relevant = when (context) {
            is FaroV5RadarContext.Matter -> listOf(FaroV5RadarSource.W03_MATTERS)
            else -> FaroV5RadarSource.entries
        }
        val staged = relevant.mapNotNull { source ->
            val binding = bindings[source] ?: return@mapNotNull null
            val before = stamp(binding, context) ?: return@mapNotNull null
            val data = guarded {
                binding.read(context)?.let { batch ->
                    // Bound work and copy the row list while inside this read admission.
                    batch.takeIf { it.facts.size <= MAX_FACTS }?.copy(facts = batch.facts.toList())
                }
            } ?: return@mapNotNull null
            if (stamp(binding, context) != before) null else Candidate(source, binding, before, data)
        }
        val status = relevant.associateWith { FaroV5RadarSourceStatus(FaroV5RadarCoverage.UNAVAILABLE) }.toMutableMap()
        // A later source may revoke an earlier one. Do not return its value or observation timestamp.
        val admitted = staged.filter { stamp(it.binding, context) == it.stamp }
        val now = clock.instant()
        val visible = mutableListOf<FaroV5RadarFinding>()
        for ((source, binding, _, batch) in admitted) {
            val observed = batch.observedAt
            if (observed > now) continue
            if (Duration.between(observed, now) >= binding.maxAge) {
                status[source] = FaroV5RadarSourceStatus(FaroV5RadarCoverage.STALE, observed)
                continue
            }
            val valid = batch.facts.filter { valid(it, observed) }
            val coverage = if (batch.complete && valid.size == batch.facts.size) {
                FaroV5RadarCoverage.COMPLETE
            } else FaroV5RadarCoverage.PARTIAL
            status[source] = FaroV5RadarSourceStatus(coverage, observed)
            valid.asSequence().filter { it.validUntil > now }.filter {
                when (context) {
                    FaroV5RadarContext.Home -> true
                    is FaroV5RadarContext.Chat -> context.factKey == null || context.factKey == it.factKey
                    is FaroV5RadarContext.Matter -> context.matterId.isNotBlank() && it.matterId == context.matterId
                }
            }.mapTo(visible) { FaroV5RadarFinding(source, observed, it) }
        }
        val overall = when {
            status.values.all { it.coverage == FaroV5RadarCoverage.COMPLETE } -> FaroV5RadarCoverage.COMPLETE
            status.values.any { it.coverage == FaroV5RadarCoverage.COMPLETE || it.coverage == FaroV5RadarCoverage.PARTIAL } ->
                FaroV5RadarCoverage.PARTIAL
            status.values.any { it.coverage == FaroV5RadarCoverage.STALE } -> FaroV5RadarCoverage.STALE
            else -> FaroV5RadarCoverage.UNAVAILABLE
        }
        val ranked = visible.sortedWith(
            compareByDescending<FaroV5RadarFinding> { it.fact.priority }
                .thenByDescending { it.fact.certainty }
                .thenByDescending { it.observedAt }
                .thenBy { it.fact.factKey }
                .thenBy { it.source }
                .thenBy { it.fact.canonicalEvidenceRef }
                .thenBy { it.fact.rule }
                .thenBy { it.fact.explanation }
                .thenByDescending { it.fact.eventAt }
                .thenBy { it.fact.validUntil }
                .thenBy { it.fact.matterId },
        ).distinctBy { it.fact.factKey }
        return FaroV5RadarResult(overall, status.toMap(), if (context == FaroV5RadarContext.Home) ranked.take(4) else ranked)
    }

    private fun stamp(binding: FaroV5RadarBinding, context: FaroV5RadarContext) =
        guarded { binding.admittedStamp(context)?.takeIf { it.isNotBlank() && it.length <= 256 } }

    private fun valid(fact: FaroV5RadarFact, observed: Instant) =
        fact.factKey.isNotBlank() && fact.factKey.length <= 180 &&
            fact.canonicalEvidenceRef.isNotBlank() && fact.canonicalEvidenceRef.length <= 300 &&
            fact.rule.isNotBlank() && fact.rule.length <= 80 &&
            fact.explanation.isNotBlank() && fact.explanation.length <= 800 &&
            (fact.matterId == null || (fact.matterId.isNotBlank() && fact.matterId.length <= 180)) &&
            fact.eventAt <= observed && fact.validUntil > fact.eventAt

    private inline fun <T> guarded(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private data class Candidate(
        val source: FaroV5RadarSource,
        val binding: FaroV5RadarBinding,
        val stamp: String,
        val data: FaroV5RadarSourceSnapshot,
    )

    private companion object { const val MAX_FACTS = 64 }
}
