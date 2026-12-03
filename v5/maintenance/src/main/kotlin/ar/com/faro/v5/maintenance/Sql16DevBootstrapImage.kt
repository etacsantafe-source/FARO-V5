package ar.com.faro.v5.maintenance

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.HexFormat

/** Private initial image only. A seal is never admission to open or mutate stores. */
internal object Sql16DevBootstrapImage {
    const val SEAL = ".sql16-bootstrap-image"
    private const val MAGIC = "FARO_SQL16_DEV_BOOTSTRAP_IMAGE_V1"
    private const val MAX_SEAL = 32 * 1024
    private const val MAX_FILE = 64L * 1024L * 1024L
    private val safePath = Regex("[a-zA-Z0-9._-]+(?:/[a-zA-Z0-9._-]+)*")

    data class Result(val root: Path, val expectedSealSha256: String)
    private data class Entry(val bytes: Long, val sha: String)

    fun install(
        root: Path,
        stage: FileSql16DevRootLeaseOwner.OfflineStage,
        source: StorageGenerationId,
        target: StorageGenerationId,
        records: Map<String, ByteArray>,
        checkpoint: () -> Unit,
    ): Result {
        val marker = Sql16DevPointerRoot.requireProtected(root)
        val originalRootKey = key(root)
        check(stage.path.parent == root && stage.path.fileName.toString().startsWith("faro-g3a-verified-"))
        val expected = mutableMapOf(Sql16DevPointerRoot.MARKER to measure(root.resolve(Sql16DevPointerRoot.MARKER), checkpoint))
        val generations = Files.createDirectory(root.resolve("generations"))
        val names = mapOf("source" to generationName(source), "target" to generationName(target))
        check(names.values.toSet().size == 2)
        val allowed = GenerationStoreFiles.WORKSPACE_V2.flatMap { listOf(it, "$it-wal", "$it-shm") }.toSet()
        val allMain = names.keys.flatMap { role -> GenerationStoreFiles.WORKSPACE_V2.map { role to it } }.toSet()
        check(stage.manifest.filter { it.name in GenerationStoreFiles.WORKSPACE_V2 }
            .map { it.generation to it.name }.toSet() == allMain)
        for (entry in stage.manifest) {
            val destination = "generations/" + names.getValue(entry.generation) + "/" + entry.name
            check(entry.name in allowed && expected.put(destination, Entry(entry.bytes, entry.sha256)) == null)
        }
        for ((role, name) in names) {
            checkpoint()
            val prior = stage.path.resolve(role)
            val dest = generations.resolve(name)
            val priorKey = key(prior)
            check(Files.notExists(dest, NOFOLLOW_LINKS))
            Files.move(prior, dest, ATOMIC_MOVE)
            check(key(dest) == priorKey)
        }
        Files.delete(stage.path) // only the now-empty private container
        for ((relative, bytes) in records) {
            checkpoint()
            val file = resolve(root, relative)
            check(bytes.size in 1..MAX_SEAL && expected.put(relative, Entry(bytes.size.toLong(), digest(bytes))) == null)
            Files.createDirectories(file.parent)
            check(file.parent.toRealPath() == file.parent)
            writeNew(file, bytes)
        }
        val lock = "finance9-dev-root.lock"
        writeNew(root.resolve(lock), byteArrayOf())
        check(expected.put(lock, Entry(0L, digest(byteArrayOf()))) == null)
        check(Files.notExists(root.resolve(SEAL), NOFOLLOW_LINKS))
        val observed = tree(root, checkpoint)
        val dirs = expected.keys.flatMap { path ->
            generateSequence(Path.of(path).parent) { it.parent }.map { it.toString() }.toList()
        }.toSet()
        check(observed.first == expected && observed.second == dirs) {
            "P2 output differs from staged and authenticated inputs"
        }
        check(key(root) == originalRootKey && Sql16DevPointerRoot.requireProtected(root) == marker)
        val seal = canonical(observed)
        check(seal.size in 1..MAX_SEAL)
        for (dir in dirs.sortedByDescending { it.length }) sync(resolve(root, dir))
        sync(root)
        checkpoint()
        writeNew(root.resolve(SEAL), seal)
        sync(root)
        val result = Result(root, digest(seal))
        requirePristine(result, checkpoint)
        check(key(root) == originalRootKey && Sql16DevPointerRoot.requireProtected(root) == marker)
        checkpoint()
        return result
    }

    /** Verify using the digest carried from the successful materializer, never self-attestation. */
    fun requirePristine(result: Result, checkpoint: () -> Unit = {}) =
        requireExactAdditions(result, emptyMap(), checkpoint)

    /** Exact additive control history only; no permission or resealing after mutation. */
    fun requireExactAdditions(
        result: Result,
        additions: Map<String, ByteArray>,
        checkpoint: () -> Unit = {},
    ) = verifyHistory(result, additions, emptySet(), checkpoint)


