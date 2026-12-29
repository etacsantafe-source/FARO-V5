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
class FaroV5PrivateAlphaCreditApi35Test {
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
        val tag="alpha-f5a-test-label-"+UUID.randomUUID().toString()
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
            "alpha-plan-status", "alpha-reconciliation-status", "alpha-budget-result", "alpha-protection-result" -> "alpha-plan-consult"
            "alpha-plan-pending-text" -> "alpha-plan-pending-confirm"
            "alpha-account-pending-text" -> "alpha-account-pending-confirm"
            "alpha-entry-pending-text" -> "alpha-entry-pending-confirm"
            "alpha-account-status" -> "alpha-account-review"
            "alpha-entry-status" -> "alpha-entry-review"
            else -> null
        }
        try {
            rule.waitUntil(240_000) {
                rule.activityRule.scenario.onActivity { a ->
                    observed=a.window.decorView.findViewWithTag<TextView>(tag)?.text?.toString()
                    idle=idleTag==null || a.window.decorView.findViewWithTag<View>(idleTag)?.let { it.isShown && it.isEnabled }==true
                }
                if (idle && tag.endsWith("-status")) {
                    val terminal = listOf("Operación no disponible", "Resultado pendiente", "Review no aprobado", "No se pudo crear el Review")
                    check(terminal.none { observed?.startsWith(it) == true }) { "FARO Finance stopped at $tag: $observed" }
                }
                idle && observed?.contains(part)==true
            }
        } catch (failure: Throwable) {
            android.util.Log.e("FAROAlphaFinanceTest", "Expected $part at $tag; observed=$observed idle=$idle idleTag=$idleTag")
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
    private fun product(period:YearMonth=month):RealityBetaFinanceProductReadSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            (owner.financeProduct(RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),period,period,includeMonthClose=true))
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

    private fun credit():FinanceCreditObservation=checkNotNull(product().credit)
    private fun lineCommand(rev:Long,id:String="alpha-credit-line-"+UUID.randomUUID(),title:String="Otra",amount:Long=10000)=
        FinanceCreditCommand(FinanceOperations.CREDIT_LINE_CREATE,"alpha-credit-event-"+UUID.randomUUID(),
            rev,System.currentTimeMillis(),id,title,amount,creditor="Banco")
    private fun purchaseCommand(rev:Long,line:String,amount:Long)=
        FinanceCreditCommand(FinanceOperations.FINANCED_PURCHASE_RECORD,"alpha-credit-event-"+UUID.randomUUID(),
            rev,System.currentTimeMillis(),line,"Exceso",amount,category="Casa",installments=3,firstDue=due)
    private fun deny(c:FinanceCreditCommand,foreign:Boolean=false) {
        val rev=workspace();val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val action=BetaFinanceCreditAction(BetaFinanceCreditIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,c,
            c.expectedRevision,if(foreign)BetaFinanceInputLane.DEV_SYNTHETIC else BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,rev)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            if(foreign)assertTrue(runCatching{owner.confirm(action)}.isFailure)
            else {owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))}
        }
    }
    @Test fun a01CreditLine() {
        openFinance();tapLabel("Ver cuentas");createAccount("Banco","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        assertEquals("alpha-finance-sql16-v4",FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request.descriptor.schemaSetFingerprint)
        val before=ledger();val projection=product().dashboard.projection.days.first().free.minor
        assertTrue(credit().lines.isEmpty())
        set("alpha-credit-name","Tarjeta");set("alpha-credit-lender","Banco");set("alpha-credit-limit","1000")
        save("alpha-credit-create","Línea de crédito")
        val c=credit();val l=c.lines.single()
        assertEquals("Tarjeta",l.title);assertEquals(100000L,l.limitMinor);assertEquals(0L,l.usedMinor);assertEquals(100000L,l.availableMinor)
        val after=ledger();assertEquals(before.copy(revision=before.revision+1),after)
        assertEquals(projection,product().dashboard.projection.days.first().free.minor)
        deny(lineCommand(after.revision,l.id))
        assertEquals(after,ledger())
        assertTrue(runCatching{lineCommand(after.revision,amount=0)}.isFailure)
    }
    @Test fun a02FinancedPurchase() {
        openPlan()
        val prior=ledger()
        selectTitle("alpha-credit-selection","Tarjeta")
        set("alpha-financed-title","Electrodoméstico");set("alpha-financed-category","Casa")
        set("alpha-financed-amount","300.01");set("alpha-financed-count","3");set("alpha-financed-date",due.toString())
        save("alpha-financed-create","Compra financiada")
        val after=ledger();assertEquals(prior.copy(revision=prior.revision+1),after);assertTrue(after.entries.isEmpty())
        val c=credit();val l=c.lines.single();val purchase=c.purchases.single()
        assertEquals(30001L,l.usedMinor);assertEquals(69999L,l.availableMinor);assertEquals(30001L,purchase.principalMinor)
        assertEquals(0L,purchase.paidMinor);assertEquals(30001L,purchase.outstandingMinor)
        for(n in 0..2){
            val d=due.plusMonths(n.toLong())
            val cut=product(YearMonth.from(d));val item=cut.calendar.items.single{it.debtId?.value==purchase.debtId}
            assertEquals(d,item.dueDate);assertEquals(if(n==2)10001L else 10000L,item.expectedMinor)
        }
        deny(purchaseCommand(after.revision,l.id,70000));deny(purchaseCommand(after.revision,"alpha-credit-line-"+UUID.randomUUID(),1000))
        assertEquals(after,ledger())
    }
    @Test fun a03PaymentAndLinkedDenial() {
        openPlan()
        val before=ledger();val purchase=credit().purchases.single()
        val item=product().calendar.items.single{it.debtId?.value==purchase.debtId}
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val bad=BetaFinanceCommitmentAction(BetaFinanceCommitmentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
            BetaFinanceCommitmentCommand.Lifecycle(FinanceCommitmentLifecycle.Cancel(item.id,System.currentTimeMillis())),before.revision,
            BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->owner.foregroundEntered();owner.confirm(bad);assertEquals(BetaFinanceResult.Denied,owner.execute(bad))}
        fun pay(amount:String){
            selectTitle("alpha-plan-selection","Electrodoméstico");chooseName("alpha-plan-payment-account","Banco")
            set("alpha-plan-payment-amount",amount);set("alpha-plan-payment-date",due.toString())
            set("alpha-plan-payment-concept","Cuota");set("alpha-plan-payment-category","Casa")
            save("alpha-plan-pay","Pago local")
        }
        pay("50")
        val part=credit();assertEquals(5000L,part.purchases.single().paidMinor);assertEquals(25001L,part.lines.single().usedMinor)
        pay("50")
        val final=ledger();assertEquals(before.revision+2,final.revision);assertEquals(2,final.entries.size)
        assertEquals(90000L,final.ledgerMinor(final.accounts.single().accountId))
        val c=credit();assertEquals(20001L,c.lines.single().usedMinor);assertEquals(79999L,c.lines.single().availableMinor)
        assertEquals(10000L,c.purchases.single().paidMinor)
        assertEquals(0L,product().calendar.items.single{it.id==item.id}.outstandingMinor)
        val now=System.currentTimeMillis()
        val expense=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),final.accounts.single().accountId,1,
            FinanceEntryKind.EXPENSE,FinanceEntryConcept.of("Exceso"),FinanceEntryCategory.of("Casa"),now,now,"alpha-local-manual")
        val over=BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
            BetaFinanceCommitmentPaymentCommand(FinanceOperations.DEBT_PAYMENT_RECORD,FinanceCommitmentPayment(item.id,item.debtId,
                FinanceCurrencyCode.of("ARS"),10000L,expense)),final.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->owner.foregroundEntered();owner.confirm(over);assertEquals(BetaFinanceResult.Denied,owner.execute(over))}
        assertEquals(final,ledger())
        ctx.cacheDir.resolve("f5a-test-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    @Test fun a04ColdRestartAndDenied() {
        openPlan();val prior=ctx.cacheDir.resolve("f5a-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val snap=ledger();val creditBefore=credit();assertEquals(5L,snap.revision)
        assertEquals(20001L,creditBefore.lines.single().usedMinor)
        deny(lineCommand(0));deny(lineCommand(snap.revision),foreign=true)
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val revoked=BetaFinanceCreditAction(BetaFinanceCreditIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
            lineCommand(snap.revision),snap.revision),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();owner.confirm(revoked);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(revoked))
        }
        val command=lineCommand(snap.revision)
        val intent=BetaFinanceExactIntent.Credit(BetaFinanceCreditIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,command,snap.revision))
        BetaGenesisFinanceAccountDev.openAlphaDelegate(proof,gate).use{owner->
            owner.foregroundEnteredDev()
            fun execute(g:BetaFinanceGesture,rev:Long,context:ConversationPlanReviewContext?,lost:Boolean=false):BetaFinanceResult{
                val a=BetaFinanceExactAction(intent,g,rev,context);owner.confirmWorkspaceExact(a,120_000L)
                if(a.requiresFinance)owner.confirmFinanceExact(a,120_000L)
                return owner.executeExact(a){edge->if(lost && edge==BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT)throw IllegalStateException("synthetic lost ack")}
            }
            val pending=(execute(BetaFinanceGesture.OPEN_REVIEW,workspace(),null) as BetaFinanceResult.Observed).display
            val approved=(execute(BetaFinanceGesture.APPROVE,pending.workspaceRevision,pending.context) as BetaFinanceResult.Observed).display
            assertEquals(BetaFinanceResult.Unknown,execute(BetaFinanceGesture.APPLY,approved.workspaceRevision,approved.context,true))
            val committed=ledger();assertEquals(snap.copy(revision=6L),committed)
            val recovered=(execute(BetaFinanceGesture.RECOVER,workspace(),approved.context) as BetaFinanceResult.Observed).display
            assertEquals(ConversationPlanReviewState.COMMITTED,recovered.state);assertNotNull(recovered.receipt)
            assertEquals(committed,ledger())
        }
        val c=credit();assertEquals(2,c.lines.size);assertEquals(creditBefore.purchases,c.purchases)
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use{db->
                fun count(q:String)=db.rawQuery(q,null).use{cur->assertTrue(cur.moveToFirst());cur.getLong(0)}
                assertEquals(16L,count("PRAGMA user_version"))
                assertEquals(6L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(2L,count("SELECT count(*) FROM finance_credit_line"))
                assertEquals(1L,count("SELECT count(*) FROM finance_financed_purchase"))
                assertEquals(3L,count("SELECT count(*) FROM finance_credit_event"))
                assertEquals(3L,count("SELECT count(*) FROM finance_plan_item"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment"))
                assertEquals(2L,count("SELECT count(*) FROM finance_entry"))
                assertEquals(0L,count("SELECT count(*) FROM finance_savings_floor"))
            }
        }
        val cls=FaroV5PrivateAlphaFinanceRoot::class.java
        val decode=cls.getDeclaredMethod("decode",ByteArray::class.java).apply{isAccessible=true}
        val encode=cls.getDeclaredMethod("encode",BetaGenesisInstallRequest::class.java).apply{isAccessible=true}
        for(v in 2..3){
            val bytes=("FARO_ALPHA_FINANCE_REQUEST_V"+v+"\n"+UUID.randomUUID()+"\n1700000000000\n").toByteArray()
            val old=decode.invoke(FaroV5PrivateAlphaFinanceRoot,bytes) as BetaGenesisInstallRequest
            assertEquals("alpha-finance-sql16-v"+v,old.descriptor.schemaSetFingerprint)
            assertArrayEquals(bytes,encode.invoke(FaroV5PrivateAlphaFinanceRoot,old) as ByteArray)
        }
    }
}
