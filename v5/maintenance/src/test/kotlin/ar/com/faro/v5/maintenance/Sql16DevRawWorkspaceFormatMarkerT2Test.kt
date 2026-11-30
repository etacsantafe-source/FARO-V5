package ar.com.faro.v5.maintenance

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** B3B1B0 new tests of the ORIGINAL raw Workspace V2 generation marker. DEV only. */
class Sql16DevRawWorkspaceFormatMarkerT2Test {
    @TempDir lateinit var sandbox: Path

    private fun root(): Path = Files.createDirectory(sandbox.resolve("storage"))
    private fun generation() = StorageGenerationId("sql16-workspace-v2")
    private fun descriptor(gen: StorageGenerationId = generation()) =
        StorageGenerationDescriptor(gen, "workspace-v2-fingerprint", 1700000000000L)
    private fun folder(gen: StorageGenerationId = generation()) =
        "generations/generation-" + MaintenancePathIdentity.sha256Hex(gen.value)
    private fun reader(root: Path) = FileSql16DevExistingRecordSnapshotReader(root)

    private fun record(
        root: Path, gen: StorageGenerationId,
        prefix: String, sequence: Long, content: ByteArray,
    ): Path {
        val path = Files.createDirectories(root.resolve(folder(gen)))
        return Files.write(
            path.resolve(prefix + "-" + sequence.toString().padStart(20, '0') + ".bin"),
            content,
        )
    }

    private fun writeDescriptor(root: Path, value: StorageGenerationDescriptor, seq: Long = 1L) =
        record(root, value.generationId, "descriptor", seq,
            StorageGenerationDescriptorCodec.encode(value))

    private fun writeMarker(root: Path, value: StorageGenerationDescriptor, seq: Long = 1L) =
        record(root, value.generationId, "generation-format", seq,
            GenerationFormatMarkerCodec.encode(value))

    private data class Entry(val name: String, val size: Long, val key: String, val link: Boolean)
    private fun tree(root: Path): List<Entry> = Files.walk(root).use { walk ->
        walk.map { file ->
            val attrs = Files.readAttributes(
                file, BasicFileAttributes::class.java, NOFOLLOW_LINKS
            )
            Entry(root.relativize(file).toString(), attrs.size(),
                checkNotNull(attrs.fileKey()).toString(), attrs.isSymbolicLink)
        }.toList().sortedBy { it.name }
    }

    @Test fun b3b1b0RawWorkspaceMarkerValidAndTreeInvariant() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        writeMarker(root, value)
        val before = tree(root)
        val marker = checkNotNull(reader(root).readWorkspaceV2MarkerDevOnly(value))
        assertEquals(value.generationId, marker.generationId)
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b0MissingRawMarkerIsNotV1Admissibility() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        val before = tree(root)
        assertEquals(null, reader(root).readWorkspaceV2MarkerDevOnly(value))
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b0TamperedRawMarkerFailsClosed() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        val file = writeMarker(root, value)
        val corrupted = Files.readAllBytes(file)
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 1).toByte()
        Files.write(file, corrupted)
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0MarkerSequenceTwoRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        writeMarker(root, value, 2L)
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0EnvelopeInsteadOfRawRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        record(root, value.generationId, "generation-format", 1L,
            MaintenanceRecordEnvelope.encode(GenerationFormatMarkerCodec.encode(value)))
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0MissingDescriptorRejected() {
        val root = root()
        val value = descriptor()
        writeMarker(root, value)
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0CallerDescriptorMismatchRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        writeMarker(root, value)
        val wrong = value.copy(schemaSetFingerprint = "wrong-fingerprint")
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(wrong)
        }
    }

    @Test fun b3b1b0DescriptorSequenceTwoRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value, 2L)
        writeMarker(root, value)
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0MarkerSymlinkRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        val marker = writeMarker(root, value)
        val outside = sandbox.resolve("external-marker")
        Files.move(marker, outside)
        Files.createSymbolicLink(marker, outside)
        assertThrows(Exception::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0MarkerHardlinkRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        val marker = writeMarker(root, value)
        Files.createLink(marker.parent.resolve("alias.bin"), marker)
        assertThrows(IllegalStateException::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0GenerationDirectorySymlinkRejected() {
        val root = root()
        val value = descriptor()
        writeDescriptor(root, value)
        writeMarker(root, value)
        val original = root.resolve(folder())
        val outside = sandbox.resolve("external-generation")
        Files.move(original, outside)
        Files.createSymbolicLink(original, outside)
        assertThrows(Exception::class.java) {
            reader(root).readWorkspaceV2MarkerDevOnly(value)
        }
    }

    @Test fun b3b1b0MissingRootNeverCreated() {
        val missing = sandbox.resolve("never-created")
        assertThrows(Exception::class.java) {
            reader(missing).readWorkspaceV2MarkerDevOnly(descriptor())
        }
        assertFalse(Files.exists(missing, NOFOLLOW_LINKS))
    }
}
