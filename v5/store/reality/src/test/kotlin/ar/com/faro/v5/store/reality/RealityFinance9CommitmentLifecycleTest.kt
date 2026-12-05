package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path
import java.time.YearMonth
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityFinance9CommitmentLifecycleTest {
    @TempDir lateinit var root: Path

    private val ars = FinanceCurrencyCode.of("ARS")
    private val usd = FinanceCurrencyCode.of("USD")
    private val catalog = BuiltInContractCatalog.create()
    private val month = YearMonth.of(2026, 11)
    private val account = FinanceAccountId.of("cash")
    private val template = FinanceCommitmentCreate.Schedule(
        FinanceCommitmentId("monthly"), null, ars, 100, month, FinanceScheduleRecurrence.MONTHLY, 37, 1000,
    )

    private fun fixture(): RealityStore {
        val file = root.resolve("calendar.db")
        RealityStore(file.toString(), planningStage8 = true).close()
        BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            RealityFinance9Schema.installOnStagedEightConnection(db, "calendar-stage", "a".repeat(64), 1000)
        }
        return RealityStore(file.toString(), materialWriteGate = SingleProcessMaterialWriteGate(),
            planningStage8 = true, financeActive9 = true).apply {
            run(TransactionId("seed-accounts")) { scope ->
                financePersistence.createAccount(FinanceAccountCreate(
                    account, FinanceAccountDisplayName.of("Efectivo"), ars, FinanceAccountNature.CASH, 0,
                ), scope)
                AtomicApplyTransactionDecision.Commit(Unit)
            }
        }
    }


    private val w08Zone = java.time.ZoneId.of("UTC")
    private val w08Time = month.atDay(14).atStartOfDay(w08Zone).toInstant().toEpochMilli()
    private fun w08Request(offset: Int = 0, accountOnly: Boolean = false) = RealityW08ProjectionReadPort.Request(
        W08BalanceProjection.Selection(ars, account.takeIf { accountOnly }), w08Zone, w08Time, offset,
    )
    private fun confirmW08Opening() {
        BundledSQLiteDriver().open(root.resolve("calendar.db").toString()).use { db ->
            db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('cash',0,'CONFIRMED',0,'fixture-confirmed')")
        }
    }
    private fun w08Counts(): List<Long> = BundledSQLiteDriver().open(root.resolve("calendar.db").toString()).use { db ->
        listOf("finance_entry","finance_schedule","finance_plan_item","finance_plan_item_payment","apply_attempt","execution_receipt")
            .map { table -> db.prepare("SELECT count(*) FROM " + table).use { check(it.step()); it.getLong(0) } }
    }
    private fun W08BalanceProjection.Result.w08Monthly(offset: Long) = chart.single { it.period == month.plusMonths(offset) }

    @Test fun w08SqlUnknownOpeningIsNotZeroAndVerifiedZeroIsReal() {
        fixture().use { s ->
            val read = s.w08ProjectionInActiveFinance9Dev("dev",4L) { true }
            val unknown = checkNotNull(read.observe(w08Request()))
            assertNull(unknown.w08Monthly(0).valueMinor)
            assertEquals(W08BalanceProjection.Coverage.PARTIAL,unknown.w08Monthly(0).coverage)
            confirmW08Opening()
            val known = checkNotNull(read.observe(w08Request()))
            assertEquals(0L,known.w08Monthly(0).valueMinor)
            assertEquals(0L,known.w08Monthly(-1).valueMinor)
            assertEquals(month,known.w08Monthly(0).period)
            assertEquals("dev",known.stamp?.generation)
            assertEquals(4L,known.stamp?.sequence)
            assertEquals(1,read.accounts()?.size)
        }
    }

    @Test fun w08SqlPartialPaymentDoesNotDuplicateItsTemplateOrLedger() {
        fixture().use { s ->
            confirmW08Opening()
            create(s,template)
            val first=item(0)
            create(s,first)
            pay(s,first,0L,40L)
            val read=s.w08ProjectionInActiveFinance9Dev("dev",4L) { true }
            val before=w08Counts()
            val model=checkNotNull(read.observe(w08Request()))
            assertEquals(-40L,model.w08Monthly(0).valueMinor)
            assertEquals(-100L,model.presentClose.valueMinor)
            assertEquals(-200L,model.w08Monthly(1).valueMinor)
            assertEquals(1,model.details.first().obligations.size)
            assertTrue(model.details.first().obligations.single().exactDueDay)
            assertFalse(model.details[1].obligations.single().exactDueDay)
            assertEquals(64,model.stamp?.commitmentsDigest?.length)
            assertEquals(before,w08Counts())
        }
    }

    @Test fun w08SqlLongRangeAndUnassignedAccountDoNotChangeAnyRows() {
        fixture().use { s ->
            confirmW08Opening()
            create(s,template)
            val read=s.w08ProjectionInActiveFinance9Dev("dev",4L) { true }
            val before=w08Counts()
            for (n in listOf(7,12,36)) {
                val m=checkNotNull(read.observe(w08Request(n)))
                assertEquals(month.plusMonths(n.toLong()),m.details.first().point.period)
                assertEquals(100L,m.details.first().obligations.single().minor)
                assertEquals(-100L*(n+1L),m.details.first().point.valueMinor)
            }
            val single=checkNotNull(read.observe(w08Request(7,accountOnly=true)))
            assertEquals(0L,single.w08Monthly(0).valueMinor)
            assertNull(single.details.first().point.valueMinor)
            assertEquals(W08BalanceProjection.Coverage.PARTIAL,single.details.first().point.coverage)
            assertEquals(before,w08Counts())
        }
    }

    @Test fun w08SqlExpiredLiveAdmissionDoesNotDiscloseAccountsOrProjection() {
        fixture().use { s ->
            var checks=0
            val read=s.w08ProjectionInActiveFinance9Dev("dev",4L) { ++checks == 1 }
            val before=w08Counts()
            assertNull(read.observe(w08Request()))
            assertTrue(checks >= 2)
            assertNull(read.accounts())
            assertEquals(before,w08Counts())
        }
    }

    @Test fun w08SqlConflictingMaterializedSlotsMakeForecastUnknown() {
        fixture().use { s ->
            confirmW08Opening()
            create(s,template)
            create(s,item(0))
            val edit = FinanceCommitmentLifecycle.Edit(template.copy(recordedAtEpochMillis=1001),1)
            assertTrue(execute(s,plan(edit,"w08-edit-for-collision")) is ApplyTransactionExecution.Completed)
            // Simulate contradictory imported rows in this disposable fixture; the write API refuses this collision.
            BundledSQLiteDriver().open(root.resolve("calendar.db").toString()).use { db ->
                db.execSQL("INSERT INTO finance_plan_item VALUES ('legacy-conflict','monthly',2,NULL,'2026-11',1," +
                    "'2026-11-15','ARS',100,'PLANNED',1001)")
            }
            val out=checkNotNull(s.w08ProjectionInActiveFinance9Dev("dev",4L) { true }.observe(w08Request()))
            assertEquals(0L,out.w08Monthly(0).valueMinor)
            assertNull(out.presentClose.valueMinor)
            assertTrue(out.details.first().obligations.all { it.state == W08BalanceProjection.CommitmentState.UNKNOWN })
        }
    }

    private fun create(store: RealityStore, command: FinanceCommitmentCreate) {
        val port = store.finance9CommitmentWriteForDevOnly()
        store.run(TransactionId("seed-declaration")) { scope ->
            port.create(command, scope)
            AtomicApplyTransactionDecision.Commit(Unit)
        }
    }

    private fun pay(store: RealityStore, item: FinanceCommitmentCreate.PlanItem, previouslyPaid: Long, amount: Long) {
        val port = store.finance9CommitmentPaymentForDevOnly()
        store.run(TransactionId("seed-payment")) { scope ->
            port.record(FinanceCommitmentPayment(item.id, item.debtId, ars, previouslyPaid, FinanceEntryRecord(
                FinanceEntryId.of("expense-$previouslyPaid"), account, amount, FinanceEntryKind.EXPENSE,
                FinanceEntryConcept.of("Pago registrado"), FinanceEntryCategory.of("Cuotas"), 1000, 1000,
            )), scope)
            AtomicApplyTransactionDecision.Commit(Unit)
        }
    }

    private fun item(offset: Long, version: Long = 1, amount: Long = 100): FinanceCommitmentCreate.PlanItem {
        val period = month.plusMonths(offset)
        return FinanceCommitmentCreate.PlanItem(
            null, FinanceCommitmentCreate.ScheduleReference(template.id, version), null,
            period, (offset + 1).toInt(), period.atDay(12), ars, amount, 1000,
        )
    }

    private fun calendar(store: RealityStore, currency: FinanceCurrencyCode = ars): FinanceCommitmentCalendar =
        requireNotNull(store.finance9ActiveDevCommitmentCalendar { true }.read(
            FinanceCommitmentCalendarQuery(month, month.plusMonths(36), month.atDay(13), currency),
        ))

    private fun plan(
        command: FinanceCommitmentLifecycle,
        key: String,
        payload: CanonicalPayload = FinanceCommitmentLifecyclePayload.payload(command),
    ) = PreparedPlan.of(ApplyPlanNode(
        PlanNodeId("calendar"),
        PreparedOperation(requireNotNull(catalog.current(FinanceCommitmentLifecyclePayload.operation(command))),
            payload, DependencyStampSet.empty(), IdempotencyKey(key)),
        emptySet(),
    ))

    private fun execute(store: RealityStore, plan: PreparedPlan): ApplyTransactionExecution {
        val id = store.applyAttemptIdentities.resolve(plan)
        val bindings = ApplyBindingResolutionGate(
            FinanceCommitmentLifecycleBinding.all(store.finance9CommitmentLifecycleForDevOnly()),
        ).resolve(plan) as ApplyBindingResolution.Resolved
        return ApplyTransactionExecutor(store, store).execute(plan, id, bindings)
    }

    @Test fun editsAndPausesTemplatesWithoutDisturbingPaidOccurrences() {
        fixture().use { store ->
            create(store, template)
            val original = item(0)
            create(store, original)
            pay(store, original, 0, 40)
            val edit = FinanceCommitmentLifecycle.Edit(template.copy(installmentMinor = 200, recordedAtEpochMillis = 1001), 1)
            assertTrue(execute(store, plan(edit, "edit")) is ApplyTransactionExecution.Completed)
            assertFalse(execute(store, plan(edit, "stale")) is ApplyTransactionExecution.Completed)
            assertThrows(IllegalStateException::class.java) { create(store, item(0, 2, 200)) }
            val future = item(36, 2, 200)
            create(store, future)
            val pause = FinanceCommitmentLifecycle.SetActive(template.id, 2, false, 1002)
            assertTrue(execute(store, plan(pause, "pause")) is ApplyTransactionExecution.Completed)
            assertThrows(IllegalStateException::class.java) { create(store, item(7, 3, 200)) }
            val calendar = calendar(store)
            assertFalse(calendar.schedules.single().active)
            assertEquals(3L, calendar.schedules.single().version)
            assertEquals(listOf(original.id, future.id), calendar.items.map { it.id })
            assertEquals(40L, calendar.items.first().paidMinor)
            assertEquals(60L, calendar.items.first().outstandingMinor)
            assertEquals(FinanceCommitmentState.PARTIAL, calendar.items.first().state)
            assertEquals(1, store.financePersistence.read().entries.size)
        }
    }

    @Test fun derivesDueAndPaidStatesFromCivilDateAndRealLinks() {
        fixture().use { store ->
            create(store, template)
            val due = item(0)
            create(store, due)
            create(store, item(7))
            create(store, item(12))
            create(store, item(36))
            val first = calendar(store)
            assertEquals(FinanceCommitmentState.DUE, first.items.first().state)
            assertTrue(first.items.drop(1).all { it.state == FinanceCommitmentState.PLANNED })
            assertTrue(store.financePersistence.read().entries.isEmpty())
            assertTrue(calendar(store, usd).items.isEmpty())
            pay(store, due, 0, 30)
            assertEquals(FinanceCommitmentState.PARTIAL, calendar(store).items.first().state)
            assertTrue(calendar(store).items.first().due)
            pay(store, due, 30, 70)
            assertEquals(FinanceCommitmentState.PAID_CONFIRMED, calendar(store).items.first().state)
            assertFalse(calendar(store).items.first().due)
        }
    }

    @Test fun cancelsUnpaidAndRetiresOnlyUnusedScheduleWithOriginalReceipt() {
        fixture().use { store ->
            create(store, template)
            val unused = template.copy(id = FinanceCommitmentId("unused"))
            create(store, unused)
            val due = item(0)
            val future = item(7)
            create(store, due)
            create(store, future)
            pay(store, due, 0, 35)
            val paid = FinanceCommitmentLifecycle.Cancel(due.id, 1001)
            assertFalse(execute(store, plan(paid, "deny-paid")) is ApplyTransactionExecution.Completed)
            val cancel = plan(FinanceCommitmentLifecycle.Cancel(future.id, 1001), "cancel")
            val receipt = (execute(store, cancel) as ApplyTransactionExecution.Completed).receipt
            val retry = ApplyRetryReceiptGate(store.applyAttemptIdentities, store.executionReceiptLookup).resolve(cancel)
            assertEquals(receipt, (retry as ApplyRetryResolution.AlreadyCommitted).receipt)
            assertEquals(FinanceCommitmentState.CANCELLED, calendar(store).items.last().state)
            assertFalse(execute(store, plan(FinanceCommitmentLifecycle.Retire(template.id, 1, 1002), "deny-used"))
                is ApplyTransactionExecution.Completed)
            val retire = FinanceCommitmentLifecycle.Retire(unused.id, 1, 1002)
            assertTrue(execute(store, plan(retire, "retire")) is ApplyTransactionExecution.Completed)
            assertEquals(listOf(template.id), calendar(store).schedules.map { it.definition.id })
            assertThrows(Exception::class.java) { create(store, unused) }
            assertEquals(1, store.financePersistence.read().entries.size)
        }
    }

    @Test fun rejectsMalformedPayloadAndRevokedCalendarRead() {
        fixture().use { store ->
            create(store, template)
            val query = FinanceCommitmentCalendarQuery(month, month.plusMonths(36), month.atDay(13), ars)
            var checks = 0
            assertNull(store.finance9ActiveDevCommitmentCalendar { ++checks == 1 }.read(query))
            val pause = FinanceCommitmentLifecycle.SetActive(template.id, 1, false, 1001)
            val valid = FinanceCommitmentLifecyclePayload.payload(pause)
            assertEquals(pause, FinanceCommitmentLifecyclePayload.decode(FinanceOperations.SCHEDULE_SET_ACTIVE, valid))
            val trailing = CanonicalPayload.fromEncoded(valid.formatId, valid.copyBytes() + byteArrayOf(0))
            assertFalse(execute(store, plan(pause, "invalid", trailing)) is ApplyTransactionExecution.Completed)
            assertTrue(calendar(store).schedules.single().active)
        }
    }
}
