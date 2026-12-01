package ar.com.faro.v5.maintenance

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest

/**
 * B3B1B1: pure codec for ORIGINAL C4J1 ticket and S0B0 INTENT bytes.
 * No file access, lock, owner, Apply, PRE/POST or activation authority.
 */
internal data class Sql16OriginalTicket(
    val operation: MaintenanceOperationId,
    val origin: ActiveGenerationPointer,
    val target: StorageGenerationId,
    val source: StorageGenerationId,
    val archiveHash: String,
    val sourceHash: String,
    val targetHash: String,
    val priorTicketHash: String,
    val priorOperation: MaintenanceOperationId,
)

internal data class Sql16OriginalIntent(
    val ticket: Sql16OriginalTicket,
    val ticketSha256: String,
)

internal object Sql16OriginalTicketIntentCodec {
    private const val TICKET_VERSION = "FARO_SQL16_EVIDENCE2_PREPARED_V1"
    private val hex64 = Regex("[0-9a-f]{64}")

    /** The final 32 bytes are SHA256(payload); the returned hash covers ALL ticket bytes. */
    fun decodeTicket(bytes: ByteArray): Pair<Sql16OriginalTicket, String> {
        check(bytes.size in 65..4096) { "SQL16 J1 ticket length invalid" }
        val payload = bytes.copyOfRange(0, bytes.size - 32)
        check(MessageDigest.isEqual(sha(payload), bytes.copyOfRange(payload.size, bytes.size))) {
            "SQL16 J1 ticket checksum invalid"
        }
        val ticket = DataInputStream(ByteArrayInputStream(payload)).use { input ->
            check(input.readUTF() == TICKET_VERSION) { "SQL16 J1 ticket version invalid" }
            val operation = MaintenanceOperationId(input.readUTF())
            val origin = ActiveGenerationPointer(
                input.readLong(), StorageGenerationId(input.readUTF()),
            )
            val target = StorageGenerationId(input.readUTF())
            val source = StorageGenerationId(input.readUTF())
            val archiveHash = input.readUTF()
            val sourceHash = input.readUTF()
            val targetHash = input.readUTF()
            val priorTicketHash = input.readUTF()
            val priorOperation = MaintenanceOperationId(input.readUTF())
            check(input.available() == 0 &&
                listOf(archiveHash, sourceHash, targetHash, priorTicketHash).all(hex64::matches)) {
                "SQL16 J1 ticket hash or trailing bytes invalid"
            }
            Sql16OriginalTicket(
                operation, origin, target, source, archiveHash, sourceHash,
                targetHash, priorTicketHash, priorOperation,
            )
        }
        return ticket to hex(sha(bytes))
    }

    /** Exact original S0B0 INTENT payload, including the V5 durable envelope. */
    fun encodeIntent(intent: Sql16OriginalIntent): ByteArray =
        MaintenanceRecordEnvelope.encode(
            ByteArrayOutputStream().use { buffer ->
                DataOutputStream(buffer).use { out ->
                    out.writeInt(1)
                    out.writeUTF(intent.ticketSha256)
                    val ticket = intent.ticket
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

    fun decodeIntent(bytes: ByteArray): Sql16OriginalIntent =
        DataInputStream(ByteArrayInputStream(MaintenanceRecordEnvelope.decode(bytes))).use { input ->
            check(input.readInt() == 1) { "SQL16 INTENT version invalid" }
            val ticketHash = input.readUTF()
            val ticket = Sql16OriginalTicket(
                MaintenanceOperationId(input.readUTF()),
                ActiveGenerationPointer(input.readLong(), StorageGenerationId(input.readUTF())),
                StorageGenerationId(input.readUTF()),
                StorageGenerationId(input.readUTF()),
                input.readUTF(), input.readUTF(), input.readUTF(), input.readUTF(),
                MaintenanceOperationId(input.readUTF()),
            )
            check(hex64.matches(ticketHash) &&
                listOf(ticket.archiveHash, ticket.sourceHash, ticket.targetHash,
                    ticket.priorTicketHash).all(hex64::matches) &&
                input.available() == 0) {
                "SQL16 INTENT hash or trailing bytes invalid"
            }
            Sql16OriginalIntent(ticket, ticketHash)
        }

    private fun sha(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}
