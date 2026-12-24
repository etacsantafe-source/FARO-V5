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
class S4MatterM4B1CreateAndroidTest {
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
            runCatching { capture("b01-before-cleanup") }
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
    @Test fun b01CreateReviewApplyAndOriginalReceipt() {
        environment(); open(); assertFalse(Files.exists(writeRoot))
        assertNull("fresh launch must not create a chat", workspaceSnapshot().activeConversationId)
        denied(); consult()
        val before=materialHashes()
        prepare()
        assertTrue(Files.exists(writeRoot))
        tagged("asuntos-create-title").assertTextEquals("Asunto integracion DEV")
        tagged("asuntos-create-status").performScrollTo(); capture("b01-pending")
        click("asuntos-create-approve"); state("APPROVED")
        tagged("asuntos-create-apply").performScrollTo(); capture("b01-approved")
        click("asuntos-create-apply"); state("COMMITTED")
        val original=receipt(); assertFalse(original.contains("no verificado"))
        tagged("asuntos-create-receipt").performScrollTo(); capture("b01-committed")
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult"); state("COMMITTED"); assertEquals(original,receipt())
        assertEquals(before,materialHashes())
    }

    @Test fun b02NavigationAndRecreationRequireFreshGesture() {
        environment();open();prepare()
        click("d14-nav-CHAT");expect(title("FARO"))
        assertEquals(0,count(hasTestTag("asuntos-create-review")))
        open();assertEquals(0,count(hasTestTag("asuntos-create-review")))
        click("asuntos-create-consult");state("PENDING")
        rule.activityRule.scenario.recreate(); foreground(); open()
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult");state("PENDING")
        commit()
    }

    @Test fun b03TamperedWitnessNeverReplaysApply() {
        environment();open();prepare();commit()
        val original=receipt()
        val witness=ctx.noBackupFilesDir.toPath().resolve("faro-asuntos-m4b1-matter-create-intent-v1.witness")
        val genuine=Files.readAllBytes(witness)
        click("d14-nav-CHAT");open()
        try {
            Files.write(witness, "invalid".toByteArray())
            click("asuntos-create-consult"); expect(hasTestTag("asuntos-create-error"))
            assertEquals(0,count(hasTestTag("asuntos-create-receipt")))
            assertEquals(0,count(hasTestTag("asuntos-create-apply")))
            click("asuntos-create-recover");expect(hasTestTag("asuntos-create-error"))
        } finally { Files.write(witness,genuine) }
        click("asuntos-create-consult");state("COMMITTED");assertEquals(original,receipt())
    }

    @Test fun b04RadarAndReadRemainIndependent() {
        environment();click("d14-nav-INICIO")
        val query=hasText("Consultar Asuntos en Inicio") and hasClickAction()
        expect(query);touch(query);expect(hasText("Asunto vencido: Asunto demo 1"))
        touch(hasText("Abrir Asunto demo 1") and hasClickAction())
        assertEquals(0,count(hasTestTag("asuntos-new")))
        val exact=hasText("Consultar Radar de este asunto") and hasClickAction()
        expect(exact);touch(exact);expect(hasText("Asunto seleccionado: Asunto demo 1"))
        click("d14-nav-CHAT");open();denied();consult()
        assertFalse(Files.exists(writeRoot))
        assertEquals(0,count(hasTestTag("asuntos-create-review")))
    }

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
        val file=File(ctx.filesDir,"asuntos-m4b1").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }
}
