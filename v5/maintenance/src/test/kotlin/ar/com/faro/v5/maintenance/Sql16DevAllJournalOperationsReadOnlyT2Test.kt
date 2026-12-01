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

/** B3B1B2: ALL latest operation journals from existing Linux/JDK21 SDS tree, inert only. */
class Sql16DevAllJournalOperationsReadOnlyT2Test {
    @TempDir lateinit var sandbox: Path

    private fun root(): Path = Files.createDirectory(sandbox.resolve("existing")).also {
        Files.createDirectories(it.resolve("bootstrap/journal"))
    }
    private fun reader(root: Path) = FileSql16DevExistingRecordSnapshotReader(root)
    private fun op(value: String) = MaintenanceOperationId(value)
    private fun entry(
        operation: MaintenanceOperationId,
        phase: BootstrapPhase = BootstrapPhase.PREPARING,
        accepted: Boolean = false,
    ) = BootstrapJournalEntry(
        operationId = operation,
        kind = MaintenanceOperationKind.RESTORE,
        previousGenerationId = StorageGenerationId("sql15"),
        targetGenerationId = StorageGenerationId("sql16"),
        phase = phase,
        materialWritesAccepted = accepted,
    )

    private fun record(
        root: Path,
        journal: BootstrapJournalEntry,
        filenameSequence: Long = 1L,
        encodedSequence: Long = filenameSequence,
        namePrefix: String = "journal-" +
            MaintenancePathIdentity.sha256Hex(journal.operationId.value),
    ): Path = Files.write(
        root.resolve("bootstrap/journal").resolve(
            "$namePrefix-" + filenameSequence.toString().padStart(20, '0') + ".bin"
        ),
        BootstrapJournalCodec.encode(encodedSequence, journal)
    )

    private data class FileEntry(
        val name: String, val size: Long, val fileKey: String, val symbolic: Boolean,
    )
    private fun tree(root: Path): List<FileEntry> = Files.walk(root).use { paths ->
        paths.map { file ->
            val a = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            FileEntry(root.relativize(file).toString(), a.size(),
                checkNotNull(a.fileKey()).toString(), a.isSymbolicLink)
        }.toList().sortedBy { it.name }
    }

