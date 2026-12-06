package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import android.os.Process
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.generation.KitchenPlanningPreview
import ar.com.faro.v5.generation.projectKitchenPlanning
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
import java.time.ZoneId
import java.time.Instant
import java.util.Properties
import java.util.zip.ZipInputStream
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** This setup is independent of owner confirmation and never grants access to business data. */
internal object FaroV5W09Sql16SyntheticSetup {
    const val ROOT = Sql16DevSyntheticEnrollment.LAUNCHER_ROOT
    const val RECORD = "faro-w09-synthetic-enrollment-v3.receipt"
    private const val LOCK = "faro-w09-synthetic-enrollment-v3.lock"
    private const val KEY = "faro.w09.synthetic.enrollment.v3"
    private const val ASSET = "faro-w09-synthetic-dev-enrollment"
    private const val PURPOSE = "FARO_W09_SYNTHETIC_DEV_ENROLLMENT_V3"
    private const val MAX_ZIP = 16 * 1024 * 1024
    private val HEX = Regex("[a-f0-9]{64}")
    private val PART = Regex("[a-zA-Z0-9._-]{1,140}")
    private val gate = SingleProcessMaterialWriteGate()
    private val directoryMode = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))

    private class Manifest(val expected: Sql16DevSyntheticEnrollment.Expected, val bundle: String, val digest: String)

    fun isOffered(context: Context): Boolean = isolated(context) &&
        runCatching { context.assets.open("$ASSET.properties").use { it.read() } >= 0 }.getOrDefault(false)

    /** Called off-main after an explicit click on the normal DEV launcher. */
    @Synchronized
    fun confirmFromLauncher(context: Context): Boolean {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context)) return false
        return runCatching { setup(context.applicationContext); true }.getOrDefault(false)
    }

    // No owner consent or SQL access is conveyed by this installation witness.
    internal class Enrolled(
        val root: Path, val expected: Sql16DevSyntheticEnrollment.Expected,
        internal val manifestDigest: String, internal val pin: String,
    )

    /** Verify in the worker only; this path can never create or repair a setup. */
    @Synchronized
    fun existing(context: Context): Enrolled? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context)) return null
        return runCatching { authenticated(context, null) { enrollment, _ -> enrollment } }.getOrNull()
    }

    internal data class RadarRows(
        val owners: Sql16DevSyntheticEnrollment.Observations?,
        val kitchen: KitchenPlanningPreview.Verified?,
    )

    @Synchronized
    fun readRadar(
        context: Context, enrollment: Enrolled,
        finance: Sql16DevSyntheticEnrollment.ReadScope?,
        need: Sql16DevSyntheticEnrollment.ReadScope?, product: Sql16DevSyntheticEnrollment.ReadScope?,
        zone: ZoneId, asOf: Long,
        objective: Sql16DevSyntheticEnrollment.ReadScope?, matter: Sql16DevSyntheticEnrollment.ReadScope?,
        kitchen: Sql16DevSyntheticEnrollment.ReadScope?,
    ): RadarRows? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) ||
            (finance?.live?.invoke() != true && (need?.live?.invoke() != true || product?.live?.invoke() != true) &&
                objective?.live?.invoke() != true && matter?.live?.invoke() != true &&
                kitchen?.live?.invoke() != true)) return null
        return runCatching {
            authenticated(context, enrollment) { e, owner ->
                val sources = Sql16DevSyntheticEnrollment.readLauncherRadar(
                    e.root, owner, e.expected, e.pin, finance, need, product, zone, asOf, objective, matter,
                )
                val forecast = kitchen?.takeIf { it.live() }?.let { scope ->
                    owner.withPinnedKitchenPlanningReadDevOnly(
                        e.expected.operation, e.expected.pointer, e.expected.seal, e.pin, scope.live,
                    ) { history ->
                        val start = Instant.ofEpochMilli(asOf).atZone(zone).toLocalDate().toEpochDay()
                        projectKitchenPlanning(history, Sql16DevSyntheticEnrollment.DEMO_KITCHEN,
                            e.expected.pointer, asOf, start, start + 6L) as? KitchenPlanningPreview.Verified
                    }?.takeIf { scope.live() && it.pointer == e.expected.pointer }
                }
                RadarRows(sources, forecast)
            }
        }.getOrNull()
    }

    private fun <T> authenticated(
        context: Context, previous: Enrolled?, body: (Enrolled, FileSql16DevRootLeaseOwner) -> T,
    ): T {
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
                val e = Enrolled(parent.resolve(ROOT), manifest.expected, manifest.digest, pin)
                if (previous != null) check(e.root == previous.root && e.manifestDigest == previous.manifestDigest &&
                    e.pin == previous.pin && e.expected.pointer == previous.expected.pointer)
                owner(context, e.root).use { owner ->
                    if (previous == null) Sql16DevSyntheticEnrollment.verify(e.root, owner, e.expected, e.pin)
                    return body(e, owner)
                }
            }
        }
    }

    private fun isolated(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 35 && FaroV5V2CoreDevPackagePolicy.acceptsSyntheticEnrollment(context.packageName) &&
            context.applicationInfo.uid == Process.myUid() &&
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
            !FaroV5HostCertification.V2_ACTIVE_ENABLED

    private fun setup(context: Context) {
        val manifest = manifest(context)
        val parent = context.noBackupFilesDir.toPath().toRealPath()
        val root = parent.resolve(ROOT)
        val receipt = parent.resolve(RECORD)
        val lockPath = parent.resolve(LOCK)
        FileChannel.open(lockPath, CREATE, WRITE, NOFOLLOW_LINKS).use { lockChannel ->
            val acquired = checkNotNull(lockChannel.tryLock())
            acquired.use {
                check(Files.isRegularFile(lockPath, NOFOLLOW_LINKS) &&
                    (Files.getAttribute(lockPath, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (!Files.notExists(root, NOFOLLOW_LINKS) || !Files.notExists(receipt, NOFOLLOW_LINKS)) {
                    // Never bless a pre-existing root, partial enrollment or missing keystore identity.
                    val key = checkNotNull(keys.getKey(KEY, null) as? SecretKey)
                    val pin = verifyReceipt(receipt, manifest, key)
                    owner(context, root).use { Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin) }
                    return
                }
                check(!keys.containsAlias(KEY))
                val zip = context.assets.open("$ASSET.zip").use { it.readNBytes(MAX_ZIP + 1) }
                check(zip.isNotEmpty() && zip.size <= MAX_ZIP && sha(zip) == manifest.bundle)
                Files.createDirectory(root, directoryMode)
                expand(root, zip)
                owner(context, root).use {
                    val pin = Sql16DevSyntheticEnrollment.enrollFresh(root, it, manifest.expected)
                    Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin)
                    val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                        .apply { init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_SIGN).build()) }
                        .generateKey()
                    val record = "$pin\n${mac(key, manifest.digest, pin)}\n".toByteArray(Charsets.US_ASCII)
                    val bytes = ByteBuffer.wrap(record)
                    FileChannel.open(receipt, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                        while (bytes.hasRemaining()) check(out.write(bytes) > 0)
                        out.force(true)
                    }
                    sync(parent)
                    check(verifyReceipt(receipt, manifest, key) == pin)
                }
            }
        }
    }

    private fun owner(context: Context, root: Path): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root, gate, { isolated(context) }, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(context),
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
