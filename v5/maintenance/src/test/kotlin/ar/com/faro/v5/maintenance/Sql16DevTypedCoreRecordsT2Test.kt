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

/** B3B1A fourteen NEW Linux/JDK21 tests; no PRE/POST or owner authority. */
class Sql16DevTypedCoreRecordsT2Test {
    @TempDir lateinit var sandbox: Path

    private fun root(): Path = Files.createDirectory(sandbox.resolve("storage"))
    private fun reader(root: Path) = FileSql16DevTypedCoreRecordsReader(root)

    private fun write(
        root: Path,
        folder: String,
        prefix: String,
        seq: Long,
        bytes: ByteArray,
    ): Path {
        val dir = Files.createDirectories(root.resolve(folder))
        return Files.write(
            dir.resolve(prefix + "-" + seq.toString().padStart(20, '0') + ".bin"),
            bytes,
        )
    }

    private data class Entry(
        val name: String, val size: Long, val key: String, val symlink: Boolean,
    )

    private fun snapshot(root: Path): List<Entry> = Files.walk(root).use { paths ->
        paths.map { path ->
            val attrs = Files.readAttributes(
                path, BasicFileAttributes::class.java, NOFOLLOW_LINKS
            )
            Entry(
                root.relativize(path).toString(), attrs.size(),
                checkNotNull(attrs.fileKey()).toString(), attrs.isSymbolicLink
            )
        }.toList().sortedBy { it.name }
    }

    private fun journalEntry(
        operation: MaintenanceOperationId,
        phase: BootstrapPhase = BootstrapPhase.VALIDATED,
    ): BootstrapJournalEntry = BootstrapJournalEntry(
        operationId = operation,
        kind = MaintenanceOperationKind.RESTORE,
        previousGenerationId = StorageGenerationId("sql15"),
        targetGenerationId = StorageGenerationId("sql16"),
        phase = phase,
    )

    private fun journalPrefix(operation: MaintenanceOperationId) =
        "journal-" + MaintenancePathIdentity.sha256Hex(operation.value)

    private fun generationFolder(generation: StorageGenerationId) =
        "generations/generation-" + MaintenancePathIdentity.sha256Hex(generation.value)

