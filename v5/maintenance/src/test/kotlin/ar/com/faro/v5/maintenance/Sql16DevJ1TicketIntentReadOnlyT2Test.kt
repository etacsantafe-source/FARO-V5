package ar.com.faro.v5.maintenance

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** B3B1B1 original binary J1 ticket and envelope INTENT, DEV Linux/JDK21 only. */
class Sql16DevJ1TicketIntentReadOnlyT2Test {
    @TempDir lateinit var sandbox: Path

    private data class Fixture(
        val root: Path,
        val ticket: Sql16OriginalTicket,
        val ticketFile: Path,
        val intentFile: Path,
    )

    private fun digest(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Independent serialization matching C4J1's original DataOutputStream writer. */
    private fun ticketBytes(ticket: Sql16OriginalTicket, version: String =
        "FARO_SQL16_EVIDENCE2_PREPARED_V1", extra: Boolean = false): ByteArray {
        val payload = ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { out ->
                out.writeUTF(version)
                out.writeUTF(ticket.operation.value)
                out.writeLong(ticket.origin.sequence)
                out.writeUTF(ticket.origin.generationId.value)
                out.writeUTF(ticket.target.value)
                out.writeUTF(ticket.source.value)
                out.writeUTF(ticket.archiveHash)
                out.writeUTF(ticket.sourceHash)
                out.writeUTF(ticket.targetHash)
                out.writeUTF(ticket.priorTicketHash)
                out.writeUTF(ticket.priorOperation.value)
                if (extra) out.writeByte(0x42)
            }
            buffer.toByteArray()
        }
        return payload + digest(payload)
    }

    /** Independent S0B0 original payload, NOT the codec being tested. */
    private fun intentBytes(ticket: Sql16OriginalTicket, ticketHash: String): ByteArray =
        MaintenanceRecordEnvelope.encode(
            ByteArrayOutputStream().use { buffer ->
                DataOutputStream(buffer).use { out ->
                    out.writeInt(1)
                    out.writeUTF(ticketHash)
                    out.writeUTF(ticket.operation.value)
                    out.writeLong(ticket.origin.sequence)
                    out.writeUTF(ticket.origin.generationId.value)
                    out.writeUTF(ticket.target.value)
                    out.writeUTF(ticket.source.value)
                    out.writeUTF(ticket.archiveHash)
                    out.writeUTF(ticket.sourceHash)
                    out.writeUTF(ticket.targetHash)
                    out.writeUTF(ticket.priorTicketHash)
                    out.writeUTF(ticket.priorOperation.value)
                }
                buffer.toByteArray()
            }
        )

    private fun fixture(): Fixture {
        val root = Files.createDirectory(sandbox.resolve("existing-root"))
        val intentDir = Files.createDirectories(root.resolve("bootstrap/sql16-wal-intents"))
        val op = MaintenanceOperationId("b3b1b1-restoration")
        val origin = StorageGenerationId("sql15-origin")
        val ticket = Sql16OriginalTicket(
            op, ActiveGenerationPointer(31L, origin), StorageGenerationId("sql16-target"),
            origin, "a".repeat(64), "b".repeat(64), "c".repeat(64),
            "d".repeat(64), MaintenanceOperationId("sql15-prior"),
        )
        val ticketFile = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        val raw = ticketBytes(ticket)
        Files.write(ticketFile, raw)
        val prefix = "intent-" + MaintenancePathIdentity.sha256Hex(op.value)
        val intentFile = intentDir.resolve(prefix + "-" + "1".padStart(20, '0') + ".bin")
        Files.write(intentFile, intentBytes(ticket, hex(digest(raw))))
        return Fixture(root, ticket, ticketFile, intentFile)
    }

    private fun reader(f: Fixture) = FileSql16DevExistingRecordSnapshotReader(f.root)

    private data class Entry(val name: String, val size: Long, val key: String, val symlink: Boolean)
    private fun tree(root: Path): List<Entry> = Files.walk(root).use { walk ->
        walk.map { file ->
            val attr = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            Entry(root.relativize(file).toString(), attr.size(),
                checkNotNull(attr.fileKey()).toString(), attr.isSymbolicLink)
        }.toList().sortedBy { it.name }
    }

    private fun rewriteIntent(
        f: Fixture, ticket: Sql16OriginalTicket = f.ticket,
        ticketSha: String = hex(digest(Files.readAllBytes(f.ticketFile))),
    ) {
        Files.write(f.intentFile, intentBytes(ticket, ticketSha))
    }

