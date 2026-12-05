package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** B3A: nine NEW existing-tree owner probes; legacy D2A five tests run separately. */
class Sql16ExistingOwnerReadTreeT2Test {
    @TempDir lateinit var sandbox: Path

    private fun prepared(): Path {
        val root = Files.createDirectory(sandbox.resolve("existing-root"))
        Files.createDirectories(root.resolve("bootstrap/active"))
        Files.createDirectories(root.resolve("bootstrap/journal"))
        Files.createDirectories(root.resolve("bootstrap/sql16-wal-intents"))
        Files.createDirectories(root.resolve("bootstrap/replay-fences"))
        Files.createDirectories(root.resolve("generations"))
        Files.write(root.resolve("bootstrap/sql16-evidence2-cutover.ticket"), ByteArray(65) { 1 })
        Files.createFile(root.resolve("finance9-dev-root.lock"))
        return root
    }

    private data class Entry(
        val name: String, val directory: Boolean, val symlink: Boolean,
        val size: Long, val key: String,
    )
    private fun snapshot(root: Path): List<Entry> = Files.walk(root).use { walk ->
        walk.map { path ->
            val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            Entry(root.relativize(path).toString(), a.isDirectory, a.isSymbolicLink,
                a.size(), checkNotNull(a.fileKey()).toString())
        }.toList().sortedBy { it.name }
    }
    private fun acquire(root: Path) =
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            root, SingleProcessMaterialWriteGate(), { true },
        )

    @Test fun b3aExistingCanonicalTreeReadOwnerNoNewEntries() {
        val root = prepared()
        val before = snapshot(root)
        acquire(root).use { owner ->
            owner.assertFilesystemLeaseLiveDevOnly()
            assertEquals(before, snapshot(root))
        }
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aMissingLockNeverCreated() {
        val root = prepared()
        Files.delete(root.resolve("finance9-dev-root.lock"))
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertFalse(Files.exists(root.resolve("finance9-dev-root.lock"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aMissingReplayDirectoryNeverCreated() {
        val root = prepared()
        Files.delete(root.resolve("bootstrap/replay-fences"))
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertFalse(Files.exists(root.resolve("bootstrap/replay-fences"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aMissingJournalDirectoryNeverCreated() {
        val root = prepared()
        Files.delete(root.resolve("bootstrap/journal"))
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aMissingIntentDirectoryNeverCreated() {
        val root = prepared()
        Files.delete(root.resolve("bootstrap/sql16-wal-intents"))
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aSymlinkBootstrapRejectedWithoutTargetMutation() {
        val root = prepared()
        val original = sandbox.resolve("saved-bootstrap")
        Files.move(root.resolve("bootstrap"), original)
        Files.createSymbolicLink(root.resolve("bootstrap"), original)
        val before = snapshot(root)
        val outer = snapshot(original)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertEquals(before, snapshot(root))
        assertEquals(outer, snapshot(original))
    }

    @Test fun b3aSymlinkReplayDirectoryRejectedWithoutTargetMutation() {
        val root = prepared()
        val replay = root.resolve("bootstrap/replay-fences")
        val outside = sandbox.resolve("outside-replay")
        Files.move(replay, outside)
        Files.createSymbolicLink(replay, outside)
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertEquals(before, snapshot(root))
        assertTrue(Files.isDirectory(outside, NOFOLLOW_LINKS))
    }

    @Test fun b3aMissingOriginalTicketNeverCreated() {
        val root = prepared()
        val ticket = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        Files.delete(ticket)
        val before = snapshot(root)
        assertThrows(Exception::class.java) { acquire(root).close() }
        assertFalse(Files.exists(ticket, NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3aRootRenameInvalidatesOwnerWithoutRepair() {
        val root = prepared()
        acquire(root).use { owner ->
            Files.move(root, sandbox.resolve("renamed-root"))
            Files.createDirectory(root)
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
        }
    }
    @Test fun b3aSharedRootOwnerBlocksObserverWithAnotherGate() {
        val root = prepared()
        val before = snapshot(root)
        FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).use { owner ->
            assertThrows(OverlappingFileLockException::class.java) { acquire(root).close() }
            owner.requireLive()
        }
        acquire(root).use { it.assertFilesystemLeaseLiveDevOnly() }
        assertEquals(before, snapshot(root))
    }
}
