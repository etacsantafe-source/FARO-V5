package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.RealityW06Sql16PinnedCore
import ar.com.faro.v5.workspace.*
import java.nio.file.Path
import java.util.UUID

/** Manual declared synthetic cash purchase. This is neither a stock receipt nor a merchant quote. */
data class BetaCombinedPurchaseIntent(
    val requestId: String, val chat: ConversationId, val itemRef: String, val quantity: HouseholdNeedQuantity,
    val account: FinanceAccountId, val amountMinor: Long, val expectedFinanceRevision: Long,
    val quoteRevision: Long, val effectiveAt: Long, val recordedAt: Long,
) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(itemRef.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(amountMinor > 0 && expectedFinanceRevision in 0L until Long.MAX_VALUE &&
            quoteRevision >= 0 && effectiveAt >= 0 && recordedAt >= 0)
    }
}
data class BetaCombinedPurchaseAction(
    val intent: BetaCombinedPurchaseIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null,
    val expectedPolicyEpoch: Long? = null,
) {
    init {
        require(expectedWorkspaceRevision >= 0)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
        require((gesture == BetaFinanceGesture.APPLY) == (expectedPolicyEpoch != null))
        require(expectedPolicyEpoch == null || expectedPolicyEpoch > 0)
    }
    // Every gesture on this material path reconstructs both owners' facts.
    // APPROVE/DISCARD use read decisions only and cannot mint Apply/admin authority.
    val requiresOwners: Boolean get() = true
}

/** Distinct administrative declaration: never obtained from approving a purchase. */
data class BetaCombinedPurchasePolicyAction(
    val account: FinanceAccountId, val change: RealityW06Sql16PinnedCore.PolicyChange,
)

