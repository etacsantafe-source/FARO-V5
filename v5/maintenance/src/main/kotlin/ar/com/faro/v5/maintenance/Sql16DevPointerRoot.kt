package ar.com.faro.v5.maintenance

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.nio.file.attribute.PosixFilePermissions

/** A new Linux DEV pointer namespace. This is not a bootstrap or host admission API. */
internal object Sql16DevPointerRoot {
    private const val PREFIX = "faro-p2-sql16-"
    const val MARKER = ".sql16-p2-dev-pointer"
    private val markerBytes = "FARO_P2_SQL16_POINTER_DEV_V1\n".toByteArray(Charsets.US_ASCII)

    data class MarkerIdentity(val fileKey: Any, val modified: FileTime)

    fun allocate(parent: Path): Path {
        val canonical = parent.toAbsolutePath().normalize()
        check(parent.toAbsolutePath() == canonical && canonical.toRealPath() == canonical)
        val parentKey = directoryKey(canonical)
        val root = Files.createTempDirectory(
            canonical, PREFIX, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")),
        )
        val rootKey = directoryKey(root)
        FileChannel.open(
            root.resolve(MARKER), setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
        ).use { channel ->
            val bytes = ByteBuffer.wrap(markerBytes)
            while (bytes.hasRemaining()) check(channel.write(bytes) > 0)
            channel.force(true)
        }
        FileChannel.open(root, READ, NOFOLLOW_LINKS).use { it.force(true) }
        FileChannel.open(canonical, READ, NOFOLLOW_LINKS).use { it.force(true) }
        check(canonical.toRealPath() == canonical && directoryKey(canonical) == parentKey &&
            directoryKey(root) == rootKey)
        requireProtected(root)
        return root
    }

    /** Denial only; no marker can grant authority to the ID-only path. */
    fun rejectsLegacy(root: Path): Boolean =
        BetaGenesisNamespace.deniesLegacy(root) ||\n        reserved(root) || reserved(root.toRealPath()) || !Files.notExists(root.resolve(MARKER), NOFOLLOW_LINKS)

    fun requireProtected(root: Path): MarkerIdentity {
        check(reserved(root) && root.toRealPath() == root) { "Expected canonical isolated SQL16 DEV root" }
        val rootKey = directoryKey(root)
        val marker = root.resolve(MARKER)
        val before = markerIdentity(marker)
        val actual = Files.newInputStream(marker, READ, NOFOLLOW_LINKS).use { it.readNBytes(markerBytes.size + 1) }
        check(actual.contentEquals(markerBytes) && markerIdentity(marker) == before &&
            root.toRealPath() == root && directoryKey(root) == rootKey) {
            "SQL16 DEV root marker changed or is not recognized"
        }
        return before
    }

    private fun reserved(path: Path): Boolean = path.fileName?.toString()?.startsWith(PREFIX) == true

    private fun markerIdentity(path: Path): MarkerIdentity {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isRegularFile && attrs.size() == markerBytes.size.toLong() &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L) {
            "Invalid SQL16 DEV root marker"
        }
        return MarkerIdentity(checkNotNull(attrs.fileKey()), attrs.lastModifiedTime())
    }

    private fun directoryKey(path: Path): Any {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isDirectory)
        return checkNotNull(attrs.fileKey())
    }
}

/** A denial check for historical evidence publishers, never a write grant. */
object Sql16DevLegacyEvidenceBoundary {
    fun requireLegacyWritableRoot(root: Path) {
        val candidate = root.toAbsolutePath().normalize()
        check(!Sql16DevPointerRoot.rejectsLegacy(candidate)) {
            "Legacy SQL16 evidence writer cannot publish in the isolated DEV namespace"
        }
    }
}
