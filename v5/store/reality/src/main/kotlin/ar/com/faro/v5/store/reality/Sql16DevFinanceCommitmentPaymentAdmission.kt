package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Exact local payment; no general entry writer or external payment authority. */
data class BetaFinanceCommitmentPaymentCommand(val operation: OperationId, val value: FinanceCommitmentPayment) {
    init {
        require(operation == FinanceOperations.PLAN_ITEM_EXECUTE || operation == FinanceOperations.DEBT_PAYMENT_RECORD)
        require(operation != FinanceOperations.DEBT_PAYMENT_RECORD || (value.debtId != null && value.expense.kind==FinanceEntryKind.EXPENSE))
        require(value.currency == FinanceCurrencyCode.of("ARS") && value.expense.provenanceLabel in setOf("beta-local-synthetic-dev", "alpha-local-manual"))
        require(value.expense.kind==FinanceEntryKind.EXPENSE || (value.debtId==null && value.expense.provenanceLabel=="alpha-local-manual"))
    }
    val payload get() = FinanceCommitmentPaymentPayload.payload(operation,value)
}
/** Actual physical admission; null fence and witness are strictly receipt-only. */
class Sql16DevFinanceCommitmentPaymentAdmission(
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: BetaFinanceCommitmentPaymentCommand,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val fence: ProductChatCommitFence?,
    private val witness: ((ExecutionReceipt, String) -> Unit)?,
) {
    internal val writable get() = fence != null
    internal val isAlphaManual get() = physical.isAlphaFinance
    private var expected: BetaCommitmentImage? = null
    private var before: BetaCommitmentImage? = null
    init {
        require(sequence == 1L && expectedRevision in 0L until Long.MAX_VALUE && (fence != null) == (witness != null))
        if (physical.isAlphaFinance) require(command.operation == (if(command.value.debtId==null) FinanceOperations.PLAN_ITEM_EXECUTE else FinanceOperations.DEBT_PAYMENT_RECORD) &&
            command.value.expense.provenanceLabel == "alpha-local-manual" && command.value.expense.entryId.value.startsWith("alpha-entry-") &&
            (command.value.debtId == null || (command.value.debtId?.value?.startsWith("alpha-debt-")==true && command.value.expense.kind==FinanceEntryKind.EXPENSE)))
        else require(command.value.expense.provenanceLabel == "beta-local-synthetic-dev" && command.value.expense.kind==FinanceEntryKind.EXPENSE)
        require(contract.operationId == command.operation &&
            contract.capabilityId == (if (command.operation == FinanceOperations.DEBT_PAYMENT_RECORD) FinanceOperations.CAPABILITY_ID else CapabilityId("N-027")) &&
            contract.canonicalExecutor == FinanceOperations.EXECUTOR_ID && contract.executionProfile == ExecutionProfile.REALITY_MUTATION &&
            contract.exposure == ContractExposure.BINDABLE)
    }
    internal fun requireFile(file: Path, actualGate: Any?) {
        check(actualGate === gate && physical.requireRealityFile(gate,generation,sequence) == file)
    }
    internal fun checkLive() { current(); physical.requireRealityFile(gate,generation,sequence) }
    internal fun checkPlan(plan: PreparedPlanView) {
        checkLive(); check(writable)
        val node=plan.applyPlan.nodesInTopologicalOrder().single()
        val op=node.preparedOperation
        check(node.dependsOn.isEmpty() && op.dependencyStamps == DependencyStampSet.empty() && op.contract == contract &&
            op.payload.formatId == command.payload.formatId && op.payload.copyBytes().contentEquals(command.payload.copyBytes()))
    }
    internal fun before(image: BetaCommitmentImage): Boolean {
        if (image.ledger.revision != expectedRevision) return false
        before?.let { return it == image }
        val after = image.paymentChanged(command.value, isAlphaManual) ?: return false
        if(runCatching{after.creditRows?.verify(after)}.isFailure)return false
        if (writable) { before=image; expected=after }
        return true
    }
    internal fun after(image: BetaCommitmentImage) { check(image == checkNotNull(expected)) }
    internal fun effect(image: BetaCommitmentImage) = image.ledger.revision >= expectedRevision+1L && image.provesPayment(command.value, isAlphaManual)
    internal fun commit(receipt: ExecutionReceipt,digest: String,action: () -> Unit) {
        checkLive(); checkNotNull(witness)(receipt,digest)
        var done=false
        checkNotNull(fence).commitWhileCurrent { check(!done); checkLive(); action(); done=true }
        check(done)
    }
    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}


private fun FinanceCommitmentPayment.entrySnapshot() = expense.let {
    FinanceEntrySnapshot(it.entryId,it.accountId,it.amountMinor,it.kind,currency,it.concept,it.category,
        it.effectiveAtEpochMillis,it.recordedAtEpochMillis,it.provenanceLabel)
}

