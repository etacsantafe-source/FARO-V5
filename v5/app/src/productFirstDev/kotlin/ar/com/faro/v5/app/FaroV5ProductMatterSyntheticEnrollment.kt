package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import android.os.Process
import android.util.Log
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipInputStream
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** This setup is independent of owner confirmation and never grants access to business data. */
internal object FaroV5ProductMatterSyntheticEnrollment {
    const val ROOT = Sql16DevSyntheticEnrollment.PRODUCT_MATTER_ROOT
    const val RECORD = "faro-p0c-matter-enrollment-v1.receipt"
    private const val LOCK = "faro-p0c-matter-enrollment-v1.lock"
    private const val KEY = "faro.product.p0c.matter.enrollment.v1"
    private const val ASSET = "faro-product-matter-enrollment"
    private const val PURPOSE = "FARO_PRODUCT_MATTER_ENROLLMENT_V1"
    private const val MAX_ZIP = 16 * 1024 * 1024
    private val HEX = Regex("[a-f0-9]{64}")
    private val PART = Regex("[a-zA-Z0-9._-]{1,140}")
    private val gate = SingleProcessMaterialWriteGate()
    private val directoryMode = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))

    private class Manifest(val expected: Sql16DevSyntheticEnrollment.Expected, val bundle: String, val digest: String)

    fun isOffered(context: Context): Boolean = isolated(context) &&
        runCatching { context.assets.open("$ASSET.properties").use { it.read() } >= 0 }.getOrDefault(false)

    /** One explicit foreground gesture for this surface, one bounded read. The technical enrollment is not a grant. */
    @Synchronized
    fun read(context: Context, ids: List<String>, live: () -> Boolean): List<Sql16DevSyntheticEnrollment.Deadline>? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live() || ids.isEmpty() || ids.distinct().size != ids.size ||
            ids.any { it !in Sql16DevSyntheticEnrollment.productMatterIds }) return null
        var stage = "enrollment"
        return runCatching {
            val app = context.applicationContext
            setup(app, live) { stage = "enrollment/$it" }
            stage = "installation verification"
            authenticated(app, live) { root, expected, pin, owner ->
                stage = "pinned Matter read"
                Sql16DevSyntheticEnrollment.readProductMatters(root, owner, expected, pin, ids, live)
            }
        }.onFailure {
            // DEV diagnostic only: no exception details, file names, owner data or secrets.
            val trace = it.stackTrace.filter { frame -> frame.className.startsWith("ar.com.faro.v5.") }
                .take(6).joinToString(" > ") { frame ->
                    "${frame.className.substringAfterLast('.')}.${frame.methodName}:${frame.lineNumber}"
                }
            Log.w("FaroP0CMatter", "Matter unavailable at $stage (${it.javaClass.simpleName}); gesture alive=${live()}; $trace")
        }.getOrNull()?.takeIf { live() }
    }

    /** Called only by the newly confirmed Asuntos destination's own live token. */
    @Synchronized
    fun readDetails(context: Context, live: () -> Boolean): Sql16DevSyntheticEnrollment.ProductMatterSnapshot? =
        details(context, live, true)

    /** Revalidate the same disclosure without provisioning or refreshing a revoked grant. */
    @Synchronized
    fun verifyDetails(context: Context, expectedSnapshot: Sql16DevSyntheticEnrollment.ProductMatterSnapshot,
        live: () -> Boolean): Boolean = details(context, live, false) == expectedSnapshot && live()

    /** Agenda-only explicit source gesture uses the same sealed, fixed selectors. */
    @Synchronized
    fun readAgendaDetails(context: Context, live: () -> Boolean): Sql16DevSyntheticEnrollment.ProductMatterSnapshot? =
        details(context, live, true)

    @Synchronized
    fun verifyAgendaDetails(context: Context, original: Sql16DevSyntheticEnrollment.ProductMatterSnapshot,
        live: () -> Boolean): Boolean = details(context, live, false) == original && live()

    private fun details(context: Context, live: () -> Boolean, initial: Boolean): Sql16DevSyntheticEnrollment.ProductMatterSnapshot? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        return runCatching {
            val app = context.applicationContext
            if (initial) setup(app, live) { }
            authenticated(app, live) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.readProductMatterDetails(root, owner, expected, pin,
                    Sql16DevSyntheticEnrollment.productMatterIds, live)
            }
        }.getOrNull()?.takeIf { live() }
    }

    @Synchronized
    fun isStillVerified(context: Context, live: () -> Boolean): Boolean =
        isolated(context) && live() && runCatching {
            authenticated(context.applicationContext, live) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
            }
        }.isSuccess && live()

    private fun <T> authenticated(context: Context, live: () -> Boolean,
        body: (Path, Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner) -> T,
    ): T {
        check(Looper.myLooper() != Looper.getMainLooper() && live())
        val parent = context.noBackupFilesDir.toPath().toRealPath()
        val lock = parent.resolve(LOCK)
        check(Files.isRegularFile(lock, NOFOLLOW_LINKS) &&
            (Files.getAttribute(lock, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        FileChannel.open(lock, WRITE, NOFOLLOW_LINKS).use { channel ->
            checkNotNull(channel.tryLock()).use {
                val manifest = manifest(context)
                val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                val key = checkNotNull(keys.getKey(KEY, null) as? SecretKey)
                val pin = verifyReceipt(parent.resolve(RECORD), manifest, key)
                val root = parent.resolve(ROOT)
                return owner(context, root).use {
                    check(live())
                    body(root, manifest.expected, pin, it).also { check(live()) }
                }
            }
        }
    }

    private fun isolated(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 35 && context.packageName == FaroV5ProductFirstDevActivity.PACKAGE_ID &&
            context.applicationInfo.uid == Process.myUid() &&
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
            !FaroV5HostCertification.V2_ACTIVE_ENABLED

    private fun setup(context: Context, live: () -> Boolean, checkpoint: (String) -> Unit) {
        check(live())
        checkpoint("embedded-manifest")
        val manifest = manifest(context)
        val parent = context.noBackupFilesDir.toPath().toRealPath()
        val root = parent.resolve(ROOT)
        val receipt = parent.resolve(RECORD)
        val lockPath = parent.resolve(LOCK)
        checkpoint("private-installation-lock")
        FileChannel.open(lockPath, CREATE, WRITE, NOFOLLOW_LINKS).use { lockChannel ->
            val acquired = checkNotNull(lockChannel.tryLock())
            acquired.use {
                check(Files.isRegularFile(lockPath, NOFOLLOW_LINKS) &&
                    (Files.getAttribute(lockPath, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                checkpoint("local-keystore")
                val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (!Files.notExists(root, NOFOLLOW_LINKS) || !Files.notExists(receipt, NOFOLLOW_LINKS)) {
                    // Never bless a pre-existing root, partial enrollment or missing keystore identity.
                    checkpoint("recognize-existing-installation")
                    val key = checkNotNull(keys.getKey(KEY, null) as? SecretKey)
                    val pin = verifyReceipt(receipt, manifest, key)
                    owner(context, root).use { Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin) }
                    return
                }
                check(!keys.containsAlias(KEY))
                checkpoint("embedded-archive-digest")
                val zip = context.assets.open("$ASSET.zip").use { it.readNBytes(MAX_ZIP + 1) }
                check(zip.isNotEmpty() && zip.size <= MAX_ZIP && sha(zip) == manifest.bundle)
                check(live())
                checkpoint("create-private-root")
                Files.createDirectory(root, directoryMode)
                checkpoint("expand-private-root")
                expand(root, zip)
                checkpoint("acquire-root-owner")
                owner(context, root).use {
                    checkpoint("authenticate-and-enroll-pristine")
                    val pin = Sql16DevSyntheticEnrollment.enrollFresh(root, it, manifest.expected)
                    checkpoint("verify-pinned-target")
                    Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin)
                    checkpoint("create-installation-key")
                    val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                        .apply { init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_SIGN).build()) }
                        .generateKey()
                    checkpoint("publish-local-witness")
                    val record = "$pin\n${mac(key, manifest.digest, pin)}\n".toByteArray(Charsets.US_ASCII)
                    val bytes = ByteBuffer.wrap(record)
                    FileChannel.open(receipt, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                        while (bytes.hasRemaining()) check(out.write(bytes) > 0)
                        out.force(true)
                    }
                    sync(parent)
                    checkpoint("verify-local-witness")
                    check(verifyReceipt(receipt, manifest, key) == pin)
                }
            }
        }
    }

    private fun owner(context: Context, root: Path): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root, gate, { isolated(context) }, FaroV5Sql16AndroidNoReplace.forProductObjectiveDev(context),
        )

    private fun manifest(context: Context): Manifest {
        val raw = context.assets.open("$ASSET.properties").use { it.readNBytes(8193) }
        check(raw.size in 1..8192)
        val m = Properties().apply { raw.inputStream().use { load(it) } }
        check(m.stringPropertyNames() == setOf("purpose", "operation", "target", "sequence", "seal", "bundle"))
        check(m.getProperty("purpose") == PURPOSE)
        val expected = Sql16DevSyntheticEnrollment.Expected(
            MaintenanceOperationId(checkNotNull(m.getProperty("operation"))),
            ActiveGenerationPointer(checkNotNull(m.getProperty("sequence")).toLong(),
                StorageGenerationId(checkNotNull(m.getProperty("target")))),
            checkNotNull(m.getProperty("seal")),
        )
        check(expected.operation.value == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_OPERATION &&
            expected.pointer.generationId.value == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_GENERATION &&
            expected.pointer.sequence == Sql16DevSyntheticEnrollment.PRODUCT_MATTER_SEQUENCE)
        val bundle = checkNotNull(m.getProperty("bundle"))
        check(HEX.matches(bundle))
        return Manifest(expected, bundle, sha(raw))
    }

    private fun verifyReceipt(path: Path, manifest: Manifest, key: SecretKey): String {
        check(Files.isRegularFile(path, NOFOLLOW_LINKS) &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        val bytes = Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(131) }
        val text = bytes.toString(Charsets.US_ASCII)
        check(bytes.size == 130 && text[64] == '\n' && text[129] == '\n')
        val pin = text.substring(0, 64)
        val signature = text.substring(65, 129)
        check(HEX.matches(pin) && HEX.matches(signature) && MessageDigest.isEqual(
            signature.toByteArray(Charsets.US_ASCII), mac(key, manifest.digest, pin).toByteArray(Charsets.US_ASCII),
        ))
        return pin
    }

    private fun mac(key: SecretKey, manifest: String, pin: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(key) }
            .doFinal("$PURPOSE\n$manifest\n$pin\n".toByteArray(Charsets.US_ASCII)))

    private fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    private fun sync(path: Path) = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { it.force(true) }

    private fun expand(root: Path, compressed: ByteArray) = ZipInputStream(compressed.inputStream()).use { zip ->
        val seen = mutableSetOf<Path>()
        val directories = mutableListOf(root)
        val scratch = ByteArray(8192)
        var total = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            val names = entry.name.removeSuffix("/").split("/")
            check(names.size <= 8 && names.all { PART.matches(it) && it != "." && it != ".." })
            val path = names.fold(root) { parent, name -> parent.resolve(name) }
            check(seen.add(path) && seen.size <= 200 && path.parent.toRealPath() == path.parent)
            if (entry.isDirectory) {
                Files.createDirectory(path, directoryMode)
                directories.add(path)
            } else FileChannel.open(path, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                while (true) {
                    val n = zip.read(scratch)
                    if (n < 0) break
                    total += n
                    check(total <= 32 * 1024 * 1024)
                    val bytes = ByteBuffer.wrap(scratch, 0, n)
                    while (bytes.hasRemaining()) check(out.write(bytes) > 0)
                }
                out.force(true)
            }
            zip.closeEntry()
        }
        check(seen.size > 20)
        directories.asReversed().forEach(::sync)
        sync(root.parent)
    }
}
