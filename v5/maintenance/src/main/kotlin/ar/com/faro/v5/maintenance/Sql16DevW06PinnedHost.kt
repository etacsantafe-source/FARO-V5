package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import ar.com.faro.v5.store.reality.RealityW06Sql16PinnedCore
import ar.com.faro.v5.store.reality.RealityW07AfterSaleCredit
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult

/** Trusted DEV Household owner. Its exact scoped permission is held through Reality COMMIT. */
internal class Sql16DevW06HouseholdAuthority(
    val principal: String, private val epoch: String,
    private val archiveReader: ((HouseholdManualPurchaseReview) -> Sql16DevW07PaidTerms.Offer?)? = null,
    private val quote: (HouseholdManualPurchaseReview) -> Quote?,
) {
    data class Quote(
        val currency: FinanceCurrencyCode, val totalMinor: Long, val revision: Long,
        val offer: Sql16DevW07PaidTerms.Offer? = null,
    )
    private var revoked = false

    @Synchronized fun revoke() { revoked = true }
    @Synchronized fun terms(purchase: HouseholdManualPurchaseReview): Quote? =
        if (!revoked && purchase.principal == principal && purchase.hostEpoch == epoch) quote(purchase) else null

    @Synchronized fun archivedOffer(purchase: HouseholdManualPurchaseReview): Sql16DevW07PaidTerms.Offer? =
        if (!revoked && purchase.principal == principal && purchase.hostEpoch == epoch) archiveReader?.invoke(purchase) else null

    @Synchronized fun <T> holdArchived(
        purchase: HouseholdManualPurchaseReview, block: (Sql16DevW07PaidTerms.Offer) -> T,
    ): T? = archivedOffer(purchase)?.let(block)

    @Synchronized fun <T> hold(purchase: HouseholdManualPurchaseReview, block: (Quote) -> T): T? =
        terms(purchase)?.let(block)
}

/** Independent Finance administration and live session fence; neither approves a Review. */
internal class Sql16DevW06FinanceAdministrator(
    private val paidReader: ((String) -> Sql16DevW07PaidTerms.ConfirmedLocal?)? = null,
    private val financingReader: ((String) -> W07DeferredFinance.Financing?)? = null,
    private val accreditationReader: ((ReceiptId) -> W07DeferredFinance.Accreditation?)? = null,
    private val creditAdminAllowed: ((FinanceAccountId, FinanceCurrencyCode, RealityW06Sql16PinnedCore.PolicyChange) -> Boolean)? = null,
    private val scheduleAdminAllowed: ((FinanceAccountId, FinanceCurrencyCode, RealityW06Sql16PinnedCore.PolicyChange) -> Boolean)? = null,
    private val allowed: (FinanceAccountId, FinanceCurrencyCode, RealityW06Sql16PinnedCore.PolicyChange) -> Boolean,
) {
    private var revoked = false
    @Synchronized fun revoke() { revoked = true }
    @Synchronized fun <T> hold(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange,
        financed: Boolean = false,
        block: (() -> Boolean) -> T,
    ): T? {
        fun current() = !revoked && (if (financed) scheduleAdminAllowed?.invoke(account, currency, change) == true
            else allowed(account, currency, change))
        return if (current()) block(::current) else null
    }

    @Synchronized fun confirmedLocal(reference: String): Sql16DevW07PaidTerms.ConfirmedLocal? =
        if (revoked) null else paidReader?.invoke(reference)

    @Synchronized fun financing(reference: String): W07DeferredFinance.Financing? =
        if (revoked) null else financingReader?.invoke(reference)

    @Synchronized fun accreditation(receipt: ReceiptId): W07DeferredFinance.Accreditation? =
        if (revoked) null else accreditationReader?.invoke(receipt)

    @Synchronized fun <T> holdCredit(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange,
        block: (() -> Boolean) -> T,
    ): T? {
        fun current() = !revoked && creditAdminAllowed?.invoke(account, currency, change) == true
        return if (current()) block(::current) else null
    }

    /** Only deny an otherwise valid grant; the durable policy and claim are still mandatory. */
    @Synchronized fun <T> holdBusiness(block: (() -> Boolean) -> T): T? {
        fun current() = !revoked
        return if (current()) block(::current) else null
    }
}