internal class BetaGenesisCombinedPurchaseMaterialScope(
    private val directory: Path, private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val fence: () -> Unit, private val quarantine: (Throwable) -> Unit,
) {
    private val thread = Thread.currentThread()
    private var live = true
    private var used = false
    private val pointer = evidence.material.pointer
    private val generation = HouseholdReviewGeneration(pointer.generationId.value, pointer.sequence)
    private val principal = CanonicalHashBuilder.domain("faro.beta.w06.principal.v1")
        .string("installation", evidence.material.request.installationId)
        .string("platform", evidence.material.platformIdentitySha256)
        .string("phase", evidence.phaseSha256).sha256Hex()
    private val currency = FinanceCurrencyCode.of("ARS")
    private val catalog = BuiltInContractCatalog.create()
    private fun requirePhysical() {
        check(live && Thread.currentThread() === thread)
        check(physical.requireRealityFile(gate, generation.id, generation.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    internal fun requireLive() { requirePhysical(); fence(); requirePhysical() }
    internal fun invalidate() { check(Thread.currentThread() === thread); live = false }
    private fun begin() { requireLive(); check(!used); used = true }

    internal fun policy(action: BetaCombinedPurchasePolicyAction, current: () -> Unit,
        adminFence: ProductChatCommitFence): Long? {
        begin(); current()
        val core = RealityW06Sql16PinnedCore.openBeta(physical, gate, generation, principal,
            System::currentTimeMillis, { requireLive(); current() }, quarantine, adminFence = adminFence)
        var primary: Throwable? = null
        try {
            val fact = core.account(action.account) ?: return null
            if (fact.account.currency != currency || fact.account.nature != FinanceAccountNature.CASH ||
                fact.account.openingBalanceMinor != 0L) return null
            return core.changePolicy(action.account, currency, action.change) { current(); true }
        } catch (failure: Throwable) {
            primary = failure; throw failure
        } finally {
            closePinnedHouseholdStoresDevOnly(listOf(core), primary, quarantine)
            requirePhysical()
        }
    }

    internal fun execute(action: BetaCombinedPurchaseAction, current: () -> Unit,
        workspaceFence: ProductChatCommitFence, reserveFence: ProductChatCommitFence,
        commitFence: ProductChatCommitFence, onBegin: () -> Unit, beforeFinance: () -> Unit,
        afterBegin: () -> Unit, afterCommit: () -> Unit): BetaFinanceResult {
        begin(); current()
        val intent = action.intent
        val purchaseRef = "beta-w06:" + CanonicalHashBuilder.domain("faro.beta.w06.purchase.v1")
            .string("principal", principal).string("request", intent.requestId).sha256Hex()
        val purchase = HouseholdManualPurchaseReview(generation, principal,
            CanonicalHashBuilder.domain("faro.beta.w06.chat.v1").string("chat", intent.chat.value)
                .string("principal", principal).sha256Hex(), purchaseRef, intent.itemRef, intent.quantity)
        val expense = FinanceEntryRecord(FinanceEntryId.of("beta-w06-proposal"), intent.account, intent.amountMinor,
            FinanceEntryKind.EXPENSE, FinanceEntryConcept.of("Compra sintética " + intent.itemRef),
            FinanceEntryCategory.of("beta-dev"), intent.effectiveAt, intent.recordedAt, "beta-local-synthetic-dev")
        fun fullCurrent() { requireLive(); current() }
        // PinnedCore uses the authenticated physical witness itself at every kernel admission check.
        // Supply only the exact live grant check, not a recursively repeated material proof.
        // Full material custody is still checked at the open/close, Workspace, reservation and COMMIT boundaries.
        fun open(readOnly: Boolean) = RealityW06Sql16PinnedCore.openBeta(physical, gate, generation, principal,
            System::currentTimeMillis, current, quarantine,
            reservationFence = reserveFence.takeUnless { readOnly }, commitFence = commitFence.takeUnless { readOnly },
            beforeFinanceFixture = beforeFinance, afterCommitFixture = afterCommit)
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        fun <T : AutoCloseable> opened(block: () -> T): T {
            fullCurrent()
            val resource = block()
            resources.add(resource)
            fullCurrent()
            return resource
        }
        try {
            val read = opened { open(true) }
            val account = read.account(intent.account) ?: return BetaFinanceResult.Denied
            if (account.account.currency != currency || account.account.nature != FinanceAccountNature.CASH ||
                account.account.openingBalanceMinor != 0L) return BetaFinanceResult.Denied
            val canonical = Sql16DevW06CanonicalReview(catalog).prepare(
                Sql16DevW06CanonicalReview.HouseholdFact(purchase, currency, intent.amountMinor, intent.quoteRevision),
                Sql16DevW06CanonicalReview.FinanceFact(principal, generation, account.account,
                    intent.expectedFinanceRevision, expense)) ?: return BetaFinanceResult.Denied
            val plan = canonical.plan
            val id = canonical.key.value
            val envelope = canonical.envelope()
            val workspace = opened {
                ConversationWorkspaceStore.openBetaCombinedPurchaseReviewExistingDev(
                    directory.resolve(GenerationStoreFiles.WORKSPACE).toString(), CanonicalPreparedPlanEnvelopeVerifier,
                    gate, ::requirePhysical, intent.chat, id, plan.planFingerprint)
            }
            var revision = action.expectedWorkspaceRevision
            val selected = workspace.selected(intent.chat, id, revision) ?: return BetaFinanceResult.Denied
            val token = selected.first
            val prior = selected.second
            if (prior != null && prior.planFingerprint != plan.planFingerprint) return BetaFinanceResult.Denied
            if (action.gesture != BetaFinanceGesture.OPEN_REVIEW) {
                val supplied = checkNotNull(action.reviewContext)
                if (prior == null || supplied.reviewId != id || supplied.authorityToken != token ||
                    supplied.planFingerprint != plan.planFingerprint ||
                    (action.gesture != BetaFinanceGesture.RECOVER && supplied != prior.context())) return BetaFinanceResult.Denied
            }
            fun observed(row: ConversationPlanReviewSnapshot, receipt: ExecutionReceipt? = null): BetaFinanceResult {
                fullCurrent()
                return BetaFinanceResult.Observed(BetaFinanceDisplay(row.context(), workspace.snapshot().revision, row.state, receipt))
            }
            if (action.gesture == BetaFinanceGesture.OPEN_REVIEW) {
                if (prior != null) return if (prior.state == ConversationPlanReviewState.COMMITTED)
                    BetaFinanceResult.Denied else observed(prior)
                if (!read.canReviewBetaPurchase(plan, currency, intent.expectedFinanceRevision)) return BetaFinanceResult.Denied
                val description = "Compra sintética pendiente de recepción: " + intent.itemRef + " · " +
                    intent.quantity.thousandths + "/1000 " + intent.quantity.unit.name +
                    " · ARS " + intent.amountMinor / 100L + "." + (intent.amountMinor % 100L).toString().padStart(2,'0') +
                    " · " + account.account.displayName.value + ". Importe declarado; sin stock ni dinero real."
                val created = workspace.create(WorkspacePlanReviewCreateRequest(intent.chat, id, token, revision,
                    plan.planFingerprint, description, envelope, IdempotencyKey(id + ":create")),
                    workspaceFence) as? WorkspacePlanReviewWriteResult.Saved ?: return BetaFinanceResult.Denied
                return observed(created.review)
            }
            val row = checkNotNull(prior)
            val context = row.context()
            if (action.gesture == BetaFinanceGesture.APPROVE || action.gesture == BetaFinanceGesture.DISCARD) {
                val transition = if (action.gesture == BetaFinanceGesture.APPROVE)
                    ConversationPlanReviewIntent.Approve(context) else ConversationPlanReviewIntent.Discard(context)
                val saved = workspace.transition(WorkspacePlanReviewTransitionRequest(transition,
                    IdempotencyKey(id + ":" + action.gesture.name + ":" + context.expectedRevision)),
                    revision, workspaceFence) as? WorkspacePlanReviewWriteResult.Saved ?: return BetaFinanceResult.Denied
                return observed(saved.review)
            }
            fun selectedNow(chat: ConversationId): Boolean {
                fullCurrent()
                return chat == intent.chat && workspace.selected(chat, id, revision) != null
            }
            val trusted = object : TrustedConversationApplyReviewPort {
                override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                    fullCurrent()
                    if (workspace.selected(intent.chat, id, revision)?.second?.context() != context) return null
                    return workspace.load(context)?.takeIf { it.envelope().contentEquals(envelope) }
                }
                override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                    attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                    fullCurrent()
                    val result = workspace.advance(intent, key, attempts, receipts, revision, workspaceFence)
                    if (result is ConversationReviewDecision.Saved) {
                        revision = workspace.snapshot().revision
                        if (intent is ConversationPlanReviewIntent.BeginApply) { onBegin(); afterBegin(); fullCurrent() }
                    }
                    return result
                }
            }
            fun result(execution: ReviewedConversationApplyResult): BetaFinanceResult = when (execution) {
                is ReviewedConversationApplyResult.Committed -> observed(execution.review, execution.receipt)
                is ReviewedConversationApplyResult.Denied -> BetaFinanceResult.Denied
                ReviewedConversationApplyResult.RecoveryRequired -> BetaFinanceResult.Unknown
            }
            if (action.gesture == BetaFinanceGesture.RECOVER) {
                if (row.state == ConversationPlanReviewState.COMMITTED) {
                    val receipt = read.proveBetaCommitted(context, TrustedCommittedConversationPlanReadPort { supplied ->
                        workspace.loadCommitted(supplied)?.takeIf { it.envelope().contentEquals(envelope) }
                    }, PreparedPlanEnvelopeCodec::decode) ?: return BetaFinanceResult.Unknown
                    return observed(row, receipt)
                }
                if (row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN))
                    return BetaFinanceResult.Unknown
                return result(read.reconcileReviewed(context, trusted, PreparedPlanEnvelopeCodec::decode, ::selectedNow))
            }
            if (row.state != ConversationPlanReviewState.APPROVED) return BetaFinanceResult.Unknown
            if (!read.canReviewBetaPurchase(plan, currency, intent.expectedFinanceRevision) ||
                trusted.load(context) == null) return BetaFinanceResult.Denied
            resources.remove(read)
            closePinnedHouseholdStoresDevOnly(listOf(read), null, quarantine)
            fullCurrent()
            val core = opened { open(false) }
            return result(core.applyReviewed(context, trusted, PreparedPlanEnvelopeCodec::decode, ::selectedNow,
                intent.account, currency, intent.amountMinor, intent.quoteRevision, intent.expectedFinanceRevision,
                { current(); true }, expectedBetaPolicyEpoch = action.expectedPolicyEpoch) { declared ->
                    current(); declared == purchase
                })
        } catch (failure: Throwable) {
            primary = failure; throw failure
        } finally {
            closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
            try { requirePhysical() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}

/** Exact, separately issued local authority decisions; each session and action are one-shot. */
class BetaGenesisCombinedPurchaseDev private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val lock = Any()
    private var foreground = false
    private var closed = false
    private var session = UUID.randomUUID()
    private var running = false
    private data class Grant<T>(val action: T, val session: UUID, val phase: BetaGenesisMaterialAdmission.Evidence,
        val issued: Long, val lifetime: Long)
    private var workspace: Grant<BetaCombinedPurchaseAction>? = null
    private var household: Grant<BetaCombinedPurchaseAction>? = null
    private var finance: Grant<BetaCombinedPurchaseAction>? = null
    private var admin: Grant<BetaCombinedPurchasePolicyAction>? = null
    internal enum class Edge { AFTER_BEGIN, BEFORE_FINANCE_EFFECT, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT }
    private class Denied : IllegalStateException("beta W06 exact authority revoked")
    private fun reset() { session = UUID.randomUUID(); workspace = null; household = null; finance = null; admin = null }
    fun foregroundEnteredDev() = synchronized(lock) { check(!closed); if (!foreground) { reset(); foreground = true } }
    fun foregroundLostDev() = synchronized(lock) { foreground = false; reset() }
    override fun close() = synchronized(lock) { closed = true; foreground = false; reset() }
    private fun <T> grant(action: T, millis: Long): Grant<T> {
        check(!closed && foreground && !running); require(millis in 1L..120_000L)
        return Grant(action, session, phase, System.nanoTime(), millis * 1_000_000L)
    }
    private fun <T> valid(g: Grant<T>?, action: T): Boolean = g != null && !closed && foreground &&
        g.session == session && g.phase == phase && g.action == action &&
        (System.nanoTime() - g.issued) in 0L until g.lifetime
    fun confirmWorkspaceGestureDev(a: BetaCombinedPurchaseAction, millis: Long = 120_000L) =
        synchronized(lock) { workspace = grant(a,millis) }
    fun confirmHouseholdGestureDev(a: BetaCombinedPurchaseAction, millis: Long = 120_000L) =
        synchronized(lock) { require(a.requiresOwners); household = grant(a,millis) }
    fun confirmFinanceGestureDev(a: BetaCombinedPurchaseAction, millis: Long = 120_000L) =
        synchronized(lock) { require(a.requiresOwners); finance = grant(a,millis) }
    fun confirmFinanceAdminDev(a: BetaCombinedPurchasePolicyAction, millis: Long = 120_000L) =
        synchronized(lock) { admin = grant(a,millis) }
    fun revokeWorkspaceDev() = synchronized(lock) { workspace = null }
    fun revokeHouseholdDev() = synchronized(lock) { household = null }
    fun revokeFinanceDev() = synchronized(lock) { finance = null }
    fun revokeFinanceAdminDev() = synchronized(lock) { admin = null }

    fun changePolicy(a: BetaCombinedPurchasePolicyAction): Long? {
        val g = synchronized(lock) {
            if (running || !valid(admin,a)) return null
            running = true; checkNotNull(admin)
        }
        fun current() = synchronized(lock) { if (admin !== g || !valid(g,a)) throw Denied() }
        return try {
            var result: Long? = null
            BetaGenesisMaterialAdmission.borrowCombinedPurchaseAndroidDev(platform, gate) { material ->
                check(material.evidence == phase); current()
                result = material.policy(a, ::current, ProductChatCommitFence { commit ->
                    synchronized(lock) { current(); material.requireLive(); current(); commit() }
                })
            }
            result
        } catch (_: Exception) { null }
        finally { synchronized(lock) { if (admin === g) admin = null; running = false } }
    }

    fun execute(a: BetaCombinedPurchaseAction) = executeForTest(a) {}
    internal fun executeForTest(a: BetaCombinedPurchaseAction, fault: (Edge) -> Unit): BetaFinanceResult {
        val grants = synchronized(lock) {
            if (running || !valid(workspace,a) || (a.requiresOwners && (!valid(household,a) || !valid(finance,a))))
                return BetaFinanceResult.Denied
            running = true; Triple(workspace, household.takeIf { a.requiresOwners }, finance.takeIf { a.requiresOwners })
        }
        var touched = false
        var reserved = false
        var committed = false
        fun current() = synchronized(lock) {
            if (workspace !== grants.first || !valid(grants.first,a) || (a.requiresOwners &&
                (household !== grants.second || finance !== grants.third || !valid(grants.second,a) || !valid(grants.third,a))))
                throw Denied()
        }
        return try {
            var result: BetaFinanceResult = BetaFinanceResult.Unavailable
            BetaGenesisMaterialAdmission.borrowCombinedPurchaseAndroidDev(platform, gate) { material ->
                check(material.evidence == phase); current()
                val wf = ProductChatCommitFence { c -> synchronized(lock) {
                    current(); material.requireLive(); current(); touched = true; c()
                } }
                val rf = ProductChatCommitFence { c -> synchronized(lock) {
                    check(a.gesture == BetaFinanceGesture.APPLY && !reserved)
                    current(); material.requireLive(); current(); reserved = true; c()
                } }
                val cf = ProductChatCommitFence { c ->
                    fault(Edge.BEFORE_REALITY_COMMIT)
                    synchronized(lock) {
                        check(a.gesture == BetaFinanceGesture.APPLY && reserved && !committed)
                        current(); material.requireLive(); current(); c(); committed = true
                    }
                }
                result = material.execute(a, ::current, wf, rf, cf, { touched = true },
                    { fault(Edge.BEFORE_FINANCE_EFFECT) }, { fault(Edge.AFTER_BEGIN) },
                    { check(committed); fault(Edge.AFTER_REALITY_COMMIT) })
                current()
            }
            if (reserved && result == BetaFinanceResult.Denied) BetaFinanceResult.Unknown else result
        } catch (_: Denied) { if (touched || reserved || committed) BetaFinanceResult.Unknown else BetaFinanceResult.Denied }
        catch (_: Exception) { if (touched || reserved || committed) BetaFinanceResult.Unknown else BetaFinanceResult.Unavailable }
        finally {
            synchronized(lock) {
                if (workspace === grants.first) workspace = null
                if (household === grants.second) household = null
                if (finance === grants.third) finance = null
                running = false
            }
        }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisCombinedPurchaseDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate))
    }
}
