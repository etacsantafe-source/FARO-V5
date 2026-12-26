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
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FaroV5BetaGenesisSealTest {
    @TempDir lateinit var temp: Path
    private val record = "beta-genesis-seal-v1.bin"
    private val intent = "beta-genesis-intent-v1.bin"
    private fun key(): SecretKey = KeyGenerator.getInstance("HmacSHA256").apply { init(256) }.generateKey()
    private fun privateDirectory(p: Path) =
        Files.createDirectory(p, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))).toRealPath()
    private data class Fixture(val parent: Path, val anchor: Path, val req: BetaGenesisInstallRequest, val key: SecretKey,
        val gate: SingleProcessMaterialWriteGate) {
        val root get() = parent.resolve("faro-beta-genesis-" + req.installationId)
        fun create() = FileBetaGenesisRootCustodian.createFreshDev(parent, anchor, req, key, gate)
        fun verify() = FileBetaGenesisRootCustodian.verifySealedDev(parent, anchor, req, key)
        fun stage() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId)
    }
    private fun fixture(n: String) = Fixture(privateDirectory(temp.resolve(n + "-root")), privateDirectory(temp.resolve(n + "-anchor")),
        BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-seal-" + n),
            StorageGenerationDescriptor(StorageGenerationId("seal-" + n), "genesis-r3b2a", 1L)), key(), SingleProcessMaterialWriteGate())
    private fun seal(f: Fixture) = f.create().use { FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(it, 2L) }
    private fun noPointer(f: Fixture) = assertTrue(Files.list(f.root.resolve("bootstrap/active")).use { it.findAny().isEmpty })
    private fun files(p: Path) = Files.walk(p).use { paths ->
        paths.filter { Files.isRegularFile(it) }.toList().associate { p.relativize(it).toString() to Files.readAllBytes(it).toList() }
    }

    @Test fun e01RealBuildSealAndRestartReadback() {
        val f = fixture("e01")
        val result = seal(f)
        assertEquals(f.req, result.request)
        assertEquals(result, f.verify())
        assertEquals(setOf(intent, record), Files.list(f.anchor).use { it.map { p -> p.fileName.toString() }.toList().toSet() })
        assertEquals(7L, Files.list(f.stage().directory).use { it.count() })
        noPointer(f)
        assertThrows(Exception::class.java) { FileActiveGenerationPointer(f.root).compareAndSet(null, f.req.descriptor.generationId) }
    }

    @Test fun e02IndependentMacClosedHashesAndSourceAudit() {
        val f = fixture("e02")
        var source: String? = null
        val e = f.create().use { c -> FaroV5BetaCleanGenesisStage { step, stage ->
            if (step == "planning8") source = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(stage, false)
        }.buildAndSealAuthenticatedDev(c, 2L) }
        val bytes = Files.readAllBytes(f.anchor.resolve(record))
        val body = bytes.copyOfRange(0, bytes.size - 32)
        assertArrayEquals(Mac.getInstance("HmacSHA256").apply { init(f.key) }.doFinal(body), bytes.copyOfRange(body.size, bytes.size))
        val digest = MessageDigest.getInstance("SHA-256")
        for (n in GenerationStoreFiles.WORKSPACE_V2) digest.update(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f.stage().directory.resolve(n))))
        assertEquals(java.util.HexFormat.of().formatHex(digest.digest()), e.closedFingerprint)
        assertEquals(source, e.sourceFingerprint)
        assertEquals(java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), e.sealSha256)
    }

    @Test fun e03WrongIndependentKeyOperationGenerationAndInstallRejected() {
        val f = fixture("e03")
        seal(f)
        assertThrows(Exception::class.java) { FileBetaGenesisRootCustodian.verifySealedDev(f.parent, f.anchor, f.req, key()) }
        for (r in listOf(f.req.copy(operation = MaintenanceOperationId("other")),
            f.req.copy(installationId = UUID.randomUUID().toString()),
            f.req.copy(descriptor = f.req.descriptor.copy(generationId = StorageGenerationId("other"))),
            f.req.copy(descriptor = f.req.descriptor.copy(schemaSetFingerprint = "other")))) {
            assertThrows(Exception::class.java) { FileBetaGenesisRootCustodian.verifySealedDev(f.parent, f.anchor, r, f.key) }
        }
        assertEquals(f.req, f.verify().request)
        val fresh = fixture("e03-empty")
        fresh.create().use { c ->
            assertThrows(Exception::class.java) { c.withFreshStageBuild { it.sealCompletedDev("0".repeat(64), "1".repeat(64), 2L) {} } }
            assertFalse(Files.exists(fresh.anchor.resolve(record)))
        }
    }

    @Test fun e04PhysicalMemberAndDirectoryReplacementAliasesRejected() {
        for (kind in listOf("db", "marker", "descriptor", "dir", "link", "root-marker", "prior")) {
            val f = fixture("e04-" + kind)
            seal(f)
            val dir = f.stage().directory
            val file = when (kind) {
                "marker" -> dir.resolve("generation-format-00000000000000000001.bin")
                "descriptor" -> dir.resolve("descriptor-00000000000000000001.bin")
                "root-marker" -> f.root.resolve(".faro-beta-genesis-dev-intent")
                "prior" -> f.anchor.resolve(intent)
                "dir" -> dir
                else -> dir.resolve("reality.db")
            }
            val old = Files.move(file, temp.resolve("old-" + kind))
            if (kind == "link") Files.createSymbolicLink(file, old)
            else if (kind == "dir") {
                Files.createDirectory(file)
                Files.list(old).use { p -> p.forEach { Files.copy(it, file.resolve(it.fileName), java.nio.file.StandardCopyOption.COPY_ATTRIBUTES) } }
            } else Files.copy(old, file, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
            assertThrows(Exception::class.java) { f.verify() }
            assertTrue(Files.exists(old))
        }
    }

    @Test fun e05SidecarAndChangedMaterialBeforeSealRejected() {
        for (kind in listOf("wal", "row")) {
            val f = fixture("e05-" + kind)
            f.create().use { c ->
                val builder = FaroV5BetaCleanGenesisStage { step, s ->
                    if (step == "before-genesis-seal") {
                        if (kind == "wal") Files.write(s.directory.resolve("reality.db-wal"), byteArrayOf(1))
                        else BundledSQLiteDriver().open(s.directory.resolve("reality.db").toString()).use { db ->
                            db.execSQL("UPDATE profile_state SET display_name='unexpected' WHERE singleton_id=1")
                            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { check(it.step() && it.getLong(0) == 0L) }
                        }
                    }
                }
                assertThrows(Exception::class.java) { builder.buildAndSealAuthenticatedDev(c, 2L) }
                assertFalse(Files.exists(f.anchor.resolve(record)))
                noPointer(f)
            }
        }
    }

    @Test fun e06MissingTamperedTruncatedAndTrailingRecordRejected() {
        val f = fixture("e06")
        seal(f)
        val path = f.anchor.resolve(record)
        val original = Files.readAllBytes(path)
        for (bad in listOf(original.copyOf(original.size - 1), original + byteArrayOf(0),
            original.clone().also { it[10] = (it[10].toInt() xor 1).toByte() })) {
            Files.write(path, bad)
            assertThrows(Exception::class.java) { f.verify() }
            assertArrayEquals(bad, Files.readAllBytes(path))
        }
        Files.move(path, temp.resolve("preserved-bad-seal"))
        assertThrows(Exception::class.java) { f.verify() }
        assertThrows(Exception::class.java) { f.create() }
        val g = fixture("e06-prior")
        seal(g)
        val prior = g.anchor.resolve(intent)
        val malformed = Files.readAllBytes(prior).copyOf(10)
        Files.write(prior, malformed)
        assertThrows(Exception::class.java) { g.verify() }
        assertArrayEquals(malformed, Files.readAllBytes(prior))
        Files.move(prior, temp.resolve("preserved-bad-prior"))
        assertThrows(Exception::class.java) { g.verify() }
    }

    @Test fun e07NoSecondBuildForeignRecordOrEscapedBorrow() {
        val a = fixture("e07-a"); val b = fixture("e07-b")
        val first = a.create().use { c ->
            val r = FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(c, 2L)
            assertThrows(Exception::class.java) { FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(c, 2L) }
            r
        }
        seal(b)
        val before = Files.readAllBytes(a.anchor.resolve(record))
        Files.copy(b.anchor.resolve(record), a.anchor.resolve(record), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        assertThrows(Exception::class.java) { a.verify() }
        assertThrows(Exception::class.java) { a.create() }
        assertNotEquals(first.sealSha256, java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(a.anchor.resolve(record)))))
        assertNotNull(before)
        val c = fixture("e07-c")
        c.create().use { custodian ->
            val escaped = custodian.withFreshStageBuild { it }
            assertThrows(Exception::class.java) { escaped.sealCompletedDev("0".repeat(64), "0".repeat(64), 2L) {} }
            assertFalse(Files.exists(c.anchor.resolve(record)))
        }
    }

    @Test fun e08InterruptionBeforeAndAfterDurableSealPreservesState() {
        for (step in listOf("before-genesis-seal", "after-genesis-seal")) {
            val f = fixture("e08-" + step)
            f.create().use { c ->
                assertThrows(Exception::class.java) { FaroV5BetaCleanGenesisStage { name, _ ->
                    if (name == step) error("injected interruption " + step)
                }.buildAndSealAuthenticatedDev(c, 2L) }
                assertThrows(Exception::class.java) { FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(c, 2L) }
                noPointer(f)
            }
            if (step == "after-genesis-seal") assertEquals(f.req, f.verify().request)
            else assertThrows(Exception::class.java) { f.verify() }
            assertThrows(Exception::class.java) { f.create() }
        }
    }

    @Test fun e09IndependentReadOnlyVerificationPreservesRootAndNoGrant() {
        val f = fixture("e09")
        val e = seal(f)
        val r = files(f.root); val a = files(f.anchor)
        assertEquals(e, f.verify()); assertEquals(e, f.verify())
        assertEquals(r, files(f.root)); assertEquals(a, files(f.anchor))
        noPointer(f)
        assertThrows(Exception::class.java) { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(f.root) }
        assertThrows(Exception::class.java) { FileBetaGenesisRootCustodian.verifyExistingDev(f.parent, f.anchor, f.req, f.key) }
    }

    @Test fun e10UncertainCloseQuarantinesAndNoSealOfPartialBuild() {
        val f = fixture("e10")
        val c = f.create()
        assertThrows(StoreCloseUnverified::class.java) { FaroV5BetaCleanGenesisStage { step, _ ->
            if (step == "finance9") throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
        }.buildAndSealAuthenticatedDev(c, 2L) }
        assertFalse(Files.exists(f.anchor.resolve(record)))
        assertThrows(IllegalStateException::class.java) { c.close() }
        assertThrows(OverlappingFileLockException::class.java) { FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()) }
        noPointer(f)
    }
}
