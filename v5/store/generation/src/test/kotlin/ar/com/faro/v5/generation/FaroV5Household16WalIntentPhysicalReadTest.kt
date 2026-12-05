@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S0B1A DEV: opens all FIVE ORIGINAL J1 SQL16 stores after durable INTENT;
 * no verified receipt, generation switch, payments, stock or production.
 */
class FaroV5Household16WalIntentPhysicalReadTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)
    private val op = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()

    private data class Fixture(
        val sql15: ActiveGenerationPointer,
        val sql16: StagedStorageGeneration,
        val archive: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, name: String): T =
        source.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(source) as T

    private fun fixture(): Fixture {
        val old = FaroV5Household16TicketJournalPrepareTest()
        old.root = root
        val m = old.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val raw = checkNotNull(m.invoke(old))
        val f = Fixture(member(raw, "selectedSql15"), member(raw, "stage16"),
            member(raw, "originalV13"))
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.authorize(op, f.sql16, f.sql15, f.archive, key) { true }.status)
        }
        assertEquals(f.sql15, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        return f
    }

    private fun readPhysical(f: Fixture, allowed: () -> Boolean = { true }) =
        FaroV5GenerationStoreGraph.inspectSql16CanonicalUnderWalIntentDevReadOnly(
            root, f.sql15, f.sql16, op, gate, allowed,
        )

    private fun ledger(allowed: () -> Boolean = { true }) =
        FileSql16WalIntentLedger.acquire(root, gate, allowed)

    private fun recordCount(): Long =
        Files.list(root.resolve("bootstrap/sql16-wal-intents")).use { stream ->
            stream.filter { it.fileName.toString().endsWith(".bin") }.count()
        }

    private fun digest(path: Path): String = MessageDigest.getInstance("SHA-256")
        .digest(Files.readAllBytes(path)).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }

    @Test
    fun c4j2s0b1aOriginalFiveWalAwareStoresReadUnderIntentWithoutSwitch() {
        val f = fixture()
        val names = GenerationStoreFiles.WORKSPACE_V2
        assertEquals(5, names.size)
        val before = names.associateWith { digest(f.sql16.directory.resolve(it)) }
        assertEquals(Household16KitchenBackupRows(), readPhysical(f))
        assertEquals(1L, recordCount())
        assertEquals(before, names.associateWith { digest(f.sql16.directory.resolve(it)) })
        var sidecars = 0
        for (name in names) {
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                val sidecar = f.sql16.directory.resolve(name + suffix)
                if (Files.exists(sidecar, NOFOLLOW_LINKS)) {
                    assertTrue(Files.isRegularFile(sidecar, NOFOLLOW_LINKS))
                    assertEquals(1L, (Files.getAttribute(sidecar,
                        "unix:nlink", NOFOLLOW_LINKS) as Number).toLong())
                    assertTrue(suffix != "-journal")
                    if (suffix == "-wal") assertTrue(Files.size(sidecar) <= 32L)
                    sidecars++
                }
            }
        }
        assertTrue(sidecars > 0, "real SQL16 WAL read must account for physical metadata")
        ledger().use { owner ->
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                owner.inspectIntent(op, f.sql15, f.sql16)?.status)
        }
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b1aRestartRepeatsCanonicalReadWithSingleDurableIntent() {
        val f = fixture()
        assertEquals(Household16KitchenBackupRows(), readPhysical(f))
        assertEquals(Household16KitchenBackupRows(), readPhysical(f))
        assertEquals(1L, recordCount())
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b1aInjectedCrashAfterRealReadRecoversWithoutVerifiedReceipt() {
        val f = fixture()
        ledger().use { owner ->
            owner.prepareIntent(op, f.sql15, f.sql16)
            assertThrows(IllegalStateException::class.java) {
                owner.observeCanonicalUnderIntent(op, f.sql15, f.sql16) { fence ->
                    fence()
                    BundledSQLiteDriver().open(
                        f.sql16.directory.resolve(GenerationStoreFiles.REALITY).toString(),
                        SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
                    ).use { db ->
                        db.prepare("PRAGMA user_version").use {
                            assertTrue(it.step())
                            assertEquals(16L, it.getLong(0))
                        }
                    }
                    error("injected process death before all five stores")
                }
            }
        }
        assertEquals(1L, recordCount())
        assertEquals(Household16KitchenBackupRows(), readPhysical(f))
        assertEquals(1L, recordCount())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
    }

    @Test
    fun c4j2s0b1aMaterialWalFramesRejectBeforeRealRead() {
        val f = fixture()
        ledger().use { it.prepareIntent(op, f.sql15, f.sql16) }
        val file = f.sql16.directory.resolve(GenerationStoreFiles.REALITY + "-wal")
        Files.write(file, ByteArray(33))
        assertThrows(IllegalStateException::class.java) { readPhysical(f) }
        assertEquals(1L, recordCount())
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b1aSymlinkedSidecarRejectBeforePhysicalRead() {
        val f = fixture()
        ledger().use { it.prepareIntent(op, f.sql15, f.sql16) }
        val link = f.sql16.directory.resolve(GenerationStoreFiles.REALITY + "-wal")
        Files.createSymbolicLink(link, root.resolve("foreign-wal"))
        assertThrows(IllegalStateException::class.java) { readPhysical(f) }
        assertEquals(1L, recordCount())
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b1aFullSql15PointerAbaRejectsIntentAndPhysicalRead() {
        val f = fixture()
        ledger().use { it.prepareIntent(op, f.sql15, f.sql16) }
        val other = checkNotNull(pointer.compareAndSet(f.sql15.generationId,
            StorageGenerationId("s0b1a-aba-foreign")))
        val returned = checkNotNull(pointer.compareAndSet(other.generationId,
            f.sql15.generationId))
        assertFalse(returned == f.sql15)
        assertThrows(IllegalStateException::class.java) { readPhysical(f) }
        assertEquals(returned, pointer.read())
        assertEquals(1L, recordCount())
    }

    @Test
    fun c4j2s0b1aOwnerRevocationDuringBorrowedReadFailsAndCanResume() {
        val f = fixture()
        var allowed = true
        ledger({ allowed }).use { owner ->
            owner.prepareIntent(op, f.sql15, f.sql16)
            assertThrows(IllegalStateException::class.java) {
                owner.observeCanonicalUnderIntent(op, f.sql15, f.sql16) { fence ->
                    fence()
                    BundledSQLiteDriver().open(
                        f.sql16.directory.resolve(GenerationStoreFiles.REALITY).toString(),
                        SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
                    ).use { db ->
                        db.prepare("PRAGMA user_version").use {
                            assertTrue(it.step())
                            assertEquals(16L, it.getLong(0))
                        }
                    }
                    allowed = false
                    fence()
                }
            }
        }
        assertEquals(1L, recordCount())
        assertEquals(Household16KitchenBackupRows(), readPhysical(f))
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b1aOccupiedRootLeaseRejectsBeforeCanonicalRead() {
        val f = fixture()
        FileChannel.open(root.resolve("finance9-dev-root.lock"), WRITE).use { ch ->
            ch.lock().use {
                assertThrows(IllegalStateException::class.java) { readPhysical(f) }
            }
        }
        assertEquals(f.sql15, pointer.read())
        ledger().use { assertEquals(null, it.inspectIntent(op, f.sql15, f.sql16)) }
        assertEquals(0L, recordCount())
    }
}
