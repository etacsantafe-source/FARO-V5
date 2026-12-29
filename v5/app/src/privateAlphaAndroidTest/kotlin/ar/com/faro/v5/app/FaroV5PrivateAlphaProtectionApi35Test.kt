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
class FaroV5PrivateAlphaProtectionApi35Test {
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

    private fun protection():FinanceProtectionObservation=checkNotNull(product().protection)
    private fun setFloor(amount:String) {
        set("alpha-floor-amount",amount);save("alpha-floor-set","Fijar piso de ahorro")
    }
    private fun createPlan(title:String,kind:Int,amount:String) {
        set("alpha-plan-title",title);choose("alpha-plan-direction",kind);set("alpha-plan-amount",amount)
        set("alpha-plan-due",due.toString());save("alpha-plan-create",title)
    }
    private fun reserve(label:String,amount:String) {
        set("alpha-reserve-label",label);set("alpha-reserve-amount",amount);save("alpha-reserve-create","Reservar")
    }
    private fun selectReserve(label:String) = native<Spinner>("alpha-reserve-selection"){s->
        s.setSelection((0 until s.count).single{ s.getItemAtPosition(it).toString().startsWith(label+" ·") })
    }
    private fun applyReserve(label:String,amount:String,concept:String) {
        selectReserve(label);chooseName("alpha-reserve-account","Banco")
        set("alpha-reserve-apply-amount",amount);set("alpha-reserve-date",due.toString())
        set("alpha-reserve-concept",concept);set("alpha-reserve-category","Alimentos")
        save("alpha-reserve-apply","Aplicar reserva")
    }
    private fun assertCapacity(basic:Long,headroom:Long,floor:Long?,reserved:Long) {
        val cut=product();val p=checkNotNull(cut.protection);assertEquals(floor,p.floorMinor);assertEquals(basic,checkNotNull(p.basicFreeMinor))
        assertEquals(headroom,checkNotNull(p.headroomMinor));assertEquals(headroom.coerceAtLeast(0),checkNotNull(p.availableMinor))
        assertEquals((-headroom).coerceAtLeast(0),checkNotNull(p.shortfallMinor))
        assertEquals(reserved,p.reservations.sumOf{it.remainingMinor})
        assertEquals(cut.dashboard.stamp.revision,p.revision)
    }
    private fun deny(c:FinanceProtectionCommand,foreign:Boolean=false) {
        val revision=workspace()
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val a=BetaFinanceProtectionAction(BetaFinanceProtectionIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,c,
            c.expectedRevision,if(foreign)BetaFinanceInputLane.DEV_SYNTHETIC else BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,revision)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner->
            owner.foregroundEntered(); assertEquals(BetaFinanceResult.Denied,owner.execute(a))
            if(foreign) assertTrue(runCatching{owner.confirm(a)}.isFailure)
            else {owner.confirm(a);assertEquals(BetaFinanceResult.Denied,owner.execute(a))}
        }
    }
    private fun cmd(op:OperationId,rev:Long,amount:Long?=null,target:String?=null,label:String?=null,entry:FinanceEntryRecord?=null)=
        FinanceProtectionCommand(op,"alpha-protection-"+UUID.randomUUID(),rev,entry?.recordedAtEpochMillis?:System.currentTimeMillis(),
            FinanceCurrencyCode.of("ARS"),target,label,amount,entry)
    @Test fun a01FloorPolicy() {
        openFinance();tapLabel("Ver cuentas");createAccount("Banco","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        assertEquals("alpha-finance-sql16-v3",FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request.descriptor.schemaSetFingerprint)
        assertCapacity(100000,100000,null,0)
        setFloor("100");assertCapacity(100000,90000,10000,0)
        setFloor("0");assertEquals(0L,checkNotNull(protection().floorMinor))
        save("alpha-floor-clear","Quitar piso");assertNull(protection().floorMinor)
        setFloor("100");assertCapacity(100000,90000,10000,0)
        val l=ledger();assertEquals(5L,l.revision);assertTrue(l.entries.isEmpty());assertEquals(100000L,l.ledgerMinor(l.accounts.single().accountId))
    }
    @Test fun a02IndependentReservations() {
        openPlan();createPlan("Luz",0,"200");createPlan("Sueldo",1,"500")
        assertCapacity(80000,70000,10000,0)
        reserve("Reparación","300");reserve("Viaje","100")
        assertCapacity(80000,30000,10000,40000)
        val before=ledger();assertEquals(9L,before.revision);assertTrue(before.entries.isEmpty())
        deny(cmd(FinanceOperations.RESERVATION_CREATE,before.revision,30001,"alpha-reservation-"+UUID.randomUUID(),"Exceso"))
        val existing=protection().reservations.single{it.label=="Reparación"}
        deny(cmd(FinanceOperations.RESERVATION_CREATE,before.revision,1,existing.id,"Duplicada"))
        assertEquals(before,ledger());assertCapacity(80000,30000,10000,40000)
    }
    @Test fun a03ApplyAndRelease() {
        openPlan();applyReserve("Reparación","100","Materiales")
        assertCapacity(70000,30000,10000,30000)
        val snap=ledger();assertEquals(10L,snap.revision);assertEquals(90000L,snap.ledgerMinor(snap.accounts.single().accountId))
        val p=protection();val r=p.reservations.single{it.label=="Reparación"}
        assertEquals(20000L,r.remainingMinor)
        val now=System.currentTimeMillis()
        val over=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),snap.accounts.single().accountId,
            20001,FinanceEntryKind.EXPENSE,FinanceEntryConcept.of("Exceso"),FinanceEntryCategory.of("Alimentos"),now,now,"alpha-local-manual")
        deny(cmd(FinanceOperations.RESERVATION_APPLY,snap.revision,target=r.id,entry=over))
        assertEquals(snap,ledger())
        applyReserve("Reparación","200","Terminación")
        assertCapacity(50000,30000,10000,10000)
        selectReserve("Viaje");save("alpha-reserve-release","Liberar reserva")
        assertCapacity(50000,40000,10000,0)
        val after=ledger();assertEquals(12L,after.revision);assertEquals(2,after.entries.size)
        assertEquals(70000L,after.ledgerMinor(after.accounts.single().accountId))
        val rows=protection().reservations.associateBy{it.label}
        assertEquals("APPLIED",rows.getValue("Reparación").state);assertEquals("RELEASED",rows.getValue("Viaje").state)
        ctx.cacheDir.resolve("f4b-test-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    @Test fun a04ColdRestartAndDenied() {
        openPlan();val prior=ctx.cacheDir.resolve("f4b-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val snap=ledger();assertEquals(12L,snap.revision);assertCapacity(50000,40000,10000,0)
        val r=protection().reservations.single{it.label=="Viaje"}
        deny(cmd(FinanceOperations.RESERVATION_RELEASE,snap.revision,target=r.id))
        deny(cmd(FinanceOperations.SAVINGS_FLOOR_SET,0,1))
        deny(cmd(FinanceOperations.SAVINGS_FLOOR_SET,snap.revision,1),foreign=true)
        val rev=workspace()
        val a=BetaFinanceProtectionAction(BetaFinanceProtectionIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,
            cmd(FinanceOperations.SAVINGS_FLOOR_SET,snap.revision,200),snap.revision),BetaFinanceGesture.OPEN_REVIEW,rev)
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner->
            owner.foregroundEntered();owner.confirm(a);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(a))
        }
        assertEquals(snap,ledger())
        // Actual native owner and original exact Review; inject lost acknowledgement after durable commit.
        val command=cmd(FinanceOperations.SAVINGS_FLOOR_SET,snap.revision,60000)
        val intent=BetaFinanceExactIntent.Protection(BetaFinanceProtectionIntent(UUID.randomUUID().toString(),
            ALPHA_FINANCE_WORKSPACE,command,snap.revision))
        val nativeOwner=BetaGenesisFinanceAccountDev.openAlphaDelegate(proof,gate)
        nativeOwner.use { owner->
            owner.foregroundEnteredDev()
            fun execute(gesture:BetaFinanceGesture,revision:Long,context:ConversationPlanReviewContext?,
                failAfterCommit:Boolean=false):BetaFinanceResult {
                val action=BetaFinanceExactAction(intent,gesture,revision,context)
                owner.confirmWorkspaceExact(action,120_000)
                if(action.requiresFinance)owner.confirmFinanceExact(action,120_000)
                return owner.executeExact(action){edge->
                    if(failAfterCommit && edge==BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT)
                        throw IllegalStateException("synthetic acknowledgement lost")
                }
            }
            val pending=(execute(BetaFinanceGesture.OPEN_REVIEW,workspace(),null) as BetaFinanceResult.Observed).display
            assertEquals(ConversationPlanReviewState.PENDING,pending.state)
            val approved=(execute(BetaFinanceGesture.APPROVE,pending.workspaceRevision,pending.context) as BetaFinanceResult.Observed).display
            assertEquals(ConversationPlanReviewState.APPROVED,approved.state)
            assertEquals(BetaFinanceResult.Unknown,execute(BetaFinanceGesture.APPLY,approved.workspaceRevision,approved.context,true))
            val committed=ledger();assertEquals(snap.revision+1,committed.revision);assertEquals(snap.entries,committed.entries)
            val recovered=(execute(BetaFinanceGesture.RECOVER,workspace(),approved.context) as BetaFinanceResult.Observed).display
            assertEquals(ConversationPlanReviewState.COMMITTED,recovered.state);assertNotNull(recovered.receipt)
            assertEquals(committed,ledger())
        }
        assertCapacity(50000,-10000,60000,0)
        val final=ledger();assertEquals(13L,final.revision);assertEquals(snap.entries,final.entries)
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use{
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use{db->
                fun count(q:String)=db.rawQuery(q,null).use{cur->assertTrue(cur.moveToFirst());cur.getLong(0)}
                assertEquals(16L,count("PRAGMA user_version"))
                assertEquals(13L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(2L,count("SELECT count(*) FROM finance_reservation"))
                assertEquals(2L,count("SELECT count(*) FROM finance_protection_event WHERE entry_id IS NOT NULL"))
                assertEquals(2L,count("SELECT count(*) FROM finance_protection_event e JOIN finance_entry f ON e.entry_id=f.entry_id WHERE f.kind='EXPENSE'"))
                assertEquals(10L,count("SELECT count(*) FROM finance_protection_event"))
                assertEquals(1L,count("SELECT count(*) FROM finance_savings_floor WHERE amount_minor=60000"))
            }
        }
        // Older authenticated request bytes retain their exact domain/schema and are never rewritten.
        val bytes=("FARO_ALPHA_FINANCE_REQUEST_V2\n"+UUID.randomUUID()+"\n1700000000000\n").toByteArray()
        val cls=FaroV5PrivateAlphaFinanceRoot::class.java
        val decode=cls.getDeclaredMethod("decode",ByteArray::class.java).apply{isAccessible=true}
        val encode=cls.getDeclaredMethod("encode",BetaGenesisInstallRequest::class.java).apply{isAccessible=true}
        val old=decode.invoke(FaroV5PrivateAlphaFinanceRoot,bytes) as BetaGenesisInstallRequest
        assertEquals("alpha-finance-sql16-v2",old.descriptor.schemaSetFingerprint)
        assertArrayEquals(bytes,encode.invoke(FaroV5PrivateAlphaFinanceRoot,old) as ByteArray)
        // Unknown source treatment independent of amount, never a false zero.
        val unknown=ProtectionRows(null,emptyMap(),emptyList()).observation(0,null)
        assertNull(unknown.availableMinor);assertNull(unknown.headroomMinor);assertNull(unknown.shortfallMinor)
    }
}
