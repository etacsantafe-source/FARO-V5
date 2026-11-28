package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit

/** Additive DDL for the inactive SQL16 candidate. */
internal object RealityHousehold16KitchenSchema {
    const val VERSION = 16
    private const val RECIPE = "household_kitchen_recipe_revision"
    private const val INGREDIENT = "household_kitchen_recipe_ingredient"
    private const val MEAL = "household_kitchen_meal_event"
    private const val PREPARATION = "household_kitchen_preparation_event"
    private const val CONSUMPTION = "household_kitchen_preparation_consumption"
    private const val PREPARED_FOOD = "household_kitchen_prepared_food_event"

    private fun ref(column: String) =
        "length($column) BETWEEN 1 AND 128 AND length(CAST($column AS BLOB)) <= 384 " +
            "AND instr($column, char(0)) = 0 " +
            "AND $column NOT GLOB ('*[' || char(1) || '-' || char(32) || char(127) || ']*')"

    private fun textRef(column: String) = "$column TEXT NOT NULL CHECK(${ref(column)})"
    private val units = HouseholdNeedUnit.entries.joinToString { "'${it.name}'" }
    private val commitRef = textRef("transaction_ref")
    private const val RECEIPT_FK = "FOREIGN KEY(transaction_ref) REFERENCES execution_receipt(transaction_id) " +
        "DEFERRABLE INITIALLY DEFERRED"

