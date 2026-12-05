package ar.com.faro.v5.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.view.accessibility.AccessibilityNodeInfo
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
            show("Preparar un menú (DEV)")
            compose.onNodeWithText("Deshacer preparación: Arroz con porotos DEV · 2 porciones").assertDoesNotExist()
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

    @Test fun undoUsesExactReceiptRestoresBothLotsOnceAndIsAccessibleAfterRotation() {
        withKitchen(undoGrant = true) { ticket, scenario ->
            val name = "Arroz con porotos DEV · 2 porciones"
            val menu = "Arroz con porotos DEV · " + LocalDate.now().plusDays(1) + " · 2 porciones"
            tap("Preparar " + menu)
            tap("Revisar preparación")
            tap("Aprobar preparación")
            tap("Confirmar preparación DEV")
            waitToShow("Preparada: " + name)
            val source = rows(ticket).kitchen.preparations.single()
            waitToShow("Recibo de preparación: " + source.transactionRef)
            val undo = "Deshacer preparación: " + name
            waitToShow(undo)
            assertAccessibleButton(undo)
            tap(undo)
            tap("Aprobar devolución")
            waitToShow("Confirmar devolución DEV")
            assertEquals(2, rows(ticket).stock.consumptions.size)
            tap("Confirmar devolución DEV")
            waitToShow("Deshecha: " + name)
            waitToShow("Recibos confirmados: 4")
            val after = rows(ticket)
            val compensation = after.kitchen.preparations.single { it.type == KitchenPreparationChange.UNDO }
            assertEquals(source.eventRef, compensation.originRef)
            assertNotEquals(source.transactionRef, compensation.transactionRef)
            assertTrue(after.kitchen.preparations.contains(source))
            assertEquals(4, after.stock.consumptions.size)
            assertEquals(4, after.kitchen.consumptionLinks.size)
            val balance = after.stock.consumptions.groupBy { it.sourceRef }.mapValues { (_, events) ->
                events.sumOf { if (it.type == RealityHousehold15ConsumptionType.CONSUME) it.quantityThousandths else -it.quantityThousandths }
            }
            assertEquals(mapOf("rice-lot" to 0, "beans-lot" to 0), balance)
            waitToShow("Recibo de compensación: " + compensation.transactionRef)
            waitToShow("Preparar un menú (DEV)")
            compose.onNodeWithText(undo).assertDoesNotExist()

            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            compose.waitUntil(25_000) {
                var started = false
                scenario.onActivity {
                    started = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                        findEntry(it.window.decorView) != null
                }
                started
            }
            open(scenario)
            waitToShow("Deshecha: " + name)
            waitToShow("Recibo de compensación: " + compensation.transactionRef)
            assertEquals(after.kitchen.preparations, rows(ticket).kitchen.preparations)
            assertEquals(after.stock.consumptions, rows(ticket).stock.consumptions)
        }
    }

    private fun assertAccessibleButton(label: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bridge = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val settings = bridge.serviceInfo
        settings.flags = settings.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        bridge.serviceInfo = settings
        val appPackage = instrumentation.targetContext.packageName
        var trace = ""
        fun candidate(): AccessibilityNodeInfo? {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            val roots = (bridge.windows.mapNotNull { it.root } + listOfNotNull(bridge.rootInActiveWindow))
                .filter { it.packageName?.toString() == appPackage }
            queue.addAll(roots)
            val labels = mutableListOf<String>()
            var inspected = 0
            while (queue.isNotEmpty() && inspected++ < 1200) {
                val node = queue.removeFirst()
                val descriptions = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
                if (descriptions.isNotEmpty() && labels.size < 45)
                    labels.add(node.className.toString() + "=" + descriptions.joinToString("/"))
                if (descriptions.any { it.contains(label) }) {
                    val clickable = generateSequence(node) { it.parent }.take(4).firstOrNull {
                        it.isVisibleToUser && it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_CLICK }
                    }
                    if (clickable != null) return clickable
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
            }
            trace = "roots=" + roots.size + " nodes=" + inspected + " " + labels.joinToString("|")
            return null
        }
        var found: AccessibilityNodeInfo? = null
        try {
            compose.waitUntil(16_000) {
                found = candidate()
                found != null
            }
        } catch (failure: Exception) {
            throw AssertionError("Undo absent from the active application's accessibility tree: " + trace, failure)
        }
        val node = checkNotNull(found)
        val bounds = Rect().also(node::getBoundsInScreen)
        val scale = instrumentation.targetContext.resources.displayMetrics.density
        assertTrue("Undo target smaller than 48dp: " + bounds.height() / scale, bounds.height() >= 47.5f * scale)
        assertTrue("Undo accessibility focus not exposed",
            node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS ||
                it.id == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS })
    }

    private fun withKitchen(
        prepGrant: Boolean = true, undoGrant: Boolean = false,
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
        app.kitchenPreparationHandoff = if (prepGrant) FaroV5KitchenDevPreparationHandoff(ticket, chat, undoGrant) else null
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
