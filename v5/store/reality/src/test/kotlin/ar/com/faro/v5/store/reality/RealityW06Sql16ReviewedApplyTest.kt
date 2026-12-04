package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.workspace.*
import kotlin.coroutines.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityW06Sql16ReviewedApplyTest {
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

    private fun plan(financeRevision: Long = 0): PreparedPlan {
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
        return PreparedPlan.of(
            ApplyPlanNode(p, PreparedOperation(h, purchase.payload, DependencyStampSet.of(quote), IdempotencyKey(intent + ":purchase")), emptySet()),
            ApplyPlanNode(e, PreparedOperation(f, FinanceEntryRecordPayload.payload(expense), DependencyStampSet.of(acct),
                IdempotencyKey(intent + ":expense")), setOf(p)),
        )
    }

    private fun auth(
        plan: PreparedPlan, revision: Long = 0L, clock: () -> Long = { 101L },
        household: (HouseholdManualPurchaseReview) -> Boolean = { it == purchase },
    ) = RealityW06Sql16Authorization(plan.planFingerprint, ars, 125L, 19L, revision, 1L,
        "w06-grant", 100L, 200L, household, clock)

    private val gate = SingleProcessMaterialWriteGate()
    private val chat = ConversationId("w06-selected")
    private val workspaceFile get() = sandbox.resolve("workspace.sqlite").toString()

    private fun workspace() = ConversationWorkspaceStore.withPlanVerifier(
        workspaceFile, CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate,
    )

    private fun <T> call(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return requireNotNull(result).getOrThrow()
    }

    private fun review(ws: ConversationWorkspaceStore, p: PreparedPlan, approve: Boolean): ConversationPlanReviewSnapshot {
        assertInstanceOf(ConversationSelectionResult.Saved::class.java,
            call { ws.createAndSelect(chat, 10L, IdempotencyKey("w06-create-chat")) })
        val token = requireNotNull(call { ws.read(chat) }).authorityToken
        val pending = assertInstanceOf(WorkspacePlanReviewWriteResult.Saved::class.java, ws.createPlanReview(
            WorkspacePlanReviewCreateRequest(chat, intent, token, ws.snapshot().revision, p.planFingerprint,
                "Compra y gasto en ARS", PreparedPlanEnvelopeCodec.encode(p), IdempotencyKey("w06-create-review")),
        )).review
        if (!approve) return pending
        return assertInstanceOf(ConversationReviewDecision.Saved::class.java, call {
            ws.decide(ConversationPlanReviewIntent.Approve(pending.context()), IdempotencyKey("w06-human-approval"))
        }).review
    }

    private fun runner(reality: RealityStore, ws: ConversationWorkspaceStore, port: TrustedConversationApplyReviewPort = ws) =
        RealityW06Sql16ReviewedApply(reality, port, PreparedPlanEnvelopeCodec::decode) {
            ws.snapshot().workspace.activeConversationId == it
        }

    @Test
    fun durableApplyCasRunsOutsideRealityMonitorAndBindsOneReceipt() {
        val file = migrated()
        val p = plan()
        var began = false
        session(file).use { reality -> workspace().use { ws ->
            val approved = review(ws, p, true)
            val pool = Executors.newSingleThreadExecutor()
            try {
                val probing = object : TrustedConversationApplyReviewPort by ws {
                    override fun advance(i: ConversationPlanReviewIntent, k: IdempotencyKey, a: ApplyAttemptLookupPort,
                        r: ExecutionReceiptLookupPort,
                    ): ConversationReviewDecision {
                        if (i is ConversationPlanReviewIntent.BeginApply) {
                            val seen = pool.submit<ApplyAttemptSnapshot?> { a.find(i.identity.transactionId) }.get(5, TimeUnit.SECONDS)
                            assertEquals(ApplyAttemptJournalState.PREPARED, seen?.state)
                            assertNull(r.find(i.identity.transactionId))
                            began = true
                        }
                        return ws.advance(i, k, a, r)
                    }
                }
                val done = assertInstanceOf(ReviewedConversationApplyResult.Committed::class.java,
                    runner(reality, ws, probing).apply(approved.context(), auth(p)))
                assertTrue(began)
                assertEquals(done.review.receipt, done.receipt)
                assertEquals(done.review.transactionId, done.receipt.transactionId)
                assertEquals(approved.revision + 2L, done.review.revision)
                assertEquals(done.receipt, requireNotNull(ws.loadCommitted(done.review.context())).review.receipt)
                assertTrue(reality.hasExactW06Sql16Commit(p, auth(p), done.receipt))
                assertFalse(reality.hasExactW06Sql16Commit(p, auth(p), done.receipt.copy(receiptId = ReceiptId("foreign"))))
            } finally {
                pool.shutdownNow()
            }
        } }
        open(file).use { it.assertCounts(1L, 1L, 1L, 1L) }
    }

    @Test
    fun unapprovedReviewCannotEvenReservePreparedAttempt() {
        val file = migrated()
        val p = plan()
        session(file).use { reality -> workspace().use { ws ->
            val pending = review(ws, p, false)
            assertEquals(ReviewedConversationApplyResult.Denied("w06_approval_unavailable"),
                runner(reality, ws).apply(pending.context(), auth(p)))
        } }
        open(file).use {
            it.assertCounts(0L, 0L, 0L, 0L)
            assertEquals(0L, it.number("SELECT count(*) FROM apply_attempt"))
        }
    }

    @Test
    fun realWorkspaceRejectsStaleBeginAndPreparedIsNotAReplayGrant() {
        val file = migrated()
        val p = plan()
        session(file).use { reality -> workspace().use { ws ->
            val approved = review(ws, p, true)
            val stale = object : TrustedConversationApplyReviewPort by ws {
                override fun advance(i: ConversationPlanReviewIntent, k: IdempotencyKey, a: ApplyAttemptLookupPort,
                    r: ExecutionReceiptLookupPort,
                ): ConversationReviewDecision {
                    val begin = assertInstanceOf(ConversationPlanReviewIntent.BeginApply::class.java, i)
                    return ws.advance(begin.copy(context = begin.context.copy(expectedRevision = begin.context.expectedRevision - 1L)),
                        k, a, r).also { assertEquals(ConversationReviewDecision.StaleOrUnavailable, it) }
                }
            }
            assertEquals(ReviewedConversationApplyResult.Denied("w06_review_cas_denied"),
                runner(reality, ws, stale).apply(approved.context(), auth(p)))
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired,
                runner(reality, ws).apply(approved.context(), auth(p)))
            assertEquals(ConversationPlanReviewState.APPROVED, ws.load(approved.context())?.review?.state)
        } }
        assertRolledBack(file)
    }

    @Test
    fun failureAfterRealityCommitKeepsApplyingAndReopenNeverRepeatsEffects() {
        val file = migrated()
        val p = plan()
        session(file).use { reality -> workspace().use { ws ->
            val approved = review(ws, p, true)
            val outage = object : TrustedConversationApplyReviewPort by ws {
                override fun advance(i: ConversationPlanReviewIntent, k: IdempotencyKey, a: ApplyAttemptLookupPort,
                    r: ExecutionReceiptLookupPort,
                ): ConversationReviewDecision {
                    if (i is ConversationPlanReviewIntent.ObserveCommitted) error("fixture interrupts receipt delivery")
                    return ws.advance(i, k, a, r)
                }
            }
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired,
                runner(reality, ws, outage).apply(approved.context(), auth(p)))
        } }
        session(file).use { reality -> workspace().use { ws ->
            val original = call { ws.reviews(chat) }.single()
            assertEquals(ConversationPlanReviewState.APPLYING, original.state)
            val receipt = requireNotNull(reality.executionReceiptLookup.find(checkNotNull(original.transactionId)))
            assertTrue(reality.hasExactW06Sql16Commit(p, auth(p), receipt))
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired,
                runner(reality, ws).apply(original.context(), auth(p)))
            assertEquals(original, call { ws.reviews(chat) }.single())
        } }
        open(file).use { it.assertCounts(1L, 1L, 1L, 1L) }
    }

    private fun session(file: Path) = RealityStore(
        file.toString(), planningStage8 = true, materialWriteGate = gate,
        householdActive16DevReadOnly = { true }, w06AtomicDev = owner, receiptClockEpochMillis = { 101L },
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
