package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.OpenOption
import java.nio.file.SecureDirectoryStream
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.atomic.AtomicBoolean

/** Each optional source carries its own current-read witness, not the other owner's permissions. */
internal class Sql16DevRadarFinanceQuery(
    val ticket: Sql16DevFinanceProjectionTicket,
    val request: RealityW08ProjectionReadPort.Request,
    val current: () -> Sql16DevFinanceProjectionTicket?,
)

internal class Sql16DevRadarCommerceQuery(
    val need: Sql16DevCommerceReadTicket.Need,
    val product: Sql16DevCommerceReadTicket.Product,
    val currentNeed: () -> Sql16DevCommerceReadTicket.Need?,
    val currentProduct: () -> Sql16DevCommerceReadTicket.Product?,
)

internal data class Sql16DevRadarOwnerBatch(
    val pointer: ActiveGenerationPointer,
    val finance: W08BalanceProjection.Result?,
    val commerce: Sql16DevSelectedCommerceRead?,
)

/**
 * S1B1D2A: dormant DEV-only owner of ONE root FileChannel/FileLock.
 *
 * No pointer/journal/SQL writer, no lease export and no productive host wiring.
 * The internal G2 callback can only observe/revalidate its in-memory epoch.
 *
 * File-key checks here detect stale paths at observation time, NOT races between
 * channel.open and path lookup, nor adversarial non-cooperating processes. A caller-
 * provided closedDevHost predicate is cooperative precondition, NOT authentication.
 * Never treat assertFilesystemLeaseLiveDevOnly as authorization for pointer CAS.
 */
