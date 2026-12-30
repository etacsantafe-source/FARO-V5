package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Exact Alpha-only mutation profile, receipt-only when the commit fence is absent. */
class Sql16DevFinanceFxAdmission(
    private val physical:FileDevRootLease.BetaRealityWitness,
    private val gate:SingleProcessMaterialWriteGate,
    internal val generation:String, internal val sequence:Long,
    private val contract:OperationContractDescriptor, internal val command:FinanceFxCommand,
    private val current:()->Unit, private val onQuarantine:(Throwable)->Unit,
    private val fence:ProductChatCommitFence?,private val witness:((ExecutionReceipt,String)->Unit)?,
) {
    internal val writable get()=fence!=null
    private var beforeImage:FxImage?=null
    private var afterImage:FxImage?=null
    init {
        require(physical.isAlphaFinance && sequence==1L && (fence!=null)==(witness!=null))
        val capability=CapabilityId("N-026")
        require(contract.operationId==command.operation && contract.capabilityId==capability &&
            contract.canonicalExecutor==FinanceOperations.EXECUTOR_ID && contract.executionProfile==ExecutionProfile.REALITY_MUTATION && contract.exposure==ContractExposure.BINDABLE)
    }
    internal fun requireFile(file:Path,actualGate:Any?) { check(actualGate===gate && physical.requireRealityFile(gate,generation,sequence)==file) }
    internal fun checkLive(){current();physical.requireRealityFile(gate,generation,sequence)}
    internal fun checkPlan(plan:PreparedPlanView){
        checkLive();check(writable)
        val node=plan.applyPlan.nodesInTopologicalOrder().single();val op=node.preparedOperation
        check(node.dependsOn.isEmpty() && op.dependencyStamps==DependencyStampSet.empty() && op.contract==contract &&
            op.payload.formatId==command.payload.formatId && op.payload.copyBytes().contentEquals(command.payload.copyBytes()))
    }
    internal fun before(image:FxImage):Boolean {
        beforeImage?.let { if(it!=image)return false }
        val after=image.changed(command)?:return false
        if(writable){beforeImage=image;afterImage=after}
        return true
    }
    internal fun after(image:FxImage){check(image==checkNotNull(afterImage))}
    internal fun effect(image:FxImage)=image.proves(command)
    internal fun commit(receipt:ExecutionReceipt,digest:String,action:()->Unit){
        checkLive();checkNotNull(witness)(receipt,digest)
        var done=false
        checkNotNull(fence).commitWhileCurrent{check(!done);checkLive();action();done=true};check(done)
    }
    internal fun quarantine(failure:Throwable)=onQuarantine(failure)
}

internal data class FxImage(val protection:ProtectionImage) {
    val finance get()=protection.finance
    fun changed(c:FinanceFxCommand):FxImage?=runCatching {
        val l=finance.ledger;check(l.revision==c.expectedRevision && c.recordedAt<=System.currentTimeMillis())
        check(l.accounts.singleOrNull{it.accountId==c.from}?.currency==c.fromCurrency &&
            l.accounts.singleOrNull{it.accountId==c.to}?.currency==c.toCurrency)
        check(l.ledgerMinor(c.from)>=c.debit);Math.subtractExact(l.ledgerMinor(c.from),c.debit);Math.addExact(l.ledgerMinor(c.to),c.credit)
        val legs=FinanceEntryKind.entries.map(c::snapshot)
        check(l.entries.none{e->legs.any{it.entryId==e.entryId}} && finance.fxRows.none{it.id==c.id} && finance.fxRows.size<2500)
        val expectedLedger=l.copy(revision=Math.addExact(l.revision,2),entries=(l.entries+legs).sortedWith(compareBy<FinanceEntrySnapshot>{it.effectiveAtEpochMillis}.thenBy{it.recordedAtEpochMillis}.thenBy{it.entryId.value}))
        copy(protection=protection.copy(finance=finance.copy(ledger=expectedLedger,fxRows=(finance.fxRows+FxRow.of(c)).sortedBy{it.revision})))
    }.getOrNull()
    fun proves(c:FinanceFxCommand)=finance.fxRows.singleOrNull{it.id==c.id}==FxRow.of(c) &&
        finance.ledger.revision>=Math.addExact(c.expectedRevision,2)
}
