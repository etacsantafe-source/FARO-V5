package ar.com.faro.v5.maintenance

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes

/**
 * D2B0B2B2: isolated DEV/LINUX reader of EXISTING replay-fence records.
 *
 * Never creates a directory/file, never calls the mutable fence constructor,
 * and never exposes a writer, lease, CAS/journal authority or PRE witness.
 * SecureDirectoryStream is mandatory: unsupported providers fail closed.
 *
 * Path-based identity/nlink checks are additional observations only; they are
 * NOT proof against concurrent adversarial pathname ABA. Not an Android or
 * SQL16 ACTIVE admission port. Do not bind to the C4J1 pre/post ledger.
 */
internal class FileGenerationReplayFenceDevExistingTreeReader(root: Path) {
    private val canonicalRoot: Path = root.toAbsolutePath().normalize()
    private val acquiredRootKey: Any = inspectRoot()

    fun isInstalled(
        kind: MaintenanceOperationKind,
        generationId: StorageGenerationId,
    ): Boolean {
        require(kind != MaintenanceOperationKind.RESET) {
            "reset does not use restore/migration replay fence"
        }
        // Preserve the original Boolean API for all certified D2B0B2B2 callers.
        // B3C1 owner observations must distinguish a missing record from a
        // present record with a conflicting kind/target; never infer absence
        // from a Boolean false in the PRE/POST path.
        return readOriginalRecordDevOnly(generationId) ==
            GenerationReplayFenceRecord(kind, generationId)
    }

    /** B3C1: typed observation only, NEVER a grant to switch SQL16 ACTIVE. */
    fun readOriginalRecordDevOnly(
        generationId: StorageGenerationId,
    ): GenerationReplayFenceRecord? {
        check(inspectRoot() == acquiredRootKey) {
            "D2B0B2B2 root identity changed before read"
        }
        val observed = Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "D2B0B2B2 secure directory stream required; no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val rooted = opened as SecureDirectoryStream<Path>
            val descriptorKey = checkNotNull(
                rooted.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes().fileKey()
            check(descriptorKey == acquiredRootKey) {
                "D2B0B2B2 root descriptor differs from captured identity"
            }
            rooted.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
                bootstrap.newDirectoryStream(Path.of("replay-fences"), NOFOLLOW_LINKS).use { fences ->
                    readExisting(fences, generationId)
                }
            }
        }
        check(inspectRoot() == acquiredRootKey) {
            "D2B0B2B2 root identity changed during read"
        }
        return observed
    }

    private fun inspectRoot(): Any {
        val attrs = Files.readAttributes(
            canonicalRoot, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
        )
        check(attrs.isDirectory && !attrs.isSymbolicLink) {
            "D2B0B2B2 root must be an existing non-symlink directory"
        }
        check(canonicalRoot.toRealPath() == canonicalRoot) {
            "D2B0B2B2 root path must be canonical without symlink ancestors"
        }
        return checkNotNull(attrs.fileKey()) {
            "D2B0B2B2 root fileKey required for DEV observation"
        }
    }

    private fun readExisting(
        fences: SecureDirectoryStream<Path>,
        generationId: StorageGenerationId,
    ): GenerationReplayFenceRecord? {
        val prefix = "fence-" + MaintenancePathIdentity.sha256Hex(generationId.value)
        val recordName = prefix + "-00000000000000000001.bin"
        var found = false
        for (entry in fences) {
            val name = entry.fileName.toString()
            if (!name.startsWith(prefix + "-") || !name.endsWith(".bin")) continue
            check(name == recordName && !found) {
                "D2B0B2B2 unexpected replay-fence record sequence or filename"
            }
            found = true
        }
        if (!found) return null
        val record = readBoundedRecord(fences, recordName)
        val parsed = DataInputStream(
            ByteArrayInputStream(MaintenanceRecordEnvelope.decode(record))
        ).use { input ->
            val candidate = GenerationReplayFenceRecord(
                kind = MaintenanceOperationKind.valueOf(input.readUTF()),
                generationId = StorageGenerationId(input.readUTF()),
            )
            check(input.available() == 0) {
                "D2B0B2B2 replay fence has trailing payload bytes"
            }
            candidate
        }
        return parsed
    }

    private fun readBoundedRecord(
        fences: SecureDirectoryStream<Path>,
        recordName: String,
    ): ByteArray {
        val relative = Path.of(recordName)
        val absolute = canonicalRoot.resolve("bootstrap")
            .resolve("replay-fences").resolve(recordName)
        val before = requireRecordIdentity(fences, relative, absolute)
        val options: Set<OpenOption> = setOf(READ, NOFOLLOW_LINKS)
        val bytes = fences.newByteChannel(relative, options).use { channel ->
            val buffer = ByteBuffer.allocate(MAX_RECORD_BYTES + 1)
            while (buffer.hasRemaining()) {
                val read = channel.read(buffer)
                if (read < 0) break
                check(read > 0) {
                    "D2B0B2B2 non-progressing record channel"
                }
            }
            check(buffer.position() in 1..MAX_RECORD_BYTES) {
                "D2B0B2B2 replay record bytes outside bound"
            }
            buffer.flip()
            ByteArray(buffer.remaining()).also(buffer::get)
        }
        val after = requireRecordIdentity(fences, relative, absolute)
        check(before.fileKey() == after.fileKey() &&
            before.size() == after.size() &&
            after.size() == bytes.size.toLong()) {
            "D2B0B2B2 record identity or length changed during read"
        }
        return bytes
    }

    private fun requireRecordIdentity(
        fences: SecureDirectoryStream<Path>,
        relative: Path,
        absolute: Path,
    ): BasicFileAttributes {
        check(inspectRoot() == acquiredRootKey) {
            "D2B0B2B2 root pathname changed while reading"
        }
        val descriptor = checkNotNull(
            fences.getFileAttributeView(
                relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
            )
        ).readAttributes()
        check(descriptor.isRegularFile && !descriptor.isSymbolicLink &&
            descriptor.size() in 1L..MAX_RECORD_BYTES.toLong() &&
            descriptor.fileKey() != null) {
            "D2B0B2B2 record must be bounded regular file"
        }
        // Unix hardlink count is an additional fail-closed *observation*.
        // This Path lookup alone cannot prove absence of concurrent ABA.
        val byPath = Files.readAttributes(
            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
        )
        val links = (Files.getAttribute(
            absolute, "unix:nlink", NOFOLLOW_LINKS,
        ) as Number).toLong()
        check(byPath.isRegularFile && !byPath.isSymbolicLink &&
            byPath.fileKey() == descriptor.fileKey() && links == 1L) {
            "D2B0B2B2 record hardlink, pathname alias or descriptor mismatch"
        }
        return descriptor
    }

    private companion object {
        const val MAX_RECORD_BYTES = 64 * 1024
    }
}
