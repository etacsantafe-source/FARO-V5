package ar.com.faro.v5.app

import android.app.Application
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W01FinanceIntegratedAndroidTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule val compose = createEmptyComposeRule()

    @Test fun w09OwnerRadarNavigationKeepsFinanceInsideOwnerHost() {
        val app = instrumentation.targetContext.applicationContext as Application
        val authority = FaroV5V2CoreDevAuthority(
            app.noBackupFilesDir.toPath().toRealPath().resolve("faro-v2-core-dev-root"), w01Finance9 = true,
        )
        authority.open().close()
        authority.upgradePlanning8AfterExplicitForegroundRequest { true }.close()
        authority.upgradeFinance9AfterExplicitForegroundRequest { true }.close()

        fun clickRoute(label: String) {
            compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText(label).performClick()
        }
        ActivityScenario.launch(FaroV5W01FinanceDevLauncherActivity::class.java).use { launcher ->
            launcher.onActivity { root ->
                findButton(root.window.decorView, "Finanzas (DEV · sin huella ni PIN)").performClick()
            }
            waitText("Sin cuentas registradas")
            addAccount("Caja local Radar", "25.00")
            click("Volver al Chat DEV")
            launcher.onActivity { root ->
                findButton(root.window.decorView, "Abrir Chat local de desarrollo").performClick()
            }

            fun verifyOwnerOnlyRoute(label: String) {
                clickRoute(label)
                waitText("Radar de Finanzas · acceso de sólo lectura")
                onFinance { root ->
                    assertTrue(root.resources.configuration.fontScale >= 1.9f)
                    assertTrue(views(root).filterIsInstance<Button>().none {
                        it.text.toString() in setOf("Nueva cuenta", "Ingreso o gasto", "Proyección mensual", "Revisar")
                    })
                    assertTrue(views(root).none { it.tag == "w09-finance-fact" })
                }
                click("Consultar Radar de esta cuenta")
                waitText("Moneda y cuenta para Radar")
                onFinance { root ->
                    val selector = spinner(root, "Moneda y cuenta para Radar")
                    selector.setSelection(spinnerIndex(selector, "ARS · Caja local Radar"))
                }
                waitFor { root -> findButton(root, "Ver señales de la cuenta").isEnabled }
                click("Ver señales de la cuenta")
                waitText("No se observó saldo negativo en los dos puntos consultados.")
                click("Volver a la vista anterior")
                compose.waitUntil(20_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().size == 1 }
                assertTrue(compose.onAllNodesWithText("Caja local Radar", substring = true).fetchSemanticsNodes().isEmpty())
                assertTrue(compose.onAllNodesWithText("dos puntos consultados", substring = true)
                    .fetchSemanticsNodes().isEmpty())
            }

            verifyOwnerOnlyRoute("Radar de Finanzas desde Chat")
            compose.onNodeWithContentDescription("Abrir menú").performClick()
            val home = hasText("Inicio") and hasClickAction()
            compose.waitUntil(20_000) { compose.onAllNodes(home).fetchSemanticsNodes().size == 1 }
            compose.onNode(home).performClick()
            verifyOwnerOnlyRoute("Radar de Finanzas desde Inicio")
        }
    }

    @Test fun nativeFinanceRecordsAccountsMovementTransferAndBudgetAndReopensReceipts() {
        val ars = FinanceCurrencyCode.of("ARS")
        val usd = FinanceCurrencyCode.of("USD")
        val imported = FinanceCurrencyCode.of("JPY")
        assertEquals("ARS 1.25", FaroV5W01FinanceForms.money(125, ars))
        assertEquals("USD 1.25", FaroV5W01FinanceForms.money(125, usd))
        assertEquals("JPY 125 unidades menores", FaroV5W01FinanceForms.money(125, imported))
        assertTrue(FaroV5W01FinanceForms.hasDecimalEditor(ars))
        assertTrue(FaroV5W01FinanceForms.hasDecimalEditor(usd))
        assertTrue(!FaroV5W01FinanceForms.hasDecimalEditor(imported))
        val app = instrumentation.targetContext.applicationContext as Application
        assertEquals(S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID, app.packageName)
        val authority = FaroV5V2CoreDevAuthority(app.noBackupFilesDir.toPath().toRealPath().resolve("faro-v2-core-dev-root"), w01Finance9 = true)
        authority.open().close()
        authority.upgradePlanning8AfterExplicitForegroundRequest { true }.close()
        authority.upgradeFinance9AfterExplicitForegroundRequest { true }.close()

        ActivityScenario.launch(FaroV5W01FinanceDevLauncherActivity::class.java).use { launcher ->
            val open = "Finanzas (DEV · sin huella ni PIN)"
            launcher.onActivity { root -> findButton(root.window.decorView, open).performClick() }
            waitText("Sin cuentas registradas")
            verifyAccessibility()

            click("Nueva cuenta")
            fill("Nombre de la cuenta", "Descartada Android")
            fill("Saldo inicial declarado", "2.00")
            click("Revisar")
            click("Descartar revisión")
            waitText("Revisión descartada.")
            waitText("Sin cuentas registradas")

            addAccount("Caja Android W01", "25.00")
            addAccount("Ahorro Android W01", "0")
            click("Ingreso o gasto")
            fill("Importe", "3.00")
            fill("Concepto", "Ingreso Android W01")
            fill("Categoría", "Otros")
            click("Revisar")
            confirm()
            waitText("Ingreso Android W01")

            click("Transferencia interna")
            onFinance { root ->
                val from = spinner(root, "Cuenta de origen")
                val to = spinner(root, "Cuenta de destino")
                from.setSelection(spinnerIndex(from, "Caja Android W01"))
                to.setSelection(spinnerIndex(to, "Ahorro Android W01"))
            }
            fill("Importe", "5.00")
            fill("Concepto", "Transferencia comprobada Android")
            click("Revisar")
            confirm()
            waitText("Transferencia comprobada Android")

            click("Presupuesto mensual")
            fill("Categoría", "Otros")
            fill("Límite mensual", "30.00")
            click("Revisar")
            confirm()
            waitText("Recibo ")
            click("Presupuesto mensual")
            fill("Categoría", "Otros")
            click("Consultar presupuesto")
            waitText("Límite: ARS 30.00")

            click("Deudas, calendarios y cuotas")
            click("Declarar deuda")
            fill("Nombre de la deuda", "Deuda de prueba Android")
            fill("Acreedor", "Dato simulado")
            fill("Importe inicial", "100.00")
            click("Revisar")
            confirm()
            waitFor { root -> views(root).filterIsInstance<Button>().none { it.text == "Confirmar registro" } }
            click("Deudas, calendarios y cuotas")
            click("Consultar vencimientos")
            waitText("Deuda de prueba Android")
            val debt = matchingLine("Deuda Deuda de prueba Android").substringAfterLast(" · ")

            click("Crear calendario")
            fill("Identificador de deuda (opcional)", debt)
            fill("Importe de cada cuota", "25.00")
            click("Revisar")
            confirm()
            click("Deudas, calendarios y cuotas")
            click("Consultar vencimientos")
            waitText("Calendario schedule-")
            val schedule = matchingLine("Calendario schedule-").substringAfter("Calendario ").substringBefore(" · ")

            click("Declarar cuota")
            fill("Identificador de calendario (opcional)", schedule)
            fill("Versión si hay calendario", "1")
            fill("Identificador de deuda (opcional)", debt)
            fill("Importe previsto", "25.00")
            click("Revisar")
            confirm()
            click("Deudas, calendarios y cuotas")
            click("Consultar vencimientos")
            waitText("Vencido · ARS 25.00")
            val item = matchingLine("Vencido · ARS 25.00").substringAfterLast(" · ")

            click("Registrar pago")
            fill("Identificador de cuota", item)
            fill("Identificador de deuda (opcional)", debt)
            fill("Importe pagado", "10.00")
            fill("Concepto", "Pago parcial Android W01")
            fill("Categoría", "Cuotas")
            click("Revisar")
            confirm()
            click("Deudas, calendarios y cuotas")
            click("Consultar vencimientos")
            waitText("Pago parcial · ARS 15.00")

            click("Volver al Chat DEV")
            launcher.onActivity { root -> findButton(root.window.decorView, open).performClick() }
            waitText("Caja Android W01")
            waitText("Recibo ")
            onFinance { root ->
                assertTrue(views(root).filterIsInstance<TextView>().none { it.text.contains("Descartada Android") })
            }
            click("Volver al Chat DEV")
        }
    }


    @Test fun w08ProjectionNativeSeparatesCurrencyAndClearsAcrossFinanceSessions() = projectionScenario(false)

    @Test fun w09FinanceRadarUsesSelectedOwnerAndClearsOnExit() = projectionScenario(true)

    private fun projectionScenario(checkRadar: Boolean) {
        val app = instrumentation.targetContext.applicationContext as Application
        assertEquals(S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID,app.packageName)
        val authority = FaroV5V2CoreDevAuthority(app.noBackupFilesDir.toPath().toRealPath().resolve("faro-v2-core-dev-root"), w01Finance9 = true)
        authority.open().close()
        authority.upgradePlanning8AfterExplicitForegroundRequest { true }.close()
        authority.upgradeFinance9AfterExplicitForegroundRequest { true }.close()
        ActivityScenario.launch(FaroV5W01FinanceDevLauncherActivity::class.java).use { launcher ->
            val open = "Finanzas (DEV · sin huella ni PIN)"
            launcher.onActivity { root -> findButton(root.window.decorView, open).performClick() }
            waitText("Sin cuentas registradas")
            addAccount("Caja proyección ARS", "25.00")
            click("Nueva cuenta")
            fill("Nombre de la cuenta", "Caja proyección USD")
            onFinance { root -> spinner(root, "Moneda").setSelection(spinnerIndex(spinner(root,"Moneda"),"USD")) }
            fill("Saldo inicial declarado", "8.00")
            click("Revisar")
            confirm()
            waitText("Caja proyección USD")
            click("Ingreso o gasto")
            onFinance { root ->
                val account = spinner(root,"Cuenta")
                account.setSelection(spinnerIndex(account,"Caja proyección ARS"))
                val kind = spinner(root,"Tipo de movimiento")
                kind.setSelection(spinnerIndex(kind,"Gasto"))
            }
            fill("Importe", "40.00")
            fill("Concepto", "Gasto del día de apertura")
            fill("Categoría", "Fixture DEV")
            click("Revisar")
            confirm()
            waitText("Gasto del día de apertura")
            click("Proyección mensual")
            waitText("Saldo al corte: ARS -15.00")
            waitText("Cierre del mes estimado: ARS -15.00")
            var oldRange = ""
            onFinance { root ->
                val rows = views(root).filterIsInstance<TextView>().filter { it.tag == "w08-mes" }.toList()
                assertEquals(12,rows.size)
                assertTrue(rows.any { it.text.contains("Sin dato") })
                assertTrue(rows.any { it.text.contains("saldo negativo") })
                val label = views(root).filterIsInstance<TextView>().single { it.text == "Tabla anual de saldos" }
                assertTrue(label.isAccessibilityHeading)
                assertTrue(label.resources.configuration.fontScale >= 1.9f)
                assertTrue(label.resources.configuration.screenWidthDp <= 400)
                val button = findButton(root,"Seis meses siguientes")
                assertTrue(button.minimumHeight >= (48 * button.resources.displayMetrics.density).toInt())
                oldRange = views(root).filterIsInstance<TextView>().single { it.tag == "w08-rango" }.text.toString()
            }
            click("Seis meses siguientes")
            waitFor { root -> views(root).filterIsInstance<TextView>().any { it.tag == "w08-rango" && it.text.toString() != oldRange } }
            onFinance { root ->
                val select = spinner(root,"Moneda y cuenta para proyección")
                select.setSelection(spinnerIndex(select,"USD · todas las cuentas"))
            }
            waitText("Saldo al corte: USD 8.00")
            onFinance { root ->
                assertTrue(views(root).filterIsInstance<TextView>().filter { it.tag == "w08-mes" }.none { it.text.contains("ARS -15") })
            }
            if (checkRadar) {
                click("Consultar Radar de esta cuenta")
                waitText("Moneda y cuenta para Radar")
                onFinance { root ->
                    val selector = spinner(root, "Moneda y cuenta para Radar")
                    selector.setSelection(spinnerIndex(selector, "ARS · Caja proyección ARS"))
                }
                waitFor { root -> findButton(root, "Ver señales de la cuenta").isEnabled }
                click("Ver señales de la cuenta")
                waitText("Radar al corte real: ARS -15.00")
                waitText("Radar cierre estimado: ARS -15.00")
                onFinance { root ->
                    val rows = views(root).filterIsInstance<TextView>().filter { it.tag == "w09-finance-fact" }.toList()
                    assertEquals(2, rows.size)
                    assertTrue(rows.all { it.resources.configuration.fontScale >= 1.9f })
                    val selector = spinner(root, "Moneda y cuenta para Radar")
                    selector.setSelection(spinnerIndex(selector, "USD · Caja proyección USD"))
                }
                waitFor { root -> findButton(root, "Ver señales de la cuenta").isEnabled }
                click("Ver señales de la cuenta")
                waitText("No se observó saldo negativo en los dos puntos consultados.")
                onFinance { root ->
                    assertTrue(views(root).none { it.tag == "w09-finance-fact" })
                    val selector = spinner(root, "Moneda y cuenta para Radar")
                    selector.setSelection(spinnerIndex(selector, "ARS · Caja proyección ARS"))
                }
                waitFor { root -> findButton(root, "Ver señales de la cuenta").isEnabled }
                click("Ver señales de la cuenta")
                waitText("Radar al corte real: ARS -15.00")
            }
            lateinit var oldDecor: View
            onFinance { root -> oldDecor = root }
            click("Volver al Chat DEV")
            // finish() asks Android to transition asynchronously. Check the old view was erased,
            // then identify a different resumed Activity, not the old heading with the same prefix.
            var oldCleared = false
            val limit = SystemClock.elapsedRealtime() + 15_000L
            do {
                instrumentation.runOnMainSync {
                    val live = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    oldCleared = live.none { it.window.decorView === oldDecor } &&
                        views(oldDecor).none { it.tag == "w08-mes" || it.tag == "w09-finance-fact" }
                }
                if (!oldCleared) SystemClock.sleep(75)
            } while (!oldCleared && SystemClock.elapsedRealtime() < limit)
            assertTrue("El panel anterior debe quedar borrado al salir", oldCleared)
            launcher.onActivity { root -> findButton(root.window.decorView, open).performClick() }
            waitFor { root -> root !== oldDecor &&
                views(root).filterIsInstance<Button>().any { it.text.toString() == "Proyección mensual" } }
            onFinance { root ->
                assertTrue(root !== oldDecor)
                assertTrue(views(root).none { it.tag == "w08-mes" || it.tag == "w09-finance-fact" })
                assertTrue(views(root).filterIsInstance<TextView>().none { it.text.toString().startsWith("Saldo al corte:") })
            }
            click("Volver al Chat DEV")
        }
    }

    private fun verifyAccessibility() {
        onFinance { root ->
            val navigation = findButton(root, "Nueva cuenta")
            assertTrue(navigation.minimumHeight >= (48 * navigation.resources.displayMetrics.density).toInt())
            assertTrue(navigation.resources.configuration.fontScale >= 1.9f)
            assertTrue(views(root).any { it is ScrollView })
            assertTrue(views(root).filterIsInstance<TextView>().any { it.text == "Operaciones" && it.isAccessibilityHeading })
        }
    }

    private fun addAccount(name: String, opening: String) {
        click("Nueva cuenta")
        fill("Nombre de la cuenta", name)
        fill("Saldo inicial declarado", opening)
        click("Revisar")
        confirm()
        waitText(name)
    }

    private fun confirm() {
        waitFor { root -> views(root).filterIsInstance<Button>().any { it.text == "Confirmar registro" } }
        onFinance { root ->
            val button = findButton(root, "Confirmar registro")
            button.performClick()
            button.performClick()
        }
        waitFor { root -> views(root).filterIsInstance<Button>().none { it.text == "Confirmar registro" } }
    }

    private fun matchingLine(text: String): String {
        var result = ""
        onFinance { root ->
            result = views(root).filterIsInstance<TextView>().flatMap { it.text.toString().lineSequence() }
                .first { it.contains(text) }
        }
        return result
    }

    private fun click(label: String) {
        waitFor { root -> views(root).filterIsInstance<Button>().any { it.text.toString() == label } }
        onFinance { root -> findButton(root, label).performClick() }
    }

    private fun fill(label: String, value: String) = onFinance { root ->
        val text = views(root).filterIsInstance<TextView>().first { it.text.toString() == label && it.labelFor != View.NO_ID }
        root.findViewById<EditText>(text.labelFor).setText(value)
    }

    private fun spinner(root: View, label: String): Spinner {
        val text = views(root).filterIsInstance<TextView>().first { it.text.toString() == label && it.labelFor != View.NO_ID }
        return root.findViewById(text.labelFor)
    }

    private fun spinnerIndex(spinner: Spinner, name: String): Int =
        (0 until spinner.count).first { spinner.getItemAtPosition(it).toString().startsWith(name) }

    private fun waitText(text: String) =
        waitFor { root -> views(root).filterIsInstance<TextView>().any { it.text.toString().contains(text) } }

    private fun waitFor(predicate: (View) -> Boolean) {
        val until = SystemClock.elapsedRealtime() + 15_000
        do {
            var matches = false
            instrumentation.runOnMainSync {
                val screen = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<FaroV5W01FinanceReadDevActivity>().singleOrNull()
                matches = screen?.window?.decorView?.let(predicate) ?: false
            }
            if (matches) return
            SystemClock.sleep(75)
        } while (SystemClock.elapsedRealtime() < until)
        error("No se encontró el estado esperado de Finanzas")
    }

    private fun onFinance(action: (View) -> Unit) = instrumentation.runOnMainSync {
        val screen = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
            .filterIsInstance<FaroV5W01FinanceReadDevActivity>().single()
        action(screen.window.decorView)
    }

    private fun findButton(root: View, label: String): Button =
        views(root).filterIsInstance<Button>().first { it.text.toString() == label }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(views(view.getChildAt(index)))
    }
}
