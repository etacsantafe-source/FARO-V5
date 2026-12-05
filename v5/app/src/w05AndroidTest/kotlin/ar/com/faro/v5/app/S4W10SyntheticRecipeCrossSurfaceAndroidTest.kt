@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10SyntheticRecipeCrossSurfaceAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun oneAuthenticRecipeReceiptIsReadOnlyAndIndependentlyAdmittedInHomeAndChat() {
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.v2coredev", it.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(it.resources.configuration.fontScale >= 1.9f)
        }
        lateinit var app: FaroV5V2CoreDevApplication
        rule.activityRule.scenario.onActivity { app = it.application as FaroV5V2CoreDevApplication }
        tap("Preparar o verificar copia sintética de Review")
        waitLabel("Copia de Review verificada. No concede permisos de owners.")
        val root = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        openKitchen()
        tap("Autorizar guardado de receta sintética")
        tap("Revisar receta sintética")
        tap("Aprobar receta sintética")
        tap("Aplicar receta sintética")
        val shown = waitLabel("Recibo verificado:", prefix = true)
        val after = snapshot(app, root)
        assertTrue(shown.startsWith("Recibo verificado: " + after.kitchen.recipes.single().transactionRef + "\n"))

        val peek = hasText("Ver recibo sintético de Cocina") and hasClickAction()
        val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
        val old = hasText("Nuevo chat") and hasClickAction() and !hasContentDescription("Crear una conversación nueva")

        section("Inicio")
        expect(peek) // The incoming Home entry is now observable; the older native receipt must be redacted.
        assertAbsent("Recibo verificado:", prefix = true)
        peekAndVerify(peek, shown)

        section("Finanzas")
        waitLabel("Finanzas DEV · datos exclusivamente sintéticos")
        assertAbsent("Recibo verificado:", prefix = true)
        assertAbsent("Autorizar consulta del recibo sintético")

        drawer()
        press(old)
        assertAbsent("Recibo verificado:", prefix = true)
        // Empty-chat reuse is intentional. Save a local draft to require a different canonical ID.
        val text = "Borrador local sintético, no enviado"
        val editor = hasSetTextAction()
        rule.waitUntil(40_000) { rule.onAllNodes(editor).fetchSemanticsNodes().size >= 2 }
        val draftValue = editor and SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))
        rule.onAllNodes(editor)[rule.onAllNodes(editor).fetchSemanticsNodes().lastIndex].performTextInput(text)
        expect(draftValue)
        press(hasText("Guardar borrador") and hasClickAction() and isEnabled())
        expect(hasText("Borrador guardado en este dispositivo."))
        peekAndVerify(peek, shown)

        drawer()
        press(create)
        expect(hasText("Cerrar consulta de recibo de Cocina") and hasClickAction(), 0)
        drawer()
        expect(old, 2)
        expect(draftValue, 0)
        expect(peek, 0)
        assertAbsent("Recibo verificado:", prefix = true)
        assertAbsent("Autorizar consulta del recibo sintético")
        assertEquals(after.kitchen.recipes, snapshot(app, root).kitchen.recipes)
        assertTrue(snapshot(app, root).stock.consumptions.isEmpty())
    }

    private fun peekAndVerify(peek: SemanticsMatcher, shown: String) {
        press(peek)
        waitLabel("Recibo de Cocina · sólo consulta")
        assertAbsent("Recibo verificado:", prefix = true)
        assertAbsent("Autorizar guardado de receta sintética")
        assertAbsent("Aplicar receta sintética")
        tap("Autorizar consulta del recibo sintético")
        tap("Consultar recibo de receta sintética")
        assertEquals(shown, waitLabel("Recibo verificado:", prefix = true))
        assertAbsent("Aplicar receta sintética")
    }

    private fun snapshot(app: FaroV5V2CoreDevApplication, root: FaroV5W10ReviewSyntheticSetup.Enrolled):
        RealityHousehold16PlanningSnapshot = checkNotNull(FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root.root, SingleProcessMaterialWriteGate(), { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app),
        ).use {
            it.withPinnedKitchenPlanningReadDevOnly(root.expected.operation, root.expected.pointer, root.expected.seal,
                root.pin, { true }) { snapshot -> snapshot }
        })

    private fun openKitchen() {
        tap("Abrir Chat local de desarrollo")
        section("SmartCompra")
    }

    private fun drawer() = press(hasContentDescription("Abrir menú") and hasClickAction())
    private fun section(label: String) {
        drawer()
        press(hasText(label) and hasClickAction())
    }

    private fun expect(matcher: SemanticsMatcher, n: Int = 1) {
        rule.waitUntil(45_000) { runCatching { rule.onAllNodes(matcher).fetchSemanticsNodes().size == n }.getOrDefault(false) }
    }

    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }

    private fun tap(text: String) {
        rule.waitUntil(60_000) { native(text, button = true) != null }
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.isShown && it.isEnabled && it.text.toString() == text }
            assertTrue(button.performClick())
        }
    }

    private fun waitLabel(text: String, prefix: Boolean = false): String {
        var found: String? = null
        rule.waitUntil(60_000) { native(text, prefix = prefix).also { found = it } != null }
        return checkNotNull(found)
    }

    private fun assertAbsent(text: String, prefix: Boolean = false) = assertNull(native(text, prefix = prefix))
    private fun native(text: String, prefix: Boolean = false, button: Boolean = false): String? {
        var found: String? = null
        rule.activityRule.scenario.onActivity { activity ->
            found = views(activity.window.decorView).filterIsInstance<TextView>()
                .filter { it.isShown && (!button || it is Button && it.isEnabled) }
                .map { it.text.toString() }.firstOrNull { if (prefix) it.startsWith(text) else it == text }
        }
        return found
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }
}
