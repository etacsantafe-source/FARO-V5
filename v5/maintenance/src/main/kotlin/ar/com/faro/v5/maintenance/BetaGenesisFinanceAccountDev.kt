package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevFinanceAccountCreateAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceBudgetAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceCommitmentAdmission
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentPaymentCommand
import ar.com.faro.v5.store.reality.Sql16DevFinanceCommitmentPaymentAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceProtectionAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceCreditAdmission
import ar.com.faro.v5.store.reality.Sql16DevFinanceFxAdmission
import ar.com.faro.v5.store.reality.RealityAlphaFinanceFxSchemaV5
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path
import java.util.UUID

/** Input profile is not authority; the live physical witness must agree. */
enum class BetaFinanceInputLane { DEV_SYNTHETIC, ALPHA_MANUAL }
val ALPHA_FINANCE_WORKSPACE = ConversationId("alpha-finance-manual-v1")
private const val ALPHA_MANUAL_PROVENANCE = "alpha-local-manual"

/** Local account declaration only. */
data class BetaFinanceAccountIntent(val requestId: String, val chat: ConversationId,
    val command: FinanceAccountCreate, val expectedFinanceRevision: Long,
    val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE)
        require(command.currency.value=="ARS" || (lane==BetaFinanceInputLane.ALPHA_MANUAL && command.currency.value=="USD"))
        if (lane == BetaFinanceInputLane.DEV_SYNTHETIC)
            require(command.openingBalanceMinor == 0L && command.nature == FinanceAccountNature.CASH)
        else require(chat == ALPHA_FINANCE_WORKSPACE && command.accountId.value.startsWith("alpha-account-"))
    }
}
enum class BetaFinanceGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaFinanceAction(val intent: BetaFinanceAccountIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}
/** One local synthetic ARS cash income or expense. Not external money. */
data class BetaFinanceEntryIntent(val requestId: String, val chat: ConversationId,
    val command: FinanceEntryRecord, val expectedFinanceRevision: Long, val currency: FinanceCurrencyCode,
    val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE && currency == FinanceCurrencyCode.of("ARS"))
        require(command.amountMinor > 0L && command.effectiveAtEpochMillis >= 0L)
        if (lane == BetaFinanceInputLane.DEV_SYNTHETIC) require(command.provenanceLabel == "beta-local-synthetic-dev")
        else require(chat == ALPHA_FINANCE_WORKSPACE && command.provenanceLabel == ALPHA_MANUAL_PROVENANCE &&
            command.entryId.value.startsWith("alpha-entry-"))
    }
}
data class BetaFinanceEntryAction(val intent: BetaFinanceEntryIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}

/** Synthetic transfer inside one canonical root, never bank/payment or warning override. */
data class BetaFinanceTransferIntent(val requestId: String, val chat: ConversationId,
    val command: FinanceTransferRecord, val expectedFinanceRevision: Long,
    val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L..(Long.MAX_VALUE - 2L) &&
            command.currency == FinanceCurrencyCode.of("ARS") && !command.balanceWarningAccepted &&
            command.effectiveAtEpochMillis >= 0L)
        if (lane == BetaFinanceInputLane.DEV_SYNTHETIC) require(command.transferId.value.startsWith("beta-transfer-"))
        else require(chat == ALPHA_FINANCE_WORKSPACE && command.transferId.value.startsWith("alpha-transfer-"))
    }
}
data class BetaFinanceTransferAction(val intent: BetaFinanceTransferIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}

/** Nonmonetary local ARS budget, null clears and zero is explicit. */
data class BetaFinanceBudgetIntent(val requestId: String, val chat: ConversationId,
    val command: FinanceBudgetChange, val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    val expectedFinanceRevision get() = command.expectedFinanceRevision
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE && command.key.currency == FinanceCurrencyCode.of("ARS"))
        if (lane == BetaFinanceInputLane.ALPHA_MANUAL) require(chat == ALPHA_FINANCE_WORKSPACE &&
            command.key.category.value.isNotBlank() && command.key.category.value.length <= 160)
    }
}
data class BetaFinanceBudgetAction(val intent: BetaFinanceBudgetIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}

/** Explicit local nonmonetary commitment command and reviewed ledger revision. */
data class BetaFinanceCommitmentIntent(val requestId: String,val chat: ConversationId,
    val command: BetaFinanceCommitmentCommand,val expectedFinanceRevision: Long,
    val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE)
    }
}
data class BetaFinanceCommitmentAction(val intent: BetaFinanceCommitmentIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}

/** Explicit local commitment payment command and reviewed ledger revision. */
data class BetaFinanceCommitmentPaymentIntent(val requestId: String,val chat: ConversationId,
    val command: BetaFinanceCommitmentPaymentCommand,val expectedFinanceRevision: Long,
    val lane: BetaFinanceInputLane = BetaFinanceInputLane.DEV_SYNTHETIC) {
    init {
        require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")))
        require(expectedFinanceRevision in 0L until Long.MAX_VALUE)
    }
}
data class BetaFinanceCommitmentPaymentAction(val intent: BetaFinanceCommitmentPaymentIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(expectedWorkspaceRevision >= 0L)
        require((gesture == BetaFinanceGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}

data class BetaFinanceProtectionIntent(val requestId:String,val chat:ConversationId,
    val command:FinanceProtectionCommand,val expectedFinanceRevision:Long,
    val lane:BetaFinanceInputLane=BetaFinanceInputLane.ALPHA_MANUAL) {
    init { require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && command.expectedRevision==expectedFinanceRevision) }
}
data class BetaFinanceProtectionAction(val intent:BetaFinanceProtectionIntent,val gesture:BetaFinanceGesture,
    val expectedWorkspaceRevision:Long,val reviewContext:ConversationPlanReviewContext?=null) {
    init {
        require(expectedWorkspaceRevision>=0L)
        require((gesture==BetaFinanceGesture.OPEN_REVIEW)==(reviewContext==null))
        require(reviewContext==null || reviewContext.conversationId==intent.chat)
    }
    val requiresFinance get()=gesture==BetaFinanceGesture.APPLY || gesture==BetaFinanceGesture.RECOVER
}

data class BetaFinanceCreditIntent(val requestId:String,val chat:ConversationId,
    val command:FinanceCreditCommand,val expectedFinanceRevision:Long,
    val lane:BetaFinanceInputLane=BetaFinanceInputLane.ALPHA_MANUAL) {
    init { require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && command.expectedRevision==expectedFinanceRevision) }
}
data class BetaFinanceCreditAction(val intent:BetaFinanceCreditIntent,val gesture:BetaFinanceGesture,
    val expectedWorkspaceRevision:Long,val reviewContext:ConversationPlanReviewContext?=null) {
    init {
        require(expectedWorkspaceRevision>=0L)
        require((gesture==BetaFinanceGesture.OPEN_REVIEW)==(reviewContext==null))
        require(reviewContext==null || reviewContext.conversationId==intent.chat)
    }
    val requiresFinance get()=gesture==BetaFinanceGesture.APPLY || gesture==BetaFinanceGesture.RECOVER
}

data class BetaFinanceFxIntent(val requestId:String,val chat:ConversationId,
    val command:FinanceFxCommand,val expectedFinanceRevision:Long,
    val lane:BetaFinanceInputLane=BetaFinanceInputLane.ALPHA_MANUAL) {
    init { require(requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && command.expectedRevision==expectedFinanceRevision) }
}
data class BetaFinanceFxAction(val intent:BetaFinanceFxIntent,val gesture:BetaFinanceGesture,
    val expectedWorkspaceRevision:Long,val reviewContext:ConversationPlanReviewContext?=null) {
    init {
        require(expectedWorkspaceRevision>=0L)
        require((gesture==BetaFinanceGesture.OPEN_REVIEW)==(reviewContext==null))
        require(reviewContext==null || reviewContext.conversationId==intent.chat)
    }
    val requiresFinance get()=gesture==BetaFinanceGesture.APPLY || gesture==BetaFinanceGesture.RECOVER
}

