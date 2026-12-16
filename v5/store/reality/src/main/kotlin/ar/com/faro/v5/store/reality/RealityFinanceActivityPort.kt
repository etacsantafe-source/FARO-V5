package ar.com.faro.v5.store.reality

import ar.com.faro.v5.owner.finance.api.FinanceEntryKind
import ar.com.faro.v5.owner.finance.api.FinanceEntrySnapshot
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W

/** Keyset cursor over owner-declared recorded time; NOT an Apply commit time. */
data class RealityFinanceActivityCursor(
    val recordedAtEpochMillis: Long,
    val entryId: String,
) {
    init {
        require(entryId.isNotBlank()) { "finance activity cursor ID must be nonblank" }
    }
}

data class RealityFinanceActivityQuery(
    val accountId: String? = null,
    val kind: FinanceEntryKind? = null,
    val after: RealityFinanceActivityCursor? = null,
    val limit: Int = 50,
) {
    init {
        require(accountId == null || accountId.isNotBlank()) {
            "finance activity account filter must be nonblank"
        }
        require(limit in 1..100) { "finance activity page size must be 1..100" }
    }
}

/**
 * This is the exact Reality finance ledger subset. It is NOT history.query and
 * cannot certify an Apply COMMITTED receipt or a complete Activity timeline.
 * recordedAt is an owner field, never silently relabeled as commit time.
 */
data class RealityFinanceActivityPage(
    val entries: List<FinanceEntrySnapshot>,
    val nextCursor: RealityFinanceActivityCursor?,
    val financeRevision: Long,
) {
    init {
        require(financeRevision >= 0L)
    }
    val canonicalSource: String get() = "reality.finance_entry"
    val timeProvenance: String get() = "finance.recorded_at_epoch_millis"
    val isGlobalHistoryComplete: Boolean get() = false
    val certifiesApplyCommit: Boolean get() = false
}

fun interface RealityFinanceActivityReadPort {
    fun query(query: RealityFinanceActivityQuery): RealityFinanceActivityPage
}

/** Shared existing recorded-time keyset order, independently of display and owner admission. */
internal fun financeActivityPage(entries: List<FinanceEntrySnapshot>, revision: Long,
                                 query: RealityFinanceActivityQuery): RealityFinanceActivityPage {
    val ordered = entries.asSequence()
            .filter { query.accountId == null || it.accountId.value == query.accountId }
            .filter { query.kind == null || it.kind == query.kind }
            .filter { item ->
                val cursor = query.after
                cursor == null ||
                    item.recordedAtEpochMillis < cursor.recordedAtEpochMillis ||
                    (item.recordedAtEpochMillis == cursor.recordedAtEpochMillis &&
                        item.entryId.value > cursor.entryId)
            }
            .sortedWith(
                compareByDescending<FinanceEntrySnapshot> { it.recordedAtEpochMillis }
                    .thenBy { it.entryId.value }
            )
            .take(query.limit + 1)
            .toList()
        val selected = ordered.take(query.limit)
        val tail = selected.lastOrNull()
        return RealityFinanceActivityPage(
            entries = selected,
            nextCursor =
                if (ordered.size > query.limit && tail != null) {
                    RealityFinanceActivityCursor(
                        recordedAtEpochMillis = tail.recordedAtEpochMillis,
                        entryId = tail.entryId.value,
                    )
                } else null,
            financeRevision = revision,
        )
}

data class RealityProductFinanceActivityCursor(
    val currency: FinanceCurrencyCode, val stamp: W.Stamp, val key: RealityFinanceActivityCursor,
)
data class RealityProductFinanceActivityPage(
    val page: RealityFinanceActivityPage, val next: RealityProductFinanceActivityCursor?,
    val transferEntryIds: Set<String>,
)

/** Bounded immutable ledger observation. A cursor cannot cross a currency, revision or cut. */
class RealityProductFinanceActivityWindow internal constructor(
    val currency: FinanceCurrencyCode, val stamp: W.Stamp,
    entries: List<FinanceEntrySnapshot>, transferIds: Set<String>,
) {
    private val rows = java.util.Collections.unmodifiableList(entries.toList())
    private val transfers = java.util.Collections.unmodifiableSet(transferIds.toSet())
    init {
        require(rows.size <= 5000 && rows.all { it.currency == currency &&
            it.recordedAtEpochMillis <= stamp.asOfMillis && it.effectiveAtEpochMillis <= stamp.asOfMillis })
        require(transfers.all { id -> rows.any { it.entryId.value == id } })
    }
    fun page(after: RealityProductFinanceActivityCursor? = null, limit: Int = 10): RealityProductFinanceActivityPage {
        require(after == null || (after.currency == currency && after.stamp == stamp))
        val page = financeActivityPage(rows,stamp.revision,RealityFinanceActivityQuery(after=after?.key,limit=limit))
        return RealityProductFinanceActivityPage(
            page.copy(entries=java.util.Collections.unmodifiableList(page.entries)),
            page.nextCursor?.let { RealityProductFinanceActivityCursor(currency,stamp,it) },
            java.util.Collections.unmodifiableSet(page.entries.map { it.entryId.value }.filter { it in transfers }.toSet()))
    }
}
