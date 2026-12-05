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
class S4W10SyntheticKitchenAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun kitchenInsideSmartCompraRequiresIndependentReadAndRevokesOnPause() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
        }
        pressNative("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        pressNative("Abrir Chat local de desarrollo")
        press(hasContentDescription("Abrir menú") and hasClickAction())
        press(hasText("SmartCompra") and hasClickAction())
        waitNative("SmartCompra DEV · sólo datos sintéticos")
        pressNative("Abrir Cocina de prueba")
        waitNative("Planificación de Cocina · 7 días")
        waitNative("Sin autorización de lectura de Cocina para esta vista.")
        waitRows(0, 0)
        pressNative("Preparar lectura de Cocina")
        waitNative("Confirmá la lectura de Cocina antes de consultar.")
        pressNative("Consultar plan de Cocina")
        waitRows(0, 0)
        pressNative("Permitir Cocina demo")
        pressNative("Consultar plan de Cocina")
        waitNative("Menús planificados")
        waitNative("Ingredientes y faltantes estimados")
        waitRows(2, 3)
        rule.activityRule.scenario.onActivity { activity ->
            val nodes = views(activity.window.decorView).filterIsInstance<TextView>().toList()
            assertTrue(nodes.filter { it.tag == "faro-w10-kitchen-menu" }
                .all { it.text.toString().contains("Guiso sintético · 2 porciones") })
            val ingredients = nodes.filter { it.tag == "faro-w10-kitchen-ingredient" }
            assertTrue(ingredients.all { it.text.toString().contains("faltan: 2 unidades") })
            assertTrue(ingredients.any { it.text.toString().startsWith("arroz ·") })
            assertTrue(views(activity.window.decorView).filterIsInstance<Button>()
                .none { it.text.toString() in setOf("Comprar", "Aplicar", "Preparar menú", "Confirmar consumo") })
        }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitRows(0, 0)
        pressNative("Consultar plan de Cocina")
        waitNative("Sin autorización de lectura de Cocina para esta vista.")
        waitRows(0, 0)
    }

    private fun press(matcher: SemanticsMatcher) {
        rule.waitUntil(40_000) { runCatching {
            rule.onAllNodes(matcher).fetchSemanticsNodes().size == 1
        }.getOrDefault(false) }
        rule.onNode(matcher).performClick()
    }

    private fun waitRows(menus: Int, ingredients: Int) = rule.waitUntil(40_000) {
        var counts = -1 to -1
        rule.activityRule.scenario.onActivity { activity ->
            val nodes = views(activity.window.decorView).toList()
            counts = nodes.count { it.tag == "faro-w10-kitchen-menu" } to
                nodes.count { it.tag == "faro-w10-kitchen-ingredient" }
        }
        counts == (menus to ingredients)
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
