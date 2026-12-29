package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.finance.api.*
import java.nio.file.Path

/** Exact Alpha-only mutation profile, receipt-only when the commit fence is absent. */
class Sql16DevFinanceProtectionAdmission(
    private val physical:FileDevRootLease.BetaRealityWitness,
    private val gate:SingleProcessMaterialWriteGate,
    internal val generation:String, internal val sequence:Long,
    private val contract:OperationContractDescriptor, internal val command:FinanceProtectionCommand,
    private val current:()->Unit, private val onQuarantine:(Throwable)->Unit,
    private val fence:ProductChatCommitFence?,private val witness:((ExecutionReceipt,String)->Unit)?,
) {
    internal val writable get()=fence!=null
    private var beforeImage:ProtectionImage?=null
    private var afterImage:ProtectionImage?=null
    init {
        require(physical.isAlphaFinance && sequence==1L && (fence!=null)==(witness!=null))
        val capability=if(command.operation in setOf(FinanceOperations.SAVINGS_FLOOR_SET,FinanceOperations.SAVINGS_FLOOR_CLEAR))CapabilityId("N-029") else FinanceOperations.CAPABILITY_ID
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
    internal fun before(image:ProtectionImage,basic:Long?):Boolean {
        beforeImage?.let { if(it!=image)return false }
        val after=image.changed(command,basic)?:return false
        if(writable){beforeImage=image;afterImage=after}
        return true
    }
    internal fun after(image:ProtectionImage){check(image==checkNotNull(afterImage))}
    internal fun expectedRows():ProtectionRows=checkNotNull(afterImage).rows
    internal fun effect(image:ProtectionImage)=image.proves(command)
    internal fun commit(receipt:ExecutionReceipt,digest:String,action:()->Unit){
        checkLive();checkNotNull(witness)(receipt,digest)
        var done=false
        checkNotNull(fence).commitWhileCurrent{check(!done);checkLive();action();done=true};check(done)
    }
    internal fun quarantine(failure:Throwable)=onQuarantine(failure)
}
