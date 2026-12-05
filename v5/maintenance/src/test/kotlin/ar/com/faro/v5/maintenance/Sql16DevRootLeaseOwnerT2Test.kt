package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1D2A DEV-only owner contract on disposable roots, not real SQL16/cutover.
 * Distinct from S1B1D1: test the NEW owner's fail-closed behavior.
 */
class Sql16DevRootLeaseOwnerT2Test {
    @TempDir lateinit var root: Path

    private fun acquire(
        storageRoot: Path = root,
        gate: SingleProcessMaterialWriteGate = SingleProcessMaterialWriteGate(),
        closed: () -> Boolean = { true },
    ) = FileSql16DevRootLeaseOwner.acquire(storageRoot, gate, closed)

    @Test
    fun s1b1d2aSecondOwnerDeniedAndRootReacquirableOnlyAfterClose() {
        val first = acquire()
        try {
            first.assertFilesystemLeaseLiveDevOnly()
            assertThrows(OverlappingFileLockException::class.java) {
                acquire().close()
            }
        } finally {
            first.close()
        }
        assertThrows(IllegalStateException::class.java) {
            first.assertFilesystemLeaseLiveDevOnly()
        }
        first.close()
        acquire().use { replacement ->
            replacement.assertFilesystemLeaseLiveDevOnly()
        }
    }

    @Test
    fun s1b1d2aRenamedRootLockPermanentlyPoisonsOriginalOwner() {
        acquire().use { owner ->
            val lockPath = root.resolve("finance9-dev-root.lock")
            val removed = root.resolve("old-locked-inode")
            Files.move(lockPath, removed)
            Files.createFile(lockPath)
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
            Files.delete(lockPath)
            Files.move(removed, lockPath)
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
        }
    }

    @Test
    fun s1b1d2aHardlinkIncreaseOfNlinkPermanentlyPoisonsOriginalOwner() {
        acquire().use { owner ->
            val alias = root.resolve("unexpected-hardlink")
            Files.createLink(alias, root.resolve("finance9-dev-root.lock"))
            try {
                assertThrows(IllegalStateException::class.java) {
                    owner.assertFilesystemLeaseLiveDevOnly()
                }
            } finally {
                Files.deleteIfExists(alias)
            }
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
        }
    }

    @Test
    fun s1b1d2aDevHostRevocationPermanentlyPoisonsOriginalOwner() {
        val closed = AtomicBoolean(true)
        acquire(closed = { closed.get() }).use { owner ->
            owner.assertFilesystemLeaseLiveDevOnly()
            closed.set(false)
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
            closed.set(true)
            assertThrows(IllegalStateException::class.java) {
                owner.assertFilesystemLeaseLiveDevOnly()
            }
        }
    }

    @Test
    fun s1b1d2aSymlinkRootAndSymlinkRootLockFailBeforeAcquisition() {
        val canonical = Files.createDirectory(root.resolve("actual-root"))
        val alias = root.resolve("root-alias")
        Files.createSymbolicLink(alias, canonical)
        assertThrows(IllegalStateException::class.java) {
            acquire(storageRoot = alias).close()
        }
        val other = Files.createFile(root.resolve("foreign"))
        Files.createSymbolicLink(canonical.resolve("finance9-dev-root.lock"), other)
        assertThrows(Exception::class.java) {
            acquire(storageRoot = canonical).close()
        }
    }
}
