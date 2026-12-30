package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** No Apply, writes or authorizing API. Observations exist only for the admitting DEV session. */
interface RealityW08ProjectionReadPort {
    data class Account(val id: FinanceAccountId, val name: FinanceAccountDisplayName, val currency: FinanceCurrencyCode)
    data class Request(val selection: W.Selection, val zone: ZoneId, val asOfMillis: Long, val offsetMonths: Int = 0) {
        init { require(asOfMillis >= 0 && offsetMonths in 0..114) }
    }
    fun accounts(): List<Account>?
    fun observe(request: Request): W.Result?
}


/** Minimal, read-only ProductFirst DEV inventory; never a ledger, grant or projection port. */
data class RealityProductFinanceInventory(
    val generation: String, val sequence: Long, val revision: Long, val asOfMillis: Long,
    val currencies: List<Currency>,
) {
    data class Row(val id: String, val name: String, val minor: Long?)
    data class Currency(val code: String, val totalMinor: Long?, val rows: List<Row>) {
        val canDistribute: Boolean get() = totalMinor != null && totalMinor > 0L &&
            rows.isNotEmpty() && rows.all { it.minor != null && it.minor >= 0L } &&
            rows.fold(BigInteger.ZERO) { sum, row -> sum + BigInteger.valueOf(checkNotNull(row.minor)) } ==
                BigInteger.valueOf(totalMinor)
    }
}

/** Called inside the admitted single Reality transaction; no separate account read or monetary engine. */
internal fun productFinanceInventory(
    stamp: W.Stamp, zone: ZoneId, ledger: FinanceSnapshot,
    catalog: List<RealityW08ProjectionReadPort.Account>, openings: Map<FinanceAccountId, W.Opening>,
    current: () -> Boolean,
): RealityProductFinanceInventory? {
    if (!current()) return null
    require(ledger.revision == stamp.revision && catalog.size <= 100 && ledger.entries.size <= 5_000)
    val actual = ledger.accounts.associateBy { it.accountId }
    require(actual.size == ledger.accounts.size && catalog.size == actual.size &&
        catalog.map { it.id }.distinct().size == catalog.size &&
        catalog.all { row -> actual[row.id]?.let { it.currency == row.currency && it.displayName == row.name } == true } &&
        ledger.entries.all { entry -> actual[entry.accountId]?.currency == entry.currency })
    val month = YearMonth.from(Instant.ofEpochMilli(stamp.asOfMillis).atZone(zone))
    val input = W.Input(stamp, zone, ledger, W.Source.COMPLETE, openings, emptyList(), W.Source.UNAVAILABLE)
    fun point(selection: W.Selection): Long? {
        check(current())
        val answer = W.project(input, selection)
        check(answer.selection == selection && answer.stamp == stamp)
        return answer.chart.single { it.period == month }.let {
            it.valueMinor.takeIf { _ -> it.certainty == W.Certainty.REAL && it.coverage == W.Coverage.COMPLETE }
        }
    }
    val currencies = catalog.groupBy { it.currency }.entries.sortedBy { it.key.value }.map { (currency, rows) ->
        val individual = rows.sortedBy { it.id.value }.map { row ->
            RealityProductFinanceInventory.Row(row.id.value, row.name.value, point(W.Selection(currency, row.id)))
        }
        val aggregate = point(W.Selection(currency))
        val total = aggregate?.takeIf { amount ->
            individual.all { it.minor != null } &&
                individual.fold(BigInteger.ZERO) { sum, row -> sum + BigInteger.valueOf(checkNotNull(row.minor)) } ==
                    BigInteger.valueOf(amount)
        }
        RealityProductFinanceInventory.Currency(currency.value, total, java.util.Collections.unmodifiableList(individual))
    }
    return RealityProductFinanceInventory(stamp.generation, stamp.sequence, stamp.revision, stamp.asOfMillis,
        java.util.Collections.unmodifiableList(currencies)).takeIf { current() }
}

