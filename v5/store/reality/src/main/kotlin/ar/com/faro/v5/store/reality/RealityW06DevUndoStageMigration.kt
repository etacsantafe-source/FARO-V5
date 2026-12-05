package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileDevRootLease
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE

/** No unscoped Path, no promotion or Apply: the caller must own a live private DEV copy. */
object RealityW06DevUndoStageMigration {
    fun migrateNewIsolatedStage(
        witness: FileDevRootLease.W06UndoStageWitness,
        gate: SingleProcessMaterialWriteGate,
        selection: FileDevRootLease.W06UndoStageSelection,
    ) {
        val file = witness.requireCurrentRealityFile(gate, selection)
        fun live() { check(witness.requireCurrentRealityFile(gate, selection) == file) }
        fun sealed() {
            live()
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                check(Files.notExists(file.resolveSibling(file.fileName.toString() + suffix), NOFOLLOW_LINKS)) {
                    "Undo DEV stage must be closed and without sidecars"
                }
            }
        }
        sealed()
        val db = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
        var cause: Throwable? = null
        try {
            live()
            db.execSQL("PRAGMA foreign_keys=ON")
            RealityW06DevUndoLedgerSchema.installOnInactiveSixteenStage(db, ::live)
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { st ->
                check(st.step() && st.getLong(0) == 0L && !st.step()) { "Undo stage checkpoint was busy" }
            }
            RealityW06DevUndoLedgerSchema.requireDefinitions(db)
            live()
        } catch (failure: Throwable) {
            cause = failure
            throw failure
        } finally {
            try { db.close() } catch (close: Throwable) {
                try { witness.retainAfterUnverifiedClose(gate, close) } catch (quarantine: Throwable) {
                    if (quarantine !== close) close.addSuppressed(quarantine)
                }
                val primary = cause
                if (primary == null) throw close
                if (primary !== close) primary.addSuppressed(close)
            }
        }
        sealed()
        FileChannel.open(file, WRITE, NOFOLLOW_LINKS).use { it.force(true) }
        FileChannel.open(file.parent, READ, NOFOLLOW_LINKS).use { it.force(true) }
        sealed()
    }
}
