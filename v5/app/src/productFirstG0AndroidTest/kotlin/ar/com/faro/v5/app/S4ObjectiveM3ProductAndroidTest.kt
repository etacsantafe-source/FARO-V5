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
class S4ObjectiveM3ProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val sample = FaroV5ObjectiveProductPreview.Sample(listOf(
        FaroV5ObjectiveSampleRow("a", "Fondo para vacaciones", FaroV5ObjectiveSampleStatus.ACTIVE,
            FaroV5ObjectiveSamplePriority.HIGH, "31 ene", FaroV5ObjectiveSampleMetric(120000,300000,"ARS"),
            "Reservar ahorro mensual", listOf("Reservar ahorro mensual"), listOf("Avance registrado · 24 dic")),
        FaroV5ObjectiveSampleRow("b", "Leer 12 libros", FaroV5ObjectiveSampleStatus.ACTIVE,
            FaroV5ObjectiveSamplePriority.NORMAL, null, FaroV5ObjectiveSampleMetric(7,12,"libros"),
            "Elegir el siguiente libro", listOf("Elegir el siguiente libro"), emptyList()),
        FaroV5ObjectiveSampleRow("c", "Organizar el taller", FaroV5ObjectiveSampleStatus.PLANNED,
            FaroV5ObjectiveSamplePriority.LOW, null, null, "Ordenar herramientas", listOf("Ordenar herramientas"), emptyList()),
        FaroV5ObjectiveSampleRow("d", "Actualizar documentación", FaroV5ObjectiveSampleStatus.COMPLETED,
            FaroV5ObjectiveSamplePriority.NORMAL, null, null, null, emptyList(), listOf("Completado")),
    ))
    @Test fun t01OrdinaryHostUnavailableAndNavigation() = themes { theme ->
        open(); environment()
        expect(hasText("Objetivos no disponibles"))
        assertEquals(0, count(hasTestTag("objetivos-summary")))
        assertEquals(0, count(hasText("Fondo para vacaciones")))
        tagged("objetivos-new").performScrollTo().assertIsNotEnabled().assertHeightIsAtLeast(48.dp)
        tagged("objetivos-source").performScrollTo().assertIsDisplayed()
        capture("t01-unavailable-$theme")
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasText("Fondo para vacaciones")))
        click("d14-nav-FINANZAS"); expect(title("Finanzas"))
        open()
        assertEquals(1, count(hasTestTag("objetivos-m3")))
    }

    @Test fun t02PriorityFiltersExactDetailAndThemes() = themes { theme ->
        mount(sample); open(); environment()
        expect(hasText("Vista de prueba · Datos sintéticos. No representan tus objetivos."))
        tagged("objetivos-summary").performScrollTo().assertIsDisplayed()
        expect(hasText("2 en curso · 1 planificados · 1 completados"))
        for (i in 0..3) tagged("objetivos-tab-$i").performScrollTo().assertHeightIsAtLeast(48.dp)
        tagged("objetivos-tab-0").assertIsSelected()
        for ((id, priority, progress) in listOf(Triple("a","alta","40 %"), Triple("b","normal","58 %"),Triple("c","baja","Sin meta cuantitativa"))) {
            tagged("objetivos-row-$id").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            rule.onNodeWithTag("objetivos-priority-$id", useUnmergedTree = true).assertTextEquals("Prioridad $priority")
            rule.onNodeWithTag("objetivos-progress-$id", useUnmergedTree = true).assertTextEquals(progress)
        }
        tagged("objetivos-row-a").performScrollTo()
        capture("t02-list-$theme")
        click("objetivos-tab-3")
        tagged("objetivos-tab-3").assertIsSelected()
        tagged("objetivos-row-d").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasTestTag("objetivos-row-a")))
        capture("t02-list-tail-$theme")
        click("objetivos-tab-1")
        tagged("objetivos-row-b").performScrollTo().assertIsDisplayed()
        assertEquals(0,count(hasTestTag("objetivos-row-c")))
        click("objetivos-row-a")
        tagged("objetivos-detail-title").assertTextEquals("Fondo para vacaciones")
        tagged("objetivos-detail-priority").assertTextEquals("Prioridad alta")
        tagged("objetivos-detail").performScrollTo().assertIsDisplayed()
        expect(hasText("120000 / 300000 ARS"))
        capture("t02-detail-$theme")
        expect(hasText("Avance registrado · 24 dic"))
        for (tag in listOf("objetivos-progress", "objetivos-edit", "objetivos-chat")) {
            tagged(tag).performScrollTo().assertIsNotEnabled()
        }
        click("objetivos-detail-back")
        click("objetivos-tab-2"); tagged("objetivos-tab-2").assertIsSelected()
        click("objetivos-row-c")
        tagged("objetivos-detail-title").assertTextEquals("Organizar el taller")
        tagged("objetivos-detail-priority").assertTextEquals("Prioridad baja")
        tagged("objetivos-progress-c").assertTextEquals("Sin meta cuantitativa")
        click("objetivos-detail-back")
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasText("Organizar el taller")))
    }

    @Test fun t03MissingAndUnknownAreNotZero() = themes { _ ->
        mount(FaroV5ObjectiveProductPreview.Denied); open()
        expect(hasText("Consulta no autorizada"))
        assertEquals(0, count(hasTestTag("objetivos-summary")))
        mount(FaroV5ObjectiveProductPreview.Unavailable); open()
        expect(hasText("Objetivos no disponibles"))
        assertEquals(0, count(hasTestTag("objetivos-summary")))
        mount(FaroV5ObjectiveProductPreview.Sample(emptyList())); open()
        expect(hasText("No hay objetivos registrados"))
        tagged("objetivos-summary").assertExists()
        val missing = sample.rows[0].copy(priority = FaroV5ObjectiveSamplePriority.UNKNOWN,
            metric = FaroV5ObjectiveSampleMetric(null, 300000, "ARS"), due = "Ayer")
        mount(FaroV5ObjectiveProductPreview.Sample(listOf(missing))); open()
        click("objetivos-row-a")
        tagged("objetivos-detail-priority").assertTextEquals("Prioridad no disponible")
        tagged("objetivos-progress-a").assertTextEquals("Sin avance medido")
        mount(FaroV5ObjectiveProductPreview.Sample(listOf(missing, missing))); open()
        expect(hasText("Objetivos no disponibles"))
        assertEquals(0, count(hasTestTag("objetivos-summary")))
        assertEquals(0, count(hasText("Fondo para vacaciones")))
    }

    /** P002B Home source must not grant general Objetivos or Chat access. */
    @Test fun t04ExactRadarRemainsSeparate() {
        environment()
        val root = ctx.noBackupFilesDir.toPath().resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
        click("d14-nav-INICIO")
        val query = hasText("Consultar Objetivos en Inicio") and hasClickAction()
        val finding = "Objetivo vencido: Practicar dibujo técnico"
        expect(query)
        assertEquals(0, count(hasText(finding)))
        touch(query)
        expect(hasText(finding))
        val before = dbHashes(root)
        assertTrue(before.size >= 2)
        open()
        expect(hasText("Objetivos no disponibles"))
        assertEquals(0, count(hasText(finding)))
        assertEquals(0, count(hasTestTag("objetivos-summary")))
        click("d14-nav-CHAT"); expect(title("FARO"))
        assertEquals(0, count(hasText(finding)))
        assertEquals(0, count(query))
        click("d14-nav-INICIO")
        assertEquals(0, count(hasText(finding)))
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
        if (count(title("Objetivos")) == 0) {
            click("d14-nav-MORE"); touch(hasText("Objetivos") and hasClickAction())
        }
        expect(title("Objetivos")); expect(hasTestTag("objetivos-m3"))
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
    private fun mount(preview: FaroV5ObjectiveProductPreview) {
        foreground()
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(it, s4NavigationMode = true, productObjectivePreview = preview)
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
            runCatching { android.util.Log.e("FaroObjetivosM3", rule.onRoot().printToString()) }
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
        val f = File(ctx.filesDir, "objetivos-m3").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
