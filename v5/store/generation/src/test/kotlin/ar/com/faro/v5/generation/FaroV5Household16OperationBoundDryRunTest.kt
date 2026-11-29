@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** S0B1C0: operation-bound physical dry run only, NEVER an ACTIVE16 switch grant. */
class FaroV5Household16OperationBoundDryRunTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val operation = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val pointer get() = FileActiveGenerationPointer(root)
    private val ok = FaroV5GenerationStoreGraph.Companion.Sql16OperationBoundDryRunStatus
        .OPERATION_BOUND_DRY_RUN_DEV_ONLY

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, name: String): T =
        source.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(source) as T

    /** Reuse original J1 -> SQL15/SQL16 canonical fixture; do not rerun old tests. */
    private fun fixture(): Fixture {
        val certified = FaroV5Household16WalPhysicalVerifiedReceiptTest()
        certified.root = root
        val make = certified.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val raw = checkNotNull(make.invoke(certified))
        return Fixture(member(raw, "origin"), member(raw, "stage"))
    }

    private fun publish(f: Fixture) {
        assertEquals(
            FileSql16WalPhysicalVerificationReceiptDev.Status.PHYSICAL_VERIFIED_DEV_ONLY,
            FaroV5GenerationStoreGraph.verifySql16CanonicalPhysicalDevOnly(
                root, f.origin, f.stage, operation, gate, { true },
            ),
        )
    }

    private fun dryRun(
        f: Fixture,
        op: MaintenanceOperationId = operation,
        owner: () -> Boolean = { true },
        before: () -> Unit = {},
        after: () -> Unit = {},
    ): FaroV5GenerationStoreGraph.Companion.Sql16OperationBoundDryRunStatus =
        FaroV5GenerationStoreGraph.inspectSql16OperationBoundDryRunDevOnly(
            root, f.origin, f.stage, op, gate, owner, before, after,
        )

    private fun receiptFiles(): List<Path> {
        val dir = root.resolve("bootstrap/sql16-wal-physical-verified")
        if (Files.notExists(dir, NOFOLLOW_LINKS)) return emptyList()
        return Files.list(dir).use { it.toList() }
    }

    private fun assertUnswitched(f: Fixture) {
        assertEquals(f.origin, pointer.read())
        val entry = checkNotNull(FileBootstrapJournal(root).read(operation))
        assertEquals(BootstrapPhase.VALIDATED, entry.phase)
        assertFalse(entry.materialWritesAccepted)
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage.descriptor.generationId,
        ))
    }

    @Test
    fun c4j2s0b1c0FivePhysicalStoresStayBoundToOriginalVerifiedReceipt() {
        val f = fixture()
        publish(f)
        val bytes = Files.readAllBytes(receiptFiles().single())
        assertEquals(ok, dryRun(f))
        assertEquals(1, receiptFiles().size)
        assertArrayEquals(bytes, Files.readAllBytes(receiptFiles().single()))
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0MissingReceiptStopsWithoutFabricatingOne() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertTrue(receiptFiles().isEmpty())
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0RestartRepeatedReadOnlyNeverIssuesAnotherReceipt() {
        val f = fixture()
        publish(f)
        assertEquals(ok, dryRun(f))
        assertEquals(ok, dryRun(f))
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0ChangedReceiptIsRejectedBeforeOpeningTarget() {
        val f = fixture()
        publish(f)
        val receipt = receiptFiles().single()
        val bytes = Files.readAllBytes(receipt)
        bytes[8] = (bytes[8].toInt() xor 1).toByte()
        Files.write(receipt, bytes, WRITE)
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0ForeignOperationDoesNotReuseValidReceipt() {
        val f = fixture()
        publish(f)
        assertThrows(IllegalStateException::class.java) {
            dryRun(f, op = MaintenanceOperationId("w05-a3a1c4j2s0b1c0-foreign"))
        }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0FullSql15PointerAbaIsRejected() {
        val f = fixture()
        publish(f)
        val away = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, StorageGenerationId("s0b1c0-foreign"),
        ))
        val back = checkNotNull(pointer.compareAndSet(
            away.generationId, f.origin.generationId,
        ))
        assertNotEquals(f.origin, back)
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertEquals(back, pointer.read())
        assertEquals(1, receiptFiles().size)
    }

    @Test
    fun c4j2s0b1c0RevokedOwnerBeforePhysicalReadCannotPass() {
        val f = fixture()
        publish(f)
        var admitted = true
        assertThrows(IllegalStateException::class.java) {
            dryRun(f, owner = { admitted }, before = { admitted = false })
        }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0RevokedOwnerAfterPhysicalReadCannotPass() {
        val f = fixture()
        publish(f)
        var admitted = true
        assertThrows(IllegalStateException::class.java) {
            dryRun(f, owner = { admitted }, after = { admitted = false })
        }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0OccupiedRootLeaseStopsTheEntireDryRun() {
        val f = fixture()
        publish(f)
        FileChannel.open(root.resolve("finance9-dev-root.lock"), WRITE).use { ch ->
            ch.lock().use {
                assertThrows(IllegalStateException::class.java) { dryRun(f) }
            }
        }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0MaterialWalFrameInvalidatesOriginalReceipt() {
        val f = fixture()
        publish(f)
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-wal"),
            ByteArray(33))
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0MutatedJ1TicketCannotBeRepairedByDryRun() {
        val f = fixture()
        publish(f)
        val ticket = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        val bytes = Files.readAllBytes(ticket)
        bytes[16] = (bytes[16].toInt() xor 1).toByte()
        Files.write(ticket, bytes, WRITE)
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }

    @Test
    fun c4j2s0b1c0SymlinkedSqliteSidecarCannotBeAdmitted() {
        val f = fixture()
        publish(f)
        Files.createSymbolicLink(
            f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-journal"),
            root.resolve("fake-rollback-journal"),
        )
        assertThrows(IllegalStateException::class.java) { dryRun(f) }
        assertEquals(1, receiptFiles().size)
        assertUnswitched(f)
    }
}
