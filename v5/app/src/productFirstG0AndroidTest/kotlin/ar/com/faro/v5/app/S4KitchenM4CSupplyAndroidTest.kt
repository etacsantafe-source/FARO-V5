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
class S4KitchenM4CSupplyAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val root get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, "faro-m4b-kitchen-enrollment-v1.receipt")
    private val verified = "Recetas y jornadas DEV · Datos sintéticos"
    private val readVerified = "Lectura DEV verificada · Datos sintéticos"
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
            android.util.Log.e("FaroM4CSupplyDev", "Native focus barrier $stage: $status", failure)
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
        assertEquals(0, count(text(readVerified)))
        assertEquals(0, count(text("1 renglón con faltante")))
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
        val file = File(ctx.filesDir, "cocina-m4c-supply").apply { mkdirs() }.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
    private data class Observed(val stock: Map<String, List<String>>, val receipts: Long, val meals: Long)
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
        val scratch = java.nio.file.Files.createTempDirectory(ctx.cacheDir.toPath(), "m4c-supply-observer-")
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
                fun allRows(table: String) = it.rawQuery("SELECT * FROM $table", null).use { c ->
                    buildList { while (c.moveToNext()) add((0 until c.columnCount).joinToString("|") { i ->
                        if (c.isNull(i)) "<null>" else c.getString(i)
                    }) }.sorted()
                }
                fun countRows(table: String) = it.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                    check(c.moveToFirst()); c.getLong(0)
                }
                val stock = listOf("household_confirmed_purchase", "household_stock_receipt",
                    "household_stock_consumption_event", "household_kitchen_prepared_food_event")
                    .associateWith(::allRows)
                Observed(stock, countRows("execution_receipt"), countRows("household_kitchen_meal_event"))
            }
            assertEquals("Observer changed source Reality bytes", before, signature())
            return rows
        } finally {
            check(scratch.toFile().deleteRecursively()) { "Temporary test observer cleanup failed" }
        }
    }


    private fun consultRead() {
        awaitForeground("before-read")
        click("cocina-read"); expect(text(readVerified))
    }
    private fun showSupply() {
        click("cocina-supply-link")
        expect(hasTestTag("cocina-detail"))
    }
    private fun shortage() {
        expect(text("1 renglón con faltante"))
        showSupply()
        expect(text("Porotos", true))
        expect(text("Necesario: 6 unid. · Disponible: 3 unid. · Faltan ahora: 3 unid.", true))
        expect(text("Pendiente de recepción: 2 unid. · Si se recibe: faltan 1 unid.", true))
        rule.onNode(text("Pendiente de recepción: 2 unid. · Si se recibe: faltan 1 unid.", true)).performScrollTo().assertIsDisplayed()
        expect(text("La recepción pendiente no es stock disponible."))
        assertEquals(0, count(text("Arroz", true)))
        assertEquals(0, count(text("Ingrediente-ajeno", true)))
    }
    private fun closeDetail() {
        click("cocina-close-detail")
        assertEquals(0, count(hasTestTag("cocina-detail")))
    }

    @Test fun s00AbsentSourceOrReadOnlyNeverAdmitsMenu() {
        openKitchen(); click("cocina-tab-0")
        assertEquals(0, count(hasTestTag("cocina-menu-open")))
        assertFalse(root.exists()); assertFalse(receipt.exists())
        if (InstrumentationRegistry.getArguments().getString("expectedReadAsset") == "true") {
            consultRead(); shortage()
        } else {
            assertEquals(0, count(hasTestTag("cocina-read")))
            assertFalse(File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT).exists())
            showSupply()
            expect(text("Sin fuente conectada"))
            assertEquals(0, count(text("Faltan ahora:", true)))
        }
        capture("supply-negative")
        assertFalse(root.exists())
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission("android.permission.INTERNET"))
    }

    @Test fun s01ReadSupplyUsesVerifiedCutAndRevokesOnNavigationAndRecreation() {
        val expected = requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
        try {
            awaitForeground("initial")
            expect(hasTestTag("d14-navigation"))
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
                awaitForeground("theme-$theme")
                rule.activityRule.scenario.recreate()
                awaitForeground("theme-$theme-recreated")
                rule.activityRule.scenario.onActivity {
                    assertEquals(expected, it.resources.configuration.fontScale, 0.01f)
                    assertEquals(if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO,
                        it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                }
                try {
                    expect(hasTestTag("d14-navigation"))
                } catch (failure: Throwable) {
                    runCatching { capture("failure-navigation-$theme") }
                    android.util.Log.e("FaroM4CSupplyDev", "Navigation absent after theme $theme", failure)
                    throw failure
                }
                openKitchen(); click("cocina-tab-0"); consultRead(); shortage()
                capture("supply-$theme")
                click("d14-nav-CHAT"); openKitchen(); hidden()
                assertEquals(0, count(hasTestTag("cocina-detail")))
                assertEquals(0, count(text("Faltan ahora:", true)))
            }
            consultRead(); shortage()
            rule.activityRule.scenario.recreate()
            awaitForeground("recreation")
            openKitchen(); hidden()
            assertEquals(0, count(hasTestTag("cocina-detail")))
        } finally { shell("cmd uimode night no") }
    }

    @Test fun s02MenuCancellationRefreshesOnlyAfterCanonicalReceipt() {
        openKitchen(); click("cocina-tab-0"); read()
        expect(hasTestTag("cocina-menu-cancel-1"))
        val before = realityRows()
        shortage(); capture("supply-before"); closeDetail()
        click("cocina-menu-cancel-1"); expect(hasTestTag("cocina-menu-draft"))
        assertEquals(before, realityRows())
        shortage(); closeDetail()
        click("cocina-menu-approve"); expect(hasTestTag("cocina-menu-confirm"))
        assertEquals(before, realityRows())
        shortage(); capture("supply-approved"); closeDetail()
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true))
        val after = realityRows()
        assertEquals(before.stock, after.stock)
        assertEquals(before.receipts + 1, after.receipts)
        assertEquals(before.meals + 1, after.meals)
        expect(text("Sin faltantes cuantitativos"))
        showSupply(); expect(text("Sin faltantes cuantitativos", true))
        assertEquals(0, count(text("Faltan ahora:", true)))
        capture("supply-after")
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission("android.permission.INTERNET"))
    }
}
