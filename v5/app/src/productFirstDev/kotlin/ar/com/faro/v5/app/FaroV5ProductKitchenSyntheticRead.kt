package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import android.os.Handler
import android.os.SystemClock
import ar.com.faro.v5.generation.KitchenProductRead
import ar.com.faro.v5.generation.projectSmartCompraHistory
import ar.com.faro.v5.generation.projectKitchenProductRead
import ar.com.faro.v5.generation.projectKitchenSupply
import ar.com.faro.v5.surface.FaroV5KitchenProductPreview
import ar.com.faro.v5.surface.FaroV5KitchenPreviewRow
import ar.com.faro.v5.surface.FaroV5KitchenReadPort
import ar.com.faro.v5.surface.FaroV5KitchenReadState
import ar.com.faro.v5.surface.FaroV5SupplyProfile
import ar.com.faro.v5.surface.FaroV5SmartCompraSupplyPort
import ar.com.faro.v5.surface.FaroV5SmartCompraSupplyState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
internal object FaroV5ProductKitchenSyntheticRead {
    const val ROOT = Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_ROOT
    const val RECORD = "faro-m4a-kitchen-enrollment-v1.receipt"
    private enum class Profile(val root: String, val record: String, val lock: String, val key: String,
        val asset: String, val purpose: String) {
        READ(ROOT, RECORD, "faro-m4a-kitchen-enrollment-v1.lock", "faro.product.m4a.kitchen.enrollment.v1",
            "faro-product-kitchen-enrollment", "FARO_PRODUCT_KITCHEN_ENROLLMENT_V1"),
        MENU(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_ROOT, "faro-m4b-kitchen-enrollment-v1.receipt",
            "faro-m4b-kitchen-enrollment-v1.lock", "faro.product.m4b.kitchen.enrollment.v1",
            "faro-product-kitchen-menu-enrollment", "FARO_PRODUCT_KITCHEN_MENU_ENROLLMENT_V1"),
        SMART(Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_ROOT, "faro-smartcompra-write-enrollment-v1.receipt",
            "faro-smartcompra-write-enrollment-v1.lock", "faro.product.smartcompra.write.enrollment.v1",
            "faro-product-smartcompra-enrollment", "FARO_PRODUCT_SMARTCOMPRA_ENROLLMENT_V1"),
        COMMERCE(Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_ROOT, "faro-smartcompra-commerce-v1.receipt",
            "faro-smartcompra-commerce-v1.lock", "faro.product.smartcompra.commerce.v1",
            "faro-product-commerce-enrollment", "FARO_PRODUCT_COMMERCE_ENROLLMENT_V1");

        fun requireIdentity(root: Path, expected: Sql16DevSyntheticEnrollment.Expected) = when (this) {
            READ -> Sql16DevSyntheticEnrollment.requireProductKitchenIdentity(root, expected)
            MENU -> Sql16DevSyntheticEnrollment.requireProductKitchenMenuIdentity(root, expected)
            SMART -> Sql16DevSyntheticEnrollment.requireProductSmartCompraIdentity(root, expected)
            COMMERCE -> Sql16DevSyntheticEnrollment.requireProductCommerceIdentity(root, expected)
        }
    }
    private const val MAX_ZIP = 16 * 1024 * 1024
    private val HEX = Regex("[a-f0-9]{64}")
    private val PART = Regex("[a-zA-Z0-9._-]{1,140}")
    private val gate = SingleProcessMaterialWriteGate()
    private val directoryMode = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))

    private class Manifest(val expected: Sql16DevSyntheticEnrollment.Expected, val bundle: String, val digest: String,
        val commerceWatermark: String? = null)

    fun isOffered(context: Context): Boolean = isolated(context) &&
        runCatching { context.assets.open("${Profile.READ.asset}.properties").use { it.read() } >= 0 }.getOrDefault(false)

    /** One explicit Cocina gesture, one narrow read. The technical enrollment is not a grant. */
    @Synchronized
    fun read(context: Context, live: () -> Boolean): KitchenProductRead? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        var stage = "enrollment"
        return runCatching {
            val app = context.applicationContext
            setup(app, live) { stage = "enrollment/$it" }
            stage = "installation verification"
            authenticated(app, live) { root, expected, pin, owner ->
                stage = "pinned Kitchen read"
                Sql16DevSyntheticEnrollment.requireProductKitchenIdentity(root, expected)
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
                val cut = System.currentTimeMillis()
                val day = Instant.ofEpochMilli(cut).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal, pin, live) {
                    projectKitchenProductRead(it, Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_PRINCIPAL,
                        expected.pointer, cut, day, day + 6L)
                }
            }
        }.onFailure {
            // DEV diagnostic only: no exception details, file names, owner data or secrets.
            val trace = it.stackTrace.filter { frame -> frame.className.startsWith("ar.com.faro.v5.") }
                .take(6).joinToString(" > ") { frame ->
                    "${frame.className.substringAfterLast('.')}.${frame.methodName}:${frame.lineNumber}"
                }
            Log.w("FaroM4AKitchenDev", "Kitchen unavailable at $stage (${it.javaClass.simpleName}); gesture alive=${live()}; $trace")
        }.getOrNull()?.takeIf { live() }
    }

    @Synchronized
    fun isStillVerified(context: Context, live: () -> Boolean): Boolean =
        isolated(context) && live() && runCatching {
            authenticated(context.applicationContext, live) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
            }
        }.isSuccess && live()

    /** Agenda's scoped READ profile; revalidation uses the original cut without provisioning. */
    @Synchronized
    fun readAgendaPlan(context: Context, cut: Long, provision: Boolean, live: () -> Boolean):
        ar.com.faro.v5.generation.KitchenPlanningPreview.Verified? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        return runCatching {
            val app = context.applicationContext
            if (provision) setup(app, live) { }
            authenticated(app, live) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.requireProductKitchenIdentity(root, expected)
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
                val day = Instant.ofEpochMilli(cut).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal, pin, live) {
                    projectKitchenProductRead(it, Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_PRINCIPAL,
                        expected.pointer, cut, day, day + 6L)?.plan
                }
            }
        }.getOrNull()?.takeIf { live() }
    }

    /** Independent destination gesture. Never provisions a root, reuses a Review, or exports authority. */
    @Synchronized
    fun readSupply(context: Context, selected: FaroV5SupplyProfile, live: () -> Boolean): FaroV5SmartCompraSupplyState.Ready? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = when (selected) {
            FaroV5SupplyProfile.READ -> Profile.READ
            FaroV5SupplyProfile.MENU -> Profile.MENU
        }
        fun clearOfUnknown(): Boolean = profile != Profile.MENU ||
            Files.notExists(app.noBackupFilesDir.toPath().resolve("faro-m4b-menu-confirmation-v1.ref"), NOFOLLOW_LINKS)
        if (!clearOfUnknown()) return null
        return runCatching {
            authenticated(app, { live() && clearOfUnknown() }, profile) { root, expected, pin, owner ->
                profile.requireIdentity(root, expected)
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
                val cut = System.currentTimeMillis()
                val day = Instant.ofEpochMilli(cut).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                val principal = if (profile == Profile.READ) Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_PRINCIPAL
                    else Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal, pin,
                    { live() && clearOfUnknown() }) { rows ->
                    val read = checkNotNull(projectKitchenProductRead(rows, principal, expected.pointer, cut, day, day + 6L))
                    val preview = read.presentation()
                    FaroV5SmartCompraSupplyState.Ready(
                        rows = checkNotNull(preview.supplyRows),
                        summary = checkNotNull(preview.supply).title,
                        cut = Instant.ofEpochMilli(read.plan.asOfMs).toString(),
                    )
                }
            }
        }.getOrNull()?.takeIf { live() && clearOfUnknown() }
    }

    fun commerceIsOffered(context: Context): Boolean = isolated(context) &&
        runCatching { manifest(context, Profile.COMMERCE); true }.getOrDefault(false)

    @Synchronized
    fun readCommerce(context: Context, selected: List<String>, session: String,
        needLive: () -> Boolean, evidenceLive: () -> Boolean,
    ): List<Sql16DevSyntheticEnrollment.ProductCommerceLine>? {
        check(Looper.myLooper() != Looper.getMainLooper())
        fun live() = needLive() && evidenceLive()
        if (!isolated(context) || !live()) return null
        val app = context.applicationContext
        return runCatching {
            setup(app, ::live, Profile.COMMERCE) {}
            authenticated(app, ::live, Profile.COMMERCE) { root, expected, pin, owner ->
                val principal = sha(("m4c:technical:" + pin).toByteArray(Charsets.UTF_8))
                val h = Sql16DevSyntheticEnrollment.ReadScope(principal, session, needLive)
                val e = Sql16DevSyntheticEnrollment.ReadScope(principal, session, evidenceLive)
                Sql16DevSyntheticEnrollment.readProductCommerce(root, owner, expected, pin, h, e, selected,
                    System.currentTimeMillis(), checkNotNull(manifest(app, Profile.COMMERCE).commerceWatermark))
            }
        }.getOrNull()?.takeIf { live() }
    }

    /** SmartCompra's own foreground read, using only the certified immutable READ image.
     * Technical enrollment is shared; consent, fence and returned projection are NOT shared.
     */
    @Synchronized
    fun readSmartCompra(context: Context, live: () -> Boolean): ar.com.faro.v5.surface.FaroV5SmartCompraReadSnapshot? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        val app = context.applicationContext
        return runCatching {
            setup(app, live, Profile.READ) {}
            authenticated(app, live, Profile.READ) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.requireProductKitchenIdentity(root, expected)
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
                val cut = System.currentTimeMillis()
                val day = Instant.ofEpochMilli(cut).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal, pin, live) { rows ->
                    val principal = Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_PRINCIPAL
                    val history = checkNotNull(projectSmartCompraHistory(rows, principal, expected.pointer, cut))
                    checkNotNull(projectKitchenProductRead(rows, principal,
                        expected.pointer, cut, day, day + 6L)).smartCompraProjection(history)
                }
            }
        }.getOrNull()?.takeIf { live() }
    }

    fun menuIsOffered(context: Context): Boolean = isolated(context) &&
        runCatching { manifest(context, Profile.MENU); true }.getOrDefault(false)

    @Synchronized
    fun <T> useMenu(context: Context, live: () -> Boolean, enroll: Boolean = false,
        block: (Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner) -> T,
    ): T {
        check(isolated(context) && live() && Looper.myLooper() != Looper.getMainLooper())
        val app = context.applicationContext
        if (enroll) setup(app, live, Profile.MENU) {}
        return authenticated(app, live, Profile.MENU) { root, expected, pin, owner ->
            Profile.MENU.requireIdentity(root, expected)
            Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
            block(expected, pin, owner)
        }
    }

    fun smartCompraIsOffered(context: Context): Boolean = isolated(context) &&
        runCatching { manifest(context, Profile.SMART); true }.getOrDefault(false)

    @Synchronized
    fun <T> useSmartCompra(context: Context, live: () -> Boolean, enroll: Boolean = false,
        block: (Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner, SmartCompraVault) -> T,
    ): T {
        check(isolated(context) && live() && Looper.myLooper() != Looper.getMainLooper())
        val app = context.applicationContext
        if (enroll) setup(app, live, Profile.SMART) {}
        return authenticated(app, live, Profile.SMART) { root, expected, pin, owner ->
            Profile.SMART.requireIdentity(root, expected)
            Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
            val manifest = manifest(app, Profile.SMART)
            val key = checkNotNull(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                .getKey(Profile.SMART.key, null) as? SecretKey)
            val vault = SmartCompraVault(app.noBackupFilesDir.toPath().toRealPath(), key, manifest.digest, pin, live)
            try { block(expected, pin, owner, vault) } finally { vault.close() }
        }
    }

    /** Bounded authenticated locators, not approvals or Reality receipts. Held under profile lock. */
    internal class SmartCompraVault internal constructor(
        private val parent: Path, private val key: SecretKey, private val manifest: String,
        private val pin: String, private val live: () -> Boolean,
    ) {
        private val path = parent.resolve("faro-smartcompra-write-locators-v1.bin")
        private val thread = Thread.currentThread()
        private var open = true
        private fun requireLive() = check(open && live() && Thread.currentThread() === thread)
        internal fun close() { open = false }
        private fun hmac(data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
            init(key)
            update(("FARO_SMARTCOMPRA_LOCATORS_V1\n" + manifest + "\n" + pin + "\n").toByteArray(Charsets.US_ASCII))
            doFinal(data)
        }
        internal fun read(): List<ByteArray> {
            requireLive()
            if (Files.notExists(path, NOFOLLOW_LINKS)) return emptyList()
            check(Files.isRegularFile(path, NOFOLLOW_LINKS) &&
                (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
            val bytes = Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(262145) }
            check(bytes.size in 36..262144)
            val data = bytes.copyOfRange(0, bytes.size - 32)
            check(MessageDigest.isEqual(hmac(data), bytes.copyOfRange(data.size, bytes.size)))
            return java.io.DataInputStream(data.inputStream()).use { input ->
                val count = input.readInt()
                check(count in 1..32)
                List(count) {
                    val size = input.readInt()
                    check(size in 1..8192)
                    input.readNBytes(size).also { check(it.size == size) }
                }.also { check(input.read() == -1); requireLive() }
            }
        }
        internal fun append(record: ByteArray) {
            requireLive()
            check(record.size in 1..8192)
            val previous = read()
            check(previous.size < 32 && previous.none { it.contentEquals(record) })
            val data = java.io.ByteArrayOutputStream().also { output ->
                java.io.DataOutputStream(output).use { stream ->
                    stream.writeInt(previous.size + 1)
                    (previous + listOf(record.copyOf())).forEach { stream.writeInt(it.size); stream.write(it) }
                }
            }.toByteArray()
            val signed = data + hmac(data)
            check(signed.size <= 262144)
            val tmp = Files.createTempFile(parent, ".smart-locator-", ".tmp")
            try {
                FileChannel.open(tmp, WRITE, NOFOLLOW_LINKS).use { out ->
                    val buffer = ByteBuffer.wrap(signed)
                    while (buffer.hasRemaining()) check(out.write(buffer) > 0)
                    out.force(true)
                }
                requireLive()
                Files.move(tmp, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                sync(parent)
                check(read().last().contentEquals(record))
            } finally { Files.deleteIfExists(tmp) }
        }
    }

    private fun <T> authenticated(context: Context, live: () -> Boolean, profile: Profile = Profile.READ,
        body: (Path, Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner) -> T,
    ): T {
        check(Looper.myLooper() != Looper.getMainLooper() && live())
        val parent = context.noBackupFilesDir.toPath().toRealPath()
        val lock = parent.resolve(profile.lock)
        check(Files.isRegularFile(lock, NOFOLLOW_LINKS) &&
            (Files.getAttribute(lock, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        FileChannel.open(lock, WRITE, NOFOLLOW_LINKS).use { channel ->
            checkNotNull(channel.tryLock()).use {
                val manifest = manifest(context, profile)
                val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
                val pin = verifyReceipt(parent.resolve(profile.record), manifest, key, profile)
                val root = parent.resolve(profile.root)
                return owner(context, root, live).use {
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

    private fun setup(context: Context, live: () -> Boolean, profile: Profile = Profile.READ, checkpoint: (String) -> Unit) {
        check(live())
        checkpoint("embedded-manifest")
        val manifest = manifest(context, profile)
        val parent = context.noBackupFilesDir.toPath().toRealPath()
        val root = parent.resolve(profile.root)
        val receipt = parent.resolve(profile.record)
        val lockPath = parent.resolve(profile.lock)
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
                    val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
                    val pin = verifyReceipt(receipt, manifest, key, profile)
                    owner(context, root, live).use { Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin) }
                    return
                }
                check(!keys.containsAlias(profile.key))
                checkpoint("embedded-archive-digest")
                val zip = context.assets.open("${profile.asset}.zip").use { it.readNBytes(MAX_ZIP + 1) }
                check(zip.isNotEmpty() && zip.size <= MAX_ZIP && sha(zip) == manifest.bundle)
                check(live())
                checkpoint("create-private-root")
                Files.createDirectory(root, directoryMode)
                checkpoint("expand-private-root")
                expand(root, zip)
                checkpoint("acquire-root-owner")
                owner(context, root, live).use {
                    checkpoint("authenticate-and-enroll-pristine")
                    check(live())
                    val pin = Sql16DevSyntheticEnrollment.enrollFresh(root, it, manifest.expected)
                    checkpoint("verify-pinned-target")
                    Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin)
                    check(live())
                    checkpoint("create-installation-key")
                    val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                        .apply { init(KeyGenParameterSpec.Builder(profile.key, KeyProperties.PURPOSE_SIGN).build()) }
                        .generateKey()
                    checkpoint("publish-local-witness")
                    val record = "$pin\n${mac(key, manifest.digest, pin, profile)}\n".toByteArray(Charsets.US_ASCII)
                    val bytes = ByteBuffer.wrap(record)
                    FileChannel.open(receipt, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                        while (bytes.hasRemaining()) check(out.write(bytes) > 0)
                        out.force(true)
                    }
                    sync(parent)
                    checkpoint("verify-local-witness")
                    check(verifyReceipt(receipt, manifest, key, profile) == pin)
                }
            }
        }
    }

    private fun owner(context: Context, root: Path, live: () -> Boolean): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root, gate, { isolated(context) && live() }, FaroV5Sql16AndroidNoReplace.forProductKitchenDev(context),
        )

    private fun manifest(context: Context, profile: Profile): Manifest {
        val raw = context.assets.open("${profile.asset}.properties").use { it.readNBytes(8193) }
        check(raw.size in 1..8192)
        val m = Properties().apply { raw.inputStream().use { load(it) } }
        val fields = setOf("purpose", "operation", "target", "sequence", "seal", "bundle")
        check(m.stringPropertyNames() == if (profile == Profile.COMMERCE) fields + "commerceWatermark" else fields)
        val watermark = if (profile == Profile.COMMERCE)
            checkNotNull(m.getProperty("commerceWatermark")).also { check(HEX.matches(it)) } else null
        check(m.getProperty("purpose") == profile.purpose)
        val expected = Sql16DevSyntheticEnrollment.Expected(
            MaintenanceOperationId(checkNotNull(m.getProperty("operation"))),
            ActiveGenerationPointer(checkNotNull(m.getProperty("sequence")).toLong(),
                StorageGenerationId(checkNotNull(m.getProperty("target")))),
            checkNotNull(m.getProperty("seal")),
        )
        profile.requireIdentity(context.noBackupFilesDir.toPath().resolve(profile.root), expected)
        val bundle = checkNotNull(m.getProperty("bundle"))
        check(HEX.matches(bundle))
        return Manifest(expected, bundle, sha(raw), watermark)
    }

    private fun verifyReceipt(path: Path, manifest: Manifest, key: SecretKey, profile: Profile): String {
        check(Files.isRegularFile(path, NOFOLLOW_LINKS) &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        val bytes = Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(131) }
        val text = bytes.toString(Charsets.US_ASCII)
        check(bytes.size == 130 && text[64] == '\n' && text[129] == '\n')
        val pin = text.substring(0, 64)
        val signature = text.substring(65, 129)
        check(HEX.matches(pin) && HEX.matches(signature) && MessageDigest.isEqual(
            signature.toByteArray(Charsets.US_ASCII), mac(key, manifest.digest, pin, profile).toByteArray(Charsets.US_ASCII),
        ))
        return pin
    }

    private fun mac(key: SecretKey, manifest: String, pin: String, profile: Profile): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(key) }
            .doFinal("${profile.purpose}\n$manifest\n$pin\n".toByteArray(Charsets.US_ASCII)))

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


/** Ephemeral, destination-scoped access. No owner authority escapes the worker. */
internal class FaroV5ProductKitchenReadController(
    private val context: Context,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5KitchenReadPort {
    private val main = Handler(Looper.getMainLooper())
    private val visible = AtomicBoolean(false)
    private val epoch = AtomicLong(0)
    private val mutable = MutableStateFlow<FaroV5KitchenReadState>(FaroV5KitchenReadState.Idle)
    override val state: StateFlow<FaroV5KitchenReadState> = mutable
    override fun enter() { visible.set(true) }
    override fun leave() { visible.set(false); revoke() }
    fun revoke() {
        epoch.incrementAndGet()
        mutable.value = FaroV5KitchenReadState.Idle
    }
    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible.get() || !foregroundGesture() || !hostLive()) { revoke(); return }
        val ticket = epoch.incrementAndGet()
        val ends = SystemClock.elapsedRealtime() + 30_000L
        fun live() = visible.get() && epoch.get() == ticket && hostLive() && SystemClock.elapsedRealtime() < ends
        mutable.value = FaroV5KitchenReadState.Loading
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 30_000L)
        try {
            executor.execute {
                val result = runCatching {
                    FaroV5ProductKitchenSyntheticRead.read(context, ::live)?.let { read ->
                        if (live() && FaroV5ProductKitchenSyntheticRead.isStillVerified(context, ::live)) read.presentation()
                        else null
                    }
                }.getOrNull()
                main.post {
                    if (epoch.get() == ticket) {
                        if (!live() || !foregroundGesture()) revoke()
                        else mutable.value = result?.let { FaroV5KitchenReadState.Ready(it) }
                            ?: FaroV5KitchenReadState.Unavailable
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }
}

/** The only state crossing the destination is a narrow, freshly verified projection. */
internal class FaroV5ProductSmartCompraSupplyController(
    private val context: Context,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5SmartCompraSupplyPort {
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong(0)
    @Volatile private var selected: FaroV5SupplyProfile? = null
    private val mutable = MutableStateFlow<FaroV5SmartCompraSupplyState>(FaroV5SmartCompraSupplyState.Inactive)
    override val state: StateFlow<FaroV5SmartCompraSupplyState> = mutable
    override fun enter(profile: FaroV5SupplyProfile) {
        revoke()
        selected = profile
        mutable.value = FaroV5SmartCompraSupplyState.Idle
    }
    override fun leave() = revoke()
    fun revoke() {
        epoch.incrementAndGet()
        selected = null
        mutable.value = FaroV5SmartCompraSupplyState.Inactive
    }
    override fun consult() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val profile = selected ?: return
        if (!foregroundGesture() || !hostLive()) { revoke(); return }
        val ticket = epoch.incrementAndGet()
        val end = SystemClock.elapsedRealtime() + 30_000L
        fun live() = selected == profile && epoch.get() == ticket && hostLive() && SystemClock.elapsedRealtime() < end
        mutable.value = FaroV5SmartCompraSupplyState.Loading
        main.postDelayed({ if (epoch.get() == ticket) revoke() }, 30_000L)
        try {
            executor.execute {
                val result = runCatching { FaroV5ProductKitchenSyntheticRead.readSupply(context, profile, ::live) }.getOrNull()
                main.post {
                    if (epoch.get() == ticket) {
                        if (!live() || !foregroundGesture()) revoke()
                        else mutable.value = result ?: FaroV5SmartCompraSupplyState.Unavailable
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }
}

private fun quantity(n: Long, unit: String): String {
    val value = java.math.BigDecimal.valueOf(n, 3).stripTrailingZeros().toPlainString().replace('.', ',')
    return "$value ${when (unit) { "UNIT" -> "unid."; "GRAM" -> "g"; "MILLILITER" -> "ml"; else -> unit }}"
}

internal fun KitchenProductRead.presentation(): FaroV5KitchenProductPreview {
    val start = Instant.ofEpochMilli(plan.asOfMs).atZone(ZoneOffset.UTC).toLocalDate()
    val firstDay = plan.menus.firstOrNull()?.day
    val next = plan.menus.filter { it.day == firstDay }
    val date = firstDay?.let { LocalDate.ofEpochDay(it).toString() }
    val measured = prepared.filter { (it.remainingThousandths ?: 0L) > 0L }
    val items = measured.map { row ->
        FaroV5KitchenPreviewRow(row.title, "Existencia medida · Conservación sin dato",
            quantity(checkNotNull(row.remainingThousandths), checkNotNull(row.unit).name))
    }
    val supplyNeeds = projectKitchenSupply(plan)
    val supplyRows = supplyNeeds.map { f ->
        FaroV5KitchenPreviewRow(f.item.replaceFirstChar { c -> c.uppercase() },
            "Necesario: ${quantity(f.required, f.unit.name)} · Disponible: ${quantity(f.available, f.unit.name)} · Faltan ahora: ${quantity(f.missingNow, f.unit.name)}",
            "Pendiente de recepción: ${quantity(f.pendingReceipt, f.unit.name)} · Si se recibe: faltan ${quantity(f.missingIfReceived, f.unit.name)}" +
                (if (f.requiresLotValidation) " · Requiere validar lote" else ""))
    }
    val supplySummary = if (supplyRows.isNotEmpty()) FaroV5KitchenPreviewRow(
        if (supplyRows.size == 1) "1 renglón con faltante" else "${supplyRows.size} renglones con faltante",
        "Según planificación e inventario verificados",
        "Sugerencia · No es una compra",
    ) else FaroV5KitchenPreviewRow(
        if (plan.menus.isEmpty()) "Sin planes verificados" else "Sin faltantes cuantitativos",
        "Según el corte verificado", null,
    )
    return FaroV5KitchenProductPreview(
        supply = supplySummary,
        supplyRows = supplyRows,
        readyCount = measured.size,
        readyItems = items,
        suggestions = items,
        nextDay = date ?: "Sin planes",
        nextCount = next.size,
        attention = plan.ingredients.filter { it.missing > 0 || it.requiresLotValidation }.map {
            FaroV5KitchenPreviewRow(it.item.replaceFirstChar { c -> c.uppercase() }, "Faltan ${quantity(it.missing, it.unit.name)}" +
                (if (it.requiresLotValidation) " · Requiere validar lote" else ""),
                "Pendiente: ${quantity(it.pendingReceipt, it.unit.name)}")
        },
        weekTitle = "Calendario semanal",
        weekDays = (0L..6L).map { offset -> start.plusDays(offset).let { "${it.dayOfMonth}/${it.monthValue}" } },
        weekCaption = "${plan.menus.size} planes · Corte UTC: $start",
        plannedPortions = next.sumOf { it.servings },
        planned = next.map { FaroV5KitchenPreviewRow(it.title, date ?: "", "${it.servings} porciones") },
        coverage = if (plan.menus.isEmpty()) "Sin planes verificados" else "Plan verificado",
        recipes = recipes.map { FaroV5KitchenPreviewRow(it.title, "${it.baseServings} porciones base") },
        foods = stock.map { p -> FaroV5KitchenPreviewRow(p.stockItemRef.replaceFirstChar { c -> c.uppercase() },
            "Físico: ${quantity(p.physicalThousandths, p.unit)} · Reservado: ${quantity(p.reservedThousandths, p.unit)}",
            "Disponible: ${quantity(p.availableThousandths, p.unit)} · Pendiente: ${quantity(p.pendingReceiptThousandths, p.unit)}") },
        ingredientForecast = plan.ingredients.map { f -> FaroV5KitchenPreviewRow(f.item.replaceFirstChar { c -> c.uppercase() },
            "Necesario: ${quantity(f.required, f.unit.name)} · Disponible: ${quantity(f.available, f.unit.name)} · Faltan: ${quantity(f.missing, f.unit.name)}",
            "Excedente: ${quantity(f.estimatedSurplus, f.unit.name)} · Pendiente: ${quantity(f.pendingReceipt, f.unit.name)}" +
                (if (f.requiresLotValidation) " · Requiere validar lote" else "")) },
        calendarPlans = plan.menus.map { FaroV5KitchenPreviewRow(it.title, LocalDate.ofEpochDay(it.day).toString(), "${it.servings} porciones") },
    )
}
