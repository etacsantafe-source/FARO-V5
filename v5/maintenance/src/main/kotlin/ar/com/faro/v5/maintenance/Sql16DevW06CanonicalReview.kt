package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/**
 * Constructs review material only. Both inputs must come from independent
 * trusted owner snapshots at the calling host, not from chat or UI. Neither
 * successful preparation nor exact verification grants Apply authority.
 */
internal class Sql16DevW06CanonicalReview(private val catalog: OperationContractLookupPort) {
    data class HouseholdFact(
        val purchase: HouseholdManualPurchaseReview,
        val currency: FinanceCurrencyCode,
        val totalMinor: Long,
        val quoteRevision: Long,
    )

    data class FinanceFact(
        val principal: String,
        val generation: HouseholdReviewGeneration,
        val account: FinanceAccountSnapshot,
        val accountRevision: Long,
        val expense: FinanceEntryRecord,
    )

    class Intent internal constructor(val key: IdempotencyKey, val plan: PreparedPlan) {
        fun envelope(): ByteArray = PreparedPlanEnvelopeCodec.encode(plan)
    }

    fun prepare(household: HouseholdFact, finance: FinanceFact, paidTermsSeal: String? = null): Intent? {
        if (paidTermsSeal != null && !Regex("[0-9a-f]{64}").matches(paidTermsSeal)) return null
        val purchase = household.purchase
        val expense = finance.expense
        if (finance.principal != purchase.principal || finance.generation != purchase.generation ||
            household.totalMinor <= 0L || household.quoteRevision < 0L || finance.accountRevision < 0L ||
            expense.kind != FinanceEntryKind.EXPENSE || expense.amountMinor != household.totalMinor ||
            expense.effectiveAtEpochMillis < 0L || expense.accountId != finance.account.accountId ||
            household.currency != finance.account.currency
        ) return null
        val purchaseContract = descriptor(HouseholdManualPurchaseReview.OPERATION, CapabilityId("N-036"), ExecutorId("household"))
            ?: return null
        val expenseContract = descriptor(FinanceOperations.ENTRY_RECORD, FinanceOperations.CAPABILITY_ID, FinanceOperations.EXECUTOR_ID)
            ?: return null

        val intent = IdempotencyKey("w06:" + CanonicalHashBuilder.domain("faro.w06.intent.v1")
            .string("principal", purchase.principal)
            .string("generation", purchase.generation.id)
            .string("sequence", purchase.generation.sequence.toString())
            .string("purchaseRef", purchase.purchaseRef)
            .sha256Hex())
        val purchaseStamp = DependencyStamp(
            AuthorityBoundaryId("household"), DependencyKey(intent.value + ":quote"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.quote.v1")
                .string("currency", household.currency.value)
                .string("minor", household.totalMinor.toString())
                .string("revision", household.quoteRevision.toString()).sha256Hex()),
        )
        val paidStamp = paidTermsSeal?.let {
            DependencyStamp(AuthorityBoundaryId("w07-paid-terms"), DependencyKey(intent.value + ":settled"),
                DependencyStampValue(it))
        }
        val expenseStamp = DependencyStamp(
            AuthorityBoundaryId("finance"), DependencyKey(intent.value + ":account"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.account.v1")
                .string("account", finance.account.accountId.value)
                .string("currency", finance.account.currency.value)
                .string("revision", finance.accountRevision.toString()).sha256Hex()),
        )
        val purchaseNode = PlanNodeId("w06.purchase")
        val expenseNode = PlanNodeId("w06.expense")
        val boundExpense = expense.copy(entryId = FinanceEntryId.of(intent.value), provenanceLabel = intent.value)
        return Intent(intent, PreparedPlan.of(
            ApplyPlanNode(purchaseNode, PreparedOperation(
                purchaseContract, purchase.payload,
                DependencyStampSet.of(*listOfNotNull(purchaseStamp, paidStamp).toTypedArray()), IdempotencyKey(intent.value + ":purchase"),
            ), emptySet()),
            ApplyPlanNode(expenseNode, PreparedOperation(
                expenseContract, FinanceEntryRecordPayload.payload(boundExpense),
                DependencyStampSet.of(expenseStamp), IdempotencyKey(intent.value + ":expense"),
            ), setOf(purchaseNode)),
        ))
    }


