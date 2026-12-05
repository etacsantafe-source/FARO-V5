package ar.com.faro.v5.maintenance

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** D2B0B2B2: eleven novel Linux/JDK21 tests of the ACTUAL DEV replay reader. */
class Sql16ReplayFenceExistingTreeReaderT2Test {
    @TempDir lateinit var scratch: Path
    private val generation = StorageGenerationId("d2b0b2b2-existing-record")

    private fun storage(): Path = Files.createDirectory(scratch.resolve("storage"))
    private fun recordFile(root: Path): Path = root.resolve("bootstrap")
        .resolve("replay-fences")
        .resolve("fence-" + MaintenancePathIdentity.sha256Hex(generation.value) +
            "-00000000000000000001.bin")
    private fun install(root: Path): Path {
        FileGenerationReplayFence(root).install(MaintenanceOperationKind.RESTORE, generation)
        return recordFile(root)
    }
    private data class Entry(
        val name: String, val directory: Boolean, val symlink: Boolean,
        val size: Long, val key: String,
    )
    private fun snapshot(root: Path): List<Entry> = Files.walk(root).use { walk ->
        walk.map { path ->
            val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            Entry(root.relativize(path).toString(), a.isDirectory, a.isSymbolicLink,
                a.size(), checkNotNull(a.fileKey()).toString())
        }.toList().sortedBy { it.name }
    }

    @Test fun d2b0b2b2OriginalFenceRoundTripAndUnmodifiedTree() {
        val root = storage()
        install(root)
        val before = snapshot(root)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        assertTrue(reader.isInstalled(MaintenanceOperationKind.RESTORE, generation))
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2OtherKindAndTargetRejected() {
        val root = storage()
        install(root)
        val before = snapshot(root)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        val other = MaintenanceOperationKind.values().first {
            it != MaintenanceOperationKind.RESTORE && it != MaintenanceOperationKind.RESET
        }
        assertFalse(reader.isInstalled(other, generation))
        assertFalse(reader.isInstalled(
            MaintenanceOperationKind.RESTORE, StorageGenerationId("other-generation"),
        ))
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2MissingBootstrapNoCreation() {
        val root = storage()
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
        assertFalse(Files.exists(root.resolve("bootstrap"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2MissingReplayNoCreation() {
        val root = storage()
        Files.createDirectory(root.resolve("bootstrap"))
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
        assertFalse(Files.exists(root.resolve("bootstrap/replay-fences"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2BootstrapSymlinkRejected() {
        val root = storage()
        val alias = Files.createDirectory(scratch.resolve("alias-bootstrap"))
        Files.createSymbolicLink(root.resolve("bootstrap"), alias)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
        assertFalse(Files.exists(alias.resolve("replay-fences"), NOFOLLOW_LINKS))
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2ReplayDirectorySymlinkRejected() {
        val root = storage()
        val bootstrap = Files.createDirectory(root.resolve("bootstrap"))
        val alias = Files.createDirectory(scratch.resolve("alias-replay"))
        Files.createSymbolicLink(bootstrap.resolve("replay-fences"), alias)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
        assertEquals(before, snapshot(root))
    }

    @Test fun d2b0b2b2FenceSymlinkRejected() {
        val root = storage()
        val file = install(root)
        val moved = scratch.resolve("external-fence.bin")
        Files.move(file, moved)
        Files.createSymbolicLink(file, moved)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
    }

    @Test fun d2b0b2b2HardlinkRejected() {
        val root = storage()
        val file = install(root)
        Files.createLink(scratch.resolve("hardlink-fence.bin"), file)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
    }

    @Test fun d2b0b2b2CorruptEnvelopeRejected() {
        val root = storage()
        val file = install(root)
        val bytes = Files.readAllBytes(file)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x01).toByte()
        Files.write(file, bytes)
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        assertThrows(Exception::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
    }

    @Test fun d2b0b2b2RootReplacementRejected() {
        val root = storage()
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        Files.move(root, scratch.resolve("original-root-moved"))
        Files.createDirectory(root)
        assertThrows(IllegalStateException::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
    }

    @Test fun d2b0b2b2MalformedRecordFilenameRejected() {
        val root = storage()
        val directory = Files.createDirectories(root.resolve("bootstrap/replay-fences"))
        Files.write(directory.resolve(
            "fence-" + MaintenancePathIdentity.sha256Hex(generation.value) +
                "-not-a-sequence.bin",
        ), byteArrayOf(1))
        val reader = FileGenerationReplayFenceDevExistingTreeReader(root)
        assertThrows(IllegalStateException::class.java) {
            reader.isInstalled(MaintenanceOperationKind.RESTORE, generation)
        }
    }
}
