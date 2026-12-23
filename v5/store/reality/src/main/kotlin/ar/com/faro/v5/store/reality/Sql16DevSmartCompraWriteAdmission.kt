package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Path

/** Only exact, already reviewed Household commands; no Finance or general stock capability. */
sealed interface Sql16DevSmartCompraCommand {
    val operation: OperationId
    val payload: CanonicalPayload
    val generation: HouseholdReviewGeneration
    val principal: String
    val epoch: Long
    data class Purchase(val review: HouseholdManualPurchaseReview) : Sql16DevSmartCompraCommand {
        override val operation get() = HouseholdManualPurchaseReview.OPERATION
        override val payload get() = review.payload
        override val generation get() = review.generation
        override val principal get() = review.principal
        override val epoch get() = review.hostEpoch.toLongOrNull() ?: 0L
    }
    data class Receive(val review: HouseholdStockReceiveReview) : Sql16DevSmartCompraCommand {
        override val operation get() = HouseholdStockReceiveReview.OPERATION
        override val payload get() = review.payload
        override val generation get() = review.request.context.activePointer
        override val principal get() = review.request.context.principal
        override val epoch get() = review.request.context.hostEpoch
    }
}

/** A leased physical witness is not human approval. Receipt-only never opens a writable Reality. */
class Sql16DevSmartCompraWriteAdmission(
    private val physical: FileDevRootLease.W06RealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    internal val command: Sql16DevSmartCompraCommand,
    private val contract: OperationContractDescriptor,
    private val reviewId: String,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val fence: ProductChatCommitFence?,
) {
    internal val writable get() = fence != null
    init {
        require(command.principal == PRINCIPAL && command.generation == GENERATION && command.epoch > 0)
        require(contract.operationId == command.operation && contract.capabilityId == CapabilityId(
            if (command is Sql16DevSmartCompraCommand.Purchase) "N-036" else "N-035"))
        require(contract.canonicalExecutor == ExecutorId("household") &&
            contract.executionProfile == ExecutionProfile.REALITY_MUTATION && contract.exposure == ContractExposure.BINDABLE)
        require(reviewId.matches(Regex("smartcompra:[a-f0-9]{64}")))
    }
    internal fun requireFile(file: Path, actualGate: Any?) {
        check(gate === actualGate && physical.requireRealityFile(gate, GENERATION.id, GENERATION.sequence) == file)
        check(file.parent.parent.parent.fileName.toString() == ROOT)
    }
    internal fun checkLive() {
        current()
        physical.requireRealityFile(gate, GENERATION.id, GENERATION.sequence)
    }
    internal fun checkPlan(plan: PreparedPlanView) {
        checkLive(); check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val op = node.preparedOperation
        check(node.nodeId == PlanNodeId("smartcompra-exact") && node.dependsOn.isEmpty() &&
            op.contract == contract && op.payload == command.payload && op.dependencyStamps == DependencyStampSet.empty() &&
            op.idempotencyKey == IdempotencyKey(reviewId))
    }
    internal fun commit(action: () -> Unit) {
        checkLive()
        var committed = false
        checkNotNull(fence).commitWhileCurrent {
            check(!committed); checkLive(); action(); committed = true
        }
        check(committed)
    }
    internal fun quarantine(cause: Throwable) = onQuarantine(cause)
    companion object {
        const val ROOT = "faro-p2-sql16-productfirst-smartcompra-write-v1"
        const val PRINCIPAL = "smartcompra-m4b2-demo"
        val GENERATION = HouseholdReviewGeneration("smartcompra-m4b2-sql16", 32L)
    }
}
