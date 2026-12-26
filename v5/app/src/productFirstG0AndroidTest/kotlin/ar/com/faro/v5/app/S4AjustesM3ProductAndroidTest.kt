package ar.com.faro.v5.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.FaroV5AjustesPreview
import ar.com.faro.v5.surface.FaroV5AjustesPreviewTestHost
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4AjustesM3ProductAndroidTest {
    @get:Rule val rule=createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instrumentation.targetContext

    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        environment();openAjustes()
        assertEquals(0,count(hasTestTag("ajustes-preview")))
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        tagged("ajustes-appearance").performScrollTo().assertIsDisplayed()
        for(i in 0..2) tagged("ajustes-theme-disabled-$i").performScrollTo().assertIsNotEnabled()
        tagged("ajustes-theme-disabled-0").performScrollTo()
        capture("t01-appearance-$theme")
        click("ajustes-permissions-detail")
        tagged("ajustes-permissions-open").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasText("Aplicar cambios")))
        click("ajustes-about-detail");tagged("ajustes-about-open").performScrollTo().assertIsDisplayed()
        expect(hasText("Paquete: ar.com.faro.alpha.productfirstdev"))
        click("ajustes-update-detail")
        tagged("ajustes-update-open").performScrollTo().assertIsDisplayed()
        tagged("ajustes-install-disabled").performScrollTo().assertIsNotEnabled()
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        capture("t01-unavailable-$theme")
        click("d14-nav-CHAT");expect(title("FARO"));assertEquals(0,count(hasTestTag("ajustes-m3")))
        openAjustes();rule.activityRule.scenario.recreate();foreground();expect(title("FARO"))
        assertEquals(0,count(hasTestTag("ajustes-m3")));openAjustes()
        assertEquals(0,count(hasTestTag("ajustes-update-open")))
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
    }

    @Test fun t02PreviewThemesAndAccessibility() = themes { theme ->
        environment();mount(FaroV5AjustesPreview.NO_UPDATE)
        tagged("ajustes-preview").assertIsDisplayed()
        tagged("ajustes-preview-theme-0").performScrollTo().assertIsSelected().assertHeightIsAtLeast(48.dp)
        capture("t02-system-$theme")
        val alternative=if(theme=="dark") 1 else 2
        click("ajustes-preview-theme-$alternative")
        tagged("ajustes-preview-theme-$alternative").performScrollTo().assertIsSelected()
        expect(hasText(if(alternative==1) "Claro · vista previa" else "Oscuro · vista previa"))
        capture("t02-preview-$theme")
        click("ajustes-text-detail");tagged("ajustes-text-open").performScrollTo().assertIsDisplayed()
        expect(hasText(if(InstrumentationRegistry.getArguments().getString("expectedFont")=="2.0") "Tamaño actual: 200 %" else "Tamaño actual: 100 %",substring=true))
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        rule.activityRule.scenario.recreate();foreground();expect(title("FARO"));openAjustes()
        assertEquals(0,count(hasTestTag("ajustes-preview")))
        tagged("ajustes-theme-disabled-0").performScrollTo().assertIsNotEnabled()
    }

    @Test fun t03PreviewUpdateNoticeAndReset() = themes { theme ->
        environment();val host=mount(FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
        tagged("ajustes-update-example").performScrollTo().assertIsDisplayed()
        expect(hasText("Nueva versión · ejemplo"))
        capture("t03-notice-$theme")
        click("ajustes-update-detail");tagged("ajustes-update-open").performScrollTo().assertIsDisplayed()
        expect(hasText("Ejemplo de aviso confirmado · no hay descarga real."))
        tagged("ajustes-install-disabled").performScrollTo().assertIsNotEnabled()
        capture("t03-detail-$theme")
        rule.runOnIdle { host.show(FaroV5AjustesPreview.NO_UPDATE) }
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        assertEquals(0,count(hasTestTag("ajustes-update-open")))
        rule.activityRule.scenario.recreate();foreground();expect(title("FARO"));openAjustes()
        assertEquals(0,count(hasTestTag("ajustes-preview")))
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        click("ajustes-update-detail")
        expect(hasText("Actualización no disponible en este DEV aislado."))
        tagged("ajustes-install-disabled").performScrollTo().assertIsNotEnabled()
        environment()
    }

    private fun openAjustes() {
        click("d14-nav-MORE")
        tagged("ajustes-drawer").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        expect(title("Ajustes"));expect(hasTestTag("ajustes-m3"))
    }
    private fun title(value:String)=hasTestTag("ux01-title") and hasText(value)
    private fun count(m:SemanticsMatcher)=runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(55_000) { count(m)>0 }
    private fun tagged(tag:String):SemanticsNodeInteraction {expect(hasTestTag(tag));return rule.onNodeWithTag(tag)}
    private fun click(tag:String) {val n=tagged(tag);runCatching { n.performScrollTo() };n.performClick();rule.waitForIdle()}
    private fun foreground() {
        rule.waitUntil(45_000) {
            var live=false
            rule.activityRule.scenario.onActivity { live=it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
            live
        }
        rule.waitForIdle()
    }
    private fun mount(p:FaroV5AjustesPreview):FaroV5AjustesPreviewTestHost {
        foreground();var host:FaroV5AjustesPreviewTestHost?=null
        rule.activityRule.scenario.onActivity { host=FaroV5AjustesPreviewTestHost.install(it,p) }
        foreground();expect(hasTestTag("ajustes-m3"));return checkNotNull(host)
    }
    private fun environment()=rule.activityRule.scenario.onActivity {
        assertEquals(35,android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission(Manifest.permission.INTERNET))
        assertFalse(it.packageManager.getPackageInfo(it.packageName,PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().contains(Manifest.permission.REQUEST_INSTALL_PACKAGES))
    }
    private fun themes(run:(String)->Unit) {
        try {
            foreground()
            for((mode,name) in listOf("yes" to "dark","no" to "light")) {
                shell("cmd uimode night $mode")
                val expected=if(mode=="yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                rule.waitUntil(45_000) {
                    var ok=false
                    rule.activityRule.scenario.onActivity { ok=it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK==expected }
                    ok
                }
                foreground();rule.activityRule.scenario.recreate();foreground();expect(hasTestTag("d14-navigation"))
                rule.activityRule.scenario.onActivity { assertEquals(expected,it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) }
                run(name)
            }
        } catch(failure:Throwable) {
            runCatching {capture("failure-before-cleanup")}
            runCatching {android.util.Log.e("FaroAjustesM3",rule.onRoot().printToString())}
            throw failure
        } finally {shell("cmd uimode night no")}
    }
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}}}
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f=File(ctx.filesDir,"ajustes-m3").apply{mkdirs()}.resolve("$name.png")
        try { f.outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))} } finally { bmp.recycle() }
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
