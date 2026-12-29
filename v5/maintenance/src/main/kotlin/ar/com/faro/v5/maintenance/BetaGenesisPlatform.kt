package ar.com.faro.v5.maintenance

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

/** B3A canonical format, shared by the original Android writer and independent proof verifier.
 * Positional encoding is unchanged. This encoding alone is not authority. */
object BetaGenesisAndroidIdentityCodec {
    private const val DOMAIN = "FARO_BETA_ANDROID_PLATFORM_IDENTITY_DEV_V1"
    fun alias(expected: BetaGenesisInstallRequest) = "faro_beta_android_dev_v1_" + expected.installationId
    fun alphaAlias(expected: BetaGenesisInstallRequest) = "faro_alpha_finance_v1_" + expected.installationId

    fun encode(packageName: String, uid: Int, signer: String, request: BetaGenesisInstallRequest,
        base: Sql16DevUnixIdentity, container: Sql16DevUnixIdentity, parent: Sql16DevUnixIdentity,
        anchor: Sql16DevUnixIdentity, record: Sql16DevUnixIdentity, key: SecretKey): ByteArray =
        encodeBound(DOMAIN, alias(request), packageName, uid, signer, request, base, container, parent, anchor, record, key)

    fun encodeAlpha(packageName: String, uid: Int, signer: String, request: BetaGenesisInstallRequest,
        base: Sql16DevUnixIdentity, container: Sql16DevUnixIdentity, parent: Sql16DevUnixIdentity,
        anchor: Sql16DevUnixIdentity, record: Sql16DevUnixIdentity, key: SecretKey): ByteArray =
        encodeBound("FARO_ALPHA_FINANCE_ANDROID_PLATFORM_IDENTITY_V1", alphaAlias(request), packageName, uid,
            signer, request, base, container, parent, anchor, record, key)

    private fun encodeBound(domain: String, alias: String, packageName: String, uid: Int, signer: String,
        request: BetaGenesisInstallRequest, base: Sql16DevUnixIdentity, container: Sql16DevUnixIdentity,
        parent: Sql16DevUnixIdentity, anchor: Sql16DevUnixIdentity, record: Sql16DevUnixIdentity,
        key: SecretKey): ByteArray {
        val body = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeUTF(domain); d.writeUTF(packageName); d.writeInt(uid); d.writeUTF(signer)
                d.writeUTF(request.installationId); d.writeUTF(request.operation.value)
                d.writeUTF(request.descriptor.generationId.value); d.writeUTF(request.descriptor.schemaSetFingerprint)
                d.writeLong(request.descriptor.createdAtEpochMillis)
                d.writeUTF(alias)
                for ((name, pin) in listOf("base" to base, "container" to container,
                    "parent" to parent, "anchor" to anchor, "record" to record)) {
                    d.writeUTF(name); d.writeLong(pin.device); d.writeLong(pin.inode)
                }
            }
            b.toByteArray()
        }
        check(body.size in 1..(BetaGenesisIntentCodec.MAX_BYTES - 32))
        return body + Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(body)
    }
}

/** Actual Android host supplies its already checked identity, key and narrow OS ports.
 * Only authentication of the original physical record constructs a proof.
 * In-process cooperative DEV boundary, not a hardware antirollback promise or owner grant. */
