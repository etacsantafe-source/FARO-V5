package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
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
class S4AgendaM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        environment()
        click("d14-nav-CHAT")
        openAgenda()
        expect(title("Agenda"))
        assertEquals(0, count(hasTestTag("agenda-preview")))
        assertEquals(0, count(hasTestTag("agenda-row-matter")))
        assertEquals(0, count(hasTestTag("agenda-example-dot-" + java.time.LocalDate.now())))
        for (key in listOf("INICIO","CHAT","FINANZAS","MORE")) tagged("d14-nav-$key").assertHeightIsAtLeast(48.dp)
        tagged("d14-nav-MORE").assertIsSelected()
        tagged("agenda-prev").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        tagged("agenda-next").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        capture("t01-week-$theme")
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed()
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed(); expect(hasText("Cobertura no disponible"))
        click("agenda-sources-toggle")
        for (source in listOf("MATTER","KITCHEN","FINANCE","OBJECTIVE")) {
            tagged("agenda-source-$source").performScrollTo().assertIsDisplayed().assert(hasText("No consultada",substring=true))
        }
        tagged("agenda-empty").performScrollTo().assertIsDisplayed()
        expect(hasText("No se consultaron fuentes.",substring=true))
        capture("t01-unavailable-$theme")
        shell("input keyevent KEYCODE_BACK")
        expect(title("FARO"))
        assertEquals(0,count(hasTestTag("agenda-m3")))
        for ((source,label) in listOf("MATTER" to "Asuntos","KITCHEN" to "Cocina","FINANCE" to "Finanzas","OBJECTIVE" to "Objetivos")) {
            openAgenda()
            click("agenda-plan")
            tagged("agenda-plan-$source").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
            expect(title(label))
            assertEquals(0,count(hasTestTag("agenda-m3")))
        }
        openAgenda()
        rule.activityRule.scenario.recreate()
        // ProductFirst recreates its authenticated host and returns to canonical Chat.
        // Require the reset, then a fresh Agenda entry; never preserve a preview or grant.
        foreground(); expect(title("FARO"))
        tagged("d14-nav-CHAT").assertIsSelected()
        assertEquals(0,count(hasTestTag("agenda-m3")))
        assertEquals(0,count(hasTestTag("agenda-preview")))
        openAgenda()
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed()
        expect(hasText("Cobertura no disponible"))
        assertEquals(0,count(hasTestTag("agenda-preview")))
        assertEquals(0,count(hasTestTag("agenda-row-matter")))
        click("d14-nav-CHAT"); expect(title("FARO"))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun t02PriorityFiltersAndThemes() = themes { theme ->
        environment()
        mount(FaroV5AgendaPreview.PARTIAL)
        tagged("agenda-preview").assertExists()
        tagged("agenda-day-2026-12-25").performScrollTo().assertIsSelected().assertHeightIsAtLeast(48.dp)
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed(); expect(hasText("Cobertura parcial · ejemplo"))
        for (id in listOf("matter","menu","finance")) tagged("agenda-row-$id").performScrollTo().assertIsDisplayed()
        tagged("agenda-row-matter").performScrollTo().assertIsDisplayed()
        val node = rule.onNodeWithTag("agenda-priority-matter",useUnmergedTree=true)
        node.performScrollTo().assertIsDisplayed()
        rule.onNode(hasText("Requiere atención") and hasAnyAncestor(hasTestTag("agenda-priority-matter")),useUnmergedTree=true).assertExists()
        val color = FaroV5ProductPalette.attention.resolve(theme=="dark")
        val bitmap=node.captureToImage().asAndroidBitmap()
        var ink=0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val p=bitmap.getPixel(x,y)
            if (kotlin.math.abs(android.graphics.Color.red(p)-android.graphics.Color.red(color))<=5 &&
                kotlin.math.abs(android.graphics.Color.green(p)-android.graphics.Color.green(color))<=5 &&
                kotlin.math.abs(android.graphics.Color.blue(p)-android.graphics.Color.blue(color))<=5) ink++
        }
        assertTrue("Actual priority ink",ink>=12)
        capture("t02-list-$theme")
        click("agenda-filter-extra-0")
        tagged("agenda-filter-extra-0").assertIsSelected()
        tagged("agenda-row-finance").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasTestTag("agenda-row-matter")))
        expect(hasText("Vencimiento registrado"))
        click("agenda-detail-finance")
        tagged("agenda-detail-open").performScrollTo().assertIsDisplayed()
        capture("t02-filter-$theme")
        click("agenda-filter-0")
        click("agenda-day-2026-12-26")
        tagged("agenda-row-objective").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasTestTag("agenda-detail-open")))
        assertEquals(0,count(hasTestTag("agenda-row-finance")))
    }

    @Test fun t03WeekCoverageAndReset() = themes { theme ->
        environment()
        val host=mount(FaroV5AgendaPreview.PARTIAL)
        click("agenda-day-2026-12-26")
        click("agenda-filter-extra-0")
        tagged("agenda-empty").performScrollTo().assertIsDisplayed()
        expect(hasText("La cobertura sigue siendo parcial.",substring=true))
        capture("t03-partial-$theme")
        click("agenda-next")
        tagged("agenda-day-2026-12-28").performScrollTo().assertIsSelected()
        tagged("agenda-day-2027-01-03").performScrollTo().assertIsDisplayed()
        click("agenda-day-2027-01-03")
        tagged("agenda-selected-date").performScrollTo().assert(hasText("2027",substring=true))
        click("agenda-prev")
        tagged("agenda-day-2026-12-21").performScrollTo().assertIsSelected()
        rule.runOnIdle { host.show(FaroV5AgendaPreview.COMPLETE_EMPTY) }
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed(); expect(hasText("Cobertura completa · ejemplo"))
        tagged("agenda-empty").performScrollTo().assertIsDisplayed()
        expect(hasText("No hay compromisos en este ejemplo."))
        rule.runOnIdle { host.show(FaroV5AgendaPreview.UNAVAILABLE) }
        tagged("agenda-coverage").performScrollTo().assertIsDisplayed(); expect(hasText("Cobertura no disponible"))
        tagged("agenda-empty").performScrollTo().assertIsDisplayed()
        expect(hasText("No se consultaron fuentes.",substring=true))
        assertEquals(0,count(hasTestTag("agenda-row-matter")))
        capture("t03-unavailable-$theme")
        rule.activityRule.scenario.recreate()
        foreground()
        expect(hasTestTag("d14-navigation"))
        assertEquals(0,count(hasTestTag("agenda-preview")))
    }
    private fun openAgenda() {
        click("d14-nav-MORE")
        tagged("agenda-drawer").performScrollTo().assertIsDisplayed().performClick()
        expect(title("Agenda")); expect(hasTestTag("agenda-m3"))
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
    private fun mount(preview:FaroV5AgendaPreview): FaroV5AgendaPreviewTestHost {
        foreground()
        var mounted: FaroV5AgendaPreviewTestHost? = null
        rule.activityRule.scenario.onActivity { mounted = FaroV5AgendaPreviewTestHost.install(it,preview) }
        foreground(); expect(hasTestTag("agenda-m3"))
        return checkNotNull(mounted)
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
            runCatching { android.util.Log.e("FaroAgendaM3",rule.onRoot().printToString()) }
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
        val f=File(ctx.filesDir,"agenda-m3").apply{mkdirs()}.resolve("$name.png")
        try { f.outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))} } finally { bmp.recycle() }
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
