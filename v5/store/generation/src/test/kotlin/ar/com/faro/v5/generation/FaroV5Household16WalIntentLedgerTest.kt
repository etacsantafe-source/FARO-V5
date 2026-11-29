@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** S0B0 INTENT-only receipt; J1 real test fixture, no SQLite ACTIVE admission. */
class FaroV5Household16WalIntentLedgerTest {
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
        val historical = FaroV5Household16TicketJournalPrepareTest()
        historical.root = root
        val m = historical.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val source = checkNotNull(m.invoke(historical))
        val f = Fixture(member(source, "selectedSql15"), member(source, "stage16"),
            member(source, "originalV13"))
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.authorize(op, f.sql16, f.sql15, f.archive, key) { true }.status)
        }
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        return f
    }

    private fun ledger(onPublish: () -> Unit = {}) =
        FileSql16WalIntentLedger.acquire(root, gate, { true }, onPublish)

    private fun recordsCount(): Long =
        Files.list(root.resolve("bootstrap/sql16-wal-intents")).use { stream ->
            stream.filter { it.fileName.toString().endsWith(".bin") }.count()
        }

    @Test
    fun c4j2s0b0DurableIntentSurvivesRestartAndOnlyEmptySidecarsRemainIntent() {
        val f = fixture()
        ledger().use { owner ->
            assertNull(owner.inspectIntent(op, f.sql15, f.sql16))
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                owner.prepareIntent(op, f.sql15, f.sql16).status)
        }
        assertEquals(1L, recordsCount())
        val file = f.sql16.directory.resolve(GenerationStoreFiles.REALITY)
        Files.write(file.resolveSibling(file.fileName.toString() + "-wal"), ByteArray(0))
        Files.write(file.resolveSibling(file.fileName.toString() + "-shm"), ByteArray(32768))
        ledger().use { owner ->
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                owner.inspectIntent(op, f.sql15, f.sql16)?.status)
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                owner.prepareIntent(op, f.sql15, f.sql16).status)
        }
        assertEquals(1L, recordsCount())
        assertEquals(f.sql15, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
    }

    @Test
    fun c4j2s0b0InjectedCrashAfterIntentReopensWithoutSecondRecord() {
        val f = fixture()
        ledger({ error("injected crash after atomic intent publication") }).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(1L, recordsCount())
        ledger().use { recovered ->
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                recovered.inspectIntent(op, f.sql15, f.sql16)?.status)
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY,
                recovered.prepareIntent(op, f.sql15, f.sql16).status)
        }
        assertEquals(1L, recordsCount())
    }

    @Test
    fun c4j2s0b0ForgedOrCorruptedJ1TicketRejectedBeforeIntent() {
        val f = fixture()
        val file = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        val data = Files.readAllBytes(file)
        data[16] = (data[16].toInt() xor 1).toByte()
        Files.write(file, data)
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(0L, recordsCount())
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b0Sql15PointerAbaRejectedBeforeIntent() {
        val f = fixture()
        val changed = checkNotNull(pointer.compareAndSet(
            f.sql15.generationId, StorageGenerationId("s0b0-other"),
        ))
        val returned = checkNotNull(pointer.compareAndSet(changed.generationId, f.sql15.generationId))
        assertNotEquals(f.sql15, returned)
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(0L, recordsCount())
        assertEquals(returned, pointer.read())
    }

    @Test
    fun c4j2s0b0SymlinkAndHardlinkRejectedBeforeIntent() {
        val f = fixture()
        val reality = f.sql16.directory.resolve(GenerationStoreFiles.REALITY)
        val sidecar = reality.resolveSibling(reality.fileName.toString() + "-wal")
        Files.createSymbolicLink(sidecar, root.resolve("untrusted-wal"))
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        Files.delete(sidecar)
        Files.createLink(root.resolve("aliased-reality.db"), reality)
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(0L, recordsCount())
    }

    @Test
    fun c4j2s0b0MaterialWalFramesAfterIntentRejectedWithoutPointerChange() {
        val f = fixture()
        ledger().use { it.prepareIntent(op, f.sql15, f.sql16) }
        val file = f.sql16.directory.resolve(GenerationStoreFiles.REALITY)
        Files.write(file.resolveSibling(file.fileName.toString() + "-wal"), ByteArray(33))
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.inspectIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(1L, recordsCount())
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0b0OccupiedRootLeaseNeverPublishesIntent() {
        val f = fixture()
        FileChannel.open(root.resolve("finance9-dev-root.lock"), WRITE).use { channel ->
            channel.lock().use {
                assertThrows(IllegalStateException::class.java) {
                    ledger().use { it.prepareIntent(op, f.sql15, f.sql16) }
                }
            }
        }
        ledger().use { assertNull(it.inspectIntent(op, f.sql15, f.sql16)) }
        assertEquals(0L, recordsCount())
    }

    @Test
    fun c4j2s0b0NonValidatedJournalRejectedWithoutIntention() {
        val f = fixture()
        val journal = FileBootstrapJournal(root)
        val entry = checkNotNull(journal.read(op))
        assertTrue(journal.compareAndSet(entry,
            BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCH_PREPARED)))
        ledger().use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.prepareIntent(op, f.sql15, f.sql16)
            }
        }
        assertEquals(0L, recordsCount())
        assertEquals(f.sql15, pointer.read())
    }
}
