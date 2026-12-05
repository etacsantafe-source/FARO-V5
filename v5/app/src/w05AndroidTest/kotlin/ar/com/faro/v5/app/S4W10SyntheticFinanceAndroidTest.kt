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
class S4W10SyntheticFinanceAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun independentFinanceApprovalShowsProjectionAndRevokesWhenPaused() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
        }
        pressNative("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        pressNative("Abrir Chat local de desarrollo")
        press(hasContentDescription("Abrir menú") and hasClickAction())
        press(hasText("Finanzas") and hasClickAction())
        waitNative("Finanzas DEV · datos exclusivamente sintéticos")
        waitNative("Sin autorización de lectura para esta vista.")
        waitRows(0)
        pressNative("Preparar lectura de Finanzas")
        waitNative("Confirmá la cuenta demo antes de consultar.")
        pressNative("Consultar proyección de Finanzas")
        waitNative("Sin autorización de lectura para esta vista.")
        waitRows(0)
        pressNative("Permitir cuenta demo ARS")
        pressNative("Consultar proyección de Finanzas")
        waitNative("Gráfico anual de saldos")
        waitNative("Tabla anual de saldos · 12 meses")
        waitRows(12)
        rule.activityRule.scenario.onActivity { activity ->
            val values = views(activity.window.decorView).filterIsInstance<TextView>()
                .filter { it.tag == "faro-w10-finance-month" }.map { it.text.toString() }.toList()
            assertTrue(values.any { it.contains("ARS ") && it.contains("Observado") })
            assertTrue(values.any { it.contains("Estimado") })
            assertTrue(values.all { it.contains("cobertura") })
        }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitRows(0)
        pressNative("Consultar proyección de Finanzas")
        waitNative("Sin autorización de lectura para esta vista.")
        waitRows(0)
    }

    private fun press(matcher: SemanticsMatcher) {
        rule.waitUntil(40_000) { runCatching {
            rule.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }.getOrDefault(false) }
        rule.onNode(matcher).performClick()
    }

    private fun waitRows(n: Int) = rule.waitUntil(40_000) {
        var count = -1
        rule.activityRule.scenario.onActivity { activity ->
            count = views(activity.window.decorView).count { it.tag == "faro-w10-finance-month" }
        }
        count == n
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
