package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Storage prerequisite only. No live opener, Apply/Undo authority or export path.
 * The caller must own an exclusive inactive disposable DEV stage.
 */
internal object RealityW06DevUndoLedgerSchema {
    const val QUARANTINED_VERSION = 17L

    private val definitions = linkedMapOf(
        "w06_undo_bundle" to """
            CREATE TABLE w06_undo_bundle (
                undo_receipt_id TEXT NOT NULL PRIMARY KEY REFERENCES execution_receipt(receipt_id),
                original_receipt_id TEXT NOT NULL UNIQUE REFERENCES execution_receipt(receipt_id),
                purchase_ref TEXT NOT NULL UNIQUE,
                expense_id TEXT NOT NULL UNIQUE,
                CHECK(undo_receipt_id <> original_receipt_id),
                FOREIGN KEY(undo_receipt_id,purchase_ref)
                    REFERENCES w06_undo_household(undo_receipt_id,purchase_ref) DEFERRABLE INITIALLY DEFERRED,
                FOREIGN KEY(undo_receipt_id,expense_id)
                    REFERENCES w06_undo_finance(undo_receipt_id,expense_id) DEFERRABLE INITIALLY DEFERRED
            ) STRICT
        """.trimIndent(),
        "w06_undo_household" to """
            CREATE TABLE w06_undo_household (
                undo_receipt_id TEXT NOT NULL PRIMARY KEY
                    REFERENCES w06_undo_bundle(undo_receipt_id) DEFERRABLE INITIALLY DEFERRED,
                purchase_ref TEXT NOT NULL UNIQUE REFERENCES household_confirmed_purchase(purchase_ref) ON UPDATE RESTRICT ON DELETE RESTRICT,
                UNIQUE(undo_receipt_id,purchase_ref)
            ) STRICT
        """.trimIndent(),
        "w06_undo_finance" to """
            CREATE TABLE w06_undo_finance (
                undo_receipt_id TEXT NOT NULL PRIMARY KEY
                    REFERENCES w06_undo_bundle(undo_receipt_id) DEFERRABLE INITIALLY DEFERRED,
                expense_id TEXT NOT NULL UNIQUE,
                account_id TEXT NOT NULL,
                currency_code TEXT NOT NULL CHECK(length(currency_code)=3),
                amount_minor INTEGER NOT NULL CHECK(amount_minor>0),
                UNIQUE(undo_receipt_id,expense_id),
                FOREIGN KEY(expense_id,account_id) REFERENCES finance_entry(entry_id,account_id)
                    ON UPDATE RESTRICT ON DELETE RESTRICT
            ) STRICT
        """.trimIndent(),
        "w06_undo_bundle_requires_receipts" to """
            CREATE TRIGGER w06_undo_bundle_requires_receipts BEFORE INSERT ON w06_undo_bundle
            BEGIN
                SELECT RAISE(ABORT,'W06 Undo UNIQUE original or receipt') WHERE EXISTS (
                    SELECT 1 FROM w06_undo_bundle b WHERE b.undo_receipt_id=NEW.undo_receipt_id
                        OR b.original_receipt_id=NEW.original_receipt_id OR b.purchase_ref=NEW.purchase_ref
                        OR b.expense_id=NEW.expense_id
                );
                SELECT RAISE(ABORT,'W06 Undo needs two committed receipts') WHERE 2 <> (
                    SELECT count(*) FROM execution_receipt r JOIN apply_attempt a
                        ON a.transaction_id=r.transaction_id AND a.plan_fingerprint=r.plan_fingerprint
                    WHERE a.state='COMMITTED' AND r.receipt_id IN (NEW.undo_receipt_id,NEW.original_receipt_id)
                );
            END
        """.trimIndent(),
        "w06_undo_household_unreceived" to """
            CREATE TRIGGER w06_undo_household_unreceived BEFORE INSERT ON w06_undo_household
            BEGIN
                SELECT RAISE(ABORT,'W06 Household Undo is append-only') WHERE EXISTS (
                    SELECT 1 FROM w06_undo_household h WHERE h.undo_receipt_id=NEW.undo_receipt_id OR h.purchase_ref=NEW.purchase_ref
                );
                SELECT RAISE(ABORT,'W06 purchase already received')
                WHERE EXISTS (SELECT 1 FROM household_stock_receipt WHERE purchase_ref=NEW.purchase_ref);
            END
        """.trimIndent(),
        "w06_undo_finance_matches_expense" to """
            CREATE TRIGGER w06_undo_finance_matches_expense BEFORE INSERT ON w06_undo_finance
            BEGIN
                SELECT RAISE(ABORT,'W06 Finance Undo is append-only') WHERE EXISTS (
                    SELECT 1 FROM w06_undo_finance f WHERE f.undo_receipt_id=NEW.undo_receipt_id OR f.expense_id=NEW.expense_id
                );
                SELECT RAISE(ABORT,'W06 Undo expense mismatch')
                WHERE NOT EXISTS (
                    SELECT 1 FROM finance_entry f WHERE f.entry_id=NEW.expense_id AND f.account_id=NEW.account_id
                        AND f.kind='EXPENSE' AND f.currency_code=NEW.currency_code AND f.amount_minor=NEW.amount_minor
                );
            END
        """.trimIndent(),
    ).apply {
        for (table in listOf("w06_undo_bundle", "w06_undo_household", "w06_undo_finance")) {
            for ((event, suffix) in listOf("UPDATE" to "no_update", "DELETE" to "no_delete")) {
                val name = table + "_" + suffix
                put(name, "CREATE TRIGGER " + name + " BEFORE " + event + " ON " + table +
                    " BEGIN SELECT RAISE(ABORT,'W06 Undo ledger is append-only'); END")
            }
        }
    }

    fun installOnInactiveSixteenStage(db: SQLiteConnection, requireExclusiveStage: () -> Unit) {
        requireExclusiveStage()
        RealityHousehold16KitchenSchema.requireDefinitions(db)
        db.prepare("PRAGMA journal_mode").use {
            check(it.step() && it.getText(0) == "wal" && !it.step())
        }
        db.execSQL("PRAGMA synchronous=FULL")
        db.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            requireExclusiveStage()
            RealityHousehold16KitchenSchema.requireDefinitions(db)
            requireHealthy(db)
            definitions.values.forEach { db.execSQL(it) }
            db.execSQL("PRAGMA user_version=17")
            requireDefinitions(db)
            requireHealthy(db)
            requireExclusiveStage()
            db.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            try {
                db.execSQL("ROLLBACK TRANSACTION")
            } catch (rollback: Throwable) {
                if (rollback !== failure) failure.addSuppressed(rollback)
            }
            throw failure
        }
    }

    fun requireDefinitions(db: SQLiteConnection) {
        db.prepare("PRAGMA user_version").use {
            check(it.step() && it.getLong(0) == QUARANTINED_VERSION && !it.step())
        }
        db.prepare("PRAGMA foreign_keys").use {
            check(it.step() && it.getLong(0) == 1L && !it.step())
        }
        val actual = db.prepare(
            "SELECT name,sql FROM sqlite_schema WHERE name GLOB 'w06_undo_*' OR tbl_name GLOB 'w06_undo_*'",
        ).use { rows ->
            buildMap {
                while (rows.step()) {
                    if (!rows.isNull(1)) put(rows.getText(0), rows.getText(1))
                }
            }
        }
        check(actual == definitions) { "W06 quarantined Undo schema differs" }
    }

    private fun requireHealthy(db: SQLiteConnection) {
        db.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) }
        db.prepare("PRAGMA foreign_key_check").use { check(!it.step()) }
    }
}
