package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/**
 * Internal DEV composition only. No public issuer: a later host must bind the
 * selected physical root lease and authorized Household actor before mounting.
 */
class RealityW06Sql16AtomicAdmission internal constructor(
    internal val generation: HouseholdReviewGeneration,
    internal val principal: String,
    private val rootLive: () -> Boolean,
    internal val historicalSeal: Boolean = false,
    internal val beforeCommitFixture: () -> Unit = {},
    internal val quarantine: (Throwable) -> Unit,
) {
    internal fun checkLive() = check(rootLive()) { "W06 SQL16 root custody lost" }

    internal fun financePrincipalHash(): String = CanonicalHashBuilder.domain("faro.w06.finance.principal.v1")
        .string("principal", principal).sha256Hex()
}

/** Values obtained from the approved Review and distinct live DEV owner snapshots, not the payload. */
internal data class RealityW06Sql16Authorization(
    val fingerprint: PlanFingerprint,
    val currency: FinanceCurrencyCode,
    val amountMinor: Long,
    val quoteRevision: Long,
    val financeRevision: Long,
    val policyEpoch: Long,
    val grantId: String,
    val issuedAt: Long,
    val expiresAt: Long,
    val householdAllows: (HouseholdManualPurchaseReview) -> Boolean,
    val clock: () -> Long,
    val financeLeaseAllows: () -> Boolean = { true },
    val paidTermsSeal: String? = null,
) {
    init {
        require(paidTermsSeal == null || Regex("[0-9a-f]{64}").matches(paidTermsSeal))
        require(amountMinor > 0 && quoteRevision >= 0 && financeRevision in 0L until Long.MAX_VALUE)
        require(policyEpoch > 0 && issuedAt >= 0 && expiresAt > issuedAt && expiresAt - issuedAt <= 30_000L)
        require(grantId.length in 1..128 && grantId == grantId.trim() && grantId.none(Char::isISOControl))
    }
}

