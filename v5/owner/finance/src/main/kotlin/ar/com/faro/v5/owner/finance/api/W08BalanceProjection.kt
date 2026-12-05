package ar.com.faro.v5.owner.finance.api

import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Pure local finance read model. A caller must obtain coherent owner snapshots under its live scope. */
object W08BalanceProjection {
    enum class Source { COMPLETE, PARTIAL, UNAVAILABLE, REVOKED }
    enum class Coverage { COMPLETE, PARTIAL, NO_DATA, NOT_AUTHORIZED }
    enum class Certainty { REAL, COMMITTED, ESTIMATED, SIMULATED }
    enum class CommitmentState { PENDING, PAID, CANCELLED, UNKNOWN }
    data class Stamp(
        val generation: String, val sequence: Long, val revision: Long, val asOfMillis: Long,
        val commitmentsDigest: String? = null,
    ) {
        init { require(generation.isNotBlank() && sequence > 0L && revision >= 0L && asOfMillis >= 0L) }
    }
    data class Opening(val minor: Long, val effectiveAtMillis: Long)
    data class Commitment(
        val id: String, val currency: FinanceCurrencyCode, val account: FinanceAccountId?,
        val due: LocalDate, val minor: Long?, val kind: FinanceEntryKind,
        val state: CommitmentState = CommitmentState.PENDING, val certainty: Certainty = Certainty.COMMITTED,
        val paidEntries: List<FinanceEntryId> = emptyList(),
        val exactDueDay: Boolean = true,
    )
    data class Selection(val currency: FinanceCurrencyCode, val account: FinanceAccountId? = null)
    data class Input(
        val stamp: Stamp, val zone: ZoneId, val ledger: FinanceSnapshot?,
        val ledgerSource: Source, val openings: Map<FinanceAccountId, Opening>,
        val commitments: List<Commitment>, val commitmentSource: Source,
    )
    data class Point(
        val period: YearMonth, val valueMinor: Long?, val certainty: Certainty, val coverage: Coverage,
        val note: String,
    )
    data class Detail(val point: Point, val obligations: List<Commitment>)
    data class Result(
        val selection: Selection?, val stamp: Stamp?, val chart: List<Point>, val presentClose: Point,
        val details: List<Detail>,
    )
    data class Vertex(val x: Double, val minor: Double)
    data class Segment(val from: Vertex, val to: Vertex, val belowZero: Boolean, val estimated: Boolean)
    data class Chart(val lower: Double, val upper: Double, val segments: List<Segment>)

