package ar.com.faro.v5.app

import ar.com.faro.v5.delivery.api.NoticeRelevance
import ar.com.faro.v5.delivery.api.NoticeSnapshot
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.ActiveGenerationPointerPort
import ar.com.faro.v5.maintenance.ReminderLocalNoticeReconcileCore
import ar.com.faro.v5.owner.reminders.api.ReminderOccurrenceStatus
import ar.com.faro.v5.owner.reminders.api.ReminderSnapshot
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.reality.RealityStore

/** Read-only status of a bounded, explicit DEV source-to-Auxiliary reconciliation. */
internal sealed interface S4W03NoticeReconcileResult {
    data object Denied : S4W03NoticeReconcileResult

    data class Saved(
        val created: Int,
        val resolved: Int,
        val linkedSourcesOmitted: Int,
        val sourceRevision: Long,
        val complete: Boolean,
    ) : S4W03NoticeReconcileResult

    data class Partial(
        val created: Int,
        val resolved: Int,
        val reason: String,
    ) : S4W03NoticeReconcileResult
}

/**
 * W03-D2A: explicit LOCAL_ONLY Reminder -> Auxiliary Notice reconciliation.
 *
 * NOT installed in shipping Activity or background scheduler. Neither a
 * Workspace review nor a pointer alone grants owner access. The trusted host
 * must supply independent, revocable source-read and Auxiliary-route policy.
 *
 * Reality and Auxiliary cannot share a SQL transaction. Under ONE material
 * gate, re-read the source before/after each short Auxiliary transaction and
 * fence the full generation/policy epoch within Auxiliary before COMMIT.
 * Never acquire Reality/Workspace locks inside Auxiliary's admission callback.
 * Cross-process atomicity is NOT claimed.
 */
internal class S4W03ReminderNoticeReconcileHost(
    private val pinned: ActiveGenerationPointer,
    private val pointer: ActiveGenerationPointerPort,
    private val reality: RealityStore,
    private val auxiliary: AuxiliaryDeliveryStore,
    private val gate: MaterialWriteGate,
    principal: String,
    private val expectedEpoch: String,
    private val hostEpochOrNull: () -> String?,
    private val ownerReady: () -> Boolean,
    private val trustedForeground: () -> Boolean,
    policy: Planning8TrustedObjectPolicyPort,
) : AutoCloseable {
    @Volatile private var closed = false
    private val grants = FaroV5Planning8ObjectGrantOwner(
        principal, pinned, pointer, hostEpochOrNull, expectedEpoch, policy,
    )

    private val sourceScope = Planning8ObjectScope(
        OperationId("reminder.read"), "reminders",
    )
    private val localNoticeScope = Planning8ObjectScope(
        OperationId("notice.route"), "reminder-local",
    )
    private fun matterScope(id: String) =
        Planning8ObjectScope(OperationId("matter.read"), id)

    private fun current(): Boolean = runCatching {
        !closed && ownerReady() && trustedForeground() &&
            pointer.read() == pinned && hostEpochOrNull() == expectedEpoch
    }.getOrDefault(false)

    private fun sourceSnapshotOrNull(): ReminderSnapshot? = runCatching {
        if (!current()) null
        else reality.planningDueReadOwnersForTrustedHost().reminders.read()
    }.getOrNull()

    fun reconcile(
        fromEpochMillis: Long,
        untilEpochMillis: Long,
        maxCandidates: Int = 64,
    ): S4W03NoticeReconcileResult = gate.withMaterialWrite {
        if (!current() || fromEpochMillis < 0L ||
            untilEpochMillis <= fromEpochMillis || maxCandidates !in 1..128
        ) return@withMaterialWrite S4W03NoticeReconcileResult.Denied

        val sourceNonce = grants.grantAfterTrustedPolicyCheck(sourceScope)
            ?: return@withMaterialWrite S4W03NoticeReconcileResult.Denied
        val noticeNonce = grants.grantAfterTrustedPolicyCheck(localNoticeScope)
            ?: run {
                grants.revokeAll()
                return@withMaterialWrite S4W03NoticeReconcileResult.Denied
            }
        try {
            val original = sourceSnapshotOrNull()
                ?: return@withMaterialWrite S4W03NoticeReconcileResult.Denied
            val linked = original.rules.mapNotNull { it.linkedMatterId }.distinct()
            val linkEpochs = linked.associateWith { id ->
                grants.grantAfterTrustedPolicyCheck(matterScope(id))
            }

            // Only session policy reads in this callback; never Reality or Workspace.
            val admitted: () -> Boolean = {
                current() &&
                    grants.epochOrNull(sourceScope, pinned) == sourceNonce &&
                    grants.epochOrNull(localNoticeScope, pinned) == noticeNonce &&
                    linkEpochs.all { (id, nonce) ->
                        nonce == null || grants.epochOrNull(matterScope(id), pinned) == nonce
                    }
            }
            if (!admitted()) return@withMaterialWrite S4W03NoticeReconcileResult.Denied
            val linkedVisible: (String) -> Boolean = { id ->
                val nonce = linkEpochs[id]
                nonce != null && grants.epochOrNull(matterScope(id), pinned) == nonce
            }
            when (val result = ReminderLocalNoticeReconcileCore.reconcile(
                original,fromEpochMillis,untilEpochMillis,maxCandidates,linkedVisible,admitted,
                { sourceSnapshotOrNull() == original },
                { candidate -> auxiliary.reminderLocalRouteCurrent(candidate,admitted) },
                { candidate -> auxiliary.routeReminderLocalOnly(candidate,admitted) },
                { auxiliary.readNotices() },
                { id -> auxiliary.resolveReminderLocalOnly(id,admitted) },
            )) {
                ReminderLocalNoticeReconcileCore.Result.Denied -> S4W03NoticeReconcileResult.Denied
                is ReminderLocalNoticeReconcileCore.Result.Saved -> S4W03NoticeReconcileResult.Saved(
                    result.created,result.resolved,result.omitted,result.sourceRevision,result.complete)
                is ReminderLocalNoticeReconcileCore.Result.Partial -> S4W03NoticeReconcileResult.Partial(
                    result.created,result.resolved,result.reason)
            }
        } finally {
            grants.revokeAll()
        }
    }

    override fun close() {
        closed = true
        grants.close()
    }
}
