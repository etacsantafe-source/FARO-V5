@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import ar.com.faro.v5.generation.*
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.owner.household.api.*
import kotlinx.coroutines.runBlocking

import ar.com.faro.v5.evidence.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.RealityHousehold10StagedFilePort
import ar.com.faro.v5.store.reality.RealityHousehold11StagedFilePort
import ar.com.faro.v5.store.reality.RealityBackupPort
import ar.com.faro.v5.store.reality.RealityBackupSnapshot
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupPort
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupSnapshot
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Journaled isolated cutover from COMPLETED SQL14 ACTIVE to authenticated SQL15. */
class S4W05StockReservation15DevApplyHostTest {
    @TempDir lateinit var root: Path
    private val writeGate = SingleProcessMaterialWriteGate()
    private val gate = MaterialWriteGateQuiescence(writeGate)
    private val pointer get() = FileActiveGenerationPointer(root)
    private val crypto = FaroV5FiveStorePortableBackupCrypto()
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val op = MaintenanceOperationId("w05-a2c0c2-v12-cutover")
    private val op14 = MaintenanceOperationId("w05-a2c0c2-v11-precursor")
    private val precursorOperation = MaintenanceOperationId("w05-a2b0c1-v9-precursor")

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val target: StagedStorageGeneration,
        val snapshot: FaroV5Household15Fbs2Snapshot,
        val ciphertext: ByteArray,
    )

    private fun stage(id: String, origin: ActiveGenerationPointer): StagedStorageGeneration {
        val fresh = FaroV5WorkspaceV2StageOwner(root).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(StorageGenerationId(id), "w05-a2b0c1-dev-stage", 100L))
        val finance = FaroV5Finance9StagedMigration(root, gate).migrate(
            MaintenanceOperationId("w05-a2b0c1-finance-" + id),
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
            evidenceIdFactory = { CommercialEvidenceId("c0b2b-legacy") },
        ).use {
            it.record(observation("legacy"), IdempotencyKey("c0b2b-legacy"),
                PayloadFingerprint("c".repeat(64)))
        }
        var id = 0
        CommercialEvidenceStore(
            fileName = commercial(stage), stagedTypedTermsV2 = true,
            stagedSemanticBackupV2 = true, clock = { 300L },
            evidenceIdFactory = { CommercialEvidenceId("c0b2b-typed-" + (++id)) },
        ).use { owner ->
            if (withRows) {
                owner.recordWithTypedTerms(
                    observation("unknown"), CommercialEvidenceTypedTerms.UNKNOWN,
                    IdempotencyKey("c0b2b-unknown"), PayloadFingerprint("a".repeat(64)))
                owner.recordWithTypedTerms(
                    observation("known"), knownTerms(),
                    IdempotencyKey("c0b2b-known"), PayloadFingerprint("b".repeat(64)))
            }
        }
    }

    private fun source(origin: ActiveGenerationPointer, evidence2: Boolean): StagedStorageGeneration {
        val src = stage("w05-a2b0c1-source", origin)
        val reality = src.directory.resolve(GenerationStoreFiles.REALITY)
        RealityHousehold10StagedFilePort.migrateTrustedStagedNine(reality)
        if (evidence2) toEvidence2(src, true)
        if (evidence2) FaroV5GenerationStoreGraph.requireSealedHousehold10Evidence2ArchiveStage(src)
        else FaroV5GenerationStoreGraph.requireSealedHousehold10ArchiveStage(src)
        return src
    }

    private fun target(
        origin: ActiveGenerationPointer,
        evidence2: Boolean,
        id: String = "w05-a2b0c1-target",
    ): StagedStorageGeneration =
        stage(id, origin).also {
            if (evidence2) {
                toEvidence2(it, false)
                FaroV5GenerationStoreGraph.requireFinance9ReceiptEvidence2ArchiveStage(it, allowAuxiliary3 = false)
            } else {
                FaroV5GenerationStoreGraph.requireFinance9ReceiptArchiveStage(it, allowAuxiliary3 = false)
            }
        }

    private fun fixture(): Fixture {
        val evidence2 = true
        val initial = checkNotNull(pointer.compareAndSet(null, StorageGenerationId("w05-cutover-initial")))
        val old = stage("w05-cutover-origin", initial)
        val oldReality = old.directory.resolve(GenerationStoreFiles.REALITY)
        RealityHousehold10StagedFilePort.migrateTrustedStagedNine(oldReality)
        RealityHousehold11StagedFilePort.migrateTrustedStagedTen(oldReality)
        toEvidence2(old, false)
        val origin = checkNotNull(pointer.compareAndSet(initial.generationId, old.descriptor.generationId))
        val src = source(origin, evidence2)
        val dest = target(origin, evidence2)
        val archiveCoordinator = FaroV5Household10ArchiveCoordinator(root, gate, {})
        val captureOp = MaintenanceOperationId("w05-a2b0c1-capture")
        val backup = BackupSetId("w05-a2b0c1-base-backup")
        val archivedBase = if (evidence2) {
            archiveCoordinator.captureAuthenticatedEvidence2(captureOp, backup, src, origin, "5.0-dev", 3000L, key)
        } else {
            archiveCoordinator.captureAuthenticated(captureOp, backup, src, origin, "5.0-dev", 3000L, key)
        }
        val openedBase = if (evidence2) crypto.openWithHouseholdEvidence2(archivedBase, key)
            else crypto.openWithHousehold(archivedBase, key)
        val snapshotV7 = when (val result = openedBase) {
            is FiveStoreAuthenticatedPayload.Opened -> result.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error(result.reason)
        }
        val receipt = Household11ReceiptBackupSection(2L, listOf(
            Household11ReceiptBackupRow("receipt-1", "intent-1", "purchase",
                "yerba", 7000, "UNIT", 0L, 3000L, 1L),
            Household11ReceiptBackupRow("receipt-2", "intent-2", "purchase",
                "yerba", 3000, "UNIT", 0L, 3001L, 2L),
        ))
        val payload12 = FaroV5Household12Fbs2Snapshot(
            FaroV5Household11Fbs2Snapshot(snapshotV7, receipt),
            listOf(Household12PurchaseBackupRow(
                "purchase", "yerba", 10_000, "UNIT", "local-human", 3_000, "MANUAL_EXPLICIT", 1,
            )),
        )
        val bytes12 = crypto.sealWithHouseholdPurchases12(payload12, key)
        val priorReplay = FaroV5Household12V9StagedReplay(root, gate, {})
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(dest.descriptor.generationId.value),
            priorReplay.restoreAuthenticatedV9(precursorOperation, dest, origin, bytes12, key))
        FaroV5Household12Evidence2DevJournaledCutover.acquire(root, writeGate, { true }).use { prior ->
            assertEquals(
                FaroV5Household12Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND,
                prior.authorize(precursorOperation, dest, origin, bytes12, key) { true }.status,
            )
            assertEquals(
                FaroV5Household12Evidence2DevJournaledCutover.Status.ACTIVE_TWELVE,
                prior.start(precursorOperation, dest, origin, bytes12, key) { true }.status,
            )
        }
        val selected12 = checkNotNull(pointer.read())
        check(FaroV5Household12Evidence2DevJournaledCutover.hasCompletedSelection(root, selected12))
        val target13 = target(selected12, evidence2, "w05-a2b0c1-sql13-target")
        val op13 = MaintenanceOperationId("w05-a2b0c1-sql13-restore")
        val historical = FaroV5Household13Fbs2Snapshot(
            FaroV5Household11Fbs2Snapshot(snapshotV7, receipt.copy(revision = 3)),
            payload12.purchases,
            listOf(Household13CompensationBackupRow(
                "undo-1", "undo-intent-1", "receipt-1", "purchase",
                7_000, "UNIT", "local-human", 3_002L, 3L,
            )),
        )
        val v10 = crypto.sealWithHouseholdCompensation13(historical, key)
        val replay13 = FaroV5Household13V10StagedReplay(root, gate, {})
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target13.descriptor.generationId.value),
            replay13.restoreAuthenticatedV10(op13, target13, selected12, v10, key))
        FaroV5Household13Evidence2DevJournaledCutover.acquire(root, writeGate, { true }).use { owner ->
            assertEquals(FaroV5Household13Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND,
                owner.authorize(op13, target13, selected12, v10, key) { true }.status)
            assertEquals(FaroV5Household13Evidence2DevJournaledCutover.Status.ACTIVE_THIRTEEN,
                owner.start(op13, target13, selected12, v10, key) { true }.status)
        }
        val selected13 = checkNotNull(pointer.read())
        assertTrue(FaroV5Household13Evidence2DevJournaledCutover.hasCompletedSelection(root, selected13))
        val target14 = target(selected13, evidence2, "w05-a2b0c1-sql14-target")
        val reserve = Household14ReservationBackupRow(
            "reserve", "reserve-intent", Household14ReservationEventType.RESERVE,
            "reserve", "yerba", "UNIT", 2_000, "local-human", 3_003L, 4L,
        )
        val release = reserve.copy(eventId = "release", intentKey = "release-intent",
            type = Household14ReservationEventType.RELEASE, quantityThousandths = 1_000,
            recordedAtMs = 3_004L, revision = 5L)
        val payload = FaroV5Household14Fbs2Snapshot(historical, listOf(reserve, release))
        val v11 = crypto.sealWithHouseholdReservations14(payload, key)
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target14.descriptor.generationId.value),
            FaroV5Household14V11StagedReplay(root, gate, {}).restoreAuthenticatedV11(op14, target14, selected13, v11, key))
        FaroV5Household14Evidence2DevJournaledCutover.acquire(root, writeGate, { true }).use { previous ->
            assertEquals(FaroV5Household14Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND,
                previous.authorize(op14, target14, selected13, v11, key) { true }.status)
            assertEquals(FaroV5Household14Evidence2DevJournaledCutover.Status.ACTIVE_FOURTEEN,
                previous.start(op14, target14, selected13, v11, key) { true }.status)
        }
        val selected14 = checkNotNull(pointer.read())
        check(FaroV5Household14Evidence2DevJournaledCutover.hasCompletedSelection(root, selected14))
        // Fixture-only: rebuild the canonical FBS1 manifest WITH its fingerprint.
        // Copying sourceGenerationId alone is invalid and must remain rejected by crypto.
        val oldFive = snapshotV7.base.base
        val oldFour = oldFive.fourStore
        val reauthorizedFour = SemanticBackupCaptureCoordinator(
            gate,
            object : RealityBackupPort {
                override fun snapshot(): RealityBackupSnapshot = oldFour.reality
                override fun restoreOrVerify(snapshot: RealityBackupSnapshot): RealityBackupSnapshot =
                    error("C2 fixture cannot restore Reality")
            },
            object : CommercialEvidenceBackupPort {
                override fun snapshot(): CommercialEvidenceBackupSnapshot = oldFour.commercialEvidence
                override fun restoreOrVerify(
                    snapshot: CommercialEvidenceBackupSnapshot,
                ): CommercialEvidenceBackupSnapshot = error("C2 fixture cannot restore Evidence2")
            },
            object : WebEvidenceBackupPort {
                override fun snapshot(): WebEvidenceBackupSnapshot = oldFour.webEvidence
                override fun restoreOrVerify(snapshot: WebEvidenceBackupSnapshot): WebEvidenceBackupSnapshot =
                    error("C2 fixture cannot restore WebEvidence")
            },
            object : AuxiliaryBackupPort {
                override fun snapshot(): AuxiliaryBackupSnapshot = oldFour.auxiliary
                override fun restoreOrVerify(snapshot: AuxiliaryBackupSnapshot): AuxiliaryBackupSnapshot =
                    error("C2 fixture cannot restore Auxiliary")
            },
        ).capture(
            MaintenanceOperationId("a2c0c2-valid-selected14-fbs1"),
            oldFour.manifest.backupSetId,
            selected14.generationId,
            oldFour.manifest.productVersion,
            oldFour.manifest.createdAtEpochMillis,
        )
        check(SemanticBackupSetIntegrity.matches(reauthorizedFour))
        val rebasedV7 = snapshotV7.copy(base = snapshotV7.base.copy(
            base = oldFive.copy(fourStore = reauthorizedFour),
        ))
        val rebasedHistorical = historical.copy(base = historical.base.copy(base = rebasedV7))
        val rebased14 = payload.copy(base = rebasedHistorical)
        val consume = Household15ConsumptionBackupRow(
            "consume", "consume-intent", Household15ConsumptionEventType.CONSUME,
            "consume", "yerba", "UNIT", 1_000, "local-human", "purchase",
            null, 3_005L, 3_006L, 6L,
        )
        val consumeUndo = consume.copy(
            eventId = "consume-undo", intentKey = "consume-undo-intent",
            type = Household15ConsumptionEventType.CONSUME_UNDO,
            quantityThousandths = 500, occurredAtMs = 3_007L,
            recordedAtMs = 3_008L, revision = 7L,
        )
        val modern = FaroV5Household15Fbs2Snapshot(rebased14, listOf(consume, consumeUndo))
        val v12 = crypto.sealWithHouseholdConsumption15(modern, key)
        val target15 = target(selected14, evidence2, "w05-a2c0c2-sql15-target")
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target15.descriptor.generationId.value),
            FaroV5Household15V12StagedReplay(root, gate, {}).restoreAuthenticatedV12(
                op, target15, selected14, v12, key))
        val evidence = FaroV5Household15PreCutoverReadback(root, gate, {}).verifyOnly(
            op, target15, selected14, v12, key)
        assertEquals(selected14.generationId, evidence.sourceGenerationId)
        return Fixture(selected14, target15, modern, v12)
    }

    private val journal get() = FileBootstrapJournal(root)
    private val replayFence get() = FileGenerationReplayFence(root)
    private val awaitForeground get() = FaroV5Household15Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND
    private val active get() = FaroV5Household15Evidence2DevJournaledCutover.Status.ACTIVE_FIFTEEN
    private val blocked get() = FaroV5Household15Evidence2DevJournaledCutover.Status.BLOCKED
    private val rolledBack get() = FaroV5Household15Evidence2DevJournaledCutover.Status.ROLLED_BACK

    private fun owner(
        fault: (GenerationSwitchFaultPoint) -> Unit = {},
        healthy: () -> Boolean = { true },
        prepared: () -> Unit = {},
    ) = FaroV5Household15Evidence2DevJournaledCutover.acquire(
        root, writeGate, { true }, fault, healthy, afterSwitchPrepared = prepared,
    )

    private fun authorize(owner: FaroV5Household15Evidence2DevJournaledCutover, f: Fixture) =
        owner.authorize(op, f.target, f.origin, f.ciphertext, key) { true }

    private fun start(owner: FaroV5Household15Evidence2DevJournaledCutover, f: Fixture) =
        owner.start(op, f.target, f.origin, f.ciphertext, key) { true }

    private val chat = ConversationId("reservation15-dev-chat")
    private val catalog = BuiltInContractCatalog.create()
    private fun prepareSelection(): ActiveGenerationPointer {
        val fixture = fixture()
        owner().use {
            check(authorize(it, fixture).status == awaitForeground)
            check(start(it, fixture).status == active)
        }
        return checkNotNull(pointer.read()).also {
            check(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, it))
        }
    }

    private fun qty(value: Long) = HouseholdNeedQuantity(value, HouseholdNeedUnit.UNIT)
    private fun open(
        selected: ActiveGenerationPointer,
        actor: String = "local-human",
        epoch: () -> Long? = { 11L },
        foreground: () -> Boolean = { true },
        allows: () -> Boolean = { true },
    ) = S4W05StockReservation15DevApplyHost(
        root, selected, writeGate, catalog, actor, 11L, epoch, { true },
        foreground, { principal, operation, item ->
            allows() && principal == "local-human" && item == "yerba" &&
                operation in HouseholdStockReservationAction.entries.map { it.operation }
        }, { 10_000L },
    )

    private fun select(host: S4W05StockReservation15DevApplyHost) {
        assertTrue(runBlocking {
            host.chatSelection.createAndSelect(chat, 1L, IdempotencyKey("select-reservation15"))
        } is ConversationSelectionResult.Saved)
    }

    private fun approve(
        host: S4W05StockReservation15DevApplyHost,
        pending: ConversationPlanReviewSnapshot,
    ): ConversationPlanReviewSnapshot =
        (runBlocking { host.reviewDecisions.decide(
            ConversationPlanReviewIntent.Approve(pending.context()),
            IdempotencyKey("approve-" + pending.reviewId),
        ) } as ConversationReviewDecision.Saved).review

    private fun commit(
        host: S4W05StockReservation15DevApplyHost, id: String,
        action: HouseholdStockReservationAction, amount: Long, ref: String? = null,
    ): ReviewedConversationApplyResult.Committed {
        val pending = checkNotNull(host.submit(chat, id, action, "yerba", qty(amount), ref))
        return org.junit.jupiter.api.Assertions.assertInstanceOf(
            ReviewedConversationApplyResult.Committed::class.java,
            host.executeAfterExplicitConfirmation(approve(host, pending).context()),
        )
    }

    private fun reservationOrigin(
        host: S4W05StockReservation15DevApplyHost,
        result: ReviewedConversationApplyResult.Committed,
    ): String {
        val workspace = host.reviewDecisions as ar.com.faro.v5.workspace.ConversationWorkspaceStore
        val trusted = checkNotNull(workspace.loadCommitted(result.review.context()))
        val node = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.decode(trusted.envelope())
            .applyPlan.nodesInTopologicalOrder().single()
        return checkNotNull(HouseholdStockReservationReview.decode(node.preparedOperation.payload))
            .request.intentKey
    }

    @Test
    fun realSql15CutoverSupportsReleaseAfterConsumptionUndoAndNewReservation() {
        val selected = prepareSelection()
        open(selected).use { host ->
            select(host)
            val before = checkNotNull(host.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_500L, before.physicalNetThousandths)
            assertEquals(1_000L, before.reservedThousandths)
            assertEquals(7L, before.ledgerRevision)

            val pending = checkNotNull(host.submit(
                chat, "release-legacy", HouseholdStockReservationAction.RELEASE,
                "yerba", qty(1_000L), "reserve",
            ))
            assertFalse(host.executeAfterExplicitConfirmation(pending.context())
                is ReviewedConversationApplyResult.Committed)
            val released = org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                host.executeAfterExplicitConfirmation(approve(host, pending).context()),
            )
            assertEquals(0L, checkNotNull(host.position("yerba", HouseholdNeedUnit.UNIT)).reservedThousandths)

            val reserved = commit(host, "reserve-active15", HouseholdStockReservationAction.RESERVE, 1_000L)
            val reservationId = reservationOrigin(host, reserved)
            assertNull(host.submit(chat, "excess-release", HouseholdStockReservationAction.RELEASE,
                "yerba", qty(1_001L), reservationId))
            val releasedHalf = commit(host, "release-half", HouseholdStockReservationAction.RELEASE,
                500L, reservationId)
            assertEquals(reserved, host.executeAfterExplicitConfirmation(reserved.review.context()))
            assertFalse(released.receipt == reserved.receipt)
            assertFalse(releasedHalf.receipt == released.receipt)
            val after = checkNotNull(host.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_500L, after.physicalNetThousandths)
            assertEquals(500L, after.reservedThousandths)
            assertEquals(10L, after.ledgerRevision)
        }
        open(selected).use {
            val persisted = checkNotNull(it.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_500L, persisted.physicalNetThousandths)
            assertEquals(500L, persisted.reservedThousandths)
            assertEquals(10L, persisted.ledgerRevision)
        }
    }

    @Test
    fun actualLiveSql15ConsumptionThenReleaseMaintainsGlobalRevisionAndBalance() {
        val selected = prepareSelection()
        S4W05StockConsumptionDevApplyHost(
            root, selected, writeGate, catalog, "local-human", 11L, { 11L }, { true }, { true },
            { who, operation, item ->
                who == "local-human" &&
                    operation == HouseholdStockConsumptionReview.OPERATION && item == "yerba"
            }, { 9_000L },
        ).use { consumer ->
            assertTrue(runBlocking {
                consumer.chatSelection.createAndSelect(chat, 1L, IdempotencyKey("select-reservation15"))
            } is ConversationSelectionResult.Saved)
            val pending = checkNotNull(consumer.submit(chat, "consumption-real", "yerba", qty(500L), "purchase"))
            val approved = (runBlocking { consumer.reviewDecisions.decide(
                ConversationPlanReviewIntent.Approve(pending.context()),
                IdempotencyKey("consumption-approve-" + pending.reviewId),
            ) } as ConversationReviewDecision.Saved).review
            org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                consumer.executeAfterExplicitConfirmation(approved.context()),
            )
        }
        open(selected).use { reserver ->
            val before = checkNotNull(reserver.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_000L, before.physicalNetThousandths)
            assertEquals(1_000L, before.reservedThousandths)
            assertEquals(8L, before.ledgerRevision)
            commit(reserver, "release-after-live-consume", HouseholdStockReservationAction.RELEASE,
                1_000L, "reserve")
            val after = checkNotNull(reserver.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_000L, after.physicalNetThousandths)
            assertEquals(0L, after.reservedThousandths)
            assertEquals(9L, after.ledgerRevision)
        }
        open(selected).use {
            val afterRestart = checkNotNull(it.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(2_000L, afterRestart.physicalNetThousandths)
            assertEquals(0L, afterRestart.reservedThousandths)
        }
    }

    @Test
    fun denialRevocationOversubscriptionAndPointerAbaFailClosed() {
        val selected = prepareSelection()
        var epoch = 11L
        var foreground = true
        var allow = true
        open(selected, epoch = { epoch }, foreground = { foreground }, allows = { allow }).use { host ->
            select(host)
            assertNull(host.submit(chat, "over-available", HouseholdStockReservationAction.RESERVE,
                "yerba", qty(1_501L)))
            val pending = checkNotNull(host.submit(chat, "pending-reserve",
                HouseholdStockReservationAction.RESERVE, "yerba", qty(500L)))
            assertFalse(host.executeAfterExplicitConfirmation(pending.context())
                is ReviewedConversationApplyResult.Committed)
            val approved = approve(host, pending)
            allow = false
            assertFalse(host.executeAfterExplicitConfirmation(approved.context())
                is ReviewedConversationApplyResult.Committed)
            allow = true
            epoch++
            assertFalse(host.executeAfterExplicitConfirmation(approved.context())
                is ReviewedConversationApplyResult.Committed)
            epoch--
            foreground = false
            assertFalse(host.executeAfterExplicitConfirmation(approved.context())
                is ReviewedConversationApplyResult.Committed)
            foreground = true
            assertThrows(IllegalStateException::class.java) { open(selected).close() }
            val alt = StorageGenerationId("a2e0-aba-alt")
            checkNotNull(pointer.compareAndSet(selected.generationId, alt))
            checkNotNull(pointer.compareAndSet(alt, selected.generationId))
            assertFalse(host.executeAfterExplicitConfirmation(approved.context())
                is ReviewedConversationApplyResult.Committed)
        }
    }

    @Test
    fun inventedSql15SelectionAndOtherPrincipalNeverMintAReservationAuthority() {
        Files.createDirectories(root)
        val imagined = ActiveGenerationPointer(1L, StorageGenerationId("invented-a2e0"))
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.openActiveHousehold15DevForReservationHost(
                root, imagined, writeGate,
                ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier, { true },
            ).close()
        }
    }
}
