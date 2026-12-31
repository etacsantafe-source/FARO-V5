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
import ar.com.faro.v5.store.reality.*

/** F6 update boundary only: real owner/UI on a disposable API35 emulator; no raw fixture writes to Reality. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaFinanceUpdateApi35Test {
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
        val tag="alpha-f6-test-label-"+UUID.randomUUID().toString()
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
    private fun awaitText(tag:String,part:String,timeoutMs:Long=150_000L) {
        var observed: String? = null
        try {
            rule.waitUntil(timeoutMs) {
                rule.activityRule.scenario.onActivity { a ->
                    observed=a.window.decorView.findViewWithTag<TextView>(tag)?.text?.toString()
                }
                check(observed?.startsWith("Operación no disponible") != true) { "FARO Finance reported unavailable at $tag" }
                observed?.contains(part)==true
            }
        } catch (failure: Throwable) {
            // All strings in this test are synthetic; record the actual UI condition before teardown.
            throw AssertionError("Expected $part at $tag; observed=$observed", failure)
        }
    }
    private fun openFinance() {
        selectFinance()
        tap("alpha-finance-activate")
        // Cold enrollment finished in 73s on the observed slow runner; the second
        // authenticated read was still progressing at 150s. Bound only activation.
        awaitText("alpha-finance-home-status","Saldos locales actualizados",300_000L)
    }
    private fun createAccount(name:String,initial:String,kind:Int) {
        set("alpha-account-name",name);set("alpha-account-opening",initial);choose("alpha-account-nature",kind)
        tap("alpha-account-review"); awaitText("alpha-account-pending-text",name)
        tap("alpha-account-pending-confirm"); awaitText("alpha-account-status","Registro guardado")
    }
    private val fixtureDate get()=ctx.filesDir.resolve("f6-fixture-date")
    private val due:LocalDate get()=LocalDate.parse(fixtureDate.readText().trim())
    private val month:YearMonth get()=YearMonth.from(due)
    private fun selectFinance() {
        val version = ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort(ctx).current().versionCode
        val nav=if(version>=78L) hasContentDescription("Abrir menú") else hasTestTag("d14-nav-FINANZAS")
        rule.waitUntil(60_000){runCatching{rule.onAllNodes(nav).fetchSemanticsNodes().size==1}.getOrDefault(false)}
        rule.onNode(nav).performTouchInput{click(center)}; rule.waitForIdle()
        if(version>=78L) {
            rule.waitUntil(60_000){rule.onAllNodes(hasTestTag("ux01-drawer")).fetchSemanticsNodes().size==1}
            val item=rule.onNode(hasText("Finanzas") and hasClickAction())
            if(!item.isDisplayed()) item.performScrollTo()
            item.assertIsDisplayed().performTouchInput{click(center)};rule.waitForIdle()
        }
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

    private fun assertVersion(expected:Long) {
        assertEquals(expected,ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
    }

    @Test fun a01Published68To77CleanActivation() {
        assertVersion(77L)
        assertFalse("Visual Alpha68 must not already contain a Finance enrollment",
            FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        openFinance()
        val evidence=FaroV5PrivateAlphaFinanceRoot.inspect(ctx)
        assertEquals("alpha-finance-sql16-v5",evidence.request.descriptor.schemaSetFingerprint)
        val snapshot=ledger()
        assertEquals(0L,snapshot.revision)
        assertTrue(snapshot.accounts.isEmpty())
        assertTrue(snapshot.entries.isEmpty())
        android.util.Log.i("FARO_F6","CLEAN_68_TO_77_AUTHENTIC_EMPTY_FINANCE")
    }

    private fun createPlan(title:String,direction:Int,amount:String) {
        set("alpha-plan-title",title);choose("alpha-plan-direction",direction)
        set("alpha-plan-due",due.toString());set("alpha-plan-amount",amount)
        save("alpha-plan-create",title)
    }
    private fun partialIncome() {
        selectTitle("alpha-plan-selection","Sueldo prueba F6")
        chooseName("alpha-plan-payment-account","Banco prueba F6")
        set("alpha-plan-payment-amount","200");set("alpha-plan-payment-date",LocalDate.now().toString())
        set("alpha-plan-payment-concept","Cobro prueba F6");set("alpha-plan-payment-category","Hogar")
        save("alpha-plan-pay","Cobro local")
    }

    private fun assertFixture() {
        val snap=ledger()
        assertEquals(4L,snap.revision)
        assertEquals(1,snap.accounts.size)
        val account=snap.accounts.single()
        assertEquals(100000L,account.openingBalanceMinor)
        assertEquals(120000L,snap.ledgerMinor(account.accountId))
        assertEquals(1,snap.entries.size)
        assertEquals(FinanceEntryKind.INCOME,snap.entries.single().kind)
        val cut=product()
        assertEquals(2,cut.calendar.items.size)
        val income=cut.calendar.items.single{it.direction==FinanceEntryKind.INCOME}
        val expense=cut.calendar.items.single{it.direction==FinanceEntryKind.EXPENSE}
        assertEquals("Sueldo prueba F6",income.title);assertEquals(due,income.dueDate)
        assertEquals(50000L,income.expectedMinor);assertEquals(20000L,income.paidMinor)
        assertEquals(30000L,income.outstandingMinor);assertEquals(FinanceCommitmentState.PARTIAL,income.state)
        assertEquals("Alquiler prueba F6",expense.title);assertEquals(due,expense.dueDate)
        assertEquals(20000L,expense.outstandingMinor)
        assertAmounts(120000L,130000L,100000L)
    }

    // Canonical comparison of persisted IDs, values, links, revision, and receipts, not just balance.
    // The file contains only a digest of synthetic data, written in private test-owned storage.
    private fun canonicalFingerprint(includeWorkspaceRevision:Boolean=true):String {
        val proof=FaroV5PrivateAlphaFinanceRoot.inspect(ctx)
        val req=proof.request
        val root=FaroV5BetaAndroidGenesisIdentity.verifyExistingAlphaFinance(ctx,req).expectedRoot
        val workspaceRevision=workspace()
        val bytes=ByteArrayOutputStream().use { sink ->
            DataOutputStream(sink).use { out ->
                out.writeUTF(proof.identitySha256)
                out.writeUTF(req.installationId)
                out.writeUTF(req.descriptor.generationId.value)
                out.writeUTF(req.descriptor.schemaSetFingerprint)
                out.writeLong(req.descriptor.createdAtEpochMillis)
                if(includeWorkspaceRevision) out.writeLong(workspaceRevision)
                FileDevRootLease.acquireExisting(root,gate).use {
                    val stage=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
                    SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                        fun count(sql:String)=db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) }
                        assertEquals(16L,count("PRAGMA user_version"))
                        assertEquals(4L,count("SELECT count(*) FROM execution_receipt"))
                        assertEquals(1L,count("SELECT count(*) FROM finance_plan_item_payment"))
                        val tables=listOf("finance_state","finance_account","finance_account_opening",
                            "finance_opening_confirmation","finance_entry","finance_plan_item",
                            "finance_plan_item_payment","execution_receipt")
                        for (table in tables) {
                            out.writeUTF(table)
                            db.rawQuery("SELECT * FROM "+table,null).use { c ->
                                val rows=mutableListOf<String>()
                                while(c.moveToNext()) {
                                    val row=ByteArrayOutputStream().use { buffer ->
                                        DataOutputStream(buffer).use { data ->
                                            for(i in 0 until c.columnCount) {
                                                val type=c.getType(i);data.writeInt(type)
                                                when(type) {
                                                    android.database.Cursor.FIELD_TYPE_NULL -> Unit
                                                    android.database.Cursor.FIELD_TYPE_INTEGER -> data.writeLong(c.getLong(i))
                                                    android.database.Cursor.FIELD_TYPE_FLOAT -> data.writeDouble(c.getDouble(i))
                                                    android.database.Cursor.FIELD_TYPE_STRING -> data.writeUTF(c.getString(i))
                                                    android.database.Cursor.FIELD_TYPE_BLOB -> c.getBlob(i).let { data.writeInt(it.size);data.write(it) }
                                                    else -> error("Unsupported stored field type")
                                                }
                                            }
                                        }
                                        java.util.Base64.getEncoder().encodeToString(buffer.toByteArray())
                                    }
                                    rows.add(row)
                                }
                                out.writeInt(c.columnCount);c.columnNames.forEach{out.writeUTF(it)}
                                out.writeInt(rows.size);rows.sorted().forEach{out.writeUTF(it)}
                            }
                        }
                    }
                }
            }
            sink.toByteArray()
        }
        return java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)}
    }

    @Test fun a02Populate76BeforeSignedReplacement() = populateBefore(76L, "FARO_F6", "POPULATED_76_CANONICAL_SHA256=")
    @Test fun g1Populate77BeforeSignedReplacement() = populateBefore(77L, "FARO_G1", "POPULATED_77_CANONICAL_SHA256=")
    @Test fun g2Populate78BeforeSignedReplacement() = populateBefore(78L, "FARO_G2", "POPULATED_78_CANONICAL_SHA256=")
    @Test fun g3Populate79BeforeSignedReplacement() = populateBefore(79L, "FARO_G3", "POPULATED_79_CANONICAL_SHA256=")

    private fun populateBefore(version:Long, logTag:String, marker:String) {
        assertVersion(version)
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        fixtureDate.writeText(LocalDate.now().plusDays(5).toString())
        openFinance();tapLabel("Ver cuentas");createAccount("Banco prueba F6","1000",1)
        tapLabel("Volver a saldo y cuentas");tapLabel("Plan");consultPlan()
        createPlan("Sueldo prueba F6",1,"500")
        createPlan("Alquiler prueba F6",0,"200")
        partialIncome()
        assertFixture()
        val digest=canonicalFingerprint()
        ctx.filesDir.resolve("f6-canonical-before").writeText(digest)
        android.util.Log.i(logTag,marker+digest)
    }

    @Test fun a03Verify77PopulatedAfterColdReplacement() = verifyAfter(77L, "FARO_F6", "POPULATED_77_CANONICAL_SHA256=")
    @Test fun g1Verify78PopulatedAfterColdReplacement() = verifyAfter(78L, "FARO_G1", "POPULATED_78_CANONICAL_SHA256=")
    @Test fun g2Verify79PopulatedBeforeChat() = verifyAfter(79L, "FARO_G2", "POPULATED_79_CANONICAL_SHA256=")
    @Test fun g3Verify80PopulatedBeforeChat() = verifyAfter(80L, "FARO_G3", "POPULATED_80_CANONICAL_SHA256=")

    private fun verifyAfter(version:Long, logTag:String, marker:String) {
        assertVersion(version)
        assertTrue(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        // Read existing local root, never click activate or recreate when data is present.
        openPlan()
        assertFixture()
        val digest=canonicalFingerprint()
        assertEquals(ctx.filesDir.resolve("f6-canonical-before").readText(),digest)
        android.util.Log.i(logTag,marker+digest)
    }

    private fun wsCut():ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot {
        val proof=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaChatRead.open(proof,gate).use { owner ->
            owner.foregroundEntered();owner.confirm()
            (owner.workspace() as BetaGenesisReadResult.Available<ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot>).value
        }
    }
    private fun g2Click(tag:String) {
        val m=hasTestTag(tag)
        rule.waitUntil(90_000){runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size==1}.getOrDefault(false)}
        // Make the target physically reachable after text input; IME can cover a
        // partly displayed Compose button. Real click, never invoke its callback directly.
        if(tag.startsWith("alpha-g2-")) {
            rule.activityRule.scenario.onActivity { a -> a.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
            rule.waitUntil(60_000) {
                var ok=false;rule.activityRule.scenario.onActivity { a ->
                    ok=a.hasWindowFocus() && a.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false
                };ok
            }
        }
        val node=rule.onNode(m)
        if(!node.isDisplayed())node.performScrollTo()
        node.assertIsEnabled().performClick();rule.waitForIdle()
    }
    private fun g2Text(value:String) {
        rule.waitUntil(90_000){runCatching{rule.onAllNodes(hasTestTag("alpha-g1-draft")).fetchSemanticsNodes().size==1}.getOrDefault(false)}
        rule.waitUntil(60_000) {
            var focus=false
            rule.activityRule.scenario.onActivity { focus=it.hasWindowFocus() }
            focus
        }
        val node=rule.onNodeWithTag("alpha-g1-draft")
        node.assertIsEnabled().performClick()
        rule.waitForIdle()
        node.assertIsFocused().performTextInput(value)
        rule.waitForIdle()
        assertEquals(value,node.fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
    }
    private fun g2Wait(part:String) {
        try {
            rule.waitUntil(150_000){runCatching {
                rule.onAllNodes(hasTestTag("alpha-g2-status") and hasText(part,substring=true)).fetchSemanticsNodes().size==1
            }.getOrDefault(false)}
        } catch(failure: Throwable) {
            // Synthetic test only. Include observed status rather than a bare timeout.
            val observed=runCatching { rule.onNodeWithTag("alpha-g2-status").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text } }.getOrDefault("status ausente")
            throw AssertionError("Expected status "+part+"; observed="+observed,failure)
        }
    }
    private fun g2SavedId():String = wsCut().workspace.conversations.single{isAlphaChatId(it.id)}.id.value
    @Test fun g2WorkspaceFinanceCoexistence() {
        assertVersion(79L)
        openPlan();assertFixture()
        g2Click("alpha-g1-expand")
        val original=canonicalFingerprint(false)
        val initial=wsCut()
        assertEquals(1,initial.workspace.conversations.size)
        g2Text("Temporal G2 no guardar")
        g2Click("alpha-g2-discard")
        assertEquals("",rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        assertEquals(initial.revision,wsCut().revision)
        rule.onNodeWithTag("alpha-g1-send").assertIsNotEnabled()
        g2Text("Consulta guardada G2")
        assertEquals("Consulta guardada G2",rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        g2Click("alpha-g2-save");g2Wait("guardada localmente")
        val id=g2SavedId()
        assertNotEquals(ALPHA_FINANCE_WORKSPACE.value,id)
        assertEquals(original,canonicalFingerprint(false))
        g2Click("alpha-g2-new")
        g2Click("alpha-g2-refresh");g2Wait("actualizados")
        g2Click("alpha-g2-open-"+id);g2Wait("Conversación abierta")
        assertEquals("Consulta guardada G2",rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        // Theme/activity recreation must load canonical saved draft explicitly, not auto-send.
        rule.activityRule.scenario.recreate()
        g2Click("alpha-g2-refresh");g2Wait("actualizados")
        g2Click("alpha-g2-open-"+id);g2Wait("Conversación abierta")
        assertEquals("Consulta guardada G2",rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        assertEquals(original,canonicalFingerprint(false))
        // Navigate to Finance and perform a single real manual review after Chat.
        openFinance();tapLabel("Ver cuentas")
        set("alpha-account-name","Cuenta convivencia G2");set("alpha-account-opening","10");choose("alpha-account-nature",1)
        tap("alpha-account-review");awaitText("alpha-account-pending-text","Cuenta convivencia G2")
        assertTrue(ctx.noBackupFilesDir.resolve("faro-alpha-finance-pending-v1.bin").exists())
        val revisionPending=wsCut().revision
        g2Click("alpha-g1-expand")
        g2Click("alpha-g2-new")
        g2Text("No mutar mientras Review pendiente")
        g2Click("alpha-g2-save");g2Wait("Review pendiente")
        assertEquals(revisionPending,wsCut().revision)
        assertEquals(original,canonicalFingerprint(false))
        g2Click("alpha-g2-discard")
        g2Click("alpha-g1-reduce")
        // The Finance view may have been remounted: reload the original pending Review.
        var inAccount = false
        rule.activityRule.scenario.onActivity { a ->
            inAccount = a.window.decorView.findViewWithTag<View>("alpha-account-pending-confirm")?.isShown==true
        }
        if(inAccount) tapLabel("Volver a saldo y cuentas")
        tap("alpha-finance-activate");awaitText("alpha-finance-home-status","Review pendiente")
        tapLabel("Ver cuentas")
        awaitText("alpha-account-pending-text","Cuenta convivencia G2")
        tap("alpha-account-pending-confirm");awaitText("alpha-account-status","Registro guardado")
        val final=ledger()
        assertEquals(5L,final.revision)
        assertEquals(2,final.accounts.size)
        assertEquals(1,final.entries.size)
        assertFalse(ctx.noBackupFilesDir.resolve("faro-alpha-finance-pending-v1.bin").exists())
        g2Click("alpha-g1-expand")
        g2Click("alpha-g2-refresh");g2Wait("actualizados")
        g2Click("alpha-g2-open-"+id);g2Wait("Conversación abierta")
        assertEquals("Consulta guardada G2",rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        android.util.Log.i("FARO_G2","COEXISTENCE_WORKSPACE_FINANCE_PENDING_GUARD_PASS")
    }
}
