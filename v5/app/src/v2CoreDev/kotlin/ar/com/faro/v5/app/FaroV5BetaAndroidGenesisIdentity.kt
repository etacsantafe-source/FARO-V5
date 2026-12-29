package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import android.system.OsConstants
import ar.com.faro.v5.maintenance.BetaGenesisInstallRequest
import ar.com.faro.v5.maintenance.BetaGenesisAndroidIdentityCodec
import ar.com.faro.v5.maintenance.BetaGenesisAndroidPlatform
import ar.com.faro.v5.maintenance.BetaGenesisAlphaFinancePlatform
import ar.com.faro.v5.maintenance.Sql16DevUnixIdentity
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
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
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Platform identity, NOT a genesis database factory or a domain permission.
 * Only the isolated API35 DEV lane can explicitly create or reopen it. */
internal object FaroV5BetaAndroidGenesisIdentity {
    private const val PROVIDER = "AndroidKeyStore"
    private const val HOST = "ar.com.faro.alpha.v2coredev"
    private const val ALPHA_HOST = "ar.com.faro.alpha.productbeta"
    private const val ALPHA_CERT = "341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282"
    internal const val RECORD = "beta-android-platform-identity-v1.bin"
    private const val MAX_BYTES = 8192
    private val dirMode = PosixFilePermissions.fromString("rwx------")
    private val fileMode = PosixFilePermissions.fromString("rw-------")

    internal class Evidence internal constructor(
        val request: BetaGenesisInstallRequest, val container: Path, val parent: Path, val anchor: Path,
        val uid: Int, val packageName: String, val signerSha256: String,
        val identitySha256: String, val key: SecretKey,
    ) {
        val expectedRoot: Path get() = parent.resolve("faro-beta-genesis-" + request.installationId)
    }

    private data class Host(val uid: Int, val packageName: String, val cert: String, val base: Path, val alpha: Boolean)
    private data class Pin(val identity: Sql16DevUnixIdentity, val fileKey: Any)
    private data class Layout(val container: Path, val parent: Path, val anchor: Path,
        val basePin: Pin, val containerPin: Pin, val parentPin: Pin, val anchorPin: Pin)

