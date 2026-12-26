package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FaroV5BetaGenesisFirstPointerTest {
    @TempDir lateinit var temp: Path
    private val intent = "beta-genesis-first-pointer-intent-v1.bin"
    private val seal = "beta-genesis-seal-v1.bin"
    private val tmp = ".beta-first-pointer-v1.tmp"
    private val finalName = "active-00000000000000000001.bin"
    private fun key(): SecretKey = KeyGenerator.getInstance("HmacSHA256").apply { init(256) }.generateKey()
    private fun privateDirectory(p: Path) = Files.createDirectory(p,
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))).toRealPath()
    private data class Fixture(val parent: Path, val anchor: Path, val req: BetaGenesisInstallRequest, val key: SecretKey,
        val gate: SingleProcessMaterialWriteGate) {
        val root get() = parent.resolve("faro-beta-genesis-" + req.installationId)
        val active get() = root.resolve("bootstrap/active")
        fun select(fault: (FileBetaGenesisFirstPointer.FixturePoint) -> Unit = {}) =
            FileBetaGenesisFirstPointer.selectDev(parent, anchor, req, key, gate, fault)
        fun recover() = FileBetaGenesisFirstPointer.recoverDev(parent, anchor, req, key, gate)
        fun stage() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun pointer() = FileActiveGenerationPointer(root).read()
    }
    private fun freshFixture(n: String): Fixture = Fixture(privateDirectory(temp.resolve(n + "-r")), privateDirectory(temp.resolve(n + "-a")),
        BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-pointer-" + n),
            StorageGenerationDescriptor(StorageGenerationId("pointer-" + n), "genesis-r3b2b", 1L)), key(), SingleProcessMaterialWriteGate())
    private fun fixture(n: String): Fixture {
        val f = freshFixture(n)
        FileBetaGenesisRootCustodian.createFreshDev(f.parent, f.anchor, f.req, f.key, f.gate).use { c ->
            FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(c, 2L)
        }
        return f
    }
    private fun names(p: Path) = Files.list(p).use { it.map { q -> q.fileName.toString() }.toList().toSet() }
    private fun files(p: Path) = Files.walk(p).use { paths ->
        paths.filter { Files.isRegularFile(it) }.toList().associate { p.relativize(it).toString() to Files.readAllBytes(it).toList() }
    }
    private fun sha(b: ByteArray) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))

    @Test fun p01FirstPointerAuthenticFiveStoreStillParked() {
        val f = fixture("p01")
        val source = files(f.stage())
        assertNull(f.pointer())
        val result = f.select()
        assertEquals(ActiveGenerationPointer(1L, f.req.descriptor.generationId), result.pointer)
        assertEquals(result.pointer, f.pointer())
        assertEquals(setOf(finalName), names(f.active))
        assertEquals(source, files(f.stage()))
        assertThrows(Exception::class.java) { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(f.root) }
        assertThrows(Exception::class.java) { FileActiveGenerationPointer(f.root).compareAndSet(result.pointer.generationId, StorageGenerationId("other")) }
    }

    @Test fun p02IndependentPublicationMacAndActualFullPointer() {
        val f = fixture("p02")
        val prior = FileBetaGenesisRootCustodian.verifySealedDev(f.parent, f.anchor, f.req, f.key)
        val result = f.select()
        val bytes = Files.readAllBytes(f.anchor.resolve(intent))
        val body = bytes.copyOfRange(0, bytes.size - 32)
        assertArrayEquals(Mac.getInstance("HmacSHA256").apply { init(f.key) }.doFinal(body), bytes.copyOfRange(body.size, bytes.size))
        assertEquals(sha(bytes), result.publicationIntentSha256)
        assertEquals(prior.sealSha256, result.sealSha256)
        assertEquals(result.pointer, f.pointer())
        assertEquals(result, f.recover())
        assertEquals(1L, (Files.getAttribute(f.active.resolve(finalName), "unix:nlink") as Number).toLong())
    }

    @Test fun p03WrongKeyInstallGenerationAndOperationCannotSelectOrRecover() {
        val f = fixture("p03")
        val wrong = listOf(f.req.copy(operation = MaintenanceOperationId("wrong-op")),
            f.req.copy(installationId = UUID.randomUUID().toString()),
            f.req.copy(descriptor = f.req.descriptor.copy(generationId = StorageGenerationId("wrong-generation"))))
        assertThrows(Exception::class.java) { FileBetaGenesisFirstPointer.selectDev(f.parent, f.anchor, f.req, key(), f.gate) }
        wrong.forEach { r -> assertThrows(Exception::class.java) { FileBetaGenesisFirstPointer.selectDev(f.parent, f.anchor, r, f.key, f.gate) } }
        assertTrue(names(f.active).isEmpty())
        val result = f.select()
        wrong.forEach { r -> assertThrows(Exception::class.java) { FileBetaGenesisFirstPointer.recoverDev(f.parent, f.anchor, r, f.key, f.gate) } }
        assertThrows(Exception::class.java) { FileBetaGenesisFirstPointer.recoverDev(f.parent, f.anchor, f.req, key(), f.gate) }
        assertEquals(result, f.recover())
    }

    private fun mutateProfile(file: Path) {
        BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("UPDATE profile_state SET display_name='synthetic mutation', provenance='DECLARED_BY_USER', revision=1 WHERE singleton_id=1")
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { check(it.step() && it.getLong(0) == 0L) }
            db.prepare("SELECT display_name,provenance,revision FROM profile_state WHERE singleton_id=1").use {
                check(it.step() && it.getText(0) == "synthetic mutation" && it.getText(1) == "DECLARED_BY_USER" &&
                    it.getLong(2) == 1L && !it.step())
            }
        }
    }

    @Test fun p04StageSealAndDirectoryChangesDeniedWithoutRepair() {
        // B2a E05's invalid SQL did not prove an actual row change. The mutation below
        // must really complete before the expected failure, and no seal may be published.
        val fresh = freshFixture("p04-before-seal")
        var changed = false
        FileBetaGenesisRootCustodian.createFreshDev(fresh.parent, fresh.anchor, fresh.req, fresh.key, fresh.gate).use { c ->
            assertThrows(Exception::class.java) {
                FaroV5BetaCleanGenesisStage { step, stage ->
                    if (step == "before-genesis-seal") {
                        mutateProfile(stage.directory.resolve("reality.db"))
                        changed = true
                    }
                }.buildAndSealAuthenticatedDev(c, 2L)
            }
            assertTrue(changed, "Synthetic mutation must succeed before the seal rejection")
            assertFalse(Files.exists(fresh.anchor.resolve(seal)))
            assertTrue(names(fresh.active).isEmpty())
        }
        for (kind in listOf("wal", "row", "member", "active-dir")) {
            val f = fixture("p04-" + kind)
            when (kind) {
                "wal" -> Files.write(f.stage().resolve("reality.db-wal"), byteArrayOf(1, 2, 3))
                "row" -> mutateProfile(f.stage().resolve("reality.db"))
                "member" -> {
                    val q = f.stage().resolve("workspace.db")
                    val old = Files.move(q, temp.resolve("old-workspace"))
                    Files.copy(old, q, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
                }
                "active-dir" -> {
                    Files.move(f.active, temp.resolve("old-active"))
                    Files.createDirectory(f.active)
                }
            }
            val before = files(f.root)
            assertThrows(Exception::class.java) { f.select() }
            assertEquals(before, files(f.root))
            assertTrue(names(f.active).isEmpty())
            assertFalse(Files.exists(f.anchor.resolve(intent)))
        }
    }

    @Test fun p05AbsentSealWrongDescriptorOrTamperedIntentBlocks() {
        val f = fixture("p05-seal")
        Files.move(f.anchor.resolve(seal), temp.resolve("retained-seal"))
        assertThrows(Exception::class.java) { f.select() }
        assertTrue(names(f.active).isEmpty())
        val g = fixture("p05-descriptor")
        val path = g.stage().resolve("descriptor-00000000000000000001.bin")
        Files.write(path, byteArrayOf(3))
        assertThrows(Exception::class.java) { g.select() }
        val h = fixture("p05-intent")
        val e = h.select()
        val i = h.anchor.resolve(intent)
        val bytes = Files.readAllBytes(i)
        val bad = bytes.clone().also { it[8] = (it[8].toInt() xor 1).toByte() }
        Files.write(i, bad)
        assertThrows(Exception::class.java) { h.recover() }
        assertArrayEquals(bad, Files.readAllBytes(i))
        assertEquals(e.pointer, h.pointer())
    }

    @Test fun p06ConflictForeignFinalAndDuplicateNoOverwrite() {
        val a = fixture("p06-foreign")
        val candidate = byteArrayOf(7, 8, 9)
        assertThrows(Exception::class.java) { a.select { at ->
            if (at == FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) Files.write(a.active.resolve(finalName), candidate)
        } }
        assertArrayEquals(candidate, Files.readAllBytes(a.active.resolve(finalName)))
        assertThrows(Exception::class.java) { a.recover() }
        assertArrayEquals(candidate, Files.readAllBytes(a.active.resolve(finalName)))
        val b = fixture("p06-duplicate")
        val e = b.select()
        val original = files(b.root)
        assertThrows(Exception::class.java) { b.select() }
        assertEquals(original, files(b.root)); assertEquals(e, b.recover())
        val target = b.active.resolve(finalName)
        val saved = Files.move(target, temp.resolve("old-original"))
        Files.copy(saved, target, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
        assertThrows(Exception::class.java) { b.recover() }
    }

    @Test fun p07InterruptedBeforeDurableIntentLeavesUnknownTemp() {
        val f = fixture("p07")
        assertThrows(Exception::class.java) { f.select { at ->
            if (at == FileBetaGenesisFirstPointer.FixturePoint.BEFORE_INTENT) error("injected before original intent")
        } }
        assertEquals(setOf(tmp), names(f.active))
        assertFalse(Files.exists(f.anchor.resolve(intent)))
        val before = files(f.root)
        assertThrows(Exception::class.java) { f.recover() }
        assertThrows(Exception::class.java) { f.select() }
        assertEquals(before, files(f.root)); assertNull(f.pointer())
    }

    @Test fun p08RecoverAfterIntentOrLinkUsingSameInode() {
        for (point in listOf(FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT, FileBetaGenesisFirstPointer.FixturePoint.AFTER_LINK)) {
            val f = fixture("p08-" + point.name)
            assertThrows(Exception::class.java) { f.select { at -> if (at == point) error("injected interruption") } }
            val staged = f.active.resolve(tmp)
            val original = Files.readAllBytes(staged)
            val ino = Files.getAttribute(staged, "unix:ino")
            assertTrue(Files.exists(f.anchor.resolve(intent)))
            if (point == FileBetaGenesisFirstPointer.FixturePoint.AFTER_LINK)
                assertTrue(Files.isSameFile(staged, f.active.resolve(finalName)))
            val r = f.recover()
            assertEquals(1L, r.pointer.sequence)
            assertEquals(ino, Files.getAttribute(f.active.resolve(finalName), "unix:ino"))
            assertArrayEquals(original, Files.readAllBytes(f.active.resolve(finalName)))
            assertEquals(setOf(finalName), names(f.active))
            assertEquals(r, f.recover())
        }
    }

    @Test fun p09PostUnlinkRecoveryIdempotentWithoutMaterialMutation() {
        val f = fixture("p09")
        assertThrows(Exception::class.java) { f.select { at ->
            if (at == FileBetaGenesisFirstPointer.FixturePoint.AFTER_UNLINK) error("injected after unlink")
        } }
        assertEquals(setOf(finalName), names(f.active))
        val before = files(f.root); val anchor = files(f.anchor)
        val r = f.recover(); assertEquals(r, f.recover())
        assertEquals(before, files(f.root)); assertEquals(anchor, files(f.anchor))
        assertEquals(r.pointer, f.pointer())
        assertThrows(Exception::class.java) { FileBetaGenesisRootCustodian.verifySealedDev(f.parent, f.anchor, f.req, f.key) }
    }

    @Test fun p10RealWriterExclusionAndInjectedUnverifiedCloseFailClosed() {
        val f = fixture("p10")
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            assertThrows(OverlappingFileLockException::class.java) { f.select() }
            assertTrue(names(f.active).isEmpty())
        }
        assertThrows(StoreCloseUnverified::class.java) { f.select { at ->
            if (at == FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) {
                val p = ProcessBuilder("python3", "-c",
                    "import fcntl,sys\nf=open(sys.argv[1],'r+b')\ntry:\n fcntl.lockf(f,fcntl.LOCK_EX|fcntl.LOCK_NB)\nexcept BlockingIOError:\n sys.exit(0)\nsys.exit(3)",
                    f.root.resolve("finance9-dev-root.lock").toString()).redirectErrorStream(true).start()
                assertTrue(p.waitFor(10, TimeUnit.SECONDS)); assertEquals(0, p.exitValue(), p.inputStream.bufferedReader().readText())
                throw StoreCloseUnverified(IllegalStateException("injected native close uncertainty"), AutoCloseable {})
            }
        } }
        assertTrue(Files.exists(f.anchor.resolve(intent)))
        assertEquals(setOf(tmp), names(f.active))
        assertThrows(OverlappingFileLockException::class.java) { f.recover() }
        assertNull(f.pointer())
    }
}
