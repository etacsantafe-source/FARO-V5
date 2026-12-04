package ar.com.faro.v5.maintenance

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime

/**
 * B3B0 Linux/JDK21 DEV ONLY. Reads preexisting durable envelopes without CREATE,
 * mkdir, FileLock acquisition or an owner/activation capability. It is NOT a
 * PRE/POST authority and is deliberately disconnected from C4J1/ledger.
 *
 * Descriptor-relative lookup rejects symlink traversal and unbounded records.
 * Supplemental pathname/nlink checks do not establish an ABA-proof namespace:
 * callers MUST NOT use a returned record as an Apply, CAS or SQL16 admission.
 */
internal class FileSql16DevExistingRecordSnapshotReader(root: Path) {
    enum class Area { ACTIVE, JOURNAL, INTENTS, REPLAY_FENCES, GENERATION }

    /** Inert record observation, NOT a PRE/POST, legacy admission or activation. */
    internal data class ObservedDevWorkspaceV2FormatMarker(
        val generationId: StorageGenerationId,
    )

    /**
     * RAW `generation-format` is not a V5 envelope. Accept only the original
     * immutable V2 marker (seq 1) bound to the existing immutable descriptor.
     * Missing marker is UNKNOWN, not "legacy V1 is safe". DEV Linux/JDK21 only.
     * No authority, lease, FileLock, mkdir, CAS or SQLite is returned.
     */
    fun readWorkspaceV2MarkerDevOnly(
        descriptor: StorageGenerationDescriptor,
    ): ObservedDevWorkspaceV2FormatMarker? {
        val generation = descriptor.generationId
        val raw = readLatestInternal(
            Area.GENERATION, ExistingGenerationFormatReader.RECORD_PREFIX,
            generation, requireEnvelope = false,
        ) ?: return null
        check(raw.sequence == 1L) {
            "B3B1B0 raw generation format marker must be immutable at sequence one"
        }
        val durableDescriptor = checkNotNull(readLatest(
            Area.GENERATION, "descriptor", generation,
        )) { "B3B1B0 raw marker has no immutable existing descriptor" }
        check(durableDescriptor.sequence == 1L) {
            "B3B1B0 existing generation descriptor must have sequence one"
        }
        val stored = StorageGenerationDescriptorCodec.decode(durableDescriptor.bytes)
        check(stored == descriptor && GenerationFormatMarkerCodec.matches(raw.bytes, stored)) {
            "B3B1B0 raw marker does not match immutable V5 descriptor or format"
        }
        return ObservedDevWorkspaceV2FormatMarker(generation)
    }


    fun readBootstrapFormatBytesDevOnly(descriptor: StorageGenerationDescriptor): ByteArray {
        val raw = checkNotNull(readLatestInternal(
            Area.GENERATION, ExistingGenerationFormatReader.RECORD_PREFIX,
            descriptor.generationId, requireEnvelope = false,
        )) { "P2 bootstrap requires original workspace V2 format marker" }
        check(raw.sequence == 1L && GenerationFormatMarkerCodec.matches(raw.bytes, descriptor))
        return raw.bytes
    }

    /** Inert equality witness only: not a PRE/POST, root lease or activation permission. */
    internal data class ObservedDevJ1TicketIntent(
        val operation: MaintenanceOperationId,
        val origin: ActiveGenerationPointer,
        val target: StorageGenerationId,
        val ticketSha256: String,
        val targetHash: String = "",
        val sourceHash: String = "",
        val priorOperation: MaintenanceOperationId? = null,
        val priorTicketHash: String = "",
    )