internal class RealityW08ProjectionSources(private val db: SQLiteConnection) {
    fun accounts() = db.prepare("SELECT account_id,display_name,currency_code FROM finance_account ORDER BY account_id LIMIT 101").use {
        buildList {
            while (it.step()) {
                check(size < 100)
                add(RealityW08ProjectionReadPort.Account(FinanceAccountId.of(it.getText(0)),
                    FinanceAccountDisplayName.of(it.getText(1)), FinanceCurrencyCode.of(it.getText(2))))
            }
        }
    }

    fun requireBoundedLedger() {
        db.prepare("SELECT (SELECT count(*) FROM finance_account),(SELECT count(*) FROM finance_entry)").use {
            check(it.step() && it.getLong(0) <= 100 && it.getLong(1) <= 5_000 && !it.step())
        }
    }

    private data class Item(val id: String, val schedule: String?, val period: YearMonth, val ordinal: Long,
                            val due: LocalDate, val amount: Long, val cancelled: Boolean, val updated: Long,val title:String?,val direction:FinanceEntryKind)
    private data class Schedule(val id: String, val minor: Long, val start: YearMonth,
                                val recurrence: FinanceScheduleRecurrence, val count: Long?, val updated: Long,val title:String?,val direction:FinanceEntryKind)
    private data class Payment(val entry: FinanceEntryId, val minor: Long)

    fun openings(now: Long): Map<FinanceAccountId, W.Opening> = db.prepare("SELECT account_id,amount_minor,confirmed_at_ms FROM finance_opening_confirmation " +
            "WHERE confirmation_state='CONFIRMED' AND confirmed_at_ms<=? ORDER BY account_id").use {
            it.bindLong(1, now)
            buildMap {
                while (it.step()) {
                    check(!it.isNull(1) && !it.isNull(2))
                    put(FinanceAccountId.of(it.getText(0)), W.Opening(it.getLong(1), it.getLong(2)))
                }
            }
        }

    fun observe(generation: String, sequence: Long, ledger: FinanceSnapshot, q: RealityW08ProjectionReadPort.Request): W.Result =
        W.project(projectionInput(generation, sequence, ledger, q), q.selection, q.offsetMonths)

