package ar.com.faro.v5.surface

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FaroV5RadarReadCoordinatorTest {
    private val now = Instant.parse("2026-12-05T17:00:00Z")
    private val finance = FaroV5RadarSource.W01_FINANCE
    private val matters = FaroV5RadarSource.W03_MATTERS
    private val projection = FaroV5RadarSource.W08_PROJECTION

    @Test fun oneSourceCannotMakeGlobalCoverageComplete() {
        val out = reader(finance to binding(fact("budget"))).read(FaroV5RadarContext.Home)
        assertEquals(FaroV5RadarCoverage.PARTIAL, out.coverage)
        assertEquals(6, out.sources.size)
        assertEquals(FaroV5RadarCoverage.COMPLETE, out.sources[finance]?.coverage)
        assertEquals(FaroV5RadarSourceStatus(FaroV5RadarCoverage.UNAVAILABLE), out.sources[projection])
        assertEquals(listOf("budget"), keys(out))
    }

    @Test fun homeDeduplicatesBeforeCapAndRanksDeterministically() {
        val urgent = fact("same").copy(priority = FaroV5RadarPriority.URGENT)
        val local = listOf(fact("e"), fact("d"), fact("c"), fact("b"), fact("same"))
        val out = reader(finance to binding(*local.toTypedArray()), projection to binding(urgent)).read(FaroV5RadarContext.Home)
        val permuted = reader(projection to binding(urgent), finance to binding(*local.reversed().toTypedArray()))
            .read(FaroV5RadarContext.Home)
        assertEquals(out, permuted)
        assertEquals(listOf("same", "b", "c", "d"), keys(out))
        assertEquals(projection, out.findings.first().source)
    }

    @Test fun chatReturnsOnlyRequestedFactWithTraceAndNoWrites() {
        val expected = fact("forecast").copy(certainty = FaroV5RadarCertainty.CONDITIONAL)
        val out = reader(projection to binding(fact("other"), expected)).read(FaroV5RadarContext.Chat("forecast"))
        val finding = out.findings.single()
        assertEquals(expected, finding.fact)
        assertEquals(projection, finding.source)
        assertEquals(now, finding.observedAt)
        assertEquals("receipt:forecast", finding.fact.canonicalEvidenceRef)
    }

    @Test fun matterDoesNotReadOtherOwnersAndFiltersBeforeDedup() {
        var financeTouched = false
        val expected = fact("due", "case-b")
        val out = reader(
            finance to candidate(read = { financeTouched = true; snapshot(fact("forbidden", "case-b")) }),
            matters to binding(fact("due", "case-a").copy(priority = FaroV5RadarPriority.URGENT), expected, fact("unscoped")),
        ).read(FaroV5RadarContext.Matter("case-b"))
        assertFalse(financeTouched)
        assertEquals(setOf(matters), out.sources.keys)
        assertEquals(expected, out.findings.single().fact)
    }

    @Test fun deniedSourceIsNeverReadAndLeaksNoTimestamp() {
        var touched = false
        val out = reader(matters to candidate(stamp = { null }, read = { touched = true; snapshot(fact("private")) }))
            .read(FaroV5RadarContext.Matter("case-b"))
        assertFalse(touched)
        assertEquals(FaroV5RadarCoverage.UNAVAILABLE, out.coverage)
        assertNull(out.sources[matters]?.observedAt)
        assertTrue(out.findings.isEmpty())
    }

    @Test fun changedGenerationOrRegrantDuringReadDropsEverything() {
        var stamp = "nonce-g1"
        val out = reader(finance to candidate(stamp = { stamp }, read = {
            stamp = "nonce-g2"
            snapshot(fact("old"))
        })).read(FaroV5RadarContext.Chat())
        assertEquals(FaroV5RadarCoverage.UNAVAILABLE, out.coverage)
        assertNull(out.sources[finance]?.observedAt)
        assertTrue(out.findings.isEmpty())
    }

    @Test fun revocationDuringLaterOwnerReadDropsEarlierObservation() {
        var admitted = true
        val out = reader(
            finance to candidate(stamp = { if (admitted) "first" else null }, read = { snapshot(fact("private")) }),
            projection to candidate(read = { admitted = false; snapshot(fact("public-to-this-grant")) }),
        ).read(FaroV5RadarContext.Home)
        assertNull(out.sources[finance]?.observedAt)
        assertEquals(listOf("public-to-this-grant"), keys(out))
    }

    @Test fun staleFutureExpiredAndOversizedAreNotMaterialFindings() {
        val out = reader(
            finance to candidate(read = { FaroV5RadarSourceSnapshot(now.minusSeconds(60), true, emptyList()) }),
            projection to candidate(read = { FaroV5RadarSourceSnapshot(now.plusSeconds(1), true, listOf(fact("future"))) }),
            matters to binding(fact("expired").copy(validUntil = now), fact("invalid").copy(eventAt = now.plusSeconds(1))),
            FaroV5RadarSource.W02_OBJECTIVES to candidate(read = { snapshot(*Array(65) { fact("item-$it") }) }),
        ).read(FaroV5RadarContext.Home)
        assertTrue(out.findings.isEmpty())
        assertEquals(FaroV5RadarCoverage.STALE, out.sources[finance]?.coverage)
        assertEquals(FaroV5RadarCoverage.UNAVAILABLE, out.sources[projection]?.coverage)
        assertEquals(FaroV5RadarCoverage.UNAVAILABLE, out.sources[FaroV5RadarSource.W02_OBJECTIVES]?.coverage)
        assertEquals(FaroV5RadarCoverage.PARTIAL, out.sources[matters]?.coverage)
    }

    @Test fun completeEmptyIsDifferentFromFailedOrPartial() {
        val allEmpty = FaroV5RadarSource.entries.map { it to binding() }.toTypedArray()
        assertEquals(FaroV5RadarCoverage.COMPLETE, reader(*allEmpty).read(FaroV5RadarContext.Home).coverage)
        val out = reader(
            finance to candidate(read = { throw IllegalStateException("unavailable") }),
            projection to candidate(read = { FaroV5RadarSourceSnapshot(now, false, emptyList()) }),
        ).read(FaroV5RadarContext.Home)
        assertTrue(out.findings.isEmpty())
        assertEquals(FaroV5RadarCoverage.PARTIAL, out.coverage)
        assertEquals(FaroV5RadarCoverage.UNAVAILABLE, out.sources[finance]?.coverage)
    }

    @Test fun cancellationIsNeverRenderedAsUnavailable() {
        val coordinator = reader(finance to candidate(read = { throw CancellationException("screen exited") }))
        assertThrows(CancellationException::class.java) { coordinator.read(FaroV5RadarContext.Home) }
    }

    private fun keys(out: FaroV5RadarResult) = out.findings.map { it.fact.factKey }
    private fun reader(vararg bindings: Pair<FaroV5RadarSource, FaroV5RadarBinding>) =
        FaroV5RadarReadCoordinator(bindings.toMap(), Clock.fixed(now, ZoneOffset.UTC))
    private fun snapshot(vararg facts: FaroV5RadarFact) = FaroV5RadarSourceSnapshot(now, true, facts.toList())
    private fun binding(vararg facts: FaroV5RadarFact) = candidate(read = { snapshot(*facts) })
    private fun candidate(
        stamp: (FaroV5RadarContext) -> String? = { "admitted" },
        read: (FaroV5RadarContext) -> FaroV5RadarSourceSnapshot?,
    ) = FaroV5RadarBinding(Duration.ofSeconds(60), stamp, read)
    private fun fact(key: String, matterId: String? = null) = FaroV5RadarFact(
        key, "receipt:$key", "rule", "explanation:$key", now.minusSeconds(30), now.plusSeconds(120),
        FaroV5RadarCertainty.OBSERVED, FaroV5RadarPriority.ATTENTION, matterId,
    )
}
