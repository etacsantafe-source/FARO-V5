package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.surface.*
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4SmartCompraM5IntegratedAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.RECORD)
    private val menuRoot get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT)

    private val writeRoot get() = File(ctx.noBackupFilesDir,
        ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_ROOT)
    private val marker get() = File(ctx.noBackupFilesDir, "faro-smartcompra-write-locators-v1.bin")
    private fun hashes(directory: File): Map<String, List<Byte>> = directory.walkTopDown()
        .filter { it.isFile && it.name.endsWith(".db") }.associate {
            it.relativeTo(directory).path to MessageDigest.getInstance("SHA-256").digest(it.readBytes()).toList()
        }
    private fun assertNoMenu() { assertFalse(menuRoot.exists()) }
    private fun openWriteGesture() {
        open()
        // navigate() updates the title before its asynchronous modal drawer close.
        // A click through the still-present scrim does not constitute an operation gesture.
        val drawerDestination = hasText("SmartCompra") and hasClickAction()
        rule.waitUntil(20_000) {
            rule.onAllNodes(drawerDestination).fetchSemanticsNodes().all {
                it.boundsInRoot.right <= 0f || it.boundsInRoot.width <= 0f
            }
        }
        awaitForeground()
        tagged("smartcompra-write-open").performScrollTo().assertIsDisplayed()
        click("smartcompra-write-open")
    }
    private fun openWrite() {
        openWriteGesture()
        expect(hasTestTag("smartcompra-write-profile"))
        rule.waitUntil(60_000) { count(hasTestTag("smartcompra-write-busy")) == 0 &&
            count(hasTestTag("smartcompra-write-message")) > 0 }
    }
    private fun approvedWithoutBlock() {
        assertEquals(0, count(hasTestTag("smartcompra-write-blocked")))
        assertEquals(0, count(hasTestTag("smartcompra-m4a-connected")))
    }
    private fun fill(tag: String, value: String) {
        val n = tagged(tag); n.performScrollTo(); n.performTextClearance(); n.performTextInput(value); hideIme()
    }
    private fun writeTab(i: Int) { click("smartcompra-write-tab-$i"); rule.waitForIdle() }
    private fun showInventoryQuantities(physical: String, pending: String) {
        writeTab(2)
        expectedText(physical); expectedText(pending)
        // A semantic node may exist outside the viewport, especially at 200%.
        // The screenshots must show the actual different quantities, not just the heading.
        rule.onNodeWithText(physical).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(pending).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(physical).assertIsDisplayed()
    }
    private data class Facts(val purchases: Long, val received: Long, val receiptIds: List<String>, val compensated: Long)
    private fun facts(): Facts {
        val generation = ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_GENERATION
        val id = MessageDigest.getInstance("SHA-256").digest(generation.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val selected = writeRoot.resolve("generations/generation-$id").toPath()
        val source = selected.resolve("reality.db")
        val wal = selected.resolve("reality.db-wal")
        check(java.nio.file.Files.isRegularFile(source, java.nio.file.LinkOption.NOFOLLOW_LINKS))
        fun signature() = listOf(source, wal).filter { java.nio.file.Files.exists(it, java.nio.file.LinkOption.NOFOLLOW_LINKS) }
            .associate { it.fileName.toString() to MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(it)).toList() }
        val before = signature()
        val scratch = java.nio.file.Files.createTempDirectory(ctx.cacheDir.toPath(), "smart-observer-")
        try {
            for (name in before.keys) java.nio.file.Files.copy(selected.resolve(name), scratch.resolve(name))
            assertEquals(before, signature())
            return android.database.sqlite.SQLiteDatabase.openDatabase(scratch.resolve("reality.db").toString(), null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
                fun q(sql: String) = db.rawQuery(sql, null).use { check(it.moveToFirst()); it.getLong(0) }
                val ids = db.rawQuery("SELECT receipt_id FROM execution_receipt ORDER BY receipt_id", null).use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                }
                assertEquals(0L, q("SELECT count(*) FROM reality_outbox"))
                Facts(q("SELECT COALESCE(sum(quantity_thousandths),0) FROM household_confirmed_purchase"),
                    q("SELECT COALESCE(sum(quantity_thousandths),0) FROM household_stock_receipt"), ids,
                    q("SELECT COALESCE(sum(quantity_thousandths),0) FROM household_stock_compensation"))
            }.also { assertEquals(before, signature()) }
        } finally { scratch.toFile().deleteRecursively() }
    }


    private val commerceRoot get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_ROOT)
    private val commerceMarker get() = File(ctx.noBackupFilesDir, "faro-smartcompra-commerce-v1.receipt")
    private fun output() = File(ctx.filesDir, "smartcompra-m5").apply { mkdirs() }

    private fun digest(file: File): String {
        assertTrue(file.isFile)
        return MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }

    // Persist the original two read-only roots' identities, not an invented receipt or snapshot.
    private fun readIdentity(): List<String> {
        assertTrue(root.isDirectory && commerceRoot.isDirectory)
        assertNotEquals(root.canonicalPath, commerceRoot.canonicalPath)
        assertNotEquals(writeRoot.canonicalPath, commerceRoot.canonicalPath)
        val entries = mutableListOf<String>()
        for ((label, directory, record) in listOf(Triple("READ", root, receipt), Triple("COMMERCE", commerceRoot, commerceMarker))) {
            val files = directory.walkTopDown().filter { it.isFile && it.name.endsWith(".db") }.sortedBy { it.relativeTo(directory).path }.toList()
            assertTrue("Five canonical stores in $label", files.size >= 5)
            for (f in files) entries += "$label/${f.relativeTo(directory).path} ${digest(f)}"
            entries += "$label/marker ${digest(record)}"
        }
        assertNoMenu()
        return entries
    }

    private fun assertNoReadAuthority() {
        assertEquals(0, count(hasTestTag("smartcompra-m4a-connected")))
        assertEquals(0, count(hasTestTag("smartcompra-commerce-source")))
        assertEquals(0, count(hasText("Comercio A DEV · ARS 6500.00")))
    }

    private fun assertNoWriteAuthority() {
        assertEquals(0, count(hasTestTag("smartcompra-write-profile")))
        assertEquals(0, count(hasTestTag("smartcompra-write-review")))
        assertEquals(0, count(hasTestTag("smartcompra-write-confirm")))
        assertEquals(0, count(hasTestTag("smartcompra-write-receipt-0")))
    }

    private fun compareFresh(): Long {
        assertNoReadAuthority()
        assertNoWriteAuthority()
        val start = android.os.SystemClock.elapsedRealtime()
        click("smartcompra-m4a-consult")
        expect(hasTestTag("smartcompra-m4a-connected"))
        select(1)
        expect(hasTestTag("smartcompra-comparison-unknown"))
        click("smartcompra-commerce-need")
        assertEquals(0, count(hasTestTag("smartcompra-commerce-source")))
        click("smartcompra-commerce-evidence")
        expect(hasTestTag("smartcompra-commerce-source"))
        expectedText("Comercio A DEV · ARS 6500.00")
        expectedText("Comercio B DEV · ARS 6600.00")
        expect(hasTestTag("smartcompra-commerce-partial"))
        assertEquals(0, count(hasText("NO MOSTRAR", substring=true)))
        assertNoWriteAuthority()
        return start
    }

    private fun confirmOnce() {
        click("smartcompra-write-confirm")
        // The canonical UI must not accept a second Apply.
        runCatching { rule.onNodeWithTag("smartcompra-write-confirm").performClick() }
    }

    @Test fun m01ReadCompareThenIndependentPurchaseAndReceipt() {
        open(); assertEnvironment()
        assertFalse(writeRoot.exists()); assertFalse(marker.exists())
        compareFresh()
        inspect("smartcompra-commerce-total-Comercio A DEV"); capture("m01-compare")
        val before = readIdentity()
        output().resolve("phase-a-root-identities.txt").writeText(before.joinToString("\n", postfix="\n"))
        openWrite()
        approvedWithoutBlock(); assertNoReadAuthority()
        assertTrue(writeRoot.isDirectory)
        val initial = facts()
        assertEquals(0L, initial.purchases); assertEquals(0L, initial.received); assertTrue(initial.receiptIds.isEmpty())
        writeTab(1); fill("smartcompra-write-item", "m5-compra-independiente"); fill("smartcompra-write-amount", "5")
        click("smartcompra-write-submit"); expect(hasTestTag("smartcompra-write-review"))
        expectedText("Registrar compra DEV de 5", true)
        assertEquals(initial, facts()); assertEquals(before, readIdentity())
        confirmOnce(); expect(hasTestTag("smartcompra-write-receipt-0"))
        val purchased = facts()
        assertEquals(5000L, purchased.purchases); assertEquals(0L, purchased.received)
        assertEquals(1, purchased.receiptIds.size)
        expectedText("Recibo: ${purchased.receiptIds.single()}")
        showInventoryQuantities("Físico: 0 unid.", "Pendiente: 5 unid.")
        capture("m01-purchase")
        rule.onNode(hasText("Registrar recepción ›") and hasClickAction()).performScrollTo().performClick()
        fill("smartcompra-write-receive-amount", "3"); click("smartcompra-write-receive-submit")
        expect(hasTestTag("smartcompra-write-review")); assertEquals(purchased, facts())
        confirmOnce(); expect(hasTestTag("smartcompra-write-receipt-1")); approvedWithoutBlock()
        val received = facts()
        assertEquals(5000L, received.purchases); assertEquals(3000L, received.received); assertEquals(0L, received.compensated)
        assertEquals(2, received.receiptIds.distinct().size); assertTrue(received.receiptIds.containsAll(purchased.receiptIds))
        expectedText("Recibo: ${(received.receiptIds - purchased.receiptIds.toSet()).single()}")
        showInventoryQuantities("Físico: 3 unid.", "Pendiente: 2 unid.")
        capture("m01-received")
        assertEquals(before, readIdentity())
        click("smartcompra-write-close"); expect(hasTestTag("smartcompra-m3"))
        assertNoWriteAuthority(); assertNoReadAuthority()
        compareFresh()
        inspect("smartcompra-commerce-total-Comercio A DEV"); capture("m01-recompare")
        click("smartcompra-commerce-close")
        assertEquals(before, readIdentity()); assertEquals(received, facts())
        output().resolve("phase-a-receipts.txt").writeText(received.receiptIds.joinToString("\n", postfix="\n"))
        output().resolve("phase-a-process.txt").writeText(android.os.Process.myPid().toString() + ":" + android.os.SystemClock.elapsedRealtime())
    }

    @Test fun m02ColdRestartRecoversSameReceiptsWithoutInheritedGrants() {
        open(); assertEnvironment()
        val prior = output().resolve("phase-a-process.txt").readText()
        assertNotEquals(prior.substringBefore(":"), android.os.Process.myPid().toString())
        val oldIds = output().resolve("phase-a-receipts.txt").readLines()
        val identity = output().resolve("phase-a-root-identities.txt").readLines()
        assertEquals(2, oldIds.distinct().size)
        assertTrue(marker.isFile); assertEquals(identity, readIdentity())
        assertNoReadAuthority(); assertNoWriteAuthority()
        openWrite(); approvedWithoutBlock(); expect(hasTestTag("smartcompra-write-receipt-1"))
        oldIds.forEach { expectedText("Recibo: $it") }
        val recovered = facts()
        assertEquals(oldIds, recovered.receiptIds)
        assertEquals(5000L, recovered.purchases); assertEquals(3000L, recovered.received); assertEquals(0L, recovered.compensated)
        showInventoryQuantities("Físico: 3 unid.", "Pendiente: 2 unid.")
        capture("m02-recovered")
        click("smartcompra-write-close"); expect(hasTestTag("smartcompra-m3"))
        assertNoReadAuthority(); assertNoWriteAuthority()
        compareFresh()
        inspect("smartcompra-commerce-total-Comercio A DEV"); capture("m02-recompare")
        click("smartcompra-commerce-close")
        assertEquals(identity, readIdentity()); assertEquals(recovered, facts())
        output().resolve("phase-b-process.txt").writeText(android.os.Process.myPid().toString())
        output().resolve("phase-b-receipts.txt").writeText(recovered.receiptIds.joinToString("\n", postfix="\n"))
        output().resolve("phase-b-root-identities.txt").writeText(readIdentity().joinToString("\n", postfix="\n"))
    }

    @Test fun m03NativeFocusAndRealExpiryRevokeComparison() {
        open(); assertEnvironment()
        assertFalse(writeRoot.exists()); val readStart = compareFresh()
        val original = readIdentity()
        val focusStart = android.os.SystemClock.elapsedRealtime()
        shell("cmd statusbar expand-notifications")
        try {
            rule.waitUntil(12_000) {
                var lost = false
                rule.activityRule.scenario.onActivity { lost = !it.hasWindowFocus() }
                lost
            }
            rule.waitUntil(12_000) { count(hasTestTag("smartcompra-commerce-source")) == 0 }
            output().resolve("m03-focus-lost-ms.txt").writeText((android.os.SystemClock.elapsedRealtime()-focusStart).toString())
        } finally { shell("cmd statusbar collapse") }
        awaitForeground(); open(); assertNoReadAuthority(); assertNoWriteAuthority()
        assertTrue("Focus revocation must precede READ expiry", android.os.SystemClock.elapsedRealtime()-readStart < 30_000L)
        capture("m03-focus-revoked")
        // The READ lease starts before the two COMMERCE grants and caps their visible window.
        // Prove effective expiry in real elapsed time, not an independent timer beyond the READ epoch.
        val start = android.os.SystemClock.elapsedRealtime()
        compareFresh()
        val admitted = android.os.SystemClock.elapsedRealtime()
        assertTrue(admitted-start < 30_000L)
        rule.waitUntil(45_000) { count(hasTestTag("smartcompra-commerce-source")) == 0 && count(hasTestTag("smartcompra-m4a-connected")) == 0 }
        val elapsed = android.os.SystemClock.elapsedRealtime()-start
        assertTrue("Effective expiry before 30s: $elapsed", elapsed >= 30_000L)
        awaitForeground(); assertNoReadAuthority(); assertNoWriteAuthority()
        // Expiry returns to the ordinary host. Show its explicit unknown comparison
        // state, rather than taking a second identical screenshot of the summary.
        select(1)
        inspect("smartcompra-comparison-unknown")
        assertNoReadAuthority(); assertNoWriteAuthority()
        capture("m03-expired")
        output().resolve("m03-elapsed-ms.txt").writeText(elapsed.toString())
        compareFresh()
        inspect("smartcompra-commerce-total-Comercio A DEV"); capture("m03-fresh")
        click("smartcompra-commerce-close")
        assertEquals(original, readIdentity()); assertFalse(writeRoot.exists()); assertFalse(marker.exists())
    }

    private fun title(value: String) = hasTestTag("ux01-title") and hasText(value)
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher) = rule.waitUntil(45_000) { count(m) > 0 }
    private fun expectedText(value: String, partial: Boolean = false) = expect(hasText(value, substring = partial))
    private fun tagged(tag: String): SemanticsNodeInteraction { expect(hasTestTag(tag)); return rule.onNodeWithTag(tag) }
    private fun inspect(tag: String) { tagged(tag).performScrollTo().assertIsDisplayed() }
    private fun click(tag: String) { val node = tagged(tag); runCatching { node.performScrollTo() }; node.performClick(); rule.waitForIdle() }
    private fun select(i: Int) { click("smartcompra-tab-$i"); tagged("smartcompra-tab-$i").assertIsSelected(); expect(hasTestTag("smartcompra-panel-$i")) }
    private fun tabs() {
        for (i in 0..2) { inspect("smartcompra-tab-$i"); tagged("smartcompra-tab-$i").assertHeightIsAtLeast(48.dp) }
        tagged("smartcompra-tab-0").assertIsSelected()
    }
    private fun open() {
        awaitForeground()
        if (count(title("SmartCompra")) == 0) {
            click("d14-nav-MORE"); val target = hasText("SmartCompra") and hasClickAction()
            expect(target); rule.onNode(target).performScrollTo().performClick()
        }
        expect(title("SmartCompra")); expect(hasTestTag("smartcompra-m3"))
        tagged("d14-nav-MORE").assertIsSelected()
    }
    private fun awaitForeground() {
        expect(hasTestTag("d14-navigation"))
        rule.waitUntil(45_000) {
            var ready = false
            rule.activityRule.scenario.onActivity { ready = it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && it.hasWindowFocus() }
            ready
        }
        rule.waitForIdle()
    }
    private fun assertEnvironment() = rule.activityRule.scenario.onActivity {
        assertEquals(35, android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(), it.resources.configuration.fontScale, 0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun themes(case: String, run: (String) -> Unit) {
        var stage = "initial"
        try {
            awaitForeground()
            for ((mode, theme) in listOf("yes" to "dark", "no" to "light")) {
                stage = theme; shell("cmd uimode night $mode")
                val expected = if (mode == "yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                rule.waitUntil(45_000) {
                    var ok = false
                    rule.activityRule.scenario.onActivity { ok = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == expected }
                    ok
                }
                awaitForeground(); rule.activityRule.scenario.recreate(); awaitForeground()
                rule.activityRule.scenario.onActivity { assertEquals(expected, it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) }
                run(theme)
            }
        } catch (failure: Throwable) {
            runCatching { capture("failure-$case-$stage") }
            runCatching { android.util.Log.e("FaroSmartCompraM5", rule.onRoot().printToString()) }
            throw failure
        } finally { shell("cmd uimode night no") }
    }
    private fun hideIme() {
        rule.activityRule.scenario.onActivity { a ->
            a.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0)
        }
        rule.waitUntil(20_000) {
            var hidden = false
            rule.activityRule.scenario.onActivity { hidden = it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != true }
            hidden
        }
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        val frames = java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val choreographer = android.view.Choreographer.getInstance()
            choreographer.postFrameCallback { choreographer.postFrameCallback { frames.countDown() } } }
        assertTrue(frames.await(5, java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val f = File(ctx.filesDir, "smartcompra-m5").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
