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
class S4KitchenM4BRecipeMenuAndroidTest {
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
            android.util.Log.e("FaroM4BKitchenDev", "Native focus barrier $stage: $status", failure)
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
        val file = File(ctx.filesDir, "cocina-m4b").apply { mkdirs() }.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
    private fun fill(tag: String, value: String) {
        tagged(tag).performScrollTo().performTextReplacement(value)
        rule.waitForIdle()
    }
    private fun editorReady() = expect(hasTestTag("cocina-menu-create"))
    private fun reviewAndCommit() {
        click("cocina-menu-review")
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true))
        editorReady()
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-menu-confirmation-v1.ref").exists())
    }
    private fun commitSelection() {
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        click("cocina-menu-approve")
        click("cocina-menu-confirm")
        expect(text("Confirmado · Recibo:", true))
        editorReady()
    }

    @Test fun b00MissingMenuAssetPreservesReadOnly() {
        openKitchen(); hidden()
        assertEquals(0, count(hasTestTag("cocina-menu-open")))
        assertFalse(root.exists()); assertFalse(receipt.exists())
        capture("missing-menu")
    }

    @Test fun b01FiveOperationsReviewApproveConfirmAndRefresh() {
        openKitchen(); read(); editorReady()
        assertTrue(root.isDirectory); assertTrue(receipt.isFile)
        assertEquals(0, count(text("Receta ajena", true)))
        assertFalse(File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT).exists())
        val before = dbHashes()
        click("cocina-menu-create")
        fill("cocina-menu-title", "AAA Receta nueva")
        fill("cocina-menu-servings", "2")
        fill("cocina-menu-ingredients", "arroz; 1; u")
        click("cocina-menu-review")
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        // Workspace draft may change, but Reality must not change until Confirm.
        assertEquals(before.filterKeys { it.endsWith("reality.db") }, dbHashes().filterKeys { it.endsWith("reality.db") })
        click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
        assertEquals(before.filterKeys { it.endsWith("reality.db") }, dbHashes().filterKeys { it.endsWith("reality.db") })
        click("cocina-menu-confirm"); expect(text("Confirmado · Recibo:", true)); editorReady()
        expect(text("AAA Receta nueva")); capture("created")
        click("cocina-menu-edit-0")
        fill("cocina-menu-title", "AAA Receta editada")
        reviewAndCommit(); expect(text("AAA Receta editada"))
        click("cocina-menu-plan-0")
        fill("cocina-menu-date", java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(3).toString())
        fill("cocina-menu-servings", "3")
        reviewAndCommit(); expect(text("AAA Receta editada ·", true)); capture("planned")
        click("cocina-menu-cancel-2"); commitSelection()
        assertEquals(0, count(text("AAA Receta editada ·", true)))
        click("cocina-menu-delete-0"); commitSelection()
        assertEquals(0, count(text("AAA Receta editada", true)))
        assertFalse(File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT).exists())
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission("android.permission.INTERNET"))
        capture("closed")
    }

    @Test fun b02RecreationRevokesApprovedDraftAndNoFalseCommit() {
        openKitchen(); read(); editorReady()
        val before = dbHashes().filterKeys { it.endsWith("reality.db") }
        assertTrue(before.isNotEmpty())
        click("cocina-menu-create")
        fill("cocina-menu-title", "No confirmar")
        fill("cocina-menu-servings", "1")
        fill("cocina-menu-ingredients", "arroz; 1; u")
        click("cocina-menu-review")
        click("cocina-menu-approve"); expect(hasTestTag("cocina-menu-confirm"))
        rule.activityRule.scenario.recreate()
        openKitchen()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        read(); editorReady()
        assertEquals(0, count(text("No confirmar", true)))
        assertEquals(before, dbHashes().filterKeys { it.endsWith("reality.db") })
        assertFalse(File(ctx.noBackupFilesDir, "faro-m4b-menu-confirmation-v1.ref").exists())
        capture("revoked")
    }

    @Test fun b03ThemesAndTextScale() {
        val expected = InstrumentationRegistry.getArguments().getString("expectedFont")!!.toFloat()
        rule.activityRule.scenario.onActivity { assertEquals(expected, it.resources.configuration.fontScale, 0.01f) }
        for (theme in listOf("dark", "light")) {
            shell("cmd uimode night " + if (theme == "dark") "yes" else "no")
            rule.waitUntil(30_000) {
                var match = false
                rule.activityRule.scenario.onActivity {
                    match = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        if (theme == "dark") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                match
            }
            openKitchen()
            if (count(hasTestTag("cocina-menu-close")) == 0) read()
            editorReady(); inspect("cocina-menu-create"); capture("menu-$theme")
            click("cocina-menu-create"); inspect("cocina-menu-title"); capture("form-$theme")
            click("cocina-menu-close")
        }
    }
}
