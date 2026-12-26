package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FaroV5BetaGenesisCustodyTest {
    @TempDir lateinit var temp: Path
    private val marker = ".faro-beta-genesis-dev-intent"
    private val record = "beta-genesis-intent-v1.bin"
    private fun privateDirectory(path: Path) =
        Files.createDirectory(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))).toRealPath()
    private fun key(): SecretKey = KeyGenerator.getInstance("HmacSHA256").apply { init(256) }.generateKey()
    private data class Fixture(val parent: Path, val anchor: Path, val request: BetaGenesisInstallRequest, val key: SecretKey,
        val gate: SingleProcessMaterialWriteGate) {
        val root get() = parent.resolve("faro-beta-genesis-" + request.installationId)
        fun create() = FileBetaGenesisRootCustodian.createFreshDev(parent, anchor, request, key, gate)
        fun observe() = FileBetaGenesisRootCustodian.verifyExistingDev(parent, anchor, request, key)
    }
    private fun fixture(name: String): Fixture = Fixture(privateDirectory(temp.resolve(name + "-root")),
        privateDirectory(temp.resolve(name + "-anchor")),
        BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-b1-" + name),
            StorageGenerationDescriptor(StorageGenerationId("stage-" + name), "genesis-r3b1", 1L)), key(), SingleProcessMaterialWriteGate())
    private fun snapshot(dir: Path): Map<String, List<Byte>> = Files.list(dir).use { entries ->
        entries.filter { Files.isRegularFile(it) }.toList().associate { it.fileName.toString() to Files.readAllBytes(it).toList() }
    }
    private fun noMaterial(root: Path) { assertFalse(Files.exists(root.resolve("generations"))) }

    @Test fun t01AuthenticatedIntentPrecedesRealFiveStoreBuild() {
        val f = fixture("t01")
        f.create().use { c ->
            val evidence = f.observe()
            assertEquals(f.request, evidence.request)
            assertEquals(c.root, evidence.root)
            noMaterial(c.root)
            var checked = false
            val result = FaroV5BetaCleanGenesisStage { step, _ ->
                if (step == "planning8") {
                    assertEquals(evidence, c.requireCurrentDevOnly())
                    checked = true
                }
            }.buildAuthenticatedDev(c, 2L)
            assertTrue(checked)
            assertEquals(mapOf("reality.db" to 16, "commercial-evidence.db" to 2, "web-evidence.db" to 2, "auxiliary.db" to 4, "workspace.db" to 4), result.storeVersions)
            assertEquals(f.request.descriptor, result.staged.descriptor)
            assertEquals(f.request.operation, result.operation)
            assertNull(FileActiveGenerationPointer(c.root).read())
        }
    }

    @Test fun t02IndependentMacAndExpectedBindings() {
        val f = fixture("t02")
        f.create().use { c ->
            val bytes = Files.readAllBytes(f.anchor.resolve(record))
            val payload = bytes.copyOfRange(0, bytes.size - 32)
            val independent = Mac.getInstance("HmacSHA256").apply { init(f.key) }.doFinal(payload)
            assertArrayEquals(independent, bytes.copyOfRange(bytes.size - 32, bytes.size))
            val changed = listOf(
                f.request.copy(operation = MaintenanceOperationId("other-operation")),
                f.request.copy(descriptor = f.request.descriptor.copy(generationId = StorageGenerationId("other-generation"))),
                f.request.copy(descriptor = f.request.descriptor.copy(schemaSetFingerprint = "other-profile")),
                f.request.copy(descriptor = f.request.descriptor.copy(createdAtEpochMillis = 3L)),
                f.request.copy(installationId = UUID.randomUUID().toString()),
            )
            for (request in changed) assertThrows(Exception::class.java) {
                FileBetaGenesisRootCustodian.verifyExistingDev(f.parent, f.anchor, request, f.key)
            }
            assertEquals(f.request, c.requireCurrentDevOnly().request)
            noMaterial(c.root)
        }
    }

    @Test fun t03WrongKeyTamperingTruncationAndTrailingRejected() {
        val f = fixture("t03")
        f.create().use { c ->
            val path = f.anchor.resolve(record)
            val bytes = Files.readAllBytes(path)
            assertThrows(IllegalStateException::class.java) { FileBetaGenesisRootCustodian.verifyExistingDev(f.parent, f.anchor, f.request, key()) }
            val tampered = bytes.clone().also { it[9] = (it[9].toInt() xor 1).toByte() }
            for (bad in listOf(tampered, bytes.copyOf(bytes.size - 1), bytes + byteArrayOf(1))) {
                Files.write(path, bad)
                assertThrows(IllegalStateException::class.java) { f.observe() }
                assertThrows(IllegalStateException::class.java) { FaroV5BetaCleanGenesisStage().buildAuthenticatedDev(c, 2L) }
                noMaterial(c.root)
                assertArrayEquals(bad, Files.readAllBytes(path))
            }
        }
    }

    @Test fun t04RootAnchorMarkerAndIntentPhysicalReplacementDenied() {
        for (kind in listOf("root", "anchor", "marker", "intent", "anchor-alias")) {
            val f = fixture("t04-" + kind)
            f.create().use { c ->
                val before = Files.readAllBytes(f.anchor.resolve(record))
                when (kind) {
                    "root" -> {
                        Files.move(f.root, f.parent.resolve("displaced"))
                        privateDirectory(f.root)
                    }
                    "anchor" -> {
                        val old = Files.move(f.anchor, temp.resolve("old-anchor"))
                        privateDirectory(f.anchor)
                        Files.copy(old.resolve(record), f.anchor.resolve(record))
                    }
                    "marker" -> Files.move(f.root.resolve(marker), f.root.resolve("marker-retained"))
                    "intent" -> Files.move(f.anchor.resolve(record), f.anchor.resolve("intent-retained"))
                    "anchor-alias" -> {
                        val old = Files.move(f.anchor, temp.resolve("alias-anchor"))
                        Files.createSymbolicLink(f.anchor, old)
                    }
                }
                assertThrows(Exception::class.java) { f.observe() }
                assertThrows(Exception::class.java) { FaroV5BetaCleanGenesisStage().buildAuthenticatedDev(c, 2L) }
                noMaterial(f.root)
                if (kind == "intent") assertArrayEquals(before, Files.readAllBytes(f.anchor.resolve("intent-retained")))
            }
        }
    }

    @Test fun t05NoDuplicateOrImplicitRecreate() {
        val f = fixture("t05")
        f.create().use { c ->
            val original = Files.readAllBytes(f.anchor.resolve(record))
            assertThrows(IllegalStateException::class.java) { f.create() }
            assertThrows(IllegalStateException::class.java) {
                FileBetaGenesisRootCustodian.createFreshDev(f.parent, f.anchor,
                    f.request.copy(installationId = UUID.randomUUID().toString()), f.key, f.gate)
            }
            assertArrayEquals(original, Files.readAllBytes(f.anchor.resolve(record)))
            Files.move(f.anchor.resolve(record), f.anchor.resolve("preserved"))
            assertThrows(IllegalStateException::class.java) { f.create() }
            assertArrayEquals(original, Files.readAllBytes(f.anchor.resolve("preserved")))
            noMaterial(c.root)
        }
    }

    @Test fun t06LegacyWriteBoundariesRemainDeniedWithoutMarker() {
        val f = fixture("t06")
        f.create().use { c ->
            Files.move(c.root.resolve(marker), f.anchor.resolve("retained-marker"))
            val pointer = FileActiveGenerationPointer(c.root)
            assertThrows(IllegalStateException::class.java) { pointer.compareAndSet(null, f.request.descriptor.generationId) }
            val journal = FileBootstrapJournal(c.root)
            assertThrows(IllegalStateException::class.java) { journal.create(BootstrapJournalEntry(f.request.operation,
                MaintenanceOperationKind.MIGRATION, null, f.request.descriptor.generationId, BootstrapPhase.PREPARING)) }
            assertThrows(IllegalStateException::class.java) { FileGenerationReplayFence(c.root).install(MaintenanceOperationKind.MIGRATION, f.request.descriptor.generationId) }
            assertThrows(IllegalStateException::class.java) { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(c.root) }
            assertNull(pointer.read())
            noMaterial(c.root)
        }
        val p2 = privateDirectory(temp.resolve("faro-p2-sql16-regression"))
        assertThrows(IllegalStateException::class.java) { FileActiveGenerationPointer(p2).compareAndSet(null, StorageGenerationId("p2")) }
        val legacy = privateDirectory(temp.resolve("ordinary-legacy"))
        assertNotNull(FileActiveGenerationPointer(legacy).compareAndSet(null, StorageGenerationId("legacy")))
    }

    @Test fun t07ExclusiveCustodyAcrossProcesses() {
        val f = fixture("t07")
        f.create().use { c ->
            assertThrows(OverlappingFileLockException::class.java) { FileDevRootLease.acquireExisting(c.root, SingleProcessMaterialWriteGate()) }
            val process = ProcessBuilder("python3", "-c",
                "import fcntl,sys\nf=open(sys.argv[1],'r+b')\ntry:\n fcntl.lockf(f,fcntl.LOCK_EX|fcntl.LOCK_NB)\nexcept BlockingIOError:\n sys.exit(0)\nsys.exit(3)",
                c.root.resolve("finance9-dev-root.lock").toString()).redirectErrorStream(true).start()
            assertTrue(process.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, process.exitValue(), process.inputStream.bufferedReader().readText())
            assertEquals(f.request, c.requireCurrentDevOnly().request)
        }
        FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()).close()
    }

    @Test fun t08FailureLeavesPartialClosedStageAndNoRetry() {
        val f = fixture("t08")
        f.create().use { c ->
            val prior = Files.readAllBytes(f.anchor.resolve(record))
            val builder = FaroV5BetaCleanGenesisStage { step, _ -> if (step == "finance9") error("B1 interrupted between closed steps") }
            val failure = assertThrows(IllegalStateException::class.java) { builder.buildAuthenticatedDev(c, 2L) }
            assertEquals("B1 interrupted between closed steps", failure.message)
            val dir = FileStorageGenerationLayout(c.root).requireStaged(f.request.descriptor.generationId).directory
            val before = snapshot(dir)
            assertTrue(before.containsKey("reality.db"))
            assertThrows(IllegalStateException::class.java) { FaroV5BetaCleanGenesisStage().buildAuthenticatedDev(c, 2L) }
            assertThrows(IllegalStateException::class.java) { f.create() }
            assertEquals(before, snapshot(dir))
            assertArrayEquals(prior, Files.readAllBytes(f.anchor.resolve(record)))
            assertNull(FileActiveGenerationPointer(c.root).read())
        }
    }

    @Test fun t09UnverifiedCloseRetainsActualLease() {
        val f = fixture("t09")
        val c = f.create()
        val builder = FaroV5BetaCleanGenesisStage { step, _ ->
            if (step == "finance9") throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
        }
        assertThrows(StoreCloseUnverified::class.java) { builder.buildAuthenticatedDev(c, 2L) }
        assertThrows(IllegalStateException::class.java) { c.close() }
        assertThrows(OverlappingFileLockException::class.java) { FileDevRootLease.acquireExisting(c.root, SingleProcessMaterialWriteGate()) }
        assertNull(FileActiveGenerationPointer(c.root).read())
    }

    @Test fun t10ReadOnlyEvidenceAndExpiredBorrowNoAuthority() {
        val f = fixture("t10")
        f.create().use { c ->
            val originalRoot = snapshot(c.root)
            val originalAnchor = snapshot(f.anchor)
            val evidence = c.requireCurrentDevOnly()
            assertEquals(evidence, f.observe())
            assertEquals(originalRoot, snapshot(c.root))
            assertEquals(originalAnchor, snapshot(f.anchor))
            val escaped = c.withFreshStageBuild { it }
            assertThrows(IllegalStateException::class.java) { escaped.requireLive() }
            assertThrows(IllegalStateException::class.java) { FaroV5BetaCleanGenesisStage().buildAuthenticatedDev(c, 2L) }
            noMaterial(c.root)
            assertEquals(originalRoot, snapshot(c.root))
            assertEquals(originalAnchor, snapshot(f.anchor))
        }
    }
}
