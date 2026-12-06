package ar.com.faro.v5.app

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import ar.com.faro.v5.generation.FaroV5StockReadGrant
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import ar.com.faro.v5.surface.FaroV5ExactMatterRadarMount
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking

/** DEV-only app: no FARO shipping CompositionRoot, WorkManager, or model bootstrap. */
class FaroV5V2CoreDevApplication : Application() {
    // In-process handoff from trusted provisioning only; never restored from an Intent or state.
    private val kitchenTicketWatchers = java.util.concurrent.CopyOnWriteArraySet<Runnable>()
    @Volatile internal var kitchenDevTicket: FaroV5KitchenDevTicket? = null
        set(value) {
            field = value
            // Even reissuing the same object ends observers of the preceding grant.
            kitchenTicketWatchers.forEach { observer -> runCatching { observer.run() } }
        }

    internal fun onKitchenTicketInvalidated(observer: Runnable): AutoCloseable {
        kitchenTicketWatchers.add(observer)
        return AutoCloseable { kitchenTicketWatchers.remove(observer) }
    }
    @Volatile internal var kitchenOperatorHandoff: FaroV5KitchenDevOperatorHandoff? = null
    @Volatile internal var kitchenPreparationHandoff: FaroV5KitchenDevPreparationHandoff? = null
}

internal object FaroV5V2CoreDevPackagePolicy {
    // Explicitly approved sandbox-separated DEV application IDs only. Never use suffix/wildcard matching.
    private const val ORIGINAL_DEV = "ar.com.faro.alpha.v2coredev"
    private const val W11_SYNTHETIC_COMPANION = "ar.com.faro.alpha.w11g15dev"
    private const val G15_ISOLATED_DEV = "ar.com.faro.g15isolated.v2coredev"
    private const val W01_FINANCE_DEV = "ar.com.faro.alpha.w01financedev"

    // This is an exact app identity gate, not an owner permission or a generic DEV allowlist.
    fun acceptsSyntheticEnrollment(packageName: String): Boolean =
        packageName == ORIGINAL_DEV || packageName == W11_SYNTHETIC_COMPANION

    fun accepts(packageName: String): Boolean =
        acceptsSyntheticEnrollment(packageName) || packageName == G15_ISOLATED_DEV ||
            packageName == "ar.com.faro.alpha.s3integrateddev" ||
            packageName == W01_FINANCE_DEV || packageName == W02_OBJECTIVES_DEV_ID || packageName == W03_MATTERS_DEV_ID
}

/**
 * The only launcher for the isolated V2 core package.
 * Explicit user action opens a durable local Workspace; no network, model,
 * reviewed Apply, Search ACL bypass, delivery, OS dispatch or credentials.
 */
open class FaroV5V2CoreDevActivity : ComponentActivity() {
    // Resolve only Android's trusted private parent (which may use a platform alias).
    // Do not dereference the named root: Core admission still rejects symlinks/replacement.
    protected fun canonicalNoBackupDevRoot(name: String) = noBackupFilesDir.toPath().toRealPath().resolve(name)
    internal open fun rootPath() = canonicalNoBackupDevRoot("faro-v2-core-dev-root")
    internal open fun screenTitle() = "FARO V2 — Núcleo local aislado"
    internal open fun screenDescription() = "Workspace, Chat y Buscar local. Sin Groq/IA, Apply, notificaciones ni conexión a Internet. Los datos de FARO habitual no se comparten."
    internal open fun addAdmissionControls(column: LinearLayout) = Unit
    internal open fun enablesW01Finance9(): Boolean = false
    internal open fun beginOpening(): FaroV5DevOpenAdmission? = null
    internal open fun trustedAssistantComponents(admission: FaroV5DevOpenAdmission): FaroV5TrustedAssistantComponents? = null
    // Inert in every variant except the explicitly isolated W01 DEV launcher.
    internal open fun skipChatSelectionForDedicatedRoute(): Boolean = false
    internal open fun exposesOwnerRadarNavigation(): Boolean = false
    internal open fun openOwnerRadarFromSurface(active: FaroV5V2CoreDevAuthority.Session): Boolean = false
    internal open fun onDedicatedOwnerSessionOpened(active: FaroV5V2CoreDevAuthority.Session): Boolean = false
    internal open fun onDedicatedOwnerSessionOpenedWithAvisos(
        active: FaroV5V2CoreDevAuthority.Session,
        avisosRead: ar.com.faro.v5.surface.FaroV5AvisosReadPort?,
    ): Boolean = onDedicatedOwnerSessionOpened(active)
    internal open fun onDedicatedOwnerOpenFailed() = Unit

