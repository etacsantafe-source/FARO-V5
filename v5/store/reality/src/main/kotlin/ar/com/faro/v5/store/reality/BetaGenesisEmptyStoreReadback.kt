package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID

/** Only for a closed, never-active Genesis candidate. Not an admission or a backup reader. */
object BetaGenesisEmptyStoreReadback {
    private val versions = linkedMapOf(
        "reality.db" to 16, "commercial-evidence.db" to 2, "web-evidence.db" to 2,
        "auxiliary.db" to 4, "workspace.db" to 4,
    )
    private val realityMetadata = setOf(
        "profile_state", "finance_state", "objective_state", "matter_state",
        "reminder_state", "monthly_plan_state", "household_need_state",
        "household_stock_receipt_state", "finance_acl_state", "finance_schema_migration_audit",
    )
    private val workspaceMetadata = setOf("workspace_meta", "workspace_authority")

    fun verify(
        directory: Path,
        operationId: String,
        sourceFingerprint: String,
        finishedAtMillis: Long,
        requireExclusiveSealedStage: () -> Unit,
    ): Map<String, Int> {
        require(operationId.isNotBlank() && operationId.length <= 128)
        require(sourceFingerprint.matches(Regex("[0-9a-f]{64}")) && finishedAtMillis >= 0)
        requireExclusiveSealedStage()
        check(directory == directory.toAbsolutePath().normalize() && directory.toRealPath() == directory)
        val dirKey = checkNotNull(Files.readAttributes(directory, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
        fun key(file: Path): Any {
            val a = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(a.isRegularFile && (Files.getAttribute(file, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
            return checkNotNull(a.fileKey())
        }
        val keys = versions.keys.associateWith { key(directory.resolve(it)) }
        check(keys.values.toSet().size == keys.size)
        fun fence() {
            requireExclusiveSealedStage()
            check(directory.toRealPath() == directory &&
                Files.readAttributes(directory, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() == dirKey)
            keys.forEach { (name, k) ->
                check(key(directory.resolve(name)) == k)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(Files.notExists(directory.resolve(name + suffix), NOFOLLOW_LINKS)) {
                        "Genesis readback refuses an unsealed store"
                    }
                }
            }
        }
        for ((name, version) in versions) {
            fence()
            val file = directory.resolve(name)
            BundledSQLiteDriver().open(
                file.toUri().toString() + "?mode=ro&immutable=1",
                SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI,
            ).trackBundledResources().use { db ->
                db.prepare("PRAGMA user_version").use {
                    check(it.step() && it.getLong(0) == version.toLong() && !it.step())
                }
                db.prepare("PRAGMA integrity_check").use {
                    check(it.step() && it.getText(0) == "ok" && !it.step())
                }
                db.prepare("PRAGMA foreign_key_check").use { check(!it.step()) }
                val metadata = when (name) {
                    "reality.db" -> realityMetadata
                    "workspace.db" -> workspaceMetadata
                    else -> emptySet()
                }
                val tables = db.prepare("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name").use {
                    buildList { while (it.step()) add(it.getText(0)) }
                }
                check(tables.containsAll(metadata))
                for (table in tables) {
                    check(table.matches(Regex("[a-zA-Z_][a-zA-Z0-9_]*"))) { "Unexpected genesis table name" }
                    val expected = if (table in metadata) 1L else 0L
                    db.prepare("SELECT COUNT(*) FROM " + table).use {
                        check(it.step() && it.getLong(0) == expected && !it.step()) {
                            "Genesis row population not permitted: " + name + "/" + table
                        }
                    }
                }
                if (name == "reality.db") {
                    one(db, "SELECT 1 FROM profile_state WHERE singleton_id=1 AND display_name='' AND provenance='' AND revision=0")
                    for (table in realityMetadata - setOf("profile_state", "finance_acl_state", "finance_schema_migration_audit")) {
                        one(db, "SELECT 1 FROM " + table + " WHERE singleton_id=1 AND revision=0")
                    }
                    one(db, "SELECT 1 FROM finance_acl_state WHERE singleton_id=1 AND next_policy_epoch=1 AND policy_revision=0")
                    db.prepare("SELECT 1 FROM finance_schema_migration_audit WHERE migration_id=? AND from_version=8 AND to_version=9 AND source_fingerprint=? AND finished_at_ms=?").use {
                        it.bindText(1, operationId)
                        it.bindText(2, sourceFingerprint)
                        it.bindLong(3, finishedAtMillis)
                        check(it.step() && !it.step()) { "Genesis Finance9 audit provenance mismatch" }
                    }
                }
                if (name == "workspace.db") {
                    one(db, "SELECT 1 FROM workspace_meta WHERE singleton=1 AND revision=0 AND active_id IS NULL")
                    db.prepare("SELECT token FROM workspace_authority WHERE singleton=1").use {
                        check(it.step())
                        val token = it.getText(0)
                        check(UUID.fromString(token).toString() == token && !it.step())
                    }
                }
            }
            fence()
        }
        return versions.toMap()
    }

    private fun one(db: SQLiteConnection, sql: String) {
        db.prepare(sql).use { check(it.step() && !it.step()) { "Genesis technical metadata mismatch" } }
    }
}
