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
class FaroV5PrivateAlphaFxApi35Test {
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
        val tag="alpha-f5b-test-label-"+UUID.randomUUID().toString()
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
    private fun createAccount(name:String,initial:String,kind:Int,usd:Boolean=false) {
        set("alpha-account-name",name);set("alpha-account-opening",initial);choose("alpha-account-nature",kind);choose("alpha-account-currency",if(usd)1 else 0)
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
    private fun product(period:YearMonth=month,budget:Boolean=false):RealityBetaFinanceProductReadSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            (owner.financeProduct(RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),period,period,budgetKey=if(budget)FinanceBudgetKey(period,FinanceEntryCategory.of("Transferencia entre monedas"),FinanceCurrencyCode.of("ARS")) else null,includeMonthClose=true))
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


    private fun selectAccounts():Pair<FinanceAccountSnapshot,FinanceAccountSnapshot> {
        val l=ledger();return l.accounts.single{it.currency.value=="ARS"} to l.accounts.single{it.currency.value=="USD"}
    }
    private fun checkBalances(ars:Long,usd:Long,revision:Long) {
        val l=ledger();val (a,b)=selectAccounts()
        assertEquals(ars,l.ledgerMinor(a.accountId));assertEquals(usd,l.ledgerMinor(b.accountId));assertEquals(revision,l.revision)
    }
    private fun fx(debit:String,credit:String,reverse:Boolean=false) {
        chooseName("alpha-fx-from",if(reverse)"Dólares · USD" else "Pesos · ARS")
        chooseName("alpha-fx-to",if(reverse)"Pesos · ARS" else "Dólares · USD")
        set("alpha-fx-debit",debit);set("alpha-fx-credit",credit)
        set("alpha-fx-date",due.toString());set("alpha-fx-concept","Cambio declarado")
        tap("alpha-fx-review");awaitText("alpha-entry-pending-text","Cambio manual")
        awaitText("alpha-entry-pending-text","USD");awaitText("alpha-entry-pending-text","ARS")
        tap("alpha-entry-pending-confirm");awaitText("alpha-entry-status","Registro guardado")
    }
    private fun command(revision:Long=ledger().revision,debit:Long=10000,credit:Long=800,reverse:Boolean=false):FinanceFxCommand {
        val (a,b)=selectAccounts();val from=if(reverse)b else a;val to=if(reverse)a else b
        return FinanceFxCommand("alpha-fx-"+UUID.randomUUID(),revision,from.accountId,to.accountId,from.currency,to.currency,
            debit,credit,due.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),System.currentTimeMillis(),FinanceEntryConcept.of("Cambio declarado"))
    }
    private fun deny(c:FinanceFxCommand,foreign:Boolean=false) {
        val rev=workspace();val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val action=BetaFinanceFxAction(BetaFinanceFxIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,c,
            c.expectedRevision,if(foreign)BetaFinanceInputLane.DEV_SYNTHETIC else BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,rev)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            if(foreign)assertTrue(runCatching{owner.confirm(action)}.isFailure)
            else {owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))}
        }
    }
    private fun checkRead(ars:Long,entries:Int) {
        val p=product(budget=true)
        assertEquals(ars,p.dashboard.accounts?.totalMinor)
        val page=p.dashboard.activity.page(limit=100)
        assertEquals(entries,page.page.entries.size)
        assertEquals(page.page.entries.map{it.entryId.value}.toSet(),page.transferEntryIds)
        assertEquals(0L,p.budget?.actualSpentMinor)
        assertTrue(checkNotNull(p.reconciliation).unlinkedActual.isEmpty())
        assertTrue(checkNotNull(p.credit).lines.isEmpty())
        val current=p.dashboard.projection.days.single{it.date==p.dashboard.projection.today}
        assertEquals(ars,current.balance.minor)
    }
    @Test fun a01FxLocal() {
        openFinance();tapLabel("Ver cuentas");createAccount("Pesos","1000",1);createAccount("Dólares","0",1,true)
        assertEquals("alpha-finance-sql16-v5",FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request.descriptor.schemaSetFingerprint)
        checkBalances(100000,0,2)
        tapLabel("Volver a saldo y cuentas");tapLabel("Cargar movimiento")
        fx("600","50")
        checkBalances(40000,5000,4);checkRead(40000,1)
        assertEquals(2,ledger().entries.size)
    }
    @Test fun a02ReverseAndDenied() {
        openFinance();tapLabel("Cargar movimiento");fx("20","250",true)
        checkBalances(65000,3000,6);checkRead(65000,2)
        val before=ledger();val c=command();val (a,b)=selectAccounts()
        deny(command(debit=65001));deny(command(revision=0));deny(c,foreign=true)
        deny(c.copy(fromCurrency=b.currency,toCurrency=a.currency))
        assertTrue(runCatching{c.copy(debit=0)}.isFailure)
        assertTrue(runCatching{c.copy(to=c.from)}.isFailure)
        assertTrue(runCatching{c.copy(toCurrency=c.fromCurrency)}.isFailure)
        val payload=c.payload;assertEquals(c,FinanceFxPayload.decode(payload))
        assertNull(FinanceFxPayload.decode(CanonicalPayload.fromEncoded(payload.formatId,payload.copyBytes()+byteArrayOf(0))))
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val entry=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),b.accountId,100,FinanceEntryKind.EXPENSE,
            FinanceEntryConcept.of("No permitido"),FinanceEntryCategory.of("Prueba"),c.effectiveAt,c.recordedAt,"alpha-local-manual")
        val ordinary=BetaFinanceEntryAction(BetaFinanceEntryIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,entry,before.revision,
            a.currency,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();owner.confirm(ordinary);assertEquals(BetaFinanceResult.Denied,owner.execute(ordinary))
        }
        val transfer=FinanceTransferRecord(FinanceTransferId("alpha-transfer-"+UUID.randomUUID()),a.accountId,b.accountId,a.currency,100,
            c.effectiveAt,c.recordedAt,FinanceEntryConcept.of("No permitido"),false)
        val ordinaryTransfer=BetaFinanceTransferAction(BetaFinanceTransferIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,transfer,before.revision,
            BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();owner.confirm(ordinaryTransfer);assertEquals(BetaFinanceResult.Denied,owner.execute(ordinaryTransfer))
        }
        assertEquals(before,ledger())
        ctx.cacheDir.resolve("f5b-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    @Test fun a03ColdRecovery() {
        openFinance();val prior=ctx.cacheDir.resolve("f5b-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        checkBalances(65000,3000,6)
        val snap=ledger();val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val c=command()
        val revoked=BetaFinanceFxAction(BetaFinanceFxIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,c,c.expectedRevision),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use{owner->
            owner.foregroundEntered();owner.confirm(revoked);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(revoked))
        }
        val intent=BetaFinanceExactIntent.Fx(BetaFinanceFxIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,c,c.expectedRevision))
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
            val committed=ledger();assertEquals(snap.revision+2,committed.revision)
            val recovered=(execute(BetaFinanceGesture.RECOVER,workspace(),approved.context) as BetaFinanceResult.Observed).display
            assertEquals(ConversationPlanReviewState.COMMITTED,recovered.state);assertNotNull(recovered.receipt)
            assertEquals(committed,ledger())
        }
        checkBalances(55000,3800,8);checkRead(55000,3)
        // Refuse the commit fence after both legs and link are written in the native transaction.
        // The original ledger and receipt count must remain intact, not just the balance.
        val stable=ledger();val blocked=command()
        val blockedIntent=BetaFinanceExactIntent.Fx(BetaFinanceFxIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,blocked,blocked.expectedRevision))
        BetaGenesisFinanceAccountDev.openAlphaDelegate(proof,gate).use{owner->
            owner.foregroundEnteredDev()
            fun execute(g:BetaFinanceGesture,rev:Long,context:ConversationPlanReviewContext?,fault:Boolean=false):BetaFinanceResult {
                val a=BetaFinanceExactAction(blockedIntent,g,rev,context);owner.confirmWorkspaceExact(a,120_000L)
                if(a.requiresFinance)owner.confirmFinanceExact(a,120_000L)
                return owner.executeExact(a){edge->if(fault && edge==BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT)throw IllegalStateException("synthetic blocked commit")}
            }
            val pending=(execute(BetaFinanceGesture.OPEN_REVIEW,workspace(),null) as BetaFinanceResult.Observed).display
            val approved=(execute(BetaFinanceGesture.APPROVE,pending.workspaceRevision,pending.context) as BetaFinanceResult.Observed).display
            val result=execute(BetaFinanceGesture.APPLY,approved.workspaceRevision,approved.context,true)
            assertFalse(result is BetaFinanceResult.Observed && result.display.state==ConversationPlanReviewState.COMMITTED)
        }
        assertEquals(stable,ledger())
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use{db->
                fun count(q:String)=db.rawQuery(q,null).use{cur->assertTrue(cur.moveToFirst());cur.getLong(0)}
                assertEquals(16L,count("PRAGMA user_version"));assertEquals(5L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(3L,count("SELECT count(*) FROM finance_fx_transfer"));assertEquals(6L,count("SELECT count(*) FROM finance_entry"))
                assertEquals(0L,count("SELECT count(*) FROM finance_transfer"))
                assertEquals(0L,count("SELECT count(*) FROM finance_credit_event"))
                assertEquals(0L,count("SELECT count(*) FROM finance_plan_item"))
            }
        }
        val cls=FaroV5PrivateAlphaFinanceRoot::class.java
        val decode=cls.getDeclaredMethod("decode",ByteArray::class.java).apply{isAccessible=true}
        val encode=cls.getDeclaredMethod("encode",BetaGenesisInstallRequest::class.java).apply{isAccessible=true}
        for(v in 2..4){
            val bytes=("FARO_ALPHA_FINANCE_REQUEST_V"+v+"\n"+UUID.randomUUID()+"\n1700000000000\n").toByteArray()
            val old=decode.invoke(FaroV5PrivateAlphaFinanceRoot,bytes) as BetaGenesisInstallRequest
            assertEquals("alpha-finance-sql16-v"+v,old.descriptor.schemaSetFingerprint)
            assertArrayEquals(bytes,encode.invoke(FaroV5PrivateAlphaFinanceRoot,old) as ByteArray)
        }
    }
}
