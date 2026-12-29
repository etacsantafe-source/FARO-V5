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
class FaroV5PrivateAlphaCommitmentsApi35Test {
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
        val tag="alpha-f2a-test-label-"+UUID.randomUUID().toString()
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
    private val month:YearMonth get()=YearMonth.now().plusMonths(1)
    private val due:LocalDate get()=month.atDay(15)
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
    private fun selectItem(id:FinanceCommitmentId) = native<Spinner>("alpha-plan-selection"){ s ->
        val pos=(0 until s.count).single { s.getItemAtPosition(it).toString().startsWith(id.value+" ·") }; s.setSelection(pos)
    }
    private fun assertClose(expected:Long) {
        val cut=product();val close=checkNotNull(cut.monthClose)
        assertEquals(month,close.period);assertEquals(W08BalanceProjection.Coverage.COMPLETE,close.coverage)
        assertEquals(expected,checkNotNull(close.valueMinor))
        awaitText("alpha-plan-forecast",java.math.BigDecimal.valueOf(expected,2).toPlainString())
    }
    @Test fun a01PrerequisiteAndScheduleCreateEdit() {
        openFinance();tapLabel("Ver cuentas");createAccount("Cuenta bancaria","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        set("alpha-schedule-amount","100");choose("alpha-schedule-recurrence",1);set("alpha-schedule-count","3")
        save("alpha-schedule-create","Crear calendario")
        val a=product().calendar.schedules.single()
        assertEquals(10000L,a.definition.installmentMinor);assertEquals(month,a.definition.startPeriod);assertEquals(1L,a.version);assertTrue(a.active)
        set("alpha-schedule-amount","120");save("alpha-schedule-update","Modificar calendario")
        val b=product().calendar.schedules.single()
        assertEquals(a.definition.id,b.definition.id);assertEquals(12000L,b.definition.installmentMinor);assertEquals(2L,b.version)
        assertEquals(100000L,ledger().ledgerMinor(ledger().accounts.single().accountId))
    }
    @Test fun a02ScheduleLifecycleAndCancelledPlan() {
        openPlan()
        save("alpha-schedule-active","Pausar")
        val paused=product().calendar.schedules.single();assertFalse(paused.active);assertEquals(3L,paused.version)
        save("alpha-schedule-active","Reactivar")
        val active=product().calendar.schedules.single();assertTrue(active.active);assertEquals(4L,active.version)
        save("alpha-schedule-retire","Retirar calendario")
        assertTrue(product().calendar.schedules.isEmpty())
        set("alpha-plan-due",due.toString());set("alpha-plan-amount","50");save("alpha-plan-create","Crear vencimiento")
        val item=product().calendar.items.single();assertEquals(5000L,item.expectedMinor);assertEquals(due,item.dueDate)
        selectItem(item.id);save("alpha-plan-cancel","Cancelar vencimiento")
        assertEquals(FinanceCommitmentState.CANCELLED,product().calendar.items.single().state)
        assertClose(100000L)
    }
    @Test fun a03PartialAndFullPaymentWithoutDoubleCounting() {
        openPlan()
        set("alpha-plan-due",due.toString());set("alpha-plan-amount","200");save("alpha-plan-create","Crear vencimiento")
        val item=product().calendar.items.single{it.expectedMinor==20000L}
        assertEquals(20000L,item.outstandingMinor);assertClose(80000L)
        fun pay(amount:String,concept:String) {
            selectItem(item.id);chooseName("alpha-plan-payment-account","Cuenta bancaria")
            set("alpha-plan-payment-amount",amount);set("alpha-plan-payment-date",LocalDate.now().toString())
            set("alpha-plan-payment-concept",concept);set("alpha-plan-payment-category","Servicios")
            save("alpha-plan-pay","Pago local")
        }
        pay("80","Primer pago")
        val partial=product().calendar.items.single{it.id==item.id}
        assertEquals(8000L,partial.paidMinor);assertEquals(12000L,partial.outstandingMinor)
        assertEquals(FinanceCommitmentState.PARTIAL,partial.state)
        val afterPartial=ledger();assertEquals(92000L,afterPartial.ledgerMinor(afterPartial.accounts.single().accountId));assertClose(80000L)
        pay("120","Segundo pago")
        val paid=product().calendar.items.single{it.id==item.id}
        assertEquals(20000L,paid.paidMinor);assertEquals(0L,paid.outstandingMinor);assertEquals(FinanceCommitmentState.PAID_CONFIRMED,paid.state)
        assertClose(80000L)
        val identity=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256
        ctx.cacheDir.resolve("f2a-test-restart").writeText(identity+"\n"+android.os.Process.myPid())
    }
    private fun assertFinal() {
        val snap=ledger();val account=snap.accounts.single()
        assertEquals(100000L,account.openingBalanceMinor);assertEquals(80000L,snap.ledgerMinor(account.accountId))
        assertEquals(11L,snap.revision);assertEquals(2,snap.entries.size)
        assertTrue(snap.entries.all { it.kind==FinanceEntryKind.EXPENSE && it.provenanceLabel=="alpha-local-manual" })
        val cut=product();assertTrue(cut.calendar.schedules.isEmpty())
        assertEquals(setOf(FinanceCommitmentState.CANCELLED,FinanceCommitmentState.PAID_CONFIRMED),cut.calendar.items.map{it.state}.toSet())
        assertEquals(80000L,checkNotNull(cut.monthClose?.valueMinor))
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                fun count(sql:String)=db.rawQuery(sql,null).use { cur -> assertTrue(cur.moveToFirst());cur.getLong(0) }
                assertEquals(11L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment"))
            }
        }
    }
    @Test fun a04ColdRestartAndAuthorityNegatives() {
        openPlan();assertFinal();assertClose(80000L)
        val prior=ctx.cacheDir.resolve("f2a-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            val q=RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),month,month,includeMonthClose=true)
            assertTrue(runCatching{owner.financeProduct(q)}.isFailure)
        }
        val item=product().calendar.items.single{it.state==FinanceCommitmentState.PAID_CONFIRMED}
        val snap=ledger();val w=workspace()
        val command=BetaFinanceCommitmentCommand.Lifecycle(FinanceCommitmentLifecycle.Cancel(item.id,System.currentTimeMillis()))
        val action=BetaFinanceCommitmentAction(BetaFinanceCommitmentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,command,snap.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,w)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.confirm(action);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            val stale=action.copy(intent=action.intent.copy(expectedFinanceRevision=0L))
            owner.confirm(stale);assertEquals(BetaFinanceResult.Denied,owner.execute(stale))
            val expense=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),snap.accounts.single().accountId,100L,FinanceEntryKind.EXPENSE,
                FinanceEntryConcept.of("Pago duplicado"),FinanceEntryCategory.of("Servicios"),System.currentTimeMillis()-1000,System.currentTimeMillis(),"alpha-local-manual")
            val payment=BetaFinanceCommitmentPaymentCommand(FinanceOperations.PLAN_ITEM_EXECUTE,FinanceCommitmentPayment(item.id,null,FinanceCurrencyCode.of("ARS"),item.paidMinor,expense))
            val duplicate=BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,payment,snap.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,w)
            owner.confirm(duplicate);assertEquals(BetaFinanceResult.Denied,owner.execute(duplicate))
        }
        assertFinal()
    }
}
