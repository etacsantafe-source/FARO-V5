package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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

    private fun newWorker() = Executors.newSingleThreadExecutor { work ->
        Thread(work, "faro-lease-liveness-test").apply { isDaemon = true }
    }
}
