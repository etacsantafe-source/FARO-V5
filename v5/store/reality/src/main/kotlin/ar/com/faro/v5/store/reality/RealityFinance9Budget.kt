package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import ar.com.faro.v5.owner.finance.api.FinanceBudgetChange
import ar.com.faro.v5.owner.finance.api.FinanceBudgetCoverage
import ar.com.faro.v5.owner.finance.api.FinanceBudgetKey
import ar.com.faro.v5.owner.finance.api.FinanceBudgetObservation
import ar.com.faro.v5.owner.finance.api.FinanceBudgetQuery
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceEntryCategory
import ar.com.faro.v5.owner.finance.api.FinanceEntryKind
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.time.YearMonth
import java.time.ZoneId
import java.math.BigInteger

data class RealityProductFinanceBudgetRow(val period: YearMonth, val category: String, val observation: FinanceBudgetObservation)

internal class RealityFinance9Budget(private val connection: SQLiteConnection) {
    fun betaRows(): List<BetaBudgetRow> = connection.prepare(
        "SELECT period,category,currency_code,limit_minor,revision,updated_at_ms,source FROM finance_budget_limit ORDER BY period,category,currency_code"
    ).use { row -> buildList {
        while (row.step()) add(BetaBudgetRow(row.getText(0),row.getText(1),row.getText(2),row.getLong(3),row.getLong(4),row.getLong(5),row.getText(6)))
    } }
    fun change(command: FinanceBudgetChange) {
        val previous = financeRevision()
        check(previous == command.expectedFinanceRevision) { "Budget review is stale" }
        val updated = Math.incrementExact(previous)
        val limit = command.limitMinor
        if (limit == null) {
            connection.prepare(
                "DELETE FROM finance_budget_limit WHERE period = ? AND category = ? AND currency_code = ?",
            ).use { st ->
                st.bindKey(command.key)
                st.step()
            }
        } else {
            connection.prepare(
                """
                INSERT INTO finance_budget_limit(
                    period, category, currency_code, limit_minor, revision, updated_at_ms, source
                ) VALUES (?, ?, ?, ?, ?, ?, 'MANUAL')
                ON CONFLICT(period, category, currency_code) DO UPDATE SET
                    limit_minor = excluded.limit_minor, revision = excluded.revision,
                    updated_at_ms = excluded.updated_at_ms, source = excluded.source
                """.trimIndent(),
            ).use { st ->
                st.bindKey(command.key)
                st.bindLong(4, limit)
                st.bindLong(5, updated)
                st.bindLong(6, command.recordedAtEpochMillis)
                st.step()
            }
        }
        requireOneChange()
        connection.prepare(
            "UPDATE finance_state SET revision = ? WHERE singleton_id = 1 AND revision = ?",
        ).use { st ->
            st.bindLong(1, updated)
            st.bindLong(2, previous)
            st.step()
        }
        requireOneChange()
    }

    fun observe(query: FinanceBudgetQuery): FinanceBudgetObservation {
        val revision = financeRevision()
        val (limit, limitRevision) = connection.prepare(
            """
            SELECT limit_minor, revision FROM finance_budget_limit
            WHERE period = ? AND category = ? AND currency_code = ?
            """.trimIndent(),
        ).use { st ->
            st.bindKey(query.key)
            if (st.step()) st.getLong(0) to st.getLong(1) else null to null
        }
        val actual = actualSpent(query)
        val planned = unassignedCommitments(query.key)
        return FinanceBudgetObservation(
            coverage = if (planned > 0) FinanceBudgetCoverage.PARTIAL else FinanceBudgetCoverage.READY,
            sourceRevision = revision,
            revisionOfLimit = limitRevision,
            limitMinor = limit,
            actualSpentMinor = actual,
            uncategorizedCommitmentsMinor = planned,
            estimatedAvailableMinor = if (planned == 0L) limit?.let { Math.subtractExact(it, actual) } else null,
        )
    }

