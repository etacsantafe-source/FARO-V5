package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10ShellNavigationAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun ordinaryS4DrawerHasOneSearchAndAccessibleToolDisclosure() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
            val native = all(activity.window.decorView).filterIsInstance<Button>()
                .first { it.text == "Abrir Chat local de desarrollo" }
            assertTrue(native.performClick())
        }
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        val headerSearch = hasContentDescription("Buscar en FARO") and hasClickAction()
        val tools = hasText("Herramientas") and hasClickAction()
        fun tool(text: String) = hasText(text) and hasClickAction()
        fun disclosure(label: String) = tools and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label)
        val labels = listOf("Guardados", "Actividad", "Avisos")
        expect(headerSearch)
        press(menu)
        expect(disclosure("Contraído"))
        expect(tool("Buscar"), 0)
        expect(tool("Chat"), 0)
        labels.forEach { expect(tool(it), 0) }
        press(tools)
        expect(disclosure("Expandido"))
        labels.forEach { expect(tool(it)) }
        press(tools)
        expect(disclosure("Contraído"))
        labels.forEach { expect(tool(it), 0) }
        press(tools)
        press(tool("Avisos"))
        expect(hasText("Avisos no disponibles. No se consultaron datos."))
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        expect(hasText("Consultar Radar en Chat") and hasClickAction())
        press(headerSearch)
        expect(hasText("Buscar en FARO"))
        expect(headerSearch, 0)
    }

    private fun expect(matcher: SemanticsMatcher, count: Int = 1) {
        rule.waitUntil(40_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().size == count }
    }

    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }

    private fun all(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(all(root.getChildAt(i)))
    }
}
