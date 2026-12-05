@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import ar.com.faro.v5.evidence.*
import ar.com.faro.v5.generation.*
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.Sql16DevBootstrapImage
import ar.com.faro.v5.maintenance.Sql16DevRecipeActor
import ar.com.faro.v5.maintenance.Sql16DevRecipeSaveHost
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupPort
import ar.com.faro.v5.store.auxiliary.AuxiliaryBackupSnapshot
import ar.com.faro.v5.store.reality.*
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** No business rows are inserted: purchase, receipt, reservation, and Kitchen go through their actual DEV hosts. */
class S4W05KitchenGlobalDevAcceptanceTest {
    @TempDir lateinit var sandbox: Path
    private val passphrase = "w05-a3d-isolated-test-envelope".toCharArray()
    private val owner = "local-human"
    private val operation = MaintenanceOperationId("w05-a3d-kitchen-e2e")
    private val day = 20_000L
    private val recipeRef = HouseholdRecipeId("recipes:a3d-stew")
    private val unit = HouseholdNeedUnit.UNIT
    private val crypto = FaroV5FiveStorePortableBackupCrypto()
    private val gateAfterCutover = SingleProcessMaterialWriteGate()
    private val allocations = listOf(
        HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("yerba"), HouseholdNeedQuantity(2000, unit),
            HouseholdRecipeSourceRef("purchase")),
        HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("beans"), HouseholdNeedQuantity(1000, unit),
            HouseholdRecipeSourceRef("beans-lot")),
    )

    private data class Mounted(
        val image: Sql16DevBootstrapImage.Result, val pointer: ActiveGenerationPointer, val pin: String,
        val chat: ConversationId,
    )

    private fun digest(stage: StagedStorageGeneration): List<String> =
        GenerationStoreFiles.WORKSPACE_V2.map { name ->
            java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(stage.directory.resolve(name))))
        }

    private fun mount(): Mounted {
        val oldRoot = Files.createDirectory(sandbox.resolve("actual-sql15"))
        val source = S4W05InventoryGlobalDevAcceptanceTest().apply { root = oldRoot }.prepareAuthenticSourceForA3D()
        val old = source.selected
        val gate = MaterialWriteGateQuiescence(source.gate)
        val layout = FileStorageGenerationLayout(oldRoot)
        val original15 = layout.requireStaged(old.generationId)
        lateinit var before: List<String>
        val typed = source.gate.withQuiescedMaterialWrites {
            FileDevRootLease.acquire(oldRoot, source.gate).use { lease ->
            lease.requireLive()
            before = digest(original15)
            FaroV5GenerationStoreGraph.requireSealedHousehold15ArchiveStage(original15, true)
            val copy = layout.stageWorkspaceV2(StorageGenerationDescriptor(StorageGenerationId("a3d-capture-15"), "closed authentic SQL15 copy", 100L))
            GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
                Files.copy(original15.directory.resolve(name), copy.directory.resolve(name))
            }
            assertEquals(before, digest(copy))
            val replay = FaroV5Household13V10StagedReplay(oldRoot, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
            val captured = replay.capture(operation, copy, old, true, BackupSetId("a3d-native-five"),
                "5.0-dev", 25_000L, stageFifteen = true)
            val canonical = run {
                val base = captured
                val aux = base.base.base.base
                val five = aux.base
                val visible = five.workspace.planReviews
                assertEquals(5, visible.count { it.state == ConversationPlanReviewState.COMMITTED })
                assertTrue(visible.filter { it.state == ConversationPlanReviewState.COMMITTED }.all {
                    !it.transactionId.isNullOrBlank() && !it.receiptId.isNullOrBlank()
                })
                val originalFour = five.fourStore
                val bound = SemanticBackupCaptureCoordinator(gate,
                    object : RealityBackupPort {
                        override fun snapshot() = originalFour.reality
                        override fun restoreOrVerify(snapshot: RealityBackupSnapshot): RealityBackupSnapshot = error("capture only")
                    },
                    object : CommercialEvidenceBackupPort {
                        override fun snapshot() = originalFour.commercialEvidence
                        override fun restoreOrVerify(snapshot: CommercialEvidenceBackupSnapshot): CommercialEvidenceBackupSnapshot = error("capture only")
                    },
                    object : WebEvidenceBackupPort {
                        override fun snapshot() = originalFour.webEvidence
                        override fun restoreOrVerify(snapshot: WebEvidenceBackupSnapshot): WebEvidenceBackupSnapshot = error("capture only")
                    },
                    object : AuxiliaryBackupPort {
                        override fun snapshot() = originalFour.auxiliary
                        override fun restoreOrVerify(snapshot: AuxiliaryBackupSnapshot): AuxiliaryBackupSnapshot = error("capture only")
                    },
                ).capture(MaintenanceOperationId("w05-a3d-bind-original"), originalFour.manifest.backupSetId, old.generationId,
                    originalFour.manifest.productVersion, originalFour.manifest.createdAtEpochMillis)
                check(SemanticBackupSetIntegrity.matches(bound))
                base.copy(base = base.base.copy(base = base.base.base.copy(
                    base = aux.copy(base = five.copy(fourStore = bound)),
                )))
            }
            val stock = RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageFifteen(
                copy.directory.resolve(GenerationStoreFiles.REALITY),
            ) { check(digest(copy) == before && FileActiveGenerationPointer(oldRoot).read() == old) }
            val originalPurchases = stock.historical.historical.historical.purchases
            assertEquals(mapOf("purchase" to 10000, "beans-lot" to 5000),
                originalPurchases.associate { it.purchaseRef to it.quantityThousandths })
            val originalReceipts = stock.historical.historical.historical.receipts.receipts
            assertEquals(mapOf("purchase" to 7000, "beans-lot" to 3000),
                originalReceipts.associate { it.purchaseRef to it.quantityThousandths })
            assertEquals(1, stock.historical.reservations.size)
            FaroV5Household15Fbs2Snapshot(
                FaroV5Household14Fbs2Snapshot(canonical, stock.historical.reservations.map {
                    Household14ReservationBackupRow(it.eventId, it.intentKey, Household14ReservationEventType.valueOf(it.type.name),
                        it.reservationRef, it.stockItemRef, it.unit, it.quantityThousandths, it.principal, it.recordedAtMs, it.revision)
                }),
                emptyList(),
            ).also {
                assertTrue(stock.consumptions.isEmpty())
                assertEquals(before, digest(original15))
                lease.requireLive()
            }
            }
        }
        val originalV13 = FaroV5Household16Fbs2Snapshot(typed, old.sequence, Household16KitchenBackupRows())
        assertTrue(originalV13.matchesSource(old))
        val archive = crypto.sealWithHouseholdKitchen16(originalV13, passphrase)
        val altered = archive.copyOf().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
        assertTrue(crypto.openWithHouseholdKitchen16(altered, passphrase) is FiveStoreAuthenticatedPayload.Rejected)
        altered.fill(0)

        val stage8 = FaroV5WorkspaceV2StageOwner(oldRoot).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(StorageGenerationId("a3d-sql16-inactive"), "authentic isolated SQL16", 200L),
        )
        val target = FaroV5Finance9StagedMigration(oldRoot, gate).migrate(
            MaintenanceOperationId("a3d-finance-target"), stage8, old, "b".repeat(64), 1_000L,
        )
        FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(target, FileActiveGenerationPointer(oldRoot)).close()
        CommercialEvidenceStore(
            fileName = target.directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString(),
            stagedTypedTermsV2 = true, stagedSemanticBackupV2 = true, clock = { 300L },
            evidenceIdFactory = { CommercialEvidenceId("a3d-empty-stage") },
        ).close()
        FaroV5GenerationStoreGraph.requireFinance9ReceiptEvidence2ArchiveStage(target, allowAuxiliary3 = false)
        assertEquals(FiveStoreStagedRestoreResult.StagedVerified(target.descriptor.generationId.value),
            FaroV5Household16V13StagedReplay(oldRoot, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
                .restoreAuthenticatedV13(operation, target, old, archive, passphrase))
        val proof = FaroV5Household16PreCutoverReadback(oldRoot, gate, {}, planVerifier = CanonicalPreparedPlanEnvelopeVerifier)
            .verifyOnly(operation, target, old, archive, passphrase)
        assertEquals(old.generationId, proof.sourceGenerationId)
        val stageBefore = digest(target)
        FaroV5Household16Evidence2DevJournaledCutover.acquire(oldRoot, source.gate, { true }, CanonicalPreparedPlanEnvelopeVerifier).use {
            assertEquals(FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                it.authorize(operation, target, old, archive, passphrase) { true }.status)
        }
        FileSql16WalIntentLedger.acquire(oldRoot, source.gate, { true }).use {
            assertEquals(FileSql16WalIntentLedger.Status.INTENT_ONLY, it.prepareIntent(operation, old, target).status)
        }
        val parent = Files.createDirectory(sandbox.resolve("private-output"))
        val image = FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(oldRoot, source.gate, { true }).use {
            it.materializeAuthenticatedBootstrapDevOnly(operation, parent)
        }
        Sql16DevBootstrapImage.requirePristine(image)
        val mounted = FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(image.root, gateAfterCutover, { true }).use {
            val selected = it.executeBootstrapCutoverDevOnly(image, operation).selected
            assertEquals(target.descriptor.generationId, selected.generationId)
            assertEquals(old.sequence + 1L, selected.sequence)
            it.reserveBootstrapMaterialFenceDevOnly(image, operation, selected)
            Mounted(image, selected, it.materialTargetPinDevOnly(image, operation, selected), source.chat)
        }
        assertEquals(before, digest(original15))
        assertEquals(stageBefore, digest(target))
        assertEquals(old, FileActiveGenerationPointer(oldRoot).read())
        return mounted
    }

    private fun <T> host(m: Mounted, epoch: Long = 11L, foreground: () -> Boolean = { true },
        use: (Sql16DevRecipeSaveHost) -> T): T {
        val actor = Sql16DevRecipeActor(owner, epoch, { epoch }, foreground, { it == recipeRef },
            { op, _ -> op.value in setOf("meal.plan", "prepared_food.mark_prepared", "prepared_food.use", "undo.execute") },
            { day }, { 60_000L }, mayMeasureLeftover = { true })
        return FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(m.image.root, gateAfterCutover, { true }).use {
            it.withPinnedRecipeSaveDevOnly(m.image, operation, m.pointer, m.pin, actor, block = use)
        }
    }

    private fun snapshot(m: Mounted) =
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(m.image.root, gateAfterCutover, { true }).use {
            it.withPinnedKitchenPlanningReadDevOnly(operation, m.pointer, m.image.expectedSealSha256, m.pin, { true }) { row -> row }
        }

    private fun Sql16DevRecipeSaveHost.commit(draft: ConversationPlanReviewSnapshot?): ReviewedConversationApplyResult.Committed {
        val request = checkNotNull(draft)
        assertTrue(apply(request.context()) is ReviewedConversationApplyResult.Denied)
        val approved = checkNotNull(runBlocking { approve(request.context()) })
        return assertInstanceOf(ReviewedConversationApplyResult.Committed::class.java, apply(approved.context()))
    }

    private fun prep(m: Mounted, revision: Long, servings: Int, meal: String?, ledgerRevision: Long) =
        HouseholdKitchenPreparationReview(owner, m.chat.value,
            HouseholdReviewGeneration(m.pointer.generationId.value, m.pointer.sequence), 11L,
            recipeRef, revision, servings, meal, meal?.let { 1L }, ledgerRevision,
            allocations.map { it.copy(quantity = HouseholdNeedQuantity(it.quantity.thousandths * servings / 2, unit)) })

    private fun position(m: Mounted): Map<String, FaroV5StockPosition> {
        val value = FaroV5Household15StockPositionProjection.fromVerifiedHistory(snapshot(m).stock, owner, m.pointer, 90_000L)
        return assertInstanceOf(FaroV5StockReadResult.Verified::class.java, value).positions.associateBy { it.stockItemRef }
    }

    @Test fun authenticStockCrossesFiveOwnerSql16CutoverAndKitchenRecoversAndUndoesWithoutPhantomStock() {
        val m = mount()
        val base = snapshot(m)
        val initial = position(m)
        assertEquals(5000L, initial.getValue("yerba").availableThousandths)
        assertEquals(3000L, initial.getValue("yerba").pendingReceiptThousandths)
        assertEquals(2000L, initial.getValue("yerba").reservedThousandths)
        assertEquals(3000L, initial.getValue("beans").availableThousandths)
        val startLedger = checkNotNull(FaroV5Household15StockPositionProjection
            .fromVerifiedHistory(base.stock, owner, m.pointer, 90_000L) as? FaroV5StockReadResult.Verified).ledgerRevision
        lateinit var first: ReviewedConversationApplyResult.Committed
        host(m) { kitchen ->
            val recipe = HouseholdRecipe(recipeRef, "Guiso DEV", 2,
                allocations.map { HouseholdRecipeIngredient(it.item, it.quantity, it.lot) }, 0L)
            kitchen.commit(runBlocking { kitchen.submit(m.chat, "a3d-save", recipe) })
            assertNull(runBlocking { kitchen.submitPreparation(m.chat, "a3d-not-enough", prep(m, 1, 8, null, startLedger)) })
            kitchen.commit(runBlocking { kitchen.submitLifecycle(m.chat, "a3d-plan-first",
                HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.PLAN_MEAL, "a3d-first", 0,
                    recipeRef, 1, day + 1, 2)) })
            first = kitchen.commit(runBlocking { kitchen.submitPreparation(m.chat, "a3d-prep-first",
                prep(m, 1, 2, "a3d-first", startLedger)) })
            assertEquals(first.receipt, assertInstanceOf(ReviewedConversationApplyResult.Committed::class.java,
                kitchen.apply(first.review.context())).receipt)
        }
        val firstStock = position(m)
        assertEquals(3000L, firstStock.getValue("yerba").availableThousandths)
        assertEquals(2000L, firstStock.getValue("beans").availableThousandths)
        val prepared = snapshot(m).kitchen.preparations.single()
        val food = HouseholdPreparedFoodReview(HouseholdPreparedFoodAction.CONFIRM_LEFTOVER, owner, m.chat.value,
            HouseholdReviewGeneration(m.pointer.generationId.value, m.pointer.sequence), 11L,
            prepared.eventRef, prepared.transactionRef, 0L, HouseholdNeedUnit.GRAM, 1500)
        host(m) { k -> k.commit(runBlocking { k.submitPreparedFood(m.chat, "a3d-measured", food) }) }
        val foodRow = snapshot(m).kitchen.preparedFood.single()
        host(m) { k ->
            val used = k.commit(runBlocking { k.submitPreparedFood(m.chat, "a3d-use",
                food.copy(action = HouseholdPreparedFoodAction.USE, expectedRevision = 1L, thousandths = 600, sourceRef = foodRow.eventRef)) })
            k.commit(runBlocking { k.submitUndo(used.review.context(), "a3d-undo-use") })
            assertNull(runBlocking { k.submitUndo(first.review.context(), "a3d-deny-prep-with-measurement-history") })
        }
        assertEquals(firstStock, position(m))
        val ledger2 = checkNotNull(FaroV5Household15StockPositionProjection
            .fromVerifiedHistory(snapshot(m).stock, owner, m.pointer, 90_000L) as? FaroV5StockReadResult.Verified).ledgerRevision
        host(m) { k ->
            k.commit(runBlocking { k.submitLifecycle(m.chat, "a3d-plan-second",
                HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.PLAN_MEAL, "a3d-second", 0, recipeRef, 1, day + 2, 2)) })
            val second = k.commit(runBlocking { k.submitPreparation(m.chat, "a3d-prep-second", prep(m, 1, 2, "a3d-second", ledger2)) })
            val undo = k.commit(runBlocking { k.submitUndo(second.review.context(), "a3d-undo-second") })
            assertEquals(undo.receipt, assertInstanceOf(ReviewedConversationApplyResult.Committed::class.java,
                k.apply(undo.review.context())).receipt)
        }
        // Reopen from a different epoch; historical readback can recover the original receipt but cannot replay material.
        host(m, epoch = 12L) { fresh ->
            assertEquals(first.receipt, assertInstanceOf(ReviewedConversationApplyResult.Committed::class.java,
                fresh.apply(first.review.context())).receipt)
        }
        val final = snapshot(m)
        assertEquals(firstStock, position(m))
        assertEquals(3, final.kitchen.preparations.size)
        assertEquals(3, final.kitchen.preparedFood.size)
        assertEquals(6, final.kitchen.consumptionLinks.size)
        assertEquals(6, final.stock.consumptions.size)
        assertEquals(1, final.stock.historical.reservations.size)
        assertEquals(2, final.stock.historical.historical.historical.purchases.size)
        assertEquals(2, final.stock.historical.historical.historical.receipts.receipts.size)
        // Test the actual predecessor record, not merely a missing future file.
        val staleSequence = m.pointer.copy(sequence = m.pointer.sequence - 1L)
        val previousRecord = "active-" + staleSequence.sequence.toString().padStart(20, '0') + ".bin"
        assertTrue(Files.isRegularFile(m.image.root.resolve("bootstrap/active").resolve(previousRecord)))
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(m.image.root, gateAfterCutover, { true }).use { live ->
            assertThrows(IllegalStateException::class.java) {
                live.withPinnedKitchenPlanningReadDevOnly(operation, staleSequence, m.image.expectedSealSha256, m.pin, { true }) {
                    throw AssertionError("mismatched generation/real predecessor sequence entered reducer")
                }
            }
            assertThrows(java.nio.file.NoSuchFileException::class.java) {
                val absent = m.pointer.copy(sequence = m.pointer.sequence + 2L)
                live.withPinnedKitchenPlanningReadDevOnly(operation, absent, m.image.expectedSealSha256, m.pin, { true }) {
                    throw AssertionError("missing future selection entered reducer")
                }
            }
        }
        assertThrows(IllegalStateException::class.java) {
            host(m, foreground = { false }) { throw AssertionError("revoked actor entered scope") }
        }
        assertEquals(final, snapshot(m))
    }

    private fun hardeningRecipe(): HouseholdRecipe = HouseholdRecipe(
        recipeRef, "Receta de endurecimiento DEV", 2,
        allocations.map { HouseholdRecipeIngredient(it.item, it.quantity, it.lot) }, 0L,
    )

    private fun hardeningApproved(m: Mounted): ConversationPlanReviewSnapshot = host(m) { kitchen ->
        val pending = checkNotNull(runBlocking { kitchen.submit(m.chat, "harden-w05-approved", hardeningRecipe()) })
        checkNotNull(runBlocking { kitchen.approve(pending.context()) })
    }

    @Test fun hardenW05H1AuthenticPredecessorPointerDoesNotOpenRecipeWriter() {
        val m = mount()
        val baseline = snapshot(m)
        val old = m.pointer.copy(sequence = m.pointer.sequence - 1L)
        val actor = Sql16DevRecipeActor(owner, 11L, { 11L }, { true }, { it == recipeRef })
        assertThrows(Exception::class.java) {
            FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
                m.image.root, gateAfterCutover, { true },
            ).use {
                it.withPinnedRecipeSaveDevOnly(m.image, operation, old, m.pin, actor) {
                    throw AssertionError("predecessor pointer opened an authenticated writer")
                }
            }
        }
        assertEquals(baseline, snapshot(m))
    }

    @Test fun hardenW05H2ForegroundRevokedAfterApprovalDoesNotCommitRecipe() {
        val m = mount()
        val baseline = snapshot(m)
        var foreground = true
        assertThrows(IllegalStateException::class.java) {
            host(m, foreground = { foreground }) { kitchen ->
                val pending = checkNotNull(runBlocking {
                    kitchen.submit(m.chat, "harden-w05-foreground", hardeningRecipe())
                })
                val approved = checkNotNull(runBlocking { kitchen.approve(pending.context()) })
                foreground = false
                val result = runCatching { kitchen.apply(approved.context()) }
                assertTrue(result.isFailure || result.getOrNull() is ReviewedConversationApplyResult.Denied)
            }
        }
        assertEquals(baseline, snapshot(m))
    }

    @Test fun hardenW05H3ApprovedRecipeFromOldEpochCannotCrossIntoNewEpoch() {
        val m = mount()
        val baseline = snapshot(m)
        val approved = hardeningApproved(m)
        host(m, epoch = 12L) { kitchen ->
            assertTrue(kitchen.apply(approved.context()) is ReviewedConversationApplyResult.Denied)
        }
        assertEquals(baseline, snapshot(m))
    }

    @Test fun hardenW05H4ForeignPrincipalCannotReplayApprovedRecipe() {
        val m = mount()
        val baseline = snapshot(m)
        val approved = hardeningApproved(m)
        val foreign = Sql16DevRecipeActor("foreign-human", 11L, { 11L }, { true }, { it == recipeRef })
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            m.image.root, gateAfterCutover, { true },
        ).use { lease ->
            lease.withPinnedRecipeSaveDevOnly(m.image, operation, m.pointer, m.pin, foreign) { kitchen ->
                assertTrue(kitchen.apply(approved.context()) is ReviewedConversationApplyResult.Denied)
            }
        }
        assertEquals(baseline, snapshot(m))
    }

}