class BetaGenesisAndroidPlatform private constructor(
    val request: BetaGenesisInstallRequest,
    val parent: Path,
    val anchor: Path,
    private val base: Path,
    private val container: Path,
    private val packageName: String,
    private val uid: Int,
    private val signer: String,
    internal val key: SecretKey,
    val identitySha256: String,
    private val original: ByteArray,
    private val initialPins: List<Physical>,
    private val verifyLiveHost: () -> Unit,
    private val directorySync: (Path, Sql16DevUnixIdentity) -> Unit,
    private val publisher: Sql16DevNoReplacePublisher,
    private val alpha: Boolean,
) {
    val root: Path get() = parent.resolve(BetaGenesisNamespace.PREFIX + request.installationId)
    internal val isAlphaFinance: Boolean get() = alpha

    private data class Physical(val identity: Sql16DevUnixIdentity, val fileKey: Any)
    private data class Record(val pins: List<Physical>, val bytes: ByteArray)

    internal fun requireCurrent(expectedParent: Path = parent, expectedAnchor: Path = anchor,
        expected: BetaGenesisInstallRequest = request) {
        check(expectedParent == parent && expectedAnchor == anchor && expected == request)
        verifyLiveHost()
        val observed = readRecord(base, container, parent, anchor, packageName, uid, signer, request, key, alpha)
        check(observed.pins == initialPins && MessageDigest.isEqual(observed.bytes, original) &&
            BetaGenesisSeal.sha(observed.bytes) == identitySha256) { "Android genesis platform identity changed" }
    }

    internal fun sync(path: Path, identity: Sql16DevUnixIdentity) {
        requireCurrent()
        check(path == parent || path == anchor || path == root || path == root.resolve("bootstrap") ||
            path == root.resolve("bootstrap/active") || path == root.resolve("generations") ||
            path == BetaGenesisSeal.stagePath(root, request))
        val before = physical(path, uid, true, true)
        check(before.identity == identity)
        directorySync(path, identity)
        check(physical(path, uid, true, true) == before)
        requireCurrent()
    }

    internal fun publish(active: Path, dir: Sql16DevUnixIdentity, source: Sql16DevUnixIdentity) {
        requireCurrent()
        check(active == root.resolve("bootstrap/active"))
        check(physical(active, uid, true, true).identity == dir)
        check(publisher.publish(active, dir, FileBetaGenesisFirstPointer.TEMP, source,
            FileBetaGenesisFirstPointer.FINAL) == Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED)
        requireCurrent()
    }

    companion object {
        private const val RECORD = "beta-android-platform-identity-v1.bin"
        private val directoryMode = PosixFilePermissions.fromString("rwx------")
        private val fileMode = PosixFilePermissions.fromString("rw-------")

        fun authenticateDev(request: BetaGenesisInstallRequest, parent: Path, anchor: Path,
            packageName: String, uid: Int, signerSha256: String, expectedIdentitySha256: String,
            key: SecretKey, verifyLiveHost: () -> Unit,
            directorySync: (Path, Sql16DevUnixIdentity) -> Unit,
            publisher: Sql16DevNoReplacePublisher): BetaGenesisAndroidPlatform =
            authenticateBound(request, parent, anchor, packageName, uid, signerSha256, expectedIdentitySha256,
                key, verifyLiveHost, directorySync, publisher, false)

        /** Alpha proof cannot be passed as a DEV platform to unrelated owner factories. */
        fun authenticateAlphaFinance(request: BetaGenesisInstallRequest, parent: Path, anchor: Path,
            packageName: String, uid: Int, signerSha256: String, expectedIdentitySha256: String,
            key: SecretKey, verifyLiveHost: () -> Unit,
            directorySync: (Path, Sql16DevUnixIdentity) -> Unit,
            publisher: Sql16DevNoReplacePublisher): BetaGenesisAlphaFinancePlatform =
            BetaGenesisAlphaFinancePlatform(authenticateBound(request, parent, anchor, packageName, uid,
                signerSha256, expectedIdentitySha256, key, verifyLiveHost, directorySync, publisher, true))

        private fun authenticateBound(request: BetaGenesisInstallRequest, parent: Path, anchor: Path,
            packageName: String, uid: Int, signerSha256: String, expectedIdentitySha256: String,
            key: SecretKey, verifyLiveHost: () -> Unit,
            directorySync: (Path, Sql16DevUnixIdentity) -> Unit,
            publisher: Sql16DevNoReplacePublisher, alpha: Boolean): BetaGenesisAndroidPlatform {
            verifyLiveHost()
            val container = checkNotNull(parent.parent)
            val base = checkNotNull(container.parent)
            val observed = readRecord(base, container, parent, anchor, packageName, uid, signerSha256, request, key, alpha)
            check(BetaGenesisSeal.sha(observed.bytes) == expectedIdentitySha256)
            return BetaGenesisAndroidPlatform(request, parent, anchor, base, container, packageName, uid,
                signerSha256, key, expectedIdentitySha256, observed.bytes.clone(), observed.pins.toList(),
                verifyLiveHost, directorySync, publisher, alpha).also { it.requireCurrent() }
        }

        private fun attrs(p: Path) = Files.readAttributes(p, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        private fun physical(p: Path, uid: Int, dir: Boolean, exact: Boolean): Physical {
            val a = attrs(p)
            check(p == p.toAbsolutePath().normalize() && p.toRealPath() == p && !a.isSymbolicLink)
            val u = Files.readAttributes(p, "unix:dev,ino,uid,gid,mode,nlink", NOFOLLOW_LINKS)
            check((u.getValue("uid") as Number).toInt() == uid)
            if (dir) {
                check(a.isDirectory)
                if (exact) check(Files.getPosixFilePermissions(p, NOFOLLOW_LINKS) == directoryMode)
                else {
                    val mode = (u.getValue("mode") as Number).toInt()
                    check((mode and 2) == 0 && ((mode and 16) == 0 || (u.getValue("gid") as Number).toInt() == uid))
                }
            } else check(a.isRegularFile && (u.getValue("nlink") as Number).toLong() == 1L &&
                Files.getPosixFilePermissions(p, NOFOLLOW_LINKS) == fileMode)
            check(attrs(p).fileKey() == a.fileKey())
            return Physical(Sql16DevUnixIdentity((u.getValue("dev") as Number).toLong(),
                (u.getValue("ino") as Number).toLong()), checkNotNull(a.fileKey()))
        }

        private fun names(p: Path) = Files.newDirectoryStream(p).use { it.map { q -> q.fileName.toString() }.toSet() }
        private fun readRecord(base: Path, container: Path, parent: Path, anchor: Path,
            pkg: String, uid: Int, signer: String, request: BetaGenesisInstallRequest, key: SecretKey,
            alpha: Boolean): Record {
            val expectedHost = if (alpha) "ar.com.faro.alpha.productbeta" else "ar.com.faro.alpha.v2coredev"
            check(System.getProperty("java.vm.name").contains("Dalvik", ignoreCase = true) &&
                pkg == expectedHost && uid > 0 && signer.matches(Regex("[0-9a-f]{64}")) &&
                (!alpha || signer == "341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282") &&
                key.algorithm.equals("HmacSHA256", true) && key.encoded == null &&
                key.javaClass.name.startsWith("android.security.keystore")) { "Real profile-bound Android Keystore required" }
            val prefix = if (alpha) "faro-alpha-finance-platform-" else "faro-beta-platform-dev-"
            check(base.fileName.toString() == "no_backup" &&
                container == base.resolve(prefix + request.installationId) &&
                parent == container.resolve("root-parent") && anchor == container.resolve("independent-anchor"))
            val record = container.resolve(RECORD)
            fun pins() = listOf(physical(base, uid, true, false), physical(container, uid, true, true),
                physical(parent, uid, true, true), physical(anchor, uid, true, true), physical(record, uid, false, true))
            val before = pins()
            check(before.map { it.identity }.toSet().size == 5)
            check(names(container) == setOf("root-parent", "independent-anchor", RECORD))
            val children = names(parent)
            check(children.isEmpty() || children == setOf(BetaGenesisNamespace.PREFIX + request.installationId))
            val bytes = Files.newDirectoryStream(container).use { raw ->
                check(raw is SecureDirectoryStream<*>)
                @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
                val a = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
                check(a.fileKey() == before[1].fileKey && a.isDirectory)
                val leaf = Path.of(RECORD)
                val r = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
                check(r.fileKey() == before[4].fileKey && r.size() in 33L..BetaGenesisIntentCodec.MAX_BYTES.toLong())
                val content = dir.newByteChannel(leaf, setOf<java.nio.file.OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                    val b = ByteBuffer.allocate(r.size().toInt())
                    check(ch.size() == r.size())
                    while (b.hasRemaining()) check(ch.read(b) > 0)
                    check(ch.read(ByteBuffer.allocate(1)) == -1 && ch.size() == r.size())
                    b.array()
                }
                val after = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
                check(after.fileKey() == r.fileKey() && after.size() == r.size() && after.lastModifiedTime() == r.lastModifiedTime())
                content
            }
            check(pins() == before)
            val expected = if (alpha)
                BetaGenesisAndroidIdentityCodec.encodeAlpha(pkg, uid, signer, request, before[0].identity,
                    before[1].identity, before[2].identity, before[3].identity, before[4].identity, key)
            else BetaGenesisAndroidIdentityCodec.encode(pkg, uid, signer, request, before[0].identity,
                before[1].identity, before[2].identity, before[3].identity, before[4].identity, key)
            check(MessageDigest.isEqual(bytes, expected)) { "Android platform record MAC or physical identity mismatch" }
            return Record(before, bytes)
        }
    }
}

/** Alpha capability is confined to the typed enrollment and material APIs. No raw DEV proof or store handle. */
class BetaGenesisAlphaFinancePlatform internal constructor(internal val protectedPlatform: BetaGenesisAndroidPlatform) {
    val request: BetaGenesisInstallRequest get() = protectedPlatform.request
    val identitySha256: String get() = protectedPlatform.identitySha256
}

/** Linux byte compatibility; Android domains include the original B3A digest. */
internal fun java.io.DataOutputStream.writeGenesisDomain(linux: String, android: String, platform: BetaGenesisAndroidPlatform?) {
    writeUTF(if (platform == null) linux else android)
    if (platform != null) writeUTF(platform.identitySha256)
}

internal fun java.io.DataInputStream.requireGenesisDomain(linux: String, android: String, platform: BetaGenesisAndroidPlatform?) {
    check(readUTF() == (if (platform == null) linux else android))
    if (platform != null) check(readUTF() == platform.identitySha256)
}

internal fun syncGenesisDirectory(path: Path, identity: Sql16DevUnixIdentity, platform: BetaGenesisAndroidPlatform?) {
    if (platform == null) java.nio.channels.FileChannel.open(path, READ, NOFOLLOW_LINKS).use { it.force(true) }
    else platform.sync(path, identity)
}
