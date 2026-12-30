package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path
import java.time.YearMonth

/** Only declaration and lifecycle. No payment or generic owner mutation. */
sealed interface BetaFinanceCommitmentCommand {
    val operation: OperationId
    val payload: CanonicalPayload
    val recordedAt: Long
    data class Create(val value: FinanceCommitmentCreate) : BetaFinanceCommitmentCommand {
        init { require(value.currency == FinanceCurrencyCode.of("ARS")) }
        override val operation get() = when (value) {
            is FinanceCommitmentCreate.Debt -> FinanceOperations.DEBT_CREATE
            is FinanceCommitmentCreate.Schedule -> FinanceOperations.SCHEDULE_CREATE
            is FinanceCommitmentCreate.PlanItem -> FinanceOperations.PLAN_ITEM_CREATE
        }
        override val payload get() = FinanceCommitmentCreatePayload.payload(value)
        override val recordedAt get() = value.recordedAtEpochMillis
    }
    data class Lifecycle(val value: FinanceCommitmentLifecycle) : BetaFinanceCommitmentCommand {
        init { require(value !is FinanceCommitmentLifecycle.Edit || value.replacement.currency == FinanceCurrencyCode.of("ARS")) }
        override val operation get() = FinanceCommitmentLifecyclePayload.operation(value)
        override val payload get() = FinanceCommitmentLifecyclePayload.payload(value)
        override val recordedAt get() = value.recordedAtEpochMillis
    }
}

