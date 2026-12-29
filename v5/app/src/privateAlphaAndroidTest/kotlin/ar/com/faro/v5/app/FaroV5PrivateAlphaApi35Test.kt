package ar.com.faro.v5.app

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaApi35Test {
    @get:Rule val rule = createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private fun nav(key: String) = hasTestTag("d14-nav-$key")
    private fun title(label: String) = hasTestTag("ux01-title") and hasText(label)
    private fun diagnose(label: String) {
        android.util.Log.e("FARO_ALPHA_DIAGNOSTIC", label)
        runCatching { rule.onRoot().printToLog("FARO_ALPHA_DIAGNOSTIC") }
        runCatching { shell("screencap -p /data/local/tmp/faro-alpha-diagnostic-${System.nanoTime()}.png") }
    }
    private fun expect(m: SemanticsMatcher) {
        try {
            rule.waitUntil(60_000) { runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        } catch (failure: Throwable) {
            diagnose("Missing or ambiguous semantics: $m")
            throw failure
        }
    }
    private fun click(m: SemanticsMatcher, scroll: Boolean = false) {
        expect(m); val node = rule.onNode(m)
        if (scroll && !node.isDisplayed()) node.performScrollTo()
        node.assertIsDisplayed().performClick(); rule.waitForIdle()
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand(command))
        .bufferedReader().use { it.readText() }
    private fun capture(name: String) {
        rule.waitForIdle()
        val path = "/data/local/tmp/faro-alpha-$name.png"
        shell("screencap -p $path")
        assertTrue("Screenshot missing: $name", shell("stat -c %s $path").trim().toLong() > 10_000)
    }
    private fun drawer(label: String, tool: Boolean = false) {
        click(nav("MORE")); expect(hasTestTag("ux01-drawer"))
        val item = hasText(label) and hasClickAction()
        if (tool && rule.onAllNodes(item).fetchSemanticsNodes().isEmpty())
            click(hasText("Herramientas") and hasClickAction(), true)
        click(item, true); expect(title(label))
    }
    private fun waitNative(tag: String) {
        rule.waitUntil(60_000) {
            var shown = false
            rule.activityRule.scenario.onActivity { shown = it.window.decorView.findViewWithTag<View>(tag)?.isShown == true }
            shown
        }
    }
    private fun native(tag: String, block: (View) -> Unit) {
        waitNative(tag); rule.activityRule.scenario.onActivity {
            block(requireNotNull(it.window.decorView.findViewWithTag<View>(tag)))
        }
    }
    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes)
        if (this@nodes is ViewGroup) for (i in 0 until childCount) yieldAll(getChildAt(i).nodes())
    }
    private fun nativeClick(label: String) {
        rule.activityRule.scenario.onActivity { a ->
            val b = a.window.decorView.nodes().filterIsInstance<Button>().single { it.isShown && it.text.toString() == label }
            assertTrue(label, b.isEnabled); assertTrue(b.performClick())
        }
        rule.waitForIdle()
    }
    private fun assertNoOwnerState() {
        val forbidden = File(ctx.applicationInfo.dataDir).walkTopDown().filter { f ->
            f.isFile && (f.name.endsWith(".db") || f.name.endsWith(".sqlite") ||
                f.name.endsWith("-wal") || f.name.endsWith("-shm") || f.name.contains("receipt", true) || f.name.contains("bootstrap-image"))
        }.toList()
        assertTrue("Unexpected owner state: ${forbidden.map { it.name }}", forbidden.isEmpty())
        assertFalse(ctx.noBackupFilesDir.listFiles().orEmpty().any {
            it.name.startsWith("faro-") && !it.name.startsWith("faro-product-presentation.preferences_pb") &&
                it.name !in setOf("faro-alpha-update-control", "faro-v5-update-staging")
        })
        assertTrue(ctx.assets.list("").orEmpty().none { it.startsWith("faro-product-") || it.contains("synthetic", true) })
    }
    @Test fun v01CleanPrivateHostAndManifest() {
        expect(title("FARO"))
        assertEquals(35, android.os.Build.VERSION.SDK_INT)
        assertEquals(FaroV5PrivateAlphaActivity.PACKAGE_ID, ctx.packageName)
        assertEquals(0, ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)
        assertEquals(0, ctx.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertEquals(PackageManager.PERMISSION_GRANTED, ctx.checkSelfPermission(Manifest.permission.INTERNET))
        val flags = PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or PackageManager.GET_PERMISSIONS
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, flags)
        assertEquals(listOf(FaroV5PrivateAlphaActivity::class.java.name), info.activities.orEmpty().map { it.name })
        assertTrue(info.activities.orEmpty().single().exported)
        assertTrue(info.services.orEmpty().isEmpty() && info.providers.orEmpty().isEmpty())
        assertEquals(listOf("ar.com.faro.v5.platform.android.update.FaroUpdateInstallStatusReceiver"), info.receivers.orEmpty().map { it.name })
        assertFalse(info.receivers.orEmpty().single().exported)
        assertEquals(setOf(Manifest.permission.INTERNET, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.REQUEST_INSTALL_PACKAGES),
            info.requestedPermissions.orEmpty().toSet())
        assertEquals(1, ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName), 0).size)
        rule.onNodeWithContentDescription("Empezar una conversación").assertIsNotEnabled()
        assertNoOwnerState()
    }
    @Test fun v02AllThirteenDestinationsAndD25EmptyPanels() {
        expect(title("FARO")); rule.onNodeWithContentDescription("Empezar una conversación").assertIsNotEnabled()
        click(nav("INICIO")); expect(title("Inicio")); capture("inicio")
        click(nav("FINANZAS")); expect(title("Finanzas")); waitNative("p003a-finance")
        for (tag in listOf("d25-total-value", "d25-free-value"))
            native(tag) { assertEquals("No disponible", (it as TextView).text.toString()) }
        capture("finanzas")
        for ((button, target) in listOf("Ver cuentas" to "d25-account-detail", "Ver todos" to "d25-movement-detail",
            "Plan" to "d25-plan", "Ver análisis" to "d25-analysis", "Ver todas" to "d25-attention-detail",
            "Cargar movimiento" to "d25-load-detail")) {
            nativeClick(button); waitNative(target)
            if (target == "d25-account-detail") native("m4b-query") { assertFalse(it.isEnabled) }
            if (target == "d25-load-detail") rule.activityRule.scenario.onActivity { a ->
                assertFalse(a.window.decorView.nodes().filterIsInstance<Button>()
                    .single { it.isShown && it.text.toString() == "Guardar movimiento" }.isEnabled)
            }
            nativeClick("Volver a Finanzas"); waitNative("d25-home")
        }
        click(nav("CHAT")); expect(title("FARO")); capture("chat")
        for ((label, tag) in listOf("Cocina" to "cocina-m3", "SmartCompra" to "smartcompra-m3",
            "Asuntos" to "asuntos-m3", "Objetivos" to "objetivos-m3", "Agenda" to "agenda-m3")) {
            drawer(label); expect(hasTestTag(tag)); capture(label.lowercase())
            if (label=="Asuntos") rule.onNodeWithTag("asuntos-new").assertIsNotEnabled()
            if (label=="Objetivos") rule.onNodeWithTag("objetivos-new").assertIsNotEnabled()
            click(nav("CHAT")); expect(title("FARO"))
        }
        click(hasContentDescription("Buscar en FARO")); expect(title("Buscar"))
        expect(hasText("Búsqueda no disponible: falta vincular la autoridad de lectura."))
        rule.onNode(hasText("Buscar") and hasClickAction()).assertIsNotEnabled(); capture("buscar")
        shell("input keyevent KEYCODE_BACK"); expect(title("FARO"))
        drawer("Guardados", true); native("m4d-query") { assertFalse(it.isEnabled) }; capture("guardados")
        shell("input keyevent KEYCODE_BACK"); expect(title("FARO"))
        drawer("Actividad", true); expect(hasText("Actividad no disponible. No se consultaron datos.")); capture("actividad")
        shell("input keyevent KEYCODE_BACK"); expect(title("FARO"))
        drawer("Avisos", true); expect(hasTestTag("avisos-m3")); capture("avisos")
        shell("input keyevent KEYCODE_BACK"); expect(title("FARO"))
        drawer("Ajustes"); expect(hasTestTag("ajustes-m3")); capture("ajustes"); assertNoOwnerState()
    }
    private fun awaitConfig(scale: Float, dark: Boolean? = null) {
        var observed = "not yet observed"
        try {
            rule.waitUntil(60_000) {
                var ok = false; rule.activityRule.scenario.onActivity {
                    val q = it.resources.configuration
                    val actualDark = (q.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES
                    observed = "font=${q.fontScale} dark=$actualDark"
                    ok = kotlin.math.abs(q.fontScale-scale) < .02f &&
                        (dark == null || actualDark==dark)
                }; ok
            }
        } catch (failure: Throwable) {
            diagnose("Configuration expected font=$scale dark=$dark; $observed")
            throw failure
        }
    }
    private fun foreground() {
        rule.waitUntil(45_000) {
            var live = false
            runCatching { rule.activityRule.scenario.onActivity {
                live = it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
            } }
            live
        }
        rule.waitForIdle()
    }
    private fun chooseTheme(index: Int, dark: Boolean, scale: Float) {
        foreground()
        click(nav("CHAT")); expect(title("FARO")); drawer("Ajustes")
        val choice = hasTestTag("ajustes-theme-choice-$index"); expect(choice)
        if (rule.onAllNodes(choice and isSelected()).fetchSemanticsNodes().isEmpty()) {
            val node = rule.onNode(choice)
            if (!node.isDisplayed()) node.performScrollTo()
            foreground()
            node.assertIsDisplayed().performTouchInput { click(center) }
            rule.waitForIdle()
        }
        // Theme recreation may restore the saveable Ajustes root or return to Chat.
        // Verify actual configuration and persisted choice; never infer success from navigation alone.
        awaitConfig(scale,dark)
        expect(title("FARO") or title("Ajustes"))
        if (rule.onAllNodes(title("FARO")).fetchSemanticsNodes().isNotEmpty()) drawer("Ajustes")
        expect(choice)
        rule.onNode(choice).assertIsSelected()
        click(nav("CHAT")); expect(title("FARO"))
    }
    @Test fun v03ThemeFontAndRealCaptures() {
        val original = shell("settings get system font_scale").trim()
        try {
            for (scale in listOf(1f,2f)) {
                shell("settings put system font_scale $scale"); awaitConfig(scale)
                for ((index,dark) in listOf(1 to false,2 to true)) {
                    chooseTheme(index,dark,scale)
                    click(nav("FINANZAS")); expect(title("Finanzas"))
                    native("p003a-finance") { assertEquals(dark,FaroV5ProductNativeStyle(it.context).dark) }
                    capture("d25-${if (dark) "dark" else "light"}-${(scale*100).toInt()}")
                    click(nav("CHAT")); expect(title("FARO"))
                    click(nav("MORE")); expect(hasTestTag("ux01-drawer"))
                    capture("drawer-${if (dark) "dark" else "light"}-${(scale*100).toInt()}")
                    shell("input keyevent KEYCODE_BACK"); expect(nav("CHAT"))
                }
            }
            assertNoOwnerState()
        } finally {
            val value = original.toFloatOrNull()
            if (value != null && value in .5f..3f) shell("settings put system font_scale $value")
            else shell("settings delete system font_scale")
        }
    }
    // A2 runs only the previously red transition, not v03's 100% or general matrix.
    @Test fun v05TargetedThemeTransition200() {
        val original = shell("settings get system font_scale").trim()
        try {
            shell("settings put system font_scale 2.0"); awaitConfig(2f); foreground()
            chooseTheme(2,true,2f)
            chooseTheme(1,false,2f)
            click(nav("FINANZAS")); native("p003a-finance") {
                assertFalse(FaroV5ProductNativeStyle(it.context).dark)
            }
            capture("a2-targeted-light-200")
            assertNoOwnerState()
        } finally {
            val value = original.toFloatOrNull()
            if (value != null && value in .5f..3f) shell("settings put system font_scale $value")
            else shell("settings delete system font_scale")
        }
    }
    @Test fun v04RecreateAndNoHiddenState() {
        expect(title("FARO")); var scale=1f
        rule.activityRule.scenario.onActivity { scale=it.resources.configuration.fontScale }
        chooseTheme(2,true,scale); rule.activityRule.scenario.recreate(); expect(title("FARO")); awaitConfig(scale,true)
        drawer("Ajustes"); expect(hasTestTag("ajustes-theme-choice-2"))
        rule.onNodeWithTag("ajustes-theme-choice-2").assertIsSelected()
        click(nav("FINANZAS")); native("d25-total-value") { assertEquals("No disponible",(it as TextView).text.toString()) }
        assertNoOwnerState()
    }
}
