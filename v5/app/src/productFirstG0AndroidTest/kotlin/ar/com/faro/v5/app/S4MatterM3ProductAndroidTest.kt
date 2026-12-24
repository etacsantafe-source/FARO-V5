package ar.com.faro.v5.app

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
import ar.com.faro.v5.surface.*
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4MatterM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val sample = FaroV5MatterProductPreview.Sample(listOf(
        FaroV5MatterSampleRow("a", "Reclamo de una compra", "Esperando respuesta del comercio.",
            FaroV5MatterSampleStatus.WAITING, FaroV5MatterSamplePriority.HIGH, "26 dic", "27 dic",
            "Estado cambiado a En espera · 24 dic"),
        FaroV5MatterSampleRow("b", "Documentación pendiente", "Reunir los documentos necesarios.",
            FaroV5MatterSampleStatus.IN_PROGRESS, FaroV5MatterSamplePriority.NORMAL, "29 dic", null,
            "Asunto editado · 23 dic"),
        FaroV5MatterSampleRow("c", "Revisión del vehículo", "Consultar los trabajos pendientes.",
            FaroV5MatterSampleStatus.OPEN, FaroV5MatterSamplePriority.LOW, null, "30 dic",
            "Asunto creado · 22 dic"),
        FaroV5MatterSampleRow("d", "Actualizar datos de contacto", "Actualización completada.",
            FaroV5MatterSampleStatus.RESOLVED, FaroV5MatterSamplePriority.NORMAL, null, null,
            "Estado cambiado a Resuelto · 21 dic"),
    ))

    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        open(); environment()
        expect(hasText("Asuntos no disponibles"))
        assertEquals(0, count(hasTestTag("asuntos-summary")))
        assertEquals(0, count(hasText("Reclamo de una compra")))
        tagged("asuntos-new").performScrollTo().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        tagged("asuntos-source").performScrollTo().assertIsDisplayed()
        capture("t01-unavailable-$theme")
        click("d14-nav-CHAT")
        expect(title("FARO"))
        assertEquals(0, count(hasText("Reclamo de una compra")))
        click("d14-nav-FINANZAS"); expect(title("Finanzas"))
        open()
        assertEquals(1, count(hasTestTag("asuntos-m3")))
    }

    @Test fun t02PriorityFiltersExactDetailAndThemes() = themes { theme ->
        mount(sample); open(); environment()
        expect(hasText("Vista de prueba · Datos sintéticos. No representan tus asuntos."))
        tagged("asuntos-summary").performScrollTo().assertIsDisplayed()
        expect(hasText("1 alta · 1 normal · 1 baja"))
        for (i in 0..2) tagged("asuntos-tab-$i").performScrollTo().assertHeightIsAtLeast(48.dp)
        tagged("asuntos-tab-0").assertIsSelected()
        for ((id, priority) in listOf("a" to "alta", "b" to "normal", "c" to "baja")) {
            tagged("asuntos-row-$id").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            rule.onNodeWithTag("asuntos-priority-$id", useUnmergedTree = true).assertTextEquals("Prioridad $priority")
        }
        tagged("asuntos-row-a").performScrollTo()
        capture("t02-list-$theme")
        // At 100%, all three pending rows can fit in a single viewport.
        // Capture a genuinely different listing (including selected resolved row)
        // instead of requiring a duplicate scroll screenshot to be different.
        val font = requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
        if (font < 1.5f) {
            click("asuntos-tab-2")
            tagged("asuntos-tab-2").assertIsSelected()
            tagged("asuntos-row-d").performScrollTo().assertIsDisplayed()
            capture("t02-list-tail-$theme")
            click("asuntos-tab-0")
            tagged("asuntos-tab-0").assertIsSelected()
        } else {
            tagged("asuntos-row-c").performScrollTo()
            capture("t02-list-tail-$theme")
        }
        click("asuntos-row-a")
        tagged("asuntos-detail-title").assertTextEquals("Reclamo de una compra")
        tagged("asuntos-detail-priority").assertTextEquals("Prioridad alta")
        tagged("asuntos-detail").performScrollTo().assertIsDisplayed()
        capture("t02-detail-$theme")
        expect(hasText("Estado cambiado a En espera · 24 dic"))
        for (tag in listOf("asuntos-chat", "asuntos-edit", "asuntos-change-status")) {
            tagged(tag).performScrollTo().assertIsNotEnabled()
        }
        click("asuntos-detail-back")
        click("asuntos-tab-1")
        tagged("asuntos-tab-1").assertIsSelected()
        tagged("asuntos-row-d").performScrollTo().assertIsDisplayed()
        assertEquals(0, count(hasTestTag("asuntos-row-a")))
        click("asuntos-tab-2")
        click("asuntos-row-c")
        tagged("asuntos-detail-title").assertTextEquals("Revisión del vehículo")
        tagged("asuntos-detail-priority").assertTextEquals("Prioridad baja")
        click("asuntos-detail-back")
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasText("Revisión del vehículo")))
    }

    @Test fun t03MissingAndUnknownAreNotZero() = themes { _ ->
        mount(FaroV5MatterProductPreview.Denied); open()
        expect(hasText("Consulta no autorizada"))
        assertEquals(0, count(hasTestTag("asuntos-summary")))
        mount(FaroV5MatterProductPreview.Unavailable); open()
        expect(hasText("Asuntos no disponibles"))
        assertEquals(0, count(hasTestTag("asuntos-summary")))
        mount(FaroV5MatterProductPreview.Sample(emptyList())); open()
        expect(hasText("No hay asuntos registrados"))
        tagged("asuntos-summary").assertExists()
        val missing = sample.rows[0].copy(priority = FaroV5MatterSamplePriority.UNKNOWN, due = "Ayer")
        mount(FaroV5MatterProductPreview.Sample(listOf(missing))); open()
        expect(hasText("1 sin prioridad disponible"))
        rule.onNodeWithTag("asuntos-priority-a", useUnmergedTree = true)
            .assertTextEquals("Prioridad no disponible")
        click("asuntos-row-a")
        tagged("asuntos-detail-priority").assertTextEquals("Prioridad no disponible")
        mount(FaroV5MatterProductPreview.Sample(listOf(missing, missing))); open()
        expect(hasText("Asuntos no disponibles"))
        assertEquals(0, count(hasTestTag("asuntos-summary")))
        assertEquals(0, count(hasText("Reclamo de una compra")))
    }

    /** Differential P0C oracle using the current D14 navigation. Authenticated isolated fixture only. */
    @Test fun t04ExactRadarRemainsSeparate() {
        environment()
        val root = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterSyntheticEnrollment.ROOT)
        click("d14-nav-INICIO")
        val query = hasText("Consultar Asuntos en Inicio") and hasClickAction()
        val first = "Asunto vencido: Asunto demo 1"
        val detail = "Asunto seleccionado: Asunto demo 1"
        expect(query)
        assertEquals(0, count(hasText(first)))
        touch(query)
        expect(hasText(first))
        val before = dbHashes(root)
        assertTrue(before.size >= 5)
        touch(hasText("Abrir Asunto demo 1") and hasClickAction())
        val detailQuery = hasText("Consultar Radar de este asunto") and hasClickAction()
        expect(detailQuery)
        assertEquals(0, count(hasTestTag("asuntos-m3")))
        assertEquals(0, count(hasText(detail)))
        touch(detailQuery)
        expect(hasText(detail))
        assertEquals(0, count(hasText("Asunto seleccionado: Asunto demo 2")))
        click("d14-nav-INICIO")
        assertEquals(0, count(hasText(first)))
        open()
        expect(hasText("Asuntos no disponibles"))
        assertEquals(0, count(detailQuery))
        assertEquals(0, count(hasText(detail)))
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasText(detail)))
        assertEquals(0, count(hasTestTag("asuntos-summary")))
        assertEquals(before, dbHashes(root))
    }

    private fun dbHashes(root: Path): Map<String, List<Byte>> =
        if (!Files.isDirectory(root)) emptyMap() else Files.walk(root).use { tree ->
            tree.filter { it.fileName.toString().endsWith(".db") }.toList().associate {
                root.relativize(it).toString() to MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(it)).toList()
            }
        }
    private fun title(value: String) = hasTestTag("ux01-title") and hasText(value)
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(55_000) { count(m) > 0 }
    private fun tagged(tag: String): SemanticsNodeInteraction { expect(hasTestTag(tag)); return rule.onNodeWithTag(tag) }
    private fun click(tag: String) {
        val n = tagged(tag); runCatching { n.performScrollTo() }; n.performClick(); rule.waitForIdle()
    }
    private fun touch(m: SemanticsMatcher) {
        expect(m); rule.activityRule.scenario.onActivity { assertTrue(it.hasWindowFocus()) }
        rule.onNode(m).performScrollTo().performTouchInput { click() }
    }
    private fun open() {
        foreground()
        if (count(title("Asuntos")) == 0) {
            click("d14-nav-MORE"); touch(hasText("Asuntos") and hasClickAction())
        }
        expect(title("Asuntos")); expect(hasTestTag("asuntos-m3"))
        tagged("d14-nav-MORE").assertIsSelected()
    }
    private fun foreground() {
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var live = false
            rule.activityRule.scenario.onActivity {
                live = it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
            live
        }
        rule.waitForIdle()
    }
    private fun mount(preview: FaroV5MatterProductPreview) {
        foreground()
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(it, s4NavigationMode = true, productMatterPreview = preview)
        }
        foreground()
    }
    private fun environment() = rule.activityRule.scenario.onActivity {
        assertEquals(35, android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),
            it.resources.configuration.fontScale, 0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun themes(run: (String) -> Unit) {
        try {
            foreground()
            for ((mode, theme) in listOf("yes" to "dark", "no" to "light")) {
                shell("cmd uimode night $mode")
                val expected = if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                rule.waitUntil(45_000) {
                    var ok = false
                    rule.activityRule.scenario.onActivity {
                        ok = it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == expected
                    }
                    ok
                }
                foreground(); rule.activityRule.scenario.recreate(); foreground()
                rule.activityRule.scenario.onActivity {
                    assertEquals(expected, it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                }
                run(theme)
            }
        } catch (failure: Throwable) {
            runCatching { android.util.Log.e("FaroMatterM3", rule.onRoot().printToString()) }
            throw failure
        } finally { shell("cmd uimode night no") }
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        val frames = java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {
            val c = android.view.Choreographer.getInstance()
            c.postFrameCallback { c.postFrameCallback { frames.countDown() } }
        }
        assertTrue(frames.await(5, java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f = File(ctx.filesDir, "asuntos-m3").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
