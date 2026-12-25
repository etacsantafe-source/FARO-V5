package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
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
class S4AgendaM4M5ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    @Test fun t01IndependentSourcesAndNavigation() = themes { theme ->
        environment(); openAgenda(); click("agenda-sources-toggle")
        for(source in listOf("MATTER","KITCHEN","FINANCE","OBJECTIVE")) {
            tagged("agenda-source-$source").performScrollTo().assert(hasText("No consultada",substring=true))
            assertEquals(0,count(hasTestTag("agenda-scope-$source")))
        }
        assertEquals(0,count(hasTestTag("agenda-preview")))
        consult("KITCHEN")
        tagged("agenda-scope-KITCHEN").performScrollTo().assert(hasText("Cocina DEV",substring=true))
        for(source in listOf("MATTER","FINANCE","OBJECTIVE")) tagged("agenda-source-$source").performScrollTo().assert(hasText("No consultada",substring=true))
        // The certified Kitchen exporter seeds tomorrow and the following UTC civil day,
        // not necessarily the selected local today. Only Kitchen is consulted here.
        fun markedDays() = rule.onAllNodes(hasTestTagPrefix("agenda-real-dot-"), useUnmergedTree=true)
            .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
                ?.removePrefix("agenda-real-dot-") }.sorted()
        var marked = markedDays()
        if (marked.isEmpty()) {
            // At a week boundary, navigation revokes the old ticket; request Kitchen again.
            click("agenda-next")
            assertEquals(0,count(hasTestTag("agenda-scope-KITCHEN")))
            consult("KITCHEN")
            marked=markedDays()
        }
        assertTrue("Authenticated Kitchen fixture must produce a calendar day",marked.isNotEmpty())
        val selected=marked.first()
        click("agenda-day-$selected")
        val fixtureRow=hasTestTag("agenda-real-row-menu-m4a-plan-0") or hasTestTag("agenda-real-row-menu-m4a-plan-1")
        val menu=hasText("Guiso de arroz y porotos") and hasAnyAncestor(fixtureRow)
        rule.waitUntil(10_000) { rule.onAllNodes(menu,useUnmergedTree=true).fetchSemanticsNodes().size==1 }
        rule.onNode(menu,useUnmergedTree=true).performScrollTo().assertIsDisplayed()
        capture("t01-menu-$theme")
        consult("FINANCE")
        tagged("agenda-scope-FINANCE").performScrollTo().assert(hasText("cuenta pesos DEV",substring=true))
        consult("MATTER")
        tagged("agenda-scope-MATTER").performScrollTo().assert(hasText("6 asuntos DEV",substring=true))
        consult("OBJECTIVE")
        tagged("agenda-scope-OBJECTIVE").performScrollTo().assert(hasText("1 objetivo DEV",substring=true))
        consult("KITCHEN"); consult("FINANCE")
        expect(hasTestTag("agenda-scope-KITCHEN")); expect(hasTestTag("agenda-scope-FINANCE"))
        click("agenda-revoke-KITCHEN")
        expect(hasText("Cocina: Consulta revocada"))
        assertEquals(0,count(hasTestTagPrefix("agenda-real-row-menu-")))
        expect(hasTestTag("agenda-scope-FINANCE"))
        tagged("agenda-scope-FINANCE").performScrollTo().assertIsDisplayed()
        capture("t01-sources-$theme")
        click("agenda-plan")
        click("agenda-plan-FINANCE"); expect(title("Finanzas"))
        assertEquals(0,count(hasTestTag("agenda-m3")))
        openAgenda(); click("agenda-sources-toggle")
        expect(hasText("Finanzas: No consultada"))
        assertEquals(0,count(hasTestTag("agenda-scope-FINANCE")))
    }

    @Test fun t02IdentityRevocationAndWeek() = themes { theme ->
        environment(); openAgenda(); click("agenda-sources-toggle")
        consult("MATTER")
        val record=File(ctx.noBackupFilesDir,FaroV5ProductMatterSyntheticEnrollment.RECORD)
        val held=File(record.parentFile,record.name+".agenda-test-held")
        assertTrue(record.isFile); assertFalse(held.exists())
        try {
            assertTrue(record.renameTo(held))
            rule.waitUntil(10_000) { count(hasText("Asuntos: Consulta revocada"))>0 }
            assertEquals(0,count(hasTestTagPrefix("agenda-real-row-matter-")))
            tagged("agenda-source-MATTER").performScrollTo().assertIsDisplayed()
            capture("t02-revoked-$theme")
        } finally {
            if(held.exists()) { assertFalse(record.exists()); assertTrue(held.renameTo(record)) }
        }
        assertEquals(0,count(hasTestTag("agenda-scope-MATTER")))
        consult("MATTER")
        click("agenda-next")
        expect(hasText("Asuntos: No consultada"))
        assertEquals(0,count(hasTestTag("agenda-scope-MATTER")))
        assertEquals(0,rule.onAllNodes(hasTestTagPrefix("agenda-real-dot-"),useUnmergedTree=true).fetchSemanticsNodes().size)
        tagged("agenda-source-MATTER").performScrollTo().assertIsDisplayed()
        capture("t02-week-$theme")
    }

    @Test fun t03HistoricalScopeAndLifecycle() = themes { theme ->
        environment()
        // Direct synthetic contract exercise for the historic objective (due 2020-12-01),
        // separately from the ordinary-host journey. No real user data or UI mount.
        val executor=java.util.concurrent.Executors.newSingleThreadExecutor()
        val live=java.util.concurrent.atomic.AtomicBoolean(true)
        lateinit var controller:FaroV5ProductAgendaReadController
        rule.runOnIdle {
            controller=FaroV5ProductAgendaReadController(ctx,executor,{true},{live.get()})
            controller.enter(java.time.LocalDate.of(2020,11,30))
            controller.consult(FaroV5AgendaSource.OBJECTIVE,java.time.LocalDate.of(2020,11,30))
            controller.consult(FaroV5AgendaSource.OBJECTIVE,java.time.LocalDate.of(2020,11,30))
        }
        try {
            rule.waitUntil(20_000) { controller.state.value[FaroV5AgendaSource.OBJECTIVE] is FaroV5AgendaReadState.Ready }
            val result=(controller.state.value[FaroV5AgendaSource.OBJECTIVE] as FaroV5AgendaReadState.Ready).page
            assertTrue(result.rows.any { it.title=="Practicar dibujo técnico" && it.date==java.time.LocalDate.of(2020,12,1) && it.time==null })
            assertEquals(1,controller.state.value.size)
            rule.waitUntil(35_000) { controller.state.value[FaroV5AgendaSource.OBJECTIVE] == FaroV5AgendaReadState.Revoked }
            assertTrue(faroAgendaVisibleRows(controller.state.value,java.time.LocalDate.of(2020,11,30)).isEmpty())
        } finally { live.set(false); rule.runOnIdle { controller.close() }; executor.shutdownNow() }
        openAgenda(); click("agenda-sources-toggle"); consult("OBJECTIVE")
        tagged("agenda-scope-OBJECTIVE").performScrollTo().assertIsDisplayed()
        capture("t03-verified-$theme")
        rule.activityRule.scenario.recreate()
        foreground(); expect(title("FARO")); openAgenda(); click("agenda-sources-toggle")
        expect(hasText("Objetivos: No consultada"))
        assertEquals(0,count(hasTestTag("agenda-scope-OBJECTIVE")))
        assertEquals(0,count(hasTestTagPrefix("agenda-real-row-")))
        tagged("agenda-source-OBJECTIVE").performScrollTo().assertIsDisplayed()
        capture("t03-reset-$theme")
    }
    private fun hasTestTagPrefix(prefix:String)=SemanticsMatcher("tag prefix $prefix") { node ->
        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith(prefix)==true
    }
    private fun openAgenda() {
        click("d14-nav-MORE")
        tagged("agenda-drawer").performScrollTo().assertIsDisplayed().performClick()
        expect(title("Agenda")); expect(hasTestTag("agenda-m3"))
    }
    private fun consult(source:String) {
        click("agenda-consult-$source")
        // Fail promptly if the authenticated profile is unavailable.
        rule.waitUntil(25_000) { count(hasTestTag("agenda-scope-$source"))>0 ||
            count(hasText("No disponible o no autorizada",substring=true) and hasTestTag("agenda-source-$source"))>0 }
        tagged("agenda-scope-$source").performScrollTo().assertIsDisplayed()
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
            runCatching { android.util.Log.e("FaroAgendaM4M5",rule.onRoot().printToString()) }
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
        val f=File(ctx.filesDir,"agenda-m4-m5").apply{mkdirs()}.resolve("$name.png")
        try { f.outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))} } finally { bmp.recycle() }
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
