@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S0B1C2C DEV: real J1/INTENT/physical receipt fixture.
 * ONLY TEST code makes a post-pointer CAS under @TempDir.
 * Production C4J1 observes but never switches/journals/writes.
 */
class FaroV5Household16PostPointerRuntimeWitnessTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)
    private val journal get() = FileBootstrapJournal(root)
    private val operation = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val observed = FaroV5Household16Evidence2DevJournaledCutover.Status.POST_OBSERVED_DEV_ONLY
    private val blocked = FaroV5Household16Evidence2DevJournaledCutover.Status.BLOCKED

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
        val archive: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, field: String): T =
        source.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(source) as T

    private fun fixture(): Fixture {
        val prior = FaroV5Household16WalPhysicalVerifiedReceiptTest()
        prior.root = root
        val method = prior.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val f = checkNotNull(method.invoke(prior))
        val result = Fixture(member(f, "origin"), member(f, "stage"), member(f, "archive"))
        assertEquals(FileSql16WalPhysicalVerificationReceiptDev.Status.PHYSICAL_VERIFIED_DEV_ONLY,
            FaroV5GenerationStoreGraph.verifySql16CanonicalPhysicalDevOnly(
                root, result.origin, result.stage, operation, gate, { true },
            ))
        assertEquals(result.origin, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, journal.read(operation)?.phase)
        return result
    }

    /**
     * Test-only real durable transition: simulates crash AFTER pointer publish
     * but BEFORE journal SWitched. No production method makes this CAS.
     */
    private fun post(f: Fixture, phase: BootstrapPhase = BootstrapPhase.SWITCH_PREPARED):
        ActiveGenerationPointer {
        var entry = checkNotNull(journal.read(operation))
        assertEquals(BootstrapPhase.VALIDATED, entry.phase)
        val prepared = BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCH_PREPARED)
        assertTrue(journal.compareAndSet(entry, prepared))
        val selected = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, f.stage.descriptor.generationId,
        ))
        assertEquals(f.origin.sequence + 1L, selected.sequence)
        entry = prepared
        if (phase == BootstrapPhase.SWITCHED || phase == BootstrapPhase.HEALTH_VERIFIED) {
            val switched = BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCHED)
            assertTrue(journal.compareAndSet(entry, switched))
            entry = switched
        }
        if (phase == BootstrapPhase.HEALTH_VERIFIED) {
            val healthy = BootstrapTransitionPolicy.transition(entry, BootstrapPhase.HEALTH_VERIFIED)
            assertTrue(journal.compareAndSet(entry, healthy))
        }
        return selected
    }

    private fun observe(
        f: Fixture,
        op: MaintenanceOperationId = operation,
        passphrase: CharArray = key,
        foreground: () -> Boolean = { true },
        host: () -> Boolean = { true },
        before: () -> Unit = {},
        after: () -> Unit = {},
    ): FaroV5Household16Evidence2DevJournaledCutover.Outcome =
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, host, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            owner.inspectBorrowedRootPostPointerDevOnly(
                op, f.stage, f.origin, f.archive, passphrase, foreground, before, after,
            )
        }

    private fun unchanged(selected: ActiveGenerationPointer, phase: BootstrapPhase) {
        assertEquals(selected, pointer.read())
        assertEquals(phase, journal.read(operation)?.phase)
        assertFalse(checkNotNull(journal.read(operation)).materialWritesAccepted)
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, selected.generationId,
        ))
    }

    private fun receipt() = root.resolve("bootstrap/sql16-wal-physical-verified")
        .resolve("verified-" + MessageDigest.getInstance("SHA-256")
            .digest(operation.value.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') } +
            "-00000000000000000001.bin")

    @Test fun c4j2s0b1c2cCrashAfterPointerBeforeJournalRequiresFreshRuntimeWitness() {
        val f = fixture()
        val selected = post(f)
        assertEquals(observed, observe(f).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cSwitchedJournalReadsActualFiveStoresAndKitchen() {
        val f = fixture()
        val selected = post(f, BootstrapPhase.SWITCHED)
        assertEquals(observed, observe(f).status)
        unchanged(selected, BootstrapPhase.SWITCHED)
    }

    @Test fun c4j2s0b1c2cHealthVerifiedStillRejectsWriteAdmission() {
        val f = fixture()
        val selected = post(f, BootstrapPhase.HEALTH_VERIFIED)
        assertEquals(observed, observe(f).status)
        unchanged(selected, BootstrapPhase.HEALTH_VERIFIED)
    }

    @Test fun c4j2s0b1c2cRestartReobservesPhysicalReceiptWithoutNewRecord() {
        val f = fixture()
        val selected = post(f)
        val oldBytes = Files.readAllBytes(receipt())
        assertEquals(observed, observe(f).status)
        assertEquals(observed, observe(f).status)
        assertArrayEquals(oldBytes, Files.readAllBytes(receipt()))
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cValidatedSql15MustNeverBePostWitness() {
        val f = fixture()
        assertEquals(blocked, observe(f).status)
        assertEquals(f.origin, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, journal.read(operation)?.phase)
    }

    @Test fun c4j2s0b1c2cSwitchPreparedBeforeCasMustNeverBePostWitness() {
        val f = fixture()
        val entry = checkNotNull(journal.read(operation))
        assertTrue(journal.compareAndSet(entry,
            BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCH_PREPARED)))
        assertEquals(blocked, observe(f).status)
        assertEquals(f.origin, pointer.read())
    }

    @Test fun c4j2s0b1c2cForeignOperationCannotUseOriginalTicket() {
        val f = fixture()
        val selected = post(f)
        assertEquals(blocked, observe(f, op=MaintenanceOperationId("other-post-operation")).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cWrongV13PassphraseIsDenied() {
        val f = fixture()
        val selected = post(f)
        assertEquals(blocked, observe(f, passphrase="not-the-original-passphrase".toCharArray()).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cFalseForegroundIsDenied() {
        val f = fixture()
        val selected = post(f)
        assertEquals(blocked, observe(f, foreground={ false }).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cForegroundRevokedBeforeReaderIsDenied() {
        val f = fixture()
        val selected = post(f)
        var ok = true
        assertEquals(blocked, observe(f, foreground={ ok }, before={ ok=false }).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cHostRevokedBeforeReaderIsDenied() {
        val f = fixture()
        val selected = post(f)
        var ok = true
        assertEquals(blocked, observe(f, host={ ok }, before={ ok=false }).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cTargetGenerationIdAbaWithChangedSequenceStops() {
        val f = fixture()
        val selected = post(f)
        val away = checkNotNull(pointer.compareAndSet(
            selected.generationId, StorageGenerationId("post-foreign-generation")))
        val returned = checkNotNull(pointer.compareAndSet(
            away.generationId, selected.generationId))
        assertNotEquals(selected, returned)
        assertEquals(blocked, observe(f).status)
        assertEquals(returned, pointer.read())
    }

    @Test fun c4j2s0b1c2cJournalMutationDuringReaderStops() {
        val f = fixture()
        val selected = post(f)
        assertEquals(blocked, observe(f, before={
            val entry = checkNotNull(journal.read(operation))
            assertTrue(journal.compareAndSet(entry,
                BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCHED)))
        }).status)
        unchanged(selected, BootstrapPhase.SWITCHED)
    }

    @Test fun c4j2s0b1c2cCorruptedOriginalPhysicalReceiptStops() {
        val f = fixture()
        val selected = post(f)
        val bytes = Files.readAllBytes(receipt())
        bytes[8] = (bytes[8].toInt() xor 1).toByte()
        Files.write(receipt(), bytes)
        assertEquals(blocked, observe(f).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cWalMaterialFramesAreDenied() {
        val f = fixture()
        val selected = post(f)
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY+"-wal"), ByteArray(33))
        assertEquals(blocked, observe(f).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }

    @Test fun c4j2s0b1c2cOwnerRootLeaseAlreadyHeldCannotBeReacquired() {
        val f = fixture()
        val selected = post(f)
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use {
            assertThrows(IllegalStateException::class.java) { observe(f) }
        }
        assertEquals(observed, observe(f).status)
        unchanged(selected, BootstrapPhase.SWITCH_PREPARED)
    }
}
