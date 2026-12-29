package ar.com.faro.v5.maintenance

import ar.com.faro.v5.delivery.api.*
import ar.com.faro.v5.owner.reminders.api.*

/** Canonical bounded local-only projection shared by the historical host and
 * future clean Beta host. No permissions, storage handles or OS delivery here. */
object ReminderLocalNoticeReconcileCore {
    private const val PAGE = 128
    private const val MAX_WINDOW = 370L * 86_400_000L
    data class RoutePlan(val work: List<NoticeCandidate>, val hasMore: Boolean)

    fun candidates(source: ReminderSnapshot, from: Long, until: Long, max: Int = 64,
        linkedMatterVisible: (String) -> Boolean = { false }): List<NoticeCandidate> =
        plan(source,from,until,max,linkedMatterVisible) { false }.work

    /** Scan canonical civil pages rather than truncating before filtering ACKs.
     * At most max changes retained plus an observed lookahead; callers supply an
     * authorized, non-mutating test of persisted route equivalence. */
    fun plan(source: ReminderSnapshot, from: Long, until: Long, max: Int,
        linkedMatterVisible: (String) -> Boolean,
        alreadyCurrent: (NoticeCandidate) -> Boolean): RoutePlan {
        require(from >= 0L && until > from && until - from <= MAX_WINDOW && max in 1..128)
        val occurrences = source.occurrences.associateBy { it.id }
        val result = ArrayList<NoticeCandidate>()
        for (rule in source.rules.sortedBy { it.id.value }) {
            val link = rule.linkedMatterId
            if (!rule.enabled || (link != null && !linkedMatterVisible(link))) continue
            var offset = 0
            while (true) {
                val due = ReminderCivilExpansion.expand(rule,from,until,offset=offset,limit=PAGE)
                for (civil in due) {
                    val prior = occurrences[civil.id]
                    if (prior != null && (prior.status == ReminderOccurrenceStatus.ACKNOWLEDGED ||
                                prior.status == ReminderOccurrenceStatus.CANCELLED)) continue
                    val candidate = NoticeCandidate(
                        NoticeKey.of("reminder:" + civil.id.value),
                        SourceRef.of("reminder:" + rule.id.value),
                        OccurrenceRef.of(civil.id.value),
                        NoticeMateriality.NOTICE,
                        if (link == null) NoticeSensitivity.NORMAL else NoticeSensitivity.SENSITIVE,
                        NoticeSummary.of(rule.title),
                        DestinationRef.of("faro:avisos.local"),
                    )
                    if (alreadyCurrent(candidate)) continue
                    if (result.size == max) return RoutePlan(result.toList(),true)
                    result += candidate
                }
                if (due.size < PAGE) break
                // 370-day window permits fewer than 4 complete 128-event pages.
                offset = Math.addExact(offset,due.size)
                check(offset <= 512)
            }
        }
        return RoutePlan(result.toList(),false)
    }

    sealed interface Result {
        data object Denied : Result
        data class Saved(val created: Int,val resolved: Int,val omitted: Int,val sourceRevision: Long,val complete: Boolean) : Result
        data class Partial(val created: Int,val resolved: Int,val reason: String) : Result
    }

    /**
     * Caller owns a verified root/material lease; sourceCurrent re-reads Reality
     * only outside Auxiliary transactions, and admitted is a memory-only grant
     * fence. Actual route/resolve semantics and receipts stay in Auxiliary.
     */
    fun reconcile(original: ReminderSnapshot, from: Long, until: Long, max: Int,
        linkedMatterVisible: (String) -> Boolean, admitted: () -> Boolean,
        sourceCurrent: () -> Boolean, alreadyCurrent: (NoticeCandidate) -> Boolean,
        route: (NoticeCandidate) -> NoticeRouteResult.Materialized,
        readNotices: () -> List<NoticeSnapshot>, resolve: (NoticeId) -> NoticeResolveResult): Result {
        if (!admitted() || !sourceCurrent()) return Result.Denied
        val omitted = original.rules.mapNotNull { it.linkedMatterId }.distinct().count { !linkedMatterVisible(it) }
        val planned = runCatching {
            plan(original,from,until,max,linkedMatterVisible) { candidate ->
                check(admitted()); alreadyCurrent(candidate).also { check(admitted()) }
            }
        }.getOrNull() ?: return Result.Denied
        var created = 0; var resolved = 0
        for (candidate in planned.work) {
            if (!admitted() || !sourceCurrent()) return Result.Partial(created,resolved,"source_or_grant_changed")
            val outcome = runCatching { route(candidate) }.getOrNull()
                ?: return Result.Partial(created,resolved,"auxiliary_route_denied_or_failed")
            if (outcome.created) created++
        }
        if (!admitted() || !sourceCurrent()) return Result.Partial(created,resolved,"source_or_grant_changed")
        val stored = runCatching { readNotices() }.getOrNull()
            ?: return Result.Partial(created,resolved,"auxiliary_read_failed")
        var resolutionWork = 0
        var moreResolution = false
        for (notice in stored) {
            if (notice.relevance != NoticeRelevance.OPEN || !notice.sourceRef.value.startsWith("reminder:") ||
                notice.destinationRef.value != "faro:avisos.local") continue
            val rule = original.rules.singleOrNull { it.id.value == notice.sourceRef.value.removePrefix("reminder:") } ?: continue
            val link = rule.linkedMatterId
            if (link != null && !linkedMatterVisible(link)) continue
            val attendance = original.occurrences.singleOrNull { it.id.value == notice.occurrenceRef.value && it.ruleId == rule.id }
            if (rule.enabled && attendance?.status != ReminderOccurrenceStatus.ACKNOWLEDGED &&
                attendance?.status != ReminderOccurrenceStatus.CANCELLED) continue
            if (resolutionWork == max) { moreResolution = true; break }
            if (!admitted() || !sourceCurrent()) return Result.Partial(created,resolved,"source_or_grant_changed")
            val outcome = runCatching { resolve(notice.noticeId) }.getOrNull()
                ?: return Result.Partial(created,resolved,"auxiliary_resolve_denied_or_failed")
            resolutionWork++
            when (outcome) {
                is NoticeResolveResult.Resolved -> resolved++
                is NoticeResolveResult.AlreadyResolved -> Unit
                else -> return Result.Partial(created,resolved,"auxiliary_resolution_not_found")
            }
        }
        if (!admitted() || !sourceCurrent()) return Result.Partial(created,resolved,"source_changed_after_auxiliary_commit")
        return Result.Saved(created,resolved,omitted,original.revision,
            complete = omitted == 0 && !planned.hasMore && !moreResolution)
    }
}
