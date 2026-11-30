package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.atomic.AtomicBoolean

/**
 * S1B1D2A: dormant DEV-only owner of ONE root FileChannel/FileLock.
 *
 * This class has NO pointer/journal/SQL writer, no lease export, no callback that
 * runs under the lease, and no connectivity to C4J1 or any productive host.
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
    private val channel: FileChannel,
    private val lease: FileLock,
    private val rootKeyAtAcquire: Any,
    private val lockKeyAtAcquire: Any,
) : AutoCloseable {
    private val lockPath = canonicalRoot.resolve(ROOT_LOCK_FILE)
    private val closed = AtomicBoolean(false)
    private val compromised = AtomicBoolean(false)

    /**
     * Observation only; returning Unit grants NO pointer, journal or storage authority.
     * Once a mismatch is detected the owner remains poisoned even if path is restored.
     */
    fun assertFilesystemLeaseLiveDevOnly(): Unit = gate.withQuiescedMaterialWrites {
        check(!closed.get()) { "S1B1D2A root owner already closed" }
        check(!compromised.get()) { "S1B1D2A root owner permanently compromised" }
        try {
            check(channel.isOpen && lease.isValid && lease.channel() === channel) {
                "S1B1D2A live FileLock/channel required"
            }
            check(closedDevHost()) { "S1B1D2A requires closed DEV host" }
            check(Files.isDirectory(canonicalRoot, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(canonicalRoot) &&
                canonicalRoot.toRealPath() == canonicalRoot &&
                requireFileKey(canonicalRoot) == rootKeyAtAcquire) {
                "S1B1D2A root pathname or directory identity changed"
            }
            check(Files.isRegularFile(lockPath, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(lockPath) &&
                Files.size(lockPath) == 0L &&
                requireSingleLink(lockPath) &&
                requireFileKey(lockPath) == lockKeyAtAcquire) {
                "S1B1D2A root lock pathname/inode changed or gained aliases"
            }
        } catch (failure: Throwable) {
            compromised.set(true)
            throw failure
        }
    }

    /** Only this creator closes the owned channel. Safe to invoke repeatedly. */
    override fun close(): Unit = gate.withQuiescedMaterialWrites {
        if (closed.compareAndSet(false, true)) {
            channel.close()
        }
    }

    companion object {
        private const val ROOT_LOCK_FILE = "finance9-dev-root.lock"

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
        fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
        ): FileSql16DevRootLeaseOwner = gate.withQuiescedMaterialWrites {
            check(Files.isDirectory(storageRoot, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(storageRoot) && closedDevHost()) {
                "S1B1D2A requires a genuine closed DEV root directory"
            }
            val root = storageRoot.toRealPath()
            check(Files.isDirectory(root, NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(root) && root.toRealPath() == root)
            val rootKey = requireFileKey(root)
            val lockPath = root.resolve(ROOT_LOCK_FILE)
            val channel = FileChannel.open(lockPath, CREATE, WRITE, NOFOLLOW_LINKS)
            try {
                check(Files.isRegularFile(lockPath, NOFOLLOW_LINKS) &&
                    !Files.isSymbolicLink(lockPath) &&
                    requireSingleLink(lockPath) && Files.size(lockPath) == 0L) {
                    "S1B1D2A cannot acquire aliased or nonempty root lock"
                }
                val lockKey = requireFileKey(lockPath)
                val lease = checkNotNull(channel.tryLock()) {
                    "S1B1D2A root FileLock held by another owner"
                }
                val candidate = FileSql16DevRootLeaseOwner(
                    root, gate, closedDevHost, channel, lease, rootKey, lockKey,
                )
                candidate.assertFilesystemLeaseLiveDevOnly()
                candidate
            } catch (failure: Throwable) {
                channel.close()
                throw failure
            }
        }
    }
}
