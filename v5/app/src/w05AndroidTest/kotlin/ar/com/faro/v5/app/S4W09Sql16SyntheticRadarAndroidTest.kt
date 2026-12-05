package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W09Sql16SyntheticRadarAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun ordinaryHomeAndChatSeparateSyntheticScopesAndRevokeOnPause() {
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
        clickNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        clickNative("Permitir cuenta demo ARS")
        composeClick("Consultar Radar en Chat")
        present("Cobertura parcial · 2 de 6 fuentes vigentes")
        absent(SIGNAL)
        clickNative("Permitir necesidad demo")
        composeClick("Consultar Radar en Chat")
        present("Cobertura parcial · 2 de 6 fuentes vigentes")
        absent(SIGNAL)
        clickNative("Permitir producto demo")
        composeClick("Consultar Radar en Chat")
        present("Cobertura parcial · 3 de 6 fuentes vigentes")
        present(SIGNAL)
        present("Evidencia: sql16-commerce:", substring = true)
        absent("12000")
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        absent(SIGNAL)
        composeClick("Consultar Radar en Chat")
        present("Cobertura no disponible · 0 de 6 fuentes vigentes")

        rule.onNodeWithContentDescription("Abrir menú").performClick()
        val home = hasText("Inicio") and hasClickAction()
        rule.waitUntil(25_000) { rule.onAllNodes(home).fetchSemanticsNodes().size == 1 }
        rule.onNode(home).performClick()
        composeClick("Consultar Radar en Inicio")
        present("Cobertura no disponible · 0 de 6 fuentes vigentes")
        clickNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        clickNative("Permitir necesidad demo")
        clickNative("Permitir producto demo")
        composeClick("Consultar Radar en Inicio")
        present("Cobertura parcial · 1 de 6 fuentes vigentes")
        present(SIGNAL)
        rule.activityRule.scenario.recreate()
        clickNative("Abrir Chat local de desarrollo")
        composeClick("Consultar Radar en Chat")
        present("Cobertura no disponible · 0 de 6 fuentes vigentes")
        absent(SIGNAL)
    }

    private fun composeClick(label: String) {
        present(label)
        rule.onNodeWithText(label).performClick()
    }

    private fun present(label: String, substring: Boolean = false) = rule.waitUntil(40_000) {
        rule.onAllNodes(hasText(label, substring = substring)).fetchSemanticsNodes().isNotEmpty()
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

    private fun waitNative(label: String) {
        val until = System.nanoTime() + 60_000_000_000L
        while (System.nanoTime() < until) {
            var found = false
            rule.activityRule.scenario.onActivity {
                found = views(it.window.decorView).filterIsInstance<TextView>().any { v -> v.text == label }
            }
            if (found) return
            Thread.sleep(100)
        }
        error("Text not found: $label")
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }

    private companion object {
        const val SIGNAL = "Evidencia demo de SmartCompra vencida. No hay precio vigente."
    }
}
