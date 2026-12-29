package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Explicit ProductFirst DEV only. A physical borrow is evidence, not Finance approval. */
class Sql16DevFinanceTransferAdmission private constructor(
    private val physical: FileDevRootLease.W06RealityWitness?,
    private val betaPhysical: FileDevRootLease.BetaRealityWitness?,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: FinanceTransferRecord,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val write: Write?,
) {
    constructor(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
        generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceTransferRecord,
        expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write? = null) :
        this(physical, null, gate, generation, sequence, contract, command, expectedRevision, current, onQuarantine, write)

    internal val isBeta get() = betaPhysical != null
    internal val isAlphaManual get() = betaPhysical?.isAlphaFinance == true
    private val betaLedger = if (isBeta) BetaTransferLedger(command, expectedRevision, isAlphaManual) else null

    private fun requirePhysical(): Path = if (betaPhysical != null)
        betaPhysical.requireRealityFile(gate, generation, sequence)
    else checkNotNull(physical).requireRealityFile(gate, generation, sequence)

    internal fun betaBefore(before: FinanceSnapshot, links: List<BetaTransferLink>): Boolean =
        checkNotNull(betaLedger).checkBefore(before, links, writable)
    internal fun betaAfter(after: FinanceSnapshot, links: List<BetaTransferLink>) =
        checkNotNull(betaLedger).checkAfter(after, links)
    internal fun betaEffect(after: FinanceSnapshot, links: List<BetaTransferLink>): Boolean =
        checkNotNull(betaLedger).effectMatches(after, links)

    class Write internal constructor(
        internal val commitFence: ProductChatCommitFence,
        internal val witness: (ExecutionReceipt, String) -> Unit,
    )

    internal val writable get() = write != null
    init {
        if (isBeta) {
            require(physical == null && sequence == 1L && expectedRevision in 0L..(Long.MAX_VALUE - 2L) &&
                command.currency == FinanceCurrencyCode.of("ARS") && !command.balanceWarningAccepted &&
                command.effectiveAtEpochMillis >= 0L && command.transferId.value.startsWith(if (isAlphaManual) "alpha-transfer-" else "beta-transfer-"))
        } else {
            require(physical != null && generation == "p004d3-product-transfer-sql16" && sequence == 32L)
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
        /** Exact authenticated beta transfer; null Write is physically read-only. */
        fun betaDev(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, contract: OperationContractDescriptor, command: FinanceTransferRecord,
            expectedRevision: Long, current: () -> Unit, onQuarantine: (Throwable) -> Unit, write: Write?):
            Sql16DevFinanceTransferAdmission =
            Sql16DevFinanceTransferAdmission(null, physical, gate, generation, sequence, contract, command,
                expectedRevision, current, onQuarantine, write)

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

/** Read from the actual SQL16 transfer table on the pinned connection. */
internal data class BetaTransferLink(val id: String, val from: String, val to: String,
    val debit: String, val credit: String, val currency: String, val amount: Long,
    val effective: Long, val recorded: Long)

/** Immutable before image and exact owner effect; no fixture balance or fallback. */
internal class BetaTransferLedger(private val command: FinanceTransferRecord, private val revision: Long,
    private val alphaManual: Boolean = false) {
    private val legs = listOf(FinanceEntryKind.EXPENSE, FinanceEntryKind.INCOME).map { kind ->
        val leg = command.entry(kind)
        FinanceEntrySnapshot(leg.entryId, leg.accountId, leg.amountMinor, kind, command.currency,
            leg.concept, leg.category, leg.effectiveAtEpochMillis, leg.recordedAtEpochMillis, leg.provenanceLabel)
    }
    private val expectedLink = BetaTransferLink(command.transferId.value, command.fromAccountId.value,
        command.toAccountId.value, legs[0].entryId.value, legs[1].entryId.value,
        command.currency.value, command.amountMinor, command.effectiveAtEpochMillis, command.recordedAtEpochMillis)
    private var before: FinanceSnapshot? = null
    private var beforeLinks: List<BetaTransferLink>? = null

    private fun accountsMatch(snapshot: FinanceSnapshot): Boolean =
        command.matchesAccounts(snapshot) && listOf(command.fromAccountId, command.toAccountId).all { id ->
            snapshot.accounts.singleOrNull { it.accountId == id }?.let {
                alphaManual || (it.nature == FinanceAccountNature.CASH && it.openingBalanceMinor == 0L)
            } == true
        }

    fun checkBefore(snapshot: FinanceSnapshot, links: List<BetaTransferLink>, freeze: Boolean): Boolean {
        if (snapshot.revision != revision || !accountsMatch(snapshot) ||
            snapshot.entries.any { e -> legs.any { it.entryId == e.entryId } } ||
            links.any { it.id == expectedLink.id || it.debit in setOf(expectedLink.debit, expectedLink.credit) ||
                it.credit in setOf(expectedLink.debit, expectedLink.credit) }) return false
        if (!runCatching {
            val from = snapshot.ledgerMinor(command.fromAccountId)
            val to = snapshot.ledgerMinor(command.toAccountId)
            check(from >= command.amountMinor && to >= 0L)
            check(Math.subtractExact(from, command.amountMinor) >= 0L)
            Math.addExact(to, command.amountMinor)
        }.isSuccess) return false
        val old = before
        if (old != null) return old == snapshot && beforeLinks == links
        if (freeze) {
            before = snapshot.copy(accounts = snapshot.accounts.toList(), entries = snapshot.entries.toList())
            beforeLinks = links.toList()
        }
        return true
    }

    fun effectMatches(snapshot: FinanceSnapshot, links: List<BetaTransferLink>): Boolean =
        snapshot.revision >= Math.addExact(revision, 2L) && accountsMatch(snapshot) &&
            legs.all { leg -> snapshot.entries.singleOrNull { it.entryId == leg.entryId } == leg } &&
            links.singleOrNull { it.id == expectedLink.id } == expectedLink

    fun checkAfter(snapshot: FinanceSnapshot, links: List<BetaTransferLink>) {
        val old = checkNotNull(before)
        val oldLinks = checkNotNull(beforeLinks)
        check(effectMatches(snapshot, links) && snapshot.revision == Math.addExact(revision, 2L) &&
            snapshot.accounts == old.accounts && snapshot.entries.size == old.entries.size + 2 &&
            snapshot.entries.filterNot { e -> legs.any { it.entryId == e.entryId } } == old.entries &&
            links.size == oldLinks.size + 1 && links.filterNot { it.id == expectedLink.id } == oldLinks &&
            snapshot.ledgerMinor(command.fromAccountId) == Math.subtractExact(old.ledgerMinor(command.fromAccountId), command.amountMinor) &&
            snapshot.ledgerMinor(command.toAccountId) == Math.addExact(old.ledgerMinor(command.toAccountId), command.amountMinor))
    }
}
