@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S0A: observe real canonical SQL16 physical WAL read behavior on an isolated
 * @TempDir fixture. This is NOT a phase-transition receipt, active opener,
 * preSwitchAdmissionPort, cutover, rollback or production mode.
 */
class FaroV5Household16CanonicalWalProbeTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)
    private val op = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val passphrase = "w05-a2b0c1-typed-fixture-only".toCharArray()

    private data class Fixture(
        val sql15: ActiveGenerationPointer,
        val sql16: StagedStorageGeneration,
        val v13: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, name: String): T =
        source.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(source) as T

    private fun validated(): Fixture {
        val historical = FaroV5Household16TicketJournalPrepareTest()
        historical.root = root
        val method = historical.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val raw = checkNotNull(method.invoke(historical))
        val f = Fixture(
            member(raw, "selectedSql15"),
            member(raw, "stage16"),
            member(raw, "originalV13"),
        )
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(
                FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.authorize(op, f.sql16, f.sql15, f.v13, passphrase) { true }.status,
            )
            assertEquals(
                FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.inspectPrepared(op, f.sql16, f.sql15, f.v13, passphrase).status,
            )
        }
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        assertEquals(f.sql15, pointer.read())
        return f
    }

    private fun checksum(path: Path): String =
        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun checkLinked(path: Path) {
        check(Files.isRegularFile(path, NOFOLLOW_LINKS) &&
            !Files.isSymbolicLink(path) &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L) {
            "canonical WAL fixture refuses symlinks/hardlinks"
        }
    }

    private fun openExactCanonicalFive(f: Fixture) {
        check(pointer.read() == f.sql15)
        val versions = mapOf(
            GenerationStoreFiles.REALITY to 16L,
            GenerationStoreFiles.COMMERCIAL_EVIDENCE to 2L,
            GenerationStoreFiles.WEB_EVIDENCE to 2L,
            GenerationStoreFiles.AUXILIARY to 4L,
            GenerationStoreFiles.WORKSPACE to 4L,
        )
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            check(pointer.read() == f.sql15)
            val path = f.sql16.directory.resolve(name)
            checkLinked(path)
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                val sidecar = f.sql16.directory.resolve(name + suffix)
                if (Files.exists(sidecar, NOFOLLOW_LINKS)) checkLinked(sidecar)
            }
            BundledSQLiteDriver().open(
                path.toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
            ).use { db ->
                db.prepare("PRAGMA user_version").use {
                    assertTrue(it.step())
                    assertEquals(versions.getValue(name), it.getLong(0))
                }
                db.prepare("PRAGMA quick_check").use {
                    assertTrue(it.step())
                    assertEquals("ok", it.getText(0))
                    assertFalse(it.step())
                }
                db.prepare("PRAGMA foreign_key_check").use { assertFalse(it.step()) }
            }
        }
        RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(
            f.sql16.directory.resolve(GenerationStoreFiles.REALITY),
        ) { check(pointer.read() == f.sql15) }
        check(pointer.read() == f.sql15)
    }

    @Test
    fun c4j2s0aRealCanonicalWalOpenPreservesMainBytesSql15AndValidatedJournal() {
        val f = validated()
        val files = GenerationStoreFiles.WORKSPACE_V2
        assertEquals(5, files.size)
        val mainBefore = files.associateWith { checksum(f.sql16.directory.resolve(it)) }
        for (name in files) {
            for (suffix in listOf("-wal", "-shm", "-journal"))
                assertFalse(Files.exists(f.sql16.directory.resolve(name + suffix), NOFOLLOW_LINKS))
        }
        gate.withMaterialWrite {
            FileChannel.open(root.resolve("finance9-dev-root.lock"), CREATE, WRITE, NOFOLLOW_LINKS).use { channel ->
                channel.lock().use {
                    openExactCanonicalFive(f)
                }
            }
        }
        val mainAfter = files.associateWith { checksum(f.sql16.directory.resolve(it)) }
        assertEquals(mainBefore, mainAfter, "readonly opener modified canonical SQL16 DB bytes")
        var sidecars = 0
        for (name in files) {
            val base = f.sql16.directory.resolve(name)
            val wal = base.resolveSibling(name + "-wal")
            val shm = base.resolveSibling(name + "-shm")
            val journal = base.resolveSibling(name + "-journal")
            assertFalse(Files.exists(journal, NOFOLLOW_LINKS), "rollback journal on SQL16")
            for (sidecar in listOf(wal, shm)) {
                if (Files.exists(sidecar, NOFOLLOW_LINKS)) {
                    checkLinked(sidecar)
                    sidecars += 1
                }
            }
            if (Files.exists(wal, NOFOLLOW_LINKS))
                assertTrue(Files.size(wal) <= 32L, "canonical WAL has material frames")
        }
        assertTrue(sidecars > 0, "expected real readonly WAL sidecar behavior; investigate driver if absent")
        assertEquals(f.sql15, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        assertThrows(IllegalStateException::class.java) {
            FaroV5Household13Evidence2DevJournaledCutover.fingerprint(f.sql16, false)
        }
        // This is the concrete J1/S0 dependency: a sidecar is not an ACTIVE receipt.
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(
                FaroV5Household16Evidence2DevJournaledCutover.Status.BLOCKED,
                owner.inspectPrepared(op, f.sql16, f.sql15, f.v13, passphrase).status,
            )
        }
        assertEquals(f.sql15, pointer.read())
    }

    @Test
    fun c4j2s0aSymlinkedCanonicalSidecarRejectedBeforeRead() {
        val f = validated()
        val target = f.sql16.directory.resolve(GenerationStoreFiles.REALITY)
        val before = checksum(target)
        Files.createSymbolicLink(target.resolveSibling(target.fileName.toString() + "-wal"),
            root.resolve("untrusted-wal"))
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(target) {
                check(pointer.read() == f.sql15)
            }
        }
        assertEquals(before, checksum(target))
        assertEquals(f.sql15, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
    }

    @Test
    fun c4j2s0aFullPointerAbaRejectsPhysicalReadWithoutSidecars() {
        val f = validated()
        val changed = checkNotNull(pointer.compareAndSet(
            f.sql15.generationId, StorageGenerationId("c4j2s0a-foreign"),
        ))
        val returned = checkNotNull(pointer.compareAndSet(changed.generationId, f.sql15.generationId))
        assertFalse(returned == f.sql15)
        assertThrows(IllegalStateException::class.java) {
            RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(
                f.sql16.directory.resolve(GenerationStoreFiles.REALITY),
            ) {
                check(pointer.read() == f.sql15) { "full pointer ABA is forbidden" }
            }
        }
        assertTrue(GenerationStoreFiles.WORKSPACE_V2.all { name ->
            listOf("-wal", "-shm", "-journal").all { suffix ->
                Files.notExists(f.sql16.directory.resolve(name + suffix), NOFOLLOW_LINKS)
            }
        })
        assertEquals(returned, pointer.read())
    }
}
