@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.RealityStore
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** S0B1C1: read-only ACTIVE-compatible SQL16 profile; never pointer promotion. */
class FaroV5Household16ActiveCompatibleReaderTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val operation = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val pointer get() = FileActiveGenerationPointer(root)
    private val ok = FaroV5GenerationStoreGraph.Companion.Sql16ActiveCompatibleReadStatus
        .ACTIVE_COMPATIBLE_READ_DRY_RUN_DEV_ONLY

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(value: Any, field: String): T =
        value.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(value) as T

    private fun fixture(): Fixture {
        val source = FaroV5Household16WalPhysicalVerifiedReceiptTest()
        source.root = root
        val factory = source.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val raw = checkNotNull(factory.invoke(source))
        return Fixture(member(raw, "origin"), member(raw, "stage"))
    }

    private fun publish(f: Fixture) {
        assertEquals(FileSql16WalPhysicalVerificationReceiptDev.Status.PHYSICAL_VERIFIED_DEV_ONLY,
            FaroV5GenerationStoreGraph.verifySql16CanonicalPhysicalDevOnly(
                root, f.origin, f.stage, operation, gate, { true },
            ))
    }

    private fun read(
        f: Fixture,
        op: MaintenanceOperationId = operation,
        owner: () -> Boolean = { true },
        before: () -> Unit = {},
        after: () -> Unit = {},
    ) = FaroV5GenerationStoreGraph.inspectSql16ActiveCompatibleReaderDryRunDevOnly(
        root, f.origin, f.stage, op, gate, owner, before, after,
    )

    private fun assertNotSwitched(f: Fixture) {
        assertEquals(f.origin, pointer.read())
        val entry = checkNotNull(FileBootstrapJournal(root).read(operation))
        assertEquals(BootstrapPhase.VALIDATED, entry.phase)
        assertFalse(entry.materialWritesAccepted)
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage.descriptor.generationId,
        ))
    }

    @Test
    fun c4j2s0b1c1ActiveCompatibleSql16ReadsOriginalFiveStoresAndKitchen() {
        val f = fixture()
        publish(f)
        assertEquals(ok, read(f))
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1RestartRereadsAndDoesNotSwitchOrWrite() {
        val f = fixture()
        publish(f)
        assertEquals(ok, read(f))
        assertEquals(ok, read(f))
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1MissingReceiptFailsBeforeActiveProfileRead() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) { read(f) }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1FalseOwnerCannotBorrowReceipt() {
        val f = fixture()
        publish(f)
        assertThrows(IllegalStateException::class.java) { read(f, owner = { false }) }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1RevocationBeforeActiveConnectionStops() {
        val f = fixture()
        publish(f)
        var owner = true
        assertThrows(IllegalStateException::class.java) {
            read(f, owner = { owner }, before = { owner = false })
        }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1RevocationAfterActiveConnectionStops() {
        val f = fixture()
        publish(f)
        var owner = true
        assertThrows(IllegalStateException::class.java) {
            read(f, owner = { owner }, after = { owner = false })
        }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1ForeignOperationCannotSelectSameTarget() {
        val f = fixture()
        publish(f)
        assertThrows(IllegalStateException::class.java) {
            read(f, op = MaintenanceOperationId("w05-a3a1c4j2s0b1c1-foreign"))
        }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1FullPointerSequenceAbaIsRefused() {
        val f = fixture()
        publish(f)
        val away = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, StorageGenerationId("s0b1c1-foreign"),
        ))
        val back = checkNotNull(pointer.compareAndSet(
            away.generationId, f.origin.generationId,
        ))
        assertNotEquals(back, f.origin)
        assertThrows(IllegalStateException::class.java) { read(f) }
        assertEquals(back, pointer.read())
    }

    @Test
    fun c4j2s0b1c1WalWithMaterialFramesFailsClosed() {
        val f = fixture()
        publish(f)
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-wal"),
            ByteArray(33))
        assertThrows(IllegalStateException::class.java) { read(f) }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1SidecarSymlinkIsNotAllowed() {
        val f = fixture()
        publish(f)
        Files.createSymbolicLink(
            f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-journal"),
            root.resolve("forged-journal"),
        )
        assertThrows(IllegalStateException::class.java) { read(f) }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1Stage16AndActiveReaderCannotShareOneRealityStore() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) {
            RealityStore(f.stage.directory.resolve(GenerationStoreFiles.REALITY).toString(),
                planningStage8 = true, materialWriteGate = gate,
                householdStage16ReadOnly = true, householdActive16DevReadOnly = { true })
        }
        assertNotSwitched(f)
    }

    @Test
    fun c4j2s0b1c1ActiveReaderCannotEnableAnyStockWriter() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) {
            RealityStore(f.stage.directory.resolve(GenerationStoreFiles.REALITY).toString(),
                planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { true },
                householdStockConsumptionWritableDev = true)
        }
        assertNotSwitched(f)
    }
}
