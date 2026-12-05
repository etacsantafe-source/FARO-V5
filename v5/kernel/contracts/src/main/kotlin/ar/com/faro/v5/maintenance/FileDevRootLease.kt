package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.security.MessageDigest
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/** Cooperative root lease shared by the DEV C4J1 and WAL INTENT owners. */
class FileDevRootLease private constructor(
    val root: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val rootKey: Any,
    private val lockKey: Any,
    private val channel: FileChannel,
    private val lock: FileLock,
) : AutoCloseable {
    private class BorrowStamp(val thread: Thread)
    @Volatile private var borrowStamp: BorrowStamp? = null
    private var borrowed = false
    private val identityMonitor = Any()
    private var compromised = false
    private var quarantineCause: Throwable? = null

    fun requireLive() = gate.withQuiescedMaterialWrites { checkIdentity() }

    /** Checks the physical lease using the same reentrant admission as a host callback. */
    fun requireLiveForMaterialAdmission() = gate.withMaterialWrite { checkIdentity() }

    private fun checkIdentity() = synchronized(identityMonitor) {
        check(!compromised && channel.isOpen && lock.isValid) { "DEV root lease is not live" }
        try {
            check(directoryKey(root) == rootKey && root.toRealPath() == root) {
                "DEV root directory identity changed"
            }
            check(lockFileKey(root.resolve(LOCK_NAME)) == lockKey) {
                "DEV root lock identity changed"
            }
        } catch (failure: Exception) {
            compromised = true
            throw failure
        }
    }

    fun <T> withBorrowed(
        expectedRoot: Path,
        expectedGate: SingleProcessMaterialWriteGate,
        block: () -> T,
    ): T {
        check(expectedRoot == root && expectedGate === gate) {
            "DEV root lease belongs to another root or material write gate"
        }
        return gate.withQuiescedMaterialWrites {
            check(!borrowed) { "DEV root lease is already borrowed" }
            requireLive()
            borrowed = true
            borrowStamp = BorrowStamp(Thread.currentThread())
            try {
                block().also { requireLive() }
            } finally {
                borrowStamp = null
                borrowed = false
            }
        }
    }

    /**
     * DEV fail-closed retention only. The caller supplies a verified-close failure;
     * this does not inspect SQLite or grant the caller root authority.
     * A quarantined lease has no automatic release; human recovery is separate.
     */
    fun quarantineAfterUnverifiedClose(cause: Throwable): Unit = gate.withQuiescedMaterialWrites {
        synchronized(identityMonitor) {
            if (quarantineCause == null) {
                check(channel.isOpen && lock.isValid) {
                    "Cannot quarantine a DEV root whose OS lock is already lost"
                }
                synchronized(heldRoots) {
                    check(heldRoots[root] == rootKey) {
                        "Cannot quarantine a DEV root without its original registry entry"
                    }
                    quarantineCause = cause
                    compromised = true
                    quarantinedLeases[root] = this
                }
            }
        }
    }

    /**
     * Cross-module physical evidence, not SQL/write authority. Usable only in
     * the original synchronous borrow and with the exact selected material pin.
     */
    class W06RealityWitness internal constructor(
        private val owner: FileDevRootLease,
        private val stamp: Any,
        private val gate: SingleProcessMaterialWriteGate,
        private val generation: String,
        private val sequence: Long,
        private val expectedPinSha256: String,
        private val requireSelection: () -> Unit,
    ) {
        private val root = owner.root
        private val pointer = root.resolve("bootstrap/active/active-" + sequence.toString().padStart(20, '0') + ".bin")
        private val generationName = "generation-" + digest(generation.toByteArray(Charsets.UTF_8))
        private val directory = root.resolve("generations").resolve(generationName)
        private val pin = root.resolve(".sql16-dev-material-pin")
        private val marker = root.resolve(".sql16-p2-dev-pointer")
        private val markerKey = regularKey(marker)
        private val pinKey = regularKey(pin)

        fun requireRealityFile(
            expectedGate: SingleProcessMaterialWriteGate, selectedGeneration: String, selectedSequence: Long,
        ): Path {
            check(expectedGate === gate && selectedGeneration == generation && selectedSequence == sequence) {
                "W06 witness belongs to a different gate or full pointer"
            }
            owner.requireW06Borrow(stamp, gate)
            requirePinnedFiles()
            requireSelection()
            owner.requireW06Borrow(stamp, gate)
            requirePinnedFiles()
            return directory.resolve("reality.db")
        }

        private fun requirePinnedFiles() {
            check(root.fileName.toString().startsWith("faro-p2-sql16-") && root.toRealPath() == root)
            check(regularKey(marker) == markerKey)
            check(readBounded(marker, 64).contentEquals("FARO_P2_SQL16_POINTER_DEV_V1\n".toByteArray(Charsets.US_ASCII)))
            check(regularKey(marker) == markerKey && regularKey(pin) == pinKey)
            val bytes = readBounded(pin, 4096)
            check(digest(bytes) == expectedPinSha256 && regularKey(pin) == pinKey) { "W06 material pin changed" }
            val lines = bytes.toString(Charsets.US_ASCII).removeSuffix("\n").split('\n')
            val names = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
            check(lines.size == 8 + names.size && lines[0] == "FARO_SQL16_DEV_MATERIAL_PIN_V1" &&
                lines[1].matches(HEX) && lines[2].matches(HEX) && lines[3] == sequence.toString() && lines[4] == generationName)
            check(directory.toRealPath() == directory)
            directoryKey(directory)
            check(pointer.toRealPath() == pointer)
            regularKey(pointer)
            check(lines[5] == inode(root) && lines[6] == inode(directory) && lines[7] == inode(pointer)) {
                "W06 selected root, generation or active record inode changed"
            }
            names.forEachIndexed { index, name ->
                val file = directory.resolve(name)
                regularKey(file)
                check(lines[8 + index] == name + "\t" + inode(file)) { "W06 selected store inode changed" }
            }
            check(regularKey(pin) == pinKey)
        }

        private fun readBounded(path: Path, length: Int): ByteArray =
            Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(length + 1) }
                .also { check(it.size in 1..length) }

        private fun regularKey(path: Path): Any {
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attrs.isRegularFile && (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
            return checkNotNull(attrs.fileKey())
        }

        private fun inode(path: Path): String {
            val attrs = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
            return (attrs.getValue("dev") as Number).toLong().toString() + ":" +
                (attrs.getValue("ino") as Number).toLong().toString()
        }

        private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

        private companion object {
            val HEX = Regex("[0-9a-f]{64}")
        }
    }

    fun issueW06RealityWitness(
        expectedGate: SingleProcessMaterialWriteGate,
        generation: String,
        sequence: Long,
        expectedPinSha256: String,
        requireSelection: () -> Unit,
    ): W06RealityWitness {
        require(generation.isNotBlank() && generation.length <= 256 && sequence > 0L)
        require(expectedPinSha256.matches(Regex("[0-9a-f]{64}")))
        val stamp = checkNotNull(borrowStamp) { "W06 requires an active root borrow" }
        requireW06Borrow(stamp, expectedGate)
        requireSelection()
        return W06RealityWitness(this, stamp, expectedGate, generation, sequence, expectedPinSha256, requireSelection)
            .also { it.requireRealityFile(expectedGate, generation, sequence) }
    }

    /** Full identities, not interchangeable even when a generation ID repeats. */
    data class W06UndoStageSelection(
        val sourceGeneration: String,
        val sourceSequence: Long,
        val targetGeneration: String,
        val targetSequence: Long,
    ) {
        init {
            require(sourceGeneration.isNotBlank() && sourceGeneration.length <= 256)
            require(targetGeneration.isNotBlank() && targetGeneration.length <= 256)
            require(sourceGeneration != targetGeneration && sourceSequence > 0L && targetSequence > 0L)
        }
    }

    /**
     * Physical evidence for an inactive, disposable Undo stage on Linux. The
     * trusted staging caller must supply its prior expected manifest digest.
     * This checks no SQLite contents, sidecar lifecycle or business authority,
     * and only excludes writers cooperating with the DEV FileLock.
     */
    class W06UndoStageWitness internal constructor(
        private val owner: FileDevRootLease,
        private val stamp: Any,
        private val gate: SingleProcessMaterialWriteGate,
        private val selection: W06UndoStageSelection,
        private val expectedPinSha256: String,
    ) {
        private val root = owner.root
        private val stage = root.resolve("stage")
        private val pin = root.resolve(".w06-undo-stage-pin")
        private var poisoned = false // only accessed on original borrow thread
        private val pinIdentity = owner.undoInode(pin, directory = false)

        fun requireCurrentStage(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection) {
            check(expected == selection) { "Undo stage source or target identity changed" }
            owner.requireW06Borrow(stamp, expectedGate)
            check(!poisoned) { "Undo stage custody is permanently invalidated" }
            try {
                check(root.fileName.toString().startsWith("faro-w06-undo-stage-"))
                check(owner.undoInode(pin, directory = false) == pinIdentity) { "Undo stage manifest identity changed" }
                val before = snapshot()
                val bytes = Files.newInputStream(pin, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
                check(bytes.size in 1..4096 && owner.undoPinDigest(bytes) == expectedPinSha256) {
                    "Undo stage manifest digest mismatch"
                }
                val canonical = owner.undoManifest(selection, before)
                check(bytes.contentEquals(canonical)) { "Undo stage manifest does not bind the selected five-store copy" }
                owner.requireW06Borrow(stamp, gate)
                check(snapshot() == before && owner.undoInode(pin, directory = false) == pinIdentity) {
                    "Undo stage changed during attestation"
                }
            } catch (failure: Exception) {
                poisoned = true
                throw failure
            }
        }

        /** Path evidence only. No connection, write authority or live-owner role is exported. */
        fun requireCurrentRealityFile(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection): Path {
            requireCurrentStage(expectedGate, expected)
            return stage.resolve("reality.db")
        }

        /** Ready-stage seal is expected from the authenticated creator, not self-attested from disk. */
        fun requireReadyStage(
            expectedGate: SingleProcessMaterialWriteGate,
            expected: W06UndoStageSelection,
            expectedArchiveSha256: String,
            expectedManifestSha256: String,
            expectedReadySha256: String,
        ) {
            requireCurrentStage(expectedGate, expected)
            check(expectedManifestSha256 == expectedPinSha256 && expectedArchiveSha256.matches(Regex("[0-9a-f]{64}")) &&
                expectedReadySha256.matches(Regex("[0-9a-f]{64}"))) { "Wrong expected Undo seal scope" }
            try {
                val ready = root.resolve(".w06-undo-stage-ready")
                val key = owner.undoInode(ready, directory = false)
                val bytes = Files.newInputStream(ready, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
                val canonical = listOf("FARO_W06_UNDO_READY_DEV_V1", expectedArchiveSha256, expectedManifestSha256)
                    .joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)
                check(bytes.contentEquals(canonical) && owner.undoPinDigest(bytes) == expectedReadySha256 &&
                    owner.undoInode(ready, directory = false) == key) { "Undo stage READY seal changed" }
                requireCurrentStage(expectedGate, expected)
            } catch (failure: Exception) {
                poisoned = true
                throw failure
            }
        }

        fun requireCurrentWorkspaceFile(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection): Path {
            requireCurrentStage(expectedGate, expected)
            return stage.resolve("workspace.db")
        }

        /** An uncertain native close must keep its OS lock, even if this pin was invalidated. */
        fun retainAfterUnverifiedClose(expectedGate: SingleProcessMaterialWriteGate, cause: Throwable) {
            val current = owner.borrowStamp
            check(expectedGate === gate && current === stamp && current?.thread === Thread.currentThread())
            owner.quarantineAfterUnverifiedClose(cause)
        }

        private fun snapshot(): List<String> {
            val fields = owner.undoStageFields(stage)
            check(fields.none { it.substringAfter('\t') == pinIdentity }) {
                "Undo stage manifest aliases a store"
            }
            return fields
        }
    }

    /** Publish only on a never-pinned, closed five-store copy owned by this borrow. */
    fun publishFreshW06UndoStagePin(expectedGate: SingleProcessMaterialWriteGate, selection: W06UndoStageSelection): String {
        val stamp = checkNotNull(borrowStamp) { "Undo stage needs an active borrow" }
        requireW06Borrow(stamp, expectedGate)
        check(root.fileName.toString().startsWith("faro-w06-undo-stage-"))
        val stage = root.resolve("stage")
        fun sealedFields(): List<String> {
            val identities = undoStageFields(stage)
            for (name in W06_UNDO_STORES) {
                val header = Files.newInputStream(stage.resolve(name), READ, NOFOLLOW_LINKS).use { it.readNBytes(20) }
                check(header.size == 20 && header[18] == 2.toByte() && header[19] == 2.toByte()) {
                    "Undo stage requires sealed SQLite WAL images"
                }
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(Files.notExists(stage.resolve(name + suffix), NOFOLLOW_LINKS)) { "Undo stage has open sidecars" }
                }
            }
            check(undoStageFields(stage) == identities)
            return identities
        }
        val before = sealedFields()
        val bytes = undoManifest(selection, before)
        val pin = root.resolve(".w06-undo-stage-pin")
        FileChannel.open(pin, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { channel ->
            val buffer = java.nio.ByteBuffer.wrap(bytes)
            while (buffer.hasRemaining()) channel.write(buffer)
            channel.force(true)
        }
        FileChannel.open(root, READ, NOFOLLOW_LINKS).use { it.force(true) }
        requireW06Borrow(stamp, expectedGate)
        check(sealedFields() == before)
        val sha256 = undoPinDigest(bytes)
        issueW06UndoStageWitness(expectedGate, selection, sha256).requireCurrentStage(expectedGate, selection)
        return sha256
    }

    private fun undoStageFields(stage: Path): List<String> {
        check(stage.toRealPath() == stage) { "Undo stage directory must be canonical" }
        val rootId = undoInode(root, directory = true)
        val stageId = undoInode(stage, directory = true)
        val stores = W06_UNDO_STORES.map { undoInode(stage.resolve(it), directory = false) }
        check((listOf(rootId, stageId) + stores).toSet().size == 7) { "Undo stage contains aliased file identities" }
        return listOf(rootId, stageId) + W06_UNDO_STORES.zip(stores).map { (name, id) -> "$name\t$id" }
    }

    private fun undoInode(path: Path, directory: Boolean): String {
        val attrs = Files.readAttributes(path, "unix:dev,ino,nlink,isDirectory,isRegularFile", NOFOLLOW_LINKS)
        check(if (directory) attrs["isDirectory"] == true else
            attrs["isRegularFile"] == true && (attrs["nlink"] as Number).toLong() == 1L
        ) { "Undo stage requires unaliased regular files and real directories" }
        return (attrs.getValue("dev") as Number).toLong().toString() + ":" +
            (attrs.getValue("ino") as Number).toLong().toString()
    }

    private fun undoManifest(selection: W06UndoStageSelection, fields: List<String>): ByteArray =
        (listOf("FARO_W06_UNDO_STAGE_PIN_V1",
            undoPinDigest(selection.sourceGeneration.toByteArray(Charsets.UTF_8)), selection.sourceSequence.toString(),
            undoPinDigest(selection.targetGeneration.toByteArray(Charsets.UTF_8)), selection.targetSequence.toString()) + fields)
            .joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)

    private fun undoPinDigest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    fun issueW06UndoStageWitness(
        expectedGate: SingleProcessMaterialWriteGate,
        selection: W06UndoStageSelection,
        expectedPinSha256: String,
    ): W06UndoStageWitness {
        require(expectedPinSha256.matches(Regex("[0-9a-f]{64}")))
        val stamp = checkNotNull(borrowStamp) { "Undo stage requires an active root borrow" }
        requireW06Borrow(stamp, expectedGate)
        check(root.fileName.toString().startsWith("faro-w06-undo-stage-")) { "Not an inactive Undo stage" }
        return W06UndoStageWitness(this, stamp, expectedGate, selection, expectedPinSha256)
            .also { it.requireCurrentStage(expectedGate, selection) }
    }

    private fun requireW06Borrow(stamp: Any, expectedGate: SingleProcessMaterialWriteGate) {
        val active = borrowStamp
        // Fail before acquiring the gate on another thread; no scope can escape.
        check(active === stamp && active?.thread === Thread.currentThread() && expectedGate === gate) {
            "W06 root borrow expired or belongs to another thread or gate"
        }
        requireLiveForMaterialAdmission()
    }

    override fun close(): Unit = gate.withQuiescedMaterialWrites {
        synchronized(identityMonitor) {
            quarantineCause?.let { cause ->
                throw IllegalStateException(
                    "DEV root lease is quarantined after an unverified store close", cause,
                )
            }
        }
        check(!borrowed) { "Cannot close a borrowed DEV root lease" }
        synchronized(heldRoots) {
            if (channel.isOpen) {
                try {
                    channel.close()
                } finally {
                    if (!channel.isOpen) heldRoots.remove(root)
                }
            }
        }
    }

    companion object {
        private val W06_UNDO_STORES = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
        private const val LOCK_NAME = "finance9-dev-root.lock"
        private val heldRoots = mutableMapOf<Path, Any>()
        // Deliberate strong refs: an uncertain native close must not drop the OS lock to GC.
        private val quarantinedLeases = mutableMapOf<Path, FileDevRootLease>()

        fun acquire(storageRoot: Path, gate: SingleProcessMaterialWriteGate): FileDevRootLease =
            acquire(storageRoot, gate, existingOnly = false)

        fun acquireExisting(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
        ): FileDevRootLease = acquire(storageRoot, gate, existingOnly = true)

        private fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            existingOnly: Boolean,
        ): FileDevRootLease = gate.withQuiescedMaterialWrites {
            val root = storageRoot.toAbsolutePath().normalize()
            val rootKey = directoryKey(root)
            check(root.toRealPath() == root) { "DEV root must be a canonical directory" }
            synchronized(heldRoots) {
                if (heldRoots.containsKey(root) || heldRoots.containsValue(rootKey)) {
                    throw OverlappingFileLockException()
                }
                heldRoots[root] = rootKey
                try {
                    open(root, gate, rootKey, existingOnly)
                } catch (failure: Throwable) {
                    heldRoots.remove(root)
                    throw failure
                }
            }
        }

        private fun open(
            root: Path,
            gate: SingleProcessMaterialWriteGate,
            rootKey: Any,
            existingOnly: Boolean,
        ): FileDevRootLease {
            val path = root.resolve(LOCK_NAME)
            val previousKey = if (!existingOnly && Files.notExists(path, NOFOLLOW_LINKS)) {
                null
            } else {
                lockFileKey(path)
            }
            val channel = if (previousKey == null) {
                FileChannel.open(path, CREATE_NEW, WRITE, NOFOLLOW_LINKS)
            } else {
                FileChannel.open(path, WRITE, NOFOLLOW_LINKS)
            }
            try {
                val lockKey = lockFileKey(path)
                check(previousKey == null || lockKey == previousKey) { "DEV root lock changed on open" }
                val lock = checkNotNull(channel.tryLock()) { "DEV root lease is occupied" }
                return FileDevRootLease(root, gate, rootKey, lockKey, channel, lock).also {
                    it.requireLive()
                }
            } catch (failure: Throwable) {
                runCatching { channel.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

        private fun directoryKey(path: Path): Any {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attributes.isDirectory) { "DEV root must be a real directory" }
            return checkNotNull(attributes.fileKey()) { "DEV root directory requires a file key" }
        }

        private fun lockFileKey(path: Path): Any {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attributes.isRegularFile && attributes.size() == 0L &&
                (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L) {
                "DEV root lock must be an empty, unaliased regular file"
            }
            return checkNotNull(attributes.fileKey()) { "DEV root lock requires a file key" }
        }
    }
}
