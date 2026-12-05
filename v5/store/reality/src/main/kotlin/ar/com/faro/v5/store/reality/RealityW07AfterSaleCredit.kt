package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D

/** Typed input for a local, already observed credit. Never issues an owner grant. */
class RealityW07AfterSaleCredit(
    val candidate: D.BenefitAssessment.AccreditedCandidate,
    val original: ExecutionReceipt,
    val financeRevision: Long,
) {
    val key = candidate.key
    val fact = candidate.fact
    val scope = fact.origin.purchase.scope
    init {
        require(Regex("w07-credit:[0-9a-f]{64}").matches(key) && fact.origin.receipt == original.receiptId)
        require(financeRevision in 0L until Long.MAX_VALUE && fact.amountMinor in 1L..fact.origin.paidMinor)
    }
    val record = FinanceEntryRecord(FinanceEntryId.of(key), scope.account, fact.amountMinor,
        FinanceEntryKind.INCOME, FinanceEntryConcept.of("Reintegro comercial W07"), FinanceEntryCategory.of("Reintegros"),
        fact.receivedAt, fact.evidence.at, sourceLink(original, key))

    fun node(contract: OperationContractDescriptor): ApplyPlanNode {
        require(validContract(contract))
        val proof = CanonicalHashBuilder.domain("faro.w07.credit.fact.v1")
            .string("key", key).string("source", record.provenanceLabel.orEmpty())
            .string("purchase", fact.origin.purchase.reference).string("principal", scope.principal)
            .string("generation", scope.generation).string("sequence", scope.sequence.toString())
            .string("account", scope.account.value).string("currency", scope.currency.value)
            .string("paid", fact.origin.paidMinor.toString()).string("paidAt", fact.origin.paidAt.toString())
            .string("campaign", fact.campaign).string("minor", fact.amountMinor.toString())
            .string("received", fact.receivedAt.toString()).string("evidence", fact.evidence.source)
            .string("observed", fact.evidence.at.toString()).string("sourceRevision", fact.evidence.revision.toString())
            .string("financeRevision", financeRevision.toString()).sha256Hex()
        return ApplyPlanNode(PlanNodeId("w07.credit"), PreparedOperation(contract, FinanceEntryRecordPayload.payload(record),
            DependencyStampSet.of(DependencyStamp(AuthorityBoundaryId("w07-credit"), DependencyKey(key + ":origin"),
                DependencyStampValue(proof))), IdempotencyKey(key + ":credit")), emptySet())
    }

    companion object {
        internal fun sourceLink(original: ExecutionReceipt, key: String) =
            "w07-credit:v1:" + CanonicalHashBuilder.domain("faro.w07.credit.origin.v1").string("key", key)
                .string("receipt", original.receiptId.value).string("transaction", original.transactionId.value)
                .string("plan", original.planFingerprint.value).sha256Hex()
        internal fun validContract(c: OperationContractDescriptor) =
            c.operationId == FinanceOperations.ENTRY_RECORD && c.capabilityId == FinanceOperations.CAPABILITY_ID &&
                c.canonicalExecutor == FinanceOperations.EXECUTOR_ID && c.executionProfile == ExecutionProfile.REALITY_MUTATION &&
                c.exposure == ContractExposure.BINDABLE
        internal fun parse(plan: PreparedPlanView, key: String): Pair<ApplyPlanNode, FinanceEntryRecord>? {
            if (!Regex("w07-credit:[0-9a-f]{64}").matches(key)) return null
            val node = plan.applyPlan.nodesInTopologicalOrder().singleOrNull() ?: return null
            val op = node.preparedOperation
            if (node.nodeId.value != "w07.credit" || node.dependsOn.isNotEmpty() || !validContract(op.contract) ||
                op.idempotencyKey.value != key + ":credit") return null
            val proof = op.dependencyStamps.asCanonicalList().singleOrNull() ?: return null
            if (proof.authorityBoundary.value != "w07-credit" || proof.dependencyKey.value != key + ":origin" ||
                !Regex("[0-9a-f]{64}").matches(proof.observedValue.value)) return null
            val record = FinanceEntryRecordPayload.decode(op.payload) ?: return null
            if (FinanceEntryRecordPayload.payload(record) != op.payload || record.kind != FinanceEntryKind.INCOME ||
                record.entryId.value != key || record.effectiveAtEpochMillis < 0) return null
            return node to record
        }
    }
}
