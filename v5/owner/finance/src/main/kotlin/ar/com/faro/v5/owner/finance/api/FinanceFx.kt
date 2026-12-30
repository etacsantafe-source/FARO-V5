package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.*
import java.io.*
import java.util.UUID

/** Manually declared completed exchange; amounts are exact in their respective currencies. */
data class FinanceFxCommand(val id:String,val expectedRevision:Long,val from:FinanceAccountId,val to:FinanceAccountId,
    val fromCurrency:FinanceCurrencyCode,val toCurrency:FinanceCurrencyCode,val debit:Long,val credit:Long,
    val effectiveAt:Long,val recordedAt:Long,val concept:FinanceEntryConcept) {
    init {
        require(id.startsWith("alpha-fx-") && UUID.fromString(id.removePrefix("alpha-fx-")).toString()==id.removePrefix("alpha-fx-"))
        require(from!=to && from.value.startsWith("alpha-account-") && to.value.startsWith("alpha-account-"))
        require(setOf(fromCurrency.value,toCurrency.value)==setOf("ARS","USD"))
        require(expectedRevision in 0..Long.MAX_VALUE-2 && debit>0 && credit>0 && effectiveAt in 0..recordedAt && recordedAt>0)
    }
    val operation get()=FinanceOperations.FX_TRANSFER_RECORD
    fun entry(kind:FinanceEntryKind):FinanceEntryRecord {
        val out=kind==FinanceEntryKind.EXPENSE
        return FinanceEntryRecord(FinanceEntryId.of(id+if(out)"-debit" else "-credit"),if(out)from else to,
            if(out)debit else credit,kind,concept,FinanceEntryCategory.of("Transferencia entre monedas"),effectiveAt,recordedAt,"fx:"+id)
    }
    fun snapshot(kind:FinanceEntryKind):FinanceEntrySnapshot {
        val e=entry(kind)
        return FinanceEntrySnapshot(e.entryId,e.accountId,e.amountMinor,e.kind,if(kind==FinanceEntryKind.EXPENSE)fromCurrency else toCurrency,
            e.concept,e.category,e.effectiveAtEpochMillis,e.recordedAtEpochMillis,e.provenanceLabel)
    }
    val payload get()=FinanceFxPayload.payload(this)
}
object FinanceFxPayload {
    const val FORMAT_ID="finance.fx_transfer.record.v1"
    private fun bytes(c:FinanceFxCommand)=ByteArrayOutputStream().use{b->DataOutputStream(b).use{d->
        d.writeUTF(c.id);d.writeLong(c.expectedRevision);d.writeUTF(c.from.value);d.writeUTF(c.to.value)
        d.writeUTF(c.fromCurrency.value);d.writeUTF(c.toCurrency.value);d.writeLong(c.debit);d.writeLong(c.credit)
        d.writeLong(c.effectiveAt);d.writeLong(c.recordedAt);d.writeUTF(c.concept.value)
    };b.toByteArray()}
    fun payload(c:FinanceFxCommand)=CanonicalPayload.fromEncoded(FORMAT_ID,bytes(c))
    fun decode(p:CanonicalPayload):FinanceFxCommand?=runCatching{
        require(p.formatId==FORMAT_ID);val raw=p.copyBytes();require(raw.size in 1..8192)
        DataInputStream(ByteArrayInputStream(raw)).use{d->
            FinanceFxCommand(d.readUTF(),d.readLong(),FinanceAccountId.of(d.readUTF()),FinanceAccountId.of(d.readUTF()),
                FinanceCurrencyCode.of(d.readUTF()),FinanceCurrencyCode.of(d.readUTF()),d.readLong(),d.readLong(),d.readLong(),d.readLong(),
                FinanceEntryConcept.of(d.readUTF())).also{require(d.read()==-1 && bytes(it).contentEquals(raw))}
        }
    }.getOrNull()
}
fun interface FinanceFxWritePort { fun change(command:FinanceFxCommand,scope:RealityTransactionScope) }
class FinanceFxBinding(private val writer:FinanceFxWritePort):OperationBindingPort {
    override val descriptor=OperationBindingDescriptor(FinanceOperations.FX_TRANSFER_RECORD,FinanceOperations.EXECUTOR_ID,ExecutionProfile.REALITY_MUTATION)
    override fun execute(preparedOperation:PreparedOperation,transactionScope:RealityTransactionScope):OperationBindingExecutionResult {
        val c=preparedOperation.contract
        if(c.operationId!=FinanceOperations.FX_TRANSFER_RECORD || c.capabilityId!=CapabilityId("N-026") ||
            c.canonicalExecutor!=descriptor.canonicalExecutor || c.executionProfile!=descriptor.executionProfile)
            return OperationBindingExecutionResult.Rejected("finance_fx_contract_mismatch")
        val command=FinanceFxPayload.decode(preparedOperation.payload)?:return OperationBindingExecutionResult.Rejected("finance_fx_payload_invalid")
        writer.change(command,transactionScope)
        return OperationBindingExecutionResult.Completed
    }
}
