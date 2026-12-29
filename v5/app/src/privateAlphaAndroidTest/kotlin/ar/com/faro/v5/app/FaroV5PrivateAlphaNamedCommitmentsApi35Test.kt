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
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import ar.com.faro.v5.store.reality.*

@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaNamedCommitmentsApi35Test {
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
        val tag="alpha-f2b-test-label-"+UUID.randomUUID().toString()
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
    private fun proveOldPayloadAndRequestRefused() {
        val old=FinanceCommitmentCreate.Schedule(FinanceCommitmentId("legacy-schedule"),null,FinanceCurrencyCode.of("ARS"),
            12345L,YearMonth.of(2027,1),FinanceScheduleRecurrence.MONTHLY,2,1000L)
        val bytes=ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeUTF("ARS");d.writeLong(1000L);d.writeUTF("legacy-schedule");d.writeBoolean(false)
                d.writeLong(12345L);d.writeUTF("2027-01");d.writeUTF("MONTHLY");d.writeBoolean(true);d.writeInt(2)
            };b.toByteArray()
        }
        val v1=FinanceCommitmentCreatePayload.payload(old)
        assertEquals("finance.schedule.create.v1",v1.formatId);assertArrayEquals(bytes,v1.copyBytes())
        assertEquals(old,FinanceCommitmentCreatePayload.decode(FinanceOperations.SCHEDULE_CREATE,v1))
        val named=old.copy(title="Salario",direction=FinanceEntryKind.INCOME)
        val v2=FinanceCommitmentCreatePayload.payload(named)
        assertEquals("finance.schedule.create.v2",v2.formatId);assertEquals(named,FinanceCommitmentCreatePayload.decode(FinanceOperations.SCHEDULE_CREATE,v2))
        assertNull(FinanceCommitmentCreatePayload.decode(FinanceOperations.SCHEDULE_CREATE,CanonicalPayload.fromEncoded(v1.formatId,v2.copyBytes())))
        val edit=FinanceCommitmentLifecycle.Edit(named,1L)
        val e=FinanceCommitmentLifecyclePayload.payload(edit)
        assertEquals("finance.schedule.update.v2",e.formatId);assertEquals(edit,FinanceCommitmentLifecyclePayload.decode(FinanceOperations.SCHEDULE_UPDATE,e))
        val file=ctx.noBackupFilesDir.toPath().resolve(FaroV5PrivateAlphaFinanceRoot.REQUEST)
        check(Files.notExists(file))
        val residue=("FARO_ALPHA_FINANCE_REQUEST_V1\n"+UUID.randomUUID()+"\n"+System.currentTimeMillis()+"\n").toByteArray()
        Files.createFile(file,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        try {
            Files.write(file,residue)
            assertTrue(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
            assertTrue(runCatching{FaroV5PrivateAlphaFinanceRoot.inspect(ctx)}.isFailure)
            assertTrue(runCatching{FaroV5PrivateAlphaFinanceRoot.enroll(ctx)}.isFailure)
            assertArrayEquals(residue,Files.readAllBytes(file))
        } finally { Files.delete(file) } // Delete only the test-owned fake request, never a real root.
    }
    @Test fun a01NamedForecastAndLegacyPayload() {
        proveOldPayloadAndRequestRefused()
        openFinance();tapLabel("Ver cuentas");createAccount("Banco","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        set("alpha-schedule-title","Sueldo");choose("alpha-schedule-direction",1)
        set("alpha-schedule-amount","500");choose("alpha-schedule-recurrence",1);set("alpha-schedule-count","2")
        save("alpha-schedule-create","Sueldo")
        set("alpha-plan-title","Alquiler");choose("alpha-plan-direction",0)
        set("alpha-plan-due",due.toString());set("alpha-plan-amount","200")
        save("alpha-plan-create","Alquiler")
        val cut=product()
        val salary=cut.calendar.schedules.single().definition;assertEquals("Sueldo",salary.title)
        assertEquals(FinanceEntryKind.INCOME,salary.direction);assertEquals(50000L,salary.installmentMinor)
        val rent=cut.calendar.items.single();assertEquals("Alquiler",rent.title);assertEquals(FinanceEntryKind.EXPENSE,rent.direction)
        assertAmounts(100000L,130000L,80000L)
        assertEquals("alpha-finance-sql16-v2",FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request.descriptor.schemaSetFingerprint)
    }
    private fun denyWrongKind(item:FinanceCalendarItem,snap:FinanceSnapshot) {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val expense=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),snap.accounts.single().accountId,100L,FinanceEntryKind.EXPENSE,
            FinanceEntryConcept.of("Tipo incorrecto"),FinanceEntryCategory.of("Prueba"),System.currentTimeMillis()-1000,System.currentTimeMillis(),"alpha-local-manual")
        val pay=BetaFinanceCommitmentPaymentCommand(FinanceOperations.PLAN_ITEM_EXECUTE,FinanceCommitmentPayment(item.id,null,FinanceCurrencyCode.of("ARS"),item.paidMinor,expense))
        val action=BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,pay,snap.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,workspace())
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
        }
        assertEquals(snap,ledger())
    }
    private fun pay(title:String,amount:String,kind:FinanceEntryKind) {
        selectTitle("alpha-plan-selection",title);chooseName("alpha-plan-payment-account","Banco")
        set("alpha-plan-payment-amount",amount);set("alpha-plan-payment-date",LocalDate.now().toString())
        set("alpha-plan-payment-concept",title);set("alpha-plan-payment-category","Hogar")
        save("alpha-plan-pay",if(kind==FinanceEntryKind.INCOME)"Cobro local" else "Pago local")
    }
    @Test fun a02MaterializeNamedIncomeAndPartialCredit() {
        openPlan();selectTitle("alpha-schedule-selection","Sueldo")
        set("alpha-schedule-title","Sueldo enero");choose("alpha-schedule-direction",1)
        set("alpha-schedule-amount","500");choose("alpha-schedule-recurrence",1);set("alpha-schedule-count","2")
        save("alpha-schedule-update","Sueldo enero")
        val schedule=product().calendar.schedules.single();assertEquals(2L,schedule.version);assertEquals("Sueldo enero",schedule.definition.title)
        selectTitle("alpha-schedule-selection","Sueldo enero");set("alpha-plan-due",due.toString())
        save("alpha-plan-materialize","Sueldo enero")
        val expected=product().calendar.items.single{it.direction==FinanceEntryKind.INCOME}
        assertEquals("Sueldo enero",expected.title);assertEquals(schedule.definition.id,expected.schedule?.id)
        assertEquals(due,expected.dueDate);assertEquals(50000L,expected.outstandingMinor)
        assertAmounts(100000L,130000L,80000L)
        denyWrongKind(expected,ledger())
        pay("Sueldo enero","200",FinanceEntryKind.INCOME)
        val partial=product().calendar.items.single{it.id==expected.id}
        assertEquals(FinanceCommitmentState.PARTIAL,partial.state);assertEquals(20000L,partial.paidMinor);assertEquals(30000L,partial.outstandingMinor)
        assertAmounts(120000L,130000L,100000L)
    }
    @Test fun a03CompleteIncomeAndExpense() {
        openPlan()
        pay("Sueldo enero","300",FinanceEntryKind.INCOME)
        val paid=product().calendar.items.single{it.direction==FinanceEntryKind.INCOME}
        assertEquals(FinanceCommitmentState.PAID_CONFIRMED,paid.state);assertEquals(50000L,paid.paidMinor);assertEquals(0L,paid.outstandingMinor)
        assertAmounts(150000L,130000L,130000L)
        pay("Alquiler","200",FinanceEntryKind.EXPENSE)
        assertAmounts(130000L,130000L,130000L)
        ctx.cacheDir.resolve("f2b-test-restart").writeText(FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256+"\n"+android.os.Process.myPid())
    }
    private fun assertFinal() {
        val snap=ledger();assertEquals(8L,snap.revision);assertEquals(3,snap.entries.size)
        assertEquals(130000L,snap.ledgerMinor(snap.accounts.single().accountId))
        assertEquals(2,snap.entries.count{it.kind==FinanceEntryKind.INCOME})
        assertEquals(1,snap.entries.count{it.kind==FinanceEntryKind.EXPENSE})
        val cut=product();assertEquals(setOf("Sueldo enero","Alquiler"),cut.calendar.items.map{it.title}.toSet())
        assertTrue(cut.calendar.items.all{it.state==FinanceCommitmentState.PAID_CONFIRMED})
        assertEquals("Sueldo enero",cut.calendar.schedules.single().definition.title);assertEquals(130000L,checkNotNull(cut.monthClose?.valueMinor))
        val req=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        FileDevRootLease.acquireExisting(root,gate).use {
            val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                fun count(sql:String)=db.rawQuery(sql,null).use { cur -> assertTrue(cur.moveToFirst());cur.getLong(0) }
                assertEquals(16L,count("PRAGMA user_version"))
                assertEquals(8L,count("SELECT count(*) FROM execution_receipt"))
                assertEquals(3L,count("SELECT count(*) FROM finance_plan_item_payment"))
                assertEquals(2L,count("SELECT count(*) FROM finance_plan_item_payment a JOIN finance_entry e ON e.entry_id=a.entry_id WHERE e.kind='INCOME'"))
                assertEquals(1L,count("SELECT count(*) FROM finance_plan_item WHERE title='Sueldo enero' AND direction='INCOME'"))
            }
        }
    }
    @Test fun a04RestartAndDuplicateDenied() {
        openPlan();assertFinal();assertAmounts(130000L,130000L,130000L)
        val prior=ctx.cacheDir.resolve("f2b-test-restart").readLines()
        assertEquals(prior[0],FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256)
        assertNotEquals(prior[1].toInt(),android.os.Process.myPid())
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        val item=product().calendar.items.single{it.direction==FinanceEntryKind.INCOME}
        val snap=ledger();val w=workspace()
        val income=FinanceEntryRecord(FinanceEntryId.of("alpha-entry-"+UUID.randomUUID()),snap.accounts.single().accountId,
            100L,FinanceEntryKind.INCOME,FinanceEntryConcept.of("Duplicado"),FinanceEntryCategory.of("Prueba"),
            System.currentTimeMillis()-1000,System.currentTimeMillis(),"alpha-local-manual")
        val cmd=BetaFinanceCommitmentPaymentCommand(FinanceOperations.PLAN_ITEM_EXECUTE,FinanceCommitmentPayment(item.id,null,FinanceCurrencyCode.of("ARS"),item.paidMinor,income))
        val action=BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(UUID.randomUUID().toString(),ALPHA_FINANCE_WORKSPACE,cmd,snap.revision,BetaFinanceInputLane.ALPHA_MANUAL),BetaFinanceGesture.OPEN_REVIEW,w)
        BetaGenesisAlphaFinanceLedger.open(proof,gate).use { owner ->
            owner.foregroundEntered();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.confirm(action);owner.foregroundLost();assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            owner.foregroundEntered();owner.confirm(action);assertEquals(BetaFinanceResult.Denied,owner.execute(action))
            val stale=action.copy(intent=action.intent.copy(expectedFinanceRevision=0L))
            owner.confirm(stale);assertEquals(BetaFinanceResult.Denied,owner.execute(stale))
        }
        assertFinal()
    }
}
