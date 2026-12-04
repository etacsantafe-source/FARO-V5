package ar.com.faro.v5.app

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.store.reality.KitchenPreparationChange
import ar.com.faro.v5.store.reality.RealityHousehold15ConsumptionType
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W05KitchenPreparationAndroidTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun preparationConsumesBothLotsOnlyAfterExplicitConfirmationAndRendersAuthenticatedHistory() {
        withKitchen { ticket, _ ->
            val menu = "Arroz con porotos DEV · " + LocalDate.now().plusDays(1) + " · 2 porciones"
            tap("Preparar " + menu)
            show("Lote: beans-lot")
            show("Lote: rice-lot")
            tap("Revisar preparación")
            waitToShow("Aprobar preparación")
            assertUnchanged(ticket)
            tap("Aprobar preparación")
            waitToShow("Confirmar preparación DEV")
            assertUnchanged(ticket)
            tap("Confirmar preparación DEV")
            waitToShow("Preparada: Arroz con porotos DEV · 2 porciones")
            show("Recibos confirmados: 3")
            val after = rows(ticket)
            val prep = after.kitchen.preparations.single()
            assertEquals(KitchenPreparationChange.PREPARED, prep.type)
            val events = after.stock.consumptions
            assertTrue(events.all { it.type == RealityHousehold15ConsumptionType.CONSUME })
            assertEquals(setOf("rice-lot" to 2000, "beans-lot" to 1000),
                events.map { it.sourceRef to it.quantityThousandths }.toSet())
            assertEquals(2, events.size)
            assertEquals(setOf(prep.eventRef), after.kitchen.consumptionLinks.map { it.preparationEventRef }.toSet())
            assertEquals(events.map { it.eventId }.toSet(), after.kitchen.consumptionLinks.map { it.stockEventRef }.toSet())
            assertTrue(after.kitchen.preparedFood.isEmpty())
            assertEquals(3, setOf(after.kitchen.recipes.single().transactionRef,
                after.kitchen.meals.single().transactionRef, prep.transactionRef).size)
        }
    }

    @Test fun recipeOnlyGrantAndBackgroundDoNotAdmitPreparation() {
        withKitchen(prepGrant = false) { ticket, scenario ->
            waitToShow("Arroz con porotos DEV")
            compose.onNodeWithText("Preparar un menú (DEV)").assertDoesNotExist()
            assertUnchanged(ticket)

            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val app = context.applicationContext as FaroV5V2CoreDevApplication
            app.kitchenPreparationHandoff = FaroV5KitchenDevPreparationHandoff(ticket, ConversationId("kitchen-dev-chat"))
            scenario.recreate()
            open(scenario)
            val menu = "Arroz con porotos DEV · " + LocalDate.now().plusDays(1) + " · 2 porciones"
            tap("Preparar " + menu)
            tap("Revisar preparación")
            tap("Aprobar preparación")
            waitToShow("Confirmar preparación DEV")
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitToShow("Cocina no disponible. Falta autorización de lectura.")
            compose.onNodeWithText("Confirmar preparación DEV").assertDoesNotExist()
            assertUnchanged(ticket)
        }
    }

    private fun withKitchen(
        prepGrant: Boolean = true,
        test: (FaroV5KitchenDevTicket, ActivityScenario<FaroV5V2CoreDevActivity>) -> Unit,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertEquals(2f, context.resources.configuration.fontScale, 0.01f)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val app = context.applicationContext as FaroV5V2CoreDevApplication
        val ticket = S4W05KitchenAndroidFixture.prepare(context, withLots = true)
        val chat = ConversationId("kitchen-dev-chat")
        app.kitchenDevTicket = ticket
        app.kitchenOperatorHandoff = if (prepGrant) null else FaroV5KitchenDevOperatorHandoff(ticket, chat)
        app.kitchenPreparationHandoff = if (prepGrant) FaroV5KitchenDevPreparationHandoff(ticket, chat) else null
        try {
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                open(scenario)
                test(ticket, scenario)
            }
        } finally {
            app.kitchenPreparationHandoff = null
            app.kitchenOperatorHandoff = null
            app.kitchenDevTicket = null
        }
    }

    private fun rows(t: FaroV5KitchenDevTicket): RealityHousehold16PlanningSnapshot {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            t.root, SingleProcessMaterialWriteGate(), { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(context),
        ).use {
            it.withPinnedKitchenPlanningReadDevOnly(t.operation, t.pointer, t.seal, t.pin, { true }) { snapshot -> snapshot }
        }
    }

    private fun assertUnchanged(ticket: FaroV5KitchenDevTicket) {
        val before = rows(ticket)
        assertTrue(before.stock.consumptions.isEmpty())
        assertTrue(before.kitchen.preparations.isEmpty() && before.kitchen.preparedFood.isEmpty())
        assertTrue(before.kitchen.consumptionLinks.isEmpty())
        assertEquals(1, before.kitchen.recipes.size)
        assertEquals(1, before.kitchen.meals.size)
    }

    private fun show(label: String) {
        compose.onNodeWithTag("kitchen:list").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).assertIsDisplayed()
    }

    private fun waitToShow(label: String) = compose.waitUntil(25_000) { runCatching { show(label) }.isSuccess }
    private fun tap(label: String) { waitToShow(label); compose.onNodeWithText(label).performClick() }

    private fun open(scenario: ActivityScenario<FaroV5V2CoreDevActivity>) {
        scenario.onActivity { checkNotNull(findEntry(it.window.decorView)).performClick() }
        compose.onNodeWithText("Ver Cocina").performClick()
    }

    private fun findEntry(v: View): Button? {
        if (v is Button && v.text == "Leer stock en SmartCompra (DEV)") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findEntry(v.getChildAt(i))?.let { return it }
        return null
    }
}
