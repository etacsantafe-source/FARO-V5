package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.BetaGenesisEmptyStoreReadback
import ar.com.faro.v5.store.reality.RealityBetaPlanningGenesisSchemaDev
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FaroV5BetaCleanGenesisStageTest {
    @TempDir lateinit var temp: Path
    private val op = MaintenanceOperationId("beta-genesis-r3a-test")
    private val desc = StorageGenerationDescriptor(StorageGenerationId("beta-genesis-stage"), "genesis-r3a", 1L)
    private val gate = SingleProcessMaterialWriteGate()
    private fun root(name: String) = Files.createDirectory(temp.resolve(name)).toRealPath()
    private fun build(root: Path, lease: FileDevRootLease, factory: FaroV5BetaCleanGenesisStage = FaroV5BetaCleanGenesisStage()) =
        factory.build(root, gate, lease, desc, op, 2L)
    private fun snapshot(path: Path): Map<String, List<Byte>> =
        Files.list(path).use { entries -> entries.filter { Files.isRegularFile(it) }.toList() }
            .associate { it.fileName.toString() to Files.readAllBytes(it).toList() }
    private fun read(result: FaroV5BetaCleanGenesisStage.Result, lease: FileDevRootLease) =
        BetaGenesisEmptyStoreReadback.verify(result.staged.directory, op.value, result.financeSourceFingerprint, 2L, lease::requireLive)
    private fun mutate(file: Path, sql: String) {
        BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL(sql)
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { check(it.step() && it.getLong(0) == 0L) }
        }
    }

    @Test fun g01AuthenticFiveStoreVersionsAndHealth() {
        val r = root("g01")
        FileDevRootLease.acquire(r, gate).use { lease ->
            val result = build(r, lease)
            val expected = mapOf("reality.db" to 16, "commercial-evidence.db" to 2, "web-evidence.db" to 2, "auxiliary.db" to 4, "workspace.db" to 4)
            assertEquals(expected, result.storeVersions)
            for ((name, version) in expected) {
                val file = result.staged.directory.resolve(name)
                val before = Files.readAllBytes(file)
                BundledSQLiteDriver().open(file.toString()).use { db ->
                    db.prepare("PRAGMA user_version").use { assertTrue(it.step()); assertEquals(version.toLong(), it.getLong(0)) }
                    db.prepare("PRAGMA integrity_check").use { assertTrue(it.step()); assertEquals("ok", it.getText(0)); assertFalse(it.step()) }
                    db.prepare("PRAGMA foreign_key_check").use { assertFalse(it.step()) }
                }
                assertArrayEquals(before, Files.readAllBytes(file))
            }
        }
    }

    @Test fun g02IndependentPopulationAndRealFinanceSource() {
        val r = root("g02")
        var captured: String? = null
        val factory = FaroV5BetaCleanGenesisStage { step, staged ->
            if (step == "planning8") captured = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(staged, false)
        }
        FileDevRootLease.acquire(r, gate).use { lease ->
            val result = build(r, lease, factory)
            assertEquals(captured, result.financeSourceFingerprint)
            assertTrue(result.financeSourceFingerprint.matches(Regex("[0-9a-f]{64}")))
            val allowed = mapOf("reality.db" to setOf("profile_state", "finance_state", "objective_state", "matter_state", "reminder_state", "monthly_plan_state", "household_need_state", "household_stock_receipt_state", "finance_acl_state", "finance_schema_migration_audit"),
                "workspace.db" to setOf("workspace_meta", "workspace_authority"))
            for (file in GenerationStoreFiles.WORKSPACE_V2) {
                BundledSQLiteDriver().open(result.staged.directory.resolve(file).toString()).use { db ->
                    val rows = db.prepare("SELECT name FROM sqlite_master WHERE type='table'").use { s -> buildList { while(s.step()) add(s.getText(0)) } }
                    rows.forEach { name ->
                        db.prepare("SELECT count(*) FROM " + name).use { s ->
                            assertTrue(s.step()); assertEquals(if (name in allowed[file].orEmpty()) 1L else 0L, s.getLong(0), file + "/" + name)
                        }
                    }
                    if (file == "reality.db") db.prepare("SELECT migration_id,from_version,to_version,source_fingerprint,finished_at_ms FROM finance_schema_migration_audit").use {
                        assertTrue(it.step()); assertEquals(op.value, it.getText(0)); assertEquals(8L, it.getLong(1)); assertEquals(9L, it.getLong(2))
                        assertEquals(captured, it.getText(3)); assertEquals(2L, it.getLong(4)); assertFalse(it.step())
                    }
                }
            }
            assertEquals(result.storeVersions, read(result, lease))
            assertEquals(result.closedStageFingerprint, FaroV5Household13Evidence2DevJournaledCutover.fingerprint(result.staged, false))
        }
    }

    @Test fun g03NoPointerOrLaunchAuthorityAndReadbackDoesNotWrite() {
        val r = root("g03")
        FileDevRootLease.acquire(r, gate).use { lease ->
            val result = build(r, lease)
            val before = snapshot(result.staged.directory)
            assertNull(FileActiveGenerationPointer(r).read())
            assertTrue(Files.list(r.resolve("bootstrap/active")).use { it.findAny().isEmpty })
            assertEquals(setOf("finance9-dev-root.lock", "bootstrap", "generations"), Files.list(r).use { it.map { p -> p.fileName.toString() }.toList().toSet() })
            read(result, lease)
            assertEquals(before, snapshot(result.staged.directory))
            assertNull(FileActiveGenerationPointer(r).read())
        }
    }

    @Test fun g04RefusesRepeatedGenesisWithoutMutation() {
        val r = root("g04")
        FileDevRootLease.acquire(r, gate).use { lease ->
            val first = build(r, lease)
            val before = snapshot(first.staged.directory)
            assertThrows(IllegalStateException::class.java) { build(r, lease) }
            assertEquals(before, snapshot(first.staged.directory))
        }
    }

    @Test fun g05RejectsActiveOrResidualRootBeforeOpening() {
        val r = root("g05-active")
        val pointer = FileActiveGenerationPointer(r)
        val active = pointer.compareAndSet(null, StorageGenerationId("preexisting"))
        val original = snapshot(r.resolve("bootstrap/active"))
        FileDevRootLease.acquire(r, gate).use { assertThrows(IllegalStateException::class.java) { build(r, it) } }
        assertEquals(active, pointer.read()); assertEquals(original, snapshot(r.resolve("bootstrap/active")))
        val residual = root("g05-residual")
        val artifact = Files.writeString(residual.resolve("unknown"), "preserve")
        FileDevRootLease.acquire(residual, gate).use { assertThrows(IllegalStateException::class.java) { build(residual, it) } }
        assertEquals("preserve", Files.readString(artifact)); assertFalse(Files.exists(residual.resolve("generations")))
    }

    @Test fun g06LeaseExclusionForeignGateAndClosedLease() {
        val r = root("g06")
        val lease = FileDevRootLease.acquire(r, gate)
        lease.use {
            assertThrows(OverlappingFileLockException::class.java) { FileDevRootLease.acquire(r, SingleProcessMaterialWriteGate()) }
            assertThrows(IllegalStateException::class.java) {
                FaroV5BetaCleanGenesisStage().build(r, SingleProcessMaterialWriteGate(), lease, desc, op, 2L)
            }
            assertThrows(IllegalStateException::class.java) { build(root("g06-other"), lease) }
            assertFalse(Files.exists(r.resolve("generations")))
        }
        assertThrows(IllegalStateException::class.java) { build(r, lease) }
    }

    @Test fun g07ReplacementAndAliasFailClosed() {
        for (symlink in listOf(false, true)) {
            val r = root("g07-" + symlink)
            var originalBytes: ByteArray? = null
            var injectedDirectory: Path? = null
            val factory = FaroV5BetaCleanGenesisStage { step, stage ->
                if (step == "finance9") {
                    val f = stage.directory.resolve("reality.db")
                    originalBytes = Files.readAllBytes(f)
                    val old = Files.move(f, stage.directory.resolve("original-reality"))
                    if (symlink) Files.createSymbolicLink(f, old) else Files.copy(old, f)
                    injectedDirectory = stage.directory
                }
            }
            FileDevRootLease.acquire(r, gate).use { lease ->
                assertThrows(IllegalStateException::class.java) { build(r, lease, factory) }
                assertNull(FileActiveGenerationPointer(r).read())
                val dir = FileStorageGenerationLayout(r).requireStaged(desc.generationId).directory
                assertEquals(checkNotNull(injectedDirectory), dir)
                val original = dir.resolve("original-reality")
                val replacement = dir.resolve("reality.db")
                assertArrayEquals(checkNotNull(originalBytes), Files.readAllBytes(original))
                assertEquals(symlink, Files.isSymbolicLink(replacement))
                assertEquals(symlink, Files.isSameFile(original, replacement))
            }
        }
    }

    @Test fun g08PartialFailureLeavesResidueWithoutSelectionOrRecreate() {
        val r = root("g08")
        val factory = FaroV5BetaCleanGenesisStage { step, _ -> if (step == "finance9") error("injected between closed steps") }
        FileDevRootLease.acquire(r, gate).use { lease ->
            val failure = assertThrows(IllegalStateException::class.java) { build(r, lease, factory) }
            assertEquals("injected between closed steps", failure.message)
            val dir = FileStorageGenerationLayout(r).requireStaged(desc.generationId).directory
            val before = snapshot(dir)
            assertTrue(before.containsKey("reality.db")); assertNull(FileActiveGenerationPointer(r).read())
            assertThrows(IllegalStateException::class.java) { build(r, lease) }
            assertEquals(before, snapshot(dir))
        }
    }

    @Test fun g09ReadbackRejectsSidecarRowsSchemaAndProvenance() {
        val r = root("g09")
        FileDevRootLease.acquire(r, gate).use { lease ->
            val result = build(r, lease)
            val dir = result.staged.directory
            assertThrows(IllegalStateException::class.java) {
                BetaGenesisEmptyStoreReadback.verify(dir, op.value, "0".repeat(64), 2L, lease::requireLive)
            }
            val wal = Files.createFile(dir.resolve("reality.db-wal"))
            assertThrows(IllegalStateException::class.java) { read(result, lease) }
            Files.delete(wal) // Only the deliberately created empty test sentinel, never a real WAL.
            val db = dir.resolve("reality.db")
            mutate(db, "CREATE TABLE unexpected_material (id INTEGER)")
            mutate(db, "INSERT INTO unexpected_material VALUES (1)")
            assertThrows(IllegalStateException::class.java) { read(result, lease) }
            mutate(db, "DELETE FROM unexpected_material")
            mutate(db, "PRAGMA user_version=15")
            assertThrows(IllegalStateException::class.java) { read(result, lease) }
        }
    }

    @Test fun g10InjectedUnverifiedCloseRetainsLeaseAndNoPointer() {
        val r = root("g10")
        val held = FileDevRootLease.acquire(r, gate)
        // Inject the real terminal protocol exception at a closed-step boundary; this is a
        // custody fault test, not a claim that SQLite itself failed to close on this machine.
        val factory = FaroV5BetaCleanGenesisStage { step, _ ->
            if (step == "finance9") throw StoreCloseUnverified(IllegalStateException("injected uncertain close"), AutoCloseable {})
        }
        assertThrows(StoreCloseUnverified::class.java) { build(r, held, factory) }
        assertThrows(IllegalStateException::class.java) { held.close() }
        assertThrows(OverlappingFileLockException::class.java) { FileDevRootLease.acquireExisting(r, SingleProcessMaterialWriteGate()) }
        assertNull(FileActiveGenerationPointer(r).read())
    }

    @Test fun g11PlanningDefinitionsPresentBeforeSealAndNoSecondInstallation() {
        val r = root("g11")
        FileDevRootLease.acquire(r, gate).use { lease ->
            val result = build(r, lease)
            val directory = result.staged.directory
            val dbFile = directory.resolve("reality.db")
            val tables = setOf("objective_details", "objective_measurement", "objective_history",
                "objective_plan", "matter_details", "matter_history")
            BundledSQLiteDriver().open(dbFile.toString()).use { db ->
                val actual = db.prepare("SELECT name FROM sqlite_schema WHERE type='table'").use { st ->
                    buildSet { while (st.step()) add(st.getText(0)) }
                }
                assertTrue(actual.containsAll(tables))
                for (table in tables) db.prepare("SELECT count(*) FROM $table").use { st ->
                    assertTrue(st.step()); assertEquals(0L, st.getLong(0))
                }
            }
            val sealed = snapshot(directory)
            assertThrows(IllegalStateException::class.java) {
                RealityBetaPlanningGenesisSchemaDev.prepareFreshStagedSixteen(dbFile, lease::requireLive)
            }
            assertEquals(sealed, snapshot(directory))
            assertEquals(result.storeVersions, read(result, lease))
            val pristine = BetaGenesisEmptyStoreReadback.verifyMaterialSchemaDev(directory, true, lease::requireLive)
            assertEquals(pristine, BetaGenesisEmptyStoreReadback.verifyMaterialSchemaDev(directory, false, lease::requireLive))
            assertNull(FileActiveGenerationPointer(r).read())
            // WAL-visible read-only SQLite may create coordination sidecars on an
            // otherwise closed stage. This is NOT a second pristine-seal check.
            // Preserve every original byte, refuse unknown members and any WAL frame.
            val after = snapshot(directory)
            assertEquals(after.keys, Files.list(directory).use { entries ->
                entries.map { it.fileName.toString() }.toList().toSet()
            })
            for ((name, bytes) in sealed) {
                assertTrue(after[name] == bytes, "Original genesis member changed: $name")
            }
            val extras = after.keys - sealed.keys
            val allowed = GenerationStoreFiles.WORKSPACE_V2.flatMap { listOf("$it-wal", "$it-shm") }.toSet()
            assertTrue(extras.all { it in allowed }, "Unknown members after WAL-visible read: $extras")
            for (name in GenerationStoreFiles.WORKSPACE_V2) {
                val wal = "$name-wal"
                val shm = "$name-shm"
                assertEquals(wal in extras, shm in extras, "Unpaired coordination sidecar for $name")
                if (wal in extras) {
                    assertTrue(after.getValue(wal).isEmpty(), "WAL frames appeared during read: $wal")
                    val bytes = after.getValue(shm).size
                    assertTrue(bytes in 32768..131072 && bytes % 32768 == 0, "Invalid SHM size: $shm")
                    for (part in listOf(wal, shm)) {
                        assertTrue(Files.isRegularFile(directory.resolve(part), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        assertFalse(Files.isSymbolicLink(directory.resolve(part)))
                    }
                }
            }
        }
    }
}
