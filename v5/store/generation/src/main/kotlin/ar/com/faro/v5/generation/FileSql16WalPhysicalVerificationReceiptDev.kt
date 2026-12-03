package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.Sql16DevLegacyEvidenceBoundary
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest

/**
 * S0B1B DEV-only checksummed durable witness to a completed, real physical read of all
 * five ORIGINAL SQL16 SQLite stores. The only publisher is the fixed Graph
 * verifier AFTER strict schema/quick_check/FK and Kitchen six-section reads,
 * while FileSql16WalIntentLedger holds the SAME exclusive root lease.
 *
 * This class is internal to the generation module, has NO switch/Apply API,
 * and cannot make a SQLite generation ACTIVE. A stored witness by itself
 * never grants preSwitchAdmissionPort or write authority.
 */
internal object FileSql16WalPhysicalVerificationReceiptDev {
    enum class Status { PHYSICAL_VERIFIED_DEV_ONLY }

    private const val MAGIC = "FARO_SQL16_PHYSICAL_VERIFIED_DEV_V1"
    private const val DIRECTORY = "sql16-wal-physical-verified"
    private const val MAX_RECEIPT = 4096

    fun publishOrVerify(
        root: Path,
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stage16: StagedStorageGeneration,
        fence: () -> Unit,
    ): Status {
        Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(root)
        fence()
        val expected = expected(root, operation, selectedSql15, stage16, fence)
        val directory = requireDirectory(root, create = true)!!
        val file = receiptFile(directory, operation)
        if (Files.exists(file, NOFOLLOW_LINKS)) {
            checkStored(file, expected)
        } else {
            val temporary = Files.createTempFile(directory, ".pending-physical-verified-", ".tmp")
            try {
                check(singleLink(temporary))
                FileChannel.open(temporary, WRITE, NOFOLLOW_LINKS).use { channel ->
                    val bytes = ByteBuffer.wrap(expected)
                    while (bytes.hasRemaining()) channel.write(bytes)
                    channel.force(true)
                }
                fence()
                check(Files.notExists(file, NOFOLLOW_LINKS)) {
                    "SQL16 physical receipt cannot overwrite a prior witness"
                }
                Files.move(temporary, file, ATOMIC_MOVE)
                FileChannel.open(directory, READ, NOFOLLOW_LINKS).use { it.force(true) }
                fence()
            } finally {
                // Only a temporary owned by this receipt writer is disposable.
                // A power loss can leave a pending temp; it NEVER counts as verified.
                Files.deleteIfExists(temporary)
            }
            checkStored(file, expected)
        }
        fence()
        return Status.PHYSICAL_VERIFIED_DEV_ONLY
    }

    /** Strict inspect-only restart: absent receipt never becomes VERIFIED. */
    fun inspectOnly(
        root: Path,
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stage16: StagedStorageGeneration,
        fence: () -> Unit,
    ): Status? {
        fence()
        val directory = requireDirectory(root, create = false) ?: return null
        val file = receiptFile(directory, operation)
        if (Files.notExists(file, NOFOLLOW_LINKS)) return null
        val expected = expected(root, operation, selectedSql15, stage16, fence)
        checkStored(file, expected)
        fence()
        return Status.PHYSICAL_VERIFIED_DEV_ONLY
    }

