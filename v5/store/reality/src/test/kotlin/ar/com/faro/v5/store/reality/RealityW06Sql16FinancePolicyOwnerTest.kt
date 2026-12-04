package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.ApplyAttemptIdentity
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceOperations
import ar.com.faro.v5.store.reality.RealityW06Sql16FinancePolicyOwner.Change
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityW06Sql16FinancePolicyOwnerTest {
    @TempDir lateinit var sandbox: Path
    private val scope = Finance9AclScope("a".repeat(64), "dev-generation", 5L, FinanceOperations.ENTRY_RECORD.value, "cash")
    private val ars = FinanceCurrencyCode.of("ARS")
    private val usd = FinanceCurrencyCode.of("USD")

    @Test fun independentlyAdmitsRevokesAndReissuesWithoutEpochAba() {
        val file = migrated()
        open(file).use {
            val owner = owner(it)
            assertEquals(1L, owner.transition(Change.Admit(null, 500L)))
            assertEquals(1L, owner.currentEpoch())
            assertNull(owner.transition(Change.Admit(null, 600L)))
            assertNull(owner.transition(Change.Revoke(2L)))
            assertEquals(2L, owner.transition(Change.Revoke(1L)))
            assertNull(owner.currentEpoch())
        }
        open(file).use {
            val owner = owner(it)
            assertNull(owner.transition(Change.Admit(1L, 600L)))
            assertNull(owner.transition(Change.Revoke(2L)))
            assertEquals(3L, owner.transition(Change.Admit(2L, 600L)))
            assertNull(owner.transition(Change.Revoke(1L)))
            assertEquals(3L, owner.currentEpoch())
            assertCounters(it, 4L, 3L)
        }
    }

    @Test fun wrongCurrencyForeignGenerationAndExpiryCannotRenewPolicy() {
        val file = migrated()
        open(file).use {
            assertNull(owner(it, currency = usd).transition(Change.Admit(null, 500L)))
            assertNull(owner(it).transition(Change.Admit(null, 99L)))
            assertCounters(it, 1L, 0L)
            val owner = owner(it)
            assertEquals(1L, owner.transition(Change.Admit(null, 200L)))
            assertNull(this.owner(it, key = scope.copy(pointerSequence = 6L)).transition(Change.Revoke(1L)))
            val expired = this.owner(it, clock = { 200L })
            assertNull(expired.currentEpoch())
            assertNull(expired.transition(Change.Admit(null, 400L)))
            assertCounters(it, 2L, 1L)
            assertEquals(1L, it.number("SELECT count(*) FROM finance_acl_policy WHERE policy_epoch=1 AND expires_at_ms=200"))
        }
    }

    @Test fun revokedEpochNoLongerAdmitsTheExistingTransactionGrantBridge() {
        val file = migrated()
        open(file).use { db ->
            val owner = owner(db)
            val epoch = checkNotNull(owner.transition(Change.Admit(null, 500L)))
            assertTrue(probeGrant(db, epoch))
            val tombstone = checkNotNull(owner.transition(Change.Revoke(epoch)))
            assertFalse(probeGrant(db, epoch))
            assertFalse(probeGrant(db, tombstone))
            val restored = checkNotNull(owner.transition(Change.Admit(tombstone, 600L)))
            assertTrue(probeGrant(db, restored))
            assertFalse(probeGrant(db, epoch))
            assertEquals(0L, db.number("SELECT count(*) FROM finance_apply_grant"))
            assertEquals(0L, db.number("SELECT count(*) FROM finance_entry"))
            assertEquals(0L, db.number("SELECT count(*) FROM pragma_foreign_key_check"))
        }
    }

    @Test fun revocationOfAdministrativePermissionBeforeCommitRollsBackAllWrites() {
        val file = migrated()
        open(file).use { db ->
            var checks = 0
            val owner = owner(db, allowed = {
                checks++
                if (checks == 3) {
                    assertEquals(1L, db.number("SELECT count(*) FROM finance_acl_policy"))
                    assertCounters(db, 2L, 1L)
                }
                checks < 3
            })
            assertNull(owner.transition(Change.Admit(null, 500L)))
            assertEquals(3, checks)
        }
        open(file).use { db ->
            assertEquals(0L, db.number("SELECT count(*) FROM finance_acl_policy"))
            assertCounters(db, 1L, 0L)
        }
    }

    @Test fun schemaNineFkOffAndANestedTransactionAreRefusedWithoutTakingOver() {
        val file = migrated()
        open(file).use { db ->
            val owner = owner(db)
            db.execSQL("PRAGMA foreign_keys=OFF")
            assertThrows(IllegalStateException::class.java) { owner.transition(Change.Admit(null, 500L)) }
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("PRAGMA user_version=9")
            assertThrows(IllegalStateException::class.java) { owner.transition(Change.Admit(null, 500L)) }
            db.execSQL("PRAGMA user_version=16")
            db.execSQL("BEGIN IMMEDIATE TRANSACTION")
            db.execSQL("INSERT INTO finance_account VALUES ('outer','Outer fixture','ARS','CASH')")
            assertThrows(RuntimeException::class.java) { owner.transition(Change.Admit(null, 500L)) }
            assertEquals(1L, db.number("SELECT count(*) FROM finance_account WHERE account_id='outer'"))
            db.execSQL("ROLLBACK TRANSACTION")
            assertEquals(0L, db.number("SELECT count(*) FROM finance_account WHERE account_id='outer'"))
            assertEquals(0L, db.number("SELECT count(*) FROM finance_acl_policy"))
            assertCounters(db, 1L, 0L)
        }
    }

    private fun probeGrant(db: SQLiteConnection, epoch: Long): Boolean {
        val identity = ApplyAttemptIdentity(TransactionId("attempt"), PlanFingerprint("b".repeat(64)))
        db.execSQL("BEGIN IMMEDIATE TRANSACTION")
        return try {
            db.prepare("INSERT INTO apply_attempt VALUES (?,?,'PREPARED')").use {
                it.bindText(1, identity.transactionId.value)
                it.bindText(2, identity.planFingerprint.value)
                check(!it.step())
            }
            val bridge = RealityW06Sql16FinanceGrant(db) { assertEquals(identity, it) }
            bridge.reserve(RealityW06Sql16FinanceGrant.Claim(scope, epoch, "probe", "w06:" + "c".repeat(64), identity, 100L, 190L))
        } finally {
            db.execSQL("ROLLBACK TRANSACTION")
        }
    }

    private fun owner(
        db: SQLiteConnection, key: Finance9AclScope = scope, currency: FinanceCurrencyCode = ars,
        clock: () -> Long = { 100L }, allowed: (Change) -> Boolean = { true },
    ) = RealityW06Sql16FinancePolicyOwner(db, key, currency, {}, allowed, clock) {
        throw AssertionError("unexpected quarantine", it)
    }

    private fun assertCounters(db: SQLiteConnection, epoch: Long, revision: Long) {
        assertEquals(epoch, db.number("SELECT next_policy_epoch FROM finance_acl_state"))
        assertEquals(revision, db.number("SELECT policy_revision FROM finance_acl_state"))
    }

    private fun open(file: Path) = BundledSQLiteDriver().open(file.toString()).also { it.execSQL("PRAGMA foreign_keys=ON") }
    private fun SQLiteConnection.number(sql: String) = prepare(sql).use { check(it.step()); it.getLong(0) }

    private fun migrated(): Path {
        val file = sandbox.resolve("finance-policy.sqlite")
        RealityStore(file.toString(), planningStage8 = true).close()
        open(file).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('cash','Efectivo','ARS','CASH')")
            RealityFinance9Schema.installOnStagedEightConnection(db, "w06-policy", "d".repeat(64), 1L)
            RealityHousehold10Schema.installOnStagedNineConnection(db)
            RealityHousehold11ReceiptSchema.installOnStagedTenConnection(db)
            RealityHousehold12PurchaseSchema.installOnStagedElevenConnection(db)
            RealityHousehold13CompensationSchema.installOnStagedTwelveConnection(db) {}
            RealityHousehold14ReservationSchema.installOnStagedThirteenConnection(db) {}
            RealityHousehold15ConsumptionSchema.installOnStagedFourteenConnection(db) {}
            assertEquals(0L, db.number("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {}
        return file
    }
}
