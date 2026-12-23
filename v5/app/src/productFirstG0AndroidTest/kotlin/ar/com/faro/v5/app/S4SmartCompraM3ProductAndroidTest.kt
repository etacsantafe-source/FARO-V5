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
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4SmartCompraM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val sample = FaroV5SmartCompraProductPreview(
        itemCount = 6, quotedCount = 4, partialArs = 32400, comparableCount = 4,
        quotes = listOf(FaroV5SmartCompraSampleQuote("Comercio A", 18200, "sample-basket"),
            FaroV5SmartCompraSampleQuote("Comercio B", 19600, "sample-basket")),
        receiptsPending = 1, shortageCount = 2, recent = "Compra registrada · Ayer · 8 productos · $ 28.900",
        total = 20, available = 18, missing = 2,
        list = listOf(FaroV5SmartCompraSampleRow("Arroz", "1 kg"), FaroV5SmartCompraSampleRow("Leche", "2 L"),
            FaroV5SmartCompraSampleRow("Tomate", "500 g")),
        inventory = listOf(FaroV5SmartCompraSampleRow("Arroz", "1,5 kg"), FaroV5SmartCompraSampleRow("Leche", "2 L"),
            FaroV5SmartCompraSampleRow("Tomate", "0,4 kg"),
            FaroV5SmartCompraSampleRow("Aceite", "Stock bajo", FaroV5SmartCompraSampleState.LOW),
            FaroV5SmartCompraSampleRow("Huevos", "Faltante", FaroV5SmartCompraSampleState.MISSING),
            FaroV5SmartCompraSampleRow("Harina", "Faltante", FaroV5SmartCompraSampleState.MISSING)),
    )

    @Test fun s01OrdinaryHostUnknownAndNavigation() = themes("s01") { theme ->
        open(); assertEnvironment(); tabs()
        expectedText("Conexión pendiente · No hay datos de SmartCompra disponibles.")
        assertEquals(0, count(hasText("6 productos")))
        assertEquals(0, count(hasTestTag("smartcompra-supply-consult")))
        inspect("smartcompra-next"); capture("unknown-$theme")
        click("smartcompra-list-open"); expect(hasTestTag("smartcompra-panel-1"))
        expectedText("Sin lista verificada"); expectedText("Precios comparables no disponibles")
        click("smartcompra-review"); expect(hasTestTag("smartcompra-detail"))
        expectedText("Review y Apply no conectados", true); click("smartcompra-detail-close")
        select(2); expectedText("Cobertura de inventario no disponible"); expectedText("Sin inventario verificado")
        click("smartcompra-lots"); expectedText("Sin fuente conectada.", true); click("smartcompra-detail-close")
        click("d14-nav-CHAT"); expect(title("FARO"))
        click("d14-nav-FINANZAS"); expect(title("Finanzas"))
        open(); assertEquals(1, count(hasTestTag("d14-navigation")))
        assertNoKitchenRoot()
    }

    @Test fun s02ExplicitPreviewAndDetails() = themes("s02") { theme ->
        mount(sample); open(); assertEnvironment(); tabs()
        expectedText("Vista de prueba · Datos sintéticos. No representan tus compras.")
        expectedText("6 productos"); expectedText("$ 32.400"); expectedText("Estimación parcial · 4 de 6 precios")
        inspect("smartcompra-next"); capture("overview-$theme")
        click("smartcompra-alert-missing"); expect(hasTestTag("smartcompra-panel-2"))
        inspect("smartcompra-product-Huevos"); inspect("smartcompra-product-Harina")
        assertEquals(0, count(hasTestTag("smartcompra-product-Arroz")))
        select(1); inspect("smartcompra-shopping"); capture("shopping-$theme")
        tagged("smartcompra-check-0").performScrollTo().assertIsOff().performClick().assertIsOn()
        expectedText("4 productos comparables · misma canasta")
        expectedText("Comercio A · $ 18.200"); expectedText("Comercio B · $ 19.600")
        inspect("smartcompra-quote-1"); capture("comparison-$theme")
        click("smartcompra-review"); expectedText("Review y Apply no conectados", true); click("smartcompra-detail-close")
        select(2); inspect("smartcompra-stock"); expectedText("20 productos totales"); expectedText("18 disponibles"); expectedText("2 faltantes")
        capture("inventory-$theme")
        click("smartcompra-filter-0")
        tagged("smartcompra-search").performScrollTo().performTextInput("Leche")
        hideIme()
        inspect("smartcompra-product-Leche"); assertEquals(0, count(hasTestTag("smartcompra-product-Arroz")))
        click("smartcompra-product-Leche"); expectedText("2 L · Ejemplo", true); click("smartcompra-detail-close")
        assertNoKitchenRoot()
    }

    @Test fun s03IncompletePreviewFailsClosed() {
        mount(FaroV5SmartCompraProductPreview(itemCount = 2, quotedCount = 3, partialArs = 9999,
            comparableCount = 2, quotes = listOf(FaroV5SmartCompraSampleQuote("A", 100, "a"),
                FaroV5SmartCompraSampleQuote("B", 200, "b")), total = 8, available = 4, missing = 1))
        open(); assertEnvironment()
        expectedText("Estimación sin datos verificados")
        assertEquals(0, count(hasText("$ 9.999")))
        assertEquals(0, count(hasTestTag("smartcompra-coverage")))
        select(1); expectedText("Precios comparables no disponibles")
        assertEquals(0, count(hasTestTag("smartcompra-quote-0")))
        select(2); expectedText("Cobertura de inventario no disponible")
        expectedText("Disponibles: sin dato"); expectedText("Faltantes: sin dato")
        inspect("smartcompra-stock"); capture("partial-light")
        assertNoKitchenRoot()
    }

    private fun assertNoKitchenRoot() {
        assertFalse(File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT).exists())
        assertFalse(File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.RECORD).exists())
        assertFalse(File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT).exists())
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-kitchen-enrollment-v1.receipt").exists())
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
    private fun mount(preview: FaroV5SmartCompraProductPreview) {
        awaitForeground()
        rule.activityRule.scenario.onActivity { FaroV5SurfaceHost.install(it, s4NavigationMode = true, productSmartCompraPreview = preview) }
        awaitForeground()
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
            runCatching { android.util.Log.e("FaroSmartCompraM3", rule.onRoot().printToString()) }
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
        val f = File(ctx.filesDir, "smartcompra-m3").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
