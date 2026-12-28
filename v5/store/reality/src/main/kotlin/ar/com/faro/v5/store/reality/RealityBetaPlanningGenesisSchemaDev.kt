package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/**
 * Dedicated fresh, inactive beta genesis stage. Caller is the existing generation owner
 * holding exclusive physical custody and an empty pointer namespace. Never repairs,
 * migrates, populates or reseals a previously admitted root.
 */
object RealityBetaPlanningGenesisSchemaDev {
    private val tables = setOf("objective_details", "objective_measurement", "objective_history",
        "objective_plan", "matter_details", "matter_history")

    private fun scalar(db: SQLiteConnection, sql: String): Long = db.prepare(sql).use {
        check(it.step()); val n = it.getLong(0); check(!it.step()); n
    }

    private fun tableNames(db: SQLiteConnection): Set<String> =
        db.prepare("SELECT name FROM sqlite_schema WHERE type='table' ORDER BY name").use {
            buildSet { while (it.step()) add(it.getText(0)) }
        }

    private fun otherSchema(db: SQLiteConnection): List<List<String?>> =
        db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_schema ORDER BY type,name,tbl_name").use { st ->
            buildList {
                while (st.step()) if (st.getText(2) !in tables)
                    add((0..3).map { if (st.isNull(it)) null else st.getText(it) })
            }
        }

    internal fun requireDefinitions(db: SQLiteConnection) {
        check(scalar(db, "PRAGMA user_version") == 16L)
        check(tableNames(db).containsAll(tables)) {
            "Planning beta requires its own original presealed extension tables"
        }
    }

    private fun requireEmpty(db: SQLiteConnection) {
        for (owner in listOf("objective","matter")) {
            check(scalar(db, "SELECT count(*) FROM ${owner}_record") == 0L)
            check(scalar(db, "SELECT count(*) FROM ${owner}_state WHERE singleton_id=1 AND revision=0") == 1L)
            check(scalar(db, "SELECT count(*) FROM ${owner}_state") == 1L)
        }
    }

    fun prepareFreshStagedSixteen(file: Path, requireExclusiveStage: () -> Unit) {
        requireExclusiveStage()
        check(file.isAbsolute && file == file.normalize() && file.fileName.toString() == "reality.db")
        val path = Household11ReceiptRowsSql.checkFile(file)
        check(path.parent.parent.fileName.toString() == "generations")
        val active = path.parent.parent.parent.resolve("bootstrap/active")
        fun fence() {
            requireExclusiveStage()
            check(Files.isDirectory(active, NOFOLLOW_LINKS) && active.toRealPath() == active)
            check(Files.list(active).use { !it.findAny().isPresent }) {
                "Planning genesis cannot change an existing selected root"
            }
        }
        fence()
        BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
            .trackBundledResources().use { db ->
                db.execSQL("PRAGMA foreign_keys = ON")
                db.execSQL("PRAGMA synchronous = FULL")
                db.prepare("PRAGMA journal_mode").use {
                    check(it.step() && it.getText(0) == "wal" && !it.step())
                }
                check(scalar(db, "PRAGMA user_version") == 16L &&
                    scalar(db, "PRAGMA foreign_keys") == 1L)
                db.execSQL("BEGIN IMMEDIATE TRANSACTION")
                try {
                    fence()
                    requireEmpty(db)
                    check(tableNames(db).intersect(tables).isEmpty()) {
                        "Existing or partially populated Planning schema is not a fresh genesis"
                    }
                    val other = otherSchema(db)
                    RealityObjectiveDetails(db).installFreshBetaGenesis()
                    RealityMatterDetails(db).installFreshBetaGenesis()
                    requireDefinitions(db)
                    check(otherSchema(db) == other)
                    requireEmpty(db)
                    for (table in tables) check(scalar(db, "SELECT count(*) FROM $table") == 0L)
                    db.prepare("PRAGMA integrity_check").use {
                        check(it.step() && it.getText(0) == "ok" && !it.step())
                    }
                    db.prepare("PRAGMA foreign_key_check").use { check(!it.step()) }
                    fence()
                    db.execSQL("COMMIT TRANSACTION")
                } catch (failure: Throwable) {
                    try { db.execSQL("ROLLBACK TRANSACTION") } catch (rollback: Throwable) {
                        failure.addSuppressed(rollback)
                    }
                    throw failure
                }
                db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                    check(it.step() && it.getLong(0) == 0L) { "Planning genesis WAL checkpoint busy" }
                }
                fence()
            }
        Household11ReceiptRowsSql.checkFile(path)
        fence()
    }
}
