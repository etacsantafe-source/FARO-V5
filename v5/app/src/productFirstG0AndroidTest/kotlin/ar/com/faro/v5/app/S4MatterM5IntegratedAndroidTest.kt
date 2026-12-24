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
class S4MatterM5IntegratedAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterSyntheticEnrollment.ROOT)
    private val coverage = hasTestTag("asuntos-m4a-coverage")
    private val consulta = "asuntos-m4a-consult"

    private val writeRoot get() = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterWriteEnrollment.ROOT)
    private fun state(value: String) = expect(hasTestTag("asuntos-create-status") and hasText(value))
    private fun prepare() {
        click("asuntos-new")
        fun input(tag: String, value: String) {
            val node = tagged(tag).performScrollTo()
            node.performClick()
            node.performTextReplacement(value)
            rule.waitForIdle()
            assertEquals("canonical visible field $tag", value,
                node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        }
        input("asuntos-create-input-title", "Asunto integracion DEV")
        input("asuntos-create-input-detail", "Prueba sintetica aislada")
        input("asuntos-create-input-review", "2027-01-03")
        input("asuntos-create-input-due", "2027-01-04")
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
        touch(hasTestTag("asuntos-create-submit") and hasClickAction())
        try {
            rule.waitUntil(55_000) {
                count(hasTestTag("asuntos-create-needs-chat")) > 0 ||
                    count(hasTestTag("asuntos-create-status") and hasText("PENDING")) > 0 ||
                    count(hasTestTag("asuntos-create-error")) > 0
            }
            if (count(hasTestTag("asuntos-create-needs-chat")) > 0) {
                assertFalse("no provisioning without canonical chat", Files.exists(writeRoot))
                assertEquals(0, count(hasTestTag("asuntos-create-review")))
                touch(hasTestTag("asuntos-create-chat") and hasClickAction())
                expect(hasTestTag("asuntos-create-chat-ready"))
                assertFalse("chat gesture is not Review nor root provisioning", Files.exists(writeRoot))
                assertEquals(0, count(hasTestTag("asuntos-create-review")))
                assertEquals(0, count(hasTestTag("asuntos-create-chat")))
                val created = workspaceSnapshot()
                assertEquals(1, created.conversations.count { !it.archived })
                assertNotNull(created.activeConversationId)
                assertFalse(created.conversations.any { it.hasPendingReview })
                touch(hasTestTag("asuntos-create-submit") and hasClickAction())
            }
            rule.waitUntil(55_000) {
                count(hasTestTag("asuntos-create-status") and hasText("PENDING")) > 0 ||
                    count(hasTestTag("asuntos-create-error")) > 0
            }
            check(count(hasTestTag("asuntos-create-status") and hasText("PENDING")) > 0) { "PENDING not proven" }
        } catch (failure: Throwable) {
            runCatching { capture("m01-before-cleanup") }
            val error = rule.onAllNodes(hasTestTag("asuntos-create-error")).fetchSemanticsNodes().firstOrNull()
            android.util.Log.e("FaroMatterM4B1", "Submit diagnostic: error-present=${error != null}, " +
                "busy=${count(hasTestTag("asuntos-create-busy"))}, review=${count(hasTestTag("asuntos-create-review"))}, " +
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
        click("asuntos-create-approve"); state("APPROVED")
        click("asuntos-create-apply"); state("COMMITTED")
        expect(hasTestTag("asuntos-create-receipt"))
    }
    private fun receipt(): String = tagged("asuntos-create-receipt").fetchSemanticsNode().config[
        androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
    private fun inputMutation(tag: String, value: String) {
        val node = tagged(tag).performScrollTo()
        node.performClick(); node.performTextReplacement(value); rule.waitForIdle()
        assertEquals(value, node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
    }
    private fun submitMutation() {
        rule.activityRule.scenario.onActivity { it.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
        rule.waitUntil(10_000) {
            var ready = false
            rule.activityRule.scenario.onActivity { ready = it.hasWindowFocus() && it.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == false }
            ready
        }
        touch(hasTestTag("asuntos-mutation-submit") and hasClickAction())
        state("PENDING")
    }
    private fun edit() {
        click("asuntos-mutation-edit")
        inputMutation("asuntos-mutation-title", "Asunto editado DEV")
        inputMutation("asuntos-mutation-reason", "Corrección sintética")
        submitMutation()
    }
    private fun history(n: Int) = expect(hasTestTag("asuntos-mutation-history") and hasText("Historial: $n recibos verificados"))
    private fun materialHashes(): Map<String,List<Byte>> =
        if (!Files.isDirectory(root)) emptyMap() else Files.walk(root).use { tree ->
            tree.filter {
                val name=it.fileName.toString()
                Files.isRegularFile(it) && (name.endsWith(".db") || name.endsWith("-wal") || name.endsWith("-shm"))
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
        assertEquals(0,count(hasText("Asunto demo 1")))
        tagged("asuntos-new").assertIsEnabled()
    }
    private fun consult() { click(consulta);expect(coverage);expect(hasTestTag("asuntos-row-p0c-matter-1")) }
    private fun open() {
        foreground()
        if(count(title("Asuntos"))==0 || count(hasTestTag("asuntos-m3"))==0) {
            click("d14-nav-MORE");touch(hasText("Asuntos") and hasClickAction())
        }
        expect(title("Asuntos"));expect(hasTestTag("asuntos-m3"))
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
        val file=File(ctx.filesDir,"asuntos-m5").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }

    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val query = hasText("Consultar Asuntos en Chat") and hasClickAction()
    private val home = (hasText("Consultar Asuntos en Inicio") or hasContentDescription("Consultar Asuntos en Inicio")) and hasClickAction()
    private val first = "Asunto vencido: Asunto demo 1"
    private val all = hasText("Asunto vencido: Asunto demo ", substring = true)
    private fun absent() = rule.waitUntil(15_000) { count(all) == 0 }
    private fun radarTouch(m: SemanticsMatcher, scroll: Boolean = true) {
        expect(m)
        rule.activityRule.scenario.onActivity { assertTrue("real foreground needed", it.hasWindowFocus()) }
        val node = rule.onNode(m)
        if (scroll) node.performScrollTo()
        node.performTouchInput { click() }
        rule.waitForIdle()
    }
    private fun navigate(tag: String) = radarTouch(hasTestTag(tag) and hasClickAction(), false)
    private fun session(): FaroV5V2CoreDevAuthority.Session {
        val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        var result: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { result = field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return checkNotNull(result)
    }
    private fun selected(): ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSnapshot {
        val s = session()
        return kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { s.workspaceReadPort.readSnapshot() }
    }
    private fun messages(): Int {
        val s = session()
        return kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val id = checkNotNull(s.workspaceReadPort.readSnapshot().activeConversationId)
            checkNotNull(s.timelineReadPort.readTimeline(id)).messages.size
        }
    }
    private fun newChat() {
        val before = selected().activeConversationId
        radarTouch(menu,false); radarTouch(create,false)
        rule.waitUntil(55_000) { runCatching { selected().activeConversationId.let { it != null && it != before } }.getOrDefault(false) }
        expect(query)
    }
    private fun openChat() {
        navigate("d14-nav-CHAT")
        if (selected().activeConversationId == null) newChat() else expect(query)
    }
    private fun ranked() {
        expect(hasText(first))
        val visible = rule.onAllNodes(all).fetchSemanticsNodes().map {
            it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        }
        assertEquals((1..4).map { "Asunto vencido: Asunto demo $it" }, visible)
        expect(hasText("Cobertura parcial · 1 de 6 fuentes vigentes"))
        expect(hasText("matter:p0c-matter-1:snapshot:",substring=true))
        expect(hasText("Atención prioritaria",substring=true))
        assertEquals(0,count(hasText("Abrir Asunto demo 1")))
    }
    private val out get() = File(ctx.filesDir, "asuntos-m5").apply { mkdirs() }
    private val base get() = ctx.noBackupFilesDir.toPath()
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun textOf(tag: String): String = tagged(tag).fetchSemanticsNode().config[
        androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
    private fun ids(n: Int): List<String> = (0 until n).map { index ->
        val label = textOf("asuntos-mutation-receipt-$index")
        assertTrue(label.startsWith("${index+1}. "))
        label.substringAfter(". ").also { assertTrue(it.isNotBlank()) }
    }
    private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
    private fun readIdentity(): List<String> {
        assertNotEquals(root.toFile().canonicalPath, writeRoot.toFile().canonicalPath)
        val entries = materialHashes().filterKeys { it.endsWith(".db") }
        assertTrue("five original stores", entries.size >= 5)
        return entries.toSortedMap().map { (name, bytes) ->
            "READ/$name " + bytes.joinToString("") { "%02x".format(it) }
        } + "READ/witness " + digest(Files.readAllBytes(base.resolve(FaroV5ProductMatterSyntheticEnrollment.RECORD)))
    }
    // Read only a stable scratch copy including WAL, never open the original database.
    private data class Facts(val receiptIds: List<String>, val title: String, val history: List<String>, val other: List<String>)
    private fun facts(): Facts {
        val generation = Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_GENERATION
        val selected = writeRoot.resolve("generations/generation-"+digest(generation.toByteArray(Charsets.UTF_8)))
        val dbFile = selected.resolve("reality.db")
        assertTrue(Files.isRegularFile(dbFile))
        fun signature() = listOf("reality.db","reality.db-wal").filter { Files.exists(selected.resolve(it)) }
            .associateWith { digest(Files.readAllBytes(selected.resolve(it))) }
        val sig = signature()
        val scratch = Files.createTempDirectory(ctx.cacheDir.toPath(), "matter-m5-observer-")
        try {
            for (name in sig.keys) Files.copy(selected.resolve(name),scratch.resolve(name))
            assertEquals(sig,signature())
            return android.database.sqlite.SQLiteDatabase.openDatabase(scratch.resolve("reality.db").toString(),null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
                fun rows(sql: String) = db.rawQuery(sql,null).use { cursor ->
                    buildList { while(cursor.moveToNext()) add((0 until cursor.columnCount).joinToString("|") { when(cursor.getType(it)) { android.database.Cursor.FIELD_TYPE_BLOB -> digest(cursor.getBlob(it)); android.database.Cursor.FIELD_TYPE_NULL -> "NULL"; else -> cursor.getString(it) } }) }
                }
                val target = "asuntos-m4b1-created-dev"
                val title = rows("SELECT title FROM matter_record WHERE matter_id='$target'").single()
                assertEquals(listOf(target), rows("SELECT matter_id FROM matter_record"))
                val receipts = rows("SELECT receipt_id FROM execution_receipt ORDER BY receipt_id")
                assertEquals(receipts.size, rows("SELECT a.transaction_id FROM apply_attempt a JOIN execution_receipt r USING(transaction_id) WHERE a.state='COMMITTED' AND a.plan_fingerprint=r.plan_fingerprint").size)
                assertEquals(emptyList<String>(), rows("SELECT effect_id FROM reality_outbox"))
                val otherTables = rows("SELECT name FROM sqlite_schema WHERE type='table' AND (name LIKE 'finance_%' OR name LIKE 'household_%' OR name LIKE 'objective_%') ORDER BY name")
                val other = otherTables.map { t ->
                    require(t.matches(Regex("[a-z_0-9]+")))
                    val values = rows("SELECT * FROM $t").sorted()
                    "$t "+digest(values.joinToString("\n").toByteArray())
                }
                assertTrue(otherTables.any { it.startsWith("finance_") } && otherTables.any { it.startsWith("household_") })
                Facts(receipts,title,rows("SELECT kind FROM matter_history WHERE matter_id='$target' ORDER BY sequence"),other)
            }.also { assertEquals(sig,signature()) }
        } finally { scratch.toFile().deleteRecursively() }
    }
    private fun persistFacts(label: String, ids: List<String>, identity: List<String>, f: Facts) {
        out.resolve("phase-$label-process.txt").writeText(android.os.Process.myPid().toString())
        out.resolve("phase-$label-receipts.txt").writeText(ids.joinToString("\n",postfix="\n"))
        out.resolve("phase-$label-root-identities.txt").writeText(identity.joinToString("\n",postfix="\n"))
        out.resolve("phase-$label-facts.txt").writeText((listOf(f.title)+f.history+f.receiptIds+f.other).joinToString("\n",postfix="\n"))
    }
    // Integrated path only. Establish main-thread draw completion before another
    // semantics interrogation. Do not catch/suppress a runtime exception.
    private fun stage(label: String) {
        android.util.Log.i("FaroMatterM4B1","M5 stage: $label")
    }
    private fun settled(label: String) {
        stage("$label settling")
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.activityRule.scenario.onActivity {
            check(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())
            val c=android.view.Choreographer.getInstance()
            c.postFrameCallback { c.postFrameCallback { frames.countDown() } }
        }
        check(frames.await(8,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        stage("$label settled")
    }
    private fun exactRadarFromHome() {
        stage("home navigation")
        navigate("d14-nav-INICIO"); settled("home navigation"); absent()
        stage("home query")
        radarTouch(home); settled("home query"); expect(hasText(first))
        stage("exact accessible Home open")
        val exactOpen=(hasText("Abrir Asunto demo 1") or hasContentDescription("Abrir Asunto demo 1")) and hasClickAction()
        expect(exactOpen)
        rule.activityRule.scenario.onActivity { assertTrue(it.hasWindowFocus()) }
        rule.onNode(exactOpen).performScrollTo().assertIsDisplayed().performClick()
        settled("exact accessible Home open")
        expect(hasText("Consultar Radar de este asunto") and hasClickAction())
        assertEquals(0,count(coverage))
        assertEquals(0,count(hasText("Asunto seleccionado: Asunto demo 1")))
        stage("exact matter query")
        radarTouch(hasText("Consultar Radar de este asunto") and hasClickAction()); settled("exact matter query")
        expect(hasText("Asunto seleccionado: Asunto demo 1"))
        assertEquals(0,count(hasText("Asunto seleccionado: Asunto demo 2")))
    }

    @Test fun m01IntegratedCreateEditAndIndependentRead() {
        stage("m01 startup"); environment(); settled("startup"); assertFalse(Files.exists(writeRoot)); assertFalse(out.resolve("phase-a-process.txt").exists())
        exactRadarFromHome(); val identity = readIdentity()
        stage("independent Chat navigation"); openChat(); settled("Chat navigation"); absent(); val chat = checkNotNull(selected().activeConversationId)
        val priorMessages=messages(); stage("Chat query"); radarTouch(query); settled("Chat query"); ranked()
        assertEquals(priorMessages,messages())
        rule.onNodeWithText(first).performScrollTo().assertIsDisplayed(); capture("m01-chat")
        stage("generic Asuntos navigation"); open(); settled("Asuntos navigation"); denied(); consult(); settled("generic Asuntos read"); val readBefore=materialHashes()
        stage("create review"); prepare(); assertEquals(chat,selected().activeConversationId); stage("create Apply"); commit(); history(1)
        val firstId = ids(1).single()
        assertEquals("Recibo: $firstId",receipt())
        val f1=facts(); assertEquals(listOf(firstId),f1.receiptIds); assertEquals(listOf("CREATED"),f1.history)
        stage("edit Review"); edit(); click("asuntos-create-approve"); state("APPROVED")
        tagged("asuntos-create-apply").performScrollTo().assertIsDisplayed(); capture("m01-approved")
        stage("approved departure"); navigate("d14-nav-CHAT"); settled("approved departure"); absent(); assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        stage("fresh Asuntos admission"); open(); settled("fresh Asuntos admission"); denied(); assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult")
        expect(hasTestTag("asuntos-create-status") and (hasText("APPROVED") or hasText("PENDING")))
        if(count(hasTestTag("asuntos-create-approve"))>0) { click("asuntos-create-approve"); state("APPROVED") }
        stage("edit Apply"); click("asuntos-create-apply"); state("COMMITTED"); history(2)
        val second=ids(2); assertEquals(firstId,second.first()); assertEquals(2,second.distinct().size)
        tagged("asuntos-create-title").assertTextEquals("Asunto editado DEV")
        val f2=facts(); assertEquals(second.sorted(),f2.receiptIds); assertEquals("Asunto editado DEV",f2.title)
        assertEquals(listOf("CREATED","EDITED"),f2.history); assertEquals(f1.other,f2.other)
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult"); state("COMMITTED"); history(2); assertEquals(second,ids(2)); assertEquals(f2,facts())
        tagged("asuntos-create-receipt").performScrollTo().assertIsDisplayed(); capture("m01-committed")
        assertEquals(identity,readIdentity()); assertEquals(readBefore,materialHashes())
        assertEquals(chat,selected().activeConversationId)
        persistFacts("a",second,identity,f2); stage("m01 completed")
    }

    @Test fun m02ColdRestartSameOriginalReceipts() {
        environment(); val oldPid=out.resolve("phase-a-process.txt").readText()
        assertNotEquals(oldPid,android.os.Process.myPid().toString())
        val originalIds=out.resolve("phase-a-receipts.txt").readLines()
        assertEquals(2,originalIds.distinct().size)
        val identity=out.resolve("phase-a-root-identities.txt").readLines()
        assertEquals(identity,readIdentity())
        open(); denied(); assertEquals(0,count(hasTestTag("asuntos-create-receipt")))
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult"); state("COMMITTED"); history(2)
        assertEquals(originalIds,ids(2)); assertEquals("Recibo: ${originalIds.last()}",receipt())
        val recovered=facts()
        assertEquals(originalIds.sorted(),recovered.receiptIds)
        assertEquals("Asunto editado DEV",recovered.title)
        assertEquals(listOf("CREATED","EDITED"),recovered.history)
        tagged("asuntos-create-title").performScrollTo().assertIsDisplayed(); capture("m02-recovered")
        openChat(); absent()
        radarTouch(query); ranked(); rule.onNode(hasText("matter:p0c-matter-4:snapshot:",substring=true)).performScrollTo().assertIsDisplayed(); capture("m02-chat")
        assertEquals(identity,readIdentity()); assertEquals(recovered,facts())
        persistFacts("b",originalIds,identity,recovered)
        assertEquals(out.resolve("phase-a-facts.txt").readText(),out.resolve("phase-b-facts.txt").readText())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun m03FocusExpiryAndPriorityAccessibility() {
        environment(); assertFalse(Files.exists(writeRoot))
        val dark=requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()>1.5f
        shell("cmd uimode night "+if(dark) "yes" else "no")
        rule.waitUntil(45_000) {
            var ok=false
            rule.activityRule.scenario.onActivity {
                ok=(it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==
                    (if(dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            ok
        }
        foreground(); rule.activityRule.scenario.recreate(); foreground()
        open(); denied(); consult()
        val identity=readIdentity()
        val row=tagged("asuntos-row-p0c-matter-1").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag("asuntos-priority-p0c-matter-1",useUnmergedTree=true).assertTextEquals("Prioridad no registrada")
        val bmp=row.captureToImage().asAndroidBitmap()
        val expected=FaroV5ProductPalette.unavailable.resolve(dark)
        var pixels=0
        for(y in 0 until bmp.height) for(x in 0 until bmp.width) {
            val q=bmp.getPixel(x,y)
            if(kotlin.math.abs(android.graphics.Color.red(q)-android.graphics.Color.red(expected))<=3 &&
                kotlin.math.abs(android.graphics.Color.green(q)-android.graphics.Color.green(expected))<=3 &&
                kotlin.math.abs(android.graphics.Color.blue(q)-android.graphics.Color.blue(expected))<=3) pixels++
        }
        assertTrue("rendered unknown priority dot",pixels>=64)
        fun ratio(a:Int,b:Int):Float {
            val x=android.graphics.Color.luminance(a); val y=android.graphics.Color.luminance(b)
            return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)
        }
        val contrast=minOf(ratio(expected,FaroV5ProductPalette.card.resolve(dark)),ratio(expected,FaroV5ProductPalette.cardEnd.resolve(dark)))
        assertTrue("priority contrast",contrast>=3f)
        out.resolve("m03-priority.txt").writeText("dark=$dark pixels=$pixels contrast=$contrast")
        capture("m03-list")
        tagged("asuntos-row-p0c-matter-6").performScrollTo().assertIsDisplayed()
        openChat(); absent()
        val focusStart=android.os.SystemClock.elapsedRealtime()
        radarTouch(query); ranked()
        shell("cmd statusbar expand-notifications")
        try {
            rule.waitUntil(12_000) {
                var lost=false;rule.activityRule.scenario.onActivity {lost=!it.hasWindowFocus()};lost
            }
            out.resolve("m03-focus-lost-ms.txt").writeText((android.os.SystemClock.elapsedRealtime()-focusStart).toString())
        } finally { shell("cmd statusbar collapse") }
        foreground(); absent()
        assertTrue("focus revocation precedes TTL",android.os.SystemClock.elapsedRealtime()-focusStart<60_000L)
        rule.onNode(query).performScrollTo().assertIsDisplayed(); capture("m03-focus-revoked")
        val start=android.os.SystemClock.elapsedRealtime()
        radarTouch(query); ranked()
        rule.waitUntil(85_000) { count(all)==0 }
        val elapsed=android.os.SystemClock.elapsedRealtime()-start
        assertTrue("real query expiration: $elapsed",elapsed>=60_000L)
        out.resolve("m03-elapsed-ms.txt").writeText(elapsed.toString())
        radarTouch(query); ranked()
        rule.onNodeWithText(first).performScrollTo().assertIsDisplayed(); capture("m03-fresh")
        navigate("d14-nav-INICIO"); absent(); radarTouch(home); expect(hasText(first))
        openChat(); absent()
        assertEquals(identity,readIdentity()); assertFalse(Files.exists(writeRoot))
    }
}
