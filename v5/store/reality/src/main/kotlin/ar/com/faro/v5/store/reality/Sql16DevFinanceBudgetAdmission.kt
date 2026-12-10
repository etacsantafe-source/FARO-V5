package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import java.time.YearMonth

/** One declared DEV limit. Never authorizes a ledger entry, payment, or a general budget operation. */
class Sql16DevFinanceBudgetAdmission(
    internal val writable: Boolean,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
    private val productFence: ProductChatCommitFence? = null,
    private val productWitness: ((ExecutionReceipt, String) -> Unit)? = null,
) {
    data class Status(val financeRevision: Long, val limitMinor: Long?, val limitRevision: Long?, val recordedAt: Long?) {
        fun canSet(command: FinanceBudgetChange): Boolean =
            matches(command) && limitMinor == null && financeRevision == command.expectedFinanceRevision

        fun proves(command: FinanceBudgetChange): Boolean =
            matches(command) && limitMinor == LIMIT_MINOR && limitRevision?.let {
                it > 0 && it - 1 == command.expectedFinanceRevision && it <= financeRevision
            } == true && recordedAt == command.recordedAtEpochMillis
    }

    internal fun checkLive() = check(current()) { "SQL16 Finance budget authority is no longer current" }

    internal fun checkPlan(plan: PreparedPlanView): FinanceBudgetChange {
        checkLive()
        check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        val contract = prepared.contract
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            contract.operationId == FinanceOperations.BUDGET_SET && contract.capabilityId == CapabilityId("N-029") &&
            contract.canonicalExecutor == FinanceOperations.EXECUTOR_ID && contract.executionProfile == ExecutionProfile.REALITY_MUTATION)
        return checkNotNull(FinanceBudgetChangePayload.decode(contract.operationId, prepared.payload))
            .also { check(matches(it)) }
    }

    internal val witnessesProductCommit: Boolean get() = productWitness != null

    init { require((productFence != null) == (productWitness != null) && (!witnessesProductCommit || writable)) }

    internal fun witnessProductCommit(receipt: ExecutionReceipt, digest: String) {
        checkLive()
        checkNotNull(productWitness)(receipt, digest)
    }

    internal fun finishWhileCurrent(commit: () -> Unit) {
        val fence = productFence
        if (fence == null) commit()
        else {
            var done = false
            fence.commitWhileCurrent {
                check(!done)
                checkLive()
                commit()
                done = true
            }
            check(done)
        }
    }

    internal fun quarantine(failure: Throwable) = onQuarantine(failure)

    companion object {
        val KEY = FinanceBudgetKey(YearMonth.of(2100, 1), FinanceEntryCategory.of("W10-SYNTHETIC"), FinanceCurrencyCode.of("ARS"))
        const val LIMIT_MINOR = 12345L
        fun matches(command: FinanceBudgetChange) = command.key == KEY && command.limitMinor == LIMIT_MINOR
    }
}
