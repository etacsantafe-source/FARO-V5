package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Explicit ProductFirst DEV only. A physical borrow is evidence, not Finance approval. */
class Sql16DevFinanceExpenseAdmission private constructor(
    private val physical: FileDevRootLease.W06RealityWitness?,
    private val betaPhysical: FileDevRootLease.BetaRealityWitness?,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: FinanceEntryRecord,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val write: Write?,
) {
    constructor(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
        generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceEntryRecord,
        expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write? = null) :
        this(physical, null, gate, generation, sequence, contract, command, expectedRevision, current, onQuarantine, write)

    internal val isBeta get() = betaPhysical != null
    internal val isAlphaManual get() = betaPhysical?.isAlphaFinance == true
    private val betaLedger = if (isBeta) BetaFinanceEntryLedger(command, expectedRevision, isAlphaManual) else null
    internal fun betaBefore(before: FinanceSnapshot): Boolean = checkNotNull(betaLedger).checkBefore(before)
    internal fun betaAfter(after: FinanceSnapshot) = checkNotNull(betaLedger).checkAfter(after)

    private fun requirePhysical(): Path = if (betaPhysical != null)
        betaPhysical.requireRealityFile(gate, generation, sequence)
    else checkNotNull(physical).requireRealityFile(gate, generation, sequence)

    class Write internal constructor(
        internal val commitFence: ProductChatCommitFence,
        internal val witness: (ExecutionReceipt, String) -> Unit,
    )

    internal val writable get() = write != null
    init {
        if (isBeta) {
            require(physical == null && sequence == 1L && expectedRevision in 0L until Long.MAX_VALUE &&
                command.kind == FinanceEntryKind.EXPENSE && command.effectiveAtEpochMillis >= 0L && command.provenanceLabel == (if (isAlphaManual) "alpha-local-manual" else "beta-local-synthetic-dev") &&
                (!isAlphaManual || command.entryId.value.startsWith("alpha-entry-")))
        } else {
            require(physical != null)
            require(generation == "p004d2-product-expense-sql16" && sequence == 32L)
            require(command == exactCommand() && expectedRevision == SEED_REVISION)
        }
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
            c.operationId == FinanceOperations.ENTRY_RECORD && c.capabilityId == FinanceOperations.CAPABILITY_ID &&
            c.canonicalExecutor == FinanceOperations.EXECUTOR_ID && c.executionProfile == ExecutionProfile.REALITY_MUTATION &&
            c == contract &&
            c.exposure == ContractExposure.BINDABLE && FinanceEntryRecordPayload.decode(op.payload) == command)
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
        fun betaDev(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceEntryRecord,
            expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write):
            Sql16DevFinanceExpenseAdmission =
            Sql16DevFinanceExpenseAdmission(null, physical, gate, generation, sequence, contract, command,
                expectedRevision, current, onQuarantine, write)

        const val SEED_REVISION = 1L
        const val SEED_BALANCE_MINOR = 5000L
        fun exactCommand() = FinanceEntryRecord(
            FinanceEntryId.of("p004d2-single-expense"),
            FinanceAccountId.of("p004d2-fixture-ars"),
            1234L, FinanceEntryKind.EXPENSE,
            FinanceEntryConcept.of("Gasto ficticio DEV"),
            FinanceEntryCategory.of("prueba-dev"),
            4102488000000L, 4102488000000L, "p004d2-dev-fixture",
        )
        fun oneCommit(fence: ProductChatCommitFence, witness: (ExecutionReceipt, String) -> Unit): Write =
            Write(fence, witness)
    }
}
