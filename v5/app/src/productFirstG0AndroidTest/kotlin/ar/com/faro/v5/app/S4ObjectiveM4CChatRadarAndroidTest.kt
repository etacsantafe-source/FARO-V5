package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.graphics.Bitmap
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
class S4ObjectiveM4CChatRadarAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val base get() = ctx.noBackupFilesDir.toPath()
    private val root get() = base.resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
    private val writeRoot get() = base.resolve(FaroV5ProductObjectiveWriteEnrollment.ROOT)
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val query = hasText("Consultar Objetivos en Chat") and hasClickAction()
    private val home = (hasText("Consultar Objetivos en Inicio") or hasContentDescription("Consultar Objetivos en Inicio")) and hasClickAction()
    private val first = "Objetivo vencido: Practicar dibujo técnico"
    private val all = hasText("Objetivo vencido: ", substring = true)
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(55_000) { count(m) > 0 }
    private fun absent() = rule.waitUntil(15_000) { count(all) == 0 }
    private fun touch(m: SemanticsMatcher, scroll: Boolean = true) {
        expect(m)
        rule.activityRule.scenario.onActivity { assertTrue("real foreground needed", it.hasWindowFocus()) }
        val node = rule.onNode(m)
        if (scroll) node.performScrollTo()
        node.performTouchInput { click() }
        rule.waitForIdle()
    }
    private fun navigate(tag: String) = touch(hasTestTag(tag) and hasClickAction(), false)
    private fun foreground() {
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var live = false
            rule.activityRule.scenario.onActivity { live = it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
            live
        }
    }
    private fun environment() {
        foreground()
        rule.activityRule.scenario.onActivity {
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),
                it.resources.configuration.fontScale,0.01f)
            assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
        }
    }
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
        touch(menu,false); touch(create,false)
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
        assertEquals(listOf(first), visible)
        expect(hasText("Cobertura parcial · 1 de 6 fuentes vigentes"))
        expect(hasText("objective:p002b-demo-objective:snapshot:",substring=true))
        expect(hasText("Objetivos DEV · copia de lectura (1 objetivo);", substring=true))
        assertEquals(0,count(hasText("Asunto vencido: ",substring=true)))
    }
    private fun hashes(root: Path): Map<String,List<Byte>> =
        if (!Files.isDirectory(root)) emptyMap() else Files.walk(root).use { tree ->
            tree.filter { Files.isRegularFile(it) && (it.fileName.toString().endsWith(".db") ||
                it.fileName.toString().endsWith("-wal") || it.fileName.toString().endsWith("-shm") || it.fileName.toString().endsWith("-journal")) }
                .toList().associate { root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList() }
        }
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}} }
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS)); instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val file=File(ctx.filesDir,"objetivos-m4c").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } } finally { bmp.recycle() }
    }

    private fun openObjectives() {
        navigate("d14-nav-MORE"); touch(hasText("Objetivos") and hasClickAction())
        expect(hasTestTag("objetivos-m3"))
        expect(hasText("Consulta no autorizada"))
        assertEquals(0,count(hasTestTag("objetivos-m4a-coverage")))
    }
    private fun openAuthenticatedDetail() {
        touch(hasTestTag("objetivos-m4a-consult") and hasClickAction())
        expect(hasTestTag("objetivos-m4a-coverage"))
        touch(hasTestTag("objetivos-row-p002b-demo-objective") and hasClickAction())
        expect(hasTestTag("objetivos-detail-title") and hasText("Practicar dibujo técnico"))
        rule.onNodeWithTag("objetivos-progress").assertIsNotEnabled()
        rule.onNodeWithTag("objetivos-edit").assertIsNotEnabled()
        rule.onNodeWithTag("objetivos-chat").assertIsEnabled()
    }

    @Test fun c01ExplicitDetailChatNoMutation() {
        environment()
        assertNull(selected().activeConversationId)
        assertEquals(0,count(query)); absent()
        openObjectives(); openAuthenticatedDetail()
        val readBefore=hashes(root)
        assertTrue(readBefore.size >= 5)
        assertFalse(Files.exists(writeRoot))
        touch(hasTestTag("objetivos-chat") and hasClickAction())
        expect(hasTestTag("ux01-title") and hasText("FARO"))
        assertNull("navigation must not select or create a Chat",selected().activeConversationId)
        assertEquals(0,count(query)); absent()
        newChat(); absent()
        val messageCount=messages()
        rule.onNode(query).performScrollTo(); capture("c01-no-query")
        touch(query); ranked(); rule.onNodeWithText(first).performScrollTo(); capture("c01-ranked")
        assertEquals(messageCount,messages()); assertEquals(readBefore,hashes(root)); assertFalse(Files.exists(writeRoot))
        rule.onNode(hasText("objective:p002b-demo-objective:snapshot:",substring=true)).performScrollTo(); capture("c01-trace")
        touch(hasText("Cerrar consulta") and hasClickAction()); absent()
    }

    @Test fun c02SelectionRecreateAndNavigationRevoke() {
        environment(); openChat(); val original=selected().activeConversationId
        touch(query); ranked()
        // P0 intentionally reuses a truly empty active Chat. The same-ID gesture
        // must still revoke the query instead of preserving its old admission.
        fun drawerHidden(): Boolean = count(create)==0 ||
            runCatching { rule.onNode(create).assertIsNotDisplayed(); true }.getOrDefault(false)
        fun pressNewFromDrawer() {
            touch(menu,false)
            rule.waitUntil(45_000) { runCatching { rule.onNode(create).assertIsDisplayed(); true }.getOrDefault(false) }
            touch(create,false)
            rule.waitUntil(45_000) { drawerHidden() }
        }
        try {
            pressNewFromDrawer()
            assertEquals("empty Chat must reuse exact identity",original,selected().activeConversationId)
            expect(query)
            absent() // must separately observe revocation, not just a hidden drawer
            touch(query); ranked()
        rule.onNodeWithText(first).performScrollTo(); capture("c02-reused")
        // A persisted user draft makes that Chat ineligible for empty reuse.
        touch(hasText("Cerrar consulta") and hasClickAction()); absent()
        val originalId=checkNotNull(original)
        val draftText="Borrador sintético M4C sin enviar"
        val editor=hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
        val input=rule.onNode(editor).performScrollTo()
        input.performTouchInput { click() }
        input.performTextReplacement(draftText); rule.waitForIdle()
        fun savedDraft(): String? {
            val s=session()
            return kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { s.composerPort.read(originalId)?.text }
        }
        assertEquals(draftText,rule.onNode(editor).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        // ProductFirst deliberately does not autosave. Use the canonical explicit
        // save gesture (same as Chat D13 M5), after the real IME has settled.
        var stable: Long?=null
        rule.waitUntil(45_000) {
            var hidden=false
            rule.activityRule.scenario.onActivity {
                val decor=it.window.decorView
                if(decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==true)
                    it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(decor.windowToken,0)
                hidden=it.hasWindowFocus() && decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false
            }
            if(!hidden)stable=null
            if(hidden && stable==null)stable=android.os.SystemClock.elapsedRealtime()
            hidden && android.os.SystemClock.elapsedRealtime()-requireNotNull(stable)>=600
        }
        val save=hasText("Guardar borrador") and hasClickAction() and isEnabled()
        expect(save)
        rule.onNode(save).performScrollTo().assertIsDisplayed().performClick(); rule.waitForIdle()
        rule.waitUntil(45_000) { runCatching { savedDraft()==draftText }.getOrDefault(false) }
        assertEquals(draftText,rule.onNode(editor).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text)
        touch(query); ranked()
        pressNewFromDrawer()
        rule.waitUntil(55_000) { runCatching { selected().activeConversationId.let { it!=null && it!=original } }.getOrDefault(false) }
        assertNotEquals(original,selected().activeConversationId); expect(query); absent()
        assertEquals(draftText,savedDraft())
        rule.onNode(query).performScrollTo(); capture("c02-switched")
        touch(query); ranked()
        navigate("d14-nav-INICIO"); absent()
        navigate("d14-nav-CHAT"); expect(query); absent()
        touch(query); ranked()
        rule.activityRule.scenario.recreate(); foreground(); navigate("d14-nav-CHAT")
        expect(query); absent(); touch(query); ranked()
        assertFalse(Files.exists(writeRoot))
        } catch (failure: Throwable) {
            runCatching { capture("b01-before-cleanup") }
            android.util.Log.e("FaroP002BDev","M4C c02 diagnostic: drawerHidden=${drawerHidden()}, drawerNodes=${count(create)}, queryNodes=${count(query)}, findings=${count(all)}, sameOriginal=${runCatching { selected().activeConversationId==original }.getOrDefault(false)}")
            throw failure
        }
    }

    @Test fun c03TamperedOriginRevokesAndDenies() {
        environment(); openChat(); touch(query); ranked()
        val witness=base.resolve(FaroV5ProductObjectiveSyntheticEnrollment.RECORD)
        val authentic=Files.readAllBytes(witness)
        try {
            Files.write(witness,"invalid synthetic witness".toByteArray())
            absent()
            touch(query)
            expect(hasText("Cobertura no disponible",substring=true) or hasText("Radar no disponible"))
            assertEquals(0,count(all)); assertFalse(Files.exists(writeRoot))
        } finally { Files.write(witness,authentic) }
    }

    @Test fun c04IndependentSourcesAfterChat() {
        environment(); openChat(); touch(query); ranked(); val before=hashes(root)
        val matterQuery=hasText("Consultar Asuntos en Chat") and hasClickAction()
        expect(matterQuery); touch(matterQuery); absent()
        expect(hasText("Asunto vencido: Asunto demo 1"))
        touch(query); ranked() // total visible Radar limited; source gesture revokes the previous source.
        navigate("d14-nav-INICIO"); absent(); touch(home); expect(hasText(first))
        // The previously certified Home deadline selector may create the known empty
        // WAL/SHM pair, which the sealed detail reader explicitly authenticates.
        val afterHome = hashes(root)
        assertTrue(afterHome.keys.containsAll(before.keys))
        before.forEach { (name,value) -> assertEquals("sealed bytes changed: $name",value,afterHome[name]) }
        val added = afterHome.keys - before.keys
        if (added.isNotEmpty()) {
            val wal = added.single { it.endsWith("/reality.db-wal") }
            val shm = wal.removeSuffix("-wal") + "-shm"
            assertEquals(setOf(wal,shm),added)
            assertEquals(0L,Files.size(root.resolve(wal)))
            assertTrue(Files.size(root.resolve(shm)) in 1L..(4L*1024*1024))
            assertEquals(MessageDigest.getInstance("SHA-256").digest(byteArrayOf()).toList(),afterHome[wal])
        }
        openObjectives(); absent(); openAuthenticatedDetail()
        touch(hasTestTag("objetivos-chat") and hasClickAction())
        expect(query); absent()
        touch(query); ranked()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        foreground(); navigate("d14-nav-CHAT"); expect(query); absent()
        assertEquals(afterHome,hashes(root)); assertFalse(Files.exists(writeRoot))
    }
}
