package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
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

    internal fun <T> withBorrowed(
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
            try {
                block().also { requireLive() }
            } finally {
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
        private const val LOCK_NAME = "finance9-dev-root.lock"
        private val heldRoots = mutableMapOf<Path, Any>()
        // Deliberate strong refs: an uncertain native close must not drop the OS lock to GC.
        private val quarantinedLeases = mutableMapOf<Path, FileDevRootLease>()

        fun acquire(storageRoot: Path, gate: SingleProcessMaterialWriteGate): FileDevRootLease =
            acquire(storageRoot, gate, existingOnly = false)

        internal fun acquireExisting(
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