    private fun expected(
        root: Path,
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stage16: StagedStorageGeneration,
        fence: () -> Unit,
    ): ByteArray {
        fence()
        val real = root.toRealPath()
        check(real == root && Files.isDirectory(root, NOFOLLOW_LINKS))
        val bootstrap = root.resolve("bootstrap")
        check(realDirectory(bootstrap)) { "SQL16 physical receipt bootstrap root changed" }
        val ticket = bootstrap.resolve("sql16-evidence2-cutover.ticket")
        val intent = bootstrap.resolve("sql16-wal-intents")
            .resolve("intent-" + shaHex(operation.value.toByteArray(Charsets.UTF_8)) +
                "-00000000000000000001.bin")
        val ticketBytes = safeRead(ticket, 4096)
        check(ticketBytes.size >= 65)
        val ticketPayload = ticketBytes.copyOfRange(0, ticketBytes.size - 32)
        check(MessageDigest.isEqual(
            sha(ticketPayload), ticketBytes.copyOfRange(ticketPayload.size, ticketBytes.size)
        )) { "SQL16 physical receipt J1 checksum invalid" }
        val intentBytes = safeRead(intent, 64 * 1024)
        check(intentBytes.isNotEmpty()) { "SQL16 physical receipt lacks durable INTENT" }

        val dir = stage16.directory.toAbsolutePath().normalize()
        check(dir == stage16.directory && realDirectory(dir) &&
            dir.parent == root.resolve("generations")) {
            "SQL16 physical receipt must bind the canonical generation directory"
        }
        val members = GenerationStoreFiles.WORKSPACE_V2
        check(members.size == 5 && members.distinct().size == 5)
        val hashes = members.map { name ->
            val file = dir.resolve(name)
            check(singleLink(file)) { "SQL16 physical receipt refuses aliased store $name" }
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                val sidecar = dir.resolve(name + suffix)
                if (Files.notExists(sidecar, NOFOLLOW_LINKS)) continue
                check(suffix != "-journal" && singleLink(sidecar) &&
                    (suffix != "-wal" || Files.size(sidecar) <= 32L)) {
                    "SQL16 physical receipt rejects material/linked SQLite sidecar"
                }
            }
            name to fileHash(file)
        }
        fence()
        val payload = ByteArrayOutputStream().use { buf ->
            DataOutputStream(buf).use { out ->
                out.writeUTF(MAGIC)
                out.writeUTF(operation.value)
                out.writeLong(selectedSql15.sequence)
                out.writeUTF(selectedSql15.generationId.value)
                out.writeUTF(stage16.descriptor.generationId.value)
                out.writeUTF(shaHex(ticketBytes))
                out.writeUTF(shaHex(intentBytes))
                out.writeInt(hashes.size)
                for ((name, digest) in hashes) {
                    out.writeUTF(name)
                    out.writeUTF(digest)
                }
            }
            buf.toByteArray()
        }
        check(payload.size + 32 <= MAX_RECEIPT)
        return payload + sha(payload)
    }

    private fun checkStored(file: Path, expected: ByteArray) {
        val actual = safeRead(file, MAX_RECEIPT)
        check(actual.size >= 33)
        val payload = actual.copyOfRange(0, actual.size - 32)
        check(MessageDigest.isEqual(
            sha(payload), actual.copyOfRange(payload.size, actual.size)
        )) { "SQL16 physical receipt checksum invalid" }
        check(MessageDigest.isEqual(actual, expected)) {
            "SQL16 physical receipt does not match original J1, INTENT, pointer and five stores"
        }
    }

    private fun requireDirectory(root: Path, create: Boolean): Path? {
        check(root == root.toRealPath())
        val parent = root.resolve("bootstrap")
        check(realDirectory(parent))
        val directory = parent.resolve(DIRECTORY)
        if (Files.notExists(directory, NOFOLLOW_LINKS)) {
            if (!create) return null
            Files.createDirectory(directory)
            FileChannel.open(parent, READ, NOFOLLOW_LINKS).use { it.force(true) }
        }
        check(realDirectory(directory)) {
            "SQL16 physical receipt directory may not be an alias or link"
        }
        return directory
    }

    private fun receiptFile(directory: Path, operation: MaintenanceOperationId): Path =
        directory.resolve("verified-" +
            shaHex(operation.value.toByteArray(Charsets.UTF_8)) +
            "-00000000000000000001.bin")

    private fun safeRead(path: Path, maxBytes: Int): ByteArray {
        check(singleLink(path)) { "SQL16 physical receipt refuses missing or linked record" }
        val bytes = Files.newInputStream(path, NOFOLLOW_LINKS).use {
            it.readNBytes(maxBytes + 1)
        }
        check(bytes.isNotEmpty() && bytes.size <= maxBytes) {
            "SQL16 physical receipt record outside bounded size"
        }
        return bytes
    }

    private fun realDirectory(path: Path): Boolean =
        Files.isDirectory(path, NOFOLLOW_LINKS) &&
            !Files.isSymbolicLink(path) && path.toRealPath() == path

    private fun singleLink(path: Path): Boolean =
        Files.isRegularFile(path, NOFOLLOW_LINKS) &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L

    private fun fileHash(path: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        return hex(digest.digest())
    }

    private fun sha(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun shaHex(bytes: ByteArray): String = hex(sha(bytes))

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}
