@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10SyntheticRecipeReviewAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun explicitlyReviewedRecipeCommitsAndReopensOneAuthenticReceipt() {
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
        assertEmpty(app, root)
        openKitchen()
        waitLabel("Sin permiso para Review de Cocina.")
        assertAbsent("Aplicar receta sintética")
        assertAbsent("Consultar recibo de receta sintética")
        tap("Autorizar guardado de receta sintética")
        tap("Revisar receta sintética")
        waitLabel("Revisá: arroz sintético, 2 porciones. Sin consumir stock.")
        assertEmpty(app, root)
        tap("Aprobar receta sintética")
        waitLabel("Revisión aprobada. Todavía no se guardó la receta.")
        assertEmpty(app, root)

        // Leaving just before Apply revokes the old grant and drops the executable approval.
        section("Inicio")
        section("SmartCompra")
        waitLabel("Sin permiso para Review de Cocina.")
        assertAbsent("Aplicar receta sintética")
        assertEmpty(app, root)

        tap("Autorizar guardado de receta sintética")
        tap("Revisar receta sintética")
        tap("Aprobar receta sintética")
        tap("Aplicar receta sintética", twice = true)
        val shown = waitLabel("Recibo verificado:", prefix = true)
        val after = snapshot(app, root)
        val row = after.kitchen.recipes.single()
        assertEquals("Arroz sintético W10", row.title)
        assertEquals(1L, row.revision)
        assertTrue(shown.startsWith("Recibo verificado: " + row.transactionRef + "\n"))
        assertTrue(shown.contains("Household · recipe.save · w10-review-sql16"))
        assertTrue(after.kitchen.meals.isEmpty() && after.stock.consumptions.isEmpty())
        assertAbsent("Aplicar receta sintética")
        section("Inicio")
        section("SmartCompra")
        waitLabel("Sin permiso para Review de Cocina.")
        assertAbsent("Recibo verificado:", prefix = true)
        tap("Autorizar consulta del recibo sintético")
        tap("Consultar recibo de receta sintética")
        assertEquals(shown, waitLabel("Recibo verificado:", prefix = true))

        rule.activityRule.scenario.recreate()
        openKitchen()
        waitLabel("Sin permiso para Review de Cocina.")
        assertAbsent("Recibo verificado:", prefix = true)
        tap("Autorizar consulta del recibo sintético")
        tap("Consultar recibo de receta sintética")
        assertEquals(shown, waitLabel("Recibo verificado:", prefix = true))
        assertEquals(after.kitchen.recipes, snapshot(app, root).kitchen.recipes)
        assertAbsent("Aplicar receta sintética")
    }

    private fun snapshot(app: FaroV5V2CoreDevApplication, root: FaroV5W10ReviewSyntheticSetup.Enrolled):
        RealityHousehold16PlanningSnapshot = checkNotNull(FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root.root, SingleProcessMaterialWriteGate(), { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app),
        ).use {
            it.withPinnedKitchenPlanningReadDevOnly(root.expected.operation, root.expected.pointer, root.expected.seal,
                root.pin, { true }) { snapshot -> snapshot }
        })

    private fun assertEmpty(app: FaroV5V2CoreDevApplication, root: FaroV5W10ReviewSyntheticSetup.Enrolled) {
        val s = snapshot(app, root)
        assertTrue(s.kitchen.recipes.isEmpty() && s.kitchen.meals.isEmpty() && s.stock.consumptions.isEmpty())
    }

    private fun openKitchen() {
        tap("Abrir Chat local de desarrollo")
        section("SmartCompra")
    }

    private fun section(label: String) {
        val drawer = hasContentDescription("Abrir menú") and hasClickAction()
        rule.waitUntil(45_000) { runCatching { rule.onAllNodes(drawer).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(drawer).performClick()
        val section = hasText(label) and hasClickAction()
        rule.waitUntil(40_000) { runCatching { rule.onAllNodes(section).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(section).performClick()
    }

    private fun tap(text: String, twice: Boolean = false) {
        rule.waitUntil(60_000) { native(text, button = true) != null }
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.isShown && it.isEnabled && it.text.toString() == text }
            assertTrue(button.performClick())
            if (twice) {
                // No second action may be admitted even with synchronous double dispatch.
                assertFalse(button.isEnabled)
                button.performClick()
            }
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
