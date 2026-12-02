package ar.com.faro.v5.app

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
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** G1B0 scope: real five-store V2 Core DEV bootstrap, NOT global G1 or SQL16 activation. */
class FaroV5V2CoreDevRootLeaseTest {
    @TempDir lateinit var root: Path
    private fun lockPath(path: Path = root) = path.resolve("finance9-dev-root.lock")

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