    /** Alpha selected month, same authenticated revision and clock used by the canonical projection. */
    fun observeAlpha(query: FinanceBudgetQuery, input: W.Input): FinanceBudgetObservation {
        check(financeRevision()==input.stamp.revision && input.zone==query.civilZone)
        val row=connection.prepare("SELECT limit_minor,revision,updated_at_ms FROM finance_budget_limit "+
            "WHERE period=? AND category=? AND currency_code=?").use { st ->
            st.bindKey(query.key)
            if(st.step()) Triple(st.getLong(0),st.getLong(1),st.getLong(2)) else null
        }
        val known=row==null || (row.second<=input.stamp.revision && row.third<=input.stamp.asOfMillis)
        val actual=actualSpent(query,input.stamp.asOfMillis)
        val projection=W.dashboard(input,query.key.currency)
        val terms=projection.pending.filter { it.commitment.kind==FinanceEntryKind.EXPENSE &&
            YearMonth.from(it.commitment.due)==query.key.period }
        val pending=if(projection.commitmentSource!=W.Source.COMPLETE ||
            projection.stamp!=input.stamp || terms.any{it.outstandingMinor==null}) null
            else runCatching { terms.fold(0L){n,t->Math.addExact(n,checkNotNull(t.outstandingMinor))} }.getOrNull()
        val limit=row?.first.takeIf{known}
        val remaining=if(known && pending==0L) limit?.let{Math.subtractExact(it,actual)} else null
        return FinanceBudgetObservation(if(!known || pending==null || pending>0L) FinanceBudgetCoverage.PARTIAL else FinanceBudgetCoverage.READY,
            input.stamp.revision,row?.second.takeIf{known},limit,actual,pending,remaining)
    }

    /** Same civil-month budget read, but admitted to a single D25 snapshot/cut. */
    fun dashboardRows(currency: FinanceCurrencyCode, zone: ZoneId, stamp: W.Stamp,
                      projection: W.Dashboard): List<RealityProductFinanceBudgetRow>? = runCatching {
        check(financeRevision() == stamp.revision && projection.stamp == stamp && projection.selection == W.Selection(currency))
        val first = YearMonth.from(projection.today)
        val last = YearMonth.from(projection.today.plusDays(29))
        val result = mutableListOf<RealityProductFinanceBudgetRow>()
        var month = first
        while (month <= last) {
            val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val categories = connection.prepare(
                "SELECT category FROM finance_budget_limit WHERE period=? AND currency_code=? " +
                "UNION SELECT category FROM finance_entry WHERE kind='EXPENSE' AND currency_code=? " +
                "AND effective_at_epoch_millis>=? AND effective_at_epoch_millis<? " +
                "AND effective_at_epoch_millis<=? AND recorded_at_epoch_millis<=? " +
                (if(RealityAlphaFinanceFxSchemaV5.isInstalled(connection)) "AND NOT EXISTS (SELECT 1 FROM finance_fx_transfer fx WHERE fx.debit_entry_id=finance_entry.entry_id) " else "") +
                "ORDER BY category LIMIT 101"
            ).use { st ->
                st.bindText(1,month.toString()); st.bindText(2,currency.value); st.bindText(3,currency.value)
                st.bindLong(4,start); st.bindLong(5,end); st.bindLong(6,stamp.asOfMillis); st.bindLong(7,stamp.asOfMillis)
                buildList { while (st.step()) { check(size < 100); add(st.getText(0)) } }
            }
            val terms = projection.pending.filter { it.commitment.kind == FinanceEntryKind.EXPENSE &&
                YearMonth.from(it.commitment.due) == month }
            val pending = if (projection.commitmentSource != W.Source.COMPLETE || terms.any { it.outstandingMinor == null }) null
                else runCatching { terms.fold(BigInteger.ZERO) { total, term ->
                    total + BigInteger.valueOf(checkNotNull(term.outstandingMinor))
                }.longValueExact() }.getOrNull()
            for (category in categories) {
                val key = FinanceBudgetKey(month,FinanceEntryCategory.of(category),currency)
                val limit = connection.prepare("SELECT limit_minor,revision,updated_at_ms FROM finance_budget_limit " +
                    "WHERE period=? AND category=? AND currency_code=?").use { st ->
                    st.bindKey(key)
                    if (st.step()) Triple(st.getLong(0),st.getLong(1),st.getLong(2)) else null
                }
                val knownLimit = limit == null || (limit.second <= stamp.revision && limit.third <= stamp.asOfMillis)
                val actual = actualSpent(FinanceBudgetQuery(key,zone),stamp.asOfMillis)
                val limitMinor = limit?.first.takeIf { knownLimit }
                val observation = FinanceBudgetObservation(
                    coverage = if (!knownLimit || pending == null || pending > 0L) FinanceBudgetCoverage.PARTIAL else FinanceBudgetCoverage.READY,
                    sourceRevision = stamp.revision, revisionOfLimit = limit?.second.takeIf { knownLimit },
                    limitMinor = limitMinor, actualSpentMinor = actual, uncategorizedCommitmentsMinor = pending,
                    estimatedAvailableMinor = if (knownLimit && pending == 0L) limitMinor?.let { Math.subtractExact(it,actual) } else null,
                )
                result += RealityProductFinanceBudgetRow(month,category,observation)
            }
            month = month.plusMonths(1)
        }
        java.util.Collections.unmodifiableList(result)
    }.getOrNull()

