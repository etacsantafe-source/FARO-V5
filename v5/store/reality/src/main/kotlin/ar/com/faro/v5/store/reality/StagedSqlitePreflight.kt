package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Shared low-level SQLite-only inspection for a sealed, quiesced and currently
 * inactive generation. Owns no Reality or Workspace write authority.
 * `immutable=1` MUST NEVER be used for active/concurrently written stores.
 *
 * Kept under the existing SQLite storage adapter dependency boundary so the
 * generation owner does not depend directly on SQL/native driver APIs.
 */
object StagedSqlitePreflight {
    data class Schema(
        val name: String,
        val version: Int,
        val tables: List<String>,
        /** Explicit, single previous version; other stores remain exact. */
        val legacyVersion: Int? = null,
        val legacyTables: List<String> = emptyList(),
        /** One additional older schema with its own exact table profile. */
        val olderLegacyVersion: Int? = null,
        val olderLegacyTables: List<String> = emptyList(),
        /** Third historical profile, needed for 8 <- 7 <- 6 <- 5 without losing 5. */
        val oldestLegacyVersion: Int? = null,
        val oldestLegacyTables: List<String> = emptyList(),
        /** Opt-in only for sealed typed Evidence2 staging; legacy schemas remain unchanged. */
        val rejectTriggers: Boolean = false,
    ) {
        init {
            require(version > 0 && tables.isNotEmpty())
            require(tables.distinct().size == tables.size)
            require(
                (legacyVersion == null && legacyTables.isEmpty()) ||
                    (legacyVersion != null && legacyVersion in 1 until version &&
                        legacyTables.isNotEmpty() &&
                        legacyTables.distinct().size == legacyTables.size)
            ) { "legacy SQLite compatibility must be explicit and bounded" }
            require(
                (olderLegacyVersion == null && olderLegacyTables.isEmpty()) ||
                    (olderLegacyVersion != null && legacyVersion != null &&
                        olderLegacyVersion in 1 until legacyVersion &&
                        olderLegacyTables.isNotEmpty() &&
                        olderLegacyTables.distinct().size == olderLegacyTables.size)
            ) { "older SQLite compatibility must be explicitly bounded below legacy" }
            require(
                (oldestLegacyVersion == null && oldestLegacyTables.isEmpty()) ||
                    (oldestLegacyVersion != null && olderLegacyVersion != null &&
                        oldestLegacyVersion in 1 until olderLegacyVersion &&
                        oldestLegacyTables.isNotEmpty() &&
                        oldestLegacyTables.distinct().size == oldestLegacyTables.size)
            ) { "oldest SQLite compatibility must be explicitly bounded below older legacy" }
        }

        fun requiredTables(observedVersion: Int): List<String> = when {
            observedVersion == version -> tables
            legacyVersion != null && observedVersion == legacyVersion -> legacyTables
            olderLegacyVersion != null && observedVersion == olderLegacyVersion -> olderLegacyTables
            oldestLegacyVersion != null && observedVersion == oldestLegacyVersion -> oldestLegacyTables
            else -> error("SQLite schema version outside exact accepted versions")
        }
    }

    fun requireAll(directory: Path, schemas: List<Schema>) {
        check(schemas.isNotEmpty() && schemas.map { it.name }.distinct().size == schemas.size)
        schemas.forEach { schema ->
            check(schema.name.matches(Regex("[a-z][a-z0-9_-]*\\.db")) && schema.version > 0)
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                check(!Files.exists(directory.resolve(schema.name + suffix))) {
                    "staged generation store has uncheckpointed SQLite sidecar: ${schema.name}${suffix}"
                }
            }
        }
        // Android app-private paths may traverse a trusted platform alias
        // (/data/user/0 -> /data/data). SQLite NOFOLLOW rejects that alias.
        // Canonicalize the directory, NOT the file, to retain the final-file
        // symlink fence and the immutable, read-only inspection contract.
        check(!Files.isSymbolicLink(directory) &&
            Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            "staged generation directory must be a real directory"
        }
        val physicalDirectory = directory.toRealPath()
        val driver = BundledSQLiteDriver()
        schemas.forEach { schema ->
            val file = physicalDirectory.resolve(schema.name)
            check(!Files.isSymbolicLink(file) &&
                Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                "staged generation SQLite file must be regular: ${schema.name}"
            }
            // Immutable read-only URI cannot create shm/WAL. It is valid only
            // because the staged file set is sealed and not concurrently edited.
            driver.open(
                file.toUri().toString() + "?mode=ro&immutable=1",
                SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI,
            ).trackBundledResources().use { db ->
                val version = db.prepare("PRAGMA user_version").use { statement ->
                    check(statement.step()) { "missing SQLite user_version: ${schema.name}" }
                    statement.getLong(0).toInt()
                }
                val requiredTables = schema.requiredTables(version)
                for (table in requiredTables) {
                    val found = db.prepare(
                        "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?"
                    ).use { statement ->
                        statement.bindText(1, table)
                        statement.step()
                    }
                    check(found) { "staged ${schema.name} required table missing: $table" }
                }
                if (schema.rejectTriggers) {
                    check(db.prepare(
                        "SELECT 1 FROM sqlite_master WHERE type='trigger' LIMIT 1"
                    ).use { !it.step() }) {
                        "staged ${schema.name} has unexpected SQLite triggers"
                    }
                }
                check(db.prepare("PRAGMA quick_check").use {
                    it.step() && it.getText(0) == "ok" && !it.step()
                }) { "staged ${schema.name} SQLite integrity failed" }
                check(db.prepare("PRAGMA foreign_key_check").use { !it.step() }) {
                    "staged ${schema.name} foreign key failure"
                }
            }
        }
    }
}
