package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.ApplyAttemptIdentity
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.kernel.contracts.ReceiptId
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.finance.api.FinanceOperations
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityW06Sql16FinanceGrantTest {
    @TempDir lateinit var root: Path

    private val scope = Finance9AclScope("a".repeat(64), "generation", 7L, FinanceOperations.ENTRY_RECORD.value, "cash")
    private val identity = ApplyAttemptIdentity(TransactionId("attempt"), PlanFingerprint("b".repeat(64)))
    private val receipt = ExecutionReceipt(ReceiptId("receipt"), identity.transactionId, identity.planFingerprint)
    private val claim = RealityW06Sql16FinanceGrant.Claim(scope, 11L, "grant", "w06:" + "c".repeat(64), identity, 100L, 200L)

    @Test
    fun spendsTheExactGrantOnceAgainstOneDurableReceipt() {
        val file = fixture()
        open(file).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            val grant = primitive(db)
            assertTrue(grant.reserve(claim))
            assertFalse(grant.reserve(claim.copy(grantId = "replay")))
            assertFalse(grant.consume(claim, receipt, 150L))
            db.recordFixtureReceipt()
            assertTrue(grant.consume(claim, receipt, 150L))
            assertFalse(grant.consume(claim, receipt, 150L))
            db.execSQL("COMMIT")
        }
        open(file).use { db ->
            assertEquals(1L, db.integer("SELECT count(*) FROM finance_apply_grant WHERE receipt_id='receipt' AND used_at_ms=150"))
            assertEquals(1L, db.integer("SELECT count(*) FROM execution_receipt"))
            assertEquals(1L, db.integer("SELECT count(*) FROM finance_acl_policy WHERE policy_epoch=11 AND revoked=0"))
        }
    }

    @Test
    fun rejectsRevokedOrMismatchedOrExpiredPolicyWithoutReissuingIt() {
        val file = fixture()
        open(file).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            val grant = primitive(db)
            for (denied in listOf(
                claim.copy(policyEpoch = 12L),
                claim.copy(key = scope.copy(pointerSequence = 8L)),
                claim.copy(key = scope.copy(generationId = "foreign")),
                claim.copy(key = scope.copy(principalHash = "d".repeat(64))),
                claim.copy(key = scope.copy(objectScope = "foreign")),
                claim.copy(issuedAt = 299L, expiresAt = 301L),
            )) assertFalse(grant.reserve(denied))
            db.execSQL("UPDATE finance_acl_policy SET revoked=1 WHERE policy_epoch=11")
            assertFalse(grant.reserve(claim))
            db.execSQL("COMMIT")
        }
        open(file).use { db ->
            assertEquals(0L, db.integer("SELECT count(*) FROM finance_apply_grant"))
            assertEquals(1L, db.integer("SELECT count(*) FROM finance_acl_policy WHERE policy_epoch=11 AND revoked=1"))
        }
    }

    @Test
    fun policyChangeAtFinalGateRejectsAndRollsBackBothLedgerFixtures() {
        val file = fixture()
        open(file).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            val grant = primitive(db)
            assertTrue(grant.reserve(claim))
            db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('purchase','item',1000,'UNIT','local',1,'MANUAL_EXPLICIT',1)")
            db.execSQL("INSERT INTO finance_entry VALUES ('expense','cash',125,'EXPENSE','ARS','Compra','Cocina',1,1,NULL)")
            db.recordFixtureReceipt()
            // Same-transaction fault injection, not a claim about cross-process revocation.
            db.execSQL("UPDATE finance_acl_policy SET policy_epoch=12, revoked=1")
            assertFalse(grant.consume(claim, receipt, 150L))
            db.execSQL("ROLLBACK")
        }
        open(file).use { db ->
            for (table in listOf("household_confirmed_purchase", "finance_entry", "execution_receipt", "finance_apply_grant")) {
                assertEquals(0L, db.integer("SELECT count(*) FROM $table"), table)
            }
            assertEquals(1L, db.integer("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
    }

    @Test
    fun refusesWrongReceiptWrongIntentAndExpiredGrant() {
        open(fixture()).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            val grant = primitive(db)
            assertTrue(grant.reserve(claim))
            db.recordFixtureReceipt()
            assertFalse(grant.consume(claim, receipt.copy(receiptId = ReceiptId("unknown")), 150L))
            assertFalse(grant.consume(claim, receipt.copy(planFingerprint = PlanFingerprint("d".repeat(64))), 150L))
            assertFalse(grant.consume(claim.copy(intentKey = "w06:" + "d".repeat(64)), receipt, 150L))
            assertFalse(grant.consume(claim, receipt, 200L))
            assertEquals(1L, db.integer("SELECT count(*) FROM finance_apply_grant WHERE receipt_id IS NULL"))
            db.execSQL("ROLLBACK")
        }
    }

    @Test
    fun refusesForeignScopeWrongSchemaAndUnenforcedForeignKeys() {
        open(fixture()).use { db ->
            assertThrows(IllegalStateException::class.java) {
                RealityW06Sql16FinanceGrant(db) { error("foreign transaction") }.reserve(claim)
            }
            db.execSQL("PRAGMA user_version=9")
            assertThrows(IllegalStateException::class.java) { primitive(db).reserve(claim) }
            db.execSQL("PRAGMA user_version=16")
            db.execSQL("PRAGMA foreign_keys=OFF")
            assertThrows(IllegalStateException::class.java) { primitive(db).reserve(claim) }
            assertEquals(0L, db.integer("SELECT count(*) FROM finance_apply_grant"))
        }
    }

    private fun primitive(db: SQLiteConnection) = RealityW06Sql16FinanceGrant(db) { id ->
        check(id === identity)
    }

    private fun SQLiteConnection.recordFixtureReceipt() {
        execSQL("UPDATE apply_attempt SET state='COMMITTED' WHERE transaction_id='attempt'")
        prepare("INSERT INTO execution_receipt VALUES ('receipt','attempt',?,150)").use {
            it.bindText(1, identity.planFingerprint.value)
            check(!it.step())
        }
    }

    private fun fixture(): Path {
        val file = root.resolve("isolated.sqlite")
        RealityStore(file.toString(), planningStage8 = true).close()
        open(file).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('cash','Efectivo','ARS','CASH')")
            db.execSQL("INSERT INTO finance_account_opening VALUES ('cash','opening',500)")
            RealityFinance9Schema.installOnStagedEightConnection(db, "w06-finance-fixture", "a".repeat(64), 1L)
            RealityHousehold10Schema.installOnStagedNineConnection(db)
            RealityHousehold11ReceiptSchema.installOnStagedTenConnection(db)
            RealityHousehold12PurchaseSchema.installOnStagedElevenConnection(db)
            RealityHousehold13CompensationSchema.installOnStagedTwelveConnection(db) {}
            RealityHousehold14ReservationSchema.installOnStagedThirteenConnection(db) {}
            RealityHousehold15ConsumptionSchema.installOnStagedFourteenConnection(db) {}
            assertEquals(0L, db.integer("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {}
        open(file).use { db ->
            db.prepare("INSERT INTO finance_acl_policy VALUES (?,'generation',7,'finance.entry.record','cash',11,0,300)").use {
                it.bindText(1, scope.principalHash)
                check(!it.step())
            }
            db.prepare("INSERT INTO apply_attempt VALUES ('attempt',?,'PREPARED')").use {
                it.bindText(1, identity.planFingerprint.value)
                check(!it.step())
            }
        }
        return file
    }

    private fun open(file: Path): SQLiteConnection =
        BundledSQLiteDriver().open(file.toString()).also { it.execSQL("PRAGMA foreign_keys=ON") }

    private fun SQLiteConnection.integer(sql: String): Long =
        prepare(sql).use { check(it.step()); it.getLong(0) }
}
