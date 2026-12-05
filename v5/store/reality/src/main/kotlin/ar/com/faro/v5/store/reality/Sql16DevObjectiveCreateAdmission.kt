package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.contracts.DependencyStampSet
import ar.com.faro.v5.kernel.contracts.PreparedPlanView
import ar.com.faro.v5.owner.objectives.api.ObjectiveEditPayload
import ar.com.faro.v5.owner.objectives.api.ObjectiveRecord
import ar.com.faro.v5.owner.objectives.api.ObjectiveReviewedEdit
import ar.com.faro.v5.owner.objectives.api.ObjectiveReviewOperations
import ar.com.faro.v5.owner.objectives.api.ObjectiveStatus

/** Held only by the fixed Objective host while authenticated SQL16 custody remains current. */
class Sql16DevObjectiveCreateAdmission(
    private val form: ObjectiveReviewedEdit,
    private val current: () -> Boolean,
    private val onQuarantine: (Throwable) -> Unit,
) {
    init {
        require(form.id.value == "w10-objective-fixed-dev" && form.target == null && form.dueDate == null)
    }

    internal fun checkLive() = check(current()) { "SQL16 Objective authority is no longer current" }

    internal fun checkPlan(plan: PreparedPlanView): Long {
        checkLive()
        val node = plan.applyPlan.nodesInTopologicalOrder().single()
        val prepared = node.preparedOperation
        check(node.dependsOn.isEmpty() && prepared.dependencyStamps == DependencyStampSet.empty() &&
            prepared.contract.operationId == ObjectiveReviewOperations.CREATE && ObjectiveReviewOperations.allows(prepared.contract))
        val intent = checkNotNull(ObjectiveEditPayload.decode(prepared.payload))
        check(intent.form == form)
        return intent.editedAtEpochMillis
    }

    internal fun checkEffect(record: ObjectiveRecord, editedAt: Long) {
        checkLive()
        check(record.id == form.id && record.title == form.title && record.detail == form.detail &&
            record.status == ObjectiveStatus.PLANNED && record.updatedAtEpochMillis == editedAt &&
            record.details.target == null && record.details.dueDate == null && record.details.priority == form.priority)
    }

    internal fun quarantine(failure: Throwable) = onQuarantine(failure)
}
