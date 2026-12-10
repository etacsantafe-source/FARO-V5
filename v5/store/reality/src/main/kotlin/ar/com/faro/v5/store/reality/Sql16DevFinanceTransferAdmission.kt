package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Explicit ProductFirst DEV only. A physical borrow is evidence, not Finance approval. */
class Sql16DevFinanceTransferAdmission(
    private val physical: FileDevRootLease.W06RealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: FinanceTransferRecord,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val write: Write? = null,
) {
    class Write internal constructor(
        internal val commitFence: ProductChatCommitFence,
        internal val witness: (ExecutionReceipt, String) -> Unit,
    )

    internal val writable get() = write != null
    init {
        require(generation == "p004d3-product-transfer-sql16" && sequence == 32L)
        require(command == exactCommand() && expectedRevision == SEED_REVISION)
    }

    internal fun requireFile(file: Path, actualGate: Any?) {
        check(gate === actualGate && physical.requireRealityFile(gate, generation, sequence) == file)
    }

    internal fun checkLive() {
        current()
        physical.requireRealityFile(gate, generation, sequence)
    }

    internal fun checkPlan(plan: PreparedPlanView) {
        checkLive()
        check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val op = node.preparedOperation
        val c = op.contract
        check(node.dependsOn.isEmpty() && op.dependencyStamps == DependencyStampSet.empty() &&
            c.operationId == FinanceOperations.TRANSFER_RECORD && c.capabilityId == FinanceOperations.CAPABILITY_ID &&
            c.canonicalExecutor == FinanceOperations.EXECUTOR_ID && c.executionProfile == ExecutionProfile.REALITY_MUTATION &&
            c == contract &&
            c.exposure == ContractExposure.BINDABLE && FinanceTransferRecordPayload.decode(op.payload) == command)
    }

    internal fun commit(receipt: ExecutionReceipt, digest: String, action: () -> Unit) {
        val w = checkNotNull(write)
        checkLive()
        w.witness(receipt, digest)
        var committed = false
        w.commitFence.commitWhileCurrent {
            check(!committed)
            checkLive()
            action()
            committed = true
        }
        check(committed)
    }

    internal fun quarantine(cause: Throwable) = onQuarantine(cause)

    companion object {
        const val SEED_REVISION = 2L
        const val FROM_BALANCE = 5000L
        const val TO_BALANCE = 1000L
        fun exactCommand() = FinanceTransferRecord(
            FinanceTransferId("p004d3-single-transfer"),
            FinanceAccountId.of("p004d3-fixture-origin-ars"),
            FinanceAccountId.of("p004d3-fixture-destination-ars"),
            FinanceCurrencyCode.of("ARS"), 850L,
            4102488000000L, 4102488000000L,
            FinanceEntryConcept.of("Transferencia ficticia DEV"), false,
        )
        fun oneCommit(fence: ProductChatCommitFence, witness: (ExecutionReceipt, String) -> Unit): Write =
            Write(fence, witness)
    }
}
