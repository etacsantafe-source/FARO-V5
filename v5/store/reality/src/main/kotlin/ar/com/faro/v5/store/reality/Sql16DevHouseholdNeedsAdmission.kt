package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.household.api.*
import java.nio.file.Path

/** Physical beta witness plus one exact N033 intent; no generic write capability. */
class Sql16DevHouseholdNeedsAdmission(
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    internal val generation: HouseholdReviewGeneration,
    internal val review: HouseholdNeedReview?,
    private val contract: OperationContractDescriptor,
    private val reviewId: String,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val reserveFence: ProductChatCommitFence?,
    private val commitFence: ProductChatCommitFence?,
    private val beforeCommit: () -> Unit,
) {
    internal val writable get() = commitFence != null
    internal var reserved: ApplyAttemptIdentity? = null
        private set
    init {
        require(reviewId.matches(Regex("beta-needs:[a-f0-9]{64}")))
        require(HouseholdNeedReviewAction.entries.any { it.operationId == contract.operationId } &&
            contract.capabilityId == CapabilityId("N-033") && contract.canonicalExecutor == ExecutorId("household") &&
            contract.executionProfile == ExecutionProfile.REALITY_MUTATION && contract.exposure == ContractExposure.BINDABLE)
        require(review == null || (review.generation == generation && review.action.operationId == contract.operationId))
        require((reserveFence != null) == writable && (!writable || review != null))
    }
    private fun boundFile() = physical.requireRealityFile(gate,generation.id,generation.sequence)
    internal fun requireFile(file:Path, actualGate:Any?) { check(actualGate === gate && boundFile()==file) }
    internal fun checkLive() { current();boundFile();current() }
    internal fun matches(candidate:HouseholdNeedReview):Boolean =
        candidate.generation==generation && candidate.action.operationId==contract.operationId &&
            (review==null || review.payload==candidate.payload)
    internal fun checkPlan(plan:PreparedPlanView) {
        checkLive()
        val node=plan.applyPlan.nodesInTopologicalOrder().single()
        val op=node.preparedOperation
        check(node.nodeId==PlanNodeId("beta-needs-exact") && node.dependsOn.isEmpty() &&
            op.contract==contract && op.payload==checkNotNull(review).payload &&
            op.dependencyStamps==DependencyStampSet.empty() && op.idempotencyKey==IdempotencyKey(reviewId))
    }
    internal fun reserve(create:()->ApplyAttemptIdentity):ApplyAttemptIdentity {
        check(writable && reserved==null);checkLive()
        checkNotNull(reserveFence).commitWhileCurrent { checkLive();check(reserved==null);reserved=create() }
        return checkNotNull(reserved)
    }
    internal fun commit(action:()->Unit) {
        check(writable && reserved!=null);checkLive();beforeCommit();checkLive()
        var committed=false
        checkNotNull(commitFence).commitWhileCurrent { check(!committed);checkLive();action();committed=true }
        check(committed)
    }
    internal fun quarantine(cause:Throwable)=onQuarantine(cause)
}
