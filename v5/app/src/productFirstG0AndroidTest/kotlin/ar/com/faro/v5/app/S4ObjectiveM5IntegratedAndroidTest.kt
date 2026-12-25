package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.content.res.Configuration
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import ar.com.faro.v5.surface.FaroV5ProductPalette
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4ObjectiveM5IntegratedAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
    private val coverage = hasTestTag("objetivos-m4a-coverage")
    private val consulta = "objetivos-m4a-consult"

    private val writeRoot get() = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveWriteEnrollment.ROOT)
    private fun state(value: String) = expect(hasTestTag("objetivos-create-status") and hasText(value))
    private fun prepare() {
        click("objetivos-new")
        fun input(tag: String, value: String) {
            val node = tagged(tag).performScrollTo()
            node.performClick()
            node.performTextReplacement(value)
            rule.waitForIdle()
            assertEquals("canonical visible field $tag", value,
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        }
        input("objetivos-create-input-title", "Objetivo integracion DEV")
        input("objetivos-create-input-detail", "Prueba sintetica aislada")
        input("objetivos-create-input-due", "2027-01-04")
        click("objetivos-create-priority-tab-2")
        click("objetivos-create-metric-kind-2")
        input("objetivos-create-input-amount", "12500")
        input("objetivos-create-input-unit", "ARS")
        rule.activityRule.scenario.onActivity {
            it.window.insetsController?.hide(android.view.WindowInsets.Type.ime())
        }
        rule.waitUntil(10_000) {
            var ready = false
            rule.activityRule.scenario.onActivity {
                ready = it.hasWindowFocus() && it.window.decorView.rootWindowInsets
                    ?.isVisible(android.view.WindowInsets.Type.ime()) == false
            }
            ready
        }
        touch(hasTestTag("objetivos-create-submit") and hasClickAction())
        try {
            rule.waitUntil(55_000) {
                count(hasTestTag("objetivos-create-needs-chat")) > 0 ||
                    count(hasTestTag("objetivos-create-status") and hasText("PENDING")) > 0 ||
                    count(hasTestTag("objetivos-create-error")) > 0
            }
            if (count(hasTestTag("objetivos-create-needs-chat")) > 0) {
                assertFalse("no provisioning without canonical chat", Files.exists(writeRoot))
                assertEquals(0, count(hasTestTag("objetivos-create-review")))
                touch(hasTestTag("objetivos-create-chat") and hasClickAction())
                expect(hasTestTag("objetivos-create-chat-ready"))
                assertFalse("chat gesture is not Review nor root provisioning", Files.exists(writeRoot))
                assertEquals(0, count(hasTestTag("objetivos-create-review")))
                assertEquals(0, count(hasTestTag("objetivos-create-chat")))
                val created = workspaceSnapshot()
                assertEquals(1, created.conversations.count { !it.archived })
                assertNotNull(created.activeConversationId)
                assertFalse(created.conversations.any { it.hasPendingReview })
                touch(hasTestTag("objetivos-create-submit") and hasClickAction())
            }
            rule.waitUntil(55_000) {
                count(hasTestTag("objetivos-create-status") and hasText("PENDING")) > 0 ||
                    count(hasTestTag("objetivos-create-error")) > 0
            }
            check(count(hasTestTag("objetivos-create-status") and hasText("PENDING")) > 0) { "PENDING not proven" }
        } catch (failure: Throwable) {
            runCatching { capture("m01-before-cleanup") }
            val error = rule.onAllNodes(hasTestTag("objetivos-create-error")).fetchSemanticsNodes().firstOrNull()
            android.util.Log.e("FaroObjectiveM4B1", "Submit diagnostic: error-present=${error != null}, " +
                "busy=${count(hasTestTag("objetivos-create-busy"))}, review=${count(hasTestTag("objetivos-create-review"))}, " +
                "root-created=${Files.exists(writeRoot)}")
            if (error != null) throw AssertionError("Review denied: " +
                error.config[androidx.compose.ui.semantics.SemanticsProperties.Text], failure)
            throw failure
        }
    }
    private fun workspaceSnapshot(): ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSnapshot {
        val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        var session: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { session = field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            checkNotNull(session).workspaceReadPort.readSnapshot()
        }
    }
    private fun commit() {
        click("objetivos-create-approve"); state("APPROVED")
        click("objetivos-create-apply"); state("COMMITTED")
        expect(hasTestTag("objetivos-create-receipt"))
    }
    private fun receipt(): String = tagged("objetivos-create-receipt").fetchSemanticsNode().config[
        androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
    private fun input(tag: String, value: String) {
        val node = tagged(tag).performScrollTo()
        node.performClick()
        node.performTextReplacement(value)
        rule.waitForIdle()
        assertEquals(value, node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
    }
    private fun mutationSubmit() {
        rule.activityRule.scenario.onActivity {
            it.window.insetsController?.hide(android.view.WindowInsets.Type.ime())
        }
        rule.waitUntil(10_000) {
            var ready = false
            rule.activityRule.scenario.onActivity {
                ready = it.hasWindowFocus() && it.window.decorView.rootWindowInsets
                    ?.isVisible(android.view.WindowInsets.Type.ime()) == false
            }
            ready
        }
        touch(hasTestTag("objetivos-m4b2-submit") and hasClickAction())
        state("PENDING")
    }
    private fun edit(name: String) {
        click("objetivos-m4b2-edit");input("objetivos-m4b2-title", name);mutationSubmit()
    }
    private fun materialHashes(): Map<String,List<Byte>> =
        if (!Files.isDirectory(root)) emptyMap() else Files.walk(root).use { tree ->
            tree.filter {
                val name=it.fileName.toString()
                Files.isRegularFile(it) && (name.endsWith(".db") || name.endsWith("-wal") || name.endsWith("-shm") || name.endsWith("-journal"))
            }.toList().associate { root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList() }
        }
    private fun title(value: String)=hasTestTag("ux01-title") and hasText(value)
    private fun count(m:SemanticsMatcher)=runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(55_000) { count(m)>0 }
    private fun tagged(tag:String):SemanticsNodeInteraction { expect(hasTestTag(tag));return rule.onNodeWithTag(tag) }
    private fun click(tag:String) { val node=tagged(tag);runCatching{node.performScrollTo()};node.performClick();rule.waitForIdle() }
    private fun touch(m:SemanticsMatcher) {
        expect(m);rule.activityRule.scenario.onActivity { assertTrue(it.hasWindowFocus()) }
        rule.onNode(m).performScrollTo().performTouchInput { click() }
    }
    private fun denied() {
        expect(hasText("Consulta no autorizada"))
        assertEquals(0,count(coverage))
        assertEquals(0,count(hasText("Practicar dibujo técnico")))
        tagged("objetivos-new").assertIsEnabled()
    }
    private fun consult() { click(consulta);expect(coverage);expect(hasTestTag("objetivos-row-p002b-demo-objective")) }
    private fun open() {
        foreground()
        if(count(title("Objetivos"))==0 || count(hasTestTag("objetivos-m3"))==0) {
            click("d14-nav-MORE");touch(hasText("Objetivos") and hasClickAction())
        }
        expect(title("Objetivos"));expect(hasTestTag("objetivos-m3"))
    }
    private fun foreground() {
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var live=false
            rule.activityRule.scenario.onActivity { live=it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
            live
        }
        rule.waitForIdle()
    }
    private fun environment() {
        foreground()
        rule.activityRule.scenario.onActivity {
            assertEquals(35,android.os.Build.VERSION.SDK_INT)
            assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
            assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),
                it.resources.configuration.fontScale,0.01f)
            assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
        }
    }
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}} }
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val file=File(ctx.filesDir,"objetivos-m5").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }

    private val base get() = ctx.noBackupFilesDir.toPath()
    private val out get() = File(ctx.filesDir, "objetivos-m5").apply { mkdirs() }
    private val goal = "Practicar dibujo técnico"
    private val edited = "Objetivo integrado editado DEV"
    private val finding = "Objetivo vencido: $goal"
    private val query = hasText("Consultar Objetivos en Chat") and hasClickAction()
    private fun absent() = rule.waitUntil(15_000) { count(hasText(finding))==0 }
    private fun stage(label:String) { android.util.Log.i("FaroObjectiveM4B1","M5 stage: $label") }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
    private fun readIdentity(): List<String> {
        assertNotEquals(root.toFile().canonicalPath, writeRoot.toFile().canonicalPath)
        val entries=materialHashes()
        assertTrue(entries.keys.count { it.endsWith(".db") } >= 5)
        assertTrue("sealed reader never creates sidecars",entries.keys.all { it.endsWith(".db") })
        return entries.toSortedMap().map { (name,bytes) -> "READ/$name " + bytes.joinToString("") { "%02x".format(it) } } +
            listOf("READ/witness "+digest(Files.readAllBytes(base.resolve(FaroV5ProductObjectiveSyntheticEnrollment.RECORD))),
                "READ/seal "+digest(Files.readAllBytes(root.resolve(".sql16-bootstrap-image"))))
    }

    // Offline test oracle only. The original SQLite database is never opened;
    // copy the checkpointed file and any material WAL with unchanged signatures.
    private data class Facts(val receipts: List<String>, val record: String, val revision: String,
        val objective: List<String>, val other: List<String>)
    private fun facts(): Facts {
        val generation=Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_GENERATION
        val selected=writeRoot.resolve("generations/generation-"+digest(generation.toByteArray(Charsets.UTF_8)))
        assertTrue(Files.isRegularFile(selected.resolve("reality.db")))
        fun signature() = listOf("reality.db","reality.db-wal").filter { Files.exists(selected.resolve(it)) }
            .associateWith { digest(Files.readAllBytes(selected.resolve(it))) }
        val sig=signature()
        val scratch=Files.createTempDirectory(ctx.cacheDir.toPath(),"objective-m5-observer-")
        try {
            for(name in sig.keys) Files.copy(selected.resolve(name),scratch.resolve(name))
            assertEquals(sig,signature())
            return android.database.sqlite.SQLiteDatabase.openDatabase(scratch.resolve("reality.db").toString(),null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
                fun rows(sql:String)=db.rawQuery(sql,null).use { cursor ->
                    buildList { while(cursor.moveToNext()) add((0 until cursor.columnCount).joinToString("|") {
                        when(cursor.getType(it)) {
                            android.database.Cursor.FIELD_TYPE_BLOB -> digest(cursor.getBlob(it))
                            android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                            else -> cursor.getString(it)
                        }
                    }) }
                }
                val target="objetivos-m4b1-created-dev"
                assertEquals(listOf(target),rows("SELECT objective_id FROM objective_record"))
                val record=rows("SELECT title, status FROM objective_record WHERE objective_id='$target'").single()
                val receipts=rows("SELECT receipt_id FROM execution_receipt ORDER BY receipt_id")
                assertEquals(receipts.size,rows("SELECT a.transaction_id FROM apply_attempt a JOIN execution_receipt r USING(transaction_id) WHERE a.state='COMMITTED' AND a.plan_fingerprint=r.plan_fingerprint").size)
                val tables=rows("SELECT name FROM sqlite_schema WHERE type='table' AND (name LIKE 'finance_%' OR name LIKE 'household_%' OR name LIKE 'matter_%' OR name LIKE 'objective_%' OR name='reality_outbox') ORDER BY name")
                assertTrue(tables.any { it.startsWith("finance_") } && tables.any { it.startsWith("household_") })
                fun summaries(names:List<String>)=names.map { name ->
                    require(name.matches(Regex("[a-z_0-9]+")))
                    "$name "+digest(rows("SELECT * FROM $name").sorted().joinToString("\n").toByteArray())
                }
                Facts(receipts,record,rows("SELECT revision FROM objective_state WHERE singleton_id=1").single(),
                    summaries(tables.filter { it.startsWith("objective_") }),summaries(tables.filterNot { it.startsWith("objective_") }))
            }.also { assertEquals(sig,signature()) }
        } finally { scratch.toFile().deleteRecursively() }
    }
    private fun persist(label:String,ids:List<String>,identity:List<String>,f:Facts) {
        out.resolve("phase-$label-process.txt").writeText(android.os.Process.myPid().toString())
        out.resolve("phase-$label-receipts.txt").writeText(ids.joinToString("\n",postfix="\n"))
        out.resolve("phase-$label-root-identities.txt").writeText(identity.joinToString("\n",postfix="\n"))
        out.resolve("phase-$label-facts.txt").writeText((listOf(f.record,f.revision)+f.receipts+f.objective+f.other).joinToString("\n",postfix="\n"))
    }
    private fun receiptId():String = receipt().also { assertTrue(it.startsWith("Recibo: ") && !it.contains("no verificado")) }.substringAfter("Recibo: ")
    private fun history(n:Int) = expect(hasTestTag("objetivos-m4b2-receipts") and hasText("Recibos verificados: $n"))
    private fun originalIds(ids:List<String>) {
        history(ids.size)
        val first="Recibo #1: ${ids.first()}"
        if(count(hasText(first))==0) click("objetivos-m4b2-history")
        ids.forEachIndexed { i,id -> expect(hasText("Recibo #${i+1}: $id")) }
        assertEquals(ids.last(),receiptId())
    }
    private fun messages():Int {
        val field=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible=true }
        var session:FaroV5V2CoreDevAuthority.Session?=null
        rule.activityRule.scenario.onActivity { session=field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        val s=checkNotNull(session)
        return kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val id=checkNotNull(s.workspaceReadPort.readSnapshot().activeConversationId)
            checkNotNull(s.timelineReadPort.readTimeline(id)).messages.size
        }
    }

    private fun authenticatedDetail() {
        if(count(coverage)==0) consult()
        touch(hasTestTag("objetivos-row-p002b-demo-objective") and hasClickAction())
        tagged("objetivos-detail-title").assertTextEquals(goal)
        tagged("objetivos-detail-priority").assertTextEquals("Prioridad normal")
        tagged("objetivos-progress").assertIsNotEnabled()
        tagged("objetivos-edit").assertIsNotEnabled()
        tagged("objetivos-chat").assertIsEnabled()
    }
    private fun explicitChatFromDetail(captureName:String) {
        val selectedBefore = workspaceSnapshot()
        val chat = checkNotNull(selectedBefore.activeConversationId)
        val ids = selectedBefore.conversations.map { it.id }.toSet()
        touch(hasTestTag("objetivos-chat") and hasClickAction())
        try {
            stage("$captureName awaiting FARO title")
            expect(title("FARO"))
            rule.onNodeWithTag("d14-nav-CHAT").assertIsSelected()
            stage("$captureName awaiting independent query")
            expect(query)
            assertEquals(0, count(hasText("Empezar una conversación") and hasClickAction()))
            absent()
        } catch (failure: Throwable) {
            runCatching { capture("$captureName-before-cleanup") }
            android.util.Log.e("FaroObjectiveM4B1",
                "M5 Chat diagnostic title=${count(title("FARO"))}, query=${count(query)}, " +
                    "firstUse=${count(hasText("Empezar una conversación"))}")
            throw failure
        }
        val returned = workspaceSnapshot()
        assertEquals(chat, returned.activeConversationId)
        assertEquals(ids, returned.conversations.map { it.id }.toSet())
        val before=messages()
        touch(query);expect(hasText(finding));expect(hasText("Cobertura parcial · 1 de 6 fuentes vigentes"))
        expect(hasText("objective:p002b-demo-objective:snapshot:",substring=true))
        assertEquals(0,count(hasText("Objetivo vencido: $edited")))
        assertEquals(0,count(hasText("Objetivo vencido: Objetivo integracion DEV")))
        assertEquals(0,count(hasTestTag("objetivos-create-receipt")))
        assertEquals(before,messages())
        rule.onNodeWithText(finding).performScrollTo().assertIsDisplayed();capture(captureName)
        touch(hasText("Cerrar consulta") and hasClickAction());absent()
    }
    private fun ensureNoInheritedReview() {
        assertEquals(0,count(hasTestTag("objetivos-create-review")))
        assertEquals(0,count(hasTestTag("objetivos-create-apply")))
        assertEquals(0,count(hasTestTag("objetivos-create-receipt")))
    }
    @Test fun m01IntegratedCreateEditAndIndependentRead() {
        stage("read"); environment();open();denied();consult()
        assertFalse(Files.exists(writeRoot)); assertFalse(out.resolve("phase-a-process.txt").exists())
        val identity=readIdentity()
        stage("create");prepare();commit();history(1)
        val first=receiptId(); val chat=checkNotNull(workspaceSnapshot().activeConversationId)
        val before=facts(); assertEquals(listOf(first),before.receipts);assertEquals("Objetivo integracion DEV|PLANNED",before.record)
        assertEquals(identity,readIdentity())
        stage("edit");edit(edited);click("objetivos-create-approve");state("APPROVED")
        tagged("objetivos-create-apply").performScrollTo().assertIsDisplayed();capture("m01-approved")
        click("objetivos-create-apply");state("COMMITTED");history(2)
        val second=receiptId();assertNotEquals(first,second)
        val ids=listOf(first,second)
        originalIds(ids)
        val changed=facts();assertEquals(ids.sorted(),changed.receipts);assertEquals("$edited|PLANNED",changed.record)
        assertEquals(before.other,changed.other);assertTrue(changed.revision.toLong()>before.revision.toLong())
        assertEquals(identity,readIdentity())
        stage("explicit contextual Chat");authenticatedDetail();explicitChatFromDetail("m01-chat")
        open();denied();ensureNoInheritedReview()
        click("objetivos-create-consult");state("COMMITTED");originalIds(ids)
        tagged("objetivos-create-title").assertTextEquals(edited)
        assertEquals(changed,facts());assertEquals(identity,readIdentity());assertEquals(chat,workspaceSnapshot().activeConversationId)
        tagged("objetivos-create-receipt").performScrollTo().assertIsDisplayed();capture("m01-committed")
        persist("a",ids,identity,changed);stage("m01 done")
    }
    @Test fun m02ColdRestartSameOriginalReceipts() {
        environment();open();denied();ensureNoInheritedReview()
        assertTrue(Files.exists(writeRoot))
        val old=out.resolve("phase-a-process.txt").readText().toInt()
        assertNotEquals(old,android.os.Process.myPid())
        val ids=out.resolve("phase-a-receipts.txt").readLines();assertEquals(2,ids.distinct().size)
        val identity=out.resolve("phase-a-root-identities.txt").readLines();assertEquals(identity,readIdentity())
        click("objetivos-create-consult");state("COMMITTED");originalIds(ids)
        tagged("objetivos-create-title").assertTextEquals(edited)
        val recovered=facts();assertEquals(ids.sorted(),recovered.receipts);assertEquals("$edited|PLANNED",recovered.record)
        tagged("objetivos-create-receipt").performScrollTo().assertIsDisplayed();capture("m02-recovered")
        authenticatedDetail();explicitChatFromDetail("m02-chat")
        assertEquals(identity,readIdentity());assertEquals(recovered,facts())
        persist("b",ids,identity,recovered)
        assertEquals(out.resolve("phase-a-facts.txt").readText(),out.resolve("phase-b-facts.txt").readText())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun m03ThemePriorityAndContextWithReceipt() {
        environment();assertFalse(Files.exists(writeRoot))
        val dark=requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()>1.5f
        shell("cmd uimode night "+if(dark) "yes" else "no")
        rule.waitUntil(45_000) {
            var ok=false
            rule.activityRule.scenario.onActivity { ok=(it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==
                (if(dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO) }
            ok
        }
        foreground();rule.activityRule.scenario.recreate();foreground();open();denied();consult()
        val identity=readIdentity()
        val row=tagged("objetivos-row-p002b-demo-objective").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag("objetivos-priority-p002b-demo-objective",useUnmergedTree=true).assertTextEquals("Prioridad normal")
        val bmp=row.captureToImage().asAndroidBitmap()
        val expected=FaroV5ProductPalette.attention.resolve(dark)
        var pixels=0
        for(y in 0 until bmp.height) for(x in 0 until bmp.width) {
            val q=bmp.getPixel(x,y)
            if(kotlin.math.abs(android.graphics.Color.red(q)-android.graphics.Color.red(expected))<=3 &&
                kotlin.math.abs(android.graphics.Color.green(q)-android.graphics.Color.green(expected))<=3 &&
                kotlin.math.abs(android.graphics.Color.blue(q)-android.graphics.Color.blue(expected))<=3) pixels++
        }
        assertTrue("rendered normal priority dot",pixels>=64)
        fun ratio(a:Int,b:Int):Float {
            val x=android.graphics.Color.luminance(a);val y=android.graphics.Color.luminance(b)
            return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)
        }
        val contrast=minOf(ratio(expected,FaroV5ProductPalette.card.resolve(dark)),ratio(expected,FaroV5ProductPalette.cardEnd.resolve(dark)))
        assertTrue("priority contrast",contrast>=3f)
        out.resolve("m03-priority.txt").writeText("dark=$dark pixels=$pixels contrast=$contrast")
        capture("m03-list")
        val emptyBefore = workspaceSnapshot()
        assertNull(emptyBefore.activeConversationId)
        authenticatedDetail()
        touch(hasTestTag("objetivos-chat") and hasClickAction())
        expect(title("FARO"))
        expect(hasText("Empezar una conversación") and hasClickAction())
        assertEquals(0, count(query))
        assertEquals(emptyBefore.activeConversationId, workspaceSnapshot().activeConversationId)
        assertEquals(emptyBefore.conversations.map { it.id }.toSet(),
            workspaceSnapshot().conversations.map { it.id }.toSet())
        assertFalse(Files.exists(writeRoot))
        open();denied();consult()
        prepare();commit();history(1)
        val id=receiptId();val immutable=facts();assertEquals(listOf(id),immutable.receipts)
        tagged("objetivos-create-receipt").performScrollTo().assertIsDisplayed();capture("m03-receipt")
        authenticatedDetail();explicitChatFromDetail("m03-chat")
        assertEquals(identity,readIdentity());assertEquals(immutable,facts())
        out.resolve("m03-receipt-identity.txt").writeText(id)
    }
}
