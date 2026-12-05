package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W09Sql16SyntheticIntegralAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun integralSyntheticRadarCapsHomeAndKeepsExactMatterSeparate() {
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.v2coredev", it.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(it.resources.configuration.fontScale >= 1.9f)
        }
        clickNative("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        clickNative("Abrir Chat local de desarrollo")
        composeClick("Consultar Radar en Chat")
        present("Cobertura no disponible · 0 de 6 fuentes vigentes")
        absent("Faltante demo:")
        clickNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        clickNative("Permitir cocina demo")
        composeClick("Consultar Radar en Chat")
        present("Cobertura parcial · 1 de 6 fuentes vigentes")
        listOf("arroz", "lentejas", "tomate").forEach { ingredient ->
            val line = "Faltante demo: $ingredient · 2 unidades"
            present(line)
            assertEquals(1, rule.onAllNodes(hasText(line)).fetchSemanticsNodes().size)
        }
        present("Cocina · Condicional", substring = true)
        absent(GOAL)
        absent(MATTER)
        absent(COMMERCE)

        openDrawer()
        composeClick("Inicio")
        composeClick("Consultar Radar en Inicio")
        present("Cobertura no disponible · 0 de 6 fuentes vigentes")
        absent("Faltante demo:")
        clickNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        listOf("Permitir cuenta demo ARS", "Permitir necesidad demo", "Permitir producto demo",
            "Permitir objetivo demo", "Permitir asunto demo", "Permitir cocina demo").forEach(::clickNative)
        composeClick("Consultar Radar en Inicio")
        present("Cobertura parcial · 6 de 6 fuentes vigentes")
        present(GOAL)
        present(MATTER)
        val findings = hasText(GOAL) or hasText(MATTER) or hasText(COMMERCE) or
            hasText("Faltante demo:", substring = true)
        rule.waitUntil(20_000) { rule.onAllNodes(findings).fetchSemanticsNodes().size == 4 }

        openDrawer()
        composeClick("Asuntos")
        present("Asunto demo seleccionado · sólo lectura")
        composeClick("Consultar Radar de este asunto")
        present("Cobertura no disponible · 0 de 1 fuentes vigentes")
        clickNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        assertNativeAbsent("Permitir cocina demo")
        assertNativeAbsent("Permitir objetivo demo")
        clickNative("Permitir este asunto demo")
        composeClick("Consultar Radar de este asunto")
        present("Evidencia: sql16-matter:w09-demo-matter:", substring = true)
        present(MATTER)
        absent(GOAL)
        absent("Asunto demo ajeno")
        absent("Faltante demo:")
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        absent(MATTER)
        composeClick("Consultar Radar de este asunto")
        present("Cobertura no disponible · 0 de 1 fuentes vigentes")
    }

    private fun openDrawer() {
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        try {
            rule.waitUntil(40_000) { rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 }
        } catch (failure: Exception) {
            var nativeLabels = ""
            rule.activityRule.scenario.onActivity {
                nativeLabels = views(it.window.decorView).filterIsInstance<TextView>()
                    .map { v -> v.text.toString() }.take(12).joinToString(" | ")
            }
            throw AssertionError("No abrió el shell después de la acción nativa: ${nativeLabels}", failure)
        }
        rule.onNode(menu).performClick()
    }

    private fun composeClick(label: String) {
        val button = hasText(label) and hasClickAction()
        try {
            rule.waitUntil(40_000) { rule.onAllNodes(button).fetchSemanticsNodes().size == 1 }
        } catch (failure: Exception) {
            val tree = runCatching { rule.onRoot(useUnmergedTree = true).printToString().take(4_500) }
                .getOrDefault("sin árbol Compose")
            throw AssertionError("No se encontró el control \u00ab$label\u00bb. $tree", failure)
        }
        rule.onNode(button).performClick()
    }

    private fun present(label: String, substring: Boolean = false) {
        try {
            rule.waitUntil(40_000) {
                rule.onAllNodes(hasText(label, substring = substring)).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Exception) {
            val tree = runCatching { rule.onRoot(useUnmergedTree = true).printToString().take(4_500) }
                .getOrDefault("sin árbol Compose")
            throw AssertionError("No se encontró el contenido $label. $tree", failure)
        }
    }
    private fun absent(label: String) = rule.waitUntil(20_000) {
        rule.onAllNodes(hasText(label, substring = true)).fetchSemanticsNodes().isEmpty()
    }

    private fun clickNative(label: String) {
        waitNative(label)
        rule.activityRule.scenario.onActivity {
            val button = views(it.window.decorView).filterIsInstance<Button>().first { v -> v.text == label }
            assertTrue(button.isEnabled)
            assertTrue(button.performClick())
        }
    }

    private fun waitNative(label: String, substring: Boolean = false) {
        val until = System.nanoTime() + 60_000_000_000L
        while (System.nanoTime() < until) {
            var found = false
            rule.activityRule.scenario.onActivity {
                found = views(it.window.decorView).filterIsInstance<TextView>().any { v ->
                    if (substring) v.text.toString().contains(label) else v.text == label
                }
            }
            if (found) return
            Thread.sleep(100)
        }
        error("Text not found: $label")
    }

    private fun assertNativeAbsent(label: String) {
        rule.activityRule.scenario.onActivity {
            assertTrue(views(it.window.decorView).filterIsInstance<TextView>()
                .none { v -> v.isShown && v.text.toString().contains(label) })
        }
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }

    private companion object {
        const val GOAL = "Objetivo demo vencido: Capacitación sintética"
        const val MATTER = "Asunto demo vencido: Trámite sintético"
        const val COMMERCE = "Evidencia demo de SmartCompra vencida. No hay precio vigente."
    }
}
