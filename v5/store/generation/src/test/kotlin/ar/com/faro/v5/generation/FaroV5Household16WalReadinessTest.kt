@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * C4J2R bounded DEV-only readiness. Uses the certified J1 fixture through
 * test-only reflection; it never synthesizes a SQL16 ticket or a real Apply.
 * The C4P real COMMITTED lineage is certified in its own original CI.
 */
class FaroV5Household16WalReadinessTest {
    @TempDir lateinit var root: Path
    private val op = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val writeGate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)

    private data class Fixture(
        val selected: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
        val archive: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(fixture: Any, name: String): T =
        fixture.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(fixture) as T

    private fun validatedFixture(): Fixture {
        val historical = FaroV5Household16TicketJournalPrepareTest()
        historical.root = root
        val method = historical.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val source = checkNotNull(method.invoke(historical))
        val f = Fixture(
            member(source, "selectedSql15"),
            member(source, "stage16"),
            member(source, "originalV13"),
        )
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, writeGate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(
                FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.authorize(op, f.stage, f.selected, f.archive, key) { true }.status,
            )
            assertEquals(
                FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.inspectPrepared(op, f.stage, f.selected, f.archive, key).status,
            )
        }
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        assertEquals(f.selected, pointer.read())
        return f
    }

    private fun inspect(f: Fixture, admitted: () -> Boolean = { true }): Household16KitchenBackupRows =
        FaroV5GenerationStoreGraph.inspectSql16CandidateReadinessDevReadOnly(
            root, f.selected, f.stage, op, writeGate, admitted,
        )

    @Test
    fun c4j2rSecondGateCannotInspectUntilScratchAndLeaseAreClosed() {
        val f = validatedFixture()
        val otherGate = SingleProcessMaterialWriteGate()
        fun inspectOther() = FaroV5GenerationStoreGraph.inspectSql16CandidateReadinessDevReadOnly(
            root, f.selected, f.stage, op, otherGate, { true },
        )
        var checked = false
        assertEquals(Household16KitchenBackupRows(), inspect(f) {
            if (!checked) {
                checked = true
                assertThrows(IllegalStateException::class.java) { inspectOther() }
            }
            true
        })
        assertTrue(checked)
        assertEquals(Household16KitchenBackupRows(), inspectOther())
        assertEquals(f.selected, pointer.read())
    }

    @Test
    fun c4j2rLeaseIdentityLossDoesNotTouchSealedOriginalsOrAdmitAnotherGate() {
        val f = validatedFixture()
        val mains = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            Files.readAllBytes(f.stage.directory.resolve(it))
        }
        var replaced = false
        assertThrows(IllegalStateException::class.java) {
            inspect(f) {
                if (!replaced) {
                    replaced = true
                    val lock = root.resolve("finance9-dev-root.lock")
                    Files.move(lock, root.resolve("readiness-original-lock"))
                    Files.createFile(lock)
                }
                true
            }
        }
        assertTrue(replaced)
        assertThrows(IllegalStateException::class.java) {
            FaroV5GenerationStoreGraph.inspectSql16CandidateReadinessDevReadOnly(
                root, f.selected, f.stage, op, SingleProcessMaterialWriteGate(), { true },
            )
        }
        assertEquals(f.selected, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
        mains.forEach { (name, bytes) ->
            assertArrayEquals(bytes, Files.readAllBytes(f.stage.directory.resolve(name)))
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                assertTrue(Files.notExists(f.stage.directory.resolve(name + suffix), NOFOLLOW_LINKS))
            }
        }
    }

    @Test
    fun c4j2rRealJ1ValidatedCandidateReadOnlyPreservesFiveStoresAndSql15Pointer() {
        val f = validatedFixture()
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            Files.readAllBytes(f.stage.directory.resolve(it))
        }
        assertEquals(Household16KitchenBackupRows(), inspect(f))
        assertEquals(f.selected, pointer.read())
        before.forEach { (name, bytes) ->
            assertArrayEquals(bytes, Files.readAllBytes(f.stage.directory.resolve(name)))
        }
        assertTrue(GenerationStoreFiles.WORKSPACE_V2.all { name ->
            listOf("-wal", "-shm", "-journal").all { suffix ->
                Files.notExists(f.stage.directory.resolve(name + suffix), NOFOLLOW_LINKS)
            }
        }, "SQL16 candidate read-only must not leave database sidecars")
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(op)?.phase)
    }

    @Test
    fun c4j2rRevokedOwnerAdmissionFailsClosedWithoutSelectingSql16() {
        val f = validatedFixture()
        assertThrows(IllegalStateException::class.java) { inspect(f) { false } }
        assertEquals(f.selected, pointer.read())
    }

    @Test
    fun c4j2rSql15FullPointerAbaFailsClosedWithoutSelectingSql16() {
        val f = validatedFixture()
        val changed = checkNotNull(pointer.compareAndSet(
            f.selected.generationId, StorageGenerationId("c4j2r-aba-other"),
        ))
        val returned = checkNotNull(pointer.compareAndSet(changed.generationId, f.selected.generationId))
        assertFalse(returned == f.selected)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(returned, pointer.read())
    }

    @Test
    fun c4j2rOccupiedRootLeaseFailsClosed() {
        val f = validatedFixture()
        FileChannel.open(root.resolve("finance9-dev-root.lock"), WRITE).use { channel ->
            channel.lock().use {
                assertThrows(IllegalStateException::class.java) { inspect(f) }
            }
        }
        assertEquals(f.selected, pointer.read())
    }

    @Test
    fun c4j2rSidecarSymlinkRejectedBeforeCandidateRead() {
        val f = validatedFixture()
        Files.createSymbolicLink(
            f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-wal"),
            root.resolve("untrusted-external-wal"),
        )
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(f.selected, pointer.read())
    }
}