    /** Recover a single known pointer alias, never relax the normal one-link reader. */
    internal fun requireExactInterruptedLink(
        result: Result,
        additions: Map<String, ByteArray>,
        temporary: String,
        recordPath: String,
    ) {
        check(temporary != recordPath && additions.getValue(temporary).contentEquals(additions.getValue(recordPath)))
        val a = resolve(result.root, temporary)
        val b = resolve(result.root, recordPath)
        val first = fileStamp(a, 2)
        val second = fileStamp(b, 2)
        check(first.fileKey() == second.fileKey())
        verifyHistory(result, additions, setOf(temporary, recordPath)) {}
        same(first, fileStamp(a, 2))
        same(second, fileStamp(b, 2))
    }

    private fun verifyHistory(
        result: Result,
        additions: Map<String, ByteArray>,
        linked: Set<String>,
        checkpoint: () -> Unit,
    ) {
        check(Regex("[a-f0-9]{64}").matches(result.expectedSealSha256))
        val root = result.root
        val rootKey = key(root)
        val marker = Sql16DevPointerRoot.requireProtected(root)
        val sealPath = root.resolve(SEAL)
        val before = fileStamp(sealPath)
        check(before.size() in 1L..MAX_SEAL.toLong())
        val bytes = Files.newInputStream(sealPath, READ, NOFOLLOW_LINKS).use { it.readNBytes(MAX_SEAL + 1) }
        same(before, fileStamp(sealPath))
        check(bytes.size.toLong() == before.size() && digest(bytes) == result.expectedSealSha256)
        val observed = tree(root, checkpoint, linked)
        check(additions.all { (path, expected) -> observed.first[path] == Entry(expected.size.toLong(), digest(expected)) }) {
            "P2 bootstrap transition records differ from authorized additions"
        }
        check(canonical((observed.first - additions.keys) to observed.second).contentEquals(bytes)) {
            "P2 bootstrap was changed or has extra entries"
        }
        same(before, fileStamp(sealPath))
        check(key(root) == rootKey && Sql16DevPointerRoot.requireProtected(root) == marker)
    }

    fun generationName(id: StorageGenerationId) = "generation-" + MaintenancePathIdentity.sha256Hex(id.value)

    private fun tree(root: Path, checkpoint: () -> Unit, linked: Set<String> = emptySet()): Pair<Map<String, Entry>, Set<String>> {
        val files = mutableMapOf<String, Entry>()
        val directories = mutableSetOf<String>()
        val paths = Files.walk(root).use { it.limit(97).toList() }
        check(paths.size < 97)
        for (path in paths) {
            if (path == root || path == root.resolve(SEAL)) continue
            checkpoint()
            val name = root.relativize(path).toString()
            check(resolve(root, name) == path)
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            if (attrs.isDirectory) {
                key(path)
                directories += name
            } else files[name] = measure(path, checkpoint, if (name in linked) 2L else 1L)
        }
        return files to directories
    }

    private fun canonical(tree: Pair<Map<String, Entry>, Set<String>>): ByteArray = buildString {
        append(MAGIC).append('\n')
        for (dir in tree.second.sorted()) append("D\t").append(dir).append('\n')
        for ((path, entry) in tree.first.toSortedMap()) {
            append("F\t").append(path).append('\t').append(entry.bytes).append('\t').append(entry.sha).append('\n')
        }
    }.toByteArray(Charsets.US_ASCII)

    private fun resolve(root: Path, relative: String): Path {
        require(safePath.matches(relative) && relative.split('/').none { it == "." || it == ".." })
        return root.resolve(relative)
    }

    private fun measure(path: Path, checkpoint: () -> Unit, links: Long = 1L): Entry {
        val before = fileStamp(path, links)
        val sha = MessageDigest.getInstance("SHA-256")
        var total = 0L
        Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                checkpoint()
                val count = input.read(buffer)
                if (count < 0) break
                check(count > 0)
                total += count
                check(total <= before.size())
                sha.update(buffer, 0, count)
            }
        }
        same(before, fileStamp(path, links))
        check(total == before.size())
        return Entry(total, HexFormat.of().formatHex(sha.digest()))
    }

    private fun fileStamp(path: Path, links: Long = 1L): BasicFileAttributes {
        val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(a.isRegularFile && a.fileKey() != null && a.size() in 0L..MAX_FILE &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == links && path.toRealPath() == path)
        return a
    }

    private fun same(a: BasicFileAttributes, b: BasicFileAttributes) {
        check(a.fileKey() == b.fileKey() && a.size() == b.size() && a.lastModifiedTime() == b.lastModifiedTime())
    }

    private fun key(path: Path): Any {
        val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(a.isDirectory && path.toRealPath() == path)
        return checkNotNull(a.fileKey())
    }

    private fun digest(bytes: ByteArray) = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun writeNew(path: Path, bytes: ByteArray) {
        FileChannel.open(path, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { channel ->
            val buffer = ByteBuffer.wrap(bytes)
            while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
            channel.force(true)
        }
    }

    private fun sync(path: Path) = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { it.force(true) }
}