    private val executor = Executors.newSingleThreadExecutor()
    private val opening = AtomicBoolean(false)
    private val disposed = AtomicBoolean(false)
    // Android can keep this Activity RESUMED and visible while a different split task owns focus.
    private val syntheticTopResumed = AtomicBoolean(false)
    private val syntheticFocusLossListeners = linkedSetOf<() -> Unit>()

    internal fun hasSyntheticTopFocus(): Boolean = syntheticTopResumed.get()

    internal fun onSyntheticFocusLoss(listener: () -> Unit) {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
        syntheticFocusLossListeners.add(listener)
    }

    internal fun removeSyntheticFocusLossListener(listener: () -> Unit) {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
        syntheticFocusLossListeners.remove(listener)
    }

    private fun revokeSyntheticTopFocus() {
        // Close backend liveness before any UI invalidation. The callback list is a snapshot
        // because consent shutdown can unregister itself during loss.
        if (syntheticTopResumed.getAndSet(false)) {
            syntheticFocusLossListeners.toList().forEach { it() }
        }
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (!FaroV5V2CoreDevPackagePolicy.acceptsSyntheticEnrollment(packageName)) return
        if (isTopResumedActivity) syntheticTopResumed.set(true) else revokeSyntheticTopFocus()
    }
    private val pendingActivityReadRequest = AtomicBoolean(false)
    private val pendingAvisosReadRequest = AtomicBoolean(false)
    private val pendingDueReadRequest = AtomicBoolean(false)
    private val pendingBookmarkReadRequest = AtomicBoolean(false)
    private var session: FaroV5V2CoreDevAuthority.Session? = null
    private var stockPanel: FaroV5W05StockReceiveDevPanel? = null
    private var kitchenPreparation: FaroV5W05KitchenDevPreparation? = null
    private var kitchenOperator: FaroV5W05KitchenDevOperator? = null
    private var kitchenPanel: FaroV5W05KitchenDevPanel? = null
    private var stockOverview: S4W05StockReadDevBinding? = null
    private val stockReadGate = SingleProcessMaterialWriteGate()
    private var stockReadEpoch = 0L
    private var sql11Probe: FaroV5W05Household11DevStartup? = null
    private lateinit var status: TextView
    private lateinit var openButton: Button
    private lateinit var activityButton: Button
    private lateinit var avisosButton: Button
    private lateinit var dueButton: Button
    private lateinit var bookmarksButton: Button
    private lateinit var upgradeButton: Button
    private var dueDisplay: TextView? = null
    private val sourceNavigationSequence = java.util.concurrent.atomic.AtomicLong(0)
    private var bookmarkFolderControls: FaroV5V2CoreDevBookmarkFolderControls? = null
    private var bookmarksDisplay: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(FaroV5V2CoreDevPackagePolicy.accepts(packageName)) {
            "V2 core development requires a separate Android application ID"
        }
        check((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            "V2 core development is debug-only"
        }
        check(!FaroV5HostCertification.V2_ACTIVE_ENABLED) {
            "V2 core development must not bypass the production V2 gate"
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val overview = stockOverview
                if (overview == null) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                } else {
                    overview.close()
                    stockOverview = null
                    closeKitchenPanel()
                    showLauncher()
                }
            }
        })
        showLauncher()
    }

    private fun showLauncher() {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        column.addView(TextView(this).apply {
            text = screenTitle()
            textSize = 22f
        })
        column.addView(TextView(this).apply {
            text = screenDescription()
        })
        status = TextView(this).apply { text = "Sin abrir. V2 habitual permanece apagada." }
        column.addView(status)
        addAdmissionControls(column)
        if (javaClass == FaroV5V2CoreDevActivity::class.java && FaroV5W09Sql16SyntheticSetup.isOffered(this)) {
            val setupStatus = TextView(this).apply { text = "Copia sintética sin verificar. No concede acceso a datos." }
            val setup = Button(this).apply {
                text = "Preparar o verificar copia SQL16 sintética"
                setOnClickListener {
                    if (!isEnabled || !isAttachedToWindow ||
                        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@setOnClickListener
                    isEnabled = false
                    setupStatus.text = "Verificando copia SQL16 sintética…"
                    executor.execute {
                        val ready = FaroV5W09Sql16SyntheticSetup.confirmFromLauncher(applicationContext)
                        runOnUiThread {
                            if (disposed.get() || !isAttachedToWindow) return@runOnUiThread
                            isEnabled = true
                            setupStatus.text = when {
                                !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ->
                                    "Volvé a verificar la copia sintética. No concede acceso a datos."
                                ready -> "Copia SQL16 sintética verificada. Sin permisos de lectura."
                                else -> "Copia SQL16 sintética no disponible. No se concedieron permisos."
                            }
                        }
                    }
                }
            }
            column.addView(setup)
            column.addView(setupStatus)
        }
        if (javaClass == FaroV5V2CoreDevActivity::class.java && FaroV5W10ReviewSyntheticSetup.isOffered(this)) {
            val reviewStatus = TextView(this).apply { text = "Copia de Review sin verificar. No concede permisos." }
            column.addView(Button(this).apply {
                text = "Preparar o verificar copia sintética de Review"
                setOnClickListener {
                    if (!isEnabled || !isAttachedToWindow ||
                        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@setOnClickListener
                    isEnabled = false
                    reviewStatus.text = "Verificando copia sintética de Review…"
                    executor.execute {
                        val ready = FaroV5W10ReviewSyntheticSetup.confirmFromLauncher(applicationContext)
                        runOnUiThread {
                            if (disposed.get() || !isAttachedToWindow) return@runOnUiThread
                            isEnabled = true
                            reviewStatus.text = when {
                                !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ->
                                    "Volvé a verificar la copia de Review. No concede permisos."
                                ready -> "Copia de Review verificada. No concede permisos de owners."
                                else -> "Copia de Review no disponible. No se concedieron permisos."
                            }
                        }
                    }
                }
            })
            column.addView(reviewStatus)
        }
        openButton = Button(this).apply {
            text = "Abrir Chat local de desarrollo"
            setOnClickListener { openLocalChat() }
        }
        column.addView(openButton)
        activityButton = Button(this).apply {
            text = "Abrir Chat y Actividad local"
            setOnClickListener { openLocalChat(requestActivityRead = true) }
        }
        column.addView(activityButton)
        avisosButton = Button(this).apply {
            text = "Consultar avisos registrados (DEV)"
            setOnClickListener { openLocalChat(requestAvisosRead = true) }
        }
        column.addView(avisosButton)
        dueButton = Button(this).apply {
            text = "Consultar vencimientos registrados (DEV)"
            setOnClickListener { openLocalChat(requestPendingRead = true) }
        }
        column.addView(dueButton)
        bookmarksButton = Button(this).apply {
            text = "Consultar Guardados locales (DEV)"
            setOnClickListener {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                    openLocalChat(requestBookmarkRead = true)
            }
        }
        column.addView(bookmarksButton)
        column.addView(TextView(this).apply {
            text = "Reality8 (solo DEV): crea una generación nueva y vacía. " +
                "NO copia datos de Reality7; la generación anterior queda intacta. " +
                "Primero debe estar inicializado el Chat local."
        })
        upgradeButton = Button(this).apply {
            text = "Crear Reality8 vacía (DEV)"
            setOnClickListener {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                    openLocalChat(requestPlanning8Upgrade = true)
            }
        }
        column.addView(upgradeButton)
        // Only the two strictly isolated V2 CORE DEV package IDs offer this
        // inspection. No SQL11 capability is added to W01/W03/S3 or shipping.
        if (FaroV5W05Household11DevStartup.permitsIsolatedDev(
                packageName,
                (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                FaroV5HostCertification.V2_ACTIVE_ENABLED,
            )) {
            column.addView(Button(this).apply {
                text = "Comprobar recuperación SQL11 (DEV, solo lectura)"
                setOnClickListener { inspectCommittedSql11() }
            })
            column.addView(Button(this).apply {
                text = "Comprobar SQL11 Evidence2 (DEV, solo lectura)"
                setOnClickListener { inspectEvidence2Sql11() }
            })
        }
        if (FaroV5W05StockPanelPolicy.permits(
                packageName,
                (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                FaroV5HostCertification.V2_ACTIVE_ENABLED,
            )) {
            column.addView(Button(this).apply {
                text = "Abrir recepción de stock (DEV)"
                setOnClickListener { openStockPanel() }
            })
            column.addView(Button(this).apply {
                text = "Leer stock en SmartCompra (DEV)"
                setOnClickListener { openStockOverview() }
            })
        }
        setContentView(ScrollView(this).apply {
            FaroV5NativeScreenInsets.protect(this)
            addView(column, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ))
        })
    }

    private fun openStockOverview() {
        val uid = applicationInfo.uid
        val foreground = {
            !disposed.get() && !isFinishing && !isDestroyed &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        if (!foreground() || opening.get() || uid != android.os.Process.myUid() ||
            application !is FaroV5V2CoreDevApplication ||
            !FaroV5W05StockPanelPolicy.permits(
                packageName, (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                FaroV5HostCertification.V2_ACTIVE_ENABLED,
            )
        ) return
        session?.close()
        session = null
        sql11Probe?.close()
        sql11Probe = null
        stockOverview?.close()
        stockReadEpoch = Math.addExact(stockReadEpoch, 1)
        val grant = FaroV5StockReadGrant(FaroV5W05StockPanelPolicy.principal(packageName, uid), stockReadEpoch)
        val overview = S4W05StockReadDevBinding.afterForegroundClick(
            rootPath(), grant, stockReadGate, executor, foreground,
        )
        stockOverview = overview
        closeKitchenPanel()
        val dev = application as FaroV5V2CoreDevApplication
        val ticket = dev.kitchenDevTicket
        val kitchen = FaroV5W05KitchenDevPanel(this, ticket, executor, foreground)
        kitchenPanel = kitchen
        val operator = dev.kitchenOperatorHandoff?.takeIf { android.os.Build.VERSION.SDK_INT >= 35 && it.read == ticket }?.let { handed ->
            FaroV5W05KitchenDevOperator(this, handed, executor, foreground,
                { dev.kitchenDevTicket == ticket && dev.kitchenOperatorHandoff === handed }, kitchen::refresh)
        }
        kitchenOperator = operator
        val prep = dev.kitchenPreparationHandoff?.takeIf {
            android.os.Build.VERSION.SDK_INT >= 35 && it.read == ticket
        }?.let { handed ->
            FaroV5W05KitchenDevPreparation(this, handed, executor, foreground,
                { dev.kitchenDevTicket == ticket && dev.kitchenPreparationHandoff === handed }, kitchen::refresh)
        }
        kitchenPreparation = prep
        FaroV5SurfaceHost.install(
            activity = this, stockReadState = overview.state, kitchenReadState = kitchen.state, onOpenKitchen = kitchen::open,
            kitchenOperatorState = operator?.state, kitchenActions = operator?.actions,
            kitchenPreparationState = prep?.state, kitchenPreparationActions = prep?.actions,
            radarUiPort = kitchen.radarPort,
        )
    }

    private fun openStockPanel() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            !opening.compareAndSet(false, true)) return
        try {
            session?.close()
            session = null
            sql11Probe?.close()
            sql11Probe = null
            stockPanel = FaroV5W05StockReceiveDevPanel(
                this, rootPath(), executor,
                { !disposed.get() && !isFinishing && !isDestroyed &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) },
                {
                    stockPanel = null
                    opening.set(false)
                },
            )
            stockPanel?.show()
        } catch (failure: Exception) {
            stockPanel?.close()
            opening.set(false)
            status.text = "No se pudo abrir el panel de stock DEV."
        }
    }

    /**
     * W05-C1C: separate from Chat and all production UI. A native foreground
     * click closes the previous graph before trying an already-authorized
     * SQL11 cutover's strict read-only startup/reopen. Never starts cutover.
     */
    private fun inspectCommittedSql11() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            !opening.compareAndSet(false, true)) return
        session?.close()
        session = null
        sql11Probe?.close()
        sql11Probe = null
        status.text = "Verificando SQL11 local, ticket, journal y cinco bases (DEV)…"
        executor.execute {
            val foreground = {
                !disposed.get() && !isFinishing && !isDestroyed &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
            val candidate = FaroV5W05Household11DevStartup(
                rootPath(), packageName, foreground, { session == null },
                (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            )
            val snapshot = runCatching { candidate.reopenReadOnly() }
                .getOrElse {
                    FaroV5W05Household11DevStartup.Snapshot(
                        ar.com.faro.v5.generation.FaroV5Household11ActiveDevReadHost.Status.BLOCKED)
                }
            runOnUiThread {
                try {
                    if (!foreground()) {
                        candidate.close()
                    } else if (snapshot.status ==
                        ar.com.faro.v5.generation.FaroV5Household11ActiveDevReadHost.Status.ACTIVE_ELEVEN) {
                        sql11Probe = candidate
                        status.text = "SQL11 DEV comprobada · necesidades " + snapshot.needs +
                            " (rev. " + snapshot.needRevision + "), recepciones " +
                            snapshot.receipts + " (rev. " + snapshot.receiptRevision +
                            "). Solo lectura. Stock real permanece apagado."
                    } else {
                        candidate.close()
                        status.text = "SQL11 DEV: " + snapshot.status.name +
                            ". No se activó inventario ni se alteraron los datos."
                    }
                } finally {
                    opening.set(false)
                }
            }
        }
    }

    private fun inspectEvidence2Sql11() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            !opening.compareAndSet(false, true)) return
        session?.close()
        session = null
        sql11Probe?.close()
        sql11Probe = null
        status.text = "Verificando SQL11 Evidence2 (DEV)…"
        val foreground = {
            !disposed.get() && !isFinishing && !isDestroyed &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        executor.execute {
            val snapshot = runCatching {
                FaroV5W05Household11Evidence2DevStartup(
                    rootPath(), packageName, foreground, { session == null },
                    (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                ).use { it.reopenReadOnly() }
            }.getOrNull()
            runOnUiThread {
                try {
                    if (foreground()) {
                        val active = ar.com.faro.v5.generation.FaroV5Household11Evidence2ActiveDevReadHost
                            .Status.ACTIVE_ELEVEN
                        status.text = if (snapshot != null && snapshot.status == active) {
                            "SQL11 Evidence2 DEV · necesidades ${snapshot.needs}, recepciones ${snapshot.receipts}"
                        } else {
                            "SQL11 Evidence2 DEV · ${snapshot?.status?.name ?: "BLOCKED"}"
                        }
                    }
                } finally {
                    opening.set(false)
                }
            }
        }
    }

    internal fun openLocalChat(
        requestActivityRead: Boolean = false,
        requestAvisosRead: Boolean = false,
        requestPendingRead: Boolean = false,
        requestPlanning8Upgrade: Boolean = false,
        requestBookmarkRead: Boolean = false,
        requestFinance9Upgrade: Boolean = false,
        requestAuxiliary4Upgrade: Boolean = false,
        onAccepted: () -> Unit = {},
    ) {
        if ((requestBookmarkRead || requestAvisosRead) && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (!opening.compareAndSet(false, true)) return
        onAccepted()
        // Only this dedicated foreground button can request an Activity read.
        pendingActivityReadRequest.set(requestActivityRead)
        pendingAvisosReadRequest.set(requestAvisosRead)
        pendingDueReadRequest.set(requestPendingRead)
        pendingBookmarkReadRequest.set(requestBookmarkRead)
        openButton.isEnabled = false
        activityButton.isEnabled = false
        avisosButton.isEnabled = false
        dueButton.isEnabled = false
        bookmarksButton.isEnabled = false
        upgradeButton.isEnabled = false
        // Revoke all old per-session read grants and close five SQLite stores
        // before the explicit Reality8 cutover can acquire the same global gate.
        session?.close()
        session = null
        val admission = try { beginOpening() } catch (_: Exception) {
            status.text = "No se abrió: confirmá plan Free y esperá el cierre anterior."
            listOf(openButton, activityButton, avisosButton, dueButton, bookmarksButton, upgradeButton).forEach { it.isEnabled = true }
            onDedicatedOwnerOpenFailed()
            opening.set(false)
            return
        }
        status.text = if (requestPlanning8Upgrade)
            "Verificando origen, journal y Reality8 vacía (DEV)…"
        else "Verificando journal y cinco bases locales…"
        executor.execute {
            var opened: FaroV5V2CoreDevAuthority.Session? = null
            val failure = runCatching {
                val root = rootPath()
                val authority = FaroV5V2CoreDevAuthority(root, admission,
                    w01Finance9 = enablesW01Finance9() &&
                        (packageName == S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID ||
                            packageName == W03_MATTERS_DEV_ID),
                )
                val foreground = {
                    !disposed.get() && !isFinishing && !isDestroyed &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                }
                val current = when {
                    requestAuxiliary4Upgrade -> authority.upgradeAuxiliary4AfterExplicitForegroundRequest(foreground)
                    requestFinance9Upgrade -> authority.upgradeFinance9AfterExplicitForegroundRequest(foreground)
                    requestPlanning8Upgrade -> authority.upgradePlanning8AfterExplicitForegroundRequest(foreground)
                    else -> authority.open()
                }
                opened = current
                if (admission != null) current.openAssistantPorts(trustedAssistantComponents(admission))
                // Reading Guardados never creates/selects a conversation.
                if (!requestBookmarkRead && !skipChatSelectionForDedicatedRoute()) {
                val snapshot = runBlocking { current.workspaceReadPort.readSnapshot() }
                if (snapshot.conversations.isEmpty()) {
                    check(runBlocking {
                        current.selectionPort.createAndSelect(
                            ConversationId("v2-core-dev-local-chat"),
                            System.currentTimeMillis(),
                            IdempotencyKey("v2-core-dev-create-local-chat"),
                        )
                    } is ConversationSelectionResult.Saved)
                } else if (snapshot.activeConversationId == null) {
                    check(runBlocking {
                        current.selectionPort.select(
                            snapshot.conversations.first().id,
                            IdempotencyKey("v2-core-dev-resume-local-chat"),
                        )
                    } is ConversationSelectionResult.Saved)
                }
                }
            }.exceptionOrNull()
            if (failure != null && opened == null) admission?.close()
            runOnUiThread {
                try {
                    if (disposed.get() || isFinishing || isDestroyed || admission?.live?.get() == false) {
                        pendingAvisosReadRequest.set(false)
                        pendingActivityReadRequest.set(false)
                        pendingDueReadRequest.set(false)
                        pendingBookmarkReadRequest.set(false)
                        opened?.close()
                    } else if (failure != null) {
                        opened?.close()
                        status.text = "No se abrió: ${failure.javaClass.simpleName}. Los datos permanecen intactos."
                        onDedicatedOwnerOpenFailed()
                        pendingAvisosReadRequest.set(false)
                        pendingActivityReadRequest.set(false)
                        pendingDueReadRequest.set(false)
                        pendingBookmarkReadRequest.set(false)
                        openButton.isEnabled = true
                        activityButton.isEnabled = true
                        avisosButton.isEnabled = true
                        dueButton.isEnabled = true
                        bookmarksButton.isEnabled = true
                        upgradeButton.isEnabled = true
                    } else {
                        val active = checkNotNull(opened)
                        session = active
                        // A background transition cancels the original click: no delayed grant.
                        val userRequestedActivity = pendingActivityReadRequest.getAndSet(false)
                        val activityRead = if (userRequestedActivity &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        ) active.openActivityAfterTrustedForegroundRequest(
                            application = application,
                            foreground = {
                                !disposed.get() && !isFinishing && !isDestroyed &&
                                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                        ) else null
                        val avisosRead = if (pendingAvisosReadRequest.getAndSet(false) &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        ) active.openAvisosAfterTrustedForegroundRequest(application) {
                            !disposed.get() && !isFinishing && !isDestroyed &&
                                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        } else null
                        val userRequestedPending = pendingDueReadRequest.getAndSet(false)
                        val userRequestedBookmarks = pendingBookmarkReadRequest.getAndSet(false)
                        if (onDedicatedOwnerSessionOpenedWithAvisos(active, avisosRead)) {
                            // W01-only route consumed the just-opened Session. Chat remains untouched.
                            listOf(openButton, activityButton, avisosButton, dueButton,
                                bookmarksButton, upgradeButton).forEach { it.isEnabled = true }
                        } else if (userRequestedBookmarks) {
                            openBookmarksView(active)
                        } else if (userRequestedPending) {
                            openPendingView(active)
                        } else FaroV5SurfaceHost.install(
                            activity = this,
                            workspaceReadPort = active.workspaceReadPort,
                            timelineReadPort = active.timelineReadPort,
                            selectionPort = active.selectionPort,
                            composerPort = active.composerPort,
                            reviewPort = active.assistantPorts?.reviewPort,
                            reviewDisclosureMode = ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                            applyRequestPort = active.assistantPorts?.applyRequestPort,
                            assistantTurnPort = active.assistantPorts?.assistantTurnPort,
                            assistantRequestMode = ar.com.faro.v5.surface.FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                            searchReadPort = active.searchReadPort,
                            activityReadPort = activityRead,
                            avisosReadPort = avisosRead,
                            bookmarkChatActions = active.bookmarkChatActions(application) {
                                session === active && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            syntheticMatterReviewViewFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W10ReviewSyntheticSetup.isOffered(this)
                            ) {
                                { isMatterRoute ->
                                    FaroV5W10SyntheticMatterReviewControls(this) {
                                        session === active && !disposed.get() && isMatterRoute() &&
                                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                    }
                                }
                            } else null,
                            syntheticReceiptPeekChatId = ConversationId("v2-core-dev-local-chat"),
                            syntheticReceiptPeekFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W10ReviewSyntheticSetup.isOffered(this)
                            ) {
                                { routeIsCurrent ->
                                    FaroV5W10SyntheticRecipeReviewControls(this, {
                                        session === active && !disposed.get() && routeIsCurrent() &&
                                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                    }, receiptOnlyPanel = true)
                                }
                            } else null,
                            syntheticObjectiveViewFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this)
                            ) {
                                { isObjectiveRoute ->
                                    FaroV5W10SyntheticObjectiveView(this) {
                                        session === active && !disposed.get() && isObjectiveRoute()
                                    }
                                }
                            } else null,
                            syntheticKitchenViewFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this)
                            ) {
                                { isKitchenRoute ->
                                    FaroV5W10SyntheticKitchenView(this) {
                                        session === active && !disposed.get() && isKitchenRoute()
                                    }
                                }
                            } else null,
                            syntheticFinanceViewFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this)
                            ) {
                                { isFinanceRoute ->
                                    val current = {
                                        session === active && !disposed.get() && isFinanceRoute() &&
                                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                    }
                                    val budget = if (FaroV5W10ReviewSyntheticSetup.isOffered(this)) {
                                        FaroV5W10SyntheticFinanceBudgetReviewControls(this, current)
                                    } else null
                                    FaroV5W10SyntheticFinanceView(this, current, budget)
                                }
                            } else null,
                            s4NavigationMode = javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this),
                            radarPortFactory = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this)
                            ) {
                                { SyntheticRadarControls(this, { session === active && !disposed.get() }) }
                            } else null,
                            exactMatterRadar = if (javaClass == FaroV5V2CoreDevActivity::class.java &&
                                FaroV5W09Sql16SyntheticSetup.isOffered(this)
                            ) {
                                FaroV5ExactMatterRadarMount(Sql16DevSyntheticEnrollment.DEMO_MATTER) {
                                    SyntheticRadarControls(this, { session === active && !disposed.get() }, onlyMatter = true)
                                }
                            } else null,
                            onOpenOwnerRadar = if (exposesOwnerRadarNavigation()) {
                                {
                                    session === active && !disposed.get() && !isDestroyed && !isFinishing &&
                                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                                        openOwnerRadarFromSurface(active)
                                }
                            } else null,
                            // DEV-only canonical Workspace Search; no assistant, Apply or external effects.
                        )
                    }
                } finally {
                    opening.set(false)
                }
            }
        }
    }

    /** Dedicated foreground read, never triggered by Chat or Activity. */
    private fun openPendingView(active: FaroV5V2CoreDevAuthority.Session) {
        val foreground = {
            !disposed.get() && !isFinishing && !isDestroyed &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        val binding = if (foreground()) active.openPendingAfterTrustedForegroundRequest(
            application = application, foreground = foreground,
        ) else null

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        column.addView(TextView(this).apply {
            text = "Vencimientos registrados — DEV local"
            textSize = 22f
        })
        column.addView(TextView(this).apply {
            text = "Solo Asuntos, Recordatorios y Plan mensual persistidos en Reality8. " +
                "No es el total global de Pendientes. Sin prioridad, snooze ni recurrencias inferidas."
        })
        val output = TextView(this).apply {
            text = if (binding == null) FaroV5V2CoreDevPendingPresentation.unavailable
                else "Consultando fuentes locales autorizadas…"
            textSize = 16f
        }
        dueDisplay = output
        column.addView(output)
        column.addView(Button(this).apply {
            text = "Volver al inicio DEV"
            setOnClickListener {
                dueDisplay?.text = FaroV5V2CoreDevPendingPresentation.unavailable
                active.revokePendingReadingOnPause()
                recreate()
            }
        })
        setContentView(ScrollView(this).apply {
            FaroV5NativeScreenInsets.protect(this)
            addView(column, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ))
        })
        if (binding == null) return
        // SQL runs only on the worker. Any pause or ABA invalidates this result.
        executor.execute {
            val page = runCatching {
                binding.readAuthorized(
                    now = Instant.now(),
                    zone = ZoneId.of("America/Argentina/Cordoba"),
                    limit = 50,
                )
            }.getOrNull()
            runOnUiThread {
                if (session === active && foreground() &&
                    active.isPendingReadCurrent(binding, foreground)
                ) {
                    dueDisplay?.text = FaroV5V2CoreDevPendingPresentation.render(page)
                } else {
                    dueDisplay?.text = FaroV5V2CoreDevPendingPresentation.unavailable
                }
            }
        }
    }


    /** Metadata only; no implicit save, Apply, source text or exact navigation. */
    private fun openBookmarksView(active: FaroV5V2CoreDevAuthority.Session) {
        val foreground = {
            !disposed.get() && !isFinishing && !isDestroyed &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        val binding = if (foreground()) active.openBookmarksAfterTrustedForegroundRequest(
            application = application, foreground = foreground,
        ) else null
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        column.addView(TextView(this).apply {
            text = "Guardados locales"
            textSize = 22f
        })
        column.addView(TextView(this).apply {
            text = "Referencias guardadas en este dispositivo. Se muestran hasta 50; " +
                "el contenido sigue en su conversación de origen."
        })
        val output = TextView(this).apply {
            text = if (binding == null) FaroV5V2CoreDevBookmarksPresentation.unavailable
                else "Consultando referencias autorizadas…"
        }
        bookmarksDisplay = output
        column.addView(output)
        column.addView(Button(this).apply {
            text = "Volver al inicio DEV"
            setOnClickListener {
                bookmarksDisplay?.text = FaroV5V2CoreDevBookmarksPresentation.unavailable
                bookmarkFolderControls?.close()
                active.revokeBookmarkReadingOnPause()
                recreate()
            }
        })
        setContentView(ScrollView(this).apply {
            FaroV5NativeScreenInsets.protect(this)
            addView(column, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ))
        })
        if (binding == null) return
        val controls = FaroV5V2CoreDevBookmarkFolderControls(this, binding, executor, foreground,
            onOpenSource = { page, item ->
                val ticket = sourceNavigationSequence.incrementAndGet()
                val sourceForeground = { session === active && foreground() &&
                    bookmarkFolderControls?.isSourceRequestCurrent(page) == true }
                executor.execute {
                    val navigation = if (session === active && foreground())
                        active.bookmarkSourceAfterTrustedForegroundRequest(application, binding, sourceForeground) else null
                    val target = runCatching { kotlinx.coroutines.runBlocking { navigation?.open(page, item) } }
                        .getOrNull()?.takeIf { navigation?.isCurrent(it) == true }
                    runOnUiThread {
                        if (sourceNavigationSequence.get() != ticket || session !== active || !sourceForeground()) {
                            navigation?.close(); return@runOnUiThread
                        }
                        if (target == null || !active.isBookmarkReadCurrent(binding, page, sourceForeground)) {
                            output.text = "No disponible. Volvé a consultar Guardados."
                            navigation?.close(); return@runOnUiThread
                        }
                        // setContent does NOT cause onPause: revoke explicitly, retaining this Session.
                        bookmarkFolderControls?.close(); bookmarkFolderControls = null
                        active.revokeBookmarkReadingOnPause()
                        active.revokeBookmarkReviewOnPause()
                        bookmarksDisplay = null
                        try {
                            FaroV5SurfaceHost.install(this,
                                workspaceReadPort = active.workspaceReadPort,
                                timelineReadPort = active.timelineReadPort,
                                selectionPort = active.selectionPort,
                                composerPort = active.composerPort,
                                reviewPort = active.assistantPorts?.reviewPort,
                            reviewDisclosureMode = ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                            applyRequestPort = active.assistantPorts?.applyRequestPort,
                            assistantTurnPort = active.assistantPorts?.assistantTurnPort,
                            assistantRequestMode = ar.com.faro.v5.surface.FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                                searchReadPort = active.searchReadPort,
                                bookmarkChatActions = active.bookmarkChatActions(application) {
                                    session === active && foreground()
                                },
                                bookmarkSourceTarget = target,
                            )
                        } catch (_: Exception) {
                            setContentView(TextView(this).apply {
                                text = "No disponible. Volvé al inicio DEV."
                                FaroV5NativeScreenInsets.protect(this)
                            })
                        }
                    }
                }
            }) {
            active.openBookmarkFolderActionsAfterTrustedForegroundRequest(application, foreground)
        }
        bookmarkFolderControls = controls
        column.addView(controls.view)
        output.text = ""
        controls.loadActive()
    }

    private fun closeKitchenPanel() {
        kitchenPreparation?.close()
        kitchenPreparation = null
        kitchenOperator?.close()
        kitchenOperator = null
        kitchenPanel?.close()
        kitchenPanel = null
    }

    override fun onPause() {
        revokeSyntheticTopFocus()
        closeKitchenPanel()
        stockOverview?.close()
        stockPanel?.close()
        sql11Probe?.close()
        sql11Probe = null
        sourceNavigationSequence.incrementAndGet()
        // Revoke regardless of whether Compose currently shows the Activity page.
        pendingAvisosReadRequest.set(false)
        pendingActivityReadRequest.set(false)
        pendingDueReadRequest.set(false)
                        pendingBookmarkReadRequest.set(false)
        dueDisplay?.text = FaroV5V2CoreDevPendingPresentation.unavailable
        bookmarksDisplay?.text = FaroV5V2CoreDevBookmarksPresentation.unavailable
        bookmarkFolderControls?.close()
        bookmarkFolderControls = null
        session?.revokeBookmarkReviewOnPause()
        session?.revokeBookmarkReadingOnPause()
        session?.revokePendingReadingOnPause()
        session?.revokeAvisosReadingOnPause()
        session?.revokeActivityReadingOnPause()
        // Search's four owner-specific grants must not outlive RESUMED.
        // The existing StateFlow invalidations redact any visible result.
        session?.revokeSearchReadingOnPause()
        super.onPause()
    }

    override fun onDestroy() {
        revokeSyntheticTopFocus()
        syntheticFocusLossListeners.clear()
        closeKitchenPanel()
        stockOverview?.close()
        stockOverview = null
        stockPanel?.close()
        sql11Probe?.close()
        sql11Probe = null
        disposed.set(true)
        pendingAvisosReadRequest.set(false)
        pendingActivityReadRequest.set(false)
        pendingDueReadRequest.set(false)
                        pendingBookmarkReadRequest.set(false)
        dueDisplay = null
        bookmarksDisplay = null
        executor.shutdown()
        session?.close()
        session = null
        super.onDestroy()
    }
}