class FileSql16DevRootLeaseOwner private constructor(
    private val canonicalRoot: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val closedDevHost: () -> Boolean,
    private val rootLease: FileDevRootLease,
    private val platformNoReplace: Sql16DevNoReplacePublisher? = null,
) : AutoCloseable {
    private enum class SnapshotWalPolicy(val maxWal: Long, val material: Boolean) {
        LEGACY(32L, false), OFFLINE_MATERIAL(Sql16DevOfflineWalValidation.MAX_WAL_BYTES, true),
    }

    private val closed = AtomicBoolean(false)
    private val compromised = AtomicBoolean(false)
    private var householdSessionOpen = false // guarded by the exclusive gate
    private var householdCloseUnverified = false

    /**
     * Observation only; returning Unit grants NO pointer, journal or storage authority.
     * Once a mismatch is detected the owner remains poisoned even if path is restored.
     */
    fun assertFilesystemLeaseLiveDevOnly(): Unit = gate.withQuiescedMaterialWrites {
        check(!householdSessionOpen) { "Offline maintenance is unavailable during Household custody" }
        check(!closed.get()) { "S1B1D2A root owner already closed" }
        check(!compromised.get()) { "S1B1D2A root owner permanently compromised" }
        try {
            check(closedDevHost()) { "S1B1D2A requires closed DEV host" }
            rootLease.requireLive()
        } catch (failure: Throwable) {
            compromised.set(true)
            throw failure
        }
    }

    /** Only this creator closes the owned channel. Safe to invoke repeatedly. */
    override fun close(): Unit = gate.withQuiescedMaterialWrites {
        check(!householdSessionOpen && !householdCloseUnverified) { "Cannot release the Household root before verified close" }
        if (closed.compareAndSet(false, true)) {
            rootLease.close()
        }
    }


    /**
     * B3B2 Linux/JDK21 DEV ONLY: an inert observation performed with this SAME
     * root owner's live lock and quiescence. The result is NOT a lease, CAS token,
     * PRE/POST authorization, durable atomic snapshot or SQL16 ACTIVE admission.
     * Advisory locks cannot rule out noncooperating writers.
     */
    data class ObservedDevOwnerOperationPhase(
        val operationId: MaintenanceOperationId,
        val origin: ActiveGenerationPointer,
        val targetGenerationId: StorageGenerationId,
        val journalSequence: Long,
        val phase: BootstrapPhase,
        val materialWritesAccepted: Boolean,
        val ticketSha256: String,
    )

    fun observeOriginalOperationPhaseDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevOwnerOperationPhase = gate.withQuiescedMaterialWrites {
        // SingleProcessMaterialWriteGate uses a reentrant write lock. Keep the
        // gate for BOTH reads and the two live-owner checks, never export lock.
        assertFilesystemLeaseLiveDevOnly()
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val pair = checkNotNull(reader.readOriginalJ1TicketAndIntentDevOnly(operationId)) {
            "B3B2 requires the original complete J1/INTENT for this operation"
        }
        val journal = checkNotNull(
            reader.readAllLatestJournalsDevOnly()
                .singleOrNull { it.entry.operationId == operationId }
        ) { "B3B2 requires one existing latest journal for this operation" }
        check(journal.sequence > 0L &&
            journal.entry.kind == MaintenanceOperationKind.RESTORE &&
            journal.entry.previousGenerationId == pair.origin.generationId &&
            journal.entry.targetGenerationId == pair.target) {
            "B3B2 operation, source, kind or target disagree with J1/INTENT"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOwnerOperationPhase(
            operationId = operationId,
            origin = pair.origin,
            targetGenerationId = pair.target,
            journalSequence = journal.sequence,
            phase = journal.entry.phase,
            materialWritesAccepted = journal.entry.materialWritesAccepted,
            ticketSha256 = pair.ticketSha256,
        )
    }


    /**
     * B3C0 Linux/JDK21 DEV: owner-bound observation of ONE original operation,
     * its phase and a full selected active pointer. No PRE/POST classification,
     * replay-fence assertion, switch/rollback authority, CAS or Apply grant.
     * Matching two reads cannot make an atomic snapshot against an external
     * writer that disregards our advisory FileLock.
     */
    data class ObservedDevOwnerPointerPhase(
        val operationPhase: ObservedDevOwnerOperationPhase,
        val selected: ActiveGenerationPointer,
    )

    fun observeOriginalOperationPointerPhaseDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevOwnerPointerPhase = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val reader = FileSql16DevTypedCoreRecordsReader(canonicalRoot)
        val selectedBefore = checkNotNull(reader.readPointerFull()) {
            "B3C0 requires original existing selected full pointer"
        }
        val boundPhase = observeOriginalOperationPhaseDevOnly(operationId)
        val possibleTarget = ActiveGenerationPointer(
            Math.addExact(boundPhase.origin.sequence, 1L),
            boundPhase.targetGenerationId,
        )
        check(selectedBefore == boundPhase.origin || selectedBefore == possibleTarget) {
            "B3C0 selected pointer is neither exact origin nor N+1 target"
        }
        val selectedAfter = checkNotNull(reader.readPointerFull()) {
            "B3C0 selected full pointer vanished during observation"
        }
        check(selectedAfter == selectedBefore) {
            "B3C0 selected pointer changed during owner observation"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOwnerPointerPhase(boundPhase, selectedBefore)
    }


    /**
     * B3C1 Linux/JDK21 DEV: observe the ORIGINAL replay-fence record for this
     * operation's J1+INTENT target under the SAME live Maintenance owner.
     * A missing entry is distinct from a CONFLICTING present record; conflict
     * throws. Neither state is a PRE/POST, switch, CAS, WAL or Apply admission.
     * Double reads do not certify atomicity against non-cooperating writers.
     */
    enum class OriginalDevReplayFenceState { ABSENT, PRESENT_MATCHING }

    data class ObservedDevOwnerPointerPhaseFence(
        val pointerPhase: ObservedDevOwnerPointerPhase,
        val replayFence: OriginalDevReplayFenceState,
    )

    fun observeOriginalOperationPointerPhaseFenceDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevOwnerPointerPhaseFence = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val before = observeOriginalOperationPointerPhaseDevOnly(operationId)
        val target = before.operationPhase.targetGenerationId
        val expected = GenerationReplayFenceRecord(
            MaintenanceOperationKind.RESTORE, target,
        )
        val reader = FileGenerationReplayFenceDevExistingTreeReader(canonicalRoot)
        fun observe(): OriginalDevReplayFenceState {
            val record = reader.readOriginalRecordDevOnly(target)
                ?: return OriginalDevReplayFenceState.ABSENT
            check(record == expected) {
                "B3C1 conflicting original replay-fence kind or generation"
            }
            return OriginalDevReplayFenceState.PRESENT_MATCHING
        }
        val fenceBefore = observe()
        val after = observeOriginalOperationPointerPhaseDevOnly(operationId)
        val fenceAfter = observe()
        check(before == after && fenceBefore == fenceAfter) {
            "B3C1 pointer, operation, journal phase or fence changed during observation"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOwnerPointerPhaseFence(before, fenceBefore)
    }


    /**
     * B3C3A Linux/JDK21 DEV: structurally observe five original SQL16 DB files
     * and their bounded, metadata-only WAL sidecars with this SAME live owner.
     * No SQLite opens, content hash, PRE/POST witness, CAS, Apply or SQL16 ACTIVE.
     * This is NOT atomic against a non-cooperating external filesystem writer.
     */
    data class ObservedDevWalFile(
        val name: String,
        val mainBytes: Long,
        val walBytes: Long?,
        val shmBytes: Long?,
    )

    data class ObservedDevWalFileProfile(
        val operationId: MaintenanceOperationId,
        val targetGenerationId: StorageGenerationId,
        val files: List<ObservedDevWalFile>,
    )

    fun observeOriginalWalFileProfileDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevWalFileProfile = observeOriginalWalFileProfileDevOnly(operationId, SnapshotWalPolicy.LEGACY)

    private fun observeOriginalWalFileProfileDevOnly(
        operationId: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
    ): ObservedDevWalFileProfile = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val before = observeOriginalOperationPointerPhaseFenceDevOnly(operationId)
        val original = before.pointerPhase.operationPhase
        check(original.operationId == operationId &&
            original.phase == BootstrapPhase.VALIDATED &&
            !original.materialWritesAccepted &&
            before.pointerPhase.selected == original.origin &&
            before.replayFence == OriginalDevReplayFenceState.ABSENT) {
            "B3C3A requires original unaccepted VALIDATED SQL15 origin without fence"
        }

        val generationsPath = canonicalRoot.resolve("generations")
        val generationName = "generation-" +
            MaintenancePathIdentity.sha256Hex(original.targetGenerationId.value)
        val targetPath = generationsPath.resolve(generationName)

        fun requireDirectoryBound(
            opened: SecureDirectoryStream<Path>,
            path: Path,
        ) {
            val descriptor = checkNotNull(
                opened.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes()
            val byPath = Files.readAttributes(
                path, BasicFileAttributes::class.java, NOFOLLOW_LINKS
            )
            check(descriptor.isDirectory && descriptor.fileKey() != null &&
                byPath.isDirectory && !byPath.isSymbolicLink &&
                byPath.fileKey() == descriptor.fileKey() &&
                path.toRealPath() == path) {
                "B3C3A generation path changed or escaped anchored descriptor"
            }
        }

        val files = Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3C3A Linux SecureDirectoryStream is required"
            }
            @Suppress("UNCHECKED_CAST")
            val anchored = opened as SecureDirectoryStream<Path>
            requireDirectoryBound(anchored, canonicalRoot)
            anchored.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { generations ->
                requireDirectoryBound(generations, generationsPath)
                generations.newDirectoryStream(
                    Path.of(generationName), NOFOLLOW_LINKS
                ).use { target ->
                    requireDirectoryBound(target, targetPath)
                    fun observedSize(
                        name: String,
                        optional: Boolean,
                        maxBytes: Long,
                    ): Long? {
                        val relative = Path.of(name)
                        val absolute = targetPath.resolve(relative)
                        if (optional && Files.notExists(absolute, NOFOLLOW_LINKS)) return null
                        val descriptor = checkNotNull(target.getFileAttributeView(
                            relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                        )).readAttributes()
                        val byPath = Files.readAttributes(
                            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                        )
                        check(descriptor.isRegularFile && !descriptor.isSymbolicLink &&
                            descriptor.fileKey() != null && byPath.isRegularFile &&
                            !byPath.isSymbolicLink &&
                            descriptor.fileKey() == byPath.fileKey() &&
                            requireSingleLink(absolute) &&
                            descriptor.size() <= maxBytes) {
                            "B3C3A rejects file aliases, unbounded metadata or path drift"
                        }
                        val openedSize = target.newByteChannel(
                            relative, setOf<OpenOption>(
                                java.nio.file.StandardOpenOption.READ, NOFOLLOW_LINKS
                            )
                        ).use { it.size() }
                        check(openedSize == descriptor.size()) {
                            "B3C3A file size changed during anchored inspection"
                        }
                        return openedSize
                    }
                    val profiles = GenerationStoreFiles.WORKSPACE_V2.map { name ->
                        check(Files.notExists(targetPath.resolve(name + "-journal"), NOFOLLOW_LINKS)) {
                            "B3C3A refuses a material rollback journal sidecar"
                        }
                        val main = checkNotNull(observedSize(name, false, Long.MAX_VALUE))
                        check(main > 0L) { "B3C3A requires nonempty original DB file" }
                        val wal = observedSize(name + "-wal", true, policy.maxWal)
                        val shm = observedSize(name + "-shm", true, 1024L * 1024L)
                        ObservedDevWalFile(name, main, wal, shm)
                    }
                    requireDirectoryBound(target, targetPath)
                    profiles
                }
            }
        }
        check(observeOriginalOperationPointerPhaseFenceDevOnly(operationId) == before) {
            "B3C3A operation, pointer or original fence changed after file profile"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevWalFileProfile(operationId, original.targetGenerationId, files)
    }


    /**
     * B3C3B Linux/JDK21 DEV: hash original SQL16 target DB bytes under this same
     * owner, comparing exactly the J1+INTENT authenticated five-member digest.
     * Inert observation only; not SQLite/WAL, source, PRE/POST, CAS or Apply.
     * Advisory locks cannot prevent noncooperating concurrent writers.
     */
    data class ObservedDevOriginalTargetFingerprint(
        val operationId: MaintenanceOperationId,
        val targetGenerationId: StorageGenerationId,
        val sha256: String,
    )

    fun observeOriginalTargetFingerprintDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevOriginalTargetFingerprint = observeOriginalTargetFingerprintDevOnly(operationId, SnapshotWalPolicy.LEGACY)

    private fun observeOriginalTargetFingerprintDevOnly(
        operationId: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
    ): ObservedDevOriginalTargetFingerprint = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val phaseBefore = observeOriginalOperationPointerPhaseFenceDevOnly(operationId)
        val profileBefore = observeOriginalWalFileProfileDevOnly(operationId, policy)
        val ticketReader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val ticketBefore = checkNotNull(
            ticketReader.readOriginalJ1TicketAndIntentDevOnly(operationId)
        ) { "B3C3B original J1 and INTENT required" }
        val phase = phaseBefore.pointerPhase.operationPhase
        check(ticketBefore.operation == operationId &&
            ticketBefore.origin == phase.origin &&
            ticketBefore.target == phase.targetGenerationId &&
            ticketBefore.ticketSha256 == phase.ticketSha256 &&
            ticketBefore.targetHash.matches(Regex("[0-9a-f]{64}")) &&
            profileBefore.operationId == operationId &&
            profileBefore.targetGenerationId == ticketBefore.target) {
            "B3C3B target hash must be bound to original owner operation and ticket"
        }

        val generationsPath = canonicalRoot.resolve("generations")
        val targetName = "generation-" +
            MaintenancePathIdentity.sha256Hex(ticketBefore.target.value)
        val targetPath = generationsPath.resolve(targetName)
        val combined = MessageDigest.getInstance("SHA-256")

        fun checkDirectory(
            descriptor: SecureDirectoryStream<Path>,
            absolute: Path,
        ) {
            val anchored = checkNotNull(
                descriptor.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes()
            val byPath = Files.readAttributes(
                absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
            )
            check(anchored.isDirectory && anchored.fileKey() != null &&
                byPath.isDirectory && !byPath.isSymbolicLink &&
                anchored.fileKey() == byPath.fileKey() &&
                absolute.toRealPath() == absolute) {
                "B3C3B generation path differs from anchored descriptor"
            }
        }

        Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3C3B requires Linux SecureDirectoryStream, no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val root = opened as SecureDirectoryStream<Path>
            checkDirectory(root, canonicalRoot)
            root.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { generations ->
                checkDirectory(generations, generationsPath)
                generations.newDirectoryStream(Path.of(targetName), NOFOLLOW_LINKS).use { target ->
                    checkDirectory(target, targetPath)
                    for (name in GenerationStoreFiles.WORKSPACE_V2) {
                        val item = profileBefore.files.single { it.name == name }
                        val relative = Path.of(name)
                        val absolute = targetPath.resolve(relative)
                        val before = checkNotNull(target.getFileAttributeView(
                            relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
                        )).readAttributes()
                        val byPath = Files.readAttributes(
                            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS,
                        )
                        check(before.isRegularFile && !before.isSymbolicLink &&
                            before.fileKey() != null && byPath.isRegularFile &&
                            !byPath.isSymbolicLink &&
                            before.fileKey() == byPath.fileKey() &&
                            requireSingleLink(absolute) && before.size() == item.mainBytes &&
                            before.size() in 1L..MAX_DEV_FINGERPRINT_DB_BYTES) {
                            "B3C3B original DB identity, bounds or size mismatch"
                        }
                        val member = MessageDigest.getInstance("SHA-256")
                        val count = target.newByteChannel(
                            relative, setOf<OpenOption>(
                                java.nio.file.StandardOpenOption.READ, NOFOLLOW_LINKS
                            )
                        ).use { file ->
                            val buffer = ByteBuffer.allocate(8192)
                            var total = 0L
                            while (true) {
                                buffer.clear()
                                val n = file.read(buffer)
                                if (n < 0) break
                                check(n > 0) { "B3C3B original DB read stalled" }
                                total = Math.addExact(total, n.toLong())
                                check(total <= MAX_DEV_FINGERPRINT_DB_BYTES) {
                                    "B3C3B original DB exceeds bounded DEV reader"
                                }
                                buffer.flip()
                                member.update(buffer)
                            }
                            total
                        }
                        val after = checkNotNull(target.getFileAttributeView(
                            relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                        )).readAttributes()
                        val pathAfter = Files.readAttributes(
                            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                        )
                        check(before.fileKey() == after.fileKey() &&
                            before.size() == after.size() && after.size() == count &&
                            pathAfter.fileKey() == after.fileKey() &&
                            requireSingleLink(absolute)) {
                            "B3C3B original DB replaced or resized during observation"
                        }
                        combined.update(member.digest())
                    }
                    checkDirectory(target, targetPath)
                }
            }
        }
        val calculated = combined.digest().joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        check(calculated == ticketBefore.targetHash) {
            "B3C3B five original target DB SHA256 differs from J1+INTENT"
        }
        check(ticketReader.readOriginalJ1TicketAndIntentDevOnly(operationId) == ticketBefore &&
            observeOriginalOperationPointerPhaseFenceDevOnly(operationId) == phaseBefore &&
            observeOriginalWalFileProfileDevOnly(operationId, policy) == profileBefore) {
            "B3C3B original ticket, phase, fence, pointer or WAL profile changed"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOriginalTargetFingerprint(operationId, ticketBefore.target, calculated)
    }



    /**
     * B3C3C0: only an inert hash observation of existing SQL15 source DB files
     * under this exact cooperative owner, with prior completed journal shape.
     * Not a historical SQL15 ticket/fence witness, SQLite WAL PRE/POST, CAS,
     * Apply or permission to activate SQL16.
     */
    data class ObservedDevOriginalSourceFingerprint(
        val operationId: MaintenanceOperationId,
        val sourceGenerationId: StorageGenerationId,
        val sha256: String,
    )

    fun observeOriginalSourceFingerprintDevOnly(
        operationId: MaintenanceOperationId,
    ): ObservedDevOriginalSourceFingerprint = observeOriginalSourceFingerprintDevOnly(operationId, SnapshotWalPolicy.LEGACY)

    private fun observeOriginalSourceFingerprintDevOnly(
        operationId: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
    ): ObservedDevOriginalSourceFingerprint = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val before = observeOriginalOperationPointerPhaseFenceDevOnly(operationId)
        val operation = before.pointerPhase.operationPhase
        check(operation.phase == BootstrapPhase.VALIDATED &&
            !operation.materialWritesAccepted &&
            before.pointerPhase.selected == operation.origin &&
            before.replayFence == OriginalDevReplayFenceState.ABSENT) {
            "B3C3C0 requires original VALIDATED SQL15 origin under same owner"
        }
        val targetBefore = observeOriginalTargetFingerprintDevOnly(operationId, policy)
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val ticketBefore = checkNotNull(
            reader.readOriginalJ1TicketAndIntentDevOnly(operationId)
        ) { "B3C3C0 original J1 ticket and INTENT missing" }
        val priorOp = checkNotNull(ticketBefore.priorOperation) {
            "B3C3C0 prior SQL15 operation identity required"
        }
        check(ticketBefore.operation == operationId &&
            ticketBefore.origin == operation.origin &&
            ticketBefore.target == targetBefore.targetGenerationId &&
            ticketBefore.ticketSha256 == operation.ticketSha256 &&
            ticketBefore.sourceHash.matches(Regex("[0-9a-f]{64}")) &&
            priorOp != operationId) {
            "B3C3C0 J1 source hash, origin or predecessor invalid"
        }
        val prior = checkNotNull(
            reader.readAllLatestJournalsDevOnly().singleOrNull {
                it.entry.operationId == priorOp
            }
        ) { "B3C3C0 original prior SQL15 journal required" }
        check(prior.sequence > 0L &&
            prior.entry.kind == MaintenanceOperationKind.RESTORE &&
            prior.entry.phase == BootstrapPhase.COMPLETED &&
            prior.entry.materialWritesAccepted &&
            prior.entry.targetGenerationId == operation.origin.generationId &&
            prior.entry.previousGenerationId != operation.origin.generationId) {
            "B3C3C0 prior source journal not RESTORE COMPLETED with accepted writes"
        }

        val generationsPath = canonicalRoot.resolve("generations")
        val sourceName = "generation-" +
            MaintenancePathIdentity.sha256Hex(operation.origin.generationId.value)
        val sourcePath = generationsPath.resolve(sourceName)

        fun requireDirectoryBound(
            descriptor: SecureDirectoryStream<Path>,
            absolute: Path,
        ) {
            val anchored = checkNotNull(
                descriptor.getFileAttributeView(BasicFileAttributeView::class.java)
            ).readAttributes()
            val byPath = Files.readAttributes(
                absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
            )
            check(anchored.isDirectory && anchored.fileKey() != null &&
                byPath.isDirectory && !byPath.isSymbolicLink &&
                anchored.fileKey() == byPath.fileKey() &&
                absolute.toRealPath() == absolute) {
                "B3C3C0 source path differs from anchored descriptor"
            }
        }

        val combined = MessageDigest.getInstance("SHA-256")
        Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) {
                "B3C3C0 requires SecureDirectoryStream, no Path fallback"
            }
            @Suppress("UNCHECKED_CAST")
            val root = opened as SecureDirectoryStream<Path>
            requireDirectoryBound(root, canonicalRoot)
            root.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { gens ->
                requireDirectoryBound(gens, generationsPath)
                gens.newDirectoryStream(Path.of(sourceName), NOFOLLOW_LINKS).use { source ->
                    requireDirectoryBound(source, sourcePath)
                    for (name in GenerationStoreFiles.WORKSPACE_V2) {
                        check(Files.notExists(
                            sourcePath.resolve(name + "-journal"), NOFOLLOW_LINKS
                        )) { "B3C3C0 refuses source rollback journal" }
                        for (suffix in listOf("-wal", "-shm")) {
                            val relative = Path.of(name + suffix)
                            val absolute = sourcePath.resolve(relative)
                            if (Files.notExists(absolute, NOFOLLOW_LINKS)) continue
                            val att = checkNotNull(source.getFileAttributeView(
                                relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                            )).readAttributes()
                            val path = Files.readAttributes(
                                absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                            )
                            val max = if (suffix == "-wal") policy.maxWal else 1024L * 1024L
                            check(att.isRegularFile && !att.isSymbolicLink &&
                                att.fileKey() != null && path.isRegularFile &&
                                !path.isSymbolicLink &&
                                path.fileKey() == att.fileKey() &&
                                requireSingleLink(absolute) &&
                                att.size() in 0L..max) {
                                "B3C3C0 source material sidecar or alias rejected"
                            }
                        }
                        val relative = Path.of(name)
                        val absolute = sourcePath.resolve(relative)
                        val beforeAttr = checkNotNull(source.getFileAttributeView(
                            relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                        )).readAttributes()
                        val byPath = Files.readAttributes(
                            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                        )
                        check(beforeAttr.isRegularFile && !beforeAttr.isSymbolicLink &&
                            beforeAttr.fileKey() != null && byPath.isRegularFile &&
                            !byPath.isSymbolicLink &&
                            beforeAttr.fileKey() == byPath.fileKey() &&
                            requireSingleLink(absolute) &&
                            beforeAttr.size() in 1L..MAX_DEV_FINGERPRINT_DB_BYTES) {
                            "B3C3C0 original source DB identity/size invalid"
                        }
                        val member = MessageDigest.getInstance("SHA-256")
                        val total = source.newByteChannel(
                            relative, setOf<OpenOption>(
                                java.nio.file.StandardOpenOption.READ, NOFOLLOW_LINKS
                            )
                        ).use { file ->
                            val buffer = ByteBuffer.allocate(8192)
                            var count = 0L
                            while (true) {
                                buffer.clear()
                                val n = file.read(buffer)
                                if (n < 0) break
                                check(n > 0) { "B3C3C0 DB source reader stalled" }
                                count = Math.addExact(count, n.toLong())
                                check(count <= MAX_DEV_FINGERPRINT_DB_BYTES) {
                                    "B3C3C0 original SQL15 source DB exceeds DEV bound"
                                }
                                buffer.flip()
                                member.update(buffer)
                            }
                            count
                        }
                        val afterAttr = checkNotNull(source.getFileAttributeView(
                            relative, BasicFileAttributeView::class.java, NOFOLLOW_LINKS
                        )).readAttributes()
                        val afterPath = Files.readAttributes(
                            absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS
                        )
                        check(beforeAttr.fileKey() == afterAttr.fileKey() &&
                            beforeAttr.size() == afterAttr.size() &&
                            afterAttr.size() == total &&
                            afterPath.fileKey() == afterAttr.fileKey() &&
                            requireSingleLink(absolute)) {
                            "B3C3C0 source DB changed in bounded observation"
                        }
                        combined.update(member.digest())
                    }
                    requireDirectoryBound(source, sourcePath)
                }
            }
        }
        val calculated = combined.digest().joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        check(calculated == ticketBefore.sourceHash) {
            "B3C3C0 five SQL15 source DB hashes differ from original J1+INTENT"
        }
        check(reader.readOriginalJ1TicketAndIntentDevOnly(operationId) == ticketBefore &&
            reader.readAllLatestJournalsDevOnly().singleOrNull {
                it.entry.operationId == priorOp
            } == prior &&
            observeOriginalOperationPointerPhaseFenceDevOnly(operationId) == before &&
            observeOriginalTargetFingerprintDevOnly(operationId, policy) == targetBefore) {
            "B3C3C0 prior journal, J1, owner, pointer, fence or target changed"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOriginalSourceFingerprint(
            operationId, operation.origin.generationId, calculated
        )
    }




    /** Inert B3C3C1A observation only; no PRE/POST, SQLite, CAS or Apply. */
    data class ObservedDevOriginalSql15Predecessor(
        val successorOperation: MaintenanceOperationId,
        val completedSql15Operation: MaintenanceOperationId,
        val selectedSql15: ActiveGenerationPointer,
        val originalSql15TicketSha256: String,
        val originalSql15SourceSha256: String,
    )

    fun observeOriginalSql15PredecessorTicketFenceDevOnly(
        successorOperation: MaintenanceOperationId,
    ): ObservedDevOriginalSql15Predecessor = observeOriginalSql15PredecessorTicketFenceDevOnly(successorOperation, SnapshotWalPolicy.LEGACY)

    private fun observeOriginalSql15PredecessorTicketFenceDevOnly(
        successorOperation: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
    ): ObservedDevOriginalSql15Predecessor = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val phaseBefore = observeOriginalOperationPointerPhaseFenceDevOnly(successorOperation)
        val sourceBefore = observeOriginalSourceFingerprintDevOnly(successorOperation, policy)
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val current = checkNotNull(reader.readOriginalJ1TicketAndIntentDevOnly(successorOperation)) {
            "B3C3C1A original J1/INTENT required"
        }
        val previousTicket = checkNotNull(reader.readOriginalSql15TicketDevOnly()) {
            "B3C3C1A original completed SQL15 ticket required"
        }
        val previous = checkNotNull(reader.readAllLatestJournalsDevOnly()
            .singleOrNull { it.entry.operationId == previousTicket.operation }) {
            "B3C3C1A original completed predecessor journal required"
        }
        val requiredFence = GenerationReplayFenceRecord(
            MaintenanceOperationKind.RESTORE, previousTicket.target,
        )
        val fenceReader = FileGenerationReplayFenceDevExistingTreeReader(canonicalRoot)
        check(current.operation == successorOperation &&
            previousTicket.operation == current.priorOperation &&
            previousTicket.ticketSha256 == current.priorTicketHash &&
            previousTicket.selectedSql15 == current.origin &&
            previousTicket.target == sourceBefore.sourceGenerationId &&
            phaseBefore.pointerPhase.selected == previousTicket.selectedSql15 &&
            previous.entry.kind == MaintenanceOperationKind.RESTORE &&
            previous.entry.phase == BootstrapPhase.COMPLETED &&
            previous.entry.materialWritesAccepted &&
            previous.entry.previousGenerationId == previousTicket.origin.generationId &&
            previous.entry.targetGenerationId == previousTicket.target &&
            fenceReader.readOriginalRecordDevOnly(previousTicket.target) == requiredFence) {
            "B3C3C1A predecessor original ticket, journal, pointer or fence mismatch"
        }
        check(reader.readOriginalSql15TicketDevOnly() == previousTicket &&
            reader.readOriginalJ1TicketAndIntentDevOnly(successorOperation) == current &&
            reader.readAllLatestJournalsDevOnly().singleOrNull {
                it.entry.operationId == previousTicket.operation
            } == previous &&
            fenceReader.readOriginalRecordDevOnly(previousTicket.target) == requiredFence &&
            observeOriginalOperationPointerPhaseFenceDevOnly(successorOperation) == phaseBefore &&
            observeOriginalSourceFingerprintDevOnly(successorOperation, policy) == sourceBefore) {
            "B3C3C1A original predecessor or owner changed during observation"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOriginalSql15Predecessor(
            successorOperation, previousTicket.operation, previousTicket.selectedSql15,
            previousTicket.ticketSha256, sourceBefore.sha256,
        )
    }


    /** Inert original SQL14 chain witness: never grants C4J1, PRE/POST, SQL or Apply. */
    data class ObservedDevOriginalSql14Predecessor(
        val successorOperation: MaintenanceOperationId,
        val completedSql15Operation: MaintenanceOperationId,
        val completedSql14Operation: MaintenanceOperationId,
        val selectedSql14: ActiveGenerationPointer,
        val selectedSql15: ActiveGenerationPointer,
        val originalSql14TicketSha256: String,
    )

    fun observeOriginalSql14PredecessorTicketFenceDevOnly(
        successorOperation: MaintenanceOperationId,
    ): ObservedDevOriginalSql14Predecessor = observeOriginalSql14PredecessorTicketFenceDevOnly(successorOperation, SnapshotWalPolicy.LEGACY)

    private fun observeOriginalSql14PredecessorTicketFenceDevOnly(
        successorOperation: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
    ): ObservedDevOriginalSql14Predecessor = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val sql15ProofBefore = observeOriginalSql15PredecessorTicketFenceDevOnly(successorOperation, policy)
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val sql15 = checkNotNull(reader.readOriginalSql15TicketDevOnly()) {
            "B3C3C1B original SQL15 predecessor missing"
        }
        val sql14 = checkNotNull(reader.readOriginalSql14TicketDevOnly()) {
            "B3C3C1B original historical SQL14 ticket missing"
        }
        val journal = checkNotNull(reader.readAllLatestJournalsDevOnly()
            .singleOrNull { it.entry.operationId == sql14.operation }) {
            "B3C3C1B original SQL14 journal missing"
        }
        val requiredFence = GenerationReplayFenceRecord(
            MaintenanceOperationKind.RESTORE, sql14.target,
        )
        val fenceReader = FileGenerationReplayFenceDevExistingTreeReader(canonicalRoot)
        check(sql15.operation == sql15ProofBefore.completedSql15Operation &&
            sql15.selectedSql15 == sql15ProofBefore.selectedSql15 &&
            sql14.operation == sql15.priorOperation &&
            sql14.operation != successorOperation &&
            sql14.operation != sql15.operation &&
            sql14.ticketSha256 == sql15.priorTicketHash &&
            sql14.selectedSql14 == sql15.origin &&
            sql14.target == sql15.source &&
            sql14.origin.generationId != sql14.target && sql14.source != sql14.target &&
            journal.entry.kind == MaintenanceOperationKind.RESTORE &&
            journal.entry.phase == BootstrapPhase.COMPLETED &&
            journal.entry.materialWritesAccepted &&
            journal.entry.previousGenerationId == sql14.origin.generationId &&
            journal.entry.targetGenerationId == sql14.target &&
            fenceReader.readOriginalRecordDevOnly(sql14.target) == requiredFence) {
            "B3C3C1B SQL14 ticket, SQL15 prior hash, journal or replay fence mismatch"
        }
        check(reader.readOriginalSql14TicketDevOnly() == sql14 &&
            reader.readOriginalSql15TicketDevOnly() == sql15 &&
            reader.readAllLatestJournalsDevOnly().singleOrNull {
                it.entry.operationId == sql14.operation
            } == journal &&
            fenceReader.readOriginalRecordDevOnly(sql14.target) == requiredFence &&
            observeOriginalSql15PredecessorTicketFenceDevOnly(successorOperation, policy) ==
                sql15ProofBefore) {
            "B3C3C1B predecessor or owner changed during observation"
        }
        assertFilesystemLeaseLiveDevOnly()
        ObservedDevOriginalSql14Predecessor(
            successorOperation, sql15.operation, sql14.operation,
            sql14.selectedSql14, sql15.selectedSql15, sql14.ticketSha256,
        )
    }

    /**
     * A synchronous DEV observation under the current owner, not exportable lease authority.
     * The stamp is monotonic process-local metadata, never a GitHub or durable storage epoch.
     * No Paths/handles/write gate are returned and no external request accepts a scope.
     */
    internal sealed interface SnapshotEpochDevOnly {
        fun requireCurrentDevOnly(): Long
    }

    private class OfflineStageBudget(timeoutMillis: Long) {
        val deadlineNanos: Long = run {
            require(timeoutMillis in 1L..120_000L) { "G4 offline timeout out of bounds" }
            System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        }

        fun check() {
            if (Thread.currentThread().isInterrupted) throw InterruptedException("G4 offline stage interrupted")
            if (deadlineNanos - System.nanoTime() <= 0L) {
                throw java.util.concurrent.TimeoutException("G4 offline stage deadline expired")
            }
        }
    }

    private val snapshotEpochInUse = AtomicBoolean(false)

    internal fun <T> withAuthenticatedSnapshotEpochDevOnly(
        operation: MaintenanceOperationId,
        observe: (SnapshotEpochDevOnly) -> T,
    ): T = withSnapshotEpoch(operation, SnapshotWalPolicy.LEGACY, null, observe)

    private fun <T> withSnapshotEpoch(
        operation: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
        budget: OfflineStageBudget?,
        observe: (SnapshotEpochDevOnly) -> T,
    ): T {
        budget?.check()
        // Reject another attempt before taking the gate: an observing thread might be
        // waiting for its test/worker to return, and re-entry is not a second epoch.
        check(snapshotEpochInUse.compareAndSet(false, true)) { "G2 snapshot owner already observing" }
        return try {
            val runObservation = {
                budget?.check()
                val evidence = requireSnapshotEvidence(operation, policy, budget)
                budget?.check()
                val live = LiveSnapshotEpoch(operation, policy, evidence, budget)
                try {
                    observe(live).also { live.requireCurrentDevOnly() }
                } finally {
                    live.leave()
                }
            }
            if (budget == null) gate.withQuiescedMaterialWrites(runObservation)
            else gate.withQuiescedMaterialWritesUntil(budget.deadlineNanos, runObservation)
        } finally {
            snapshotEpochInUse.set(false)
        }
    }

    private inner class LiveSnapshotEpoch(
        private val operation: MaintenanceOperationId,
        private val policy: SnapshotWalPolicy,
        private val evidence: SnapshotEvidence,
        private val budget: OfflineStageBudget?,
    ) : SnapshotEpochDevOnly {
        private val observationThread = Thread.currentThread()
        private val capturedAtNanos = System.nanoTime()
        private var live = true
        private var compromisedEpoch = false

        override fun requireCurrentDevOnly(): Long {
            // Check before any call which would acquire the gate.
            check(Thread.currentThread() === observationThread) { "G2 epoch belongs to the observation thread" }
            check(live && !compromisedEpoch) { "G2 epoch has expired or is compromised" }
            try {
                budget?.check()
                check(requireSnapshotEvidence(operation, policy, budget) == evidence) {
                    "G2 authenticated owner snapshot drift"
                }
                budget?.check()
            } catch (failure: Throwable) {
                compromisedEpoch = true
                throw failure
            }
            return capturedAtNanos
        }


        fun stageOffline(
            outsideParent: Path,
            created: (Pair<Path, Any>) -> Unit,
            quarantine: () -> Unit,
        ): OfflineStage = stageOfflineCopy(evidence, policy, outsideParent, created, quarantine, { budget?.check() }, ::requireCurrentDevOnly)


        fun materializeBootstrap(parent: Path): Sql16DevBootstrapImage.Result {
            requireCurrentDevOnly()
            val first = captureBootstrapRecords(evidence)
            requireCurrentDevOnly()
            for (ancestor in generateSequence(parent) { it.parent }) {
                check(pathDirectoryKey(ancestor) !in evidence.files.directoryKeys) {
                    "P2 bootstrap path aliases original storage"
                }
            }
            val root = Sql16DevPointerRoot.allocate(parent)
            val stage = stageOffline(root, {}, {})
            fun verifyControls() {
                val current = captureBootstrapRecords(evidence)
                check(current.keys == first.keys && first.all { (key, bytes) ->
                    current.getValue(key).contentEquals(bytes)
                }) { "P2 original bootstrap records changed under the epoch" }
            }
            verifyControls()
            requireCurrentDevOnly()
            val result = Sql16DevBootstrapImage.install(
                root, stage, evidence.ticket.origin.generationId, evidence.ticket.target, first,
            ) { budget?.check() }
            verifyControls()
            requireCurrentDevOnly()
            return result
        }

        fun leave() { live = false }
    }


    /**
     * Project only the explicitly authenticated operation into a new DEV namespace.
     * A returned seal is a pristine-copy check, never PRE/POST or write authority.
     * Failed/interrupted private roots are not adopted or automatically deleted.
     */
    internal fun materializeAuthenticatedBootstrapDevOnly(
        operation: MaintenanceOperationId,
        outsideParent: Path,
        timeoutMillis: Long = 120_000L,
    ): Sql16DevBootstrapImage.Result {
        val budget = OfflineStageBudget(timeoutMillis)
        val parent = outsideParent.toAbsolutePath().normalize()
        require(outsideParent.toAbsolutePath() == parent && parent.toRealPath() == parent &&
            !parent.startsWith(canonicalRoot)) { "P2 bootstrap output must be outside the original root" }
        return withSnapshotEpoch(operation, SnapshotWalPolicy.OFFLINE_MATERIAL, budget) { epoch ->
            check(epoch is LiveSnapshotEpoch)
            epoch.materializeBootstrap(parent)
        }
    }

    private fun captureBootstrapRecords(e: SnapshotEvidence): Map<String, ByteArray> {
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val typed = FileSql16DevTypedCoreRecordsReader(canonicalRoot)
        val source = e.ticket.origin.generationId
        val target = e.ticket.target
        val operation = e.ticket.operation
        val history = e.historical
        val rawSelected = checkNotNull(reader.readActiveRecordWithIdentity())
        check(rawSelected.identity == e.selectedRecord.identity &&
            rawSelected.durable.sequence == e.selectedRecord.pointer.sequence &&
            ActiveGenerationPointerCodec.decode(rawSelected.durable.bytes) == e.selectedRecord.pointer)
        check(reader.readOriginalJ1TicketAndIntentDevOnly(operation) == e.ticket)
        fun name(prefix: String, sequence: Long) =
            prefix + "-" + sequence.toString().padStart(20, '0') + ".bin"
        fun prefix(type: String, value: String) = "$type-" + MaintenancePathIdentity.sha256Hex(value)
        return buildMap {
            put("bootstrap/active/" + name("active", rawSelected.durable.sequence), rawSelected.durable.bytes)
            val ticketNames = listOf(
                "sql16-evidence2-cutover.ticket" to e.ticket.ticketSha256,
                "sql15-evidence2-cutover.ticket" to checkNotNull(reader.readOriginalSql15TicketDevOnly()).ticketSha256,
                "sql14-evidence2-cutover.ticket" to history.originalSql14TicketSha256,
            )
            for ((file, hash) in ticketNames) {
                val raw = checkNotNull(reader.readOriginalJ1TicketBytesDevOnly(file))
                check(java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)) == hash)
                put("bootstrap/$file", raw)
            }
            val intentName = prefix("intent", operation.value)
            val intent = checkNotNull(reader.readLatest(FileSql16DevExistingRecordSnapshotReader.Area.INTENTS, intentName))
            val parsed = Sql16OriginalTicketIntentCodec.decodeIntent(intent.bytes)
            val j1 = Sql16OriginalTicketIntentCodec.decodeTicket(getValue("bootstrap/sql16-evidence2-cutover.ticket"))
            check(intent.sequence == 1L && parsed == Sql16OriginalIntent(j1.first, j1.second))
            put("bootstrap/sql16-wal-intents/" + name(intentName, 1L), intent.bytes)
            for (id in listOf(operation, history.completedSql15Operation, history.completedSql14Operation)) {
                val journalName = prefix("journal", id.value)
                val record = checkNotNull(reader.readLatest(FileSql16DevExistingRecordSnapshotReader.Area.JOURNAL, journalName))
                val decoded = BootstrapJournalCodec.decode(record.bytes)
                check(decoded == typed.readJournal(id))
                check(if (id == operation) {
                    decoded.sequence == e.phase.pointerPhase.operationPhase.journalSequence &&
                        decoded.entry.phase == BootstrapPhase.VALIDATED && !decoded.entry.materialWritesAccepted
                } else decoded.entry.phase == BootstrapPhase.COMPLETED && decoded.entry.materialWritesAccepted)
                put("bootstrap/journal/" + name(journalName, record.sequence), record.bytes)
            }
            val previousFences = FileGenerationReplayFenceDevExistingTreeReader(canonicalRoot)
            for (id in listOf(source, history.selectedSql14.generationId)) {
                val fenceName = prefix("fence", id.value)
                val record = checkNotNull(reader.readLatest(FileSql16DevExistingRecordSnapshotReader.Area.REPLAY_FENCES, fenceName))
                check(record.sequence == 1L && previousFences.readOriginalRecordDevOnly(id) ==
                    GenerationReplayFenceRecord(MaintenanceOperationKind.RESTORE, id))
                put("bootstrap/replay-fences/" + name(fenceName, 1L), record.bytes)
            }
            check(previousFences.readOriginalRecordDevOnly(target) == null)
            for (id in listOf(source, target)) {
                val d = checkNotNull(typed.readDescriptor(id)) { "P2 bootstrap requires original generation descriptors" }
                val base = "generations/" + Sql16DevBootstrapImage.generationName(id) + "/"
                val raw = checkNotNull(reader.readLatest(FileSql16DevExistingRecordSnapshotReader.Area.GENERATION, "descriptor", id))
                check(raw.sequence == 1L && StorageGenerationDescriptorCodec.decode(raw.bytes) == d)
                put(base + name("descriptor", 1L), raw.bytes)
                put(base + name(ExistingGenerationFormatReader.RECORD_PREFIX, 1L),
                    reader.readBootstrapFormatBytesDevOnly(d))
            }
        }
    }

    internal enum class BootstrapAdmissionPhase { PRE, POST }

    internal interface BootstrapAdmissionDevOnly {
        fun requireFresh(operation: MaintenanceOperationId, origin: ActiveGenerationPointer, target: StorageGenerationId)
    }

    private data class BootstrapAdmissionEvidence(
        val binding: ObservedDevOwnerPointerPhaseFence,
        val selected: FileSql16DevTypedCoreRecordsReader.ObservedPointer,
    )

    /** Scoped observation of verified DEV bytes; no journal, pointer or material-write grant. */
    internal fun <T> withBootstrapAdmissionDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        phase: BootstrapAdmissionPhase,
        observe: (BootstrapAdmissionDevOnly) -> T,
    ): T = gate.withQuiescedMaterialWrites {
        check(image.root == canonicalRoot) { "P2 bootstrap image belongs to another DEV root" }
        val bound = requireBootstrapAdmission(image, operation, phase)
        val thread = Thread.currentThread()
        var live = true
        val claimed = bound.binding.pointerPhase.operationPhase
        val scope = object : BootstrapAdmissionDevOnly {
            override fun requireFresh(
                operation: MaintenanceOperationId, origin: ActiveGenerationPointer, target: StorageGenerationId,
            ) {
                check(Thread.currentThread() === thread) { "P2 admission belongs to its owner thread" }
                check(live) { "P2 admission expired" }
                check(operation == claimed.operationId && origin == claimed.origin && target == claimed.targetGenerationId)
                try {
                    check(requireBootstrapAdmission(image, operation, phase) == bound) { "P2 admission changed" }
                } catch (failure: Throwable) {
                    live = false
                    throw failure
                }
            }
        }
        try {
            observe(scope).also { scope.requireFresh(operation, claimed.origin, claimed.targetGenerationId) }
        } finally {
            live = false
        }
    }

    private fun requireBootstrapAdmission(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        phase: BootstrapAdmissionPhase,
    ): BootstrapAdmissionEvidence {
        assertFilesystemLeaseLiveDevOnly()
        val typed = FileSql16DevTypedCoreRecordsReader(canonicalRoot)
        val selected = checkNotNull(typed.readPointerWithIdentity())
        val binding = observeOriginalOperationPointerPhaseFenceDevOnly(operation)
        val original = binding.pointerPhase.operationPhase
        check(binding.pointerPhase.selected == selected.pointer && !original.materialWritesAccepted &&
            binding.replayFence == OriginalDevReplayFenceState.ABSENT)
        when (phase) {
            BootstrapAdmissionPhase.PRE -> {
                check(original.phase == BootstrapPhase.VALIDATED && selected.pointer == original.origin)
                Sql16DevBootstrapImage.requirePristine(image)
            }
            BootstrapAdmissionPhase.POST -> {
                val next = ActiveGenerationPointer(Math.addExact(original.origin.sequence, 1), original.targetGenerationId)
                check(original.phase == BootstrapPhase.SWITCHED && selected.pointer == next && original.journalSequence > 2L)
                val journal = checkNotNull(typed.readJournal(operation))
                check(journal.sequence == original.journalSequence &&
                    journal.entry.phase == BootstrapPhase.SWITCHED && !journal.entry.materialWritesAccepted)
                val expectedStopped = journal.entry.copy(phase = BootstrapPhase.VALIDATED)
                val prepared = BootstrapTransitionPolicy.transition(expectedStopped, BootstrapPhase.SWITCH_PREPARED)
                check(BootstrapTransitionPolicy.transition(prepared, BootstrapPhase.SWITCHED) == journal.entry)
                val prefix = "bootstrap/journal/journal-" + MaintenancePathIdentity.sha256Hex(operation.value) + "-"
                fun seq(number: Long) = number.toString().padStart(20, '0') + ".bin"
                Sql16DevBootstrapImage.requireExactAdditions(image, mapOf(
                    "bootstrap/active/active-" + seq(next.sequence) to ActiveGenerationPointerCodec.encode(next),
                    prefix + seq(journal.sequence - 1L) to BootstrapJournalCodec.encode(journal.sequence - 1L, prepared),
                    prefix + seq(journal.sequence) to BootstrapJournalCodec.encode(journal.sequence, journal.entry),
                ))
            }
        }
        check(observeOriginalOperationPointerPhaseFenceDevOnly(operation) == binding &&
            typed.readPointerWithIdentity() == selected) { "P2 admission control state changed during inspection" }
        assertFilesystemLeaseLiveDevOnly()
        return BootstrapAdmissionEvidence(binding, selected)
    }

    internal fun executeBootstrapCutoverDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        request: Sql16DevBootstrapCutover.Request = Sql16DevBootstrapCutover.Request.START_OR_RESUME,
        fixtureAfterEdge: (Sql16DevBootstrapCutover.DurableEdge) -> Unit = {},
    ): Sql16DevBootstrapCutover.Result = Sql16DevBootstrapCutover(
        canonicalRoot, gate, rootLease, ::assertFilesystemLeaseLiveDevOnly, platformNoReplace,
    ) { phase -> withBootstrapAdmissionDevOnly(image, operation, phase) { } }
        .execute(image, operation, request, fixtureAfterEdge)

    internal fun reserveBootstrapMaterialFenceDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        fixtureAfterEdge: (Sql16DevBootstrapCutover.DurableEdge) -> Unit = {},
    ): ActiveGenerationPointer = Sql16DevBootstrapCutover(
        canonicalRoot, gate, rootLease, ::assertFilesystemLeaseLiveDevOnly,
    ) { phase -> withBootstrapAdmissionDevOnly(image, operation, phase) { } }
        .reserveMaterialFence(image, operation, expected, fixtureAfterEdge)

    internal fun materialTargetPinDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String? = null,
    ): String = Sql16DevBootstrapCutover(
        canonicalRoot, gate, rootLease, ::assertFilesystemLeaseLiveDevOnly,
    ) { error("Pin cannot start a cutover") }
        .materialTargetPin(image, operation, expected, expectedPinSha256)

    /**
     * Mounts only the selected, externally pinned SQL16 DEV copy for synchronous reads.
     * The closed-host check applies outside the scope; inside it the SAME lease stays borrowed.
     * No production host, business receipt, SQLite write or rollback is authorized here.
     */
    internal fun <T> withPinnedHouseholdSessionDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String,
        foreground: () -> Boolean,
        block: (Sql16DevPinnedHouseholdSession) -> T,
    ): T = withPinnedHouseholdCustody(image, operation, expected, expectedPinSha256, foreground) {
            target, requireFresh, requireAdmission, quarantine ->
        useSql16DevPinnedHouseholdStores(target, gate, requireFresh, requireAdmission, quarantine, block)
    }

    /** Trusted offline composition; the reducer gets a snapshot, never a store handle. */
    fun <T> withPinnedKitchenPlanningReadDevOnly(
        operation: MaintenanceOperationId, expected: ActiveGenerationPointer,
        expectedSealSha256: String, expectedPinSha256: String, currentGrant: () -> Boolean,
        reducer: (ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot) -> T,
    ): T = withPinnedHouseholdSessionDevOnly(
        Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256), operation, expected,
        expectedPinSha256, currentGrant,
    ) { reducer(it.snapshotPlanning()) }

    /** Borrow the existing physical SQL16 read custody without conferring a grant on another owner. */
    internal fun observePinnedSyntheticDeadline(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        source: Sql16DevSyntheticPlanningRows.Source, id: String, current: () -> Boolean,
    ): Sql16DevSyntheticEnrollment.Deadline? =
        if (!current()) null else withPinnedHouseholdCustody(
            Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal), expected.operation, expected.pointer,
            pin, current,
        ) { directory, fresh, admitted, quarantine ->
            Sql16DevSyntheticPlanningRows.capture(directory.resolve(GenerationStoreFiles.REALITY),
                source, id, fresh, admitted, quarantine)
        }.takeIf { current() }

    /** ProductFirst Matter details are a separate explicit read, not a Radar-derived grant. */
    internal fun observePinnedProductMatterDetails(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String, selectors: List<String>,
        current: () -> Boolean,
    ): Sql16DevSyntheticEnrollment.ProductMatterSnapshot? =
        if (!current() || selectors != Sql16DevSyntheticEnrollment.productMatterIds) null
        else withPinnedHouseholdCustody(
            Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal), expected.operation, expected.pointer,
            pin, current,
        ) { directory, fresh, admitted, quarantine ->
            val sealed = Sql16DevSyntheticEnrollment.verifyProductMatterReadOnlyImage(canonicalRoot, expected, directory, admitted)
            Sql16DevSyntheticPlanningRows.captureProductMatterDetails(
                directory.resolve(GenerationStoreFiles.REALITY), checkNotNull(canonicalRoot.parent), sealed,
                selectors, fresh, admitted, quarantine).also {
                check(Sql16DevSyntheticEnrollment.verifyProductMatterReadOnlyImage(canonicalRoot, expected, directory, admitted) == sealed)
            }
        }.takeIf { current() }

    /** Exact Objective observation: physical custody does not grant another owner. */
    internal fun observePinnedProductObjectiveDetails(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String, selector: String,
        current: () -> Boolean,
    ): Sql16DevSyntheticEnrollment.ProductObjectiveSnapshot? =
        if (!current() || selector != Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE) null
        else withPinnedHouseholdCustody(
            Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal), expected.operation, expected.pointer,
            pin, current,
        ) { directory, fresh, admitted, quarantine ->
            val sealed = Sql16DevSyntheticEnrollment.verifyProductObjectiveReadOnlyImage(canonicalRoot, expected, directory, admitted)
            Sql16DevSyntheticPlanningRows.captureProductObjectiveDetails(
                directory.resolve(GenerationStoreFiles.REALITY), checkNotNull(canonicalRoot.parent), sealed,
                selector, fresh, admitted, quarantine).also {
                check(Sql16DevSyntheticEnrollment.verifyProductObjectiveReadOnlyImage(canonicalRoot, expected, directory, admitted) == sealed)
            }
        }.takeIf { current() }

    internal fun observePinnedFinanceRadarDevOnly(
        ticket: Sql16DevFinanceProjectionTicket,
        request: ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort.Request,
        currentFinanceTicket: () -> Sql16DevFinanceProjectionTicket?,
        now: () -> Long = System::currentTimeMillis,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? {
        if (ticket.productWindow != null || request.offsetMonths != 0) return null
        return observePinnedFinanceProjection(ticket, request, currentFinanceTicket, now)
    }

    /** ProductFirst's separate synthetic obligation source, not the existing Finance/Radar root. */
    internal fun observePinnedProductObligationDevOnly(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        allocation: Sql16DevSyntheticEnrollment.ProductObligationAllocation,
        account: Sql16DevSyntheticEnrollment.ProductFinanceAccount,
        window: Sql16DevSyntheticEnrollment.ProductFinanceWindow,
        zone: java.time.ZoneId, asOf: Long, exactId: String?, live: () -> Boolean,
    ): Sql16DevSyntheticEnrollment.ProductObligationObservation? =
        if (!live()) null else withPinnedHouseholdCustody(
            Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal), expected.operation, expected.pointer, pin, live,
        ) { dir, fresh, current, quarantine ->
            val file = dir.resolve(GenerationStoreFiles.REALITY)
            Sql16DevSyntheticEnrollment.verifyObligationReality(canonicalRoot, expected, file, fresh)
            val day = java.time.Instant.ofEpochMilli(asOf).atZone(zone).toLocalDate()
            val period = java.time.YearMonth.from(day).plusMonths(window.offset.toLong())
            val id = if (account.id != allocation.accountId || account.currency != allocation.currency) null else when (period) {
                allocation.anchor -> allocation.currentItem
                allocation.anchor.plusMonths(36L) -> allocation.futureItem
                else -> null
            }
            if (exactId != null && exactId != id) return@withPinnedHouseholdCustody null
            val row = id?.let {
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        householdStage16ReadOnly = true)
                } catch (error: Throwable) {
                    if (error.suppressed.isNotEmpty()) quarantine(error)
                    throw error
                }
                var failure: Throwable? = null
                try {
                    checkNotNull(reality.readExactProductObligationDevOnly(
                        ar.com.faro.v5.owner.finance.api.FinanceAccountId.of(account.id),
                        ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of(account.currency),
                        ar.com.faro.v5.owner.finance.api.FinanceCommitmentId(it), period, day, current,
                    ))
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
            Sql16DevSyntheticEnrollment.verifyObligationReality(canonicalRoot, expected, file, fresh)
            Sql16DevSyntheticEnrollment.ProductObligationObservation(period, row)
        }.takeIf { live() }

    internal fun observePinnedProductFinanceDevOnly(
        ticket: Sql16DevFinanceProjectionTicket,
        request: ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort.Request,
        currentFinanceTicket: () -> Sql16DevFinanceProjectionTicket?,
        now: () -> Long = System::currentTimeMillis,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? {
        val window = ticket.productWindow ?: return null
        if (canonicalRoot.fileName.toString() != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_ROOT ||
            ticket.operation.value != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_OPERATION ||
            ticket.pointer.generationId.value != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION ||
            ticket.pointer.sequence != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_SEQUENCE ||
            request.offsetMonths != window.offset ||
            Sql16DevSyntheticEnrollment.ProductFinanceAccount.entries.none { it.selection() == ticket.selection }
        ) return null
        return observePinnedFinanceProjection(ticket, request, currentFinanceTicket, now)
    }

    internal fun observePinnedProductFinanceInventoryDevOnly(
        ticket: Sql16DevProductFinanceInventoryTicket,
        zone: java.time.ZoneId,
        currentTicket: () -> Sql16DevProductFinanceInventoryTicket?,
        now: () -> Long = System::currentTimeMillis,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceInventory? {
        if (canonicalRoot.fileName.toString() != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_ROOT ||
            ticket.operation.value != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_OPERATION ||
            ticket.pointer.generationId.value != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION ||
            ticket.pointer.sequence != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_SEQUENCE) {
            ticket.reject()
            return null
        }
        fun admitted() = ticket.admitted(currentTicket(), now())
        if (!ticket.begin(currentTicket(), now())) return null
        return try {
            gate.withQuiescedMaterialWrites {
                assertFilesystemLeaseLiveDevOnly()
                if (FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() != ticket.pointer) {
                    ticket.reject()
                    return@withQuiescedMaterialWrites null
                }
                withPinnedHouseholdCustody(
                    Sql16DevBootstrapImage.Result(canonicalRoot, ticket.seal), ticket.operation, ticket.pointer,
                    ticket.pin, ::admitted,
                ) { target, fresh, admission, quarantine ->
                    useSql16DevPinnedProductFinanceInventory(target, gate, fresh, admission, quarantine,
                        ticket, zone, ::admitted)
                }
            }?.takeIf { admitted() && it.generation == ticket.pointer.generationId.value &&
                it.sequence == ticket.pointer.sequence && it.asOfMillis == ticket.asOf }
        } finally { ticket.reject() }
    }

    internal fun observePinnedProductFinanceDashboardDevOnly(
        ticket: Sql16DevProductFinanceDashboardTicket,
        currentTicket: () -> Sql16DevProductFinanceDashboardTicket?,
        now: () -> Long = System::currentTimeMillis,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceDashboard? {
        val profile = Sql16DevSyntheticEnrollment
        if (canonicalRoot.fileName.toString() != profile.PRODUCT_DASHBOARD_ROOT ||
            ticket.operation.value != profile.PRODUCT_DASHBOARD_OPERATION ||
            ticket.pointer.generationId.value != profile.PRODUCT_DASHBOARD_GENERATION ||
            ticket.pointer.sequence != profile.PRODUCT_DASHBOARD_SEQUENCE) {
            ticket.reject()
            return null
        }
        fun admitted() = ticket.admitted(currentTicket(),now())
        if (!ticket.begin(currentTicket(),now())) return null
        return try {
            gate.withQuiescedMaterialWrites {
                assertFilesystemLeaseLiveDevOnly()
                if (FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() != ticket.pointer) {
                    ticket.reject()
                    return@withQuiescedMaterialWrites null
                }
                withPinnedHouseholdCustody(Sql16DevBootstrapImage.Result(canonicalRoot,ticket.seal),
                    ticket.operation,ticket.pointer,ticket.pin,::admitted) { target,fresh,admission,quarantine ->
                    useSql16DevPinnedProductFinanceDashboard(target,gate,fresh,admission,quarantine,ticket,::admitted)
                }
            }?.takeIf { admitted() && it.currency == ticket.currency && it.zone == ticket.zone &&
                it.stamp.generation == ticket.pointer.generationId.value && it.stamp.sequence == ticket.pointer.sequence &&
                it.stamp.asOfMillis == ticket.asOf && it.projection.stamp == it.stamp && it.activity.stamp == it.stamp }
        } finally { ticket.reject() }
    }

    private fun observePinnedFinanceProjection(
        ticket: Sql16DevFinanceProjectionTicket,
        request: ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort.Request,
        currentFinanceTicket: () -> Sql16DevFinanceProjectionTicket?,
        now: () -> Long,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? {
        if (request.selection != ticket.selection || request.asOfMillis < ticket.issuedAtMs ||
            (ticket.productWindow != null && request.asOfMillis != ticket.issuedAtMs)
        ) return null
        fun admitted(): Boolean {
            val observed = now()
            val current = ticket.admitted(currentFinanceTicket(), observed)
            return current && request.asOfMillis <= observed
        }
        if (!admitted()) return null
        return gate.withQuiescedMaterialWrites {
            assertFilesystemLeaseLiveDevOnly()
            // Select by durable current pointer before resolving any path from this ticket.
            if (FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() != ticket.pointer) {
                ticket.admitted(null, now())
                return@withQuiescedMaterialWrites null
            }
            withPinnedHouseholdCustody(
                Sql16DevBootstrapImage.Result(canonicalRoot, ticket.seal), ticket.operation, ticket.pointer,
                ticket.pin, ::admitted,
            ) { target, requireFresh, requireAdmission, quarantine ->
                useSql16DevPinnedFinanceProjection(
                    target, gate, requireFresh, requireAdmission, quarantine, ticket, request, ::admitted,
                )
            }
        }?.takeIf { admitted() }
    }

    /** Two independently bound owners, using only the already-selected SQL16 and Evidence2 files. */
    internal fun observePinnedSelectedCommerceDevOnly(
        need: Sql16DevCommerceReadTicket.Need,
        product: Sql16DevCommerceReadTicket.Product,
        currentNeed: () -> Sql16DevCommerceReadTicket.Need?,
        currentProduct: () -> Sql16DevCommerceReadTicket.Product?,
        now: () -> Long = System::currentTimeMillis,
    ): Sql16DevSelectedCommerceRead? =
        observePinnedCommerceInternalDevOnly(need, product, currentNeed, currentProduct, now, null)

    private fun observePinnedCommerceInternalDevOnly(
        need: Sql16DevCommerceReadTicket.Need,
        product: Sql16DevCommerceReadTicket.Product,
        currentNeed: () -> Sql16DevCommerceReadTicket.Need?,
        currentProduct: () -> Sql16DevCommerceReadTicket.Product?,
        now: () -> Long,
        comparisonAsOf: Long?,
    ): Sql16DevSelectedCommerceRead? {
        val ctx = need.context
        if (ctx !== product.context) return null
        fun householdCurrent() = need.admitted(currentNeed(), now())
        fun evidenceCurrent() = product.admitted(currentProduct(), now())
        fun admitted(): Boolean {
            val first = householdCurrent()
            val second = evidenceCurrent()
            return first && second
        }
        if (!admitted()) return null
        return gate.withQuiescedMaterialWrites {
            assertFilesystemLeaseLiveDevOnly()
            if (FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() != ctx.pointer) {
                need.admitted(null, now())
                product.admitted(null, now())
                return@withQuiescedMaterialWrites null
            }
            withPinnedHouseholdCustody(
                Sql16DevBootstrapImage.Result(canonicalRoot, ctx.seal), ctx.operation, ctx.pointer, ctx.pin, ::admitted,
            ) { target, requireFresh, requireAdmission, quarantine ->
                useSql16DevPinnedSelectedCommerce(
                    target, gate, requireFresh, requireAdmission, quarantine, need, product,
                    ::householdCurrent, ::evidenceCurrent, comparisonAsOf,
                )
            }
        }?.takeIf { admitted() }
    }

    /** A bounded selected basket in a single authenticated root, under one quiescence window. */
    internal fun observePinnedProductCommerceDevOnly(
        queries: List<Sql16DevRadarCommerceQuery>, asOf: Long,
        now: () -> Long = System::currentTimeMillis,
    ): List<Sql16DevSelectedCommerceRead>? = gate.withQuiescedMaterialWrites {
        if (queries.size !in 1..2 || queries.map { it.need.id }.distinct().size != queries.size ||
            queries.map { it.product.key }.distinct().size != queries.size) return@withQuiescedMaterialWrites null
        val context = queries.first().need.context
        fun admitted() = queries.all {
            it.need.context === context && it.product.context === context &&
                it.need.admitted(it.currentNeed(), now()) && it.product.admitted(it.currentProduct(), now())
        }
        if (!admitted()) return@withQuiescedMaterialWrites null
        val result = queries.map {
            observePinnedCommerceInternalDevOnly(it.need, it.product, it.currentNeed, it.currentProduct, now, asOf)
                ?: return@withQuiescedMaterialWrites null
        }
        assertFilesystemLeaseLiveDevOnly()
        if (FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() != context.pointer ||
            result.map { it.householdRevision }.distinct().size != 1 ||
            result.map { it.evidence.sourceWatermark }.distinct().size != 1 ||
            result.any { it.pointer != context.pointer || it.comparison == null } || !admitted())
            return@withQuiescedMaterialWrites null
        result
    }

    /**
     * Composes independent observations under the selected DEV root. A missing scope never
     * authorizes a substitute read. Custody failures still fail the whole call; this is not a
     * cross-file SQLite transaction or a grant to display data without revalidation.
     */
    internal fun observePinnedRadarOwnerBatchDevOnly(
        expected: ActiveGenerationPointer,
        finance: Sql16DevRadarFinanceQuery?,
        commerce: Sql16DevRadarCommerceQuery?,
        now: () -> Long = System::currentTimeMillis,
    ): Sql16DevRadarOwnerBatch? = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        val reader = FileSql16DevTypedCoreRecordsReader(canonicalRoot)
        if (reader.readPointerFull() != expected) return@withQuiescedMaterialWrites null
        val f = finance?.takeIf { it.ticket.pointer == expected }
        val c = commerce?.takeIf {
            it.need.context === it.product.context && it.need.context.pointer == expected
        }
        val wallet = f?.let { observePinnedFinanceRadarDevOnly(it.ticket, it.request, it.current, now) }
        val observed = c?.let {
            observePinnedSelectedCommerceDevOnly(it.need, it.product, it.currentNeed, it.currentProduct, now)
        }
        val currentWallet = wallet?.takeIf { result ->
            val source = checkNotNull(f)
            val stamp = result.stamp
            source.ticket.admitted(source.current(), now()) && stamp != null && stamp.generation == expected.generationId.value &&
                stamp.sequence == expected.sequence
        }
        val currentCommerce = observed?.takeIf { result ->
            val source = checkNotNull(c)
            val first = source.need.admitted(source.currentNeed(), now())
            val second = source.product.admitted(source.currentProduct(), now())
            first && second && result.pointer == expected
        }
        assertFilesystemLeaseLiveDevOnly()
        if (reader.readPointerFull() != expected) return@withQuiescedMaterialWrites null
        // Recheck again if a later owner's predicate revoked the Finance ticket.
        val finalWallet = currentWallet?.takeIf { checkNotNull(f).let { it.ticket.admitted(it.current(), now()) } }
        val finalCommerce = currentCommerce?.takeIf {
            checkNotNull(c).let { source ->
                val first = source.need.admitted(source.currentNeed(), now())
                val second = source.product.admitted(source.currentProduct(), now())
                first && second
            }
        }
        assertFilesystemLeaseLiveDevOnly()
        if (reader.readPointerFull() != expected) return@withQuiescedMaterialWrites null
        Sql16DevRadarOwnerBatch(expected, finalWallet, finalCommerce)
    }

    fun hasSelectedKitchenPlanningPointerDevOnly(expected: ActiveGenerationPointer): Boolean =
        gate.withQuiescedMaterialWrites {
            assertFilesystemLeaseLiveDevOnly()
            FileSql16DevTypedCoreRecordsReader(canonicalRoot).readPointerFull() == expected
        }

    fun bindKitchenPreparationDevOnly(
        operation: MaintenanceOperationId, expected: ActiveGenerationPointer,
        expectedSealSha256: String, expectedPinSha256: String, admission: Sql16DevKitchenPrepAdmission,
    ): Sql16DevKitchenPreparationOperator {
        assertFilesystemLeaseLiveDevOnly()
        check(admission.isCurrent())
        return Sql16DevKitchenPreparationOperator(this, Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, admission)
    }

    fun bindPreparedFoodDevOnly(
        operation: MaintenanceOperationId, expected: ActiveGenerationPointer,
        expectedSealSha256: String, expectedPinSha256: String, admission: Sql16DevPreparedFoodAdmission,
    ): Sql16DevPreparedFoodOperator {
        assertFilesystemLeaseLiveDevOnly()
        check(admission.isCurrent())
        return Sql16DevPreparedFoodOperator(this, Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, admission)
    }

    fun bindRecipeMenuOperatorDevOnly(
        operation: MaintenanceOperationId, expected: ActiveGenerationPointer,
        expectedSealSha256: String, expectedPinSha256: String, admission: Sql16DevRecipeMenuAdmission,
    ): Sql16DevRecipeMenuOperator {
        assertFilesystemLeaseLiveDevOnly()
        check(admission.isCurrent())
        return Sql16DevRecipeMenuOperator(this, Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, admission)
    }

    /** Public ProductFirst facade: no arbitrary host, database, or grant is returned. */
    fun productSmartCompraActionDevOnly(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String, grant: Sql16DevSmartCompraGrant,
        gesture: Sql16DevSmartCompraGesture,
        context: ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext? = null,
    ): Sql16DevSmartCompraResult {
        if ((gesture == Sql16DevSmartCompraGesture.RECOVER) != grant.receiptOnly)
            return Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.DENIED)
        return withPinnedSmartCompraDevOnly(expected, pin, grant) { host ->
            when (gesture) {
                Sql16DevSmartCompraGesture.SUBMIT -> host.submit()?.let {
                    Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.REVIEW, it)
                } ?: Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.DENIED)
                Sql16DevSmartCompraGesture.APPROVE -> context?.let(host::approve)?.let {
                    Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.APPROVED, it)
                } ?: Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.DENIED)
                Sql16DevSmartCompraGesture.APPLY, Sql16DevSmartCompraGesture.RECOVER -> {
                    val outcome = if (gesture == Sql16DevSmartCompraGesture.RECOVER) host.recover()
                        else context?.let(host::apply)
                    when (outcome) {
                        is ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.Committed ->
                            Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.COMMITTED, outcome.review, outcome.receipt)
                        ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult.RecoveryRequired ->
                            Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.UNKNOWN)
                        else -> Sql16DevSmartCompraResult(Sql16DevSmartCompraStatus.DENIED)
                    }
                }
            }
        }
    }

    /** Compare locator receipts already proven by receipt-only recovery to canonical Workspace.
     * Missing, stale, truncated, or uncertain journal cannot enable a fresh write.
     */
    fun productSmartCompraBlockedDevOnly(expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        provenCommitted: Set<String>, live: () -> Boolean): Boolean {
        Sql16DevSyntheticEnrollment.requireProductSmartCompraIdentity(canonicalRoot, expected)
        Sql16DevSyntheticEnrollment.verify(canonicalRoot, this, expected, pin)
        check(provenCommitted.size <= 32 && live())
        return withPinnedHouseholdCustody(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, live) { target, requireFresh, _, quarantine ->
            val workspace = ar.com.faro.v5.workspace.ConversationWorkspaceStore.openSql16SmartCompraDevExisting(
                target.resolve(GenerationStoreFiles.WORKSPACE).toString(),
                ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier, gate, requireFresh)
            var primary: Throwable? = null
            try {
                requireFresh()
                smartCompraHasBlockingReview(workspace, provenCommitted = provenCommitted).also { requireFresh() }
            } catch (failure: Throwable) { primary = failure; throw failure }
            finally { closePinnedHouseholdStoresDevOnly(listOf(workspace), primary, quarantine) }
        }
    }

    internal fun <T> withPinnedSmartCompraDevOnly(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        grant: Sql16DevSmartCompraGrant,
        afterCommit: () -> Unit = {},
        block: (Sql16DevSmartCompraHost) -> T,
    ): T {
        Sql16DevSyntheticEnrollment.requireProductSmartCompraIdentity(canonicalRoot, expected)
        check(grant.isCurrent())
        Sql16DevSyntheticEnrollment.verify(canonicalRoot, this, expected, pin)
        val image = Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal)
        return withPinnedHouseholdCustody(image, expected.operation, expected.pointer, pin, grant::isCurrent) {
                target, requireFresh, _, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.pointer.generationId.value, expected.pointer.sequence, pin, requireFresh,
            )
            useSql16DevSmartCompraHost(target, gate, physical, grant, requireFresh, quarantine, afterCommit, block)
        }
    }

    internal fun <T> withPinnedRecipeSaveDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String,
        actor: Sql16DevRecipeActor,
        afterRealityCommitFixture: () -> Unit = {},
        block: (Sql16DevRecipeSaveHost) -> T,
    ): T = withPinnedHouseholdCustody(image, operation, expected, expectedPinSha256,
        { actor.currentEpoch() == actor.epoch && actor.foreground() },
    ) { target, requireFresh, _, quarantine ->
        useSql16DevRecipeSaveHost(target, expected, gate, actor, requireFresh, quarantine,
            afterRealityCommitFixture, block)
    }

    fun <T> withPinnedObjectiveCreateDevOnly(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevObjectiveCreateGrant,
        block: (Sql16DevObjectiveCreateHost) -> T,
    ): T = withPinnedObjectiveCreateFixture(expectedSealSha256, operation, expected, expectedPinSha256, grant, {}, block)

    /** In-module fault injection for maintenance tests. The packaged Android entry point has no hook. */
    internal fun <T> withPinnedObjectiveCreateFixture(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevObjectiveCreateGrant,
        afterCommitBeforeAcknowledgement: () -> Unit,
        block: (Sql16DevObjectiveCreateHost) -> T,
    ): T {
        check(canonicalRoot.fileName.toString() == "faro-p2-sql16-w10-synthetic-review-v1" &&
            operation.value == "w10-review-original" && expected.generationId.value == "w10-review-sql16")
        return withPinnedHouseholdCustody(Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, grant::live) {
            target, requireFresh, _, quarantine ->
            useSql16DevObjectiveCreateHost(target, canonicalRoot, operation, expected, expectedPinSha256,
                gate, grant, requireFresh, quarantine, afterCommitBeforeAcknowledgement, block)
        }
    }

    fun <T> withPinnedMatterCreateDevOnly(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevMatterCreateGrant,
        block: (Sql16DevMatterCreateHost) -> T,
    ): T = withPinnedMatterCreateFixture(expectedSealSha256, operation, expected, expectedPinSha256, grant, {}, block)

    /** In-module fault injection for maintenance tests. The packaged Android entry point has no hook. */
    internal fun <T> withPinnedMatterCreateFixture(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevMatterCreateGrant,
        afterCommitBeforeAcknowledgement: () -> Unit,
        block: (Sql16DevMatterCreateHost) -> T,
    ): T {
        check(canonicalRoot.fileName.toString() == "faro-p2-sql16-w10-synthetic-review-v1" &&
            operation.value == "w10-review-original" && expected.generationId.value == "w10-review-sql16")
        return withPinnedHouseholdCustody(Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, grant::live) {
            target, requireFresh, _, quarantine ->
            useSql16DevMatterCreateHost(target, canonicalRoot, operation, expected, expectedPinSha256,
                gate, grant, requireFresh, quarantine, afterCommitBeforeAcknowledgement, block)
        }
    }

    fun <T> withPinnedFinanceBudgetDevOnly(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevFinanceBudgetGrant,
        block: (Sql16DevFinanceBudgetHost) -> T,
    ): T = withPinnedFinanceBudgetFixture(expectedSealSha256, operation, expected, expectedPinSha256, grant, {}, block)

    /** In-module fault injection for maintenance tests. The packaged Android entry point has no hook. */
    internal fun <T> withPinnedFinanceBudgetFixture(
        expectedSealSha256: String, operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer, expectedPinSha256: String, grant: Sql16DevFinanceBudgetGrant,
        afterCommitBeforeAcknowledgement: () -> Unit,
        block: (Sql16DevFinanceBudgetHost) -> T,
    ): T {
        check(canonicalRoot.fileName.toString() == "faro-p2-sql16-w10-synthetic-review-v1" &&
            operation.value == "w10-review-original" && expected.generationId.value == "w10-review-sql16")
        return withPinnedHouseholdCustody(Sql16DevBootstrapImage.Result(canonicalRoot, expectedSealSha256),
            operation, expected, expectedPinSha256, grant::live) {
            target, requireFresh, _, quarantine ->
            useSql16DevFinanceBudgetHost(target, canonicalRoot, operation, expected, expectedPinSha256,
                gate, grant, requireFresh, quarantine, afterCommitBeforeAcknowledgement, block)
        }
    }

    /**
     * ProductFirst's distinct synthetic root. Workspace is supplied by the held
     * launcher session, never opened from the Finance bundle.
     */
    fun productExactFinanceBudget(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        workspace: ar.com.faro.v5.workspace.ConversationWorkspaceStore, workspaceIdentity: String,
        action: Sql16DevProductFinanceBudgetHost.Gesture, previous: Sql16DevProductFinanceBudgetHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceBudgetHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceBudgetHost.Proof) -> Unit,
        live: () -> Boolean, fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
    ): Sql16DevProductFinanceBudgetHost.Display? =
        productExactFinanceBudgetFixture(expected, pin, workspace, workspaceIdentity, action, previous,
            readWitness, recordWitness, live, fence) {}

    internal fun productExactFinanceBudgetFixture(
        expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        workspace: ar.com.faro.v5.workspace.ConversationWorkspaceStore, workspaceIdentity: String,
        action: Sql16DevProductFinanceBudgetHost.Gesture, previous: Sql16DevProductFinanceBudgetHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceBudgetHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceBudgetHost.Proof) -> Unit,
        live: () -> Boolean, fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
    ): Sql16DevProductFinanceBudgetHost.Display? = gate.withQuiescedMaterialWrites {
        val image = Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal)
        val file = canonicalRoot.resolve("generations")
            .resolve(Sql16DevBootstrapImage.generationName(expected.pointer.generationId))
            .resolve(GenerationStoreFiles.REALITY)
        fun fileIdentity(): String {
            val info = java.nio.file.Files.readAttributes(file, "unix:dev,ino,nlink", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            check(java.nio.file.Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS) &&
                (info["nlink"] as Number).toLong() == 1L)
            return "${info["dev"]}:${info["ino"]}"
        }
        assertFilesystemLeaseLiveDevOnly()
        val identity = fileIdentity()
        val proof = readWitness(identity)
        Sql16DevSyntheticEnrollment.verifyProductFinanceWriteTree(
            canonicalRoot, this, expected, pin, live, pristineReality = proof == null)
        withPinnedHouseholdCustody(image, expected.operation, expected.pointer, pin, live) {
                _, requireFresh, requireAdmission, quarantine ->
            fun current() {
                requireAdmission()
                check(fileIdentity() == identity)
            }
            current()
            val apply = action == Sql16DevProductFinanceBudgetHost.Gesture.APPLY && proof == null
            var scope: Pair<String, String>? = null
            fun operation(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductFinanceBudgetHost.execute(workspace, workspaceIdentity, reality,
                    pin, action, previous, proof, ::current, fence,
                    { review, owner -> scope = review to owner }, afterCommit)
            if (!apply && proof == null) operation(null)
            else {
                val policy = if (!apply) ar.com.faro.v5.store.reality.Sql16DevFinanceBudgetAdmission(
                    false, { current(); true }, quarantine)
                else ar.com.faro.v5.store.reality.Sql16DevFinanceBudgetAdmission(
                    true, { current(); true }, quarantine,
                    productFence = ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                        requireFresh()
                        fence.commitWhileCurrent(commit)
                    },
                    productWitness = { receipt, digest ->
                        requireFresh()
                        val (review, owner) = checkNotNull(scope)
                        recordWitness(identity, Sql16DevProductFinanceBudgetHost.Proof(
                            review, owner, receipt.transactionId.value, receipt.planFingerprint.value,
                            receipt.receiptId.value, digest))
                    },
                )
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(),
                        planningStage8 = true, materialWriteGate = gate,
                        householdActive16DevReadOnly = { current(); true }, financeBudgetSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    operation(reality).also { current() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Not mounted by an app. The trusted fixture supplies expected bytes from provisioning, never discovery. */
    internal fun productExactFinanceAccountFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductFinanceAccountHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceAccountHost.Grant,
        action: Sql16DevProductFinanceAccountHost.Gesture,
        previous: Sql16DevProductFinanceAccountHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceAccountHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceAccountHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit = {},
    ): Sql16DevProductFinanceAccountHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-p004d1a-"))
        runExactProductAccount(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactFinanceAccountAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductFinanceAccountHost.Gesture,
        previous: Sql16DevProductFinanceAccountHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceAccountHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceAccountHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
    ): Sql16DevProductFinanceAccountHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productAccountSeedDigests(canonicalRoot, expected)
        val command = ar.com.faro.v5.owner.finance.api.FinanceAccountCreate(
            ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("p004d1a-android-account-ars"),
            ar.com.faro.v5.owner.finance.api.FinanceAccountDisplayName.of("Cuenta ficticia DEV"),
            ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS"),
            ar.com.faro.v5.owner.finance.api.FinanceAccountNature.CASH,
        )
        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductFinanceAccountHost.Grant("p004d1b-android-installation", 1L, command, 0L, live)
        return runExactProductAccount(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true)
    }

    private fun runExactProductAccount(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceAccountHost.Grant,
        action: Sql16DevProductFinanceAccountHost.Gesture,
        previous: Sql16DevProductFinanceAccountHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceAccountHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceAccountHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
    ): Sql16DevProductFinanceAccountHost.Display? {
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.p004d1a.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            if (proof == null) pristine(GenerationStoreFiles.REALITY)
            current()
            val apply = proof == null && action == Sql16DevProductFinanceAccountHost.Gesture.APPLY
            if (apply && previous?.state != ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductFinanceAccountHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android)
            if (!apply && proof == null) run(null)
            else {
                val policy = ar.com.faro.v5.store.reality.Sql16DevFinanceAccountCreateAdmission(
                    physical, gate, expected.generationId.value, expected.sequence,
                    Sql16DevProductFinanceAccountHost.contract, grant.command, grant.expectedRevision,
                    ::current, quarantine, if (!apply) null else
                        ar.com.faro.v5.store.reality.Sql16DevFinanceAccountCreateAdmission.oneCommit(
                            ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                                if (android) {
                                    current(); companions()
                                    fence.commitWhileCurrent(commit)
                                } else fence.commitWhileCurrent { current(); companions(); commit() }
                            },
                        ) { receipt, digest ->
                            current()
                            val (review, site) = checkNotNull(scope)
                            recordWitness(custody, Sql16DevProductFinanceAccountHost.Proof(review, site,
                                receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest))
                        },
                )
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        financeAccountSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Not mounted by an app. The trusted fixture supplies expected bytes from provisioning, never discovery. */
    internal fun productExactFinanceExpenseFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductFinanceExpenseHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceExpenseHost.Grant,
        action: Sql16DevProductFinanceExpenseHost.Gesture,
        previous: Sql16DevProductFinanceExpenseHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceExpenseHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceExpenseHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit = {},
    ): Sql16DevProductFinanceExpenseHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-p004d2-"))
        runExactProductExpense(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactFinanceExpenseAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductFinanceExpenseHost.Gesture,
        previous: Sql16DevProductFinanceExpenseHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceExpenseHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceExpenseHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
    ): Sql16DevProductFinanceExpenseHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productExpenseSeedDigests(canonicalRoot, expected)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission.exactCommand()
        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductFinanceExpenseHost.Grant("p004d2-android-installation", 1L, command,
            ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission.SEED_REVISION, live)
        return runExactProductExpense(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true)
    }

    private fun runExactProductExpense(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceExpenseHost.Grant,
        action: Sql16DevProductFinanceExpenseHost.Gesture,
        previous: Sql16DevProductFinanceExpenseHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceExpenseHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceExpenseHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
    ): Sql16DevProductFinanceExpenseHost.Display? {
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.p004d2.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            if (proof == null) pristine(GenerationStoreFiles.REALITY)
            current()
            val apply = proof == null && action == Sql16DevProductFinanceExpenseHost.Gesture.APPLY
            if (apply && previous?.state != ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductFinanceExpenseHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android)
            if (!apply && proof == null) run(null)
            else {
                val policy = ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission(
                    physical, gate, expected.generationId.value, expected.sequence,
                    Sql16DevProductFinanceExpenseHost.contract, grant.command, grant.expectedRevision,
                    ::current, quarantine, if (!apply) null else
                        ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission.oneCommit(
                            ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                                if (android) {
                                    current(); companions()
                                    fence.commitWhileCurrent(commit)
                                } else fence.commitWhileCurrent { current(); companions(); commit() }
                            },
                        ) { receipt, digest ->
                            current()
                            val (review, site) = checkNotNull(scope)
                            recordWitness(custody, Sql16DevProductFinanceExpenseHost.Proof(review, site,
                                receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest))
                        },
                )
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        financeExpenseSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Not mounted by an app. The trusted fixture supplies expected bytes from provisioning, never discovery. */
    internal fun productExactObjectiveCreateFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductObjectiveCreateHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductObjectiveCreateHost.Grant,
        action: Sql16DevProductObjectiveCreateHost.Gesture,
        previous: Sql16DevProductObjectiveCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductObjectiveCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductObjectiveCreateHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        mutation: Sql16DevProductObjectiveCreateHost.MutationRequest? = null,
        readMutations: (String, Sql16DevProductObjectiveCreateHost.Proof?) -> List<Sql16DevProductObjectiveCreateHost.Proof> = { _, _ -> emptyList() },
        recordMutation: (String, Sql16DevProductObjectiveCreateHost.Proof, List<Sql16DevProductObjectiveCreateHost.Proof>, Sql16DevProductObjectiveCreateHost.Proof) -> Unit = { _, _, _, _ -> error("No mutation custody") },
        afterCommit: () -> Unit = {},
    ): Sql16DevProductObjectiveCreateHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-objetivos-m4b1-"))
        runExactProductObjectiveCreate(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false, mutation, readMutations, recordMutation)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactObjectiveCreateAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductObjectiveCreateHost.Gesture,
        form: ar.com.faro.v5.owner.objectives.api.ObjectiveReviewedEdit?,
        previous: Sql16DevProductObjectiveCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductObjectiveCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductObjectiveCreateHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        mutation: Sql16DevProductObjectiveCreateHost.MutationRequest? = null,
        readMutations: (String, Sql16DevProductObjectiveCreateHost.Proof?) -> List<Sql16DevProductObjectiveCreateHost.Proof> = { _, _ -> emptyList() },
        recordMutation: (String, Sql16DevProductObjectiveCreateHost.Proof, List<Sql16DevProductObjectiveCreateHost.Proof>, Sql16DevProductObjectiveCreateHost.Proof) -> Unit = { _, _, _, _ -> error("No mutation custody") },
    ): Sql16DevProductObjectiveCreateHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productObjectiveWriteSeedDigests(canonicalRoot, expected)

        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductObjectiveCreateHost.Grant("objetivos-m4b1-android-installation", 1L, form, 0L, live)
        return runExactProductObjectiveCreate(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true, mutation, readMutations, recordMutation)
    }

    private fun runExactProductObjectiveCreate(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductObjectiveCreateHost.Grant,
        action: Sql16DevProductObjectiveCreateHost.Gesture,
        previous: Sql16DevProductObjectiveCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductObjectiveCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductObjectiveCreateHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
        mutation: Sql16DevProductObjectiveCreateHost.MutationRequest?,
        readMutations: (String, Sql16DevProductObjectiveCreateHost.Proof?) -> List<Sql16DevProductObjectiveCreateHost.Proof>,
        recordMutation: (String, Sql16DevProductObjectiveCreateHost.Proof, List<Sql16DevProductObjectiveCreateHost.Proof>, Sql16DevProductObjectiveCreateHost.Proof) -> Unit,
    ): Sql16DevProductObjectiveCreateHost.Display? {
        check(operation.value == Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_OPERATION &&
            expected.generationId.value == Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_GENERATION &&
            expected.sequence == Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_SEQUENCE)
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.objetivos-m4b1.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            val chain = readMutations(custody, proof).toList()
            if (proof == null) {
                check(chain.isEmpty())
                pristine(GenerationStoreFiles.REALITY)
            }
            check(chain.size <= 63)
            current()
            val apply = action == Sql16DevProductObjectiveCreateHost.Gesture.APPLY &&
                previous != null && previous.state == ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED &&
                (if (proof == null) previous.proofIntent.expectedRevision == 0L
                else previous.proofIntent.expectedRevision > 0L &&
                    previous.proofIntent.expectedRevision == chain.size + 1L)
            if (action == Sql16DevProductObjectiveCreateHost.Gesture.APPLY && !apply)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductObjectiveCreateHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android, mutation, chain)
            if (!apply && proof == null) run(null)
            else {
                val commitFence = ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                    current(); fence.commitWhileCurrent(commit)
                }
                val save: (ar.com.faro.v5.kernel.contracts.ExecutionReceipt, String) -> Unit = { receipt, digest ->
                    current()
                    val (review, site) = checkNotNull(scope)
                    val next = Sql16DevProductObjectiveCreateHost.Proof(review, site,
                        receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest)
                    if (proof == null) recordWitness(custody, next)
                    else recordMutation(custody, proof, chain, next)
                }
                val policy = if (apply && proof != null)
                    ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.productMutation(
                        physical, gate, expected.generationId.value, expected.sequence, checkNotNull(previous).proofIntent,
                        checkNotNull(checkNotNull(previous).before), ::current, quarantine, commitFence, save)
                else ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.productCreate(
                    physical, gate, expected.generationId.value, expected.sequence,
                    if (apply) checkNotNull(previous).intent else null, ::current, quarantine,
                    if (apply) commitFence else null, if (apply) save else null)
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        objectiveCreateSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Independent Matter create scope. */
    internal fun productExactMatterCreateFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductMatterCreateHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductMatterCreateHost.Grant,
        action: Sql16DevProductMatterCreateHost.Gesture,
        previous: Sql16DevProductMatterCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductMatterCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductMatterCreateHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        mutation: Sql16DevProductMatterCreateHost.MutationRequest? = null,
        readMutations: (String, Sql16DevProductMatterCreateHost.Proof?) -> List<Sql16DevProductMatterCreateHost.Proof> = { _, _ -> emptyList() },
        recordMutation: (String, Sql16DevProductMatterCreateHost.Proof, List<Sql16DevProductMatterCreateHost.Proof>, Sql16DevProductMatterCreateHost.Proof) -> Unit = { _, _, _, _ -> error("No mutation custody") },
        afterCommit: () -> Unit = {},
    ): Sql16DevProductMatterCreateHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-asuntos-m4b1-"))
        runExactProductMatterCreate(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false, mutation, readMutations, recordMutation)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactMatterCreateAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductMatterCreateHost.Gesture,
        form: ar.com.faro.v5.owner.matters.api.MatterReviewForm?,
        previous: Sql16DevProductMatterCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductMatterCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductMatterCreateHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        mutation: Sql16DevProductMatterCreateHost.MutationRequest? = null,
        readMutations: (String, Sql16DevProductMatterCreateHost.Proof?) -> List<Sql16DevProductMatterCreateHost.Proof> = { _, _ -> emptyList() },
        recordMutation: (String, Sql16DevProductMatterCreateHost.Proof, List<Sql16DevProductMatterCreateHost.Proof>, Sql16DevProductMatterCreateHost.Proof) -> Unit = { _, _, _, _ -> error("No mutation custody") },
    ): Sql16DevProductMatterCreateHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productMatterWriteSeedDigests(canonicalRoot, expected)

        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductMatterCreateHost.Grant("asuntos-m4b1-android-installation", 1L, form, 0L, live)
        return runExactProductMatterCreate(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true, mutation, readMutations, recordMutation)
    }

    private fun runExactProductMatterCreate(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductMatterCreateHost.Grant,
        action: Sql16DevProductMatterCreateHost.Gesture,
        previous: Sql16DevProductMatterCreateHost.Display?,
        readWitness: (String) -> Sql16DevProductMatterCreateHost.Proof?,
        recordWitness: (String, Sql16DevProductMatterCreateHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
        mutation: Sql16DevProductMatterCreateHost.MutationRequest?,
        readMutations: (String, Sql16DevProductMatterCreateHost.Proof?) -> List<Sql16DevProductMatterCreateHost.Proof>,
        recordMutation: (String, Sql16DevProductMatterCreateHost.Proof, List<Sql16DevProductMatterCreateHost.Proof>, Sql16DevProductMatterCreateHost.Proof) -> Unit,
    ): Sql16DevProductMatterCreateHost.Display? {
        check(operation.value == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_OPERATION &&
            expected.generationId.value == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_GENERATION &&
            expected.sequence == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_SEQUENCE)
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.asuntos-m4b1.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            val chain = readMutations(custody, proof).toList()
            if (proof == null) {
                check(chain.isEmpty())
                pristine(GenerationStoreFiles.REALITY)
            }
            check(chain.size <= 63)
            current()
            val apply = action == Sql16DevProductMatterCreateHost.Gesture.APPLY &&
                previous != null && previous.state == ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED &&
                (if (proof == null) previous.intent.change is ar.com.faro.v5.owner.matters.api.MatterReviewChange.Create
                else previous.intent.change !is ar.com.faro.v5.owner.matters.api.MatterReviewChange.Create &&
                    previous.intent.expectedRevision == chain.size + 1L)
            if (action == Sql16DevProductMatterCreateHost.Gesture.APPLY && !apply)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductMatterCreateHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android, mutation, chain)
            if (!apply && proof == null) run(null)
            else {
                val commitFence = ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                    current(); fence.commitWhileCurrent(commit)
                }
                val save: (ar.com.faro.v5.kernel.contracts.ExecutionReceipt, String) -> Unit = { receipt, digest ->
                    current()
                    val (review, site) = checkNotNull(scope)
                    val next = Sql16DevProductMatterCreateHost.Proof(review, site,
                        receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest)
                    if (proof == null) recordWitness(custody, next)
                    else recordMutation(custody, proof, chain, next)
                }
                val policy = if (apply && proof != null)
                    ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission.productMutation(
                        physical, gate, expected.generationId.value, expected.sequence, checkNotNull(previous).intent,
                        checkNotNull(checkNotNull(previous).before), ::current, quarantine, commitFence, save)
                else ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission.productCreate(
                    physical, gate, expected.generationId.value, expected.sequence,
                    if (apply) checkNotNull(previous).intent else null, ::current, quarantine,
                    if (apply) commitFence else null, if (apply) save else null)
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        matterCreateSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Not mounted by an app. The trusted fixture supplies expected bytes from provisioning, never discovery. */
    internal fun productExactFinanceIncomeFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductFinanceIncomeHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceIncomeHost.Grant,
        action: Sql16DevProductFinanceIncomeHost.Gesture,
        previous: Sql16DevProductFinanceIncomeHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceIncomeHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceIncomeHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit = {},
    ): Sql16DevProductFinanceIncomeHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-p0b-"))
        runExactProductIncome(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactFinanceIncomeAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductFinanceIncomeHost.Gesture,
        previous: Sql16DevProductFinanceIncomeHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceIncomeHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceIncomeHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
    ): Sql16DevProductFinanceIncomeHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productIncomeSeedDigests(canonicalRoot, expected)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission.exactCommand()
        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductFinanceIncomeHost.Grant("p0b-android-installation", 1L, command,
            ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission.SEED_REVISION, live)
        return runExactProductIncome(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true)
    }

    private fun runExactProductIncome(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceIncomeHost.Grant,
        action: Sql16DevProductFinanceIncomeHost.Gesture,
        previous: Sql16DevProductFinanceIncomeHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceIncomeHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceIncomeHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
    ): Sql16DevProductFinanceIncomeHost.Display? {
        check(operation.value == Sql16DevSyntheticEnrollment.PRODUCT_INCOME_OPERATION &&
            expected.generationId.value == Sql16DevSyntheticEnrollment.PRODUCT_INCOME_GENERATION &&
            expected.sequence == Sql16DevSyntheticEnrollment.PRODUCT_INCOME_SEQUENCE)
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.p0b.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            if (proof == null) pristine(GenerationStoreFiles.REALITY)
            current()
            val apply = proof == null && action == Sql16DevProductFinanceIncomeHost.Gesture.APPLY
            if (apply && previous?.state != ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductFinanceIncomeHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android)
            if (!apply && proof == null) run(null)
            else {
                val policy = ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission(
                    physical, gate, expected.generationId.value, expected.sequence,
                    Sql16DevProductFinanceIncomeHost.contract, grant.command, grant.expectedRevision,
                    ::current, quarantine, if (!apply) null else
                        ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission.oneCommit(
                            ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                                if (android) {
                                    current(); companions()
                                    fence.commitWhileCurrent(commit)
                                } else fence.commitWhileCurrent { current(); companions(); commit() }
                            },
                        ) { receipt, digest ->
                            current()
                            val (review, site) = checkNotNull(scope)
                            recordWitness(custody, Sql16DevProductFinanceIncomeHost.Proof(review, site,
                                receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest))
                        },
                )
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        financeIncomeSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    internal fun productExactFinanceTransferFoundation(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        workspace: Sql16DevProductFinanceTransferHost.CanonicalWorkspace,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceTransferHost.Grant,
        action: Sql16DevProductFinanceTransferHost.Gesture,
        previous: Sql16DevProductFinanceTransferHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceTransferHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceTransferHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit = {},
    ): Sql16DevProductFinanceTransferHost.Display? = workspace.exclusively { canonical ->
        check(canonicalRoot.fileName.toString().startsWith("faro-p2-sql16-p004d3-"))
        runExactProductTransfer(image, operation, expected, pin, seedDigests, canonical,
            workspaceIdentity, grant, action, previous, readWitness, recordWitness, fence, afterCommit, false)
    }

    /** ProductFirst's trusted session supplies its exact canonical Workspace under its live gate. */
    fun productExactFinanceTransferAndroid(
        expected: Sql16DevSyntheticEnrollment.Expected,
        pin: String,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        action: Sql16DevProductFinanceTransferHost.Gesture,
        previous: Sql16DevProductFinanceTransferHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceTransferHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceTransferHost.Proof) -> Unit,
        live: () -> Boolean,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
    ): Sql16DevProductFinanceTransferHost.Display? {
        check(live())
        val seeds = Sql16DevSyntheticEnrollment.productTransferSeedDigests(canonicalRoot, expected)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission.exactCommand()
        // Installation/profile identity is durable; the live gesture is reissued by UI, never restored.
        val grant = Sql16DevProductFinanceTransferHost.Grant("p004d3-android-installation", 1L, command,
            ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission.SEED_REVISION, live)
        return runExactProductTransfer(Sql16DevBootstrapImage.Result(canonicalRoot, expected.seal),
            expected.operation, expected.pointer, pin, seeds, canonical, workspaceIdentity, grant,
            action, previous, readWitness, recordWitness, fence, {}, true)
    }

    private fun runExactProductTransfer(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        pin: String,
        seedDigests: Map<String, String>,
        canonical: ar.com.faro.v5.workspace.ConversationWorkspaceStore,
        workspaceIdentity: String,
        grant: Sql16DevProductFinanceTransferHost.Grant,
        action: Sql16DevProductFinanceTransferHost.Gesture,
        previous: Sql16DevProductFinanceTransferHost.Display?,
        readWitness: (String) -> Sql16DevProductFinanceTransferHost.Proof?,
        recordWitness: (String, Sql16DevProductFinanceTransferHost.Proof) -> Unit,
        fence: ar.com.faro.v5.kernel.contracts.ProductChatCommitFence,
        afterCommit: () -> Unit,
        android: Boolean,
    ): Sql16DevProductFinanceTransferHost.Display? {
        val seeds = seedDigests.toMap()
        check(seeds.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() &&
            seeds.values.all { it.matches(Regex("[a-f0-9]{64}")) })
        return withPinnedHouseholdCustody(image, operation, expected, pin, grant.isCurrent) {
                target, requireFresh, requireAdmission, quarantine ->
            val physical = rootLease.issueW06RealityWitness(
                gate, expected.generationId.value, expected.sequence, pin, requireFresh,
            )
            val file = target.resolve(GenerationStoreFiles.REALITY)
            fun pristine(name: String) {
                val path = target.resolve(name)
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(java.nio.file.Files.notExists(target.resolve(name + suffix), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                }
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                java.nio.file.Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS).use { input ->
                    val buf = ByteArray(8192)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= 32L * 1024 * 1024)
                        digest.update(buf, 0, n)
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == seeds[name])
            }
            fun companions() = seeds.keys.filterNot { it == GenerationStoreFiles.REALITY }.forEach(::pristine)
            fun current() {
                requireAdmission()
                check(physical.requireRealityFile(gate, expected.generationId.value, expected.sequence) == file)
            }
            current()
            companions()
            val attrs = java.nio.file.Files.readAttributes(file, "unix:dev,ino", java.nio.file.LinkOption.NOFOLLOW_LINKS)
            val custody = ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder.domain("faro.p004d3.seed.v1")
                .string("pin", pin).string("seal", image.expectedSealSha256)
                .string("generation", expected.generationId.value).string("sequence", expected.sequence.toString())
                .string("operation", operation.value).string("reality", "${attrs["dev"]}:${attrs["ino"]}")
                .string("seed", seeds.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" }).sha256Hex()
            val proof = readWitness(custody)
            if (proof == null) pristine(GenerationStoreFiles.REALITY)
            current()
            val apply = proof == null && action == Sql16DevProductFinanceTransferHost.Gesture.APPLY
            if (apply && previous?.state != ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState.APPROVED)
                return@withPinnedHouseholdCustody null
            var scope: Pair<String, String>? = null
            fun run(reality: ar.com.faro.v5.store.reality.RealityStore?) =
                Sql16DevProductFinanceTransferHost.execute(canonical, workspaceIdentity, reality,
                    custody, grant, action, previous, proof, ::current, fence,
                    { review, site -> scope = review to site }, afterCommit, android)
            if (!apply && proof == null) run(null)
            else {
                val policy = ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission(
                    physical, gate, expected.generationId.value, expected.sequence,
                    Sql16DevProductFinanceTransferHost.contract, grant.command, grant.expectedRevision,
                    ::current, quarantine, if (!apply) null else
                        ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission.oneCommit(
                            ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                                if (android) {
                                    current(); companions()
                                    fence.commitWhileCurrent(commit)
                                } else fence.commitWhileCurrent { current(); companions(); commit() }
                            },
                        ) { receipt, digest ->
                            current()
                            val (review, site) = checkNotNull(scope)
                            recordWitness(custody, Sql16DevProductFinanceTransferHost.Proof(review, site,
                                receipt.transactionId.value, receipt.planFingerprint.value, receipt.receiptId.value, digest))
                        },
                )
                val reality = try {
                    ar.com.faro.v5.store.reality.RealityStore(file.toString(), planningStage8 = true,
                        materialWriteGate = gate, householdActive16DevReadOnly = { current(); true },
                        financeTransferSql16Dev = policy)
                } catch (failure: Throwable) {
                    if (failure.suppressed.isNotEmpty()) quarantine(failure)
                    throw failure
                }
                var failure: Throwable? = null
                try {
                    val health = reality.maintenance.inspect()
                    check(health.schemaVersion == 16 && health.integrityHealthy && health.foreignKeysHealthy)
                    run(reality).also { current(); companions() }
                } catch (error: Throwable) {
                    failure = error
                    throw error
                } finally {
                    closePinnedHouseholdStoresDevOnly(listOf(reality), failure, quarantine)
                }
            }
        }
    }

    /** Read-only proof transport for the future W06 scoped mount; does not open SQLite. */
    internal fun <T> withPinnedW06RealityWitnessDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String,
        foreground: () -> Boolean,
        block: (FileDevRootLease.W06RealityWitness) -> T,
    ): T = withPinnedHouseholdCustody(image, operation, expected, expectedPinSha256, foreground) { _, requireFresh, _, _ ->
        val witness = rootLease.issueW06RealityWitness(gate, expected.generationId.value, expected.sequence, expectedPinSha256, requireFresh)
        block(witness)
    }

    /** Explicit DEV composition. No ordinary shipping host selects this path. */
    internal fun <T> withPinnedW06ReviewApplyDevOnly(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String,
        foreground: () -> Boolean,
        household: Sql16DevW06HouseholdAuthority,
        finance: Sql16DevW06FinanceAdministrator,
        clock: () -> Long = System::currentTimeMillis,
        beforeCommitFixture: () -> Unit = {},
        afterCommitFixture: () -> Unit = {},
        w07PaidMode: Boolean = false,
        w07FinancedMode: Boolean = false,
        block: (Sql16DevW06PinnedHost) -> T,
    ): T = withPinnedHouseholdCustody(image, operation, expected, expectedPinSha256, foreground) { _, requireFresh, _, quarantine ->
        val witness = rootLease.issueW06RealityWitness(gate, expected.generationId.value, expected.sequence, expectedPinSha256, requireFresh)
        useSql16DevW06PinnedHost(witness, expected, gate, household, finance, clock, quarantine, beforeCommitFixture, afterCommitFixture, w07PaidMode, w07FinancedMode, block)
    }

    private fun <T> withPinnedHouseholdCustody(
        image: Sql16DevBootstrapImage.Result,
        operation: MaintenanceOperationId,
        expected: ActiveGenerationPointer,
        expectedPinSha256: String,
        foreground: () -> Boolean,
        mount: (Path, () -> Unit, () -> Unit, (Throwable) -> Unit) -> T,
    ): T = gate.withQuiescedMaterialWrites {
        assertFilesystemLeaseLiveDevOnly()
        materialTargetPinDevOnly(image, operation, expected, expectedPinSha256)
        val target = canonicalRoot.resolve("generations")
            .resolve(Sql16DevBootstrapImage.generationName(expected.generationId))
        rootLease.withBorrowed(canonicalRoot, gate) {
            householdSessionOpen = true
            var revoked = false
            fun requireAdmission() {
                check(householdSessionOpen && !revoked && !closed.get() && !compromised.get()) {
                    "Pinned Household session unavailable"
                }
                try {
                    check(foreground()) { "Pinned Household foreground revoked" }
                    rootLease.requireLiveForMaterialAdmission()
                } catch (failure: Throwable) {
                    revoked = true
                    throw failure
                }
            }
            val cutover = Sql16DevBootstrapCutover(
                canonicalRoot, gate, rootLease, ::requireAdmission,
            ) { error("Pinned Household cannot start a cutover") }
            fun requireFresh() {
                try {
                    requireAdmission()
                    cutover.materialTargetPin(image, operation, expected, expectedPinSha256)
                } catch (failure: Throwable) {
                    revoked = true
                    throw failure
                }
            }
            try {
                mount(target, ::requireFresh, ::requireAdmission) { failure ->
                    householdCloseUnverified = true
                    compromised.set(true)
                    rootLease.quarantineAfterUnverifiedClose(failure)
                }.also { requireFresh() }
            } finally {
                householdSessionOpen = false
            }
        }.also { assertFilesystemLeaseLiveDevOnly() }
    }

    private data class SnapshotEvidence(
        val phase: ObservedDevOwnerPointerPhaseFence,
        val ticket: FileSql16DevExistingRecordSnapshotReader.ObservedDevJ1TicketIntent,
        val selectedRecord: FileSql16DevTypedCoreRecordsReader.ObservedPointer,
        val historical: ObservedDevOriginalSql14Predecessor,
        val files: SnapshotFiles,
    )

    private data class SnapshotFileStamp(
        val key: Any,
        val size: Long,
        val modified: java.nio.file.attribute.FileTime,
        val sidecarSha256: String?,
    )

    private data class SnapshotFiles(
        val directoryKeys: List<Any>,
        val generationFiles: List<Map<String, SnapshotFileStamp>>,
    )

    private fun requireSnapshotEvidence(
        operation: MaintenanceOperationId,
        policy: SnapshotWalPolicy,
        budget: OfflineStageBudget?,
    ): SnapshotEvidence {
        budget?.check()
        assertFilesystemLeaseLiveDevOnly()
        val typedRecords = FileSql16DevTypedCoreRecordsReader(canonicalRoot)
        val selectedRecord = checkNotNull(typedRecords.readPointerWithIdentity())
        val phaseBefore = observeOriginalOperationPointerPhaseFenceDevOnly(operation)
        val record = phaseBefore.pointerPhase.operationPhase
        check(record.phase == BootstrapPhase.VALIDATED && !record.materialWritesAccepted &&
            phaseBefore.pointerPhase.selected == record.origin && selectedRecord.pointer == record.origin &&
            phaseBefore.replayFence == OriginalDevReplayFenceState.ABSENT) {
            "G2 read-only epoch requires original VALIDATED SQL15 pin without successor fence"
        }
        val before = snapshotMaterialFiles(record.origin.generationId, record.targetGenerationId, policy, budget)
        val reader = FileSql16DevExistingRecordSnapshotReader(canonicalRoot)
        val ticket = checkNotNull(reader.readOriginalJ1TicketAndIntentDevOnly(operation))
        // This existing capped reader verifies original SQL14/15 ticket, journals, and
        // fences, plus both original source/target fingerprints and the J1/INTENT.
        val prior = observeOriginalSql14PredecessorTicketFenceDevOnly(operation, policy)
        budget?.check()
        check(prior.selectedSql15 == record.origin &&
            ticket.origin == record.origin && ticket.target == record.targetGenerationId &&
            ticket.ticketSha256 == record.ticketSha256 &&
            reader.readOriginalJ1TicketAndIntentDevOnly(operation) == ticket &&
            observeOriginalOperationPointerPhaseFenceDevOnly(operation) == phaseBefore &&
            snapshotMaterialFiles(record.origin.generationId, record.targetGenerationId, policy, budget) == before &&
            typedRecords.readPointerWithIdentity() == selectedRecord) {
            "G2 generation, operation or original ticket changed during attestation"
        }
        assertFilesystemLeaseLiveDevOnly()
        budget?.check()
        return SnapshotEvidence(phaseBefore, ticket, selectedRecord, prior, before)
    }

    /** Anchored identity/metadata only. The original fingerprint readers enforce the DEV WAL profiles. */
    private fun snapshotMaterialFiles(
        source: StorageGenerationId,
        target: StorageGenerationId,
        policy: SnapshotWalPolicy,
        budget: OfflineStageBudget?,
    ): SnapshotFiles {
        check(source != target) { "G2 source and target must differ" }
        val generationsPath = canonicalRoot.resolve("generations")
        val keys = mutableListOf<Any>()
        val uniqueFiles = mutableSetOf<Any>()

        fun directoryKey(stream: SecureDirectoryStream<Path>, absolute: Path): Any {
            val attrs = checkNotNull(stream.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
            val named = Files.readAttributes(absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            val key = checkNotNull(attrs.fileKey())
            check(attrs.isDirectory && named.isDirectory && !named.isSymbolicLink &&
                key == named.fileKey() && absolute.toRealPath() == absolute) {
                "G2 detached generation directory"
            }
            return key
        }

        fun stamp(stream: SecureDirectoryStream<Path>, directory: Path, name: String): SnapshotFileStamp? {
            budget?.check()
            val view = checkNotNull(stream.getFileAttributeView(
                Path.of(name), BasicFileAttributeView::class.java, NOFOLLOW_LINKS
            ))
            val path = directory.resolve(name)
            val open = try {
                view.readAttributes()
            } catch (_: java.nio.file.NoSuchFileException) {
                check(Files.notExists(path, NOFOLLOW_LINKS)) { "G2 sidecar changed during absence check" }
                return null
            }
            val key = checkNotNull(open.fileKey())
            val named = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(open.isRegularFile && !open.isSymbolicLink && named.isRegularFile &&
                !named.isSymbolicLink && named.fileKey() == key && named.size() == open.size() &&
                named.lastModifiedTime() == open.lastModifiedTime() && requireSingleLink(path)) {
                "G2 material path alias or identity mismatch"
            }
            val sidecarSha256 = if (policy.material && (name.endsWith("-wal") || name.endsWith("-shm"))) {
                val max = if (name.endsWith("-wal")) policy.maxWal else 1024L * 1024L
                check(open.size() in 0L..max) { "G3B sidecar exceeds its observation limit" }
                stream.newByteChannel(Path.of(name), setOf<OpenOption>(
                    java.nio.file.StandardOpenOption.READ, NOFOLLOW_LINKS,
                )).use { streamDigest(it, open.size(), checkpoint = { budget?.check() }) }
            } else null
            val reaffirm = view.readAttributes()
            check(reaffirm.isRegularFile && reaffirm.fileKey() == key && reaffirm.size() == open.size() &&
                reaffirm.lastModifiedTime() == open.lastModifiedTime() && uniqueFiles.add(key)) {
                "G2 material file detached or aliased"
            }
            return SnapshotFileStamp(key, open.size(), open.lastModifiedTime(), sidecarSha256)
        }

        return Files.newDirectoryStream(canonicalRoot).use { opened ->
            check(opened is SecureDirectoryStream<*>) { "G2 requires SecureDirectoryStream" }
            @Suppress("UNCHECKED_CAST")
            val root = opened as SecureDirectoryStream<Path>
            val rootKey = directoryKey(root, canonicalRoot).also { keys += it }
            root.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { generations ->
                val generationParentKey = directoryKey(generations, generationsPath).also { keys += it }
                val all = listOf(source, target).map { generation ->
                    val name = "generation-" + MaintenancePathIdentity.sha256Hex(generation.value)
                    val path = generationsPath.resolve(name)
                    generations.newDirectoryStream(Path.of(name), NOFOLLOW_LINKS).use { directory ->
                        val generationKey = directoryKey(directory, path).also { keys += it }
                        buildMap {
                            for (base in GenerationStoreFiles.WORKSPACE_V2) {
                                check(Files.notExists(path.resolve(base + "-journal"), NOFOLLOW_LINKS)) {
                                    "G2 rejects rollback journal"
                                }
                                put(base, checkNotNull(stamp(directory, path, base)) { "G2 store missing" })
                                for (suffix in listOf("-wal", "-shm")) {
                                    val child = base + suffix
                                    stamp(directory, path, child)?.let { put(child, it) }
                                }
                            }
                            check(directoryKey(directory, path) == generationKey)
                        }
                    }
                }
                check(directoryKey(generations, generationsPath) == generationParentKey)
                check(directoryKey(root, canonicalRoot) == rootKey)
                check(keys.distinct().size == keys.size) { "G2 generation directory alias" }
                SnapshotFiles(keys.toList(), all)
            }
        }
    }

    /**
     * Offline staging for the existing authenticated WAL profile only. The only public
     * material in this result lives in the caller's isolated output, never in FARO.
     */
    internal data class OfflineStageFile(val generation: String, val name: String, val bytes: Long, val sha256: String)

    internal data class OfflineStage(val path: Path, val manifest: List<OfflineStageFile>)

    internal fun stageAuthenticatedSnapshotDevOnly(
        operation: MaintenanceOperationId,
        outsideParent: Path,
        timeoutMillis: Long = 120_000L,
    ): OfflineStage = stageSnapshotWithWalPolicy(operation, outsideParent, SnapshotWalPolicy.LEGACY, timeoutMillis)

    /** Private staging result only. Legacy and G2 readers keep their strict profile. */
    internal fun stageMaterialWalSnapshotDevOnly(
        operation: MaintenanceOperationId,
        outsideParent: Path,
        timeoutMillis: Long = 120_000L,
    ): OfflineStage = stageSnapshotWithWalPolicy(operation, outsideParent, SnapshotWalPolicy.OFFLINE_MATERIAL, timeoutMillis)

    private fun stageSnapshotWithWalPolicy(
        operation: MaintenanceOperationId,
        outsideParent: Path,
        policy: SnapshotWalPolicy,
        timeoutMillis: Long,
    ): OfflineStage {
        val budget = OfflineStageBudget(timeoutMillis)
        var scratch: Pair<Path, Any>? = null
        var quarantineCopiedTree = false
        return try {
            withSnapshotEpoch(operation, policy, budget) { epoch ->
                check(epoch is LiveSnapshotEpoch)
                epoch.stageOffline(outsideParent, { scratch = it }, { quarantineCopiedTree = true })
            }
        } catch (failure: Throwable) {
            scratch?.takeUnless { quarantineCopiedTree }?.let { (folder, key) ->
                runCatching {
                    check(pathDirectoryKey(folder) == key)
                    Files.walk(folder).use { paths ->
                        paths.sorted(java.util.Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
                    }
                }.exceptionOrNull()?.let { if (it !== failure) failure.addSuppressed(it) }
            }
            throw failure
        }
    }

    private fun pathDirectoryKey(path: Path): Any {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isDirectory && !attrs.isSymbolicLink && path.toRealPath() == path) {
            "G3A requires a canonical existing directory"
        }
        return checkNotNull(attrs.fileKey())
    }

    private fun streamDirectoryKey(directory: SecureDirectoryStream<Path>, path: Path): Any {
        val attrs = checkNotNull(directory.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
        val key = pathDirectoryKey(path)
        check(attrs.isDirectory && attrs.fileKey() == key) { "G3A opened directory lost its binding" }
        return key
    }

    private fun <T> stageDirectory(
        path: Path,
        key: Any,
        block: (SecureDirectoryStream<Path>) -> T,
    ): T = Files.newDirectoryStream(path).use { opened ->
        check(opened is SecureDirectoryStream<*>) { "G3A requires SecureDirectoryStream" }
        @Suppress("UNCHECKED_CAST")
        val directory = opened as SecureDirectoryStream<Path>
        check(streamDirectoryKey(directory, path) == key)
        block(directory).also { check(streamDirectoryKey(directory, path) == key) }
    }

    private fun requireStageCopyStamp(
        directory: SecureDirectoryStream<Path>,
        folder: Path,
        name: Path,
        expected: SnapshotFileStamp,
    ) {
        val byDescriptor = checkNotNull(directory.getFileAttributeView(
            name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
        )).readAttributes()
        val absolute = folder.resolve(name)
        val byPath = Files.readAttributes(absolute, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(byDescriptor.isRegularFile && !byDescriptor.isSymbolicLink &&
            byPath.isRegularFile && !byPath.isSymbolicLink && requireSingleLink(absolute) &&
            byDescriptor.fileKey() == expected.key && byPath.fileKey() == expected.key &&
            byDescriptor.size() == expected.size && byPath.size() == expected.size &&
            byDescriptor.lastModifiedTime() == expected.modified && byPath.lastModifiedTime() == expected.modified) {
            "G3A source file changed or linked"
        }
    }

    private fun streamDigest(
        input: java.nio.channels.SeekableByteChannel,
        expectedSize: Long,
        output: java.nio.channels.SeekableByteChannel? = null,
        checkpoint: () -> Unit = {},
    ): String {
        checkpoint()
        check(input.size() == expectedSize)
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteBuffer.allocate(64 * 1024)
        var copied = 0L
        while (true) {
            checkpoint()
            buffer.clear()
            val count = input.read(buffer)
            if (count < 0) break
            check(count > 0)
            copied += count
            check(copied <= expectedSize)
            buffer.flip()
            hash.update(buffer.asReadOnlyBuffer())
            if (output != null) while (buffer.hasRemaining()) {
                check(output.write(buffer) > 0)
            }
        }
        checkpoint()
        check(copied == expectedSize && input.size() == expectedSize)
        return java.util.HexFormat.of().formatHex(hash.digest())
    }

    private fun stageOfflineCopy(
        evidence: SnapshotEvidence,
        policy: SnapshotWalPolicy,
        outsideParent: Path,
        created: (Pair<Path, Any>) -> Unit,
        quarantine: () -> Unit,
        checkpoint: () -> Unit,
        requireEpoch: () -> Long,
    ): OfflineStage {
        checkpoint()
        val parent = outsideParent.toAbsolutePath().normalize()
        check(outsideParent.toAbsolutePath() == parent && !parent.startsWith(canonicalRoot)) {
            "G3A staging must be outside the original DEV tree"
        }
        val parentKey = pathDirectoryKey(parent)
        for (ancestor in generateSequence(parent) { it.parent }) {
            check(pathDirectoryKey(ancestor) !in evidence.files.directoryKeys) {
                "G3A refuses output aliasing an authenticated tree"
            }
        }
        requireEpoch()
        val folder = Files.createTempDirectory(parent, "faro-g3a-pending-", posixAttribute("rwx------"))
        val folderKey = pathDirectoryKey(folder)
        created(folder to folderKey)
        check(pathDirectoryKey(parent) == parentKey)
        val roles = listOf("source", "target")
        val ids = listOf(evidence.ticket.origin.generationId, evidence.ticket.target)
        val relativeOutputKeys = roles.map { role ->
            check(pathDirectoryKey(folder) == folderKey)
            pathDirectoryKey(Files.createDirectory(folder.resolve(role), posixAttribute("rwx------")))
        }
        val manifest = mutableListOf<OfflineStageFile>()
        val readOptions = setOf<OpenOption>(java.nio.file.StandardOpenOption.READ, NOFOLLOW_LINKS)
        val createOptions = setOf<OpenOption>(
            java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE, NOFOLLOW_LINKS,
        )
        val authenticatedKeys = evidence.files.directoryKeys
        stageDirectory(canonicalRoot, authenticatedKeys[0]) { root ->
            val generationsPath = canonicalRoot.resolve("generations")
            root.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { generations ->
                check(streamDirectoryKey(generations, generationsPath) == authenticatedKeys[1])
                stageDirectory(folder, folderKey) { outputRoot ->
                    for (index in roles.indices) {
                        val role = roles[index]
                        val token = "generation-" + MaintenancePathIdentity.sha256Hex(ids[index].value)
                        val dir = generationsPath.resolve(token)
                        val staged = folder.resolve(role)
                        generations.newDirectoryStream(Path.of(token), NOFOLLOW_LINKS).use { original ->
                            outputRoot.newDirectoryStream(Path.of(role), NOFOLLOW_LINKS).use { output ->
                                check(streamDirectoryKey(original, dir) == authenticatedKeys[2 + index])
                                check(streamDirectoryKey(output, staged) == relativeOutputKeys[index])
                                val files = evidence.files.generationFiles[index]
                                for ((key, stamp) in files) {
                                    val relative = Path.of(key)
                                    requireStageCopyStamp(original, dir, relative, stamp)
                                    val digest = original.newByteChannel(relative, readOptions).use { input ->
                                        output.newByteChannel(relative, createOptions, posixAttribute("rw-------")).use { dest ->
                                            streamDigest(input, stamp.size, dest, checkpoint).also {
                                                check(dest is java.nio.channels.FileChannel)
                                                dest.force(true)
                                            }
                                        }
                                    }
                                    requireStageCopyStamp(original, dir, relative, stamp)
                                    check(stamp.sidecarSha256 == null || digest == stamp.sidecarSha256) {
                                        "G3B copied sidecar does not match its authenticated epoch"
                                    }
                                    check(original.newByteChannel(relative, readOptions).use { streamDigest(it, stamp.size, checkpoint = checkpoint) } == digest)
                                    check(output.newByteChannel(relative, readOptions).use { streamDigest(it, stamp.size, checkpoint = checkpoint) } == digest)
                                    manifest += OfflineStageFile(role, key, stamp.size, digest)
                                }
                                check(streamDirectoryKey(original, dir) == authenticatedKeys[2 + index])
                                check(streamDirectoryKey(output, staged) == relativeOutputKeys[index])
                            }
                        }
                    }
                }
                check(streamDirectoryKey(generations, generationsPath) == authenticatedKeys[1])
            }
        }
        for (role in roles) {
            val compound = MessageDigest.getInstance("SHA-256")
            for (db in GenerationStoreFiles.WORKSPACE_V2) {
                val hash = manifest.single { it.generation == role && it.name == db }.sha256
                compound.update(java.util.HexFormat.of().parseHex(hash))
            }
            val want = if (role == "source") evidence.ticket.sourceHash else evidence.ticket.targetHash
            check(java.util.HexFormat.of().formatHex(compound.digest()) == want) {
                "G3A captured MAIN bytes do not match the original ticket"
            }
        }
        requireEpoch()
        fun requireRawStage(index: Int) {
            checkpoint()
            check(pathDirectoryKey(folder) == folderKey && pathDirectoryKey(parent) == parentKey)
            check(pathDirectoryKey(folder.resolve(roles[index])) == relativeOutputKeys[index])
        }
        // Do not let SQLite rebuild the captured SHM. A private second copy validates
        // the MAIN+WAL pair with its own reconstructed index; raw captures are retained.
        val verificationRoot = if (policy.material) {
            requireRawStage(0)
            Files.createDirectory(folder.resolve(".verification"), posixAttribute("rwx------"))
        } else folder
        val verificationRootKey = pathDirectoryKey(verificationRoot)
        val validationKeys = if (policy.material) {
            roles.map { role ->
                check(pathDirectoryKey(verificationRoot) == verificationRootKey)
                pathDirectoryKey(Files.createDirectory(verificationRoot.resolve(role), posixAttribute("rwx------")))
            }
        } else relativeOutputKeys
        fun requireStage(index: Int) {
            requireRawStage(index)
            check(pathDirectoryKey(verificationRoot) == verificationRootKey)
            check(pathDirectoryKey(verificationRoot.resolve(roles[index])) == validationKeys[index])
        }
        if (policy.material) {
            for (index in roles.indices) {
                val role = roles[index]
                requireStage(index)
                stageDirectory(folder.resolve(role), relativeOutputKeys[index]) { captured ->
                    stageDirectory(verificationRoot.resolve(role), validationKeys[index]) { scratch ->
                        for (record in manifest.filter { it.generation == role && !it.name.endsWith("-shm") }) {
                            val name = Path.of(record.name)
                            captured.newByteChannel(name, readOptions).use { input ->
                                scratch.newByteChannel(name, createOptions, posixAttribute("rw-------")).use { output ->
                                    check(streamDigest(input, record.bytes, output, checkpoint) == record.sha256)
                                }
                            }
                            check(scratch.newByteChannel(name, readOptions).use { streamDigest(it, record.bytes, checkpoint = checkpoint) } == record.sha256)
                        }
                        for (record in manifest.filter { it.generation == role && it.name.endsWith("-wal") && it.bytes > 32L }) {
                            val wal = Path.of(record.name)
                            val main = Path.of(record.name.removeSuffix("-wal"))
                            scratch.newByteChannel(main, readOptions).use { db ->
                                scratch.newByteChannel(wal, readOptions).use {
                                    Sql16DevOfflineWalValidation.requireCommittedSnapshot(db, it)
                                }
                            }
                        }
                    }
                }
            }
        }
        for (index in roles.indices) {
            val stage = verificationRoot.resolve(roles[index])
            for (db in GenerationStoreFiles.WORKSPACE_V2) {
                requireStage(index)
                val file = stage.resolve(db)
                val attr = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                check(attr.isRegularFile && !attr.isSymbolicLink && requireSingleLink(file))
                val connection = androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
                    file.toString(),
                    androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
                )
                var validationFailure: Throwable? = null
                try {
                    Sql16DevOfflineStageValidation.requireHealthyDatabase(
                        connection, Sql16DevOfflineStageValidation.expectedVersion(db, target = index == 1),
                    )
                } catch (failure: Throwable) {
                    validationFailure = failure
                    throw failure
                } finally {
                    try {
                        connection.close()
                    } catch (failure: Throwable) {
                        quarantine()
                        val original = validationFailure
                        if (original == null) throw failure
                        if (original !== failure) original.addSuppressed(failure)
                    }
                }
                requireStage(index)
            }
        }
        try {
            ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(
                verificationRoot.resolve("target").resolve(GenerationStoreFiles.REALITY),
            ) { requireStage(1) }
        } catch (failure: Throwable) {
            // This port does not expose whether failure was opening, reading or closing.
            // Leave the private copy quarantined; never return it or touch the originals.
            quarantine()
            throw failure
        }
        requireEpoch()
        if (policy.material) {
            for (index in roles.indices) requireStage(index)
            Files.walk(verificationRoot).use { paths ->
                paths.sorted(java.util.Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
        // In material mode the raw copy (including original SHM) was never opened by SQLite.
        for (record in manifest.filter { policy.material || !it.name.endsWith("-shm") }) {
            val index = roles.indexOf(record.generation)
            requireRawStage(index)
            val file = folder.resolve(record.generation).resolve(record.name)
            check(Files.isRegularFile(file, NOFOLLOW_LINKS) && requireSingleLink(file))
            check(Files.newByteChannel(file, readOptions).use { streamDigest(it, record.bytes, checkpoint = checkpoint) } == record.sha256)
        }
        // Only fully validated material receives a VERIFIED disk identity. A JVM crash
        // before this single same-directory atomic move leaves a PENDING orphan.
        // VERIFIED is NOT a token to import/Apply or an authenticity guarantee.
        val originalName = folder.fileName.toString()
        check(originalName.startsWith("faro-g3a-pending-"))
        val verified = parent.resolve(
            "faro-g3a-verified-" + originalName.removePrefix("faro-g3a-pending-")
        )
        checkpoint()
        requireEpoch()
        check(pathDirectoryKey(folder) == folderKey && pathDirectoryKey(parent) == parentKey)
        check(Files.notExists(verified, NOFOLLOW_LINKS)) { "H3 verified output name already exists" }
        Files.move(folder, verified, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        check(pathDirectoryKey(verified) == folderKey && pathDirectoryKey(parent) == parentKey)
        created(verified to folderKey)
        return OfflineStage(verified, manifest.toList())
    }

    private fun posixAttribute(mode: String) = java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
        java.nio.file.attribute.PosixFilePermissions.fromString(mode)
    )

    companion object {
        private const val ROOT_LOCK_FILE = "finance9-dev-root.lock"
        private const val MAX_DEV_FINGERPRINT_DB_BYTES = 64L * 1024L * 1024L

        private fun requireFileKey(path: Path): Any =
            checkNotNull(Files.readAttributes(
                path,
                BasicFileAttributes::class.java,
                NOFOLLOW_LINKS,
            ).fileKey()) {
                "S1B1D2A requires filesystem fileKey for rooted DEV probe"
            }

        private fun requireSingleLink(path: Path): Boolean =
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number)
                .toLong() == 1L

        /**
         * The only way to construct this DEV-only owner. Does not accept FileLock,
         * FileChannel, ownership Boolean or a general-purpose mutate callback.
         * Caller-supplied closedDevHost is NOT a security proof.
         */

        /**
         * D2B0B3A DEV Linux only: capture the SAME owner, but without CREATE.
         *
         * All known root-level PRE/POST directories, the existing immutable
         * ticket pathname and the root lock must preexist. This performs
         * structural checks only: it DOES NOT authenticate record contents,
         * WAL, phases, permissions for switch, or any PRE/POST capability.
         */
        fun acquireExistingReadTreeDevOnly(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
        ): FileSql16DevRootLeaseOwner =
            acquireInternal(storageRoot, gate, closedDevHost, existingTreeOnly = true)

        /** Legacy owner behavior preserved for already certified D2A callers. */
        fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
        ): FileSql16DevRootLeaseOwner =
            acquireInternal(storageRoot, gate, closedDevHost, existingTreeOnly = false)

        private fun requireExistingReadTree(root: Path, rootKey: Any) {
            Files.newDirectoryStream(root).use { opened ->
                check(opened is SecureDirectoryStream<*>) {
                    "D2B0B3A requires SecureDirectoryStream; no Path fallback"
                }
                @Suppress("UNCHECKED_CAST")
                val anchored = opened as SecureDirectoryStream<Path>
                val descriptor = checkNotNull(
                    anchored.getFileAttributeView(BasicFileAttributeView::class.java)
                ).readAttributes()
                check(descriptor.isDirectory && descriptor.fileKey() == rootKey) {
                    "D2B0B3A root descriptor identity changed"
                }
                anchored.newDirectoryStream(Path.of("generations"), NOFOLLOW_LINKS).use { }
                anchored.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { bootstrap ->
                    for (name in listOf(
                        "active", "journal", "sql16-wal-intents", "replay-fences",
                    )) {
                        bootstrap.newDirectoryStream(Path.of(name), NOFOLLOW_LINKS).use { }
                    }
                    val ticket = checkNotNull(
                        bootstrap.getFileAttributeView(
                            Path.of("sql16-evidence2-cutover.ticket"),
                            BasicFileAttributeView::class.java, NOFOLLOW_LINKS,
                        )
                    ).readAttributes()
                    check(ticket.isRegularFile && !ticket.isSymbolicLink &&
                        ticket.size() in 65L..4096L && ticket.fileKey() != null) {
                        "D2B0B3A requires bounded existing J1 ticket file"
                    }
                }
                val lock = checkNotNull(
                    anchored.getFileAttributeView(
                        Path.of(ROOT_LOCK_FILE), BasicFileAttributeView::class.java,
                        NOFOLLOW_LINKS,
                    )
                ).readAttributes()
                check(lock.isRegularFile && !lock.isSymbolicLink &&
                    lock.size() == 0L && lock.fileKey() != null) {
                    "D2B0B3A root lock must already exist and be empty"
                }
            }
            check(requireFileKey(root) == rootKey) {
                "D2B0B3A root pathname changed after descriptor inspection"
            }
        }

        /** Explicit isolated Android strategy; root protection and all prior lease checks remain mandatory. */
        fun acquireExistingAndroidTreeDevOnly(
            root: Path, gate: SingleProcessMaterialWriteGate, closedDevHost: () -> Boolean,
            transport: Sql16DevNoReplacePublisher,
        ): FileSql16DevRootLeaseOwner = acquireInternal(root, gate, closedDevHost, existingTreeOnly = true,
            platformNoReplace = transport)

        private fun acquireInternal(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
            existingTreeOnly: Boolean,
            platformNoReplace: Sql16DevNoReplacePublisher? = null,
        ): FileSql16DevRootLeaseOwner = gate.withQuiescedMaterialWrites {
            check(Files.isDirectory(storageRoot, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(storageRoot) && closedDevHost()) {
                "S1B1D2A requires a genuine closed DEV root directory"
            }
            val root = storageRoot.toRealPath()
            check(Files.isDirectory(root, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(root) && root.toRealPath() == root &&
                storageRoot.toAbsolutePath().normalize() == root)
            if (platformNoReplace != null) Sql16DevPointerRoot.requireProtected(root)
            val rootKey = requireFileKey(root)
            if (existingTreeOnly) requireExistingReadTree(root, rootKey)
            val rootLease = if (existingTreeOnly) {
                FileDevRootLease.acquireExisting(root, gate)
            } else {
                FileDevRootLease.acquire(root, gate)
            }
            try {
                if (existingTreeOnly) requireExistingReadTree(root, rootKey)
                FileSql16DevRootLeaseOwner(root, gate, closedDevHost, rootLease, platformNoReplace).also {
                    it.assertFilesystemLeaseLiveDevOnly()
                }
            } catch (failure: Throwable) {
                runCatching { rootLease.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

    }
}
