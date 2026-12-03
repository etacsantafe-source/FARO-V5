package ar.com.faro.v5.app

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** G1B0 scope: real five-store V2 Core DEV bootstrap, NOT global G1 or SQL16 activation. */
class FaroV5V2CoreDevRootLeaseTest {
    @TempDir lateinit var root: Path
    private fun lockPath(path: Path = root) = path.resolve("finance9-dev-root.lock")

    @Test fun heldSelectorRejectsAbaOfTheFullPointer() {
        FaroV5V2CoreDevAuthority(root).open().close()
        val gate = SingleProcessMaterialWriteGate()
        val pointer = FileActiveGenerationPointer(root)
        val pinned = checkNotNull(pointer.read())
        FileDevRootLease.acquire(root, gate).use { lease ->
            val other = StorageGenerationId("core-held-selector-aba")
            checkNotNull(pointer.compareAndSet(pinned.generationId, other))
            val returned = checkNotNull(pointer.compareAndSet(other, pinned.generationId))
            assertNotEquals(pinned, returned)
            assertThrows(IllegalStateException::class.java) {
                FaroV5ActiveGenerationGraphOwner.openForHeldCoreDev(root, pinned, gate, lease::requireLive)
            }
            FaroV5ActiveGenerationGraphOwner.useHeldDevHealth(open = {
                FaroV5ActiveGenerationGraphOwner.openForHeldCoreDev(root, returned, gate, lease::requireLive)
            }) { graph -> assertTrue(graph.verifyHealthy()) }
            assertEquals(returned, pointer.read())
        }
    }