internal data class Sql16DevW06PurchaseExpense(
    val purchase: HouseholdManualPurchaseReview, val expense: FinanceEntryRecord,
    val paymentRef: String? = null,
)

internal data class Sql16DevW07FinancedPurchase(val purchase: HouseholdManualPurchaseReview, val account: FinanceAccountId)

internal interface Sql16DevW06PinnedHost {
    fun previewW07Benefit(context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): W07DeferredFinance.BenefitAssessment
    suspend fun submitCredit(origin: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot?
    suspend fun approveCredit(context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext,
        command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot?
    fun applyCredit(context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext,
        command: Sql16DevW06PurchaseExpense): ReviewedConversationApplyResult
    fun recoverCredit(context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext): ReviewedConversationApplyResult
    fun creditPolicy(account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange): Long?
    suspend fun submitFinanced(chat: ConversationId, command: Sql16DevW07FinancedPurchase): ConversationPlanReviewSnapshot?
    suspend fun approveFinanced(context: ConversationPlanReviewContext, command: Sql16DevW07FinancedPurchase): ConversationPlanReviewSnapshot?
    fun applyFinanced(context: ConversationPlanReviewContext, command: Sql16DevW07FinancedPurchase): ReviewedConversationApplyResult
    suspend fun submit(chat: ConversationId, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot?
    suspend fun approve(context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot?
    fun apply(context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ReviewedConversationApplyResult
    fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult
    fun financePolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange,
    ): Long?
}

internal fun <T> useSql16DevW06PinnedHost(
    witness: FileDevRootLease.W06RealityWitness, expected: ActiveGenerationPointer, gate: SingleProcessMaterialWriteGate,
    household: Sql16DevW06HouseholdAuthority, finance: Sql16DevW06FinanceAdministrator,
    clock: () -> Long, quarantine: (Throwable) -> Unit, beforeCommitFixture: () -> Unit,
    afterCommitFixture: () -> Unit, w07PaidMode: Boolean, w07FinancedMode: Boolean, block: (Sql16DevW06PinnedHost) -> T,
): T {
    val generation = HouseholdReviewGeneration(expected.generationId.value, expected.sequence)
    val file = witness.requireRealityFile(gate, generation.id, generation.sequence)
    val directory = file.parent
    var live = true
    fun requireLive() {
        check(live && witness.requireRealityFile(gate, generation.id, generation.sequence) == file)
    }
    val resources = mutableListOf<AutoCloseable>()
    var primary: Throwable? = null
    fun <R : AutoCloseable> retain(open: () -> R): R = try {
        open().also { resources.add(it) }
    } catch (failure: Throwable) {
        if (failure.suppressed.isNotEmpty()) {
            try { quarantine(failure) } catch (close: Throwable) {
                if (close !== failure) failure.addSuppressed(close)
            }
        }
        throw failure
    }
    try {
        for (name in GenerationStoreFiles.WORKSPACE_V2 - setOf(GenerationStoreFiles.REALITY, GenerationStoreFiles.WORKSPACE)) {
            requireLive()
            val db = retain { BundledSQLiteDriver().open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW) }
            Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, target = true))
        }
        requireLive()
        val workspace = retain {
            ConversationWorkspaceStore.openExistingWithPlanVerifier(directory.resolve(GenerationStoreFiles.WORKSPACE).toString(),
                CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate)
        }
        val core = retain { RealityW06Sql16PinnedCore.open(witness, gate, generation, household.principal, clock, quarantine, beforeCommitFixture, afterCommitFixture, w07PaidMode, w07FinancedMode) }
        requireLive()
        return block(PinnedW06Host(workspace, core, generation, household, finance, ::requireLive, clock, w07PaidMode, w07FinancedMode)).also { requireLive() }
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        live = false
        closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
    }
}

private class PinnedW06Host(
    private val workspace: ConversationWorkspaceStore,
    private val core: RealityW06Sql16PinnedCore,
    private val generation: HouseholdReviewGeneration,
    private val household: Sql16DevW06HouseholdAuthority,
    private val finance: Sql16DevW06FinanceAdministrator,
    private val requireLive: () -> Unit,
    private val clock: () -> Long,
    private val w07PaidMode: Boolean,
    private val w07FinancedMode: Boolean,
) : Sql16DevW06PinnedHost {
    private val review = Sql16DevW06CanonicalReview(BuiltInContractCatalog.create())

    private data class Intent(
        val canonical: Sql16DevW06CanonicalReview.Intent,
        val quote: Sql16DevW06HouseholdAuthority.Quote,
        val financeRevision: Long,
        val paid: Sql16DevW07PaidTerms.Review?,
    )

    private fun selected(chat: ConversationId): Boolean {
        requireLive()
        return workspace.snapshot().workspace.activeConversationId == chat
    }

    private fun paidTerms(command: Sql16DevW06PurchaseExpense, quote: Sql16DevW06HouseholdAuthority.Quote): Sql16DevW07PaidTerms.Review? {
        val ref = command.paymentRef ?: return null
        val offer = quote.offer ?: return null
        val confirmed = finance.confirmedLocal(ref) ?: return null
        if (quote.currency != confirmed.currency) return null
        return Sql16DevW07PaidTerms.review(command.purchase, command.expense, ref, offer, confirmed, clock())
            ?.takeIf { it.quotedDueMinor == quote.totalMinor }
    }

    private fun intent(command: Sql16DevW06PurchaseExpense): Intent? {
        requireLive()
        if (w07FinancedMode || command.purchase.generation != generation) return null
        val quote = household.terms(command.purchase) ?: return null
        val paid = if (w07PaidMode) paidTerms(command, quote) ?: return null else {
            if (command.paymentRef != null || quote.offer != null) return null
            null
        }
        val account = core.account(command.expense.accountId) ?: return null
        val canonical = review.prepare(
            Sql16DevW06CanonicalReview.HouseholdFact(command.purchase, quote.currency, quote.totalMinor, quote.revision),
            Sql16DevW06CanonicalReview.FinanceFact(household.principal, generation, account.account, account.revision, command.expense),
            paid?.seal,
        ) ?: return null
        return Intent(canonical, quote, account.revision, paid)
    }

    override suspend fun submit(chat: ConversationId, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot? {
        if (!selected(chat)) return null
        val prepared = intent(command) ?: return null
        val planned = prepared.canonical
        val timeline = workspace.readTimeline(chat) ?: return null
        if (!selected(chat) || timeline.revision != workspace.snapshot().revision) return null
        val existing = workspace.reviews(chat).singleOrNull { it.reviewId == planned.key.value }
        if (existing != null) return existing.takeIf { it.planFingerprint == planned.plan.planFingerprint && selected(chat) }
        return (workspace.createPlanReview(WorkspacePlanReviewCreateRequest(chat, planned.key.value,
            timeline.authorityToken, timeline.revision, planned.plan.planFingerprint,
            prepared.paid?.description ?: ("Registrar compra de " + command.purchase.itemRef + " y gasto " +
                prepared.quote.currency.value + " " + prepared.quote.totalMinor + " (unidades menores)"),
            planned.envelope(), IdempotencyKey("draft:" + planned.key.value))) as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    override suspend fun approve(context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot? {
        if (!selected(context.conversationId)) return null
        val planned = intent(command)?.canonical ?: return null
        if (planned.key.value != context.reviewId || planned.plan.planFingerprint != context.planFingerprint) return null
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + planned.key.value)) as? ConversationReviewDecision.Saved)?.review
    }

    override fun apply(context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ReviewedConversationApplyResult {
        if (!selected(context.conversationId)) return ReviewedConversationApplyResult.Denied("w06_conversation_not_selected")
        return household.hold(command.purchase) { quote ->
            val prepared = intent(command)
            if (prepared == null || prepared.quote != quote || prepared.canonical.key.value != context.reviewId ||
                prepared.canonical.plan.planFingerprint != context.planFingerprint)
                return@hold ReviewedConversationApplyResult.Denied("w06_current_terms_mismatch")
            finance.holdBusiness { financeLive ->
                core.applyReviewed(context, workspace, PreparedPlanEnvelopeCodec::decode, ::selected,
                    command.expense.accountId, quote.currency, quote.totalMinor, quote.revision, prepared.financeRevision,
                    financeLive, prepared.paid?.seal,
                ) { purchase ->
                    purchase == command.purchase && household.terms(purchase) == quote &&
                        (!w07PaidMode || paidTerms(command, quote) == prepared.paid)
                }
            } ?: ReviewedConversationApplyResult.Denied("w06_finance_runtime_lease_unavailable")
        } ?: ReviewedConversationApplyResult.Denied("w06_household_lease_unavailable")
    }

    override fun previewW07Benefit(
        context: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense,
    ): W07DeferredFinance.BenefitAssessment {
        val denied = W07DeferredFinance.BenefitAssessment.Denied
        if (!w07PaidMode || command.purchase.generation != generation || !selected(context.conversationId)) return denied
        val ref = command.paymentRef ?: return denied
        val archived = household.archivedOffer(command.purchase) ?: return denied
        val fact = finance.confirmedLocal(ref) ?: return denied
        val asOf = clock()
        val inspected = Sql16DevW07AfterSaleTerms.inspect(command, archived, fact, asOf) { seal ->
            core.proveW07CashOrigin(context, workspace, PreparedPlanEnvelopeCodec::decode, seal)
        } ?: return denied
        val event = finance.accreditation(inspected.origin.receipt)
        val result = W07DeferredFinance.benefit(inspected, inspected.origin.purchase.scope, asOf, event)
        if (!selected(context.conversationId) || household.archivedOffer(command.purchase) != archived ||
            finance.confirmedLocal(ref) != fact || finance.accreditation(inspected.origin.receipt) != event) return denied
        return result
    }

    private data class CreditDraft(
        val credit: RealityW07AfterSaleCredit, val plan: Sql16DevW06CanonicalReview.Intent, val seal: String,
        val archived: Sql16DevW07PaidTerms.Offer, val paid: Sql16DevW07PaidTerms.ConfirmedLocal,
    )

    private fun creditDraft(origin: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): CreditDraft? {
        if (!w07PaidMode || !selected(origin.conversationId)) return null
        val candidate = previewW07Benefit(origin, command) as? W07DeferredFinance.BenefitAssessment.AccreditedCandidate ?: return null
        val ref = command.paymentRef ?: return null
        val archived = household.archivedOffer(command.purchase) ?: return null
        val paid = finance.confirmedLocal(ref) ?: return null
        val historical = Sql16DevW07PaidTerms.review(command.purchase, command.expense, ref, archived, paid, paid.paidAt) ?: return null
        val receipt = core.proveW07CashOrigin(origin, workspace, PreparedPlanEnvelopeCodec::decode, historical.seal) ?: return null
        if (candidate.fact.origin.receipt != receipt.receiptId || finance.accreditation(receipt.receiptId) != candidate.fact) return null
        val account = core.account(paid.account) ?: return null
        if (account.account.currency != paid.currency || account.revision == Long.MAX_VALUE) return null
        val input = RealityW07AfterSaleCredit(candidate, receipt, account.revision)
        val prepared = review.prepareCredit(input) ?: return null
        return CreditDraft(input, prepared, historical.seal, archived, paid)
    }

    override suspend fun submitCredit(origin: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense): ConversationPlanReviewSnapshot? {
        val draft = creditDraft(origin, command) ?: return null
        val planned = draft.plan
        val chat = origin.conversationId
        val timeline = workspace.readTimeline(chat) ?: return null
        if (!selected(chat) || timeline.revision != workspace.snapshot().revision) return null
        val existing = workspace.reviews(chat).singleOrNull { it.reviewId == planned.key.value }
        if (existing != null) return existing.takeIf { it.planFingerprint == planned.plan.planFingerprint }
        val text = "Registrar reintegro local acreditado " + draft.credit.scope.currency.value + " " + draft.credit.record.amountMinor +
            " (unidades menores); compra " + command.purchase.purchaseRef + ", cuenta " + draft.credit.scope.account.value
        return (workspace.createPlanReview(WorkspacePlanReviewCreateRequest(chat, planned.key.value,
            timeline.authorityToken, timeline.revision, planned.plan.planFingerprint, text, planned.envelope(),
            IdempotencyKey("draft:" + planned.key.value))) as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    override suspend fun approveCredit(
        context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense,
    ): ConversationPlanReviewSnapshot? {
        if (origin.conversationId != context.conversationId) return null
        val plan = creditDraft(origin, command)?.plan ?: return null
        if (plan.key.value != context.reviewId || plan.plan.planFingerprint != context.planFingerprint) return null
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + plan.key.value)) as? ConversationReviewDecision.Saved)?.review
    }

    override fun applyCredit(
        context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext, command: Sql16DevW06PurchaseExpense,
    ): ReviewedConversationApplyResult {
        if (origin.conversationId != context.conversationId) return ReviewedConversationApplyResult.Denied("w07_credit_origin")
        // Hold independent live authorities across the final Reality commit. No Reality callbacks from their rechecks.
        return household.holdArchived(command.purchase) { archived ->
            finance.holdBusiness { financeLive ->
                val draft = creditDraft(origin, command)
                if (draft == null || draft.plan.key.value != context.reviewId || draft.plan.plan.planFingerprint != context.planFingerprint ||
                    draft.archived != archived) return@holdBusiness ReviewedConversationApplyResult.Denied("w07_credit_terms")
                core.applyCredit(context, origin, draft.credit, draft.seal, workspace, workspace, PreparedPlanEnvelopeCodec::decode, ::selected) {
                    financeLive() && household.archivedOffer(command.purchase) == draft.archived &&
                        finance.confirmedLocal(draft.paid.paymentRef) == draft.paid &&
                        finance.accreditation(draft.credit.original.receiptId) == draft.credit.fact &&
                        clock() >= draft.credit.fact.evidence.at
                }
            } ?: ReviewedConversationApplyResult.Denied("w07_credit_finance_unavailable")
        } ?: ReviewedConversationApplyResult.Denied("w07_credit_household_unavailable")
    }

    override fun recoverCredit(context: ConversationPlanReviewContext, origin: ConversationPlanReviewContext): ReviewedConversationApplyResult =
        core.reconcileCredit(context, origin, workspace, workspace, PreparedPlanEnvelopeCodec::decode, ::selected)

    override fun creditPolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange,
    ): Long? {
        requireLive()
        if (!w07PaidMode) return null
        return finance.holdCredit(account, currency, change) { allowed -> core.changeCreditPolicy(account, currency, change, allowed) }
    }

    private data class FinancedIntent(
        val planned: Sql16DevW06CanonicalReview.Intent, val terms: Sql16DevW07FinancedTerms.Review,
        val quote: Sql16DevW06HouseholdAuthority.Quote, val revision: Long,
    )

    private fun financedTerms(command: Sql16DevW07FinancedPurchase, quote: Sql16DevW06HouseholdAuthority.Quote) =
        finance.financing(command.purchase.purchaseRef)?.let {
            Sql16DevW07FinancedTerms.review(command.purchase, command.account, quote, it, clock())
        }

    private fun financedIntent(command: Sql16DevW07FinancedPurchase): FinancedIntent? {
        requireLive()
        if (!w07FinancedMode || command.purchase.generation != generation) return null
        val quote = household.terms(command.purchase) ?: return null
        val terms = financedTerms(command, quote) ?: return null
        val account = core.account(command.account) ?: return null
        val planned = review.prepareFinanced(Sql16DevW06CanonicalReview.HouseholdFact(
            command.purchase, quote.currency, quote.totalMinor, quote.revision), account.account, account.revision, terms) ?: return null
        return FinancedIntent(planned, terms, quote, account.revision)
    }

    override suspend fun submitFinanced(chat: ConversationId, command: Sql16DevW07FinancedPurchase): ConversationPlanReviewSnapshot? {
        if (!selected(chat)) return null
        val intent = financedIntent(command) ?: return null
        val planned = intent.planned
        val timeline = workspace.readTimeline(chat) ?: return null
        if (!selected(chat) || timeline.revision != workspace.snapshot().revision) return null
        val existing = workspace.reviews(chat).singleOrNull { it.reviewId == planned.key.value }
        if (existing != null) return existing.takeIf { it.planFingerprint == planned.plan.planFingerprint && selected(chat) }
        return (workspace.createPlanReview(WorkspacePlanReviewCreateRequest(chat, planned.key.value, timeline.authorityToken,
            timeline.revision, planned.plan.planFingerprint, intent.terms.description, planned.envelope(),
            IdempotencyKey("draft:" + planned.key.value))) as? WorkspacePlanReviewWriteResult.Saved)?.review
    }

    override suspend fun approveFinanced(context: ConversationPlanReviewContext, command: Sql16DevW07FinancedPurchase): ConversationPlanReviewSnapshot? {
        if (!selected(context.conversationId)) return null
        val planned = financedIntent(command)?.planned ?: return null
        if (planned.key.value != context.reviewId || planned.plan.planFingerprint != context.planFingerprint) return null
        return (workspace.decide(ConversationPlanReviewIntent.Approve(context),
            IdempotencyKey("approve:" + planned.key.value)) as? ConversationReviewDecision.Saved)?.review
    }

    override fun applyFinanced(context: ConversationPlanReviewContext, command: Sql16DevW07FinancedPurchase): ReviewedConversationApplyResult {
        if (!selected(context.conversationId)) return ReviewedConversationApplyResult.Denied("w06_conversation_not_selected")
        return household.hold(command.purchase) { quote ->
            val intent = financedIntent(command)
            if (intent == null || intent.quote != quote || intent.planned.key.value != context.reviewId ||
                intent.planned.plan.planFingerprint != context.planFingerprint)
                return@hold ReviewedConversationApplyResult.Denied("w07_financed_terms_mismatch")
            finance.holdBusiness { financeLive ->
                core.applyReviewed(context, workspace, PreparedPlanEnvelopeCodec::decode, ::selected,
                    command.account, quote.currency, quote.totalMinor, quote.revision, intent.revision,
                    financeLive, scheduleTermsSeal = intent.terms.seal,
                ) { purchase ->
                    purchase == command.purchase && household.terms(purchase) == quote && financedTerms(command, quote) == intent.terms
                }
            } ?: ReviewedConversationApplyResult.Denied("w06_finance_runtime_lease_unavailable")
        } ?: ReviewedConversationApplyResult.Denied("w06_household_lease_unavailable")
    }

    override fun reconcile(context: ConversationPlanReviewContext): ReviewedConversationApplyResult =
        core.reconcileReviewed(context, workspace, PreparedPlanEnvelopeCodec::decode, ::selected)

    override fun financePolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode, change: RealityW06Sql16PinnedCore.PolicyChange,
    ): Long? {
        requireLive()
        return finance.hold(account, currency, change, financed = w07FinancedMode) { owned -> core.changePolicy(account, currency, change, owned) }
    }
}
