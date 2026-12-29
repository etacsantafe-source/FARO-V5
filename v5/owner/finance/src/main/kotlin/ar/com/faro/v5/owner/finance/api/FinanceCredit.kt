package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.*
import java.io.*
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** Local declarations only. Amounts are final ARS minor units, no external credit transaction. */
data class FinanceCreditCommand(
    val operation: OperationId, val eventId: String, val expectedRevision: Long,
    val recordedAt: Long, val lineId: String, val title: String, val amountMinor: Long,
    val creditor: String? = null, val category: String? = null,
    val installments: Int? = null, val firstDue: LocalDate? = null,
) {
    private fun id(value: String, prefix: String): Boolean = runCatching {
        value.startsWith(prefix) && UUID.fromString(value.removePrefix(prefix)).toString()==value.removePrefix(prefix)
    }.getOrDefault(false)
    private fun label(value: String) = value.length in 1..160 && value==value.trim() &&
        value.none{it.isISOControl()} && Charsets.UTF_8.newEncoder().canEncode(value)
    init {
        require(operation in FinanceOperations.CREDIT_MUTATIONS)
        require(id(eventId,"alpha-credit-event-") && id(lineId,"alpha-credit-line-"))
        require(expectedRevision in 0L until Long.MAX_VALUE && recordedAt>0 && amountMinor>0 && label(title))
        when(operation) {
            FinanceOperations.CREDIT_LINE_CREATE -> require(creditor!=null && label(creditor) && category==null && installments==null && firstDue==null)
            FinanceOperations.FINANCED_PURCHASE_RECORD -> {
                require(creditor==null && category!=null && label(category) && installments!=null && installments in 2..120 &&
                    amountMinor>=installments && firstDue!=null && firstDue.year in 1..9999 &&
                    firstDue.plusMonths(installments.toLong()-1).year<=9999)
            }
            else -> error("Unknown credit operation")
        }
    }
    val currency get() = FinanceCurrencyCode.of("ARS")
    val purchaseId get() = "alpha-credit-purchase-"+eventId.removePrefix("alpha-credit-event-")
    val debtId get() = FinanceCommitmentId("alpha-debt-"+eventId.removePrefix("alpha-credit-event-"))
    fun debt(lender:String) = FinanceCommitmentCreate.Debt(debtId,title,lender,currency,amountMinor,recordedAt)
    fun items():List<FinanceCommitmentCreate.PlanItem> {
        val count=checkNotNull(installments);val date=checkNotNull(firstDue)
        return (1..count).map { n ->
            val due=date.plusMonths(n.toLong()-1)
            val base=amountMinor/count
            val amount=if(n==count) Math.addExact(base,amountMinor%count) else base
            FinanceCommitmentCreate.PlanItem(FinanceCommitmentId("alpha-plan-"+eventId.removePrefix("alpha-credit-event-")+"-"+n),
                null,debtId,YearMonth.from(due),n,due,currency,amount,recordedAt,title,FinanceEntryKind.EXPENSE)
        }
    }
    val payload get()=FinanceCreditPayload.payload(this)
}
data class FinanceCreditLine(val id:String,val title:String,val creditor:String,val limitMinor:Long,
    val usedMinor:Long,val availableMinor:Long)
data class FinanceFinancedPurchase(val id:String,val lineId:String,val debtId:String,val title:String,
    val category:String,val principalMinor:Long,val paidMinor:Long,val outstandingMinor:Long)
data class FinanceCreditObservation(val revision:Long,val lines:List<FinanceCreditLine>,val purchases:List<FinanceFinancedPurchase>)

object FinanceCreditPayload {
    private fun bytes(c:FinanceCreditCommand)=ByteArrayOutputStream().use{b->
        DataOutputStream(b).use { d->
            d.writeUTF(c.eventId);d.writeLong(c.expectedRevision);d.writeLong(c.recordedAt);d.writeUTF(c.lineId)
            d.writeUTF(c.title);d.writeLong(c.amountMinor)
            d.writeBoolean(c.creditor!=null);c.creditor?.let(d::writeUTF)
            d.writeBoolean(c.category!=null);c.category?.let(d::writeUTF)
            d.writeBoolean(c.installments!=null);c.installments?.let(d::writeInt)
            d.writeBoolean(c.firstDue!=null);c.firstDue?.let{d.writeUTF(it.toString())}
        };b.toByteArray()
    }
    fun payload(c:FinanceCreditCommand)=CanonicalPayload.fromEncoded(c.operation.value+".v1",bytes(c))
    fun decode(op:OperationId,p:CanonicalPayload):FinanceCreditCommand?=runCatching{
        require(op in FinanceOperations.CREDIT_MUTATIONS && p.formatId==op.value+".v1")
        val raw=p.copyBytes();require(raw.size in 1..8192)
        DataInputStream(ByteArrayInputStream(raw)).use{d->
            FinanceCreditCommand(op,d.readUTF(),d.readLong(),d.readLong(),d.readUTF(),d.readUTF(),d.readLong(),
                if(d.readBoolean())d.readUTF() else null,if(d.readBoolean())d.readUTF() else null,
                if(d.readBoolean())d.readInt() else null,if(d.readBoolean())LocalDate.parse(d.readUTF()) else null
            ).also{require(d.read()==-1 && bytes(it).contentEquals(raw))}
        }
    }.getOrNull()
}
fun interface FinanceCreditWritePort { fun change(command:FinanceCreditCommand,scope:RealityTransactionScope) }
class FinanceCreditBinding(private val operation:OperationId,private val writer:FinanceCreditWritePort):OperationBindingPort {
    init { require(operation in FinanceOperations.CREDIT_MUTATIONS) }
    override val descriptor=OperationBindingDescriptor(operation,FinanceOperations.EXECUTOR_ID,ExecutionProfile.REALITY_MUTATION)
    override fun execute(preparedOperation:PreparedOperation,transactionScope:RealityTransactionScope):OperationBindingExecutionResult {
        val c=preparedOperation.contract
        if(c.operationId!=operation || c.canonicalExecutor!=descriptor.canonicalExecutor || c.executionProfile!=descriptor.executionProfile)
            return OperationBindingExecutionResult.Rejected("finance_credit_contract_mismatch")
        val command=FinanceCreditPayload.decode(operation,preparedOperation.payload)
            ?:return OperationBindingExecutionResult.Rejected("finance_credit_payload_invalid")
        writer.change(command,transactionScope)
        return OperationBindingExecutionResult.Completed
    }
}
