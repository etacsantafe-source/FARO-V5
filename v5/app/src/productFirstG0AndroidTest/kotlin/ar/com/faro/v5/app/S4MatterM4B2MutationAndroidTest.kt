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
class S4MatterM4B2MutationAndroidTest {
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
    @Test fun b01EditTransitionSnoozeUndoOriginalReceipts() {
        environment(); open(); prepare(); commit(); history(1)
        val first = receipt()
        edit(); tagged("asuntos-create-status").performScrollTo(); capture("b01-pending")
        click("asuntos-create-approve"); state("APPROVED"); tagged("asuntos-create-apply").performScrollTo(); capture("b01-approved")
        click("asuntos-create-apply"); state("COMMITTED"); history(2); assertNotEquals(first, receipt())
        tagged("asuntos-create-title").assertTextEquals("Asunto editado DEV")
        click("asuntos-mutation-transition"); click("asuntos-mutation-target-IN_PROGRESS")
        inputMutation("asuntos-mutation-reason", "En seguimiento"); submitMutation(); commit(); history(3)
        expect(hasTestTag("asuntos-mutation-matter-status") and hasText("IN_PROGRESS"))
        click("asuntos-mutation-snooze"); inputMutation("asuntos-mutation-due", "2027-02-01")
        inputMutation("asuntos-mutation-reason", "Posponer"); submitMutation(); commit(); history(4)
        click("asuntos-mutation-undo"); state("PENDING"); commit(); history(5)
        assertEquals(0,count(hasTestTag("asuntos-mutation-undo")))
        expect(hasText("Revisión: 2027-01-03 · Vence: 2027-01-04"))
        tagged("asuntos-create-receipt").performScrollTo(); capture("b01-committed")
        val last = receipt()
        click("asuntos-create-consult"); state("COMMITTED"); history(5); assertEquals(last, receipt())
    }
    @Test fun b02NavigationRecreationAndFreshReview() {
        environment(); open(); prepare(); commit(); edit()
        click("d14-nav-CHAT"); expect(title("FARO")); open()
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-consult"); state("PENDING")
        rule.activityRule.scenario.recreate(); foreground(); open()
        click("asuntos-create-consult"); state("PENDING"); commit(); history(2)
        val saved = receipt()
        rule.activityRule.scenario.recreate(); foreground(); open()
        click("asuntos-create-consult"); state("COMMITTED"); history(2); assertEquals(saved, receipt())
    }
    @Test fun b03TamperedMutationWitnessNeverReplays() {
        environment(); open(); prepare(); commit(); edit(); commit(); history(2)
        val witness = ctx.noBackupFilesDir.toPath().resolve("faro-asuntos-m4b2-mutation-2.witness")
        assertTrue(Files.isRegularFile(witness))
        val bytes = Files.readAllBytes(witness)
        Files.write(witness, bytes.also { it[0] = (it[0].toInt() xor 1).toByte() })
        click("asuntos-create-consult"); expect(hasTestTag("asuntos-create-error"))
        assertEquals(0,count(hasTestTag("asuntos-create-apply")))
        click("asuntos-create-recover"); expect(hasTestTag("asuntos-create-error"))
        assertEquals(0,count(hasTestTag("asuntos-mutation-edit")))
        assertFalse(Files.exists(ctx.noBackupFilesDir.toPath().resolve("faro-asuntos-m4b2-mutation-3.witness")))
    }
    @Test fun b04ReadAndMutationRemainIndependent() {
        environment(); open(); denied(); consult()
        val before = materialHashes()
        prepare(); commit(); edit(); commit(); history(2)
        assertEquals(before, materialHashes())
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0,count(hasTestTag("asuntos-mutation-edit")))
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
        val file=File(ctx.filesDir,"asuntos-m4b2").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }
}
