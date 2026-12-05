package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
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
class S4W10IntegratedReadOnlyAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun separateOwnerReadsAndSavedDraftSurviveActualNavigation() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals("ar.com.faro.alpha.v2coredev", activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(activity.resources.configuration.fontScale >= 1.9f)
        }
        pressNative("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        pressNative("Abrir Chat local de desarrollo")

        val draft = "Borrador local de integración, no enviado"
        val draftValue = hasSetTextAction() and SemanticsMatcher.expectValue(
            SemanticsProperties.EditableText, AnnotatedString(draft),
        )
        val save = hasText("Guardar borrador") and hasClickAction()
        expect(save)
        rule.waitUntil(40_000) { count(hasSetTextAction()) >= 2 }
        rule.onAllNodes(hasSetTextAction())[count(hasSetTextAction()) - 1].performTextInput(draft)
        expect(draftValue)
        press(save and isEnabled())
        expect(hasText("Borrador guardado en este dispositivo."))

        section("Finanzas")
        waitNative("Finanzas DEV · datos exclusivamente sintéticos")
        pressNative("Preparar lectura de Finanzas")
        waitNative("Confirmá la cuenta demo antes de consultar.")
        pressNative("Permitir cuenta demo ARS")
        pressNative("Consultar proyección de Finanzas")
        waitNative("Tabla anual de saldos · 12 meses")
        financeRows(12)

        section("Asuntos")
        expect(hasText("Asunto demo seleccionado · sólo lectura"))
        financeRows(0)
        val consultMatter = hasText("Consultar Radar de este asunto") and hasClickAction()
        val signal = hasText("Asunto demo vencido: Trámite sintético")
        press(consultMatter)
        expect(hasText("Cobertura no disponible · 0 de 1 fuentes vigentes"))
        expect(signal, 0)
        pressNative("Elegir fuentes sintéticas")
        waitNative("Confirmá cada fuente que quieras consultar.")
        pressNative("Permitir este asunto demo")
        press(consultMatter)
        expect(signal)
        expect(hasText("Evidencia: sql16-matter:w09-demo-matter:", substring = true))

        section("Finanzas")
        waitNative("Finanzas DEV · datos exclusivamente sintéticos")
        pressNative("Consultar proyección de Finanzas")
        waitNative("Sin autorización de lectura para esta vista.")
        financeRows(0)
        expect(signal, 0)

        section("Asuntos")
        press(consultMatter)
        expect(hasText("Cobertura no disponible · 0 de 1 fuentes vigentes"))
        expect(signal, 0)

        menu()
        press(hasText("Nuevo chat") and hasClickAction() and
            !hasContentDescription("Crear una conversación nueva"))
        expect(draftValue)
        expect(hasText("¿En qué querés trabajar?"))
    }

    private fun menu() = press(hasContentDescription("Abrir menú") and hasClickAction())
    private fun section(name: String) {
        menu()
        press(hasText(name) and hasClickAction())
    }
    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size
    private fun expect(matcher: SemanticsMatcher, expected: Int = 1) {
        rule.waitUntil(40_000) { runCatching { count(matcher) == expected }.getOrDefault(false) }
    }
    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }
    private fun financeRows(n: Int) = rule.waitUntil(40_000) {
        var found = -1
        rule.activityRule.scenario.onActivity { activity ->
            found = views(activity.window.decorView).count { it.isShown && it.tag == "faro-w10-finance-month" }
        }
        found == n
    }
    private fun waitNative(text: String) = rule.waitUntil(60_000) {
        var found = false
        rule.activityRule.scenario.onActivity { activity ->
            found = views(activity.window.decorView).filterIsInstance<TextView>()
                .any { it.isShown && it.text.toString() == text }
        }
        found
    }
    private fun pressNative(text: String) {
        waitNative(text)
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.isShown && it.text.toString() == text }
            assertTrue(button.isEnabled && button.performClick())
        }
    }
    private fun views(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(views(root.getChildAt(i)))
    }
}
