package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * S0B0 DEV only: durable INTENT that documents permission to *attempt* a
 * physical SQL16 WAL-aware read. NEVER a VERIFIED physical admission, pointer
 * switch, active reader, migration, replay fence, or Apply capability.
 *
 * The same canonical J1 ticket and five sealed DB bytes remain pinned. An
 * interrupted observer may resume with only empty metadata sidecars; it must
 * not discard or reinterpret material WAL frames. Callers must later prove
 * actual SQLite semantics in a separately permitted S0B1 unit.
 */
class FileSql16WalIntentLedger private constructor(
    private val root: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val channel: FileChannel,
    private val lease: FileLock,
    private val closedDevHost: () -> Boolean,
    private val afterIntentPublished: () -> Unit,
) : AutoCloseable {
    enum class Status { INTENT_ONLY }
    data class Outcome(val status: Status, val pinnedSql15: ActiveGenerationPointer)

    /**
     * S0B1C2B: non-serializable PRE-pointer observation capability.
     * Only maintenance can construct it and only while the original owner
     * continues holding the same root OS FileLock and material gate.
     */
    class BorrowedOriginalIntentScopeDev internal constructor(
        private val canonicalRoot: Path,
        private val operation: MaintenanceOperationId,
        private val origin: ActiveGenerationPointer,
        private val target: StorageGenerationId,
        private val live: AtomicBoolean,
        private val originalFence: () -> Unit,
    ) {
        fun requireFresh(
            root: Path,
            expectedOperation: MaintenanceOperationId,
            expectedOrigin: ActiveGenerationPointer,
            expectedTarget: StorageGenerationId,
        ) {
            check(live.get()) { "S0B1C2B PRE scope expired" }
            check(root == canonicalRoot && root.toRealPath() == canonicalRoot &&
                expectedOperation == operation && expectedOrigin == origin &&
                expectedTarget == target) {
                "S0B1C2B PRE witness scope identity changed"
            }
            originalFence()
            check(live.get()) { "S0B1C2B PRE scope expired during read" }
        }

        internal fun expire() { live.set(false) }
    }

    private data class Ticket(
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

    private data class Intent(val ticket: Ticket, val ticketSha256: String)

    private val pointer = FileActiveGenerationPointer(root)
    private val layout = FileStorageGenerationLayout(root)
    private val journal = FileBootstrapJournal(root)
    private val recordsDirectory = root.resolve("bootstrap/sql16-wal-intents")
    private val records = DurableRecordDirectory(recordsDirectory)

    /** First attempt is valid ONLY for the unmodified SEALED target. */
    fun prepareIntent(
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stageSql16: StagedStorageGeneration,
    ): Outcome = guarded {
        val prefix = prefix(operation)
        val existing = records.readLatest(prefix)
        val verified = requireBacking(operation, selectedSql15, stageSql16,
            allowEmptySidecars = existing != null)
        if (existing == null) {
            records.publish(prefix, 1L, encode(verified))
            FileChannel.open(recordsDirectory, READ, NOFOLLOW_LINKS).use { it.force(true) }
            afterIntentPublished()
        } else {
            check(existing.sequence == 1L && decode(existing.bytes) == verified) {
                "SQL16 WAL INTENT cannot be replaced or advanced implicitly"
            }
        }
        val durable = checkNotNull(records.readLatest(prefix))
        check(durable.sequence == 1L && decode(durable.bytes) == verified)
        check(requireBacking(operation, selectedSql15, stageSql16, true) == verified)
        Outcome(Status.INTENT_ONLY, selectedSql15)
    }

    /**
     * S0B1A: the ONLY physical inspection window on the canonical SQL16 files.
     * Unlike INTENT preparation this scope borrows an existing pinned receipt.
     * Every boundary rechecks J1, SQL15 full pointer, five main hashes and
     * empty-only WAL metadata under the same root lease and material gate.
     *
     * The callback can only return observed data. This function NEVER creates
     * a VERIFIED receipt, an activation token or a generation switch.
     */
    fun <T> observeCanonicalUnderIntent(
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stageSql16: StagedStorageGeneration,
        observation: (fence: () -> Unit) -> T,
    ): T = guarded {
        val durable = checkNotNull(records.readLatest(prefix(operation))) {
            "SQL16 physical read requires an existing durable INTENT"
        }
        check(durable.sequence == 1L) { "SQL16 physical read refuses another INTENT sequence" }
        val pinned = requireBacking(operation, selectedSql15, stageSql16,
            allowEmptySidecars = true)
        check(decode(durable.bytes) == pinned) { "SQL16 physical read INTENT changed" }
        val fence: () -> Unit = {
            check(requireBacking(operation, selectedSql15, stageSql16,
                allowEmptySidecars = true) == pinned) {
                "SQL16 physical read lost its original sealed identity"
            }
            val latest = checkNotNull(records.readLatest(prefix(operation)))
            check(latest.sequence == 1L && decode(latest.bytes) == pinned) {
                "SQL16 physical read durable INTENT was replaced"
            }
        }
        fence()
        val observed = observation(fence)
        fence()
        observed
    }

    /** Restart/inspection only. Missing INTENT must not be manufactured. */
    fun inspectIntent(
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stageSql16: StagedStorageGeneration,
    ): Outcome? = guarded {
        val durable = records.readLatest(prefix(operation)) ?: return@guarded null
        check(durable.sequence == 1L) { "SQL16 WAL INTENT has unexpected sequence" }
        val verified = requireBacking(operation, selectedSql15, stageSql16,
            allowEmptySidecars = true)
        check(decode(durable.bytes) == verified) {
            "SQL16 WAL INTENT identity changed since its publication"
        }
        Outcome(Status.INTENT_ONLY, selectedSql15)
    }

    private fun requireBacking(
        operation: MaintenanceOperationId,
        selectedSql15: ActiveGenerationPointer,
        stageSql16: StagedStorageGeneration,
        allowEmptySidecars: Boolean,
    ): Intent {
        requireLive()
        check(pointer.read() == selectedSql15 && selectedSql15.sequence > 0L)
        val (ticket, ticketSha256) = readTicket()
        check(ticket.operation == operation && ticket.origin == selectedSql15 &&
            ticket.source == selectedSql15.generationId &&
            ticket.target == stageSql16.descriptor.generationId &&
            ticket.source != ticket.target) { "SQL16 WAL INTENT requires original J1 identity" }
        check(layout.requireStaged(ticket.target) == stageSql16 &&
            stageSql16.directory.toRealPath() == stageSql16.directory &&
            ExistingGenerationFormatReader.requireAndRead(stageSql16) ==
                GenerationStoreFormat.WORKSPACE_V2) {
            "SQL16 WAL INTENT stage identity or format changed"
        }
        val entry = checkNotNull(journal.read(operation))
        check(entry.kind == MaintenanceOperationKind.RESTORE &&
            entry.phase == BootstrapPhase.VALIDATED && !entry.materialWritesAccepted &&
            entry.previousGenerationId == selectedSql15.generationId &&
            entry.targetGenerationId == ticket.target &&
            journal.pending().all { it.operationId == operation }) {
            "SQL16 WAL INTENT requires original VALIDATED-only journal"
        }
        val prior = checkNotNull(journal.read(ticket.priorOperation))
        check(prior.phase == BootstrapPhase.COMPLETED &&
            prior.targetGenerationId == selectedSql15.generationId) {
            "SQL16 WAL INTENT predecessor SQL15 not COMPLETED"
        }
        check(!FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, ticket.target,
        )) { "SQL16 WAL INTENT refuses already selected/replayed SQL16" }

        val source = layout.requireStaged(ticket.source)
        check(fingerprint(source, allowEmptySidecars = true) == ticket.sourceHash) {
            "SQL16 WAL INTENT source fingerprint changed"
        }
        check(fingerprint(stageSql16, allowEmptySidecars) == ticket.targetHash) {
            "SQL16 WAL INTENT canonical target fingerprint changed"
        }
        check(pointer.read() == selectedSql15 && journal.read(operation) == entry &&
            readTicket().second == ticketSha256)
        requireLive()
        return Intent(ticket, ticketSha256)
    }

    private fun readTicket(): Pair<Ticket, String> {
        val file = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        check(file.parent.toRealPath() == file.parent && singleLink(file)) {
            "SQL16 WAL INTENT requires one unaliased J1 ticket"
        }
        val bytes = Files.newInputStream(file, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
        check(bytes.size in 65..4096) { "SQL16 J1 ticket size invalid" }
        val payload = bytes.copyOfRange(0, bytes.size - 32)
        check(MessageDigest.isEqual(sha(payload), bytes.copyOfRange(payload.size, bytes.size))) {
            "SQL16 J1 ticket checksum invalid"
        }
        val ticket = DataInputStream(ByteArrayInputStream(payload)).use { input ->
            check(input.readUTF() == "FARO_SQL16_EVIDENCE2_PREPARED_V1") {
                "SQL16 J1 ticket version invalid"
            }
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
            check(input.available() == 0 && listOf(archiveHash, sourceHash,
                targetHash, priorTicketHash).all { it.matches(Regex("[0-9a-f]{64}")) }) {
                "SQL16 J1 ticket malformed or trailing data"
            }
            Ticket(operation, origin, target, source, archiveHash, sourceHash,
                targetHash, priorTicketHash, priorOperation)
        }
        return ticket to hex(sha(bytes))
    }

    /** Same SHA-256-of-five-SHA-256 construction as certified SQL13/J1. */
    private fun fingerprint(
        stage: StagedStorageGeneration,
        allowEmptySidecars: Boolean,
    ): String {
        val dir = stage.directory
        check(dir.toRealPath() == dir)
        val combined = MessageDigest.getInstance("SHA-256")
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            val file = dir.resolve(name)
            check(singleLink(file)) { "SQL16 WAL INTENT rejects aliased DB" }
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                val sidecar = dir.resolve(name + suffix)
                if (Files.notExists(sidecar, NOFOLLOW_LINKS)) continue
                check(allowEmptySidecars && suffix != "-journal" && singleLink(sidecar) &&
                    (suffix != "-wal" || Files.size(sidecar) <= 32L)) {
                    "SQL16 WAL INTENT rejects unverified or material sidecar"
                }
            }
            val member = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(file, NOFOLLOW_LINKS).use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) member.update(buffer, 0, count)
                }
            }
            combined.update(member.digest())
        }
        return hex(combined.digest())
    }

    private fun encode(intent: Intent): ByteArray = MaintenanceRecordEnvelope.encode(
        ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(1)
                output.writeUTF(intent.ticketSha256)
                val t = intent.ticket
                output.writeUTF(t.operation.value)
                output.writeLong(t.origin.sequence)
                output.writeUTF(t.origin.generationId.value)
                output.writeUTF(t.target.value)
                output.writeUTF(t.source.value)
                output.writeUTF(t.archiveHash)
                output.writeUTF(t.sourceHash)
                output.writeUTF(t.targetHash)
                output.writeUTF(t.priorTicketHash)
                output.writeUTF(t.priorOperation.value)
            }
            buffer.toByteArray()
        }
    )

    private fun decode(bytes: ByteArray): Intent =
        DataInputStream(ByteArrayInputStream(MaintenanceRecordEnvelope.decode(bytes))).use { input ->
            check(input.readInt() == 1)
            val ticketHash = input.readUTF()
            val ticket = Ticket(
                MaintenanceOperationId(input.readUTF()),
                ActiveGenerationPointer(input.readLong(), StorageGenerationId(input.readUTF())),
                StorageGenerationId(input.readUTF()),
                StorageGenerationId(input.readUTF()),
                input.readUTF(), input.readUTF(), input.readUTF(), input.readUTF(),
                MaintenanceOperationId(input.readUTF()),
            )
            check(ticketHash.matches(Regex("[0-9a-f]{64}")) && input.available() == 0)
            Intent(ticket, ticketHash)
        }

    private fun prefix(operation: MaintenanceOperationId): String =
        "intent-" + MaintenancePathIdentity.sha256Hex(operation.value)

    private fun requireLive() = check(channel.isOpen && lease.isValid && closedDevHost()) {
        "SQL16 WAL INTENT requires one exclusive closed DEV host"
    }

    private fun <T> guarded(block: () -> T): T = gate.withQuiescedMaterialWrites {
        requireLive()
        block()
    }

    override fun close() = gate.withQuiescedMaterialWrites { channel.close() }

    companion object {
        fun sha(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
        fun hex(bytes: ByteArray): String =
            bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        fun singleLink(file: Path): Boolean =
            Files.isRegularFile(file, NOFOLLOW_LINKS) &&
                (Files.getAttribute(file, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L


        /**
         * Borrow the *existing* C4J1 root owner; never tryLock again and never
         * close its channel. No durable witness, stage mutation or switch.
         * The callback cannot use its scoped capability after return/crash.
         */
        fun <T> observeCanonicalWithBorrowedRootLeaseDevOnly(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            ownerChannel: FileChannel,
            ownerLease: FileLock,
            closedDevHost: () -> Boolean,
            operation: MaintenanceOperationId,
            selectedSql15: ActiveGenerationPointer,
            stageSql16: StagedStorageGeneration,
            observation: (BorrowedOriginalIntentScopeDev) -> T,
        ): T {
            check(Files.isDirectory(storageRoot, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(storageRoot) && closedDevHost())
            val root = storageRoot.toRealPath()
            val lockFile = root.resolve("finance9-dev-root.lock")
            check(singleLink(lockFile) && ownerChannel.isOpen && ownerLease.isValid &&
                ownerLease.channel() === ownerChannel) {
                "S0B1C2B PRE requires an actual live root owner"
            }
            // Java FileLock is JVM-wide non-reentrant. Require a genuine
            // collision on the canonical root path in THIS process. A lease
            // of an unrelated file must not impersonate the C4J1 root owner.
            val sameJvmRootLockPresent = FileChannel.open(
                lockFile, WRITE, NOFOLLOW_LINKS,
            ).use { probe ->
                try {
                    val unexpected = probe.tryLock()
                    unexpected?.release()
                    false
                } catch (_: OverlappingFileLockException) {
                    true
                }
            }
            check(sameJvmRootLockPresent) {
                "S0B1C2B PRE cannot borrow a lock belonging to another path"
            }
            // Borrowed Ledger is a stack-local view. NEVER call close(): the
            // original C4J1 owner alone releases the FileChannel.
            val borrowed = FileSql16WalIntentLedger(
                root, gate, ownerChannel, ownerLease, closedDevHost, {},
            )
            return borrowed.observeCanonicalUnderIntent(
                operation, selectedSql15, stageSql16,
            ) { originalFence ->
                val alive = AtomicBoolean(true)
                val scope = BorrowedOriginalIntentScopeDev(
                    root, operation, selectedSql15, stageSql16.descriptor.generationId,
                    alive, originalFence,
                )
                try {
                    scope.requireFresh(root, operation, selectedSql15,
                        stageSql16.descriptor.generationId)
                    observation(scope).also {
                        scope.requireFresh(root, operation, selectedSql15,
                            stageSql16.descriptor.generationId)
                    }
                } finally {
                    scope.expire()
                }
            }
        }

        fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
            afterIntentPublished: () -> Unit = {},
        ): FileSql16WalIntentLedger {
            check(Files.isDirectory(storageRoot, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(storageRoot) && closedDevHost()) {
                "SQL16 WAL INTENT requires a real closed DEV root"
            }
            val root = storageRoot.toRealPath()
            val lockFile = root.resolve("finance9-dev-root.lock")
            val channel = FileChannel.open(lockFile, CREATE, WRITE, NOFOLLOW_LINKS)
            try {
                check(singleLink(lockFile)) { "SQL16 WAL INTENT root lock alias" }
                val lease = try {
                    checkNotNull(channel.tryLock()) { "SQL16 WAL INTENT root lease occupied" }
                } catch (occupied: OverlappingFileLockException) {
                    throw IllegalStateException("SQL16 WAL INTENT root lease occupied", occupied)
                }
                return FileSql16WalIntentLedger(
                    root, gate, channel, lease, closedDevHost, afterIntentPublished,
                )
            } catch (failure: Throwable) {
                channel.close()
                throw failure
            }
        }
    }
}