    internal fun alias(expected: BetaGenesisInstallRequest): String = BetaGenesisAndroidIdentityCodec.alias(expected)
    private fun hex(bytes: ByteArray) = java.util.HexFormat.of().formatHex(bytes)
    private fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun attrs(p: Path) = Files.readAttributes(p, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
    private fun names(p: Path) = Files.newDirectoryStream(p).use { it.map { q -> q.fileName.toString() }.toSet() }

    @Suppress("DEPRECATION")
    private fun host(context: Context, fresh: Boolean, alpha: Boolean): Host {
        val app = context.applicationContext
        val debug = (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        check(Build.VERSION.SDK_INT == 35 && app.packageName == (if (alpha) ALPHA_HOST else HOST) &&
            app.applicationInfo.uid == Process.myUid() && debug == !alpha &&
            !FaroV5HostCertification.V2_ACTIVE_ENABLED) { "Beta Android platform host/profile denied" }
        val data = Path.of(app.applicationInfo.dataDir).toRealPath()
        val candidate = data.resolve("no_backup")
        if (!fresh) check(Files.isDirectory(candidate, NOFOLLOW_LINKS))
        val base = app.noBackupFilesDir.toPath().toRealPath()
        check(base == candidate && Files.getOwner(base, NOFOLLOW_LINKS) == Files.getOwner(data, NOFOLLOW_LINKS))
        directoryPin(base, app.applicationInfo.uid, exactPrivate = false)
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signers = checkNotNull(info.signingInfo).apkContentsSigners
        check(signers.size == 1)
        val signer = sha(signers.single().toByteArray())
        check(!alpha || signer == ALPHA_CERT) { "Stable Alpha signer required" }
        return Host(app.applicationInfo.uid, app.packageName, signer, base, alpha)
    }

    private fun container(host: Host, expected: BetaGenesisInstallRequest) =
        host.base.resolve((if (host.alpha) "faro-alpha-finance-platform-" else "faro-beta-platform-dev-") + expected.installationId)

    private fun pin(path: Path, a: BasicFileAttributes, uid: Int, directory: Boolean, exactPrivate: Boolean = true): Pin {
        val s = Os.lstat(path.toString())
        check(s.st_uid == uid && path.toRealPath() == path &&
            (if (directory) a.isDirectory && OsConstants.S_ISDIR(s.st_mode) else a.isRegularFile && OsConstants.S_ISREG(s.st_mode)) &&
            !a.isSymbolicLink)
        if (!directory) check(s.st_nlink == 1L && (s.st_mode and 511) == 384)
        else if (exactPrivate) check((s.st_mode and 511) == 448)
        else check((s.st_mode and 2) == 0 && ((s.st_mode and 16) == 0 || s.st_gid == uid))
        // OS no_backup may be 0771 for the app's own UID/GID (AOSP ContextImpl).
        // Every new identity directory above still requires exact 0700.
        check(attrs(path).fileKey() == a.fileKey())
        return Pin(Sql16DevUnixIdentity(s.st_dev, s.st_ino), checkNotNull(a.fileKey()))
    }

    private fun directoryPin(p: Path, uid: Int, exactPrivate: Boolean = true) = pin(p, attrs(p), uid, true, exactPrivate)

    private fun layout(host: Host, expected: BetaGenesisInstallRequest, withRecord: Boolean): Layout {
        val c = container(host, expected)
        val p = c.resolve("root-parent")
        val a = c.resolve("independent-anchor")
        val before = Layout(c, p, a, directoryPin(host.base, host.uid, false),
            directoryPin(c, host.uid), directoryPin(p, host.uid), directoryPin(a, host.uid))
        check(names(c) == setOf("root-parent", "independent-anchor") + (if (withRecord) setOf(RECORD) else emptySet()))
        // Parent may later contain exactly its own reserved root. No folder adoption:
        // the actual genesis custodian must authenticate that root independently.
        val children = names(p)
        check(children.isEmpty() || children == setOf("faro-beta-genesis-" + expected.installationId))
        check(before == Layout(c, p, a, directoryPin(host.base, host.uid, false),
            directoryPin(c, host.uid), directoryPin(p, host.uid), directoryPin(a, host.uid)))
        return before
    }

    private fun bound(dir: SecureDirectoryStream<Path>, host: Host, expected: BetaGenesisInstallRequest,
        expectedLayout: Layout, withRecord: Boolean) {
        val a = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
        check(a.isDirectory && a.fileKey() == expectedLayout.containerPin.fileKey &&
            layout(host, expected, withRecord) == expectedLayout)
    }

    private fun syncDir(p: Path, expected: Pin, uid: Int, exactPrivate: Boolean = true) {
        check(directoryPin(p, uid, exactPrivate) == expected)
        // O_DIRECTORY is native-only, not in the public Android SDK. O_NOFOLLOW +
        // read-only/nonblocking open and the exact directory fstat below keep the same fence.
        val fd = Os.open(p.toString(), OsConstants.O_RDONLY or OsConstants.O_NONBLOCK or
            OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC, 0)
        try {
            val s = Os.fstat(fd)
            check(s.st_uid == uid && s.st_dev == expected.identity.device && s.st_ino == expected.identity.inode &&
                OsConstants.S_ISDIR(s.st_mode))
            Os.fsync(fd)
        } finally { Os.close(fd) }
        check(directoryPin(p, uid, exactPrivate) == expected)
    }

    private fun keys() = KeyStore.getInstance(PROVIDER).apply { load(null) }
    private fun profileAlias(expected: BetaGenesisInstallRequest, alpha: Boolean): String =
        if (alpha) BetaGenesisAndroidIdentityCodec.alphaAlias(expected) else alias(expected)

    private fun existingKey(expected: BetaGenesisInstallRequest, alpha: Boolean): SecretKey {
        val key = keys().getKey(profileAlias(expected, alpha), null) as? SecretKey
        checkNotNull(key) { "Existing non-exportable Android genesis key unavailable" }
        check(key.algorithm.equals("HmacSHA256", ignoreCase = true) && key.encoded == null)
        return key
    }

    private fun bytes(host: Host, expected: BetaGenesisInstallRequest, layout: Layout, recordPin: Pin, key: SecretKey): ByteArray =
        if (host.alpha) BetaGenesisAndroidIdentityCodec.encodeAlpha(host.packageName, host.uid, host.cert,
            expected, layout.basePin.identity, layout.containerPin.identity, layout.parentPin.identity,
            layout.anchorPin.identity, recordPin.identity, key)
        else BetaGenesisAndroidIdentityCodec.encode(host.packageName, host.uid, host.cert, expected, layout.basePin.identity,
            layout.containerPin.identity, layout.parentPin.identity, layout.anchorPin.identity, recordPin.identity, key)

    /** Authentic original B3A record and host, not an arbitrary storage path. */
    internal fun platformDev(context: Context, expected: BetaGenesisInstallRequest): BetaGenesisAndroidPlatform {
        val app = context.applicationContext
        val e = verifyExistingDev(app, expected)
        return BetaGenesisAndroidPlatform.authenticateDev(expected, e.parent, e.anchor, e.packageName, e.uid,
            e.signerSha256, e.identitySha256, e.key, verifyLiveHost = {
                val live = verifyExistingDev(app, expected)
                check(live.identitySha256 == e.identitySha256 && live.uid == e.uid &&
                    live.packageName == e.packageName && live.signerSha256 == e.signerSha256 &&
                    live.parent == e.parent && live.anchor == e.anchor)
            }, directorySync = { directory, pin ->
                val observed = directoryPin(directory, e.uid)
                check(observed.identity == pin)
                syncDir(directory, observed, e.uid)
            }, publisher = FaroV5Sql16AndroidNoReplace.forBetaGenesisDev(app, expected))
    }

    internal fun platformAlphaFinance(context: Context, expected: BetaGenesisInstallRequest): BetaGenesisAlphaFinancePlatform {
        val app = context.applicationContext
        val e = verifyExistingAlphaFinance(app, expected)
        return BetaGenesisAndroidPlatform.authenticateAlphaFinance(expected, e.parent, e.anchor, e.packageName, e.uid,
            e.signerSha256, e.identitySha256, e.key, verifyLiveHost = {
                val live = verifyExistingAlphaFinance(app, expected)
                check(live.identitySha256 == e.identitySha256 && live.uid == e.uid &&
                    live.packageName == e.packageName && live.signerSha256 == e.signerSha256 &&
                    live.parent == e.parent && live.anchor == e.anchor)
            }, directorySync = { directory, pin ->
                val observed = directoryPin(directory, e.uid)
                check(observed.identity == pin)
                syncDir(directory, observed, e.uid)
            }, publisher = FaroV5Sql16AndroidNoReplace.forAlphaFinanceGenesis(app, expected))
    }

    /** Host admission only; does not create or read any owner store. */
    internal fun requireAlphaFinanceHost(context: Context) { host(context, true, true) }

    internal enum class FixturePoint { AFTER_FRESH_CONTAINER, AFTER_KEY, AFTER_RECORD }
    /** Explicit one-shot. Never called on missing data by a launcher. */
    internal fun createFreshDev(context: Context, expected: BetaGenesisInstallRequest,
        fixtureFault: (FixturePoint) -> Unit = {}): Evidence = createFreshBound(context, expected, false, fixtureFault)

    internal fun createFreshAlphaFinance(context: Context, expected: BetaGenesisInstallRequest): Evidence =
        createFreshBound(context, expected, true) {}

    private fun createFreshBound(context: Context, expected: BetaGenesisInstallRequest, alpha: Boolean,
        fixtureFault: (FixturePoint) -> Unit): Evidence {
        val h = host(context, true, alpha)
        val basePin = directoryPin(h.base, h.uid, false)
        val c = container(h, expected)
        check(Files.notExists(c, NOFOLLOW_LINKS) && !keys().containsAlias(profileAlias(expected, alpha)))
        Files.createDirectory(c, PosixFilePermissions.asFileAttribute(dirMode))
        check(directoryPin(h.base, h.uid, false) == basePin)
        val cPin = directoryPin(c, h.uid)
        fixtureFault(FixturePoint.AFTER_FRESH_CONTAINER)
        Files.createDirectory(c.resolve("root-parent"), PosixFilePermissions.asFileAttribute(dirMode))
        Files.createDirectory(c.resolve("independent-anchor"), PosixFilePermissions.asFileAttribute(dirMode))
        val layout = layout(h, expected, false)
        check(layout.basePin == basePin && layout.containerPin == cPin &&
            names(layout.parent).isEmpty() && names(layout.anchor).isEmpty())
        syncDir(c, cPin, h.uid); syncDir(h.base, basePin, h.uid, false)
        check(!keys().containsAlias(profileAlias(expected, alpha)))
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVIDER).apply {
            init(KeyGenParameterSpec.Builder(profileAlias(expected, alpha), KeyProperties.PURPOSE_SIGN).setKeySize(256).build())
        }.generateKey()
        val key = existingKey(expected, alpha)
        fixtureFault(FixturePoint.AFTER_KEY)
        Files.newDirectoryStream(c).use { raw ->
            check(raw is SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
            bound(dir, h, expected, layout, false)
            val leaf = Path.of(RECORD)
            dir.newByteChannel(leaf, setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
                PosixFilePermissions.asFileAttribute(fileMode)).use { channel ->
                check(channel is FileChannel)
                bound(dir, h, expected, layout, true)
                val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
                val record = pin(c.resolve(leaf), a, h.uid, false)
                val buffer = ByteBuffer.wrap(bytes(h, expected, layout, record, key))
                while (buffer.hasRemaining()) check(channel.write(buffer) > 0)
                channel.force(true)
                check(pin(c.resolve(leaf), attrs(c.resolve(leaf)), h.uid, false) == record)
            }
            bound(dir, h, expected, layout, true)
        }
        syncDir(c, layout.containerPin, h.uid); syncDir(h.base, layout.basePin, h.uid, false)
        fixtureFault(FixturePoint.AFTER_RECORD)
        return verifyExistingBound(context, expected, alpha)
    }

    /** Strict readback: absent key/record/dirs or replacement is a denial. */
    internal fun verifyExistingDev(context: Context, expected: BetaGenesisInstallRequest): Evidence =
        verifyExistingBound(context, expected, false)

    internal fun verifyExistingAlphaFinance(context: Context, expected: BetaGenesisInstallRequest): Evidence =
        verifyExistingBound(context, expected, true)

    private fun verifyExistingBound(context: Context, expected: BetaGenesisInstallRequest, alpha: Boolean): Evidence {
        val h = host(context, false, alpha)
        val l = layout(h, expected, true)
        val key = existingKey(expected, alpha)
        val recordBytes = Files.newDirectoryStream(l.container).use { raw ->
            check(raw is SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
            bound(dir, h, expected, l, true)
            val leaf = Path.of(RECORD)
            val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
            val record = pin(l.container.resolve(leaf), a, h.uid, false)
            check(a.size() in 33L..MAX_BYTES.toLong())
            val observed = dir.newByteChannel(leaf, setOf<OpenOption>(READ, NOFOLLOW_LINKS)).use { channel ->
                val buffer = ByteBuffer.allocate(a.size().toInt())
                check(channel.size() == a.size())
                while (buffer.hasRemaining()) check(channel.read(buffer) > 0)
                check(channel.read(ByteBuffer.allocate(1)) == -1)
                buffer.array()
            }
            bound(dir, h, expected, l, true)
            val after = attrs(l.container.resolve(leaf))
            check(pin(l.container.resolve(leaf), after, h.uid, false) == record && after.size() == a.size() &&
                after.lastModifiedTime() == a.lastModifiedTime() && MessageDigest.isEqual(observed, bytes(h, expected, l, record, key))) { "Android genesis identity authentication failed" }
            observed
        }
        return Evidence(expected, l.container, l.parent, l.anchor, h.uid, h.packageName, h.cert, sha(recordBytes), key)
    }

    internal fun verifyTransportRoot(context: Context, expected: BetaGenesisInstallRequest, active: Path): Evidence =
        verifyTransportBound(verifyExistingDev(context, expected), active)

    internal fun verifyAlphaFinanceTransportRoot(context: Context, expected: BetaGenesisInstallRequest, active: Path): Evidence =
        verifyTransportBound(verifyExistingAlphaFinance(context, expected), active)

    private fun verifyTransportBound(evidence: Evidence, active: Path): Evidence {
        val root = evidence.expectedRoot
        check(active == root.resolve("bootstrap/active"))
        directoryPin(root, evidence.uid)
        directoryPin(root.resolve("bootstrap"), evidence.uid)
        directoryPin(active, evidence.uid)
        return evidence
    }
}
