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
    private val noReplace: Sql16DevNoReplacePublisher? = null,
    private val inspect: (FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase) -> Unit,
) {
    enum class Request { START_OR_RESUME, ROLLBACK }
    enum class DurableEdge {
        SWITCH_PREPARED, SWITCH_POINTER, ROLLBACK_POINTER,
        SWITCH_LINK_PENDING, SWITCH_LINK_CREATED, ROLLBACK_LINK_PENDING, ROLLBACK_LINK_CREATED,
        MATERIAL_FENCE_BEFORE_PUBLISH, MATERIAL_FENCE_DURABLE,
    }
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
            val phase = FileSql16DevTypedCoreRecordsReader(root).readJournal(operation)?.entry?.phase
            check(phase in phases.drop(2)) { "Cannot start rollback while switch preparation is unresolved" }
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
                    val append = Sql16DevExactPointerAppend(root, lease, gate, noReplace) {
                        afterEdge(if (it == Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK)
                            DurableEdge.SWITCH_LINK_PENDING else DurableEdge.SWITCH_LINK_CREATED)
                    }
                    check(append.append(s.selected, s.target.generationId) == s.target)
                    afterEdge(DurableEdge.SWITCH_POINTER)
                } else writeJournal(s, ::requireOwner)
                2 -> {
                    inspect(FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.POST)
                    if (request != Request.ROLLBACK) return@withQuiescedMaterialWrites Result(Outcome.SWITCHED_NO_WRITES, s.target)
                    writeJournal(s, ::requireOwner)
                }
                3 -> if (s.selected.pointer == s.target) {
                    requireOwner()
                    val append = Sql16DevExactPointerAppend(root, lease, gate, noReplace) {
                        afterEdge(if (it == Sql16DevExactPointerAppend.FixturePoint.BEFORE_LINK)
                            DurableEdge.ROLLBACK_LINK_PENDING else DurableEdge.ROLLBACK_LINK_CREATED)
                    }
                    check(append.append(s.selected, s.returned.generationId) == s.returned)
                    afterEdge(DurableEdge.ROLLBACK_POINTER)
                } else writeJournal(s, ::requireOwner)
                4 -> writeJournal(s, ::requireOwner)
                5 -> return@withQuiescedMaterialWrites Result(Outcome.ROLLBACK_VERIFIED_NO_WRITES, s.returned)
            }
        }
        error("P2 DEV cutover did not converge")
    }

    /** Reserves the no-rollback boundary only: no SQLite, receipt, host or write grant. */
    fun reserveMaterialFence(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        afterEdge: (DurableEdge) -> Unit,
    ): ActiveGenerationPointer = gate.withQuiescedMaterialWrites {
        check(image.root == root && lease.root == root)
        val marker = Sql16DevPointerRoot.requireProtected(root)
        fun requireOwner() {
            authenticateOwner()
            lease.requireLive()
            check(Sql16DevPointerRoot.requireProtected(root) == marker)
        }
        val selected = readState(image, operation, ::requireOwner, reservation = true)
        check(selected.selected.pointer == expected && selected.target == expected)
        if (!selected.current.entry.materialWritesAccepted) {
            inspect(FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.POST)
            afterEdge(DurableEdge.MATERIAL_FENCE_BEFORE_PUBLISH)
            check(readState(image, operation, ::requireOwner, reservation = true) == selected)
            writeJournal(selected, ::requireOwner,
                BootstrapTransitionPolicy.acceptMaterialWrites(selected.current.entry))
            afterEdge(DurableEdge.MATERIAL_FENCE_DURABLE)
        }
        val reserved = readState(image, operation, ::requireOwner, reservation = true)
        val sequence = if (selected.current.entry.materialWritesAccepted) selected.current.sequence
            else Math.addExact(selected.current.sequence, 1L)
        check(reserved.selected == selected.selected &&
            reserved.current.sequence == sequence && reserved.current.entry.materialWritesAccepted)
        reserved.selected.pointer
    }

    /** Pins a trusted pristine target, or verifies its exactly bounded reopen namespace. */
    fun materialTargetPin(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String?,
    ): String = gate.withQuiescedMaterialWrites {
        check(image.root == root && lease.root == root)
        val marker = Sql16DevPointerRoot.requireProtected(root)
        fun requireOwner() {
            authenticateOwner()
            lease.requireLive()
            check(Sql16DevPointerRoot.requireProtected(root) == marker)
        }
        requireOwner()
        val pin = Sql16DevBootstrapImage.targetPinBytes(image, operation, expected)
        val pinSha = Sql16DevBootstrapImage.pinDigest(pin)
        val pinPath = root.resolve(Sql16DevBootstrapImage.MATERIAL_PIN)
        fun verify(includePin: Boolean): State = readState(
            image, operation, ::requireOwner, reservation = true,
        ) { history ->
            if (expectedPinSha256 != null) {
                Sql16DevBootstrapImage.requirePinnedTargetHistory(
                    image, operation, expected, expectedPinSha256, history, ::requireOwner,
                )
            } else {
                val additions = if (includePin) history + (Sql16DevBootstrapImage.MATERIAL_PIN to pin) else history
                Sql16DevBootstrapImage.requireExactAdditions(image, additions, ::requireOwner)
            }
        }.also {
            check(it.current.entry.materialWritesAccepted && it.selected.pointer == expected && it.target == expected)
        }
        val hasPin = !Files.notExists(pinPath, NOFOLLOW_LINKS)
        val before = verify(hasPin)
        if (!hasPin) {
            check(expectedPinSha256 == null)
            check(Sql16DevBootstrapImage.targetPinBytes(image, operation, expected).contentEquals(pin))
            lease.withBorrowed(root, gate) {
                Sql16DevBootstrapImage.publishTargetPin(image, pin, ::requireOwner)
            }
            check(verify(true) == before)
        }
        check(Sql16DevBootstrapImage.targetPinBytes(image, operation, expected).contentEquals(pin))
        requireOwner()
        pinSha
    }

    private fun readState(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        requireOwner: () -> Unit,
        reservation: Boolean = false,
        verifyHistory: ((Map<String, ByteArray>) -> Unit)? = null,
    ): State {
        check(verifyHistory == null || reservation)
        requireOwner()
        val ticket = checkNotNull(FileSql16DevExistingRecordSnapshotReader(root).readOriginalJ1TicketAndIntentDevOnly(operation))
        val typed = FileSql16DevTypedCoreRecordsReader(root)
        val current = checkNotNull(typed.readJournal(operation))
        val accepted = current.entry.materialWritesAccepted
        check(!accepted || reservation) { "SQL16 DEV cannot resume or rollback after material writes" }
        val index = phases.indexOf(current.entry.phase)
        check(index >= 0 && (!reservation || index == 2))
        val initialSequence = current.sequence - index - if (accepted) 1L else 0L
        check(initialSequence > 0L)
        val origin = ticket.origin
        val target = ActiveGenerationPointer(Math.addExact(origin.sequence, 1L), ticket.target)
        val returned = ActiveGenerationPointer(Math.addExact(target.sequence, 1L), origin.generationId)

        val pending = pointerTemporary()
        val predicted = if (pending != null) {
            check(!reservation && (index == 1 || index == 3)) { "P2 temporary does not belong to a prepared pointer transition" }
            if (index == 1) target else returned
        } else null
        val finalPath = predicted?.let { root.resolve("bootstrap/active").resolve(filename("active", it.sequence)) }
        val linked = finalPath != null && !Files.notExists(finalPath, NOFOLLOW_LINKS)
        val selected = if (linked) null else checkNotNull(typed.readPointerWithIdentity())
        val effectivePointer = if (linked) checkNotNull(predicted) else checkNotNull(selected).pointer
        val entries = mutableListOf(BootstrapJournalEntry(
            operation, MaintenanceOperationKind.RESTORE, origin.generationId, target.generationId, BootstrapPhase.VALIDATED,
        ))
        for (phase in phases.drop(1)) entries.add(BootstrapTransitionPolicy.transition(entries.last(), phase))
        check(current.entry == if (accepted) BootstrapTransitionPolicy.acceptMaterialWrites(entries[index])
            else entries[index])
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(operation.value)
        val extra = mutableMapOf<String, ByteArray>()
        for (i in 1..index) {
            val seq = initialSequence + i
            extra["bootstrap/journal/" + filename(prefix, seq)] = BootstrapJournalCodec.encode(seq, entries[i])
        }
        if (accepted) {
            extra["bootstrap/journal/" + filename(prefix, current.sequence)] =
                BootstrapJournalCodec.encode(current.sequence, current.entry)
        }
        check(when (index) {
            0 -> effectivePointer == origin
            1 -> effectivePointer == origin || effectivePointer == target
            2 -> effectivePointer == target
            3 -> effectivePointer == target || effectivePointer == returned
            else -> effectivePointer == returned
        }) { "P2 phase and full selected pointer disagree" }
        if (effectivePointer != origin) extra["bootstrap/active/" + filename("active", target.sequence)] = ActiveGenerationPointerCodec.encode(target)
        if (effectivePointer == returned) extra["bootstrap/active/" + filename("active", returned.sequence)] = ActiveGenerationPointerCodec.encode(returned)


        if (pending != null) {
            val next = checkNotNull(predicted)
            if (!linked) check(effectivePointer == if (index == 1) origin else target)
            val alias = "bootstrap/active/" + pending.fileName
            val key = fileKey(pending)
            extra[alias] = ActiveGenerationPointerCodec.encode(next)
            if (linked) {
                val finalName = "bootstrap/active/" + filename("active", next.sequence)
                check(key == fileKey(checkNotNull(finalPath)))
                Sql16DevBootstrapImage.requireExactInterruptedLink(image, extra, alias, finalName)
            } else Sql16DevBootstrapImage.requireExactAdditions(image, extra)
            detachVerifiedTemporary(pending, key, requireOwner)
            check(pointerTemporary() == null)
            return readState(image, operation, requireOwner)
        }
        if (verifyHistory == null) Sql16DevBootstrapImage.requireExactAdditions(image, extra)
        else verifyHistory(extra)
        check(typed.readPointerWithIdentity() == selected && typed.readJournal(operation) == current)
        requireOwner()
        return State(current, checkNotNull(selected), origin, target, returned, prefix, entries, index)
    }


    private fun pointerTemporary(): Path? {
        val active = root.resolve("bootstrap/active")
        check(active.toRealPath() == active)
        val names = Files.list(active).use { paths ->
            paths.filter { it.fileName.toString().startsWith(".p2-pointer-") }.limit(2).toList()
        }
        check(names.size <= 1) { "P2 multiple pointer temporaries cannot be reconciled" }
        return names.singleOrNull()?.also {
            check(Regex("[.]p2-pointer-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[.]tmp")
                .matches(it.fileName.toString())) { "P2 unknown pointer temporary" }
        }
    }

    /** Only a proven alias/temporary owned by the DEV append protocol is disposable. */
    private fun detachVerifiedTemporary(path: Path, expectedKey: Any, requireOwner: () -> Unit) {
        val dir = checkNotNull(path.parent)
        val dirKey = directoryKey(dir)
        Files.newDirectoryStream(dir).use { opened ->
            check(opened is java.nio.file.SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST")
            val stream = opened as java.nio.file.SecureDirectoryStream<Path>
            val attr = java.nio.file.attribute.BasicFileAttributeView::class.java
            val relative = path.fileName
            val descriptor = checkNotNull(stream.getFileAttributeView(attr)).readAttributes()
            val candidate = checkNotNull(stream.getFileAttributeView(relative, attr, NOFOLLOW_LINKS)).readAttributes()
            requireOwner()
            check(descriptor.fileKey() == dirKey && directoryKey(dir) == dirKey &&
                candidate.isRegularFile && candidate.fileKey() == expectedKey && fileKey(path) == expectedKey)
            stream.deleteFile(relative)
        }
        FileChannel.open(dir, READ, NOFOLLOW_LINKS).use { it.force(true) }
        requireOwner()
    }

    // One live writer in a new reserved root. The rename is not used on a shared/legacy namespace.
    // Failure before the rename never adopts an incomplete temporary record.
    private fun writeJournal(
        s: State,
        requireOwner: () -> Unit,
        updated: BootstrapJournalEntry = s.entries[s.index + 1],
    ) = lease.withBorrowed(root, gate) {
        val next = Math.addExact(s.current.sequence, 1L)
        val bytes = BootstrapJournalCodec.encode(next, updated)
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
