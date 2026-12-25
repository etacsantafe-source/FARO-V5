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
class S4ObjectiveM4B2MutationAndroidTest {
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
            runCatching { capture("b01-before-cleanup") }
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
    private fun create() { environment(); open(); prepare(); commit() }
    private fun newReceipt(prior: String): String {
        state("PENDING")
        click("objetivos-create-approve");state("APPROVED")
        click("objetivos-create-apply");state("COMMITTED")
        val next=receipt()
        assertNotEquals(prior,next)
        assertFalse(next.contains("no verificado"))
        click("objetivos-create-consult");state("COMMITTED");assertEquals(next,receipt())
        return next
    }
    private fun edit(name: String) {
        click("objetivos-m4b2-edit");input("objetivos-m4b2-title", name);mutationSubmit()
    }
    private fun status(target: String) {
        click("objetivos-m4b2-lifecycle");click("objetivos-m4b2-state-$target")
        input("objetivos-m4b2-reason", "Confirmación sintética");mutationSubmit()
    }
    @Test fun c01EditLifecycleProgressCorrectionAndPlanOriginalReceipts() {
        environment(); open(); val before=materialHashes(); prepare(); commit()
        var previous=receipt()
        edit("Objetivo modificado DEV"); previous=newReceipt(previous)
        tagged("objetivos-create-title").assertTextEquals("Objetivo modificado DEV")
        status("ACTIVE");previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-state") and hasText("Estado confirmado: En curso"))
        click("objetivos-m4b2-add-progress")
        input("objetivos-m4b2-date","2026-12-24")
        input("objetivos-m4b2-explanation","Avance original")
        input("objetivos-m4b2-reading","2500");mutationSubmit()
        previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-progress") and hasText("Progreso confirmado: 2500 / 12500 ARS"))
        click("objetivos-m4b2-history");click("objetivos-m4b2-correct-2")
        input("objetivos-m4b2-date","2026-12-24")
        input("objetivos-m4b2-explanation","Avance corregido")
        input("objetivos-m4b2-reading","3500")
        input("objetivos-m4b2-reason","Corrección verificada");mutationSubmit()
        previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-progress") and hasText("Progreso confirmado: 3500 / 12500 ARS"))
        click("objetivos-m4b2-history")
        expect(hasTestTag("objetivos-m4b2-event-2") and hasText("Avance original",substring=true))
        expect(hasTestTag("objetivos-m4b2-event-3") and hasText("Corrección #2",substring=true))
        click("objetivos-m4b2-add-step")
        input("objetivos-m4b2-step-title","Paso DEV inicial"); input("objetivos-m4b2-step-due","2027-01-05");mutationSubmit()
        previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-step-0") and hasText("Paso DEV inicial",substring=true))
        click("objetivos-m4b2-edit-step-0");input("objetivos-m4b2-step-title","Paso DEV editado");mutationSubmit()
        previous=newReceipt(previous)
        click("objetivos-m4b2-toggle-step-0");previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-step-0") and hasText("Hecho",substring=true))
        click("objetivos-m4b2-remove-step-0");previous=newReceipt(previous)
        assertEquals(0,count(hasTestTag("objetivos-m4b2-step-0")))
        status("COMPLETED");previous=newReceipt(previous)
        expect(hasTestTag("objetivos-m4b2-state") and hasText("Estado confirmado: Completado"))
        expect(hasTestTag("objetivos-m4b2-receipts") and hasText("Recibos verificados: 10"))
        tagged("objetivos-create-receipt").performScrollTo();capture("c01-receipt")
        click("objetivos-m4b2-history");tagged("objetivos-m4b2-event-3").performScrollTo();capture("c01-history")
        File(ctx.filesDir,"objetivos-m4b2").apply { mkdirs() }.resolve("c01-receipt.txt").writeText(previous)
        assertEquals(before,materialHashes())
    }

    @Test fun c02NavigationRecreationAndFreshMutationReview() {
        create();val original=receipt();edit("Edición revisable")
        click("d14-nav-CHAT");expect(title("FARO"));open()
        assertEquals(0,count(hasTestTag("objetivos-create-review")))
        click("objetivos-create-consult");state("PENDING")
        rule.activityRule.scenario.recreate();foreground();open()
        assertEquals(0,count(hasTestTag("objetivos-create-apply")))
        click("objetivos-create-consult");state("PENDING")
        assertNotEquals(original,newReceipt(original))
    }

    @Test fun c03TamperedMutationWitnessNeverReplays() {
        create();val first=receipt();edit("Edición autenticada");val original=newReceipt(first)
        val witness=ctx.noBackupFilesDir.toPath().resolve("faro-objetivos-m4b2-mutation-2.witness")
        val genuine=Files.readAllBytes(witness)
        click("d14-nav-CHAT");open()
        try {
            Files.write(witness,"invalid".toByteArray())
            click("objetivos-create-consult");expect(hasTestTag("objetivos-create-error"))
            assertEquals(0,count(hasTestTag("objetivos-create-apply")))
            click("objetivos-create-recover");expect(hasTestTag("objetivos-create-error"))
        } finally { Files.write(witness,genuine) }
        click("objetivos-create-consult");state("COMMITTED");assertEquals(original,receipt())
    }

    @Test fun c04ReadAndRadarRemainIndependent() {
        environment();click("d14-nav-INICIO")
        val query=hasText("Consultar Objetivos en Inicio") and hasClickAction()
        val finding="Objetivo vencido: Practicar dibujo técnico"
        expect(query);touch(query);expect(hasText(finding))
        val before=materialHashes()
        open();denied();consult()
        assertEquals(before,materialHashes())
        assertFalse(Files.exists(writeRoot));assertEquals(0,count(hasTestTag("objetivos-m4b2-edit")))
        click("d14-nav-CHAT");expect(title("FARO"));assertEquals(0,count(coverage));assertEquals(0,count(hasText(finding)))
    }

    @Test fun c05ColdProcessMutationReceiptRecoveryWithoutReplay() {
        environment();open()
        assertTrue(Files.exists(writeRoot));assertEquals(0,count(hasTestTag("objetivos-create-review")))
        val original=File(ctx.filesDir,"objetivos-m4b2/c01-receipt.txt").readText()
        click("objetivos-create-consult");state("COMMITTED");assertEquals(original,receipt())
        expect(hasTestTag("objetivos-m4b2-receipts") and hasText("Recibos verificados: 10"))
        expect(hasTestTag("objetivos-m4b2-progress") and hasText("Progreso confirmado: 3500 / 12500 ARS"))
        assertEquals(0,count(hasTestTag("objetivos-create-apply")))
        click("objetivos-create-consult");state("COMMITTED");assertEquals(original,receipt())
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
        val file=File(ctx.filesDir,"objetivos-m4b2").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }
}
