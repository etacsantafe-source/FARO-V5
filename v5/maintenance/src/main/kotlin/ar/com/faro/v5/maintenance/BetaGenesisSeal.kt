package ar.com.faro.v5.maintenance

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Inactive, closed genesis evidence only. No grants or activation. */
internal object BetaGenesisSeal {
    const val RECORD = "beta-genesis-seal-v1.bin"
    private const val DOMAIN = "FARO_BETA_GENESIS_SEAL_LINUX_DEV_V1"
    private const val PROFILE = "reality:16;commercial-evidence:2;web-evidence:2;auxiliary:4;workspace:4"
    private const val TAG = 32
    private const val MARKER = "generation-format-00000000000000000001.bin"
    private const val DESCRIPTOR = "descriptor-00000000000000000001.bin"
    private val members = GenerationStoreFiles.WORKSPACE_V2 + listOf(MARKER, DESCRIPTOR)
    data class Header(val source: String, val closed: String, val finished: Long) {
        init { require(source.matches(Regex("[0-9a-f]{64}")) && closed.matches(Regex("[0-9a-f]{64}")) && finished >= 0) }
    }
    data class Pin(val id: Sql16DevUnixIdentity, val key: Any)
    data class Member(val pin: Pin, val size: Long, val modified: String, val hash: String)
    data class Snapshot(val directories: Map<String, Pin>, val files: Map<String, Member>) {
        fun closedFingerprint(): String {
            val digest = MessageDigest.getInstance("SHA-256")
            GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
                digest.update(java.util.HexFormat.of().parseHex(files.getValue(name).hash))
            }
            return hex(digest.digest())
        }
    }
    private fun hex(bytes: ByteArray) = java.util.HexFormat.of().formatHex(bytes)
    fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun attrs(path: Path) = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
    private fun pin(path: Path, a: BasicFileAttributes): Pin {
        val u = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
        check(attrs(path).fileKey() == a.fileKey())
        return Pin(Sql16DevUnixIdentity((u.getValue("dev") as Number).toLong(), (u.getValue("ino") as Number).toLong()), checkNotNull(a.fileKey()))
    }
    private fun dirPin(path: Path, root: Path): Pin {
        check(path.toRealPath() == path && Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(root, NOFOLLOW_LINKS))
        val a = attrs(path)
        check(a.isDirectory && !a.isSymbolicLink)
        return pin(path, a)
    }
    private fun names(path: Path) = Files.newDirectoryStream(path).use { it.map { p -> p.fileName.toString() }.toSet() }
    private fun memberPin(dir: SecureDirectoryStream<Path>, stage: Path, leaf: Path): Pair<Pin, BasicFileAttributes> {
        val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
        val path = stage.resolve(leaf)
        check(a.isRegularFile && !a.isSymbolicLink && a.size() > 0 &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L &&
            Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(stage, NOFOLLOW_LINKS))
        return pin(path, a) to a
    }
    fun stagePath(root: Path, expected: BetaGenesisInstallRequest): Path =
        root.resolve("generations").resolve("generation-" + MaintenancePathIdentity.sha256Hex(expected.descriptor.generationId.value))

    /** All reads are relative to a pinned directory; no SQLite sidecars permitted. */
    fun capture(root: Path, expected: BetaGenesisInstallRequest, sync: Boolean = false,
        exactActiveNames: Set<String> = emptySet(), platform: BetaGenesisAndroidPlatform? = null): Snapshot {
        check(exactActiveNames.all { it == FileBetaGenesisFirstPointer.TEMP || it == FileBetaGenesisFirstPointer.FINAL })
        val stage = stagePath(root, expected)
        val dirs = linkedMapOf("root" to root, "bootstrap" to root.resolve("bootstrap"),
            "active" to root.resolve("bootstrap/active"), "generations" to stage.parent, "stage" to stage)
        val pins = dirs.mapValues { dirPin(it.value, root) }
        fun checkAndroidModes() {
            if (platform != null) check(dirs.values.all { Files.getPosixFilePermissions(it, NOFOLLOW_LINKS) ==
                java.nio.file.attribute.PosixFilePermissions.fromString("rwx------") })
        }
        fun fence() {
            checkAndroidModes()
            check(dirs.mapValues { dirPin(it.value, root) } == pins)
            check(names(root) == setOf("finance9-dev-root.lock", BetaGenesisNamespace.MARKER, "bootstrap", "generations"))
            check(names(dirs.getValue("bootstrap")) == setOf("active") && names(dirs.getValue("active")) == exactActiveNames)
            check(names(stage.parent) == setOf(stage.fileName.toString()) && names(stage) == members.toSet())
        }
        fence()
        val files = linkedMapOf<String, Member>()
        Files.newDirectoryStream(stage).use { raw ->
            check(raw is SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
            fun bound() {
                val a = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
                check(a.isDirectory && a.fileKey() == pins.getValue("stage").key)
                fence()
            }
            for (name in members) {
                bound()
                val leaf = Path.of(name)
                val (before, a) = memberPin(dir, stage, leaf)
                val digest = MessageDigest.getInstance("SHA-256")
                dir.newByteChannel(leaf, setOf<java.nio.file.OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                    check(ch.size() == a.size())
                    val buffer = ByteBuffer.allocate(8192)
                    var total = 0L
                    while (true) {
                        val n = ch.read(buffer)
                        if (n < 0) break
                        check(n > 0)
                        total += n
                        buffer.flip()
                        digest.update(buffer)
                        buffer.clear()
                    }
                    check(total == a.size() && ch.size() == a.size())
                    if (sync) { check(ch is FileChannel); ch.force(true) }
                }
                bound()
                val (after, b) = memberPin(dir, stage, leaf)
                check(before == after && a.size() == b.size() && a.lastModifiedTime() == b.lastModifiedTime())
                files[name] = Member(before, a.size(), a.lastModifiedTime().toString(), hex(digest.digest()))
            }
        }
        check(files.values.map { it.pin.id }.toSet().size == members.size)
        check(files.getValue(MARKER).hash == sha(GenerationFormatMarkerCodec.encode(expected.descriptor)))
        check(files.getValue(DESCRIPTOR).hash == sha(StorageGenerationDescriptorCodec.encode(expected.descriptor)))
        if (sync) dirs.values.toList().asReversed().forEach { p ->
            fence()
            syncGenesisDirectory(p, pins.getValue(dirs.entries.single { it.value == p }.key).id, platform)
        }
        fence()
        return Snapshot(pins, files)
    }

    /**
     * Historical seal decoder for the separately authenticated mutable phase.
     * The initial hashes/lengths/mtimes are decoded from the original MAC'd
     * body, NEVER synthesized from live database bytes. Current physical
     * identities and immutable marker/descriptor bytes must still match.
     */
    fun captureHistorical(root: Path, expected: BetaGenesisInstallRequest, prior: String, physicalPrior: String,
        bytes: ByteArray, platform: BetaGenesisAndroidPlatform): Pair<Header, Snapshot> {
        check(bytes.size in (TAG + 1)..BetaGenesisIntentCodec.MAX_BYTES)
        val body = bytes.copyOfRange(0, bytes.size - TAG)
        check(MessageDigest.isEqual(mac(body, platform.key), bytes.copyOfRange(body.size, bytes.size)))
        val stage = stagePath(root, expected)
        val dirs = linkedMapOf("root" to root, "bootstrap" to root.resolve("bootstrap"),
            "active" to root.resolve("bootstrap/active"), "generations" to stage.parent, "stage" to stage)
        val pins = dirs.mapValues { dirPin(it.value, root) }
        val stageNames = names(stage)
        val legal = GenerationStoreFiles.WORKSPACE_V2.flatMap { listOf(it + "-wal", it + "-shm") }.toSet()
        check(stageNames.containsAll(members) && (stageNames - members.toSet()).all { it in legal })
        val sidecars = stageNames - members.toSet()
        check(sidecars.filter { it.endsWith("-shm") }.all { it.removeSuffix("-shm") + "-wal" in sidecars })
        fun fence() {
            check(dirs.values.all { Files.getPosixFilePermissions(it, NOFOLLOW_LINKS) ==
                java.nio.file.attribute.PosixFilePermissions.fromString("rwx------") })
            check(dirs.mapValues { dirPin(it.value, root) } == pins)
            check(names(root) == setOf("finance9-dev-root.lock", BetaGenesisNamespace.MARKER, "bootstrap", "generations"))
            check(names(dirs.getValue("bootstrap")) == setOf("active") &&
                names(dirs.getValue("active")) == setOf(FileBetaGenesisFirstPointer.FINAL))
            check(names(stage.parent) == setOf(stage.fileName.toString()) && names(stage) == stageNames)
        }
        val history = DataInputStream(ByteArrayInputStream(body)).use { d ->
            d.requireGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_SEAL_ANDROID_DEV_V1", platform)
            check(d.readUTF() == PROFILE && d.readUTF() == prior && d.readUTF() == physicalPrior)
            check(d.readUTF() == expected.installationId && d.readUTF() == expected.operation.value &&
                d.readUTF() == expected.descriptor.generationId.value &&
                d.readUTF() == expected.descriptor.schemaSetFingerprint && d.readLong() == expected.descriptor.createdAtEpochMillis)
            val header = Header(d.readUTF(), d.readUTF(), d.readLong())
            for ((name, p) in pins) {
                check(d.readUTF() == name && Sql16DevUnixIdentity(d.readLong(), d.readLong()) == p.id)
            }
            val files = linkedMapOf<String, Member>()
            val physical = linkedSetOf<Sql16DevUnixIdentity>()
            physical.addAll(pins.values.map { it.id })
            check(physical.size == pins.size)
            Files.newDirectoryStream(stage).use { raw ->
                check(raw is SecureDirectoryStream<*>)
                @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
                fun bound() {
                    val a = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
                    check(a.isDirectory && a.fileKey() == pins.getValue("stage").key)
                    fence()
                }
                fun readIdentity(leaf: Path): Pair<Pin, BasicFileAttributes> {
                    val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
                    val path = stage.resolve(leaf)
                    check(a.isRegularFile && !a.isSymbolicLink && !Files.isSymbolicLink(path) &&
                        (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L &&
                        Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(stage, NOFOLLOW_LINKS))
                    return pin(path, a) to a
                }
                for (name in members) {
                    bound()
                    check(d.readUTF() == name)
                    val originalId = Sql16DevUnixIdentity(d.readLong(), d.readLong())
                    val historicSize = d.readLong()
                    val historicModified = d.readUTF()
                    val historicHash = d.readUTF()
                    check(historicSize > 0L && historicModified.isNotEmpty() && historicHash.matches(Regex("[0-9a-f]{64}")))
                    val leaf = Path.of(name)
                    val (current, a) = readIdentity(leaf)
                    check(current.id == originalId && physical.add(current.id) && a.size() > 0L)
                    if (name !in GenerationStoreFiles.WORKSPACE_V2) {
                        val expectedBytes = if (name == MARKER) GenerationFormatMarkerCodec.encode(expected.descriptor)
                            else StorageGenerationDescriptorCodec.encode(expected.descriptor)
                        check(a.size() == historicSize && a.size() == expectedBytes.size.toLong() &&
                            a.lastModifiedTime().toString() == historicModified && sha(expectedBytes) == historicHash)
                        dir.newByteChannel(leaf, setOf<java.nio.file.OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                            val b = ByteBuffer.allocate(expectedBytes.size)
                            check(ch.size() == historicSize)
                            while (b.hasRemaining()) check(ch.read(b) > 0)
                            check(ch.read(ByteBuffer.allocate(1)) == -1 && MessageDigest.isEqual(b.array(), expectedBytes))
                        }
                    }
                    bound()
                    val (after, attrs) = readIdentity(leaf)
                    check(after == current && attrs.size() == a.size() && attrs.lastModifiedTime() == a.lastModifiedTime())
                    files[name] = Member(current, historicSize, historicModified, historicHash)
                }
                for (name in sidecars.sorted()) {
                    bound()
                    val leaf = Path.of(name)
                    val (before, a) = readIdentity(leaf)
                    check(physical.add(before.id))
                    if (name.endsWith("-wal") && a.size() > 0) {
                        // An incomplete tail is left for SQLite recovery; never silently
                        // accept a foreign/non-WAL header or delete a sidecar.
                        check(a.size() >= 32L)
                        dir.newByteChannel(leaf, setOf<java.nio.file.OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                            val b = ByteBuffer.allocate(12)
                            while (b.hasRemaining()) check(ch.read(b) > 0)
                            b.flip()
                            check(b.int in setOf(0x377f0682, 0x377f0683) && b.int == 3007000)
                            val size = b.int
                            check(size in 512..65536 && (size and (size - 1)) == 0)
                        }
                    }
                    bound()
                    val (after, attrs) = readIdentity(leaf)
                    check(after == before && attrs.size() == a.size() && attrs.lastModifiedTime() == a.lastModifiedTime())
                }
            }
            check(d.read() == -1)
            header to Snapshot(pins, files)
        }
        fence()
        // Canonical re-encoding uses only authenticated historical content fields,
        // with observed original physical identities, not today's payload.
        check(MessageDigest.isEqual(bytes, encode(prior, physicalPrior, expected, history.first,
            history.second, platform.key, platform)))
        return history
    }

    private fun mac(body: ByteArray, key: SecretKey) = Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(body)
    fun encode(prior: String, physicalPrior: String, expected: BetaGenesisInstallRequest, header: Header, snapshot: Snapshot, key: SecretKey, platform: BetaGenesisAndroidPlatform? = null): ByteArray {
        check(prior.matches(Regex("[0-9a-f]{64}")) && header.finished >= expected.descriptor.createdAtEpochMillis &&
            snapshot.closedFingerprint() == header.closed)
        val body = ByteArrayOutputStream().use { out ->
            DataOutputStream(out).use { d ->
                d.writeGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_SEAL_ANDROID_DEV_V1", platform); d.writeUTF(PROFILE)
                d.writeUTF(prior); d.writeUTF(physicalPrior); d.writeUTF(expected.installationId); d.writeUTF(expected.operation.value)
                d.writeUTF(expected.descriptor.generationId.value); d.writeUTF(expected.descriptor.schemaSetFingerprint)
                d.writeLong(expected.descriptor.createdAtEpochMillis)
                d.writeUTF(header.source); d.writeUTF(header.closed); d.writeLong(header.finished)
                for ((name, pin) in snapshot.directories) {
                    d.writeUTF(name); d.writeLong(pin.id.device); d.writeLong(pin.id.inode)
                }
                for ((name, member) in snapshot.files) {
                    d.writeUTF(name); d.writeLong(member.pin.id.device); d.writeLong(member.pin.id.inode)
                    d.writeLong(member.size); d.writeUTF(member.modified); d.writeUTF(member.hash)
                }
            }
            out.toByteArray()
        }
        check(body.size in 1..(BetaGenesisIntentCodec.MAX_BYTES - TAG))
        return body + mac(body, key)
    }

    /** Authenticates before parsing. Re-encoding against a new capture checks every byte,
     * including exact names/ordering/identities and rejects any trailing or unknown field. */
    fun authenticate(bytes: ByteArray, prior: String, physicalPrior: String, expected: BetaGenesisInstallRequest, snapshot: Snapshot, key: SecretKey, platform: BetaGenesisAndroidPlatform? = null): Header {
        check(bytes.size in (TAG + 1)..BetaGenesisIntentCodec.MAX_BYTES)
        val body = bytes.copyOfRange(0, bytes.size - TAG)
        check(MessageDigest.isEqual(mac(body, key), bytes.copyOfRange(body.size, bytes.size)))
        val header = DataInputStream(ByteArrayInputStream(body)).use { d ->
            d.requireGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_SEAL_ANDROID_DEV_V1", platform)
            check(d.readUTF() == PROFILE && d.readUTF() == prior && d.readUTF() == physicalPrior)
            check(d.readUTF() == expected.installationId && d.readUTF() == expected.operation.value &&
                d.readUTF() == expected.descriptor.generationId.value && d.readUTF() == expected.descriptor.schemaSetFingerprint &&
                d.readLong() == expected.descriptor.createdAtEpochMillis)
            Header(d.readUTF(), d.readUTF(), d.readLong())
        }
        check(MessageDigest.isEqual(bytes, encode(prior, physicalPrior, expected, header, snapshot, key, platform)))
        return header
    }
}