/** Closed typed internal action; no external resolver, plan or write callback. */
internal sealed interface BetaFinanceExactIntent {
    val chat: ConversationId
    val requestId: String
    val expectedFinanceRevision: Long
    data class Account(val value: BetaFinanceAccountIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
    data class Entry(val value: BetaFinanceEntryIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
    data class Transfer(val value: BetaFinanceTransferIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
    data class Budget(val value: BetaFinanceBudgetIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
    data class Commitment(val value: BetaFinanceCommitmentIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
    data class Protection(val value:BetaFinanceProtectionIntent):BetaFinanceExactIntent {
        override val chat get()=value.chat
        override val requestId get()=value.requestId
        override val expectedFinanceRevision get()=value.expectedFinanceRevision
    }
    data class Credit(val value:BetaFinanceCreditIntent):BetaFinanceExactIntent {
        override val chat get()=value.chat
        override val requestId get()=value.requestId
        override val expectedFinanceRevision get()=value.expectedFinanceRevision
    }
    data class Fx(val value:BetaFinanceFxIntent):BetaFinanceExactIntent {
        override val chat get()=value.chat
        override val requestId get()=value.requestId
        override val expectedFinanceRevision get()=value.expectedFinanceRevision
    }
    data class CommitmentPayment(val value: BetaFinanceCommitmentPaymentIntent) : BetaFinanceExactIntent {
        override val chat get() = value.chat
        override val requestId get() = value.requestId
        override val expectedFinanceRevision get() = value.expectedFinanceRevision
    }
}
internal data class BetaFinanceExactAction(val intent: BetaFinanceExactIntent, val gesture: BetaFinanceGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext?) {
    val requiresFinance get() = gesture == BetaFinanceGesture.APPLY || gesture == BetaFinanceGesture.RECOVER
}
private fun BetaFinanceAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.Account(intent), gesture,
    expectedWorkspaceRevision, reviewContext)
private fun BetaFinanceEntryAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.Entry(intent), gesture,
    expectedWorkspaceRevision, reviewContext)
private fun BetaFinanceTransferAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.Transfer(intent), gesture,
    expectedWorkspaceRevision, reviewContext)
private fun BetaFinanceBudgetAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.Budget(intent), gesture,
    expectedWorkspaceRevision, reviewContext)
private fun BetaFinanceCommitmentAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.Commitment(intent), gesture,
    expectedWorkspaceRevision, reviewContext)
private fun BetaFinanceCommitmentPaymentAction.exact() = BetaFinanceExactAction(BetaFinanceExactIntent.CommitmentPayment(intent), gesture,
    expectedWorkspaceRevision, reviewContext)

private fun BetaFinanceProtectionAction.exact()=BetaFinanceExactAction(BetaFinanceExactIntent.Protection(intent),gesture,expectedWorkspaceRevision,reviewContext)
private fun BetaFinanceCreditAction.exact()=BetaFinanceExactAction(BetaFinanceExactIntent.Credit(intent),gesture,expectedWorkspaceRevision,reviewContext)
private fun BetaFinanceFxAction.exact()=BetaFinanceExactAction(BetaFinanceExactIntent.Fx(intent),gesture,expectedWorkspaceRevision,reviewContext)

data class BetaFinanceDisplay(val context: ConversationPlanReviewContext, val workspaceRevision: Long,
    val state: ConversationPlanReviewState, val receipt: ExecutionReceipt? = null)
sealed interface BetaFinanceResult {
    data class Observed(val display: BetaFinanceDisplay) : BetaFinanceResult
    data object Denied : BetaFinanceResult
    data object Unavailable : BetaFinanceResult
    data object Unknown : BetaFinanceResult
}

/** Exclusive authenticated C2 phase borrow; only the typed Finance account/entry/transfer host
 * receives these two private handles. No generic mutable graph. */
