package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.ConnectionResourceLifetime
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SqliteConnectionResourceLifetimeTest {
    @TempDir lateinit var directory: Path

    @Test fun releasesFiveRealConnectionsAndTheirFileDescriptors() {
        val paths = (1..5).map { directory.resolve("store-$it.db") }
        val connections = paths.map { path ->
            val db = BundledSQLiteDriver().open(path.toString())
            db to ConnectionResourceLifetime(db::close)
        }
        try {
            connections.forEach { (db, lifetime) ->
                lifetime.track { db.prepare("CREATE TABLE material (id INTEGER)") }.use {
                    it.value.step()
                }
            }
            assertOpenFiles(paths.toSet())
            connections.forEach { (_, lifetime) -> lifetime.close() }
            assertOpenFiles(emptySet())
            for (path in paths) {
                val db = BundledSQLiteDriver().open(
                    path.toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
                )
                ConnectionResourceLifetime(db::close).use { lifetime ->
                    lifetime.track { db.prepare("SELECT COUNT(*) FROM material") }.use {
                        assertTrue(it.value.step())
                        assertEquals(0L, it.value.getLong(0))
                    }
                }
            }
            assertOpenFiles(emptySet())
        } finally {
            connections.forEach { (_, lifetime) -> lifetime.close() }
        }
    }

    @Test fun pendingNativeStatementPreventsCloseUntilExplicitDrain() {
        val path = directory.resolve("pending.db")
        val db = BundledSQLiteDriver().open(path.toString())
        var nativeCloseCalls = 0
        val lifetime = ConnectionResourceLifetime {
            nativeCloseCalls++
            db.close()
        }
        val statement = lifetime.track { db.prepare("SELECT 1") }
        try {
            assertTrue(statement.value.step())
            val pending = assertThrows(IllegalStateException::class.java) { lifetime.close() }
            assertTrue(pending.message!!.contains("live resources: 1"))
            assertEquals(0, nativeCloseCalls)
            assertOpenFiles(setOf(path))
            assertThrows(IllegalStateException::class.java) {
                lifetime.track { db.prepare("SELECT 2") }
            }
        } finally {
            statement.close()
            statement.close()
            lifetime.close()
        }
        lifetime.close()
        assertEquals(1, nativeCloseCalls)
        assertOpenFiles(emptySet())
    }

    @Test fun failedNativePrepareLeavesNoPendingResource() {
        val path = directory.resolve("bad-prepare.db")
        val db = BundledSQLiteDriver().open(path.toString())
        ConnectionResourceLifetime(db::close).use { lifetime ->
            assertThrows(androidx.sqlite.SQLiteException::class.java) {
                lifetime.track { db.prepare("SELECT FROM") }
            }
            lifetime.track { db.prepare("SELECT 1") }.use {
                assertTrue(it.value.step())
            }
        }
        assertOpenFiles(emptySet())
    }

    @Test fun finalizeFailureMakesClosePermanentlyUnverified() {
        val db = BundledSQLiteDriver().open(":memory:")
        try {
            val failure = IllegalStateException("injected finalization failure")
            var resourceCloseCalls = 0
            var nativeCloseCalls = 0
            val lifetime = ConnectionResourceLifetime {
                nativeCloseCalls++
                db.close()
            }
            val resource = lifetime.track {
                val statement = db.prepare("SELECT 1")
                AutoCloseable {
                    resourceCloseCalls++
                    statement.close()
                    throw failure
                }
            }
            assertSame(failure, assertThrows(IllegalStateException::class.java) { resource.close() })
            resource.close()
            assertEquals(1, resourceCloseCalls)
            repeat(2) {
                val unverified = assertThrows(IllegalStateException::class.java) { lifetime.close() }
                assertSame(failure, unverified.cause)
            }
            assertThrows(IllegalStateException::class.java) { lifetime.track { db.prepare("SELECT 2") } }
            assertEquals(0, nativeCloseCalls)
        } finally {
            // Fixture cleanup, outside the lifetime under test.
            db.close()
        }
    }

    @Test fun nativeCloseFailureIsNotRetriedOrCertified() {
        val db = BundledSQLiteDriver().open(":memory:")
        val failure = IllegalStateException("injected connection close failure")
        var calls = 0
        val lifetime = ConnectionResourceLifetime {
            calls++
            db.close()
            throw failure
        }
        assertSame(failure, assertThrows(IllegalStateException::class.java) { lifetime.close() })
        val unverified = assertThrows(IllegalStateException::class.java) { lifetime.close() }
        assertSame(failure, unverified.cause)
        assertEquals(1, calls)
    }

    @Test fun closeCannotOvertakeAStatementBeingPrepared() {
        val db = BundledSQLiteDriver().open(":memory:")
        val lifetime = ConnectionResourceLifetime(db::close)
        val entered = CountDownLatch(1)
        val releasePrepare = CountDownLatch(1)
        val closeInvoked = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val preparing = pool.submit(Callable {
                lifetime.track {
                    entered.countDown()
                    check(releasePrepare.await(5, TimeUnit.SECONDS))
                    db.prepare("SELECT 1")
                }
            })
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val closing = pool.submit {
                closeInvoked.countDown()
                lifetime.close()
            }
            assertTrue(closeInvoked.await(5, TimeUnit.SECONDS))
            assertThrows(TimeoutException::class.java) { closing.get(150, TimeUnit.MILLISECONDS) }
            releasePrepare.countDown()
            preparing.get(5, TimeUnit.SECONDS).use { statement ->
                val refusal = assertThrows(ExecutionException::class.java) {
                    closing.get(5, TimeUnit.SECONDS)
                }
                assertTrue(refusal.cause?.message?.contains("live resources: 1") == true)
                assertTrue(statement.value.step())
            }
            lifetime.close()
        } finally {
            releasePrepare.countDown()
            pool.shutdownNow()
            check(pool.awaitTermination(5, TimeUnit.SECONDS))
        }
    }

    private fun assertOpenFiles(expected: Set<Path>) {
        val fdDirectory = Path.of("/proc/self/fd")
        if (!Files.isDirectory(fdDirectory)) return
        val root = directory.toRealPath()
        val files = Files.list(fdDirectory).use { handles ->
            handles.map { handle ->
                try {
                    Files.readSymbolicLink(handle)
                } catch (_: NoSuchFileException) {
                    null
                }
            }.filter { target -> target != null && target.startsWith(root) }
                .toList()
                .mapNotNull { it }
                .toSet()
        }
        assertEquals(expected.map { root.resolve(it.fileName) }.toSet(), files)
    }
}