    @Test fun b3b1b2AllFourOperationsIncludesTerminalPhasesAndPreservesTree() {
        val root = root()
        val stages = listOf(
            "omega" to BootstrapPhase.COMPLETED,
            "alpha" to BootstrapPhase.VALIDATED,
            "zeta" to BootstrapPhase.ABORTED_PRE_SWITCH,
            "beta" to BootstrapPhase.ROLLBACK_VERIFIED,
        )
        for ((id, phase) in stages) {
            record(root, entry(op(id), phase, accepted = phase == BootstrapPhase.COMPLETED))
        }
        val before = tree(root)
        val all = reader(root).readAllLatestJournalsDevOnly()
        assertEquals(listOf("alpha", "beta", "omega", "zeta"),
            all.map { it.entry.operationId.value })
        assertEquals(setOf(BootstrapPhase.COMPLETED, BootstrapPhase.VALIDATED,
            BootstrapPhase.ABORTED_PRE_SWITCH, BootstrapPhase.ROLLBACK_VERIFIED),
            all.map { it.entry.phase }.toSet())
        assertTrue(all.all { it.sequence == 1L })
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b2ExistingEmptyJournalIsEmptyAndNoCreation() {
        val root = root()
        val before = tree(root)
        assertEquals(emptyList<PersistedBootstrapJournal>(),
            reader(root).readAllLatestJournalsDevOnly())
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b2SelectsLatestOfEveryOperationAndSortsById() {
        val root = root()
        record(root, entry(op("zulu")))
        record(root, entry(op("alpha"), BootstrapPhase.PREPARING))
        record(root, entry(op("alpha"), BootstrapPhase.STAGED), 2L)
        val all = reader(root).readAllLatestJournalsDevOnly()
        assertEquals(listOf("alpha", "zulu"), all.map { it.entry.operationId.value })
        assertEquals(2L, all.first().sequence)
        assertEquals(BootstrapPhase.STAGED, all.first().entry.phase)
    }

    @Test fun b3b1b2MissingRootIsNotCreated() {
        val missing = sandbox.resolve("absent")
        assertThrows(Exception::class.java) { reader(missing).readAllLatestJournalsDevOnly() }
        assertFalse(Files.exists(missing, NOFOLLOW_LINKS))
    }

    @Test fun b3b1b2MissingBootstrapIsNotCreated() {
        val root = root()
        Files.delete(root.resolve("bootstrap/journal"))
        Files.delete(root.resolve("bootstrap"))
        val before = tree(root)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b2MissingJournalIsNotCreated() {
        val root = root()
        Files.delete(root.resolve("bootstrap/journal"))
        val before = tree(root)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
        assertEquals(before, tree(root))
    }

    @Test fun b3b1b2CorruptOriginalEnvelopeFailsClosed() {
        val root = root()
        val file = record(root, entry(op("corrupt")))
        val bad = Files.readAllBytes(file)
        bad[bad.lastIndex] = (bad.last().toInt() xor 1).toByte()
        Files.write(file, bad)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2JournalPathHashMustEqualDecodedOperation() {
        val root = root()
        record(root, entry(op("actual")),
            namePrefix = "journal-" + MaintenancePathIdentity.sha256Hex("foreign"))
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2JournalSequenceMustEqualDurableFilename() {
        val root = root()
        record(root, entry(op("mismatch")), filenameSequence = 2L, encodedSequence = 1L)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2NoncanonicalFilenameFailsClosed() {
        val root = root()
        Files.write(root.resolve("bootstrap/journal/journal-abc.bin"), byteArrayOf(1))
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2ZeroSequenceFilenameFailsClosed() {
        val root = root()
        record(root, entry(op("zero")), filenameSequence = 0L)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2OverflowSequenceFilenameFailsClosed() {
        val root = root()
        Files.write(root.resolve("bootstrap/journal/journal-" + "a".repeat(64) +
            "-99999999999999999999.bin"), byteArrayOf(1))
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2UnresolvedPendingTemporaryFileFailsClosed() {
        val root = root()
        record(root, entry(op("normal")))
        Files.write(root.resolve("bootstrap/journal/.pending-orphan.tmp"), byteArrayOf(1))
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2OversizeJournalFileRejectedWithoutUnboundedRead() {
        val root = root()
        val file = record(root, entry(op("oversize")))
        Files.write(file, ByteArray(65537))
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2LatestJournalSymlinkRejected() {
        val root = root()
        val file = record(root, entry(op("symlink")))
        val outside = sandbox.resolve("foreign-record")
        Files.move(file, outside)
        Files.createSymbolicLink(file, outside)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2LatestJournalHardlinkRejected() {
        val root = root()
        val file = record(root, entry(op("alias")))
        Files.createLink(sandbox.resolve("journal-hardlink"), file)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2BootstrapDirectorySymlinkRejected() {
        val root = root()
        record(root, entry(op("bootstrap")))
        val outside = sandbox.resolve("moved-bootstrap")
        Files.move(root.resolve("bootstrap"), outside)
        Files.createSymbolicLink(root.resolve("bootstrap"), outside)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2JournalDirectorySymlinkRejected() {
        val root = root()
        record(root, entry(op("journal")))
        val outside = sandbox.resolve("moved-journal")
        Files.move(root.resolve("bootstrap/journal"), outside)
        Files.createSymbolicLink(root.resolve("bootstrap/journal"), outside)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2RootReplacementRejectedEvenWithSamePath() {
        val root = root()
        record(root, entry(op("root")))
        val opened = reader(root)
        Files.move(root, sandbox.resolve("moved-root"))
        Files.createDirectory(root)
        assertThrows(Exception::class.java) { opened.readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2OlderJournalSymlinkRejectedBeforeLatestSelection() {
        val root = root()
        val old = record(root, entry(op("history")), filenameSequence = 1L)
        record(root, entry(op("history"), BootstrapPhase.STAGED), filenameSequence = 2L)
        val outside = sandbox.resolve("historical-alias")
        Files.move(old, outside)
        Files.createSymbolicLink(old, outside)
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }

    @Test fun b3b1b2BoundedNumberOfJournalFilesPreventsUnboundedScan() {
        val root = root()
        val directory = root.resolve("bootstrap/journal")
        val prefix = "journal-" + "f".repeat(64)
        for (number in 1..4097) {
            Files.write(directory.resolve(
                prefix + "-" + number.toString().padStart(20, '0') + ".bin"
            ), byteArrayOf(1))
        }
        assertThrows(Exception::class.java) { reader(root).readAllLatestJournalsDevOnly() }
    }
    @Test fun b3b1b2ThreeInterleavedOperationsUseSeparateAnchoredIterators() {
        val root = root()
        for (id in listOf("charlie", "alpha", "bravo")) {
            record(root, entry(op(id), BootstrapPhase.PREPARING), filenameSequence = 1L)
            record(root, entry(op(id), BootstrapPhase.STAGED), filenameSequence = 2L)
        }
        val before = tree(root)
        val actual = reader(root).readAllLatestJournalsDevOnly()
        assertEquals(listOf("alpha", "bravo", "charlie"),
            actual.map { it.entry.operationId.value })
        assertTrue(actual.all { it.sequence == 2L &&
            it.entry.phase == BootstrapPhase.STAGED })
        assertEquals(before, tree(root))
    }


}