    /**
     * B3B1B1: require an ORIGINAL, complete J1/INTENT pair from an existing tree.
     * No Ledger, DurableRecordDirectory, CREATE, FileLock, mkdir or Path fallback.
     * Linux/JDK21 DEV observation ONLY; a hash is not an owner credential.
     */
    fun readOriginalJ1TicketAndIntentDevOnly(
        operation: MaintenanceOperationId,
    ): ObservedDevJ1TicketIntent? {
        val rawTicket = readOriginalJ1TicketBytesDevOnly()
        val durableIntent = readLatest(
            Area.INTENTS, "intent-" + MaintenancePathIdentity.sha256Hex(operation.value)
        )
        if (rawTicket == null && durableIntent == null) return null
        check(rawTicket != null && durableIntent != null) {
            "B3B1B1 requires both original J1 ticket and operation INTENT"
        }
        check(durableIntent.sequence == 1L) {
            "B3B1B1 original INTENT sequence must remain one"
        }
        val (ticket, ticketHash) = Sql16OriginalTicketIntentCodec.decodeTicket(rawTicket)
        val intent = Sql16OriginalTicketIntentCodec.decodeIntent(durableIntent.bytes)
        check(ticket.operation == operation && ticket.source == ticket.origin.generationId &&
            ticket.target != ticket.source && intent.ticket == ticket &&
            intent.ticketSha256 == ticketHash) {
            "B3B1B1 original ticket, operation, full pointer or INTENT differs"
        }
        return ObservedDevJ1TicketIntent(
            operation, ticket.origin, ticket.target, ticketHash, ticket.targetHash,
            ticket.sourceHash, ticket.priorOperation, ticket.priorTicketHash,
        )
    }


    /** Inert original SQL15 predecessor; not a historical-chain admission. */
    internal data class ObservedDevOriginalSql15Ticket(
        val operation: MaintenanceOperationId,
        val origin: ActiveGenerationPointer,
        val target: StorageGenerationId,
        val source: StorageGenerationId,
        val priorOperation: MaintenanceOperationId,
        val ticketSha256: String,
        val priorTicketHash: String,
    ) {
        val selectedSql15: ActiveGenerationPointer
            get() = ActiveGenerationPointer(Math.addExact(origin.sequence, 1L), target)
    }

    /** Descriptor-anchored, bounded, no CREATE/no Path fallback, DEV only. */
    fun readOriginalSql15TicketDevOnly(): ObservedDevOriginalSql15Ticket? {
        val bytes = readOriginalJ1TicketBytesDevOnly(
            "sql15-evidence2-cutover.ticket",
        ) ?: return null
        val payload = bytes.copyOfRange(0, bytes.size - 32)
        check(MessageDigest.isEqual(
            MessageDigest.getInstance("SHA-256").digest(payload),
            bytes.copyOfRange(payload.size, bytes.size),
        )) { "B3C3C1A original SQL15 ticket checksum invalid" }
        val ticketHash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        return DataInputStream(ByteArrayInputStream(payload)).use { input ->
            check(input.readUTF() == "FARO_SQL15_EVIDENCE2_CUTOVER_V1") {
                "B3C3C1A original SQL15 ticket version invalid"
            }
            val operation = MaintenanceOperationId(input.readUTF())
            val origin = ActiveGenerationPointer(
                input.readLong(), StorageGenerationId(input.readUTF()),
            )
            val target = StorageGenerationId(input.readUTF())
            val source = StorageGenerationId(input.readUTF())
            val hashes = List(4) { input.readUTF() }
            val priorOperation = MaintenanceOperationId(input.readUTF())
            check(input.available() == 0 && source == origin.generationId &&
                source != target && priorOperation != operation &&
                hashes.all { it.matches(Regex("[0-9a-f]{64}")) }) {
                "B3C3C1A original SQL15 ticket fields invalid"
            }
            ObservedDevOriginalSql15Ticket(
                operation, origin, target, source, priorOperation, ticketHash, hashes[3],
            )
        }
    }


    /** Historical SQL14 original ticket; a hash is NOT an admission credential. */
    internal data class ObservedDevOriginalSql14Ticket(
        val operation: MaintenanceOperationId,
        val origin: ActiveGenerationPointer,
        val target: StorageGenerationId,
        val source: StorageGenerationId,
        val ticketSha256: String,
    ) {
        val selectedSql14: ActiveGenerationPointer
            get() = ActiveGenerationPointer(Math.addExact(origin.sequence, 1L), target)
    }

