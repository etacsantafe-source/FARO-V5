package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Not mounted by any application. A physical borrow is evidence, not Finance approval. */
class Sql16DevFinanceAccountCreateAdmission private constructor(
    private val physical: FileDevRootLease.W06RealityWitness?,
    private val betaPhysical: FileDevRootLease.BetaRealityWitness?,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: FinanceAccountCreate,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val write: Write?,
) {
    constructor(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
        generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceAccountCreate,
        expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write? = null) :
        this(physical, null, gate, generation, sequence, contract, command, expectedRevision, current, onQuarantine, write)

    internal val isAlphaManual get() = betaPhysical?.isAlphaFinance == true
    internal val openingProvenancePrefix: String
        get() = if (isAlphaManual) "alpha-finance-account-review-receipt:" else
            if (betaPhysical == null) "p004d1a-review-receipt:" else "beta-finance-account-review-receipt:"

    private fun requirePhysical(): Path = if (betaPhysical != null)
        betaPhysical.requireRealityFile(gate, generation, sequence)
    else checkNotNull(physical).requireRealityFile(gate, generation, sequence)
    class Write internal constructor(
        internal val commitFence: ProductChatCommitFence,
        internal val witness: (ExecutionReceipt, String) -> Unit,
    )

    internal val isBeta get() = betaPhysical != null
    internal val writable get() = write != null
    init {
        require((command.currency.value=="ARS" || (isAlphaManual && command.currency.value=="USD")) &&
            (if (isAlphaManual) command.accountId.value.startsWith("alpha-account-") else
                command.openingBalanceMinor == 0L && command.nature == FinanceAccountNature.CASH) &&
            ((betaPhysical == null && physical != null && command.accountId.value.startsWith("p004d1a-")) ||
                (betaPhysical != null && physical == null && sequence == 1L)) &&
            expectedRevision in 0L until Long.MAX_VALUE)
    }

    internal fun requireFile(file: Path, actualGate: Any?) {
        check(gate === actualGate && requirePhysical() == file)
    }

    internal fun checkLive() {
        current()
        requirePhysical()
    }

    internal fun checkPlan(plan: PreparedPlanView) {
        checkLive()
        check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val op = node.preparedOperation
        val c = op.contract
        check(node.dependsOn.isEmpty() && op.dependencyStamps == DependencyStampSet.empty() &&
            c.operationId == FinanceOperations.ACCOUNT_CREATE && c.capabilityId == FinanceOperations.CAPABILITY_ID &&
            c.canonicalExecutor == FinanceOperations.EXECUTOR_ID && c.executionProfile == ExecutionProfile.REALITY_MUTATION &&
            c == contract &&
            c.exposure == ContractExposure.BINDABLE && FinanceAccountCreatePayload.decode(op.payload) == command)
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
        /** Beta-only physical witness; no generic path or caller-supplied key. */
        fun betaDev(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceAccountCreate,
            expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write):
            Sql16DevFinanceAccountCreateAdmission =
            Sql16DevFinanceAccountCreateAdmission(null, physical, gate, generation, sequence,
                contract, command, expectedRevision, current, onQuarantine, write)

        fun oneCommit(fence: ProductChatCommitFence, witness: (ExecutionReceipt, String) -> Unit): Write =
            Write(fence, witness)
    }
}
