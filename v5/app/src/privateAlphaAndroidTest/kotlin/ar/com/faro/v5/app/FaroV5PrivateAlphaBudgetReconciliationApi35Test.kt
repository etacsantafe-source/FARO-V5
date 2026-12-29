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
class FaroV5PrivateAlphaBudgetReconciliationApi35Test {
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
        var last="not inspected"
        try {
            rule.waitUntil(15_000) {
                var seen=false
                rule.activityRule.scenario.onActivity { a ->
                    val v=a.window.decorView.findViewWithTag<View>(tag)
                    if(v!=null) {
                        val rect=Rect();val visible=v.getLocalVisibleRect(rect)
                        val loc=IntArray(2);v.getLocationOnScreen(loc)
                        last="tag=$tag focus=${a.hasWindowFocus()} shown=${v.isShown} enabled=${v.isEnabled} size=${v.width}x${v.height} visible=$visible rect=$rect screen=${loc.contentToString()}"
                        if(v.isShown && v.isEnabled && a.hasWindowFocus() && visible && rect.width()>10 && rect.height()>10) {
                            x=loc[0]+rect.exactCenterX();y=loc[1]+rect.exactCenterY();seen=true
                        } else if(v.isShown && v.isEnabled && v.width>10 && v.height>10 &&
                            (!visible || rect.width()<=10 || rect.height()<=10)) {
                            // Layout/scroll may not have settled at the first request. Repeat only
                            // before dispatch; require the actual visible rectangle and real focus.
                            v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true)
                        }
                    } else last="tag=$tag absent focus=${a.hasWindowFocus()}"
                };seen
            }
        } catch(failure:Exception) {
            android.util.Log.e("FAROAlphaFinanceTest","Pre-dispatch unavailable: $last")
            throw AssertionError("Pre-dispatch unavailable: $last",failure)
        }
        android.util.Log.i("FAROAlphaFinanceTest","Dispatch ready: $last")
        val t=SystemClock.uptimeMillis()
        MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0).also { instr.sendPointerSync(it); it.recycle() }
        MotionEvent.obtain(t,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0).also { instr.sendPointerSync(it); it.recycle() }
        rule.waitForIdle()
    }
    private fun tapLabel(label:String) {
        val tag="alpha-f4a-test-label-"+UUID.randomUUID().toString()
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
        var idle = false
        // The controller keeps its previous status while busy; a text match alone
        // must never authorize a direct material read before the worker closes.
        val idleTag = when(tag) {
            "alpha-plan-status", "alpha-reconciliation-status", "alpha-budget-result" -> "alpha-plan-consult"
            "alpha-plan-pending-text" -> "alpha-plan-pending-confirm"
            "alpha-account-pending-text" -> "alpha-account-pending-confirm"
            "alpha-entry-pending-text" -> "alpha-entry-pending-confirm"
            "alpha-account-status" -> "alpha-account-review"
            "alpha-entry-status" -> "alpha-entry-review"
            else -> null
        }
        try {
            rule.waitUntil(150_000) {
                rule.activityRule.scenario.onActivity { a ->
                    observed=a.window.decorView.findViewWithTag<TextView>(tag)?.text?.toString()
                    idle=idleTag==null || a.window.decorView.findViewWithTag<View>(idleTag)?.let { it.isShown && it.isEnabled }==true
                }
                check(observed?.startsWith("Operación no disponible") != true) { "FARO Finance reported unavailable at $tag" }
                idle && observed?.contains(part)==true
            }
        } catch (failure: Exception) {
            // All strings in this test are synthetic; record the actual UI condition before teardown.
            throw AssertionError("Expected $part at $tag; observed=$observed idle=$idle idleTag=$idleTag", failure)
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
    private val due:LocalDate get()=LocalDate.now()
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
    private fun product(period:YearMonth=month,category:String="Alimentos"):RealityBetaFinanceProductReadSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            (owner.financeProduct(RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),period,period,FinanceBudgetKey(period,FinanceEntryCategory.of(category),FinanceCurrencyCode.of("ARS")),includeMonthClose=true))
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

    private fun budgetRead(period:YearMonth=month) {
        set("alpha-plan-month",period.toString());set("alpha-budget-category","Alimentos")
        tap("alpha-budget-read");awaitText("alpha-plan-status","Calendario local actualizado")
        awaitText("alpha-budget-result","$period · Alimentos · límite")
    }
    private fun budgetSet(value:String) {
        set("alpha-budget-limit",value);save("alpha-budget-set","Fijar presupuesto")
    }
    private fun expense() {
        tapLabel("Cargar movimiento");choose("alpha-entry-kind",1)
        chooseName("alpha-entry-from","Banco");set("alpha-entry-amount","100")
        set("alpha-entry-date",LocalDate.now().toString());set("alpha-entry-concept","Leche")
        set("alpha-entry-category","Alimentos");tap("alpha-entry-review")
        awaitText("alpha-entry-pending-text","Leche")
        tap("alpha-entry-pending-confirm");awaitText("alpha-entry-status","Registro guardado")
    }
    @Test fun a01BudgetAndActual() {
        openFinance();tapLabel("Ver cuentas");createAccount("Banco","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        budgetRead();assertNull(product().budget!!.limitMinor)
        budgetSet("500");val before=ledger()
        assertEquals(2L,before.revision);assertTrue(before.entries.isEmpty())
        val setBudget=checkNotNull(product().budget)
        assertEquals(50000L,checkNotNull(setBudget.limitMinor))
        assertEquals(50000L,checkNotNull(setBudget.estimatedAvailableMinor))
        // Navigate through the actual Finance home, not a synthetic review fixture.
        tapLabel("Volver a Finanzas");expense()
        tapLabel("Volver a Finanzas");tapLabel("Plan");consultPlan();budgetRead()
        val b=checkNotNull(product().budget)
        assertEquals(50000L,checkNotNull(b.limitMinor));assertEquals(10000L,checkNotNull(b.actualSpentMinor))
        assertEquals(40000L,checkNotNull(b.estimatedAvailableMinor))
        val snap=ledger();assertEquals(3L,snap.revision);assertEquals(90000L,snap.ledgerMinor(snap.accounts.single().accountId))
        assertEquals(listOf(snap.entries.single().entryId),product().reconciliation!!.unlinkedActual.map{it.entryId})
        assertEquals(snap,ledger())
    }
    private fun createPlan(title:String,kind:Int,amount:String) {
        set("alpha-plan-title",title);choose("alpha-plan-direction",kind)
        set("alpha-plan-amount",amount);set("alpha-plan-due",due.toString())
        save("alpha-plan-create",title)
    }
    private fun pay(title:String,amount:String,category:String) {
        selectTitle("alpha-plan-selection",title);chooseName("alpha-plan-payment-account","Banco")
        set("alpha-plan-payment-amount",amount);set("alpha-plan-payment-date",LocalDate.now().toString())
        set("alpha-plan-payment-concept",title);set("alpha-plan-payment-category",category)
        save("alpha-plan-pay",if(title=="Sueldo")"Cobro local" else "Pago local")
    }
    @Test fun a02ReconcileExpectedAndActual() {
        openPlan();budgetRead()
        createPlan("Supermercado",0,"200");createPlan("Sueldo",1,"200")
        val b=product().budget!!
        assertEquals(20000L,checkNotNull(b.uncategorizedCommitmentsMinor));assertNull(b.estimatedAvailableMinor)
        pay("Supermercado","50","Alimentos");pay("Sueldo","200","Ingreso")
        val cut=product();val recon=checkNotNull(cut.reconciliation);assertTrue(recon.complete)
        val spending=recon.rows.single{it.title=="Supermercado"};val salary=recon.rows.single{it.title=="Sueldo"}
        assertEquals(5000L,spending.confirmedMinor);assertEquals(15000L,spending.outstandingMinor)
        assertEquals(20000L,salary.confirmedMinor);assertEquals(0L,salary.outstandingMinor)
        val snap=ledger();assertEquals(7L,snap.revision);assertEquals(105000L,snap.ledgerMinor(snap.accounts.single().accountId))
        assertEquals(snap.entries.single{it.concept.value=="Supermercado"}.entryId,spending.linkedEntryIds.single())
        assertEquals(snap.entries.single{it.concept.value=="Sueldo"}.entryId,salary.linkedEntryIds.single())
        assertEquals("Leche",recon.unlinkedActual.single().concept.value)
        assertEquals(15000L,checkNotNull(cut.budget!!.uncategorizedCommitmentsMinor))
        assertEquals(15000L,checkNotNull(cut.budget!!.actualSpentMinor));assertNull(cut.budget!!.estimatedAvailableMinor)
        awaitText("alpha-reconciliation-status","2 previsiones")
    }
    @Test fun a03ZeroClearAndFutureMonth() {
        openPlan();budgetRead()
        val before=ledger();budgetSet("0");assertEquals(0L,checkNotNull(product().budget!!.limitMinor))
        save("alpha-budget-clear","Quitar presupuesto");assertNull(product().budget!!.limitMinor)
        assertEquals(before.entries,ledger().entries);assertEquals(before.revision+2,ledger().revision)
        val future=month.plusMonths(3)
        budgetRead(future);budgetSet("500")
        set("alpha-schedule-title","Alquiler futuro");choose("alpha-schedule-direction",0)
        set("alpha-schedule-amount","120");choose("alpha-schedule-recurrence",0)
        save("alpha-schedule-create","Alquiler futuro")
        val cut=product(future);assertEquals(50000L,checkNotNull(cut.budget!!.limitMinor))
        assertEquals(0L,checkNotNull(cut.budget!!.actualSpentMinor));assertEquals(12000L,checkNotNull(cut.budget!!.uncategorizedCommitmentsMinor))
        assertTrue(cut.reconciliation!!.rows.single().let{!it.materialized && it.outstandingMinor==12000L})
        ctx.cacheDir.resolve("f4a-test-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    @Test fun a04ColdRestartAndDenied() {
        openPlan();budgetRead()
        val prior=ctx.cacheDir.resolve("f4a-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val snap=ledger();assertEquals(11L,snap.revision);assertEquals(3,snap.entries.size)
        assertEquals(105000L,snap.ledgerMinor(snap.accounts.single().accountId))
        val current=product()
        assertNull(current.budget!!.limitMinor);assertEquals(2,current.reconciliation!!.rows.size)
        assertEquals(50000L,checkNotNull(product(month.plusMonths(3)).budget!!.limitMinor))
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val key=FinanceBudgetKey(month,FinanceEntryCategory.of("Alimentos"),FinanceCurrencyCode.of("ARS"))
        fun attempt(revision:Long,limit:Long?,lane:BetaFinanceInputLane=BetaFinanceInputLane.ALPHA_MANUAL)=
            BetaFinanceBudgetAction(BetaFinanceBudgetIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
                FinanceBudgetChange(key,revision,limit,System.currentTimeMillis()),lane),
                BetaFinanceGesture.OPEN_REVIEW,workspace())
        val clearMissing=attempt(snap.revision,null)
        val stale=attempt(0L,500L)
        val valid=attempt(snap.revision,500L)
        val foreign=attempt(snap.revision,500L,BetaFinanceInputLane.DEV_SYNTHETIC)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(valid))
            owner.confirm(valid);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(valid))
            owner.foregroundEntered();owner.confirm(clearMissing);assertEquals(BetaFinanceResult.Denied,owner.execute(clearMissing))
            owner.confirm(stale);assertEquals(BetaFinanceResult.Denied,owner.execute(stale))
            assertTrue(runCatching{owner.confirm(foreign)}.isFailure)
        }
        assertEquals(snap,ledger())
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                fun count(sql:String)=db.rawQuery(sql,null).use { cur -> assertTrue(cur.moveToFirst());cur.getLong(0) }
                assertEquals(16L,count("PRAGMA user_version"))
                assertEquals(11L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(1L,count("SELECT count(*) FROM finance_budget_limit"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment"))
            }
        }
    }
}
