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
    private val beta: Beta? = null,
) {
    constructor(form: ObjectiveReviewedEdit, current: () -> Boolean, onQuarantine: (Throwable) -> Unit) :
        this(form, current, onQuarantine, null)

    private class Product(val physical: FileDevRootLease.W06RealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val intent: ProductIntent?, val fence: ProductChatCommitFence?,
        val witness: ((ExecutionReceipt, String) -> Unit)?, val before: ObjectiveSnapshot)
    private class Beta(val physical: FileDevRootLease.BetaRealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val intent: ObjectiveEditIntent, val fence: ProductChatCommitFence,
        val witness: (ExecutionReceipt, String) -> Unit) {
        var before: ObjectiveSnapshot? = null
        var committed = false
        fun expected(snapshot: ObjectiveSnapshot): ObjectiveRecord {
            check(snapshot.revision == intent.expectedRevision && snapshot.objectives.none { it.id == intent.form.id })
            return ObjectiveRecord(intent.form.id, intent.form.title, intent.form.detail, ObjectiveStatus.PLANNED, intent.editedAtEpochMillis, ObjectiveDetails(target = intent.form.target, dueDate = intent.form.dueDate, priority = intent.form.priority))
        }
    }
    internal val isBeta get() = beta != null
    internal val isScoped get() = product != null || beta != null
    internal val isProduct get() = product != null
    internal val writable get() = product == null || product.intent != null
    init {
        if (beta != null) {
            require(product == null && beta.sequence == 1L && beta.intent.expectedRevision in 0L until Long.MAX_VALUE)
        } else if (product == null) require(checkNotNull(form).id.value == "w10-objective-fixed-dev" && form.target == null && form.dueDate == null)
        else {
            require(product.generation == "objetivos-m4b1-sql16" && product.sequence == 32L)
            require((product.intent == null) == (product.fence == null) && (product.intent == null) == (product.witness == null))
            product.intent?.let {
                require(it.id.value == PRODUCT_TARGET && it.expectedRevision == product.before.revision)
                require(it.applyOn(product.before) != null)
                if (it.expectedRevision == 0L) require(it is ProductIntent.Edit && it.value.form == form)
                else require(product.before.revision in 1L..63L && product.before.objectives.single().id == it.id)
            }
        }
    }
    /** Product-scoped wrapper over the canonical N030 payloads; no new owner operations. */
    sealed interface ProductIntent {
        val id: ObjectiveId
        val expectedRevision: Long
        val at: Long
        val operation: OperationId
        val payload: CanonicalPayload
        fun applyOn(snapshot: ObjectiveSnapshot): ObjectiveRecord?

        data class Edit(val value: ObjectiveEditIntent) : ProductIntent {
            override val id get() = value.form.id
            override val expectedRevision get() = value.expectedRevision
            override val at get() = value.editedAtEpochMillis
            override val operation get() = if (expectedRevision == 0L) ObjectiveReviewOperations.CREATE else ObjectiveReviewOperations.UPDATE
            override val payload get() = ObjectiveEditPayload.encode(value)
            override fun applyOn(snapshot: ObjectiveSnapshot): ObjectiveRecord? {
                if (id.value != PRODUCT_TARGET || snapshot.revision != expectedRevision) return null
                if (expectedRevision == 0L) return createdRecord(value).takeIf { snapshot.objectives.isEmpty() }
                val old = snapshot.objectives.singleOrNull()?.takeIf { it.id == id && at > it.updatedAtEpochMillis } ?: return null
                val f = value.form
                val next = old.copy(title = f.title, detail = f.detail, updatedAtEpochMillis = at,
                    details = old.details.copy(target = f.target, dueDate = f.dueDate, priority = f.priority))
                return next.takeIf { it.copy(updatedAtEpochMillis = old.updatedAtEpochMillis) != old }
            }
        }
        data class History(val value: ObjectiveHistoryIntent) : ProductIntent {
            override val id get() = value.objectiveId
            override val expectedRevision get() = value.expectedRevision
            override val at get() = value.entry.recordedAtEpochMillis
            override val operation get() = value.operation
            override val payload get() = ObjectiveHistoryPayload.encode(value)
            override fun applyOn(snapshot: ObjectiveSnapshot): ObjectiveRecord? =
                snapshot.objectives.singleOrNull()?.takeIf { id.value == PRODUCT_TARGET && it.id == id &&
                    expectedRevision > 0L && snapshot.revision == expectedRevision }?.let(value::applyOn)
        }
        data class Plan(val value: ObjectivePlanIntent) : ProductIntent {
            override val id get() = value.objectiveId
            override val expectedRevision get() = value.expectedRevision
            override val at get() = value.editedAtEpochMillis
            override val operation get() = ObjectiveReviewOperations.UPDATE
            override val payload get() = ObjectivePlanCodec.encodeIntent(value)
            override fun applyOn(snapshot: ObjectiveSnapshot): ObjectiveRecord? =
                if (id.value == PRODUCT_TARGET && expectedRevision > 0L && snapshot.objectives.singleOrNull()?.id == id &&
                    value.change !is ObjectivePlanChange.SetLink) value.applyOn(snapshot) else null
        }
        companion object {
            fun decode(payload: CanonicalPayload): ProductIntent? =
                ObjectiveEditPayload.decode(payload)?.let(::Edit)
                    ?: ObjectiveHistoryPayload.decode(payload)?.let(::History)
                    ?: ObjectivePlanCodec.decodeIntent(payload)?.let(::Plan)
        }
    }

    internal fun requireFile(file: Path, actualGate: Any?) {
        beta?.let { check(it.gate === actualGate && it.physical.requireRealityFile(it.gate, it.generation, it.sequence) == file) }
        product?.let { check(it.gate === actualGate && it.physical.requireRealityFile(it.gate, it.generation, it.sequence) == file) }
    }
    internal fun commitProduct(receipt: ExecutionReceipt, digest: String, action: () -> Unit) {
        beta?.let { b ->
            checkLive()
            check(!b.committed)
            b.witness(receipt, digest)
            b.fence.commitWhileCurrent {
                check(!b.committed)
                checkLive()
                action()
                b.committed = true
            }
            check(b.committed)
            return
        }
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
        fun betaCreate(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: ObjectiveEditIntent, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence,
            witness: (ExecutionReceipt, String) -> Unit): Sql16DevObjectiveCreateAdmission =
            Sql16DevObjectiveCreateAdmission(intent.form, { current(); true }, quarantine, null,
                Beta(physical, gate, generation, sequence, intent, fence, witness))

        const val PRODUCT_TARGET = "objetivos-m4b1-created-dev"
        fun productCreate(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: ObjectiveEditIntent?, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence?, witness: ((ExecutionReceipt, String) -> Unit)?):
            Sql16DevObjectiveCreateAdmission = Sql16DevObjectiveCreateAdmission(intent?.form, { current(); true }, quarantine,
                Product(physical, gate, generation, sequence, intent?.let { ProductIntent.Edit(it) }, fence, witness, ObjectiveSnapshot(0L, emptyList())))

        fun productMutation(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: ProductIntent, before: ObjectiveSnapshot, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence, witness: (ExecutionReceipt, String) -> Unit):
            Sql16DevObjectiveCreateAdmission {
            require(before.revision > 0 && intent.expectedRevision == before.revision)
            return Sql16DevObjectiveCreateAdmission(null, { current(); true }, quarantine,
                Product(physical, gate, generation, sequence, intent, fence, witness, before))
        }

        fun createdRecord(intent: ObjectiveEditIntent): ObjectiveRecord {
            require(intent.expectedRevision == 0L && intent.form.id.value == PRODUCT_TARGET)
            val f = intent.form
            return ObjectiveRecord(f.id, f.title, f.detail, ObjectiveStatus.PLANNED, intent.editedAtEpochMillis,
                ObjectiveDetails(target = f.target, dueDate = f.dueDate, priority = f.priority))
        }
    }
    internal fun checkLive() {
        check(current()) { "SQL16 Objective authority is no longer current" }
        beta?.let { it.physical.requireRealityFile(it.gate, it.generation, it.sequence) }
        product?.let { it.physical.requireRealityFile(it.gate, it.generation, it.sequence) }
    }
    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            ObjectiveHistoryOperations.allows(prepared.contract))
        beta?.let {
            check(prepared.contract.operationId == ObjectiveReviewOperations.CREATE &&
                ObjectiveEditPayload.decode(prepared.payload) == it.intent)
            return it.intent.editedAtEpochMillis
        }
        if (product != null) {
            val intent = checkNotNull(ProductIntent.decode(prepared.payload))
            check(intent == checkNotNull(product.intent) && intent.operation == prepared.contract.operationId &&
                intent.applyOn(product.before) != null)
            return intent.at
        }
        check(prepared.contract.operationId == ObjectiveReviewOperations.CREATE)
        val intent = checkNotNull(ObjectiveEditPayload.decode(prepared.payload))
        check(intent.form == checkNotNull(form))
        return intent.editedAtEpochMillis
    }
    internal fun checkEffect(record: ObjectiveRecord, editedAt: Long) {
        checkLive()
        beta?.let {
            check(record == it.expected(checkNotNull(it.before)) && editedAt == it.intent.editedAtEpochMillis)
            return
        }
        if (product != null) {
            val intent = checkNotNull(product.intent)
            check(record == intent.applyOn(product.before) && record.updatedAtEpochMillis == editedAt && intent.at == editedAt)
            return
        }
        val f = checkNotNull(form)
        check(record.id == f.id && record.title == f.title && record.detail == f.detail &&
            record.status == ObjectiveStatus.PLANNED && record.updatedAtEpochMillis == editedAt &&
            record.details.target == null && record.details.dueDate == null && record.details.priority == f.priority)
    }
    internal fun checkBefore(snapshot: ObjectiveSnapshot) {
        checkLive()
        beta?.let {
            it.expected(snapshot)
            val before = it.before
            if (before == null) it.before = snapshot.copy(objectives = snapshot.objectives.toList())
            else check(snapshot == before)
            return
        }
        check(snapshot == checkNotNull(product).before)
    }

    internal fun checkAfter(snapshot: ObjectiveSnapshot, editedAt: Long) {
        checkLive()
        beta?.let {
            val before = checkNotNull(it.before)
            val expected = it.expected(before)
            check(snapshot.revision == Math.addExact(before.revision, 1L))
            check(snapshot.objectives.size == before.objectives.size + 1)
            check(snapshot.objectives.singleOrNull { r -> r.id == expected.id } == expected)
            check(snapshot.objectives.filter { r -> r.id != expected.id } == before.objectives)
            checkEffect(expected, editedAt)
            return
        }
        check(snapshot.revision == Math.addExact(checkNotNull(product).before.revision, 1L))
        checkEffect(snapshot.objectives.single(), editedAt)
    }

    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}
