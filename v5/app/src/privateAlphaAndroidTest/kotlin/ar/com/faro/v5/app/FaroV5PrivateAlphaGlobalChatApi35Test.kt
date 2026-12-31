package ar.com.faro.v5.app

import android.Manifest
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** G1 scoped real UI smoke on the exact signed 78 installed by the preceding update test. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaGlobalChatApi35Test {
    @get:Rule val rule = createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private fun tag(t: String) = hasTestTag(t)
    private fun title(t: String) = tag("ux01-title") and hasText(t)
    private fun count(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().size
    private fun expect(m: SemanticsMatcher) {
        rule.waitUntil(60_000) { runCatching { count(m)==1 }.getOrDefault(false) }
    }
    private fun foreground() {
        rule.waitUntil(60_000) {
            var live = false
            runCatching { rule.activityRule.scenario.onActivity {
                live = it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            } }
            live
        }
        rule.waitForIdle()
    }
    private fun click(m: SemanticsMatcher, scroll: Boolean = false) {
        expect(m)
        val node=rule.onNode(m)
        if(scroll && !node.isDisplayed()) node.performScrollTo()
        foreground()
        node.assertIsDisplayed().performTouchInput { click(center) }
        rule.waitForIdle()
    }
    private fun shell(command:String):String = ParcelFileDescriptor.AutoCloseInputStream(
        instr.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    private fun capture(name:String) {
        foreground()
        val path="/data/local/tmp/faro-alpha-g1-$name.png"
        shell("screencap -p $path")
        assertTrue("Missing screenshot $name", shell("stat -c %s $path").trim().toLong() > 10_000)
    }
    private fun drawer(label:String) {
        click(hasContentDescription("Abrir menú"));expect(tag("ux01-drawer"))
        if(label=="Chat") click(tag("alpha-g1-drawer-chat"), true)
        else click(hasText(label) and hasClickAction(), true)
        expect(title(if(label=="Chat") "FARO" else label))
    }
    private fun draft():String {
        expect(tag("alpha-g1-draft"))
        return rule.onNode(tag("alpha-g1-draft")).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
    }
    private fun assertComposer(expected:String) {
        expect(tag("alpha-g1-composer"));expect(tag("alpha-g1-draft"))
        assertEquals(expected,draft())
        rule.onNode(tag("alpha-g1-mic")).assertIsNotEnabled()
        rule.onNode(tag("alpha-g1-send")).assertIsNotEnabled()
        rule.onNode(tag("alpha-g1-availability")).assertIsDisplayed()
        rule.onAllNodes(tag("d14-navigation")).assertCountEquals(0)
    }
    private fun waitFinance() {
        rule.waitUntil(60_000) {
            var shown = false
            rule.activityRule.scenario.onActivity {
                shown = it.window.decorView.findViewWithTag<View>("d25-dev-badge")?.isShown==true
            }
            shown
        }
    }
    private fun themeLight() {
        drawer("Ajustes")
        val choice=tag("ajustes-theme-choice-1")
        expect(choice)
        if(count(choice and isSelected())==0) click(choice,true)
        rule.waitUntil(60_000) {
            var ok=false
            runCatching { rule.activityRule.scenario.onActivity {
                ok=it.hasWindowFocus() &&
                    (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_NO
            } }
            ok
        }
        foreground()
        expect(title("FARO") or title("Ajustes"))
        if(count(title("FARO"))==1) drawer("Ajustes")
        rule.onNode(choice).assertIsSelected()
    }
    @Test fun g1GlobalBarNavigationAndNoDispatch() {
        assertEquals(78L, AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
        assertEquals(PackageManager.PERMISSION_DENIED,
            ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        @Suppress("DEPRECATION") val info=ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_PERMISSIONS)
        assertFalse(info.requestedPermissions.orEmpty().contains(Manifest.permission.RECORD_AUDIO))
        assertTrue(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        expect(title("FARO"));expect(tag("alpha-g1-chat-unbound"))
        assertComposer("")
        drawer("Finanzas"); waitFinance()
        val fixture="Consulta de prueba G1"
        assertComposer("")
        capture("finance-dark")
        click(tag("alpha-g1-draft"))
        rule.onNode(tag("alpha-g1-draft")).performTextInput(fixture)
        assertComposer(fixture)
        click(tag("alpha-g1-expand"));expect(title("FARO"))
        expect(tag("alpha-g1-chat-unbound"));assertComposer(fixture)
        // Android IME consumes Back until the native hide animation finishes.
        // Wait for the actual window inset, not merely Compose idle (which
        // can return while the keyboard still owns the next Android event).
        fun imeHidden(): Boolean {
            var hidden = false
            rule.activityRule.scenario.onActivity { activity ->
                hidden = activity.window.decorView.rootWindowInsets
                    ?.isVisible(android.view.WindowInsets.Type.ime()) == false
            }
            return hidden
        }
        shell("input keyevent KEYCODE_BACK")
        rule.waitUntil(60_000) { imeHidden() }
        rule.waitForIdle()
        if(count(title("FARO"))==1) {
            foreground()
            assertTrue("IME must be hidden before navigation Back", imeHidden())
            shell("input keyevent KEYCODE_BACK")
        }
        expect(title("Finanzas"));waitFinance();assertComposer(fixture)
        click(tag("alpha-g1-close"));expect(tag("alpha-g1-launcher"))
        rule.onAllNodes(tag("alpha-g1-composer")).assertCountEquals(0)
        click(tag("alpha-g1-launcher"));assertComposer(fixture)
        drawer("Agenda")
        click(tag("alpha-g1-expand"));expect(title("FARO"))
        assertComposer(fixture);capture("chat-dark")
        click(tag("alpha-g1-reduce"));expect(title("Agenda"));assertComposer(fixture)
        drawer("Chat");expect(tag("alpha-g1-chat-unbound"));assertComposer(fixture)
        drawer("Ajustes")
        click(tag("ajustes-update-detail"),true)
        expect(tag("alpha-update-check"))
        themeLight()
        drawer("Finanzas");waitFinance()
        // Recreation must not persist the G1 transient input in a bundle/store.
        assertComposer("")
        capture("finance-light")
        click(tag("alpha-g1-expand"));expect(title("FARO"));assertComposer("")
        capture("chat-light")
        click(tag("alpha-g1-reduce"));expect(title("Finanzas"));waitFinance()
        assertTrue(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        android.util.Log.i("FARO_G1","GLOBAL_CHAT_VISUAL_SINGLE_COMPOSER_NO_DISPATCH_PASS")
    }
}