internal class BetaGenesisFinanceMaterialScope(
    private val directory: Path,
    private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    internal val physical: FileDevRootLease.BetaRealityWitness,
    private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val ownerThread = Thread.currentThread()
    private var live = true
    private var used = false
    private val pointer = evidence.material.pointer
    internal fun requirePhysical() {
        check(live && Thread.currentThread() === ownerThread)
        check(physical.requireRealityFile(gate, pointer.generationId.value, pointer.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    internal fun requireLive() { requirePhysical(); fence(); requirePhysical() }
    internal fun invalidate() { check(Thread.currentThread() === ownerThread); live = false }

    companion object {
        private val catalog = BuiltInContractCatalog.create()
        private fun contract(operation: OperationId) = checkNotNull(catalog.current(operation)).also {
            check(it.capabilityId == (when (operation) {
                FinanceOperations.BUDGET_SET, FinanceOperations.BUDGET_CLEAR, FinanceOperations.SAVINGS_FLOOR_SET, FinanceOperations.SAVINGS_FLOOR_CLEAR -> CapabilityId("N-029")
                FinanceOperations.SCHEDULE_CREATE, FinanceOperations.SCHEDULE_UPDATE, FinanceOperations.SCHEDULE_SET_ACTIVE, FinanceOperations.SCHEDULE_DELETE, FinanceOperations.PLAN_ITEM_CREATE, FinanceOperations.PLAN_ITEM_CANCEL, FinanceOperations.PLAN_ITEM_EXECUTE -> CapabilityId("N-027")
                FinanceOperations.FX_TRANSFER_RECORD -> CapabilityId("N-026")
                else -> FinanceOperations.CAPABILITY_ID
            }) && it.canonicalExecutor == FinanceOperations.EXECUTOR_ID &&
                it.executionProfile == ExecutionProfile.REALITY_MUTATION)
        }
    }

    private fun reviewId(intent: BetaFinanceAccountIntent): String =
        "beta-finance-account:" + CanonicalHashBuilder.domain("faro.beta.finance.account.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId)
            .string("revision", intent.expectedFinanceRevision.toString())
            .bytes("account", FinanceAccountCreatePayload.encodeBytes(intent.command)).sha256Hex()

    private fun entryReviewId(intent: BetaFinanceEntryIntent): String =
        "beta-finance-entry:" + CanonicalHashBuilder.domain("faro.beta.finance.entry.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()

    private fun transferReviewId(intent: BetaFinanceTransferIntent): String =
        "beta-finance-transfer:" + CanonicalHashBuilder.domain("faro.beta.finance.transfer.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()

    private fun budgetReviewId(intent: BetaFinanceBudgetIntent): String =
        "beta-finance-budget:" + CanonicalHashBuilder.domain("faro.beta.finance.budget.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()

    private fun commitmentReviewId(intent: BetaFinanceCommitmentIntent): String =
        "beta-finance-commitment:" + CanonicalHashBuilder.domain("faro.beta.finance.commitment.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()

    private fun commitmentPaymentReviewId(intent: BetaFinanceCommitmentPaymentIntent): String =
        "beta-finance-commitment-payment:" + CanonicalHashBuilder.domain("faro.beta.finance.commitment.payment.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()
    private fun protectionReviewId(intent: BetaFinanceProtectionIntent): String =
        "beta-finance-protection:" + CanonicalHashBuilder.domain("faro.beta.finance.protection.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()


    private fun creditReviewId(intent: BetaFinanceCreditIntent): String =
        "beta-finance-credit:" + CanonicalHashBuilder.domain("faro.beta.finance.credit.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()

    private fun fxReviewId(intent: BetaFinanceFxIntent): String =
        "beta-finance-fx:" + CanonicalHashBuilder.domain("faro.beta.finance.fx.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("phase", evidence.phaseSha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("chat", intent.chat.value)
            .string("request", intent.requestId).sha256Hex()


    private fun entrySnapshot(intent: BetaFinanceEntryIntent): FinanceEntrySnapshot {
        val c = intent.command
        return FinanceEntrySnapshot(c.entryId, c.accountId, c.amountMinor, c.kind, intent.currency,
            c.concept, c.category, c.effectiveAtEpochMillis, c.recordedAtEpochMillis, c.provenanceLabel)
    }

    private fun canReviewEntry(intent: BetaFinanceEntryIntent, ledger: FinanceSnapshot): Boolean {
        val c = intent.command
        val account = ledger.accounts.singleOrNull { it.accountId == c.accountId } ?: return false
        if (ledger.revision != intent.expectedFinanceRevision || account.currency != intent.currency ||
            (!physical.isAlphaFinance && (account.nature != FinanceAccountNature.CASH || account.openingBalanceMinor != 0L)) ||
            ledger.entries.any { it.entryId == c.entryId }) return false
        return runCatching {
            val before = ledger.ledgerMinor(c.accountId)
            check(before >= 0L)
            when (c.kind) {
                FinanceEntryKind.INCOME -> Math.addExact(before, c.amountMinor)
                FinanceEntryKind.EXPENSE -> check(Math.subtractExact(before, c.amountMinor) >= 0L)
            }
        }.isSuccess
    }

    internal fun execute(action: BetaFinanceExactAction, grantCurrent: () -> Unit,
        workspaceFence: ProductChatCommitFence, realityFence: ProductChatCommitFence,
        onAttempt: () -> Unit, afterBegin: () -> Unit, afterCommitBeforeAck: () -> Unit,
        beforeClose: () -> Unit): BetaFinanceResult {
        requireLive(); check(!used); used = true
        grantCurrent()
        val requested = action.intent
        val accountIntent = (requested as? BetaFinanceExactIntent.Account)?.value
        val entryIntent = (requested as? BetaFinanceExactIntent.Entry)?.value
        val transferIntent = (requested as? BetaFinanceExactIntent.Transfer)?.value
        val budgetIntent = (requested as? BetaFinanceExactIntent.Budget)?.value
        val commitmentIntent = (requested as? BetaFinanceExactIntent.Commitment)?.value
        val paymentIntent = (requested as? BetaFinanceExactIntent.CommitmentPayment)?.value
        val protectionIntent=(requested as? BetaFinanceExactIntent.Protection)?.value
        val creditIntent=(requested as? BetaFinanceExactIntent.Credit)?.value
        val fxIntent=(requested as? BetaFinanceExactIntent.Fx)?.value
        if(protectionIntent!=null && !physical.isAlphaFinance)return BetaFinanceResult.Denied
        if(creditIntent!=null && !physical.isAlphaFinance)return BetaFinanceResult.Denied
        if(fxIntent!=null && !physical.isAlphaFinance)return BetaFinanceResult.Denied
        if((fxIntent!=null || accountIntent?.command?.currency?.value=="USD") &&
            (!physical.isAlphaFinance || evidence.material.request.descriptor.schemaSetFingerprint!=RealityAlphaFinanceFxSchemaV5.FINGERPRINT)) return BetaFinanceResult.Denied
        val requestedLane = accountIntent?.lane ?: entryIntent?.lane ?: transferIntent?.lane ?: budgetIntent?.lane ?: commitmentIntent?.lane ?: paymentIntent?.lane ?: protectionIntent?.lane ?: creditIntent?.lane ?: fxIntent?.lane
        if (physical.isAlphaFinance) {
            if (requestedLane != BetaFinanceInputLane.ALPHA_MANUAL || requested.chat != ALPHA_FINANCE_WORKSPACE ||
                (commitmentIntent!=null && commitmentIntent.command.operation in setOf(FinanceOperations.SCHEDULE_CREATE,FinanceOperations.SCHEDULE_UPDATE,FinanceOperations.PLAN_ITEM_CREATE) && !commitmentIntent.command.payload.formatId.endsWith(".v2")) ||
                (paymentIntent != null && paymentIntent.command.operation !=
                    (if(paymentIntent.command.value.debtId==null) FinanceOperations.PLAN_ITEM_EXECUTE else FinanceOperations.DEBT_PAYMENT_RECORD))) return BetaFinanceResult.Denied
        } else if (requestedLane == BetaFinanceInputLane.ALPHA_MANUAL) return BetaFinanceResult.Denied
        val operation = when {
            accountIntent != null -> FinanceOperations.ACCOUNT_CREATE
            transferIntent != null -> FinanceOperations.TRANSFER_RECORD
            budgetIntent != null -> if (budgetIntent.command.limitMinor == null) FinanceOperations.BUDGET_CLEAR else FinanceOperations.BUDGET_SET
            commitmentIntent != null -> commitmentIntent.command.operation
            protectionIntent != null -> protectionIntent.command.operation
            creditIntent != null -> creditIntent.command.operation
            fxIntent != null -> fxIntent.command.operation
            paymentIntent != null -> paymentIntent.command.operation
            else -> FinanceOperations.ENTRY_RECORD
        }
        val contract = contract(operation)
        val id = when {
            accountIntent != null -> reviewId(accountIntent)
            transferIntent != null -> transferReviewId(transferIntent)
            budgetIntent != null -> budgetReviewId(budgetIntent)
            commitmentIntent != null -> commitmentReviewId(commitmentIntent)
            protectionIntent != null -> protectionReviewId(protectionIntent)
            creditIntent != null -> creditReviewId(creditIntent)
            fxIntent != null -> fxReviewId(fxIntent)
            paymentIntent != null -> commitmentPaymentReviewId(paymentIntent)
            else -> entryReviewId(checkNotNull(entryIntent))
        }
        // Entry review identity is stable for a request; canonical payload/currency/revision
        // are committed to the plan fingerprint, so a conflicting re-use cannot create another review.
        val payload = when {
            accountIntent != null -> FinanceAccountCreatePayload.payload(accountIntent.command)
            transferIntent != null -> FinanceTransferRecordPayload.payload(transferIntent.command)
            budgetIntent != null -> FinanceBudgetChangePayload.payload(budgetIntent.command)
            commitmentIntent != null -> commitmentIntent.command.payload
            protectionIntent != null -> protectionIntent.command.payload
            creditIntent != null -> creditIntent.command.payload
            fxIntent != null -> fxIntent.command.payload
            paymentIntent != null -> paymentIntent.command.payload
            else -> FinanceEntryRecordPayload.payload(checkNotNull(entryIntent).command)
        }
        val key = if (accountIntent != null) id
        else if (commitmentIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.commitment.intent.v1").string("operation",operation.value).string("revision",commitmentIntent.expectedFinanceRevision.toString()).bytes("payload",payload.copyBytes()).sha256Hex()
        else if (protectionIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.protection.intent.v1").string("operation",operation.value).string("revision",protectionIntent.expectedFinanceRevision.toString()).bytes("payload",payload.copyBytes()).sha256Hex()
        else if (creditIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.credit.intent.v1").string("operation",operation.value).string("revision",creditIntent.expectedFinanceRevision.toString()).bytes("payload",payload.copyBytes()).sha256Hex()
        else if (fxIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.fx.intent.v1").string("operation",operation.value).string("revision",fxIntent.expectedFinanceRevision.toString()).bytes("payload",payload.copyBytes()).sha256Hex()
        else if (paymentIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.commitment.payment.intent.v1").string("operation",operation.value).string("revision",paymentIntent.expectedFinanceRevision.toString()).bytes("payload",payload.copyBytes()).sha256Hex()
        else if (budgetIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.budget.intent.v1").bytes("budget", payload.copyBytes()).sha256Hex()
        else if (transferIntent != null) id + ":" + CanonicalHashBuilder.domain("faro.beta.finance.transfer.intent.v1")
            .string("revision", transferIntent.expectedFinanceRevision.toString())
            .bytes("transfer", payload.copyBytes()).sha256Hex()
        else id + ":" +
            CanonicalHashBuilder.domain("faro.beta.finance.entry.intent.v1")
                .string("currency", checkNotNull(entryIntent).currency.value)
                .string("revision", entryIntent.expectedFinanceRevision.toString())
                .bytes("entry", FinanceEntryRecordPayload.encodeBytes(entryIntent.command)).sha256Hex()
        val nodeId = when {
            accountIntent != null -> "beta-finance-account-create"
            transferIntent != null -> "beta-finance-transfer-record"
            budgetIntent != null -> "beta-finance-budget-change"
            commitmentIntent != null -> "beta-finance-commitment-change"
            protectionIntent != null -> "beta-finance-protection"
            creditIntent != null -> "beta-finance-credit"
            fxIntent != null -> "beta-finance-fx"
            paymentIntent != null -> "beta-finance-commitment-payment"
            else -> "beta-finance-entry-record"
        }
        val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId(nodeId),
            PreparedOperation(contract, payload, DependencyStampSet.empty(), IdempotencyKey(key)), emptySet()))
        val envelope = PreparedPlanEnvelopeCodec.encode(plan)
        val exact = plan.applyPlan.nodesInTopologicalOrder().single()
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        fun current() { grantCurrent(); requirePhysical() }
        fun fullCurrent() { current(); requireLive(); grantCurrent() }
        fun <R : AutoCloseable> opened(factory: () -> R): R {
            fullCurrent()
            val resource = try { factory() } catch (failure: Throwable) {
                if (failure.suppressed.isNotEmpty()) {
                    try { quarantine(failure) } catch (retention: Throwable) {
                        if (retention !== failure) failure.addSuppressed(retention)
                    }
                }
                throw failure
            }
            resources.add(AutoCloseable {
                var boundary: Throwable? = null
                try { requirePhysical() } catch (failure: Throwable) { boundary = failure }
                try { resource.close() } catch (failure: Throwable) {
                    val uncertain = StoreCloseUnverified(failure, resource)
                    boundary?.let { uncertain.addSuppressed(it) }
                    throw uncertain
                }
                requirePhysical()
                boundary?.let { throw it }
            })
            fullCurrent()
            return resource
        }
        try {
            val workspace = opened {
                val file = directory.resolve(GenerationStoreFiles.WORKSPACE).toString()
                if (accountIntent != null) ConversationWorkspaceStore.openBetaFinanceReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (transferIntent != null) ConversationWorkspaceStore.openBetaFinanceTransferReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (budgetIntent != null) ConversationWorkspaceStore.openBetaFinanceBudgetReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (commitmentIntent != null) ConversationWorkspaceStore.openBetaFinanceCommitmentReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (protectionIntent != null) ConversationWorkspaceStore.openBetaFinanceProtectionReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (creditIntent != null) ConversationWorkspaceStore.openBetaFinanceCreditReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (fxIntent != null) ConversationWorkspaceStore.openBetaFinanceFxReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else if (paymentIntent != null) ConversationWorkspaceStore.openBetaFinanceCommitmentPaymentReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                else ConversationWorkspaceStore.openBetaFinanceEntryReviewExistingDev(
                    file, CanonicalPreparedPlanEnvelopeVerifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
            }
            // Open the writable Reality profile only for a fresh exact APPLY. A genuine
            // recovery, an approval or a review is physically read-only on Reality.
            val selected = workspace.selected(requested.chat, id, action.expectedWorkspaceRevision)
                ?: return BetaFinanceResult.Denied
            val token = selected.first
            val prior = selected.second
            if (prior != null && prior.planFingerprint != plan.planFingerprint) return BetaFinanceResult.Denied
            if (action.gesture != BetaFinanceGesture.OPEN_REVIEW) {
                val supplied = checkNotNull(action.reviewContext)
                if (prior == null || supplied.reviewId != id || supplied.authorityToken != token ||
                    supplied.planFingerprint != plan.planFingerprint ||
                    (action.gesture != BetaFinanceGesture.RECOVER && supplied != prior.context()))
                    return BetaFinanceResult.Denied
            }
            val writable = action.gesture == BetaFinanceGesture.APPLY && prior?.state == ConversationPlanReviewState.APPROVED
            fun witness(receipt: ExecutionReceipt, digest: String) {
                fullCurrent()
                check(receipt.planFingerprint == plan.planFingerprint && digest.matches(Regex("[a-f0-9]{64}")))
            }
            val writeAdmission = if (writable && accountIntent != null) Sql16DevFinanceAccountCreateAdmission.betaDev(
                physical, gate, pointer.generationId.value, pointer.sequence, contract, accountIntent.command,
                accountIntent.expectedFinanceRevision, ::current, quarantine,
                Sql16DevFinanceAccountCreateAdmission.oneCommit(realityFence, ::witness)) else null
            val incomeAdmission = if (writable && entryIntent != null && entryIntent.command.kind == FinanceEntryKind.INCOME)
                Sql16DevFinanceIncomeAdmission.betaDev(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, entryIntent.command, entryIntent.expectedFinanceRevision, ::current, quarantine,
                    Sql16DevFinanceIncomeAdmission.oneCommit(realityFence, ::witness)) else null
            val expenseAdmission = if (writable && entryIntent != null && entryIntent.command.kind == FinanceEntryKind.EXPENSE)
                Sql16DevFinanceExpenseAdmission.betaDev(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, entryIntent.command, entryIntent.expectedFinanceRevision, ::current, quarantine,
                    Sql16DevFinanceExpenseAdmission.oneCommit(realityFence, ::witness)) else null
            val transferAdmission = transferIntent?.let { t ->
                Sql16DevFinanceTransferAdmission.betaDev(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, t.command, t.expectedFinanceRevision, ::current, quarantine,
                    if (writable) Sql16DevFinanceTransferAdmission.oneCommit(realityFence, ::witness) else null)
            }
            val budgetAdmission = budgetIntent?.let { t ->
                Sql16DevFinanceBudgetAdmission.betaDev(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, t.command, ::current, quarantine,
                    if (writable) realityFence else null, if (writable) ::witness else null)
            }
            val commitmentAdmission = commitmentIntent?.let { t ->
                Sql16DevFinanceCommitmentAdmission(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, t.command, t.expectedFinanceRevision, ::current, quarantine,
                    if (writable) realityFence else null, if (writable) ::witness else null)
            }
            val paymentAdmission = paymentIntent?.let { t ->
                Sql16DevFinanceCommitmentPaymentAdmission(physical, gate, pointer.generationId.value, pointer.sequence,
                    contract, t.command, t.expectedFinanceRevision, ::current, quarantine,
                    if (writable) realityFence else null, if (writable) ::witness else null)
            }
            val protectionAdmission=protectionIntent?.let { t ->
                Sql16DevFinanceProtectionAdmission(physical,gate,pointer.generationId.value,pointer.sequence,
                    contract,t.command,::current,quarantine,
                    if(writable) realityFence else null,if(writable) ::witness else null)
            }
            val creditAdmission=creditIntent?.let { t ->
                Sql16DevFinanceCreditAdmission(physical,gate,pointer.generationId.value,pointer.sequence,
                    contract,t.command,::current,quarantine,
                    if(writable) realityFence else null,if(writable) ::witness else null)
            }
            val fxAdmission=fxIntent?.let { t ->
                Sql16DevFinanceFxAdmission(physical,gate,pointer.generationId.value,pointer.sequence,
                    contract,t.command,::current,quarantine,
                    if(writable) realityFence else null,if(writable) ::witness else null)
            }
            val reality = opened {
                RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
                    planningStage8 = true, materialWriteGate = gate,
                    householdActive16DevReadOnly = { requirePhysical(); true },
                    financeAccountSql16Dev = writeAdmission, financeIncomeSql16Dev = incomeAdmission,
                    financeExpenseSql16Dev = expenseAdmission, financeTransferSql16Dev = transferAdmission, financeBudgetSql16Dev = budgetAdmission, financeCommitmentSql16Dev = commitmentAdmission, financeCommitmentPaymentSql16Dev = paymentAdmission,financeProtectionSql16Dev=protectionAdmission,financeCreditSql16Dev=creditAdmission,financeFxSql16Dev=fxAdmission)
            }
            val inspection = reality.maintenance.inspect()
            check(inspection.schemaVersion == 16 && inspection.integrityHealthy && inspection.foreignKeysHealthy)
            fullCurrent()
            fun observed(row: ConversationPlanReviewSnapshot, receipt: ExecutionReceipt? = null): BetaFinanceResult {
                fullCurrent()
                return BetaFinanceResult.Observed(BetaFinanceDisplay(row.context(), workspace.snapshot().revision, row.state, receipt))
            }
            fun validEffect(receipt: ExecutionReceipt, row: ConversationPlanReviewSnapshot): Boolean {
                val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return false
                val currentLedger = reality.financePersistence.read()
                val effectMatches = if (accountIntent != null) {
                    val command = accountIntent.command
                    val account = currentLedger.accounts.singleOrNull { it.accountId == command.accountId } ?: return false
                    account.displayName == command.displayName && account.currency == command.currency &&
                        account.nature == command.nature && account.openingBalanceMinor == command.openingBalanceMinor
                } else if (transferIntent != null) reality.provesBetaSql16FinanceTransferEffect(transferIntent.command)
                else if (budgetIntent != null) reality.provesBetaSql16FinanceBudgetEffect(budgetIntent.command)
                else if (commitmentIntent != null) reality.provesBetaSql16FinanceCommitmentEffect(commitmentIntent.command)
                else if (protectionIntent != null) reality.provesBetaSql16FinanceProtectionEffect(protectionIntent.command)
                else if (creditIntent != null) reality.provesBetaSql16FinanceCreditEffect(creditIntent.command)
                else if (fxIntent != null) reality.provesBetaSql16FinanceFxEffect(fxIntent.command)
                else if (paymentIntent != null) reality.provesBetaSql16FinanceCommitmentPaymentEffect(paymentIntent.command)
                else {
                    val entry = checkNotNull(entryIntent)
                    val account = currentLedger.accounts.singleOrNull { it.accountId == entry.command.accountId } ?: return false
                    account.currency == entry.currency && (physical.isAlphaFinance ||
                        (account.nature == FinanceAccountNature.CASH && account.openingBalanceMinor == 0L)) &&
                        currentLedger.entries.singleOrNull { it.entryId == entry.command.entryId } == entrySnapshot(entry)
                }
                return row.transactionId == receipt.transactionId && receipt.planFingerprint == plan.planFingerprint &&
                    attempt.state == ApplyAttemptJournalState.COMMITTED && attempt.transactionId == receipt.transactionId &&
                    attempt.planFingerprint == plan.planFingerprint &&
                    currentLedger.revision >= Math.addExact(requested.expectedFinanceRevision, if (transferIntent != null || fxIntent != null) 2L else 1L) && effectMatches &&
                    reality.executionReceiptLookup.find(receipt.transactionId) == receipt
            }
            if (action.gesture == BetaFinanceGesture.OPEN_REVIEW) {
                if (prior != null) {
                    // Do not manufacture a committed receipt in the Review lane.
                    return if (prior.state == ConversationPlanReviewState.COMMITTED)
                        BetaFinanceResult.Denied else observed(prior)
                }
                val ledger = reality.financePersistence.read()
                val admitted = if (accountIntent != null)
                    ledger.revision == requested.expectedFinanceRevision && ledger.accounts.none { it.accountId == accountIntent.command.accountId }
                else if (transferIntent != null) reality.canReviewBetaSql16FinanceTransfer(transferIntent.command)
                else if (budgetIntent != null) reality.canReviewBetaSql16FinanceBudget(budgetIntent.command)
                else if (commitmentIntent != null) reality.canReviewBetaSql16FinanceCommitment(commitmentIntent.command)
                else if (protectionIntent != null) reality.canReviewBetaSql16FinanceProtection(protectionIntent.command)
                else if (creditIntent != null) reality.canReviewBetaSql16FinanceCredit(creditIntent.command)
                else if (fxIntent != null) reality.canReviewBetaSql16FinanceFx(fxIntent.command)
                else if (paymentIntent != null) reality.canReviewBetaSql16FinanceCommitmentPayment(paymentIntent.command)
                else canReviewEntry(checkNotNull(entryIntent), ledger)
                if (!admitted) return BetaFinanceResult.Denied
                val description = if (accountIntent != null)
                    if (physical.isAlphaFinance) {
                        val a = accountIntent.command
                        "Crear cuenta local " + a.displayName.value + " · " + a.nature.name +
                            " · Saldo inicial " + a.currency.value + " " + (a.openingBalanceMinor / 100L) + "." +
                            (a.openingBalanceMinor % 100L).toString().padStart(2, '0') + ". Registro manual."
                    } else "Crear cuenta local " + accountIntent.command.displayName.value + " (ARS 0). Sin movimiento de dinero."
                else if (transferIntent != null) transferIntent.command.let { t ->
                    val from = ledger.accounts.single { it.accountId == t.fromAccountId }
                    val to = ledger.accounts.single { it.accountId == t.toAccountId }
                    (if (physical.isAlphaFinance) "Transferencia interna registrada: ARS " else "Transferencia sintética DEV: ARS ") + (t.amountMinor / 100L) + "." +
                        (t.amountMinor % 100L).toString().padStart(2, '0') + " · " + from.displayName.value +
                        " → " + to.displayName.value + " · " + t.concept.value + (if (physical.isAlphaFinance) ". No mueve dinero." else ". Sin dinero real.")
                }
                else if (budgetIntent != null) budgetIntent.command.let { b ->
                    val limit = b.limitMinor
                    (if (limit == null) "Quitar límite" else "Fijar límite ARS " + (limit / 100L) + "." + (limit % 100L).toString().padStart(2, '0')) +
                        " · " + b.key.period + " · " + b.key.category.value + ". Sin movimiento de dinero."
                }
                else if (commitmentIntent != null) reality.describeBetaSql16FinanceCommitment(commitmentIntent.command)
                else if (protectionIntent != null) reality.describeBetaSql16FinanceProtection(protectionIntent.command)
                else if (creditIntent != null) reality.describeBetaSql16FinanceCredit(creditIntent.command)
                else if (fxIntent != null) reality.describeBetaSql16FinanceFx(fxIntent.command)
                else if (paymentIntent != null) reality.describeBetaSql16FinanceCommitmentPayment(paymentIntent.command)
                else checkNotNull(entryIntent).let { e ->
                    val account = ledger.accounts.single { it.accountId == e.command.accountId }
                    val amount = e.command.amountMinor
                    val verb = if (e.command.kind == FinanceEntryKind.INCOME) "Ingreso" else "Gasto"
                    (if (physical.isAlphaFinance) "$verb manual: ARS " else "$verb sintético DEV: ARS ") +
                        (amount / 100L) + "." + (amount % 100L).toString().padStart(2, '0') +
                        " · " + account.displayName.value + " · " + e.command.concept.value +
                        (if (physical.isAlphaFinance) ". Registro local." else ". Sin dinero real.")
                }
                val created = workspace.create(WorkspacePlanReviewCreateRequest(
                    requested.chat, id, token, action.expectedWorkspaceRevision, plan.planFingerprint,
                    description,
                    envelope, IdempotencyKey(id + ":create")), workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaFinanceResult.Denied
                beforeClose()
                return observed(created.review)
            }
            val row = checkNotNull(prior)
            val context = row.context()
            if (action.gesture == BetaFinanceGesture.APPROVE || action.gesture == BetaFinanceGesture.DISCARD) {
                val transition = if (action.gesture == BetaFinanceGesture.APPROVE)
                    ConversationPlanReviewIntent.Approve(context) else ConversationPlanReviewIntent.Discard(context)
                val saved = workspace.transition(WorkspacePlanReviewTransitionRequest(transition,
                    IdempotencyKey(id + ":" + action.gesture.name + ":" + context.expectedRevision)),
                    action.expectedWorkspaceRevision, workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaFinanceResult.Denied
                beforeClose()
                return observed(saved.review)
            }
            if (action.gesture == BetaFinanceGesture.RECOVER) {
                // No identity resolution, executor or writable Reality on this lane.
                if (row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN,
                        ConversationPlanReviewState.COMMITTED)) return BetaFinanceResult.Unknown
                val originalEnvelope = if (row.state == ConversationPlanReviewState.COMMITTED)
                    workspace.loadCommitted(context)?.envelope() else workspace.load(context)?.envelope()
                if (originalEnvelope?.contentEquals(envelope) != true) return BetaFinanceResult.Unknown
                val tx = row.transactionId ?: return BetaFinanceResult.Unknown
                val receipt = reality.executionReceiptLookup.find(tx) ?: return BetaFinanceResult.Unknown
                if (!validEffect(receipt, row)) return BetaFinanceResult.Unknown
                fullCurrent()
                if (row.state == ConversationPlanReviewState.COMMITTED)
                    return if (row.receipt == receipt) observed(row, receipt) else BetaFinanceResult.Unknown
                val approved = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt),
                    IdempotencyKey(id + ":recover"), reality.applyAttemptLookup, reality.executionReceiptLookup,
                    action.expectedWorkspaceRevision, workspaceFence) as? ConversationReviewDecision.Saved
                    ?: return BetaFinanceResult.Unknown
                beforeClose()
                return if (approved.review.state == ConversationPlanReviewState.COMMITTED && approved.review.receipt == receipt)
                    observed(approved.review, receipt) else BetaFinanceResult.Unknown
            }
            if (!writable || row.state != ConversationPlanReviewState.APPROVED ||
                workspace.load(context)?.envelope()?.contentEquals(envelope) != true)
                return BetaFinanceResult.Unknown
            fun canApply(): Boolean = if (accountIntent != null) reality.canCreateExactSql16FinanceAccount(accountIntent.command)
                else if (transferIntent != null) reality.canRecordExactSql16FinanceTransfer(transferIntent.command)
                else if (budgetIntent != null) reality.canChangeExactSql16FinanceBudget(budgetIntent.command)
                else if (commitmentIntent != null) reality.canChangeExactSql16FinanceCommitment(commitmentIntent.command)
                else if (protectionIntent != null) reality.canChangeExactSql16FinanceProtection(protectionIntent.command)
                else if (creditIntent != null) reality.canChangeExactSql16FinanceCredit(creditIntent.command)
                else if (fxIntent != null) reality.canChangeExactSql16FinanceFx(fxIntent.command)
                else if (paymentIntent != null) reality.canRecordExactSql16FinanceCommitmentPayment(paymentIntent.command)
                else checkNotNull(entryIntent).let { e ->
                    if (e.command.kind == FinanceEntryKind.INCOME) reality.canRecordExactSql16FinanceIncome(e.command)
                    else reality.canRecordExactSql16FinanceExpense(e.command)
                }
            if (!canApply()) return BetaFinanceResult.Denied
            val binding: OperationBindingPort = if (accountIntent != null) FinanceAccountCreateBinding(reality.financePersistence)
                else if (transferIntent != null) FinanceTransferRecordBinding(reality.exactProductFinanceTransferWriteDevOnly())
                else if (budgetIntent != null) FinanceBudgetBinding.all(reality.exactSql16BudgetSetWriterDevOnly()).single { it.descriptor.operationId == operation }
                else if (commitmentIntent != null) (when(commitmentIntent.command) {
                    is BetaFinanceCommitmentCommand.Create -> FinanceCommitmentCreateBinding.all(reality.exactBetaFinanceCommitmentCreateDevOnly())
                    is BetaFinanceCommitmentCommand.Lifecycle -> FinanceCommitmentLifecycleBinding.all(reality.exactBetaFinanceCommitmentLifecycleDevOnly())
                }).single { it.descriptor.operationId == operation }
                else if (protectionIntent != null) FinanceProtectionBinding(operation,reality.exactBetaFinanceProtectionDevOnly())
                else if (creditIntent != null) FinanceCreditBinding(operation,reality.exactBetaFinanceCreditDevOnly())
                else if (fxIntent != null) FinanceFxBinding(reality.exactBetaFinanceFxDevOnly())
                else if (paymentIntent != null) FinanceCommitmentPaymentBinding.all(reality.exactBetaFinanceCommitmentPaymentDevOnly()).single { it.descriptor.operationId == operation }
                else FinanceEntryRecordBinding(reality.financePersistence)
            val revalidator = object : OperationRevalidationPort {
                override val operationId = operation
                override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                    fullCurrent()
                    return if (preparedOperation == exact.preparedOperation &&
                        canApply()) OperationRevalidationResult.Valid
                    else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, if (accountIntent != null) "beta_account_stale" else "beta_entry_stale")
                }
            }
            var revision = action.expectedWorkspaceRevision
            var promoted: ApplyAttemptIdentity? = null
            val identityPort = ApplyAttemptIdentityPort { candidate ->
                fullCurrent()
                check(candidate.planFingerprint == plan.planFingerprint)
                onAttempt()
                reality.applyAttemptIdentities.resolve(candidate)
            }
            val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, scopeTx ->
                fullCurrent()
                candidate.planFingerprint == plan.planFingerprint && identity == promoted &&
                    node == exact && scopeTx.transactionId == identity.transactionId
            }
            val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, tx ->
                nodes.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                    receipt.planFingerprint == plan.planFingerprint && authorize.isAuthorized(candidate, identity, exact, tx)
            }
            val trusted = object : TrustedConversationApplyReviewPort {
                override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                    fullCurrent()
                    if (context.reviewId != id || workspace.selected(requested.chat, id, revision)?.second?.context() != context)
                        return null
                    return workspace.load(context)
                }
                override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                    attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                    fullCurrent()
                    if (intent.context.reviewId != id) return ConversationReviewDecision.Rejected
                    // The SQLite transaction has returned successfully. Inject loss
                    // ONLY at the canonical acknowledgement boundary, never inside
                    // RealityStore's COMMIT/rollback scope or quarantine path.
                    if (intent is ConversationPlanReviewIntent.ObserveCommitted) {
                        check(receipts.find(intent.receipt.transactionId) == intent.receipt)
                        val committedAttempt = checkNotNull(attempts.find(intent.receipt.transactionId))
                        check(committedAttempt.state == ApplyAttemptJournalState.COMMITTED &&
                            committedAttempt.planFingerprint == intent.receipt.planFingerprint &&
                            committedAttempt.transactionId == intent.receipt.transactionId)
                        afterCommitBeforeAck()
                        fullCurrent()
                    }
                    val result = workspace.advance(intent, key, attempts, receipts, revision, workspaceFence)
                    if (result is ConversationReviewDecision.Saved) revision = workspace.snapshot().revision
                    return result
                }
            }
            val execution = ReviewedConversationApplyCoordinator(
                trusted, PreparedPlanEnvelopeCodec::decode, ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
                ApplyPreflightGate(catalog, reality, listOf(revalidator)), ApplyBindingResolutionGate(listOf(binding)),
                ApplyTransactionExecutor(reality, reality, authorize, final),
                reality.applyAttemptLookup, reality.executionReceiptLookup,
            ) { applying, identity ->
                fullCurrent()
                afterBegin()
                fullCurrent()
                val ok = applying.reviewId == id && applying.transactionId == identity.transactionId &&
                    applying.planFingerprint == plan.planFingerprint && applying.state == ConversationPlanReviewState.APPLYING &&
                    workspace.selected(requested.chat, id, revision)?.second == applying
                if (ok) {
                    when {
                        accountIntent != null -> reality.promoteSql16FinanceAccountDevOnly(identity)
                        incomeAdmission != null -> reality.promoteSql16FinanceIncomeDevOnly(identity)
                        transferAdmission != null -> reality.promoteSql16FinanceTransferDevOnly(identity)
                        budgetAdmission != null -> reality.promoteSql16FinanceBudgetDevOnly(identity)
                        commitmentAdmission != null -> reality.promoteSql16FinanceCommitmentDevOnly(identity)
                        protectionAdmission != null -> reality.promoteSql16FinanceProtectionDevOnly(identity)
                        creditAdmission != null -> reality.promoteSql16FinanceCreditDevOnly(identity)
                        fxAdmission != null -> reality.promoteSql16FinanceFxDevOnly(identity)
                        paymentAdmission != null -> reality.promoteSql16FinanceCommitmentPaymentDevOnly(identity)
                        else -> { checkNotNull(expenseAdmission); reality.promoteSql16FinanceExpenseDevOnly(identity) }
                    }
                    promoted = identity
                }
                ok
            }.apply(context)
            beforeClose()
            return when (execution) {
                is ReviewedConversationApplyResult.Committed ->
                    if (validEffect(execution.receipt, execution.review)) observed(execution.review, execution.receipt)
                    else BetaFinanceResult.Unknown
                is ReviewedConversationApplyResult.Denied -> BetaFinanceResult.Denied
                ReviewedConversationApplyResult.RecoveryRequired -> BetaFinanceResult.Unknown
            }
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
            try { requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}

/** Independent local Workspace and Finance decisions, both exact and one-shot.
 * Foreground is necessary, never sufficient. A Review approval cannot issue a Finance grant. */
class BetaGenesisFinanceAccountDev private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var closed = false
    private var foreground = false
    private var session = UUID.randomUUID()
    private data class Grant(val action: BetaFinanceExactAction, val session: UUID, val principal: String,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspaceGrant: Grant? = null
    private var financeGrant: Grant? = null
    private var running = false
    private class Revoked : IllegalStateException("Exact local Finance or Workspace grant revoked")
    internal enum class Edge { AFTER_BEGIN, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT, BEFORE_CLOSE }

    private val principal = phase.material.platformIdentitySha256
    private fun newGrant(action: BetaFinanceExactAction, validForMillis: Long): Grant {
        check(!closed && foreground && !running)
        require(validForMillis in 1L..120_000L)
        return Grant(action, session, principal, phase, System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun foregroundEnteredDev(): Unit = synchronized(mutex) {
        check(!closed)
        if (!foreground) { foreground = true; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null }
    }
    fun foregroundLostDev(): Unit = synchronized(mutex) {
        foreground = false; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null
    }
    fun confirmWorkspaceGestureDev(action: BetaFinanceAction, validForMillis: Long = 120_000L): Unit =
        confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceAction, validForMillis: Long = 120_000L): Unit =
        confirmFinanceExact(action.exact(), validForMillis)
    internal fun confirmWorkspaceExact(action: BetaFinanceExactAction, validForMillis: Long): Unit =
        synchronized(mutex) { workspaceGrant = newGrant(action, validForMillis) }
    internal fun confirmFinanceExact(action: BetaFinanceExactAction, validForMillis: Long): Unit =
        synchronized(mutex) { require(action.requiresFinance); financeGrant = newGrant(action, validForMillis) }
    fun revokeWorkspaceDev(): Unit = synchronized(mutex) { workspaceGrant = null }
    fun revokeFinanceDev(): Unit = synchronized(mutex) { financeGrant = null }
    override fun close(): Unit = synchronized(mutex) {
        closed = true; foreground = false; session = UUID.randomUUID(); workspaceGrant = null; financeGrant = null
    }
    private fun valid(g: Grant, action: BetaFinanceExactAction): Boolean {
        val age = System.nanoTime() - g.issued
        return !closed && foreground && g.session == session && g.principal == principal &&
            g.phase == phase && g.action == action && age >= 0L && age < g.lifetime
    }
    fun execute(action: BetaFinanceAction): BetaFinanceResult = executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceAction, fault: (Edge) -> Unit): BetaFinanceResult = executeExact(action.exact(), fault)
    internal fun executeExact(action: BetaFinanceExactAction, fault: (Edge) -> Unit): BetaFinanceResult {
        val grants = synchronized(mutex) {
            if (running) return BetaFinanceResult.Denied
            val w = workspaceGrant ?: return BetaFinanceResult.Denied
            val f = if (action.requiresFinance) financeGrant ?: return BetaFinanceResult.Denied else null
            if (!valid(w, action) || (f != null && !valid(f, action))) return BetaFinanceResult.Denied
            running = true
            w to f
        }
        var started = false
        var workspaceCommitAttempted = false
        var realityCommitAttempted = false
        var acknowledgementLost = false
        fun checkCurrent() {
            if (acknowledgementLost || workspaceGrant !== grants.first || !valid(grants.first, action) ||
                (grants.second != null && (financeGrant !== grants.second || !valid(checkNotNull(grants.second), action))))
                throw Revoked()
        }
        fun current() = synchronized(mutex) { checkCurrent() }
        var result: BetaFinanceResult = BetaFinanceResult.Unavailable
        return try {
            current()
            BetaGenesisMaterialAdmission.borrowFinanceAccountAndroidDev(platform, gate) { material ->
                check(material.evidence == phase)
                current()
                val workspaceFence = ProductChatCommitFence { commit ->
                    synchronized(mutex) {
                        checkCurrent(); material.requireLive(); checkCurrent(); workspaceCommitAttempted = true; commit()
                    }
                }
                val realityFence = ProductChatCommitFence { commit ->
                    fault(Edge.BEFORE_REALITY_COMMIT)
                    synchronized(mutex) {
                        check(action.gesture == BetaFinanceGesture.APPLY && !realityCommitAttempted)
                        checkCurrent(); material.requireLive(); checkCurrent()
                        realityCommitAttempted = true
                        commit()
                    }
                }
                result = material.execute(action, ::current, workspaceFence, realityFence,
                    { started = true }, { fault(Edge.AFTER_BEGIN) }, {
                        check(realityCommitAttempted)
                        try { fault(Edge.AFTER_REALITY_COMMIT) } catch (failure: Throwable) {
                            acknowledgementLost = true
                            throw failure
                        }
                    }, { fault(Edge.BEFORE_CLOSE) })
                current()
            }
            current()
            if (started && result == BetaFinanceResult.Denied) BetaFinanceResult.Unknown else result
        } catch (_: Revoked) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaFinanceResult.Unknown else BetaFinanceResult.Denied
        } catch (_: Exception) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaFinanceResult.Unknown else BetaFinanceResult.Unavailable
        } finally {
            synchronized(mutex) {
                if (workspaceGrant === grants.first) workspaceGrant = null
                if (financeGrant === grants.second) financeGrant = null
                running = false
            }
        }
    }

    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceAccountDev {
            check(!platform.isAlphaFinance)
            return BetaGenesisFinanceAccountDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
        }
        internal fun openAlphaDelegate(platform: BetaGenesisAlphaFinancePlatform,
            gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceAccountDev =
            BetaGenesisFinanceAccountDev(platform.protectedPlatform, gate,
                BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(platform, gate))
    }
}

/** Separate typed entry authority. The private delegate shares the certified exact
 * grant/commit/recovery engine but cannot expose or inherit an account grant. */
class BetaGenesisFinanceEntryDev private constructor(private val delegate: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEnteredDev() = delegate.foregroundEnteredDev()
    fun foregroundLostDev() = delegate.foregroundLostDev()
    fun confirmWorkspaceGestureDev(action: BetaFinanceEntryAction, validForMillis: Long = 120_000L) =
        delegate.confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceEntryAction, validForMillis: Long = 120_000L) =
        delegate.confirmFinanceExact(action.exact(), validForMillis)
    fun revokeWorkspaceDev() = delegate.revokeWorkspaceDev()
    fun revokeFinanceDev() = delegate.revokeFinanceDev()
    fun execute(action: BetaFinanceEntryAction): BetaFinanceResult = delegate.executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceEntryAction, fault: (BetaGenesisFinanceAccountDev.Edge) -> Unit): BetaFinanceResult =
        delegate.executeExact(action.exact(), fault)
    override fun close() = delegate.close()
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceEntryDev =
            BetaGenesisFinanceEntryDev(BetaGenesisFinanceAccountDev.openAndroidDev(platform, gate))
    }
}

/** Separate typed transfer authority. The private delegate shares the certified exact
 * grant/commit/recovery engine but cannot expose or inherit an account grant. */
class BetaGenesisFinanceTransferDev private constructor(private val delegate: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEnteredDev() = delegate.foregroundEnteredDev()
    fun foregroundLostDev() = delegate.foregroundLostDev()
    fun confirmWorkspaceGestureDev(action: BetaFinanceTransferAction, validForMillis: Long = 120_000L) =
        delegate.confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceTransferAction, validForMillis: Long = 120_000L) =
        delegate.confirmFinanceExact(action.exact(), validForMillis)
    fun revokeWorkspaceDev() = delegate.revokeWorkspaceDev()
    fun revokeFinanceDev() = delegate.revokeFinanceDev()
    fun execute(action: BetaFinanceTransferAction): BetaFinanceResult = delegate.executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceTransferAction, fault: (BetaGenesisFinanceAccountDev.Edge) -> Unit): BetaFinanceResult =
        delegate.executeExact(action.exact(), fault)
    override fun close() = delegate.close()
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceTransferDev =
            BetaGenesisFinanceTransferDev(BetaGenesisFinanceAccountDev.openAndroidDev(platform, gate))
    }
}

/** Independent budget gesture authority. */
class BetaGenesisFinanceBudgetDev private constructor(private val delegate: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEnteredDev() = delegate.foregroundEnteredDev()
    fun foregroundLostDev() = delegate.foregroundLostDev()
    fun confirmWorkspaceGestureDev(action: BetaFinanceBudgetAction, validForMillis: Long = 120_000L) =
        delegate.confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceBudgetAction, validForMillis: Long = 120_000L) =
        delegate.confirmFinanceExact(action.exact(), validForMillis)
    fun revokeWorkspaceDev() = delegate.revokeWorkspaceDev()
    fun revokeFinanceDev() = delegate.revokeFinanceDev()
    fun execute(action: BetaFinanceBudgetAction): BetaFinanceResult = delegate.executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceBudgetAction, fault: (BetaGenesisFinanceAccountDev.Edge) -> Unit): BetaFinanceResult =
        delegate.executeExact(action.exact(), fault)
    override fun close() = delegate.close()
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceBudgetDev =
            BetaGenesisFinanceBudgetDev(BetaGenesisFinanceAccountDev.openAndroidDev(platform, gate))
    }
}

/** Independent nonmonetary commitment gesture authority. */
class BetaGenesisFinanceCommitmentDev private constructor(private val delegate: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEnteredDev() = delegate.foregroundEnteredDev()
    fun foregroundLostDev() = delegate.foregroundLostDev()
    fun confirmWorkspaceGestureDev(action: BetaFinanceCommitmentAction, validForMillis: Long = 120_000L) =
        delegate.confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceCommitmentAction, validForMillis: Long = 120_000L) =
        delegate.confirmFinanceExact(action.exact(), validForMillis)
    fun revokeWorkspaceDev() = delegate.revokeWorkspaceDev()
    fun revokeFinanceDev() = delegate.revokeFinanceDev()
    fun execute(action: BetaFinanceCommitmentAction): BetaFinanceResult = delegate.executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceCommitmentAction, fault: (BetaGenesisFinanceAccountDev.Edge) -> Unit): BetaFinanceResult =
        delegate.executeExact(action.exact(), fault)
    override fun close() = delegate.close()
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceCommitmentDev =
            BetaGenesisFinanceCommitmentDev(BetaGenesisFinanceAccountDev.openAndroidDev(platform, gate))
    }
}

