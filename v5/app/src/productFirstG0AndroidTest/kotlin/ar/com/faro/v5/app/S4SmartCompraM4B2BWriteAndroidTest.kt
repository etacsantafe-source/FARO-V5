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
class S4SmartCompraM4B2BWriteAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.ROOT)
    private val receipt get() = File(ctx.noBackupFilesDir, FaroV5ProductKitchenSyntheticRead.RECORD)
    private val menuRoot get() = File(ctx.noBackupFilesDir, ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT)

    private val writeRoot get() = File(ctx.noBackupFilesDir,
        ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_ROOT)
    private val marker get() = File(ctx.noBackupFilesDir, "faro-smartcompra-write-locators-v1.bin")
    private fun output() = File(ctx.filesDir, "smartcompra-m4b2b").apply { mkdirs() }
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
    private fun awaitOrdinaryHostBeforeReplacement() {
        // The Activity asynchronously opens Workspace and installs its normal host.
        // Wait for that installation, never provision or open a write session here.
        open()
        tagged("smartcompra-write-open").assertExists()
        assertFalse(writeRoot.exists()); assertFalse(marker.exists()); assertNoMenu()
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

    @Test fun w01PurchaseAndReceiveAuthenticReceipts() {
        open(); assertEnvironment()
        assertFalse(writeRoot.exists()); assertFalse(marker.exists())
        click("smartcompra-m4a-consult"); expect(hasTestTag("smartcompra-m4a-connected"))
        val readHashes = hashes(root); assertTrue(readHashes.size >= 5)
        openWrite(); approvedWithoutBlock()
        assertTrue(writeRoot.isDirectory); assertNoMenu()
        val initial = facts(); assertEquals(0L, initial.purchases); assertEquals(0L, initial.received)
        writeTab(1); fill("smartcompra-write-item", "arroz-prueba"); fill("smartcompra-write-amount", "5")
        click("smartcompra-write-submit"); expect(hasTestTag("smartcompra-write-review"))
        expectedText("Registrar compra DEV de 5", true)
        click("smartcompra-write-confirm")
        // A second gesture must be disabled/ignored, not start another Apply.
        runCatching { rule.onNodeWithTag("smartcompra-write-confirm").performClick() }
        expect(hasTestTag("smartcompra-write-receipt-0")); approvedWithoutBlock()
        val purchased = facts(); assertEquals(5000L, purchased.purchases); assertEquals(0L, purchased.received)
        assertEquals(initial.receiptIds.size + 1, purchased.receiptIds.size)
        val purchaseReceipt = (purchased.receiptIds - initial.receiptIds.toSet()).single()
        expectedText("Recibo: $purchaseReceipt")
        showInventoryQuantities("Físico: 0 unid.", "Pendiente: 5 unid.")
        capture("purchase")
        val receive = hasText("Registrar recepción ›") and hasClickAction()
        rule.onNode(receive).performScrollTo().performClick()
        fill("smartcompra-write-receive-amount", "6"); click("smartcompra-write-receive-submit")
        expectedText("La recepción supera lo pendiente", true)
        assertEquals(purchased, facts())
        fill("smartcompra-write-receive-amount", "3"); click("smartcompra-write-receive-submit")
        expect(hasTestTag("smartcompra-write-review"))
        click("smartcompra-write-confirm"); expect(hasTestTag("smartcompra-write-receipt-1")); approvedWithoutBlock()
        val received = facts(); assertEquals(5000L, received.purchases); assertEquals(3000L, received.received)
        assertEquals(initial.receiptIds.size + 2, received.receiptIds.size)
        val receiveReceipt = (received.receiptIds - purchased.receiptIds.toSet()).single()
        assertNotEquals(purchaseReceipt, receiveReceipt)
        expectedText("Recibo: $receiveReceipt")
        showInventoryQuantities("Físico: 3 unid.", "Pendiente: 2 unid.")
        capture("received")
        assertEquals(readHashes, hashes(root)); assertNoMenu(); assertTrue(marker.isFile)
        output().resolve("phase-a-process.txt").writeText(android.os.Process.myPid().toString() + ":" + android.os.SystemClock.elapsedRealtime())
        output().resolve("phase-a-receipts.txt").writeText(listOf(purchaseReceipt,receiveReceipt).joinToString("\n"))
    }

    @Test fun w02ForceStopReopenOriginalReceiptsThemes() = themes("w02") { theme ->
        assertTrue(marker.isFile)
        val phaseA = output().resolve("phase-a-process.txt").readText()
        assertNotEquals(phaseA.substringBefore(":"), android.os.Process.myPid().toString())
        val oldIds = output().resolve("phase-a-receipts.txt").readLines()
        assertEquals(2, oldIds.distinct().size)
        val readHashes = hashes(root)
        openWrite(); approvedWithoutBlock()
        expect(hasTestTag("smartcompra-write-receipt-1"))
        oldIds.forEach { expectedText("Recibo: $it") }
        val f = facts(); assertEquals(5000L, f.purchases); assertEquals(3000L, f.received)
        assertTrue(f.receiptIds.containsAll(oldIds))
        showInventoryQuantities("Físico: 3 unid.", "Pendiente: 2 unid.")
        capture("recover-$theme")
        click("d14-nav-CHAT"); expect(title("FARO")); open()
        assertEquals(0, count(hasTestTag("smartcompra-write-profile")))
        assertEquals(0, count(hasTestTag("smartcompra-write-receipt-0")))
        assertEquals(f, facts()); assertEquals(readHashes, hashes(root)); assertNoMenu()
        output().resolve("phase-b-process.txt").writeText(android.os.Process.myPid().toString())
    }

    @Test fun w03AlteredLocatorBlocksWithoutReenrollment() {
        openWrite(); approvedWithoutBlock(); val before = facts(); val readBefore = hashes(root)
        // Navigation revokes a pending review; neither typed input nor review can execute after reentry.
        writeTab(1); fill("smartcompra-write-item", "no-confirmar"); fill("smartcompra-write-amount", "1")
        click("smartcompra-write-submit"); expect(hasTestTag("smartcompra-write-review"))
        click("d14-nav-CHAT"); expect(title("FARO")); openWrite(); approvedWithoutBlock()
        assertEquals(0, count(hasTestTag("smartcompra-write-review"))); assertEquals(before, facts())
        click("smartcompra-write-close"); assertTrue(marker.isFile)
        val pristine = marker.readBytes()
        val corrupt = "invalid-authenticated-locator".toByteArray()
        marker.writeBytes(corrupt)
        openWrite(); expect(hasTestTag("smartcompra-write-blocked"))
        assertEquals(0, count(hasTestTag("smartcompra-write-receipt-0")))
        assertEquals(0, count(hasTestTag("smartcompra-write-review")))
        assertTrue(marker.readBytes().contentEquals(corrupt)); assertEquals(before, facts())
        assertEquals(readBefore, hashes(root)); assertNoMenu(); capture("denied")
        // Test-only restoration of the exact signed bytes, then attack the independent enrollment.
        click("smartcompra-write-close"); marker.writeBytes(pristine)
        val enrollment = File(ctx.noBackupFilesDir, "faro-smartcompra-write-enrollment-v1.receipt")
        val beforeEnrollment = enrollment.readBytes()
        enrollment.writeBytes(corrupt)
        openWrite(); expect(hasTestTag("smartcompra-write-blocked"))
        assertTrue(enrollment.readBytes().contentEquals(corrupt)); assertEquals(before, facts())
        assertEquals(readBefore, hashes(root)); assertNoMenu()
        enrollment.writeBytes(beforeEnrollment)
    }

    @Test fun w04MissingPortNoWriteProfile() {
        awaitOrdinaryHostBeforeReplacement()
        rule.activityRule.scenario.onActivity { FaroV5SurfaceHost.install(it, s4NavigationMode = true) }
        awaitForeground(); open(); assertEnvironment()
        assertEquals(0, count(hasTestTag("smartcompra-write-open")))
        assertFalse(writeRoot.exists()); assertFalse(marker.exists()); assertNoMenu()
        capture("no-write-port")
    }

    @Test fun w05RevokedCommitFenceAndMissingLocatorFailClosed() {
        val live = java.util.concurrent.atomic.AtomicBoolean(true)
        // A recreated window can have native foreground while the callback cache is stale.
        val nativeFocus = java.util.concurrent.atomic.AtomicBoolean(false)
        val cachedFocus = java.util.concurrent.atomic.AtomicBoolean(false)
        val gestureSamples = java.util.concurrent.atomic.AtomicInteger()
        val commits = java.util.concurrent.atomic.AtomicInteger()
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        var controller: FaroV5ProductSmartCompraWriteController? = null
        try {
            awaitOrdinaryHostBeforeReplacement()
            rule.activityRule.scenario.onActivity { activity ->
                controller = FaroV5ProductSmartCompraWriteController(activity, executor, {
                    gestureSamples.incrementAndGet()
                    cachedFocus.set(nativeFocus.get())
                    live.get() && nativeFocus.get()
                }, { live.get() && cachedFocus.get() },
                    ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                        // submit, approve, BeginApply, then the physical Reality COMMIT.
                        if (commits.incrementAndGet() == 4) { live.set(false); error("DEV injected native fence revocation") }
                        check(live.get()); commit()
                    })
                FaroV5SurfaceHost.install(activity, s4NavigationMode = true, productSmartCompraWritePort = controller)
            }
            // A genuine denied gesture must not provision or publish a session.
            openWriteGesture()
            assertTrue(gestureSamples.get() > 0)
            assertEquals(0, count(hasTestTag("smartcompra-write-profile")))
            assertFalse(writeRoot.exists()); assertFalse(marker.exists())
            // The next independent gesture refreshes focus before hostLive checks it.
            assertFalse(cachedFocus.get()); nativeFocus.set(true)
            openWrite(); approvedWithoutBlock(); val before = facts()
            assertTrue(cachedFocus.get())
            writeTab(1); fill("smartcompra-write-item", "revocation"); fill("smartcompra-write-amount", "5")
            click("smartcompra-write-submit"); expect(hasTestTag("smartcompra-write-review"))
            click("smartcompra-write-confirm")
            rule.waitUntil(60_000) { !live.get() && count(hasTestTag("smartcompra-write-profile")) == 0 }
            assertEquals(4, commits.get()); assertEquals(before, facts()); assertTrue(marker.isFile)
            live.set(true); openWrite(); expect(hasTestTag("smartcompra-write-blocked"))
            assertEquals(before, facts()); click("smartcompra-write-close")
            // Simulate a lost locator; canonical APPLYING/UNKNOWN must still prohibit new writes.
            assertTrue(marker.delete())
            openWrite(); expect(hasTestTag("smartcompra-write-blocked"))
            assertEquals(before, facts()); assertEquals(0, count(hasTestTag("smartcompra-write-receipt-0")))
            capture("unknown")
        } finally {
            live.set(false)
            rule.activityRule.scenario.onActivity { controller?.revoke() }
            executor.shutdownNow()
        }
    }

    @Test fun u01UndoOriginalReceiptWithExplicitReview() {
        open(); assertEnvironment()
        assertFalse(writeRoot.exists()); assertFalse(marker.exists())
        click("smartcompra-m4a-consult"); expect(hasTestTag("smartcompra-m4a-connected"))
        val readBefore = hashes(root)
        openWrite(); approvedWithoutBlock()
        val initial = facts()
        writeTab(1); fill("smartcompra-write-item", "arroz-undo"); fill("smartcompra-write-amount", "5")
        click("smartcompra-write-submit"); expect(hasTestTag("smartcompra-write-review"))
        click("smartcompra-write-confirm"); expect(hasTestTag("smartcompra-write-receipt-0"))
        val purchaseIds = facts().receiptIds
        writeTab(2)
        rule.onNode(hasText("Registrar recepción ›") and hasClickAction()).performScrollTo().performClick()
        fill("smartcompra-write-receive-amount", "3"); click("smartcompra-write-receive-submit")
        expect(hasTestTag("smartcompra-write-review")); click("smartcompra-write-confirm")
        expect(hasTestTag("smartcompra-write-receipt-1")); approvedWithoutBlock()
        val received = facts()
        assertEquals(5000L, received.purchases); assertEquals(3000L, received.received)
        assertEquals(0L, received.compensated)
        val sourceReceipt = (received.receiptIds - purchaseIds.toSet()).single()
        expectedText("Recibo: $sourceReceipt")
        click("smartcompra-write-undo-0"); expect(hasTestTag("smartcompra-write-review"))
        expectedText("Deshacer recepción DEV de 3", true)
        expectedText(sourceReceipt, true)
        assertEquals(received, facts())
        inspect("smartcompra-write-review"); capture("undo-review")
        click("smartcompra-write-confirm")
        runCatching { rule.onNodeWithTag("smartcompra-write-confirm").performClick() }
        expect(hasTestTag("smartcompra-write-receipt-2")); approvedWithoutBlock()
        val undo = facts()
        assertEquals(5000L, undo.purchases); assertEquals(3000L, undo.received); assertEquals(3000L, undo.compensated)
        assertEquals(initial.receiptIds.size + 3, undo.receiptIds.size)
        assertTrue(undo.receiptIds.containsAll(received.receiptIds))
        assertEquals(0, count(hasTestTag("smartcompra-write-undo-0")))
        assertEquals(0, count(hasTestTag("smartcompra-write-undo-1")))
        expectedText("Recepción revertida")
        showInventoryQuantities("Físico: 0 unid.", "Pendiente: 5 unid."); capture("undo-inventory")
        inspect("smartcompra-write-receipt-0"); capture("undo-receipt")
        assertEquals(readBefore, hashes(root)); assertNoMenu()
        output().resolve("phase-a-process.txt").writeText(android.os.Process.myPid().toString() + ":" + android.os.SystemClock.elapsedRealtime())
        output().resolve("phase-a-receipts.txt").writeText((undo.receiptIds - initial.receiptIds.toSet()).joinToString("\n"))
    }

    @Test fun u02UndoRelaunchAndRereceive() {
        assertTrue(marker.isFile)
        val phaseA = output().resolve("phase-a-process.txt").readText()
        assertNotEquals(phaseA.substringBefore(":"), android.os.Process.myPid().toString())
        val ids = output().resolve("phase-a-receipts.txt").readLines()
        assertEquals(3, ids.distinct().size)
        val readBefore = hashes(root)
        themes("u02") { theme ->
            openWrite(); approvedWithoutBlock(); expect(hasTestTag("smartcompra-write-receipt-2"))
            ids.forEach { expectedText("Recibo: $it") }
            expectedText("Recepción revertida")
            assertEquals(0, count(hasTestTag("smartcompra-write-undo-0")))
            assertEquals(0, count(hasTestTag("smartcompra-write-undo-1")))
            val f = facts(); assertEquals(5000L, f.purchases); assertEquals(3000L, f.received); assertEquals(3000L, f.compensated)
            assertTrue(f.receiptIds.containsAll(ids))
            showInventoryQuantities("Físico: 0 unid.", "Pendiente: 5 unid.")
            capture("undo-recover-$theme")
            click("d14-nav-CHAT"); expect(title("FARO")); open()
            assertEquals(0, count(hasTestTag("smartcompra-write-profile")))
            assertEquals(f, facts())
        }
        openWrite(); approvedWithoutBlock(); val beforeRereceive = facts(); writeTab(2)
        rule.onNode(hasText("Registrar recepción ›") and hasClickAction()).performScrollTo().performClick()
        fill("smartcompra-write-receive-amount", "5"); click("smartcompra-write-receive-submit")
        expect(hasTestTag("smartcompra-write-review")); click("smartcompra-write-confirm")
        expect(hasTestTag("smartcompra-write-receipt-3")); approvedWithoutBlock()
        val after = facts()
        assertEquals(8000L, after.received); assertEquals(3000L, after.compensated); assertEquals(5000L, after.purchases)
        assertTrue(after.receiptIds.containsAll(ids))
        assertEquals(1, (after.receiptIds - beforeRereceive.receiptIds.toSet()).size)
        showInventoryQuantities("Físico: 5 unid.", "Pendiente: 0 unid."); capture("rereceive")
        assertEquals(readBefore, hashes(root)); assertNoMenu()
        output().resolve("phase-b-process.txt").writeText(android.os.Process.myPid().toString())
    }

    @Test fun u03UndoNavigationAndMissingLocatorFailClosed() {
        val readBefore = hashes(root)
        openWrite(); approvedWithoutBlock(); val before = facts()
        assertEquals(8000L, before.received); assertEquals(3000L, before.compensated)
        click("smartcompra-write-undo-0"); expect(hasTestTag("smartcompra-write-review"))
        click("d14-nav-CHAT"); expect(title("FARO")); openWrite(); approvedWithoutBlock()
        assertEquals(0, count(hasTestTag("smartcompra-write-review"))); assertEquals(before, facts())
        click("smartcompra-write-close")
        assertTrue(marker.delete())
        openWrite(); expect(hasTestTag("smartcompra-write-blocked"))
        assertEquals(0, count(hasTestTag("smartcompra-write-undo-0")))
        assertEquals(before, facts()); assertFalse(marker.exists())
        assertEquals(readBefore, hashes(root)); assertNoMenu(); capture("undo-locator-blocked")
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
            runCatching { android.util.Log.e("FaroSmartCompraM4A", rule.onRoot().printToString()) }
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
        val f = File(ctx.filesDir, "smartcompra-m4b2b").apply { mkdirs() }.resolve("$name.png")
        try { f.outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
