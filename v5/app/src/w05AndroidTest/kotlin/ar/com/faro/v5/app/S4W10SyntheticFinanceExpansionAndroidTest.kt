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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10SyntheticFinanceExpansionAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun expandedProjectionPreservesDataAndClearsOnPause() {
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
        pressNative("Preparar lectura de Finanzas")
        waitNative("Confirmá la cuenta demo antes de consultar.")
        pressNative("Permitir cuenta demo ARS")
        pressNative("Consultar proyección de Finanzas")
        waitNative("Tabla anual de saldos · 12 meses")
        waitNative("Ampliar gráfico anual")
        waitRows(12)
        val originalRows = monthlyValues()
        val compact = measuredChartHeight()
        assertTrue(compact > 0)

        pressNative("Ampliar gráfico anual")
        waitNative("Reducir gráfico anual")
        rule.waitUntil(10_000) { measuredChartHeight() > compact }
        assertEquals(originalRows, monthlyValues())
        rule.activityRule.scenario.onActivity { activity ->
            val tree = views(activity.window.decorView).toList()
            val label = tree.filterIsInstance<TextView>().single {
                it.text.toString() == "Tabla anual de saldos · 12 meses"
            }
            assertTrue(label.isAccessibilityHeading)
            val size = tree.filterIsInstance<Button>().single { it.text.toString() == "Reducir gráfico anual" }
            assertTrue(size.height >= (48 * activity.resources.displayMetrics.density).toInt())
            assertTrue(size.isEnabled && size.isFocusable)
        }

        pressNative("Reducir gráfico anual")
        waitNative("Ampliar gráfico anual")
        rule.waitUntil(10_000) { measuredChartHeight() == compact }
        assertEquals(originalRows, monthlyValues())
        pressNative("Ampliar gráfico anual")
        waitNative("Reducir gráfico anual")
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitRows(0)
        assertEquals(0, measuredChartHeight())
        pressNative("Consultar proyección de Finanzas")
        waitNative("Sin autorización de lectura para esta vista.")
        rule.activityRule.scenario.onActivity { activity ->
            assertFalse(views(activity.window.decorView).filterIsInstance<Button>().any {
                it.text.toString() in setOf("Ampliar gráfico anual", "Reducir gráfico anual")
            })
        }
    }

    private fun measuredChartHeight(): Int {
        var height = 0
        rule.activityRule.scenario.onActivity { activity ->
            height = views(activity.window.decorView).singleOrNull {
                it.tag == "faro-w10-finance-chart"
            }?.height ?: 0
        }
        return height
    }

    private fun monthlyValues(): List<String> {
        var values = emptyList<String>()
        rule.activityRule.scenario.onActivity { activity ->
            values = views(activity.window.decorView).filterIsInstance<TextView>()
                .filter { it.tag == "faro-w10-finance-month" }.map { it.text.toString() }.toList()
        }
        return values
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