    private val tables = linkedMapOf(
        RECIPE to """
            CREATE TABLE $RECIPE (
                ${textRef("event_ref")} PRIMARY KEY,
                ${textRef("recipe_ref")},
                ${textRef("principal")},
                revision INTEGER NOT NULL CHECK(revision > 0),
                event_type TEXT NOT NULL CHECK(event_type IN ('SAVE', 'DELETE')),
                title TEXT CHECK(length(title) BETWEEN 1 AND 160 AND length(trim(title)) > 0
                    AND title = trim(title) AND instr(title, char(0)) = 0),
                base_servings INTEGER CHECK(base_servings BETWEEN 1 AND ${Int.MAX_VALUE}),
                $commitRef UNIQUE,
                UNIQUE(principal, recipe_ref, revision),
                UNIQUE(event_ref, principal, event_type),
                CHECK((event_type = 'SAVE' AND title IS NOT NULL AND base_servings IS NOT NULL) OR
                    (event_type = 'DELETE' AND title IS NULL AND base_servings IS NULL)),
                $RECEIPT_FK
            ) STRICT
        """.trimIndent(),
        INGREDIENT to """
            CREATE TABLE $INGREDIENT (
                ${textRef("recipe_event_ref")},
                ${textRef("principal")},
                recipe_event_type TEXT NOT NULL CHECK(recipe_event_type = 'SAVE'),
                line INTEGER NOT NULL CHECK(line >= 0),
                ${textRef("stock_item_ref")},
                unit TEXT NOT NULL CHECK(unit IN ($units)),
                quantity_thousandths INTEGER NOT NULL CHECK(quantity_thousandths BETWEEN 1 AND ${Int.MAX_VALUE}),
                source_ref TEXT CHECK(source_ref IS NULL OR (${ref("source_ref")})),
                PRIMARY KEY(recipe_event_ref, line),
                FOREIGN KEY(recipe_event_ref, principal, recipe_event_type)
                    REFERENCES $RECIPE(event_ref, principal, event_type)
            ) STRICT
        """.trimIndent(),
        MEAL to """
            CREATE TABLE $MEAL (
                ${textRef("event_ref")} PRIMARY KEY,
                ${textRef("meal_ref")},
                ${textRef("principal")},
                revision INTEGER NOT NULL CHECK(revision > 0),
                event_type TEXT NOT NULL CHECK(event_type IN ('PLAN', 'CANCEL')),
                ${textRef("recipe_event_ref")},
                recipe_event_type TEXT NOT NULL CHECK(recipe_event_type = 'SAVE'),
                meal_day INTEGER NOT NULL CHECK(meal_day BETWEEN -719162 AND 2932896),
                servings INTEGER NOT NULL CHECK(servings BETWEEN 1 AND ${Int.MAX_VALUE}),
                $commitRef UNIQUE,
                UNIQUE(principal, meal_ref, revision),
                UNIQUE(event_ref, principal, event_type, recipe_event_ref),
                FOREIGN KEY(recipe_event_ref, principal, recipe_event_type)
                    REFERENCES $RECIPE(event_ref, principal, event_type),
                $RECEIPT_FK
            ) STRICT
        """.trimIndent(),
        PREPARATION to """
            CREATE TABLE $PREPARATION (
                ${textRef("event_ref")} PRIMARY KEY,
                ${textRef("principal")},
                event_type TEXT NOT NULL CHECK(event_type IN ('PREPARED', 'UNDO')),
                ${textRef("recipe_event_ref")},
                recipe_event_type TEXT NOT NULL CHECK(recipe_event_type = 'SAVE'),
                meal_event_ref TEXT CHECK(meal_event_ref IS NULL OR (${ref("meal_event_ref")})),
                meal_event_type TEXT NOT NULL CHECK(meal_event_type = 'PLAN'),
                origin_ref TEXT CHECK(origin_ref IS NULL OR (${ref("origin_ref")})),
                origin_type TEXT NOT NULL CHECK(origin_type = 'PREPARED'),
                servings INTEGER NOT NULL CHECK(servings BETWEEN 1 AND ${Int.MAX_VALUE}),
                $commitRef UNIQUE,
                UNIQUE(event_ref, principal, event_type),
                UNIQUE(event_ref, principal, event_type, recipe_event_ref),
                UNIQUE(origin_ref),
                CHECK((event_type = 'PREPARED' AND origin_ref IS NULL) OR
                    (event_type = 'UNDO' AND origin_ref IS NOT NULL)),
                FOREIGN KEY(recipe_event_ref, principal, recipe_event_type)
                    REFERENCES $RECIPE(event_ref, principal, event_type),
                FOREIGN KEY(meal_event_ref, principal, meal_event_type, recipe_event_ref)
                    REFERENCES $MEAL(event_ref, principal, event_type, recipe_event_ref),
                FOREIGN KEY(origin_ref, principal, origin_type, recipe_event_ref)
                    REFERENCES $PREPARATION(event_ref, principal, event_type, recipe_event_ref),
                $RECEIPT_FK
            ) STRICT
        """.trimIndent(),
        CONSUMPTION to """
            CREATE TABLE $CONSUMPTION (
                ${textRef("stock_event_ref")} PRIMARY KEY,
                ${textRef("preparation_event_ref")},
                ${textRef("principal")},
                preparation_event_type TEXT NOT NULL CHECK(preparation_event_type IN ('PREPARED', 'UNDO')),
                FOREIGN KEY(preparation_event_ref, principal, preparation_event_type)
                    REFERENCES $PREPARATION(event_ref, principal, event_type)
            ) STRICT
        """.trimIndent(),
        PREPARED_FOOD to """
            CREATE TABLE $PREPARED_FOOD (
                ${textRef("event_ref")} PRIMARY KEY,
                ${textRef("preparation_event_ref")},
                ${textRef("principal")},
                preparation_event_type TEXT NOT NULL CHECK(preparation_event_type = 'PREPARED'),
                event_type TEXT NOT NULL CHECK(event_type IN ('CONFIRM_LEFTOVER', 'USE', 'UNDO')),
                origin_ref TEXT CHECK(origin_ref IS NULL OR (${ref("origin_ref")})),
                unit TEXT NOT NULL CHECK(unit IN ($units)),
                quantity_thousandths INTEGER NOT NULL CHECK(quantity_thousandths BETWEEN 1 AND ${Int.MAX_VALUE}),
                revision INTEGER NOT NULL CHECK(revision > 0),
                $commitRef UNIQUE,
                UNIQUE(event_ref, principal, preparation_event_ref, unit),
                UNIQUE(preparation_event_ref, revision),
                CHECK((event_type = 'CONFIRM_LEFTOVER' AND origin_ref IS NULL) OR
                    (event_type IN ('USE', 'UNDO') AND origin_ref IS NOT NULL)),
                CHECK(origin_ref IS NULL OR event_ref <> origin_ref),
                FOREIGN KEY(preparation_event_ref, principal, preparation_event_type)
                    REFERENCES $PREPARATION(event_ref, principal, event_type),
                FOREIGN KEY(origin_ref, principal, preparation_event_ref, unit)
                    REFERENCES $PREPARED_FOOD(event_ref, principal, preparation_event_ref, unit),
                $RECEIPT_FK
            ) STRICT
        """.trimIndent(),
    )

    private val uniqueKeys = mapOf(
        RECIPE to listOf("event_ref", "transaction_ref", "principal,recipe_ref,revision"),
        INGREDIENT to listOf("recipe_event_ref,line"),
        MEAL to listOf("event_ref", "transaction_ref", "principal,meal_ref,revision"),
        PREPARATION to listOf("event_ref", "transaction_ref", "origin_ref"),
        CONSUMPTION to listOf("stock_event_ref"),
        PREPARED_FOOD to listOf("event_ref", "transaction_ref", "preparation_event_ref,revision"),
    )

