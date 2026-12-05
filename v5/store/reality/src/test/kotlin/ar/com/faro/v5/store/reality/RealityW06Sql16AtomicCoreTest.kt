package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.apply.ApplyTransactionExecution
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Path
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D
import kotlin.coroutines.startCoroutine
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityW06Sql16AtomicCoreTest {
    @TempDir lateinit var sandbox: Path
    private val generation = HouseholdReviewGeneration("w06-generation", 5L)
    private val ars = FinanceCurrencyCode.of("ARS")
    private val purchase = HouseholdManualPurchaseReview(
        generation, "local", "fixture-epoch", "purchase", "rice", HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT),
    )
    private val intent = "w06:" + CanonicalHashBuilder.domain("faro.w06.intent.v1")
        .string("principal", "local").string("generation", generation.id)
        .string("sequence", "5").string("purchaseRef", "purchase").sha256Hex()
    private val expense = FinanceEntryRecord(FinanceEntryId.of(intent), FinanceAccountId.of("cash"), 125L,
        FinanceEntryKind.EXPENSE, FinanceEntryConcept.of("Compra"), FinanceEntryCategory.of("Cocina"), 1L, 1L, intent)
    private val owner = RealityW06Sql16AtomicAdmission(generation, "local", { true }) {
        throw AssertionError("unexpected quarantine", it)
    }

    private fun plan(financeRevision: Long = 0, paidSeal: String? = null): PreparedPlan {
        val p = PlanNodeId("w06.purchase")
        val e = PlanNodeId("w06.expense")
        val h = OperationContractDescriptor(HouseholdManualPurchaseReview.OPERATION, CapabilityId("N-036"),
            ExecutorId("household"), ExecutionProfile.REALITY_MUTATION, ContractVersion("1"),
            ContractFingerprint("fixture-household"), ContractExposure.BINDABLE)
        val f = OperationContractDescriptor(FinanceOperations.ENTRY_RECORD, FinanceOperations.CAPABILITY_ID,
            FinanceOperations.EXECUTOR_ID, ExecutionProfile.REALITY_MUTATION, ContractVersion("1"),
            ContractFingerprint("fixture-finance"), ContractExposure.BINDABLE)
        val quote = DependencyStamp(AuthorityBoundaryId("household"), DependencyKey(intent + ":quote"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.quote.v1").string("currency", "ARS")
                .string("minor", "125").string("revision", "19").sha256Hex()))
        val acct = DependencyStamp(AuthorityBoundaryId("finance"), DependencyKey(intent + ":account"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.account.v1").string("account", "cash")
                .string("currency", "ARS").string("revision", financeRevision.toString()).sha256Hex()))
        val paid = paidSeal?.let {
            DependencyStamp(AuthorityBoundaryId("w07-paid-terms"), DependencyKey(intent + ":settled"), DependencyStampValue(it))
        }
        return PreparedPlan.of(
            ApplyPlanNode(p, PreparedOperation(h, purchase.payload, DependencyStampSet.of(*listOfNotNull(quote, paid).toTypedArray()),
                IdempotencyKey(intent + ":purchase")), emptySet()),
            ApplyPlanNode(e, PreparedOperation(f, FinanceEntryRecordPayload.payload(expense), DependencyStampSet.of(acct),
                IdempotencyKey(intent + ":expense")), setOf(p)),
        )
    }

    private fun auth(
        plan: PreparedPlan, revision: Long = 0L, clock: () -> Long = { 101L },
        household: (HouseholdManualPurchaseReview) -> Boolean = { it == purchase },
    ) = RealityW06Sql16Authorization(plan.planFingerprint, ars, 125L, 19L, revision, 1L,
        "w06-grant", 100L, 200L, household, clock)

    @Test
    fun recordsBothRealOwnersAndOneLinkedReceipt() {
        val file = migrated()
        val plan = plan()
        val receipt = session(file).use {
            assertInstanceOf(ApplyTransactionExecution.Completed::class.java, it.applyW06Sql16Atomic(plan, auth(plan))).receipt
        }
        open(file).use { db ->
            db.assertCounts(1L, 1L, 1L, 1L)
            assertEquals(1L, db.number("SELECT revision FROM finance_state"))
            assertEquals(1000L, db.number("SELECT quantity_thousandths FROM household_confirmed_purchase"))
            assertEquals(125L, db.number("SELECT amount_minor FROM finance_entry"))
            assertEquals("ARS", db.text("SELECT currency_code FROM finance_entry"))
            assertEquals("COMMITTED", db.text("SELECT state FROM apply_attempt"))
            assertEquals(receipt.receiptId.value, db.text("SELECT receipt_id FROM finance_apply_grant"))
            assertEquals(receipt.receiptId.value, db.text("SELECT receipt_id FROM execution_receipt"))
            assertEquals(receipt.transactionId.value, db.text("SELECT transaction_id FROM execution_receipt"))
            assertEquals(plan.planFingerprint.value, db.text("SELECT plan_fingerprint FROM execution_receipt"))
            val label = db.text("SELECT provenance_label FROM finance_entry")
            val shape = requireNotNull(RealityW06Sql16Shape.verify(plan, owner, auth(plan)))
            assertEquals(shape.sealLabel(receipt), label)
            assertTrue(Regex("w06:v1:[0-9a-f]{64}").matches(label))
        }
    }

    @Test
    fun missingFinancePolicyInSecondBindingRollsBackFirstOwner() {
        val file = migrated(policy = false)
        val p = plan()
        session(file).use {
            val denied = assertInstanceOf(ApplyTransactionExecution.Rejected::class.java, it.applyW06Sql16Atomic(p, auth(p)))
            assertEquals("w06.expense", denied.nodeId?.value)
            assertEquals("w06_finance_policy_denied", denied.code)
        }
        assertRolledBack(file)
    }

    @Test
    fun expirationAtFinalGateRollsBackBothOwnersAndProvisionalReceipt() {
        val file = migrated()
        val p = plan()
        var probes = 0
        val a = auth(p, clock = { if (++probes == 1) 101L else 200L })
        session(file).use {
            assertInstanceOf(ApplyTransactionExecution.Rejected::class.java, it.applyW06Sql16Atomic(p, a))
        }
        assertEquals(2, probes)
        assertRolledBack(file)
    }

    @Test
    fun reopeningDoesNotExecuteAnAlreadyRecordedIntentAgain() {
        val file = migrated()
        val p = plan()
        session(file).use {
            assertInstanceOf(ApplyTransactionExecution.Completed::class.java, it.applyW06Sql16Atomic(p, auth(p)))
        }
        session(file).use {
            val denied = assertInstanceOf(ApplyTransactionExecution.Rejected::class.java, it.applyW06Sql16Atomic(p, auth(p)))
            assertEquals("w06_prior_attempt_requires_reconciliation", denied.code)
        }
        open(file).use { it.assertCounts(1L, 1L, 1L, 1L) }
    }

    @Test
    fun staleAccountAndGenericTransactionAreDenied() {
        val file = migrated()
        val p = plan(financeRevision = 7L)
        session(file).use { store ->
            assertThrows(IllegalStateException::class.java) {
                store.run(TransactionId("outside-core")) { AtomicApplyTransactionDecision.Commit(Unit) }
            }
            val denied = assertInstanceOf(
                ApplyTransactionExecution.Rejected::class.java, store.applyW06Sql16Atomic(p, auth(p, 7L)),
            )
            assertEquals("w06.purchase", denied.nodeId?.value)
            assertEquals("w06_purchase_or_finance_stale", denied.code)
        }
        assertRolledBack(file)
    }

    private data class UndoFixture(
        val original: Path, val before: ByteArray, val isolated: Path, val originalReceipt: String,
    )

    private fun stagedUndoFixture(historical: Boolean = false, paidSeal: String? = null): UndoFixture {
        val original = migrated()
        val p = plan(paidSeal = paidSeal)
        val admission = if (!historical) owner else RealityW06Sql16AtomicAdmission(
            generation, "local", { true }, historicalSeal = true,
        ) { throw AssertionError("unexpected quarantine", it) }
        val receipt = session(original, admission).use {
            assertInstanceOf(ApplyTransactionExecution.Completed::class.java,
                it.applyW06Sql16Atomic(p, auth(p).copy(paidTermsSeal = paidSeal))).receipt
        }
        val noFollow = java.nio.file.LinkOption.NOFOLLOW_LINKS
        check(listOf("-wal", "-shm", "-journal").all {
            java.nio.file.Files.notExists(original.resolveSibling(original.fileName.toString() + it), noFollow)
        })
        val before = java.nio.file.Files.readAllBytes(original)
        val isolated = java.nio.file.Files.copy(original, sandbox.resolve("undo-quarantined.sqlite"), noFollow)
        open(isolated).use {
            RealityW06DevUndoLedgerSchema.installOnInactiveSixteenStage(it) {
                check(isolated.parent == sandbox && isolated != original && java.nio.file.Files.isRegularFile(isolated, noFollow))
            }
        }
        return UndoFixture(original, before, isolated, receipt.receiptId.value)
    }

    private fun SQLiteConnection.provisionalUndoReceipt(id: String, digit: Char) {
        val fingerprint = digit.toString().repeat(64)
        val transaction = "tx-" + id
        prepare("INSERT INTO apply_attempt(transaction_id,plan_fingerprint,state) VALUES (?,?,'COMMITTED')").use {
            it.bindText(1, transaction); it.bindText(2, fingerprint); check(!it.step())
        }
        prepare("INSERT INTO execution_receipt(receipt_id,transaction_id,plan_fingerprint,commit_recorded_at_epoch_millis) VALUES (?,?,?,200)").use {
            it.bindText(1, id); it.bindText(2, transaction); it.bindText(3, fingerprint); check(!it.step())
        }
    }

    private fun SQLiteConnection.bundle(id: String, original: String) {
        prepare("INSERT INTO w06_undo_bundle VALUES (?,?,'purchase',?)").use {
            it.bindText(1, id); it.bindText(2, original); it.bindText(3, intent); check(!it.step())
        }
    }

    private fun SQLiteConnection.householdReversal(id: String) {
        prepare("INSERT INTO w06_undo_household VALUES (?,'purchase')").use { it.bindText(1, id); check(!it.step()) }
    }

    private fun SQLiteConnection.financeReversal(id: String, amount: Long = 125L) {
        prepare("INSERT INTO w06_undo_finance VALUES (?,?,'cash','ARS',?)").use {
            it.bindText(1, id); it.bindText(2, intent); it.bindLong(3, amount); check(!it.step())
        }
    }

    private fun SQLiteConnection.appendPair(original: String) {
        execSQL("BEGIN IMMEDIATE")
        provisionalUndoReceipt("undo-ok", 'b')
        bundle("undo-ok", original)
        householdReversal("undo-ok")
        financeReversal("undo-ok")
        execSQL("COMMIT")
    }

    @Test fun w06UndoSchemaMigratesOnlyTheCopyAndPreservesAnAtomicPair() {
        val f = stagedUndoFixture()
        assertThrows(IllegalStateException::class.java) {
            RealityFinance9SealedReadPort.readTrustedSealedStage16(f.isolated) {}
        }
        open(f.isolated).use {
            RealityW06DevUndoLedgerSchema.requireDefinitions(it)
            it.assertCounts(1L, 1L, 1L, 1L)
            it.appendPair(f.originalReceipt)
        }
        open(f.isolated).use {
            RealityW06DevUndoLedgerSchema.requireDefinitions(it)
            it.assertCounts(1L, 1L, 2L, 1L)
            assertEquals(f.originalReceipt, it.text("SELECT original_receipt_id FROM w06_undo_bundle"))
            assertEquals("purchase", it.text("SELECT purchase_ref FROM w06_undo_household"))
            assertEquals(125L, it.number("SELECT amount_minor FROM w06_undo_finance"))
            assertEquals(0L, it.number("SELECT count(*) FROM finance_entry WHERE kind='INCOME'"))
        }
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    @Test fun w06UndoSchemaRefusesACommitWithoutBothOwnerRows() {
        val f = stagedUndoFixture()
        open(f.isolated).use {
            it.execSQL("BEGIN IMMEDIATE")
            it.provisionalUndoReceipt("undo-partial", 'c')
            it.bundle("undo-partial", f.originalReceipt)
            it.householdReversal("undo-partial")
            val stopped = assertThrows(Exception::class.java) { it.execSQL("COMMIT") }
            assertTrue(stopped.message.orEmpty().contains("FOREIGN KEY", ignoreCase = true))
            it.execSQL("ROLLBACK")
        }
        open(f.isolated).use {
            it.assertCounts(1L, 1L, 1L, 1L)
            assertEquals(0L, it.number("SELECT count(*) FROM w06_undo_bundle"))
            assertEquals(0L, it.number("SELECT count(*) FROM w06_undo_household"))
            assertEquals(0L, it.number("SELECT count(*) FROM w06_undo_finance"))
        }
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    @Test fun w06UndoSchemaRejectsWrongTermsUnknownReceiptAndDuplicate() {
        val f = stagedUndoFixture()
        open(f.isolated).use {
            it.execSQL("BEGIN IMMEDIATE")
            it.provisionalUndoReceipt("undo-failed", 'd')
            val absent = assertThrows(Exception::class.java) { it.bundle("undo-failed", "absent") }
            assertTrue(absent.message.orEmpty().contains("committed receipts"))
            it.bundle("undo-failed", f.originalReceipt)
            it.householdReversal("undo-failed")
            val wrong = assertThrows(Exception::class.java) { it.financeReversal("undo-failed", 126L) }
            assertTrue(wrong.message.orEmpty().contains("expense mismatch"))
            it.execSQL("ROLLBACK")
            it.appendPair(f.originalReceipt)
            it.execSQL("BEGIN IMMEDIATE")
            it.provisionalUndoReceipt("undo-duplicate", 'e')
            val duplicate = assertThrows(Exception::class.java) { it.bundle("undo-duplicate", f.originalReceipt) }
            assertTrue(duplicate.message.orEmpty().contains("UNIQUE", ignoreCase = true))
            it.execSQL("ROLLBACK")
            val immutable = assertThrows(Exception::class.java) {
                it.execSQL("UPDATE w06_undo_finance SET amount_minor=126")
            }
            assertTrue(immutable.message.orEmpty().contains("append-only"))
            val replace = assertThrows(Exception::class.java) {
                it.execSQL("INSERT OR REPLACE INTO w06_undo_finance VALUES ('undo-ok','" + intent + "','cash','ARS',125)")
            }
            assertTrue(replace.message.orEmpty().contains("append-only"))
            it.assertCounts(1L, 1L, 2L, 1L)
            assertEquals(1L, it.number("SELECT count(*) FROM w06_undo_bundle"))
            assertEquals(125L, it.number("SELECT amount_minor FROM w06_undo_finance"))
        }
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    private fun undoOriginReview(db: SQLiteConnection, f: UndoFixture, p: PreparedPlan): ConversationPlanReviewSnapshot {
        val transaction = TransactionId(db.text("SELECT transaction_id FROM execution_receipt"))
        return ConversationPlanReviewSnapshot(
            ConversationId("w06-origin-chat"), intent, "local-original-review-ticket", 7L,
            p.planFingerprint, "Compra W06", ConversationPlanReviewState.COMMITTED, transaction,
            ExecutionReceipt(ReceiptId(f.originalReceipt), transaction, p.planFingerprint),
        )
    }

    @Test fun w06UndoOriginReadsBothExactEffectsWithoutWriting() {
        val f = stagedUndoFixture(historical = true)
        val before = java.nio.file.Files.readAllBytes(f.isolated)
        val p = plan()
        open(f.isolated).use { db ->
            var custodyChecks = 0
            val reader = RealityW06DevUndoOriginReader(db, { custodyChecks++ },
                ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode)
            val review = undoOriginReview(db, f, p)
            val envelope = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.encode(p)
            val found = checkNotNull(reader.read(generation, "local", review, envelope))
            assertEquals(2, custodyChecks)
            assertEquals(generation, found.source)
            assertEquals(review.receipt, found.receipt)
            assertEquals("purchase", found.purchaseRef)
            assertEquals(intent, found.expenseId)
            assertEquals("cash", found.accountId)
            assertEquals(ars, found.currency)
            assertEquals(125L, found.amountMinor)
            assertEquals(101L, found.committedAtMs)
            db.assertCounts(1L, 1L, 1L, 1L)
        }
        assertArrayEquals(before, java.nio.file.Files.readAllBytes(f.isolated))
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    @Test fun w06UndoOriginRejectsUnconfirmedOrAlteredSourceIdentity() {
        val f = stagedUndoFixture(historical = true)
        val p = plan()
        open(f.isolated).use { db ->
            val reader = RealityW06DevUndoOriginReader(db, {},
                ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode)
            val review = undoOriginReview(db, f, p)
            val envelope = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.encode(p)
            assertNotNull(reader.read(generation, "local", review, envelope))
            assertNull(reader.read(generation, "local",
                review.copy(state = ConversationPlanReviewState.PENDING, transactionId = null, receipt = null), envelope))
            assertNull(reader.read(generation, "local",
                review.copy(receipt = checkNotNull(review.receipt).copy(receiptId = ReceiptId("other"))), envelope))
            assertNull(reader.read(generation, "local", review,
                ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.encode(plan(financeRevision = 1L))))
            assertNull(reader.read(generation.copy(sequence = generation.sequence + 1), "local", review, envelope))
            assertNull(reader.read(generation.copy(id = "another-generation"), "local", review, envelope))
            assertNull(reader.read(generation, "other-principal", review, envelope))
            db.execSQL("BEGIN IMMEDIATE")
            db.execSQL("UPDATE finance_entry SET provenance_label='w06:v2:" + "f".repeat(64) + "'")
            assertNull(reader.read(generation, "local", review, envelope))
            db.execSQL("ROLLBACK")
            assertNotNull(reader.read(generation, "local", review, envelope))
        }
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    @Test fun w06UndoOriginRejectsReceivedPurchaseAndAnAlreadyReversedOrigin() {
        val f = stagedUndoFixture(historical = true)
        val p = plan()
        open(f.isolated).use { db ->
            val reader = RealityW06DevUndoOriginReader(db, {},
                ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode)
            val review = undoOriginReview(db, f, p)
            val envelope = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec.encode(p)
            assertNotNull(reader.read(generation, "local", review, envelope))
            db.execSQL("BEGIN IMMEDIATE")
            db.execSQL("INSERT INTO household_stock_receipt(receipt_id,intent_key,purchase_ref,stock_item_ref,quantity_thousandths,unit,received_epoch_day,recorded_at_ms,revision) " +
                "VALUES ('received','received-intent','purchase','rice',1000,'UNIT',1,102,1)")
            assertNull(reader.read(generation, "local", review, envelope))
            db.execSQL("ROLLBACK")
            assertNotNull(reader.read(generation, "local", review, envelope))
            db.appendPair(f.originalReceipt)
            assertNull(reader.read(generation, "local", review, envelope))
            db.assertCounts(1L, 1L, 2L, 1L)
        }
        assertArrayEquals(f.before, java.nio.file.Files.readAllBytes(f.original))
    }

    private class UndoReviewFixture(
        val storage: UndoFixture,
        val original: RealityW06DevUndoOriginReader.Origin,
        val household: RealityW06DevUndoReview.HouseholdFact,
        val finance: RealityW06DevUndoReview.FinanceFact,
        val builder: RealityW06DevUndoReview,
    )

    private fun undoReviewFixture(): UndoReviewFixture {
        val f = stagedUndoFixture(historical = true)
        val p = plan()
        val codec = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
        val origin = open(f.isolated).use { db ->
            checkNotNull(RealityW06DevUndoOriginReader(db, {}, codec::decode)
                .read(generation, "local", undoOriginReview(db, f, p), codec.encode(p)))
        }
        val target = HouseholdReviewGeneration("w06-undo-stage", 11L)
        return UndoReviewFixture(f, origin,
            RealityW06DevUndoReview.HouseholdFact(target, origin.principal, origin.purchaseRef, 1L),
            RealityW06DevUndoReview.FinanceFact(target, origin.principal, origin.expenseId,
                origin.accountId, origin.currency, origin.amountMinor, 7L),
            RealityW06DevUndoReview(ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create()))
    }

    private fun <T> immediateUndoReview(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(object : kotlin.coroutines.Continuation<T> {
            override val context = kotlin.coroutines.EmptyCoroutineContext
            override fun resumeWith(result: Result<T>) { outcome = result }
        })
        return checkNotNull(outcome).getOrThrow()
    }

    @Test fun w06UndoReviewSavesOneFreshReviewWithoutWritingReality() {
        val f = undoReviewFixture()
        val before = java.nio.file.Files.readAllBytes(f.storage.isolated)
        val d = checkNotNull(f.builder.prepare(f.original, f.household, f.finance))
        val plan = PreparedPlan.of(*d.nodes.toTypedArray())
        val codec = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
        val envelope = codec.encode(plan)
        val decoded = codec.decode(envelope)
        assertEquals(listOf("w06.undo.household", "w06.undo.finance"),
            decoded.applyPlan.topologicalOrder.map { it.value })
        assertEquals(setOf(d.nodes.first().nodeId), d.nodes.last().dependsOn)
        assertTrue(d.nodes.all { it.preparedOperation.contract.operationId == OperationId("undo.execute") })
        assertTrue(d.nodes.all { UndoExecutePayload.decode(it.preparedOperation.payload) == null })
        assertEquals(d, f.builder.verify(decoded, plan.planFingerprint, f.original, f.household, f.finance))
        assertNull(f.builder.verify(decoded, PlanFingerprint("f".repeat(64)), f.original, f.household, f.finance))

        val storePath = sandbox.resolve("undo-workspace.sqlite").toString()
        ar.com.faro.v5.workspace.ConversationWorkspaceStore.withPlanVerifier(storePath,
            ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier).use { workspace ->
            val chat = ConversationId("undo-chat")
            check(immediateUndoReview { workspace.createAndSelect(chat, 200L, IdempotencyKey("select-undo")) }
                is ConversationSelectionResult.Saved)
            val timeline = checkNotNull(immediateUndoReview { workspace.readTimeline(chat) })
            val request = ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest(
                chat, d.key.value, timeline.authorityToken, timeline.revision, plan.planFingerprint, d.reviewText,
                envelope, IdempotencyKey("draft:" + d.key.value),
            )
            val first = assertInstanceOf(ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult.Saved::class.java,
                immediateUndoReview { workspace.createPlanReview(request) })
            assertFalse(first.replayed)
            val duplicate = assertInstanceOf(ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult.Saved::class.java,
                immediateUndoReview { workspace.createPlanReview(request) })
            assertTrue(duplicate.replayed)
            assertEquals(first.review, duplicate.review)
            assertEquals(ConversationPlanReviewState.PENDING, first.review.state)
            val approved = assertInstanceOf(ConversationReviewDecision.Saved::class.java, immediateUndoReview {
                workspace.decide(ConversationPlanReviewIntent.Approve(first.review.context()),
                    IdempotencyKey("approve:" + d.key.value))
            }).review
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            assertNull(approved.transactionId)
            assertNull(approved.receipt)
            assertEquals(approved, immediateUndoReview { workspace.reviews(chat) }.single())
        }
        assertArrayEquals(before, java.nio.file.Files.readAllBytes(f.storage.isolated))
        assertArrayEquals(f.storage.before, java.nio.file.Files.readAllBytes(f.storage.original))
    }

    @Test fun w06UndoReviewRejectsFactsFromTheWrongOwnerOrObject() {
        val f = undoReviewFixture()
        fun prepare(h: RealityW06DevUndoReview.HouseholdFact = f.household,
                    finance: RealityW06DevUndoReview.FinanceFact = f.finance) = f.builder.prepare(f.original, h, finance)
        assertNotNull(prepare())
        assertNull(prepare(h = f.household.copy(purchaseRef = "other-purchase")))
        assertNull(prepare(finance = f.finance.copy(expenseId = "forged-expense")))
        assertNull(prepare(finance = f.finance.copy(principal = "other-principal")))
        assertNull(prepare(finance = f.finance.copy(accountId = "other-account")))
        assertNull(prepare(finance = f.finance.copy(currency = FinanceCurrencyCode.of("USD"))))
        assertNull(prepare(finance = f.finance.copy(amountMinor = 126L)))
        assertNull(prepare(finance = f.finance.copy(target = f.finance.target.copy(sequence = 12L))))
        val original = f.original.source
        assertNull(prepare(f.household.copy(target = original), f.finance.copy(target = original)))
    }

    @Test fun w06UndoReviewInvalidatesStaleFactsWithoutChangingBusinessKey() {
        val f = undoReviewFixture()
        val draft = checkNotNull(f.builder.prepare(f.original, f.household, f.finance))
        val plan = PreparedPlan.of(*draft.nodes.toTypedArray())
        val nextRevision = f.finance.copy(revision = f.finance.revision + 1)
        val changed = checkNotNull(f.builder.prepare(f.original, f.household, nextRevision))
        assertEquals(draft.key, changed.key)
        assertNotEquals(plan.planFingerprint, PreparedPlan.of(*changed.nodes.toTypedArray()).planFingerprint)
        assertNull(f.builder.verify(plan, plan.planFingerprint, f.original, f.household, nextRevision))

        val advancedPointer = f.household.target.copy(sequence = f.household.target.sequence + 1)
        val h = f.household.copy(target = advancedPointer)
        val fin = f.finance.copy(target = advancedPointer)
        val aba = checkNotNull(f.builder.prepare(f.original, h, fin))
        assertEquals(draft.key, aba.key)
        assertNotEquals(plan.planFingerprint, PreparedPlan.of(*aba.nodes.toTypedArray()).planFingerprint)
        assertNull(f.builder.verify(plan, plan.planFingerprint, f.original, h, fin))
    }

    private data class AtomicUndoFixture(
        val storage: UndoFixture,
        val root: Path,
        val database: Path,
        val selection: ar.com.faro.v5.maintenance.FileDevRootLease.W06UndoStageSelection,
        val digest: String,
        val candidate: RealityW06DevUndoTransaction.Candidate,
    )

    private fun atomicUndoFixture(label: String, from: UndoFixture? = null, w07: Boolean = false): AtomicUndoFixture {
        val paidSeal = if (w07) "7".repeat(64) else null
        val f = from ?: stagedUndoFixture(historical = true, paidSeal = paidSeal)
        val sourcePlan = plan(paidSeal = paidSeal)
        val codec = ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
        val root = java.nio.file.Files.createDirectory(sandbox.resolve("faro-w06-undo-stage-" + label)).toRealPath()
        val dir = java.nio.file.Files.createDirectory(root.resolve("stage"))
        val dbPath = java.nio.file.Files.copy(f.isolated, dir.resolve("reality.db"))
        val names = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
        for (name in names.filterNot { it == "reality.db" }) open(dir.resolve(name)).use {
            it.execSQL("CREATE TABLE fixture_support(id INTEGER PRIMARY KEY)")
        }
        val target = HouseholdReviewGeneration("target-" + label, 11L)
        val candidate = open(dbPath).use { db ->
            val sourceReview = undoOriginReview(db, f, sourcePlan)
            val envelope = codec.encode(sourcePlan)
            val returned = if (!w07) null else {
                val scope = D.Scope("local", generation.id, generation.sequence, expense.accountId, ars)
                val trace = D.PaidOrigin(D.Purchase(scope, purchase.purchaseRef), checkNotNull(sourceReview.receipt).receiptId, 125L, 1L)
                RealityW07CashReturn(D.ReturnFact(trace, 125L, 120L, D.Observation("finance-return", 1L, 130L)),
                    D.CreditHistory.VerifiedNone(trace, D.Observation("finance-no-linked-credit", 1L, 140L)))
            }
            val origin = checkNotNull(RealityW06DevUndoOriginReader(db, {}, codec::decode)
                .read(generation, "local", sourceReview, envelope, cashReturn = returned, now = returned?.let { 201L }))
            val builder = RealityW06DevUndoReview(ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create())
            val draft = checkNotNull(builder.prepare(origin,
                RealityW06DevUndoReview.HouseholdFact(target, origin.principal, origin.purchaseRef,
                    db.number("SELECT revision FROM household_confirmed_purchase")),
                RealityW06DevUndoReview.FinanceFact(target, origin.principal, origin.expenseId, origin.accountId,
                    origin.currency, origin.amountMinor, db.number("SELECT revision FROM finance_state"))))
            val undo = PreparedPlan.of(*draft.nodes.toTypedArray())
            val approved = ConversationPlanReviewSnapshot(ConversationId("w06-target-chat"), draft.key.value,
                "local-undo-review-ticket", 2L, undo.planFingerprint, draft.reviewText, ConversationPlanReviewState.APPROVED)
            RealityW06DevUndoTransaction.Candidate(origin.principal, sourceReview, envelope, approved, codec.encode(undo), returned)
        }
        fun sha(bytes: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        fun inode(path: Path): String {
            val m = java.nio.file.Files.readAttributes(path, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            return m.getValue("dev").toString() + ":" + m.getValue("ino").toString()
        }
        val content = (listOf("FARO_W06_UNDO_STAGE_PIN_V1", sha(generation.id.toByteArray()), generation.sequence.toString(),
            sha(target.id.toByteArray()), target.sequence.toString(), inode(root), inode(dir)) +
            names.map { "$it\t" + inode(dir.resolve(it)) }).joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)
        java.nio.file.Files.write(root.resolve(".w06-undo-stage-pin"), content)
        val selection = ar.com.faro.v5.maintenance.FileDevRootLease.W06UndoStageSelection(
            generation.id, generation.sequence, target.id, target.sequence)
        return AtomicUndoFixture(f, root, dbPath, selection, sha(content), candidate)
    }

    private fun atomicUndo(
        f: AtomicUndoFixture, clock: () -> Long = { 201L },
        household: () -> Boolean = { true }, finance: () -> Boolean = { true },
        afterHousehold: () -> Unit = {}, beforeCommit: () -> Unit = {},
        currentReturn: (() -> RealityW07CashReturn?)? = null,
    ): ApplyTransactionExecution {
        val gate = SingleProcessMaterialWriteGate()
        return ar.com.faro.v5.maintenance.FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, f.selection, f.digest)
                RealityW06DevUndoTransaction.execute(witness, gate, f.selection, f.candidate,
                    ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create(),
                    ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode,
                    RealityW06DevUndoTransaction.Authorizations(200L, 210L, clock,
                        { terms, fact ->
                            terms.original.receiptId.value == f.storage.originalReceipt &&
                                fact.purchaseRef=="purchase" && household()
                        },
                        { terms, fact ->
                            terms.fingerprint==f.candidate.approvedUndo.planFingerprint &&
                                fact.accountId=="cash" && fact.currency==ars && fact.amountMinor==125L && finance()
                        }, currentReturn = currentReturn ?: { f.candidate.cashReturn }),
                    afterHouseholdFixture=afterHousehold, beforeCommitFixture=beforeCommit)
            }
        }
    }

    private fun verifyAtomicUndo(f: AtomicUndoFixture, reversed: Boolean) {
        val n = if (reversed) 1L else 0L
        open(f.database).use { db ->
            db.assertCounts(1L, 1L, 1L+n, 1L)
            assertEquals(n, db.number("SELECT count(*) FROM w06_undo_bundle"))
            assertEquals(n, db.number("SELECT count(*) FROM w06_undo_household"))
            assertEquals(n, db.number("SELECT count(*) FROM w06_undo_finance"))
            assertEquals(1L-n, db.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
            assertEquals(0L, db.number("SELECT count(*) FROM finance_entry WHERE kind='INCOME'"))
            if (reversed) {
                assertEquals(f.storage.originalReceipt, db.text("SELECT original_receipt_id FROM w06_undo_bundle"))
                assertEquals(125L, db.number("SELECT amount_minor FROM w06_undo_finance"))
                assertEquals(1L, db.number("SELECT count(*) FROM w06_undo_bundle b JOIN execution_receipt r ON r.receipt_id=b.undo_receipt_id JOIN apply_attempt a ON a.transaction_id=r.transaction_id AND a.plan_fingerprint=r.plan_fingerprint WHERE a.state='COMMITTED'"))
            }
        }
        assertArrayEquals(f.storage.before, java.nio.file.Files.readAllBytes(f.storage.original))
    }


    @Test fun w07ReturnCommitsBothOwnersAndObservesReceipt() {
        val f = atomicUndoFixture("w07-return-link", w07 = true)
        val done = assertInstanceOf(ApplyTransactionExecution.Completed::class.java, atomicUndo(f))
        verifyAtomicUndo(f, true)
        assertFalse(atomicUndo(f) is ApplyTransactionExecution.Completed)
        val gate = SingleProcessMaterialWriteGate()
        ar.com.faro.v5.maintenance.FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, f.selection, f.digest)
                val started = f.candidate.approvedUndo.copy(state = ConversationPlanReviewState.APPLYING,
                    transactionId = done.receipt.transactionId)
                val proof = RealityW06DevUndoTransaction.inspectStarted(witness, gate, f.selection,
                    f.candidate.copy(approvedUndo = started, cashReturn = null),
                    ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create(),
                    ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode)
                assertEquals(done.receipt, proof?.receipt)
            }
        }
    }

    @Test fun w07ReturnMissingProofCannotUseLegacyUndo() {
        val f = atomicUndoFixture("w07-return-missing", w07 = true)
        val denied = assertInstanceOf(ApplyTransactionExecution.Rejected::class.java,
            atomicUndo(f.copy(candidate = f.candidate.copy(cashReturn = null))))
        assertEquals("w06_undo_current_facts_mismatch", denied.code)
        open(f.database).use {
            assertEquals(1L, it.number("SELECT count(*) FROM execution_receipt"))
            assertEquals(0L, it.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
    }

    @Test fun w07ReturnRejectsExistingLinkedCredit() {
        val f = atomicUndoFixture("w07-return-already-credited", w07 = true)
        val evidence = checkNotNull(f.candidate.cashReturn)
        open(f.database).use { db ->
            val origin = checkNotNull(RealityW06DevUndoOriginReader(db, {}, ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode)
                .read(generation, "local", f.candidate.sourceReview, f.candidate.sourceEnvelope, cashReturn = evidence, now = 201L))
            val key = RealityW07CashReturn.keyOfLinkedCredit(origin)
            db.prepare("INSERT INTO finance_entry VALUES (?,'cash',20,'INCOME','ARS','Reintegro','Reintegros',110,112,?)").use {
                it.bindText(1, key); it.bindText(2, RealityW07AfterSaleCredit.sourceLink(origin.receipt, key)); check(!it.step())
            }
        }
        val denied = assertInstanceOf(ApplyTransactionExecution.Rejected::class.java, atomicUndo(f))
        assertEquals("w06_undo_current_facts_mismatch", denied.code)
        open(f.database).use {
            assertEquals(0L, it.number("SELECT count(*) FROM w06_undo_bundle"))
            assertEquals(1L, it.number("SELECT count(*) FROM finance_entry WHERE kind='INCOME'"))
            assertEquals(1L, it.number("SELECT count(*) FROM execution_receipt"))
        }
    }

    @Test fun w07ReturnFactRevokedBeforeCommitRollsBackBoth() {
        val f = atomicUndoFixture("w07-return-revoked", w07 = true)
        var reached = false
        val got = atomicUndo(f, beforeCommit = { reached = true }, currentReturn = { f.candidate.cashReturn.takeUnless { reached } })
        assertTrue(reached)
        assertFalse(got is ApplyTransactionExecution.Completed)
        verifyAtomicUndo(f, false)
    }

    @Test fun w07ReturnRegressionW06AppliesWithoutW07Claim() {
        w06UndoTxnCommitsBothReversalsAndOneLinkedReceipt()
    }

    @Test fun w06UndoTxnCommitsBothReversalsAndOneLinkedReceipt() {
        val f = atomicUndoFixture("commit")
        val done = assertInstanceOf(ApplyTransactionExecution.Completed::class.java, atomicUndo(f))
        open(f.database).use {
            assertEquals(done.receipt.receiptId.value, it.text("SELECT undo_receipt_id FROM w06_undo_bundle"))
        }
        verifyAtomicUndo(f, true)
    }

    @Test fun w06UndoTxnFinanceDenialAfterHouseholdRevertsBothWithoutReceipt() {
        val f = atomicUndoFixture("finance-denied")
        var afterHousehold = false
        val result = atomicUndo(f, finance={ !afterHousehold }, afterHousehold={ afterHousehold = true })
        assertTrue(afterHousehold)
        val rejected = assertInstanceOf(ApplyTransactionExecution.Rejected::class.java, result)
        assertEquals(PlanNodeId("w06.undo.finance"), rejected.nodeId)
        verifyAtomicUndo(f, false)
    }

    @Test fun w06UndoTxnFinalExpiryRollsBackEvenProvisionalReceipt() {
        val f = atomicUndoFixture("late-expiry")
        var now = 201L
        assertInstanceOf(ApplyTransactionExecution.RecoveryRequired::class.java,
            atomicUndo(f, clock={ now }, beforeCommit={ now = 210L }))
        assertEquals(210L, now)
        verifyAtomicUndo(f, false)
    }

    @Test fun w06UndoTxnExistingCommitOrPreparedNeverRunsAgain() {
        val committed = atomicUndoFixture("replay-commit")
        assertInstanceOf(ApplyTransactionExecution.Completed::class.java, atomicUndo(committed))
        var reachedDuplicate = false
        assertInstanceOf(ApplyTransactionExecution.RecoveryRequired::class.java, atomicUndo(committed,
            household={ reachedDuplicate = true; false }))
        assertFalse(reachedDuplicate)
        verifyAtomicUndo(committed, true)
        val prepared = atomicUndoFixture("replay-prepared", committed.storage)
        var open = true
        assertInstanceOf(ApplyTransactionExecution.Rejected::class.java,
            atomicUndo(prepared, finance={ open }, afterHousehold={ open = false }))
        var reachedOwner = false
        assertInstanceOf(ApplyTransactionExecution.RecoveryRequired::class.java,
            atomicUndo(prepared, household={ reachedOwner = true; false }))
        assertFalse(reachedOwner)
        verifyAtomicUndo(prepared, false)
    }

    private fun <T> withReviewedUndo(
        f: AtomicUndoFixture,
        block: (RealityW06DevUndoReviewedHost, ar.com.faro.v5.workspace.ConversationWorkspaceStore) -> T,
    ): T {
        val gate = SingleProcessMaterialWriteGate()
        return ar.com.faro.v5.maintenance.FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val w = lease.issueW06UndoStageWitness(gate, f.selection, f.digest)
                val path = f.database.resolveSibling("workspace.db")
                ar.com.faro.v5.workspace.ConversationWorkspaceStore.withPlanVerifier(path.toString(),
                    ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier).use { store ->
                    val host = RealityW06DevUndoReviewedHost(w, gate, f.selection, store,
                        ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create(),
                        ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode
                    ) { store.snapshot().workspace.activeConversationId == it }
                    block(host, store)
                }
            }
        }
    }

    private fun readyUndoReview(f: AtomicUndoFixture, workspace: ar.com.faro.v5.workspace.ConversationWorkspaceStore):
        ConversationPlanReviewSnapshot {
        val source = f.candidate.approvedUndo
        val chat = source.conversationId
        check(immediateUndoReview { workspace.createAndSelect(chat, 200L, IdempotencyKey("select-review-undo")) }
            is ConversationSelectionResult.Saved)
        val timeline = checkNotNull(immediateUndoReview { workspace.readTimeline(chat) })
        val created = assertInstanceOf(ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult.Saved::class.java,
            immediateUndoReview { workspace.createPlanReview(ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest(
                chat, source.reviewId, timeline.authorityToken, timeline.revision, source.planFingerprint,
                source.reviewText, f.candidate.undoEnvelope, IdempotencyKey("new-review-undo"))) }).review
        return assertInstanceOf(ConversationReviewDecision.Saved::class.java, immediateUndoReview {
            workspace.decide(ConversationPlanReviewIntent.Approve(created.context()), IdempotencyKey("approve-review-undo"))
        }).review
    }

    private fun AtomicUndoFixture.origin() = RealityW06DevUndoReviewedHost.Source(
        candidate.principal, candidate.sourceReview, candidate.sourceEnvelope)

    private fun hostAuth(finance: () -> Boolean = { true }) = RealityW06DevUndoTransaction.Authorizations(
        200L, 210L, { 201L },
        { terms, fact -> terms.key.value.startsWith("w06-undo:") && fact.purchaseRef == "purchase" },
        { terms, fact -> terms.original.receiptId.value.isNotBlank() && fact.accountId == "cash" && finance() })

    @Test fun w06UndoWorkspaceObservesOneExactDurableReceipt() {
        val f = atomicUndoFixture("workspace-commit")
        withReviewedUndo(f) { host, workspace ->
            val approved = readyUndoReview(f, workspace)
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            val done = assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed::class.java,
                host.apply(f.origin(), approved.context(), hostAuth()))
            val review = immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
            assertEquals(ConversationPlanReviewState.COMMITTED, review.state)
            assertEquals(approved.revision + 2L, review.revision)
            assertEquals(done.receipt, review.receipt)
            assertEquals(review.transactionId, done.receipt.transactionId)
        }
        verifyAtomicUndo(f, true)
    }

    @Test fun w06UndoWorkspaceReconcilesLostCommitObservationWithoutGrants() {
        val f = atomicUndoFixture("workspace-lost")
        val applying = withReviewedUndo(f) { host, workspace ->
            val approved = readyUndoReview(f, workspace)
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                host.apply(f.origin(), approved.context(), hostAuth(), afterCommitFixture = { error("fixture lost observation") }))
            immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
        }
        assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
        verifyAtomicUndo(f, true)
        withReviewedUndo(f) { host, workspace ->
            val result = host.reconcile(f.origin(), applying.context())
            val committed = assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed::class.java, result)
            assertEquals(applying.transactionId, committed.receipt.transactionId)
            assertEquals(committed.receipt, immediateUndoReview { workspace.reviews(applying.conversationId) }.single().receipt)
        }
        verifyAtomicUndo(f, true)
    }

    @Test fun w06UndoWorkspacePreparedUnknownNeverReexecutes() {
        val f = atomicUndoFixture("workspace-unknown")
        val unknown = withReviewedUndo(f) { host, workspace ->
            val approved = readyUndoReview(f, workspace)
            var financeLive = true
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                host.apply(f.origin(), approved.context(), hostAuth { financeLive }, afterHouseholdFixture = { financeLive = false }))
            immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
        }
        assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, unknown.state)
        assertNull(unknown.receipt)
        withReviewedUndo(f) { host, workspace ->
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                host.reconcile(f.origin(), unknown.context()))
            assertEquals(unknown, immediateUndoReview { workspace.reviews(unknown.conversationId) }.single())
        }
        verifyAtomicUndo(f, false)
    }

    @Test fun w06UndoWorkspaceRejectsWrongContextAndUnprovenOrigin() {
        val f = atomicUndoFixture("workspace-wrong")
        withReviewedUndo(f) { host, workspace ->
            val approved = readyUndoReview(f, workspace)
            assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Denied::class.java,
                host.apply(f.origin(), approved.context().copy(expectedRevision = approved.revision - 1L), hostAuth()))
            assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Denied::class.java,
                host.apply(f.origin().copy(envelope = byteArrayOf(0)), approved.context(), hostAuth()))
            assertEquals(approved, immediateUndoReview { workspace.reviews(approved.conversationId) }.single())
        }
        open(f.database).use {
            it.assertCounts(1L, 1L, 1L, 1L)
            assertEquals(0L, it.number("SELECT count(*) FROM w06_undo_bundle"))
            assertEquals(0L, it.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
        assertArrayEquals(f.storage.before, java.nio.file.Files.readAllBytes(f.storage.original))
    }

    private fun runUndoChild(f: AtomicUndoFixture, mode: String, expectedExit: Int, marker: String) {
        val runtime = checkNotNull(System.getProperty("faro.reality.test.runtimeClasspath"))
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val output = java.nio.file.Files.createTempFile(f.root, "worker-output-", ".txt")
        val process = ProcessBuilder(javaBin.toString(), "-cp", runtime, RealityW06DevUndoCrashWorker::class.java.name,
            mode, f.root.toString()).redirectErrorStream(true).redirectOutput(output.toFile()).start()
        try {
            check(process.pid() != ProcessHandle.current().pid()) { "Expected a distinct OS process" }
            check(process.waitFor(25L, java.util.concurrent.TimeUnit.SECONDS)) { "Undo worker timed out" }
            val log = java.nio.file.Files.readString(output)
            assertEquals(expectedExit, process.exitValue(), log)
            assertTrue(log.lineSequence().any { it == marker + ":" + process.pid() }, log)
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                process.waitFor(5L, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    private fun prepareUndoChild(f: AtomicUndoFixture): ConversationPlanReviewSnapshot {
        val approved = withReviewedUndo(f) { _, workspace -> readyUndoReview(f, workspace) }
        val src = f.candidate.sourceReview
        val sourceReceipt = checkNotNull(src.receipt)
        val p = java.util.Properties()
        mapOf(
            "source" to f.selection.sourceGeneration, "sourceSeq" to f.selection.sourceSequence.toString(),
            "target" to f.selection.targetGeneration, "targetSeq" to f.selection.targetSequence.toString(),
            "pin" to f.digest, "principal" to f.candidate.principal,
            "sourceReceipt" to sourceReceipt.receiptId.value, "sourceTx" to sourceReceipt.transactionId.value,
            "sourceFp" to sourceReceipt.planFingerprint.value, "sourceChat" to src.conversationId.value,
            "sourceReview" to src.reviewId, "sourceToken" to src.authorityToken, "sourceRev" to src.revision.toString(),
            "sourceText" to src.reviewText, "targetChat" to approved.conversationId.value,
            "targetReview" to approved.reviewId, "targetToken" to approved.authorityToken,
            "targetRev" to approved.revision.toString(), "targetFp" to approved.planFingerprint.value,
        ).forEach { (k, v) -> p.setProperty(k, v) }
        java.nio.file.Files.newOutputStream(f.root.resolve("fixture-worker.properties")).use { p.store(it, "synthetic") }
        java.nio.file.Files.write(f.root.resolve("fixture-source-envelope.bin"), f.candidate.sourceEnvelope)
        return approved
    }

    @Test fun w06UndoProcessHaltBeforeCommitLeavesPreparedAndNeitherReversal() {
        val f = atomicUndoFixture("halt-before")
        val approved = prepareUndoChild(f)
        runUndoChild(f, "before", 78, "BEFORE_SQL_COMMIT")
        withReviewedUndo(f) { host, workspace ->
            val applying = immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
            assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                host.reconcile(f.origin(), applying.context()))
            val unknown = immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
            assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, unknown.state)
            assertEquals(applying.transactionId, unknown.transactionId)
            assertNull(unknown.receipt)
        }
        verifyAtomicUndo(f, false)
    }

    @Test fun w06UndoProcessHaltAfterCommitRecoversSameReceiptWithoutReplay() {
        val f = atomicUndoFixture("halt-after")
        val approved = prepareUndoChild(f)
        runUndoChild(f, "after", 79, "AFTER_SQL_COMMIT")
        val wal = f.database.resolveSibling("reality.db-wal")
        assertTrue(java.nio.file.Files.size(wal) > 32L)
        withReviewedUndo(f) { host, workspace ->
            val applying = immediateUndoReview { workspace.reviews(approved.conversationId) }.single()
            assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
            assertNull(applying.receipt)
            val done = assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed::class.java,
                host.reconcile(f.origin(), applying.context()))
            assertEquals(applying.transactionId, done.receipt.transactionId)
            assertEquals(approved.planFingerprint, done.receipt.planFingerprint)
            assertEquals(done.receipt, immediateUndoReview { workspace.reviews(approved.conversationId) }.single().receipt)
        }
        verifyAtomicUndo(f, true)
    }

    @Test fun w06UndoProcessExcludesPeerAtCommitAndAllowsReacquisitionAfterClose() {
        val f = atomicUndoFixture("peer")
        withReviewedUndo(f) { host, workspace ->
            val approved = readyUndoReview(f, workspace)
            assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed::class.java,
                host.apply(f.origin(), approved.context(), hostAuth(),
                    beforeCommitFixture = { runUndoChild(f, "probe", 81, "OCCUPIED") }))
        }
        runUndoChild(f, "probe", 0, "ACQUIRED")
        verifyAtomicUndo(f, true)
    }

    private data class OwnerRig(
        val grants: RealityW06DevUndoOwnerGrants,
        val h: RealityW06DevUndoOwnerGrants.HouseholdScope,
        val f: RealityW06DevUndoOwnerGrants.FinanceScope,
        val host: RealityW06DevUndoReviewedHost,
        val workspace: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
    )

    private fun <T> withUndoOwners(
        f: AtomicUndoFixture, clock: () -> Long = { 200L },
        approvesHouse: (RealityW06DevUndoOwnerGrants.HouseholdScope) -> Boolean = { true },
        approvesFinance: (RealityW06DevUndoOwnerGrants.FinanceScope) -> Boolean = { true },
        block: (OwnerRig) -> T,
    ): T {
        val gate = SingleProcessMaterialWriteGate()
        return ar.com.faro.v5.maintenance.FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, f.selection, f.digest)
                val target = HouseholdReviewGeneration(f.selection.targetGeneration, f.selection.targetSequence)
                val receipt = checkNotNull(f.candidate.sourceReview.receipt)
                val terms = RealityW06DevUndoTransaction.Terms(IdempotencyKey(f.candidate.approvedUndo.reviewId),
                    receipt, f.candidate.approvedUndo.planFingerprint)
                val (h, finance) = open(f.database).use { db ->
                    RealityW06DevUndoOwnerGrants.HouseholdScope(terms,
                        RealityW06DevUndoReview.HouseholdFact(target, "local", "purchase",
                            db.number("SELECT revision FROM household_confirmed_purchase"))) to
                    RealityW06DevUndoOwnerGrants.FinanceScope(terms,
                        RealityW06DevUndoReview.FinanceFact(target, "local", intent, "cash", ars, 125L,
                            db.number("SELECT revision FROM finance_state")))
                }
                val grants = RealityW06DevUndoOwnerGrants(witness, gate, f.selection, clock,
                    { it == h && approvesHouse(it) }, { it == finance && approvesFinance(it) })
                ar.com.faro.v5.workspace.ConversationWorkspaceStore.withPlanVerifier(
                    f.database.resolveSibling("workspace.db").toString(),
                    ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier).use { workspace ->
                    val host = RealityW06DevUndoReviewedHost(witness, gate, f.selection, workspace,
                        ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog.create(),
                        ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec::decode
                    ) { workspace.snapshot().workspace.activeConversationId == it }
                    block(OwnerRig(grants, h, finance, host, workspace))
                }
            }
        }
    }

    @Test fun w06UndoOwnerGrantsRequireTwoIndependentIssuersNotAReview() {
        val f = atomicUndoFixture("grants-independent")
        var householdChecks = 0
        var financeChecks = 0
        withUndoOwners(f, approvesHouse={ householdChecks++; true }, approvesFinance={ financeChecks++; false }) { rig ->
            val approved = readyUndoReview(f, rig.workspace)
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            assertNotNull(rig.grants.issueHousehold(rig.h, 210L))
            assertEquals(1, householdChecks)
            assertEquals(0, financeChecks)
            assertNull(rig.grants.issueFinance(rig.f, 210L))
            assertEquals(1, financeChecks)
        }
        open(f.database).use {
            it.assertCounts(1L, 1L, 1L, 1L)
            assertEquals(0L, it.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
    }

    @Test fun w06UndoOwnerGrantsAdmitOneExactUndoAndCannotBeReused() {
        val f = atomicUndoFixture("grants-commit")
        withUndoOwners(f) { rig ->
            val approved = readyUndoReview(f, rig.workspace)
            val h = checkNotNull(rig.grants.issueHousehold(rig.h, 210L))
            val finance = checkNotNull(rig.grants.issueFinance(rig.f, 210L))
            val done = rig.grants.withClaims(h, finance) { auth -> rig.host.apply(f.origin(), approved.context(), auth) }
            assertInstanceOf(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed::class.java, done)
            assertNull(rig.grants.withClaims(h, finance) { error("consumed grants were reused") })
        }
        verifyAtomicUndo(f, true)
    }

    @Test fun w06UndoOwnerGrantsRevokeFinanceOrHouseholdWhileTransactionRuns() {
        val f = atomicUndoFixture("grants-f-revoke")
        withUndoOwners(f) { rig ->
            val approved = readyUndoReview(f, rig.workspace)
            val h = checkNotNull(rig.grants.issueHousehold(rig.h, 210L))
            val finance = checkNotNull(rig.grants.issueFinance(rig.f, 210L))
            var reachedFirst = false
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                rig.grants.withClaims(h, finance) { a -> rig.host.apply(f.origin(), approved.context(), a,
                    afterHouseholdFixture={ reachedFirst=true; check(rig.grants.revokeFinance(finance)) }) })
            assertTrue(reachedFirst)
        }
        verifyAtomicUndo(f, false)
        val g = atomicUndoFixture("grants-h-revoke", f.storage)
        withUndoOwners(g) { rig ->
            val approved = readyUndoReview(g, rig.workspace)
            val h = checkNotNull(rig.grants.issueHousehold(rig.h, 210L))
            val finance = checkNotNull(rig.grants.issueFinance(rig.f, 210L))
            var reachedFinal = false
            assertEquals(ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired,
                rig.grants.withClaims(h, finance) { a -> rig.host.apply(g.origin(), approved.context(), a,
                    beforeCommitFixture={ reachedFinal=true; check(rig.grants.revokeHousehold(h)) }) })
            assertTrue(reachedFinal)
        }
        verifyAtomicUndo(g, false)
    }

    @Test fun w06UndoOwnerGrantsRejectForeignFactsOldEpochAndEscapedBorrow() {
        val f = atomicUndoFixture("grants-stale")
        val escaped = withUndoOwners(f) { rig ->
            val bad = rig.f.copy(fact=rig.f.fact.copy(accountId="other"))
            assertNull(rig.grants.issueFinance(bad, 210L))
            val h1 = checkNotNull(rig.grants.issueHousehold(rig.h, 210L))
            val h2 = checkNotNull(rig.grants.issueHousehold(rig.h, 210L))
            val finance = checkNotNull(rig.grants.issueFinance(rig.f, 210L))
            assertTrue(h1.epoch < h2.epoch)
            assertFalse(rig.grants.revokeHousehold(h1))
            assertNull(rig.grants.withClaims(h1, finance) { error("replaced grant was accepted") })
            Triple(rig.grants, h2, finance)
        }
        assertThrows(IllegalStateException::class.java) {
            escaped.first.withClaims(escaped.second, escaped.third) { error("escaped active stage") }
        }
        open(f.database).use {
            it.assertCounts(1L, 1L, 1L, 1L)
            assertEquals(0L, it.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
    }

    private fun session(file: Path, admission: RealityW06Sql16AtomicAdmission = owner) = RealityStore(
        file.toString(), planningStage8 = true, materialWriteGate = SingleProcessMaterialWriteGate(),
        householdActive16DevReadOnly = { true }, w06AtomicDev = admission, receiptClockEpochMillis = { 101L },
    )

    private fun migrated(policy: Boolean = true): Path {
        val file = sandbox.resolve("core.sqlite")
        RealityStore(file.toString(), planningStage8 = true).close()
        open(file).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('cash','Efectivo','ARS','CASH')")
            db.execSQL("INSERT INTO finance_account_opening VALUES ('cash','opening',500)")
            RealityFinance9Schema.installOnStagedEightConnection(db, "w06-core", "a".repeat(64), 1L)
            RealityHousehold10Schema.installOnStagedNineConnection(db)
            RealityHousehold11ReceiptSchema.installOnStagedTenConnection(db)
            RealityHousehold12PurchaseSchema.installOnStagedElevenConnection(db)
            RealityHousehold13CompensationSchema.installOnStagedTwelveConnection(db) {}
            RealityHousehold14ReservationSchema.installOnStagedThirteenConnection(db) {}
            RealityHousehold15ConsumptionSchema.installOnStagedFourteenConnection(db) {}
            assertEquals(0L, db.number("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {}
        if (policy) open(file).use { db ->
            db.prepare("INSERT INTO finance_acl_policy VALUES (?, ?, ?, ?, ?, 1, 0, 500)").use {
                it.bindText(1, owner.financePrincipalHash())
                it.bindText(2, generation.id)
                it.bindLong(3, generation.sequence)
                it.bindText(4, FinanceOperations.ENTRY_RECORD.value)
                it.bindText(5, "cash")
                check(!it.step())
            }
        }
        return file
    }

    private fun open(file: Path) = BundledSQLiteDriver().open(file.toString()).also { it.execSQL("PRAGMA foreign_keys=ON") }
    private fun SQLiteConnection.number(sql: String) = prepare(sql).use { check(it.step()); it.getLong(0) }
    private fun SQLiteConnection.text(sql: String) = prepare(sql).use { check(it.step()); it.getText(0) }

    private fun assertRolledBack(file: Path) = open(file).use { db ->
        db.assertCounts(0L, 0L, 0L, 0L)
        assertEquals(0L, db.number("SELECT revision FROM finance_state"))
        assertEquals(1L, db.number("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
    }

    private fun SQLiteConnection.assertCounts(purchases: Long, expenses: Long, receipts: Long, grants: Long) {
        assertEquals(purchases, number("SELECT count(*) FROM household_confirmed_purchase"))
        assertEquals(expenses, number("SELECT count(*) FROM finance_entry"))
        assertEquals(receipts, number("SELECT count(*) FROM execution_receipt"))
        assertEquals(grants, number("SELECT count(*) FROM finance_apply_grant"))
        for (table in listOf("reality_outbox", "household_stock_receipt", "household_stock_consumption_event")) {
            assertEquals(0L, number("SELECT count(*) FROM " + table), table)
        }
        assertEquals(0L, number("SELECT count(*) FROM pragma_foreign_key_check"))
    }
}