    @Test fun heldHealthCloseKeepsThePrimaryAndARealVerifiedCloseFailureTyped() {
        FaroV5V2CoreDevAuthority(root).open().close()
        val gate = SingleProcessMaterialWriteGate()
        val pointer = FileActiveGenerationPointer(root)
        val pinned = checkNotNull(pointer.read())
        val lease = FileDevRootLease.acquire(root, gate)
        val primary = IllegalStateException("synthetic selector health failure")
        val failure = assertThrows(StoreCloseUnverified::class.java) {
            FaroV5ActiveGenerationGraphOwner.useHeldDevHealth(open = {
                FaroV5ActiveGenerationGraphOwner.openForHeldCoreDev(root, pinned, gate, lease::requireLive)
            }) { graph ->
                val marker = graph.reality.javaClass.getDeclaredField("activeTransactionId").apply { isAccessible = true }
                marker.set(graph.reality, "core-selector-close-failure")
                throw primary
            }
            Unit
        }
        assertSame(primary, failure.cause)
        assertTrue(primary.suppressed.any { it is StoreCloseUnverified })
        lease.quarantineAfterUnverifiedClose(failure)
        assertThrows(OverlappingFileLockException::class.java) {
            FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate())
        }
        assertEquals(pinned, pointer.read())
        assertThrows(IllegalStateException::class.java) { lease.close() }
    }

    @Test fun failedRevocationQuarantinesRootWithoutExternalRelease() {
        var released = 0
        val admission = FaroV5DevOpenAdmission(false) { released++ }
        val session = FaroV5V2CoreDevAuthority(root, admission = admission).open()
        val pin = FileActiveGenerationPointer(root).read()
        val injected = IllegalStateException("synthetic revocation failure")
        session.beforeRevocationForTest = { throw injected }
        val error = assertThrows(StoreCloseUnverified::class.java) { session.close() }
        assertSame(injected, error.cause)
        assertFalse(admission.live.get())
        assertEquals(0, released)
        assertEquals(pin, FileActiveGenerationPointer(root).read())
        assertThrows(OverlappingFileLockException::class.java) {
            FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).close()
        }
        session.close()
        assertEquals(0, released)
    }

    @Test fun independentRevocationsKeepPrimaryAndStillRunLaterCleanup() {
        val first = IllegalStateException("first")
        val second = IllegalArgumentException("second")
        val attempted = mutableListOf("start")
        val error = collectCoreDevRevocationFailure(
            { attempted += "first"; throw first },
            { attempted += "second"; throw second },
            { attempted += "last" },
        )
        assertSame(first, error)
        assertEquals(listOf(second), first.suppressed.toList())
        assertEquals(listOf("start", "first", "second", "last"), attempted)
    }

    @Test fun coreSessionAndMaintenanceLeaseUseTheSameCooperativeRootOwner() {
        val session = FaroV5V2CoreDevAuthority(root).open()
        try {
            assertThrows(OverlappingFileLockException::class.java) {
                FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate())
            }
        } finally {
            session.close()
        }
        FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).use {
            it.requireLive()
        }
    }

    @Test fun injectedUnverifiedRealityCloseRetainsCoreRootLeaseAgainstAnotherHost() {
        // Synthetic store-close failure; do not hold material READ while session.close needs WRITE.
        val session = FaroV5V2CoreDevAuthority(root).open()
        val original = FileActiveGenerationPointer(root).read()
        val graphField = session.javaClass.getDeclaredField("graph").apply { isAccessible = true }
        val graph = graphField.get(session) as FaroV5GenerationStoreGraph
        val marker = graph.reality.javaClass.getDeclaredField("activeTransactionId").apply { isAccessible = true }
        marker.set(graph.reality, "core-dev-g1b1-injected-unverified-close")
        val closure = assertThrows(StoreCloseUnverified::class.java) { session.close() }
        assertNotNull(closure.cause)
        assertEquals(original, FileActiveGenerationPointer(root).read())
        assertTrue(Files.exists(lockPath()))
        assertThrows(OverlappingFileLockException::class.java) {
            FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate())
        }
        assertThrows(IllegalStateException::class.java) {
            FaroV5V2CoreDevAuthority(root).open()
        }
        session.close()
    }

    @Test fun normalSessionKeepsPhysicalRootLeaseAndRejectsSecondHost() {
        val session = FaroV5V2CoreDevAuthority(root).open()
        try {
            assertTrue(Files.isRegularFile(lockPath()))
            assertEquals(0L, Files.size(lockPath()))
            FileChannel.open(lockPath(), WRITE).use { competitor ->
                assertThrows(OverlappingFileLockException::class.java) {
                    competitor.tryLock()?.release()
                }
            }
            assertThrows(IllegalStateException::class.java) {
                FaroV5V2CoreDevAuthority(root).open()
            }
        } finally {
            session.close()
        }
    }

    @Test fun foreignRootLeaseRejectsFreshBootstrapBeforeAnyJournalOrStore() {
        FileChannel.open(Files.createDirectories(root).resolve("finance9-dev-root.lock"), CREATE, WRITE).use { foreign ->
            foreign.lock().use {
                assertThrows(IllegalStateException::class.java) {
                    FaroV5V2CoreDevAuthority(root).open()
                }
                assertFalse(Files.exists(root.resolve("bootstrap")))
                assertFalse(Files.exists(root.resolve("generations")))
            }
        }
    }

    @Test fun sessionClosesIdempotentlyAndRestartReusesSelectedGeneration() {
        val opened = FaroV5V2CoreDevAuthority(root).open()
        val before = FileActiveGenerationPointer(root).read()
        assertNotNull(before)
        opened.close()
        opened.close()
        FaroV5V2CoreDevAuthority(root).open().use {
            assertEquals(before, FileActiveGenerationPointer(root).read())
        }
    }

    @Test fun hardlinkedLockTransportIsRejectedBeforeBootstrap() {
        val path = Files.createFile(lockPath())
        Files.createLink(root.resolve("lock-alias"), path)
        assertThrows(IllegalStateException::class.java) {
            FaroV5V2CoreDevAuthority(root).open()
        }
        assertFalse(Files.exists(root.resolve("bootstrap")))
        assertFalse(Files.exists(root.resolve("generations")))
    }

    @Test fun symlinkedLockTransportIsRejectedBeforeBootstrap() {
        val target = Files.createFile(root.resolve("foreign-lock-target"))
        Files.createSymbolicLink(lockPath(), target.fileName)
        assertThrows(Exception::class.java) {
            FaroV5V2CoreDevAuthority(root).open()
        }
        assertFalse(Files.exists(root.resolve("bootstrap")))
        assertFalse(Files.exists(root.resolve("generations")))
    }

    @Test fun symlinkedRootIsRejectedBeforeTransportOrBootstrap() {
        val alias = Files.createSymbolicLink(root.resolve("root-alias"), root)
        assertThrows(IllegalStateException::class.java) {
            FaroV5V2CoreDevAuthority(alias).open()
        }
        assertFalse(Files.exists(lockPath()))
        assertFalse(Files.exists(root.resolve("bootstrap")))
    }

    @Test fun foreignLeaseOnCommittedRootDeniesWithoutChangingFiveStoreBytes() {
        FaroV5V2CoreDevAuthority(root).open().use { }
        val selected = FileActiveGenerationPointer(root).read()
        val stage = FileStorageGenerationLayout(root).requireStaged(
            StorageGenerationId("v2-core-dev-workspace-1"),
        )
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            Files.readAllBytes(stage.directory.resolve(it))
        }
        FileChannel.open(lockPath(), WRITE).use { foreign ->
            foreign.lock().use {
                assertThrows(IllegalStateException::class.java) {
                    FaroV5V2CoreDevAuthority(root).open()
                }
            }
        }
        assertEquals(selected, FileActiveGenerationPointer(root).read())
        for ((name, bytes) in before) {
            assertArrayEquals(bytes, Files.readAllBytes(stage.directory.resolve(name)))
        }
    }
}

