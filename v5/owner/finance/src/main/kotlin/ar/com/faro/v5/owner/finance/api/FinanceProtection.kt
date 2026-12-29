package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.*
import java.io.*
import java.util.UUID

/** Only independent local earmarks, not plan items or budget limits. */
data class FinanceProtectionCommand(
    val operation: OperationId, val eventId: String, val expectedRevision: Long,
    val recordedAt: Long, val currency: FinanceCurrencyCode,
    val reservationId: String? = null, val label: String? = null,
    val amountMinor: Long? = null, val expense: FinanceEntryRecord? = null,
) {
    init {
        require(operation in FinanceOperations.PROTECTION_MUTATIONS)
        require(validId(eventId,"alpha-protection-"))
        require(expectedRevision in 0L until Long.MAX_VALUE && recordedAt > 0 && currency.value == "ARS")
        require(reservationId == null || validId(reservationId,"alpha-reservation-"))
        when(operation) {
            FinanceOperations.SAVINGS_FLOOR_SET -> require(reservationId==null && label==null && expense==null && amountMinor!=null && amountMinor>=0)
            FinanceOperations.SAVINGS_FLOOR_CLEAR -> require(reservationId==null && label==null && expense==null && amountMinor==null)
            FinanceOperations.RESERVATION_CREATE -> require(reservationId!=null && label!=null && label==label.trim() && label.length in 1..160 && label.none{it.isISOControl()} && Charsets.UTF_8.newEncoder().canEncode(label) && amountMinor!=null && amountMinor>0 && expense==null)
            FinanceOperations.RESERVATION_RELEASE -> require(reservationId!=null && label==null && amountMinor==null && expense==null)
            FinanceOperations.RESERVATION_APPLY -> require(reservationId!=null && label==null && amountMinor==null && expense!=null &&
                expense.kind==FinanceEntryKind.EXPENSE && expense.entryId.value.startsWith("alpha-entry-") &&
                expense.provenanceLabel=="alpha-local-manual" && expense.recordedAtEpochMillis==recordedAt && expense.effectiveAtEpochMillis in 0L..recordedAt)
            else -> error("Unknown protection mutation")
        }
    }
    private fun validId(id:String,prefix:String):Boolean=runCatching{
        id.startsWith(prefix) && UUID.fromString(id.removePrefix(prefix)).toString()==id.removePrefix(prefix)
    }.getOrDefault(false)
    val payload get() = FinanceProtectionPayload.payload(this)
}

data class FinanceReservation(val id:String,val label:String,val currency:FinanceCurrencyCode,
    val originalMinor:Long,val remainingMinor:Long,val state:String,val revision:Long)

data class FinanceProtectionObservation(val currency: FinanceCurrencyCode, val revision:Long,
    val floorMinor:Long?, val reservations:List<FinanceReservation>, val basicFreeMinor:Long?,
    val headroomMinor:Long?, val availableMinor:Long?, val shortfallMinor:Long?)

object FinanceProtectionPayload {
    private fun bytes(c: FinanceProtectionCommand):ByteArray = ByteArrayOutputStream().use { b ->
        DataOutputStream(b).use { d ->
            d.writeUTF(c.eventId); d.writeLong(c.expectedRevision); d.writeLong(c.recordedAt); d.writeUTF(c.currency.value)
            d.writeBoolean(c.reservationId!=null);c.reservationId?.let(d::writeUTF)
            d.writeBoolean(c.label!=null);c.label?.let(d::writeUTF)
            d.writeBoolean(c.amountMinor!=null);c.amountMinor?.let(d::writeLong)
            d.writeBoolean(c.expense!=null);c.expense?.let { val e=FinanceEntryRecordPayload.encodeBytes(it);d.writeInt(e.size);d.write(e) }
        }; b.toByteArray()
    }
    fun payload(c:FinanceProtectionCommand) = CanonicalPayload.fromEncoded(c.operation.value+".v1",bytes(c))
    fun decode(op:OperationId,p:CanonicalPayload):FinanceProtectionCommand? = runCatching {
        require(op in FinanceOperations.PROTECTION_MUTATIONS && p.formatId==op.value+".v1")
        val raw=p.copyBytes();require(raw.size in 1..8192)
        DataInputStream(ByteArrayInputStream(raw)).use { d ->
            val id=d.readUTF();val revision=d.readLong();val whenMs=d.readLong();val currency=FinanceCurrencyCode.of(d.readUTF())
            val reservation=if(d.readBoolean())d.readUTF() else null
            val label=if(d.readBoolean())d.readUTF() else null
            val amount=if(d.readBoolean())d.readLong() else null
            val expense=if(d.readBoolean()) {
                val size=d.readInt();require(size in 1..4096)
                checkNotNull(FinanceEntryRecordPayload.decode(CanonicalPayload.fromEncoded(FinanceEntryRecordPayload.FORMAT_ID,ByteArray(size).also{d.readFully(it)})))
            } else null
            FinanceProtectionCommand(op,id,revision,whenMs,currency,reservation,label,amount,expense).also { require(d.read()==-1 && bytes(it).contentEquals(raw)) }
        }
    }.getOrNull()
}
fun interface FinanceProtectionWritePort {
    fun change(command:FinanceProtectionCommand,scope:RealityTransactionScope)
}
class FinanceProtectionBinding(private val operation:OperationId,private val writer:FinanceProtectionWritePort):OperationBindingPort {
    init { require(operation in FinanceOperations.PROTECTION_MUTATIONS) }
    override val descriptor=OperationBindingDescriptor(operation,FinanceOperations.EXECUTOR_ID,ExecutionProfile.REALITY_MUTATION)
    override fun execute(preparedOperation:PreparedOperation,transactionScope:RealityTransactionScope):OperationBindingExecutionResult {
        val c=preparedOperation.contract
        if(c.operationId!=operation || c.canonicalExecutor!=descriptor.canonicalExecutor || c.executionProfile!=descriptor.executionProfile)
            return OperationBindingExecutionResult.Rejected("finance_protection_contract_mismatch")
        val command=FinanceProtectionPayload.decode(operation,preparedOperation.payload)
            ?:return OperationBindingExecutionResult.Rejected("finance_protection_payload_invalid")
        writer.change(command,transactionScope)
        return OperationBindingExecutionResult.Completed
    }
}
