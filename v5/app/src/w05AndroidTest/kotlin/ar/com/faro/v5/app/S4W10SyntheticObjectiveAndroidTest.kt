package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10SyntheticObjectiveAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun selectedGoalIsReadOnlyIndependentAndRemovedOnPause() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
        }
        pressNative("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        pressNative("Abrir Chat local de desarrollo")
        press(hasContentDescription("Abrir menú") and hasClickAction())
        press(hasText("Objetivos") and hasClickAction())
        waitNative("Objetivos DEV · datos exclusivamente sintéticos")
        val title = "Capacitación sintética"
        val denied = "Sin autorización de lectura de Objetivos para esta vista."
        waitNative(denied)
        absentNative(title)
        pressNative("Preparar lectura de Objetivos")
        waitNative("Confirmá el objetivo seleccionado antes de consultar.")
        pressNative("Consultar objetivo seleccionado")
        waitNative(denied)
        absentNative(title)
        pressNative("Permitir objetivo seleccionado")
        pressNative("Consultar objetivo seleccionado")
        waitNative(title)
        waitNative("Vencimiento: 2020-12-01")
        waitNative("Plazo vencido")
        waitNative("El progreso no está disponible en esta vista de solo lectura.")
        absentNative("Objetivo demo ajeno")
        absentNative("Aplicar")
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitNative(denied)
        absentNative(title)
        pressNative("Consultar objetivo seleccionado")
        waitNative(denied)
        absentNative(title)
    }

    private fun press(matcher: SemanticsMatcher) {
        rule.waitUntil(40_000) { runCatching {
            rule.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }.getOrDefault(false) }
        rule.onNode(matcher).performClick()
    }

    private fun absentNative(text: String) {
        rule.activityRule.scenario.onActivity { activity ->
            assertTrue(views(activity.window.decorView).filterIsInstance<TextView>()
                .none { it.isShown && it.text.toString() == text })
        }
    }

    private fun waitNative(text: String) = rule.waitUntil(60_000) {
        var found = false
        rule.activityRule.scenario.onActivity { activity ->
            found = views(activity.window.decorView).filterIsInstance<TextView>()
                .any { it.text.toString() == text }
        }
        found
    }

    private fun pressNative(text: String) {
        waitNative(text)
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.text.toString() == text }
            assertTrue(button.isEnabled && button.performClick())
        }
    }

    private fun views(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
    }
}
