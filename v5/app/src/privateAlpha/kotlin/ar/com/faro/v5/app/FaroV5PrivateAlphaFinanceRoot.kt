package ar.com.faro.v5.app

import android.content.Context
import android.os.Process
import android.system.Os
import android.system.OsConstants
import ar.com.faro.v5.generation.FaroV5BetaAndroidGenesisStage
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.util.UUID

/** Enrollment-only local Alpha finance root. Never called by the launcher, no owner grant. */
internal object FaroV5PrivateAlphaFinanceRoot {
    internal const val REQUEST = "faro-alpha-finance-install-request-v1.txt"
    private const val PREFIX = "faro-alpha-finance-platform-"
    private const val KEY_PREFIX = "faro_alpha_finance_v1_"
    private const val SCHEMA = "alpha-finance-sql16-v5"
    private const val V4_SCHEMA = "alpha-finance-sql16-v4"
    private const val V3_SCHEMA = "alpha-finance-sql16-v3"
    private const val OLD_SCHEMA = "alpha-finance-sql16-v2"
    private const val OPERATION = "alpha-finance-genesis-v5"
    private const val V4_OPERATION = "alpha-finance-genesis-v4"
    private const val V3_OPERATION = "alpha-finance-genesis-v3"
    private const val OLD_OPERATION = "alpha-finance-genesis-v2"
    private const val DOMAIN = "FARO_ALPHA_FINANCE_REQUEST_V5"
    private const val V4_DOMAIN = "FARO_ALPHA_FINANCE_REQUEST_V4"
    private const val V3_DOMAIN = "FARO_ALPHA_FINANCE_REQUEST_V3"
    private const val OLD_DOMAIN = "FARO_ALPHA_FINANCE_REQUEST_V2"
    private val privateFile = PosixFilePermissions.fromString("rw-------")
    internal val materialGate = SingleProcessMaterialWriteGate()

    data class Evidence(val request: BetaGenesisInstallRequest, val identitySha256: String,
        val material: BetaGenesisMaterialAdmission.Evidence)

    private fun base(context: Context): Path {
        FaroV5BetaAndroidGenesisIdentity.requireAlphaFinanceHost(context)
        return context.applicationContext.noBackupFilesDir.toPath().toRealPath()
    }

    private fun createRequest(): BetaGenesisInstallRequest {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        check(now > 0L)
        return BetaGenesisInstallRequest(id, MaintenanceOperationId(OPERATION),
            StorageGenerationDescriptor(StorageGenerationId("alpha-finance-" + id), SCHEMA, now))
    }

    private fun encode(request: BetaGenesisInstallRequest): ByteArray {
        val domain=when(request.descriptor.schemaSetFingerprint) {
            OLD_SCHEMA -> OLD_DOMAIN.also{check(request.operation.value==OLD_OPERATION)}
            V3_SCHEMA -> V3_DOMAIN.also{check(request.operation.value==V3_OPERATION)}
            V4_SCHEMA -> V4_DOMAIN.also{check(request.operation.value==V4_OPERATION)}
            SCHEMA -> DOMAIN.also{check(request.operation.value==OPERATION)}
            else -> error("Unknown Alpha Finance profile")
        }
        check(request.descriptor.generationId.value == "alpha-finance-" + request.installationId &&
            request.descriptor.createdAtEpochMillis > 0L)
        return (domain + "\n" + request.installationId + "\n" + request.descriptor.createdAtEpochMillis + "\n")
            .toByteArray(Charsets.UTF_8)
    }

    private fun decode(bytes: ByteArray): BetaGenesisInstallRequest {
        check(bytes.size in 1..256)
        val fields=bytes.toString(Charsets.UTF_8).split('\n')
        check(fields.size==4 && fields[3].isEmpty())
        val id=fields[1];check(UUID.fromString(id).toString()==id)
        val created=fields[2].toLong()
        val (op,schema)=when(fields[0]){
            OLD_DOMAIN -> OLD_OPERATION to OLD_SCHEMA
            V3_DOMAIN -> V3_OPERATION to V3_SCHEMA
            V4_DOMAIN -> V4_OPERATION to V4_SCHEMA
            DOMAIN -> OPERATION to SCHEMA
            else -> error("Unknown Alpha Finance domain")
        }
        val request=BetaGenesisInstallRequest(id,MaintenanceOperationId(op),
            StorageGenerationDescriptor(StorageGenerationId("alpha-finance-"+id),schema,created))
        check(bytes.contentEquals(encode(request)))
        return request
    }

