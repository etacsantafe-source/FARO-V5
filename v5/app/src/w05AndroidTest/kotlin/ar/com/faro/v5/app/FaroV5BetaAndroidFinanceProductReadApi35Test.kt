@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.system.Os
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.workspace.*
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZoneId
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductQuery
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductReadSnapshot
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.time.LocalDate
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidFinanceProductReadApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-transfer-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-transfer-source"), FinanceAccountDisplayName.of("Caja beta"),
        FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val destination = account.copy(accountId = FinanceAccountId.of("beta-transfer-destination"),
        displayName = FinanceAccountDisplayName.of("Caja destino"))
    private val unrelated = account.copy(accountId = FinanceAccountId.of("beta-transfer-unrelated"),
        displayName = FinanceAccountDisplayName.of("Otra caja"))
    private fun display(result: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Expected authentic Review/result: " + result::class.simpleName, result is BetaFinanceResult.Observed)
        return (result as BetaFinanceResult.Observed).display
    }
    private fun denied(result: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied, result)
    private fun digest(path: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))

    private inner class Fixture(createChat: Boolean = true) {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-finance-product-read"),
            StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
        val gate = SingleProcessMaterialWriteGate()
        val phase: BetaGenesisMaterialAdmission.Evidence
        val revision: Long
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(), gate)
            phase = BetaGenesisMaterialAdmission.prepareAndroidDev(proof(), gate)
            revision = if (createChat) {
                BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(), gate).use { local ->
                    local.foregroundEnteredDev()
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-finance-product-read-chat"))
                    local.confirmLocalMutationDev(create)
                    val result = local.execute(create)
                    assertTrue(result is BetaWorkspaceMutationResult.Committed)
                    (result as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
                }
            } else 0L
        }
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        val identity get() = FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req)
        val root get() = identity.expectedRoot
        val stage get() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        val reality get() = stage.resolve("reality.db")
        fun accountOwner() = BetaGenesisFinanceAccountDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun entryOwner() = BetaGenesisFinanceEntryDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun owner() = BetaGenesisFinanceCommitmentDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun funded(third: Boolean = false): BetaFinanceDisplay {
            val source = createAccount()
            val target = createAccount(destination, 1L, source.workspaceRevision)
            val last = if (third) createAccount(unrelated, 2L, target.workspaceRevision) else target
            return entryOwner().use { it.commit(entry("fund-source", amount = 8000L, financeRevision = if (third) 3L else 2L), last.workspaceRevision) }
        }
        fun debtCount()=count("SELECT count(*) FROM finance_debt")
        fun scheduleCount()=count("SELECT count(*) FROM finance_schedule")
        fun itemCount()=count("SELECT count(*) FROM finance_plan_item")
        fun paymentCount()=count("SELECT count(*) FROM finance_plan_item_payment")
        fun exactDebt(d: FinanceCommitmentCreate.Debt)=count("SELECT count(*) FROM finance_debt WHERE debt_id='${d.id.value}' AND currency_code='ARS' AND title='${d.title}' AND creditor='${d.creditor}' AND principal_minor=${d.principalMinor} AND revision=0 AND created_at_ms=${d.recordedAtEpochMillis} AND updated_at_ms=${d.recordedAtEpochMillis}")
        fun exactSchedule(d: FinanceCommitmentCreate.Schedule,version:Long=1L,active:Long=1L)=count("SELECT count(*) FROM finance_schedule WHERE schedule_id='${d.id.value}' AND currency_code='ARS' AND installment_minor=${d.installmentMinor} AND start_period='${d.startPeriod}' AND recurrence='${d.recurrence}' AND version=$version AND active=$active AND updated_at_ms=${d.recordedAtEpochMillis} AND "+(d.debtId?.let { "debt_id='${it.value}'" } ?: "debt_id IS NULL")+" AND "+(d.totalCount?.let{"total_count=$it"} ?: "total_count IS NULL"))
        fun exactItem(d: FinanceCommitmentCreate.PlanItem,state:String="PLANNED",updated:Long=d.recordedAtEpochMillis)=count("SELECT count(*) FROM finance_plan_item WHERE plan_item_id='${d.id.value}' AND currency_code='ARS' AND period='${d.period}' AND ordinal=${d.ordinal} AND due_local_date='${d.dueDate}' AND expected_minor=${d.expectedMinor} AND state='$state' AND updated_at_ms=$updated AND "+(d.debtId?.let { "debt_id='${it.value}'" } ?: "debt_id IS NULL")+" AND "+(d.schedule?.let{"schedule_id='${it.id.value}' AND schedule_version=${it.version}"} ?: "schedule_id IS NULL AND schedule_version IS NULL"))
        fun createAccount(create: FinanceAccountCreate = account, expectedFinance: Long = 0L, workspace: Long = revision): BetaFinanceDisplay {
            val intent = BetaFinanceAccountIntent("create:" + create.accountId.value, chat, create, expectedFinance)
            return accountOwner().use { o ->
                val pending = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.OPEN_REVIEW, workspace)))
                val approved = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.APPROVE, pending.workspaceRevision, pending.context)))
                val committed = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.APPLY, approved.workspaceRevision, approved.context)))
                assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
                assertNotNull(committed.receipt)
                committed
            }
        }
        fun entryCount() = count("SELECT count(*) FROM finance_entry")
        fun receiptCount() = count("SELECT count(*) FROM execution_receipt")
        fun committedCount() = count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
        fun unaffected(): Map<String, String> = listOf("commercial-evidence.db", "web-evidence.db", "auxiliary.db")
            .associateWith { digest(stage.resolve(it)) } + Files.list(identity.anchor).use { stream ->
            stream.toList().associate { it.fileName.toString() to digest(it) }
        }
        fun count(sql: String): Long = FileDevRootLease.acquireExisting(root, gate).use {
            SQLiteDatabase.openDatabase(reality.toString(), null, SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { native ->
                native.rawQuery(sql, null).use { c -> check(c.moveToFirst()); c.getLong(0) }
            }
        }
        fun noAccount() {
            assertEquals(0L, count("SELECT count(*) FROM finance_account"))
            assertEquals(0L, count("SELECT count(*) FROM execution_receipt"))
        }
        fun ledger(): FinanceSnapshot = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate).use { owner ->
            owner.foregroundEnteredDev(); owner.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ, 60_000L)
            val result = owner.finance()
            assertTrue(result is BetaGenesisReadResult.Available<*>)
            (result as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
        fun workspaceRevision(): Long = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate).use { owner ->
            owner.foregroundEnteredDev(); owner.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ, 60_000L)
            val result = owner.workspace()
            assertTrue(result is BetaGenesisReadResult.Available<*>)
            (result as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value.revision
        }
    }
    private fun BetaGenesisFinanceAccountDev.perform(action: BetaFinanceAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(action)
        if (action.requiresFinance) confirmFinanceGestureDev(action)
        return execute(action)
    }

    private fun entry(id: String = "income", kind: FinanceEntryKind = FinanceEntryKind.INCOME,
        amount: Long = 5000L, financeRevision: Long = 1L, accountId: FinanceAccountId = account.accountId,
        conversation: ConversationId = chat): BetaFinanceEntryIntent =
        BetaFinanceEntryIntent("request:$id", conversation, FinanceEntryRecord(
            FinanceEntryId.of(id), accountId, amount, kind, FinanceEntryConcept.of("Prueba sintética $id"),
            FinanceEntryCategory.of("beta-dev"), System.currentTimeMillis(), System.currentTimeMillis(), "beta-local-synthetic-dev"),
            financeRevision, FinanceCurrencyCode.of("ARS"))
    private fun open(intent: BetaFinanceEntryIntent, revision: Long) =
        BetaFinanceEntryAction(intent, BetaFinanceGesture.OPEN_REVIEW, revision)
    private fun action(intent: BetaFinanceEntryIntent, display: BetaFinanceDisplay, gesture: BetaFinanceGesture,
        revision: Long = display.workspaceRevision) =
        BetaFinanceEntryAction(intent, gesture, revision, display.context)
    private fun BetaGenesisFinanceEntryDev.perform(action: BetaFinanceEntryAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(action)
        if (action.requiresFinance) confirmFinanceGestureDev(action)
        return execute(action)
    }
    private fun BetaGenesisFinanceEntryDev.approved(intent: BetaFinanceEntryIntent, rev: Long): BetaFinanceDisplay {
        val pending = display(perform(open(intent, rev)))
        assertEquals(ConversationPlanReviewState.PENDING, pending.state)
        val approved = display(perform(action(intent, pending, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
        assertNull(approved.receipt)
        return approved
    }
    private fun BetaGenesisFinanceEntryDev.commit(intent: BetaFinanceEntryIntent, rev: Long): BetaFinanceDisplay {
        val approved = approved(intent, rev)
        val saved = display(perform(action(intent, approved, BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED, saved.state)
        assertNotNull(saved.receipt)
        assertEquals(approved.context.planFingerprint, saved.receipt?.planFingerprint)
        return saved
    }




    private val ars=FinanceCurrencyCode.of("ARS")
    private val date=System.currentTimeMillis()
    private fun debt(id:String="debt")=FinanceCommitmentCreate.Debt(FinanceCommitmentId(id),"Deuda DEV","Acreedor DEV",ars,36000L,date)
    private fun schedule(id:String="schedule",debt:FinanceCommitmentId?=null,amount:Long=1000L)=FinanceCommitmentCreate.Schedule(
        FinanceCommitmentId(id),debt,ars,amount,YearMonth.of(2027,1),FinanceScheduleRecurrence.MONTHLY,36,date)
    private fun item(schedule:FinanceCommitmentCreate.Schedule?=null,ord:Int=1,version:Long=1L,id:String="manual") : FinanceCommitmentCreate.PlanItem {
        val month=(schedule?.startPeriod ?: YearMonth.of(2027,1)).plusMonths(ord.toLong()-1)
        return FinanceCommitmentCreate.PlanItem(if(schedule==null)FinanceCommitmentId(id) else null,
            schedule?.let { FinanceCommitmentCreate.ScheduleReference(it.id,version) },schedule?.debtId,month,ord,month.atDay(15),ars,schedule?.installmentMinor?:1000L,date)
    }
    private fun create(v:FinanceCommitmentCreate,rev:Long,id:String="op-$rev",conversation:ConversationId=chat)=
        BetaFinanceCommitmentIntent(id,conversation,BetaFinanceCommitmentCommand.Create(v),rev)
    private fun change(v:FinanceCommitmentLifecycle,rev:Long,id:String="op-$rev")=
        BetaFinanceCommitmentIntent(id,chat,BetaFinanceCommitmentCommand.Lifecycle(v),rev)
    private fun open(i:BetaFinanceCommitmentIntent,rev:Long)=BetaFinanceCommitmentAction(i,BetaFinanceGesture.OPEN_REVIEW,rev)
    private fun action(i:BetaFinanceCommitmentIntent,d:BetaFinanceDisplay,g:BetaFinanceGesture,rev:Long=d.workspaceRevision)=
        BetaFinanceCommitmentAction(i,g,rev,d.context)
    private fun BetaGenesisFinanceCommitmentDev.perform(a:BetaFinanceCommitmentAction):BetaFinanceResult {
        confirmWorkspaceGestureDev(a); if(a.requiresFinance)confirmFinanceGestureDev(a); return execute(a)
    }
    private fun BetaGenesisFinanceCommitmentDev.approved(i:BetaFinanceCommitmentIntent,rev:Long):BetaFinanceDisplay {
        val p=display(perform(open(i,rev))); assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val a=display(perform(action(i,p,BetaFinanceGesture.APPROVE))); assertEquals(ConversationPlanReviewState.APPROVED,a.state); assertNull(a.receipt); return a
    }
    private fun BetaGenesisFinanceCommitmentDev.commit(i:BetaFinanceCommitmentIntent,rev:Long):BetaFinanceDisplay {
        val a=approved(i,rev); val c=display(perform(action(i,a,BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED,c.state); assertNotNull(c.receipt); assertEquals(a.context.planFingerprint,c.receipt?.planFingerprint); return c
    }
    private fun budget(id: String = "first", revision: Long = 0L, limit: Long? = 12345L,
        category: String = "food", period: String = "2027-01", conversation: ConversationId = chat) =
        BetaFinanceBudgetIntent("request:$id", conversation, FinanceBudgetChange(
            FinanceBudgetKey(java.time.YearMonth.parse(period), FinanceEntryCategory.of(category), FinanceCurrencyCode.of("ARS")),
            revision, limit, System.currentTimeMillis()))
    private fun open(i: BetaFinanceBudgetIntent, rev: Long) = BetaFinanceBudgetAction(i, BetaFinanceGesture.OPEN_REVIEW, rev)
    private fun action(i: BetaFinanceBudgetIntent, d: BetaFinanceDisplay, gesture: BetaFinanceGesture, rev: Long = d.workspaceRevision) =
        BetaFinanceBudgetAction(i, gesture, rev, d.context)
    private fun BetaGenesisFinanceBudgetDev.perform(a: BetaFinanceBudgetAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(a)
        if (a.requiresFinance) confirmFinanceGestureDev(a)
        return execute(a)
    }
    private fun BetaGenesisFinanceBudgetDev.approved(i: BetaFinanceBudgetIntent, rev: Long): BetaFinanceDisplay {
        val p = display(perform(open(i, rev)))
        assertEquals(ConversationPlanReviewState.PENDING, p.state)
        val a = display(perform(action(i, p, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, a.state); assertNull(a.receipt)
        return a
    }
    private fun BetaGenesisFinanceBudgetDev.commit(i: BetaFinanceBudgetIntent, rev: Long): BetaFinanceDisplay {
        val a = approved(i, rev)
        val c = display(perform(action(i, a, BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED, c.state); assertNotNull(c.receipt)
        assertEquals(a.context.planFingerprint, c.receipt?.planFingerprint)
        return c
    }

    private val usd=FinanceCurrencyCode.of("USD")
    private val zone=ZoneOffset.UTC
    private val scope=BetaGenesisReadScope.FINANCE_PRODUCT_READ
    private val kitchen=BetaGenesisReadScope.KITCHEN_PRODUCT_READ
    private val shopping=BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ
    private val today=LocalDate.now(zone)
    private val month=YearMonth.from(today)
    private fun query(currency:FinanceCurrencyCode=ars,category:String?="beta-dev",civil:ZoneId=zone)=
        RealityBetaFinanceProductQuery(currency,civil,month.minusMonths(1),month.plusMonths(1),
            category?.let { FinanceBudgetKey(month,FinanceEntryCategory.of(it),currency) })
    private fun <T> value(r:BetaGenesisReadResult<T>):T {
        assertTrue("Expected authorized cut: "+r::class.simpleName,r is BetaGenesisReadResult.Available<*>)
        return (r as BetaGenesisReadResult.Available<T>).value
    }
    private fun Fixture.reader()=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private fun Fixture.controller(s:ActivityScenario<FaroV5V2CoreDevActivity>):FaroV5BetaAndroidReadAuthority {
        lateinit var c:FaroV5BetaAndroidReadAuthority
        s.onActivity { c=FaroV5BetaAndroidReadAuthority.openDev(it,req,gate) }
        return c
    }
    private fun confirm(s:ActivityScenario<FaroV5V2CoreDevActivity>,c:FaroV5BetaAndroidReadAuthority,
        currency:FinanceCurrencyCode=ars,civil:ZoneId=zone) =
        s.onActivity { c.confirmFinanceProductRead(currency,civil,60_000L) }
    private fun Fixture.counts()=listOf(receiptCount(),committedCount(),entryCount(),itemCount(),scheduleCount(),debtCount(),
        count("SELECT count(*) FROM finance_budget_limit"),count("SELECT count(*) FROM reality_outbox"),
        count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
    private fun RealityBetaFinanceProductReadSnapshot.point()=dashboard.projection.days.single { it.date==dashboard.projection.today }

    @Test fun f01EmptyRootCurrencyZoneLifecycleAndIndependentScopes() {
        val f=Fixture(false);val before=f.counts()
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query()))
            scenario.onActivity {
                assertTrue(runCatching{c.confirmLocalRead(scope,60_000L)}.isFailure)
                for(s in listOf(BetaGenesisReadScope.FINANCE_LEDGER_READ,kitchen,shopping,BetaGenesisReadScope.WORKSPACE_READ))
                    c.confirmLocalRead(s,60_000L)
            }
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query()))
            scenario.onActivity { for(s in listOf(BetaGenesisReadScope.FINANCE_LEDGER_READ,kitchen,shopping,BetaGenesisReadScope.WORKSPACE_READ))c.revoke(s) }
            confirm(scenario,c)
            val empty=value(c.financeProduct(query()))
            assertEquals(ars,empty.dashboard.currency)
            assertEquals(f.req.descriptor.generationId.value,empty.dashboard.stamp.generation)
            assertEquals(0L,empty.dashboard.stamp.revision)
            assertEquals(W.Coverage.NO_DATA,empty.point().balance.coverage);assertNull(empty.point().balance.minor)
            assertNull(empty.point().free.minor)
            assertTrue(empty.calendar.items.isEmpty() && empty.calendar.schedules.isEmpty())
            assertNull(checkNotNull(empty.budget).limitMinor)
            assertNull(empty.budget?.estimatedAvailableMinor)
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query(usd)))
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query(civil=ZoneId.of("America/Argentina/Buenos_Aires"))))
            assertEquals(BetaGenesisReadResult.Denied,c.finance())
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(today.toEpochDay(),today.toEpochDay()))
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            assertEquals(BetaGenesisReadResult.Denied,c.financeProductForTest(query()) { scenario.onActivity { c.revoke(scope) } })
            confirm(scenario,c,usd);assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query()))
            assertNull(value(c.financeProduct(query(usd))).point().balance.minor)
            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query(usd)))
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query(usd)))
            confirm(scenario,c);scenario.recreate()
            assertEquals(BetaGenesisReadResult.Denied,c.financeProduct(query()))
            assertEquals(BetaGenesisReadResult.Denied,f.controller(scenario).financeProduct(query()))
        }
        assertEquals(before,f.counts())
    }

    @Test fun f02RealCurrencyHorizonBudgetZeroAndPendingCalendar() {
        val f=Fixture()
        val a=f.createAccount(account)
        // The actual beta account mutation contract admits only ARS CASH. Never manufacture USD authority.
        val beforeRejectedUsd=f.counts()
        assertTrue(runCatching { BetaFinanceAccountIntent("create:rejected-usd",chat,
            destination.copy(currency=usd),1L) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(beforeRejectedUsd,f.counts())
        val b=f.createAccount(destination,1L,a.workspaceRevision)
        val income=f.entryOwner().use { it.commit(entry("product-income",amount=8000L,financeRevision=2L),b.workspaceRevision) }
        val budgetIntent=budget("product-zero",3L,0L,"beta-dev",month.toString())
        val set=BetaGenesisFinanceBudgetDev.openAndroidDev(f.proof(),f.gate).use { o ->
            o.foregroundEnteredDev();o.commit(budgetIntent,income.workspaceRevision)
        }
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            fun observe(q:RealityBetaFinanceProductQuery=query()):RealityBetaFinanceProductReadSnapshot {
                val prior=f.counts();val original=f.ledger();val ws=f.workspaceRevision()
                confirm(scenario,c,q.currency,q.zone)
                val result=value(c.financeProduct(q))
                assertEquals(prior,f.counts());assertEquals(original,f.ledger());assertEquals(ws,f.workspaceRevision())
                assertEquals(original.revision,result.dashboard.stamp.revision)
                assertEquals(result.dashboard.stamp,result.dashboard.projection.stamp)
                assertEquals(q.currency,result.dashboard.projection.selection?.currency)
                assertEquals(q.zone,result.dashboard.zone)
                assertTrue(result.dashboard.stamp.asOfMillis<=System.currentTimeMillis())
                scenario.onActivity { c.revoke(scope) }
                return result
            }
            val complete=observe()
            assertEquals(8000L,complete.point().balance.minor)
            assertEquals(W.Coverage.COMPLETE,complete.point().balance.coverage)
            assertEquals(8000L,complete.point().free.minor)
            assertEquals(0L,checkNotNull(complete.budget).limitMinor)
            assertEquals(FinanceBudgetCoverage.READY,complete.budget?.coverage)
            assertEquals(0L,complete.budget?.estimatedAvailableMinor)
            assertNull(observe(query(category="no-budget")).budget?.limitMinor)
            val dollar=observe(query(usd))
            assertEquals(usd,dollar.dashboard.currency)
            assertEquals(W.Coverage.NO_DATA,dollar.point().balance.coverage)
            assertNull(dollar.point().balance.minor);assertNull(dollar.point().free.minor)
            assertTrue(dollar.calendar.items.isEmpty() && dollar.calendar.schedules.isEmpty() && dollar.calendar.debts.isEmpty())
            assertTrue(dollar.dashboard.activity.page().page.entries.isEmpty())
            assertNull(dollar.budget?.limitMinor)
            val schedule=FinanceCommitmentCreate.Schedule(FinanceCommitmentId("product-schedule"),null,ars,
                1000L,month.minusMonths(1),FinanceScheduleRecurrence.MONTHLY,2,System.currentTimeMillis())
            val installment=FinanceCommitmentCreate.PlanItem(null,FinanceCommitmentCreate.ScheduleReference(schedule.id,1L),
                null,month,2,today,ars,1000L,System.currentTimeMillis())
            val scheduled=f.owner().use { it.commit(create(schedule,4L,"product-schedule"),set.workspaceRevision) }
            val materialized=f.owner().use { it.commit(create(installment,5L,"product-item"),scheduled.workspaceRevision) }
            assertNotNull(materialized.receipt)
            val partial=observe()
            assertEquals(8000L,partial.point().balance.minor)
            // The earlier schedule month has no authenticated materialized item: no favorable free-capacity inference.
            assertEquals(W.Source.PARTIAL,partial.dashboard.projection.commitmentSource)
            assertEquals(W.Coverage.PARTIAL,partial.point().free.coverage);assertNull(partial.point().free.minor)
            assertEquals(schedule.id,partial.calendar.schedules.single().definition.id)
            val item=partial.calendar.items.single()
            assertEquals(schedule.id,item.schedule?.id);assertEquals(1L,item.schedule?.version)
            assertEquals(today,item.dueDate);assertEquals(1000L,item.outstandingMinor);assertTrue(item.due)
            assertEquals(FinanceCommitmentState.DUE,item.state)
            assertEquals(0L,partial.budget?.limitMinor);assertEquals(FinanceBudgetCoverage.PARTIAL,partial.budget?.coverage)
            assertNull(partial.budget?.estimatedAvailableMinor)
            assertEquals(6L,f.receiptCount());assertEquals(6L,f.committedCount());assertEquals(1L,f.entryCount())
            assertEquals(0L,f.paymentCount())
            assertTrue(listOf(a,b,income,set,scheduled,materialized).map{it.receipt}.toSet().size==6)
        }
    }

    @Test fun f03ForeignStampQueryRevocationExpiryAndTamper() {
        val f=Fixture(false);val g=Fixture(false)
        f.reader().use { a ->
            a.confirmFinanceProductReadDev(ars,zone,60_000L)
            val cut=value(a.financeProductCut(query()))
            assertEquals(Unit,value(a.validateFinanceProduct(cut)))
            f.reader().use { b ->
                b.confirmFinanceProductReadDev(ars,zone,60_000L)
                assertEquals(BetaGenesisReadResult.Denied,b.validateFinanceProduct(cut))
            }
            g.reader().use { b ->
                b.confirmFinanceProductReadDev(ars,zone,60_000L)
                assertEquals(BetaGenesisReadResult.Denied,b.validateFinanceProduct(cut))
            }
            a.confirmFinanceProductReadDev(usd,zone,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,a.validateFinanceProduct(cut))
            a.confirmFinanceProductReadDev(ars,zone,60_000L)
            val revoked=a.financeProductCutForTest(query()) { edge ->
                if(edge==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY)a.revokeDev(scope)
            }
            assertEquals(BetaGenesisReadResult.Denied,revoked)
            a.confirmFinanceProductReadDev(ars,zone,1L);Thread.sleep(20)
            assertEquals(BetaGenesisReadResult.Denied,a.financeProductCut(query()))
            a.confirmFinanceProductReadDev(ars,zone,60_000L)
            val fresh=value(a.financeProductCut(query()))
            val phase=f.identity.anchor.resolve(BetaGenesisMaterialAdmission.RECORD)
            Files.move(phase,phase.resolveSibling("removed-finance-product-phase"))
            assertEquals(BetaGenesisReadResult.Unavailable,a.validateFinanceProduct(fresh))
            assertEquals(BetaGenesisReadResult.Denied,a.financeProductCut(query()))
        }
    }
}
