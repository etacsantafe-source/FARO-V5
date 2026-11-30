package ar.com.faro.v5.maintenance

import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B0: reproduce LEGACY pointer CAS deficiencies, never certify CAS safety.
 * Each pointer write exists ONLY inside a distinct JUnit @TempDir.
 * This suite does not enable SQL16 or change product/maintenance sources.
 */
class Sql16LegacyPointerCasCharacterizationT2Test {
    @TempDir lateinit var root: Path
    private val source = StorageGenerationId("s1b0-sql15")
    private val target = StorageGenerationId("s1b0-sql16")
    private val foreign = StorageGenerationId("s1b0-foreign")
    private val rootLock get() = root.resolve("finance9-dev-root.lock")

    private fun fresh(): Pair<FileActiveGenerationPointer, ActiveGenerationPointer> {
        val pointer = FileActiveGenerationPointer(root)
        val first = checkNotNull(pointer.compareAndSet(null, source))
        return pointer to first
    }

    @Test fun s1b0LegacyIdOnlyCasAcceptsStaleSourceAfterFullPointerAba() {
        val (p, original) = fresh()
        val toTarget = checkNotNull(p.compareAndSet(source, target))
        val returned = checkNotNull(p.compareAndSet(target, source))
        assertEquals(original.sequence + 2L, returned.sequence)
        assertEquals(original.generationId, returned.generationId)
        assertNotEquals(original, returned)
        // This is a defect characterization, not an authorization.
        val staleIdOnlySuccess = checkNotNull(p.compareAndSet(source, target))
        assertEquals(toTarget.generationId, staleIdOnlySuccess.generationId)
        assertEquals(original.sequence + 3L, staleIdOnlySuccess.sequence)
    }

    @Test fun s1b0RealRootLeaseDoesNotFenceUncooperativeLegacyPointerWriter() {
        val (p, original) = fresh()
        FileChannel.open(rootLock, CREATE, WRITE).use { owner ->
            owner.lock().use { lease ->
                assertTrue(lease.isValid)
                val published = checkNotNull(p.compareAndSet(source, target))
                assertEquals(original.sequence + 1L, published.sequence)
                assertEquals(published, p.read())
                assertTrue(lease.isValid)
            }
        }
    }

    @Test fun s1b0OtherPointerInstanceAlsoBypassesGenuineRootOwner() {
        val (p, original) = fresh()
        val second = FileActiveGenerationPointer(root)
        FileChannel.open(rootLock, CREATE, WRITE).use { channel ->
            channel.lock().use { lock ->
                assertEquals(original, second.read())
                val published = checkNotNull(second.compareAndSet(source, target))
                assertEquals(original.sequence + 1L, published.sequence)
                assertEquals(published, p.read())
                assertTrue(lock.isValid)
            }
        }
    }

    @Test fun s1b0SameJvmRootOwnerCannotAcquireOverlappingSecondLease() {
        fresh()
        FileChannel.open(rootLock, CREATE, WRITE).use { first ->
            first.lock().use { lock ->
                FileChannel.open(rootLock, WRITE).use { second ->
                    assertThrows(OverlappingFileLockException::class.java) {
                        second.tryLock()
                    }
                }
                assertTrue(lock.isValid)
            }
        }
    }

    @Test fun s1b0ForeignExpectedGenerationIdReturnsNullWithoutPublication() {
        val (p, original) = fresh()
        assertNull(p.compareAndSet(foreign, target))
        assertEquals(original, p.read())
    }

    @Test fun s1b0AttemptToPublishSameGenerationIdIsRejected() {
        val (p, original) = fresh()
        assertThrows(IllegalArgumentException::class.java) {
            p.compareAndSet(source, source)
        }
        assertEquals(original, p.read())
    }

    @Test fun s1b0FullPointerEqualityDetectsSourceAbaEvenWhenIdMatches() {
        val (p, original) = fresh()
        checkNotNull(p.compareAndSet(source, target))
        val returned = checkNotNull(p.compareAndSet(target, source))
        assertEquals(original.generationId, returned.generationId)
        assertNotEquals(original, returned)
        assertFalse(p.read() == original)
    }

    @Test fun s1b0SeparatePointerReadersSeeActualMonotonicDurableSequence() {
        val (p, original) = fresh()
        val reopened = FileActiveGenerationPointer(root)
        assertEquals(original, reopened.read())
        val updated = checkNotNull(p.compareAndSet(source, target))
        assertEquals(original.sequence + 1L, updated.sequence)
        assertEquals(updated, reopened.read())
    }

    @Test fun s1b0ReadOnlyObservationsDoNotPublishPointerRecords() {
        val (p, original) = fresh()
        repeat(5) { assertEquals(original, p.read()) }
        assertEquals(original, FileActiveGenerationPointer(root).read())
    }

    @Test fun s1b0LockOnForeignFileDoesNotRestrictLegacyPointerMutation() {
        val (p, original) = fresh()
        val unrelated = root.resolve("not-the-root-lock.lock")
        FileChannel.open(unrelated, CREATE, WRITE).use { channel ->
            channel.lock().use { lease ->
                assertTrue(lease.isValid)
                val next = checkNotNull(p.compareAndSet(source, target))
                assertEquals(original.sequence + 1L, next.sequence)
            }
        }
    }

    @Test fun s1b0ClosedRootLeaseCannotFenceUncooperativePointerWriter() {
        val (p, original) = fresh()
        FileChannel.open(rootLock, CREATE, WRITE).use { channel ->
            val lease = channel.lock()
            assertTrue(lease.isValid)
            lease.release()
            assertFalse(lease.isValid)
        }
        val next = checkNotNull(p.compareAndSet(source, target))
        assertEquals(original.sequence + 1L, next.sequence)
    }

    @Test fun s1b0DuplicateDurableSequenceIsRejectedSequentially() {
        val (p, original) = fresh()
        val records = DurableRecordDirectory(root.resolve("bootstrap").resolve("active"))
        assertThrows(IllegalStateException::class.java) {
            records.publish("active", original.sequence, byteArrayOf(1))
        }
        assertNotNull(p.read())
        assertEquals(original, p.read())
    }
}