    fun projectionInput(generation: String, sequence: Long, ledger: FinanceSnapshot, q: RealityW08ProjectionReadPort.Request): W.Input {
        val c = q.selection.currency
        val now = q.asOfMillis
        val month = YearMonth.from(Instant.ofEpochMilli(now).atZone(q.zone))
        require(month.year in 2..9989)
        val through = month.plusMonths(maxOf(5, q.offsetMonths + 5).toLong())
        val opening = openings(now)
        val named=RealityAlphaFinanceCommitmentSchemaV2.isInstalled(db)
        val attrs=if(named)",title,direction" else ",NULL,'EXPENSE'"
        val items = db.prepare("SELECT plan_item_id,schedule_id,period,ordinal,due_local_date,expected_minor,state,updated_at_ms$attrs " +
            "FROM finance_plan_item WHERE currency_code=? AND period<=? ORDER BY period,plan_item_id LIMIT 2001").use {
            it.bindText(1, c.value); it.bindText(2, through.toString())
            buildList {
                while (it.step()) {
                    check(size < 2000)
                    val due = LocalDate.parse(it.getText(4))
                    val period = YearMonth.parse(it.getText(2))
                    check(YearMonth.from(due) == period)
                    add(Item(it.getText(0), if (it.isNull(1)) null else it.getText(1), period, it.getLong(3),
                        due, it.getLong(5), it.getText(6) == "CANCELLED", it.getLong(7),if(it.isNull(8))null else it.getText(8),FinanceEntryKind.valueOf(it.getText(9))))
                }
            }
        }
        val links = db.prepare("SELECT p.plan_item_id,pay.entry_id,pay.amount_minor FROM finance_plan_item_payment pay " +
            "JOIN finance_plan_item p ON p.plan_item_id=pay.plan_item_id WHERE p.currency_code=? AND p.period<=? " +
            "ORDER BY p.plan_item_id,pay.entry_id LIMIT 5001").use {
            it.bindText(1, c.value); it.bindText(2, through.toString())
            buildList {
                while (it.step()) {
                    check(size < 5000)
                    add(it.getText(0) to Payment(FinanceEntryId.of(it.getText(1)),it.getLong(2)))
                }
            }.groupBy({ it.first }, { it.second })
        }
        val schedules = db.prepare("SELECT schedule_id,installment_minor,start_period,recurrence,total_count,updated_at_ms$attrs " +
            "FROM finance_schedule WHERE currency_code=? AND active=1 ORDER BY schedule_id LIMIT 2001").use {
            it.bindText(1,c.value)
            buildList {
                while (it.step()) {
                    check(size < 2000)
                    add(Schedule(it.getText(0),it.getLong(1),YearMonth.parse(it.getText(2)),
                        FinanceScheduleRecurrence.valueOf(it.getText(3)),if (it.isNull(4)) null else it.getLong(4),it.getLong(5),if(it.isNull(6))null else it.getText(6),FinanceEntryKind.valueOf(it.getText(7))))
                }
            }
        }
        var complete = items.none { it.updated > now } && schedules.none { it.updated > now }
        val recorded = ledger.entries.associateBy { it.entryId }
        val slots = items.filter { it.schedule != null }.groupBy { it.schedule to it.period }
        val rows = mutableListOf<W.Commitment>()
        val titles=mutableMapOf<String,String?>()
        for (item in items) {
            if (item.updated > now) continue
            val pay = links[item.id].orEmpty()
            val exact = pay.all { x ->
                val ent = recorded[x.entry]
                ent != null && ent.amountMinor == x.minor && ent.currency == c && ent.kind == item.direction &&
                    ent.effectiveAtEpochMillis in 0L..now && ent.recordedAtEpochMillis in 0L..now
            }
            val sum = pay.fold(BigInteger.ZERO) { n,x -> n + BigInteger.valueOf(x.minor) }
            val expected = BigInteger.valueOf(item.amount)
            val unique = item.schedule == null || slots[item.schedule to item.period]?.size == 1
            val state = when {
                !unique || !exact || sum > expected || (item.cancelled && pay.isNotEmpty()) -> W.CommitmentState.UNKNOWN
                item.cancelled -> W.CommitmentState.CANCELLED
                sum == expected -> W.CommitmentState.PAID
                else -> W.CommitmentState.PENDING
            }
            titles["item:"+item.id]=item.title
            rows += W.Commitment("item:" + item.id,c,null,item.due,item.amount,item.direction,state,
                paidEntries = if (exact) pay.map { it.entry } else emptyList())
        }
        for (schedule in schedules) {
            if (schedule.updated > now) continue
            val limit = if (schedule.recurrence == FinanceScheduleRecurrence.ONCE) 1L else schedule.count
            val monthsBefore = ChronoUnit.MONTHS.between(schedule.start, month).coerceAtLeast(0)
            val past = minOf(monthsBefore,limit ?: monthsBefore)
            // Without a materialized row, an old template month cannot be assumed paid or still in force.
            if (past > 0 && slots.keys.count { (id,p) ->
                    id == schedule.id && p >= schedule.start && p < schedule.start.plusMonths(past)
                }.toLong() != past) complete = false
            val pastExpected = minOf(monthsBefore, limit ?: monthsBefore)
            if (pastExpected > 120L ||
                (0L until minOf(pastExpected, 120L)).any { old -> slots[schedule.id to schedule.start.plusMonths(old)].isNullOrEmpty() })
                complete = false
            var n = monthsBefore
            while (limit == null || n < limit) {
                val p = schedule.start.plusMonths(n)
                if (p > through) break
                val existing = slots[schedule.id to p].orEmpty()
                if (existing.isEmpty()) {
                    val key="schedule:"+schedule.id+":"+p
                    titles[key]=schedule.title
                    rows += W.Commitment(key, c, null, p.atEndOfMonth(),
                        schedule.minor, schedule.direction, exactDueDay = false)
                }
                check(rows.size <= 5000)
                n++
            }
        }
        val version = CanonicalHashBuilder.domain("faro.w08.finance9.projection.v1").string("currency", c.value)
            .string("through", through.toString()).string("coverage", complete.toString())
        rows.sortedBy { it.id }.forEachIndexed { index,row ->
            val item = CanonicalHashBuilder.domain("faro.w08.finance9.commitment.v1").string("id",row.id)
                .string("date",row.due.toString()).string("exact-day",row.exactDueDay.toString())
                .string("amount",row.minor.toString()).string("state",row.state.name)
            if(named){item.string("direction",row.kind.name);item.string("title",titles[row.id].orEmpty())}
            row.paidEntries.forEachIndexed { i,v -> item.string("payment:" + i, v.value) }
            version.string("row:" + index, item.sha256Hex())
        }
        return W.Input(W.Stamp(generation,sequence,ledger.revision,now,version.sha256Hex()),q.zone,
            ledger,W.Source.COMPLETE,opening,rows,if (complete) W.Source.COMPLETE else W.Source.PARTIAL)
    }
}

