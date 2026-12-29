@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.time.YearMonth
import java.time.LocalDate
import java.time.ZoneId
import ar.com.faro.v5.store.reality.*

@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaDebtApi35Test {
    @get:Rule val rule=createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get()=InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get()=instr.targetContext
    private val gate get()=FaroV5PrivateAlphaFinanceRoot.materialGate
    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes)
        if(this@nodes is ViewGroup) for(i in 0 until childCount) yieldAll(getChildAt(i).nodes())
    }
    private fun <T:View> native(tag:String, block:(T)->Unit) {
        rule.waitUntil(90_000) {
            var shown=false
            rule.activityRule.scenario.onActivity { shown=it.window.decorView.findViewWithTag<View>(tag)?.isShown==true }
            shown
        }
        rule.activityRule.scenario.onActivity {
            @Suppress("UNCHECKED_CAST") val v=checkNotNull(it.window.decorView.findViewWithTag<View>(tag)) as T
            block(v)
        }
    }
    private fun tap(tag:String) {
        native<View>(tag) { v -> assertTrue(tag,v.isEnabled); v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true) }
        rule.waitForIdle()
        var x=0f; var y=0f
        rule.waitUntil(15_000) {
            var seen=false
            rule.activityRule.scenario.onActivity { a ->
                val v=a.window.decorView.findViewWithTag<View>(tag)
                if(v!=null && v.isShown && v.isEnabled && a.hasWindowFocus()) {
                    val rect=Rect()
                    if(v.getLocalVisibleRect(rect) && rect.width()>10 && rect.height()>10) {
                        val location=IntArray(2); v.getLocationOnScreen(location)
                        x=location[0]+rect.exactCenterX(); y=location[1]+rect.exactCenterY(); seen=true
                    }
                }
            };seen
        }
        val t=SystemClock.uptimeMillis()
        MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0).also { instr.sendPointerSync(it); it.recycle() }
        MotionEvent.obtain(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0).also { instr.sendPointerSync(it); it.recycle() }
        rule.waitForIdle()
    }
    private fun tapLabel(label:String) {
        val tag="alpha-f3a-test-label-"+UUID.randomUUID().toString()
        rule.activityRule.scenario.onActivity { a ->
            val v=a.window.decorView.nodes().filterIsInstance<Button>().first { it.isShown && it.text.toString()==label }
            v.tag=tag
        }
        tap(tag)
    }
    private fun set(tag:String,value:String)=native<EditText>(tag){it.setText(value)}
    private fun choose(tag:String,position:Int)=native<Spinner>(tag){it.setSelection(position)}
    private fun chooseName(tag:String,name:String)=native<Spinner>(tag){ s ->
        val pos=(0 until s.count).single { s.getItemAtPosition(it).toString()==name }; s.setSelection(pos)
    }
    private fun awaitText(tag:String,part:String) {
        var observed: String? = null
        try {
            rule.waitUntil(150_000) {
                rule.activityRule.scenario.onActivity { a ->
                    observed=a.window.decorView.findViewWithTag<TextView>(tag)?.text?.toString()
                }
                check(observed?.startsWith("Operación no disponible") != true) { "FARO Finance reported unavailable at $tag" }
                observed?.contains(part)==true
            }
        } catch (failure: Exception) {
            // All strings in this test are synthetic; record the actual UI condition before teardown.
            throw AssertionError("Expected $part at $tag; observed=$observed", failure)
        }
    }
    private fun openFinance() {
        val nav=hasTestTag("d14-nav-FINANZAS")
        rule.waitUntil(60_000){runCatching{rule.onAllNodes(nav).fetchSemanticsNodes().size==1}.getOrDefault(false)}
        rule.onNode(nav).performTouchInput{click(center)}; rule.waitForIdle()
        tap("alpha-finance-activate")
        awaitText("alpha-finance-home-status","Saldos locales actualizados")
    }
    private fun createAccount(name:String,initial:String,kind:Int) {
        set("alpha-account-name",name);set("alpha-account-opening",initial);choose("alpha-account-nature",kind)
        tap("alpha-account-review"); awaitText("alpha-account-pending-text",name)
        tap("alpha-account-pending-confirm"); awaitText("alpha-account-status","Registro guardado")
    }
    private val due:LocalDate get()=LocalDate.now().plusDays(5)
    private val month:YearMonth get()=YearMonth.from(due)
    private fun selectFinance() {
        val nav=hasTestTag("d14-nav-FINANZAS")
        rule.waitUntil(60_000){runCatching{rule.onAllNodes(nav).fetchSemanticsNodes().size==1}.getOrDefault(false)}
        rule.onNode(nav).performTouchInput{click(center)}; rule.waitForIdle()
    }
    private fun consultPlan() {
        set("alpha-plan-month",month.toString())
        tap("alpha-plan-consult");awaitText("alpha-plan-status","Calendario local actualizado")
    }
    private fun openPlan() { selectFinance();tapLabel("Plan");consultPlan() }
    private fun save(tag:String,preview:String) {
        tap(tag);awaitText("alpha-plan-pending-text",preview)
        tap("alpha-plan-pending-confirm");awaitText("alpha-plan-status","Registro guardado")
    }
    private fun product():RealityBetaFinanceProductReadSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            (owner.financeProduct(RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),month,month,includeMonthClose=true))
                as BetaGenesisReadResult.Available<RealityBetaFinanceProductReadSnapshot>).value
        }
    }
    private fun ledger():FinanceSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner -> owner.foregroundEntered();owner.confirm()
            (owner.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
    }
    private fun workspace():Long {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner -> owner.foregroundEntered();owner.confirm()
            (owner.financeWorkspace() as BetaGenesisReadResult.Available<ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot>).value.revision
        }
    }
    private fun selectTitle(tag:String,title:String)=native<Spinner>(tag){ s ->
        val pos=(0 until s.count).single{ s.getItemAtPosition(it).toString().startsWith(title+" ·") };s.setSelection(pos)
    }
    private fun assertAmounts(base:Long,close:Long,free:Long) {
        val cut=product();val point=checkNotNull(cut.monthClose)
        assertEquals(month,point.period);assertEquals(W08BalanceProjection.Coverage.COMPLETE,point.coverage)
        assertEquals(close,checkNotNull(point.valueMinor))
        val today=cut.dashboard.projection.days.single { it.date==cut.dashboard.projection.today }
        assertEquals(base,checkNotNull(today.balance.minor));assertEquals(free,checkNotNull(today.free.minor))
        awaitText("alpha-plan-forecast",java.math.BigDecimal.valueOf(close,2).toPlainString())
    }
    @Test fun a01DeclareDebtWithoutCashMovement() {
        openFinance();tapLabel("Ver cuentas");createAccount("Banco","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        set("alpha-debt-title","Préstamo familiar");set("alpha-debt-creditor","Acreedor de prueba")
        set("alpha-debt-principal","600");save("alpha-debt-create","Préstamo familiar")
        val d=product().calendar.debts.single()
        assertEquals("Préstamo familiar",d.title);assertEquals("Acreedor de prueba",d.creditor)
        assertEquals(60000L,d.principalMinor);assertTrue(d.id.value.startsWith("alpha-debt-"))
        val snap=ledger();assertEquals(2L,snap.revision);assertTrue(snap.entries.isEmpty())
        assertEquals(100000L,snap.ledgerMinor(snap.accounts.single().accountId))
        assertAmounts(100000L,100000L,100000L)
        val payload=FinanceCommitmentCreatePayload.payload(d)
        assertEquals("finance.debt.create.v1",payload.formatId)
        assertEquals(d,FinanceCommitmentCreatePayload.decode(FinanceOperations.DEBT_CREATE,payload))
        assertTrue(runCatching { FinanceCommitmentCreate.Schedule(FinanceCommitmentId("alpha-schedule-invalid"),
            d.id,FinanceCurrencyCode.of("ARS"),100L,month,FinanceScheduleRecurrence.MONTHLY,2,
            System.currentTimeMillis(),"Invalid income debt",FinanceEntryKind.INCOME) }.isFailure)
        assertTrue(runCatching { BetaFinanceCommitmentCommand.Create(d.copy(currency=FinanceCurrencyCode.of("USD"))) }.isFailure)
    }
    private fun denyForeignDebt(snap:FinanceSnapshot) {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val bad=FinanceCommitmentCreate.Schedule(FinanceCommitmentId("alpha-schedule-"+UUID.randomUUID()),
            FinanceCommitmentId("alpha-debt-missing"),FinanceCurrencyCode.of("ARS"),30000L,month,
            FinanceScheduleRecurrence.MONTHLY,2,System.currentTimeMillis(),"Cuota ajena",FinanceEntryKind.EXPENSE)
        val command=BetaFinanceCommitmentCommand.Create(bad)
        val action=BetaFinanceCommitmentAction(BetaFinanceCommitmentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
            command,snap.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
        }
        assertEquals(snap,ledger())
    }
    @Test fun a02LinkedScheduleAndPartialPayment() {
        openPlan();denyForeignDebt(ledger())
        selectTitle("alpha-debt-selection","Préstamo familiar")
        set("alpha-schedule-title","Cuota préstamo");choose("alpha-schedule-direction",0)
        set("alpha-schedule-amount","300");choose("alpha-schedule-recurrence",1);set("alpha-schedule-count","2")
        save("alpha-schedule-create","Cuota préstamo")
        val cut=product();val debt=cut.calendar.debts.single()
        val schedule=cut.calendar.schedules.single().definition
        assertEquals(debt.id,schedule.debtId);assertEquals(2,checkNotNull(schedule.totalCount))
        selectTitle("alpha-schedule-selection","Cuota préstamo");set("alpha-plan-due",due.toString())
        save("alpha-plan-materialize","Cuota préstamo")
        val item=product().calendar.items.single()
        assertEquals(debt.id,item.debtId);assertEquals(schedule.id,item.schedule?.id)
        assertEquals(due,item.dueDate);assertEquals(30000L,item.outstandingMinor)
        assertAmounts(100000L,70000L,70000L)
        pay("100")
        val partial=product().calendar.items.single()
        assertEquals(FinanceCommitmentState.PARTIAL,partial.state)
        assertEquals(10000L,partial.paidMinor);assertEquals(20000L,partial.outstandingMinor)
        assertAmounts(90000L,70000L,70000L)
    }
    private fun pay(amount:String) {
        selectTitle("alpha-plan-selection","Cuota préstamo");chooseName("alpha-plan-payment-account","Banco")
        set("alpha-plan-payment-amount",amount);set("alpha-plan-payment-date",LocalDate.now().toString())
        set("alpha-plan-payment-concept","Cuota préstamo");set("alpha-plan-payment-category","Deuda")
        save("alpha-plan-pay","Pago local")
    }
    private fun attempt(item:FinanceCalendarItem,snap:FinanceSnapshot,amount:Long,previous:Long,revision:Long,
        op:OperationId=FinanceOperations.DEBT_PAYMENT_RECORD):BetaFinanceCommitmentPaymentAction {
        val expense=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),snap.accounts.single().accountId,
            amount,FinanceEntryKind.EXPENSE,FinanceEntryConcept.of("Prueba rechazada"),FinanceEntryCategory.of("Prueba"),
            System.currentTimeMillis()-1000,System.currentTimeMillis(),"alpha-local-manual")
        val cmd=BetaFinanceCommitmentPaymentCommand(op,FinanceCommitmentPayment(item.id,item.debtId,FinanceCurrencyCode.of("ARS"),previous,expense))
        return BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(UUID.randomUUID().toString(),
            ALPHA_FINANCE_WORKSPACE,cmd,revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
    }
    @Test fun a03CompleteDebtPaymentAndNegatives() {
        openPlan()
        val snap=ledger();val item=product().calendar.items.single()
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val over=attempt(item,snap,20001L,item.paidMinor,snap.revision)
        val stalePaid=attempt(item,snap,100L,0L,snap.revision)
        val wrong=attempt(item,snap,100L,item.paidMinor,snap.revision,FinanceOperations.PLAN_ITEM_EXECUTE)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            owner.confirm(over);assertEquals(BetaFinanceResult.Denied,owner.execute(over))
            owner.confirm(stalePaid);assertEquals(BetaFinanceResult.Denied,owner.execute(stalePaid))
            assertTrue(runCatching{owner.confirm(wrong)}.isFailure)
            assertEquals(BetaFinanceResult.Denied,owner.execute(wrong))
        }
        assertEquals(snap,ledger())
        pay("200")
        val full=product().calendar.items.single()
        assertEquals(FinanceCommitmentState.PAID_CONFIRMED,full.state)
        assertEquals(30000L,full.paidMinor);assertEquals(0L,full.outstandingMinor)
        assertAmounts(70000L,70000L,70000L)
        ctx.cacheDir.resolve("f3a-test-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    private fun assertFinal() {
        val snap=ledger();assertEquals(6L,snap.revision);assertEquals(2,snap.entries.size)
        assertEquals(70000L,snap.ledgerMinor(snap.accounts.single().accountId))
        assertTrue(snap.entries.all{it.kind==FinanceEntryKind.EXPENSE})
        val cut=product();val debt=cut.calendar.debts.single();val schedule=cut.calendar.schedules.single().definition
        val item=cut.calendar.items.single()
        assertEquals("Préstamo familiar",debt.title);assertEquals("Acreedor de prueba",debt.creditor);assertEquals(60000L,debt.principalMinor)
        assertEquals(debt.id,schedule.debtId);assertEquals(debt.id,item.debtId);assertEquals(schedule.id,item.schedule?.id)
        assertEquals("Cuota préstamo",item.title);assertEquals(FinanceCommitmentState.PAID_CONFIRMED,item.state)
        assertEquals(2,checkNotNull(schedule.totalCount));assertEquals(70000L,checkNotNull(cut.monthClose?.valueMinor))
        val nextMonth=month.plusMonths(1)
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            val next=(owner.financeProduct(RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),nextMonth,nextMonth,includeMonthClose=true))
                as BetaGenesisReadResult.Available<RealityBetaFinanceProductReadSnapshot>).value
            assertEquals(40000L,checkNotNull(next.monthClose?.valueMinor))
        }
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                fun count(sql:String)=db.rawQuery(sql,null).use { cur -> assertTrue(cur.moveToFirst());cur.getLong(0) }
                assertEquals(16L,count("PRAGMA user_version"))
                assertEquals(6L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(1L,count("SELECT count(*) FROM finance_debt"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment a JOIN finance_plan_item p ON p.plan_item_id=a.plan_item_id WHERE p.debt_id IS NOT NULL"))
            }
        }
    }
    @Test fun a04ColdRestartAndDuplicateDenied() {
        openPlan();assertFinal();assertAmounts(70000L,70000L,70000L)
        val prior=ctx.cacheDir.resolve("f3a-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val item=product().calendar.items.single();val snap=ledger()
        val action=attempt(item,snap,100L,item.paidMinor,snap.revision)
        val stale=attempt(item,snap,100L,item.paidMinor,0L)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.confirm(action);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.confirm(stale);assertEquals(BetaFinanceResult.Denied,owner.execute(stale))
        }
        assertFinal()
    }
}
