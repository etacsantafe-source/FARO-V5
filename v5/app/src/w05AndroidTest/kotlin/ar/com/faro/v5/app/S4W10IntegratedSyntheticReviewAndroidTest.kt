package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.store.reality.RealityMaintenanceInspection
import ar.com.faro.v5.store.reality.RealityStore
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
open class S4W10IntegratedSyntheticReviewAndroidTest {
    protected open val expectedApplicationId = "ar.com.faro.alpha.v2coredev"
    protected open fun verifyDeliveredApk(app: Context) = Unit

    @get:Rule val rule = createAndroidComposeRule<FaroV5V2CoreDevActivity>()

    @Test fun fourIndependentSyntheticReceiptsSurviveOfflineNavigationAndRotation() {
        lateinit var app: Context
        rule.activityRule.scenario.onActivity {
            app = it.applicationContext
            assertEquals(expectedApplicationId, app.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertTrue(it.resources.configuration.fontScale >= 1.9f)
            assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission("android.permission.INTERNET"))
            assertEquals(1, Settings.Global.getInt(it.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0))
        }
        // Digest I/O stays off Android's main thread.
        verifyDeliveredApk(app)
        tap("Preparar o verificar copia SQL16 sintética")
        waitNative("Copia SQL16 sintética verificada. Sin permisos de lectura.")
        tap("Preparar o verificar copia sintética de Review")
        waitNative("Copia de Review verificada. No concede permisos de owners.")
        val w09 = checkNotNull(FaroV5W09Sql16SyntheticSetup.existing(app))
        val w10 = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        assertNotEquals(w09.root, w10.root)
        assertNotEquals(w09.expected.operation, w10.expected.operation)
        assertNotEquals(w09.expected.pointer.generationId, w10.expected.pointer.generationId)
        assertNotEquals(w09.pin, w10.pin)
        val original = readOnlyMaterial(w09)
        val baseline = inspection(app, w10)

        tap("Abrir Chat local de desarrollo")
        val receipts = linkedMapOf<Flow, String>()
        val cases = listOf(recipe, objective, matter, finance)
        cases.forEachIndexed { index, case ->
            section(case.destination)
            waitNative(case.admit, button = true)
            assertMissing(case.apply)
            cases.forEach { assertMissing(it.receipt, prefix = true) }
            tap(case.admit, accessible = true)
            tap(case.review)
            tap(case.approve)
            waitNative(case.apply, button = true)
            val approved = inspection(app, w10)
            assertEquals(baseline.executionReceiptCount + index, approved.executionReceiptCount)
            assertEquals(baseline.applyAttemptCount + index, approved.applyAttemptCount)
            tap(case.apply, twice = true)
            receipts[case] = waitNative(case.receipt, prefix = true).also {
                assertTrue(it.contains(w10.expected.pointer.generationId.value))
            }
            assertMissing(case.apply)
        }
        assertEquals(4, receipts.values.map { it.substringAfter(": ").substringBefore('\n') }.toSet().size)
        val after = inspection(app, w10)
        assertEquals(baseline.executionReceiptCount + 4, after.executionReceiptCount)
        assertEquals(baseline.applyAttemptCount + 4, after.applyAttemptCount)
        assertEquals(baseline.objectiveCount + 1, after.objectiveCount)
        assertEquals(baseline.matterCount + 1, after.matterCount)
        assertEquals(baseline.financeRevision + 1, after.financeRevision)
        assertEquals(baseline.financeAccountCount, after.financeAccountCount)
        assertEquals(baseline.financeEntryCount, after.financeEntryCount)
        assertEquals(baseline.outboxEffectCount, after.outboxEffectCount)
        val kitchen = kitchenSnapshot(app, w10)
        assertEquals(1, kitchen.kitchen.recipes.size)
        assertTrue(kitchen.stock.consumptions.isEmpty())
        assertTrue(receipts.getValue(recipe).startsWith(recipe.receipt + " " + kitchen.kitchen.recipes.single().transactionRef))

        section("Inicio")
        assertHouseholdPeek(receipts.getValue(recipe), cases)
        drawer()
        press(hasText("Nuevo chat") and hasClickAction() and !hasContentDescription("Crear una conversación nueva"))
        expect(hasText("¿En qué querés trabajar?"))
        assertHouseholdPeek(receipts.getValue(recipe), cases)

        rule.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        rule.waitUntil(40_000) {
            var landscape = false
            rule.activityRule.scenario.onActivity {
                landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            }
            landscape
        }
        rule.activityRule.scenario.recreate()
        reopenShell()
        cases.forEach { case ->
            section(case.destination)
            waitNative(case.admitRead, button = true)
            assertMissing(case.receipt, prefix = true)
            assertMissing(case.apply)
            tap(case.admitRead, accessible = true)
            assertMissing(case.apply)
            tap(case.read)
            assertEquals(receipts.getValue(case), waitNative(case.receipt, prefix = true))
            assertMissing(case.apply)
        }

        assertEquals(after, inspection(app, w10))
        assertEquals(kitchen.kitchen.recipes, kitchenSnapshot(app, w10).kitchen.recipes)
        val stillW09 = checkNotNull(FaroV5W09Sql16SyntheticSetup.existing(app))
        assertEquals(w09.expected.pointer, stillW09.expected.pointer)
        assertEquals(w09.pin, stillW09.pin)
        assertEquals(original, readOnlyMaterial(stillW09))
    }

