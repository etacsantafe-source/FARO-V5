package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions

/** Owns only the offline DEV state machine. Never grants material writes or mounts a host. */
internal class Sql16DevBootstrapCutover(
    private val root: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val lease: FileDevRootLease,
    private val authenticateOwner: () -> Unit,
    private val inspect: (FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase) -> Unit,
) {
    enum class Request { START_OR_RESUME, ROLLBACK }
    enum class DurableEdge { SWITCH_PREPARED, SWITCH_POINTER, ROLLBACK_POINTER }
    enum class Outcome { SWITCHED_NO_WRITES, ROLLBACK_VERIFIED_NO_WRITES }
    data class Result(val outcome: Outcome, val selected: ActiveGenerationPointer)

    private data class State(
        val current: PersistedBootstrapJournal,
        val selected: FileSql16DevTypedCoreRecordsReader.ObservedPointer,
        val origin: ActiveGenerationPointer,
        val target: ActiveGenerationPointer,
        val returned: ActiveGenerationPointer,
        val journalPrefix: String,
        val entries: List<BootstrapJournalEntry>,
        val index: Int,
    )

    private val phases = listOf(
        BootstrapPhase.VALIDATED, BootstrapPhase.SWITCH_PREPARED, BootstrapPhase.SWITCHED,
        BootstrapPhase.ROLLBACK_PREPARED, BootstrapPhase.ROLLED_BACK_POST_SWITCH, BootstrapPhase.ROLLBACK_VERIFIED,
    )

    fun execute(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        request: Request,
        afterEdge: (DurableEdge) -> Unit,
    ): Result = gate.withQuiescedMaterialWrites {
        check(image.root == root && lease.root == root)
        val marker = Sql16DevPointerRoot.requireProtected(root)
        fun requireOwner() {
            authenticateOwner()
            lease.requireLive()
            check(Sql16DevPointerRoot.requireProtected(root) == marker)
        }
        requireOwner()
        if (request == Request.ROLLBACK) {
            check(readState(image, operation, ::requireOwner).index >= 2) {
                "SQL16 DEV rollback requires a previously published and verified switch"
            }
        }
        repeat(8) {
            val s = readState(image, operation, ::requireOwner)
            when (s.index) {
                0 -> {
                    inspect(FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.PRE)
                    writeJournal(s, ::requireOwner)
                    afterEdge(DurableEdge.SWITCH_PREPARED)
                }
                1 -> if (s.selected.pointer == s.origin) {
                    requireOwner()
                    check(Sql16DevExactPointerAppend(root, lease, gate).append(s.selected, s.target.generationId) == s.target)
                    afterEdge(DurableEdge.SWITCH_POINTER)
                } else writeJournal(s, ::requireOwner)
                2 -> {
                    inspect(FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.POST)
                    if (request != Request.ROLLBACK) return@withQuiescedMaterialWrites Result(Outcome.SWITCHED_NO_WRITES, s.target)
                    writeJournal(s, ::requireOwner)
                }
                3 -> if (s.selected.pointer == s.target) {
                    requireOwner()
                    check(Sql16DevExactPointerAppend(root, lease, gate).append(s.selected, s.returned.generationId) == s.returned)
                    afterEdge(DurableEdge.ROLLBACK_POINTER)
                } else writeJournal(s, ::requireOwner)
                4 -> writeJournal(s, ::requireOwner)
                5 -> return@withQuiescedMaterialWrites Result(Outcome.ROLLBACK_VERIFIED_NO_WRITES, s.returned)
            }
        }
        error("P2 DEV cutover did not converge")
    }

    private fun readState(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        requireOwner: () -> Unit,
    ): State {
        requireOwner()
        val ticket = checkNotNull(FileSql16DevExistingRecordSnapshotReader(root).readOriginalJ1TicketAndIntentDevOnly(operation))
        val typed = FileSql16DevTypedCoreRecordsReader(root)
        val current = checkNotNull(typed.readJournal(operation))
        check(!current.entry.materialWritesAccepted) { "SQL16 DEV cannot resume or rollback after material writes" }
        val index = phases.indexOf(current.entry.phase)
        check(index >= 0 && current.sequence > index)
        val origin = ticket.origin
        val target = ActiveGenerationPointer(Math.addExact(origin.sequence, 1L), ticket.target)
        val returned = ActiveGenerationPointer(Math.addExact(target.sequence, 1L), origin.generationId)
        val selected = checkNotNull(typed.readPointerWithIdentity())
        val initialSequence = current.sequence - index
        val entries = mutableListOf(BootstrapJournalEntry(
            operation, MaintenanceOperationKind.RESTORE, origin.generationId, target.generationId, BootstrapPhase.VALIDATED,
        ))
        for (phase in phases.drop(1)) entries.add(BootstrapTransitionPolicy.transition(entries.last(), phase))
        check(current.entry == entries[index])
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(operation.value)
        val extra = mutableMapOf<String, ByteArray>()
        for (i in 1..index) {
            val seq = initialSequence + i
            extra["bootstrap/journal/" + filename(prefix, seq)] = BootstrapJournalCodec.encode(seq, entries[i])
        }
        check(when (index) {
            0 -> selected.pointer == origin
            1 -> selected.pointer == origin || selected.pointer == target
            2 -> selected.pointer == target
            3 -> selected.pointer == target || selected.pointer == returned
            else -> selected.pointer == returned
        }) { "P2 phase and full selected pointer disagree" }
        if (selected.pointer != origin) extra["bootstrap/active/" + filename("active", target.sequence)] = ActiveGenerationPointerCodec.encode(target)
        if (selected.pointer == returned) extra["bootstrap/active/" + filename("active", returned.sequence)] = ActiveGenerationPointerCodec.encode(returned)

        Sql16DevBootstrapImage.requireExactAdditions(image, extra)
        check(typed.readPointerWithIdentity() == selected && typed.readJournal(operation) == current)
        requireOwner()
        return State(current, selected, origin, target, returned, prefix, entries, index)
    }

    // One live writer in a new reserved root. The rename is not used on a shared/legacy namespace.
    // Failure before the rename never adopts an incomplete temporary record.
    private fun writeJournal(s: State, requireOwner: () -> Unit) = lease.withBorrowed(root, gate) {
        val next = Math.addExact(s.current.sequence, 1L)
        val bytes = BootstrapJournalCodec.encode(next, s.entries[s.index + 1])
        val dir = root.resolve("bootstrap/journal")
        val output = dir.resolve(filename(s.journalPrefix, next))
        val dirKey = directoryKey(dir)
        requireOwner()
        check(Files.notExists(output, NOFOLLOW_LINKS))
        val temp = Files.createTempFile(dir, ".p2-journal-", ".tmp",
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        val tempKey = fileKey(temp)
        try {
            FileChannel.open(temp, WRITE, NOFOLLOW_LINKS).use { channel ->
                val buffer = ByteBuffer.wrap(bytes)
                while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
                channel.force(true)
            }
            requireOwner()
            check(directoryKey(dir) == dirKey && fileKey(temp) == tempKey && Files.notExists(output, NOFOLLOW_LINKS))
            Files.move(temp, output, ATOMIC_MOVE)
            check(fileKey(output) == tempKey)
            FileChannel.open(dir, READ, NOFOLLOW_LINKS).use { it.force(true) }
            requireOwner()
        } catch (failure: Throwable) {
            runCatching {
                if (directoryKey(dir) == dirKey && Files.exists(temp, NOFOLLOW_LINKS) &&
                    fileKey(temp) == tempKey) Files.delete(temp)
            }.exceptionOrNull()?.let { if (it !== failure) failure.addSuppressed(it) }
            throw failure
        }
    }

    private fun fileKey(path: Path): Any {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isRegularFile && path.toRealPath() == path)
        return checkNotNull(attrs.fileKey())
    }

    private fun directoryKey(dir: Path): Any {
        val attrs = Files.readAttributes(dir, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isDirectory && dir.toRealPath() == dir)
        return checkNotNull(attrs.fileKey())
    }

    private fun filename(prefix: String, seq: Long) = prefix + "-" + seq.toString().padStart(20, '0') + ".bin"
}
