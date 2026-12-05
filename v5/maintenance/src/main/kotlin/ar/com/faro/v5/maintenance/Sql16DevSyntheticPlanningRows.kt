package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Narrow owner selectors, not a listing API. The caller holds the authenticated root lease. */
internal object Sql16DevSyntheticPlanningRows {
    enum class Source(val sql: String) {
        OBJECTIVE("""
            SELECT a.objective_id, a.title, a.status, d.due_epoch_day, a.updated_at_epoch_millis, s.revision
            FROM objective_record a JOIN objective_details d ON d.objective_id=a.objective_id
            CROSS JOIN objective_state s WHERE a.objective_id=? AND s.singleton_id=1
        """.trimIndent()),
        MATTER("""
            SELECT a.matter_id, a.title, a.status, a.due_at_epoch_millis, a.updated_at_epoch_millis, s.revision
            FROM matter_record a CROSS JOIN matter_state s WHERE a.matter_id=? AND s.singleton_id=1
        """.trimIndent()),
    }

    fun capture(
        file: Path, source: Source, id: String, requireFresh: () -> Unit, requireAdmission: () -> Unit,
        quarantine: (Throwable) -> Unit,
    ): Sql16DevSyntheticEnrollment.Deadline? {
        requireFresh()
        check(file.toRealPath() == file && plain(file)) { "Synthetic Reality must be unaliased" }
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val side = file.resolveSibling(file.fileName.toString() + suffix)
            check(Files.notExists(side, NOFOLLOW_LINKS) || plain(side))
        }
        requireAdmission()
        val db = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW)
        var problem: Throwable? = null
        try {
            db.execSQL("PRAGMA query_only=ON")
            db.prepare("PRAGMA user_version").use { check(it.step() && it.getLong(0) == 16L && !it.step()) }
            db.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) }
            requireAdmission()
            val selected = db.prepare(source.sql).use { query ->
                query.bindText(1, id)
                if (!query.step()) null else {
                    check(query.getText(0) == id)
                    val title = query.getText(1)
                    val status = query.getText(2)
                    val due = if (query.isNull(3)) null else query.getLong(3)
                    val updated = query.getLong(4)
                    val revision = query.getLong(5)
                    check(!query.step() && title.length in 1..160 && title == title.trim() &&
                        updated >= 0L && revision >= 0L)
                    val open = when (source) {
                        Source.OBJECTIVE -> status == "ACTIVE" || status == "PLANNED"
                        Source.MATTER -> status == "OPEN" || status == "IN_PROGRESS" || status == "WAITING"
                    }
                    Sql16DevSyntheticEnrollment.Deadline(id, title, open, due, updated, revision)
                }
            }
            requireAdmission()
            return selected
        } catch (failure: Throwable) {
            problem = failure
            throw failure
        } finally {
            try {
                db.close()
            } catch (failure: Throwable) {
                val old = problem
                if (old != null && old !== failure) failure.addSuppressed(old)
                quarantine(failure)
                throw failure
            }
        }
    }

    private fun plain(path: Path): Boolean = Files.isRegularFile(path, NOFOLLOW_LINKS) &&
        (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L
}
