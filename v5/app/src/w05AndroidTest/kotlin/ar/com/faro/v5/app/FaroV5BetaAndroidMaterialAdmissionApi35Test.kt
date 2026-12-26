@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidMaterialAdmissionApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val phase = BetaGenesisMaterialAdmission.RECORD
    private val pin = BetaGenesisMaterialPin.RECORD
    private val reservation = BetaGenesisMaterialPin.RESERVATION
    private val prior = "beta-genesis-intent-v1.bin"
    private val seal = "beta-genesis-seal-v1.bin"
    private val selection = "beta-genesis-first-pointer-intent-v1.bin"
    private val finalName = "active-00000000000000000001.bin"
    private val dbNames = listOf("reality.db", "commercial-evidence.db", "web-evidence.db", "auxiliary.db", "workspace.db")
    private fun deny(block: () -> Unit) { assertTrue("Expected fail closed", runCatching(block).isFailure) }
    private fun sha(bytes: ByteArray) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun files(p: Path) = Files.walk(p).use { paths ->
        paths.filter { Files.isRegularFile(it, NOFOLLOW_LINKS) }.toList().associate {
            p.relativize(it).toString() to sha(Files.readAllBytes(it))
        }
    }
    private fun durableFiles(p: Path) = files(p).filterKeys { !it.endsWith("-shm") && !it.endsWith("-wal") }
    private fun stat(p: Path) = Os.lstat(p.toString()).let { Sql16DevUnixIdentity(it.st_dev, it.st_ino) }
    private fun retained(label: String) = app.noBackupFilesDir.toPath().toRealPath().resolve(label + UUID.randomUUID())

    private inner class Fixture(val req: BetaGenesisInstallRequest, val gate: SingleProcessMaterialWriteGate,
        val identity: FaroV5BetaAndroidGenesisIdentity.Evidence, val material: BetaGenesisMaterialPin.Evidence) {
        val root get() = identity.expectedRoot
        val anchor get() = identity.anchor
        val active get() = root.resolve("bootstrap/active")
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        fun stage() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun prepare() = BetaGenesisMaterialAdmission.prepareAndroidDev(proof(), gate)
        fun inspect() = BetaGenesisMaterialAdmission.inspectAndroidDev(proof(), SingleProcessMaterialWriteGate())
        fun interrupt(at: BetaGenesisMaterialAdmission.Fault, fault: () -> Unit = { error("injected interruption") }) {
            var reached = false
            deny { BetaGenesisMaterialAdmission.prepareForTest(proof(), gate) { if (it == at) { reached = true; fault() } } }
            assertTrue("Fault edge not reached", reached)
        }
        fun stableDenial(block: () -> Unit) {
            val a = files(anchor); val r = durableFiles(root)
            val originalWal = files(root).filterKeys { it.endsWith("-wal") }
            deny(block)
            assertEquals(a, files(anchor)); assertEquals(r, durableFiles(root))
            originalWal.forEach { (name, hash) -> assertEquals(hash, sha(Files.readAllBytes(root.resolve(name)))) }
        }
    }
    private fun pinned(label: String): Fixture {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("admission-" + label),
            StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
        val gate = SingleProcessMaterialWriteGate()
        FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
        FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
        val identity = FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req)
        val material = BetaGenesisMaterialPin.certifyAndroidDev(FaroV5BetaAndroidGenesisIdentity.platformDev(app, req), gate)
        return Fixture(req, gate, identity, material)
    }
    private fun updateProfile(db: SQLiteDatabase, label: String) {
        db.execSQL("UPDATE profile_state SET display_name=?, provenance='DECLARED_BY_USER', revision=1 WHERE singleton_id=1", arrayOf(label))
        db.rawQuery("SELECT display_name,revision FROM profile_state WHERE singleton_id=1", null).use {
            check(it.moveToFirst() && it.getString(0) == label && it.getLong(1) == 1L)
        }
    }
    private fun mutate(f: Fixture, file: String = "reality.db", action: (SQLiteDatabase) -> Unit) {
        // Independent synthetic SQLite test oracle; never a product grant.
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            SQLiteDatabase.openDatabase(f.stage().resolve(file).toString(), null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use { db ->
                db.rawQuery("PRAGMA journal_mode", null).use { check(it.moveToFirst() && it.getString(0).equals("wal", true)) }
                action(db)
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { check(it.moveToFirst() && it.getLong(0) == 0L) }
            }
            val allowed = dbNames.toSet() + setOf("generation-format-00000000000000000001.bin",
                "descriptor-00000000000000000001.bin") + dbNames.flatMap { listOf(it + "-wal", it + "-shm") }
            val actual = Files.list(f.stage()).use { it.map { p -> p.fileName.toString() }.toList().toSet() }
            assertTrue("Native WAL fixture left unexpected stage entries: " + (actual - allowed), actual.all { it in allowed })
        }
    }

    @Test fun d01PristinePhaseOriginalMacAndFiveSchemaFingerprints() {
        val f = pinned("d01"); val before = files(f.root); val history = files(f.anchor)
        val result = f.prepare()
        assertEquals(f.material, result.material); assertEquals(dbNames.toSet(), result.schemaFingerprints.keys)
        assertTrue(result.schemaFingerprints.values.all { it.matches(Regex("[0-9a-f]{64}")) })
        val bytes = Files.readAllBytes(f.anchor.resolve(phase)); val body = bytes.copyOfRange(0, bytes.size - 32)
        assertArrayEquals(Mac.getInstance("HmacSHA256").apply { init(f.identity.key) }.doFinal(body), bytes.copyOfRange(body.size, bytes.size))
        java.io.DataInputStream(body.inputStream()).use {
            assertEquals("FARO_BETA_MUTABLE_MATERIAL_PHASE_ANDROID_DEV_V1", it.readUTF()); assertEquals(f.identity.identitySha256, it.readUTF())
        }
        assertEquals(sha(bytes), result.phaseSha256); assertEquals(history + (phase to result.phaseSha256), files(f.anchor))
        assertEquals(before, files(f.root)); f.stableDenial { f.prepare() }
    }

    @Test fun d02RestartOriginalPhaseAllIdentitiesStable() {
        val f = pinned("d02"); val actual = f.prepare(); val anchor = files(f.anchor); val root = durableFiles(f.root)
        val identities = dbNames.associateWith { stat(f.stage().resolve(it)) }
        assertEquals(actual, f.inspect()); assertEquals(actual, f.inspect())
        assertEquals(identities, dbNames.associateWith { stat(f.stage().resolve(it)) })
        assertEquals(anchor, files(f.anchor)); assertEquals(root, durableFiles(f.root))
    }

    @Test fun d03BeforePhaseMutationDeniedAfterPhaseMutableDataAuthenticIdentity() {
        val a = pinned("d03-before")
        mutate(a) { updateProfile(it, "before-phase") }
        a.stableDenial { a.prepare() }; assertFalse(Files.exists(a.anchor.resolve(phase)))
        val f = pinned("d03-after"); val actual = f.prepare(); val old = files(f.root)
        val inode = stat(f.stage().resolve("reality.db"))
        mutate(f) { updateProfile(it, "after-phase") }
        assertNotEquals(old, files(f.root)); assertEquals(inode, stat(f.stage().resolve("reality.db")))
        val changed = durableFiles(f.root); val records = files(f.anchor)
        assertEquals(actual, f.inspect()); assertEquals(changed, durableFiles(f.root)); assertEquals(records, files(f.anchor))
        f.stableDenial { BetaGenesisMaterialPin.verifyPristineAndroidDev(f.proof(), f.gate) }
    }

    @Test fun d04PhysicalReplacementEvenSameBytesDeniesAllFiveAndOriginalRecords() {
        val f = pinned("d04"); val expected = f.prepare()
        val paths = dbNames.map { f.stage().resolve(it) } + listOf("generation-format-00000000000000000001.bin",
            "descriptor-00000000000000000001.bin").map { f.stage().resolve(it) } +
            listOf(f.active.resolve(finalName), f.root.resolve("finance9-dev-root.lock")) +
            listOf(prior, seal, selection, reservation, pin, phase).map { f.anchor.resolve(it) }
        for (path in paths) {
            val old = Files.move(path, retained("phase-original-")); Files.copy(old, path, COPY_ATTRIBUTES)
            assertNotEquals(stat(old), stat(path))
            f.stableDenial { f.inspect() }
            // Test-only restoration of the original inode, not application recovery.
            Files.move(path, retained("phase-replacement-")); Files.move(old, path)
        }
        assertEquals(expected, f.inspect())
        val stage = f.stage(); val old = Files.move(stage, retained("phase-stage-"))
        Files.createDirectory(stage, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
            java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")))
        Files.list(old).use { it.toList().forEach { p -> Files.move(p, stage.resolve(p.fileName)) } }
        f.stableDenial { f.inspect() }
    }

    @Test fun d05WrongExpectedAndRevokedKeyOriginalPhaseFailure() {
        val f = pinned("d05"); f.prepare()
        for (r in listOf(f.req.copy(installationId = UUID.randomUUID().toString()),
            f.req.copy(operation = MaintenanceOperationId("foreign-op")),
            f.req.copy(descriptor = f.req.descriptor.copy(generationId = StorageGenerationId("other"))))) {
            deny { BetaGenesisMaterialAdmission.inspectAndroidDev(FaroV5BetaAndroidGenesisIdentity.platformDev(app, r), f.gate) }
        }
        val phasePath = f.anchor.resolve(phase); val bytes = Files.readAllBytes(phasePath)
        Files.write(phasePath, bytes.copyOf(17)); f.stableDenial { f.inspect() }; Files.write(phasePath, bytes)
        val pointer = f.active.resolve(finalName)
        val original = Files.readAllBytes(pointer); val modified = Files.getLastModifiedTime(pointer, NOFOLLOW_LINKS)
        Files.write(pointer, ActiveGenerationPointerCodec.encode(ActiveGenerationPointer(2L, f.req.descriptor.generationId)))
        f.stableDenial { f.inspect() }; Files.write(pointer, original); Files.setLastModifiedTime(pointer, modified)
        f.inspect()
        val proof = f.proof()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(FaroV5BetaAndroidGenesisIdentity.alias(f.req))
        f.stableDenial { BetaGenesisMaterialAdmission.inspectAndroidDev(proof, f.gate) }
    }

    @Test fun d06InterruptedPhaseAndDurableReopenNoAutomaticRepair() {
        val a = pinned("d06-before")
        a.interrupt(BetaGenesisMaterialAdmission.Fault.BEFORE_CREATE)
        assertFalse(Files.exists(a.anchor.resolve(phase))); a.prepare(); a.inspect()
        val b = pinned("d06-partial")
        b.interrupt(BetaGenesisMaterialAdmission.Fault.AFTER_CREATE)
        assertEquals(0L, Files.size(b.anchor.resolve(phase))); b.stableDenial { b.prepare() }; b.stableDenial { b.inspect() }
        val c = pinned("d06-durable")
        c.interrupt(BetaGenesisMaterialAdmission.Fault.AFTER_DURABLE)
        val id = stat(c.anchor.resolve(phase)); val result = c.inspect()
        assertEquals(result, c.inspect()); assertEquals(id, stat(c.anchor.resolve(phase))); c.stableDenial { c.prepare() }
    }

    /** Reproduce an authentic WAL-only snapshot using SQLite-generated main/WAL
     * bytes in a synthetic fixture. This is not an actual process-kill test. */
    private fun walOnly(f: Fixture, action: (SQLiteDatabase) -> Unit): Pair<Path, String> {
        val path = f.stage().resolve("reality.db"); val wal = f.stage().resolve("reality.db-wal")
        val shm = f.stage().resolve("reality.db-shm"); val id = stat(path)
        lateinit var main: ByteArray; lateinit var frames: ByteArray
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            SQLiteDatabase.openDatabase(path.toString(), null, SQLiteDatabase.OPEN_READWRITE or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).use { db ->
                db.rawQuery("PRAGMA wal_autocheckpoint=0", null).use { check(it.moveToFirst()) }
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { check(it.moveToFirst() && it.getLong(0) == 0L) }
                main = Files.readAllBytes(path)
                action(db)
                frames = Files.readAllBytes(wal); check(frames.size > 32)
                assertArrayEquals(main, Files.readAllBytes(path))
            }
            // SQLite may checkpoint on close; retain the original main inode and
            // replay exactly its observed pre-checkpoint bytes and WAL frames.
            if (Files.exists(wal, NOFOLLOW_LINKS)) Files.move(wal, retained("fixture-closed-wal-"))
            if (Files.exists(shm, NOFOLLOW_LINKS)) Files.move(shm, retained("fixture-closed-shm-"))
            Files.write(path, main); Files.write(wal, frames, CREATE_NEW)
            assertEquals(id, stat(path))
        }
        return wal to sha(frames)
    }

    @Test fun d07ActualWalFramesVisibleAndInvalidSidecarsDenied() {
        val f = pinned("d07-data"); val expected = f.prepare()
        val (wal, digest) = walOnly(f) { updateProfile(it, "wal-only") }
        val main = sha(Files.readAllBytes(f.stage().resolve("reality.db")))
        assertEquals(expected, f.inspect()); assertEquals(digest, sha(Files.readAllBytes(wal)))
        assertEquals(main, sha(Files.readAllBytes(f.stage().resolve("reality.db"))))
        // A WAL-only schema change must be seen and rejected, not ignored via immutable=1.
        val g = pinned("d07-schema"); g.prepare()
        val (alteredWal, alteredHash) = walOnly(g) { db ->
            db.execSQL("CREATE TABLE beta_schema_intruder (id INTEGER PRIMARY KEY)")
            db.rawQuery("SELECT name FROM sqlite_master WHERE name='beta_schema_intruder'", null).use { check(it.moveToFirst()) }
        }
        deny { g.inspect() }; assertEquals(alteredHash, sha(Files.readAllBytes(alteredWal)))
        val h = pinned("d07-invalid"); h.prepare()
        val invalid = h.stage().resolve("workspace.db-wal")
        Files.createSymbolicLink(invalid, h.stage().resolve("reality.db"))
        deny { h.inspect() }; assertTrue(Files.isSymbolicLink(invalid))
        Files.move(invalid, retained("phase-symlink-"))
        val linkFailure = runCatching { Files.createLink(invalid, h.stage().resolve("workspace.db")) }.exceptionOrNull()
        if (linkFailure == null) {
            deny { h.inspect() }; assertEquals(stat(invalid), stat(h.stage().resolve("workspace.db")))
            Files.delete(invalid) // fixture-created alias only; not the original database
        } else {
            // API35 SELinux can deny hardlinks itself. Do not claim the
            // application rejection ran when the OS prevented the fixture.
            assertTrue(linkFailure is java.nio.file.AccessDeniedException)
            assertFalse(Files.exists(invalid, NOFOLLOW_LINKS))
            android.util.Log.i("FaroBetaMaterial", "D07 hardlink creation denied by Android")
        }
        Files.write(invalid, byteArrayOf(1, 2, 3), CREATE_NEW)
        deny { h.inspect() }; assertArrayEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(invalid))
        Files.move(invalid, retained("phase-malformed-wal-"))
        Files.write(h.stage().resolve("reality.db-journal"), byteArrayOf(9, 7, 5), CREATE_NEW)
        deny { h.inspect() }; assertArrayEquals(byteArrayOf(9, 7, 5), Files.readAllBytes(h.stage().resolve("reality.db-journal")))
    }

    @Test fun d08ActualLeaseExclusionAndQuarantineNoReissue() {
        val f = pinned("d08")
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            assertTrue(runCatching { f.prepare() }.exceptionOrNull() is OverlappingFileLockException)
        }
        f.interrupt(BetaGenesisMaterialAdmission.Fault.AFTER_CREATE) {
            throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
        }
        assertTrue(runCatching { FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()) }.exceptionOrNull() is OverlappingFileLockException)
        f.stableDenial { f.prepare() }; f.stableDenial { f.inspect() }
    }

    @Test fun d09RealSchemaForeignKeyAndCorruptionFailClosed() {
        val a = pinned("d09-schema"); a.prepare()
        mutate(a) { it.execSQL("CREATE TABLE unexpected_schema (id INTEGER PRIMARY KEY)") }
        val schemaFailure = runCatching { a.inspect() }.exceptionOrNull()
        assertEquals("Mutable material schema identity changed", schemaFailure?.message)
        val b = pinned("d09-fk"); b.prepare()
        mutate(b, "workspace.db") { db ->
            db.setForeignKeyConstraintsEnabled(false)
            db.execSQL("UPDATE workspace_meta SET active_id='missing-conversation' WHERE singleton=1")
            db.rawQuery("PRAGMA foreign_key_check", null).use { check(it.moveToFirst()) }
        }
        val fkFailure = runCatching { b.inspect() }.exceptionOrNull()
        assertNotNull(fkFailure)
        assertTrue(checkNotNull(fkFailure).stackTrace.any { it.className.endsWith("BetaGenesisEmptyStoreReadback") &&
            it.methodName == "verifyMaterialSchemaDev" })
        val c = pinned("d09-corrupt"); c.prepare()
        FileDevRootLease.acquireExisting(c.root, c.gate).use {
            Files.write(c.stage().resolve("reality.db"), byteArrayOf(0, 1, 2, 3))
        }
        c.stableDenial { c.inspect() }
    }

    @Test fun d10NoLegacyOrPristineRuntimeReopenNoOwnerEgress() {
        val f = pinned("d10"); f.prepare()
        f.stableDenial { BetaGenesisMaterialPin.certifyAndroidDev(f.proof(), f.gate) }
        f.stableDenial { BetaGenesisMaterialPin.verifyPristineAndroidDev(f.proof(), f.gate) }
        f.stableDenial { FileBetaGenesisFirstPointer.recoverAndroidDev(f.proof(), f.gate) }
        f.stableDenial { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(f.root) }
        f.stableDenial { FileActiveGenerationPointer(f.root).compareAndSet(f.req.descriptor.generationId, StorageGenerationId("other")) }
        assertEquals(35, Build.VERSION.SDK_INT); assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, app.packageManager.checkPermission(Manifest.permission.INTERNET, app.packageName))
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
    }
}
