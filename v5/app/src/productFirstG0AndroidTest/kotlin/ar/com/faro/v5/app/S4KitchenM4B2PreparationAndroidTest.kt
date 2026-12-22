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
class S4KitchenM4B2PreparationAndroidTest {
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
            android.util.Log.e("FaroM4B2KitchenDev", "Native focus barrier $stage: $status", failure)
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
        val file = File(ctx.filesDir, "cocina-m4b2").apply { mkdirs() }.resolve("$name.png")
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

    private fun realityRows(): List<String> {
        val generation = ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_GENERATION
        val file = root.walkTopDown().single { it.isFile && it.name == "reality.db" &&
            generation in it.relativeTo(root).invariantSeparatorsPath.split('/') }
        val db = android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
        return db.use {
            it.rawQuery("SELECT event_type, source_ref, quantity_thousandths FROM household_stock_consumption_event ORDER BY revision", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0) + ":" + c.getString(1) + ":" + c.getLong(2)) }
            }
        }
    }

    @Test fun p01PrepareTwoLotsThenUndoIndependentReceipt() {
        openKitchen(); read(); editorReady()
        val before = realityRows()
        openChoice(0)
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before, realityRows())
        click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
        assertEquals(before, realityRows())
        inspect("cocina-menu-draft"); capture("prep-review")
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true)); editorReady()
        assertEquals(before.size + 2, realityRows().size)
        assertEquals(setOf("CONSUME:m4b-rice-lot:1000", "CONSUME:m4b-beans-lot:2000"), realityRows().drop(before.size).toSet())
        inspect("cocina-prep-history-0"); capture("prep-committed")
        click("cocina-prep-undo-0")
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before.size + 2, realityRows().size)
        click("cocina-menu-approve")
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true)); editorReady()
        assertEquals(before.size + 4, realityRows().size)
        assertEquals(setOf("CONSUME_UNDO:m4b-rice-lot:1000", "CONSUME_UNDO:m4b-beans-lot:2000"),
            realityRows().drop(before.size + 2).toSet())
        assertEquals(0, count(hasTestTag("cocina-prep-undo-0")))
        inspect("cocina-prep-history-0"); capture("prep-undone")
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-menu-confirmation-v1.ref").exists())
    }

    @Test fun p02InsufficientLotDoesNotCreateReviewOrConsume() {
        openKitchen(); read(); editorReady()
        val before = realityRows()
        openChoice(1)
        expect(text("Preparación rechazada", true))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before, realityRows())
        capture("prep-short")
    }

    @Test fun p03RecreationRevokesApprovedPreparationAndThemes() {
        openKitchen(); read(); editorReady()
        val before = realityRows()
        openChoice(0); click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
        rule.activityRule.scenario.recreate()
        openKitchen()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        read(); editorReady()
        assertEquals(before, realityRows())
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-menu-confirmation-v1.ref").exists())
        val expected = InstrumentationRegistry.getArguments().getString("expectedFont")!!.toFloat()
        rule.activityRule.scenario.onActivity { assertEquals(expected, it.resources.configuration.fontScale, 0.01f) }
        for (theme in listOf("dark", "light")) {
            shell("cmd uimode night " + if (theme == "dark") "yes" else "no")
            rule.waitUntil(30_000) {
                var matches = false
                rule.activityRule.scenario.onActivity {
                    matches = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        if (theme == "dark") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                matches
            }
            openKitchen()
            if (count(hasTestTag("cocina-menu-close")) == 0) read()
            editorReady()
            click("cocina-prep-select-0")
            inspect("cocina-prep-lot-0-0"); capture("prep-lots-$theme")
            click("cocina-menu-close")
        }
    }
}
