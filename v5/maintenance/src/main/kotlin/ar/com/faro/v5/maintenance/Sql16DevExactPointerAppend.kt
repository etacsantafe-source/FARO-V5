package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID

/**
 * DEV transport primitive, not an activation or journal coordinator. Do not
 * connect to any root with legacy writers. No retry or rollback on uncertainty.
 */
internal class Sql16DevExactPointerAppend(
    private val root: Path,
    private val lease: FileDevRootLease,
    private val gate: SingleProcessMaterialWriteGate,
    private val noReplace: Sql16DevNoReplacePublisher? = null,
    private val fixtureFault: (FixturePoint) -> Unit = {},
) {
    enum class FixturePoint { BEFORE_LINK, AFTER_LINK }
    class UncertainPublication(cause: Exception) :
        IllegalStateException("DEV pointer publication must be reconciled by a fresh owner", cause)

    fun append(
        expected: FileSql16DevTypedCoreRecordsReader.ObservedPointer,
        target: StorageGenerationId,
    ): ActiveGenerationPointer? = lease.withBorrowed(root, gate) {
        check(root.isAbsolute && root.normalize() == root)
        val marker = Sql16DevPointerRoot.requireProtected(root)
        require(target != expected.pointer.generationId)
        val next = ActiveGenerationPointer(Math.addExact(expected.pointer.sequence, 1L), target)
        val reader = FileSql16DevTypedCoreRecordsReader(root)
        if (reader.readPointerWithIdentity() != expected) return@withBorrowed null
        val bootstrap = root.resolve("bootstrap")
        val active = bootstrap.resolve("active")
        val finalName = Path.of("active-" + next.sequence.toString().padStart(20, '0') + ".bin")
        val tempName = Path.of(".p2-pointer-" + UUID.randomUUID() + ".tmp")

        Files.newDirectoryStream(root).use { stream ->
            check(stream is SecureDirectoryStream<*>) { "DEV pointer requires SecureDirectoryStream" }
            @Suppress("UNCHECKED_CAST")
            val rooted = stream as SecureDirectoryStream<Path>
            check(directoryKey(rooted, root) == pathKey(root))
            rooted.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { boot ->
                boot.newDirectoryStream(Path.of("active"), NOFOLLOW_LINKS).use { dir ->
                    fun requireBound() {
                        lease.requireLive()
                        check(Sql16DevPointerRoot.requireProtected(root) == marker) {
                            "SQL16 DEV root marker identity changed"
                        }
                        check(directoryKey(boot, bootstrap) == expected.identity.bootstrapKey &&
                            directoryKey(dir, active) == expected.identity.directoryKey) {
                            "DEV pointer directory identity changed"
                        }
                    }

                    requireBound()
                    val payload = ActiveGenerationPointerCodec.encode(next)
                    dir.newByteChannel(
                        tempName,
                        setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
                        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
                    ).use { channel ->
                        check(channel is FileChannel)
                        val bytes = ByteBuffer.wrap(payload)
                        while (bytes.hasRemaining()) check(channel.write(bytes) > 0)
                        channel.force(true)
                    }
                    val temp = active.resolve(tempName)
                    val record = active.resolve(finalName)
                    val tempKey = regularKey(dir, tempName)
                    fun removeOwnTemp() {
                        requireBound()
                        check(regularKey(dir, tempName) == tempKey && pathKey(temp) == tempKey)
                        dir.deleteFile(tempName)
                    }

                    requireBound()
                    if (reader.readPointerWithIdentity() != expected) {
                        removeOwnTemp()
                        return@withBorrowed null
                    }

                    // Fixture seam deliberately placed at the actual publication edge.
                    fixtureFault(FixturePoint.BEFORE_LINK)
                    requireBound()
                    check(pathKey(temp) == tempKey)
                    try {
                        val transport = noReplace
                        if (transport == null) Files.createLink(record, temp)
                        else {
                            val directoryIdentity = unixIdentity(active)
                            val sourceIdentity = unixIdentity(temp)
                            requireBound()
                            check(pathKey(temp) == tempKey && regularKey(dir, tempName) == tempKey)
                            when (transport.publish(active, directoryIdentity, tempName.toString(), sourceIdentity, finalName.toString())) {
                                Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED -> Unit
                                Sql16DevNoReplaceResult.EXISTS -> {
                                    removeOwnTemp()
                                    return@withBorrowed null
                                }
                            }
                        }
                    } catch (_: FileAlreadyExistsException) {
                        removeOwnTemp()
                        return@withBorrowed null
                    } catch (failure: Exception) {
                        // Provider outcome is not assumed. Retain the temporary record.
                        throw UncertainPublication(failure)
                    }

                    try {
                        fixtureFault(FixturePoint.AFTER_LINK)
                        requireBound()
                        check(regularKey(dir, finalName) == tempKey && pathKey(record) == tempKey)
                        if (noReplace == null) {
                            removeOwnTemp()
                            FileChannel.open(active, READ, NOFOLLOW_LINKS).use { it.force(true) }
                        } else check(Files.notExists(temp, NOFOLLOW_LINKS)) { "Atomic rename must consume its single temporary name" }
                        requireBound()
                        val selected = checkNotNull(reader.readPointerWithIdentity())
                        check(selected.pointer == next && selected.identity.fileKey == tempKey &&
                            selected.identity.directoryKey == expected.identity.directoryKey &&
                            selected.identity.bootstrapKey == expected.identity.bootstrapKey)
                        next
                    } catch (failure: Exception) {
                        throw UncertainPublication(failure)
                    }
                }
            }
        }
    }

    private fun directoryKey(dir: SecureDirectoryStream<Path>, path: Path): Any {
        val attrs = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java))
            .readAttributes()
        check(attrs.isDirectory && path.toRealPath() == path && attrs.fileKey() == pathKey(path)) {
            "DEV pointer directory is missing, replaced or aliased"
        }
        return checkNotNull(attrs.fileKey())
    }

    private fun regularKey(dir: SecureDirectoryStream<Path>, name: Path): Any {
        val attrs = checkNotNull(dir.getFileAttributeView(name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS))
            .readAttributes()
        check(attrs.isRegularFile && !attrs.isSymbolicLink)
        return checkNotNull(attrs.fileKey())
    }

    private fun unixIdentity(path: Path): Sql16DevUnixIdentity {
        val attrs = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
        return Sql16DevUnixIdentity((attrs.getValue("dev") as Number).toLong(), (attrs.getValue("ino") as Number).toLong())
    }

    private fun pathKey(path: Path): Any =
        checkNotNull(Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
}
