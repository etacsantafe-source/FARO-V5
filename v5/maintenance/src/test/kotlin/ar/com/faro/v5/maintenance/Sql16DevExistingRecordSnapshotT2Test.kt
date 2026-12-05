package ar.com.faro.v5.maintenance

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** B3B0 test-only Linux/JDK21 snapshot, NOT an owner or PRE/POST admission. */
class Sql16DevExistingRecordSnapshotT2Test {
    @TempDir lateinit var sandbox: Path

    private fun root(): Path = Files.createDirectory(sandbox.resolve("storage"))
    private fun reader(root: Path) = FileSql16DevExistingRecordSnapshotReader(root)

    private fun write(
        root: Path,
        directory: String = "bootstrap/active",
        prefix: String = "active",
        sequence: Long = 1L,
        payload: String = "one",
    ): Path {
        val dir = Files.createDirectories(root.resolve(directory))
        val file = dir.resolve(
            prefix + "-" + sequence.toString().padStart(20, '0') + ".bin"
        )
        return Files.write(file, MaintenanceRecordEnvelope.encode(payload.toByteArray()))
    }

    private data class Entry(
        val path: String, val key: String, val size: Long, val link: Boolean,
    )
    private fun snapshot(root: Path): List<Entry> = Files.walk(root).use { paths ->
        paths.map { path ->
            val attributes = Files.readAttributes(
                path, BasicFileAttributes::class.java, NOFOLLOW_LINKS
            )
            Entry(root.relativize(path).toString(),
                checkNotNull(attributes.fileKey()).toString(),
                attributes.size(), attributes.isSymbolicLink)
        }.toList().sortedBy { it.path }
    }

    @Test fun b3b0LatestExistingRecordDoesNotMutateTree() {
        val root = root()
        write(root)
        write(root, sequence = 2L, payload = "two")
        val before = snapshot(root)
        val latest = reader(root).readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
        )
        assertEquals(2L, latest?.sequence)
        assertArrayEquals("two".toByteArray(),
            MaintenanceRecordEnvelope.decode(checkNotNull(latest).bytes))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b0AbsentPrefixDoesNotCreateRecord() {
        val root = root()
        write(root)
        val before = snapshot(root)
        assertEquals(null, reader(root).readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "unrelated"
        ))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b0MissingBootstrapNeverCreated() {
        val root = root()
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
        assertFalse(Files.exists(root.resolve("bootstrap"), NOFOLLOW_LINKS))
    }

    @Test fun b3b0MissingRecordDirectoryNeverCreated() {
        val root = root()
        Files.createDirectory(root.resolve("bootstrap"))
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b0MalformedSequenceFailsClosed() {
        val root = root()
        val dir = Files.createDirectories(root.resolve("bootstrap/active"))
        Files.write(dir.resolve("active-abc.bin"), byteArrayOf(1))
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0OversizedRecordFailsClosed() {
        val root = root()
        val file = write(root)
        Files.write(file, ByteArray(65_537) { 7 })
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0CorruptEnvelopeFailsClosed() {
        val root = root()
        val file = write(root)
        val bytes = Files.readAllBytes(file)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(file, bytes)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0BootstrapSymlinkRejected() {
        val root = root()
        write(root)
        val moved = sandbox.resolve("outside-bootstrap")
        Files.move(root.resolve("bootstrap"), moved)
        Files.createSymbolicLink(root.resolve("bootstrap"), moved)
        val before = snapshot(root)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b0RecordSymlinkRejected() {
        val root = root()
        val file = write(root)
        val moved = sandbox.resolve("original-record")
        Files.move(file, moved)
        Files.createSymbolicLink(file, moved)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0HardlinkRejected() {
        val root = root()
        val file = write(root)
        Files.createLink(sandbox.resolve("record-hardlink.bin"), file)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0RootReplacementRejected() {
        val root = root()
        val reader = reader(root)
        Files.move(root, sandbox.resolve("moved-root"))
        Files.createDirectory(root)
        assertThrows(Exception::class.java) {
            reader.readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE, "active"
            )
        }
    }

    @Test fun b3b0GenerationDirectorySymlinkRejected() {
        val root = root()
        val gen = StorageGenerationId("b3b0-generation")
        val generationDir = "generation-" + MaintenancePathIdentity.sha256Hex(gen.value)
        val directory = Files.createDirectories(root.resolve("generations/" + generationDir))
        Files.write(directory.resolve("descriptor-00000000000000000001.bin"),
            MaintenanceRecordEnvelope.encode("descriptor".toByteArray()))
        val outside = sandbox.resolve("outside-generation")
        Files.move(directory, outside)
        Files.createSymbolicLink(directory, outside)
        assertThrows(Exception::class.java) {
            reader(root).readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.GENERATION,
                "descriptor", gen
            )
        }
    }

    @Test fun b3b0JournalMultipleSequencesLatest() {
        val root = root()
        val operation = MaintenanceOperationId("restore-b3b0")
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(operation.value)
        write(root, "bootstrap/journal", prefix, 1L, "journal-first")
        write(root, "bootstrap/journal", prefix, 2L, "journal-second")
        val before = snapshot(root)
        val latest = reader(root).readLatest(
            FileSql16DevExistingRecordSnapshotReader.Area.JOURNAL, prefix
        )
        assertEquals(2L, latest?.sequence)
        assertArrayEquals("journal-second".toByteArray(),
            MaintenanceRecordEnvelope.decode(checkNotNull(latest).bytes))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b0InvalidPrefixAndGenerationArgumentsRejected() {
        val root = root()
        write(root)
        val reader = reader(root)
        assertThrows(IllegalArgumentException::class.java) {
            reader.readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.ACTIVE,
                "../active"
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            reader.readLatest(
                FileSql16DevExistingRecordSnapshotReader.Area.GENERATION,
                "descriptor"
            )
        }
    }
}
