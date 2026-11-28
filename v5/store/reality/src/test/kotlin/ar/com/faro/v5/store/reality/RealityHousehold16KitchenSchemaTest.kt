package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit.UNIT
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityHousehold16KitchenSchemaTest {
    @TempDir lateinit var root: Path

    @Test
    fun migratesOnlyTheReplicaAndPreservesStockHistoryAndReceipts() {
        val source = sealedFifteen()
        val original = Files.readAllBytes(source)
        val oldSchema = open(source).use { it.existingSchema() }
        val target = Files.copy(source, root.resolve("copy.db"))
        migrate(target)
        open(target).use {
            assertEquals(16L, it.scalar("PRAGMA user_version"))
            assertEquals(oldSchema, it.existingSchema())
            assertEquals(1L, it.scalar("SELECT count(*) FROM execution_receipt"))
            assertEquals(1L, it.scalar("SELECT count(*) FROM household_stock_receipt"))
            assertEquals(1000L, it.scalar("SELECT quantity_thousandths FROM household_stock_consumption_event"))
            assertEquals(500L, it.scalar("SELECT amount_minor FROM finance_account_opening"))
            RealityHousehold16KitchenSchema.requireEmptyStage(it)
        }
        assertArrayEquals(original, Files.readAllBytes(source))
    }

    @Test
    fun typedIngredientsRejectUnknownUnitAndNonpositiveOrFractionalQuantities() {
        withStage {
            seedRecipe()
            for (invalid in listOf("'CUP',1000", "'GRAM',0", "'GRAM',1.5", "'GRAM',2147483648")) {
                rejects("INSERT INTO household_kitchen_recipe_ingredient VALUES ('r1','human','SAVE',0,'item',$invalid,NULL)")
            }
            execSQL("INSERT INTO household_kitchen_recipe_ingredient VALUES ('r1','human','SAVE',0,'item','GRAM',10,NULL)")
            assertEquals(10L, scalar("SELECT quantity_thousandths FROM household_kitchen_recipe_ingredient"))
        }
    }

    @Test
    fun rejectsRepeatedEventRevisionAndCommitEvenViaReplace() {
        withStage {
            seedRecipe()
            rejects(recipeSql("r1", 2, "tx-other"))
            rejects(recipeSql("different", 1, "tx-other"))
            rejects(recipeSql("different", 2, "tx-r1"))
            rejects(recipeSql("different", 1, "tx-other").replace("INSERT", "INSERT OR REPLACE"))
            assertEquals(1L, scalar("SELECT count(*) FROM household_kitchen_recipe_revision"))
        }
    }

    @Test
    fun refusesCrossPrincipalOrMissingRecipeReferences() {
        withStage {
            seedRecipe()
            for ((recipe, principal) in listOf("r1" to "other", "missing" to "human")) {
                rejects("INSERT INTO household_kitchen_recipe_ingredient VALUES ('$recipe','$principal','SAVE',0,'item','UNIT',1000,NULL)")
                rejects("INSERT INTO household_kitchen_meal_event VALUES ('m1','meal','$principal',1,'PLAN','$recipe','SAVE',1000,2,'fixture')")
            }
        }
    }

    @Test
    fun rejectsChangingOrDeletingKitchenHistory() {
        withStage {
            seedRecipe()
            rejects("UPDATE household_kitchen_recipe_revision SET title='Changed'")
            rejects("DELETE FROM household_kitchen_recipe_revision")
            assertEquals(1L, scalar("SELECT count(*) FROM household_kitchen_recipe_revision"))
        }
    }

    @Test
    fun rejectsUnverifiedStockEventsAndLeftoversWithoutPreparation() {
        withStage {
            seedRecipe()
            syntheticCommit("tx-prep")
            execSQL("INSERT INTO household_kitchen_preparation_event VALUES ('p1','human','PREPARED','r1','SAVE',NULL,'PLAN',NULL,'PREPARED',2,'tx-prep')")
            rejects("INSERT INTO household_kitchen_preparation_consumption VALUES ('missing','p1','human','PREPARED')")
            rejects("INSERT INTO household_kitchen_prepared_food_event VALUES ('left','missing','human','PREPARED','CONFIRM_LEFTOVER',NULL,'UNIT',1000,1,'fixture')")
            execSQL("INSERT INTO household_kitchen_preparation_consumption VALUES ('consume','p1','human','PREPARED')")
            assertEquals(1L, scalar("SELECT count(*) FROM household_kitchen_preparation_consumption"))
        }
    }

    @Test
    fun defersReceiptReferenceUntilCommitAndRejectsMissingReceipt() {
        withStage {
            execSQL("BEGIN IMMEDIATE")
            execSQL(recipeSql("missing-receipt", 1, "missing"))
            rejects("COMMIT")
            execSQL("ROLLBACK")
            assertEquals(0L, scalar("SELECT count(*) FROM household_kitchen_recipe_revision"))
            execSQL("BEGIN IMMEDIATE")
            execSQL(recipeSql("paired-receipt", 1, "paired"))
            syntheticCommit("paired")
            execSQL("COMMIT")
            assertEquals(1L, scalar("SELECT count(*) FROM household_kitchen_recipe_revision"))
        }
    }

    @Test
    fun kitchenDefinitionsHaveNoMoneyOrPurchaseMutation() {
        withStage {
            val violations = scalar(
                "SELECT count(*) FROM sqlite_schema WHERE name GLOB 'household_kitchen_*' " +
                    "AND (lower(sql) LIKE '%finance_%' OR lower(sql) LIKE '%payment%')",
            )
            assertEquals(0L, violations)
            assertEquals(500L, scalar("SELECT amount_minor FROM finance_account_opening"))
        }
    }

    @Test
    fun rejectsCorruptAliasedSidecarAndWrongVersionInputs() {
        val source = sealedFifteen()
        val alias = Files.createSymbolicLink(root.resolve("alias.db"), source)
        assertThrows(IllegalStateException::class.java) { migrate(alias) }
        val sidecar = Files.createFile(root.resolve("stage.db-wal"))
        assertThrows(IllegalStateException::class.java) { migrate(source) }
        Files.delete(sidecar)
        val corrupt = Files.writeString(root.resolve("corrupt.db"), "not sqlite")
        assertThrows(SQLiteException::class.java) { migrate(corrupt) }
        open(source).use { it.execSQL("PRAGMA user_version = 14") }
        assertThrows(IllegalStateException::class.java) { migrate(source) }
    }

    @Test
    fun allowsAnIdempotentReopenOfTheEmptyStagedSchema() {
        val file = sealedFifteen()
        migrate(file)
        val bytes = Files.readAllBytes(file)
        migrate(file)
        assertArrayEquals(bytes, Files.readAllBytes(file))
    }

    @Test
    fun detectsTamperingAndComputesStableSchemaFingerprint() {
        val file = sealedFifteen()
        migrate(file)
        val fingerprint = open(file).use(RealityHousehold16KitchenSchema::schemaFingerprint)
        assertTrue(fingerprint.matches(Regex("[a-f0-9]{64}")))
        open(file).use {
            assertEquals(fingerprint, RealityHousehold16KitchenSchema.schemaFingerprint(it))
            it.execSQL("DROP TRIGGER household_kitchen_recipe_revision_delete_guard")
        }
        assertThrows(IllegalStateException::class.java) { migrate(file) }
    }

    @Test
    fun rollsBackDefinitionsAndVersionWhenStageLeaseIsRevoked() {
        val file = sealedFifteen()
        var checks = 0
        val revoked = assertThrows(IllegalStateException::class.java) {
            RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {
                check(++checks == 1) { "revoked lease" }
            }
        }
        assertEquals("revoked lease", revoked.message)
        open(file).use {
            assertEquals(15L, it.scalar("PRAGMA user_version"))
            assertEquals(0L, it.scalar("SELECT count(*) FROM sqlite_schema WHERE name GLOB 'household_kitchen_*'"))
            assertEquals(1L, it.scalar("SELECT count(*) FROM household_stock_consumption_event"))
        }
    }

    @Test
    fun readsExactLegacyProjectionsFromPopulatedSealedSql16() {
        val source = sealedFifteen()
        val original = Files.readAllBytes(source)
        val stage = Files.copy(source, root.resolve("readback.db"))
        migrate(stage)
        open(stage).use { it.seedRecipe() }
        val beforeRead = Files.readAllBytes(stage)

        assertEquals(RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageFifteen(source) {},
            RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {})
        assertEquals(RealityHousehold11NeedsRowsPort.readTrustedSealedStageFifteen(source),
            RealityHousehold11NeedsRowsPort.readTrustedSealedStageSixteen(stage) {})
        assertEquals(RealityFinance9SealedReadPort.readTrustedSealedStage15(source),
            RealityFinance9SealedReadPort.readTrustedSealedStage16(stage) {})
        assertEquals(16L, RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(stage))
        assertArrayEquals(beforeRead, Files.readAllBytes(stage))
        assertArrayEquals(original, Files.readAllBytes(source))
        assertTrue(Files.notExists(stage.resolveSibling(stage.fileName.toString() + "-wal")))
        assertTrue(Files.notExists(stage.resolveSibling(stage.fileName.toString() + "-shm")))
    }

    @Test
    fun keepsTheSql15AndSql16ReadEntrypointsVersionExact() {
        val source = sealedFifteen()
        val stage = Files.copy(source, root.resolve("readback.db"))
        migrate(stage)
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageFifteen(stage) {}
        }
        assertThrows(IllegalStateException::class.java) { RealityHousehold11NeedsRowsPort.readTrustedSealedStageFifteen(stage) }
        assertThrows(IllegalStateException::class.java) { RealityFinance9SealedReadPort.readTrustedSealedStage15(stage) }
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(source) {}
        }
        assertThrows(IllegalStateException::class.java) { RealityHousehold11NeedsRowsPort.readTrustedSealedStageSixteen(source) {} }
        assertThrows(IllegalStateException::class.java) { RealityFinance9SealedReadPort.readTrustedSealedStage16(source) {} }
    }

    @Test
    fun refusesLegacyReadbackThroughACorruptSql16KitchenSchema() {
        val stage = sealedFifteen()
        migrate(stage)
        open(stage).use { it.execSQL("DROP TRIGGER household_kitchen_recipe_revision_delete_guard") }
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {}
        }
        assertThrows(IllegalStateException::class.java) { RealityHousehold11NeedsRowsPort.readTrustedSealedStageSixteen(stage) {} }
        assertThrows(IllegalStateException::class.java) { RealityFinance9SealedReadPort.readTrustedSealedStage16(stage) {} }
    }

    @Test
    fun refusesRevokedLeasesAndUnsealedSql16AtReadback() {
        val stage = sealedFifteen()
        migrate(stage)
        val readers: List<((() -> Unit) -> Any)> = listOf(
            { lease -> RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage, lease) },
            { lease -> RealityHousehold11NeedsRowsPort.readTrustedSealedStageSixteen(stage, lease) },
            { lease -> RealityFinance9SealedReadPort.readTrustedSealedStage16(stage, lease) },
        )
        for (read in readers) {
            var checks = 0
            val revoked = assertThrows(IllegalStateException::class.java) {
                read { check(++checks == 1) { "revoked readback lease" } }
            }
            assertEquals("revoked readback lease", revoked.message)
        }
        val sidecar = Files.createFile(stage.resolveSibling(stage.fileName.toString() + "-wal"))
        try {
            for (read in readers) assertThrows(IllegalStateException::class.java) { read {} }
        } finally {
            Files.delete(sidecar)
        }
    }

    @Test
    fun restoresSixKitchenTablesAtomicallyAndRetriesByEquality() {
        val stage = stagedKitchenWithReceipts()
        val rows = kitchenRows()
        val stock = RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {}
        val port = RealityHousehold16KitchenRowsPort

        assertEquals(RealityHousehold16KitchenRestoreDisposition.INSTALLED,
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {})
        val beforeRetry = Files.readAllBytes(stage)
        assertEquals(rows, port.captureTrustedSealedStageSixteen(stage) {})
        assertEquals(RealityHousehold16KitchenRestoreDisposition.ALREADY_PRESENT,
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {})
        assertEquals(stock, RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {})
        assertArrayEquals(beforeRetry, Files.readAllBytes(stage))
        open(stage).use { assertEquals(5L, it.scalar("SELECT count(*) FROM execution_receipt")) }
    }

    @Test
    fun rollsBackAllSectionsIfAKitchenReceiptIsMissingOrNotCommitted() {
        val stage = stagedKitchenWithReceipts()
        val rows = kitchenRows()
        val port = RealityHousehold16KitchenRowsPort

        val noReceipt = rows.copy(preparedFood = rows.preparedFood.map { it.copy(transactionRef = "missing") })
        assertThrows(IllegalStateException::class.java) {
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, noReceipt) {}
        }
        open(stage).use { it.execSQL("UPDATE apply_attempt SET state='PREPARED' WHERE transaction_id='food-tx'") }
        assertThrows(IllegalStateException::class.java) {
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {}
        }
        assertEquals(Household16KitchenBackupRows(), port.captureTrustedSealedStageSixteen(stage) {})
    }

    @Test
    fun rejectsDifferentOrPartialKitchenWithoutMaterializingTheRemainingRows() {
        val stage = stagedKitchenWithReceipts()
        open(stage).use { it.seedRecipe() }
        val port = RealityHousehold16KitchenRowsPort
        val partial = port.captureTrustedSealedStageSixteen(stage) {}
        assertEquals(1, partial.recipes.size)
        assertThrows(IllegalStateException::class.java) {
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, kitchenRows()) {}
        }
        assertEquals(partial, port.captureTrustedSealedStageSixteen(stage) {})
    }

    @Test
    fun revokingStageLeaseBeforeCommitRollsBackEveryKitchenTable() {
        val stage = stagedKitchenWithReceipts()
        val port = RealityHousehold16KitchenRowsPort
        var calls = 0
        val failure = assertThrows(IllegalStateException::class.java) {
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, kitchenRows()) {
                check(++calls < 3) { "lease revoked before kitchen commit" }
            }
        }
        assertEquals("lease revoked before kitchen commit", failure.message)
        assertEquals(Household16KitchenBackupRows(), port.captureTrustedSealedStageSixteen(stage) {})
    }

    @Test
    fun rejectsAnInventedStockEventAndDoesNotAdmitSql15ThroughTheKitchenPort() {
        val stage = stagedKitchenWithReceipts()
        val port = RealityHousehold16KitchenRowsPort
        val rows = kitchenRows()
        val invented = rows.copy(consumptionLinks = rows.consumptionLinks.map { it.copy(stockEventRef = "unknown") })
        assertThrows(SQLiteException::class.java) {
            port.restoreOrVerifyTrustedSealedStageSixteen(stage, invented) {}
        }
        assertEquals(Household16KitchenBackupRows(), port.captureTrustedSealedStageSixteen(stage) {})
        val oldFile = open(root.resolve("wrong-version.db")).use { db ->
            db.execSQL("PRAGMA user_version=15")
            root.resolve("wrong-version.db")
        }
        assertThrows(IllegalStateException::class.java) { port.captureTrustedSealedStageSixteen(oldFile) {} }
    }

    @Test
    fun populatedSql16ResumeRequiresExactSixSectionsWithoutRewriting() {
        val stage = stagedKitchenWithReceipts()
        val rows = kitchenRows()
        RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {}
        val before = Files.readAllBytes(stage)
        val stock = RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {}

        assertThrows(IllegalStateException::class.java) { migrate(stage) }
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(stage, rows) {}
        assertArrayEquals(before, Files.readAllBytes(stage))
        assertEquals(stock, RealityHousehold15ConsumptionRowsPort.captureTrustedSealedStageSixteen(stage) {})
        assertEquals(rows, RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(stage) {})
    }

    @Test
    fun populatedSql16ResumeRejectsDifferentOrIncompleteRowsWithoutRepair() {
        val stage = stagedKitchenWithReceipts()
        val rows = kitchenRows()
        RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {}
        val before = Files.readAllBytes(stage)
        for (different in listOf(Household16KitchenBackupRows(), rows.copy(meals = emptyList()))) {
            assertThrows(IllegalStateException::class.java) {
                RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(stage, different) {}
            }
            assertArrayEquals(before, Files.readAllBytes(stage))
        }
        assertEquals(rows, RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(stage) {})
    }

    @Test
    fun populatedSql16ResumeRejectsRevokedLeaseAndNonCommittedReceipt() {
        val stage = stagedKitchenWithReceipts()
        val rows = kitchenRows()
        RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(stage, rows) {}
        val before = Files.readAllBytes(stage)
        var calls = 0
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(stage, rows) {
                check(++calls < 3) { "SQL16 resume lease revoked" }
            }
        }
        assertArrayEquals(before, Files.readAllBytes(stage))
        open(stage).use { it.execSQL("UPDATE apply_attempt SET state='PREPARED' WHERE transaction_id='food-tx'") }
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(stage, rows) {}
        }
        open(stage).use { assertEquals(1L, it.scalar("SELECT count(*) FROM household_kitchen_prepared_food_event")) }
    }

    private fun stagedKitchenWithReceipts(): Path {
        val file = sealedFifteen()
        migrate(file)
        open(file).use { db ->
            for (transaction in listOf("recipe-tx", "meal-tx", "prep-tx", "food-tx")) db.syntheticCommit(transaction)
            assertEquals(0L, db.scalar("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        return file
    }

    private fun kitchenRows() = Household16KitchenBackupRows(
        recipes = listOf(KitchenRecipeRow("r", "recipe", "human", 1, KitchenRecipeChange.SAVE, "Soup", 2, "recipe-tx")),
        ingredients = listOf(KitchenIngredientRow("r", "human", 0, "item", UNIT, 1000, "purchase")),
        meals = listOf(KitchenMealRow("m", "meal", "human", 1, KitchenMealChange.PLAN, "r", 0, 2, "meal-tx")),
        preparations = listOf(KitchenPreparationRow(
            "p", "human", KitchenPreparationChange.PREPARED, "r", "m", null, 2, "prep-tx",
        )),
        consumptionLinks = listOf(KitchenConsumptionLink("consume", "p", "human", KitchenPreparationChange.PREPARED)),
        preparedFood = listOf(KitchenPreparedFoodRow(
            "food", "p", "human", KitchenFoodChange.CONFIRM_LEFTOVER, null, UNIT, 500, 1, "food-tx",
        )),
    )

    private fun withStage(block: SQLiteConnection.() -> Unit) {
        val file = sealedFifteen()
        migrate(file)
        open(file).use(block)
    }

    private fun migrate(file: Path) {
        RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(file) {}
    }

    private fun sealedFifteen(): Path {
        val file = root.resolve("stage.db")
        RealityStore(file.toString(), planningStage8 = true).close()
        open(file).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('acct','Efectivo','ARS','CASH')")
            db.execSQL("INSERT INTO finance_account_opening VALUES ('acct','opening',500)")
            RealityFinance9Schema.installOnStagedEightConnection(db, "w05-a3a1a", "a".repeat(64), 1L)
            RealityHousehold10Schema.installOnStagedNineConnection(db)
            RealityHousehold11ReceiptSchema.installOnStagedTenConnection(db)
            RealityHousehold12PurchaseSchema.installOnStagedElevenConnection(db)
            db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('purchase','item',10000,'UNIT','human',1,'MANUAL_EXPLICIT',1)")
            db.execSQL("INSERT INTO household_stock_receipt VALUES ('r7','i7','purchase','item',7000,'UNIT',0,20,1)")
            db.execSQL("UPDATE household_stock_receipt_state SET revision=1")
            RealityHousehold13CompensationSchema.installOnStagedTwelveConnection(db) {}
            RealityHousehold14ReservationSchema.installOnStagedThirteenConnection(db) {}
            RealityHousehold15ConsumptionSchema.installOnStagedFourteenConnection(db) {}
            db.execSQL("INSERT INTO household_stock_consumption_event VALUES ('consume','consume-key','CONSUME','consume','item','UNIT',1000,'human','purchase',NULL,50,60,2)")
            db.syntheticCommit("fixture")
            assertEquals(0L, db.scalar("PRAGMA wal_checkpoint(TRUNCATE)"))
        }
        return file
    }

    private fun open(file: Path): SQLiteConnection =
        BundledSQLiteDriver().open(file.toString()).also { it.execSQL("PRAGMA foreign_keys=ON") }

    /** Synthetic rows for testing SQL constraints only. No claim of a runtime Apply. */
    private fun SQLiteConnection.syntheticCommit(id: String) {
        execSQL("INSERT INTO apply_attempt VALUES ('$id','fingerprint-$id','COMMITTED')")
        execSQL("INSERT INTO execution_receipt VALUES ('receipt-$id','$id','fingerprint-$id',1)")
    }

    private fun SQLiteConnection.seedRecipe() {
        syntheticCommit("tx-r1")
        execSQL(recipeSql("r1", 1, "tx-r1"))
    }

    private fun recipeSql(id: String, revision: Int, transaction: String) =
        "INSERT INTO household_kitchen_recipe_revision VALUES ('$id','recipe','human',$revision,'SAVE','Soup',2,'$transaction')"

    private fun SQLiteConnection.rejects(sql: String) {
        assertThrows(SQLiteException::class.java) { execSQL(sql) }
    }

    private fun SQLiteConnection.scalar(sql: String): Long = prepare(sql).use {
        check(it.step())
        it.getLong(0)
    }

    private fun SQLiteConnection.existingSchema(): Map<String, String> = prepare(
        "SELECT name, sql FROM sqlite_schema WHERE sql IS NOT NULL AND name NOT GLOB 'household_kitchen_*'",
    ).use { rows ->
        buildMap { while (rows.step()) put(rows.getText(0), rows.getText(1)) }
    }
}