    /** B3C3C1B: read original SQL14 bytes under existing rooted SDS, never CREATE. */
    fun readOriginalSql14TicketDevOnly(): ObservedDevOriginalSql14Ticket? {
        val bytes = readOriginalJ1TicketBytesDevOnly(
            "sql14-evidence2-cutover.ticket",
        ) ?: return null
        val payload = bytes.copyOfRange(0, bytes.size - 32)
        check(MessageDigest.isEqual(
            MessageDigest.getInstance("SHA-256").digest(payload),
            bytes.copyOfRange(payload.size, bytes.size),
        )) { "B3C3C1B original SQL14 ticket checksum invalid" }
        val ticketHash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        return DataInputStream(ByteArrayInputStream(payload)).use { input ->
            check(input.readUTF() == "FARO_SQL14_EVIDENCE2_CUTOVER_V1") {
                "B3C3C1B original SQL14 ticket version invalid"
            }
            val operation = MaintenanceOperationId(input.readUTF())
            val origin = ActiveGenerationPointer(
                input.readLong(), StorageGenerationId(input.readUTF()),
            )
            val target = StorageGenerationId(input.readUTF())
            val source = StorageGenerationId(input.readUTF())
            val hashes = List(3) { input.readUTF() }
            // SQL14 V1 records two different identities: the authenticated archive source and
            // the selected SQL13 origin. Both differ from target; only origin is a live pointer.
            check(input.available() == 0 && origin.generationId != target &&
                source != target && hashes.all { it.matches(Regex("[0-9a-f]{64}")) }) {
                "B3C3C1B original SQL14 ticket fields invalid"
            }
            ObservedDevOriginalSql14Ticket(
                operation, origin, target, source, ticketHash,
            )
        }
    }