    private val definitions = buildMap<String, String> {
        putAll(tables)
        for ((table, keys) in uniqueKeys) {
            val sameKey = keys.joinToString(" OR ") { key ->
                key.split(',').joinToString(" AND ", "(", ")") { "$it = NEW.$it" }
            }
            val additionalGuard = when (table) {
                RECIPE -> """
                    OR (NEW.event_type = 'DELETE' AND NOT EXISTS (
                        SELECT 1 FROM $RECIPE prior
                        WHERE prior.recipe_ref = NEW.recipe_ref AND prior.principal = NEW.principal
                            AND prior.revision = NEW.revision - 1 AND prior.event_type = 'SAVE'
                    ))
                """
                MEAL -> """
                    OR (NEW.event_type = 'CANCEL' AND NOT EXISTS (
                        SELECT 1 FROM $MEAL prior
                        WHERE prior.meal_ref = NEW.meal_ref AND prior.principal = NEW.principal
                            AND prior.revision = NEW.revision - 1 AND prior.event_type = 'PLAN'
                            AND prior.recipe_event_ref = NEW.recipe_event_ref
                            AND prior.meal_day = NEW.meal_day AND prior.servings = NEW.servings
                    ))
                """
                CONSUMPTION -> """
                    OR NOT EXISTS (
                        SELECT 1 FROM household_stock_consumption_event
                        WHERE event_id = NEW.stock_event_ref AND principal = NEW.principal
                            AND event_type = CASE NEW.preparation_event_type
                                WHEN 'PREPARED' THEN 'CONSUME' ELSE 'CONSUME_UNDO' END
                    )
                """
                PREPARED_FOOD -> """
                    OR (NEW.origin_ref IS NOT NULL AND NOT EXISTS (
                        SELECT 1 FROM $PREPARED_FOOD prior
                        WHERE prior.event_ref = NEW.origin_ref AND prior.revision < NEW.revision
                            AND (prior.event_type = 'CONFIRM_LEFTOVER'
                                OR (NEW.event_type = 'UNDO' AND prior.event_type = 'USE'))
                    ))
                """
                else -> ""
            }.trimIndent().lineSequence().joinToString(" ") { it.trim() }
            val insertCondition = "EXISTS (SELECT 1 FROM $table WHERE $sameKey) $additionalGuard".trimEnd()
            put("${table}_insert_guard", """
                CREATE TRIGGER ${table}_insert_guard
                BEFORE INSERT ON $table
                WHEN $insertCondition
                BEGIN
                    SELECT RAISE(ABORT, 'invalid kitchen event');
                END
            """.trimIndent())
            for (action in listOf("UPDATE", "DELETE")) {
                val name = "${table}_${action.lowercase()}_guard"
                put(name, """
                    CREATE TRIGGER $name
                    BEFORE $action ON $table
                    BEGIN
                        SELECT RAISE(ABORT, 'kitchen history is append-only');
                    END
                """.trimIndent())
            }
        }
    }

    fun installOnStagedFifteenConnection(db: SQLiteConnection, requireExclusiveStage: () -> Unit) {
        db.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            val history = RealityHousehold15ConsumptionRowsPort.captureConnection(db)
            for (definition in definitions.values) db.execSQL(definition)
            check(RealityHousehold15ConsumptionRowsPort.captureConnection(db) == history) {
                "SQL16 installation changed SQL15 stock history"
            }
            db.execSQL("PRAGMA user_version = $VERSION")
            requireEmptyStage(db)
            requireExclusiveStage()
            db.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            try {
                db.execSQL("ROLLBACK TRANSACTION")
            } catch (rollback: Throwable) {
                failure.addSuppressed(rollback)
            }
            throw failure
        }
    }

    fun requireEmptyStage(db: SQLiteConnection) {
        requireDefinitions(db)
        for (table in tables.keys) {
            db.prepare("SELECT 1 FROM $table LIMIT 1").use {
                check(!it.step()) { "SQL16 schema admission requires empty Kitchen tables" }
            }
        }
        db.prepare("PRAGMA foreign_key_check").use {
            check(!it.step()) { "SQL16 stage has foreign-key violations" }
        }
    }

    fun requireDefinitions(db: SQLiteConnection) {
        db.prepare("PRAGMA user_version").use {
            check(it.step() && it.getLong(0) == VERSION.toLong()) { "Kitchen schema requires exact SQL16" }
        }
        db.prepare("PRAGMA foreign_keys").use {
            check(it.step() && it.getLong(0) == 1L) { "SQL16 requires foreign-key enforcement" }
        }
        val actual = db.prepare(
            "SELECT name,sql FROM sqlite_schema WHERE (name GLOB 'household_kitchen_*' " +
                "OR tbl_name GLOB 'household_kitchen_*') AND sql IS NOT NULL",
        ).use { rows ->
            buildMap { while (rows.step()) put(rows.getText(0), rows.getText(1)) }
        }
        check(actual == definitions) { "SQL16 Kitchen definitions differ" }
    }

    fun schemaFingerprint(db: SQLiteConnection): String {
        requireDefinitions(db)
        val hash = CanonicalHashBuilder.domain("household.kitchen.sql16")
        for ((name, sql) in definitions.toSortedMap()) hash.string(name, sql)
        return hash.sha256Hex()
    }
}
