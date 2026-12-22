package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4KitchenM4B2PreparedFoodAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val root get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, "faro-m4b-kitchen-enrollment-v1.receipt")
    private val verified = "Recetas y jornadas DEV · Datos sintéticos"
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(45_000) { count(m) > 0 }
    private fun text(value: String, partial: Boolean = false) = hasText(value, substring = partial)
    private fun tagged(tag: String): SemanticsNodeInteraction {
        expect(hasTestTag(tag)); return rule.onNodeWithTag(tag)
    }
    private fun click(tag: String) { val node = tagged(tag); runCatching { node.performScrollTo() }; node.performClick(); rule.waitForIdle() }
    private fun inspect(tag: String) { tagged(tag).performScrollTo().assertIsDisplayed() }
    // Compose semantics can be present before Android gives the Activity its real native focus.
    // Do not issue any authorized gesture while the window is obscured or still being recreated.
    private fun awaitForeground(stage: String) {
        var status = "not sampled"
        try {
            rule.waitUntil(12_000) {
                var ready = false
                rule.activityRule.scenario.onActivity { activity ->
                    val life = activity.lifecycle.currentState
                    val focus = activity.hasWindowFocus()
                    ready = life.isAtLeast(Lifecycle.State.RESUMED) && focus
                    status = "lifecycle=$life focus=$focus uiMode=${activity.resources.configuration.uiMode}"
                }
                ready
            }
            rule.waitForIdle()
            rule.activityRule.scenario.onActivity { activity ->
                assertTrue("$stage: $status", activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    activity.hasWindowFocus())
            }
        } catch (failure: Throwable) {
            runCatching { capture("failure-focus-$stage") }
            android.util.Log.e("FaroM4B2FoodDev", "Native focus barrier $stage: $status", failure)
            throw AssertionError("Native focus barrier $stage: $status", failure)
        }
    }
    private fun openKitchen() {
        expect(hasTestTag("d14-navigation"))
        awaitForeground("before-navigation")
        if (count(hasTestTag("cocina-m3")) > 0) return
        click("d14-nav-MORE")
        val target = hasText("Cocina") and hasClickAction()
        expect(target)
        rule.onNode(target).performScrollTo().performClick()
        expect(hasTestTag("cocina-m3"))
        awaitForeground("kitchen-destination")
    }
    private fun read() {
        awaitForeground("before-read")
        click("cocina-menu-open")
        expect(text(verified))
    }
    private fun hidden() {
        expect(hasTestTag("cocina-source"))
        assertEquals(0, count(text(verified)))
        assertEquals(0, count(text("Guiso de arroz y porotos", true)))
    }
    private fun dbHashes(): Map<String, String> = root.walkTopDown().filter { it.isFile && it.name.endsWith(".db") }
        .associate { it.relativeTo(root).path to MessageDigest.getInstance("SHA-256")
            .digest(it.readBytes()).joinToString("") { byte -> "%02x".format(byte) } }
    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { fd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
        }
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        val file = File(ctx.filesDir, "cocina-m4b2-food").apply { mkdirs() }.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
    private fun editorReady() = expect(hasTestTag("cocina-menu-create"))
    private fun openChoice(i: Int) {
        click("cocina-prep-select-$i")
        click("cocina-prep-lot-0-0")
        click("cocina-prep-lot-1-0")
        click("cocina-prep-review")
    }

    private data class Observed(val stock: List<String>, val food: List<String>)
    private fun realityRows(): Observed {
        // The active MENU generation lives at generation-<SHA256 UTF-8 ID>,
        // not at a directory named by its logical ID. Match the sealed fixture contract.
        val generation = ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_GENERATION
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(generation.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        val selected = root.toPath().toRealPath().resolve("generations").resolve("generation-$hash")
        val source = selected.resolve("reality.db")
        val wal = selected.resolve("reality.db-wal")
        val journal = selected.resolve("reality.db-journal")
        val nofollow = java.nio.file.LinkOption.NOFOLLOW_LINKS
        assertTrue("Authenticated MENU receipt required", java.nio.file.Files.isRegularFile(receipt.toPath(), nofollow))
        assertTrue("Expected selected MENU Reality DB missing", java.nio.file.Files.isRegularFile(source, nofollow))
        assertEquals(selected, selected.toRealPath())
        assertEquals(source, source.toRealPath())
        assertTrue("Unexpected rollback journal", java.nio.file.Files.notExists(journal, nofollow))
        fun signature(): Map<String, Pair<Long, String>> = listOf(source, wal).mapNotNull { path ->
            if (path == wal && java.nio.file.Files.notExists(path, nofollow)) return@mapNotNull null
            assertTrue("Reality snapshot source is not a regular file", java.nio.file.Files.isRegularFile(path, nofollow))
            val digest = MessageDigest.getInstance("SHA-256")
            java.nio.file.Files.newInputStream(path, nofollow).use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            path.fileName.toString() to (java.nio.file.Files.size(path) to
                digest.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') })
        }.toMap()
        val before = signature()
        val scratch = java.nio.file.Files.createTempDirectory(ctx.cacheDir.toPath(), "m4b2-food-observer-")
        try {
            for ((name, expected) in before) {
                val copy = scratch.resolve(name)
                java.nio.file.Files.copy(selected.resolve(name), copy)
                assertEquals(expected.first, java.nio.file.Files.size(copy))
                val copiedHash = MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(copy))
                    .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
                assertEquals(expected.second, copiedHash)
            }
            assertEquals("Selected Reality changed while copying", before, signature())
            // Opening SQLite may create its own sidecars. Read only the private temporary copy,
            // including a WAL when present, never open or create sidecars in the authenticated root.
            val db = android.database.sqlite.SQLiteDatabase.openDatabase(scratch.resolve("reality.db").toString(), null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
            val rows = db.use {
                val stock = it.rawQuery("SELECT event_type, source_ref, quantity_thousandths FROM household_stock_consumption_event ORDER BY revision", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0) + ":" + c.getString(1) + ":" + c.getLong(2)) }
                }
                val food = it.rawQuery("SELECT event_type, quantity_thousandths, unit, revision, transaction_ref FROM household_kitchen_prepared_food_event ORDER BY preparation_event_ref, revision", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0) + ":" + c.getLong(1) + ":" + c.getString(2) + ":" + c.getLong(3) + ":" + c.getString(4)) }
                }
                Observed(stock, food)
            }
            assertEquals("Observer changed source Reality bytes", before, signature())
            return rows
        } finally {
            check(scratch.toFile().deleteRecursively()) { "Temporary test observer cleanup failed" }
        }
    }

    private fun finishReview(before: Observed) {
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(before, realityRows())
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
        assertEquals(before, realityRows())
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true))
    }

    private fun amount(qty: String) {
        val field = tagged("cocina-food-amount")
        field.performScrollTo().performTextInput(qty)
        rule.activityRule.scenario.onActivity { a ->
            a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0)
        }
        awaitForeground("after-amount")
    }

    private fun measure(qty: String) {
        click("cocina-food-measure-0")
        click("cocina-food-unit-GRAM")
        amount(qty); click("cocina-food-review")
    }
    private fun use(qty: String) {
        click("cocina-food-use-0")
        amount(qty); click("cocina-food-review")
    }

    @Test fun f00NoMenuAssetCannotAdmitPreparedFood() {
        openKitchen(); click("cocina-tab-2")
        assertEquals(0, count(hasTestTag("cocina-menu-open")))
        assertEquals(0, count(hasTestTag("cocina-food-editor")))
        assertFalse(root.exists()); assertFalse(receipt.exists())
        if (InstrumentationRegistry.getArguments().getString("expectedReadAsset") == "true") {
            click("cocina-read"); expect(text("Lectura DEV verificada · Datos sintéticos"))
            assertEquals(0, count(hasTestTag("cocina-menu-open")))
            assertEquals(0, count(hasTestTag("cocina-food-editor")))
            assertFalse(root.exists())
        }
        capture("food-missing")
    }

    @Test fun f01MeasureUndoRemeasureUseAndUndoWithoutSecondIngredientDebit() {
        openKitchen(); read(); editorReady()
        val before = realityRows()
        openChoice(0); finishReview(before)
        val prep = realityRows()
        assertEquals(2, prep.stock.size - before.stock.size)
        assertTrue(prep.food.isEmpty())
        click("cocina-tab-2")
        expect(hasTestTag("cocina-food-measure-0"))
        inspect("cocina-food-balance-0"); expect(text("Sin medición vigente"))
        measure("1,5")
        capture("food-review")
        finishReview(prep)
        val measured = realityRows()
        assertEquals(prep.stock, measured.stock)
        assertTrue(measured.food.single().startsWith("CONFIRM_LEFTOVER:1500:GRAM:1:"))
        expect(text("1,5 g")); inspect("cocina-food-balance-0"); capture("food-measured")
        click("cocina-food-undo-0"); finishReview(measured)
        val undone = realityRows()
        assertEquals(prep.stock, undone.stock)
        assertTrue(undone.food.last().startsWith("UNDO:1500:GRAM:2:"))
        expect(text("Sin medición vigente"))
        // Start a fresh explicit profile after the first set of gestures; do not extend an old grant.
        click("cocina-menu-close"); read()
        expect(hasTestTag("cocina-food-measure-0"))
        measure("1,5"); finishReview(undone)
        val again = realityRows()
        assertTrue(again.food.last().startsWith("CONFIRM_LEFTOVER:1500:GRAM:3:"))
        use("0,6"); finishReview(again)
        val used = realityRows()
        assertEquals(prep.stock, used.stock)
        assertTrue(used.food.last().startsWith("USE:600:GRAM:4:"))
        expect(text("0,9 g")); inspect("cocina-food-balance-0"); capture("food-used")
        click("cocina-food-undo-0"); finishReview(used)
        val restored = realityRows()
        assertEquals(prep.stock, restored.stock)
        assertTrue(restored.food.last().startsWith("UNDO:600:GRAM:5:"))
        expect(text("1,5 g")); inspect("cocina-food-balance-0"); capture("food-restored")
        click("cocina-tab-1"); expect(text("Preparación con historial de sobrantes", true))
        assertEquals(0, count(hasTestTag("cocina-prep-undo-0")))
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission("android.permission.INTERNET"))
    }

    @Test fun f02ExcessAndRevokedReviewNeverConsumePreparedFood() {
        openKitchen(); click("cocina-tab-0"); read(); click("cocina-tab-2")
        expect(hasTestTag("cocina-food-use-0"))
        val before = realityRows()
        use("1,501")
        expect(text("No se verificó la operación.", true))
        assertEquals(before, realityRows())
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        use("0,5"); expect(hasTestTag("cocina-menu-draft"))
        click("cocina-menu-approve"); expect(hasTestTag("cocina-menu-confirm"))
        rule.activityRule.scenario.recreate()
        openKitchen(); hidden()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before, realityRows())
        capture("food-revoked")
    }

    @Test fun f03MeasuredInventoryThemesAndScale() {
        val expected = requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
        try {
            for ((mode, theme) in listOf("yes" to "dark", "no" to "light")) {
                shell("cmd uimode night $mode")
                rule.waitUntil(45_000) {
                    var ok = false
                    rule.activityRule.scenario.onActivity {
                        ok = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                            (if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                        assertEquals(expected, it.resources.configuration.fontScale, 0.01f)
                    }
                    ok
                }
                openKitchen(); click("cocina-tab-0"); read(); click("cocina-tab-2")
                inspect("cocina-food-balance-0"); expect(text("1,5 g"))
                capture("food-$theme")
                click("d14-nav-CHAT")
            }
        } finally { shell("cmd uimode night no") }
    }
}
