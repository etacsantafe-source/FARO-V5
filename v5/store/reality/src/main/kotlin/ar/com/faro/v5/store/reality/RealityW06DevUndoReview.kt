package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Draft material only, never a write permission or an owner grant. */
internal class RealityW06DevUndoReview(private val catalog: OperationContractLookupPort) {
    data class HouseholdFact(
        val target: HouseholdReviewGeneration,
        val principal: String,
        val purchaseRef: String,
        val revision: Long,
    )

    data class FinanceFact(
        val target: HouseholdReviewGeneration,
        val principal: String,
        val expenseId: String,
        val accountId: String,
        val currency: FinanceCurrencyCode,
        val amountMinor: Long,
        val revision: Long,
    )

    data class Draft(
        val key: IdempotencyKey,
        val nodes: List<ApplyPlanNode>,
        val reviewText: String,
    )

    fun prepare(
        origin: RealityW06DevUndoOriginReader.Origin,
        household: HouseholdFact,
        finance: FinanceFact,
    ): Draft? {
        if (household.target != finance.target || household.target.id == origin.source.id ||
            household.principal != origin.principal || finance.principal != origin.principal ||
            household.purchaseRef != origin.purchaseRef || finance.expenseId != origin.expenseId ||
            finance.accountId != origin.accountId || finance.amountMinor != origin.amountMinor ||
            finance.currency != origin.currency || household.revision !in 0L until Long.MAX_VALUE ||
            finance.revision !in 0L until Long.MAX_VALUE) return null

        val op = OperationId("undo.execute")
        val contract = catalog.current(op)?.takeIf {
            it.operationId == op && it.capabilityId == CapabilityId("N-016") &&
                it.canonicalExecutor == ExecutorId("undo-coordinator") &&
                it.executionProfile == ExecutionProfile.REALITY_MUTATION && it.exposure == ContractExposure.BINDABLE
        } ?: return null
        val key = IdempotencyKey("w06-undo:" + CanonicalHashBuilder.domain("faro.w06.undo.intent.v1")
            .string("originalReceipt", origin.receipt.receiptId.value)
            .string("originalTransaction", origin.receipt.transactionId.value)
            .string("originalPlan", origin.receipt.planFingerprint.value).sha256Hex())
        val terms = CanonicalHashBuilder.domain("faro.w06.undo.terms.v1")
            .string("intent", key.value)
            .string("sourceReview", origin.sourceReviewId)
            .string("sourceGeneration", origin.source.id)
            .string("sourceSequence", origin.source.sequence.toString())
            .string("sourceCommittedAt", origin.committedAtMs.toString())
            .string("targetGeneration", household.target.id)
            .string("targetSequence", household.target.sequence.toString())
            .string("principal", origin.principal)
            .string("purchase", origin.purchaseRef)
            .string("expense", origin.expenseId)
            .string("account", origin.accountId)
            .string("currency", origin.currency.value)
            .string("minor", origin.amountMinor.toString())
            .apply { origin.returnSeal?.let { string("w07-return", it) } }
            .sha256Hex()
        fun node(role: String, revision: Long, dependsOn: Set<PlanNodeId>): ApplyPlanNode {
            val stamp = CanonicalHashBuilder.domain("faro.w06.undo.owner-fact.v1")
                .string("role", role)
                .string("terms", terms)
                .string("revision", revision.toString()).sha256Hex()
            val dependency = DependencyStamp(AuthorityBoundaryId(role), DependencyKey(key.value + ":" + role),
                DependencyStampValue(stamp))
            return ApplyPlanNode(PlanNodeId("w06.undo." + role), PreparedOperation(
                contract,
                CanonicalPayload.fromEncoded("faro.w06.undo." + role + ".v1", stamp.toByteArray(Charsets.US_ASCII)),
                DependencyStampSet.of(*listOfNotNull(dependency,
                    origin.returnSeal?.takeIf { role == "household" }?.let { RealityW07CashReturn.marker(key.value, it) }).toTypedArray()),
                IdempotencyKey(key.value + ":" + role),
            ), dependsOn)
        }
        val first = node("household", household.revision, emptySet())
        val second = node("finance", finance.revision, setOf(first.nodeId))
        return Draft(key, listOf(first, second),
            (if (origin.returnSeal == null) "Revertir compra " else "Registrar devolución local confirmada de compra ") +
                origin.purchaseRef + " y gasto " + origin.currency.value + " " +
                origin.amountMinor + " (unidades menores) en " + origin.accountId)
    }

    fun verify(
        candidate: PreparedPlanView,
        approvedFingerprint: PlanFingerprint,
        origin: RealityW06DevUndoOriginReader.Origin,
        household: HouseholdFact,
        finance: FinanceFact,
    ): Draft? = prepare(origin, household, finance)?.takeIf { draft ->
        candidate.planFingerprint == approvedFingerprint && candidate.applyPlan.nodesInTopologicalOrder() == draft.nodes
    }
}
