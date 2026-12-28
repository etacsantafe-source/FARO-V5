package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import java.nio.file.Path
import ar.com.faro.v5.owner.matters.api.MatterReviewIntent
import ar.com.faro.v5.kernel.contracts.PreparedPlanView
import ar.com.faro.v5.owner.matters.api.MatterHistoryEntry
import ar.com.faro.v5.owner.matters.api.MatterHistoryKind
import ar.com.faro.v5.owner.matters.api.MatterId
import ar.com.faro.v5.owner.matters.api.MatterRecord
import ar.com.faro.v5.owner.matters.api.MatterReviewChange
import ar.com.faro.v5.owner.matters.api.MatterReviewForm
import ar.com.faro.v5.owner.matters.api.MatterReviewOperations
import ar.com.faro.v5.owner.matters.api.MatterReviewPayload
import ar.com.faro.v5.owner.matters.api.MatterStatus
import ar.com.faro.v5.owner.matters.api.MatterSnapshot

/** Dedicated exact N-031 creation, closed to all other owner operations. */
class Sql16DevMatterCreateAdmission private constructor(
    private val target: MatterId,
    private val form: MatterReviewForm?,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
    private val product: Product? = null,
    private val beta: Beta? = null,
) {
    constructor(target: MatterId, form: MatterReviewForm, current: () -> Boolean, onQuarantine: (Throwable) -> Unit) :
        this(target, form, current, onQuarantine, null)

    private class Product(val physical: FileDevRootLease.W06RealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val intent: MatterReviewIntent?, val fence: ProductChatCommitFence?,
        val witness: ((ExecutionReceipt, String) -> Unit)?, val before: MatterSnapshot)
    private class Beta(val physical: FileDevRootLease.BetaRealityWitness,
        val gate: SingleProcessMaterialWriteGate, val generation: String, val sequence: Long,
        val intent: MatterReviewIntent, val creation: Boolean, val fence: ProductChatCommitFence,
        val witness: (ExecutionReceipt, String) -> Unit) {
        var before: MatterSnapshot? = null
        var committed = false
        fun expected(snapshot: MatterSnapshot): MatterRecord {
            check(snapshot.revision == intent.expectedRevision && (snapshot.matters.none { it.id == intent.id }) == creation)
            return checkNotNull(intent.applyOn(snapshot))
        }
    }
    internal val isBeta get() = beta != null
    internal val isScoped get() = product != null || beta != null
    internal val isProduct get() = product != null
    internal val writable get() = product == null || product.intent != null
    init {
        if (beta != null) {
            require(product == null && beta.sequence == 1L && beta.intent.expectedRevision in 0L until Long.MAX_VALUE)
            require((beta.intent.change is MatterReviewChange.Create) == beta.creation && beta.intent.undoOfSequence == null)
        } else if (product == null) require(target.value == "w10-matter-fixed-dev" &&
            checkNotNull(form).dueAtEpochMillis == null && form.reviewDate == null)
        else {
            require(target.value == PRODUCT_TARGET && product.generation == "asuntos-m4b1-create-sql16" && product.sequence == 32L)
            require((product.intent == null) == (product.fence == null) && (product.intent == null) == (product.witness == null))
            product.intent?.let {
                require(it.id == target && it.expectedRevision == product.before.revision)
                if (it.change is MatterReviewChange.Create) require(product.before == MatterSnapshot(0L, emptyList()) &&
                    it.change == MatterReviewChange.Create(checkNotNull(form)) && it.undoOfSequence == null)
                else require(product.before.revision in 1L..63L && product.before.matters.single().id == target)
                require(it.applyOn(product.before) != null)
            }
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
            generation: String, sequence: Long, intent: MatterReviewIntent, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence,
            witness: (ExecutionReceipt, String) -> Unit): Sql16DevMatterCreateAdmission =
            Sql16DevMatterCreateAdmission(intent.id, (intent.change as MatterReviewChange.Create).form, { current(); true }, quarantine, null,
                Beta(physical, gate, generation, sequence, intent, true, fence, witness))

        fun betaMutation(physical: FileDevRootLease.BetaRealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: MatterReviewIntent, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence,
            witness: (ExecutionReceipt, String) -> Unit): Sql16DevMatterCreateAdmission {
            require(intent.change !is MatterReviewChange.Create && intent.undoOfSequence == null && intent.expectedRevision > 0L)
            return Sql16DevMatterCreateAdmission(intent.id, null, { current(); true }, quarantine, null,
                Beta(physical, gate, generation, sequence, intent, false, fence, witness))
        }

        const val PRODUCT_TARGET = "asuntos-m4b1-created-dev"
        fun productCreate(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: MatterReviewIntent?, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence?, witness: ((ExecutionReceipt, String) -> Unit)?):
            Sql16DevMatterCreateAdmission = Sql16DevMatterCreateAdmission(MatterId.of(PRODUCT_TARGET),
                (intent?.change as? MatterReviewChange.Create)?.form, { current(); true }, quarantine,
                Product(physical, gate, generation, sequence, intent, fence, witness, MatterSnapshot(0L, emptyList())))

        fun productMutation(physical: FileDevRootLease.W06RealityWitness, gate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long, intent: MatterReviewIntent, before: MatterSnapshot, current: () -> Unit,
            quarantine: (Throwable) -> Unit, fence: ProductChatCommitFence, witness: (ExecutionReceipt, String) -> Unit):
            Sql16DevMatterCreateAdmission {
            require(intent.change !is MatterReviewChange.Create && before.revision > 0L)
            return Sql16DevMatterCreateAdmission(MatterId.of(PRODUCT_TARGET), null, { current(); true }, quarantine,
                Product(physical, gate, generation, sequence, intent, fence, witness, before))
        }
    }

    internal fun checkLive() {
        check(current()) { "SQL16 Matter authority is no longer current" }
        beta?.let { it.physical.requireRealityFile(it.gate, it.generation, it.sequence) }
        product?.let { it.physical.requireRealityFile(it.gate, it.generation, it.sequence) }
    }

    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            MatterReviewOperations.allows(prepared.contract))
        beta?.let {
            check(prepared.contract.operationId == it.intent.operation &&
                MatterReviewPayload.decode(prepared.payload) == it.intent)
            return it.intent.recordedAtEpochMillis
        }
        val intent = checkNotNull(MatterReviewPayload.decode(prepared.payload))
        check(intent.operation == prepared.contract.operationId && intent.id == target)
        if (product != null) check(intent == checkNotNull(product.intent))
        else check(intent.operation == MatterReviewOperations.CREATE && intent.undoOfSequence == null &&
            intent.change == MatterReviewChange.Create(checkNotNull(form)))
        return intent.recordedAtEpochMillis
    }

    internal fun checkEffect(record: MatterRecord, recordedAt: Long) {
        checkLive()
        beta?.let {
            check(record == it.expected(checkNotNull(it.before)) && recordedAt == it.intent.recordedAtEpochMillis)
            return
        }
        if (product != null) {
            val intent = checkNotNull(product.intent)
            check(intent.recordedAtEpochMillis == recordedAt && record == intent.applyOn(product.before))
            return
        }
        val form = checkNotNull(form)
        check(record.id == target && record.title == form.title && record.detail == form.detail &&
            record.status == MatterStatus.OPEN && record.updatedAtEpochMillis == recordedAt &&
            record.dueAtEpochMillis == form.dueAtEpochMillis && record.details.reviewDate == form.reviewDate && record.details.priority == form.priority &&
            record.details.history == listOf(MatterHistoryEntry(1, recordedAt, MatterHistoryKind.CREATED, MatterStatus.OPEN, "")))
    }

    internal fun checkBefore(snapshot: MatterSnapshot) {
        checkLive()
        beta?.let {
            it.expected(snapshot)
            val before = it.before
            if (before == null) it.before = snapshot.copy(matters = snapshot.matters.toList())
            else check(snapshot == before)
            return
        }
        check(snapshot == checkNotNull(product).before)
    }

    internal fun checkAfter(snapshot: MatterSnapshot, recordedAt: Long) {
        checkLive()
        beta?.let {
            val before = checkNotNull(it.before)
            val expected = it.expected(before)
            check(snapshot.revision == Math.addExact(before.revision, 1L))
            check(snapshot.matters.size == before.matters.size + (if (it.creation) 1 else 0))
            check(snapshot.matters.singleOrNull { r -> r.id == expected.id } == expected)
            check(snapshot.matters.filter { r -> r.id != expected.id } == before.matters.filter { r -> r.id != expected.id })
            checkEffect(expected, recordedAt)
            return
        }
        check(snapshot.revision == Math.addExact(checkNotNull(product).before.revision, 1L))
        checkEffect(snapshot.matters.single(), recordedAt)
    }

    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}
