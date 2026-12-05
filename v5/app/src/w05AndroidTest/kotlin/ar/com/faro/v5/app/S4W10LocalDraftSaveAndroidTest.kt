package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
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
class S4W10LocalDraftSaveAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun savedLocalDraftSurvivesRecreationWithoutSending() {
        val save = hasText("Guardar borrador") and hasClickAction()
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        val draft = "Borrador sintético que no se envía"
        val editorValue = hasSetTextAction() and SemanticsMatcher.expectValue(
            SemanticsProperties.EditableText, AnnotatedString(draft),
        )
        val emptyTimeline = hasText("¿En qué querés trabajar?")
        openWorkspace()
        expect(save and isNotEnabled())
        expect(emptyTimeline)
        rule.waitUntil(40_000) { count(hasSetTextAction()) >= 2 }
        rule.onAllNodes(hasSetTextAction())[count(hasSetTextAction()) - 1].performTextInput(draft)
        expect(editorValue)
        press(save and isEnabled())
        expect(hasText("Borrador guardado en este dispositivo."))
        expect(save and isNotEnabled())
        press(menu)
        press(hasText("Inicio") and hasClickAction())
        expect(hasText("Consultar Radar en Inicio") and hasClickAction())
        rule.activityRule.scenario.recreate()
        openWorkspace()
        expect(hasText("Consultar Radar en Inicio") and hasClickAction())
        press(menu)
        press(hasText("Nuevo chat") and hasClickAction() and
            !hasContentDescription("Crear una conversación nueva"))
        expect(editorValue)
        expect(save and isNotEnabled())
        expect(emptyTimeline)
    }

    private fun openWorkspace() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
            val launcher = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.text.toString() == "Abrir Chat local de desarrollo" }
            assertTrue(launcher.isEnabled && launcher.performClick())
        }
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher) {
        rule.waitUntil(40_000) { runCatching { count(matcher) == 1 }.getOrDefault(false) }
    }

    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }

    private fun views(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
    }
}
