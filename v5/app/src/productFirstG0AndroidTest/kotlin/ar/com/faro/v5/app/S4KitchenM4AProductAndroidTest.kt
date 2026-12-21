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
class S4KitchenM4AProductAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val root get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.RECORD)
    private val verified = "Lectura DEV verificada · Datos sintéticos"
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(45_000) { count(m) > 0 }
    private fun text(value: String, partial: Boolean = false) = hasText(value, substring = partial)
    private fun tagged(tag: String): SemanticsNodeInteraction {
        expect(hasTestTag(tag)); return rule.onNodeWithTag(tag)
    }
    private fun click(tag: String) { tagged(tag).performClick(); rule.waitForIdle() }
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
            android.util.Log.e("FaroM4AKitchenDev", "Native focus barrier $stage: $status", failure)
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
        click("cocina-read")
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
        val file = File(ctx.filesDir, "cocina-m4a").apply { mkdirs() }.resolve("$name.png")
        try { file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
    }
    @Test fun k00MissingAssetNoRootNoFalseData() {
        openKitchen(); hidden()
        assertEquals(0, count(hasTestTag("cocina-read")))
        assertFalse(root.exists()); assertFalse(receipt.exists())
        click("cocina-tab-1"); expect(text("Sin fuente conectada")); capture("missing-asset")
    }

    @Test fun k01AuthenticGesturePlanForecastAndStock() {
        openKitchen(); hidden()
        assertFalse(root.exists()); assertFalse(receipt.exists())
        read()
        assertTrue(root.isDirectory); assertTrue(receipt.isFile)
        val hashes = dbHashes(); assertTrue(hashes.isNotEmpty())
        expect(text("1 planificadas"))
        click("cocina-tab-1"); expect(text("2 porciones"))
        inspect("cocina-coverage"); expect(text("Necesario: 6 unid. · Disponible: 3 unid. · Faltan: 3 unid."))
        expect(text("Necesario: 3 unid. · Disponible: 7 unid. · Faltan: 0 unid."))
        inspect("cocina-recipes"); expect(text("Guiso de arroz y porotos"))
        assertEquals(0, count(text("Receta ajena", true)))
        click("cocina-tab-2"); click("cocina-filter-2"); inspect("cocina-foods")
        expect(text("Disponible: 7 unid. · Pendiente: 3 unid."))
        expect(text("Disponible: 3 unid. · Pendiente: 2 unid."))
        assertEquals(0, count(text("Ingrediente ajeno", true)))
        assertEquals(hashes, dbHashes())
        assertEquals(PackageManager.PERMISSION_DENIED, ctx.checkSelfPermission("android.permission.INTERNET"))
    }

    @Test fun k02DestinationPauseFocusAndRecreationRevoke() {
        openKitchen(); read()
        click("cocina-tab-1")
        inspect("cocina-planned-link"); click("cocina-planned-link")
        expect(hasTestTag("cocina-detail"))
        click("d14-nav-CHAT"); openKitchen(); hidden()
        assertEquals(0, count(hasTestTag("cocina-detail")))
        // Immediate destination change while a second consultation is queued.
        click("cocina-read"); click("d14-nav-CHAT"); openKitchen(); hidden()
        read()
        shell("cmd statusbar expand-notifications")
        try {
            rule.waitUntil(12_000) {
                var lost = false
                rule.activityRule.scenario.onActivity { lost = !it.hasWindowFocus() }
                lost
            }
            rule.waitUntil(12_000) { count(text(verified)) == 0 }
        } finally { shell("cmd statusbar collapse") }
        awaitForeground("after-notifications")
        hidden(); read()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        openKitchen(); hidden()
        read()
        rule.activityRule.scenario.recreate()
        openKitchen(); hidden()
    }

    @Test fun k03TamperedReceiptRefusesReadWithoutRepair() {
        openKitchen(); read()
        val original = receipt.readBytes()
        val hashes = dbHashes()
        click("d14-nav-CHAT"); openKitchen()
        val damaged = original.copyOf().apply { this[0] = if (this[0] == 48.toByte()) 49.toByte() else 48.toByte() }
        try {
            receipt.writeBytes(damaged)
            click("cocina-read")
            expect(text("Lectura no disponible", true))
            hidden()
            assertArrayEquals(damaged, receipt.readBytes())
            assertEquals(hashes, dbHashes())
        } finally { receipt.writeBytes(original) }
    }

    @Test fun k04ConnectedThemesScaleAndRealFilters() {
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
                openKitchen(); read()
                for (i in 0..2) tagged("cocina-tab-$i").assertIsDisplayed()
                click("cocina-tab-0"); capture("overview-$theme")
                click("cocina-tab-1"); capture("planning-$theme")
                click("cocina-tab-2"); click("cocina-filter-2")
                inspect("cocina-foods"); expect(text("Arroz")); capture("stock-$theme")
                inspect("cocina-search"); tagged("cocina-search").performTextInput("Porotos")
                rule.activityRule.scenario.onActivity { a ->
                    a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        ?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0)
                }
                inspect("cocina-foods"); expect(text("Porotos")); assertEquals(0, count(text("Arroz")))
                inspect("cocina-search"); tagged("cocina-search").performTextClearance()
                click("d14-nav-CHAT")
            }
        } finally { shell("cmd uimode night no") }
    }
}
