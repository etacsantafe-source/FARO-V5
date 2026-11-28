package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import java.nio.file.Path

/** Only the generation owner with an exclusive inactive stage may call this port. */
object RealityHousehold16StagedFilePort {
    /** Existing clients still require an empty Kitchen when reopening SQL16. */
    fun migrateOrVerifyTrustedStagedSixteen(file: Path, requireExclusiveStage: () -> Unit) =
        migrateOrVerifyTrustedStagedSixteen(file, null, requireExclusiveStage)

    /** Admit populated SQL16 only after comparing the original six Kitchen sections. */
    fun migrateOrVerifyTrustedStagedSixteen(
        file: Path,
        expectedKitchenOnResume: Household16KitchenBackupRows?,
        requireExclusiveStage: () -> Unit,
    ) {
        requireExclusiveStage()
        check(file.toAbsolutePath() == file.toAbsolutePath().normalize()) { "SQL16 rejects staged path aliases" }
        val path = Household11ReceiptRowsSql.checkFile(file)
        var alreadySixteen = false
        BundledSQLiteDriver().open(path.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("PRAGMA synchronous = FULL")
            db.prepare("PRAGMA journal_mode").use {
                check(it.step() && it.getText(0) == "wal") { "SQL16 migration requires WAL mode" }
            }
            val version = db.prepare("PRAGMA user_version").use { statement ->
                check(statement.step())
                statement.getLong(0)
            }
            when (version) {
                15L -> {
                    RealityHousehold16KitchenSchema.installOnStagedFifteenConnection(db, requireExclusiveStage)
                    db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                        check(it.step() && it.getLong(0) == 0L) {
                            "SQL16 committed but staged WAL checkpoint is busy"
                        }
                    }
                }
                16L -> {
                    db.prepare("PRAGMA quick_check").use {
                        check(it.step() && it.getText(0) == "ok" && !it.step()) { "SQL16 stage is corrupt" }
                    }
                    RealityHousehold16KitchenSchema.requireDefinitions(db)
                    if (expectedKitchenOnResume == null) RealityHousehold16KitchenSchema.requireEmptyStage(db)
                    requireExclusiveStage()
                    alreadySixteen = true
                }
                else -> error("SQL16 requires sealed SQL15 or SQL16")
            }
        }
        // Never rewrite a populated SQL16 stage to make it match the archive.
        if (alreadySixteen && expectedKitchenOnResume != null) {
            requireExclusiveStage()
            check(RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(
                path, requireExclusiveStage,
            ) == expectedKitchenOnResume) {
                "SQL16 Kitchen resume differs from authenticated six-section snapshot"
            }
            requireExclusiveStage()
        }
    }
}
