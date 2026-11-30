package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S1B1D2B0A: characterization of constructor filesystem side effects only.
 * All operations use @TempDir, never real C4J1, SQL16, DB, pointer switch or WAL.
 * A PASS demonstrates mkdir side effects, NOT a safe read-only bridge.
 */
class Sql16ReadonlyConstructorEffectsProbeT2Test {
    @TempDir lateinit var root: Path

    @Test
    fun s1b1d2b0aInitialPointerReadCreatesMissingBootstrapActiveDirectory() {
        val active = root.resolve("bootstrap/active")
        assertFalse(Files.exists(active, NOFOLLOW_LINKS))
        assertNull(FileActiveGenerationPointer(root).read())
        assertTrue(Files.isDirectory(active, NOFOLLOW_LINKS))
        Files.newDirectoryStream(active).use { stream ->
            assertFalse(stream.iterator().hasNext())
        }
        println("S1B1D2B0A_POINTER_READ_CONSTRUCTOR_CREATES_ACTIVE_DIRECTORY")
    }

    @Test
    fun s1b1d2b0aWalIntentOwnerAcquisitionCreatesMissingIntentDirectory() {
        val intentRoot = root.resolve("bootstrap/sql16-wal-intents")
        assertFalse(Files.exists(intentRoot, NOFOLLOW_LINKS))
        FileSql16WalIntentLedger.acquire(
            root, SingleProcessMaterialWriteGate(), { true },
        ).use {
            assertTrue(Files.isDirectory(intentRoot, NOFOLLOW_LINKS))
            Files.newDirectoryStream(intentRoot).use { stream ->
                assertFalse(stream.iterator().hasNext())
            }
        }
        assertEquals(0L, Files.size(root.resolve("finance9-dev-root.lock")))
        println("S1B1D2B0A_WAL_LEDGER_ACQUIRE_CREATES_INTENT_DIRECTORY_WITHOUT_INTENT")
    }

    @Test
    fun s1b1d2b0aDormantRootOwnerDoesNotCreateBootstrapDirectory() {
        val bootstrap = root.resolve("bootstrap")
        assertFalse(Files.exists(bootstrap, NOFOLLOW_LINKS))
        FileSql16DevRootLeaseOwner.acquire(
            root, SingleProcessMaterialWriteGate(), { true },
        ).use { owner ->
            owner.assertFilesystemLeaseLiveDevOnly()
            assertFalse(Files.exists(bootstrap, NOFOLLOW_LINKS))
            val transport = root.resolve("finance9-dev-root.lock")
            assertTrue(Files.isRegularFile(transport, NOFOLLOW_LINKS))
            assertEquals(0L, Files.size(transport))
        }
        assertFalse(Files.exists(bootstrap, NOFOLLOW_LINKS))
        println("S1B1D2B0A_DORMANT_OWNER_CREATES_ONLY_ROOT_LOCK_NOT_BOOTSTRAP")
    }
}
