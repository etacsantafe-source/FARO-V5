package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.evidence.*
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.PayloadFingerprint
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.store.reality.KitchenRecipeRow
import ar.com.faro.v5.store.reality.KitchenIngredientRow
import ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold16StagedFilePort
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.store.reality.RealityHousehold10StagedFilePort
import ar.com.faro.v5.store.reality.RealityHousehold11NeedsRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold14ReservationRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold15ConsumptionRowsPort
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Authenticated five-store FBS2v11 recovery into isolated SQL14 with reservation rows. */
class FaroV5Household16V13StagedReplayTest {
    @TempDir lateinit var root: Path
    private val gate = MaterialWriteGateQuiescence(SingleProcessMaterialWriteGate())
    private val pointer get() = FileActiveGenerationPointer(root)
    private val crypto = FaroV5FiveStorePortableBackupCrypto()
    private val key = "w05-a2c0b3-v12-fixture-only".toCharArray()
    private val op = MaintenanceOperationId("w05-a2c0b3-v12-replay")

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val source: StagedStorageGeneration,
        val target: StagedStorageGeneration,
        val snapshot: FaroV5Household15Fbs2Snapshot,
        val evidence2: Boolean,
        val ciphertext: ByteArray,
    )

    private fun stage(id: String, origin: ActiveGenerationPointer): StagedStorageGeneration {
        val fresh = FaroV5WorkspaceV2StageOwner(root).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(StorageGenerationId(id), "w05-a2b0b3-dev-stage", 100L))
        val finance = FaroV5Finance9StagedMigration(root, gate).migrate(
            MaintenanceOperationId("w05-a2b0b3-finance-" + id),
            fresh, origin, "a".repeat(64), 1000L)
        FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(finance, pointer).close()
        return finance
    }

    private fun commercial(stage: StagedStorageGeneration) =
        stage.directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString()

    private fun observation(source: String) = CommercialPriceObservation(
        productKey = CommercialProductKey("yerba-1000"),
        merchant = CommercialMerchant("comercio-local"),
        currencyCode = CommercialCurrencyCode("ARS"),
        amountMinor = 12000L,
        sourceKind = CommercialEvidenceSourceKind.MANUAL,
        sourceRef = "manual:" + source,
        observedAtEpochMillis = 100L,
    )

    private fun knownTerms() = CommercialEvidenceTypedTerms(
        localityKind = CommercialLocalityKind.KNOWN, localityCode = "AR-SF",
        issuedAtEpochMillis = 100L,
        validFromEpochMillis = 110L,
        validUntilEpochMillis = 200L,
        presentationQuantityThousandths = 1000L,
        presentationUnit = CommercialPresentationUnit.GRAM,
        packCount = 1,
        paymentMethod = CommercialPaymentMethod.DEBIT,
        eligibility = CommercialEligibility.GENERAL,
        conditions = "Solo socios",
        promotionKind = CommercialPromotionKind.DISCOUNT_PERCENT,
        promotionValue = 1200L,
        promotionSourceRef = "manual:flyer",
    )

    private fun toEvidence2(stage: StagedStorageGeneration, withRows: Boolean) {
        if (withRows) CommercialEvidenceStore(
            fileName = commercial(stage), clock = { 100L },
            evidenceIdFactory = { CommercialEvidenceId("a2b0b3-legacy") },
        ).use {
            it.record(observation("legacy"), IdempotencyKey("a2b0b3-legacy"),
                PayloadFingerprint("c".repeat(64)))
        }
        var id = 0
        CommercialEvidenceStore(
            fileName = commercial(stage), stagedTypedTermsV2 = true,
            stagedSemanticBackupV2 = true, clock = { 300L },
            evidenceIdFactory = { CommercialEvidenceId("a2b0b3-typed-" + (++id)) },
        ).use { owner ->
            if (withRows) {
                owner.recordWithTypedTerms(
                    observation("unknown"), CommercialEvidenceTypedTerms.UNKNOWN,
                    IdempotencyKey("a2b0b3-unknown"), PayloadFingerprint("a".repeat(64)))
                owner.recordWithTypedTerms(
                    observation("known"), knownTerms(),
                    IdempotencyKey("a2b0b3-known"), PayloadFingerprint("b".repeat(64)))
            }
        }
    }

    private fun source(origin: ActiveGenerationPointer, evidence2: Boolean): StagedStorageGeneration {
        val src = stage("w05-a2b0b3-source", origin)
        val reality = src.directory.resolve(GenerationStoreFiles.REALITY)
        BundledSQLiteDriver().open(reality.toString()).use { db ->
            db.execSQL("INSERT INTO finance_budget_limit VALUES " +
                "('2026-11','Alimentos','ARS',100000,1,1000,'HUMAN')")
        }
        RealityHousehold10StagedFilePort.migrateTrustedStagedNine(reality)
        BundledSQLiteDriver().open(reality.toString()).use { db ->
            // Synthetic COMMITTED receipt exists solely inside the isolated fixture.
            // It is not a real Review/Apply ticket or productive grant.
            db.execSQL("INSERT INTO apply_attempt VALUES ('tx-kitchen','" + "1".repeat(64) + "','COMMITTED')")
            db.execSQL("INSERT INTO execution_receipt VALUES " +
                "('receipt-kitchen','tx-kitchen','" + "1".repeat(64) + "',2)")
            db.execSQL("UPDATE household_need_state SET revision=3 WHERE singleton_id=1")
            db.execSQL("INSERT INTO household_need VALUES " +
                "('need-yerba','Yerba',1000,'GRAM','NORMAL','OPEN',2,NULL)")
        }
        if (evidence2) toEvidence2(src, true)
        if (evidence2) FaroV5GenerationStoreGraph.requireSealedHousehold10Evidence2ArchiveStage(src)
        else FaroV5GenerationStoreGraph.requireSealedHousehold10ArchiveStage(src)
        return src
    }

    private fun target(origin: ActiveGenerationPointer, evidence2: Boolean): StagedStorageGeneration =
        stage("w05-a2b0b3-target", origin).also {
            if (evidence2) {
                toEvidence2(it, false)
                FaroV5GenerationStoreGraph.requireFinance9ReceiptEvidence2ArchiveStage(it, allowAuxiliary3 = false)
            } else {
                FaroV5GenerationStoreGraph.requireFinance9ReceiptArchiveStage(it, allowAuxiliary3 = false)
            }
        }

    private fun fixture(evidence2: Boolean = true): Fixture {
        val origin = checkNotNull(pointer.compareAndSet(
            null, StorageGenerationId("w05-a2b0b3-active")))
        val src = source(origin, evidence2)
        val dest = target(origin, evidence2)
        val old = FaroV5Household10ArchiveCoordinator(root, gate, {})
        val captureOp = MaintenanceOperationId("w05-a2b0b3-capture")
        val backup = BackupSetId("w05-a2b0b3-base-backup")
        val archivedBase = if (evidence2) {
            old.captureAuthenticatedEvidence2(captureOp, backup, src, origin, "5.0-dev", 3000L, key)
        } else {
            old.captureAuthenticated(captureOp, backup, src, origin, "5.0-dev", 3000L, key)
        }
        val openedBase = if (evidence2) crypto.openWithHouseholdEvidence2(archivedBase, key)
            else crypto.openWithHousehold(archivedBase, key)
        val snapshotV7 = when (val result = openedBase) {
            is FiveStoreAuthenticatedPayload.Opened -> result.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error(result.reason)
        }
        val receipt = Household11ReceiptBackupSection(3L, listOf(
            Household11ReceiptBackupRow("receipt-1", "intent-1", "purchase",
                "yerba", 7000, "UNIT", 0L, 3000L, 1L),
            Household11ReceiptBackupRow("receipt-2", "intent-2", "purchase",
                "yerba", 3000, "UNIT", 0L, 3001L, 2L),
        ))
        val payload = FaroV5Household13Fbs2Snapshot(
            FaroV5Household11Fbs2Snapshot(snapshotV7, receipt),
            listOf(Household12PurchaseBackupRow(
                "purchase", "yerba", 10_000, "UNIT", "local-human", 3_000, "MANUAL_EXPLICIT", 1,
            )),
            listOf(Household13CompensationBackupRow("undo-1", "undo-intent-1",
                "receipt-1", "purchase", 7000, "UNIT", "local-human", 3002L, 3L)),
        )
        val reserve = Household14ReservationBackupRow(
            "reserve", "reserve-intent", Household14ReservationEventType.RESERVE,
            "reserve", "yerba", "UNIT", 2_000, "local-human", 3_003L, 4L,
        )
        val release = reserve.copy(eventId = "release", intentKey = "release-intent",
            type = Household14ReservationEventType.RELEASE, quantityThousandths = 1_000,
            recordedAtMs = 3_004L, revision = 5L)
        val v11 = FaroV5Household14Fbs2Snapshot(payload, listOf(reserve, release))
        val consume = Household15ConsumptionBackupRow(
            "consume", "consume-intent", Household15ConsumptionEventType.CONSUME,
            "consume", "yerba", "UNIT", 1_000, "local-human", "manual-use",
            null, 3_005L, 3_006L, 6L,
        )
        val undo = consume.copy(
            eventId = "consume-undo", intentKey = "consume-undo-intent",
            type = Household15ConsumptionEventType.CONSUME_UNDO,
            quantityThousandths = 500, occurredAtMs = 3_007L, recordedAtMs = 3_008L, revision = 7L,
        )
        val modern = FaroV5Household15Fbs2Snapshot(v11, listOf(consume, undo))
        return Fixture(origin, src, dest, modern, evidence2, crypto.sealWithHouseholdConsumption15(modern, key))
    }

    private fun selected(f: Fixture): Fixture = f.copy(
        origin = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, f.source.descriptor.generationId,
        )),
    )
    private fun kitchen() = Household16KitchenBackupRows(
        recipes = listOf(KitchenRecipeRow(
            "recipe-event", "recipe", "local-human", 1L, KitchenRecipeChange.SAVE,
            "Yerba", 2, "tx-kitchen",
        )),
        ingredients = listOf(KitchenIngredientRow(
            "recipe-event", "local-human", 0, "yerba", HouseholdNeedUnit.UNIT, 1000, "purchase",
        )),
    )
    private fun snapshot(f: Fixture, rows: Household16KitchenBackupRows = kitchen()) =
        FaroV5Household16Fbs2Snapshot(f.snapshot, f.origin.sequence, rows)
    private fun archived(f: Fixture, rows: Household16KitchenBackupRows = kitchen()) =
        crypto.sealWithHouseholdKitchen16(snapshot(f, rows), key)
    private fun newReplay(after: (Household16StagePhase) -> Unit = {}) =
        FaroV5Household16V13StagedReplay(root, gate, {}, after)
    private fun result(f: Fixture, bytes: ByteArray, after: (Household16StagePhase) -> Unit = {}) =
        newReplay(after).restoreAuthenticatedV13(op, f.target, f.origin, bytes, key)
    private fun verified(f: Fixture) =
        FiveStoreStagedRestoreResult.StagedVerified(f.target.descriptor.generationId.value)
    private fun reality(stage: StagedStorageGeneration) = stage.directory.resolve(GenerationStoreFiles.REALITY)
    private fun bytes(stage: StagedStorageGeneration) = GenerationStoreFiles.WORKSPACE_V2.associateWith {
        Files.readAllBytes(stage.directory.resolve(it))
    }
    private fun sameBytes(stage: StagedStorageGeneration, expected: Map<String, ByteArray>) {
        expected.forEach { (name, content) ->
            assertArrayEquals(content, Files.readAllBytes(stage.directory.resolve(name)))
        }
    }
    private fun fail(f: Fixture, archive: ByteArray): FiveStoreStagedRestoreResult.Blocked =
        result(f, archive) as FiveStoreStagedRestoreResult.Blocked

    @Test
    fun authenticV13ReplaysFiveStoreBaseThenCommitsPopulatedKitchenWithoutSelecting() {
        val f = selected(fixture())
        val original = archived(f)
        val originalBytes = original.copyOf()
        val sourceBefore = bytes(f.source)
        assertEquals(verified(f), result(f, original))
        assertEquals(16L, RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(reality(f.target)))
        assertEquals(kitchen(), RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(
            reality(f.target),
        ) {})
        FileRestoreArchiveIdentity(root).requireExistingPinnedArchive(
            op, f.target.descriptor.generationId, original,
        )
        assertEquals(f.origin, pointer.read())
        sameBytes(f.source, sourceBefore)
        assertArrayEquals(originalBytes, original)
    }

    @Test
    fun populatedSql16RetryDoesNotWriteAnyOfFiveStoresOrReseal() {
        val f = selected(fixture())
        val original = archived(f)
        assertEquals(verified(f), result(f, original))
        val before = bytes(f.target)
        assertEquals(verified(f), result(f, original))
        sameBytes(f.target, before)
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun interruptionAfterMigrationResumesEmptySql16ToOriginalKitchenCommit() {
        val f = selected(fixture())
        val original = archived(f)
        val interrupted = result(f, original) { phase ->
            if (phase == Household16StagePhase.MIGRATED_SQL16) error("test injection before Kitchen")
        }
        assertEquals(FiveStoreStagedRestoreBlock.STAGED_RESTORE_FAILED,
            (interrupted as FiveStoreStagedRestoreResult.Blocked).reason)
        assertEquals(16L, RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(reality(f.target)))
        assertEquals(Household16KitchenBackupRows(),
            RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(f.target)) {})
        assertEquals(verified(f), result(f, original))
        assertEquals(kitchen(), RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(f.target)) {})
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun failureAfterKitchenCommitResumesWithoutDuplicateReceiptOrByteChanges() {
        val f = selected(fixture())
        val original = archived(f)
        val interrupted = result(f, original) { phase ->
            if (phase == Household16StagePhase.KITCHEN_VERIFIED) error("test injection after COMMIT")
        }
        assertTrue(interrupted is FiveStoreStagedRestoreResult.Blocked)
        assertEquals(kitchen(), RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(f.target)) {})
        val afterCommit = bytes(f.target)
        assertEquals(verified(f), result(f, original))
        sameBytes(f.target, afterCommit)
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun incorrectPasswordAlteredCiphertextAndV12AreRejectedWithoutWrites() {
        val f = selected(fixture())
        val original = archived(f)
        val oldV12 = crypto.sealWithHouseholdConsumption15(f.snapshot, key)
        val tampered = original.copyOf().also {
            it[it.lastIndex] = (it.last().toInt() xor 1).toByte()
        }
        val before = bytes(f.target)
        for (bytes in listOf(tampered, oldV12)) {
            assertEquals(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE, fail(f, bytes).reason)
        }
        val wrongKey = newReplay().restoreAuthenticatedV13(
            op, f.target, f.origin, original, "not-the-secret".toCharArray(),
        ) as FiveStoreStagedRestoreResult.Blocked
        assertEquals(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE, wrongKey.reason)
        sameBytes(f.target, before)
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun wrongOriginalSourceAndPointerAbaNeverMutateStage() {
        val f = fixture()
        val stale = archived(f)
        val before = bytes(f.target)
        assertEquals(FiveStoreStagedRestoreBlock.ARCHIVE_IDENTITY_CONFLICT, fail(f, stale).reason)
        val good = selected(f)
        val archive = archived(good)
        val other = checkNotNull(pointer.compareAndSet(
            good.origin.generationId, StorageGenerationId("a3b1-pointer-move"),
        ))
        val aba = checkNotNull(pointer.compareAndSet(other.generationId, good.origin.generationId))
        assertTrue(result(good, archive) is FiveStoreStagedRestoreResult.Blocked)
        assertEquals(aba, pointer.read())
        sameBytes(f.target, before)
    }

    @Test
    fun differentV13CiphertextWithSameContentCannotResumeOrReplaceThePin() {
        val f = selected(fixture())
        val original = archived(f)
        assertEquals(verified(f), result(f, original))
        val before = bytes(f.target)
        val resealed = archived(f)
        assertTrue(result(f, resealed) is FiveStoreStagedRestoreResult.Blocked)
        assertEquals(verified(f), result(f, original))
        sameBytes(f.target, before)
    }

    @Test
    fun financeDriftWithSameKitchenAndStockDeniesSql16Resume() {
        val f = selected(fixture())
        val archive = archived(f)
        assertEquals(verified(f), result(f, archive))
        BundledSQLiteDriver().open(reality(f.target).toString()).use { db ->
            db.execSQL("INSERT INTO finance_budget_limit VALUES " +
                "('2026-12','Cocina','ARS',12345,1,4500,'HUMAN')")
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                check(it.step() && it.getLong(0) == 0L)
            }
        }
        val before = bytes(f.target)
        assertEquals(kitchen(), RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(f.target)) {})
        assertTrue(result(f, archive) is FiveStoreStagedRestoreResult.Blocked)
        sameBytes(f.target, before)
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun sealedSidecarOrLostExclusiveHostCannotReplayOrSelect() {
        val f = selected(fixture())
        val archive = archived(f)
        val before = bytes(f.target)
        val wal = Files.createFile(reality(f.target).resolveSibling(GenerationStoreFiles.REALITY + "-wal"))
        assertTrue(result(f, archive) is FiveStoreStagedRestoreResult.Blocked)
        Files.delete(wal)
        var allowed = false
        assertTrue(FaroV5Household16V13StagedReplay(root, gate, { check(allowed) })
            .restoreAuthenticatedV13(op, f.target, f.origin, archive, key)
            is FiveStoreStagedRestoreResult.Blocked)
        allowed = true
        sameBytes(f.target, before)
        assertEquals(f.origin, pointer.read())
    }

    @Test
    fun originalSql15ReaderCannotOpenResultingSql16Stage() {
        val f = selected(fixture())
        val archive = archived(f)
        assertEquals(verified(f), result(f, archive))
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openValidatedHousehold15ArchiveStage(
                f.target, f.origin, true,
            ).close()
        }
        assertEquals(f.origin, pointer.read())
    }
}
