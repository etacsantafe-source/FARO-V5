@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W05KitchenSql16PointerTransportApi35Test {
    private val old = ActiveGenerationPointer(1L, StorageGenerationId("api35-old"))
    private val target = StorageGenerationId("api35-next")

    private class Fixture(val root: Path, val mode: Sql16DevNoReplacePublisher) {
        val gate = SingleProcessMaterialWriteGate()
        val reader = FileSql16DevTypedCoreRecordsReader(root)
        fun record(seq: Long): Path =
            root.resolve("bootstrap/active/active-" + seq.toString().padStart(20, '0') + ".bin")
        fun lease() = FileDevRootLease.acquire(root, gate)
        fun temporaries(): Long = Files.list(record(1).parent).use { stream ->
            stream.filter { it.fileName.toString().startsWith(".p2-pointer-") }.count()
        }
    }

    private fun setup(): Fixture {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(35, Build.VERSION.SDK_INT)
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val parent = Files.createTempDirectory(context.cacheDir.toPath().toRealPath(), "faro-native-pointer-")
        val fixture = Fixture(Sql16DevPointerRoot.allocate(parent), FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(context))
        Files.createDirectories(fixture.record(1).parent)
        Files.write(fixture.record(1), ActiveGenerationPointerCodec.encode(old), CREATE_NEW, WRITE)
        assertEquals(old, fixture.reader.readPointerFull())
        return fixture
    }

    @Test fun realPointerPublishesNextAndRejectsStaleOrOccupiedDestination() {
        val f = setup()
        val prior = Files.readAllBytes(f.record(1))
        f.lease().use { lease ->
            val observed = checkNotNull(f.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(f.root, lease, f.gate, f.mode)
            val next = ActiveGenerationPointer(2L, target)
            assertEquals(next, append.append(observed, target))
            assertEquals(next, f.reader.readPointerFull())
            assertNull(append.append(observed, StorageGenerationId("api35-stale")))
            assertArrayEquals(prior, Files.readAllBytes(f.record(1)))
            assertEquals(0L, f.temporaries())
            assertEquals(1L, (Files.getAttribute(f.record(2), "unix:nlink", NOFOLLOW_LINKS) as Number).toLong())
        }
        val conflict = setup()
        val other = ActiveGenerationPointer(2L, StorageGenerationId("api35-winner"))
        val winningBytes = ActiveGenerationPointerCodec.encode(other)
        conflict.lease().use { lease ->
            val expected = checkNotNull(conflict.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(conflict.root, lease, conflict.gate, conflict.mode) {
                if (it == Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK)
                    Files.write(conflict.record(2), winningBytes, CREATE_NEW, WRITE)
            }
            assertNull(append.append(expected, target))
            assertArrayEquals(winningBytes, Files.readAllBytes(conflict.record(2)))
            assertEquals(other, conflict.reader.readPointerFull())
            assertEquals(0L, conflict.temporaries())
        }
    }

    @Test fun failureEdgesKeepImmutablePointerHistoryForFreshOwner() {
        val before = setup()
        before.lease().use { lease ->
            val expected = checkNotNull(before.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(before.root, lease, before.gate, before.mode) {
                check(it != Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK) { "test interruption before publish" }
            }
            assertTrue(runCatching { append.append(expected, target) }.isFailure)
        }
        before.lease().use {
            assertEquals(old, before.reader.readPointerFull())
            assertFalse(Files.exists(before.record(2), NOFOLLOW_LINKS))
            assertEquals(1L, before.temporaries())
        }
        val after = setup()
        val original = Files.readAllBytes(after.record(1))
        after.lease().use { lease ->
            val expected = checkNotNull(after.reader.readPointerWithIdentity())
            val append = Sql16DevExactPointerAppend(after.root, lease, after.gate, after.mode) {
                check(it != Sql16DevExactPointerAppend.FixturePoint.AFTER_LINK) { "test interruption after native publish" }
            }
            assertTrue(runCatching { append.append(expected, target) }.exceptionOrNull()
                is Sql16DevExactPointerAppend.UncertainPublication)
        }
        after.lease().use {
            assertEquals(ActiveGenerationPointer(2L, target), after.reader.readPointerFull())
            assertEquals(0L, after.temporaries())
            assertArrayEquals(original, Files.readAllBytes(after.record(1)))
        }
    }
}