    fun project(input: Input, selection: Selection, offsetMonths: Int = 0): Result {
        require(offsetMonths in 0..114) // chunks up to the owner calendar's 120-month query bound
        val asOf = input.stamp.asOfMillis
        val month = YearMonth.from(Instant.ofEpochMilli(asOf).atZone(input.zone))
        fun ym(due: LocalDate) = YearMonth.from(due)
        fun end(p: YearMonth) = p.plusMonths(1).atDay(1).atStartOfDay(input.zone).toInstant().toEpochMilli()
        fun point(p: YearMonth, c: Certainty, n: Long?, reason: Coverage, note: String) = Point(p, n, c, reason, note)
        val noData = input.ledgerSource == Source.UNAVAILABLE || input.ledger == null
        val denied = input.ledgerSource == Source.REVOKED
        val ledger = input.ledger.takeUnless { denied || noData }
        val accounts = ledger?.accounts.orEmpty().filter {
            it.currency == selection.currency && (selection.account == null || it.accountId == selection.account)
        }
        val ids = accounts.map { it.accountId }.toSet()
        val entries = ledger?.entries.orEmpty().filter { it.accountId in ids }
        val asOfEntries = entries.filter { it.recordedAtEpochMillis <= asOf && it.effectiveAtEpochMillis <= asOf }
        val valid = accounts.isNotEmpty() && input.ledgerSource == Source.COMPLETE &&
            ledger?.revision == input.stamp.revision && accounts.all { acc ->
                val opening = input.openings[acc.accountId]
                opening != null && opening.minor >= 0L && opening.minor == acc.openingBalanceMinor &&
                    opening.effectiveAtMillis in 0L..asOf &&
                    run {
                        // W01 records a user's civil date at local midnight. Only entries newly booked
                        // after confirmation can use that same-day representation before the opening instant.
                        val midnight = Instant.ofEpochMilli(opening.effectiveAtMillis).atZone(input.zone).toLocalDate()
                            .atStartOfDay(input.zone).toInstant().toEpochMilli()
                        asOfEntries.none {
                            it.accountId == acc.accountId && it.effectiveAtEpochMillis < opening.effectiveAtMillis &&
                                !(it.effectiveAtEpochMillis == midnight && it.recordedAtEpochMillis >= opening.effectiveAtMillis)
                        }
                    }
            }

        fun real(p: YearMonth): Pair<BigInteger?, Point> {
            val problem = when {
                denied -> Coverage.NOT_AUTHORIZED
                noData || accounts.isEmpty() -> Coverage.NO_DATA
                !valid -> Coverage.PARTIAL
                else -> null
            }
            if (problem != null) return null to point(p, Certainty.REAL, null, problem, "Sin saldo verificado para el corte")
            if (p < month && accounts.any { input.openings.getValue(it.accountId).effectiveAtMillis >= end(p) })
                return null to point(p, Certainty.REAL, null, Coverage.PARTIAL, "Historia anterior a la apertura comprobada")
            val total = accounts.fold(BigInteger.ZERO) { sum, a -> sum + BigInteger.valueOf(input.openings.getValue(a.accountId).minor) } +
                asOfEntries.asSequence().filter { p == month || it.effectiveAtEpochMillis < end(p) }.fold(BigInteger.ZERO) { sum, e ->
                    sum + signed(e.amountMinor, e.kind)
                }
            val amount = exact(total)
            return total.takeIf { amount != null } to point(p, Certainty.REAL, amount,
                if (amount == null) Coverage.PARTIAL else Coverage.COMPLETE,
                if (amount == null) "Importe fuera de rango" else if (p == month) "Saldo al corte" else "Cierre del mes")
        }

        val today = real(month)
        val obligations = if (denied || noData || ids.isEmpty() || input.commitmentSource == Source.REVOKED) emptyList() else
            input.commitments.filter { row -> row.currency == selection.currency &&
                (selection.account == null || row.account == null || row.account == selection.account)
            }
        val linkedById = asOfEntries.associateBy { it.entryId }
        val counted = obligations.filter { it.certainty == Certainty.COMMITTED && it.state != CommitmentState.CANCELLED }
        val repeatedObligations = counted.groupingBy { it.id }.eachCount()
        val repeatedPayments = counted.flatMap { it.paidEntries }.groupingBy { it }.eachCount()
        fun outstanding(item: Commitment): BigInteger? {
            val amount = item.minor ?: return null
            if (amount < 0 || item.id.isBlank() || repeatedObligations[item.id] != 1 || item.state == CommitmentState.UNKNOWN ||
                (selection.account != null && item.account == null) || (item.account != null && item.account !in ids)) return null
            var paid = BigInteger.ZERO
            for (id in item.paidEntries) {
                val e = linkedById[id] ?: return null
                if (repeatedPayments[id] != 1 || e.kind != item.kind ||
                    (item.account != null && e.accountId != item.account)) return null
                paid += BigInteger.valueOf(e.amountMinor)
            }
            val left = BigInteger.valueOf(amount) - paid
            if (left.signum() < 0 || (item.state == CommitmentState.PAID && left.signum() != 0)) return null
            return if (item.kind == FinanceEntryKind.EXPENSE) -left else left
        }
        fun future(p: YearMonth): Point {
            if (denied || input.commitmentSource == Source.REVOKED)
                return point(p, Certainty.ESTIMATED, null, Coverage.NOT_AUTHORIZED, "Fuente no autorizada")
            if (today.first == null || input.commitmentSource != Source.COMPLETE)
                return point(p, Certainty.ESTIMATED, null, Coverage.PARTIAL, "Falta saldo de base o cobertura de compromisos")
            var n = checkNotNull(today.first)
            for (term in counted) {
                if (ym(term.due) > p) continue
                n += outstanding(term) ?: return point(p, Certainty.ESTIMATED, null, Coverage.PARTIAL,
                    "Hay compromisos sin cuenta, importe o vínculo verificado")
            }
            val amount = exact(n)
            return point(p, Certainty.ESTIMATED, amount, if (amount == null) Coverage.PARTIAL else Coverage.COMPLETE,
                if (amount == null) "Importe fuera de rango" else "Escenario condicionado a hechos conocidos; no es dinero disponible")
        }
        val chart = (-6L..5L).map { d ->
            val p = month.plusMonths(d)
            when { d < 0 -> real(p).second; d == 0L -> today.second; else -> future(p) }
        }
        val detail = (0L..5L).map { d ->
            val p = month.plusMonths(offsetMonths.toLong() + d)
            val rows = obligations.filter {
                val due = ym(it.due)
                due == p || (p == month && due < p && it.state in setOf(CommitmentState.PENDING, CommitmentState.UNKNOWN))
            }
            Detail(future(p), rows.sortedWith(compareBy({ it.due }, { it.id })))
        }
        return Result(selection.takeUnless { denied || noData }, input.stamp.takeUnless { denied || noData }, chart, future(month), detail)
    }

    private fun signed(n: Long, kind: FinanceEntryKind) =
        BigInteger.valueOf(n).let { if (kind == FinanceEntryKind.EXPENSE) -it else it }
    private fun exact(n: BigInteger): Long? = try { n.longValueExact() } catch (_: ArithmeticException) { null }

    /** Chart geometry only. Absent values split the path; every sign change splits at the mathematical zero. */
    fun chart(points: List<Point>): Chart {
        val values = points.mapNotNull { it.valueMinor }.map(Long::toDouble)
        val low = minOf(0.0, values.minOrNull() ?: 0.0)
        val high = maxOf(0.0, values.maxOrNull() ?: 0.0)
        val denominator = (points.size - 1).coerceAtLeast(1).toDouble()
        val lines = buildList {
            for (i in 1 until points.size) {
                val a = points[i - 1].valueMinor?.toDouble() ?: continue
                val b = points[i].valueMinor?.toDouble() ?: continue
                val from = Vertex((i - 1) / denominator, a)
                val to = Vertex(i / denominator, b)
                val dashed = points[i].certainty != Certainty.REAL || points[i - 1].certainty != Certainty.REAL
                if ((a < 0.0 && b > 0.0) || (a > 0.0 && b < 0.0)) {
                    val t = -a / (b - a)
                    val cross = Vertex(from.x + (to.x - from.x) * t, 0.0)
                    add(Segment(from, cross, a < 0.0, dashed))
                    add(Segment(cross, to, b < 0.0, dashed))
                } else add(Segment(from, to, a < 0.0 || b < 0.0, dashed))
            }
        }
        return Chart(if (low == high) -1.0 else low, if (low == high) 1.0 else high, lines)
    }
}
