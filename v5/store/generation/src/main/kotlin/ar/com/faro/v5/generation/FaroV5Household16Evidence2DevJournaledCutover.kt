package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.BootstrapTransitionPolicy
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileBootstrapJournal
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileGenerationReplayFence
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind
import ar.com.faro.v5.maintenance.MaterialWriteGateQuiescence
import ar.com.faro.v5.maintenance.Sql16DevLegacyEvidenceBoundary
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest

/**
 * C4J1: bounded DEV authority for a durable SQL16 ticket and journal VALIDATED only.
 *
 * No start, active-generation switch, rollback, SQL16 ACTIVE read host or Apply port exists.
 * C4J2 needs an independent B1-B5/B6/B7 permit before any pointer mutation.
 */
internal class FaroV5Household16Evidence2DevJournaledCutover private constructor(
    private val root: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val rootLease: FileDevRootLease,
    private val closedDevHost: () -> Boolean,
    private val planVerifier: PreparedPlanEnvelopeVerificationPort,
    private val afterTicketPublished: () -> Unit,
    private val afterJournalCreated: () -> Unit,
) : AutoCloseable {
    enum class Status { VALIDATED_ONLY, POST_OBSERVED_DEV_ONLY, NO_TICKET, BLOCKED }
    data class Outcome(val status: Status, val origin: ActiveGenerationPointer?)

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
    ) {
        init {
            require(origin.generationId != target && source == origin.generationId)
            require(listOf(archiveHash, sourceHash, targetHash, priorTicketHash).all {
                it.matches(Regex("[0-9a-f]{64}"))
            })
        }
    }

    private val pointer = FileActiveGenerationPointer(root)
    private val layout = FileStorageGenerationLayout(root)
    private val journal = FileBootstrapJournal(root)
    private val quiescence = MaterialWriteGateQuiescence(gate)
    private val verifier = FaroV5Household16PreCutoverReadback(
        root, quiescence, ::requireLive, planVerifier = planVerifier,
    )

    /**
     * Accept only the same ORIGINAL authenticated V13 envelope pinned during
     * C3B1 replay, a real SQL15 COMPLETED predecessor and SEALED SQL16 stage.
     * A success means the journal is VALIDATED, never an ACTIVE SQL16 generation.
     */
    fun authorize(
        operation: MaintenanceOperationId,
        target: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
        confirmForeground: () -> Boolean,
    ): Outcome = guarded {
        Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(root)
        check(confirmForeground() && pointer.read() == origin &&
            layout.requireStaged(target.descriptor.generationId) == target)
        val frozen = archive.copyOf()
        try {
            val expected = buildTicket(operation, target, origin, frozen, passphrase)
            check(confirmForeground())
            val existing = readTicket(root)
            if (existing == null) {
                check(journal.pending().isEmpty() && journal.read(operation) == null)
                check(confirmForeground() && pointer.read() == origin)
                publishTicket(root, expected)
                afterTicketPublished()
            } else {
                check(existing == expected) { "SQL16 PREPARED ticket identity is immutable" }
            }
            check(readTicket(root) == expected && confirmForeground())
            advanceValidated(expected, target, frozen, passphrase, confirmForeground)
            check(pointer.read() == origin && confirmForeground())
            Outcome(Status.VALIDATED_ONLY, origin)
        } finally {
            frozen.fill(0)
        }
    }

    /** Reopen only an already VALIDATED same-operation ticket with unchanged inputs. */
    fun inspectPrepared(
        operation: MaintenanceOperationId,
        target: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
    ): Outcome = guarded {
        val ticket = readTicket(root) ?: return@guarded Outcome(Status.NO_TICKET, null)
        check(ticket.operation == operation && ticket.origin == origin &&
            ticket.target == target.descriptor.generationId)
        val frozen = archive.copyOf()
        try {
            check(buildTicket(operation, target, origin, frozen, passphrase) == ticket)
            requireBacking(ticket, target, frozen, passphrase)
            val entry = checkNotNull(journal.read(operation))
            check(entry.phase == BootstrapPhase.VALIDATED && !entry.materialWritesAccepted)
            Outcome(Status.VALIDATED_ONLY, origin)
        } finally {
            frozen.fill(0)
        }
    }


    /**
     * S0B1C2B: inspect PRE_POINTER under THIS C4J1 owner's live root lease.
     * A successful return remains VALIDATED_ONLY; it is NOT a persistent
     * admission or an ACTIVE16 permission. The observation scope expires
     * before return and no pointer/journal transition occurs.
     */
    fun inspectBorrowedRootPrePointerDevOnly(
        operation: MaintenanceOperationId,
        target: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
        confirmForeground: () -> Boolean,
        beforeActiveRead: () -> Unit = {},
        afterActiveRead: () -> Unit = {},
    ): Outcome = guarded {
        val frozen = archive.copyOf()
        try {
            check(confirmForeground() && pointer.read() == origin)
            val ticket = checkNotNull(readTicket(root)) {
                "S0B1C2B PRE requires original C4J1 ticket"
            }
            check(ticket.operation == operation && ticket.origin == origin &&
                ticket.target == target.descriptor.generationId)
            // The original SEALED verifier is valid at ticket creation only:
            // after S0B1B physical WAL reads, harmless -shm/-wal metadata can
            // exist. Authenticate the original V13 in memory, then rely on the
            // borrowed ledger + physical receipt for full WAL-aware identity.
            check(ticket.source == origin.generationId &&
                hash(frozen) == ticket.archiveHash &&
                target == layout.requireStaged(target.descriptor.generationId)) {
                "S0B1C2B original envelope or stage differs from J1"
            }
            val authenticatedSource = when (
                val opened = AuthenticatedHousehold13RestoreArchive.openV13Projection(
                    frozen, passphrase,
                )
            ) {
                is FiveStoreAuthenticatedPayload.Opened -> opened.payload.second
                is FiveStoreAuthenticatedPayload.Rejected ->
                    error("S0B1C2B requires authentic original V13 envelope")
            }
            check(authenticatedSource.matchesSource(origin)) {
                "S0B1C2B authenticated source does not match SQL15 full pointer"
            }
            val pending = checkNotNull(journal.read(operation))
            val decision = Sql16PreSwitchPhasePolicyDev.classify(
                pending, operation, origin, target.descriptor.generationId,
                pointer.read(), FileGenerationReplayFence(root).isInstalled(
                    RESTORE, target.descriptor.generationId,
                ),
            )
            check(decision ==
                Sql16PreSwitchPhasePolicyDev.Decision.PRE_POINTER_INSPECTION_REQUIRED &&
                pending.phase == BootstrapPhase.VALIDATED) {
                "S0B1C2B PRE witness requires original VALIDATED journal"
            }
            ar.com.faro.v5.maintenance.FileSql16WalIntentLedger
                .observeCanonicalWithBorrowedRootLeaseDevOnly(
                    root, gate, rootLease, closedDevHost, operation, origin, target,
                ) { scoped ->
                    scoped.requireFresh(root, operation, origin, target.descriptor.generationId)
                    check(confirmForeground())
                    check(FaroV5GenerationStoreGraph.inspectSql16ActiveCompatibleReaderBorrowedDevOnly(
                        root, origin, target, operation, gate, scoped, confirmForeground,
                        beforeActiveRead, afterActiveRead,
                    ) == FaroV5GenerationStoreGraph.Companion.Sql16ActiveCompatibleReadStatus
                        .ACTIVE_COMPATIBLE_READ_DRY_RUN_DEV_ONLY)
                    scoped.requireFresh(root, operation, origin, target.descriptor.generationId)
                    check(confirmForeground() && pointer.read() == origin &&
                        journal.read(operation) == pending)
                }
            // Do not retry the pre-WAL SEALED validator. The inner ledger
            // fenced original ticket, predecessor, INTENT, all five DB hashes,
            // while Graph re-opened the canonical WAL-aware C1 read profile.
            check(readTicket(root) == ticket && hash(frozen) == ticket.archiveHash) {
                "S0B1C2B original ticket or archive changed after observation"
            }
            check(confirmForeground() && pointer.read() == origin &&
                journal.read(operation) == pending)
            Outcome(Status.VALIDATED_ONLY, origin)
        } finally {
            frozen.fill(0)
        }
    }

    /**
     * S0B1C2C: observe a *different*, POST_POINTER SQL16 runtime witness.
     * The real C4J1 root FileLock and material gate remain owned here.
     * No switch/rollback, journal transition, token, write, or Apply capability.
     * Pointer CAS exists only in this unit's isolated JVM test fixture.
     */
    fun inspectBorrowedRootPostPointerDevOnly(
        operation: MaintenanceOperationId,
        target: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
        confirmForeground: () -> Boolean,
        beforeActiveRead: () -> Unit = {},
        afterActiveRead: () -> Unit = {},
    ): Outcome = guarded {
        val frozen = archive.copyOf()
        try {
            requireLive()
            check(confirmForeground())
            val ticket = checkNotNull(readTicket(root)) {
                "S0B1C2C POST requires original C4J1 ticket"
            }
            check(ticket.operation == operation && ticket.origin == origin &&
                ticket.source == origin.generationId &&
                ticket.target == target.descriptor.generationId &&
                hash(frozen) == ticket.archiveHash &&
                target == layout.requireStaged(target.descriptor.generationId)) {
                "S0B1C2C POST ticket, archive or stage mismatch"
            }
            val source = when (
                val opened = AuthenticatedHousehold13RestoreArchive.openV13Projection(
                    frozen, passphrase,
                )
            ) {
                is FiveStoreAuthenticatedPayload.Opened -> opened.payload.second
                is FiveStoreAuthenticatedPayload.Rejected ->
                    error("S0B1C2C POST requires original authenticated V13")
            }
            check(source.matchesSource(origin)) {
                "S0B1C2C POST authenticated source does not match SQL15 origin"
            }
            val selected = checkNotNull(pointer.read())
            val pending = checkNotNull(journal.read(operation))
            check(Sql16PreSwitchPhasePolicyDev.classify(
                pending, operation, origin, target.descriptor.generationId,
                selected, FileGenerationReplayFence(root).isInstalled(
                    RESTORE, target.descriptor.generationId,
                ),
            ) == Sql16PreSwitchPhasePolicyDev.Decision
                .POST_POINTER_RUNTIME_WITNESS_REQUIRED) {
                "S0B1C2C POST requires exact operation, phase and SQL16 full pointer"
            }
            check(journal.pending().all { it.operationId == operation })
            val fence: () -> Unit = {
                requireLive()
                check(confirmForeground() && pointer.read() == selected &&
                    journal.read(operation) == pending &&
                    readTicket(root) == ticket &&
                    target == layout.requireStaged(target.descriptor.generationId) &&
                    journal.pending().all { it.operationId == operation } &&
                    Sql16PreSwitchPhasePolicyDev.classify(
                        journal.read(operation), operation, origin,
                        target.descriptor.generationId, pointer.read(),
                        FileGenerationReplayFence(root).isInstalled(
                            RESTORE, target.descriptor.generationId,
                        ),
                    ) == Sql16PreSwitchPhasePolicyDev.Decision
                        .POST_POINTER_RUNTIME_WITNESS_REQUIRED) {
                    "S0B1C2C POST lost lease, foreground, journal or full pointer"
                }
            }
            fence()
            check(FaroV5GenerationStoreGraph
                .inspectSql16ActiveCompatibleReaderPostPointerBorrowedDevOnly(
                    root, origin, target, operation, gate, fence,
                    beforeActiveRead, afterActiveRead,
                ) == FaroV5GenerationStoreGraph.Companion
                    .Sql16ActiveCompatibleReadStatus
                    .ACTIVE_COMPATIBLE_READ_DRY_RUN_DEV_ONLY)
            fence()
            // Do not publish a persistent POST receipt: this is one
            // bounded observation, not GenerationPreSwitchAdmissionPort.
            Outcome(Status.POST_OBSERVED_DEV_ONLY, origin)
        } finally {
            frozen.fill(0)
        }
    }

    private fun buildTicket(
        operation: MaintenanceOperationId,
        target: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        frozen: ByteArray,
        passphrase: CharArray,
    ): Ticket {
        requireLive()
        check(frozen.isNotEmpty() && pointer.read() == origin &&
            target == layout.requireStaged(target.descriptor.generationId))
        val predecessor = checkNotNull(
            FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor(
                root, origin, operation,
            ),
        ) { "SQL16 requires the real SQL15 COMPLETED predecessor" }
        val evidence = verifier.verifyOnly(operation, target, origin, frozen, passphrase)
        check(evidence.sourceGenerationId == origin.generationId &&
            evidence.stageGenerationId == target.descriptor.generationId &&
            evidence.authenticatedArchiveSha256 == hash(frozen))
        val sourceStage = layout.requireStaged(origin.generationId)
        val sourceHash = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(sourceStage, true)
        val targetHash = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(target, false)
        check(pointer.read() == origin && predecessor.selected == origin)
        return Ticket(operation, origin, target.descriptor.generationId, evidence.sourceGenerationId,
            evidence.authenticatedArchiveSha256, sourceHash, targetHash,
            predecessor.ticketSha256, predecessor.completedOperation)
    }

    private fun requireBacking(
        ticket: Ticket,
        target: StagedStorageGeneration,
        frozen: ByteArray,
        passphrase: CharArray,
    ) {
        requireLive()
        check(pointer.read() == ticket.origin && target == layout.requireStaged(ticket.target) &&
            ticket.source == ticket.origin.generationId &&
            hash(frozen) == ticket.archiveHash && readTicket(root) == ticket)
        check(journal.pending().all { it.operationId == ticket.operation })
        check(!FileGenerationReplayFence(root).isInstalled(RESTORE, ticket.target)) {
            "VALIDATED-only cannot attest a previously ACTIVE SQL16 target"
        }
        val original = checkNotNull(
            FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor(
                root, ticket.origin, ticket.operation,
            ),
        )
        check(original.ticketSha256 == ticket.priorTicketHash &&
            original.completedOperation == ticket.priorOperation)
        val entry = journal.read(ticket.operation)
        if (entry != null) {
            check(entry.kind == RESTORE && entry.previousGenerationId == ticket.source &&
                entry.targetGenerationId == ticket.target && !entry.materialWritesAccepted &&
                entry.phase in setOf(
                    BootstrapPhase.PREPARING, BootstrapPhase.STAGED, BootstrapPhase.VALIDATED,
                ))
        }
        val evidence = verifier.verifyOnly(ticket.operation, target, ticket.origin, frozen, passphrase)
        check(evidence.authenticatedArchiveSha256 == ticket.archiveHash)
        check(FaroV5Household13Evidence2DevJournaledCutover.fingerprint(
            layout.requireStaged(ticket.source), true,
        ) == ticket.sourceHash)
        check(FaroV5Household13Evidence2DevJournaledCutover.fingerprint(target, false) == ticket.targetHash)
        check(pointer.read() == ticket.origin && journal.read(ticket.operation) == entry &&
            readTicket(root) == ticket)
        requireLive()
    }

    private fun advanceValidated(
        ticket: Ticket,
        target: StagedStorageGeneration,
        archive: ByteArray,
        passphrase: CharArray,
        foreground: () -> Boolean,
    ) {
        requireBacking(ticket, target, archive, passphrase)
        var current: BootstrapJournalEntry = journal.read(ticket.operation) ?: run {
            check(foreground() && journal.pending().isEmpty())
            BootstrapJournalEntry(
                ticket.operation, RESTORE, ticket.origin.generationId, ticket.target,
                BootstrapPhase.PREPARING,
            ).also {
                journal.create(it)
                afterJournalCreated()
            }
        }
        for ((from, to) in listOf(
            BootstrapPhase.PREPARING to BootstrapPhase.STAGED,
            BootstrapPhase.STAGED to BootstrapPhase.VALIDATED,
        )) {
            if (current.phase == from) {
                check(foreground())
                requireBacking(ticket, target, archive, passphrase)
                val updated = BootstrapTransitionPolicy.transition(current, to)
                check(journal.compareAndSet(current, updated))
                current = updated
            }
        }
        check(current.phase == BootstrapPhase.VALIDATED && !current.materialWritesAccepted)
        requireBacking(ticket, target, archive, passphrase)
    }

    private fun guarded(block: () -> Outcome): Outcome = try {
        gate.withQuiescedMaterialWrites {
            requireLive()
            try {
                block()
            } catch (failure: Throwable) {
                val terminal = failure.terminalUnverifiedDevClose(rootLease) ?: throw failure
                try {
                    rootLease.quarantineAfterUnverifiedClose(terminal)
                } catch (quarantine: Throwable) {
                    if (quarantine !== terminal) terminal.addSuppressed(quarantine)
                }
                throw terminal
            }
        }
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        Outcome(Status.BLOCKED, null)
    } catch (_: Exception) {
        Outcome(Status.BLOCKED, null)
    }

    private fun requireLive() {
        check(closedDevHost()) { "C4J1 requires a closed DEV host" }
        rootLease.requireLive()
    }

    override fun close() = rootLease.close()

    companion object {
        private val RESTORE = MaintenanceOperationKind.RESTORE
        private const val VERSION = "FARO_SQL16_EVIDENCE2_PREPARED_V1"
        private fun ticketPath(root: Path) = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")

        fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
            planVerifier: PreparedPlanEnvelopeVerificationPort,
            afterTicketPublished: () -> Unit = {},
            afterJournalCreated: () -> Unit = {},
        ): FaroV5Household16Evidence2DevJournaledCutover = gate.withQuiescedMaterialWrites {
            check(closedDevHost()) { "C4J1 requires a closed DEV host" }
            val lease = FileDevRootLease.acquire(storageRoot, gate)
            try {
                FaroV5Household16Evidence2DevJournaledCutover(
                    lease.root, gate, lease, closedDevHost,
                    planVerifier, afterTicketPublished, afterJournalCreated,
                )
            } catch (failure: Throwable) {
                runCatching { lease.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

        private fun singleLink(path: Path): Boolean =
            Files.isRegularFile(path, NOFOLLOW_LINKS) &&
                (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L

        private fun publishTicket(root: Path, ticket: Ticket) {
            val file = ticketPath(root)
            check(file.parent.toRealPath() == file.parent && Files.notExists(file, NOFOLLOW_LINKS))
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { data ->
                data.writeUTF(VERSION)
                data.writeUTF(ticket.operation.value)
                data.writeLong(ticket.origin.sequence)
                data.writeUTF(ticket.origin.generationId.value)
                data.writeUTF(ticket.target.value)
                data.writeUTF(ticket.source.value)
                data.writeUTF(ticket.archiveHash)
                data.writeUTF(ticket.sourceHash)
                data.writeUTF(ticket.targetHash)
                data.writeUTF(ticket.priorTicketHash)
                data.writeUTF(ticket.priorOperation.value)
            }
            val payload = out.toByteArray()
            val tmp = Files.createTempFile(file.parent, ".sql16-ticket-", ".tmp")
            try {
                Files.write(tmp, payload + sha(payload), WRITE, NOFOLLOW_LINKS)
                FileChannel.open(tmp, WRITE, NOFOLLOW_LINKS).use { it.force(true) }
                Files.move(tmp, file, ATOMIC_MOVE)
                FileChannel.open(file.parent, READ, NOFOLLOW_LINKS).use { it.force(true) }
                check(readTicket(root) == ticket)
            } finally {
                Files.deleteIfExists(tmp)
            }
        }

        private fun readTicket(root: Path): Ticket? {
            val file = ticketPath(root)
            if (Files.notExists(file, NOFOLLOW_LINKS)) return null
            check(singleLink(file) && file.parent.toRealPath() == file.parent)
            val bytes = Files.newInputStream(file, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
            check(bytes.size in 65..4096)
            val payload = bytes.copyOfRange(0, bytes.size - 32)
            check(MessageDigest.isEqual(sha(payload), bytes.copyOfRange(payload.size, bytes.size)))
            return DataInputStream(ByteArrayInputStream(payload)).use { input ->
                check(input.readUTF() == VERSION)
                val op = MaintenanceOperationId(input.readUTF())
                val origin = ActiveGenerationPointer(input.readLong(), StorageGenerationId(input.readUTF()))
                Ticket(op, origin, StorageGenerationId(input.readUTF()), StorageGenerationId(input.readUTF()),
                    input.readUTF(), input.readUTF(), input.readUTF(), input.readUTF(),
                    MaintenanceOperationId(input.readUTF())).also { check(input.available() == 0) }
            }
        }

        private fun sha(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
        private fun hash(bytes: ByteArray): String =
            sha(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
