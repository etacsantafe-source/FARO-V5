package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
import androidx.sqlite.execSQL
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import java.nio.file.Path
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

enum class RealityHousehold16KitchenRestoreDisposition { INSTALLED, ALREADY_PRESENT }

/** Generation must supply the authenticated rows and exclusive, inactive stage fence. */
object RealityHousehold16KitchenRowsPort {
    private const val RECIPE = "household_kitchen_recipe_revision"
    private const val INGREDIENT = "household_kitchen_recipe_ingredient"
    private const val MEAL = "household_kitchen_meal_event"
    private const val PREPARATION = "household_kitchen_preparation_event"
    private const val CONSUMPTION = "household_kitchen_preparation_consumption"
    private const val FOOD = "household_kitchen_prepared_food_event"
    private const val MAX_ROWS = 8192
    private const val MAX_SECTION_BYTES = 4 * 1024 * 1024

    fun captureTrustedSealedStageSixteen(
        file: Path,
        requireExclusiveStage: () -> Unit,
    ): Household16KitchenBackupRows {
        requireExclusiveStage()
        val path = sealedPath(file)
        return BundledSQLiteDriver().open(
            path.toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI,
        ).trackBundledResources().use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.transaction("BEGIN DEFERRED") {
                capture(db).also { requireExclusiveStage() }
            }
        }
    }

    /**
     * C4J2R: borrowed, read-only WAL-aware candidate inspection. Unlike the
     * sealed archive reader above this NEVER passes immutable=1, since a live
     * selected generation could have committed WAL frames. No connection,
     * write capability or Kitchen apply authority escapes this call.
     */
    fun captureCandidateWalAwareReadOnly(
        file: Path,
        assertLeasedAndPinned: () -> Unit,
    ): Household16KitchenBackupRows {
        assertLeasedAndPinned()
        val path = file.toAbsolutePath().normalize()
        check(path == file.toAbsolutePath() && Files.isRegularFile(path, NOFOLLOW_LINKS) &&
            !Files.isSymbolicLink(path) &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L) {
            "SQL16 candidate requires an unaliased single-link Reality file"
        }
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val sidecar = path.resolveSibling(path.fileName.toString() + suffix)
            check(Files.notExists(sidecar, NOFOLLOW_LINKS) ||
                (Files.isRegularFile(sidecar, NOFOLLOW_LINKS) && !Files.isSymbolicLink(sidecar) &&
                    (Files.getAttribute(sidecar, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)) {
                "SQL16 candidate rejects a linked or non-regular SQLite sidecar"
            }
        }
        return BundledSQLiteDriver().open(
            path.toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
        ).trackBundledResources().use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("PRAGMA query_only=ON")
            db.transaction("BEGIN DEFERRED") {
                assertLeasedAndPinned()
                check(db.prepare("PRAGMA user_version").use {
                    it.step() && it.getLong(0) == 16L
                }) { "SQL16 candidate requires exact schema16" }
                check(db.prepare("PRAGMA quick_check").use {
                    it.step() && it.getText(0) == "ok" && !it.step()
                }) { "SQL16 candidate integrity check failed" }
                capture(db).also { assertLeasedAndPinned() }
            }
        }
    }

    fun restoreOrVerifyTrustedSealedStageSixteen(
        file: Path,
        rows: Household16KitchenBackupRows,
        requireExclusiveStage: () -> Unit,
    ): RealityHousehold16KitchenRestoreDisposition {
        val wanted = rows.copy(
            recipes = boundedCopy(rows.recipes), ingredients = boundedCopy(rows.ingredients),
            meals = boundedCopy(rows.meals), preparations = boundedCopy(rows.preparations),
            consumptionLinks = boundedCopy(rows.consumptionLinks), preparedFood = boundedCopy(rows.preparedFood),
        )
        requireExclusiveStage()
        val path = sealedPath(file)
        val disposition = BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
            .use { db ->
                db.execSQL("PRAGMA foreign_keys=ON")
                db.execSQL("PRAGMA synchronous=FULL")
                db.prepare("PRAGMA journal_mode").use {
                    check(it.step() && it.getText(0) == "wal") { "Kitchen restore requires WAL" }
                }
                val restored = db.transaction("BEGIN IMMEDIATE") {
                    val current = capture(db)
                    requireExclusiveStage()
                    if (current == wanted) {
                        RealityHousehold16KitchenRestoreDisposition.ALREADY_PRESENT
                    } else {
                        check(current == Household16KitchenBackupRows()) { "SQL16 Kitchen already contains different rows" }
                        val history = RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db)
                        insert(db, wanted)
                        check(capture(db) == wanted) { "SQL16 Kitchen readback differs from incoming rows" }
                        check(RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(db) == history) {
                            "SQL16 Kitchen restore changed legacy stock"
                        }
                        requireExclusiveStage()
                        RealityHousehold16KitchenRestoreDisposition.INSTALLED
                    }
                }
                db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                    check(it.step() && it.getLong(0) == 0L) { "SQL16 Kitchen committed but WAL checkpoint is busy" }
                }
                restored
            }
        check(captureTrustedSealedStageSixteen(path, requireExclusiveStage) == wanted) {
            "Closed SQL16 Kitchen readback differs"
        }
        return disposition
    }

    private fun sealedPath(file: Path): Path {
        check(file.toAbsolutePath() == file.toAbsolutePath().normalize()) { "SQL16 rejects aliased stage paths" }
        return Household11ReceiptRowsSql.checkFile(file)
    }

    /** SQL16 ACTIVE-compatible DEV reader; caller owns the SQLite transaction and lease. */
    internal fun captureConnectionForActiveReadOnly(db: SQLiteConnection): Household16KitchenBackupRows =
        capture(db)

    private fun capture(db: SQLiteConnection): Household16KitchenBackupRows {
        RealityHousehold16KitchenSchema.requireDefinitions(db)
        db.prepare("PRAGMA foreign_key_check").use { check(!it.step()) { "SQL16 Kitchen foreign-key failure" } }
        val transactionTables = listOf(RECIPE, MEAL, PREPARATION, FOOD)
        for (table in transactionTables) {
            db.prepare(
                "SELECT 1 FROM $table k WHERE NOT EXISTS (SELECT 1 FROM execution_receipt r " +
                    "JOIN apply_attempt a ON a.transaction_id = r.transaction_id " +
                    "AND a.plan_fingerprint = r.plan_fingerprint " +
                    "WHERE r.transaction_id = k.transaction_ref AND a.state = 'COMMITTED') LIMIT 1",
            ).use { check(!it.step()) { "SQL16 Kitchen row lacks a COMMITTED Reality receipt" } }
        }

        val budget = ReadBudget()
        val recipes = read(db, RECIPE, "event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref",
            listOf(0, 1, 2, 4, 5, 7), budget) {
            KitchenRecipeRow(getText(0), getText(1), getText(2), getLong(3), KitchenRecipeChange.valueOf(getText(4)),
                optionalText(5), if (isNull(6)) null else boundedInt(6), getText(7))
        }.sortedBy(KitchenRecipeRow::eventRef)
        val ingredients = read(db, INGREDIENT,
            "recipe_event_ref,principal,line,stock_item_ref,unit,quantity_thousandths,source_ref",
            listOf(0, 1, 3, 4, 6), budget) {
            KitchenIngredientRow(getText(0), getText(1), boundedInt(2), getText(3),
                HouseholdNeedUnit.valueOf(getText(4)), boundedInt(5), optionalText(6))
        }.sortedWith(compareBy(KitchenIngredientRow::recipeEventRef, KitchenIngredientRow::line))
        val meals = read(db, MEAL,
            "event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,meal_day,servings,transaction_ref",
            listOf(0, 1, 2, 4, 5, 8), budget) {
            KitchenMealRow(getText(0), getText(1), getText(2), getLong(3), KitchenMealChange.valueOf(getText(4)),
                getText(5), getLong(6), boundedInt(7), getText(8))
        }.sortedBy(KitchenMealRow::eventRef)
        val preparations = read(db, PREPARATION,
            "event_ref,principal,event_type,recipe_event_ref,meal_event_ref,origin_ref,servings,transaction_ref",
            listOf(0, 1, 2, 3, 4, 5, 7), budget) {
            KitchenPreparationRow(getText(0), getText(1), KitchenPreparationChange.valueOf(getText(2)),
                getText(3), optionalText(4), optionalText(5), boundedInt(6), getText(7))
        }.sortedBy(KitchenPreparationRow::eventRef)
        val links = read(db, CONSUMPTION, "stock_event_ref,preparation_event_ref,principal,preparation_event_type",
            listOf(0, 1, 2, 3), budget) {
            KitchenConsumptionLink(getText(0), getText(1), getText(2), KitchenPreparationChange.valueOf(getText(3)))
        }.sortedBy(KitchenConsumptionLink::stockEventRef)
        val food = read(db, FOOD, "event_ref,preparation_event_ref,principal,event_type,origin_ref,unit,quantity_thousandths,revision,transaction_ref",
            listOf(0, 1, 2, 3, 4, 5, 8), budget) {
            KitchenPreparedFoodRow(getText(0), getText(1), getText(2), KitchenFoodChange.valueOf(getText(3)),
                optionalText(4), HouseholdNeedUnit.valueOf(getText(5)), boundedInt(6), getLong(7), getText(8))
        }.sortedBy(KitchenPreparedFoodRow::eventRef)

        val transactions = recipes.map { it.transactionRef } + meals.map { it.transactionRef } +
            preparations.map { it.transactionRef } + food.map { it.transactionRef }
        check(transactions.toSet().size == transactions.size) { "SQL16 Kitchen reuses a Reality receipt" }
        return Household16KitchenBackupRows(recipes, ingredients, meals, preparations, links, food)
    }

    private fun insert(db: SQLiteConnection, rows: Household16KitchenBackupRows) {
        insertRows(db, RECIPE, "event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref",
            rows.recipes.sortedWith(compareBy(KitchenRecipeRow::principal, KitchenRecipeRow::recipeRef, KitchenRecipeRow::revision))) {
            listOf(it.eventRef, it.recipeRef, it.principal, it.revision, it.type.name, it.title, it.baseServings, it.transactionRef)
        }
        insertRows(db, INGREDIENT, "recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref",
            rows.ingredients) {
            listOf(it.recipeEventRef, it.principal, "SAVE", it.line, it.stockItemRef, it.unit.name, it.thousandths, it.sourceRef)
        }
        insertRows(db, MEAL, "event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,recipe_event_type,meal_day,servings,transaction_ref",
            rows.meals.sortedWith(compareBy(KitchenMealRow::principal, KitchenMealRow::mealRef, KitchenMealRow::revision))) {
            listOf(it.eventRef, it.mealRef, it.principal, it.revision, it.type.name, it.recipeEventRef, "SAVE",
                it.day, it.servings, it.transactionRef)
        }
        insertRows(db, PREPARATION,
            "event_ref,principal,event_type,recipe_event_ref,recipe_event_type,meal_event_ref,meal_event_type,origin_ref,origin_type,servings,transaction_ref",
            rows.preparations.sortedBy { it.type != KitchenPreparationChange.PREPARED }) {
            listOf(it.eventRef, it.principal, it.type.name, it.recipeEventRef, "SAVE", it.mealEventRef, "PLAN",
                it.originRef, "PREPARED", it.servings, it.transactionRef)
        }
        insertRows(db, CONSUMPTION, "stock_event_ref,preparation_event_ref,principal,preparation_event_type",
            rows.consumptionLinks) {
            listOf(it.stockEventRef, it.preparationEventRef, it.principal, it.type.name)
        }
        insertRows(db, FOOD,
            "event_ref,preparation_event_ref,principal,preparation_event_type,event_type,origin_ref,unit,quantity_thousandths,revision,transaction_ref",
            rows.preparedFood.sortedWith(compareBy(KitchenPreparedFoodRow::preparationEventRef, KitchenPreparedFoodRow::revision))) {
            listOf(it.eventRef, it.preparationEventRef, it.principal, "PREPARED", it.type.name, it.originRef,
                it.unit.name, it.thousandths, it.revision, it.transactionRef)
        }
    }

    private fun <T> read(
        db: SQLiteConnection,
        table: String,
        columns: String,
        textColumns: List<Int>,
        budget: ReadBudget,
        decode: SQLiteStatement.() -> T,
    ): List<T> {
        val names = columns.split(',')
        val rawText = textColumns.joinToString(",") { "CAST(${names[it]} AS BLOB)" }
        return db.prepare("SELECT $columns,$rawText FROM $table LIMIT ${MAX_ROWS + 1}").use { statement ->
            buildList {
                while (statement.step()) {
                    check(size < MAX_ROWS) { "SQL16 Kitchen row budget exceeded" }
                    for ((offset, index) in textColumns.withIndex()) {
                        if (statement.isNull(index)) continue
                        val raw = statement.getBlob(names.size + offset)
                        check(raw.size <= 640 && statement.getText(index).toByteArray(Charsets.UTF_8).contentEquals(raw)) {
                            "SQL16 Kitchen text is oversized or not UTF-8"
                        }
                        budget.add(raw.size)
                    }
                    add(statement.decode())
                }
            }
        }
    }

    private fun <T> insertRows(
        db: SQLiteConnection,
        table: String,
        columns: String,
        rows: List<T>,
        values: (T) -> List<Any?>,
    ) {
        if (rows.isEmpty()) return
        val count = columns.split(',').size
        val parameters = List(count) { "?" }.joinToString(",")
        db.prepare("INSERT INTO $table ($columns) VALUES ($parameters)").use { statement ->
            for (row in rows) {
                val fields = values(row)
                check(fields.size == count)
                fields.forEachIndexed { index, value ->
                    when (value) {
                        null -> statement.bindNull(index + 1)
                        is String -> statement.bindText(index + 1, value)
                        is Int -> statement.bindLong(index + 1, value.toLong())
                        is Long -> statement.bindLong(index + 1, value)
                        else -> error("Unexpected SQL16 Kitchen value")
                    }
                }
                statement.step()
                statement.reset()
            }
        }
    }

    private fun SQLiteStatement.optionalText(index: Int): String? = if (isNull(index)) null else getText(index)

    private fun SQLiteStatement.boundedInt(index: Int): Int {
        val value = getLong(index)
        check(value in 0L..Int.MAX_VALUE.toLong()) { "SQL16 Kitchen integer exceeds range" }
        return value.toInt()
    }

    private fun <T> boundedCopy(rows: List<T>): List<T> {
        require(rows.size <= MAX_ROWS) { "SQL16 Kitchen row budget exceeded" }
        return rows.toList()
    }

    private class ReadBudget {
        private var used = 0
        fun add(bytes: Int) {
            used += bytes
            check(used <= MAX_SECTION_BYTES) { "SQL16 Kitchen text budget exceeded" }
        }
    }

    private fun <T> SQLiteConnection.transaction(begin: String, run: () -> T): T {
        execSQL(begin)
        try {
            return run().also { execSQL("COMMIT") }
        } catch (failure: Throwable) {
            try {
                execSQL("ROLLBACK")
            } catch (rollback: Throwable) {
                failure.addSuppressed(rollback)
            }
            throw failure
        }
    }
}
