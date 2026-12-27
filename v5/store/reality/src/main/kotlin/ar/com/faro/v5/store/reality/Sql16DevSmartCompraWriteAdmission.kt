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
    /** N-016 only for a real original N-035; the host still authenticates the origin. */
    data class Undo(val intent: UndoExecuteIntent, val undoIntentKey: String,
        val ledgerRevision: Long, override val epoch: Long) : Sql16DevSmartCompraCommand {
        val source = requireNotNull(HouseholdStockReceiveReview.decode(intent.originalCreatePayload))
        init {
            require(intent.sourceOperationId == HouseholdStockReceiveReview.OPERATION &&
                intent.targetObjectId == source.request.intentKey &&
                undoIntentKey.length in 1..128 && undoIntentKey.none { it.isWhitespace() || it.isISOControl() } &&
                undoIntentKey != intent.targetObjectId && ledgerRevision > 0 && epoch > 0)
        }
        override val operation get() = OperationId("undo.execute")
        override val payload get() = UndoExecutePayload.payload(intent)
        override val generation get() = source.request.context.activePointer
        override val principal get() = source.request.context.principal
    }
    data class Receive(val review: HouseholdStockReceiveReview) : Sql16DevSmartCompraCommand {
        override val operation get() = HouseholdStockReceiveReview.OPERATION
        override val payload get() = review.payload
        override val generation get() = review.request.context.activePointer
        override val principal get() = review.request.context.principal
        override val epoch get() = review.request.context.hostEpoch
    }
    fun exactIdempotencyKey(reviewId: String): IdempotencyKey = IdempotencyKey(
        if (this is Undo) "$reviewId:rev:$ledgerRevision:epoch:$epoch" else reviewId)
}

/** A leased physical witness is not human approval. Receipt-only never opens a writable Reality. */
class Sql16DevSmartCompraWriteAdmission(
    private val physical: FileDevRootLease.W06RealityWitness?,
    private val gate: SingleProcessMaterialWriteGate,
    internal val command: Sql16DevSmartCompraCommand,
    private val contract: OperationContractDescriptor,
    private val reviewId: String,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val fence: ProductChatCommitFence?,
    private val betaPhysical: FileDevRootLease.BetaRealityWitness? = null,
    private val betaReservationFence: ProductChatCommitFence? = null,
    private val betaBeforeCommit: () -> Unit = {},
) {
    internal val writable get() = fence != null
    internal val beta get() = betaPhysical != null
    internal var betaReserved: ApplyAttemptIdentity? = null
        private set
    init {
        require((physical == null) == beta)
        if (beta) {
            require(command is Sql16DevSmartCompraCommand.Receive &&
                command.principal.matches(Regex("[a-f0-9]{64}")) && command.epoch == command.generation.sequence)
            require((betaReservationFence != null) == writable)
        } else require(command.principal == PRINCIPAL && command.generation == GENERATION && command.epoch > 0 &&
            betaReservationFence == null)
        require(contract.operationId == command.operation && contract.capabilityId == CapabilityId(when (command) {
            is Sql16DevSmartCompraCommand.Purchase -> "N-036"
            is Sql16DevSmartCompraCommand.Receive -> "N-035"
            is Sql16DevSmartCompraCommand.Undo -> "N-016"
        }))
        require(contract.canonicalExecutor == ExecutorId(
            if (command is Sql16DevSmartCompraCommand.Undo) "undo-coordinator" else "household") &&
            contract.executionProfile == ExecutionProfile.REALITY_MUTATION && contract.exposure == ContractExposure.BINDABLE)
        require(reviewId.matches(Regex(if (beta) "beta-stock-receipt:[a-f0-9]{64}" else "smartcompra:[a-f0-9]{64}")))
    }
    internal fun requireFile(file: Path, actualGate: Any?) {
        check(gate === actualGate && boundFile() == file)
        if (!beta) check(file.parent.parent.parent.fileName.toString() == ROOT)
    }
    internal fun checkLive() {
        current()
        boundFile()
    }
    private fun boundFile(): Path =
        betaPhysical?.requireRealityFile(gate, command.generation.id, command.generation.sequence)
            ?: checkNotNull(physical).requireRealityFile(gate, GENERATION.id, GENERATION.sequence)
    internal fun reserveBeta(create: () -> ApplyAttemptIdentity): ApplyAttemptIdentity {
        check(beta && writable && betaReserved == null); checkLive()
        checkNotNull(betaReservationFence).commitWhileCurrent {
            checkLive(); check(betaReserved == null); betaReserved = create()
        }
        return checkNotNull(betaReserved)
    }
    internal fun checkPlan(plan: PreparedPlanView) {
        checkLive(); check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val op = node.preparedOperation
        check(node.nodeId == PlanNodeId("smartcompra-exact") && node.dependsOn.isEmpty() &&
            op.contract == contract && op.payload == command.payload && op.dependencyStamps == DependencyStampSet.empty() &&
            op.idempotencyKey == command.exactIdempotencyKey(reviewId))
    }
    internal fun commit(action: () -> Unit) {
        checkLive()
        if (beta) { check(betaReserved != null); betaBeforeCommit(); checkLive() }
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