/** One admitted currency, one Reality revision, one civil cut. No write or grant escapes. */
data class RealityProductFinanceDashboard(
    val currency: FinanceCurrencyCode, val stamp: W.Stamp, val zone: ZoneId,
    val projection: W.Dashboard, val accounts: RealityProductFinanceInventory.Currency?,
    val activity: RealityProductFinanceActivityWindow,
    val budgets: List<RealityProductFinanceBudgetRow>?,
)

internal fun productFinanceDashboard(
    db: SQLiteConnection, generation: String, sequence: Long, ledger: FinanceSnapshot,
    currency: FinanceCurrencyCode, zone: ZoneId, asOf: Long, current: () -> Boolean,
): RealityProductFinanceDashboard? {
    if (!current()) return null
    val sources = RealityW08ProjectionSources(db)
    sources.requireBoundedLedger()
    val input = sources.projectionInput(generation, sequence, ledger,
        RealityW08ProjectionReadPort.Request(W.Selection(currency), zone, asOf))
    check(input.stamp.revision == ledger.revision && input.stamp.asOfMillis == asOf)
    val scopedLedger = FinanceSnapshot(ledger.accounts.filter { it.currency == currency }, ledger.revision,
        ledger.entries.filter { it.currency == currency })
    val inventory = productFinanceInventory(input.stamp, zone, scopedLedger,
        sources.accounts().filter { it.currency == currency },
        input.openings.filterKeys { id -> scopedLedger.accounts.any { it.accountId == id } }, current)
        ?: return null
    val projection = W.dashboard(input, currency)
    check(projection.stamp == input.stamp && projection.selection == W.Selection(currency))
    val group = inventory.currencies.singleOrNull()
    check(group?.totalMinor == projection.days.single { it.date == projection.today }.balance.minor)
    if (!current()) return null
    val entries = scopedLedger.entries.filter { it.recordedAtEpochMillis <= asOf && it.effectiveAtEpochMillis <= asOf }
    val ordinaryTransferIds = db.prepare("SELECT debit_entry_id,credit_entry_id FROM finance_transfer " +
        "WHERE currency_code=? AND effective_at_epoch_millis<=? AND recorded_at_epoch_millis<=? ORDER BY transfer_id LIMIT 2501").use {
        it.bindText(1,currency.value); it.bindLong(2,asOf); it.bindLong(3,asOf)
        val ids = entries.map { e -> e.entryId.value }.toSet()
        buildSet {
            var n = 0
            while (it.step()) {
                check(++n <= 2500)
                val debit = it.getText(0)
                val credit = it.getText(1)
                check(debit in ids && credit in ids && debit != credit)
                check(add(debit) && add(credit))
            }
        }
    }
    val fxIds=RealityAlphaFinanceFxRows(db).read(ledger).map{it.command()}
        .filter{it.effectiveAt<=asOf && it.recordedAt<=asOf}
        .map{it.entry(if(it.fromCurrency==currency)FinanceEntryKind.EXPENSE else FinanceEntryKind.INCOME).entryId.value}
        .filter{it in entries.map{e->e.entryId.value}.toSet()}.toSet()
    check(fxIds.none{it in ordinaryTransferIds})
    val activity = RealityProductFinanceActivityWindow(currency,input.stamp,entries,ordinaryTransferIds+fxIds)
    val budgets = RealityFinance9Budget(db).dashboardRows(currency, zone, input.stamp, projection)
    return RealityProductFinanceDashboard(currency,input.stamp,zone,projection,group,activity,budgets)
        .takeIf { current() }
}
