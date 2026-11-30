package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1D1 characterization: Linux/JDK21 root FileLock identity, alias drift, independent gates.
 * Does not invoke the production borrowed ledger, modify pointer or certify safe CAS.
 * Every filesystem write is contained in a JUnit @TempDir.
 */
class Sql16RootLeaseIdentityProbeT2Test {
    @TempDir lateinit var root: Path

    private fun nlink(path: Path): Long =
        (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong()

    @Test
    fun s1b1d1ForeignLeaseAndOtherRootOwnerCanSatisfyShapeOnly() {
        val rootLock = Files.createFile(root.resolve("finance9-dev-root.lock"))
        val foreignLock = Files.createFile(root.resolve("foreign-lease.lock"))
        FileChannel.open(rootLock, WRITE).use { realRootChannel ->
            realRootChannel.lock().use { realRootLease ->
                FileChannel.open(foreignLock, WRITE).use { otherChannel ->
                    otherChannel.lock().use { otherLease ->
                        assertTrue(realRootLease.isValid)
                        assertTrue(otherLease.isValid)
                        assertTrue(otherLease.channel() === otherChannel)
                        val someRootLockPresent = FileChannel.open(rootLock, WRITE).use { probe ->
                            assertThrows(OverlappingFileLockException::class.java) {
                                probe.tryLock()?.release()
                            }
                            true
                        }
                        assertTrue(someRootLockPresent)
                        assertFalse(Files.isSameFile(rootLock, foreignLock))
                        // The two independent facts above must NEVER be treated as
                        // proof that otherLease is the root owner's lease.
                        println("S1B1D1_COLLAGED_LEASE_SHAPE_NOT_ROOT_OWNER_IDENTITY")
                    }
                }
            }
        }
    }

    @Test
    fun s1b1d1RenamedLiveLockLeavesOldLeaseButChangesCanonicalPath() {
        val lockPath = Files.createFile(root.resolve("finance9-dev-root.lock"))
        val moved = root.resolve("retired-root-lock")
        FileChannel.open(lockPath, WRITE).use { originalChannel ->
            originalChannel.lock().use { originalLease ->
                assertTrue(originalLease.isValid)
                Files.move(lockPath, moved)
                Files.createFile(lockPath)
                assertTrue(originalLease.isValid)
                assertFalse(Files.isSameFile(lockPath, moved))
                FileChannel.open(lockPath, WRITE).use { newChannel ->
                    newChannel.tryLock().use { otherLease ->
                        assertNotNull(otherLease)
                        assertTrue(otherLease.isValid)
                    }
                }
                println("S1B1D1_PATH_REPLACEMENT_LEAVES_OLD_LEASE_VALID")
            }
        }
    }

    @Test
    fun s1b1d1HardlinkAliasesLockInodeAndViolatesSingleLinkRule() {
        val lockPath = Files.createFile(root.resolve("finance9-dev-root.lock"))
        val alias = root.resolve("hard-link-alias")
        assertEquals(1L, nlink(lockPath))
        Files.createLink(alias, lockPath)
        try {
            assertTrue(Files.isSameFile(lockPath, alias))
            assertEquals(2L, nlink(lockPath))
            assertEquals(2L, nlink(alias))
        } finally {
            Files.deleteIfExists(alias)
        }
        assertEquals(1L, nlink(lockPath))
        println("S1B1D1_HARDLINK_NLINK_ALIAS_PHYSICAL_OBSERVATION")
    }

    @Test
    fun s1b1d1IndependentMaterialGatesDoNotFenceEachOther() {
        val firstGate = SingleProcessMaterialWriteGate()
        val secondGate = SingleProcessMaterialWriteGate()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val worker = Thread {
            try {
                firstGate.withQuiescedMaterialWrites {
                    entered.countDown()
                    check(release.await(8, TimeUnit.SECONDS)) {
                        "S1B1D1 timed out while quiescing first gate"
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        worker.isDaemon = true
        worker.start()
        try {
            assertTrue(entered.await(8, TimeUnit.SECONDS), "first gate never reached quiescence")
            assertEquals("SECOND_GATE_ADMITTED", secondGate.withMaterialWrite {
                "SECOND_GATE_ADMITTED"
            })
            assertTrue(worker.isAlive, "first gate must still be quiesced")
        } finally {
            release.countDown()
            worker.join(5000L)
        }
        assertFalse(worker.isAlive, "worker must always terminate")
        assertNull(failure.get(), "no hidden worker failure")
        println("S1B1D1_SEPARATE_MATERIAL_GATES_ARE_NOT_SAME_AUTHORITY")
    }
}
