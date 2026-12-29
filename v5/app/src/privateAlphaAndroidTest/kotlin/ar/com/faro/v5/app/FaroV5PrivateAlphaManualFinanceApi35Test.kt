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

@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaManualFinanceApi35Test {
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
        val tag="alpha-f1b-test-label-"+UUID.randomUUID().toString()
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
            rule.waitUntil(90_000) {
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
    private fun movement(kind:Int,from:String,to:String,amount:String,concept:String) {
        choose("alpha-entry-kind",kind);chooseName("alpha-entry-from",from);chooseName("alpha-entry-to",to)
        set("alpha-entry-amount",amount);set("alpha-entry-concept",concept);set("alpha-entry-category","Prueba local")
        tap("alpha-entry-review");awaitText("alpha-entry-pending-text",concept)
        tap("alpha-entry-pending-confirm");awaitText("alpha-entry-status","Registro guardado")
    }
    private fun ledger(): FinanceSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered();owner.confirm()
            (owner.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
    }
    private fun workspace(): Long {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(proof,gate).use { owner ->
            owner.foregroundEntered();owner.confirm()
            (owner.financeWorkspace() as BetaGenesisReadResult.Available<ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot>).value.revision
        }
    }
    private fun assertLedger() {
        val snap=ledger()
        val a=snap.accounts.single { it.displayName.value=="Cuenta A" }
        val b=snap.accounts.single { it.displayName.value=="Cuenta B" }
        assertEquals(80000L,a.openingBalanceMinor);assertEquals(10000L,b.openingBalanceMinor)
        assertEquals(55000L,snap.ledgerMinor(a.accountId));assertEquals(25000L,snap.ledgerMinor(b.accountId))
        assertEquals(6L,snap.revision);assertEquals(4,snap.entries.size)
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                fun count(sql:String)=db.rawQuery(sql,null).use { c -> assertTrue(c.moveToFirst());c.getLong(0) }
                assertEquals(5L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(2L,count("SELECT count(*) FROM finance_opening_confirmation WHERE confirmation_state='CONFIRMED'"))
                assertEquals(1L,count("SELECT count(*) FROM finance_transfer"))
            }
        }
    }
    @Test fun a01GroupedD25ManualJourney() {
        openFinance(); tapLabel("Ver cuentas")
        createAccount("Cuenta A","800",1);createAccount("Cuenta B","100",2)
        tapLabel("Volver a saldo y cuentas");tapLabel("Cargar movimiento")
        movement(0,"Cuenta A","Cuenta B","500","Ingreso enero")
        movement(1,"Cuenta A","Cuenta B","600","Gasto enero")
        movement(2,"Cuenta A","Cuenta B","150","Transferencia enero")
        assertLedger()
        tap("d25-back")
        awaitText("d25-total-value","800")
        val identity=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256
        ctx.cacheDir.resolve("f1b-test-restart").writeText(identity+"\n"+android.os.Process.myPid())
    }
    @Test fun a02ColdRestartPreservesManualLedger() {
        openFinance();assertLedger();awaitText("d25-total-value","800")
        val previous=ctx.cacheDir.resolve("f1b-test-restart").readLines()
        assertEquals(previous[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(previous[1].toInt(),android.os.Process.myPid())
    }
    @Test fun a03ProfileStaleDuplicateAndRevocationDenied() {
        val snap=ledger();val a=snap.accounts.first()
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val id=UUID.randomUUID().toString()
        val cmd=FinanceAccountCreate(a.accountId,a.displayName,a.currency,a.nature,a.openingBalanceMinor)
        val action=BetaFinanceAction(BetaFinanceAccountIntent(id,ALPHA_FINANCE_WORKSPACE,cmd,snap.revision,
            BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered()
            assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.confirm(action);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            val stale=action.copy(intent=action.intent.copy(expectedFinanceRevision=0L))
            owner.confirm(stale);assertEquals(BetaFinanceResult.Denied,owner.execute(stale))
        }
        assertTrue(runCatching{FaroV5PrivateAlphaFinanceForms.parseMinor("12.345",false)}.isFailure)
        assertTrue(runCatching{FaroV5PrivateAlphaFinanceForms.parseMinor("-1",true)}.isFailure)
        assertLedger()
    }
}