    private fun requireFile(file: Path): BasicFileAttributes {
        val a = Files.readAttributes(file, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        val st = Os.lstat(file.toString())
        check(a.isRegularFile && !a.isSymbolicLink && file.toRealPath() == file &&
            OsConstants.S_ISREG(st.st_mode) && st.st_uid == Process.myUid() && st.st_nlink == 1L &&
            Files.getPosixFilePermissions(file, NOFOLLOW_LINKS) == privateFile &&
            a.size() in 1L..256L)
        return a
    }

    private fun forceDirectory(dir: Path) {
        val before = Os.lstat(dir.toString())
        val fd = Os.open(dir.toString(), OsConstants.O_RDONLY or OsConstants.O_NONBLOCK or
            OsConstants.O_NOFOLLOW or OsConstants.O_CLOEXEC, 0)
        try {
            val active = Os.fstat(fd)
            check(OsConstants.S_ISDIR(active.st_mode) && active.st_uid == Process.myUid() &&
                active.st_dev == before.st_dev && active.st_ino == before.st_ino)
            Os.fsync(fd)
        } finally { Os.close(fd) }
        val after = Os.lstat(dir.toString())
        check(after.st_dev == before.st_dev && after.st_ino == before.st_ino)
    }

    private fun namespace(dir: Path): Set<String> =
        Files.newDirectoryStream(dir).use { paths ->
            paths.map { it.fileName.toString() }.filter { it.startsWith(PREFIX) }.toSet()
        }

    private fun aliases(): Set<String> {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.aliases()
        return keys.toList().filter { it.startsWith(KEY_PREFIX) }.toSet()
    }

    private fun readRequest(dir: Path): BetaGenesisInstallRequest {
        val path = dir.resolve(REQUEST)
        val before = requireFile(path)
        val encoded = FileChannel.open(path, READ, NOFOLLOW_LINKS).use { channel ->
            check(channel.size() == before.size())
            val b = ByteBuffer.allocate(before.size().toInt())
            while (b.hasRemaining()) check(channel.read(b) > 0)
            check(channel.read(ByteBuffer.allocate(1)) == -1 && channel.size() == before.size())
            b.array()
        }
        val after = requireFile(path)
        check(before.fileKey() == after.fileKey() && before.size() == after.size() &&
            before.lastModifiedTime() == after.lastModifiedTime())
        val request = decode(encoded)
        check(namespace(dir) == setOf(PREFIX + request.installationId) &&
            aliases() == setOf(KEY_PREFIX + request.installationId)) { "Unknown or missing Alpha finance identity" }
        return request
    }

    internal fun supportsFx(context: Context):Boolean = runCatching { readRequest(base(context)).descriptor.schemaSetFingerprint==SCHEMA }.getOrDefault(false)

    private fun observe(context: Context, request: BetaGenesisInstallRequest): Evidence {
        val platform = FaroV5BetaAndroidGenesisIdentity.platformAlphaFinance(context, request)
        val material = BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(platform, materialGate)
        check(material.material.request == request && material.material.platformIdentitySha256 == platform.identitySha256)
        return Evidence(request, platform.identitySha256, material)
    }

    /** First explicit enrollment only. Residue is a hard stop, never a reset. */
    @Synchronized internal fun enroll(context: Context): Evidence {
        val dir = base(context)
        val path = dir.resolve(REQUEST)
        check(Files.notExists(path, NOFOLLOW_LINKS) && namespace(dir).isEmpty() && aliases().isEmpty())
        val request = createRequest()
        val encoded = encode(request)
        Files.newByteChannel(path, setOf<java.nio.file.OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
            PosixFilePermissions.asFileAttribute(privateFile)).use { raw ->
            check(raw is FileChannel)
            val b = ByteBuffer.wrap(encoded)
            while (b.hasRemaining()) check(raw.write(b) > 0)
            raw.force(true)
        }
        check(requireFile(path).size() == encoded.size.toLong())
        forceDirectory(dir)
        FaroV5BetaAndroidGenesisIdentity.createFreshAlphaFinance(context, request)
        check(readRequest(dir) == request)
        val platform = FaroV5BetaAndroidGenesisIdentity.platformAlphaFinance(context, request)
        FaroV5BetaAndroidGenesisStage.buildAndSealAlphaFinance(platform, materialGate,
            maxOf(System.currentTimeMillis(), request.descriptor.createdAtEpochMillis))
        FileBetaGenesisFirstPointer.selectAndroidAlphaFinance(platform, materialGate)
        BetaGenesisMaterialPin.certifyAndroidAlphaFinance(platform, materialGate)
        BetaGenesisMaterialAdmission.prepareAndroidAlphaFinance(platform, materialGate)
        return observe(context, request)
    }

    /** Reopen an existing authenticated material phase; no re-enrollment, new key, repair or write grant. */
    @Synchronized internal fun inspect(context: Context): Evidence =
        observe(context, readRequest(base(context)))

    /** Existing authenticated binding only; no new root, no raw DEV proof. */
    @Synchronized internal fun financePlatform(context: Context): BetaGenesisAlphaFinancePlatform {
        val request = readRequest(base(context))
        val platform = FaroV5BetaAndroidGenesisIdentity.platformAlphaFinance(context, request)
        BetaGenesisMaterialAdmission.inspectAndroidAlphaFinance(platform, materialGate)
        return platform
    }

    internal fun isEnrollmentPresent(context: Context): Boolean =
        Files.exists(base(context).resolve(REQUEST), NOFOLLOW_LINKS)

    /** Recovery of an existing authenticated first-pointer intent only. Never reconstructs a missing root. */
    @Synchronized internal fun recoverSelectedPointer(context: Context): FileBetaGenesisFirstPointer.Evidence {
        val request = readRequest(base(context))
        val platform = FaroV5BetaAndroidGenesisIdentity.platformAlphaFinance(context, request)
        return FileBetaGenesisFirstPointer.recoverAndroidAlphaFinance(platform, materialGate)
    }
}