class FaroV5CoreDevRootLeaseCharacterizationTest {
    @TempDir lateinit var root: Path

    @Test fun secondProcessCannotAcquireUntilCoreSessionCloses() {
        val lock = root.resolve("finance9-dev-root.lock")
        val session = FaroV5V2CoreDevAuthority(root).open()
        try {
            assertEquals(2, probeLock(lock))
        } finally {
            session.close()
        }
        assertEquals(0, probeLock(lock))
        session.close()
        assertEquals(0, probeLock(lock))
    }

    @Test fun independentGateDeniesSecondLeaseAndLostInodeInvalidatesLiveness() {
        val gate = SingleProcessMaterialWriteGate()
        val lock = root.resolve("finance9-dev-root.lock")
        FileDevRootLease.acquire(root, gate).use { owner ->
            owner.requireLive()
            assertThrows(OverlappingFileLockException::class.java) {
                FileDevRootLease.acquire(root, SingleProcessMaterialWriteGate()).close()
            }
            val original = Files.move(lock, root.resolve("original-lock"))
            try {
                Files.createFile(lock)
                assertThrows(IllegalStateException::class.java) { owner.requireLive() }
            } finally {
                Files.deleteIfExists(lock)
                Files.move(original, lock)
            }
            assertThrows(IllegalStateException::class.java) { owner.requireLive() }
            assertEquals(2, probeLock(lock))
        }
        assertEquals(0, probeLock(lock))
    }

    private fun probeLock(path: Path): Int {
        val process = ProcessBuilder(
            "python3", "-c",
            """
            import fcntl, sys
            with open(sys.argv[1], "r+b") as channel:
                try:
                    fcntl.lockf(channel, fcntl.LOCK_EX | fcntl.LOCK_NB)
                except BlockingIOError:
                    sys.exit(2)
            """.trimIndent(),
            path.toString(),
        ).redirectErrorStream(true).start()
        try {
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "root lock probe timed out")
            return process.exitValue()
        } finally {
            process.destroyForcibly()
        }
    }
}
