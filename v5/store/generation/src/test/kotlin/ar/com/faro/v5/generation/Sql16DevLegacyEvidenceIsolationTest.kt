package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16WalIntentLedger
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.maintenance.StorageGenerationDescriptor
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

internal class Sql16DevLegacyEvidenceIsolationTest {
    @TempDir lateinit var sandbox: Path
    private val source = ActiveGenerationPointer(1, StorageGenerationId("sql15-dev"))
    private val id = MaintenanceOperationId("isolated-evidence-fixture")
    private val gate = SingleProcessMaterialWriteGate()

    // The reserved basename must deny writes even without a valid namespace marker.
    private fun root(): Path = Files.createTempDirectory(sandbox, "faro-p2-sql16-")
    private fun target(root: Path) = StagedStorageGeneration(
        StorageGenerationDescriptor(StorageGenerationId("sql16-dev"), "test-only", 0),
        root.resolve("unused-target"),
    )

    @Test fun j1WriterDeniesReservedRootBeforeForegroundAndTicket() {
        val root = root()
        var called = false
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            val result = owner.authorize(id, target(root), source, byteArrayOf(), charArrayOf()) {
                called = true
                true
            }
            assertEquals(FaroV5Household16Evidence2DevJournaledCutover.Status.BLOCKED, result.status)
            assertFalse(called)
            assertFalse(Files.exists(root.resolve("bootstrap/sql16-evidence2-cutover.ticket")))
        }
    }

    @Test fun intentWriterDeniesReservedRootThroughAlias() {
        val root = root()
        val alias = Files.createSymbolicLink(sandbox.resolve("legacy-intent-alias"), root)
        // A new owner takes a canonical root; the denial targets that actual root, not the supplied alias.
        FileSql16WalIntentLedger.acquire(alias.toRealPath(), gate, { true }).use { ledger ->
            val failure = assertThrows(IllegalStateException::class.java) {
                ledger.prepareIntent(id, source, target(root))
            }
            assertTrue(failure.message.orEmpty().contains("Legacy SQL16 evidence writer"))
            Files.list(root.resolve("bootstrap/sql16-wal-intents")).use { assertEquals(0L, it.count()) }
        }
    }

    @Test fun receiptWriterDeniesReservedRootBeforeInvokingPhysicalFence() {
        val root = root()
        var called = false
        val failure = assertThrows(IllegalStateException::class.java) {
            FileSql16WalPhysicalVerificationReceiptDev.publishOrVerify(root, id, source, target(root)) {
                called = true
            }
        }
        assertTrue(failure.message.orEmpty().contains("Legacy SQL16 evidence writer"))
        assertFalse(called)
        assertFalse(Files.exists(root.resolve("bootstrap/sql16-wal-physical-verified")))
    }
}