    /** Exact declared limit proof only. No balance, spending, account, or commitment reads. */
    fun exactW10Status(): Sql16DevFinanceBudgetAdmission.Status {
        val revision = financeRevision()
        return connection.prepare(
            "SELECT limit_minor, revision, updated_at_ms FROM finance_budget_limit WHERE period = ? AND category = ? AND currency_code = ?"
        ).use { st ->
            st.bindKey(Sql16DevFinanceBudgetAdmission.KEY)
            if (st.step()) Sql16DevFinanceBudgetAdmission.Status(revision, st.getLong(0), st.getLong(1), st.getLong(2))
            else Sql16DevFinanceBudgetAdmission.Status(revision, null, null, null)
        }
    }

    private fun actualSpent(query: FinanceBudgetQuery, asOf: Long? = null): Long {
        val start = query.key.period.atDay(1).atStartOfDay(query.civilZone).toInstant().toEpochMilli()
        val end = query.key.period.plusMonths(1).atDay(1).atStartOfDay(query.civilZone).toInstant().toEpochMilli()
        return connection.prepare(
            """
            SELECT COALESCE(SUM(e.amount_minor), 0) FROM finance_entry e
            WHERE e.kind = 'EXPENSE' AND e.category = ? AND e.currency_code = ?
              AND e.effective_at_epoch_millis >= ? AND e.effective_at_epoch_millis < ?
              ${if (asOf == null) "" else "AND e.effective_at_epoch_millis<=? AND e.recorded_at_epoch_millis<=?"}
              AND NOT EXISTS (SELECT 1 FROM finance_transfer t WHERE t.debit_entry_id = e.entry_id
                ${if (asOf == null) "" else "AND t.effective_at_epoch_millis<=? AND t.recorded_at_epoch_millis<=?"})
              ${if(RealityAlphaFinanceFxSchemaV5.isInstalled(connection)) "AND NOT EXISTS (SELECT 1 FROM finance_fx_transfer fx WHERE fx.debit_entry_id=e.entry_id)" else ""}
            """.trimIndent(),
        ).use { st ->
            st.bindText(1, query.key.category.value)
            st.bindText(2, query.key.currency.value)
            st.bindLong(3, start)
            st.bindLong(4, end)
            if (asOf != null) for (i in 5..8) st.bindLong(i,asOf)
            check(st.step())
            st.getLong(0).also { check(it >= 0) }
        }
    }

    private fun unassignedCommitments(key: FinanceBudgetKey): Long =
        connection.prepare(
            """
            SELECT p.expected_minor, COALESCE(SUM(a.amount_minor), 0),
              COUNT(a.entry_id), COUNT(e.entry_id)
            FROM finance_plan_item p
            LEFT JOIN finance_plan_item_payment a ON p.plan_item_id = a.plan_item_id
            LEFT JOIN finance_entry e ON e.entry_id = a.entry_id AND e.kind = 'EXPENSE'
              AND e.currency_code = p.currency_code AND e.amount_minor = a.amount_minor
            WHERE p.period = ? AND p.currency_code = ? AND p.state = 'PLANNED'
            GROUP BY p.plan_item_id, p.expected_minor
            """.trimIndent(),
        ).use { st ->
            st.bindText(1, key.period.toString())
            st.bindText(2, key.currency.value)
            var total = 0L
            while (st.step()) {
                val expected = st.getLong(0)
                val paid = st.getLong(1)
                check(paid in 0..expected && st.getLong(2) == st.getLong(3)) { "Invalid planned payment history" }
                total = Math.addExact(total, expected - paid)
            }
            total
        }

    private fun financeRevision(): Long =
        connection.prepare("SELECT revision FROM finance_state WHERE singleton_id = 1").use { st ->
            check(st.step())
            st.getLong(0).also { check(it >= 0) }
        }

    private fun requireOneChange() {
        check(connection.prepare("SELECT changes()").use { it.step() && it.getLong(0) == 1L })
    }

    private fun SQLiteStatement.bindKey(key: FinanceBudgetKey) {
        bindText(1, key.period.toString())
        bindText(2, key.category.value)
        bindText(3, key.currency.value)
    }
}
