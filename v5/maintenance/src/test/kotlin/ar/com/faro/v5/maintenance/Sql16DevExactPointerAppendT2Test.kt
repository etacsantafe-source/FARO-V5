package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

internal class Sql16DevExactPointerAppendT2Test {
    @TempDir lateinit var sandbox: Path

    private val source = StorageGenerationId("sql15-dev")
    private val target = StorageGenerationId("sql16-dev")
    private val peer = StorageGenerationId("peer-dev")

    private class Fixture(val root: Path) {
        val gate = SingleProcessMaterialWriteGate()
        val reader = FileSql16DevTypedCoreRecordsReader(root)
        fun acquire() = FileDevRootLease.acquire(root, gate)
        fun seedFixture(pointer: ActiveGenerationPointer) {
            DurableRecordDirectory(record(pointer.sequence).parent).publish(
                "active", pointer.sequence, ActiveGenerationPointerCodec.encode(pointer),
            )
        }
        fun record(sequence: Long): Path =
            root.resolve("bootstrap/active/active-" + sequence.toString().padStart(20, '0') + ".bin")
        fun temps(): List<Path> = Files.list(record(1).parent).use { list ->
            list.filter { it.fileName.toString().startsWith(".p2-pointer-") }.toList()
        }
    }

    private fun setup(): Fixture = Fixture(Sql16DevPointerRoot.allocate(sandbox)).also {
        it.seedFixture(ActiveGenerationPointer(1, source))
    }

    @Test fun publishesNextFullPointerWithoutChangingPriorBytes() {
        val f = setup()
        val old = Files.readAllBytes(f.record(1))
        val expected = checkNotNull(f.reader.readPointerWithIdentity())
        f.acquire().use { lease ->
            val next = Sql16DevExactPointerAppend(f.root, lease, f.gate).append(expected, target)
            assertEquals(ActiveGenerationPointer(2, target), next)
            assertEquals(next, f.reader.readPointerFull())
            assertArrayEquals(old, Files.readAllBytes(f.record(1)))
            assertTrue(f.temps().isEmpty())
        }
    }

    @Test fun rejectsOldIdentityAfterGenerationIdAba() {
        val f = setup()
        val stale = checkNotNull(f.reader.readPointerWithIdentity())
        f.seedFixture(ActiveGenerationPointer(2, peer))
        f.seedFixture(ActiveGenerationPointer(3, source))
        f.acquire().use { lease ->
            assertNull(Sql16DevExactPointerAppend(f.root, lease, f.gate).append(stale, target))
            assertEquals(ActiveGenerationPointer(3, source), f.reader.readPointerFull())
            assertTrue(f.temps().isEmpty())
        }
    }

    @Test fun rejectsSameBytesOnAnotherInode() {
        val f = setup()
        f.acquire().use { lease ->
            val stale = checkNotNull(f.reader.readPointerWithIdentity())
            val original = f.root.resolve("kept-pointer")
            Files.move(f.record(1), original)
            Files.copy(original, f.record(1), COPY_ATTRIBUTES)
            assertNull(Sql16DevExactPointerAppend(f.root, lease, f.gate).append(stale, target))
            assertArrayEquals(Files.readAllBytes(original), Files.readAllBytes(f.record(1)))
            assertTrue(f.temps().isEmpty())
        }
    }

    @Test fun wrongRootOrGateAndClosedLeaseCannotPublish() {
        val f = setup()
        val expected = checkNotNull(f.reader.readPointerWithIdentity())
        val lease = f.acquire()
        lease.use {
            for (append in listOf(
                Sql16DevExactPointerAppend(sandbox, lease, f.gate),
                Sql16DevExactPointerAppend(f.root, lease, SingleProcessMaterialWriteGate()),
            )) assertThrows(IllegalStateException::class.java) { append.append(expected, target) }
        }
        assertThrows(IllegalStateException::class.java) {
            Sql16DevExactPointerAppend(f.root, lease, f.gate).append(expected, target)
        }
        assertEquals(expected, f.reader.readPointerWithIdentity())
        assertTrue(f.temps().isEmpty())
    }

    @Test fun sameSequenceWinnerAtLinkEdgeIsUntouched() {
        val f = setup()
        val winner = ActiveGenerationPointer(2, peer)
        val bytes = ActiveGenerationPointerCodec.encode(winner)
        f.acquire().use { lease ->
            val expected = checkNotNull(f.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(f.root, lease, f.gate) { point ->
                if (point == Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK) {
                    Files.write(f.record(2), bytes, CREATE_NEW, WRITE)
                }
            }
            assertNull(append.append(expected, target))
            assertArrayEquals(bytes, Files.readAllBytes(f.record(2)))
            assertEquals(winner, f.reader.readPointerFull())
            assertTrue(f.temps().isEmpty())
        }
    }

    @Test fun failureAfterLinkLeavesUncertainRecordAndNeverReturnsSuccess() {
        val f = setup()
        f.acquire().use { lease ->
            val expected = checkNotNull(f.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(f.root, lease, f.gate) { point ->
                check(point != Sql16DevExactPointerAppend.FixturePoint.AFTER_LINK) { "fixture stops after link" }
            }
            assertThrows(Sql16DevExactPointerAppend.UncertainPublication::class.java) {
                append.append(expected, target)
            }
            assertTrue(Files.isSameFile(f.record(2), f.temps().single()))
            assertThrows(IllegalStateException::class.java) { f.reader.readPointerFull() }
            assertEquals(expected.pointer, ActiveGenerationPointerCodec.decode(Files.readAllBytes(f.record(1))))
        }
    }
}
