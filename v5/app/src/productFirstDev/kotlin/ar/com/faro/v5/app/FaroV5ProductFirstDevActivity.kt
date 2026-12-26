package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSelectionPort
import ar.com.faro.v5.kernel.contracts.ProductConversationRestorePort
import java.util.concurrent.atomic.AtomicInteger
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.surface.FaroV5AssistantRequestMode
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import ar.com.faro.v5.surface.FaroV5AjustesTheme
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Independent, non-technical G0 entry. Never exports owner grants, model ports, Apply
 * or W11 synthetic controls. All persisted data lives within this new Android UID.
 */
class FaroV5ProductFirstDevActivity : ComponentActivity() {
    companion object {
        internal const val PACKAGE_ID = "ar.com.faro.alpha.productfirstdev"
        internal const val PRIVATE_ROOT = "faro-product-first-dev-root"
        // Main-thread in-process reservation during asynchronous Workspace handover.
        // This is not a root lease or authority; the existing interprocess lease remains mandatory.
        private var workspaceHolder: FaroV5ProductFirstDevActivity? = null
        private var workspaceWaiter: java.lang.ref.WeakReference<FaroV5ProductFirstDevActivity>? = null
        @Volatile private var workspaceCloseUnverified = false
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val opening = AtomicBoolean(false)
    private val generation = AtomicLong(0L)
    // Only lock final admission + COMMIT, not host opening, reads or lifecycle close.
    private val commitMonitor = Any()
    private data class ColdStart(val id: String, val time: Long)
    private val pendingStartup = AtomicReference<ColdStart?>()
    private var session: FaroV5V2CoreDevAuthority.Session? = null
    private var objectiveRadar: FaroV5ProductObjectiveRadarPort? = null
    private var exactProductMatter: FaroV5ProductMatterRadarControls? = null
    private val chatMatterRadar = AtomicReference<FaroV5ProductMatterRadarControls?>(null)
    private val chatObjectiveRadar = AtomicReference<FaroV5ProductObjectiveChatRadarControls?>(null)
    private val chatSelectionInFlight = AtomicInteger(0)
    // Revocation before every selection/restore prevents a same-ID ABA through the drawer;
    // retain the existing selection and restore authority and return its result unchanged.
    private suspend fun <T> revokeForChatSelection(action: suspend () -> T): T {
        chatSelectionInFlight.incrementAndGet()
        chatMatterRadar.get()?.revoke()
        chatObjectiveRadar.get()?.revoke()
        return try { action() } finally {
            chatMatterRadar.get()?.revoke()
            chatObjectiveRadar.get()?.revoke()
            chatSelectionInFlight.decrementAndGet()
        }
    }
    private fun selectionWithRadarRevocation(delegate: ConversationWorkspaceSelectionPort): ConversationWorkspaceSelectionPort =
        if (delegate is ProductConversationRestorePort) object : ProductConversationRestorePort by delegate {
            override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey) =
                revokeForChatSelection { delegate.createAndSelect(id, atMillis, key) }
            override suspend fun select(id: ConversationId, key: IdempotencyKey) =
                revokeForChatSelection { delegate.select(id, key) }
            override suspend fun restoreArchived(id: ConversationId, key: IdempotencyKey) =
                revokeForChatSelection { delegate.restoreArchived(id, key) }
        } else object : ConversationWorkspaceSelectionPort by delegate {
            override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey) =
                revokeForChatSelection { delegate.createAndSelect(id, atMillis, key) }
            override suspend fun select(id: ConversationId, key: IdempotencyKey) =
                revokeForChatSelection { delegate.select(id, key) }
        }
    private var matterRead: FaroV5ProductMatterReadController? = null
    private var objectiveRead: FaroV5ProductObjectiveReadController? = null
    private var objectiveCreate: FaroV5ProductObjectiveCreateController? = null
    private var matterCreate: FaroV5ProductMatterCreateController? = null
    private var kitchenRead: FaroV5ProductKitchenReadController? = null
    private var kitchenReview: FaroV5ProductKitchenReviewController? = null
    private var smartCompraSupply: FaroV5ProductSmartCompraSupplyController? = null
    private var smartCompraRead: FaroV5ProductSmartCompraReadController? = null
    private var smartCompraWrite: FaroV5ProductSmartCompraWriteController? = null
    private var financeView: FaroV5ProductFinanceReadView? = null
    private var activityRead: FaroV5ProductActivityReadController? = null
    private var avisosRead: FaroV5ProductAvisosReadController? = null
    private var agendaRead: FaroV5ProductAgendaReadController? = null
    private var expenseChatStart: FaroV5ProductExpenseChatStartControls? = null
    private var bookmarkControls: FaroV5ProductBookmarksControls? = null
    private val bookmarkRevocations = kotlinx.coroutines.flow.MutableStateFlow(0L)
    @Volatile private var topResumed = false
    @Volatile private var focused = false
    @Volatile private var destroyed = false
    @Volatile private var quarantined = false

    private var attachedTheme = FaroV5AjustesTheme.SYSTEM
    private var themeLoaded = false
    private var themeResumed = false
    private var themeRecreatePending = false
    private var ajustesController: FaroV5ProductAjustesController? = null

    override fun attachBaseContext(newBase: Context) {
        attachedTheme = FaroV5ProductAjustesController.cachedTheme(newBase)
        super.attachBaseContext(FaroV5ProductAjustesController.contextFor(newBase, attachedTheme))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (packageName != PACKAGE_ID ||
            (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0 ||
            FaroV5HostCertification.V2_ACTIVE_ENABLED) {
            quarantined = true
            showStatus("FARO Producto DEV no autorizado", "Identidad o configuración inválida. No se abrieron datos.")
            return
        }
        if (savedInstanceState == null) {
            pendingStartup.set(ColdStart(UUID.randomUUID().toString(), System.currentTimeMillis()))
        } else savedInstanceState.getString("pendingProductColdStartId")?.let {
            pendingStartup.set(ColdStart(it, savedInstanceState.getLong("pendingProductColdStartTime")))
        }
        showStatus("FARO", "Leyendo apariencia local…")
        ajustesController = FaroV5ProductAjustesController(applicationContext, attachedTheme,
            foregroundGesture = { topResumed && hasWindowFocus() && !destroyed && !quarantined &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && session != null },
            resolved = ::reconcileTheme).also { it.load() }
    }

    private fun reconcileTheme(mode: FaroV5AjustesTheme) {
        if (destroyed || quarantined || isFinishing) return
        if (mode != attachedTheme) {
            themeLoaded = false
            themeRecreatePending = true
            if (themeResumed) recreateForTheme()
        } else {
            themeLoaded = true
            if (themeResumed && session == null) openWorkspaceOnly()
        }
    }

    private fun recreateForTheme() {
        themeRecreatePending = false
        themeResumed = false
        // Revoke existing owners and verify the close before creating another Activity.
        revokeObjectiveRadar()
        synchronized(commitMonitor) { generation.incrementAndGet() }
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        releaseWorkspaceIfSettled()
        if (quarantined || workspaceCloseUnverified) {
            showStatus("FARO", "Sesión bloqueada. Volvé a revisar los datos locales.")
            return
        }
        recreate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingStartup.get()?.let {
            outState.putString("pendingProductColdStartId", it.id)
            outState.putLong("pendingProductColdStartTime", it.time)
        }
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        themeResumed = true
        if (quarantined || destroyed) return
        if (themeRecreatePending) recreateForTheme()
        else if (themeLoaded) openWorkspaceOnly()
    }

    /** Main-thread only. A new Activity waits for the prior candidate's verified close. */
    private fun releaseWorkspaceIfSettled() {
        if (workspaceHolder !== this || opening.get() || session != null) return
        workspaceHolder = null
        val next = workspaceWaiter?.get()
        workspaceWaiter = null
        if (next != null) android.os.Handler(android.os.Looper.getMainLooper()).post {
            next.openWorkspaceOnly()
        }
    }

    private fun openWorkspaceOnly() {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
        if (!themeLoaded || !themeResumed || destroyed || quarantined || isFinishing || session != null) return
        if (workspaceCloseUnverified) {
            quarantined = true
            showStatus("Chat no disponible", "No se pudo verificar el cierre anterior. No se cambiaron los datos.")
            return
        }
        if (workspaceHolder != null && workspaceHolder !== this) {
            workspaceWaiter = java.lang.ref.WeakReference(this)
            showStatus("FARO", "Esperando el cierre verificado del Chat local…")
            return
        }
        if (!opening.compareAndSet(false, true)) return
        workspaceHolder = this
        val ticket = generation.incrementAndGet()
        showStatus("FARO", "Abriendo Chat local…")
        executor.execute {
            // This is intentionally a new private root; never copy/adopt any W11, W01 or V4 store.
            val candidate = runCatching {
                check(!destroyed && !quarantined && !workspaceCloseUnverified && generation.get() == ticket) {
                    "Workspace admission cancelled before opening"
                }
                val privateParent = noBackupFilesDir.toPath().toRealPath()
                val fence = ProductChatCommitFence { commit ->
                    synchronized(commitMonitor) {
                        check(!destroyed && !quarantined && generation.get() == ticket) {
                            "Product Chat lost its resumed session before commit"
                        }
                        commit()
                    }
                }
                val opened = FaroV5V2CoreDevAuthority(
                    privateParent.resolve(PRIVATE_ROOT),
                    searchMode = FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY,
                    productChatCommit = fence,
                ).open()
                try {
                    val launch = synchronized(commitMonitor) {
                        if (generation.get() == ticket && !destroyed && !quarantined) pendingStartup.get()
                        else null
                    }
                    if (launch != null) {
                        // Retain the original key until Saved; a racing recreation can only replay that same identity.
                        val result = opened.resolveProductColdStart(ConversationId("p0-chat-${launch.id}"),
                            launch.time, IdempotencyKey("p0:d08:${launch.id}"))
                        check(result is ConversationSelectionResult.Saved)
                        pendingStartup.compareAndSet(launch, null)
                    }
                    Triple(opened, FaroV5ProductObjectiveSyntheticEnrollment.isOffered(applicationContext),
                        FaroV5ProductFinanceSyntheticRead.isOffered(applicationContext))
                } catch (e: Throwable) {
                    closeVerified(opened)
                    throw e
                }
            }
            runOnUiThread {
                opening.set(false)
                candidate.exceptionOrNull()?.let {
                    if (FaroV5ActiveGenerationGraphOwner.terminalDevClose(it) != null) workspaceCloseUnverified = true
                }
                val current = !destroyed && !isFinishing && !isDestroyed && !quarantined && !workspaceCloseUnverified &&
                    themeLoaded && themeResumed && workspaceHolder === this &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && generation.get() == ticket
                if (!current) {
                    // Close a stale result before any new launch. A failed close quarantines G0.
                    candidate.getOrNull()?.let { closeVerified(it.first) }
                    releaseWorkspaceIfSettled()
                    if (!quarantined && !destroyed && !isFinishing &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        openWorkspaceOnly()
                    }
                } else {
                    val loaded = candidate.getOrNull()
                    if (loaded == null) {
                        candidate.exceptionOrNull()?.let {
                            android.util.Log.w("FaroProductFirst", "Workspace admission failed: " + it.javaClass.simpleName)
                        }
                        quarantined = true
                        releaseWorkspaceIfSettled()
                        showStatus("Chat no disponible", "No se pudo verificar el almacenamiento local. No se cambiaron los datos.")
                    } else {
                        val (opened, objectiveImageOffered, financeImageOffered) = loaded
                        session = opened
                        val matterOffered = FaroV5ProductMatterSyntheticEnrollment.isOffered(applicationContext)
                        fun radarLive() = topResumed && focused && !destroyed && !quarantined &&
                            generation.get() == ticket && session === opened
                        objectiveRead = if (objectiveImageOffered) FaroV5ProductObjectiveReadController(applicationContext, executor,
                            foregroundGesture = {
                                focused = hasWindowFocus()
                                focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            hostLive = ::radarLive,
                        ) else null
                        matterRead = if (matterOffered) FaroV5ProductMatterReadController(applicationContext, executor,
                            foregroundGesture = {
                                focused = hasWindowFocus()
                                focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            hostLive = ::radarLive,
                        ) else null
                        objectiveCreate = if (FaroV5ProductObjectiveWriteEnrollment.isOffered(applicationContext))
                            FaroV5ProductObjectiveCreateController(applicationContext, executor, opened, commitMonitor,
                                { hasWindowFocus().also { focused = it } && topResumed &&
                                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }, ::radarLive) else null
                        matterCreate = if (FaroV5ProductMatterWriteEnrollment.isOffered(applicationContext))
                            FaroV5ProductMatterCreateController(applicationContext, executor, opened, commitMonitor,
                                { hasWindowFocus().also { focused = it } && topResumed &&
                                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }, ::radarLive) else null
                        val matterHome = if (matterOffered) FaroV5ProductMatterRadarControls(applicationContext, null,
                            gesture = { hasWindowFocus().also { focused = it } && topResumed }, foreground = ::radarLive)
                        else null
                        objectiveRadar = if (objectiveImageOffered || matterHome != null) FaroV5ProductObjectiveRadarPort(
                            applicationContext,
                            matter = matterHome,
                            objectiveAvailable = objectiveImageOffered,
                            refreshFocusOnGesture = {
                                // A recreated window can regain native focus before publication
                                // by the callback. An explicit new gesture samples Android again.
                                hasWindowFocus().also { focused = it }
                            },
                        ) {
                            topResumed && focused && !destroyed && !quarantined && generation.get() == ticket
                        } else null
                        kitchenRead = if (FaroV5ProductKitchenSyntheticRead.isOffered(applicationContext))
                            FaroV5ProductKitchenReadController(applicationContext, executor,
                                foregroundGesture = {
                                    focused = hasWindowFocus()
                                    focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                },
                                hostLive = { topResumed && focused && !destroyed && !quarantined && generation.get() == ticket },
                            ) else null
                        kitchenReview = if (FaroV5ProductKitchenSyntheticRead.menuIsOffered(applicationContext))
                            FaroV5ProductKitchenReviewController(applicationContext, executor,
                                foregroundGesture = {
                                    focused = hasWindowFocus()
                                    focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                },
                                hostLive = { topResumed && focused && !destroyed && !quarantined && generation.get() == ticket },
                            ) else null
                        smartCompraSupply = if (kitchenRead != null || kitchenReview != null)
                            FaroV5ProductSmartCompraSupplyController(applicationContext, executor,
                                foregroundGesture = {
                                    focused = hasWindowFocus()
                                    focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                },
                                hostLive = { topResumed && focused && !destroyed && !quarantined && generation.get() == ticket },
                            ) else null
                        smartCompraRead = if (FaroV5ProductKitchenSyntheticRead.isOffered(applicationContext))
                            FaroV5ProductSmartCompraReadController(applicationContext, executor,
                                foregroundGesture = {
                                    focused = hasWindowFocus()
                                    focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                },
                                hostLive = { topResumed && focused && !destroyed && !quarantined && generation.get() == ticket },
                            ) else null
                        smartCompraWrite = if (FaroV5ProductKitchenSyntheticRead.smartCompraIsOffered(applicationContext))
                            FaroV5ProductSmartCompraWriteController(applicationContext, executor,
                                foregroundGesture = {
                                    focused = hasWindowFocus()
                                    focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                },
                                hostLive = { topResumed && focused && !destroyed && !quarantined && generation.get() == ticket },
                                nativeFence = ProductChatCommitFence { commit ->
                                    synchronized(commitMonitor) {
                                        check(topResumed && focused && !destroyed && !quarantined && generation.get() == ticket)
                                        commit()
                                    }
                                },
                            ) else null
                        activityRead?.revoke()
                        activityRead = FaroV5ProductActivityReadController(
                            opened,
                            foregroundGesture = {
                                focused = hasWindowFocus()
                                focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            hostLive = {
                                topResumed && focused && !destroyed && !quarantined &&
                                    generation.get() == ticket
                            },
                        )
                        avisosRead?.close()
                        avisosRead = FaroV5ProductAvisosReadController(
                            application, opened,
                            foregroundGesture = {
                                focused = hasWindowFocus()
                                focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            hostLive = {
                                topResumed && focused && !destroyed && !quarantined &&
                                    generation.get() == ticket
                            },
                        )
                        agendaRead?.close()
                        agendaRead = FaroV5ProductAgendaReadController(applicationContext, executor,
                            foregroundGesture = {
                                focused = hasWindowFocus()
                                focused && topResumed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                            },
                            hostLive = { topResumed && focused && !destroyed && !quarantined &&
                                generation.get() == ticket && session === opened },
                        )
                        // Missing module ports stay unavailable; no owner access comes from Workspace.
                        FaroV5SurfaceHost.install(
                            activity = this,
                            ajustesPort = ajustesController,
                            productKitchenReadPort = kitchenRead,
                            productKitchenReviewPort = kitchenReview,
                            productSmartCompraSupplyPort = smartCompraSupply,
                            productSmartCompraReadPort = smartCompraRead,
                            productSmartCompraWritePort = smartCompraWrite,
                            productBookmarkRevocations = bookmarkRevocations,
                            productBookmarkChatActionsFactory = { current ->
                                opened.bookmarkChatActions(application) { radarLive() && current() }
                            },
                            onProductBookmarkChatLeave = { opened.revokeBookmarkReviewOnPause() },
                            productBookmarksViewFactory = { current, source ->
                                bookmarkControls?.revoke()
                                FaroV5ProductBookmarksControls(this, opened, executor,
                                    foregroundGesture = {
                                        focused = hasWindowFocus()
                                        focused && topResumed
                                    },
                                    hostLive = { radarLive() },
                                    destinationCurrent = current,
                                    onSource = source,
                                ).also { bookmarkControls = it }
                            },
                            workspaceReadPort = opened.workspaceReadPort,
                            timelineReadPort = opened.timelineReadPort,
                            selectionPort = if (matterOffered || objectiveImageOffered) selectionWithRadarRevocation(opened.selectionPort) else opened.selectionPort,
                            composerPort = opened.composerPort,
                            searchReadPort = opened.searchReadPort,
                            productActivityReadPort = activityRead,
                            avisosReadPort = avisosRead,
                            agendaReadPort = agendaRead,
                            assistantRequestMode = FaroV5AssistantRequestMode.EXPLICIT_CONSULT,
                            reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                            s4NavigationMode = true,
                            showRadarWithoutSources = true,
                            radarUiPort = objectiveRadar,
                            productMatterReadPort = matterRead,
                            productObjectiveReadPort = objectiveRead,
                            productObjectiveCreatePort = objectiveCreate,
                            productMatterCreatePort = matterCreate,
                            productMatterChatRadarFactory = if (matterOffered) { chat, current ->
                                FaroV5ProductMatterRadarControls(applicationContext, null,
                                    gesture = { chatObjectiveRadar.get()?.revoke(); hasWindowFocus().also { focused = it } && topResumed && chatSelectionInFlight.get() == 0 },
                                    foreground = { radarLive() && current() && chatSelectionInFlight.get() == 0 },
                                    chat = chat,
                                    selectedWorkspace = {
                                        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
                                        if (!radarLive() || !current() || chatSelectionInFlight.get() != 0) null
                                        else runCatching { kotlinx.coroutines.runBlocking { opened.workspaceReadPort.readSnapshot() } }.getOrNull()
                                            ?.takeIf { radarLive() && current() && chatSelectionInFlight.get() == 0 }
                                    },
                                ).also { new -> chatMatterRadar.getAndSet(new)?.close() }
                            } else null,
                            productObjectiveChatRadarFactory = if (objectiveImageOffered) { chat, current ->
                                FaroV5ProductObjectiveChatRadarControls(applicationContext,
                                    gesture = { chatMatterRadar.get()?.revoke(); hasWindowFocus().also { focused = it } && topResumed && chatSelectionInFlight.get() == 0 },
                                    foreground = { radarLive() && current() && chatSelectionInFlight.get() == 0 },
                                    chat = chat,
                                    selectedWorkspace = {
                                        check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
                                        if (!radarLive() || !current() || chatSelectionInFlight.get() != 0) null
                                        else runCatching { kotlinx.coroutines.runBlocking { opened.workspaceReadPort.readSnapshot() } }.getOrNull()
                                            ?.takeIf { radarLive() && current() && chatSelectionInFlight.get() == 0 }
                                    },
                                ).also { new -> chatObjectiveRadar.getAndSet(new)?.close() }
                            } else null,
                            productMatterHomeQuery = if (matterOffered) objectiveRadar?.let { it::beginMatters } else null,
                            productMatterMount = if (matterOffered) { id, current ->
                                if (id !in ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.productMatterIds) null
                                else ar.com.faro.v5.surface.FaroV5ExactMatterRadarMount(id) {
                                    exactProductMatter?.revoke()
                                    FaroV5ProductMatterRadarControls(applicationContext, id,
                                        gesture = { hasWindowFocus().also { focused = it } && topResumed },
                                        foreground = { radarLive() && current() },
                                    ).also { exactProductMatter = it }
                                }
                            } else null,
                            productExpenseChatStartFactory =
                                if (financeImageOffered && FaroV5ProductFinanceSyntheticRead.expenseIsOffered(applicationContext)) {
                                    { chat, current ->
                                        expenseChatStart?.revoke()
                                        FaroV5ProductExpenseChatStartControls(
                                            this, chat, opened, commitMonitor, current,
                                            foregroundGesture = {
                                                focused = hasWindowFocus()
                                                focused && topResumed
                                            },
                                            hostLive = {
                                                topResumed && focused && !destroyed && !quarantined && generation.get() == ticket
                                            },
                                        ).also { expenseChatStart = it }
                                    }
                                } else null,
                            syntheticFinanceViewFactory = if (financeImageOffered) { destination ->
                                financeView?.revoke()
                                FaroV5ProductFinanceReadView(
                                    this,
                                    reviewSession = opened,
                                    reviewCommitMonitor = commitMonitor,
                                    visibleDestination = {
                                        destination() && session === opened &&
                                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                    },
                                    verifyForegroundOnGesture = {
                                        focused = hasWindowFocus()
                                        focused && topResumed
                                    },
                                    hostLive = {
                                        topResumed && focused && !destroyed && !quarantined && generation.get() == ticket
                                    },
                                ).also { financeView = it }
                            } else null,
                        )
                    }
                }
            }
        }
    }

    private fun closeVerified(active: FaroV5V2CoreDevAuthority.Session) {
        try {
            active.revokeSearchReadingOnPause()
            active.close()
        } catch (_: Throwable) {
            // An unverified close is not safe to retry or replace with a new lease.
            workspaceCloseUnverified = true
            quarantined = true
        }
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        synchronized(commitMonitor) { topResumed = isTopResumedActivity }
        if (!isTopResumedActivity) {
            objectiveRadar?.revoke()
            exactProductMatter?.revoke()
            chatMatterRadar.get()?.revoke()
            chatObjectiveRadar.get()?.revoke()
            matterRead?.revoke()
            objectiveRead?.revoke()
            objectiveCreate?.revoke()
            matterCreate?.revoke()
            financeView?.revoke()
            kitchenRead?.revoke()
            kitchenReview?.revoke()
            smartCompraSupply?.revoke()
            smartCompraRead?.revoke()
            smartCompraWrite?.revoke()
            expenseChatStart?.revoke()
            activityRead?.revoke()
            avisosRead?.revoke()
            agendaRead?.revokeAll()
            revokeBookmarks()
        } else expenseChatStart?.refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        synchronized(commitMonitor) { focused = hasFocus }
        if (!hasFocus) {
            objectiveRadar?.revoke()
            exactProductMatter?.revoke()
            chatMatterRadar.get()?.revoke()
            chatObjectiveRadar.get()?.revoke()
            matterRead?.revoke()
            objectiveRead?.revoke()
            objectiveCreate?.revoke()
            matterCreate?.revoke()
            financeView?.revoke()
            kitchenRead?.revoke()
            kitchenReview?.revoke()
            smartCompraSupply?.revoke()
            smartCompraRead?.revoke()
            smartCompraWrite?.revoke()
            expenseChatStart?.revoke()
            activityRead?.revoke()
            avisosRead?.revoke()
            agendaRead?.revokeAll()
            revokeBookmarks()
        } else expenseChatStart?.refresh()
    }

    private fun revokeBookmarks() {
        bookmarkControls?.revoke()
        session?.revokeBookmarkReadingOnPause()
        session?.revokeBookmarkReviewOnPause()
        bookmarkRevocations.value = bookmarkRevocations.value + 1
    }

    private fun revokeObjectiveRadar() {
        revokeBookmarks()
        bookmarkControls = null
        activityRead?.revoke()
        activityRead = null
        avisosRead?.close()
        avisosRead = null
        agendaRead?.close()
        agendaRead = null
        exactProductMatter?.revoke()
        exactProductMatter = null
        chatMatterRadar.getAndSet(null)?.close()
        chatObjectiveRadar.getAndSet(null)?.close()
        matterRead?.leave()
        matterRead = null
        objectiveRead?.leave()
        objectiveRead = null
        objectiveCreate?.leave()
        objectiveCreate = null
        matterCreate?.leave()
        matterCreate = null
        objectiveRadar?.revoke()
        objectiveRadar = null
        financeView?.revoke()
        financeView = null
        kitchenRead?.leave()
        kitchenRead = null
        kitchenReview?.leave()
        kitchenReview = null
        smartCompraSupply?.leave()
        smartCompraSupply = null
        smartCompraRead?.leave()
        smartCompraRead = null
        smartCompraWrite?.leave()
        smartCompraWrite = null
        expenseChatStart?.revoke()
        expenseChatStart = null
    }

    override fun onPause() {
        themeResumed = false
        revokeObjectiveRadar()
        synchronized(commitMonitor) { generation.incrementAndGet() }
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        releaseWorkspaceIfSettled()
        showStatus("FARO", if (quarantined) "Sesión bloqueada. Volvé a revisar los datos locales." else "Chat local en pausa")
        super.onPause()
    }

    override fun onDestroy() {
        ajustesController?.close()
        ajustesController = null
        synchronized(commitMonitor) { destroyed = true }
        revokeObjectiveRadar()
        synchronized(commitMonitor) { generation.incrementAndGet() }
        session?.let { active ->
            session = null
            closeVerified(active)
        }
        if (workspaceWaiter?.get() === this) workspaceWaiter = null
        releaseWorkspaceIfSettled()
        executor.shutdown()
        super.onDestroy()
    }

    private fun showStatus(title: String, description: String) {
        // The app module deliberately does not depend on activity-compose.
        // The real Chat shell is installed by :surface after verified Workspace admission.
        setContentView(TextView(this).apply {
            text = title + "\n\n" + description
            textSize = 18f
            val p = (24 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        })
    }
}
