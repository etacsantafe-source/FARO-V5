package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceOperations

/**
 * Administrative Finance authority for an already admitted SQL16 DEV connection.
 * Internal only: the pinned host must hold physical custody and an independent
 * administrative lease. Review/Apply never calls this or supplies its authority.
 */
internal class RealityW06Sql16FinancePolicyOwner(
    private val db: SQLiteConnection,
    private val scope: Finance9AclScope,
    private val currency: FinanceCurrencyCode,
    private val requireCustody: () -> Unit,
    private val administrativelyAllowed: (Change) -> Boolean,
    private val clock: () -> Long,
    private val quarantine: (Throwable) -> Unit,
    private val financedMode: Boolean,
) {
    constructor(
        db: SQLiteConnection, scope: Finance9AclScope, currency: FinanceCurrencyCode,
        requireCustody: () -> Unit, administrativelyAllowed: (Change) -> Boolean, clock: () -> Long,
        quarantine: (Throwable) -> Unit,
    ) : this(db, scope, currency, requireCustody, administrativelyAllowed, clock, quarantine, false)

    sealed interface Change {
        /** null is an exact assertion of absence; a revoked epoch must be observed explicitly. */
        data class Admit(val expectedRevokedEpoch: Long?, val expiresAt: Long) : Change {
            init { require(expectedRevokedEpoch == null || expectedRevokedEpoch > 0L) }
        }

        data class Revoke(val expectedActiveEpoch: Long) : Change {
            init { require(expectedActiveEpoch > 0L) }
        }
    }

    private data class Policy(val epoch: Long, val revoked: Boolean, val expiresAt: Long)
    private data class Counters(val nextEpoch: Long, val revision: Long)

    private var uncertain = false

    init {
        require(scope.operationId == (if (financedMode) FinanceOperations.SCHEDULE_CREATE else FinanceOperations.ENTRY_RECORD).value)
    }

    /** Informational read in exact scope; not permission to issue an Apply grant. */
    fun currentEpoch(): Long? {
        requireExactConnection()
        val now = checkedTime()
        val visible = policy()
        val matches = accountMatches()
        requireCustody()
        return if (visible != null && matches && !visible.revoked && now < visible.expiresAt) visible.epoch else null
    }

    /** Returns only a committed new policy epoch; null denotes no state change. */
    fun transition(change: Change): Long? {
        requireExactConnection()
        if (!administrativelyAllowed(change)) return null
        val started = checkedTime()
        // Refuse a caller-owned transaction. A BEGIN failure cannot roll back one we did not open.
        db.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            requireCustody()
            val now = checkedTime()
            if (!administrativelyAllowed(change) || now < started) return deny()
            val prior = policy()
            when (change) {
                is Change.Admit -> {
                    val expected = change.expectedRevokedEpoch
                    val matches = if (expected == null) prior == null else prior != null && prior.epoch == expected && prior.revoked
                    if (!matches || !accountMatches() || !validExpiry(now, change.expiresAt)) return deny()
                }
                is Change.Revoke ->
                    if (prior == null || prior.revoked || prior.epoch != change.expectedActiveEpoch) return deny()
            }

            val old = counters()
            check(old.nextEpoch > scalar("SELECT COALESCE(MAX(policy_epoch),0) FROM finance_acl_policy"))
            val next = Counters(Math.addExact(old.nextEpoch, 1L), Math.addExact(old.revision, 1L))
            val replacement = when (change) {
                is Change.Admit -> Policy(old.nextEpoch, revoked = false, expiresAt = change.expiresAt)
                is Change.Revoke -> Policy(old.nextEpoch, revoked = true, expiresAt = checkNotNull(prior).expiresAt)
            }
            writePolicy(prior, replacement)
            db.prepare(
                "UPDATE finance_acl_state SET next_policy_epoch=?,policy_revision=? " +
                    "WHERE singleton_id=1 AND next_policy_epoch=? AND policy_revision=?",
            ).use {
                it.bindLong(1, next.nextEpoch)
                it.bindLong(2, next.revision)
                it.bindLong(3, old.nextEpoch)
                it.bindLong(4, old.revision)
                check(!it.step())
            }
            check(scalar("SELECT changes()") == 1L && counters() == next && policy() == replacement) {
                "W06 Finance policy state changed unexpectedly"
            }
            val committing = checkedTime()
            if (committing < now || !administrativelyAllowed(change) ||
                (change is Change.Admit && (!accountMatches() || !validExpiry(committing, change.expiresAt)))) return deny()
            requireCustody()
            db.execSQL("COMMIT TRANSACTION")
            return replacement.epoch
        } catch (failure: Throwable) {
            val rollback = runCatching { db.execSQL("ROLLBACK TRANSACTION") }.exceptionOrNull()
            if (rollback != null) {
                uncertain = true
                if (rollback !== failure) failure.addSuppressed(rollback)
                try { quarantine(failure) } catch (quarantineFailure: Throwable) {
                    if (quarantineFailure !== failure) failure.addSuppressed(quarantineFailure)
                }
            }
            throw failure
        }
    }

    private fun deny(): Long? {
        db.execSQL("ROLLBACK TRANSACTION")
        return null
    }

    private fun requireExactConnection() {
        check(!uncertain) { "W06 Finance policy connection is quarantined" }
        requireCustody()
        check(scalar("PRAGMA user_version") == 16L && scalar("PRAGMA foreign_keys") == 1L) {
            "W06 Finance policy requires exact Reality16 and enforced foreign keys"
        }
    }

    private fun checkedTime(): Long = clock().also { check(it >= 0L) }

    private fun validExpiry(now: Long, expiresAt: Long) = expiresAt > now && expiresAt - now <= 900_000L

    private fun accountMatches() = db.prepare("SELECT currency_code FROM finance_account WHERE account_id=?").use {
        it.bindText(1, scope.objectScope)
        it.step() && it.getText(0) == currency.value && !it.step()
    }

    private fun scope(statement: SQLiteStatement, first: Int = 1) {
        statement.bindText(first, scope.principalHash)
        statement.bindText(first + 1, scope.generationId)
        statement.bindLong(first + 2, scope.pointerSequence)
        statement.bindText(first + 3, scope.operationId)
        statement.bindText(first + 4, scope.objectScope)
    }

    private fun policy(): Policy? = db.prepare("SELECT policy_epoch,revoked,expires_at_ms FROM finance_acl_policy WHERE " + KEY).use {
        scope(it)
        if (!it.step()) null else Policy(it.getLong(0), it.getLong(1) == 1L, it.getLong(2)).also { _ -> check(!it.step()) }
    }

    private fun counters(): Counters = db.prepare(
        "SELECT next_policy_epoch,policy_revision FROM finance_acl_state WHERE singleton_id=1",
    ).use {
        check(it.step())
        Counters(it.getLong(0), it.getLong(1)).also { c ->
            check(c.nextEpoch > 0L && c.revision >= 0L && !it.step())
        }
    }

    private fun writePolicy(prior: Policy?, next: Policy) {
        if (prior == null) {
            db.prepare(
                "INSERT INTO finance_acl_policy(principal_hash,generation_id,pointer_sequence,operation_id," +
                    "object_scope,policy_epoch,revoked,expires_at_ms) VALUES(?,?,?,?,?,?,?,?)",
            ).use {
                scope(it)
                it.bindLong(6, next.epoch)
                it.bindLong(7, if (next.revoked) 1L else 0L)
                it.bindLong(8, next.expiresAt)
                check(!it.step())
            }
        } else {
            db.prepare(
                "UPDATE finance_acl_policy SET policy_epoch=?,revoked=?,expires_at_ms=? WHERE " +
                    KEY + " AND policy_epoch=? AND revoked=? AND expires_at_ms=?",
            ).use {
                it.bindLong(1, next.epoch)
                it.bindLong(2, if (next.revoked) 1L else 0L)
                it.bindLong(3, next.expiresAt)
                scope(it, first = 4)
                it.bindLong(9, prior.epoch)
                it.bindLong(10, if (prior.revoked) 1L else 0L)
                it.bindLong(11, prior.expiresAt)
                check(!it.step())
            }
        }
        check(scalar("SELECT changes()") == 1L)
    }

    private fun scalar(sql: String): Long = db.prepare(sql).use {
        check(it.step())
        it.getLong(0).also { _ -> check(!it.step()) }
    }

    private companion object {
        const val KEY = "principal_hash=? AND generation_id=? AND pointer_sequence=? AND operation_id=? AND object_scope=?"
    }
}
