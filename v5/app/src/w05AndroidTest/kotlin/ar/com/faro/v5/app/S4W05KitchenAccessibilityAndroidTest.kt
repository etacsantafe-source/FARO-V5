@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.time.LocalDate
import java.util.Properties
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W05KitchenAccessibilityAndroidTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun kitchenReadsRealSql16ReceiptsAtFont200AndRevokesOnPause() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEnvironment(context)
        val app = context.applicationContext as FaroV5V2CoreDevApplication
        val ticket = S4W05KitchenAndroidFixture.prepare(context)
        app.kitchenDevTicket = ticket
        try {
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                openKitchen(scenario)
                waitForText("Arroz de prueba")
                compose.onNodeWithText("Nueva receta").assertDoesNotExist()
                compose.onNodeWithText("Cocina").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                    .assertIsDisplayed()
                val tomorrow = LocalDate.now().plusDays(1)
                show("Arroz de prueba · " + tomorrow + " · 8 porciones")
                show("rice · Faltan: 2 unidades")
                show("Recibos confirmados: 2")

                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                waitForText("Cocina no disponible. Falta autorización de lectura.")
                compose.onNodeWithText("Arroz de prueba").assertDoesNotExist()

                scenario.recreate()
                compose.onNodeWithText("Arroz de prueba").assertDoesNotExist()
                openKitchen(scenario)
                waitForText("Arroz de prueba")

                // Same W05 foreground shell, no extra stock writer and no new root.
                compose.onNodeWithContentDescription("Abrir menú").assertIsDisplayed().performClick()
                val home = hasText("Inicio") and hasClickAction()
                compose.waitUntil(25_000) { compose.onAllNodes(home).fetchSemanticsNodes().size == 1 }
                compose.onNode(home).performClick()
                waitForText("Consultar Radar en Inicio")
                compose.onNodeWithText("Consultar Radar en Inicio").performClick()
                val shortage = "Faltante estimado: rice · 2 unidades"
                waitForText("Cobertura parcial · 1 de 6 fuentes vigentes")
                waitForText(shortage)

                // Revoke the very same in-process grant while the view is still foreground.
                scenario.onActivity { app.kitchenDevTicket = null }
                compose.waitUntil(25_000) {
                    compose.onAllNodes(hasText(shortage), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithText("Consultar Radar en Inicio").performClick()
                waitForText("Radar no disponible")
            }
        } finally {
            app.kitchenDevTicket = null
        }
    }

    @Test fun kitchenDeniesMissingTicketAndDoesNotCreateSql16Root() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEnvironment(context)
        val app = context.applicationContext as FaroV5V2CoreDevApplication
        assertNull(app.kitchenDevTicket)
        val before = kitchenRoots(context)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            openKitchen(scenario)
            waitForText("Cocina DEV no disponible. Falta una copia SQL16 validada.")
            compose.onNodeWithText("Recetas").assertDoesNotExist()
            assertEquals(before, kitchenRoots(context))
        }
    }

    @Test fun recipeAndMenuEditsRequireThreeGesturesAndBackgroundRevokesApprovedDraft() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEnvironment(context)
        val app = context.applicationContext as FaroV5V2CoreDevApplication
        val ticket = S4W05KitchenAndroidFixture.prepare(context)
        app.kitchenDevTicket = ticket
        app.kitchenOperatorHandoff = FaroV5KitchenDevOperatorHandoff(ticket, ConversationId("kitchen-dev-chat"))
        try {
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                openKitchen(scenario)
                waitForText("Nueva receta")
                tap("Nueva receta")
                fill("Nombre de la receta", "Sopa DEV")
                fill("Porciones", "4")
                fill("Ingredientes y cantidades", "papa; 1,5; kg")
                tap("Revisar receta")
                waitForText("Aprobar cambio")
                assertReality(ticket, 1, 1)
                tap("Aprobar cambio")
                waitForText("Confirmar cambio DEV")
                assertReality(ticket, 1, 1)
                tap("Confirmar cambio DEV")
                waitForReceipt(ticket, 2, 1)

                tap("Elegir receta")
                tap("Editar Sopa DEV")
                fill("Nombre de la receta", "Sopa editada")
                fill("Porciones", "6")
                tap("Revisar receta")
                approveAndConfirm()
                waitForReceipt(ticket, 3, 1)

                tap("Elegir receta")
                tap("Planificar Sopa editada")
                val day = LocalDate.now().plusDays(1)
                fill("Fecha: AAAA-MM-DD", day.toString())
                fill("Porciones", "4")
                tap("Revisar menú")
                approveAndConfirm()
                waitForReceipt(ticket, 3, 2)
                assertEquals(ar.com.faro.v5.store.reality.KitchenMealChange.PLAN,
                    readRows(ticket).meals.single { it.day == day.toEpochDay() && it.servings == 4 }.type)

                tap("Elegir menú")
                tap("Cancelar Sopa editada · " + day + " · 4 porciones")
                approveAndConfirm()
                waitForReceipt(ticket, 3, 3)
                assertTrue(readRows(ticket).meals.any { it.type == ar.com.faro.v5.store.reality.KitchenMealChange.CANCEL })

                tap("Elegir receta")
                tap("Eliminar Sopa editada")
                approveAndConfirm()
                waitForReceipt(ticket, 4, 3)
                assertTrue(readRows(ticket).recipes.any { it.type == ar.com.faro.v5.store.reality.KitchenRecipeChange.DELETE })

                tap("Nueva receta")
                fill("Nombre de la receta", "No debe persistir")
                fill("Porciones", "1")
                fill("Ingredientes y cantidades", "arroz; 1; u")
                tap("Revisar receta")
                waitForText("Aprobar cambio")
                tap("Aprobar cambio")
                waitForText("Confirmar cambio DEV")
                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                waitForText("Cocina no disponible. Falta autorización de lectura.")
                compose.onNodeWithText("Confirmar cambio DEV").assertDoesNotExist()
                assertReality(ticket, 4, 3)
            }
        } finally {
            app.kitchenOperatorHandoff = null
            app.kitchenDevTicket = null
        }
    }

    private fun approveAndConfirm() {
        waitForText("Aprobar cambio")
        tap("Aprobar cambio")
        waitForText("Confirmar cambio DEV")
        tap("Confirmar cambio DEV")
    }

    private fun tap(label: String) {
        compose.onNodeWithTag("kitchen:list").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }

    private fun fill(label: String, value: String) {
        compose.onNodeWithTag("kitchen:list").performScrollToNode(hasText(label))
        compose.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(value)
    }

    private fun readRows(ticket: FaroV5KitchenDevTicket): ar.com.faro.v5.store.reality.Household16KitchenBackupRows {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            ticket.root, SingleProcessMaterialWriteGate(), { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(context),
        ).use { owner ->
            owner.withPinnedKitchenPlanningReadDevOnly(ticket.operation, ticket.pointer, ticket.seal, ticket.pin, { true }) {
                it.kitchen
            }
        }
    }

    private fun assertReality(ticket: FaroV5KitchenDevTicket, recipes: Int, menus: Int) {
        val rows = readRows(ticket)
        assertEquals(recipes, rows.recipes.size)
        assertEquals(menus, rows.meals.size)
        assertTrue(rows.preparations.isEmpty() && rows.consumptionLinks.isEmpty() && rows.preparedFood.isEmpty())
        assertEquals(recipes + menus, (rows.recipes.map { it.transactionRef } + rows.meals.map { it.transactionRef }).toSet().size)
    }

    private fun waitForReceipt(ticket: FaroV5KitchenDevTicket, recipes: Int, menus: Int) {
        compose.waitUntil(25_000) {
            compose.onAllNodes(hasText("Confirmado. Recibo:", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val count = "Recibos confirmados: " + (recipes + menus)
        compose.waitUntil(25_000) {
            runCatching { compose.onNodeWithTag("kitchen:list").performScrollToNode(hasText(count)) }.isSuccess
        }
        assertReality(ticket, recipes, menus)
    }

    private fun kitchenRoots(context: Context): List<String> =
        Files.list(context.noBackupFilesDir.toPath()).use { files ->
            files.map { it.fileName.toString() }.filter { it.startsWith("faro-p2-sql16-") }.sorted().iterator().asSequence().toList()
        }

    private fun assertEnvironment(context: Context) {
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertEquals(2f, context.resources.configuration.fontScale, 0.01f)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        assertFalse(context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().contains("android.permission.INTERNET"))
    }

    private fun openKitchen(scenario: ActivityScenario<FaroV5V2CoreDevActivity>) {
        scenario.onActivity { activity ->
            checkNotNull(findStockEntry(activity.window.decorView)).performClick()
        }
        compose.onNodeWithText("Ver Cocina").performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(25_000) {
            compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun show(text: String) {
        compose.onNode(hasScrollAction() and hasAnyDescendant(
            hasText("Cocina") or hasText("Recetas") or hasText("Menús") or hasText("Faltantes estimados") or
                hasText("Preparaciones e historial") or hasText("Arroz de prueba"),
        )).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun findStockEntry(view: View): Button? {
        if (view is Button && view.text == "Leer stock en SmartCompra (DEV)") return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findStockEntry(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
}

/** Provision isolated test assets; all Kitchen receipts are produced on-device by the native host. */
internal object S4W05KitchenAndroidFixture {
    fun prepare(context: Context, withLots: Boolean = false): FaroV5KitchenDevTicket {
        val name = if (withLots) "faro-kitchen-prep-fixture" else "faro-kitchen-fixture"
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val manifest = Properties().apply { assets.open("$name.properties").use { load(it) } }
        val principal = FaroV5W05StockPanelPolicy.principal(context.packageName, context.applicationInfo.uid)
        if (withLots) check(manifest.getProperty("principal") == principal)
        val operation = MaintenanceOperationId(checkNotNull(manifest.getProperty("operation")))
        val seal = checkNotNull(manifest.getProperty("seal"))
        val expectedZip = checkNotNull(manifest.getProperty("bundle"))
        val raw = assets.open("$name.zip").use { it.readNBytes(16 * 1024 * 1024 + 1) }
        check(raw.size <= 16 * 1024 * 1024)
        check(MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) } == expectedZip)
        val root = Files.createTempDirectory(context.noBackupFilesDir.toPath().toRealPath(), "faro-p2-sql16-")
        expandPrivateImage(root, ZipInputStream(raw.inputStream()))
        val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(context)
        val image = Sql16DevBootstrapImage.Result(root, seal)
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root, SingleProcessMaterialWriteGate(), { true }, transport,
        ).use { owner ->
            val pointer = owner.executeBootstrapCutoverDevOnly(image, operation).selected
            owner.reserveBootstrapMaterialFenceDevOnly(image, operation, pointer)
            val pin = owner.materialTargetPinDevOnly(image, operation, pointer)
            val chat = ConversationId("kitchen-dev-chat")
            val recipeId = HouseholdRecipeId(if (withLots) "recipes:rice-beans" else "recipes:rice")
            val title = if (withLots) "Arroz con porotos DEV" else "Arroz de prueba"
            val baseServings = if (withLots) 2 else 4
            val rice = HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("rice"),
                HouseholdNeedQuantity(if (withLots) 2000L else 1000L, HouseholdNeedUnit.UNIT),
                if (withLots) HouseholdRecipeSourceRef("rice-lot") else null)
            val lines = if (!withLots) listOf(rice) else listOf(rice,
                HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("beans"),
                    HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT), HouseholdRecipeSourceRef("beans-lot")))
            val actor = Sql16DevRecipeActor(principal, 1L, { 1L }, { true }, { it == recipeId }, { _, _ -> true })
            owner.withPinnedRecipeSaveDevOnly(image, operation, pointer, pin, actor) { host ->
                fun committed(draft: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot?) {
                    val approved = runBlocking { host.approve(checkNotNull(draft).context()) }
                    check(host.apply(checkNotNull(approved).context()) is ReviewedConversationApplyResult.Committed)
                }
                committed(runBlocking {
                    host.submit(chat, "ui-fixture-recipe", HouseholdRecipe(recipeId, title, baseServings, lines, 0L))
                })
                committed(runBlocking {
                    host.submitLifecycle(chat, "ui-fixture-menu", HouseholdKitchenLifecycleChange(
                        HouseholdKitchenLifecycleAction.PLAN_MEAL, "ui-test-menu", 0L, recipeId, 1L,
                        LocalDate.now().plusDays(1).toEpochDay(), if (withLots) 2 else 8,
                    ))
                })
            }
            FaroV5KitchenDevTicket(root, operation, pointer, seal, pin, principal)
        }
    }

    private fun expandPrivateImage(root: Path, source: ZipInputStream) = source.use { zip ->
        var total = 0
        var entries = 0
        val seen = mutableSetOf<Path>()
        while (true) {
            val entry = zip.nextEntry ?: break
            check(++entries <= 200)
            val parts = entry.name.removeSuffix("/").split("/")
            check(parts.size <= 8 && parts.all { it.matches(Regex("[a-zA-Z0-9._-]{1,140}")) && it !in setOf(".", "..") })
            val path = parts.fold(root) { parent, piece -> parent.resolve(piece) }
            check(path.startsWith(root) && path != root && seen.add(path))
            if (entry.isDirectory) {
                Files.createDirectory(path)
            } else {
                Files.newOutputStream(path, CREATE_NEW, WRITE).use { out ->
                    val block = ByteArray(8192)
                    while (true) {
                        val n = zip.read(block)
                        if (n < 0) break
                        total += n
                        check(total <= 32 * 1024 * 1024)
                        out.write(block, 0, n)
                    }
                }
            }
            zip.closeEntry()
        }
        check(entries > 20)
    }

}
