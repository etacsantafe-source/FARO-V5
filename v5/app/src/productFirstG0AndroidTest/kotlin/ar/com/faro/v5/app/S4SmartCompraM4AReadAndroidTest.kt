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
class S4SmartCompraM4AReadAndroidTest {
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
    @Test fun a01OwnGestureVerifiedStockAndPlanThemes() = themes("a01") { theme ->
        open(); assertEnvironment(); hidden(); tabs()
        if (theme == "dark") { assertFalse(root.exists()); assertFalse(receipt.exists()) }
        consult(); assertTrue(root.isDirectory); assertTrue(receipt.isFile); assertNoMenu()
        val before = dbHashes(); assertTrue(before.size >= 5)
        inspect("smartcompra-next"); expectedText("1 renglón con faltante"); capture("overview-$theme")
        select(1); inspect("smartcompra-need-porotos-UNIT")
        expectedText("Necesario: 6 unid. · Disponible: 3 unid. · Faltan: 3 unid. · Pendiente: 2 unid. · Si se recibe, faltan: 1 unid.", true)
        expectedText("Precios comparables no disponibles"); expectedText("Review y Apply no conectados")
        assertEquals(0, count(hasTestTag("smartcompra-check-0"))); capture("plan-$theme")
        assertAuthenticInventory(); capture("inventory-$theme")
        click("smartcompra-filter-1"); expect(hasTestTag("smartcompra-stock-porotos-UNIT"))
        assertEquals(0, count(hasTestTag("smartcompra-stock-arroz-UNIT")))
        click("smartcompra-stock-porotos-UNIT"); inspect("smartcompra-m4a-detail")
        expectedText("Disponible: 3 unid.", true)
        click("smartcompra-m4a-close")
        click("smartcompra-filter-2"); expectedText("Sin coincidencias en el inventario consultado")
        assertEquals(before, dbHashes()); assertNoMenu()
    }

    @Test fun a02RevokeNavigateRecreateExpireAndFreshGesture() {
        open(); hidden(); consult()
        val before = dbHashes(); assertTrue(before.size >= 5)
        // Direct navigation revokes instead of carrying a projection into another module.
        click("d14-nav-CHAT"); expect(title("FARO")); open(); hidden(); consult()
        rule.activityRule.scenario.recreate(); awaitForeground(); open(); hidden(); consult()
        // A real native pause, followed by fresh launcher admission.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitForeground(); open(); hidden(); consult()
        // Wait out the actual 30-second monotonic grant, not a fake clock.
        rule.waitUntil(40_000) { count(hasTestTag("smartcompra-m4a-connected")) == 0 }
        hidden(); capture("expired")
        consult(); expect(hasTestTag("smartcompra-m4a-cut")); capture("fresh")
        assertEquals(before, dbHashes()); assertNoMenu()
    }

    @Test fun a03AlteredReceiptDeniedWithoutReenrollment() {
        open(); consult()
        val before = dbHashes(); assertTrue(before.size >= 5); assertTrue(receipt.isFile)
        click("d14-nav-CHAT"); expect(title("FARO")); open(); hidden()
        val corrupt = "invalid-authentication-record".toByteArray(Charsets.UTF_8)
        receipt.writeBytes(corrupt)
        awaitForeground(); click("smartcompra-m4a-consult")
        expect(hasTestTag("smartcompra-m4a-unavailable")); hidden()
        assertArrayEquals(corrupt, receipt.readBytes())
        assertEquals(before, dbHashes()); assertNoMenu(); capture("denied")
    }

    @Test fun a04MissingPortNoData() {
        awaitForeground()
        // Exact same real Activity, explicit surface mount without a read source/port.
        rule.activityRule.scenario.onActivity { FaroV5SurfaceHost.install(it, s4NavigationMode = true) }
        awaitForeground(); open(); assertEnvironment(); hidden()
        assertEquals(0, count(hasTestTag("smartcompra-m4a-consult")))
        assertFalse(root.exists()); assertFalse(receipt.exists()); assertNoMenu()
        capture("no-port")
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
        val f = File(ctx.filesDir, "smartcompra-m4a").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