    @Test fun b3b1aFullPointerRoundTripAndTreeUnchanged() {
        val root = root()
        val expected = ActiveGenerationPointer(3L, StorageGenerationId("source-sql15"))
        write(root, "bootstrap/active", "active", 3L, ActiveGenerationPointerCodec.encode(expected))
        val before = snapshot(root)
        assertEquals(expected, reader(root).readPointerFull())
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aPointerMissingReturnsNullWithoutCreation() {
        val root = root()
        Files.createDirectories(root.resolve("bootstrap/active"))
        val before = snapshot(root)
        assertEquals(null, reader(root).readPointerFull())
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aPointerSequenceMismatchRejected() {
        val root = root()
        val pointer = ActiveGenerationPointer(2L, StorageGenerationId("source"))
        write(root, "bootstrap/active", "active", 3L, ActiveGenerationPointerCodec.encode(pointer))
        assertThrows(IllegalStateException::class.java) { reader(root).readPointerFull() }
    }

    @Test fun b3b1aPointerCorruptEnvelopeRejected() {
        val root = root()
        val bytes = ActiveGenerationPointerCodec.encode(
            ActiveGenerationPointer(1L, StorageGenerationId("source"))
        )
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        write(root, "bootstrap/active", "active", 1L, bytes)
        assertThrows(Exception::class.java) { reader(root).readPointerFull() }
    }

    @Test fun b3b1aJournalMultipleSequencesTypedLatest() {
        val root = root()
        val op = MaintenanceOperationId("b3b1a-restoration")
        write(root, "bootstrap/journal", journalPrefix(op), 1L,
            BootstrapJournalCodec.encode(1L, journalEntry(op, BootstrapPhase.STAGED)))
        write(root, "bootstrap/journal", journalPrefix(op), 2L,
            BootstrapJournalCodec.encode(2L, journalEntry(op, BootstrapPhase.VALIDATED)))
        val before = snapshot(root)
        val result = checkNotNull(reader(root).readJournal(op))
        assertEquals(2L, result.sequence)
        assertEquals(BootstrapPhase.VALIDATED, result.entry.phase)
        assertEquals(op, result.entry.operationId)
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aJournalWrongOperationPayloadRejected() {
        val root = root()
        val op = MaintenanceOperationId("requested-operation")
        val other = MaintenanceOperationId("another-operation")
        write(root, "bootstrap/journal", journalPrefix(op), 1L,
            BootstrapJournalCodec.encode(1L, journalEntry(other)))
        assertThrows(IllegalStateException::class.java) { reader(root).readJournal(op) }
    }

    @Test fun b3b1aJournalSequenceMismatchRejected() {
        val root = root()
        val op = MaintenanceOperationId("journal-seq-op")
        write(root, "bootstrap/journal", journalPrefix(op), 3L,
            BootstrapJournalCodec.encode(2L, journalEntry(op)))
        assertThrows(IllegalStateException::class.java) { reader(root).readJournal(op) }
    }

    @Test fun b3b1aJournalMissingOperationReturnsNull() {
        val root = root()
        Files.createDirectories(root.resolve("bootstrap/journal"))
        val before = snapshot(root)
        assertEquals(null, reader(root).readJournal(MaintenanceOperationId("absent-operation")))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aDescriptorRoundTripAndTreeUnchanged() {
        val root = root()
        val gen = StorageGenerationId("target-sql16")
        val expected = StorageGenerationDescriptor(gen, "schema-workspace-v2", 1700000000000L)
        write(root, generationFolder(gen), "descriptor", 1L,
            StorageGenerationDescriptorCodec.encode(expected))
        val before = snapshot(root)
        assertEquals(expected, reader(root).readDescriptor(gen))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aDescriptorWrongGenerationIdRejected() {
        val root = root()
        val gen = StorageGenerationId("expected-target")
        val wrong = StorageGenerationId("wrong-target")
        write(root, generationFolder(gen), "descriptor", 1L,
            StorageGenerationDescriptorCodec.encode(
                StorageGenerationDescriptor(wrong, "schema-v2", 1L)))
        assertThrows(IllegalStateException::class.java) { reader(root).readDescriptor(gen) }
    }

    @Test fun b3b1aDescriptorSequenceTwoRejected() {
        val root = root()
        val gen = StorageGenerationId("immutable-target")
        write(root, generationFolder(gen), "descriptor", 2L,
            StorageGenerationDescriptorCodec.encode(
                StorageGenerationDescriptor(gen, "schema-v2", 1L)))
        assertThrows(IllegalStateException::class.java) { reader(root).readDescriptor(gen) }
    }

    @Test fun b3b1aDescriptorMissingReturnsNullWithoutCreation() {
        val root = root()
        val gen = StorageGenerationId("empty-generation")
        Files.createDirectories(root.resolve(generationFolder(gen)))
        val before = snapshot(root)
        assertEquals(null, reader(root).readDescriptor(gen))
        assertEquals(before, snapshot(root))
    }

    @Test fun b3b1aGenerationSymlinkFailsClosed() {
        val root = root()
        val gen = StorageGenerationId("alias-generation")
        val dir = Files.createDirectories(root.resolve(generationFolder(gen)))
        write(root, generationFolder(gen), "descriptor", 1L,
            StorageGenerationDescriptorCodec.encode(
                StorageGenerationDescriptor(gen, "schema-v2", 1L)))
        val outside = sandbox.resolve("outside-generation")
        Files.move(dir, outside)
        Files.createSymbolicLink(dir, outside)
        assertThrows(Exception::class.java) { reader(root).readDescriptor(gen) }
    }

    @Test fun b3b1aMissingRootNeverCreated() {
        val missing = sandbox.resolve("missing-root")
        assertThrows(Exception::class.java) { reader(missing).readPointerFull() }
        assertFalse(Files.exists(missing, NOFOLLOW_LINKS))
    }
}
