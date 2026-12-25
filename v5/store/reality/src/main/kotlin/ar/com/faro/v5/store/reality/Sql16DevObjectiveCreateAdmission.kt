package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.objectives.api.*
import java.nio.file.Path

/** Dedicated N030 create authority; ProductFirst is bound to a separate physical DEV root. */
class Sql16DevObjectiveCreateAdmission private constructor(
    private val form: ObjectiveReviewedEdit?,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
    private val product: Product?,
) {
    constructor(form: ObjectiveReviewedEdit, current: () -> Boolean, onQuarantine: (Throwable) -> Unit) :
        this(form, current, onQuarantine, null)

    private class Product(val physical: FileDevRootLease.W06RealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val intent: ObjectiveEditIntent?, val fence: ProductChatCommitFence?,
        val witness: ((ExecutionReceipt, String) -> Unit)?)
    internal val isProduct get() = product != null
    internal val writable get() = product == null || product.intent != null
    init {
        if (product == null) require(checkNotNull(form).id.value == "w10-objective-fixed-dev" && form.target == null && form.dueDate == null)
        else {
            require(product.generation == "objetivos-m4b1-sql16" && product.sequence == 32L)
            require((product.intent == null) == (product.fence == null) && (product.intent == null) == (product.witness == null))
            product.intent?.let { require(it.form.id.value == PRODUCT_TARGET && it.expectedRevision == 0L && it.form == form) }
        }
    }
    internal fun requireFile(file: Path, actualGate: Any?) {
        product?.let { check(it.gate === actualGate && it.physical.requireRealityFile(it.gate, it.generation, it.sequence) == file) }
    }
    internal fun commitProduct(receipt: ExecutionReceipt, digest: String, action: () -> Unit) {
        val p = checkNotNull(product)
        checkLive()
        checkNotNull(p.witness)(receipt, digest)
        var committed = false
        checkNotNull(p.fence).commitWhileCurrent {
            check(!committed)
            checkLive()
            action()
            committed = true
        }
        check(committed)
    }
    companion object {
        const val PRODUCT_TARGET = "objetivos-m4b1-created-dev"
        fun productCreate(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: ObjectiveEditIntent?, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence?, witness: ((ExecutionReceipt, String) -> Unit)?):
            Sql16DevObjectiveCreateAdmission = Sql16DevObjectiveCreateAdmission(intent?.form, { current(); true }, quarantine,
                Product(physical, gate, generation, sequence, intent, fence, witness))

        fun createdRecord(intent: ObjectiveEditIntent): ObjectiveRecord {
            require(intent.expectedRevision == 0L && intent.form.id.value == PRODUCT_TARGET)
            val f = intent.form
            return ObjectiveRecord(f.id, f.title, f.detail, ObjectiveStatus.PLANNED, intent.editedAtEpochMillis,
                ObjectiveDetails(target = f.target, dueDate = f.dueDate, priority = f.priority))
        }
    }
    internal fun checkLive() {
        check(current()) { "SQL16 Objective authority is no longer current" }
        product?.let { it.physical.requireRealityFile(it.gate, it.generation, it.sequence) }
    }
    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            prepared.contract.operationId == ObjectiveReviewOperations.CREATE && ObjectiveReviewOperations.allows(prepared.contract))
        val intent = checkNotNull(ObjectiveEditPayload.decode(prepared.payload))
        check(intent.form == checkNotNull(form))
        if (product != null) check(intent == checkNotNull(product.intent))
        return intent.editedAtEpochMillis
    }
    internal fun checkEffect(record: ObjectiveRecord, editedAt: Long) {
        checkLive()
        val f = checkNotNull(form)
        if (product != null) {
            check(record == createdRecord(checkNotNull(product.intent)) && record.updatedAtEpochMillis == editedAt)
        } else check(record.id == f.id && record.title == f.title && record.detail == f.detail &&
            record.status == ObjectiveStatus.PLANNED && record.updatedAtEpochMillis == editedAt &&
            record.details.target == null && record.details.dueDate == null && record.details.priority == f.priority)
    }
    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}