    /** Read exact literal bootstrap ticket relative to opened SDS descriptors. */
    fun readOriginalJ1TicketBytesDevOnly(
        ticketName: String = "sql16-evidence2-cutover.ticket",
    ): ByteArray? {
        check(ticketName == "sql16-evidence2-cutover.ticket" ||
            ticketName == "sql15-evidence2-cutover.ticket" ||
            ticketName == "sql14-evidence2-cutover.ticket") {
            "B3C3C1A only literal original SQL15/16 ticket names permitted"
        }
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B1B1 root changed before ticket observation"
        }
        val bootstrapPath = canonicalRoot.resolve("bootstrap")
        val result = Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3B1B1 requires SecureDirectoryStream; no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val anchored = opened as SecureDirectoryStream<Path>
            anchored.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
                val anchoredAttrs = checkNotNull(
                    bootstrap.getFileAttributeView(BasicFileAttributeView::class.java)
                ).readAttributes()
                val byPath = Files.readAttributes(
                    bootstrapPath, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                )
                check(anchoredAttrs.isDirectory && anchoredAttrs.fileKey() != null &&
                    anchoredAttrs.fileKey() == byPath.fileKey() &&
                    !byPath.isSymbolicLink) {
                    "B3B1B1 bootstrap directory identity mismatch"
                }
                val name = Path.of(ticketName)
                val view = bootstrap.getFileAttributeView(
                    name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                )
                val candidate = try {
                    view?.readAttributes()
                } catch (_: NoSuchFileException) {
                    null
                }
                if (candidate == null) {
                    null
                } else {
                    val path = bootstrapPath.resolve(name)
                    val before = requireRecordIdentity(bootstrap, name, path)
                    val bytes = bootstrap.newByteChannel(
                        name, setOf<OpenOption>(READ, NOFOLLOW_LINKS)
                    ).use { channel ->
                        val buffer = ByteBuffer.allocate(4097)
                        while (buffer.hasRemaining()) {
                            val count = channel.read(buffer)
                            if (count < 0) break
                            check(count > 0) { "B3B1B1 ticket read stalled" }
                        }
                        check(buffer.position() in 65..4096) {
                            "B3B1B1 ticket size must be original bounded J1"
                        }
                        buffer.flip()
                        ByteArray(buffer.remaining()).also(buffer::get)
                    }
                    val after = requireRecordIdentity(bootstrap, name, path)
                    val parentAfter = Files.readAttributes(
                        bootstrapPath, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                    )
                    check(before.fileKey() == after.fileKey() &&
                        before.size() == after.size() &&
                        after.size() == bytes.size.toLong() &&
                        parentAfter.fileKey() == anchoredAttrs.fileKey() &&
                        !parentAfter.isSymbolicLink) {
                        "B3B1B1 ticket or bootstrap identity changed"
                    }
                    bytes
                }
            }
        }
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B1B1 root changed after ticket observation"
        }
        return result
    }

    /**
     * B3B1B2 DEV/Linux/JDK21: read latest durable journal for EVERY operation.
     * Includes terminal operations omitted by FileBootstrapJournal.pending().
     * This is an inert observation, NOT a full historical-chain audit, owner
     * permission, PRE/POST witness or permission to switch SQL16 ACTIVE.
     * Existing root/bootstrap/journal are mandatory: no mkdir or CREATE.
     */
    fun readAllLatestJournalsDevOnly(): List<PersistedBootstrapJournal> {
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B1B2 root changed before all-journal scan"
        }
        val bootstrapPath = canonicalRoot.resolve("bootstrap")
        val journalPath = bootstrapPath.resolve("journal")
        val result = Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3B1B2 requires SecureDirectoryStream; no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val root = opened as SecureDirectoryStream<Path>
            val rootAttrs = checkNotNull(
                root.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes()
            check(rootAttrs.isDirectory && rootAttrs.fileKey() == rootKeyAtCreation) {
                "B3B1B2 root descriptor mismatch"
            }
            root.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
                requireObservedDirectoryIdentity(bootstrap, bootstrapPath)
                bootstrap.newDirectoryStream(Path.of("journal"), NOFOLLOW_LINKS).use { journal ->
                    requireObservedDirectoryIdentity(journal, journalPath)
                    val prefixes = linkedSetOf<String>()
                    var entryCount = 0
                    for (entry in journal) {
                        entryCount = Math.addExact(entryCount, 1)
                        check(entryCount <= MAX_JOURNAL_FILES) {
                            "B3B1B2 journal scan exceeds bound"
                        }
                        val name = entry.fileName.toString()
                        val parsed = checkNotNull(JOURNAL_FILE.matchEntire(name)) {
                            "B3B1B2 noncanonical or pending journal filename"
                        }
                        val sequence = parsed.groupValues[2].toLongOrNull()
                        check(sequence != null && sequence > 0L) {
                            "B3B1B2 journal filename sequence invalid"
                        }
                        // Check even older files for path/alias/size before
                        // selecting the latest; payload history is not attested.
                        requireRecordIdentity(journal, Path.of(name), journalPath.resolve(name))
                        prefixes.add(parsed.groupValues[1])
                    }
                    // UnixSecureDirectoryStream exposes a single iterator per
                    // stream instance. Reopen a fresh anchored journal descriptor
                    // for each prefix and reject directory identity changes.
                    val originalJournalKey = checkNotNull(
                        journal.getFileAttributeView(BasicFileAttributeView::class.java)
                    ).readAttributes().fileKey()
                    val observed = prefixes.map { prefix ->
                        bootstrap.newDirectoryStream(
                            Path.of("journal"), NOFOLLOW_LINKS
                        ).use { freshJournal ->
                            requireObservedDirectoryIdentity(freshJournal, journalPath)
                            val freshKey = checkNotNull(
                                freshJournal.getFileAttributeView(
                                    BasicFileAttributeView::class.java
                                )
                            ).readAttributes().fileKey()
                            check(originalJournalKey != null &&
                                freshKey == originalJournalKey) {
                                "B3B1B2 journal directory changed between SDS openings"
                            }
                            val durable = checkNotNull(readRelative(
                                freshJournal, journalPath, prefix, requireEnvelope = true
                            )) { "B3B1B2 journal disappeared during observation" }
                            val persisted = BootstrapJournalCodec.decode(durable.bytes)
                            check(persisted.sequence == durable.sequence &&
                                "journal-" + MaintenancePathIdentity.sha256Hex(
                                    persisted.entry.operationId.value
                                ) == prefix) {
                                "B3B1B2 persisted journal sequence or operation/path hash mismatch"
                            }
                            persisted
                        }
                    }
                    check(observed.map { it.entry.operationId }.toSet().size == observed.size) {
                        "B3B1B2 duplicated operation identity"
                    }
                    requireObservedDirectoryIdentity(journal, journalPath)
                    observed.sortedBy { it.entry.operationId.value }
                }
            }
        }
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B1B2 root changed after all-journal scan"
        }
        return result
    }

    private fun requireObservedDirectoryIdentity(
        directory: SecureDirectoryStream<Path>,
        absolute: Path,
    ): Any {
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B1B2 root changed during directory observation"
        }
        val descriptor = checkNotNull(
            directory.getFileAttributeView(BasicFileAttributeView::class.java)
        ).readAttributes()
        val pathAttrs = Files.readAttributes(
            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
        )
        check(descriptor.isDirectory && descriptor.fileKey() != null &&
            pathAttrs.isDirectory && !pathAttrs.isSymbolicLink &&
            pathAttrs.fileKey() == descriptor.fileKey() &&
            absolute.toRealPath() == absolute) {
            "DEV durable record directory identity mismatch"
        }
        return checkNotNull(descriptor.fileKey())
    }

    private val canonicalRoot = root.toAbsolutePath().normalize()
    private val rootKeyAtCreation = requireRootIdentity()

    fun readLatest(
        area: Area,
        prefix: String,
        generationId: StorageGenerationId? = null,
    ): DurableRecord? = readLatestInternal(
        area, prefix, generationId, requireEnvelope = true,
    )

    data class ActiveRecordIdentity(
        val bootstrapKey: Any,
        val directoryKey: Any,
        val fileKey: Any,
        val modified: FileTime,
    )

    data class ObservedActiveRecord(
        val durable: DurableRecord,
        val identity: ActiveRecordIdentity,
    )

    /** Bytes and identity come from the same bounded, descriptor-relative read. */
    fun readActiveRecordWithIdentity(): ObservedActiveRecord? {
        var identity: ActiveRecordIdentity? = null
        val record = readLatestInternal(Area.ACTIVE, "active", null, requireEnvelope = true) {
            identity = it
        } ?: return null
        return ObservedActiveRecord(record, checkNotNull(identity))
    }

    private fun readLatestInternal(
        area: Area,
        prefix: String,
        generationId: StorageGenerationId?,
        requireEnvelope: Boolean,
        activeIdentity: ((ActiveRecordIdentity) -> Unit)? = null,
    ): DurableRecord? {
        check(activeIdentity == null || area == Area.ACTIVE)
        check(requireEnvelope || (area == Area.GENERATION &&
            prefix == ExistingGenerationFormatReader.RECORD_PREFIX)) {
            "B3B1B0 only the immutable generation-format may bypass V5 envelope"
        }
        require(prefix.matches(Regex("[a-z0-9-]{1,96}"))) {
            "B3B0 record prefix must be canonical"
        }
        require((area == Area.GENERATION) == (generationId != null)) {
            "B3B0 generation id must be supplied only for generation records"
        }
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B0 root pathname changed before record read"
        }

        val parentName = if (area == Area.GENERATION) "generations" else "bootstrap"
        val leafName = when (area) {
            Area.ACTIVE -> "active"
            Area.JOURNAL -> "journal"
            Area.INTENTS -> "sql16-wal-intents"
            Area.REPLAY_FENCES -> "replay-fences"
            Area.GENERATION ->
                "generation-" + MaintenancePathIdentity.sha256Hex(
                    checkNotNull(generationId).value
                )
        }
        val absoluteDirectory = canonicalRoot.resolve(parentName).resolve(leafName)

        val answer = Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3B0 requires SecureDirectoryStream; no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val anchored = opened as SecureDirectoryStream<Path>
            val descriptor = checkNotNull(
                anchored.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes()
            check(descriptor.isDirectory && descriptor.fileKey() == rootKeyAtCreation) {
                "B3B0 rooted descriptor identity mismatch"
            }
            anchored.newDirectoryStream(Path.of(parentName), NOFOLLOW_LINKS).use { parent ->
                parent.newDirectoryStream(Path.of(leafName), NOFOLLOW_LINKS).use { records ->
                    if (activeIdentity == null) {
                        readRelative(records, absoluteDirectory, prefix, requireEnvelope)
                    } else {
                        val parentPath = checkNotNull(absoluteDirectory.parent)
                        val parentKey = requireObservedDirectoryIdentity(parent, parentPath)
                        val directoryKey = requireObservedDirectoryIdentity(records, absoluteDirectory)
                        val result = readRelative(records, absoluteDirectory, prefix, requireEnvelope) { attrs ->
                            activeIdentity(ActiveRecordIdentity(
                                parentKey, directoryKey, checkNotNull(attrs.fileKey()), attrs.lastModifiedTime(),
                            ))
                        }
                        check(parentKey == requireObservedDirectoryIdentity(parent, parentPath) &&
                            directoryKey == requireObservedDirectoryIdentity(records, absoluteDirectory)) {
                            "P2 active pointer ancestry changed"
                        }
                        result
                    }
                }
            }
        }
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B0 root pathname changed after record read"
        }
        return answer
    }

    private fun readRelative(
        records: SecureDirectoryStream<Path>,
        absoluteDirectory: Path,
        prefix: String,
        requireEnvelope: Boolean,
        activeAttributes: ((BasicFileAttributes) -> Unit)? = null,
    ): DurableRecord? {
        var greatest = 0L
        var latestName: String? = null
        for (entry in records) {
            val name = entry.fileName.toString()
            if (!name.startsWith(prefix + "-") || !name.endsWith(".bin")) continue
            val digits = name.removePrefix(prefix + "-").removeSuffix(".bin")
            check(digits.length == SEQUENCE_WIDTH && digits.all(Char::isDigit)) {
                "B3B0 malformed sequence filename"
            }
            val sequence = digits.toLongOrNull()
            check(sequence != null && sequence > 0L) {
                "B3B0 sequence must be positive and bounded"
            }
            if (sequence > greatest) {
                greatest = sequence
                latestName = name
            }
        }
        val selected = latestName ?: return null
        val relative = Path.of(selected)
        val absolute = absoluteDirectory.resolve(selected)
        val before = requireRecordIdentity(records, relative, absolute)
        val bytes = records.newByteChannel(
            relative, setOf<OpenOption>(READ, NOFOLLOW_LINKS)
        ).use { channel ->
            val buffer = ByteBuffer.allocate(MAX_RECORD_BYTES + 1)
            while (buffer.hasRemaining()) {
                val count = channel.read(buffer)
                if (count < 0) break
                check(count > 0) { "B3B0 record read made no progress" }
            }
            check(buffer.position() in 1..MAX_RECORD_BYTES) {
                "B3B0 record exceeds durable byte bound"
            }
            buffer.flip()
            ByteArray(buffer.remaining()).also(buffer::get)
        }
        val after = requireRecordIdentity(records, relative, absolute)
        check(before.fileKey() == after.fileKey() &&
            before.size() == after.size() &&
            after.size() == bytes.size.toLong()) {
            "B3B0 record descriptor identity or size changed"
        }
        // Existing V5 envelopes remain mandatory for every prior reader.
        // Only the private generation-format path is original RAW bytes, and
        // readWorkspaceV2MarkerDevOnly immediately validates its exact codec.
        if (requireEnvelope) MaintenanceRecordEnvelope.decode(bytes)
        if (activeAttributes != null) {
            check(before.lastModifiedTime() == after.lastModifiedTime()) {
                "P2 active pointer modification time changed during read"
            }
            activeAttributes(after)
        }
        return DurableRecord(greatest, bytes)
    }

    private fun requireRecordIdentity(
        records: SecureDirectoryStream<Path>,
        relative: Path,
        absolute: Path,
    ): BasicFileAttributes {
        check(requireRootIdentity() == rootKeyAtCreation) {
            "B3B0 root replaced during record read"
        }
        val descriptor = checkNotNull(
            records.getFileAttributeView(
                relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
            )
        ).readAttributes()
        check(descriptor.isRegularFile && !descriptor.isSymbolicLink &&
            descriptor.fileKey() != null &&
            descriptor.size() in 1L..MAX_RECORD_BYTES.toLong()) {
            "B3B0 record must be bounded regular non-symlink file"
        }
        val byPath = Files.readAttributes(
            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
        )
        val nlink = (Files.getAttribute(
            absolute, "unix:nlink", NOFOLLOW_LINKS
        ) as Number).toLong()
        check(byPath.isRegularFile && !byPath.isSymbolicLink &&
            byPath.fileKey() == descriptor.fileKey() && nlink == 1L) {
            "B3B0 record alias, hardlink or descriptor mismatch"
        }
        return descriptor
    }

    private fun requireRootIdentity(): Any {
        val attributes = Files.readAttributes(
            canonicalRoot, BasicFileAttributes::class.java, NOFOLLOW_LINKS
        )
        check(attributes.isDirectory && !attributes.isSymbolicLink &&
            canonicalRoot.toRealPath() == canonicalRoot) {
            "B3B0 canonical existing non-symlink root required"
        }
        return checkNotNull(attributes.fileKey()) {
            "B3B0 requires root fileKey for DEV observation"
        }
    }

    private companion object {
        const val MAX_RECORD_BYTES = 64 * 1024
        const val SEQUENCE_WIDTH = 20
        const val MAX_JOURNAL_FILES = 4096
        val JOURNAL_FILE = Regex("^(journal-[0-9a-f]{64})-([0-9]{20})\\.bin$")

    }
}