    fun prepareFinanced(
        household: HouseholdFact, account: FinanceAccountSnapshot, accountRevision: Long,
        financed: Sql16DevW07FinancedTerms.Review,
    ): Intent? {
        val purchase = household.purchase
        val schedule = financed.schedule.installments
        if (household.totalMinor != financed.schedule.totalMinor || household.currency != account.currency ||
            schedule.currency != account.currency || household.quoteRevision < 0L || accountRevision < 0L) return null
        val hp = descriptor(HouseholdManualPurchaseReview.OPERATION, CapabilityId("N-036"), ExecutorId("household")) ?: return null
        val fp = descriptor(FinanceOperations.SCHEDULE_CREATE, CapabilityId("N-027"), FinanceOperations.EXECUTOR_ID) ?: return null
        val intent = IdempotencyKey("w06:" + CanonicalHashBuilder.domain("faro.w06.intent.v1")
            .string("principal", purchase.principal).string("generation", purchase.generation.id)
            .string("sequence", purchase.generation.sequence.toString()).string("purchaseRef", purchase.purchaseRef).sha256Hex())
        val quote = DependencyStamp(AuthorityBoundaryId("household"), DependencyKey(intent.value + ":quote"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.quote.v1")
                .string("currency", household.currency.value).string("minor", household.totalMinor.toString())
                .string("revision", household.quoteRevision.toString()).sha256Hex()))
        val accountStamp = DependencyStamp(AuthorityBoundaryId("finance"), DependencyKey(intent.value + ":account"),
            DependencyStampValue(CanonicalHashBuilder.domain("faro.w06.account.v1")
                .string("account", account.accountId.value).string("currency", account.currency.value)
                .string("revision", accountRevision.toString()).sha256Hex()))
        val termsStamp = DependencyStamp(AuthorityBoundaryId("w07-financing-terms"), DependencyKey(intent.value + ":financed"),
            DependencyStampValue(financed.seal))
        val purchaseNode = PlanNodeId("w06.purchase")
        return Intent(intent, PreparedPlan.of(
            ApplyPlanNode(purchaseNode, PreparedOperation(hp, purchase.payload, DependencyStampSet.of(quote),
                IdempotencyKey(intent.value + ":purchase")), emptySet()),
            ApplyPlanNode(PlanNodeId("w07.installments"), PreparedOperation(fp, FinanceCommitmentCreatePayload.payload(schedule),
                DependencyStampSet.of(accountStamp, termsStamp), IdempotencyKey(intent.value + ":schedule")), setOf(purchaseNode)),
        ))
    }

    fun prepareCredit(credit: ar.com.faro.v5.store.reality.RealityW07AfterSaleCredit): Intent? {
        val finance = descriptor(FinanceOperations.ENTRY_RECORD, FinanceOperations.CAPABILITY_ID, FinanceOperations.EXECUTOR_ID)
            ?: return null
        return Intent(IdempotencyKey(credit.key), PreparedPlan.of(credit.node(finance)))
    }

    /** Inputs are reacquired by the caller at verification; old terms never carry approval forward. */
    fun verify(
        envelope: ByteArray,
        approvedFingerprint: PlanFingerprint,
        currentHousehold: HouseholdFact,
        currentFinance: FinanceFact,
    ): Intent? {
        val current = prepare(currentHousehold, currentFinance) ?: return null
        return current.takeIf {
            it.plan.planFingerprint == approvedFingerprint && it.envelope().contentEquals(envelope)
        }
    }

    private fun descriptor(operation: OperationId, capability: CapabilityId, executor: ExecutorId): OperationContractDescriptor? =
        catalog.current(operation)?.takeIf {
            it.operationId == operation && it.capabilityId == capability && it.canonicalExecutor == executor &&
                it.executionProfile == ExecutionProfile.REALITY_MUTATION && it.exposure == ContractExposure.BINDABLE
        }
}
