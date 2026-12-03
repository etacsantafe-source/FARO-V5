package ar.com.faro.v5.maintenance

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** SQL checks only. Source paths, handles and lease authority never reach this object. */
internal object Sql16DevOfflineStageValidation {
    fun expectedVersion(name: String, target: Boolean): Long = when (name) {
        GenerationStoreFiles.REALITY -> if (target) 16L else 15L
        GenerationStoreFiles.COMMERCIAL_EVIDENCE, GenerationStoreFiles.WEB_EVIDENCE -> 2L
        GenerationStoreFiles.AUXILIARY, GenerationStoreFiles.WORKSPACE -> 4L
        else -> error("Unrecognized staged store")
    }

    fun requireHealthyDatabase(connection: SQLiteConnection, expectedVersion: Long) {
        connection.execSQL("PRAGMA query_only=ON")
        connection.prepare("PRAGMA user_version").use {
            check(it.step() && it.getLong(0) == expectedVersion && !it.step()) { "G3A wrong copied schema version" }
        }
        connection.prepare("PRAGMA quick_check").use {
            check(it.step() && it.getText(0) == "ok" && !it.step()) { "G3A copied store failed quick_check" }
        }
        connection.prepare("PRAGMA foreign_key_check").use {
            check(!it.step()) { "G3A copied store has foreign-key violations" }
        }
    }
}
