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
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import java.time.ZoneId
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
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceAccountHost
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceExpenseHost
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceIncomeHost
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceTransferHost
import ar.com.faro.v5.maintenance.Sql16DevProductFinanceBudgetHost
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import javax.crypto.SecretKey

/** This setup is independent of owner confirmation and never grants access to business data. */
internal object FaroV5ProductFinanceSyntheticRead {
    const val ROOT = Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_ROOT
    const val RECORD = "faro-p003a-finance-enrollment-v1.receipt"
    internal const val DASHBOARD_ROOT = Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_ROOT
    internal const val DASHBOARD_RECORD = "faro-d25-dashboard-enrollment-v1.witness"
    internal const val OBLIGATION_RECORD = "faro-p0a-obligation-install-v1.witness"
    private const val MAX_ZIP = 16 * 1024 * 1024
    private val HEX = Regex("[a-f0-9]{64}")
    private val PART = Regex("[a-zA-Z0-9._-]{1,140}")

    private enum class Profile(
        val root: String, val record: String, val lock: String, val key: String, val asset: String,
        val purpose: String, val operation: String, val generation: String, val sequence: Long,
    ) {
        READ(ROOT, RECORD, "faro-p003a-finance-enrollment-v1.lock", "faro.product.p003a.finance.enrollment.v1",
            "faro-product-finance-enrollment", "FARO_PRODUCT_FINANCE_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_SEQUENCE),
        DASHBOARD_READ(DASHBOARD_ROOT, DASHBOARD_RECORD, "faro-d25-dashboard-enrollment-v1.lock",
            "faro.product.d25.dashboard.enrollment.v1", "faro-product-finance-dashboard-enrollment",
            "FARO_PRODUCT_FINANCE_DASHBOARD_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_OPERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_GENERATION, Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_SEQUENCE),
        OBLIGATION_READ(Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_ROOT, OBLIGATION_RECORD,
            "faro-p0a-obligation-install-v1.lock", "faro.product.p0a.obligation.enrollment.v1",
            "faro-product-obligation-enrollment", "FARO_PRODUCT_OBLIGATION_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_OPERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_GENERATION, Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_SEQUENCE),
        WRITE_SEED(Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_ROOT, FaroV5ProductFinanceWriteEnrollment.RECORD,
            "faro-p004c1-finance-write-enrollment-v1.lock", "faro.product.p004c1.finance.write.enrollment.v1",
            "faro-product-finance-write-enrollment", "FARO_PRODUCT_FINANCE_WRITE_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_SEQUENCE),
        ACCOUNT_SEED(Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_ROOT, "faro-p004d1b-account-install-v1.witness",
            "faro-p004d1b-account-install-v1.lock", "faro.product.p004d1b.account.enrollment.v1",
            "faro-product-account-enrollment", "FARO_PRODUCT_ACCOUNT_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_SEQUENCE),
        EXPENSE_SEED(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT, "faro-p004d2-expense-install-v1.witness",
            "faro-p004d2-expense-install-v1.lock", "faro.product.p004d2.expense.enrollment.v1",
            "faro-product-expense-enrollment", "FARO_PRODUCT_EXPENSE_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_SEQUENCE),
        INCOME_SEED(Sql16DevSyntheticEnrollment.PRODUCT_INCOME_ROOT, "faro-p0b-income-install-v1.witness",
            "faro-p0b-income-install-v1.lock", "faro.product.p0b.income.enrollment.v1",
            "faro-product-income-enrollment", "FARO_PRODUCT_INCOME_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_INCOME_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_INCOME_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_INCOME_SEQUENCE),
        TRANSFER_SEED(Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_ROOT, "faro-p004d3-transfer-install-v1.witness",
            "faro-p004d3-transfer-install-v1.lock", "faro.product.p004d3.transfer.enrollment.v1",
            "faro-product-transfer-enrollment", "FARO_PRODUCT_TRANSFER_ENROLLMENT_V1",
            Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_OPERATION, Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_GENERATION,
            Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_SEQUENCE);

        val gate = SingleProcessMaterialWriteGate()
    }
    private val directoryMode = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))

    private class Manifest(val profile: Profile, val expected: Sql16DevSyntheticEnrollment.Expected,
        val bundle: String, val digest: String, val allocation: Sql16DevSyntheticEnrollment.ProductObligationAllocation?)

    fun isOffered(context: Context): Boolean = isolated(context) && runCatching {
        context.assets.open("${Profile.READ.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${Profile.READ.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    internal fun obligationIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        val profile = Profile.OBLIGATION_READ
        context.assets.open("${profile.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${profile.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    /** Separate gesture-bound owner read. Revalidation cannot provision an installation. */
    @Synchronized
    internal fun readObligation(
        context: Context, account: Sql16DevSyntheticEnrollment.ProductFinanceAccount,
        window: Sql16DevSyntheticEnrollment.ProductFinanceWindow, zone: ZoneId, asOf: Long, exact: String?,
        provision: Boolean, live: () -> Boolean,
    ): Sql16DevSyntheticEnrollment.ProductObligationObservation? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.OBLIGATION_READ
        return runCatching {
            if (provision && exact == null) setup(app, live, profile) {}
            authenticated(app, live, profile) { root, expected, pin, owner ->
                val assignment = checkNotNull(manifest(app, profile).allocation)
                Sql16DevSyntheticEnrollment.readProductObligation(root, owner, expected, pin, assignment,
                    account, window, zone, asOf, exact, live)
            }
        }.onFailure {
            android.util.Log.w("FaroP003ADev", "Exact obligation read unavailable: ${it.javaClass.simpleName}")
        }.getOrNull()?.takeIf { live() }
    }

    /** Agenda-only consultation of the previously certified exact pesos obligation, current period. */
    internal fun readAgendaObligation(context: Context, zone: ZoneId, cut: Long,
        provision: Boolean, live: () -> Boolean): Sql16DevSyntheticEnrollment.ProductObligationObservation? =
        readObligation(context, Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS,
            Sql16DevSyntheticEnrollment.ProductFinanceWindow.CURRENT, zone, cut, null, provision, live)

    /** Explicit Finance gesture only; technical installation witness is not a read grant. */
    @Synchronized
    fun read(
        context: Context, account: Sql16DevSyntheticEnrollment.ProductFinanceAccount,
        window: Sql16DevSyntheticEnrollment.ProductFinanceWindow,
        principalHash: String, epoch: String, zone: ZoneId, asOf: Long, live: () -> Boolean,
    ): W08BalanceProjection.Result? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        var stage = "enrollment"
        return runCatching {
            val app = context.applicationContext
            setup(app, live, Profile.READ) { stage = "enrollment/$it" }
            stage = "verify-installation"
            authenticated(app, live, Profile.READ) { root, expected, pin, owner ->
                stage = "exact-finance-query"
                val scope = Sql16DevSyntheticEnrollment.ReadScope(principalHash, epoch, live)
                Sql16DevSyntheticEnrollment.readProductFinance(root, owner, expected, pin, account, window, scope, zone, asOf)
            }
        }.onFailure {
            val trace = it.stackTrace.filter { frame -> frame.className.startsWith("ar.com.faro.v5.") }
                .take(4).joinToString(" > ") { frame ->
                    "${frame.className.substringAfterLast('.')}.${frame.methodName}:${frame.lineNumber}"
                }
            Log.w("FaroP003ADev", "Synthetic finance unavailable at $stage (${it.javaClass.simpleName}); $trace")
        }.getOrNull()?.takeIf { live() }?.also { Log.d("FaroP003ADev", "Pinned Finance projection read completed") }
    }

    fun dashboardIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        val profile=Profile.DASHBOARD_READ
        context.assets.open("${profile.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${profile.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    @Synchronized
    fun readDashboard(
        context: Context, currency: ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode,
        principalHash: String, epoch: String, zone: ZoneId, asOf: Long, live: () -> Boolean,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceDashboard? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        val app=context.applicationContext
        val profile=Profile.DASHBOARD_READ
        return runCatching {
            setup(app,live,profile) {}
            authenticated(app,live,profile) { root,expected,pin,owner ->
                Sql16DevSyntheticEnrollment.readProductFinanceDashboard(root,owner,expected,pin,currency,
                    Sql16DevSyntheticEnrollment.ReadScope(principalHash,epoch,live),zone,asOf)
            }
        }.getOrNull()?.takeIf { live() }
    }

    @Synchronized
    fun dashboardStillVerified(context: Context, live: () -> Boolean): Boolean =
        isolated(context) && live() && runCatching {
            authenticated(context.applicationContext,live,Profile.DASHBOARD_READ) { root,expected,pin,owner ->
                Sql16DevSyntheticEnrollment.verify(root,owner,expected,pin)
            }
        }.isSuccess && live()

    @Synchronized
    fun readInventory(
        context: Context, principalHash: String, epoch: String, zone: ZoneId, asOf: Long,
        live: () -> Boolean,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceInventory? {
        check(Looper.myLooper() != Looper.getMainLooper())
        if (!isolated(context) || !live()) return null
        val app = context.applicationContext
        return runCatching {
            setup(app, live, Profile.READ) {}
            authenticated(app, live, Profile.READ) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.readProductFinanceInventory(root, owner, expected, pin,
                    Sql16DevSyntheticEnrollment.ReadScope(principalHash, epoch, live), zone, asOf)
            }
        }.getOrNull()?.takeIf { live() }
    }

    @Synchronized
    fun isStillVerified(context: Context, live: () -> Boolean): Boolean =
        isolated(context) && live() && runCatching {
            authenticated(context.applicationContext, live, Profile.READ) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.verify(root, owner, expected, pin)
            }
        }.isSuccess && live()

    /** Only the fixed technical seed profile can be selected here, and nothing is lent to callers. */
    @Synchronized
    internal fun checkWriteSeed(context: Context, live: () -> Boolean, prepare: Boolean): Boolean {
        if (!isolated(context) || !live() || Looper.myLooper() == Looper.getMainLooper()) return false
        return runCatching {
            val app = context.applicationContext
            if (prepare) setup(app, live, Profile.WRITE_SEED) {}
            authenticated(app, live, Profile.WRITE_SEED) { root, expected, pin, owner ->
                Sql16DevSyntheticEnrollment.verifyProductFinanceWriteSeed(root, owner, expected, pin, live)
            }
        }.isSuccess && live()
    }

    internal fun exactBudget(
        context: Context, ownerWorkspace: ConversationWorkspaceStore, workspaceIdentity: String,
        gesture: Sql16DevProductFinanceBudgetHost.Gesture, prior: Sql16DevProductFinanceBudgetHost.Display?,
        fence: ProductChatCommitFence, live: () -> Boolean,
    ): Sql16DevProductFinanceBudgetHost.Display? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.WRITE_SEED
        if (gesture == Sql16DevProductFinanceBudgetHost.Gesture.OPEN) setup(app, live, profile) {}
        return authenticated(app, live, profile) { _, expected, pin, owner ->
            val parent = app.noBackupFilesDir.toPath().toRealPath()
            val manifest = manifest(app, profile)
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
            val record = parent.resolve("faro-p004c2-exact-budget-intent-v1.witness")
            fun signature(file: String, body: String): String = hex(Mac.getInstance("HmacSHA256").apply { init(key) }
                .doFinal("FARO_P004C2_INTENT_V1\n${manifest.digest}\n$pin\n$file\n$body".toByteArray(Charsets.US_ASCII)))
            owner.productExactFinanceBudget(expected, pin, ownerWorkspace, workspaceIdentity, gesture, prior, { file ->
                if (Files.notExists(record, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(record, NOFOLLOW_LINKS) &&
                        (Files.getAttribute(record, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val bytes = Files.newInputStream(record, READ, NOFOLLOW_LINKS).use { it.readNBytes(2049) }
                    val parts = bytes.toString(Charsets.US_ASCII).split('\n')
                    check(bytes.size <= 2048 && parts.size == 8 && parts.last().isEmpty())
                    val body = parts.take(6).joinToString("\n")
                    check(MessageDigest.isEqual(parts[6].toByteArray(Charsets.US_ASCII),
                        signature(file, body).toByteArray(Charsets.US_ASCII)))
                    Sql16DevProductFinanceBudgetHost.Proof(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
                }
            }, { file, proof ->
                check(live())
                val values = listOf(proof.reviewId, proof.workspaceIdentity, proof.transaction,
                    proof.fingerprint, proof.receipt, proof.realityDigest)
                check(values.all { value -> value.length in 1..160 && value.all { it.code in 33..126 } })
                val body = values.joinToString("\n")
                val data = ByteBuffer.wrap("$body\n${signature(file, body)}\n".toByteArray(Charsets.US_ASCII))
                FileChannel.open(record, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                    while (data.hasRemaining()) check(out.write(data) > 0)
                    out.force(true)
                }
                sync(parent)
                check(live())
            }, live, fence)
        }
    }

    internal fun accountIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        context.assets.open("${Profile.ACCOUNT_SEED.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${Profile.ACCOUNT_SEED.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    internal fun exactAccount(
        context: Context, ownerWorkspace: ConversationWorkspaceStore, workspaceIdentity: String,
        gesture: Sql16DevProductFinanceAccountHost.Gesture, prior: Sql16DevProductFinanceAccountHost.Display?,
        fence: ProductChatCommitFence, live: () -> Boolean,
    ): Sql16DevProductFinanceAccountHost.Display? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.ACCOUNT_SEED
        if (gesture == Sql16DevProductFinanceAccountHost.Gesture.OPEN) setup(app, live, profile) { stage ->
            android.util.Log.d("FaroP004D1B", "Account enrollment: $stage")
        }
        android.util.Log.d("FaroP004D1B", "Opening pinned account custody")
        return authenticated(app, live, profile) { _, expected, pin, owner ->
            android.util.Log.d("FaroP004D1B", "Authenticated account enrollment")
            val parent = app.noBackupFilesDir.toPath().toRealPath()
            val manifest = manifest(app, profile)
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
            val record = parent.resolve("faro-p004d1b-exact-account-intent-v1.witness")
            fun signature(file: String, body: String): String = hex(Mac.getInstance("HmacSHA256").apply { init(key) }
                .doFinal("FARO_P004D1B_ACCOUNT_INTENT_V1\n${manifest.digest}\n$pin\n$file\n$body".toByteArray(Charsets.US_ASCII)))
            owner.productExactFinanceAccountAndroid(expected, pin, ownerWorkspace, workspaceIdentity, gesture, prior, { file ->
                if (Files.notExists(record, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(record, NOFOLLOW_LINKS) &&
                        (Files.getAttribute(record, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val bytes = Files.newInputStream(record, READ, NOFOLLOW_LINKS).use { it.readNBytes(2049) }
                    val parts = bytes.toString(Charsets.US_ASCII).split('\n')
                    check(bytes.size <= 2048 && parts.size == 8 && parts.last().isEmpty())
                    val body = parts.take(6).joinToString("\n")
                    check(MessageDigest.isEqual(parts[6].toByteArray(Charsets.US_ASCII),
                        signature(file, body).toByteArray(Charsets.US_ASCII)))
                    Sql16DevProductFinanceAccountHost.Proof(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
                }
            }, { file, proof ->
                check(live())
                val values = listOf(proof.reviewId, proof.workspaceIdentity, proof.transaction,
                    proof.fingerprint, proof.receipt, proof.realityDigest)
                check(values.all { value -> value.length in 1..160 && value.all { it.code in 33..126 } })
                val body = values.joinToString("\n")
                val data = ByteBuffer.wrap("$body\n${signature(file, body)}\n".toByteArray(Charsets.US_ASCII))
                FileChannel.open(record, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                    while (data.hasRemaining()) check(out.write(data) > 0)
                    out.force(true)
                }
                sync(parent)
                check(live())
            }, live, fence)
        }
    }

    internal fun expenseIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        context.assets.open("${Profile.EXPENSE_SEED.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${Profile.EXPENSE_SEED.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    internal fun exactExpense(
        context: Context, ownerWorkspace: ConversationWorkspaceStore, workspaceIdentity: String,
        gesture: Sql16DevProductFinanceExpenseHost.Gesture, prior: Sql16DevProductFinanceExpenseHost.Display?,
        fence: ProductChatCommitFence, live: () -> Boolean,
    ): Sql16DevProductFinanceExpenseHost.Display? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.EXPENSE_SEED
        if (gesture == Sql16DevProductFinanceExpenseHost.Gesture.OPEN) setup(app, live, profile) { stage ->
            android.util.Log.d("FaroP004D2", "Expense enrollment: $stage")
        }
        android.util.Log.d("FaroP004D2", "Opening pinned expense custody")
        return authenticated(app, live, profile) { _, expected, pin, owner ->
            android.util.Log.d("FaroP004D2", "Authenticated expense enrollment")
            val parent = app.noBackupFilesDir.toPath().toRealPath()
            val manifest = manifest(app, profile)
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
            val record = parent.resolve("faro-p004d2-exact-expense-intent-v1.witness")
            fun signature(file: String, body: String): String = hex(Mac.getInstance("HmacSHA256").apply { init(key) }
                .doFinal("FARO_P004D2_EXPENSE_INTENT_V1\n${manifest.digest}\n$pin\n$file\n$body".toByteArray(Charsets.US_ASCII)))
            owner.productExactFinanceExpenseAndroid(expected, pin, ownerWorkspace, workspaceIdentity, gesture, prior, { file ->
                if (Files.notExists(record, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(record, NOFOLLOW_LINKS) &&
                        (Files.getAttribute(record, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val bytes = Files.newInputStream(record, READ, NOFOLLOW_LINKS).use { it.readNBytes(2049) }
                    val parts = bytes.toString(Charsets.US_ASCII).split('\n')
                    check(bytes.size <= 2048 && parts.size == 8 && parts.last().isEmpty())
                    val body = parts.take(6).joinToString("\n")
                    check(MessageDigest.isEqual(parts[6].toByteArray(Charsets.US_ASCII),
                        signature(file, body).toByteArray(Charsets.US_ASCII)))
                    Sql16DevProductFinanceExpenseHost.Proof(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
                }
            }, { file, proof ->
                check(live())
                val values = listOf(proof.reviewId, proof.workspaceIdentity, proof.transaction,
                    proof.fingerprint, proof.receipt, proof.realityDigest)
                check(values.all { value -> value.length in 1..160 && value.all { it.code in 33..126 } })
                val body = values.joinToString("\n")
                val data = ByteBuffer.wrap("$body\n${signature(file, body)}\n".toByteArray(Charsets.US_ASCII))
                FileChannel.open(record, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                    while (data.hasRemaining()) check(out.write(data) > 0)
                    out.force(true)
                }
                sync(parent)
                check(live())
            }, live, fence)
        }
    }

    internal fun incomeIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        context.assets.open("${Profile.INCOME_SEED.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${Profile.INCOME_SEED.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    internal fun exactIncome(
        context: Context, ownerWorkspace: ConversationWorkspaceStore, workspaceIdentity: String,
        gesture: Sql16DevProductFinanceIncomeHost.Gesture, prior: Sql16DevProductFinanceIncomeHost.Display?,
        fence: ProductChatCommitFence, live: () -> Boolean,
    ): Sql16DevProductFinanceIncomeHost.Display? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.INCOME_SEED
        if (gesture == Sql16DevProductFinanceIncomeHost.Gesture.OPEN) setup(app, live, profile) { stage ->
            android.util.Log.d("FaroP0B", "Income enrollment: $stage")
        }
        android.util.Log.d("FaroP0B", "Opening pinned income custody")
        return authenticated(app, live, profile) { _, expected, pin, owner ->
            android.util.Log.d("FaroP0B", "Authenticated income enrollment")
            val parent = app.noBackupFilesDir.toPath().toRealPath()
            val manifest = manifest(app, profile)
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
            val record = parent.resolve("faro-p0b-exact-income-intent-v1.witness")
            fun signature(file: String, body: String): String = hex(Mac.getInstance("HmacSHA256").apply { init(key) }
                .doFinal("FARO_P0B_INCOME_INTENT_V1\n${manifest.digest}\n$pin\n$file\n$body".toByteArray(Charsets.US_ASCII)))
            owner.productExactFinanceIncomeAndroid(expected, pin, ownerWorkspace, workspaceIdentity, gesture, prior, { file ->
                if (Files.notExists(record, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(record, NOFOLLOW_LINKS) &&
                        (Files.getAttribute(record, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val bytes = Files.newInputStream(record, READ, NOFOLLOW_LINKS).use { it.readNBytes(2049) }
                    val parts = bytes.toString(Charsets.US_ASCII).split('\n')
                    check(bytes.size <= 2048 && parts.size == 8 && parts.last().isEmpty())
                    val body = parts.take(6).joinToString("\n")
                    check(MessageDigest.isEqual(parts[6].toByteArray(Charsets.US_ASCII),
                        signature(file, body).toByteArray(Charsets.US_ASCII)))
                    Sql16DevProductFinanceIncomeHost.Proof(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
                }
            }, { file, proof ->
                check(live())
                val values = listOf(proof.reviewId, proof.workspaceIdentity, proof.transaction,
                    proof.fingerprint, proof.receipt, proof.realityDigest)
                check(values.all { value -> value.length in 1..160 && value.all { it.code in 33..126 } })
                val body = values.joinToString("\n")
                val data = ByteBuffer.wrap("$body\n${signature(file, body)}\n".toByteArray(Charsets.US_ASCII))
                FileChannel.open(record, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                    while (data.hasRemaining()) check(out.write(data) > 0)
                    out.force(true)
                }
                sync(parent)
                check(live())
            }, live, fence)
        }
    }

    internal fun transferIsOffered(context: Context): Boolean = isolated(context) && runCatching {
        context.assets.open("${Profile.TRANSFER_SEED.asset}.properties").use { it.read() } >= 0 &&
            context.assets.open("${Profile.TRANSFER_SEED.asset}.zip").use { it.read() } >= 0
    }.getOrDefault(false)

    internal fun exactTransfer(
        context: Context, ownerWorkspace: ConversationWorkspaceStore, workspaceIdentity: String,
        gesture: Sql16DevProductFinanceTransferHost.Gesture, prior: Sql16DevProductFinanceTransferHost.Display?,
        fence: ProductChatCommitFence, live: () -> Boolean,
    ): Sql16DevProductFinanceTransferHost.Display? {
        if (Looper.myLooper() == Looper.getMainLooper() || !isolated(context) || !live()) return null
        val app = context.applicationContext
        val profile = Profile.TRANSFER_SEED
        if (gesture == Sql16DevProductFinanceTransferHost.Gesture.OPEN) setup(app, live, profile) { stage ->
            android.util.Log.d("FaroP004D3", "Transfer enrollment: $stage")
        }
        android.util.Log.d("FaroP004D3", "Opening pinned transfer custody")
        return authenticated(app, live, profile) { _, expected, pin, owner ->
            android.util.Log.d("FaroP004D3", "Authenticated transfer enrollment")
            val parent = app.noBackupFilesDir.toPath().toRealPath()
            val manifest = manifest(app, profile)
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = checkNotNull(keys.getKey(profile.key, null) as? SecretKey)
            val record = parent.resolve("faro-p004d3-exact-transfer-intent-v1.witness")
            fun signature(file: String, body: String): String = hex(Mac.getInstance("HmacSHA256").apply { init(key) }
                .doFinal("FARO_P004D3_TRANSFER_INTENT_V1\n${manifest.digest}\n$pin\n$file\n$body".toByteArray(Charsets.US_ASCII)))
            owner.productExactFinanceTransferAndroid(expected, pin, ownerWorkspace, workspaceIdentity, gesture, prior, { file ->
                if (Files.notExists(record, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(record, NOFOLLOW_LINKS) &&
                        (Files.getAttribute(record, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val bytes = Files.newInputStream(record, READ, NOFOLLOW_LINKS).use { it.readNBytes(2049) }
                    val parts = bytes.toString(Charsets.US_ASCII).split('\n')
                    check(bytes.size <= 2048 && parts.size == 8 && parts.last().isEmpty())
                    val body = parts.take(6).joinToString("\n")
                    check(MessageDigest.isEqual(parts[6].toByteArray(Charsets.US_ASCII),
                        signature(file, body).toByteArray(Charsets.US_ASCII)))
                    Sql16DevProductFinanceTransferHost.Proof(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
                }
            }, { file, proof ->
                check(live())
                val values = listOf(proof.reviewId, proof.workspaceIdentity, proof.transaction,
                    proof.fingerprint, proof.receipt, proof.realityDigest)
                check(values.all { value -> value.length in 1..160 && value.all { it.code in 33..126 } })
                val body = values.joinToString("\n")
                val data = ByteBuffer.wrap("$body\n${signature(file, body)}\n".toByteArray(Charsets.US_ASCII))
                FileChannel.open(record, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                    while (data.hasRemaining()) check(out.write(data) > 0)
                    out.force(true)
                }
                sync(parent)
                check(live())
            }, live, fence)
        }
    }

    private fun <T> authenticated(context: Context, live: () -> Boolean, profile: Profile,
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
                val pin = verifyReceipt(parent.resolve(profile.record), manifest, key)
                val root = parent.resolve(profile.root)
                return owner(context, root, profile).use {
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

    private fun setup(context: Context, live: () -> Boolean, profile: Profile, checkpoint: (String) -> Unit) {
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
                    val pin = verifyReceipt(receipt, manifest, key)
                    owner(context, root, profile).use { Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin) }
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
                owner(context, root, profile).use {
                    checkpoint("authenticate-and-enroll-pristine")
                    val pin = Sql16DevSyntheticEnrollment.enrollFresh(root, it, manifest.expected)
                    checkpoint("verify-pinned-target")
                    when (profile) {
                        Profile.WRITE_SEED -> Sql16DevSyntheticEnrollment.verifyProductFinanceWriteSeed(root, it, manifest.expected, pin, live)
                        Profile.ACCOUNT_SEED -> Sql16DevSyntheticEnrollment.verifyProductAccountEnrollment(root, it, manifest.expected, pin)
                        Profile.EXPENSE_SEED -> Sql16DevSyntheticEnrollment.verifyProductExpenseEnrollment(root, it, manifest.expected, pin)
                        Profile.INCOME_SEED -> Sql16DevSyntheticEnrollment.verifyProductIncomeEnrollment(root, it, manifest.expected, pin)
                        Profile.TRANSFER_SEED -> Sql16DevSyntheticEnrollment.verifyProductTransferEnrollment(root, it, manifest.expected, pin)
                        Profile.READ, Profile.DASHBOARD_READ -> Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin)
                        Profile.OBLIGATION_READ -> Sql16DevSyntheticEnrollment.verify(root, it, manifest.expected, pin)
                    }
                    if (profile != Profile.READ) check(live())
                    checkpoint("create-installation-key")
                    val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                        .apply { init(KeyGenParameterSpec.Builder(profile.key, KeyProperties.PURPOSE_SIGN).build()) }
                        .generateKey()
                    if (profile != Profile.READ) check(live())
                    checkpoint("publish-local-witness")
                    val record = "$pin\n${mac(key, manifest, pin)}\n".toByteArray(Charsets.US_ASCII)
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

    private fun owner(context: Context, root: Path, profile: Profile): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            root, profile.gate, { isolated(context) }, FaroV5Sql16AndroidNoReplace.forProductFinanceDev(context),
        )

    private fun manifest(context: Context, profile: Profile): Manifest {
        val raw = context.assets.open("${profile.asset}.properties").use { it.readNBytes(8193) }
        check(raw.size in 1..8192)
        val m = Properties().apply { raw.inputStream().use { load(it) } }
        val fields = setOf("purpose", "operation", "target", "sequence", "seal", "bundle")
        val extra = if (profile == Profile.OBLIGATION_READ)
            setOf("anchor", "assigned_account", "assigned_currency", "current_item", "future_item") else emptySet()
        check(m.stringPropertyNames() == fields + extra)
        check(m.getProperty("purpose") == profile.purpose)
        val expected = Sql16DevSyntheticEnrollment.Expected(
            MaintenanceOperationId(checkNotNull(m.getProperty("operation"))),
            ActiveGenerationPointer(checkNotNull(m.getProperty("sequence")).toLong(),
                StorageGenerationId(checkNotNull(m.getProperty("target")))),
            checkNotNull(m.getProperty("seal")),
        )
        check(expected.operation.value == profile.operation && expected.pointer.generationId.value == profile.generation &&
            expected.pointer.sequence == profile.sequence)
        val bundle = checkNotNull(m.getProperty("bundle"))
        check(HEX.matches(bundle))
        val allocation = if (profile == Profile.OBLIGATION_READ) {
            Sql16DevSyntheticEnrollment.ProductObligationAllocation(java.time.YearMonth.parse(m.getProperty("anchor")),
                m.getProperty("assigned_account"), m.getProperty("assigned_currency"),
                m.getProperty("current_item"), m.getProperty("future_item"))
        } else null
        return Manifest(profile, expected, bundle, sha(raw), allocation)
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
            signature.toByteArray(Charsets.US_ASCII), mac(key, manifest, pin).toByteArray(Charsets.US_ASCII),
        ))
        return pin
    }

    private fun mac(key: SecretKey, manifest: Manifest, pin: String): String =
        hex(Mac.getInstance("HmacSHA256").apply { init(key) }
            .doFinal("${manifest.profile.purpose}\n${manifest.digest}\n$pin\n".toByteArray(Charsets.US_ASCII)))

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
