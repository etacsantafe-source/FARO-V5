package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FileDevRootLeaseLifecycleTest {
    @TempDir lateinit var root: Path

    @Test fun livenessInsideMaterialAdmissionCompletes() {
        val gate = SingleProcessMaterialWriteGate()
        val worker = newWorker()
        try {
            // Keep cleanup on the daemon so an accidental READ-to-WRITE upgrade
            // cannot block the test thread or keep the CI JVM alive.
            worker.submit {
                FileDevRootLease.acquire(root, gate).use { lease ->
                    gate.withMaterialWrite { lease.requireLiveForMaterialAdmission() }
                }
            }.get(5, TimeUnit.SECONDS)
        } finally {
            worker.shutdownNow()
        }
    }

    @Test fun livenessCompletesWhileAnotherReaderRemainsAdmitted() {
        val gate = SingleProcessMaterialWriteGate()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val worker = newWorker()
        val observer = newWorker()
        try {
            FileDevRootLease.acquire(root, gate).use { lease ->
                val reader = worker.submit {
                    gate.withMaterialWrite {
                        entered.countDown()
                        check(release.await(10, TimeUnit.SECONDS))
                    }
                }
                try {
                    assertTrue(entered.await(5, TimeUnit.SECONDS))
                    observer.submit { lease.requireLiveForMaterialAdmission() }.get(5, TimeUnit.SECONDS)
                } finally {
                    release.countDown()
                    reader.get(5, TimeUnit.SECONDS)
                }
            }
        } finally {
            release.countDown()
            worker.shutdownNow()
            observer.shutdownNow()
        }
    }

    @Test fun inodeReplacementPoisonsBothLivenessChecksAfterRestoration() {
        val gate = SingleProcessMaterialWriteGate()
        FileDevRootLease.acquire(root, gate).use { lease ->
            val lock = root.resolve("finance9-dev-root.lock")
            val original = Files.move(lock, root.resolve("original"))
            try {
                Files.createFile(lock)
                assertThrows(IllegalStateException::class.java) {
                    lease.requireLiveForMaterialAdmission()
                }
            } finally {
                Files.deleteIfExists(lock)
                Files.move(original, lock)
            }
            assertThrows(IllegalStateException::class.java) {
                lease.requireLiveForMaterialAdmission()
            }
            assertThrows(IllegalStateException::class.java) { lease.requireLive() }
        }
    }

    @Test fun livenessIsRejectedAfterClose() {
        val gate = SingleProcessMaterialWriteGate()
        val lease = FileDevRootLease.acquire(root, gate)
        lease.close()
        assertThrows(IllegalStateException::class.java) {
            lease.requireLiveForMaterialAdmission()
        }
    }

    @Test fun quarantinedLeaseRejectsLivenessCloseAndSameProcessReuse() {
        val gate = SingleProcessMaterialWriteGate()
        val lease = FileDevRootLease.acquire(root, gate)
        val primary = IllegalStateException("injected native close failure")
        lease.quarantineAfterUnverifiedClose(primary)
        lease.quarantineAfterUnverifiedClose(IllegalStateException("later failure"))
        assertThrows(IllegalStateException::class.java) { lease.requireLive() }
        assertThrows(IllegalStateException::class.java) { lease.requireLiveForMaterialAdmission() }
        val rejectedClose = assertThrows(IllegalStateException::class.java) { lease.close() }
        assertSame(primary, rejectedClose.cause)
        assertThrows(OverlappingFileLockException::class.java) {
            FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate())
        }
    }

    @Test fun quarantineRetainsOriginalOsLockForForeignProcess() {
        val lease = FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate())
        lease.quarantineAfterUnverifiedClose(IllegalStateException("unknown native close"))
        assertThrows(IllegalStateException::class.java) { lease.close() }
        assertEquals(42, foreignProcessLockProbe())
    }

    @Test fun verifiedCloseStillAllowsAnotherOwnerToAcquire() {
        FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).use {
            it.requireLive()
            assertEquals(42, foreignProcessLockProbe())
        }
        assertEquals(0, foreignProcessLockProbe())
        FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).use { it.requireLive() }
    }

    private fun foreignProcessLockProbe(): Int {
        val script = """
            import errno, fcntl, sys
            with open(sys.argv[1], 'r+b') as handle:
                try:
                    fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                except OSError as error:
                    if error.errno in (errno.EACCES, errno.EAGAIN):
                        sys.exit(42)
                    raise
        """.trimIndent()
        val child = ProcessBuilder("python3", "-c", script, root.resolve("finance9-dev-root.lock").toString())
            .redirectErrorStream(true).start()
        try {
            assertTrue(child.waitFor(10, TimeUnit.SECONDS), "foreign process lock probe timed out")
            return child.exitValue()
        } finally {
            if (child.isAlive) child.destroyForcibly()
        }
    }

    private fun newWorker() = Executors.newSingleThreadExecutor { work ->
        Thread(work, "faro-lease-liveness-test").apply { isDaemon = true }
    }
}
