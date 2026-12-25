package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4AvisosM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val sample = FaroV5AvisosPage(listOf(
        FaroV5AvisoItem("attention", "Revisá un pendiente que requiere atención", FaroV5AvisoImportance.REQUIERE_ATENCION),
        FaroV5AvisoItem("private", "Aviso privado", FaroV5AvisoImportance.REQUIERE_ATENCION),
        FaroV5AvisoItem("information", "Hay una actualización informativa", FaroV5AvisoImportance.INFORMATIVO),
    ), complete = true)

    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        environment()
        click("d14-nav-INICIO")
        expect(title("Inicio"))
        val bell = hasContentDescription("Avisos") and hasClickAction()
        expect(bell)
        rule.onNode(bell).assertIsDisplayed().performTouchInput { click() }
        expect(title("Avisos")); expect(hasTestTag("avisos-m3"))
        tagged("avisos-source").assertExists()
        expect(hasText("No se consultaron avisos."))
        assertEquals(0, count(hasTestTag("avisos-preview")))
        assertEquals(0, count(hasTestTag("avisos-summary")))
        assertEquals(0, count(hasTestTag("avisos-row-attention")))
        tagged("avisos-consult").performScrollTo().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        capture("t01-unavailable-$theme")
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasTestTag("avisos-m3")))
        click("d14-nav-INICIO"); expect(title("Inicio"))
        expect(bell)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun t02PriorityFiltersAndThemes() = themes { theme ->
        environment()
        mount(FaroV5AvisosProductPreview.Sample(sample))
        tagged("avisos-preview").assertExists()
        tagged("avisos-count-attention").assertTextEquals("2")
        tagged("avisos-count-info").assertTextEquals("1")
        tagged("avisos-coverage").assertTextEquals("Cobertura completa de la fuente autorizada.")
        assertEquals(0, count(hasTestTag("avisos-local-summary")))
        for (i in 0..2) tagged("avisos-tab-$i").performScrollTo().assertHeightIsAtLeast(48.dp)
        tagged("avisos-tab-0").assertIsSelected()
        val dark = theme == "dark"
        for ((id,label,tone) in listOf(
            Triple("attention","Requiere atención",FaroV5ProductPalette.attention.resolve(dark)),
            Triple("information","Informativo",FaroV5ProductPalette.primary.resolve(dark)),
        )) {
            val node = rule.onNodeWithTag("avisos-priority-$id",useUnmergedTree=true)
            node.performScrollTo().assertIsDisplayed()
            rule.onNode(hasText(label) and hasAnyAncestor(hasTestTag("avisos-priority-$id")),useUnmergedTree=true).assertExists()
            val image = node.captureToImage().asAndroidBitmap()
            var pixels = 0
            for (y in 0 until image.height) for (x in 0 until image.width) {
                val rgb = image.getPixel(x,y)
                if (kotlin.math.abs(android.graphics.Color.red(rgb)-android.graphics.Color.red(tone))<=3 &&
                    kotlin.math.abs(android.graphics.Color.green(rgb)-android.graphics.Color.green(tone))<=3 &&
                    kotlin.math.abs(android.graphics.Color.blue(rgb)-android.graphics.Color.blue(tone))<=3) pixels++
            }
            assertTrue("Rendered canonical priority $id",pixels>=32)
        }
        tagged("avisos-row-private").performScrollTo().assertIsDisplayed()
        expect(hasText("Aviso privado"))
        tagged("avisos-row-attention").performScrollTo().assertIsDisplayed()
        capture("t02-list-$theme")
        click("avisos-tab-2")
        tagged("avisos-tab-2").assertIsSelected()
        tagged("avisos-row-information").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasTestTag("avisos-row-attention")))
        assertEquals(0,count(hasTestTag("avisos-row-private")))
        capture("t02-filter-$theme")
        click("avisos-tab-1"); tagged("avisos-tab-1").assertIsSelected()
        assertEquals(0,count(hasTestTag("avisos-row-information")))
        tagged("avisos-row-attention").performScrollTo().assertIsDisplayed()
        click("avisos-summary-toggle")
        tagged("avisos-local-summary").performScrollTo().assertIsDisplayed()
        expect(hasText("Resumen solicitado: 2 requieren atención y 1 informativos",substring=true))
        click("avisos-summary-toggle")
        assertEquals(0,count(hasTestTag("avisos-local-summary")))
        assertEquals(0,count(hasText("Revisar visto")))
        assertEquals(0,count(hasText("Revisar descarte")))
        assertEquals(0,count(hasText("Confirmar visto")))
    }

    @Test fun t03RevocationEmptyAndPartial() = themes { theme ->
        environment()
        val state = mutableStateOf<FaroV5AvisosProductPreview>(FaroV5AvisosProductPreview.Sample(sample.copy(complete=false)))
        mountState(state)
        tagged("avisos-coverage").assertTextEquals("Cobertura parcial: pueden existir más avisos.")
        click("avisos-summary-toggle")
        tagged("avisos-local-summary").performScrollTo().assertIsDisplayed()
        capture("t03-partial-$theme")
        click("avisos-tab-1")
        rule.runOnIdle { state.value=FaroV5AvisosProductPreview.Denied }
        expect(hasText("Consulta no autorizada"))
        assertEquals(0,count(hasTestTag("avisos-summary")))
        assertEquals(0,count(hasTestTag("avisos-local-summary")))
        assertEquals(0,count(hasTestTag("avisos-row-attention")))
        tagged("avisos-consult").performScrollTo().assertIsNotEnabled()
        capture("t03-denied-$theme")
        rule.runOnIdle { state.value=FaroV5AvisosProductPreview.Unavailable }
        expect(hasText("Avisos no disponibles"));assertEquals(0,count(hasTestTag("avisos-summary")))
        rule.runOnIdle { state.value=FaroV5AvisosProductPreview.Sample(FaroV5AvisosPage(emptyList(),true)) }
        expect(hasText("No hay avisos abiertos en la fuente autorizada."))
        tagged("avisos-count-attention").assertTextEquals("0")
        tagged("avisos-count-info").assertTextEquals("0")
        tagged("avisos-tab-0").assertIsSelected()
        rule.runOnIdle { state.value=FaroV5AvisosProductPreview.Sample(FaroV5AvisosPage(emptyList(),false)) }
        expect(hasText("No hay avisos en la página consultada. Cobertura parcial."))
        assertEquals(0,count(hasTestTag("avisos-local-summary")))
    }

    private fun title(value:String)=hasTestTag("ux01-title") and hasText(value)
    private fun count(m:SemanticsMatcher)=runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(55_000) { count(m)>0 }
    private fun tagged(tag:String):SemanticsNodeInteraction {expect(hasTestTag(tag)); return rule.onNodeWithTag(tag)}
    private fun click(tag:String) { val n=tagged(tag);runCatching { n.performScrollTo() };n.performClick();rule.waitForIdle() }
    private fun foreground() {
        rule.waitUntil(45_000) {
            var live=false
            rule.activityRule.scenario.onActivity { live=it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
            live
        }
        rule.waitForIdle()
    }
    private fun mount(preview:FaroV5AvisosProductPreview) = mountState(mutableStateOf(preview))
    private fun mountState(state:androidx.compose.runtime.State<FaroV5AvisosProductPreview>) {
        foreground()
        rule.activityRule.scenario.onActivity { activity ->
            // AndroidTest has Compose UI, not the activity-compose setContent extension.
            // This is a test-only View; ordinary launcher content remains unchanged.
            activity.setContentView(ComposeView(activity).apply {
                setContent { Box(Modifier.safeDrawingPadding()) { FaroV5ProductAvisosSurface(preview=state.value) } }
            })
        }
        foreground(); expect(hasTestTag("avisos-m3"))
    }
    private fun environment() = rule.activityRule.scenario.onActivity {
        assertEquals(35,android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun themes(run:(String)->Unit) {
        try {
            foreground()
            for ((mode,theme) in listOf("yes" to "dark","no" to "light")) {
                shell("cmd uimode night $mode")
                val expected=if(mode=="yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                rule.waitUntil(45_000) {
                    var ok=false
                    rule.activityRule.scenario.onActivity { ok=it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK==expected }
                    ok
                }
                foreground();rule.activityRule.scenario.recreate();foreground();expect(hasTestTag("d14-navigation"))
                rule.activityRule.scenario.onActivity { assertEquals(expected,it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) }
                run(theme)
            }
        } catch (failure:Throwable) {
            runCatching { capture("failure-before-cleanup") }
            runCatching { android.util.Log.e("FaroAvisosM3",rule.onRoot().printToString()) }
            throw failure
        } finally { shell("cmd uimode night no") }
    }
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}}}
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f=File(ctx.filesDir,"avisos-m3").apply{mkdirs()}.resolve("$name.png")
        try { f.outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))} } finally { bmp.recycle() }
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
