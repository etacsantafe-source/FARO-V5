package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import java.time.YearMonth
import ar.com.faro.v5.maintenance.FileDevRootLease
import java.nio.file.Path

/** One declared DEV limit. Never authorizes a ledger entry, payment, or a general budget operation. */
class Sql16DevFinanceBudgetAdmission private constructor(
    internal val writable: Boolean,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
    private val productFence: ProductChatCommitFence?,
    private val productWitness: ((ExecutionReceipt, String) -> Unit)?,
    private val beta: BetaScope?,
) {
    constructor(writable: Boolean, current: () -> Boolean, onQuarantine: (Throwable) -> Unit,
        productFence: ProductChatCommitFence? = null, productWitness: ((ExecutionReceipt, String) -> Unit)? = null) :
        this(writable, current, onQuarantine, productFence, productWitness, null)

    private class BetaScope(val physical: FileDevRootLease.BetaRealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val contract: OperationContractDescriptor, val command: FinanceBudgetChange) {
        fun file() = physical.requireRealityFile(gate, generation, sequence)
        val ledger = BetaBudgetLedger(command)
    }
    internal val isBeta get() = beta != null
    internal fun requireFile(file: Path, actualGate: Any?) {
        val b = checkNotNull(beta)
        check(actualGate === b.gate && file == b.file())
    }
    internal fun betaBefore(command: FinanceBudgetChange, ledger: FinanceSnapshot, rows: List<BetaBudgetRow>, links: List<BetaTransferLink>): Boolean =
        checkNotNull(beta).let { it.command == command && it.ledger.before(ledger, rows, links, writable) }
    internal fun betaAfter(ledger: FinanceSnapshot, rows: List<BetaBudgetRow>, links: List<BetaTransferLink>) =
        checkNotNull(beta).ledger.after(ledger, rows, links)
    internal fun betaEffect(command: FinanceBudgetChange, ledger: FinanceSnapshot, rows: List<BetaBudgetRow>) =
        checkNotNull(beta).let { it.command == command && it.ledger.effect(ledger, rows) }

    data class Status(val financeRevision: Long, val limitMinor: Long?, val limitRevision: Long?, val recordedAt: Long?) {
        fun canSet(command: FinanceBudgetChange): Boolean =
            matches(command) && limitMinor == null && financeRevision == command.expectedFinanceRevision

        fun proves(command: FinanceBudgetChange): Boolean =
            matches(command) && limitMinor == LIMIT_MINOR && limitRevision?.let {
                it > 0 && it - 1 == command.expectedFinanceRevision && it <= financeRevision
            } == true && recordedAt == command.recordedAtEpochMillis
    }

    internal fun checkLive() { check(current()) { "SQL16 Finance budget authority is no longer current" }; beta?.file() }

    internal fun checkPlan(plan: PreparedPlanView): FinanceBudgetChange {
        checkLive()
        check(writable)
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        val contract = prepared.contract
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            (if (beta == null) contract.operationId == FinanceOperations.BUDGET_SET else contract == beta.contract) && contract.capabilityId == CapabilityId("N-029") &&
            contract.canonicalExecutor == FinanceOperations.EXECUTOR_ID && contract.executionProfile == ExecutionProfile.REALITY_MUTATION)
        return checkNotNull(FinanceBudgetChangePayload.decode(contract.operationId, prepared.payload))
            .also { check(if (beta == null) matches(it) else it == beta.command) }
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
        fun betaDev(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceBudgetChange,
            current: () -> Unit, quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence?,
            witness: ((ExecutionReceipt, String) -> Unit)?): Sql16DevFinanceBudgetAdmission {
            require(sequence == 1L && command.expectedFinanceRevision in 0L until Long.MAX_VALUE &&
                command.key.currency == FinanceCurrencyCode.of("ARS") &&
                contract.operationId == (if (command.limitMinor == null) FinanceOperations.BUDGET_CLEAR else FinanceOperations.BUDGET_SET) &&
                contract.capabilityId == CapabilityId("N-029") && contract.canonicalExecutor == FinanceOperations.EXECUTOR_ID &&
                contract.executionProfile == ExecutionProfile.REALITY_MUTATION && contract.exposure == ContractExposure.BINDABLE)
            if (physical.isAlphaFinance) {
                require(command.key.category.value.isNotBlank() && command.key.category.value.length <= 160 &&
                    command.recordedAtEpochMillis <= System.currentTimeMillis())
            }
            return Sql16DevFinanceBudgetAdmission(fence != null, { current(); true }, quarantine, fence, witness,
                BetaScope(physical, gate, generation, sequence, contract, command))
        }
        val KEY = FinanceBudgetKey(YearMonth.of(2100, 1), FinanceEntryCategory.of("W10-SYNTHETIC"), FinanceCurrencyCode.of("ARS"))
        const val LIMIT_MINOR = 12345L
        fun matches(command: FinanceBudgetChange) = command.key == KEY && command.limitMinor == LIMIT_MINOR
    }
}


internal data class BetaBudgetRow(val period: String, val category: String, val currency: String,
    val limit: Long, val revision: Long, val updatedAt: Long, val source: String)

internal class BetaBudgetLedger(private val command: FinanceBudgetChange) {
    private data class Before(val ledger: FinanceSnapshot, val rows: List<BetaBudgetRow>, val links: List<BetaTransferLink>)
    private var frozen: Before? = null
    private val revision = command.expectedFinanceRevision
    private fun sameKey(row: BetaBudgetRow) = row.period == command.key.period.toString() &&
        row.category == command.key.category.value && row.currency == command.key.currency.value
    private val expected = command.limitMinor?.let { BetaBudgetRow(command.key.period.toString(),
        command.key.category.value, command.key.currency.value, it, revision + 1L, command.recordedAtEpochMillis, "MANUAL") }
    fun before(ledger: FinanceSnapshot, rows: List<BetaBudgetRow>, links: List<BetaTransferLink>, freeze: Boolean): Boolean {
        if (ledger.revision != revision || (expected == null && rows.none(::sameKey))) return false
        val actual = Before(ledger.copy(accounts = ledger.accounts.toList(), entries = ledger.entries.toList()), rows.toList(), links.toList())
        frozen?.let { return it == actual }
        if (freeze) frozen = actual
        return true
    }
    fun effect(ledger: FinanceSnapshot, rows: List<BetaBudgetRow>): Boolean =
        (if (expected == null) ledger.revision == revision + 1L else ledger.revision >= revision + 1L) &&
            rows.singleOrNull(::sameKey) == expected
    fun after(ledger: FinanceSnapshot, rows: List<BetaBudgetRow>, links: List<BetaTransferLink>) {
        val old = checkNotNull(frozen)
        check(effect(ledger, rows) && ledger.revision == revision + 1L &&
            ledger.accounts == old.ledger.accounts && ledger.entries == old.ledger.entries && links == old.links &&
            rows.filterNot(::sameKey) == old.rows.filterNot(::sameKey))
    }
}