/** Independent commitment payment gesture authority. */
class BetaGenesisFinanceCommitmentPaymentDev private constructor(private val delegate: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEnteredDev() = delegate.foregroundEnteredDev()
    fun foregroundLostDev() = delegate.foregroundLostDev()
    fun confirmWorkspaceGestureDev(action: BetaFinanceCommitmentPaymentAction, validForMillis: Long = 120_000L) =
        delegate.confirmWorkspaceExact(action.exact(), validForMillis)
    fun confirmFinanceGestureDev(action: BetaFinanceCommitmentPaymentAction, validForMillis: Long = 120_000L) =
        delegate.confirmFinanceExact(action.exact(), validForMillis)
    fun revokeWorkspaceDev() = delegate.revokeWorkspaceDev()
    fun revokeFinanceDev() = delegate.revokeFinanceDev()
    fun execute(action: BetaFinanceCommitmentPaymentAction): BetaFinanceResult = delegate.executeExact(action.exact()) {}
    internal fun executeForTest(action: BetaFinanceCommitmentPaymentAction, fault: (BetaGenesisFinanceAccountDev.Edge) -> Unit): BetaFinanceResult =
        delegate.executeExact(action.exact(), fault)
    override fun close() = delegate.close()
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisFinanceCommitmentPaymentDev =
            BetaGenesisFinanceCommitmentPaymentDev(BetaGenesisFinanceAccountDev.openAndroidDev(platform, gate))
    }
}

