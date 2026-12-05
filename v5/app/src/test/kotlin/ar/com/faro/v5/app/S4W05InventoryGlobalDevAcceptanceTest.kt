@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import ar.com.faro.v5.generation.*
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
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
import ar.com.faro.v5.surface.*
import java.util.concurrent.Executor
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
class S4W05InventoryGlobalDevAcceptanceTest {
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

    private fun fixture(includeKitchenIngredient: Boolean = false): Fixture {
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
        val initialSnapshotV7 = when (val result = openedBase) {
            is FiveStoreAuthenticatedPayload.Opened -> result.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error(result.reason)
        }
        // The first authenticated SQL12 import is deliberately empty: purchased
        // and received stock must originate from real foreground Review/Apply.
        val initialSql12 = FaroV5Household12Fbs2Snapshot(
            FaroV5Household11Fbs2Snapshot(
                initialSnapshotV7, Household11ReceiptBackupSection(0L, emptyList()),
            ),
            emptyList(),
        )
        val bytes12 = crypto.sealWithHouseholdPurchases12(initialSql12, key)
        val priorReplay = FaroV5Household12V9StagedReplay(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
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

        // A2E B7 coverage fix: genuine purchase10 and receipt7, both committed
        // through existing DEV Apply hosts on the SAME active SQL12 generation.
        val purchaseCommitted: ReviewedConversationApplyResult.Committed = S4W05ManualPurchaseDevApplyHost(
            root, selected12, writeGate, catalog, "local-human", "global-purchase-epoch",
            { "global-purchase-epoch" }, { true }, { true },
            { actor, operation, ref -> actor == "local-human" &&
                operation == HouseholdManualPurchaseReview.OPERATION && ref == "purchase" },
            { 3_000L },
        ).use { host ->
            assertTrue(runBlocking {
                host.chatSelection.createAndSelect(
                    chat, 1L, IdempotencyKey("global-create-sql12-purchase-chat"),
                )
            } is ConversationSelectionResult.Saved)
            val pending = checkNotNull(host.submit(
                chat, "global-live-purchase-ten", "purchase", "yerba", qty(10_000L),
            ))
            org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context()),
            )
        }
        val receiveCommitted: ReviewedConversationApplyResult.Committed = S4W05StockReceiveDevApplyHost(
            root, selected12, writeGate, catalog, "local-human", 11L,
            { 11L }, { true }, { true },
            { actor, operation, ref -> actor == "local-human" &&
                operation == HouseholdStockReceiveReview.OPERATION && ref == "purchase" },
            { 5_000L },
        ).use { host ->
            assertEquals(10_000L, checkNotNull(host.position("purchase")).pendingThousandths)
            val pending = checkNotNull(host.submit(
                chat, "global-live-receipt-seven", "purchase", "yerba", qty(7_000L),
            ))
            org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context()),
            ).also {
                assertEquals(3_000L, checkNotNull(host.position("purchase")).pendingThousandths)
            }
        }
        assertFalse(purchaseCommitted.receipt == receiveCommitted.receipt)

        if (includeKitchenIngredient) {
            S4W05ManualPurchaseDevApplyHost(
                root, selected12, writeGate, catalog, "local-human", "a3d-purchase-beans-epoch",
                { "a3d-purchase-beans-epoch" }, { true }, { true },
                { actor, operation, ref -> actor == "local-human" &&
                    operation == HouseholdManualPurchaseReview.OPERATION && ref == "beans-lot" },
                { 6_000L },
            ).use { host ->
                val pending = checkNotNull(host.submit(chat, "a3d-live-purchase-beans", "beans-lot", "beans", qty(5_000L)))
                assertTrue(host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context())
                    is ReviewedConversationApplyResult.Committed)
            }
            S4W05StockReceiveDevApplyHost(
                root, selected12, writeGate, catalog, "local-human", 12L,
                { 12L }, { true }, { true },
                { actor, operation, ref -> actor == "local-human" &&
                    operation == HouseholdStockReceiveReview.OPERATION && ref == "beans-lot" },
                { 7_000L },
            ).use { host ->
                val pending = checkNotNull(host.submit(chat, "a3d-live-receipt-beans", "beans-lot", "beans", qty(3_000L)))
                assertTrue(host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context())
                    is ReviewedConversationApplyResult.Committed)
            }
        }

        // Real SQL12 snapshot is captured from its CLOSED, sealed five-store
        // owner; never reconstruct purchases or receipts as synthetic FBS2 rows.
        val liveSource12 = FileStorageGenerationLayout(root).requireStaged(selected12.generationId)
        FaroV5GenerationStoreGraph.requireSealedHousehold12ArchiveStage(liveSource12, true)
        val copy12 = FileStorageGenerationLayout(root).stageWorkspaceV2(
            StorageGenerationDescriptor(StorageGenerationId("w05-a2e-live-sql12-copy"),
                "w05-a2e-authenticated-live-copy", 12_000L),
        )
        GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
            Files.copy(liveSource12.directory.resolve(name), copy12.directory.resolve(name))
        }
        FaroV5GenerationStoreGraph.requireSealedHousehold12ArchiveStage(copy12, true)
        val authenticated12 = FaroV5Household12V9StagedReplay(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
            .captureAuthenticated(
                MaintenanceOperationId("w05-a2e-live-sql12-capture"), copy12, selected12,
                true, BackupSetId("w05-a2e-live-sql12-backup"), "5.0-dev", 12_000L, key,
            )
        val liveSql12 = when (val opened = crypto.openWithHouseholdPurchases12(authenticated12, key)) {
            is FiveStoreAuthenticatedPayload.Opened -> opened.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error(opened.reason)
        }
        val livePurchase = liveSql12.purchases.single { it.purchaseRef == "purchase" }
        val liveReceipt = liveSql12.base.receipts.receipts.single { it.purchaseRef == "purchase" }
        assertEquals("purchase", livePurchase.purchaseRef)
        assertEquals("yerba", livePurchase.stockItemRef)
        assertEquals("local-human", livePurchase.confirmedBy)
        assertEquals("MANUAL_EXPLICIT", livePurchase.provenance)
        assertEquals(10_000, livePurchase.quantityThousandths)
        assertEquals("purchase", liveReceipt.purchaseRef)
        assertEquals("yerba", liveReceipt.stockItemRef)
        assertEquals(7_000, liveReceipt.quantityThousandths)
        assertEquals(if (includeKitchenIngredient) 2L else 1L, liveSql12.base.receipts.revision)
        if (includeKitchenIngredient) {
            assertEquals(5000, liveSql12.purchases.single { it.purchaseRef == "beans-lot" }.quantityThousandths)
            assertEquals(3000, liveSql12.base.receipts.receipts.single { it.purchaseRef == "beans-lot" }.quantityThousandths)
        }
        val committedInWorkspace = liveSql12.base.base.base.base.workspace.planReviews.filter {
            it.conversationId == chat && it.state == ConversationPlanReviewState.COMMITTED
        }
        assertEquals(if (includeKitchenIngredient) 4 else 2, committedInWorkspace.size)
        assertTrue(committedInWorkspace.all {
            !it.transactionId.isNullOrBlank() && !it.receiptId.isNullOrBlank()
        })
        val snapshotV7 = liveSql12.base.base
        val target13 = target(selected12, evidence2, "w05-a2b0c1-sql13-target")
        val op13 = MaintenanceOperationId("w05-a2b0c1-sql13-restore")
        val historical = FaroV5Household13Fbs2Snapshot(liveSql12.base, liveSql12.purchases, emptyList())
        val v10 = crypto.sealWithHouseholdCompensation13(historical, key)
        val replay13 = FaroV5Household13V10StagedReplay(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target13.descriptor.generationId.value),
            replay13.restoreAuthenticatedV10(op13, target13, selected12, v10, key))
        FaroV5Household13Evidence2DevJournaledCutover.acquire(root, writeGate, { true }, planVerifier = CanonicalPreparedPlanEnvelopeVerifier).use { owner ->
            assertEquals(FaroV5Household13Evidence2DevJournaledCutover.Status.AWAITING_FOREGROUND,
                owner.authorize(op13, target13, selected12, v10, key) { true }.status)
            assertEquals(FaroV5Household13Evidence2DevJournaledCutover.Status.ACTIVE_THIRTEEN,
                owner.start(op13, target13, selected12, v10, key) { true }.status)
        }
        val selected13 = checkNotNull(pointer.read())
        assertTrue(FaroV5Household13Evidence2DevJournaledCutover.hasCompletedSelection(root, selected13))
        val target14 = target(selected13, evidence2, "w05-a2b0c1-sql14-target")
        val payload = FaroV5Household14Fbs2Snapshot(historical, emptyList())
        val v11 = crypto.sealWithHouseholdReservations14(payload, key)
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target14.descriptor.generationId.value),
            FaroV5Household14V11StagedReplay(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier).restoreAuthenticatedV11(op14, target14, selected13, v11, key))
        FaroV5Household14Evidence2DevJournaledCutover.acquire(root, writeGate, { true }, planVerifier = CanonicalPreparedPlanEnvelopeVerifier).use { previous ->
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
        val modern = FaroV5Household15Fbs2Snapshot(rebased14, emptyList())
        val v12 = crypto.sealWithHouseholdConsumption15(modern, key)
        val target15 = target(selected14, evidence2, "w05-a2c0c2-sql15-target")
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target15.descriptor.generationId.value),
            FaroV5Household15V12StagedReplay(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier).restoreAuthenticatedV12(
                op, target15, selected14, v12, key))
        val evidence = FaroV5Household15PreCutoverReadback(root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier).verifyOnly(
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
        root, writeGate, { true }, fault, healthy, planVerifier = CanonicalPreparedPlanEnvelopeVerifier,
        afterSwitchPrepared = prepared,
    )

    private fun authorize(owner: FaroV5Household15Evidence2DevJournaledCutover, f: Fixture) =
        owner.authorize(op, f.target, f.origin, f.ciphertext, key) { true }

    private fun start(owner: FaroV5Household15Evidence2DevJournaledCutover, f: Fixture) =
        owner.start(op, f.target, f.origin, f.ciphertext, key) { true }

    private val chat = ConversationId("reservation15-dev-chat")
    private val catalog = BuiltInContractCatalog.create()
    private fun prepareSelection(includeKitchenIngredient: Boolean = false): ActiveGenerationPointer {
        val fixture = fixture(includeKitchenIngredient)
        owner().use {
            check(authorize(it, fixture).status == awaitForeground)
            check(start(it, fixture).status == active)
        }
        return checkNotNull(pointer.read()).also {
            check(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, it))
        }
    }

    internal data class A3DKitchenSource(
        val selected: ActiveGenerationPointer, val chat: ConversationId, val gate: SingleProcessMaterialWriteGate,
    )

    internal fun prepareAuthenticSourceForA3D(): A3DKitchenSource {
        val selected = prepareSelection(includeKitchenIngredient = true)
        open(selected).use { host ->
            select(host)
            commit(host, "a3d-reserve-two-real", HouseholdStockReservationAction.RESERVE, 2_000L)
        }
        return A3DKitchenSource(selected, chat, writeGate)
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
            host.chatSelection.select(chat, IdempotencyKey("global-select-existing-sql15"))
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


    private fun assertFrame(
        physical: Long, reserved: Long, consumed: Long, pending: Long,
        required: Set<FaroV5StockUiMovement>,
    ) {
        val grant = FaroV5StockReadGrant("local-human", 10)
        S4W05StockReadDevBinding.afterForegroundClick(
            root, grant, writeGate, Executor { it.run() }, { true },
        ).use { view ->
            val ready = org.junit.jupiter.api.Assertions.assertInstanceOf(
                FaroV5StockUiState.Ready::class.java, view.state.value,
            )
            assertEquals(
                FaroV5StockUiPosition("yerba", FaroV5StockUiUnit.UNIT,
                    physical, reserved, consumed, pending),
                ready.positions.single(),
            )
            val movements = ready.history.map { it.movement }.toSet()
            assertTrue(movements.containsAll(required), "Missing events: " + (required - movements))
        }
    }

    private fun approveAny(port: ConversationReviewPort, pending: ConversationPlanReviewSnapshot) =
        (runBlocking { port.decide(
            ConversationPlanReviewIntent.Approve(pending.context()),
            IdempotencyKey("global-approve-" + pending.reviewId),
        ) } as ConversationReviewDecision.Saved).review

    private fun consumptionRef(localId: String): String =
        "w05:consume:" + CanonicalHashBuilder.domain("w05.stock.consume.principal")
            .string("principal", "local-human").sha256Hex().take(32) + ":" +
            CanonicalHashBuilder.domain("w05.stock.consume.intent")
                .string("principal", "local-human").string("request", localId).sha256Hex()

    @Test
    fun authenticatedTenSevenThreeThenRealSql15ReserveConsumeUndoReleaseToUi() {
        // REAL SQL12->13->14->15 journaled cutovers: no installed COMPLETED fixture.
        // Purchase10/receive7 ran through real SQL12 Apply; sealed five-store capture
        // retains COMMITTED Workspace receipts through genuine SQL12->15 cutovers.
        val selected = prepareSelection()
        val receiptMovement = setOf(FaroV5StockUiMovement.RECEIPT)
        assertFrame(7_000L, 0L, 0L, 3_000L, receiptMovement)
        val reservationRef: String
        val reservedReceipt: ReviewedConversationApplyResult.Committed
        open(selected).use { host ->
            select(host)
            val before = checkNotNull(host.position("yerba", HouseholdNeedUnit.UNIT))
            assertEquals(7_000L, before.physicalNetThousandths)
            assertEquals(0L, before.reservedThousandths)
            reservedReceipt = commit(
                host, "global-reserve-two", HouseholdStockReservationAction.RESERVE, 2_000L,
            )
            reservationRef = reservationOrigin(host, reservedReceipt)
            assertEquals(reservedReceipt,
                host.executeAfterExplicitConfirmation(reservedReceipt.review.context()))
            assertNull(host.submit(chat, "oversubscription",
                HouseholdStockReservationAction.RESERVE, "yerba", qty(5_001L)))
        }
        assertFrame(7_000L, 2_000L, 0L, 3_000L,
            receiptMovement + FaroV5StockUiMovement.RESERVE)
        val consumptionId = "global-consume-one"
        val consumed = S4W05StockConsumptionDevApplyHost(
            root, selected, writeGate, catalog, "local-human", 11L,
            { 11L }, { true }, { true },
            { who, operation, item -> who == "local-human" &&
                operation == HouseholdStockConsumptionReview.OPERATION && item == "yerba" },
            { 9_000L },
        ).use { host ->
            assertTrue(runBlocking {
                host.chatSelection.select(chat, IdempotencyKey("global-select-consumption15"))
            } is ConversationSelectionResult.Saved)
            val pending = checkNotNull(host.submit(
                chat, consumptionId, "yerba", qty(1_000L), "purchase",
            ))
            org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context()),
            )
        }
        assertFalse(consumed.receipt == reservedReceipt.receipt)
        assertFrame(6_000L, 2_000L, 1_000L, 3_000L, receiptMovement +
            setOf(FaroV5StockUiMovement.RESERVE, FaroV5StockUiMovement.CONSUME))
        val ref = consumptionRef(consumptionId)
        val undone = S4W05StockConsumptionUndoDevApplyHost(
            root, selected, writeGate, catalog, "local-human", 11L,
            { 11L }, { true }, { true },
            { who, operation, item -> who == "local-human" &&
                operation == OperationId("undo.execute") && item == ref },
            { 10_000L },
        ).use { host ->
            val pending = checkNotNull(host.submitUndo(
                consumed.review.context(), "global-undo-one",
            ))
            org.junit.jupiter.api.Assertions.assertInstanceOf(
                ReviewedConversationApplyResult.Committed::class.java,
                host.executeAfterExplicitConfirmation(approveAny(host.reviewDecisions, pending).context()),
            )
        }
        assertFalse(undone.receipt == consumed.receipt)
        assertFrame(7_000L, 2_000L, 0L, 3_000L, receiptMovement +
            setOf(FaroV5StockUiMovement.RESERVE, FaroV5StockUiMovement.CONSUME,
                FaroV5StockUiMovement.CONSUME_UNDO))
        val released = open(selected).use { host ->
            commit(host, "global-release-two",
                HouseholdStockReservationAction.RELEASE, 2_000L, reservationRef)
        }
        assertFalse(released.receipt == undone.receipt)
        assertFrame(7_000L, 0L, 0L, 3_000L,
            setOf(FaroV5StockUiMovement.RECEIPT, FaroV5StockUiMovement.RESERVE,
                FaroV5StockUiMovement.CONSUME, FaroV5StockUiMovement.CONSUME_UNDO,
                FaroV5StockUiMovement.RELEASE))

        // Reopening uses REAL selected full pointer, unlike a synthetic ticket.
        val grant = FaroV5StockReadGrant("local-human", 10)
        var current: FaroV5StockReadGrant? = grant
        val readHost = FaroV5Household15DevStockReadHost(
            root, selected, writeGate, grant, { current }, { 100_000L },
        )
        val verified = org.junit.jupiter.api.Assertions.assertInstanceOf(
            FaroV5StockReadResult.Verified::class.java, readHost.read(),
        )
        assertEquals(7_000L, verified.positions.single().availableThousandths)
        current = null
        assertEquals(FaroV5StockReadResult.Hidden.DENIED, readHost.read())
        current = grant
        val alternate = StorageGenerationId("global-inventory-aba-alt")
        checkNotNull(pointer.compareAndSet(selected.generationId, alternate))
        checkNotNull(pointer.compareAndSet(alternate, selected.generationId))
        assertEquals(FaroV5StockReadResult.Hidden.STALE, readHost.read())
    }


    @Test
    fun realSql15PurchaseReceiptLineageSurvivesOriginalV13ToInactiveSql16() {
        // C4P: NEVER synthesize purchase/receive COMMITTED. fixture() runs the real
        // SQL12 Review/Approve/Apply hosts and certifies SQL13/SQL14 ancestry.
        val f = fixture()
        owner().use { owner ->
            assertEquals(awaitForeground, authorize(owner, f).status)
            assertEquals(active, start(owner, f).status)
        }
        val selected15 = checkNotNull(pointer.read())
        assertTrue(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, selected15))
        val existing = f.snapshot
        val v14 = existing.base
        val v13 = v14.base
        val v11 = v13.base
        val v10 = v11.base
        val aux = v10.base
        val five = aux.base
        val originalFour = five.fourStore
        val commits = five.workspace.planReviews.filter {
            it.state == ConversationPlanReviewState.COMMITTED
        }
        // These are the real Workspace COMMITTED records generated by actual
        // dev host Apply, NOT manually INSERTed records for Kitchen fixtures.
        assertEquals(2, commits.size)
        assertTrue(commits.all { !it.transactionId.isNullOrBlank() && !it.receiptId.isNullOrBlank() })
        assertEquals("purchase", v13.purchases.single().purchaseRef)
        assertEquals(10_000, v13.purchases.single().quantityThousandths)
        assertEquals(7_000, v11.receipts.receipts.single().quantityThousandths)

        // Rebind the canonical FBS1 origin to the genuinely selected SQL15
        // pointer. Do not modify actual source DB, Workspace or historic rows.
        val reboundFour = SemanticBackupCaptureCoordinator(
            gate,
            object : RealityBackupPort {
                override fun snapshot(): RealityBackupSnapshot = originalFour.reality
                override fun restoreOrVerify(snapshot: RealityBackupSnapshot): RealityBackupSnapshot =
                    error("C4P cannot restore Reality")
            },
            object : CommercialEvidenceBackupPort {
                override fun snapshot(): CommercialEvidenceBackupSnapshot = originalFour.commercialEvidence
                override fun restoreOrVerify(snapshot: CommercialEvidenceBackupSnapshot):
                    CommercialEvidenceBackupSnapshot = error("C4P cannot restore Evidence")
            },
            object : WebEvidenceBackupPort {
                override fun snapshot(): WebEvidenceBackupSnapshot = originalFour.webEvidence
                override fun restoreOrVerify(snapshot: WebEvidenceBackupSnapshot):
                    WebEvidenceBackupSnapshot = error("C4P cannot restore Web")
            },
            object : AuxiliaryBackupPort {
                override fun snapshot(): AuxiliaryBackupSnapshot = originalFour.auxiliary
                override fun restoreOrVerify(snapshot: AuxiliaryBackupSnapshot):
                    AuxiliaryBackupSnapshot = error("C4P cannot restore Auxiliary")
            },
        ).capture(
            MaintenanceOperationId("w05-a3a1c4p-rebind-real-sql15"),
            originalFour.manifest.backupSetId, selected15.generationId,
            originalFour.manifest.productVersion, originalFour.manifest.createdAtEpochMillis,
        )
        assertTrue(SemanticBackupSetIntegrity.matches(reboundFour))
        val canonical15 = existing.copy(base = v14.copy(base = v13.copy(
            base = v11.copy(base = v10.copy(base = aux.copy(
                base = five.copy(fourStore = reboundFour),
            ))),
        )))
        val canonical16 = FaroV5Household16Fbs2Snapshot(
            canonical15, selected15.sequence,
            ar.com.faro.v5.store.reality.Household16KitchenBackupRows(),
        )
        assertTrue(canonical16.matchesSource(selected15))
        val originalV13 = crypto.sealWithHouseholdKitchen16(canonical16, key)
        val operation = MaintenanceOperationId("w05-a3a1c4p-real-v13-stage")
        val stage16 = target(selected15, true, "w05-a3a1c4p-sql16-stage")

        assertEquals(
            FiveStoreStagedRestoreResult.StagedVerified(stage16.descriptor.generationId.value),
            FaroV5Household16V13StagedReplay(
                root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier,
            ).restoreAuthenticatedV13(operation, stage16, selected15, originalV13, key),
        )
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith { file ->
            Files.readAllBytes(stage16.directory.resolve(file))
        }
        val proof = FaroV5Household16PreCutoverReadback(
            root, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier,
        ).verifyOnly(operation, stage16, selected15, originalV13, key)
        assertEquals(selected15.generationId, proof.sourceGenerationId)
        assertEquals(stage16.descriptor.generationId, proof.stageGenerationId)
        before.forEach { (name, bytes) ->
            assertTrue(bytes.contentEquals(Files.readAllBytes(stage16.directory.resolve(name))))
        }
        assertEquals(selected15, pointer.read())
        assertTrue(FaroV5Household15Evidence2DevJournaledCutover.hasCompletedSelection(root, selected15))
        assertFalse(Files.exists(root.resolve("bootstrap/sql16-evidence2-cutover.ticket")))
        assertTrue(FileBootstrapJournal(root).pending().isEmpty())
    }
}
