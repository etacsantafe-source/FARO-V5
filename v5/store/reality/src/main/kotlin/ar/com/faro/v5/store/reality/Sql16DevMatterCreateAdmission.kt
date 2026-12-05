package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.DependencyStampSet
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

/** Dedicated exact N-031 creation, closed to all other owner operations. */
class Sql16DevMatterCreateAdmission(
    private val target: MatterId,
    private val form: MatterReviewForm,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
) {
    init {
        require(target.value == "w10-matter-fixed-dev" && form.dueAtEpochMillis == null && form.reviewDate == null)
    }

    internal fun checkLive() = check(current()) { "SQL16 Matter authority is no longer current" }

    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            prepared.contract.operationId == MatterReviewOperations.CREATE && MatterReviewOperations.allows(prepared.contract))
        val intent = checkNotNull(MatterReviewPayload.decode(prepared.payload))
        check(intent.operation == MatterReviewOperations.CREATE && intent.id == target &&
            intent.undoOfSequence == null && intent.change == MatterReviewChange.Create(form))
        return intent.recordedAtEpochMillis
    }

    internal fun checkEffect(record: MatterRecord, recordedAt: Long) {
        checkLive()
        check(record.id == target && record.title == form.title && record.detail == form.detail &&
            record.status == MatterStatus.OPEN && record.updatedAtEpochMillis == recordedAt &&
            record.dueAtEpochMillis == null && record.details.reviewDate == null && record.details.priority == form.priority &&
            record.details.history == listOf(MatterHistoryEntry(1, recordedAt, MatterHistoryKind.CREATED, MatterStatus.OPEN, "")))
    }

    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}
