package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
import androidx.sqlite.execSQL
import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.owner.objectives.api.*
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.time.LocalDate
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

    /** Only the sealed checkpointed Objective image; the original is never opened here. */
    fun captureProductObjectiveDetails(
        file: Path, scratchParent: Path, sealed: Sql16DevSyntheticEnrollment.MatterReadSeal,
        id: String, requireFresh: () -> Unit, requireAdmission: () -> Unit,
        quarantine: (Throwable) -> Unit,
    ): Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot {
        requireFresh()
        check(id == Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE &&
            sealed.size in 1L..(64L * 1024 * 1024) && plain(file) && file.toRealPath() == file &&
            scratchParent.toRealPath() == scratchParent)
        fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val bytes = Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { it.readNBytes(sealed.size.toInt()+1) }
        check(bytes.size.toLong() == sealed.size && sha(bytes) == sealed.sha256)
        requireFresh()
        val scratch = Files.createTempDirectory(scratchParent, ".faro-objective-observation-",
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
        val copy = scratch.resolve("reality.db")
        var primary: Throwable? = null
        try {
            check(scratch.toRealPath() == scratch)
            Files.newOutputStream(copy, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { it.write(bytes) }
            fun identity(): Any {
                check(plain(copy) && copy.toRealPath() == copy &&
                    listOf("-wal", "-shm", "-journal").all { Files.notExists(copy.resolveSibling("reality.db"+it), NOFOLLOW_LINKS) })
                return checkNotNull(Files.readAttributes(copy, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
            }
            val before = identity()
            check(sha(Files.readAllBytes(copy)) == sealed.sha256)
            requireAdmission()
            val answer = captureSealedObjectiveCopy(copy, id, requireAdmission, quarantine)
            requireAdmission()
            check(identity() == before && sha(Files.readAllBytes(copy)) == sealed.sha256)
            requireFresh()
            return answer
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closeProductMatterRead({ Files.deleteIfExists(copy) }, { Files.delete(scratch) }, primary, quarantine)
        }
    }

    private fun captureSealedObjectiveCopy(
        file: Path, id: String, requireAdmission: () -> Unit, quarantine: (Throwable) -> Unit,
    ): Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot {
        val db = BundledSQLiteDriver().open(file.toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI)
        var began = false
        var primary: Throwable? = null
        try {
            db.execSQL("PRAGMA query_only=ON")
            db.execSQL("BEGIN")
            began = true
            db.prepare("PRAGMA user_version").use { check(it.step() && it.getLong(0) == 16L && !it.step()) }
            db.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) }
            requireAdmission()
            val revision = db.prepare("SELECT revision FROM objective_state WHERE singleton_id=1").use {
                check(it.step()); it.getLong(0).also { n -> check(n >= 0L && !it.step()) }
            }
            fun hasTable(name: String): Boolean = db.prepare(
                "SELECT 1 FROM sqlite_schema WHERE type='table' AND name=?"
            ).use { q -> q.bindText(1, name); q.step() }
            val extended = hasTable("objective_details")
            check(extended == hasTable("objective_measurement"))
            fun unit(kind: String, label: String) = ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.valueOf(kind), label)
            val baseDetails = if (!extended) null else db.prepare("""
                SELECT due_epoch_day,priority,metric_target,metric_kind,metric_unit
                FROM objective_details WHERE objective_id=?
            """.trimIndent()).use { q ->
                q.bindText(1, id)
                if (!q.step()) null else {
                    val target = if (q.isNull(2)) {
                        check(q.isNull(3) && q.isNull(4)); null
                    } else {
                        check(!q.isNull(3) && !q.isNull(4))
                        ObjectiveMetric(q.getLong(2), unit(q.getText(3), q.getText(4)))
                    }
                    ObjectiveDetails(target, if (q.isNull(0)) null else LocalDate.ofEpochDay(q.getLong(0)),
                        ObjectivePriority.valueOf(q.getText(1))).also { check(!q.step()) }
                }
            }
            val readings = if (!extended) emptyList() else db.prepare("""
                SELECT sequence,recorded_at_ms,unit_kind,unit,value
                FROM objective_measurement WHERE objective_id=? ORDER BY sequence
            """.trimIndent()).use { q ->
                q.bindText(1,id)
                buildList {
                    while (q.step()) {
                        requireAdmission(); check(size < 100_000)
                        add(ObjectiveMeasurement(Math.toIntExact(q.getLong(0)), q.getLong(1), unit(q.getText(2), q.getText(3)), q.getLong(4)))
                    }
                }
            }
            val history = if (!hasTable("objective_history")) emptyList() else db.prepare("""
                SELECT sequence,event_blob FROM objective_history WHERE objective_id=? ORDER BY sequence
            """.trimIndent()).use { q ->
                q.bindText(1,id)
                buildList {
                    while (q.step()) {
                        requireAdmission(); check(size < 100_000)
                        val event = ObjectiveHistoryEntryCodec.decode(q.getBlob(1))
                        check(event.sequence.toLong() == q.getLong(0))
                        add(event)
                    }
                }
            }
            val plan = if (!hasTable("objective_plan")) null else db.prepare(
                "SELECT plan_blob FROM objective_plan WHERE objective_id=?"
            ).use { q ->
                q.bindText(1,id)
                if (!q.step()) null else ObjectivePlanCodec.decode(q.getBlob(0)).also {
                    check(it != ObjectivePlan() && !q.step())
                }
            }
            check(baseDetails != null || (readings.isEmpty() && history.isEmpty() && plan == null))
            val details = baseDetails?.copy(measurements=readings,history=history,plan=plan ?: ObjectivePlan()) ?: ObjectiveDetails()
            requireAdmission()
            val record = db.prepare("""
                SELECT objective_id,title,detail,status,updated_at_epoch_millis
                FROM objective_record WHERE objective_id=?
            """.trimIndent()).use { q ->
                q.bindText(1,id)
                check(q.step() && q.getText(0)==id)
                val r = ObjectiveRecord(ObjectiveId.of(id), ObjectiveTitle.of(q.getText(1)),
                    ObjectiveDetail.of(q.getText(2)), ObjectiveStatus.valueOf(q.getText(3)), q.getLong(4), details)
                check(r.title.value==q.getText(1) && r.detail.value==q.getText(2) && !q.step())
                r
            }
            requireAdmission()
            return Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot(revision, record, baseDetails != null)
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closeProductMatterRead(if (began) ({ db.execSQL("ROLLBACK") }) else ({ }), { db.close() }, primary, quarantine)
            if (primary == null) requireAdmission()
        }
    }

    /** One pinned read transaction, exactly the six authorized build selectors.
     * Never returns or reads the payload of the unselected Matter.
     */
    fun captureProductMatterDetails(
        file: Path, scratchParent: Path, sealed: Sql16DevSyntheticEnrollment.MatterReadSeal,
        selectors: List<String>, requireFresh: () -> Unit, requireAdmission: () -> Unit,
        quarantine: (Throwable) -> Unit,
    ): Sql16DevSyntheticEnrollment.ProductMatterSnapshot {
        requireFresh()
        check(selectors == Sql16DevSyntheticEnrollment.productMatterIds &&
            sealed.size in 1L..(64L * 1024 * 1024) && plain(file) && file.toRealPath() == file &&
            scratchParent.toRealPath() == scratchParent)
        // Copy only the externally authenticated main bytes; never open SQLite on
        // the original, never copy/ignore a non-empty WAL (caller verified it).
        val bytes = Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { it.readNBytes(sealed.size.toInt()+1) }
        fun sha(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        check(bytes.size.toLong() == sealed.size && sha(bytes) == sealed.sha256)
        requireFresh()
        val scratch = Files.createTempDirectory(scratchParent, ".faro-matter-observation-",
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")))
        val copy = scratch.resolve("reality.db")
        var primary: Throwable? = null
        try {
            check(scratch.toRealPath() == scratch)
            Files.newOutputStream(copy, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { it.write(bytes) }
            check(plain(copy) && sha(Files.readAllBytes(copy)) == sealed.sha256)
            return captureSealedMatterCopy(copy, selectors, requireFresh, requireAdmission, quarantine).also {
                check(plain(copy) && sha(Files.readAllBytes(copy)) == sealed.sha256)
            }
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            // Only the private per-observation copy; never a file in the source root.
            closeProductMatterRead({ Files.deleteIfExists(copy) }, { Files.delete(scratch) }, primary, quarantine)
        }
    }

    private fun captureSealedMatterCopy(
        file: Path, selectors: List<String>, requireFresh: () -> Unit, requireAdmission: () -> Unit,
        quarantine: (Throwable) -> Unit,
    ): Sql16DevSyntheticEnrollment.ProductMatterSnapshot {
        check(selectors == Sql16DevSyntheticEnrollment.productMatterIds)
        requireFresh()
        fun identities(): Map<Path, Any> {
            check(file.toRealPath() == file && plain(file))
            val found = linkedMapOf<Path, Any>()
            for (candidate in listOf(file) + listOf("-wal", "-shm", "-journal").map {
                file.resolveSibling(file.fileName.toString() + it)
            }) {
                if (candidate != file && Files.notExists(candidate, NOFOLLOW_LINKS)) continue
                check(plain(candidate))
                found[candidate] = checkNotNull(Files.readAttributes(candidate,
                    BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
            }
            return found
        }
        val before = identities()
        requireAdmission()
        // This is a disposable byte-verified copy of a checkpointed read-only
        // profile, not an active DB. Immutable prevents SQLite auxiliary creation.
        val db = BundledSQLiteDriver().open(file.toUri().toString() + "?mode=ro&immutable=1",
            SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI)
        var began = false
        var primary: Throwable? = null
        try {
            db.execSQL("PRAGMA query_only=ON")
            db.execSQL("BEGIN")
            began = true
            db.prepare("PRAGMA user_version").use { check(it.step() && it.getLong(0) == 16L && !it.step()) }
            db.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) }
            requireAdmission()
            val revision = db.prepare("SELECT revision FROM matter_state WHERE singleton_id=1").use {
                check(it.step()); it.getLong(0).also { value -> check(value >= 0L && !it.step()) }
            }
            val extensions = db.prepare("SELECT count(*) FROM sqlite_schema WHERE type='table' AND name IN ('matter_details','matter_history')").use {
                check(it.step()); it.getLong(0).also { count -> check((count == 0L || count == 2L) && !it.step()) }
            } == 2L
            val rows = selectors.map { id ->
                requireAdmission()
                val details = selectedDetails(db, id, extensions, requireAdmission)
                db.prepare("""
                    SELECT matter_id,title,detail,status,due_at_epoch_millis,updated_at_epoch_millis
                    FROM matter_record WHERE matter_id=?
                """.trimIndent()).use { q ->
                    q.bindText(1, id)
                    check(q.step() && q.getText(0) == id) { "Selected Matter missing" }
                    val record = MatterRecord(MatterId.of(id), MatterTitle.of(q.getText(1)), MatterDetail.of(q.getText(2)),
                        MatterStatus.valueOf(q.getText(3)), if (q.isNull(4)) null else q.getLong(4), q.getLong(5),
                        details ?: MatterDetails())
                    check(record.title.value == q.getText(1) && record.detail.value == q.getText(2) && !q.step())
                    Sql16DevSyntheticEnrollment.ProductMatterRecord(record, details != null)
                }
            }
            requireAdmission()
            return Sql16DevSyntheticEnrollment.ProductMatterSnapshot(revision, rows)
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closeProductMatterRead(if (began) ({ db.execSQL("ROLLBACK") }) else ({ }), { db.close() }, primary, quarantine)
            if (primary == null) {
                requireAdmission()
                check(identities() == before) { "Pinned Matter file identity changed" }
            }
        }
    }

    private fun selectedDetails(
        db: SQLiteConnection, id: String, extensions: Boolean, requireAdmission: () -> Unit,
    ): MatterDetails? {
        if (!extensions) return null
        val detail = db.prepare("SELECT review_epoch_day,priority FROM matter_details WHERE matter_id=?").use { q ->
            q.bindText(1, id)
            if (!q.step()) null else {
                val date = if (q.isNull(0)) null else LocalDate.ofEpochDay(q.getLong(0))
                val priority = MatterPriority.valueOf(q.getText(1))
                check(!q.step())
                MatterDetails(priority, date)
            }
        }
        val history = db.prepare("""
            SELECT sequence,recorded_at_ms,kind,resulting_status,reason
            FROM matter_history WHERE matter_id=? ORDER BY sequence
        """.trimIndent()).use { q ->
            q.bindText(1,id)
            buildList {
                while (q.step()) {
                    requireAdmission()
                    // Do not silently truncate an overloaded/corrupt synthetic fixture.
                    check(size < 100_000)
                    add(MatterHistoryEntry(Math.toIntExact(q.getLong(0)), q.getLong(1),
                        MatterHistoryKind.valueOf(q.getText(2)), MatterStatus.valueOf(q.getText(3)), q.getText(4)))
                }
            }
        }
        check(detail != null || history.isEmpty()) { "Orphan selected Matter history" }
        return detail?.copy(history = history)
    }

    /** One cleanup always attempts both rollback and close; uncertain cleanup quarantines custody.
     * Keep the original failure primary and attach cleanup evidence rather than swallowing it.
     */
    internal fun closeProductMatterRead(
        rollback: () -> Unit, close: () -> Unit, primary: Throwable?, quarantine: (Throwable) -> Unit,
    ) {
        var uncertain: Throwable? = null
        fun remember(failure: Throwable) {
            val existing = uncertain
            if (existing == null) uncertain = failure
            else if (existing !== failure) existing.addSuppressed(failure)
        }
        try { rollback() } catch (failure: Throwable) { remember(failure) }
        try { close() } catch (failure: Throwable) { remember(failure) }
        val failure = uncertain ?: return
        try { quarantine(failure) } catch (q: Throwable) { if (q !== failure) failure.addSuppressed(q) }
        if (primary == null) throw failure
        if (primary !== failure) primary.addSuppressed(failure)
    }

    private fun plain(path: Path): Boolean = Files.isRegularFile(path, NOFOLLOW_LINKS) &&
        (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L
}
