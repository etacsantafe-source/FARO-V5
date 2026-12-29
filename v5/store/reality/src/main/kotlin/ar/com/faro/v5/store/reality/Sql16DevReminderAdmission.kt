package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.owner.reminders.api.*
import java.nio.file.Path

/** Exact fresh Beta DEV owner, no generic write or second Apply. */
class Sql16DevReminderAdmission(
    private val physical: FileDevRootLease.BetaRealityWitness,
    private val gate: SingleProcessMaterialWriteGate,
    private val generation: String, private val sequence: Long,
    internal val intent: S4W03ReminderIntent,
    private val current: () -> Unit, private val retention: (Throwable) -> Unit,
    private val fence: ProductChatCommitFence,
    private val witness: (ExecutionReceipt, String) -> Unit,
    private val linkCurrent: (String) -> Boolean,
) {
    private var before: ReminderSnapshot? = null
    private var committed = false
    init { require(sequence == 1L) }
    internal fun requireFile(file: Path, actualGate: Any?) {
        check(actualGate === gate && physical.requireRealityFile(gate, generation, sequence) == file)
    }
    internal fun checkLive() { current(); physical.requireRealityFile(gate, generation, sequence) }
    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            S4W03ReminderOperations.allows(prepared.contract) &&
            prepared.contract.operationId == intent.operation &&
            S4W03ReminderMutationPayload.decode(prepared.payload) == intent)
        return 0L
    }
    internal fun checkBefore(snapshot: ReminderSnapshot, matterExists: (String) -> Boolean) {
        checkLive()
        check(intent.validOn(snapshot) && intent.linkedMatterIds(snapshot).all { linkCurrent(it) && matterExists(it) })
        val prior = before
        if (prior == null) before = snapshot.copy(rules = snapshot.rules.toList(), occurrences = snapshot.occurrences.toList())
        else check(prior == snapshot)
    }
    internal fun checkChange(change: S4W03ReminderChange, revision: Long) {
        checkLive(); check(intent == S4W03ReminderIntent(revision, change))
    }
    internal fun checkAfter(snapshot: ReminderSnapshot) {
        checkLive()
        val original = checkNotNull(before)
        check(original.revision == intent.expectedRevision)
        val successor = when (val c = intent.change) {
            is S4W03ReminderChange.Create -> original.copy(rules = (original.rules + c.rule).sortedBy { it.id.value })
            is S4W03ReminderChange.Update -> original.copy(rules = original.rules.map { if (it.id == c.original.id) c.revised else it })
            is S4W03ReminderChange.Cancel -> original.copy(rules = original.rules.map { if (it.id == c.original.id)
                it.copy(enabled = false, updatedAtEpochMillis = c.atEpochMillis) else it })
            is S4W03ReminderChange.Attend -> original.copy(occurrences =
                (original.occurrences.filterNot { it.id == c.acknowledged.id } + c.acknowledged).sortedBy { it.id.value })
        }
        check(snapshot == successor.copy(revision = Math.addExact(original.revision, 1L)))
        check(intent.linkedMatterIds(original).all(linkCurrent))
    }
    internal fun commit(receipt: ExecutionReceipt, digest: String, action: () -> Unit) {
        checkLive(); check(!committed); witness(receipt, digest)
        fence.commitWhileCurrent { checkLive(); check(!committed); action(); committed = true }
        check(committed)
    }
    internal fun quarantine(failure: Throwable) = retention(failure)
}
