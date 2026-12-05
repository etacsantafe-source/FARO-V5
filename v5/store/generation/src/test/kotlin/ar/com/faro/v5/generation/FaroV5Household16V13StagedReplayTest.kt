package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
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
import kotlin.coroutines.startCoroutine
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

    private data class UndoArchiveFixture(
        val original: ActiveGenerationPointer,
        val ciphertext: ByteArray,
        val receiptId: String,
        val exported: Path,
        val originalFiles: Map<String, ByteArray>,
    )

    private fun undoArchiveFromRealExport(): UndoArchiveFixture {
        val exported = Path.of(checkNotNull(System.getenv("FARO_W06_RECOVERY_FIXTURE")))
        val (id, rawSeq) = Files.readAllLines(exported.resolve("source.txt")).also { check(it.size == 2) }
        val original = ActiveGenerationPointer(rawSeq.toLong(), StorageGenerationId(id))
        check(original.sequence in 1L..64L)
        val from = exported.resolve("five-stores")
        val archiveRoot = Files.createDirectory(root.resolve("isolated-undo-archive-fixture"))
        val archivedPointer = FileActiveGenerationPointer(archiveRoot)
        val isolated = checkNotNull(archivedPointer.compareAndSet(null, StorageGenerationId("undo-archive-isolated-pointer")))
        val archived = FaroV5WorkspaceV2StageOwner(archiveRoot).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(original.generationId, "isolated-undo-copy-only", 100L))
        val originalFiles = GenerationStoreFiles.WORKSPACE_V2.associateWith { name ->
            val file = from.resolve(name)
            check(Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS) && Files.size(file) in 1L..8_388_608L)
            check(listOf("-wal", "-shm", "-journal").all { Files.notExists(from.resolve(name + it)) })
            Files.readAllBytes(file).also { Files.write(archived.directory.resolve(name), it) }
        }
        fun pinned() { check(archivedPointer.read() == isolated) }
        val verifier = ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
        val combined = FaroV5Household13V10StagedReplay(archiveRoot, gate, ::pinned, planVerifier = verifier)
            .capture(op, archived, isolated, true, BackupSetId("w06-authenticated-undo-stage"), "undo-dev", 900L, stageSixteen = true)
        val kitchen = RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(archived), ::pinned)
        val snapshot = FaroV5Household16Fbs2Snapshot(
            FaroV5Household15Fbs2Snapshot(FaroV5Household14Fbs2Snapshot(combined, emptyList()), emptyList()),
            original.sequence, kitchen,
        )
        check(snapshot.matchesSource(original))
        check(snapshot.fiveStores.fourStore.reality.domain.entries.single().provenanceLabel.orEmpty().startsWith("w06:v2:"))
        val r = snapshot.fiveStores.fourStore.reality.committedReceipts.single()
        val ciphertext = crypto.sealWithHouseholdKitchen16(snapshot, key)
        var previous: ActiveGenerationPointer? = null
        for (n in 1L..original.sequence) {
            val idAt = if (n == original.sequence) original.generationId else StorageGenerationId("undo-history-" + n)
            previous = checkNotNull(pointer.compareAndSet(previous?.generationId, idAt))
        }
        check(previous == original)
        return UndoArchiveFixture(original, ciphertext, r.receiptId, from, originalFiles)
    }

    @Test
    fun w06UndoAuthStageKeepsRealCommitAndAllFiveStores(@TempDir out: Path) {
        val fixture = undoArchiveFromRealExport()
        val receiver = target(fixture.original, evidence2 = true)
        val restoreGate = SingleProcessMaterialWriteGate()
        val made = FileDevRootLease.acquire(root, restoreGate).use { lock ->
            FaroV5W06DevUndoStaging(ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier)
                .authenticateAndStage(lock, restoreGate, op, receiver, fixture.original, fixture.ciphertext, key, out)
        }
        assertEquals(fixture.original, pointer.read())
        val marker = made.root.resolve(".w06-undo-stage-ready")
        assertEquals(listOf("FARO_W06_UNDO_READY_DEV_V1", made.archiveSha256, made.pinSha256), Files.readAllLines(marker))
        val readySha = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(marker))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        assertEquals(made.readySealSha256, readySha)
        assertEquals(fixture.original.generationId.value, made.selection.sourceGeneration)
        assertEquals(fixture.original.sequence, made.selection.sourceSequence)
        assertEquals(receiver.descriptor.generationId.value, made.selection.targetGeneration)
        val stage = made.root.resolve("stage")
        val names = GenerationStoreFiles.WORKSPACE_V2
        Files.list(stage).use { files -> assertEquals(names.toSet(), files.map { it.fileName.toString() }.toList().toSet()) }
        for (name in names) {
            assertArrayEquals(fixture.originalFiles.getValue(name), Files.readAllBytes(fixture.exported.resolve(name)))
            if (name != GenerationStoreFiles.REALITY)
                assertArrayEquals(Files.readAllBytes(receiver.directory.resolve(name)), Files.readAllBytes(stage.resolve(name)))
        }
        BundledSQLiteDriver().open(reality(receiver).toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI).use { original ->
            original.prepare("PRAGMA user_version").use { assertTrue(it.step()); assertEquals(16L, it.getLong(0)) }
        }
        val gate = SingleProcessMaterialWriteGate()
        FileDevRootLease.acquireExisting(made.root, gate).use { lease ->
            lease.withBorrowed(made.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, made.selection, made.pinSha256)
                val file = witness.requireCurrentRealityFile(gate, made.selection)
                BundledSQLiteDriver().open(file.toUri().toString() + "?mode=ro&immutable=1",
                    SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI).use { db ->
                    fun count(sql: String) = db.prepare(sql).use { check(it.step()); it.getLong(0) }
                    assertEquals(17L, count("PRAGMA user_version"))
                    assertEquals(1L, count("SELECT count(*) FROM household_confirmed_purchase"))
                    assertEquals(1L, count("SELECT count(*) FROM finance_entry WHERE kind='EXPENSE'"))
                    assertEquals(0L, count("SELECT count(*) FROM finance_apply_grant"))
                    assertEquals(0L, count("SELECT count(*) FROM w06_undo_bundle"))
                    db.prepare("SELECT receipt_id FROM execution_receipt").use {
                        assertTrue(it.step()); assertEquals(fixture.receiptId, it.getText(0)); assertFalse(it.step())
                    }
                }
            }
        }
        val rejectedRoot = Files.createTempDirectory(out, "faro-w06-undo-stage-neg-").toRealPath()
        val rejectedStage = Files.createDirectory(rejectedRoot.resolve("stage"))
        for (name in names) Files.copy(stage.resolve(name), rejectedStage.resolve(name))
        FileDevRootLease.acquire(rejectedRoot, gate).use { lease ->
            lease.withBorrowed(rejectedRoot, gate) {
                val hot = rejectedStage.resolve("reality.db-wal")
                Files.write(hot, byteArrayOf(1))
                assertThrows(IllegalStateException::class.java) {
                    lease.publishFreshW06UndoStagePin(gate, made.selection)
                }
                Files.delete(hot)
                val path = rejectedStage.resolve("reality.db")
                Files.delete(path)
                Files.createSymbolicLink(path, stage.resolve("reality.db"))
                assertThrows(IllegalStateException::class.java) {
                    lease.publishFreshW06UndoStagePin(gate, made.selection)
                }
                assertTrue(Files.notExists(rejectedRoot.resolve(".w06-undo-stage-pin")))
            }
        }
    }

    @Test
    fun w06UndoAuthStageRejectsBadArchiveAndSequenceWithoutPublishing(@TempDir out: Path) {
        val fixture = undoArchiveFromRealExport()
        val receiver = target(fixture.original, evidence2 = true)
        val before = bytes(receiver)
        val leaseGate = SingleProcessMaterialWriteGate()
        val stager = FaroV5W06DevUndoStaging(ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier)
        FileDevRootLease.acquire(root, leaseGate).use { lock ->
            val changed = fixture.ciphertext.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            assertThrows(IllegalStateException::class.java) {
                stager.authenticateAndStage(lock, leaseGate, op, receiver, fixture.original, changed, key, out)
            }
            assertThrows(IllegalStateException::class.java) {
                stager.authenticateAndStage(lock, leaseGate, op, receiver,
                    fixture.original.copy(sequence = fixture.original.sequence + 1L), fixture.ciphertext, key, out)
            }
        }
        Files.list(out).use { assertTrue(it.toList().isEmpty()) }
        sameBytes(receiver, before)
        assertEquals(fixture.original, pointer.read())
    }

    private fun <T> syncUndo(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : kotlin.coroutines.Continuation<T> {
            override val context = kotlin.coroutines.EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return checkNotNull(result).getOrThrow()
    }

    private fun draftUndoOnRestoredWorkspace(
        engine: ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession,
        workspace: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
    ): Pair<ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.OriginHandle,
            ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot> {
        val chat = checkNotNull(workspace.snapshot().workspace.activeConversationId)
        val original = syncUndo { workspace.reviews(chat) }.single()
        assertEquals(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPLYING, original.state)
        val origin = checkNotNull(engine.observeOriginal("w06-human", original.context()))
        val observed = syncUndo { workspace.reviews(chat) }.single()
        assertEquals(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.COMMITTED, observed.state)
        assertEquals(original.transactionId, observed.receipt?.transactionId)
        val draft = checkNotNull(engine.draft(origin))
        val timeline = checkNotNull(syncUndo { workspace.readTimeline(chat) })
        val plan = ar.com.faro.v5.kernel.runtime.PreparedPlan.of(*draft.nodes.toTypedArray())
        val envelope = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.encode(plan)
        val row = syncUndo { workspace.createPlanReview(ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest(
            chat, draft.key.value, timeline.authorityToken, timeline.revision, plan.planFingerprint,
            draft.summary, envelope, IdempotencyKey("undo-live-stage-new-review"))) }
            as ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult.Saved
        val approved = syncUndo { workspace.decide(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewIntent.Approve(row.review.context()),
            IdempotencyKey("undo-live-stage-approve-review")) } as ar.com.faro.v5.kernel.contracts.ConversationReviewDecision.Saved
        assertEquals(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED, approved.review.state)
        assertFalse(original.reviewId == approved.review.reviewId)
        return origin to approved.review
    }

    private fun authenticatedUndoForRun(out: Path): Triple<FaroV5W06DevUndoStaging, FaroV5W06DevUndoStaging.Prepared, UndoArchiveFixture> {
        val fixture = undoArchiveFromRealExport()
        val receiver = target(fixture.original, evidence2 = true)
        val gate = SingleProcessMaterialWriteGate()
        val stager = FaroV5W06DevUndoStaging(ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier)
        val stage = FileDevRootLease.acquire(root, gate).use {
            stager.authenticateAndStage(it, gate, op, receiver, fixture.original, fixture.ciphertext, key, out)
        }
        return Triple(stager, stage, fixture)
    }

    @Test
    fun w06UndoFullStageReconcilesAndReversesBothOwners(@TempDir out: Path) {
        val (stager, stage, fixture) = authenticatedUndoForRun(out)
        val catalog = ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create()
        var hAsked = false
        var fAsked = false
        lateinit var undoContext: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext
        lateinit var originalContext: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext
        val now = System.currentTimeMillis()
        stager.withPreparedUndo(stage, catalog, ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode, { now }) { engine, workspace ->
            val (origin, approved) = draftUndoOnRestoredWorkspace(engine, workspace)
            val checks = ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.OwnerChecks(
                { request -> hAsked = true; request.principal == "w06-human" && request.purchaseRef == "w06-purchase" &&
                    request.receipt.receiptId.value == fixture.receiptId &&
                    request.target.id == stage.selection.targetGeneration && request.target.sequence == stage.selection.targetSequence },
                { request -> fAsked = true; request.accountId == "w06-cash" && request.currency == "ARS" &&
                    request.amountMinor == 125L && request.fingerprint == approved.planFingerprint &&
                    request.receipt.receiptId.value == fixture.receiptId },
            )
            val result = engine.apply(origin, approved.context(), checks)
                as ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.Result.Committed
            assertTrue(hAsked && fAsked)
            assertEquals("w06-purchase", result.projection.purchaseRef)
            assertTrue(result.projection.purchaseVoided)
            assertEquals("w06-cash", result.projection.accountId)
            assertEquals(125L, result.projection.reversedMinor)
            assertEquals(0L, result.projection.netExpenseMinor)
            assertEquals(fixture.receiptId, result.projection.originalReceipt.value)
            assertEquals(result.receipt.receiptId, result.projection.undoReceipt)
            val restored = syncUndo { workspace.reviews(approved.conversationId) }
            assertEquals(2, restored.size)
            assertTrue(restored.all { it.state == ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.COMMITTED })
            assertEquals(2, restored.map { it.receipt!!.receiptId }.distinct().size)
            undoContext = result.review.context()
            originalContext = restored.single { it.reviewId != result.review.reviewId }.context()
        }
        stager.withPreparedUndo(stage, catalog, ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode,
            { error("projection cannot use a new grant clock") }) { engine, _ ->
            val proof = checkNotNull(engine.readCommittedProjection("w06-human", originalContext, undoContext))
            assertTrue(proof.purchaseVoided)
            assertEquals(0L, proof.netExpenseMinor)
            assertEquals(fixture.receiptId, proof.originalReceipt.value)
        }
        assertUndoStageCounts(stage, fixture, expectedUndo = 1L)
    }

    @Test
    fun w06UndoFullStageRejectsMissingFinanceAuthorityWithoutAnAttempt(@TempDir out: Path) {
        val (stager, stage, fixture) = authenticatedUndoForRun(out)
        val catalog = ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create()
        var fAsked = false
        val now = System.currentTimeMillis()
        stager.withPreparedUndo(stage, catalog, ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode, { now }) { engine, workspace ->
            val (origin, approved) = draftUndoOnRestoredWorkspace(engine, workspace)
            val checks = ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.OwnerChecks(
                { it.purchaseRef == "w06-purchase" }, { fAsked = true; false },
            )
            val denied = engine.apply(origin, approved.context(), checks)
                as ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.Result.Denied
            assertTrue(fAsked)
            assertEquals("finance_permission_missing", denied.code)
            assertEquals(approved, syncUndo { workspace.reviews(approved.conversationId) }.single { it.reviewId == approved.reviewId })
        }
        assertUndoStageCounts(stage, fixture, expectedUndo = 0L)
        val marker = stage.root.resolve(".w06-undo-stage-ready")
        Files.writeString(marker, "fixture invalidated READY")
        assertThrows(IllegalStateException::class.java) {
            stager.withPreparedUndo(stage, catalog, ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode) { _, _ ->
                error("unverified ready seal admitted")
            }
        }
        assertUndoStageCounts(stage, fixture, expectedUndo = 0L)
    }


    @Test
    fun w07IntegratedRestoresBothOwnersAndReturnsOnAuthenticatedCopy(@TempDir out: Path) {
        val (stager, stage, fixture) = authenticatedUndoForRun(out)
        val catalog = ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create()
        val codec = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
        lateinit var sourceContext: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext
        lateinit var undoContext: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext
        stager.withPreparedUndo(stage, catalog, codec::decode, { 200L }) { engine, ws ->
            val chat = checkNotNull(ws.snapshot().workspace.activeConversationId)
            val original = syncUndo { ws.reviews(chat) }.single()
            assertEquals(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.COMMITTED, original.state)
            val receipt = checkNotNull(original.receipt)
            assertEquals(fixture.receiptId, receipt.receiptId.value)
            sourceContext = original.context()
            val scope = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Scope("w06-human",
                fixture.original.generationId.value, fixture.original.sequence, ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("w06-cash"),
                ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS"))
            val purchase = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Purchase(scope, "w06-purchase")
            val paid = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.PaidOrigin(purchase, receipt.receiptId, 100_000L, 75L)
            val claim = ar.com.faro.v5.store.reality.RealityW07CashReturn(
                ar.com.faro.v5.owner.finance.api.W07DeferredFinance.ReturnFact(paid, 100_000L, 130L,
                    ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Observation("local-return-confirmed", 1L, 140L)),
                ar.com.faro.v5.owner.finance.api.W07DeferredFinance.CreditHistory.VerifiedNone(paid,
                    ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Observation("local-receipt-history", 1L, 150L)))
            assertTrue(engine.observeOriginal("w06-human", sourceContext) == null)
            val origin = checkNotNull(engine.observeReturnedCash("w06-human", sourceContext) { claim })
            val draft = checkNotNull(engine.draft(origin))
            assertTrue(draft.summary.contains("devolución local confirmada"))
            val timeline = checkNotNull(syncUndo { ws.readTimeline(chat) })
            val plan = ar.com.faro.v5.kernel.runtime.PreparedPlan.of(*draft.nodes.toTypedArray())
            val pending = syncUndo { ws.createPlanReview(ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest(chat, draft.key.value,
                timeline.authorityToken, timeline.revision, plan.planFingerprint, draft.summary, codec.encode(plan),
                IdempotencyKey("w07-authenticated-return-draft"))) } as ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult.Saved
            val approved = syncUndo { ws.decide(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewIntent.Approve(pending.review.context()),
                IdempotencyKey("w07-authenticated-return-approve")) } as ar.com.faro.v5.kernel.contracts.ConversationReviewDecision.Saved
            val checks = ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.OwnerChecks(
                { it.receipt == receipt && it.purchaseRef == "w06-purchase" && it.fingerprint == plan.planFingerprint &&
                    it.target.id == stage.selection.targetGeneration && it.target.sequence == stage.selection.targetSequence },
                { it.receipt == receipt && it.accountId == "w06-cash" && it.currency == "ARS" && it.amountMinor == 100_000L &&
                    it.fingerprint == plan.planFingerprint && it.target.id == stage.selection.targetGeneration &&
                    it.target.sequence == stage.selection.targetSequence },
            )
            val done = engine.apply(origin, approved.review.context(), checks)
                as ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.Result.Committed
            assertEquals(receipt.receiptId, done.projection.originalReceipt)
            assertEquals(100_000L, done.projection.reversedMinor)
            assertEquals(0L, done.projection.netExpenseMinor)
            assertEquals(done.receipt.receiptId, done.projection.undoReceipt)
            assertTrue(done.projection.purchaseVoided)
            assertTrue(engine.apply(origin, approved.review.context(), checks)
                is ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession.Result.Denied)
            undoContext = done.review.context()
        }
        stager.withPreparedUndo(stage, catalog, codec::decode, { error("historical projection must not ask for approval again") }) { engine, _ ->
            val proof = checkNotNull(engine.readCommittedProjection("w06-human", sourceContext, undoContext))
            assertTrue(proof.purchaseVoided)
            assertEquals(fixture.receiptId, proof.originalReceipt.value)
            assertEquals(100_000L, proof.reversedMinor)
        }
        assertUndoStageCounts(stage, fixture, expectedUndo = 1L)
    }

    private fun assertUndoStageCounts(stage: FaroV5W06DevUndoStaging.Prepared, fixture: UndoArchiveFixture, expectedUndo: Long) {
        assertEquals(fixture.original, pointer.read())
        for ((name, bytes) in fixture.originalFiles) {
            assertArrayEquals(bytes, Files.readAllBytes(fixture.exported.resolve(name)))
        }
        val file = stage.root.resolve("stage/reality.db")
        assertTrue(listOf("-wal", "-shm", "-journal").all { Files.notExists(file.resolveSibling("reality.db" + it)) })
        BundledSQLiteDriver().open(file.toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI).use { db ->
            fun count(expr: String) = db.prepare(expr).use { check(it.step()); it.getLong(0) }
            assertEquals(1L + expectedUndo, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(1L + expectedUndo, count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
            assertEquals(0L, count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
            for (table in listOf("w06_undo_bundle", "w06_undo_finance", "w06_undo_household")) {
                assertEquals(expectedUndo, count("SELECT count(*) FROM " + table))
            }
            for (table in listOf("household_stock_receipt", "household_stock_consumption_event",
                "finance_plan_item_payment", "finance_transfer", "reality_outbox", "finance_apply_grant")) {
                assertEquals(0L, count("SELECT count(*) FROM " + table))
            }
            assertEquals(1L, count("SELECT count(*) FROM household_confirmed_purchase"))
            assertEquals(1L, count("SELECT count(*) FROM finance_entry WHERE kind='EXPENSE'"))
            assertEquals(0L, count("SELECT count(*) FROM finance_entry WHERE kind='INCOME'"))
        }
    }

    private val w06Fingerprint = "2".repeat(64)
    private val w06Provenance = "w06:v1:" + "a".repeat(64)

    private fun source(origin: ActiveGenerationPointer, evidence2: Boolean, w06: Boolean): StagedStorageGeneration {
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
        if (w06) BundledSQLiteDriver().open(reality.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE TRANSACTION")
            db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Efectivo DEV','ARS','CASH')")
            db.execSQL("INSERT INTO finance_account_opening VALUES ('w06-cash','w06-opening',1000)")
            db.execSQL("INSERT INTO finance_opening_confirmation VALUES " +
                "('w06-cash',NULL,'LEGACY_UNVERIFIED',NULL,'fixture')")
            db.execSQL("INSERT INTO finance_entry VALUES " +
                "('w06-expense','w06-cash',125,'EXPENSE','ARS','Compra DEV','Cocina',3,4,'$w06Provenance')")
            db.execSQL("UPDATE finance_state SET revision=1 WHERE singleton_id=1")
            db.execSQL("INSERT INTO apply_attempt VALUES ('w06-tx','$w06Fingerprint','COMMITTED')")
            db.execSQL("INSERT INTO execution_receipt VALUES ('w06-receipt','w06-tx','$w06Fingerprint',4)")
            val principalHash = "b".repeat(64)
            val scope = "'$principalHash','${src.descriptor.generationId.value}',2,'finance.entry.record','w06-cash'"
            db.execSQL("INSERT INTO finance_acl_policy VALUES ($scope,1,0,1000)")
            db.execSQL("UPDATE finance_acl_state SET next_policy_epoch=2,policy_revision=1 WHERE singleton_id=1")
            db.execSQL("INSERT INTO finance_apply_grant VALUES " +
                "('w06-grant',$scope,1,'$w06Fingerprint','w06-fixture-intent',1,999,4,'w06-receipt')")
            db.execSQL("COMMIT TRANSACTION")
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

    private fun fixture(evidence2: Boolean = true, w06: Boolean = false): Fixture {
        val origin = checkNotNull(pointer.compareAndSet(
            null, StorageGenerationId("w05-a2b0b3-active")))
        val src = source(origin, evidence2, w06)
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
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "FARO_W06_RECOVERY_FIXTURE", matches = ".+")
    fun authenticV13RestoresRealW06CommitFromWalWithoutGrantAuthority() {
        val exported = Path.of(checkNotNull(System.getenv("FARO_W06_RECOVERY_FIXTURE")))
        val (sourceId, rawSequence) = Files.readAllLines(exported.resolve("source.txt")).also { check(it.size == 2) }
        val source = ActiveGenerationPointer(rawSequence.toLong(), StorageGenerationId(sourceId))
        check(source.sequence in 1L..64L)
        val copied = exported.resolve("five-stores")
        val verifier = ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier

        // Same logical source identity, but this separate archive root keeps the copy inactive.
        val archiveRoot = Files.createDirectory(root.resolve("archive-fixture"))
        val archivePointer = FileActiveGenerationPointer(archiveRoot)
        val isolated = checkNotNull(archivePointer.compareAndSet(null, StorageGenerationId("w06-archive-isolation")))
        val archivedStage = FaroV5WorkspaceV2StageOwner(archiveRoot).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(source.generationId, "w06-archive-source-copy", 100L),
        )
        val input = GenerationStoreFiles.WORKSPACE_V2.associateWith { name ->
            val file = copied.resolve(name)
            val noFollow = java.nio.file.LinkOption.NOFOLLOW_LINKS
            check(Files.isRegularFile(file, noFollow) && Files.size(file) in 1L..8_388_608L)
            check(listOf("-wal", "-shm", "-journal").all { Files.notExists(copied.resolve(name + it), noFollow) })
            Files.readAllBytes(file).also { Files.write(archivedStage.directory.resolve(name), it) }
        }
        fun pinnedArchive() { check(archivePointer.read() == isolated) }
        val committed = FaroV5Household13V10StagedReplay(archiveRoot, gate, ::pinnedArchive, planVerifier = verifier)
            .capture(op, archivedStage, isolated, true, BackupSetId("w06-real-wal-fbs2"), "w06-dev", 800L, stageSixteen = true)
        val stock = RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(reality(archivedStage), ::pinnedArchive)
        check(stock.consumptions.isEmpty() && stock.historical.reservations.isEmpty())
        val kitchenRows = RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(reality(archivedStage), ::pinnedArchive)
        val snapshot = FaroV5Household16Fbs2Snapshot(
            FaroV5Household15Fbs2Snapshot(FaroV5Household14Fbs2Snapshot(committed, emptyList()), emptyList()),
            source.sequence, kitchenRows,
        )
        check(snapshot.matchesSource(source))
        val originalReceipt = snapshot.fiveStores.fourStore.reality.committedReceipts.single()
        val originalReview = snapshot.fiveStores.workspace.planReviews.single()
        assertEquals(ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPLYING, originalReview.state)
        assertEquals(originalReceipt.transactionId, originalReview.transactionId)
        assertEquals(originalReceipt.planFingerprint, originalReview.planFingerprint.value)
        val originalExpense = snapshot.fiveStores.fourStore.reality.domain.entries.single()
        assertTrue(checkNotNull(originalExpense.provenanceLabel).matches(Regex("w06:v2:[0-9a-f]{64}")))
        assertEquals("w06-purchase", committed.purchases.single().purchaseRef)
        val ciphertext = crypto.sealWithHouseholdKitchen16(snapshot, key)

        // Reconstruct only the true origin pointer in a second test root, never select the restored stage.
        var previous: ActiveGenerationPointer? = null
        for (n in 1L..source.sequence) {
            val id = if (n == source.sequence) source.generationId else StorageGenerationId("w06-history-" + n)
            previous = checkNotNull(pointer.compareAndSet(previous?.generationId, id))
        }
        assertEquals(source, previous)
        val receiver = target(source, evidence2 = true)
        val initial = bytes(receiver)
        val restore = FaroV5Household16V13StagedReplay(root, gate, { check(pointer.read() == source) }, planVerifier = verifier)
        fun rejected(data: ByteArray, identity: ActiveGenerationPointer) =
            (restore.restoreAuthenticatedV13(op, receiver, identity, data, key) as FiveStoreStagedRestoreResult.Blocked).reason
        assertEquals(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE,
            rejected(ciphertext.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }, source))
        assertEquals(FiveStoreStagedRestoreBlock.ARCHIVE_IDENTITY_CONFLICT,
            rejected(ciphertext, source.copy(sequence = source.sequence + 1)))
        sameBytes(receiver, initial)
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(receiver.descriptor.generationId.value),
            restore.restoreAuthenticatedV13(op, receiver, source, ciphertext, key))
        BundledSQLiteDriver().open(reality(receiver).toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI).use { db ->
            fun result(sql: String) = db.prepare(sql).use { check(it.step()); it.getLong(0) }
            assertEquals(1L, result("SELECT count(*) FROM execution_receipt"))
            assertEquals(1L, result("SELECT count(*) FROM finance_entry"))
            assertEquals(1L, result("SELECT count(*) FROM household_confirmed_purchase WHERE purchase_ref='w06-purchase'"))
            assertEquals(0L, result("SELECT count(*) FROM finance_acl_policy"))
            assertEquals(0L, result("SELECT count(*) FROM finance_apply_grant"))
            assertEquals(1L, result("SELECT count(*) FROM finance_acl_state WHERE policy_revision=0 AND next_policy_epoch=1"))
            db.prepare("""
                SELECT r.receipt_id, a.state, e.provenance_label, e.amount_minor, e.currency_code
                FROM execution_receipt r JOIN apply_attempt a ON a.transaction_id=r.transaction_id AND a.plan_fingerprint=r.plan_fingerprint
                CROSS JOIN finance_entry e
                WHERE r.transaction_id=?1 AND r.plan_fingerprint=?2 AND e.entry_id=?3 AND e.kind='EXPENSE'
            """.trimIndent()).use { row ->
                row.bindText(1, originalReceipt.transactionId)
                row.bindText(2, originalReceipt.planFingerprint)
                row.bindText(3, originalExpense.entryId)
                assertTrue(row.step())
                assertEquals(originalReceipt.receiptId, row.getText(0))
                assertEquals("COMMITTED", row.getText(1))
                assertEquals(originalExpense.provenanceLabel, row.getText(2))
                assertEquals(125L, row.getLong(3))
                assertEquals("ARS", row.getText(4))
                assertFalse(row.step())
            }
        }
        assertEquals(source, pointer.read())
        pinnedArchive()
        sameBytes(archivedStage, input)
        input.forEach { (name, content) -> assertArrayEquals(content, Files.readAllBytes(copied.resolve(name))) }
    }

    /** Archive contract only: fixture rows are not a Review, Apply, or Undo certification. */
    @Test
    fun authenticW06RestoreKeepsProvenanceAndBothLedgersButNotAuthority() {
        val f = selected(fixture(w06 = true))
        val original = archived(f)
        val tampered = original.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        val sourceBefore = bytes(f.source)
        val pristineTarget = bytes(f.target)
        assertEquals(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE, fail(f, tampered).reason)
        sameBytes(f.target, pristineTarget)
        assertEquals(verified(f), result(f, original))

        // The replay contract requires a closed stage with no WAL/SHM, even empty ones.
        // A regular read-only open of a WAL-format database can create both sidecars.
        val sealedReality = reality(f.target)
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            assertTrue(Files.notExists(sealedReality.resolveSibling(sealedReality.fileName.toString() + suffix)))
        }
        BundledSQLiteDriver().open(
            sealedReality.toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI,
        ).use { db ->
            fun num(sql: String) = db.prepare(sql).use {
                check(it.step())
                it.getLong(0).also { _ -> check(!it.step()) }
            }
            assertEquals(16L, num("PRAGMA user_version"))
            db.prepare("SELECT purchase_ref,stock_item_ref,quantity_thousandths,unit,confirmed_by " +
                "FROM household_confirmed_purchase").use {
                assertTrue(it.step())
                assertEquals(listOf("purchase", "yerba", "UNIT", "local-human"),
                    listOf(it.getText(0), it.getText(1), it.getText(3), it.getText(4)))
                assertEquals(10_000L, it.getLong(2))
                assertFalse(it.step())
            }
            db.prepare("SELECT entry_id,account_id,amount_minor,kind,currency_code,provenance_label " +
                "FROM finance_entry").use {
                assertTrue(it.step())
                assertEquals(listOf("w06-expense", "w06-cash", "EXPENSE", "ARS", w06Provenance),
                    listOf(it.getText(0), it.getText(1), it.getText(3), it.getText(4), it.getText(5)))
                assertEquals(125L, it.getLong(2))
                assertFalse(it.step())
            }
            db.prepare("SELECT r.receipt_id,r.plan_fingerprint,r.commit_recorded_at_epoch_millis," +
                "a.state,a.plan_fingerprint FROM execution_receipt r JOIN apply_attempt a " +
                "ON a.transaction_id=r.transaction_id WHERE a.transaction_id='w06-tx'").use {
                assertTrue(it.step())
                assertEquals(listOf("w06-receipt", w06Fingerprint, "COMMITTED", w06Fingerprint),
                    listOf(it.getText(0), it.getText(1), it.getText(3), it.getText(4)))
                assertEquals(4L, it.getLong(2))
                assertFalse(it.step())
            }
            assertEquals(0L, num("SELECT count(*) FROM finance_acl_policy"))
            assertEquals(0L, num("SELECT count(*) FROM finance_apply_grant"))
            assertEquals(1L, num("SELECT count(*) FROM finance_acl_state " +
                "WHERE singleton_id=1 AND next_policy_epoch=1 AND policy_revision=0"))
            assertEquals(0L, num("SELECT count(*) FROM pragma_foreign_key_check"))
        }

        val restored = bytes(f.target)
        assertEquals(verified(f), result(f, original))
        sameBytes(f.target, restored)
        sameBytes(f.source, sourceBefore)
        assertEquals(f.origin, pointer.read())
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
