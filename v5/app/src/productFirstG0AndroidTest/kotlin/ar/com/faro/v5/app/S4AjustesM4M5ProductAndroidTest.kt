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
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4AjustesM4M5ProductAndroidTest {
    @get:Rule val rule=createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instrumentation.targetContext

    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        environment(); openAjustes()
        selected(0)
        assertEquals(0,count(hasTestTag("ajustes-preview")))
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        capture("t01-appearance-$theme", theme=="dark")
        click("ajustes-permissions-detail")
        tagged("ajustes-permissions-open").performScrollTo().assertIsDisplayed()
        click("ajustes-update-detail")
        tagged("ajustes-install-disabled").performScrollTo().assertIsNotEnabled()
        assertEquals(0,count(hasTestTag("ajustes-update-example")))
        capture("t01-unavailable-$theme", theme=="dark")
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0,count(hasTestTag("ajustes-m3")))
    }

    @Test fun t02PreviewThemesAndAccessibility() {
        try {
            foreground(); expect(title("FARO")); environment()
            for ((system, theme, choice) in listOf(Triple("yes","dark",1),Triple("no","light",2))) {
                shell("cmd uimode night $system")
                awaitTheme(system=="yes"); rule.activityRule.scenario.recreate()
                foreground(); expect(title("FARO")); openAjustes(); selected(0)
                capture("t02-system-$theme",system=="yes")
                var old: FaroV5ProductFirstDevActivity? = null
                rule.activityRule.scenario.onActivity { old=it }
                // One explicit gesture; repeat of the selected mode later must not recreate or mutate.
                tagged("ajustes-theme-choice-$choice").performScrollTo().performTouchInput { doubleClick() }
                waitReplacement(old); awaitTheme(choice==2); expect(title("FARO"))
                capture("t02-preview-$theme",choice==2)
                openAjustes(); selected(choice)
                expect(hasText(if(choice==1) "Claro · guardado" else "Oscuro · guardado"))
                rule.activityRule.scenario.onActivity { old=it }
                click("ajustes-theme-choice-$choice")
                rule.activityRule.scenario.onActivity { assertSame(old,it) }
                selected(choice)
                click("ajustes-text-detail"); tagged("ajustes-text-open").performScrollTo().assertIsDisplayed()
                expect(hasText(if(InstrumentationRegistry.getArguments().getString("expectedFont")=="2.0") "Tamaño actual: 200 %" else "Tamaño actual: 100 %",substring=true))
                rule.activityRule.scenario.recreate(); foreground(); expect(title("FARO")); awaitTheme(choice==2)
                openAjustes(); selected(choice)
                if(choice==1) {
                    rule.activityRule.scenario.onActivity { old=it }
                    click("ajustes-theme-choice-0"); waitReplacement(old); awaitTheme(true); expect(title("FARO"))
                }
                // Last iteration deliberately persists Dark for m03, which runs after actual process stop.
            }
        } catch(failure:Throwable) {
            runCatching { capture("failure-before-cleanup") }
            throw failure
        } finally { shell("cmd uimode night no") }
    }

    @Test fun t03PreviewUpdateNoticeAndReset() {
        try {
            foreground(); expect(title("FARO")); environment()
            // m02 -> force-stop -> new process, no clear. OS is light; persisted Dark must win.
            awaitTheme(true); openAjustes(); selected(2)
            capture("t03-notice-dark",true)
            click("d14-nav-FINANZAS"); expect(title("Finanzas")); awaitTheme(true)
            capture("t03-detail-dark",true)
            click("d14-nav-CHAT"); expect(title("FARO")); openAjustes()
            var old: FaroV5ProductFirstDevActivity? = null
            rule.activityRule.scenario.onActivity { old=it }
            click("ajustes-theme-choice-0"); waitReplacement(old); awaitTheme(false); expect(title("FARO"))
            openAjustes(); selected(0)
            assertEquals(0,count(hasTestTag("ajustes-update-example")))
            capture("t03-notice-light",false)
            click("d14-nav-FINANZAS"); expect(title("Finanzas")); awaitTheme(false)
            capture("t03-detail-light",false)
            click("d14-nav-CHAT"); expect(title("FARO")); openAjustes(); selected(0)
            // Preview is not a persisted preference or an update source.
            val host=mount(FaroV5AjustesPreview.NEW_VERSION_EXAMPLE)
            click("ajustes-preview-theme-2")
            expect(hasText("Oscuro · vista previa"))
            tagged("ajustes-update-example").performScrollTo().assertIsDisplayed()
            rule.runOnIdle { host.show(FaroV5AjustesPreview.NO_UPDATE) }
            rule.activityRule.scenario.recreate(); foreground(); expect(title("FARO")); awaitTheme(false)
            openAjustes(); selected(0); assertEquals(0,count(hasTestTag("ajustes-preview")))
            assertEquals(0,count(hasTestTag("ajustes-update-example")))
        } catch(failure:Throwable) {
            runCatching { capture("failure-before-cleanup") }
            throw failure
        }
    }

    @Test fun t04NativeFinanceTheme() {
        try {
            foreground(); expect(title("FARO")); environment()
            for ((system, choice, expectedDark) in listOf(Triple("no",2,true),Triple("yes",1,false))) {
                shell("cmd uimode night $system")
                awaitTheme(system=="yes"); repeat(2) { rule.activityRule.scenario.recreate() }
                foreground(); expect(title("FARO")); openAjustes(); selected(0)
                var old: FaroV5ProductFirstDevActivity?=null
                rule.activityRule.scenario.onActivity { old=it }
                click("ajustes-theme-choice-$choice"); waitReplacement(old); awaitTheme(expectedDark)
                expect(title("FARO"))
                rule.activityRule.scenario.onActivity {
                    assertTrue("Certified synthetic Finance fixture not offered",
                        FaroV5ProductFinanceSyntheticRead.isOffered(it.applicationContext))
                }
                click("d14-nav-FINANZAS"); expect(title("Finanzas"))
                rule.waitUntil(60_000) {
                    var mounted=false
                    rule.activityRule.scenario.onActivity {
                        mounted=it.hasWindowFocus() &&
                            it.window.decorView.findViewWithTag<android.view.View>("p003a-finance")?.isShown==true &&
                            it.window.decorView.findViewWithTag<android.widget.TextView>("d25-total-caption")?.isShown==true
                    }
                    mounted
                }
                rule.activityRule.scenario.onActivity {
                    val native=checkNotNull(it.window.decorView.findViewWithTag<android.view.View>("p003a-finance"))
                    val caption=checkNotNull(native.findViewWithTag<android.widget.TextView>("d25-total-caption"))
                    val style=FaroV5ProductNativeStyle(it)
                    assertEquals(expectedDark,style.dark)
                    assertEquals("Actual native D25 caption must use chosen palette",style.muted,caption.currentTextColor)
                    assertEquals("Todos los fondos",caption.text.toString())
                    assertEquals(expectedDark,FaroV5ProductNativeStyle(native.context).dark)
                }
                capture(if(expectedDark) "t04-native-dark" else "t04-native-light",expectedDark)
                click("d14-nav-CHAT"); expect(title("FARO")); openAjustes();selected(choice)
                rule.activityRule.scenario.onActivity { old=it }
                click("ajustes-theme-choice-0"); waitReplacement(old); awaitTheme(system=="yes")
                expect(title("FARO"))
            }
        } catch(failure:Throwable) {
            runCatching { capture("failure-before-cleanup") }
            throw failure
        } finally { shell("cmd uimode night no") }
    }

    private fun selected(index:Int) {
        tagged("ajustes-theme-choice-$index").performScrollTo().assertIsSelected().assertHeightIsAtLeast(48.dp)
        expect(hasText("Preferencia guardada"))
    }
    private fun waitReplacement(old:FaroV5ProductFirstDevActivity?) {
        rule.waitUntil(55_000) {
            var different=false
            runCatching { rule.activityRule.scenario.onActivity { different=it!==old && it.hasWindowFocus() } }
            different
        }
        foreground()
    }
    private fun awaitTheme(dark:Boolean) {
        rule.waitUntil(55_000) {
            var ok=false
            runCatching { rule.activityRule.scenario.onActivity {
                ok=FaroV5ProductNativeStyle(it).dark==dark && it.hasWindowFocus()
            } }
            ok
        }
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
            runCatching {android.util.Log.e("FaroAjustesM4M5",rule.onRoot().printToString())}
            throw failure
        } finally {shell("cmd uimode night no")}
    }
    private fun capture(name:String, expectedDark:Boolean?=null) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}}}
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f=File(ctx.filesDir,"ajustes-m4-m5").apply{mkdirs()}.resolve("$name.png")
        try {
            f.outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))}
            if (expectedDark != null) {
                var sum=0.0; var n=0
                for(y in bmp.height/8 until bmp.height*7/8 step 12)
                    for(x in bmp.width/12 until bmp.width*11/12 step 12) {
                        val c=bmp.getPixel(x,y)
                        sum+=(android.graphics.Color.red(c)*.2126+android.graphics.Color.green(c)*.7152+android.graphics.Color.blue(c)*.0722)/255.0
                        n++
                    }
                val mean=sum/n
                assertTrue("Actual screenshot $name mean=$mean expectedDark=$expectedDark", if(expectedDark) mean<.50 else mean>.50)
            }
        } finally { bmp.recycle() }
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
