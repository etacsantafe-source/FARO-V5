package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.evidence.CommercialEvidenceStore
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.*
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** W05-A3A1C3B0: SQL16 history is observable only as an inactive sealed five-store set. */
class FaroV5Household16SealedFiveStoreReadbackTest {
    @TempDir lateinit var root: Path
    private val gate = MaterialWriteGateQuiescence(SingleProcessMaterialWriteGate())
    private val pointer get() = FileActiveGenerationPointer(root)
    private val operation = MaintenanceOperationId("a3a1c3b0-sealed-read")
    private data class Fixture(val stage: StagedStorageGeneration, val origin: ActiveGenerationPointer)
    private fun reality(f: Fixture) = f.stage.directory.resolve(GenerationStoreFiles.REALITY)

    private fun fixture(sql16: Boolean = true, base: Path = root): Fixture {
        val selection = FileActiveGenerationPointer(base)
        val origin = checkNotNull(selection.compareAndSet(null, StorageGenerationId("a3a1c3b0-active")))
        val initial = FaroV5WorkspaceV2StageOwner(base).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(StorageGenerationId("a3a1c3b0-inactive"), "a3a1c3b0-dev", 100L))
        val stage = FaroV5Finance9StagedMigration(base, gate).migrate(
            MaintenanceOperationId("a3a1c3b0-finance"), initial, origin, "a".repeat(64), 1000L)
        FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(stage, selection).close()
        CommercialEvidenceStore(
            fileName = stage.directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString(),
            stagedTypedTermsV2 = true, stagedSemanticBackupV2 = true,
        ).close()
        val db = stage.directory.resolve(GenerationStoreFiles.REALITY)
        RealityHousehold10StagedFilePort.migrateTrustedStagedNine(db)
        RealityHousehold11StagedFilePort.migrateTrustedStagedTen(db)
        RealityHousehold12StagedFilePort.migrateTrustedStagedEleven(db) {}
        RealityHousehold13StagedFilePort.migrateTrustedStagedTwelve(db)
        RealityHousehold14StagedFilePort.migrateTrustedStagedThirteen(db) {}
        RealityHousehold15StagedFilePort.migrateTrustedStagedFourteen(db) {}
        if (sql16) RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(db) {}
        return Fixture(stage, origin)
    }

    private fun mapper() = FaroV5Household13V10StagedReplay(root, gate, {})
    private fun captured(f: Fixture) = mapper().capture(
        operation, f.stage, f.origin, true, BackupSetId("a3a1c3b0-five-store"),
        "5.0-dev", 100L, stageSixteen = true,
    )

    @Test
    fun preservesAllFiveStoreBytesAcrossSql16CaptureAndVerification() {
        val f = fixture()
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            Files.readAllBytes(f.stage.directory.resolve(it))
        }
        FaroV5GenerationStoreGraph.openValidatedHousehold16ArchiveStage(f.stage, f.origin, true).use {
            assertTrue(it.verifyHealthy())
        }
        val expected = captured(f)
        assertEquals(expected, mapper().observeForVerification(
            operation, f.stage, f.origin, expected, stageSixteen = true))
        assertEquals(Household16KitchenBackupRows(),
            RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(f)) {})
        before.forEach { (file, bytes) ->
            assertArrayEquals(bytes, Files.readAllBytes(f.stage.directory.resolve(file)))
        }
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun rejectsBothWrongDirectionSchemaOpens() {
        val sixteen = fixture()
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedHousehold15ArchiveStage(
                sixteen.stage, sixteen.origin, true).close()
        }
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageFifteen(reality(sixteen)) {}
        }
        val other = fixture(sql16 = false, base = Files.createDirectory(root.resolve("older")))
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedHousehold16ArchiveStage(
                other.stage, other.origin, true).close()
        }
    }

    @Test
    fun rejectsHotSidecarAndOriginPointerAbaWithoutPromoting() {
        val f = fixture()
        val wal = Files.createFile(reality(f).resolveSibling(GenerationStoreFiles.REALITY + "-wal"))
        assertThrows(IllegalStateException::class.java) { captured(f) }
        Files.delete(wal)
        val middle = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, StorageGenerationId("a3a1c3b0-aba")))
        val final = checkNotNull(pointer.compareAndSet(
            middle.generationId, f.origin.generationId))
        assertThrows(IllegalStateException::class.java) { captured(f) }
        assertEquals(final, pointer.read())
    }

    @Test
    fun financeDriftBreaksFiveStoreEqualityEvenWithIdenticalStock() {
        val f = fixture()
        val expected = captured(f)
        val stock = RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(reality(f)) {}
        BundledSQLiteDriver().open(reality(f).toString()).use { db ->
            db.execSQL("INSERT INTO finance_budget_limit VALUES " +
                "('2026-12','Cocina','ARS',12345,1,4500,'HUMAN')")
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                check(it.step() && it.getLong(0) == 0L)
            }
        }
        assertEquals(stock, RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(reality(f)) {})
        assertThrows(IllegalStateException::class.java) {
            mapper().observeForVerification(operation, f.stage, f.origin, expected, stageSixteen = true)
        }
        assertEquals(f.origin, pointer.read())
    }
}