/** Actual physical admission; null fence and witness are strictly receipt-only. */
class Sql16DevFinanceCommitmentAdmission(
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String,
    private val sequence: Long,
    private val contract: OperationContractDescriptor,
    internal val command: BetaFinanceCommitmentCommand,
    internal val expectedRevision: Long,
    private val current: () -> Unit,
    private val onQuarantine: (Throwable) -> Unit,
    private val fence: ProductChatCommitFence?,
    private val witness: ((ExecutionReceipt, String) -> Unit)?,
) {
    internal val writable get() = fence != null
    internal val isAlphaManual get()=physical.isAlphaFinance
    private var expected: BetaCommitmentImage? = null
    private var before: BetaCommitmentImage? = null
    init {
        require(sequence == 1L && expectedRevision in 0L until Long.MAX_VALUE && (fence != null) == (witness != null))
        require(contract.operationId == command.operation &&
            contract.capabilityId == (if (command.operation == FinanceOperations.DEBT_CREATE) FinanceOperations.CAPABILITY_ID else CapabilityId("N-027")) &&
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
    private fun allowedAlpha(image: BetaCommitmentImage): Boolean {
        if (!physical.isAlphaFinance) return when(val c=command) {
            is BetaFinanceCommitmentCommand.Create -> when(val v=c.value) {
                is FinanceCommitmentCreate.Debt -> true
                is FinanceCommitmentCreate.Schedule -> v.title==null && v.direction==FinanceEntryKind.EXPENSE
                is FinanceCommitmentCreate.PlanItem -> v.title==null && v.direction==FinanceEntryKind.EXPENSE
            }
            is BetaFinanceCommitmentCommand.Lifecycle -> when(val v=c.value) {
                is FinanceCommitmentLifecycle.Edit -> v.replacement.title==null && v.replacement.direction==FinanceEntryKind.EXPENSE
                else -> true
            }
        }
        fun ownDebt(id: String?) = id == null || (id.startsWith("alpha-debt-") && image.rows.debts[id]?.currency == "ARS" && image.creditRows?.purchases?.values?.none{it.debt==id} != false)
        fun ownLink(id: String?, direction: FinanceEntryKind) = ownDebt(id) && (id == null || direction == FinanceEntryKind.EXPENSE)
        fun ownSchedule(id: FinanceCommitmentId) = id.value.startsWith("alpha-schedule-") &&
            image.rows.schedules[id.value]?.let { ownLink(it.debt,it.direction) && it.currency == "ARS" && it.title!=null } == true
        fun ownItem(id: FinanceCommitmentId) = image.rows.items[id.value]?.let {
            ownLink(it.debt,it.direction) && it.currency == "ARS" && it.title!=null &&
                (id.value.startsWith("alpha-plan-") || (it.schedule?.startsWith("alpha-schedule-") == true && id.value.startsWith("schedule-item-")))
        } == true
        return when (val c = command) {
            is BetaFinanceCommitmentCommand.Create -> when (val v = c.value) {
                is FinanceCommitmentCreate.Debt -> v.id.value.startsWith("alpha-debt-")
                is FinanceCommitmentCreate.Schedule -> ownLink(v.debtId?.value,v.direction) && v.title!=null && v.id.value.startsWith("alpha-schedule-")
                is FinanceCommitmentCreate.PlanItem -> ownLink(v.debtId?.value,v.direction) && v.title!=null &&
                    (v.manualId?.value?.startsWith("alpha-plan-") == true || v.schedule?.let {
                        ownSchedule(it.id) && image.rows.schedules[it.id.value]?.debt==v.debtId?.value
                    } == true)
            }
            is BetaFinanceCommitmentCommand.Lifecycle -> when (val v = c.value) {
                is FinanceCommitmentLifecycle.Edit -> ownSchedule(v.id) && ownLink(v.replacement.debtId?.value,v.replacement.direction) &&
                    v.replacement.title!=null && image.rows.schedules[v.id.value]?.debt==v.replacement.debtId?.value &&
                    image.rows.schedules[v.id.value]?.direction==v.replacement.direction
                is FinanceCommitmentLifecycle.SetActive -> ownSchedule(v.id)
                is FinanceCommitmentLifecycle.Retire -> ownSchedule(v.id)
                is FinanceCommitmentLifecycle.Cancel -> ownItem(v.id)
            }
        }
    }
    internal fun before(image: BetaCommitmentImage): Boolean {
        if (image.ledger.revision != expectedRevision || !allowedAlpha(image)) return false
        before?.let { return it == image }
        val after = image.changed(command) ?: return false
        if (writable) { before=image; expected=after }
        return true
    }
    internal fun after(image: BetaCommitmentImage) { check(image == checkNotNull(expected)) }
    internal fun effect(image: BetaCommitmentImage) = allowedAlpha(image) && image.ledger.revision >= expectedRevision+1L && image.proves(command)
    internal fun commit(receipt: ExecutionReceipt,digest: String,action: () -> Unit) {
        checkLive(); checkNotNull(witness)(receipt,digest)
        var done=false
        checkNotNull(fence).commitWhileCurrent { check(!done); checkLive(); action(); done=true }
        check(done)
    }
    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}

internal data class BetaDebtRow(val id: String,val title: String,val creditor: String,val currency: String,
    val principal: Long,val revision: Long,val created: Long,val updated: Long)
internal data class BetaScheduleRow(val id: String,val debt: String?,val currency: String,val installment: Long,
    val period: String,val total: Long?,val recurrence: String,val version: Long,val active: Long,val updated: Long,
    val title:String?=null,val direction:FinanceEntryKind=FinanceEntryKind.EXPENSE)
internal data class BetaPlanItemRow(val id: String,val schedule: String?,val scheduleVersion: Long?,val debt: String?,
    val period: String,val ordinal: Long,val due: String,val currency: String,val amount: Long,val state: String,val updated: Long,
    val title:String?=null,val direction:FinanceEntryKind=FinanceEntryKind.EXPENSE)
internal data class BetaPaymentRow(val item: String,val entry: String,val amount: Long)
internal data class BetaCommitmentRows(val debts: Map<String,BetaDebtRow>,val schedules: Map<String,BetaScheduleRow>,
    val items: Map<String,BetaPlanItemRow>,val payments: List<BetaPaymentRow>)
internal data class BetaCommitmentImage(val ledger: FinanceSnapshot,val rows: BetaCommitmentRows,
    val budgets: List<BetaBudgetRow>,val transfers: List<BetaTransferLink>,val creditRows:CreditRows?=null,val fxRows:List<FxRow> = emptyList()) {
    private fun debt(c: FinanceCommitmentCreate.Debt) = BetaDebtRow(c.id.value,c.title,c.creditor,c.currency.value,
        c.principalMinor,0,c.recordedAtEpochMillis,c.recordedAtEpochMillis)
    private fun schedule(c: FinanceCommitmentCreate.Schedule,version: Long,active: Long) = BetaScheduleRow(c.id.value,
        c.debtId?.value,c.currency.value,c.installmentMinor,c.startPeriod.toString(),c.totalCount?.toLong(),
        c.recurrence.name,version,active,c.recordedAtEpochMillis,c.title,c.direction)
    private fun item(c: FinanceCommitmentCreate.PlanItem) = BetaPlanItemRow(c.id.value,c.schedule?.id?.value,
        c.schedule?.version,c.debtId?.value,c.period.toString(),c.ordinal.toLong(),c.dueDate.toString(),
        c.currency.value,c.expectedMinor,"PLANNED",c.recordedAtEpochMillis,c.title,c.direction)
    private fun debtExists(id: FinanceCommitmentId?,currency: String) =
        id == null || rows.debts[id.value]?.currency == currency
    private fun scheduleAllows(c: FinanceCommitmentCreate.PlanItem): Boolean {
        val reference=c.schedule ?: return true
        val row=rows.schedules[reference.id.value] ?: return false
        return row.currency==c.currency.value && row.version==reference.version && row.active==1L &&
            row.version < Long.MAX_VALUE && row.debt==c.debtId?.value && row.installment==c.expectedMinor &&
            row.direction==c.direction && row.title==c.title &&
            (row.total==null || c.ordinal.toLong()<=row.total) &&
            (row.recurrence=="MONTHLY" || c.ordinal==1) &&
            YearMonth.parse(row.period).plusMonths(c.ordinal.toLong()-1L)==c.period &&
            rows.items.values.none { it.schedule==row.id && it.period==c.period.toString() && it.state=="PLANNED" }
    }
    fun changed(command: BetaFinanceCommitmentCommand): BetaCommitmentImage? = runCatching {
        val next=when(command) {
            is BetaFinanceCommitmentCommand.Create -> when(val c=command.value) {
                is FinanceCommitmentCreate.Debt -> {
                    check(c.id.value !in rows.debts); rows.copy(debts=rows.debts+(c.id.value to debt(c)))
                }
                is FinanceCommitmentCreate.Schedule -> {
                    check(c.id.value !in rows.schedules && debtExists(c.debtId,c.currency.value))
                    rows.copy(schedules=rows.schedules+(c.id.value to schedule(c,1L,1L)))
                }
                is FinanceCommitmentCreate.PlanItem -> {
                    check(c.id.value !in rows.items && debtExists(c.debtId,c.currency.value) && scheduleAllows(c))
                    rows.copy(items=rows.items+(c.id.value to item(c)))
                }
            }
            is BetaFinanceCommitmentCommand.Lifecycle -> when(val c=command.value) {
                is FinanceCommitmentLifecycle.Edit -> {
                    val old=checkNotNull(rows.schedules[c.id.value])
                    check(old.currency=="ARS" && old.version==c.expectedVersion && old.version<Long.MAX_VALUE-1 &&
                        old.updated<=c.recordedAtEpochMillis && debtExists(c.replacement.debtId,old.currency) && old.direction==c.replacement.direction)
                    rows.copy(schedules=rows.schedules+(old.id to schedule(c.replacement,old.version+1L,old.active)))
                }
                is FinanceCommitmentLifecycle.SetActive -> {
                    val old=checkNotNull(rows.schedules[c.id.value]); val active=if(c.active)1L else 0L
                    check(old.currency=="ARS" && old.version==c.expectedVersion && old.version<Long.MAX_VALUE-1 &&
                        old.updated<=c.recordedAtEpochMillis && old.active!=active)
                    rows.copy(schedules=rows.schedules+(old.id to old.copy(version=old.version+1L,active=active,updated=c.recordedAtEpochMillis)))
                }
                is FinanceCommitmentLifecycle.Retire -> {
                    val old=checkNotNull(rows.schedules[c.id.value])
                    check(old.currency=="ARS" && old.version==c.expectedVersion && old.version<Long.MAX_VALUE &&
                        old.updated<=c.recordedAtEpochMillis && rows.items.values.none { it.schedule==old.id })
                    rows.copy(schedules=rows.schedules+(old.id to old.copy(version=Long.MAX_VALUE,active=0L,updated=c.recordedAtEpochMillis)))
                }
                is FinanceCommitmentLifecycle.Cancel -> {
                    val old=checkNotNull(rows.items[c.id.value])
                    check(old.currency=="ARS" && old.state=="PLANNED" && old.updated<=c.recordedAtEpochMillis &&
                        rows.payments.none { it.item==old.id })
                    rows.copy(items=rows.items+(old.id to old.copy(state="CANCELLED",updated=c.recordedAtEpochMillis)))
                }
            }
        }
        copy(ledger=ledger.copy(revision=Math.incrementExact(ledger.revision)),rows=next)
    }.getOrNull()
    fun describe(command: BetaFinanceCommitmentCommand): String {
        fun money(minor:Long)="ARS " + (minor/100L) + "." + (minor%100L).toString().padStart(2,'0')
        fun scheduleText(s:BetaScheduleRow)=(s.title ?: s.id)+" · "+s.direction.name+" · "+money(s.installment)+" · "+s.period+" · "+s.recurrence+
            " · cuotas "+(s.total?.toString()?:"sin fin")+" · deuda "+(s.debt?:"sin deuda")+" · versión "+s.version
        val detail=when(command) {
            is BetaFinanceCommitmentCommand.Create -> when(val c=command.value) {
                is FinanceCommitmentCreate.Debt -> "Declarar deuda "+c.title+" · "+c.creditor+" · "+money(c.principalMinor)+" · "+c.id.value
                is FinanceCommitmentCreate.Schedule -> "Crear calendario "+scheduleText(schedule(c,1L,1L))
                is FinanceCommitmentCreate.PlanItem -> "Crear cuota "+(c.title ?: c.id.value)+" · "+c.direction.name+" · "+c.dueDate+" · "+money(c.expectedMinor)+
                    " · período "+c.period+" · ordinal "+c.ordinal+" · deuda "+(c.debtId?.value?:"sin deuda")+
                    " · calendario "+(c.schedule?.let { it.id.value+" v"+it.version }?:"manual")
            }
            is BetaFinanceCommitmentCommand.Lifecycle -> when(val c=command.value) {
                is FinanceCommitmentLifecycle.Edit -> "Modificar calendario: "+scheduleText(checkNotNull(rows.schedules[c.id.value]))+
                    " → "+scheduleText(schedule(c.replacement,c.expectedVersion+1L,checkNotNull(rows.schedules[c.id.value]).active))
                is FinanceCommitmentLifecycle.SetActive -> (if(c.active)"Reactivar " else "Pausar ")+scheduleText(checkNotNull(rows.schedules[c.id.value]))
                is FinanceCommitmentLifecycle.Retire -> "Retirar calendario "+scheduleText(checkNotNull(rows.schedules[c.id.value]))
                is FinanceCommitmentLifecycle.Cancel -> checkNotNull(rows.items[c.id.value]).let { "Cancelar cuota "+(it.title ?: it.id)+" · "+it.direction.name+" · "+it.due+" · "+money(it.amount)+" · "+it.period+" · deuda "+(it.debt?:"sin deuda") }
            }
        }
        return "$detail. Sin movimiento de dinero."
    }

    /** A later conflicting edit invalidates the exact receipt proof; never replay. */
    fun proves(command: BetaFinanceCommitmentCommand): Boolean = when(command) {
        is BetaFinanceCommitmentCommand.Create -> when(val c=command.value) {
            is FinanceCommitmentCreate.Debt -> rows.debts[c.id.value]==debt(c)
            is FinanceCommitmentCreate.Schedule -> rows.schedules[c.id.value]==schedule(c,1L,1L)
            is FinanceCommitmentCreate.PlanItem -> rows.items[c.id.value]==item(c)
        }
        is BetaFinanceCommitmentCommand.Lifecycle -> when(val c=command.value) {
            is FinanceCommitmentLifecycle.Edit -> rows.schedules[c.id.value]?.let { it==schedule(c.replacement,c.expectedVersion+1L,it.active) }==true
            is FinanceCommitmentLifecycle.SetActive -> rows.schedules[c.id.value]?.let {
                it.currency=="ARS" && it.version==c.expectedVersion+1L && it.active==(if(c.active)1L else 0L)
            }==true && rows.schedules[c.id.value]?.updated==c.recordedAtEpochMillis
            is FinanceCommitmentLifecycle.Retire -> rows.schedules[c.id.value]?.let {
                it.currency=="ARS" && it.version==Long.MAX_VALUE && it.active==0L && it.updated==c.recordedAtEpochMillis
            }==true
            is FinanceCommitmentLifecycle.Cancel -> rows.items[c.id.value]?.let {
                it.currency=="ARS" && it.state=="CANCELLED" && it.updated==c.recordedAtEpochMillis
            }==true && rows.payments.none { it.item==c.id.value }
        }
    }
}
