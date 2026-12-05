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
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.store.reality.RealityMaintenanceInspection
import ar.com.faro.v5.store.reality.RealityStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10FinanceBudgetReviewUiAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun budgetScreenRevokesOnNavigationAndRereadsOneNonMonetaryReceipt() {
        lateinit var app: android.content.Context
        rule.activityRule.scenario.onActivity {
            app = it.applicationContext
            assertEquals("ar.com.faro.alpha.v2coredev", it.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(it.resources.configuration.fontScale >= 1.9f)
        }
        tap("Preparar o verificar copia SQL16 sintética")
        waitLabel("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        tap("Preparar o verificar copia sintética de Review")
        waitLabel("Copia de Review verificada. No concede permisos de owners.")
        val root = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        val before = inspection(app, root)

        openFinance()
        waitLabel("Sin permiso para Review de Finanzas.")
        assertAbsent("Aplicar límite sintético")
        assertAbsent(RECEIPT, prefix = true)
        tap("Preparar lectura de Finanzas")
        waitLabel("Confirmá la cuenta demo antes de consultar.")
        tap("Permitir cuenta demo ARS")
        assertAbsent("Aplicar límite sintético")
        assertAbsent(RECEIPT, prefix = true)
        rule.activityRule.scenario.onActivity { activity ->
            val title = views(activity.window.decorView).filterIsInstance<TextView>()
                .single { it.text == "Presupuesto de Finanzas · copia DEV separada" }
            assertTrue(title.isAccessibilityHeading)
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.text == "Autorizar límite de presupuesto sintético" }
            assertTrue(button.minimumHeight >= (48 * button.resources.displayMetrics.density).toInt())
        }
        approveBudget()
        assertEquals(before, inspection(app, root))

        openChatFromDrawer()
        assertAbsent("Aplicar límite sintético")
        assertAbsent(RECEIPT, prefix = true)
        assertEquals(before, inspection(app, root))

        section("Finanzas")
        waitLabel("Sin permiso para Review de Finanzas.")
        assertAbsent("Aplicar límite sintético")
        approveBudget()
        tap("Aplicar límite sintético", twice = true)
        val receipt = waitLabel(RECEIPT, prefix = true)
        assertTrue(receipt.contains("Finance · finance.budget.set · w10-review-sql16"))
        assertAbsent("Aplicar límite sintético")

        openChatFromDrawer()
        assertAbsent("Aplicar límite sintético")
        assertAbsent(RECEIPT, prefix = true)
        rule.activityRule.scenario.recreate()
        openFinance()
        waitLabel("Sin permiso para Review de Finanzas.")
        assertAbsent(RECEIPT, prefix = true)
        tap("Autorizar consulta del recibo de Finanzas")
        waitLabel("Consulta del recibo de Finanzas autorizada. No permite Apply.")
        assertAbsent("Revisar límite sintético")
        assertAbsent("Reconciliar recibo de Finanzas sin reaplicar")
        assertAbsent("Aplicar límite sintético")
        tap("Consultar recibo de Finanzas")
        assertEquals(receipt, waitLabel(RECEIPT, prefix = true))
        val after = inspection(app, root)
        assertEquals(before.matterCount, after.matterCount)
        assertEquals(before.matterRevision, after.matterRevision)
        assertEquals(before.applyAttemptCount + 1, after.applyAttemptCount)
        assertEquals(before.executionReceiptCount + 1, after.executionReceiptCount)
        assertEquals(before.financeEntryCount, after.financeEntryCount)
        assertEquals(before.financeRevision + 1, after.financeRevision)
        assertEquals(before.financeAccountCount, after.financeAccountCount)
        assertEquals(before.objectiveCount, after.objectiveCount)
        assertEquals(before.objectiveRevision, after.objectiveRevision)
        assertEquals(before.outboxEffectCount, after.outboxEffectCount)
    }

    private fun approveBudget() {
        tap("Autorizar límite de presupuesto sintético")
        tap("Revisar límite sintético")
        tap("Aprobar límite sintético")
        waitLabel("Revisión de Finanzas aprobada. Todavía no se aplicó el límite.")
    }

    private companion object {
        const val RECEIPT = "Recibo de Finanzas verificado:"
    }

    private fun inspection(app: android.content.Context, e: FaroV5W10ReviewSyntheticSetup.Enrolled): RealityMaintenanceInspection {
        val gate = SingleProcessMaterialWriteGate()
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, gate, { true },
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use { owner ->
            Sql16DevSyntheticEnrollment.verify(e.root, owner, e.expected, e.pin)
            val selected = FileActiveGenerationPointer(e.root)
            val database = FileStorageGenerationLayout(e.root).requireStaged(e.expected.pointer.generationId)
                .directory.resolve(GenerationStoreFiles.REALITY)
            RealityStore(database.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { selected.read() == e.expected.pointer }).use { reality ->
                reality.maintenance.inspect()
            }
        }
    }

    private fun openFinance() {
        tap("Abrir Chat local de desarrollo")
        section("Finanzas")
    }

    private fun openChatFromDrawer() {
        val drawer = hasContentDescription("Abrir menú") and hasClickAction()
        rule.waitUntil(45_000) { runCatching { rule.onAllNodes(drawer).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(drawer).performClick()
        val chat = hasText("Nuevo chat") and hasClickAction() and !hasContentDescription("Crear una conversación nueva")
        rule.waitUntil(40_000) { runCatching { rule.onAllNodes(chat).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(chat).performClick()
        // A press starts canonical selection on IO. Assert only after Chat owns the screen.
        val incoming = hasText("¿En qué querés trabajar?")
        rule.waitUntil(45_000) { runCatching {
            rule.onAllNodes(incoming).fetchSemanticsNodes().size == 1
        }.getOrDefault(false) }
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
