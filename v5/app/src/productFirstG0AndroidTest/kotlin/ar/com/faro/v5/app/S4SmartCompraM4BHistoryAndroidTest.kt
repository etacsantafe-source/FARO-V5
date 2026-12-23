package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.*
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4SmartCompraM4BHistoryAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.RECORD)
    private val menuRoot get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT)

    private fun hidden() {
        expect(hasTestTag("smartcompra-m3"))
        assertEquals(0, count(hasTestTag("smartcompra-m4a-connected")))
        assertEquals(0, count(hasTestTag("smartcompra-stock-arroz-UNIT")))
        assertEquals(0, count(hasTestTag("smartcompra-need-porotos-UNIT")))
        assertEquals(0, count(hasTestTag("smartcompra-m4a-detail")))
    }
    private fun consult() {
        awaitForeground()
        click("smartcompra-m4a-consult")
        expect(hasTestTag("smartcompra-m4a-connected"))
    }
    private fun dbHashes(): Map<String, List<Byte>> = root.walkTopDown()
        .filter { it.isFile && it.name.endsWith(".db") }.associate {
            it.relativeTo(root).path to MessageDigest.getInstance("SHA-256").digest(it.readBytes()).toList()
        }
    private fun assertNoMenu() {
        assertFalse(menuRoot.exists())
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-kitchen-enrollment-v1.receipt").exists())
    }
    private fun assertAuthenticInventory() {
        select(2); inspect("smartcompra-stock")
        expectedText("2 renglones de producto y unidad"); expectedText("2 con disponible"); expectedText("0 sin disponible")
        inspect("smartcompra-stock-arroz-UNIT")
        expectedText("Disponible: 7 unid. · Físico: 7 unid. · Reservado: 0 unid. · Pendiente de recepción: 3 unid.")
        inspect("smartcompra-stock-porotos-UNIT")
        expectedText("Disponible: 3 unid. · Físico: 3 unid. · Reservado: 0 unid. · Pendiente de recepción: 2 unid.")
        assertEquals(0, count(hasTestTag("smartcompra-stock-ingrediente-ajeno-UNIT")))
        assertEquals(0, count(hasText("ingrediente-ajeno", substring = true, ignoreCase = true)))
    }
    @Test fun h01VerifiedPurchaseHistoryThemes() = themes("h01") { theme ->
        open(); assertEnvironment(); hidden(); tabs(); consult()
        val before = dbHashes(); assertTrue(before.size >= 5); assertNoMenu()
        inspect("smartcompra-activity"); expectedText("2 compras verificadas")
        inspect("smartcompra-purchase-m4a-rice-lot")
        expectedText("Comprado: 10 unid. · Recibido neto: 7 unid. · Pendiente: 3 unid.")
        inspect("smartcompra-purchase-m4a-beans-lot")
        expectedText("Comprado: 5 unid. · Recibido neto: 3 unid. · Pendiente: 2 unid.")
        assertEquals(0, count(hasText("ingrediente-ajeno", substring = true, ignoreCase = true)))
        click("smartcompra-purchase-m4a-rice-lot")
        expectedText("Compra m4a-rice-lot", true)
        expectedText("Evento r-m4a-rice-lot", true)
        expectedText("no recibo de Apply", true); capture("history-$theme")
        click("smartcompra-m4a-close")
        click("smartcompra-receipts")
        expectedText("m4a-beans-lot: 2 unid.", true)
        expectedText("m4a-rice-lot: 3 unid.", true)
        capture("pending-$theme")
        click("smartcompra-m4a-close")
        select(2); click("smartcompra-stock-arroz-UNIT")
        expectedText("Historial de movimientos", true)
        expectedText("Evento r-m4a-rice-lot", true)
        capture("movement-$theme")
        assertEquals(before, dbHashes()); assertNoMenu()
    }

    @Test fun h02HistoryRevocationAndNoForeignData() {
        open(); hidden(); consult()
        val before = dbHashes(); assertTrue(before.size >= 5)
        click("smartcompra-purchase-m4a-beans-lot")
        expectedText("Compra m4a-beans-lot", true)
        select(1)
        assertEquals(0, count(hasTestTag("smartcompra-m4a-detail")))
        click("d14-nav-CHAT"); expect(title("FARO")); open(); hidden()
        assertEquals(0, count(hasTestTag("smartcompra-purchase-m4a-beans-lot")))
        rule.activityRule.scenario.recreate(); awaitForeground(); open(); hidden()
        capture("revoked")
        consult(); inspect("smartcompra-activity")
        assertEquals(0, count(hasText("ingrediente-ajeno", substring = true, ignoreCase = true)))
        assertEquals(before, dbHashes()); assertNoMenu()
    }

    private fun title(value: String) = hasTestTag("ux01-title") and hasText(value)
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(45_000) { count(m) > 0 }
    private fun expectedText(value: String, partial: Boolean = false) = expect(hasText(value, substring = partial))
    private fun tagged(tag: String): SemanticsNodeInteraction { expect(hasTestTag(tag)); return rule.onNodeWithTag(tag) }
    private fun inspect(tag: String) { tagged(tag).performScrollTo().assertIsDisplayed() }
    private fun click(tag: String) { val node = tagged(tag); runCatching { node.performScrollTo() }; node.performClick(); rule.waitForIdle() }
    private fun select(i: Int) { click("smartcompra-tab-$i"); tagged("smartcompra-tab-$i").assertIsSelected(); expect(hasTestTag("smartcompra-panel-$i")) }
    private fun tabs() {
        for (i in 0..2) { inspect("smartcompra-tab-$i"); tagged("smartcompra-tab-$i").assertHeightIsAtLeast(48.dp) }
        tagged("smartcompra-tab-0").assertIsSelected()
    }
    private fun open() {
        awaitForeground()
        if (count(title("SmartCompra")) == 0) {
            click("d14-nav-MORE"); val target = hasText("SmartCompra") and hasClickAction()
            expect(target); rule.onNode(target).performScrollTo().performClick()
        }
        expect(title("SmartCompra")); expect(hasTestTag("smartcompra-m3"))
        tagged("d14-nav-MORE").assertIsSelected()
    }
    private fun awaitForeground() {
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var ready = false
            rule.activityRule.scenario.onActivity { ready = it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && it.hasWindowFocus() }
            ready
        }
        rule.waitForIdle()
    }
    private fun assertEnvironment() = rule.activityRule.scenario.onActivity {
        assertEquals(35, android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(), it.resources.configuration.fontScale, 0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun themes(case: String, run: (String) -> Unit) {
        var stage = "initial"
        try {
            awaitForeground()
            for ((mode, theme) in listOf("yes" to "dark", "no" to "light")) {
                stage = theme; shell("cmd uimode night $mode")
                val expected = if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                rule.waitUntil(45_000) {
                    var ok = false
                    rule.activityRule.scenario.onActivity { ok = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == expected }
                    ok
                }
                awaitForeground(); rule.activityRule.scenario.recreate(); awaitForeground()
                rule.activityRule.scenario.onActivity { assertEquals(expected, it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) }
                run(theme)
            }
        } catch (failure: Throwable) {
            runCatching { capture("failure-$case-$stage") }
            runCatching { android.util.Log.e("FaroSmartCompraM4A", rule.onRoot().printToString()) }
            throw failure
        } finally { shell("cmd uimode night no") }
    }
    private fun hideIme() {
        rule.activityRule.scenario.onActivity { a ->
            a.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0)
        }
        rule.waitUntil(20_000) {
            var hidden = false
            rule.activityRule.scenario.onActivity { hidden = it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != true }
            hidden
        }
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        val frames = java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val choreographer = android.view.Choreographer.getInstance()
            choreographer.postFrameCallback { choreographer.postFrameCallback { frames.countDown() } } }
        assertTrue(frames.await(5, java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f = File(ctx.filesDir, "smartcompra-m4b-history").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
