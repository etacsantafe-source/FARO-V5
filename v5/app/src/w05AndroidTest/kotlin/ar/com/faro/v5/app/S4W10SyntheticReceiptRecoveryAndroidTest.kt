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
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.Sql16DevBootstrapImage
import ar.com.faro.v5.maintenance.Sql16DevRecipeActor
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuAdmission
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOutcome
import ar.com.faro.v5.maintenance.StorageGenerationId
import ar.com.faro.v5.owner.household.api.HouseholdNeedQuantity
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.owner.household.api.HouseholdRecipe
import ar.com.faro.v5.owner.household.api.HouseholdRecipeId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeIngredient
import ar.com.faro.v5.owner.household.api.HouseholdRecipeStockItemRef
import kotlinx.coroutines.runBlocking
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10SyntheticReceiptRecoveryAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun committedRecipeIsReconciledAfterAcknowledgementInterruptionWithoutRepeatingApply() {
        lateinit var app: FaroV5V2CoreDevApplication
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.v2coredev", it.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(it.resources.configuration.fontScale >= 1.9f)
            app = it.application as FaroV5V2CoreDevApplication
        }
        tap("Preparar o verificar copia sintética de Review")
        waitLabel("Copia de Review verificada. No concede permisos de owners.")
        val root = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        assertTrue(snapshot(app, root).kitchen.recipes.isEmpty())
        val principal = CanonicalHashBuilder.domain("w10.household.fixed-recipe.synthetic.v1")
            .string("package", app.packageName).string("uid", app.applicationInfo.uid.toString())
            .string("root", root.root.toString())
            .string("generation", root.expected.pointer.generationId.value)
            .string("operation", root.expected.operation.value).sha256Hex()
        val recipe = HouseholdRecipe(ID, "Arroz sintético W10", 2, listOf(
            HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("arroz-dev"), HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT)),
        ), 0L)
        var interrupted = false
        val failure = runCatching {
            owned(app, root).use { owner ->
                owner.withPinnedRecipeSaveDevOnly(
                    Sql16DevBootstrapImage.Result(root.root, root.expected.seal),
                    root.expected.operation, root.expected.pointer, root.pin, actor(principal, 1L),
                    afterRealityCommitFixture = {
                        interrupted = true
                        throw AckInterrupted()
                    },
                ) { host ->
                    val review = checkNotNull(runBlocking { host.submit(CHAT, "w10-real-commit-window", recipe) })
                    val approved = checkNotNull(runBlocking { host.approve(review.context()) })
                    host.apply(approved.context())
                }
            }
        }.exceptionOrNull()
        assertTrue(interrupted)
        assertTrue(failure == null || failure is AckInterrupted)
        val material = snapshot(app, root)
        val row = material.kitchen.recipes.single()
        assertEquals("Arroz sintético W10", row.title)
        assertEquals(1L, row.revision)
        assertTrue(material.stock.consumptions.isEmpty())
        owned(app, root).use { owner ->
            owner.withPinnedRecipeSaveDevOnly(Sql16DevBootstrapImage.Result(root.root, root.expected.seal),
                root.expected.operation, root.expected.pointer, root.pin, actor(principal, 2L)) { host ->
                val review = runBlocking { host.reviews(CHAT) }.single()
                assertTrue(review.state == ConversationPlanReviewState.APPLYING || review.state == ConversationPlanReviewState.RECOVERING_UNKNOWN)
                assertEquals(row.transactionRef, review.transactionId?.value)
                assertNull(review.receipt)
            }
        }

        // Wrong generation and revoked authorization never reach canonical acknowledgement.
        owned(app, root).use { owner ->
            var live = true
            val grant = Sql16DevRecipeMenuAdmission(CHAT, principal, 3L, { live }, ID,
                receiptOnly = true, allowReconciliation = true)
            val foreign = ActiveGenerationPointer(root.expected.pointer.sequence, StorageGenerationId("sql16-target"))
            val wrong = runCatching { owner.bindRecipeMenuOperatorDevOnly(root.expected.operation, foreign,
                root.expected.seal, root.pin, grant).reconcileExactRecipeReceipt() }
            assertTrue(wrong.isFailure || wrong.getOrNull() == Sql16DevRecipeMenuOutcome.Denied)
            val original = owner.bindRecipeMenuOperatorDevOnly(root.expected.operation, root.expected.pointer,
                root.expected.seal, root.pin, grant)
            live = false
            assertTrue(runCatching { original.reconcileExactRecipeReceipt() }.isFailure)
        }

        rule.activityRule.scenario.recreate()
        openKitchen()
        waitLabel("Sin permiso para Review de Cocina.")
        assertAbsent("Reconciliar recibo sin reaplicar")
        assertAbsent("Aplicar receta sintética")
        tap("Autorizar consulta del recibo sintético")
        tap("Consultar recibo de receta sintética")
        waitLabel("Resultado incierto. Sólo se puede consultar el recibo.")
        assertAbsent("Aplicar receta sintética")
        tap("Reconciliar recibo sin reaplicar")
        val receipt = waitLabel("Recibo verificado:", prefix = true)
        assertTrue(receipt.startsWith("Recibo verificado: " + row.transactionRef + "\n"))
        assertTrue(receipt.contains("Household · recipe.save · w10-review-sql16"))
        assertAbsent("Reconciliar recibo sin reaplicar")
        val lookupButton = "Consultar recibo de receta sintética"
        tap(lookupButton, expectBusy = true)
        rule.waitUntil(60_000) { native(lookupButton, button = true) != null }
        assertEquals(receipt, waitLabel("Recibo verificado:", prefix = true))
        val recovered = snapshot(app, root)
        assertEquals(material.kitchen.recipes, recovered.kitchen.recipes)
        assertEquals(material.stock.consumptions, recovered.stock.consumptions)
        owned(app, root).use { owner ->
            owner.withPinnedRecipeSaveDevOnly(Sql16DevBootstrapImage.Result(root.root, root.expected.seal),
                root.expected.operation, root.expected.pointer, root.pin, actor(principal, 4L)) { host ->
                val final = runBlocking { host.reviews(CHAT) }.single()
                assertEquals(ConversationPlanReviewState.COMMITTED, final.state)
                assertEquals(row.transactionRef, final.receipt?.transactionId?.value)
            }
        }
    }

    private fun owned(app: FaroV5V2CoreDevApplication, root: FaroV5W10ReviewSyntheticSetup.Enrolled) =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(root.root, SingleProcessMaterialWriteGate(),
            { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app))

    private fun actor(principal: String, epoch: Long): Sql16DevRecipeActor =
        Sql16DevRecipeActor(principal, epoch, { epoch }, { true }, { it == ID })

    private class AckInterrupted : IllegalStateException("test interruption after actual SQLite COMMIT")

    private companion object {
        val CHAT = ConversationId("kitchen-dev-chat")
        val ID = HouseholdRecipeId("w10-recipe-fixed-dev")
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

    private fun section(label: String) {
        val drawer = hasContentDescription("Abrir menú") and hasClickAction()
        rule.waitUntil(45_000) { runCatching { rule.onAllNodes(drawer).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(drawer).performClick()
        val section = hasText(label) and hasClickAction()
        rule.waitUntil(40_000) { runCatching { rule.onAllNodes(section).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
        rule.onNode(section).performClick()
    }

    private fun tap(text: String, expectBusy: Boolean = false) {
        rule.waitUntil(60_000) { native(text, button = true) != null }
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.isShown && it.isEnabled && it.text.toString() == text }
            assertTrue(button.performClick())
            if (expectBusy) assertFalse(button.isEnabled)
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
