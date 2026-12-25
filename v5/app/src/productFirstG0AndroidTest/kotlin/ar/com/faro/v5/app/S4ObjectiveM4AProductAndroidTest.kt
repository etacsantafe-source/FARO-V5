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
class S4ObjectiveM4AProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
    private val coverage = hasTestTag("objetivos-m4a-coverage")
    private val consulta = "objetivos-m4a-consult"

    private val id = "p002b-demo-objective"
    private val goal = "Practicar dibujo técnico"

    @Test fun a01AuthenticatedSelectionDetailAndNoMutation() {
        environment(); open(); denied()
        assertFalse(Files.exists(root))
        assertNull(FaroV5ProductObjectiveSyntheticEnrollment.readDetails(ctx) { false })
        consult()
        val before = materialHashes()
        assertTrue(before.keys.count { it.endsWith(".db") } >= 5)
        expect(hasText("Objetivos de la selección"))
        expect(hasText("1 registrados"))
        expect(hasText("Sólo ProductFirst DEV · 1 objetivo de la selección autorizada; cobertura parcial."))
        val row=tagged("objetivos-row-$id")
        row.performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("objetivos-priority-$id", useUnmergedTree=true).assertTextEquals("Prioridad normal")
        rule.onNodeWithTag("objetivos-progress-$id", useUnmergedTree=true).assertTextEquals("Sin meta cuantitativa")
        assertEquals(0,count(hasText("Fondo para vacaciones")))
        capture("a01-list")
        click("objetivos-row-$id")
        tagged("objetivos-detail-title").assertTextEquals(goal)
        tagged("objetivos-detail-priority").assertTextEquals("Prioridad normal")
        expect(hasText("Vence 2020-12-01"))
        expect(hasText("Objetivo de la imagen sintética ProductFirst DEV"))
        expect(hasText("Sin eventos registrados"))
        expect(hasText("Sin pasos registrados"))
        tagged("objetivos-detail").performScrollTo().assertIsDisplayed()
        capture("a01-detail")
        for (tag in listOf("objetivos-progress","objetivos-edit","objetivos-chat")) tagged(tag).assertIsNotEnabled()
        click("objetivos-detail-back")
        assertEquals(before,materialHashes())
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0,count(coverage));assertEquals(0,count(hasText(goal)))
        assertEquals(before,materialHashes())
    }

    @Test fun a02NavigationPauseRecreationAndExpiryRequireNewGesture() {
        environment();open();denied();consult()
        click("d14-nav-CHAT");expect(title("FARO"));assertEquals(0,count(coverage))
        open();denied();consult()
        click("objetivos-row-$id");tagged("objetivos-detail-title").assertTextEquals(goal)
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        foreground();open();denied();consult()
        rule.activityRule.scenario.recreate()
        foreground();open();denied();consult()
        rule.waitUntil(36_000) { count(coverage)==0 }
        denied()
    }

    @Test fun a03RevokedRootWitnessFailsClosedAndNeverAutoRefreshes() {
        environment();open();denied();consult()
        val before=materialHashes()
        val witness=ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveSyntheticEnrollment.RECORD)
        val genuine=Files.readAllBytes(witness)
        try {
            Files.write(witness,"invalid synthetic witness".toByteArray())
            rule.waitUntil(15_000) { count(coverage)==0 }
            assertEquals(0,count(hasText(goal)))
            click(consulta);expect(hasText("Objetivos no disponibles"));tagged(consulta).assertIsEnabled()
            assertEquals(0,count(coverage))
            assertEquals(0,count(hasText(goal)))
        } finally { Files.write(witness,genuine) }
        assertEquals(0,count(coverage))
        consult();assertEquals(before,materialHashes())
    }

    @Test fun a04ExactRadarDoesNotGrantGenericObjectivesOrChat() {
        environment();click("d14-nav-INICIO")
        val query=hasText("Consultar Objetivos en Inicio") and hasClickAction()
        val finding="Objetivo vencido: Practicar dibujo técnico"
        expect(query);assertEquals(0,count(hasText(finding)))
        touch(query);expect(hasText(finding))
        val before=materialHashes()
        open();denied();assertEquals(0,count(hasText(finding)))
        consult();assertEquals(before,materialHashes())
        click("d14-nav-CHAT");expect(title("FARO"));assertEquals(0,count(coverage))
        assertEquals(0,count(hasText(goal)));assertEquals(0,count(hasText(finding)))
        click("d14-nav-INICIO");assertEquals(0,count(hasText(finding)))
        assertEquals(before,materialHashes())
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
        val writeOffered = FaroV5ProductObjectiveWriteEnrollment.isOffered(ctx)
        if (writeOffered) {
            tagged("objetivos-new").assertIsEnabled()
            assertFalse(Files.exists(ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveWriteEnrollment.ROOT)))
            assertEquals(0,count(hasTestTag("objetivos-create-review")))
            assertEquals(0,count(hasTestTag("objetivos-create-receipt")))
            assertEquals(0,count(hasTestTag("objetivos-create-apply")))
        } else tagged("objetivos-new").assertIsNotEnabled()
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
        val file=File(ctx.filesDir,"objetivos-m4a").apply{mkdirs()}.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } }
        finally { bmp.recycle() }
    }
}
