package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import ar.com.faro.v5.kernel.contracts.ApplyAttemptIdentity
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.owner.finance.api.FinanceOperations

/**
 * Only for the isolated W06 host. The caller must own this connection's active
 * Reality transaction and bind [requireScope] to its exact scope object and
 * live Finance owner. This class neither opens a transaction nor issues policy.
 * A rejected result or exception requires the caller to roll back, not commit.
 */
internal class RealityW06Sql16FinanceGrant(
    private val db: SQLiteConnection,
    private val requireScope: (ApplyAttemptIdentity) -> Unit,
) {
    data class Claim(
        val key: Finance9AclScope,
        val policyEpoch: Long,
        val grantId: String,
        val intentKey: String,
        val identity: ApplyAttemptIdentity,
        val issuedAt: Long,
        val expiresAt: Long,
        val financedMode: Boolean = false,
        val creditMode: Boolean = false,
    ) {
        init {
            require(key.operationId == (if (financedMode) FinanceOperations.SCHEDULE_CREATE else FinanceOperations.ENTRY_RECORD).value)
            require(policyEpoch > 0)
            require(grantId.length in 1..128 && grantId == grantId.trim() &&
                grantId.none { it.isISOControl() })
            require(!(financedMode && creditMode))
            require(Regex(if (creditMode) "w07-credit:[0-9a-f]{64}" else "w06:[0-9a-f]{64}").matches(intentKey))
            require(Regex("[0-9a-f]{64}").matches(identity.planFingerprint.value))
            require(issuedAt >= 0 && expiresAt > issuedAt && expiresAt - issuedAt <= 30_000L)
        }
    }

    fun reserve(claim: Claim): Boolean {
        checkScope(claim)
        return change(claim, """
            INSERT INTO finance_apply_grant(
                grant_id,principal_hash,generation_id,pointer_sequence,operation_id,object_scope,
                policy_epoch,fingerprint,intent_key,issued_at_ms,expires_at_ms,used_at_ms,receipt_id
            )
            SELECT ?1,p.principal_hash,p.generation_id,p.pointer_sequence,p.operation_id,p.object_scope,
                p.policy_epoch,?9,?8,?10,?11,NULL,NULL
            FROM finance_acl_policy p
            WHERE ${currentPolicySql(limit = "?11")}
              AND EXISTS (
                  SELECT 1 FROM apply_attempt a WHERE a.transaction_id=?12
                  AND a.plan_fingerprint=?9 AND a.state='PREPARED'
              )
              AND NOT EXISTS (SELECT 1 FROM execution_receipt WHERE transaction_id=?12)
            ON CONFLICT(intent_key) DO NOTHING
        """.trimIndent())
    }

    fun consume(claim: Claim, receipt: ExecutionReceipt, now: Long): Boolean {
        checkScope(claim)
        if (receipt.transactionId != claim.identity.transactionId ||
            receipt.planFingerprint != claim.identity.planFingerprint ||
            now < claim.issuedAt || now >= claim.expiresAt
        ) return false

        return change(claim, """
            UPDATE finance_apply_grant
            SET used_at_ms=?14,receipt_id=?13
            WHERE grant_id=?1 AND principal_hash=?2 AND generation_id=?3 AND pointer_sequence=?4
              AND operation_id=?5 AND object_scope=?6 AND policy_epoch=?7 AND intent_key=?8
              AND fingerprint=?9 AND issued_at_ms=?10 AND expires_at_ms=?11
              AND used_at_ms IS NULL AND receipt_id IS NULL
              AND EXISTS (SELECT 1 FROM finance_acl_policy p WHERE ${currentPolicySql(limit = "?11")})
              AND EXISTS (
                  SELECT 1 FROM execution_receipt r JOIN apply_attempt a ON a.transaction_id=r.transaction_id
                  WHERE r.receipt_id=?13 AND r.transaction_id=?12 AND r.plan_fingerprint=?9
                    AND a.plan_fingerprint=?9 AND a.state='COMMITTED'
              )
              AND NOT EXISTS (SELECT 1 FROM finance_apply_grant WHERE receipt_id=?13)
        """.trimIndent()) {
            bindText(13, receipt.receiptId.value)
            bindLong(14, now)
        }
    }

    fun spentStillCurrent(claim: Claim, receipt: ExecutionReceipt, now: Long): Boolean {
        checkScope(claim)
        if (receipt.transactionId != claim.identity.transactionId ||
            receipt.planFingerprint != claim.identity.planFingerprint ||
            now < claim.issuedAt || now >= claim.expiresAt
        ) return false

        val current = db.prepare("""
            SELECT 1 FROM finance_apply_grant
            WHERE grant_id=?1 AND principal_hash=?2 AND generation_id=?3 AND pointer_sequence=?4
              AND operation_id=?5 AND object_scope=?6 AND policy_epoch=?7 AND intent_key=?8
              AND fingerprint=?9 AND issued_at_ms=?10 AND expires_at_ms=?11
              AND used_at_ms BETWEEN ?10 AND ?14 AND receipt_id=?13
              AND EXISTS (SELECT 1 FROM finance_acl_policy p WHERE ${currentPolicySql(limit = "?11")})
              AND EXISTS (
                  SELECT 1 FROM execution_receipt r JOIN apply_attempt a ON a.transaction_id=r.transaction_id
                  WHERE r.receipt_id=?13 AND r.transaction_id=?12 AND r.plan_fingerprint=?9
                    AND a.plan_fingerprint=?9 AND a.state='COMMITTED'
              )
        """.trimIndent()).use { st ->
            st.bindClaim(claim)
            st.bindText(13, receipt.receiptId.value)
            st.bindLong(14, now)
            st.step().also { present -> if (present) check(!st.step()) }
        }
        requireScope(claim.identity)
        return current
    }

    private fun SQLiteStatement.bindClaim(claim: Claim) {
    bindText(1, claim.grantId)
    bindText(2, claim.key.principalHash)
    bindText(3, claim.key.generationId)
    bindLong(4, claim.key.pointerSequence)
    bindText(5, claim.key.operationId)
    bindText(6, claim.key.objectScope)
    bindLong(7, claim.policyEpoch)
    bindText(8, claim.intentKey)
    bindText(9, claim.identity.planFingerprint.value)
    bindLong(10, claim.issuedAt)
    bindLong(11, claim.expiresAt)
    bindText(12, claim.identity.transactionId.value)
    }

    private fun currentPolicySql(limit: String): String = """
        p.principal_hash=?2 AND p.generation_id=?3 AND p.pointer_sequence=?4
            AND p.operation_id=?5 AND p.object_scope=?6 AND p.policy_epoch=?7
            AND p.revoked=0 AND p.expires_at_ms >= $limit
    """.trimIndent()

    private fun change(claim: Claim, sql: String, extra: SQLiteStatement.() -> Unit = {}): Boolean {
        db.prepare(sql).use { st ->
            st.bindClaim(claim)
            st.extra()
            check(!st.step())
        }
        val changed = integer("SELECT changes()")
        check(changed == 0L || changed == 1L) { "W06 Finance grant affected more than one row" }
        requireScope(claim.identity)
        return changed == 1L
    }

    private fun checkScope(claim: Claim) {
        requireScope(claim.identity)
        check(integer("PRAGMA user_version") == 16L && integer("PRAGMA foreign_keys") == 1L) {
            "W06 Finance grant needs exact Reality16 with enforced foreign keys"
        }
    }

    private fun integer(sql: String): Long = db.prepare(sql).use {
        check(it.step())
        val result = it.getLong(0)
        check(!it.step())
        result
    }
}
