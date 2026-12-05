package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10RestoredChatDrawerAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun restoredHomeDistinguishesChatCreationFromExistingChat() {
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
        val old = hasText("Nuevo chat") and hasClickAction() and
            !hasContentDescription("Crear una conversación nueva")
        val send = hasText("Enviar") and hasClickAction()
        val message = "Mensaje sintético local de la conversación anterior"
        openWorkspace()
        expect(hasText("Consultar Radar en Chat") and hasClickAction())
        expect(send and isNotEnabled())
        rule.waitUntil(40_000) { count(hasSetTextAction()) >= 2 }
        rule.onAllNodes(hasSetTextAction())[count(hasSetTextAction()) - 1].performTextInput(message)
        press(send and isEnabled())
        expect(send and isNotEnabled())
        expect(hasText(message))
        press(menu)
        press(hasText("Inicio") and hasClickAction())
        expect(hasText("Consultar Radar en Inicio") and hasClickAction())
        rule.activityRule.scenario.recreate()
        openWorkspace()
        expect(hasText("Consultar Radar en Inicio") and hasClickAction())
        press(menu)
        expect(create and isEnabled())
        expect(old)
        press(old)
        expect(hasText(message))
        press(menu)
        press(create and isEnabled())
        expect(hasText("Consultar Radar en Chat") and hasClickAction())
        expect(send and isNotEnabled())
        expect(hasText(message), 0)
        press(menu)
        expect(create and isEnabled())
        expect(old, 2)
    }

    private fun openWorkspace() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
            val launcher = all(activity.window.decorView).filterIsInstance<Button>()
                .single { it.text.toString() == "Abrir Chat local de desarrollo" }
            assertTrue(launcher.isEnabled && launcher.performClick())
        }
    }

    private fun count(matcher: SemanticsMatcher): Int =
        rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher, expected: Int = 1) {
        rule.waitUntil(40_000) { runCatching { count(matcher) == expected }.getOrDefault(false) }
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
