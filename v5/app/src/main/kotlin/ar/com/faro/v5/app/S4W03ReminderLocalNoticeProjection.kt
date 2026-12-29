package ar.com.faro.v5.app

import ar.com.faro.v5.delivery.api.NoticeCandidate
import ar.com.faro.v5.owner.reminders.api.ReminderSnapshot
import ar.com.faro.v5.maintenance.ReminderLocalNoticeReconcileCore

/** Existing app wrapper, one canonical local projection shared with Beta. */
internal object S4W03ReminderLocalNoticeProjection {
    fun candidates(source: ReminderSnapshot,fromEpochMillis: Long,untilEpochMillis: Long,
        maxCandidates: Int = 64,linkedMatterVisible: (String) -> Boolean = {false}): List<NoticeCandidate> =
        ReminderLocalNoticeReconcileCore.candidates(source,fromEpochMillis,untilEpochMillis,maxCandidates,linkedMatterVisible)
}