/** Exact local Alpha ledger and named commitment controls, with linked income or expense; no arbitrary DEV owner. */
class BetaGenesisAlphaFinanceLedger private constructor(private val owner: BetaGenesisFinanceAccountDev) : AutoCloseable {
    fun foregroundEntered() = owner.foregroundEnteredDev()
    fun foregroundLost() = owner.foregroundLostDev()
    fun confirm(action: BetaFinanceAction) { check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L) }
    fun confirm(action: BetaFinanceEntryAction) { check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L) }
    fun confirm(action: BetaFinanceTransferAction) { check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L) }
    fun execute(action: BetaFinanceAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    fun execute(action: BetaFinanceEntryAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    fun execute(action: BetaFinanceTransferAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    fun confirm(action: BetaFinanceBudgetAction) {
        check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat == ALPHA_FINANCE_WORKSPACE)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun execute(action: BetaFinanceBudgetAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    fun confirm(action: BetaFinanceCommitmentAction) {
        check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat == ALPHA_FINANCE_WORKSPACE)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun confirm(action:BetaFinanceProtectionAction) {
        check(action.intent.lane==BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat==ALPHA_FINANCE_WORKSPACE)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if(action.requiresFinance)owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun execute(action:BetaFinanceProtectionAction):BetaFinanceResult=owner.executeExact(action.exact()) {}
    fun confirm(action:BetaFinanceCreditAction) {
        check(action.intent.lane==BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat==ALPHA_FINANCE_WORKSPACE)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if(action.requiresFinance)owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun execute(action:BetaFinanceCreditAction):BetaFinanceResult=owner.executeExact(action.exact()) {}
    fun confirm(action:BetaFinanceFxAction) {
        check(action.intent.lane==BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat==ALPHA_FINANCE_WORKSPACE)
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if(action.requiresFinance)owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun execute(action:BetaFinanceFxAction):BetaFinanceResult=owner.executeExact(action.exact()) {}
    fun confirm(action: BetaFinanceCommitmentPaymentAction) {
        check(action.intent.lane == BetaFinanceInputLane.ALPHA_MANUAL && action.intent.chat == ALPHA_FINANCE_WORKSPACE &&
            action.intent.command.operation == (if(action.intent.command.value.debtId==null) FinanceOperations.PLAN_ITEM_EXECUTE else FinanceOperations.DEBT_PAYMENT_RECORD))
        owner.confirmWorkspaceExact(action.exact(), 120_000L)
        if (action.requiresFinance) owner.confirmFinanceExact(action.exact(), 120_000L)
    }
    fun execute(action: BetaFinanceCommitmentAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    fun execute(action: BetaFinanceCommitmentPaymentAction): BetaFinanceResult = owner.executeExact(action.exact()) {}
    override fun close() = owner.close()
    companion object {
        fun open(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisAlphaFinanceLedger(BetaGenesisFinanceAccountDev.openAlphaDelegate(platform, gate))
    }
}
