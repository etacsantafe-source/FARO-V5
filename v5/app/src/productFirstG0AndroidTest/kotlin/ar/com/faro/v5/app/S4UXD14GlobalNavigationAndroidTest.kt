package ar.com.faro.v5.app

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.click as tap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4UXD14GlobalNavigationAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val editor = hasSetTextAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction()
    private val keys = listOf("INICIO", "CHAT", "FINANZAS", "MORE")
    private fun nav(key: String) = hasTestTag("d14-nav-$key")
    private val drawer = hasTestTag("ux01-drawer")
    private fun title(text: String) = hasTestTag("ux01-title") and hasText(text)

    @Test fun n01FourPrimaryAccessesAndCanonicalDestinations() {
        chat(); assertBar()
        rule.onNode(nav("CHAT")).assertIsSelected()
        click(nav("INICIO")); expect(title("Inicio")); rule.onNode(nav("INICIO")).assertIsSelected()
        assertFinanceFixture(); click(nav("FINANZAS")); expect(title("Finanzas")); rule.onNode(nav("FINANZAS")).assertIsSelected()
        waitNative { findViewWithTag<View>("p003a-finance") != null }
        click(nav("CHAT")); expect(title("FARO")); expect(editor)
        rule.onNode(nav("CHAT")).assertIsSelected()
    }

    @Test fun n02MoreCatalogAndReturnWithoutCreatingRoot() {
        chat(); val before = snapshot()
        click(nav("MORE")); expect(drawer)
        clickDrawer("Herramientas")
        clickDrawer("Actividad"); expect(title("Actividad"))
        rule.onNode(nav("MORE")).assertIsSelected()
        shell("input keyevent KEYCODE_BACK"); expect(title("FARO")); expect(editor)
        click(nav("MORE")); expect(drawer)
        clickDrawer("SmartCompra"); expect(title("SmartCompra"))
        rule.onNode(nav("MORE")).assertIsSelected()
        click(nav("CHAT")); expect(editor)
        click(nav("MORE")); expect(drawer)
        shell("input keyevent KEYCODE_BACK"); expect(nav("CHAT")); expect(title("FARO"))
        val after = snapshot(); assertEquals(before.activeConversationId, after.activeConversationId)
        assertEquals(before.conversations.map { it.id }.toSet(), after.conversations.map { it.id }.toSet())
    }

    @Test fun n03SavedDraftAndNoDuplicateConversation() {
        chat(); val before = snapshot(); val id = requireNotNull(before.activeConversationId)
        val draft = "D14 navegación borrador sintético"
        if (readDraft(id)?.text != draft) {
            rule.onNode(editor).performTextClearance(); rule.onNode(editor).performTextInput(draft)
            hideIme(); click(hasText("Guardar borrador") and hasClickAction() and isEnabled()); expect(hasText("Borrador guardado en este dispositivo."))
        }
        expect(editor and hasText(draft)); val saved = requireNotNull(readDraft(id)); assertEquals(draft, saved.text)
        repeat(2) { click(nav("INICIO")); expect(title("Inicio")); click(nav("CHAT")); expect(editor and hasText(draft)) }
        click(nav("CHAT")); expect(editor and hasText(draft))
        val after = snapshot(); assertEquals(id, after.activeConversationId)
        assertEquals(before.conversations.map { it.id }.toSet(), after.conversations.map { it.id }.toSet())
        assertEquals(saved, readDraft(id))
    }

    @Test fun n04FinanceRevokesAndDoesNotRedisclose() {
        chat(); assertFinanceFixture(); click(nav("FINANZAS")); expect(title("Finanzas"))
        waitNative { findViewWithTag<TextView>("p003a-status")?.text?.toString() == "Elegí una cuenta para consultar." }
        rule.activityRule.scenario.onActivity { activity ->
            val root = activity.window.decorView
            assertNull(root.findViewWithTag<View>("p003a-current"))
            val button = root.nodes().filterIsInstance<Button>().single { it.text.toString() == "Consultar cuenta demo ARS" }
            assertTrue(button.isEnabled); assertTrue(button.performClick())
        }
        waitNative { findViewWithTag<TextView>("p003a-current")?.text?.toString() == "Saldo al corte: ARS 50,00" }
        click(nav("INICIO")); waitNative { findViewWithTag<View>("p003a-finance") == null }
        click(nav("FINANZAS")); waitNative {
            findViewWithTag<TextView>("p003a-status")?.text?.toString() == "Elegí una cuenta para consultar." &&
                findViewWithTag<View>("p003a-current") == null
        }
        click(nav("CHAT")); expect(editor)
    }

    @Test fun n05Font200KeyboardRotationAndAccessibility() {
        chat(); assertBar()
        rule.activityRule.scenario.onActivity {
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2f, it.resources.configuration.fontScale, 0.01f)
            assertTrue(it.resources.configuration.screenWidthDp in 345..365)
        }
        rule.onNode(editor).performTouchInput { tap() }
        rule.waitUntil(20_000) { var visible = false; rule.activityRule.scenario.onActivity { visible = it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true }; visible }
        rule.onNode(editor).performTextClearance(); rule.onNode(editor).performTextInput("D14 teclado local")
        val send = hasText("Enviar") and hasClickAction() and isEnabled()
        expect(send); rule.onNode(send).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        hideIme(); assertBar()
        var originalOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        rule.activityRule.scenario.onActivity { originalOrientation = it.requestedOrientation }
        try {
            shell("wm user-rotation lock 1")
            rule.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            awaitConfig { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
            chat(); assertBar(); click(nav("MORE")); expect(drawer); shell("input keyevent KEYCODE_BACK"); assertBar()
        } finally {
            shell("wm user-rotation lock 0")
            rule.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            awaitConfig { it.orientation == Configuration.ORIENTATION_PORTRAIT }
            rule.activityRule.scenario.onActivity { it.requestedOrientation = originalOrientation }
        }
    }

    @Test fun n06ReviewDoesNotDispatchAndLegacyHostRemainsIsolated() {
        chat(); val canonical = snapshot(); val id = requireNotNull(canonical.activeConversationId)
        val decisions = AtomicInteger(); val effects = AtomicInteger()
        val pending = ConversationPlanReviewSnapshot(id, "d14-pending", "test-owner", 0,
            PlanFingerprint("d14-test-fingerprint"), "Review sintética D14 sin autorización")
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(activity = it, s4NavigationMode = true,
                workspaceReadPort = ConversationWorkspaceReadPort { canonical },
                timelineReadPort = ConversationTimelineReadPort { null },
                reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                reviewPort = object : ConversationReviewPort {
                    override suspend fun reviews(conversationId: ConversationId) = if (conversationId == id) listOf(pending) else emptyList()
                    override suspend fun decide(intent: ConversationPlanReviewIntent, idempotencyKey: IdempotencyKey): ConversationReviewDecision {
                        decisions.incrementAndGet(); return ConversationReviewDecision.Rejected
                    }
                }, applyRequestPort = object : ConversationApplyRequestPort {
                    override suspend fun request(context: ConversationPlanReviewContext): ConversationApplyHostOutcome {
                        effects.incrementAndGet(); error("Navigation must not Apply")
                    }
                })
        }
        expect(hasText("Revisar cambios") and hasClickAction())
        click(nav("INICIO")); click(nav("CHAT")); expect(hasText("Revisar cambios") and hasClickAction())
        assertEquals(0, decisions.get()); assertEquals(0, effects.get())
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(activity = it, s4NavigationMode = false,
                workspaceReadPort = ConversationWorkspaceReadPort { canonical },
                timelineReadPort = ConversationTimelineReadPort { null })
        }
        expect(hasText("Chat")); expect(hasTestTag("d14-navigation"), 0)
    }

    @Test fun n07ActualThemesAndOfflinePackage() {
        try {
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                shell("cmd uimode night $mode")
                awaitConfig { (it.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO) }
                chat(); assertBar(); capture(if (dark) "nav-dark" else "nav-light")
                click(nav("MORE")); expect(drawer); capture(if (dark) "more-dark" else "more-light")
                shell("input keyevent KEYCODE_BACK"); assertBar()
            }
            rule.activityRule.scenario.onActivity {
                assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
                assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            }
        } finally { shell("cmd uimode night no") }
    }

    private fun assertBar() {
        val bounds = keys.map { key ->
            expect(nav(key)); rule.onNode(nav(key)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            rule.onNode(nav(key)).fetchSemanticsNode().boundsInRoot
        }
        assertTrue(bounds.zipWithNext().all { (a,b) -> a.left < b.left && a.right <= b.left + 1f })
        listOf("Inicio", "Chat", "Finanzas", "Más").zip(keys).forEach { (label,key) ->
            rule.onNode(nav(key)).assert(hasText(label))
        }
    }
    private fun chat() {
        expect(hasTestTag("d14-navigation"))
        if (count(title("FARO")) != 1) click(nav("CHAT"))
        rule.waitUntil(60_000) { count(editor) == 1 || count(start and isEnabled()) == 1 }
        if (count(start and isEnabled()) == 1) click(start and isEnabled())
        expect(editor)
    }
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher, n: Int = 1) = rule.waitUntil(60_000) { count(m) == n }
    private fun click(m: SemanticsMatcher) { expect(m); rule.onNode(m).performClick(); rule.waitForIdle() }
    private fun clickDrawer(label: String) { val m = hasText(label) and hasClickAction(); expect(m); rule.onNode(m).performScrollTo().assertIsDisplayed().performClick(); rule.waitForIdle() }
    private fun snapshot(): ConversationWorkspaceSnapshot { val s = session(); return runBlocking(Dispatchers.IO) { s.workspaceReadPort.readSnapshot() } }
    private fun readDraft(id: ConversationId): ConversationDraftSnapshot? { val s = session(); return runBlocking(Dispatchers.IO) { s.composerPort.read(id) } }
    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var value: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { value = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible = true }.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return requireNotNull(value)
    }
    private fun hideIme() {
        rule.activityRule.scenario.onActivity { a -> a.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0) }
        rule.waitUntil(20_000) { var hidden = false; rule.activityRule.scenario.onActivity { hidden = it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != true }; hidden }
    }
    private fun awaitConfig(valid: (Configuration) -> Boolean) = rule.waitUntil(45_000) {
        var ok = false; rule.activityRule.scenario.onActivity { ok = valid(it.resources.configuration) }; ok
    }
    private fun assertFinanceFixture() = rule.activityRule.scenario.onActivity {
        assertTrue("P003A synthetic fixture not offered in the actual APK",
            FaroV5ProductFinanceSyntheticRead.isOffered(it.applicationContext))
    }
    private fun waitNative(condition: View.() -> Boolean) {
        try {
            rule.waitUntil(60_000) {
                runCatching { var good = false; rule.activityRule.scenario.onActivity { good = it.window.decorView.condition() }; good }.getOrDefault(false)
            }
        } catch (failure: Throwable) {
            var evidence = ""
            rule.activityRule.scenario.onActivity { a ->
                val v = a.window.decorView.findViewWithTag<View>("p003a-finance")
                val offered = FaroV5ProductFinanceSyntheticRead.isOffered(a.applicationContext)
                evidence = "offered=$offered focused=${a.hasWindowFocus()} lifecycle=${a.lifecycle.currentState} mount=${v != null} status=${a.window.decorView.findViewWithTag<TextView>("p003a-status")?.text}"
            }
            throw AssertionError("Native Finance assertion failed: $evidence", failure)
        }
    }
    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes); if (this@nodes is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).nodes())
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "d14").apply { mkdirs() }.resolve("$name.png")
        val bmp = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try { file.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
