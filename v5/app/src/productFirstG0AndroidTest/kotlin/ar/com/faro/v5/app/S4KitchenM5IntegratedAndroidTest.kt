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
class S4KitchenM5IntegratedAndroidTest {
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
            android.util.Log.e("FaroM5KitchenDev", "Native focus barrier $stage: $status", failure)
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
        val file = File(ctx.filesDir, "cocina-m5").apply { mkdirs() }.resolve("$name.png")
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
        val scratch = java.nio.file.Files.createTempDirectory(ctx.cacheDir.toPath(), "m4b2-observer-")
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
                it.rawQuery("SELECT revision, event_type, source_ref, quantity_thousandths FROM household_stock_consumption_event ORDER BY revision", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getLong(0).toString() + ":" + c.getString(1) + ":" + c.getString(2) + ":" + c.getLong(3)) }
                }
            }
            assertEquals("Observer changed source Reality bytes", before, signature())
            return rows
        } finally {
            check(scratch.toFile().deleteRecursively()) { "Temporary test observer cleanup failed" }
        }
    }


    private val marker get() = File(ctx.noBackupFilesDir, "faro-m4b-menu-confirmation-v1.ref")
    private val evidence get() = File(ctx.filesDir, "cocina-m5").apply { mkdirs() }

    private fun assertFont() {
        val expected = requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
        rule.activityRule.scenario.onActivity { assertEquals(expected, it.resources.configuration.fontScale, 0.01f) }
    }
    private fun processIdentity(): String {
        val tail = File("/proc/self/stat").readText().substringAfterLast(")").trim().split(Regex("\\s+"))
        return android.os.Process.myPid().toString() + ":" + tail[19]
    }
    private fun markerAbsent() = java.nio.file.Files.notExists(marker.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
    private fun readMarkerBytes(): ByteArray {
        val path = marker.toPath()
        val nofollow = java.nio.file.LinkOption.NOFOLLOW_LINKS
        check(java.nio.file.Files.isRegularFile(path, nofollow))
        check((java.nio.file.Files.getAttribute(path, "unix:nlink", nofollow) as Number).toLong() == 1L)
        val bytes = java.nio.file.Files.newInputStream(path, java.nio.file.StandardOpenOption.READ, nofollow).use { it.readNBytes(4097) }
        val lines = bytes.toString(Charsets.UTF_8).split('\n')
        check(bytes.size in 1..4096 && lines.size == 9 && lines[0] == "prep-v1")
        check(listOf(1, 2, 3, 7, 8).all { lines[it].isNotBlank() })
        return bytes
    }
    private fun receiptMessage(): String {
        expect(text("Confirmado · Recibo:", true))
        val node = tagged("cocina-menu-message")
        node.performScrollTo().assertIsDisplayed()
        return node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }.also { assertTrue(it.startsWith("Confirmado · Recibo: ") && it.length > 24) }
    }
    private fun assertRevoked() {
        hidden()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(0, count(hasTestTag("cocina-menu-draft")))
        assertEquals(0, count(hasTestTag("cocina-menu-receipt")))
    }
    private fun approvePreparation() {
        editorReady(); openChoice(0)
        expect(hasTestTag("cocina-menu-draft"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        click("cocina-menu-approve")
        expect(hasTestTag("cocina-menu-confirm"))
    }
    private fun checked(name: String, body: () -> Unit) {
        try { body() } catch (failure: Throwable) {
            runCatching { capture("failure-$name") }
            runCatching { android.util.Log.e("FaroM5KitchenDev", rule.onRoot().printToString()) }
            throw failure
        }
    }

    @Test fun m01CommitAndCaptureOriginalMarker() = checked("m01") {
        assertFont(); openKitchen(); read(); editorReady()
        assertTrue(markerAbsent())
        val before = realityRows()
        approvePreparation()
        assertEquals(before, realityRows())
        val original = java.util.concurrent.atomic.AtomicReference<ByteArray?>()
        val received = java.util.concurrent.CountDownLatch(1)
        val observer = object : android.os.FileObserver(ctx.noBackupFilesDir.absolutePath, android.os.FileObserver.CLOSE_WRITE) {
            override fun onEvent(event: Int, path: String?) {
                if ((event and android.os.FileObserver.CLOSE_WRITE) != 0 && path == marker.name) {
                    // Observe the authentic marker created by the real UI confirmation. Never synthesize a key.
                    runCatching { readMarkerBytes() }.onSuccess { bytes ->
                        if (original.compareAndSet(null, bytes)) received.countDown()
                    }
                }
            }
        }
        observer.startWatching()
        val receiptText = try {
            click("cocina-menu-confirm")
            val result = receiptMessage()
            assertTrue("Original confirmation marker was not captured", received.await(15, java.util.concurrent.TimeUnit.SECONDS))
            result
        } finally { observer.stopWatching() }
        val bytes = requireNotNull(original.get())
        val after = realityRows()
        assertEquals(before.size + 2, after.size)
        assertEquals(before, after.take(before.size))
        assertEquals(setOf("CONSUME:m4b-rice-lot:1000", "CONSUME:m4b-beans-lot:2000"),
            after.drop(before.size).map { it.substringAfter(":") }.toSet())
        assertTrue(markerAbsent())
        assertFalse(evidence.resolve("marker-original.bin").exists())
        evidence.resolve("marker-original.bin").writeBytes(bytes)
        evidence.resolve("marker-original.sha256").writeText(MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) } + "\n")
        evidence.resolve("phase-a-process.txt").writeText(processIdentity() + "\n")
        evidence.resolve("phase-a-receipt.txt").writeText(receiptText)
        evidence.resolve("phase-a-rows.txt").writeText(after.joinToString("\n", postfix = "\n"))
        capture("m01-committed")
    }

    @Test fun m02RestartAndRecoverOriginalReceiptOnly() = checked("m02") {
        assertFont()
        val oldProcess = evidence.resolve("phase-a-process.txt").readText().trim()
        val newProcess = processIdentity()
        assertNotEquals("Activity recreation is not process death", oldProcess, newProcess)
        evidence.resolve("phase-b-process.txt").writeText(newProcess + "\n")
        val backup = evidence.resolve("marker-original.bin").readBytes()
        assertArrayEquals("Runner must restore authentic observed bytes, not invent a marker", backup, readMarkerBytes())
        val expectedReceipt = evidence.resolve("phase-a-receipt.txt").readText()
        val expectedRows = evidence.resolve("phase-a-rows.txt").readLines()
        openKitchen(); assertRevoked()
        read()
        expect(hasTestTag("cocina-menu-receipt"))
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(0, count(hasTestTag("cocina-menu-draft")))
        assertEquals(expectedRows, realityRows())
        inspect("cocina-menu-receipt"); capture("m02-uncertain")
        click("cocina-menu-receipt")
        assertEquals(expectedReceipt, receiptMessage())
        assertTrue(markerAbsent())
        assertEquals(expectedRows, realityRows())
        capture("m02-recovered")
        click("d14-nav-CHAT"); openKitchen(); assertRevoked()
        read(); editorReady()
        assertEquals(0, count(hasTestTag("cocina-menu-receipt")))
        assertEquals(expectedRows, realityRows())
        assertTrue(markerAbsent())
    }

    @Test fun m03RealMonotonicExpiryRevokesApprovedPreparation() = checked("m03") {
        assertFont(); openKitchen()
        val start = android.os.SystemClock.elapsedRealtime()
        read()
        val before = realityRows()
        approvePreparation()
        assertTrue("Approval must precede real expiry", android.os.SystemClock.elapsedRealtime() - start < 170_000L)
        // Wait real elapsed time. No fake clock, no changing the authorization duration.
        rule.waitUntil(205_000) { count(hasTestTag("cocina-menu-confirm")) == 0 }
        val elapsed = android.os.SystemClock.elapsedRealtime() - start
        assertTrue("Revocation before real 180s expiry: $elapsed", elapsed >= 180_000L)
        awaitForeground("expiry")
        assertRevoked()
        assertEquals(before, realityRows()); assertTrue(markerAbsent())
        evidence.resolve("m03-elapsed-ms.txt").writeText(elapsed.toString() + "\n")
        capture("m03-expired")
        read(); editorReady()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before, realityRows())
    }

    @Test fun m04DestinationAndNativeFocusRevokeApprovedPreparation() = checked("m04") {
        assertFont(); openKitchen(); read()
        val before = realityRows()
        approvePreparation()
        click("d14-nav-CHAT"); openKitchen(); assertRevoked()
        assertEquals(before, realityRows()); assertTrue(markerAbsent())
        read(); approvePreparation()
        shell("cmd statusbar expand-notifications")
        try {
            rule.waitUntil(12_000) {
                var lost = false
                rule.activityRule.scenario.onActivity { lost = !it.hasWindowFocus() }
                lost
            }
            rule.waitUntil(12_000) { count(hasTestTag("cocina-menu-confirm")) == 0 }
        } finally { shell("cmd statusbar collapse") }
        awaitForeground("after-notifications")
        assertRevoked()
        assertTrue(markerAbsent())
        assertEquals(before, realityRows())
        capture("m04-revoked")
        read(); editorReady()
        assertEquals(0, count(hasTestTag("cocina-menu-confirm")))
        assertEquals(before, realityRows())
    }
}