    @Test fun b3b1b1OriginalPairMatchesGoldenBytesAndTreeInvariant() {
        val f = fixture()
        val raw = Files.readAllBytes(f.ticketFile)
        val expectedIntent = Files.readAllBytes(f.intentFile)
        val (decoded, hash) = Sql16OriginalTicketIntentCodec.decodeTicket(raw)
        assertEquals(f.ticket, decoded)
        assertEquals(hex(digest(raw)), hash)
        assertArrayEquals(expectedIntent,
            Sql16OriginalTicketIntentCodec.encodeIntent(Sql16OriginalIntent(decoded, hash)))
        val before = tree(f.root)
        val observed = checkNotNull(reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation))
        assertEquals(f.ticket.origin, observed.origin)
        assertEquals(f.ticket.target, observed.target)
        assertEquals(hash, observed.ticketSha256)
        assertEquals(before, tree(f.root))
    }

    @Test fun b3b1b1BothAbsentReturnUnknownWithoutCreatingAnything() {
        val f = fixture()
        Files.delete(f.ticketFile)
        Files.delete(f.intentFile)
        val before = tree(f.root)
        assertEquals(null, reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation))
        assertEquals(before, tree(f.root))
    }

    @Test fun b3b1b1MissingTicketCannotProvePair() {
        val f = fixture()
        Files.delete(f.ticketFile)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1MissingIntentCannotProvePair() {
        val f = fixture()
        Files.delete(f.intentFile)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1CorruptedJ1ChecksumFailsClosed() {
        val f = fixture()
        val raw = Files.readAllBytes(f.ticketFile)
        raw[raw.lastIndex] = (raw.last().toInt() xor 1).toByte()
        Files.write(f.ticketFile, raw)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1J1TrailingPayloadWithRecomputedChecksumRejected() {
        val f = fixture()
        Files.write(f.ticketFile, ticketBytes(f.ticket, extra = true))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1J1WrongVersionFailsClosed() {
        val f = fixture()
        Files.write(f.ticketFile, ticketBytes(f.ticket, version = "UNTRUSTED"))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1J1OversizeRefusedWithoutUnboundedRead() {
        val f = fixture()
        Files.write(f.ticketFile, ByteArray(4097))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1J1SymlinkRejected() {
        val f = fixture()
        val outside = sandbox.resolve("external-ticket")
        Files.move(f.ticketFile, outside)
        Files.createSymbolicLink(f.ticketFile, outside)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1J1HardlinkRejected() {
        val f = fixture()
        Files.createLink(f.root.resolve("ticket-alias"), f.ticketFile)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1IntentSymlinkRejected() {
        val f = fixture()
        val outside = sandbox.resolve("external-intent")
        Files.move(f.intentFile, outside)
        Files.createSymbolicLink(f.intentFile, outside)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1IntentHardlinkRejected() {
        val f = fixture()
        Files.createLink(f.root.resolve("intent-alias"), f.intentFile)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1IntentSequenceTwoRejected() {
        val f = fixture()
        val changed = f.intentFile.resolveSibling(
            f.intentFile.fileName.toString().replace("00000000000000000001", "00000000000000000002")
        )
        Files.move(f.intentFile, changed)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1ForeignIntentOperationRejected() {
        val f = fixture()
        rewriteIntent(f, f.ticket.copy(operation = MaintenanceOperationId("foreign-operation")))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1IntentTicketShaMismatchRejected() {
        val f = fixture()
        rewriteIntent(f, ticketSha = "0".repeat(64))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1FullPointerMismatchRejected() {
        val f = fixture()
        rewriteIntent(f, f.ticket.copy(origin = f.ticket.origin.copy(sequence = 32L)))
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1BootstrapSymlinkRejected() {
        val f = fixture()
        val external = sandbox.resolve("external-bootstrap")
        Files.move(f.root.resolve("bootstrap"), external)
        Files.createSymbolicLink(f.root.resolve("bootstrap"), external)
        assertThrows(Exception::class.java) {
            reader(f).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b1b1MissingRootCannotBeCreatedByReader() {
        val missing = sandbox.resolve("never-created")
        assertThrows(Exception::class.java) {
            FileSql16DevExistingRecordSnapshotReader(missing)
                .readOriginalJ1TicketAndIntentDevOnly(MaintenanceOperationId("missing"))
        }
        assertFalse(Files.exists(missing, NOFOLLOW_LINKS))
    }
}
