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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.FaroV5KitchenPreviewRow
import ar.com.faro.v5.surface.FaroV5KitchenPreviewSpace
import ar.com.faro.v5.surface.FaroV5KitchenProductPreview
import ar.com.faro.v5.surface.FaroV5ProductIndicatorTone
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4KitchenM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val fixture = FaroV5KitchenProductPreview(
        readyPortions = 12, readyCount = 4, nextDay = "Mañana", nextCount = 3,
        suggestions = listOf(
            FaroV5KitchenPreviewRow("Lasaña lista", "Ya preparada · Freezer", "4 porciones"),
            FaroV5KitchenPreviewRow("Tortilla de verduras", "Con ingredientes disponibles", "25 min"),
        ),
        attention = listOf(
            FaroV5KitchenPreviewRow("Consumir primero", "Conservar y consumir pronto", tone = FaroV5ProductIndicatorTone.PREVENTIVE),
            FaroV5KitchenPreviewRow("Capacidad del freezer", "Sin dato confirmado", tone = FaroV5ProductIndicatorTone.UNAVAILABLE),
        ),
        storage = listOf(FaroV5KitchenPreviewSpace("Heladera", 62), FaroV5KitchenPreviewSpace("Freezer", null),
            FaroV5KitchenPreviewSpace("Despensa", 45)),
        supply = FaroV5KitchenPreviewRow("Verduras y lácteos", "Según faltantes de la muestra", "5 productos"),
        weekTitle = "Semana del 14 al 20 de diciembre",
        weekDays = listOf("L 14", "M 15", "X 16", "J 17", "V 18", "S 19", "D 20"),
        weekCaption = "Próxima jornada · mañana",
        plannedPortions = 16, plannedTime = "1 h 40 min",
        planned = listOf(FaroV5KitchenPreviewRow("Milanesas", "8 porciones"),
            FaroV5KitchenPreviewRow("Tarta", "4 porciones"), FaroV5KitchenPreviewRow("Salsa", "4 porciones")),
        coverage = "6 días estimados", projected = FaroV5KitchenPreviewSpace("Freezer", 75),
        recipes = listOf(FaroV5KitchenPreviewRow("Tortilla de verduras", "Receta de muestra")),
        readyItems = listOf(FaroV5KitchenPreviewRow("Lasaña", "Freezer", "4 porciones"),
            FaroV5KitchenPreviewRow("Guiso", "Heladera", "3 porciones")),
        foods = listOf(FaroV5KitchenPreviewRow("Huevos", "Heladera", "6 unidades"),
            FaroV5KitchenPreviewRow("Arroz", "Despensa", "500 g")),
        preservation = listOf(FaroV5KitchenPreviewRow("Revisar conservación", "Consumir pronto", tone = FaroV5ProductIndicatorTone.PREVENTIVE)),
    )

    @Test fun k01ActualHostUnknownAndNavigation() {
        themes("k01") { theme ->
            openKitchen()
            assertEnvironment()
            assertTabs()
            tagged("cocina-source").assert(hasText("Conexión pendiente · No hay datos de Cocina disponibles."))
            expect(hasText("No disponible"), atLeast = 1)
            capture("unknown-$theme")
            detail("cocina-suggestions-link", "Sin fuente conectada")
            select(1); inspect("cocina-calendar")
            detail("cocina-calendar-link", "Sin fuente conectada")
            disabled("cocina-disabled-Nueva preparación o jornada")
            select(2); inspect("cocina-search")
            inspect("cocina-inventory-spaces")
            expect(hasText("Sin dato"), atLeast = 1)
            disabled("cocina-disabled-Registrar ingreso")
            click("d14-nav-CHAT"); expect(title("FARO"))
            click("d14-nav-FINANZAS"); expect(title("Finanzas"))
            openKitchen()
            click("d14-nav-CHAT")
            expect(title("FARO"))
            assertEquals(1, count(hasTestTag("d14-navigation")))
        }
    }

    @Test fun k02ExplicitPreviewCapturesAndPresentationJourneys() {
        themes("k02") { theme ->
            mount(fixture)
            openKitchen(); assertEnvironment(); assertTabs()
            tagged("cocina-source").assert(hasText("Vista de prueba · Datos sintéticos. No representan tu cocina."))
            expect(hasText("12 porciones"))
            capture("overview-$theme")
            detail("cocina-suggestions-link", "Lasaña lista · Ya preparada · Freezer · 4 porciones")
            inspect("cocina-attention")
            expect(hasText("Sin dato confirmado"), atLeast = 1)
            inspect("cocina-storage"); expect(hasText("Sin dato"), atLeast = 1)
            // Scroll to actual content rather than the parent card: a partially
            // visible card does not guarantee that its rings are on screen.
            rule.onNodeWithText("Despensa").performScrollTo().assertIsDisplayed()
            capture("overview-storage-$theme")
            inspect("cocina-supply")
            rule.onNodeWithText("5 productos").performScrollTo().assertIsDisplayed()
            capture("overview-supply-$theme")
            detail("cocina-supply-link", "Conexión con SmartCompra pendiente.")
            disabled("cocina-disabled-Planificar")
            disabled("cocina-disabled-Registrar")
            inspect("cocina-open-recipes"); tagged("cocina-open-recipes").assertHeightIsAtLeast(48.dp)
            select(1); capture("planning-$theme")
            detail("cocina-planned-link", "Milanesas · 8 porciones")
            inspect("cocina-coverage"); expect(hasText("6 días estimados"))
            inspect("cocina-projected"); expect(hasText("75% ocupado · 25% libre"))
            select(2); capture("inventory-$theme")
            inspect("cocina-ready-items"); expect(hasText("Lasaña"))
            expect(hasText("12 porciones")); expect(hasText("4 preparaciones"))
            inspect("cocina-inventory-spaces")
            disabled("cocina-disabled-configurar")
            inspect("cocina-search")
            tagged("cocina-search").performTextInput("Lasaña")
            hideIme()
            inspect("cocina-ready-items")
            expect(hasText("Lasaña")); assertEquals(0, count(hasText("Guiso")))
            inspect("cocina-search"); tagged("cocina-search").performTextClearance()
            hideIme()
            inspect("cocina-filter-2"); tagged("cocina-filter-2").performClick()
            inspect("cocina-foods"); expect(hasText("Huevos"))
            assertEquals(0, count(hasTestTag("cocina-ready-items")))
            inspect("cocina-filter-0"); tagged("cocina-filter-0").performClick()
            inspect("cocina-preservation")
            click("d14-nav-CHAT"); expect(title("FARO"))
        }
    }

    @Test fun k03ExplicitEmptyAndLegacyIsolation() {
        mount(FaroV5KitchenProductPreview(readyPortions = 0, readyCount = 0,
            suggestions = emptyList(), attention = emptyList(), storage = emptyList(),
            planned = emptyList(), readyItems = emptyList(), foods = emptyList(), preservation = emptyList()))
        openKitchen(); expect(hasText("0 porciones"))
        expect(hasText("Sin elementos en la muestra"), atLeast = 1)
        detail("cocina-suggestions-link", "Sin elementos en la muestra")
        select(2)
        inspect("cocina-inventory-spaces"); expect(hasText("Sin espacios en la muestra"))
        rule.activityRule.scenario.onActivity { FaroV5SurfaceHost.install(it, s4NavigationMode = false, productKitchenPreview = fixture) }
        rule.waitUntil(45_000) { count(hasTestTag("d14-navigation")) == 0 }
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        expect(menu)
        rule.onNode(menu).performClick(); rule.waitForIdle()
        expect(hasText("SmartCompra") and hasClickAction())
        assertEquals(0, count(hasText("Cocina") and hasClickAction()))
        assertEquals(0, count(hasTestTag("cocina-m3")))
    }

    private fun mount(preview: FaroV5KitchenProductPreview) {
        // A theme change recreates ProductFirstDevActivity. Its asynchronous
        // workspace startup replaces the content when the real session is ready.
        // Wait for that host, not only Configuration.uiMode, before injecting
        // the explicit instrumentation-only presentation snapshot.
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var ready = false
            rule.activityRule.scenario.onActivity { activity ->
                ready = activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                    activity.hasWindowFocus()
            }
            ready
        }
        rule.waitForIdle()
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(it, s4NavigationMode = true, productKitchenPreview = preview)
        }
        expect(hasTestTag("d14-navigation"))
    }
    private fun title(value: String) = hasTestTag("ux01-title") and hasText(value)
    private fun openKitchen() {
        if (count(title("Cocina")) == 1) return
        click("d14-nav-MORE")
        expect(hasTestTag("ux01-drawer"))
        val destination = hasText("Cocina") and hasClickAction()
        expect(destination)
        rule.onNode(destination).performScrollTo().assertIsDisplayed().performClick()
        expect(title("Cocina")); expect(hasTestTag("cocina-panel-0"))
        tagged("d14-nav-MORE").assertIsSelected()
    }
    private fun assertTabs() {
        for (i in 0..2) tagged("cocina-tab-$i").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        tagged("cocina-tab-0").assertIsSelected()
    }
    private fun select(tab: Int) {
        click("cocina-tab-$tab")
        tagged("cocina-tab-$tab").assertIsSelected()
        tagged("cocina-panel-$tab").assertIsDisplayed()
    }
    private fun tagged(tag: String): SemanticsNodeInteraction {
        expect(hasTestTag(tag)); return rule.onNodeWithTag(tag)
    }
    private fun inspect(tag: String) { tagged(tag).performScrollTo().assertIsDisplayed() }
    private fun disabled(tag: String) { inspect(tag); tagged(tag).assertIsNotEnabled() }
    private fun click(tag: String) { tagged(tag).performClick(); rule.waitForIdle() }
    private fun detail(tag: String, expected: String) {
        inspect(tag); tagged(tag).assertHeightIsAtLeast(48.dp).performClick()
        expect(hasTestTag("cocina-detail")); expect(hasText(expected), atLeast = 1)
        click("cocina-close-detail")
        rule.waitUntil(45_000) { count(hasTestTag("cocina-detail")) == 0 }
    }
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher, atLeast: Int = 1) = rule.waitUntil(45_000) { count(m) >= atLeast }
    private fun assertEnvironment() = rule.activityRule.scenario.onActivity {
        val font = requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
        assertEquals(35, android.os.Build.VERSION.SDK_INT)
        assertEquals(font, it.resources.configuration.fontScale, 0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun themes(case: String, run: (String) -> Unit) {
        var stage = "initial"
        try {
            // Let the initial private Workspace finish opening before
            // recreation; the old Activity must release its session first.
            expect(hasTestTag("d14-navigation"))
            rule.waitForIdle()
            for ((mode, label) in listOf("yes" to "dark", "no" to "light")) {
                stage = label
                shell("cmd uimode night $mode")
                rule.waitUntil(45_000) {
                    var ok = false
                    rule.activityRule.scenario.onActivity {
                        ok = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                            (if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                    }
                    ok
                }
                expect(hasTestTag("d14-navigation"))
                rule.waitForIdle()
                run(label)
            }
        } catch (failure: Throwable) {
            val diagnostic = runCatching {
                var status = ""
                rule.activityRule.scenario.onActivity { activity ->
                    val native = mutableListOf<String>()
                    fun read(view: android.view.View) {
                        if (view is android.widget.TextView) native.add(view.text.toString())
                        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) read(view.getChildAt(i))
                    }
                    read(activity.window.decorView)
                    status = "lifecycle=${activity.lifecycle.currentState} focus=${activity.hasWindowFocus()} " +
                        "uiMode=${activity.resources.configuration.uiMode} native=${native.joinToString(" | ")}"
                }
                status
            }.getOrElse { "Activity diagnostics unavailable: ${it.javaClass.simpleName}" }
            runCatching {
                val file = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "cocina-m3")
                    .apply { mkdirs() }.resolve("failure-$case-$stage.png")
                val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                try { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                finally { bitmap.recycle() }
            }
            android.util.Log.e("FARO-CocinaM3", "$case $stage $diagnostic", failure)
            throw AssertionError("$case stage=$stage $diagnostic", failure)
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
        // Compose semantics may settle before the Android compositor presents
        // the scrolled viewport. Wait for two actual frame callbacks.
        val frames = java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {
            val choreographer = android.view.Choreographer.getInstance()
            choreographer.postFrameCallback {
                choreographer.postFrameCallback { frames.countDown() }
            }
        }
        assertTrue("Screenshot frame barrier: $name",
            frames.await(5, java.util.concurrent.TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val f = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "cocina-m3").apply { mkdirs() }.resolve("$name.png")
        val bmp = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