internal data class RealityW06Sql16Shape(
    val nodes: List<ApplyPlanNode>,
    val purchase: HouseholdManualPurchaseReview,
    val expense: FinanceEntryRecord,
    val intent: String,
) {
    fun sealLabel(receipt: ExecutionReceipt): String =
        "w06:v1:" + CanonicalHashBuilder.domain("faro.w06.receipt-link.v1")
            .string("intent", intent)
            .string("principal", purchase.principal)
            .string("generation", purchase.generation.id)
            .string("sequence", purchase.generation.sequence.toString())
            .string("purchase", purchase.purchaseRef)
            .string("expense", expense.entryId.value)
            .string("transaction", receipt.transactionId.value)
            .string("receipt", receipt.receiptId.value)
            .string("fingerprint", receipt.planFingerprint.value).sha256Hex()

    fun historicalSeal(receipt: ExecutionReceipt, currency: FinanceCurrencyCode, confirmedAt: Long, committedAt: Long): String =
        "w06:v2:" + CanonicalHashBuilder.domain("faro.w06.receipt-link.v2")
            .string("identity", sealLabel(receipt))
            .string("currency", currency.value)
            .string("confirmed", confirmedAt.toString())
            .string("committed", committedAt.toString()).sha256Hex()

    companion object {
        fun fromCanonicalPlan(
            plan: PreparedPlanView, owner: RealityW06Sql16AtomicAdmission,
        ): RealityW06Sql16Shape? = fromCanonicalPlan(plan, owner.generation, owner.principal)

        fun fromCanonicalPlan(
            plan: PreparedPlanView, sourceGeneration: HouseholdReviewGeneration, sourcePrincipal: String,
        ): RealityW06Sql16Shape? {
            if (!Regex("[0-9a-f]{64}").matches(plan.planFingerprint.value)) return null
            val nodes = plan.applyPlan.nodesInTopologicalOrder()
            if (nodes.map { it.nodeId.value } != listOf("w06.purchase", "w06.expense") ||
                nodes[0].dependsOn.isNotEmpty() || nodes[1].dependsOn != setOf(nodes[0].nodeId)) return null
            val hp = nodes[0].preparedOperation
            val fp = nodes[1].preparedOperation
            fun matches(c: OperationContractDescriptor, id: OperationId, cap: CapabilityId, executor: ExecutorId) =
                c.operationId == id && c.capabilityId == cap && c.canonicalExecutor == executor &&
                    c.executionProfile == ExecutionProfile.REALITY_MUTATION && c.exposure == ContractExposure.BINDABLE
            if (!matches(hp.contract, HouseholdManualPurchaseReview.OPERATION, CapabilityId("N-036"), ExecutorId("household")) ||
                !matches(fp.contract, FinanceOperations.ENTRY_RECORD, FinanceOperations.CAPABILITY_ID, FinanceOperations.EXECUTOR_ID)) return null
            val purchase = HouseholdManualPurchaseReview.decode(hp.payload) ?: return null
            val expense = FinanceEntryRecordPayload.decode(fp.payload) ?: return null
            if (purchase.generation != sourceGeneration || purchase.principal != sourcePrincipal ||
                expense.kind != FinanceEntryKind.EXPENSE ||
                expense.effectiveAtEpochMillis < 0 || FinanceEntryRecordPayload.payload(expense) != fp.payload) return null
            val intent = "w06:" + CanonicalHashBuilder.domain("faro.w06.intent.v1")
                .string("principal", purchase.principal)
                .string("generation", purchase.generation.id)
                .string("sequence", purchase.generation.sequence.toString())
                .string("purchaseRef", purchase.purchaseRef).sha256Hex()
            if (expense.entryId.value != intent || expense.provenanceLabel != intent ||
                hp.idempotencyKey.value != intent + ":purchase" || fp.idempotencyKey.value != intent + ":expense") return null
            return RealityW06Sql16Shape(nodes.toList(), purchase, expense, intent)
        }

        fun verify(
            plan: PreparedPlanView, owner: RealityW06Sql16AtomicAdmission, approval: RealityW06Sql16Authorization,
        ): RealityW06Sql16Shape? {
            if (plan.planFingerprint != approval.fingerprint) return null
            val shape = fromCanonicalPlan(plan, owner) ?: return null
            val (nodes, _, expense, intent) = shape
            if (expense.amountMinor != approval.amountMinor) return null
            val hp = nodes[0].preparedOperation
            val fp = nodes[1].preparedOperation
            val expectedHousehold = DependencyStamp(
                AuthorityBoundaryId("household"), DependencyKey(intent + ":quote"),
                DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.quote.v1")
                    .string("currency", approval.currency.value)
                    .string("minor", approval.amountMinor.toString())
                    .string("revision", approval.quoteRevision.toString()).sha256Hex()),
            )
            val expectedFinance = DependencyStamp(
                AuthorityBoundaryId("finance"), DependencyKey(intent + ":account"),
                DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.account.v1")
                    .string("account", expense.accountId.value)
                    .string("currency", approval.currency.value)
                    .string("revision", approval.financeRevision.toString()).sha256Hex()),
            )
            val paidStamp = approval.paidTermsSeal?.let {
                DependencyStamp(AuthorityBoundaryId("w07-paid-terms"), DependencyKey(intent + ":settled"),
                    DependencyStampValue(it))
            }
            val householdStamps = DependencyStampSet.of(*listOfNotNull(expectedHousehold, paidStamp).toTypedArray())
            if (hp.dependencyStamps.asCanonicalList() != householdStamps.asCanonicalList() ||
                fp.dependencyStamps.asCanonicalList() != listOf(expectedFinance)) return null
            return shape
        }
    }
}

internal class RealityW06Sql16InFlight(val identity: ApplyAttemptIdentity) {
    var started = false
    var finalized = false
    var revalidateBeforeCommit: (() -> Boolean)? = null
}