private fun BetaCommitmentImage.paid(payment: FinanceCommitmentPayment): Long {
    val item=checkNotNull(rows.items[payment.planItemId.value])
    check(item.state=="PLANNED" && item.currency==payment.currency.value && item.debt==payment.debtId?.value &&
        (item.debt==null || rows.debts[item.debt]?.currency==item.currency) && item.direction==payment.expense.kind)
    val links=rows.payments.filter { it.item==item.id }
    check(links.map { it.entry }.distinct().size==links.size)
    val total=links.fold(0L) { sum,link ->
        val entry=ledger.entries.single { it.entryId.value==link.entry }
        check(link.amount>0 && entry.kind==item.direction && entry.currency==payment.currency &&
            entry.amountMinor==link.amount)
        Math.addExact(sum,link.amount)
    }
    check(total<=item.amount)
    return total
}
private fun BetaCommitmentImage.requireAlphaPaymentLink(payment: FinanceCommitmentPayment) {
    val item=checkNotNull(rows.items[payment.planItemId.value])
    val id=payment.planItemId.value
    check(item.title!=null && (id.startsWith("alpha-plan-") ||
        (id.startsWith("schedule-item-") && item.schedule?.startsWith("alpha-schedule-")==true)))
    val debt=payment.debtId?.value
    check(item.debt==debt && (debt==null || (debt.startsWith("alpha-debt-") &&
        rows.debts[debt]?.currency=="ARS" && item.direction==FinanceEntryKind.EXPENSE)))
}
internal fun BetaCommitmentImage.paymentChanged(payment: FinanceCommitmentPayment, alpha: Boolean = false): BetaCommitmentImage? = runCatching {
    val expense=payment.expense
    val account=ledger.accounts.single { it.accountId==expense.accountId }
    check(account.currency==payment.currency && (alpha || (account.nature==FinanceAccountNature.CASH && account.openingBalanceMinor==0L)))
    if (alpha) requireAlphaPaymentLink(payment)
    if(expense.kind==FinanceEntryKind.EXPENSE) check(ledger.ledgerMinor(account.accountId)>=expense.amountMinor)
    else { check(alpha);Math.addExact(ledger.ledgerMinor(account.accountId),expense.amountMinor) }
    val total=paid(payment)
    val item=checkNotNull(rows.items[payment.planItemId.value])
    if(alpha)check(item.title!=null)
    check(total==payment.expectedPreviouslyPaidMinor && expense.amountMinor<=item.amount-total)
    check(ledger.entries.none { it.entryId==expense.entryId } && rows.payments.none { it.entry==expense.entryId.value })
    val entry=payment.entrySnapshot()
    val entries=(ledger.entries+entry).sortedWith(compareBy({it.effectiveAtEpochMillis},{it.recordedAtEpochMillis},{it.entryId.value}))
    val payments=(rows.payments+BetaPaymentRow(item.id,expense.entryId.value,expense.amountMinor)).sortedWith(compareBy({it.item},{it.entry}))
    copy(ledger=ledger.copy(revision=Math.incrementExact(ledger.revision),entries=entries),rows=rows.copy(payments=payments))
}.getOrNull()
internal fun BetaCommitmentImage.provesPayment(payment: FinanceCommitmentPayment, alpha: Boolean = false): Boolean = runCatching {
    val entry=payment.entrySnapshot()
    val total=paid(payment)
    if(alpha) requireAlphaPaymentLink(payment)
    else check(entry.kind==FinanceEntryKind.EXPENSE)
    val account=ledger.accounts.single { it.accountId==entry.accountId }
    account.currency==payment.currency && (alpha || (account.nature==FinanceAccountNature.CASH && account.openingBalanceMinor==0L)) &&
        total>=Math.addExact(payment.expectedPreviouslyPaidMinor,entry.amountMinor) &&
        ledger.entries.singleOrNull { it.entryId==entry.entryId }==entry &&
        rows.payments.singleOrNull { it.entry==entry.entryId.value }==BetaPaymentRow(payment.planItemId.value,entry.entryId.value,entry.amountMinor)
}.getOrDefault(false)
internal fun BetaCommitmentImage.describePayment(payment: FinanceCommitmentPayment, alpha: Boolean = false): String {
    check(paymentChanged(payment, alpha)!=null)
    val item=checkNotNull(rows.items[payment.planItemId.value])
    val account=ledger.accounts.single { it.accountId==payment.expense.accountId }
    fun money(n:Long)="ARS "+n/100L+"."+(n%100L).toString().padStart(2,'0')
    return (if(alpha && item.direction==FinanceEntryKind.INCOME) "Registrar cobro local: " else if(alpha) "Registrar pago local: " else "Registrar pago sintético DEV: ")+money(payment.expense.amountMinor)+" · "+account.displayName.value+
        " · cuota "+(item.title ?: item.id)+" · "+item.due+" · período "+item.period+" · deuda "+(item.debt?:"sin deuda")+
        " · pagado antes "+money(payment.expectedPreviouslyPaidMinor)+" · restante después "+
        money(item.amount-payment.expectedPreviouslyPaidMinor-payment.expense.amountMinor)+". Sin dinero real ni pago externo."
}
