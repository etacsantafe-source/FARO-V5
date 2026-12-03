@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.evidence.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupPort
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupSnapshot
import ar.com.faro.v5.store.reality.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.channels.OverlappingFileLockException
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * C4J1 test-only bridge to the already certified SQL15 fixture.
 *
 * The historical Fixture is private to its existing test; reflection here avoids
 * editing or repeating that certified fixture implementation in product source.
 * This fixture has real journaled SQL15 tickets, NOT real Review/Apply host receipts.
 * Genuine COMMITTED host lineage is certified separately by C4P XML2.
 */
class FaroV5Household16TicketJournalPrepareTest {
    @TempDir lateinit var root: Path

    private val writeGate = SingleProcessMaterialWriteGate()
    private val gate = MaterialWriteGateQuiescence(writeGate)
    private val pointer get() = FileActiveGenerationPointer(root)
    private val crypto = FaroV5FiveStorePortableBackupCrypto()
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val op = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")

    private data class Fixture(
        val selectedSql15: ActiveGenerationPointer,
        val stage16: StagedStorageGeneration,
        val originalV13: ByteArray,
        val original: FaroV5Household16Fbs2Snapshot,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> fixtureMember(fixture: Any, name: String): T =
        fixture.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(fixture) as T

    private fun fixture(): Fixture {
        // Run the historical SQL12->SQL15 selected journal/ticket chain with its
        // real owner. Do not fake a completed SQL15 record or modify its tests.
        val priorSuite = FaroV5Household15Evidence2DevJournaledCutoverTest()
        priorSuite.root = root
        val method = priorSuite.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val older = checkNotNull(method.invoke(priorSuite))
        val selected14: ActiveGenerationPointer = fixtureMember(older, "origin")
        val target15: StagedStorageGeneration = fixtureMember(older, "target")
        val snapshot15: FaroV5Household15Fbs2Snapshot = fixtureMember(older, "snapshot")
        val archive12: ByteArray = fixtureMember(older, "ciphertext")
        val op15 = MaintenanceOperationId("w05-a2c0c2-v12-cutover")

        FaroV5Household15Evidence2DevJournaledCutover.acquire(
            root, writeGate, { true },
        ).use { owner ->
            assertEquals(
                FaroV5Household15Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND,
                owner.authorize(op15, target15, selected14, archive12, key) { true }.status,
            )
            assertEquals(
                FaroV5Household15Evidence2DevJournaledCutover.Status.ACTIVE_FIFTEEN,
                owner.start(op15, target15, selected14, archive12, key) { true }.status,
            )
        }
        val selected15 = checkNotNull(pointer.read())
        assertTrue(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, selected15))
        assertTrue(FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor(
            root, selected15, op,
        ) != null)

        // Rebind the immutable backup-set manifest under the genuine selected15
        // source pointer. This does not synthesize purchase/receipt Apply or mutate SQL15.
        val v14 = snapshot15.base
        val v13 = v14.base
        val v11 = v13.base
        val v10 = v11.base
        val aux = v10.base
        val five = aux.base
        val oldFour = five.fourStore
        val reboundFour = SemanticBackupCaptureCoordinator(
            gate,
            object : RealityBackupPort {
                override fun snapshot(): RealityBackupSnapshot = oldFour.reality
                override fun restoreOrVerify(snapshot: RealityBackupSnapshot): RealityBackupSnapshot =
                    error("J1 cannot restore Reality")
            },
            object : CommercialEvidenceBackupPort {
                override fun snapshot(): CommercialEvidenceBackupSnapshot = oldFour.commercialEvidence
                override fun restoreOrVerify(snapshot: CommercialEvidenceBackupSnapshot):
                    CommercialEvidenceBackupSnapshot = error("J1 cannot restore commercial Evidence")
            },
            object : WebEvidenceBackupPort {
                override fun snapshot(): WebEvidenceBackupSnapshot = oldFour.webEvidence
                override fun restoreOrVerify(snapshot: WebEvidenceBackupSnapshot): WebEvidenceBackupSnapshot =
                    error("J1 cannot restore Web Evidence")
            },
            object : AuxiliaryBackupPort {
                override fun snapshot(): AuxiliaryBackupSnapshot = oldFour.auxiliary
                override fun restoreOrVerify(snapshot: AuxiliaryBackupSnapshot): AuxiliaryBackupSnapshot =
                    error("J1 cannot restore Auxiliary")
            },
        ).capture(
            MaintenanceOperationId("w05-a3a1c4j1-rebind-sql15"),
            oldFour.manifest.backupSetId, selected15.generationId,
            oldFour.manifest.productVersion, oldFour.manifest.createdAtEpochMillis,
        )
        assertTrue(SemanticBackupSetIntegrity.matches(reboundFour))
        val canonical15 = snapshot15.copy(base = v14.copy(base = v13.copy(
            base = v11.copy(base = v10.copy(base = aux.copy(
                base = five.copy(fourStore = reboundFour),
            ))),
        )))
        val original = FaroV5Household16Fbs2Snapshot(
            canonical15, selected15.sequence, Household16KitchenBackupRows(),
        )
        assertTrue(original.matchesSource(selected15))
        val archived = crypto.sealWithHouseholdKitchen16(original, key)

        // Make an actual SEALED, INACTIVE stage16 and original V13 pinned restore.
        val fresh = FaroV5WorkspaceV2StageOwner(root).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(
                StorageGenerationId("c4j1-sql16-staged"),
                "w05-a3a1c4j1-dev-stage", 100L,
            ),
        )
        val stage16 = FaroV5Finance9StagedMigration(root, gate).migrate(
            MaintenanceOperationId("c4j1-finance-target"), fresh, selected15,
            "a".repeat(64), 1000L,
        )
        FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(stage16, pointer).close()
        CommercialEvidenceStore(
            fileName = stage16.directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString(),
            stagedTypedTermsV2 = true, stagedSemanticBackupV2 = true, clock = { 300L },
            evidenceIdFactory = { CommercialEvidenceId("c4j1-empty-evidence") },
        ).use {}
        FaroV5GenerationStoreGraph.requireFinance9ReceiptEvidence2ArchiveStage(
            stage16, allowAuxiliary3 = false,
        )
        assertEquals(
            FiveStoreStagedRestoreResult.StagedVerified(stage16.descriptor.generationId.value),
            FaroV5Household16V13StagedReplay(
                root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier,
            ).restoreAuthenticatedV13(op, stage16, selected15, archived, key),
        )
        val verified = FaroV5Household16PreCutoverReadback(
            root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier,
        ).verifyOnly(op, stage16, selected15, archived, key)
        assertEquals(selected15.generationId, verified.sourceGenerationId)
        assertEquals(stage16.descriptor.generationId, verified.stageGenerationId)
        assertEquals(selected15, pointer.read())
        assertFalse(Files.exists(root.resolve("bootstrap/sql16-evidence2-cutover.ticket")))
        return Fixture(selected15, stage16, archived, original)
    }

    private fun owner(
        closed: () -> Boolean = { true },
        afterTicket: () -> Unit = {},
        afterJournal: () -> Unit = {},
    ) = FaroV5Household16Evidence2DevJournaledCutover.acquire(
        root, writeGate, closed, CanonicalPreparedPlanEnvelopeVerifier,
        afterTicketPublished = afterTicket, afterJournalCreated = afterJournal,
    )

    private fun authorize(
        owner: FaroV5Household16Evidence2DevJournaledCutover,
        f: Fixture,
        archive: ByteArray = f.originalV13,
        password: CharArray = key,
        foreground: () -> Boolean = { true },
    ) = owner.authorize(op, f.stage16, f.selectedSql15, archive, password, foreground)

    private val validated get() = FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY
    private val blocked get() = FaroV5Household16Evidence2DevJournaledCutover.Status.BLOCKED
    private fun ticket() = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
    private fun journal() = FileBootstrapJournal(root)

    @Test
    fun c4j1CloseUncertaintyDoesNotReleaseOwnerOrAdvanceJournal() {
        val f = fixture()
        val primary = IllegalStateException("simulated staged readback closure uncertainty")
        primary.addSuppressed(StoreCloseUnverified(IllegalStateException("close unresolved"), AutoCloseable {}))
        var checked = 0
        val runtime = owner(afterTicket = {
            checked++
            throw primary
        })
        assertEquals(blocked, authorize(runtime, f).status)
        assertEquals(1, checked)
        assertTrue(Files.isRegularFile(ticket()))
        assertEquals(f.selectedSql15, pointer.read())
        assertNull(journal().read(op))
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage16.descriptor.generationId,
        ))
        assertEquals(blocked, runtime.inspectPrepared(op, f.stage16, f.selectedSql15, f.originalV13, key).status)
        assertThrows(OverlappingFileLockException::class.java) {
            FileDevRootLease.acquire(root.toRealPath(), SingleProcessMaterialWriteGate()).close()
        }
        assertThrows(IllegalStateException::class.java) { runtime.close() }
    }

    @Test
    fun c4j1ExactSql15OriginalV13CanOnlyValidateJournalAndPreservePointer() {
        val f = fixture()
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            Files.readAllBytes(f.stage16.directory.resolve(it))
        }
        owner().use { selected ->
            assertEquals(validated, authorize(selected, f).status)
            assertEquals(BootstrapPhase.VALIDATED, journal().read(op)?.phase)
            assertFalse(checkNotNull(journal().read(op)).materialWritesAccepted)
            assertEquals(validated, selected.inspectPrepared(op, f.stage16, f.selectedSql15, f.originalV13, key).status)
            val originalTicket = Files.readAllBytes(ticket())
            assertEquals(validated, authorize(selected, f).status)
            assertArrayEquals(originalTicket, Files.readAllBytes(ticket()))
        }
        assertEquals(f.selectedSql15, pointer.read())
        before.forEach { (name, bytes) ->
            assertArrayEquals(bytes, Files.readAllBytes(f.stage16.directory.resolve(name)))
        }
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage16.descriptor.generationId,
        ))
        assertFalse(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, f.selectedSql15))
        assertTrue(FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor(
            root, f.selectedSql15, op,
        ) != null)
    }

    @Test
    fun c4j1CrashAfterDurableTicketResumesWithoutNewTicketOrPointerSwitch() {
        val f = fixture()
        owner(afterTicket = { throw InterruptedFixture() }).use { selected ->
            assertThrows(InterruptedFixture::class.java) { authorize(selected, f) }
        }
        assertTrue(Files.exists(ticket()))
        val bytes = Files.readAllBytes(ticket())
        assertNull(journal().read(op))
        owner().use { selected ->
            assertEquals(validated, authorize(selected, f).status)
        }
        assertArrayEquals(bytes, Files.readAllBytes(ticket()))
        assertEquals(BootstrapPhase.VALIDATED, journal().read(op)?.phase)
        assertEquals(f.selectedSql15, pointer.read())
    }

    @Test
    fun c4j1CrashAfterJournalPreparingRecoversOnlyOriginalValidated() {
        val f = fixture()
        owner(afterJournal = { throw InterruptedFixture() }).use { selected ->
            assertThrows(InterruptedFixture::class.java) { authorize(selected, f) }
        }
        assertEquals(BootstrapPhase.PREPARING, journal().read(op)?.phase)
        owner().use { selected ->
            assertEquals(validated, authorize(selected, f).status)
            assertEquals(validated, selected.inspectPrepared(op, f.stage16, f.selectedSql15, f.originalV13, key).status)
        }
        assertEquals(BootstrapPhase.VALIDATED, journal().read(op)?.phase)
        assertEquals(f.selectedSql15, pointer.read())
    }

    @Test
    fun c4j1WrongPassphraseOrTamperedArchiveCannotMintTicket() {
        val f = fixture()
        val tampered = f.originalV13.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 1).toByte()
        }
        owner().use { selected ->
            assertEquals(blocked, authorize(selected, f, password = "bad-passphrase".toCharArray()).status)
            assertEquals(blocked, authorize(selected, f, archive = tampered).status)
        }
        assertFalse(Files.exists(ticket()))
        assertNull(journal().read(op))
        assertEquals(f.selectedSql15, pointer.read())
    }

    @Test
    fun c4j1SamePayloadResealWrongPointerAndRevokedForegroundFailClosed() {
        val f = fixture()
        val resealed = crypto.sealWithHouseholdKitchen16(f.original, key)
        assertFalse(f.originalV13.contentEquals(resealed))
        owner().use { selected ->
            assertEquals(blocked, authorize(selected, f, archive = resealed).status)
            assertEquals(blocked, authorize(selected, f, foreground = { false }).status)
            val stale = f.selectedSql15.copy(sequence = f.selectedSql15.sequence + 1)
            assertEquals(blocked, selected.authorize(
                op, f.stage16, stale, f.originalV13, key, { true },
            ).status)
        }
        assertFalse(Files.exists(ticket()))
        assertNull(journal().read(op))
    }

    @Test
    fun c4j1ForeignPendingJournalAndMissingSql15TicketFailClosed() {
        val f = fixture()
        owner().use { selected ->
            assertEquals(blocked, authorize(selected, f, foreground = { false }).status)
        }
        val sql15 = root.resolve("bootstrap/sql15-evidence2-cutover.ticket")
        val original = Files.readAllBytes(sql15)
        Files.delete(sql15)
        owner().use { selected -> assertEquals(blocked, authorize(selected, f).status) }
        Files.write(sql15, original)
        journal().create(BootstrapJournalEntry(
            MaintenanceOperationId("c4j1-foreign"), MaintenanceOperationKind.RESTORE,
            f.selectedSql15.generationId, StorageGenerationId("foreign-dest"), BootstrapPhase.PREPARING,
        ))
        owner().use { selected -> assertEquals(blocked, authorize(selected, f).status) }
        assertFalse(Files.exists(ticket()))
        assertEquals(f.selectedSql15, pointer.read())
    }

    @Test
    fun c4j1TicketTamperingAndConcurrentRootLeaseCannotAuthorize() {
        val f = fixture()
        owner().use { selected ->
            assertEquals(validated, authorize(selected, f).status)
            assertThrows(OverlappingFileLockException::class.java) { owner() }
        }
        val original = Files.readAllBytes(ticket())
        Files.write(ticket(), original.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 1).toByte()
        })
        owner().use { selected ->
            assertEquals(blocked, authorize(selected, f).status)
            assertEquals(blocked, selected.inspectPrepared(
                op, f.stage16, f.selectedSql15, f.originalV13, key,
            ).status)
        }
        assertEquals(f.selectedSql15, pointer.read())
    }

    @Test
    fun c4j1FullSourcePointerAbaRefusesOriginalArchiveAndDoesNotSwitch() {
        val f = fixture()
        val different = checkNotNull(pointer.compareAndSet(
            f.selectedSql15.generationId, StorageGenerationId("c4j1-aba-alt"),
        ))
        val aba = checkNotNull(pointer.compareAndSet(
            different.generationId, f.selectedSql15.generationId,
        ))
        assertNotEquals(f.selectedSql15, aba)
        owner().use { selected ->
            assertEquals(blocked, authorize(selected, f).status)
        }
        assertFalse(Files.exists(ticket()))
        assertNull(journal().read(op))
        assertEquals(aba, pointer.read())
    }

    private class InterruptedFixture : Error()
}
