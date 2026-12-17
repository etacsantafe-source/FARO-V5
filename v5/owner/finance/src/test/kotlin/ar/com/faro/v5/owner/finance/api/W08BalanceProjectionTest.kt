package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class W08BalanceProjectionTest {
    private val ars = FinanceCurrencyCode.of("ARS")
    private val usd = FinanceCurrencyCode.of("USD")
    private val a = FinanceAccountId.of("a")
    private val b = FinanceAccountId.of("b")
    private fun t(s: String) = Instant.parse(s).toEpochMilli()
    private val cutoff = t("2026-04-01T01:00:00Z") // March in Argentina
    private val month = YearMonth.of(2026,3)
    private val zone = ZoneId.of("America/Argentina/Cordoba")
    private fun date(relative: Long, day: Int = 1) = month.plusMonths(relative).atDay(day)
    private fun account(id: FinanceAccountId, currency: FinanceCurrencyCode, n: Long) =
        FinanceAccountSnapshot(id, FinanceAccountDisplayName.of(id.value), currency, FinanceAccountNature.CASH, n)
    private fun entry(id: String, n: Long, kind: FinanceEntryKind, effective: Long, booked: Long = effective) =
        FinanceEntrySnapshot(FinanceEntryId.of(id), a, n, kind, ars, FinanceEntryConcept.of("local"),
            FinanceEntryCategory.of("dev"), effective, booked)
    private fun term(id: String, whenMonth: Long, n: Long? = 30L, account: FinanceAccountId? = a,
                     kind: FinanceEntryKind = FinanceEntryKind.EXPENSE) =
        W.Commitment(id, ars, account, date(whenMonth), n, kind)
    private fun sample(n: Long = 100L, entries: List<FinanceEntrySnapshot> = emptyList(), rows: List<W.Commitment> = emptyList(),
                       opened: Long = t("2025-06-01T03:00:00Z")) =
        W.Input(W.Stamp(generation = "dev", sequence = 4L, revision = 3L, asOfMillis = cutoff), zone,
            FinanceSnapshot(listOf(account(a, ars, n)), 3L, entries), W.Source.COMPLETE,
            mapOf(a to W.Opening(n, opened)), rows, W.Source.COMPLETE)
    private fun project(i: W.Input, offset: Int = 0, currency: FinanceCurrencyCode = ars, selected: FinanceAccountId? = null) =
        W.project(i, W.Selection(currency, selected), offset)
    private fun W.Result.at(d: Long) = chart.single { it.period == month.plusMonths(d) }

    @Test fun twelveCivilMonthsSeparateCutoffAndEstimatedClose() {
        val out = project(sample(rows = listOf(term("m0",0),term("april",1))))
        assertEquals((-6L..5L).map(month::plusMonths),out.chart.map { it.period })
        assertEquals(100L,out.at(0).valueMinor)
        assertEquals(W.Certainty.REAL,out.at(0).certainty)
        assertEquals(70L,out.presentClose.valueMinor)
        assertEquals(W.Certainty.ESTIMATED,out.presentClose.certainty)
        assertEquals(40L,out.at(1).valueMinor)
        assertEquals((0L..5L).map(month::plusMonths),out.details.map { it.point.period })
    }
    @Test fun unknownHistoryIsNotZeroButConfirmedOpeningZeroIs() {
        val inputs=sample(n=0,opened=t("2026-02-01T03:00:00Z"))
        assertNull(project(inputs).at(-2).valueMinor)
        assertEquals(0L,project(inputs).at(-1).valueMinor)
        assertNull(project(inputs.copy(openings=emptyMap())).at(0).valueMinor)
        assertNull(project(inputs.copy(ledger=checkNotNull(inputs.ledger).copy(revision=4))).at(0).valueMinor)
    }
    @Test fun currenciesStaySeparateAndUnscopedCommitmentsDoNotBecomeAccountDebts() {
        val i=sample(rows=listOf(term("wallet-unspecified",1,account=null)))
        val both=i.copy(ledger=checkNotNull(i.ledger).copy(accounts=listOf(account(a,ars,100L),account(b,usd,250L))),
            openings=i.openings+(b to W.Opening(250L,t("2025-06-01T03:00:00Z"))))
        assertEquals(70L,project(both).at(1).valueMinor)
        assertEquals(250L,project(both,currency=usd).at(1).valueMinor)
        assertNull(project(both,selected=a).at(1).valueMinor)
        assertEquals(100L,project(both,selected=a).at(0).valueMinor)
    }
    @Test fun paidLinksAndPartialsCountOnlyOutstandingWithoutDoubleCounting() {
        val debit=entry("settled",20L,FinanceEntryKind.EXPENSE,t("2026-03-20T15:00:00Z"))
        val partial=term("installment",1,50L).copy(paidEntries=listOf(debit.entryId))
        assertEquals(50L,project(sample(entries=listOf(debit),rows=listOf(partial))).at(1).valueMinor)
        val paid=partial.copy(minor=20L,state=W.CommitmentState.PAID)
        assertEquals(80L,project(sample(entries=listOf(debit),rows=listOf(paid))).at(1).valueMinor)
    }
    @Test fun changedOrDuplicatePaymentIdentityMakesAffectedFutureUnknown() {
        val debit=entry("one",20L,FinanceEntryKind.EXPENSE,t("2026-03-20T15:00:00Z"))
        val paid=term("first",1,20L).copy(state=W.CommitmentState.PAID,paidEntries=listOf(debit.entryId))
        assertNull(project(sample(rows=listOf(paid))).at(1).valueMinor)
        val out=project(sample(entries=listOf(debit),rows=listOf(paid,paid.copy(id="other",due=date(2)))))
        assertEquals(80L,out.at(0).valueMinor)
        assertNull(out.at(1).valueMinor)
        assertEquals(W.Coverage.PARTIAL,out.at(5).coverage)
    }
    @Test fun absentAndRevokedInputsFailClosedAndEstimatesNeverBecomeCash() {
        val expected=term("conditional",1,20L,kind=FinanceEntryKind.INCOME).copy(certainty=W.Certainty.ESTIMATED)
        val pretend=expected.copy(id="simulation",certainty=W.Certainty.SIMULATED)
        val i=sample(rows=listOf(expected,pretend))
        assertEquals(100L,project(i).at(1).valueMinor)
        assertEquals(2,project(i).details[1].obligations.size)
        assertNull(project(i.copy(commitmentSource=W.Source.PARTIAL)).at(1).valueMinor)
        val gone=project(i.copy(ledgerSource=W.Source.REVOKED))
        assertNull(gone.stamp)
        assertNull(gone.selection)
        assertTrue(gone.chart.all { it.valueMinor==null && it.coverage==W.Coverage.NOT_AUTHORIZED })
        assertTrue(gone.details.all { it.obligations.isEmpty() })
    }
    @Test fun movingDetailKeepsLongOccurrencesAndDoesNotChangeChart() {
        val rows=listOf(term("m7",7),term("m12",12),term("m36",36))
        val i=sample(rows=rows)
        assertEquals(listOf("m7","m12"),project(i,7).details.flatMap { it.obligations }.map { it.id })
        assertEquals(listOf("m36"),project(i,36).details.flatMap { it.obligations }.map { it.id })
        assertEquals(project(i,0).chart,project(i,36).chart)
        assertEquals(10L,project(i,36).details.first().point.valueMinor)
        assertEquals(3,i.commitments.size)
    }
    @Test fun exactLedgerCutoffAndOverflowAreOrderIndependent() {
        val localMarch=entry("last",5L,FinanceEntryKind.INCOME,t("2026-04-01T00:59:00Z"))
        val future=entry("later-known",40L,FinanceEntryKind.EXPENSE,localMarch.effectiveAtEpochMillis,cutoff+1)
        assertEquals(105L,project(sample(entries=listOf(localMarch,future))).at(0).valueMinor)
        val long=entry("large",Long.MAX_VALUE,FinanceEntryKind.INCOME,t("2026-03-10T03:00:00Z"))
        val reverse=entry("offset",30L,FinanceEntryKind.EXPENSE,t("2026-03-15T03:00:00Z"))
        assertNull(project(sample(n=30L,entries=listOf(long))).at(0).valueMinor)
        assertEquals(Long.MAX_VALUE,project(sample(n=30L,entries=listOf(long,reverse))).at(0).valueMinor)
        assertEquals(Long.MAX_VALUE,project(sample(n=30L,entries=listOf(reverse,long))).at(0).valueMinor)
    }

    @Test fun openingCivilDayAcceptsOnlyNewlyBookedSameDayEntries() {
        val opened = t("2026-03-31T14:00:00Z")
        val midnight = t("2026-03-31T03:00:00Z")
        val booked = t("2026-03-31T16:00:00Z")
        val day = entry("same-civil-day",30L,FinanceEntryKind.EXPENSE,midnight,booked)
        val i = sample(entries=listOf(day),opened=opened)
        assertEquals(70L,project(i).at(0).valueMinor)
        assertNull(project(i).at(-1).valueMinor)
        assertNull(project(sample(entries=listOf(day.copy(recordedAtEpochMillis=opened-1)),opened=opened)).at(0).valueMinor)
        assertNull(project(sample(entries=listOf(day.copy(effectiveAtEpochMillis=t("2026-03-30T03:00:00Z"))),opened=opened)).at(0).valueMinor)
        assertNull(project(sample(entries=listOf(day.copy(effectiveAtEpochMillis=midnight+1)),opened=opened)).at(0).valueMinor)
    }

    @Test fun axisSplitsBothZeroCrossingsAndNeverBridgesAGap() {
        val values=listOf(10L,-10L,10L,null,-8L,0L)
        val geom=W.chart(values.mapIndexed { i,v ->
            W.Point(month.plusMonths(i.toLong()),v,if(i<2) W.Certainty.REAL else W.Certainty.ESTIMATED,W.Coverage.COMPLETE,"")
        })
        assertEquals(5,geom.segments.size)
        assertEquals(3,geom.segments.count { it.belowZero })
        assertTrue(geom.segments.filter { it.belowZero }.all { it.from.minor<=0 && it.to.minor<=0 })
        assertTrue(geom.segments.none { it.from.x<=0.4 && it.to.x>=0.8 })
        val empty=W.chart(emptyList())
        assertTrue(empty.lower<0 && empty.upper>0 && empty.segments.isEmpty())
    }

    @Test fun dashboardCivilHorizonAndNoFutureIncomeInFree() {
        val today = LocalDate.of(2026,3,31)
        val rows = listOf(term("overdue",0,10), term("last",1,20).copy(due=today.plusDays(29)),
            term("outside",1,40).copy(due=today.plusDays(30)),
            term("income",1,900,kind=FinanceEntryKind.INCOME))
        val out = W.dashboard(sample(rows=rows),ars)
        assertEquals((-10L..20L).map(today::plusDays),out.days.map { it.date })
        assertEquals(100L,out.days[10].balance.minor)
        assertEquals(70L,out.days[10].free.minor)
        assertEquals(30L,out.days[10].commitments.minor)
        assertEquals(30L,out.days[11].free.minor)
        assertEquals(990L,out.days[11].balance.minor)
        assertTrue(out.days.take(10).all { it.free.minor==null && it.commitments.minor==null })
        assertEquals(W.Certainty.ESTIMATED,out.days[11].free.certainty)
    }

    @Test fun dashboardPartialPaymentsAndUncertainMonthBoundary() {
        val debit=entry("payment",20L,FinanceEntryKind.EXPENSE,t("2026-03-20T15:00:00Z"))
        val term=term("partial",1,50L).copy(paidEntries=listOf(debit.entryId))
        val i=sample(entries=listOf(debit),rows=listOf(term))
        assertEquals(50L,W.dashboard(i,ars).days[10].free.minor)
        val unknown=term.copy(due=date(1,30),exactDueDay=false)
        assertNull(W.dashboard(i.copy(commitments=listOf(unknown)),ars).days[10].free.minor)
        assertEquals(50L,W.dashboard(i.copy(commitments=listOf(unknown)),ars).days[11].free.minor)
        assertNull(W.dashboard(i.copy(commitments=listOf(term,term.copy(id="repeat"))),ars).days[10].free.minor)
        val cancelled=term.copy(state=W.CommitmentState.CANCELLED,paidEntries=emptyList())
        assertEquals(80L,W.dashboard(i.copy(commitments=listOf(cancelled)),ars).days[10].free.minor)
    }

    @Test fun dashboardUnknownHistoryRevocationOverflowAndCurrencies() {
        val i=sample(n=100,opened=t("2026-03-31T14:00:00Z"))
        assertNull(W.dashboard(i,ars).days[9].balance.minor)
        assertEquals(100L,W.dashboard(i,ars).days[10].balance.minor)
        assertNull(W.dashboard(i.copy(commitmentSource=W.Source.PARTIAL),ars).days[10].free.minor)
        val revoked=W.dashboard(i.copy(ledgerSource=W.Source.REVOKED),ars)
        assertNull(revoked.stamp)
        assertTrue(revoked.pending.isEmpty())
        assertTrue(revoked.days.all { it.balance.minor==null && it.free.minor==null })
        assertNull(W.dashboard(i,usd).days[10].balance.minor)
        val debt=term("debt",1,200)
        assertEquals(-100L,W.dashboard(i.copy(commitments=listOf(debt)),ars).days[10].free.minor)
        val tooLarge=entry("huge",Long.MAX_VALUE,FinanceEntryKind.INCOME,cutoff)
        assertNull(W.dashboard(sample(entries=listOf(tooLarge)),ars).days[10].balance.minor)
    }
    @Test fun dashboardCivilMidnightAcrossShortAndLongDstDays() {
        val local=ZoneId.of("America/New_York")
        for ((day,hours) in listOf(LocalDate.of(2026,3,8) to 23L,LocalDate.of(2026,11,1) to 25L)) {
            val start=day.atStartOfDay(local).toInstant().toEpochMilli()
            val end=day.plusDays(1).atStartOfDay(local).toInstant().toEpochMilli()
            assertEquals(hours*3_600_000L,end-start)
            val at=end+3_600_000L
            val before=entry("before-midnight",10,FinanceEntryKind.INCOME,end-1,end-1)
            val after=entry("at-midnight",20,FinanceEntryKind.INCOME,end,end)
            val late=entry("later-booked",50,FinanceEntryKind.INCOME,end-1,at+1)
            val base=sample(entries=listOf(before,after,late))
            val out=W.dashboard(base.copy(stamp=base.stamp.copy(asOfMillis=at),zone=local),ars)
            assertEquals(day.plusDays(1),out.today)
            assertEquals(31,out.days.size)
            assertEquals(100L,out.days.single { it.date==day.minusDays(1) }.balance.minor)
            assertEquals(110L,out.days.single { it.date==day }.balance.minor)
            assertEquals(130L,out.days.single { it.date==out.today }.balance.minor)
            assertEquals(130L,out.days.single { it.date==out.today }.free.minor)
        }
    }

}