    private fun assertHouseholdPeek(shown: String, cases: List<Flow>) {
        val peek = hasText("Ver recibo sintético de Cocina") and hasClickAction()
        expect(peek)
        cases.forEach {
            assertMissing(it.receipt, prefix = true)
            assertMissing(it.apply)
        }
        press(peek)
        waitNative("Recibo de Cocina · sólo consulta")
        assertMissing(recipe.receipt, prefix = true)
        tap(recipe.admitRead)
        tap(recipe.read)
        assertEquals(shown, waitNative(recipe.receipt, prefix = true))
        cases.filterNot { it == recipe }.forEach { assertMissing(it.receipt, prefix = true) }
        assertMissing(recipe.apply)
        press(hasText("Cerrar consulta de recibo de Cocina") and hasClickAction())
    }

    private fun readOnlyMaterial(w09: FaroV5W09Sql16SyntheticSetup.Enrolled): Map<String, List<Byte>?> {
        val pointer = checkNotNull(FileActiveGenerationPointer(w09.root).read())
        assertEquals(w09.expected.pointer, pointer)
        val generation = FileStorageGenerationLayout(w09.root).requireStaged(pointer.generationId).directory
        fun digest(name: String): List<Byte>? = generation.resolve(name).let { path ->
            if (!Files.exists(path, NOFOLLOW_LINKS)) null
            else {
                check(Files.isRegularFile(path, NOFOLLOW_LINKS))
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)).toList()
            }
        }
        return buildMap {
            GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
                put(name, checkNotNull(digest(name)))
                put(name + "-wal", digest(name + "-wal"))
            }
        }
    }

    private fun inspection(app: Context, e: FaroV5W10ReviewSyntheticSetup.Enrolled): RealityMaintenanceInspection {
        val gate = SingleProcessMaterialWriteGate()
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, gate, { true },
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use { owner ->
            Sql16DevSyntheticEnrollment.verify(e.root, owner, e.expected, e.pin)
            val selected = FileActiveGenerationPointer(e.root)
            val file = FileStorageGenerationLayout(e.root).requireStaged(e.expected.pointer.generationId)
                .directory.resolve(GenerationStoreFiles.REALITY)
            RealityStore(file.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { selected.read() == e.expected.pointer }).use { it.maintenance.inspect() }
        }
    }

    private fun kitchenSnapshot(app: Context, e: FaroV5W10ReviewSyntheticSetup.Enrolled): RealityHousehold16PlanningSnapshot =
        checkNotNull(FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, SingleProcessMaterialWriteGate(),
            { true }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use {
            it.withPinnedKitchenPlanningReadDevOnly(e.expected.operation, e.expected.pointer, e.expected.seal, e.pin,
                { true }) { snapshot -> snapshot }
        })

    private fun reopenShell() {
        val launch = "Abrir Chat local de desarrollo"
        rule.waitUntil(60_000) { native(launch, button = true) != null || navigationReady() }
        if (native(launch, button = true) != null) tap(launch)
        rule.waitUntil(60_000) { navigationReady() }
    }

    private val drawerButton = hasContentDescription("Abrir menú") and hasClickAction()
    // This heading is outside the scrolling destinations; Inicio can be scrolled away.
    private val drawerHeading = hasText("FARO") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private fun shown(matcher: SemanticsMatcher): Boolean =
        runCatching { rule.onNode(matcher).isDisplayed() }.getOrDefault(false)
    private fun navigationReady() = shown(drawerButton) || shown(drawerHeading)
    private fun drawer() {
        rule.waitUntil(45_000) { navigationReady() }
        if (!shown(drawerHeading)) press(drawerButton)
        // Compact layout opens a modal drawer. Wide landscape exposes the same routes directly.
        rule.waitUntil(45_000) { shown(drawerHeading) }
    }
    private fun section(label: String) {
        drawer()
        val route = hasText(label) and hasClickAction()
        expect(route)
        if (!shown(route)) rule.onNode(route).performScrollTo()
        rule.waitUntil(45_000) { shown(route) }
        rule.onNode(route).performClick()
    }

    private fun count(matcher: SemanticsMatcher): Int =
        runCatching { rule.onAllNodes(matcher).fetchSemanticsNodes().size }.getOrDefault(-1)

    private fun expect(matcher: SemanticsMatcher) = rule.waitUntil(45_000) { count(matcher) == 1 }
    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }

    private fun tap(text: String, accessible: Boolean = false, twice: Boolean = false) {
        waitNative(text, button = true)
        rule.activityRule.scenario.onActivity { activity ->
            val button = views(activity.window.decorView).filterIsInstance<Button>()
                .single { it.isShown && it.isEnabled && it.text.toString() == text }
            if (accessible) {
                val node = button.createAccessibilityNodeInfo()
                assertTrue("Accessibility node is not clickable: " + text, node.isClickable)
                assertTrue("Accessibility node is not enabled: " + text, node.isEnabled)
                val name = node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                    ?: node.text?.toString().orEmpty()
                fun words(value: String) = value.replace(Regex("\\p{Cf}"), "")
                    .replace(Regex("\\s+"), " ").trim()
                assertTrue("Accessibility label for " + text + " was: " + name,
                    words(name).isNotEmpty() && words(name).equals(words(text), ignoreCase = true))
                assertTrue("Target is smaller than 48dp: " + text,
                    button.minimumHeight >= (48 * button.resources.displayMetrics.density).toInt())
            }
            assertTrue(button.performClick())
            if (twice) {
                assertFalse(button.isEnabled)
                button.performClick()
            }
        }
    }

    private fun waitNative(text: String, prefix: Boolean = false, button: Boolean = false): String {
        var result: String? = null
        try {
            rule.waitUntil(60_000) { native(text, prefix, button).also { result = it } != null }
        } catch (failure: RuntimeException) {
            var inventory = ""
            rule.activityRule.scenario.onActivity { activity ->
                val screen = activity.resources.configuration
                val labels = views(activity.window.decorView).filterIsInstance<TextView>().take(32)
                    .joinToString(" | ") { view ->
                        view.text.toString().take(96) + " [shown=" + view.isShown + ", enabled=" + view.isEnabled + "]"
                    }
                inventory = "orientation=" + screen.orientation + " widthDp=" + screen.screenWidthDp + " " + labels
            }
            throw AssertionError("Expected native control: " + text + "; button=" + button + "; " + inventory, failure)
        }
        return checkNotNull(result)
    }

    private fun assertMissing(text: String, prefix: Boolean = false) = assertNull(native(text, prefix))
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
        if (view is ViewGroup) for (index in 0 until view.childCount) yieldAll(views(view.getChildAt(index)))
    }

    private data class Flow(val destination: String, val admit: String, val review: String, val approve: String,
        val apply: String, val admitRead: String, val read: String, val receipt: String)
    private val recipe = Flow("SmartCompra", "Autorizar guardado de receta sintética", "Revisar receta sintética",
        "Aprobar receta sintética", "Aplicar receta sintética", "Autorizar consulta del recibo sintético",
        "Consultar recibo de receta sintética", "Recibo verificado:")
    private val objective = Flow("Objetivos", "Autorizar alta de objetivo sintético", "Revisar objetivo sintético",
        "Aprobar objetivo sintético", "Aplicar objetivo sintético", "Autorizar consulta del recibo de Objetivos",
        "Consultar recibo de Objetivos", "Recibo de Objetivos verificado:")
    private val matter = Flow("Asuntos", "Autorizar alta de asunto sintético", "Revisar asunto sintético",
        "Aprobar asunto sintético", "Aplicar asunto sintético", "Autorizar consulta del recibo de Asuntos",
        "Consultar recibo de Asuntos", "Recibo de Asuntos verificado:")
    private val finance = Flow("Finanzas", "Autorizar límite de presupuesto sintético", "Revisar límite sintético",
        "Aprobar límite sintético", "Aplicar límite sintético", "Autorizar consulta del recibo de Finanzas",
        "Consultar recibo de Finanzas", "Recibo de Finanzas verificado:")
}
