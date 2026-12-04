package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Physical schema characterization: synthetic business rows, no authorization or runtime Apply. */
class RealityW06Sql16PhysicalScopeTest {
    @TempDir lateinit var sandbox: Path

    @Test
    fun commitsBothLedgersAndOneFixtureReceiptOnOneSqlite() {
        val file = migratedFixture()
        open(file).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            db.insertFixturePurchase()
            db.insertFixtureExpense("cash")
            db.execSQL("INSERT INTO apply_attempt VALUES ('probe','fixture-fingerprint','COMMITTED')")
            db.execSQL("INSERT INTO execution_receipt VALUES ('probe-receipt','probe','fixture-fingerprint',1)")
            db.execSQL("COMMIT")
        }
        open(file).use { db ->
            assertEquals(1L, db.count("household_confirmed_purchase"))
            assertEquals(1L, db.count("finance_entry"))
            assertEquals(1L, db.count("apply_attempt"))
            assertEquals(1L, db.count("execution_receipt"))
            assertEquals(125L, db.number("SELECT amount_minor FROM finance_entry WHERE entry_id='expense'"))
            assertEquals(1000L, db.number("SELECT quantity_thousandths FROM household_confirmed_purchase WHERE purchase_ref='purchase'"))
            db.assertNoSideEffects()
        }
    }

    @Test
    fun secondLedgerForeignKeyFailureRollsBackPurchaseAndLeavesNoReceipt() {
        val file = migratedFixture()
        open(file).use { db ->
            db.execSQL("BEGIN IMMEDIATE")
            db.insertFixturePurchase()
            assertEquals(1L, db.count("household_confirmed_purchase"))
            val failure = assertThrows(SQLiteException::class.java) { db.insertFixtureExpense("missing") }
            assertTrue(failure.message.orEmpty().contains("FOREIGN KEY", ignoreCase = true), failure.message)
            db.execSQL("ROLLBACK")
        }
        open(file).use { db ->
            for (table in listOf("household_confirmed_purchase", "finance_entry", "apply_attempt", "execution_receipt")) {
                assertEquals(0L, db.count(table), table)
            }
            db.assertNoSideEffects()
        }
    }

    @Test
    fun sql16CannotInheritEitherLegacyWriter() {
        val file = migratedFixture()
        val gate = SingleProcessMaterialWriteGate()
        val combined = assertThrows(IllegalStateException::class.java) {
            RealityStore(file.toString(), planningStage8 = true, financeActive9 = true,
                materialWriteGate = gate, householdActive16DevReadOnly = { true }).close()
        }
        assertEquals("SQL16 ACTIVE-compatible DEV reader requires exclusive READ_ONLY profile", combined.message)
        RealityStore(file.toString(), planningStage8 = true, materialWriteGate = gate,
            householdActive16DevReadOnly = { true }).use { reality ->
            assertThrows(IllegalStateException::class.java) {
                reality.finance9ActiveDevGrantIssuer("a".repeat(64), "fixture", 1L, { true })
            }
            assertThrows(IllegalStateException::class.java) {
                reality.household12PurchasePersistenceForTrustedDev("local", HouseholdReviewGeneration("fixture", 1L))
            }
        }
        open(file).use {
            assertEquals(16L, it.number("PRAGMA user_version"))
            assertEquals(0L, it.count("finance_apply_grant"))
            assertEquals(0L, it.count("household_confirmed_purchase"))
        }
    }

    private fun migratedFixture(): Path {
        val file = sandbox.resolve("reality.sqlite")
        RealityStore(file.toString(), planningStage8 = true).close()
        open(file).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('cash','Efectivo','ARS','CASH')")
            db.execSQL("INSERT INTO finance_account_opening VALUES ('cash','opening',500)")
            RealityFinance9Schema.installOnStagedEightConnection(db, "w06-sql16-probe", "a".repeat(64), 1L)
            RealityHousehold10Schema.installOnStagedNineConnection(db)
            RealityHousehold11ReceiptSchema.installOnStagedTenConnection(db)
            RealityHousehold12PurchaseSchema.installOnStagedElevenConnection(db)
            RealityHousehold13CompensationSchema.installOnStagedTwelveConnection(db) {}
            RealityHousehold14ReservationSchema.installOnStagedThirteenConnection(db) {}
            RealityHousehold15ConsumptionSchema.installOnStagedFourteenConnection(db) {}
            assertEquals(0L, db.number("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {}
        open(file).use { db ->
            assertEquals(16L, db.number("PRAGMA user_version"))
            assertEquals("wal", db.prepare("PRAGMA journal_mode=WAL").use { check(it.step()); it.getText(0) })
        }
        return file
    }

    private fun open(file: Path): SQLiteConnection =
        BundledSQLiteDriver().open(file.toString()).also { it.execSQL("PRAGMA foreign_keys=ON") }

    private fun SQLiteConnection.insertFixturePurchase() =
        execSQL("INSERT INTO household_confirmed_purchase VALUES ('purchase','item',1000,'UNIT','local',1,'MANUAL_EXPLICIT',1)")

    // Only passed test literals. No caller input or reusable mutation API.
    private fun SQLiteConnection.insertFixtureExpense(account: String) =
        execSQL("INSERT INTO finance_entry VALUES ('expense','$account',125,'EXPENSE','ARS','Compra','Cocina',1,1,NULL)")

    private fun SQLiteConnection.assertNoSideEffects() {
        for (table in listOf("household_stock_receipt", "household_stock_consumption_event", "reality_outbox")) {
            assertEquals(0L, count(table), table)
        }
        assertEquals(0L, number("SELECT count(*) FROM pragma_foreign_key_check"))
    }

    private fun SQLiteConnection.count(table: String): Long = number("SELECT count(*) FROM $table")
    private fun SQLiteConnection.number(sql: String): Long =
        prepare(sql).use { check(it.step()); it.getLong(0) }
}
