package ar.com.faro.v5.surface

import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationMessageId
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceDrawerProjection
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceEntry
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceProjector
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceReadPort
import ar.com.faro.v5.kernel.contracts.ConversationTimelineReadPort
import ar.com.faro.v5.kernel.contracts.ConversationAssistantTurnDispatchPort
import ar.com.faro.v5.kernel.contracts.ConversationComposerPort
import ar.com.faro.v5.kernel.contracts.ConversationReviewPort
import ar.com.faro.v5.kernel.contracts.ConversationApplyRequestPort
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSelectionPort
import ar.com.faro.v5.kernel.contracts.ProductConversationRestorePort
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.launch

enum class FaroV5ShellDestination(
    val label: String,
    val kind: FaroV5ShellDestinationKind,
) {
    CHAT("Chat", FaroV5ShellDestinationKind.ROOT),
    INICIO("Inicio", FaroV5ShellDestinationKind.ROOT),
    FINANZAS("Finanzas", FaroV5ShellDestinationKind.ROOT),
    OBJETIVOS("Objetivos", FaroV5ShellDestinationKind.ROOT),
    ASUNTOS("Asuntos", FaroV5ShellDestinationKind.ROOT),
    SMART_COMPRA("SmartCompra", FaroV5ShellDestinationKind.ROOT),
    AJUSTES("Ajustes", FaroV5ShellDestinationKind.ROOT),
    BUSCAR("Buscar", FaroV5ShellDestinationKind.SECONDARY),
    GUARDADOS("Guardados", FaroV5ShellDestinationKind.SECONDARY),
    ACTIVIDAD("Actividad", FaroV5ShellDestinationKind.SECONDARY),
    AVISOS("Avisos", FaroV5ShellDestinationKind.SECONDARY),
    // Appended to preserve historical enum ordinals; only ProductFirst exposes it.
    COCINA("Cocina", FaroV5ShellDestinationKind.ROOT),
    // ProductFirst-only secondary; preserve all earlier ordinals.
    AGENDA("Agenda", FaroV5ShellDestinationKind.SECONDARY),
}

enum class FaroV5ShellDestinationKind {
    ROOT,
    SECONDARY,
}

enum class FaroV5DrawerMode {
    MODAL,
    PERMANENT,
}

val faroV5ShellRoots: List<FaroV5ShellDestination> =
    listOf(
        FaroV5ShellDestination.CHAT,
        FaroV5ShellDestination.INICIO,
        FaroV5ShellDestination.FINANZAS,
        FaroV5ShellDestination.OBJETIVOS,
        FaroV5ShellDestination.ASUNTOS,
        FaroV5ShellDestination.SMART_COMPRA,
        FaroV5ShellDestination.AJUSTES,
    )

val faroV5PrimaryDrawerRoots: List<FaroV5ShellDestination> =
    faroV5ShellRoots.filterNot {
        it == FaroV5ShellDestination.AJUSTES || it == FaroV5ShellDestination.CHAT
    }

internal fun faroV5CatalogRoots(productVisual: Boolean): List<FaroV5ShellDestination> =
    if (productVisual) faroV5PrimaryDrawerRoots + FaroV5ShellDestination.COCINA
    else faroV5PrimaryDrawerRoots

val faroV5DrawerSecondaryDestinations: List<FaroV5ShellDestination> =
    listOf(
        FaroV5ShellDestination.BUSCAR,
        FaroV5ShellDestination.GUARDADOS,
        FaroV5ShellDestination.ACTIVIDAD,
        FaroV5ShellDestination.AVISOS,
    )

val faroV5SecondaryShellDestinations: Set<FaroV5ShellDestination> =
    faroV5DrawerSecondaryDestinations.toSet()

internal fun faroV5NextShellStack(
    current: List<FaroV5ShellDestination>,
    target: FaroV5ShellDestination,
    productVisual: Boolean = false,
): List<FaroV5ShellDestination> {
    if (!productVisual && (target == FaroV5ShellDestination.COCINA || target == FaroV5ShellDestination.AGENDA))
        return listOf(FaroV5ShellDestination.CHAT)
    if (target.kind == FaroV5ShellDestinationKind.ROOT) {
        return listOf(target)
    }

    val root =
        current.firstOrNull()
            ?.takeIf { it.kind == FaroV5ShellDestinationKind.ROOT }
            ?: FaroV5ShellDestination.CHAT
    return listOf(root, target)
}

internal fun faroV5BackShellStack(
    current: List<FaroV5ShellDestination>,
): List<FaroV5ShellDestination> =
    if (current.size > 1) {
        listOf(
            current.firstOrNull()
                ?.takeIf { it.kind == FaroV5ShellDestinationKind.ROOT }
                ?: FaroV5ShellDestination.CHAT,
        )
    } else {
        current
    }

internal fun faroV5RestoreShellStack(
    savedNames: List<String>,
    productVisual: Boolean = false,
): List<FaroV5ShellDestination> {
    if (savedNames.isEmpty() || savedNames.size > 2) {
        return listOf(FaroV5ShellDestination.CHAT)
    }

    val restored =
        savedNames.map { savedName ->
            FaroV5ShellDestination.entries.firstOrNull { it.name == savedName }
                ?: return listOf(FaroV5ShellDestination.CHAT)
        }

    if (!productVisual && (FaroV5ShellDestination.COCINA in restored || FaroV5ShellDestination.AGENDA in restored))
        return listOf(FaroV5ShellDestination.CHAT)
    if (restored.first().kind != FaroV5ShellDestinationKind.ROOT) {
        return listOf(FaroV5ShellDestination.CHAT)
    }
    if (
        restored.size == 2 &&
        restored[1].kind != FaroV5ShellDestinationKind.SECONDARY
    ) {
        return listOf(FaroV5ShellDestination.CHAT)
    }

    return restored
}

private fun faroV5ShellBackStackSaver(productVisual: Boolean) =
    Saver<SnapshotStateList<FaroV5ShellDestination>, List<String>>(
        save = { stack ->
            stack.map { it.name }
        },
        restore = { savedNames ->
            mutableStateListOf<FaroV5ShellDestination>().apply {
                addAll(faroV5RestoreShellStack(savedNames, productVisual))
            }
        },
    )

@Composable
fun rememberFaroV5ShellBackStack(
    initial: FaroV5ShellDestination = FaroV5ShellDestination.CHAT,
): SnapshotStateList<FaroV5ShellDestination> {
    val productVisual = LocalFaroV5ProductVisual.current
    return rememberSaveable(initial, productVisual, saver = faroV5ShellBackStackSaver(productVisual)) {
        mutableStateListOf(
            if (initial == FaroV5ShellDestination.AGENDA || (!productVisual && initial == FaroV5ShellDestination.COCINA))
                FaroV5ShellDestination.CHAT else initial
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaroV5ShellScaffold(
    drawerMode: FaroV5DrawerMode,
    modifier: Modifier = Modifier,
    backStack: SnapshotStateList<FaroV5ShellDestination> = rememberFaroV5ShellBackStack(),
    transientMessageHostState: SnackbarHostState = remember { SnackbarHostState() },
    workspaceReadPort: ConversationWorkspaceReadPort? = null,
    timelineReadPort: ConversationTimelineReadPort? = null,
    composerPort: ConversationComposerPort? = null,
    reviewPort: ConversationReviewPort? = null,
    selectionPort: ConversationWorkspaceSelectionPort? = null,
    applyRequestPort: ConversationApplyRequestPort? = null,
    assistantTurnPort: ConversationAssistantTurnDispatchPort? = null,
    onOpenAiSettings: (() -> Unit)? = null,
    attachmentIngress: (suspend (ConversationId, String, List<Uri>) -> FaroV5AttachmentIngressResult)? = null,
    destinationContent: @Composable (FaroV5ShellDestination) -> Unit = {
        FaroV5UnavailableDestination(it)
    },
    homeReadPort: FaroV5HomeReadPort? = null,
    searchReadPort: FaroV5SearchReadPort? = null,
    avisosReadPort: FaroV5AvisosReadPort? = null,
    activityReadPort: FaroV5ActivityReadPort? = null,
    bookmarkSourceTarget: FaroV5BookmarkSourceTarget? = null,
    assistantRequestMode: FaroV5AssistantRequestMode = FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND,
    reviewDisclosureMode: FaroV5ReviewDisclosureMode = FaroV5ReviewDisclosureMode.LEGACY_EXPANDED,
    s4NavigationMode: Boolean = false,
    agendaReadPort: FaroV5AgendaReadPort? = null,
) {
    require(backStack.isNotEmpty()) {
        "FARO shell navigation requires a presentation root."
    }

    // Host handoff is ephemeral: never save IDs, tokens, body or a pending open across recreation.
    var sourceTarget by remember(workspaceReadPort, timelineReadPort) { mutableStateOf(bookmarkSourceTarget) }
    var sourceVerified by remember(workspaceReadPort, timelineReadPort) { mutableStateOf(false) }
    var sourceUncertain by remember(workspaceReadPort, timelineReadPort) { mutableStateOf(bookmarkSourceTarget != null) }
    var pendingProductSource by remember(workspaceReadPort, timelineReadPort) { mutableStateOf<FaroV5ProductBookmarkSourceRequest?>(null) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                sourceTarget = null; sourceVerified = false; pendingProductSource = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val productActivityReadPort = activityReadPort as? FaroV5ExplicitActivityReadPort
    val productAvisosReadPort = avisosReadPort as? FaroV5ProductExplicitAvisosReadPort
    val currentDestination = backStack.last()
    androidx.compose.runtime.DisposableEffect(currentDestination, productActivityReadPort) {
        onDispose {
            if (currentDestination == FaroV5ShellDestination.ACTIVIDAD) productActivityReadPort?.revoke()
        }
    }
    androidx.compose.runtime.DisposableEffect(currentDestination, productAvisosReadPort) {
        onDispose {
            if (currentDestination == FaroV5ShellDestination.AVISOS) productAvisosReadPort?.revoke()
        }
    }
    val currentRoot =
        backStack.firstOrNull()
            ?.takeIf { it.kind == FaroV5ShellDestinationKind.ROOT }
            ?: FaroV5ShellDestination.CHAT
    val productVisual = LocalFaroV5ProductVisual.current
    val privateAlphaVisual = LocalFaroV5PrivateAlphaVisual.current
    val alphaChat = LocalFaroV5AlphaChatPort.current
    val alphaState = if (alphaChat != null) alphaChat.state.collectAsState().value else null
    // G1 visual only: no Workspace ID, persistence or dispatch.
    var alphaDraft by remember(privateAlphaVisual) { mutableStateOf("") }
    var alphaHidden by remember(privateAlphaVisual) { mutableStateOf(false) }
    var alphaReturnStack by remember(privateAlphaVisual) { mutableStateOf<List<FaroV5ShellDestination>?>(null) }
    // D14 is isolated to the ProductFirst opt-in. Más is a catalog action,
    // not a second destination, owner or navigation stack.
    val productDrawerMode = if (productVisual) FaroV5DrawerMode.MODAL else drawerMode
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var selectionBusy by remember(selectionPort) { mutableStateOf(false) }
    var selectionUncertain by remember(selectionPort) { mutableStateOf(false) }
    var workspaceRefresh by remember(workspaceReadPort, selectionPort) { mutableStateOf(0L) }
    val productBookmarkSourceRequest = LocalFaroV5ProductBookmarkSourceRequest.current
    LaunchedEffect(productBookmarkSourceRequest) {
        val request = productBookmarkSourceRequest ?: return@LaunchedEffect
        if (backStack.lastOrNull() != FaroV5ShellDestination.GUARDADOS || !request.current()) return@LaunchedEffect
        pendingProductSource = request
        sourceTarget = request.target
        sourceVerified = false
        sourceUncertain = true
        workspaceRefresh++
    }
    // Search adapter CONFIRMED only establishes that the canonical selection
    // write completed. It does not update the shell's cached Workspace projection.
    var searchSelectionAwaitingRead by remember(workspaceReadPort, searchReadPort) {
        mutableStateOf(false)
    }
    // Ephemeral target: never persist or reuse across owner/port changes.
    var searchConfirmedTarget by remember(workspaceReadPort, searchReadPort) {
        mutableStateOf<ConversationMessageId?>(null)
    }
    // Keyed state prevents stale data from a previously bound Workspace reader.
    var workspaceReadState by remember(workspaceReadPort) {
        mutableStateOf<FaroV5WorkspaceReadState>(
            if (workspaceReadPort == null) FaroV5WorkspaceReadState.Unbound
            else FaroV5WorkspaceReadState.Loading
        )
    }
    // A Review in ProductFirst Objetivos can create/select the canonical Chat
    // outside this shell. Returning directly to Chat is a fresh read admission,
    // not permission to reselect or create a conversation.
    var lastDisplayedDestination by remember(workspaceReadPort, productVisual) {
        mutableStateOf(currentDestination)
    }
    var lastObjectiveReturnKey by remember(workspaceReadPort, productVisual) {
        mutableStateOf<Any?>(null)
    }
    val objectiveReturnEntry = remember(workspaceReadPort, productVisual, currentDestination) {
        if (productVisual && s4NavigationMode && currentDestination == FaroV5ShellDestination.CHAT &&
            lastDisplayedDestination == FaroV5ShellDestination.OBJETIVOS
        ) Any() else null
    }
    // Retain the key across unrelated navigation so leaving Chat does not restart
    // Search/Guardados' separate exact handoff. Only a new Objetivos return changes it.
    val objectiveReturnKey = objectiveReturnEntry ?: lastObjectiveReturnKey
    var completedObjectiveReturnKey by remember(workspaceReadPort, productVisual) {
        mutableStateOf<Any?>(null)
    }
    androidx.compose.runtime.SideEffect {
        lastDisplayedDestination = currentDestination
        if (objectiveReturnEntry != null) lastObjectiveReturnKey = objectiveReturnEntry
    }
    val objectiveReturnPending = objectiveReturnKey !== completedObjectiveReturnKey
    LaunchedEffect(workspaceReadPort, workspaceRefresh, objectiveReturnKey) {
        if (objectiveReturnPending) workspaceReadState = FaroV5WorkspaceReadState.Loading
        if (workspaceReadPort != null) {
            workspaceReadState = try {
                FaroV5WorkspaceReadState.Ready(
                    ConversationWorkspaceProjector.project(
                        // Canonical Workspace reads must never block Compose's main thread.
                        // Cancellation on port replacement prevents stale results reaching UI.
                        withContext(Dispatchers.IO) { workspaceReadPort.readSnapshot() }
                    )
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                FaroV5WorkspaceReadState.Failed
            }
        } else {
            workspaceReadState = FaroV5WorkspaceReadState.Unbound
        }
        // This effect is cancelled on a change of key or port. Publish the
        // fresh projection (or the failure), never a previous Chat ID.
        completedObjectiveReturnKey = objectiveReturnKey
        val requestedSource = sourceTarget
        if (requestedSource != null) {
            val productRequest = pendingProductSource
            sourceVerified = false
            val selected = (workspaceReadState as? FaroV5WorkspaceReadState.Ready)?.projection?.activeConversationId
            val exact = try {
                if (timelineReadPort == null || workspaceReadPort == null) false else withContext(Dispatchers.IO) {
                    val timeline = timelineReadPort.readTimeline(requestedSource.conversationId)
                    faroV5BookmarkSourceFocus(requestedSource, selected, timeline) != null &&
                        workspaceReadPort.readSnapshot().activeConversationId == requestedSource.conversationId &&
                        (productRequest == null || productRequest.current())
                }
            } catch (cancel: CancellationException) { throw cancel
            } catch (_: Exception) { false }
            val productCurrent = productRequest == null ||
                (pendingProductSource === productRequest && backStack.lastOrNull() == FaroV5ShellDestination.GUARDADOS &&
                    productRequest.current())
            if (sourceTarget === requestedSource && exact && productCurrent) {
                pendingProductSource = null
                sourceVerified = true; sourceUncertain = false
                backStack.clear(); backStack.add(FaroV5ShellDestination.CHAT)
            } else if (sourceTarget === requestedSource) {
                pendingProductSource = null
                sourceTarget = null; sourceUncertain = true
            }
        }
        // After search selection, NEVER navigate to the previously cached Chat ID.
        // Only the latest completed canonical read can reopen Chat. Failed/absent
        // Workspace must not silently fall back to another conversation.
        if (searchSelectionAwaitingRead) {
            searchSelectionAwaitingRead = false
            if (faroV5SearchConfirmedDestination(workspaceReadState) ==
                FaroV5ShellDestination.CHAT
            ) {
                backStack.clear()
                backStack.add(FaroV5ShellDestination.CHAT)
                if (productDrawerMode == FaroV5DrawerMode.MODAL) drawerState.close()
            } else {
                searchConfirmedTarget = null
                transientMessageHostState.showSnackbar(
                    "No se pudo verificar la conversación seleccionada."
                )
            }
        }
    }
    // Gate the very first composed frame too, before the asynchronous effect runs.
    val visibleWorkspaceState = if (objectiveReturnPending) FaroV5WorkspaceReadState.Loading else workspaceReadState
    val workspaceProjection =
        (visibleWorkspaceState as? FaroV5WorkspaceReadState.Ready)?.projection
    // Navigation3 can retain the NavEntry content lambda from its first frame.
    // Keep canonical asynchronous selection observable inside that entry.
    val activeConversationForEntry = rememberUpdatedState(workspaceProjection?.activeConversationId)

    val workspaceStateForEntry = rememberUpdatedState(visibleWorkspaceState)
    val firstUseEnabledForEntry = rememberUpdatedState(selectionPort != null && !selectionBusy && !selectionUncertain && !objectiveReturnPending)
    val sourceTargetForEntry = rememberUpdatedState(sourceTarget)
    val sourceVerifiedForEntry = rememberUpdatedState(sourceVerified)
    val sourceUncertainForEntry = rememberUpdatedState(sourceUncertain)
    // Revalidate every canonical timeline read for the handoff; a mismatched result cannot render.
    val chatTimelinePort = remember(timelineReadPort, workspaceReadPort, sourceTarget) {
        val target = sourceTarget
        if (target == null || timelineReadPort == null || workspaceReadPort == null) timelineReadPort
        else ConversationTimelineReadPort { id ->
            check(id == target.conversationId)
            val before = workspaceReadPort.readSnapshot()
            val timeline = timelineReadPort.readTimeline(id)
            check(faroV5BookmarkSourceFocus(target, before.activeConversationId, timeline) != null)
            check(workspaceReadPort.readSnapshot() == before)
            timeline
        }
    }
    val timelinePortForEntry = rememberUpdatedState(chatTimelinePort)

    // A confirmed Workspace result, never an optimistic local ID, selects chat.
    fun selectChat(newChat: Boolean, id: ConversationId? = null) {
        if (selectionBusy || selectionUncertain || workspaceProjection == null ||
            selectionPort == null || (!newChat && id == null)) return
        sourceTarget = null; sourceVerified = false; sourceUncertain = false; pendingProductSource = null
        searchConfirmedTarget = null
        selectionBusy = true
        scope.launch {
            try {
                val key = IdempotencyKey(UUID.randomUUID().toString())
                val result = withContext(Dispatchers.IO) {
                    if (newChat) selectionPort.createAndSelect(
                        ConversationId(UUID.randomUUID().toString()),
                        System.currentTimeMillis(), key,
                    ) else selectionPort.select(requireNotNull(id), key)
                }
                when (result) {
                    is ConversationSelectionResult.Saved -> {
                        workspaceReadState = FaroV5WorkspaceReadState.Ready(
                            ConversationWorkspaceProjector.project(result.snapshot)
                        )
                        backStack.clear()
                        backStack.add(FaroV5ShellDestination.CHAT)
                        if (productDrawerMode == FaroV5DrawerMode.MODAL) drawerState.close()
                    }
                    is ConversationSelectionResult.Stale -> {
                        workspaceReadState = FaroV5WorkspaceReadState.Ready(
                            ConversationWorkspaceProjector.project(result.snapshot)
                        )
                        transientMessageHostState.showSnackbar("El chat cambió. Revisá la selección.")
                    }
                    else -> {
                        workspaceRefresh++
                        transientMessageHostState.showSnackbar("No se pudo seleccionar el chat.")
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Owner might have committed: do not blindly reissue the action.
                selectionUncertain = true
                workspaceRefresh++
                transientMessageHostState.showSnackbar("No se pudo verificar. Reabrí FARO.")
            } finally {
                selectionBusy = false
            }
        }
    }

    val archiveRestorer = selectionPort as? ProductConversationRestorePort
    fun restoreArchived(id: ConversationId) {
        val port = archiveRestorer ?: return
        if (selectionBusy || selectionUncertain ||
            workspaceProjection?.archived?.none { it.id == id } != false) return
        selectionBusy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    port.restoreArchived(id, IdempotencyKey(UUID.randomUUID().toString()))
                }
                if (result is ConversationSelectionResult.Saved) {
                    workspaceReadState = FaroV5WorkspaceReadState.Ready(
                        ConversationWorkspaceProjector.project(result.snapshot)
                    )
                    scope.launch { transientMessageHostState.showSnackbar("Conversación recuperada.") }
                } else {
                    workspaceRefresh++
                    transientMessageHostState.showSnackbar("No se pudo recuperar la conversación.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                selectionUncertain = true
                workspaceRefresh++
                transientMessageHostState.showSnackbar("No se pudo verificar. Reabrí FARO.")
            } finally {
                selectionBusy = false
            }
        }
    }

    // Navigation3 may retain the first entry lambda. Always invoke the latest canonical selector.
    val firstUseCreateForEntry = rememberUpdatedState<() -> Unit>({ selectChat(true) })

    LaunchedEffect(productDrawerMode) {
        if (
            productDrawerMode == FaroV5DrawerMode.PERMANENT &&
            drawerState.isOpen
        ) {
            drawerState.close()
        }
    }

    fun navigate(target: FaroV5ShellDestination) {
        if (privateAlphaVisual) alphaReturnStack = null
        if (target != FaroV5ShellDestination.ACTIVIDAD) productActivityReadPort?.revoke()
        if (target != FaroV5ShellDestination.AVISOS) productAvisosReadPort?.revoke()
        if (target != FaroV5ShellDestination.AGENDA) agendaReadPort?.leave()
        sourceTarget = null; sourceVerified = false; sourceUncertain = false; pendingProductSource = null
        if (target != FaroV5ShellDestination.CHAT) searchConfirmedTarget = null
        val next = faroV5NextShellStack(backStack, target, productVisual)
        if (next != backStack.toList()) {
            backStack.clear()
            backStack.addAll(next)
        }
        if (productDrawerMode == FaroV5DrawerMode.MODAL) {
            scope.launch { drawerState.close() }
        }
    }

    fun expandAlphaChat() {
        if (!privateAlphaVisual || currentDestination == FaroV5ShellDestination.CHAT) return
        val origin = backStack.toList()
        navigate(FaroV5ShellDestination.CHAT)
        alphaReturnStack = origin
        alphaHidden = false
    }
    fun returnFromAlphaChat() {
        val origin = alphaReturnStack ?: return
        if (origin.isEmpty()) return
        navigate(origin.last())
        backStack.clear(); backStack.addAll(origin)
        alphaHidden = false
    }
    val shellContent: @Composable () -> Unit = {
        val alphaImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        BackHandler(enabled = privateAlphaVisual && currentDestination == FaroV5ShellDestination.CHAT &&
            alphaReturnStack != null && !drawerState.isOpen && !alphaImeVisible) {
            returnFromAlphaChat()
        }
        Scaffold(
            modifier = modifier.fillMaxSize(),
            snackbarHost = {
                FaroV5TransientMessageHost(
                    hostState = transientMessageHostState,
                )
            },
            bottomBar = {
                // The keyboard has priority over navigation on compact Chat.
                // The four destinations return as soon as the keyboard closes.
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (privateAlphaVisual && !drawerState.isOpen) {
                    FaroV5PrivateAlphaGlobalChat(
                        expanded = currentDestination == FaroV5ShellDestination.CHAT,
                        hidden = alphaHidden,
                        draft = alphaState?.text ?: alphaDraft,
                        onDraftChange = { if (alphaChat != null) alphaChat.edit(it) else alphaDraft = it.take(12_000) },
                        canReturn = alphaReturnStack != null,
                        onExpand = ::expandAlphaChat,
                        onReduce = ::returnFromAlphaChat,
                        onHide = { alphaChat?.cancelVoice(); alphaHidden = true },
                        onShow = { alphaHidden = false },
                        chatState = alphaState, onVoice = { alphaChat?.toggleVoice() },
                        onSend = { expandAlphaChat(); alphaChat?.send() },
                    )
                } else if (!privateAlphaVisual && productVisual && !drawerState.isOpen &&
                    !(currentDestination == FaroV5ShellDestination.CHAT && imeVisible)) {
                    val enabled = !selectionBusy && !searchSelectionAwaitingRead
                    val main = listOf(FaroV5ShellDestination.INICIO,
                        FaroV5ShellDestination.CHAT, FaroV5ShellDestination.FINANZAS)
                    val largeText = LocalDensity.current.fontScale >= 1.8f &&
                        LocalConfiguration.current.screenWidthDp < 420
                    val items: @Composable RowScope.() -> Unit = {
                        main.forEach { target ->
                            val icon = when (target) {
                                FaroV5ShellDestination.CHAT -> ProductChatIcon
                                else -> requireNotNull(faroV5ProductRootIcon(target))
                            }
                            val click = {
                                // A repeated tap must not reset an uncertain handoff.
                                if (currentDestination != target) navigate(target)
                            }
                            if (largeText) FaroV5LargeTextNavigationItem(
                                key = target.name, label = target.label, icon = icon,
                                selected = currentDestination == target, enabled = enabled,
                                widthWeight = when (target) {
                                    FaroV5ShellDestination.FINANZAS -> 1.55f
                                    FaroV5ShellDestination.INICIO -> 1.05f
                                    else -> .88f
                                }, onClick = click,
                            ) else NavigationBarItem(
                                modifier = Modifier.testTag("d14-nav-" + target.name),
                                selected = currentDestination == target, enabled = enabled,
                                onClick = click, icon = { Icon(icon, contentDescription = null) },
                                label = { Text(target.label, maxLines = 2,
                                    modifier = Modifier.testTag("d14-label-" + target.name)) },
                            )
                        }
                        val openMore: () -> Unit = { scope.launch { drawerState.open() }; Unit }
                        if (largeText) FaroV5LargeTextNavigationItem(
                            key = "MORE", label = "Más", icon = Icons.Default.Menu,
                            selected = currentDestination !in main, enabled = enabled,
                            widthWeight = .78f, onClick = openMore,
                        ) else NavigationBarItem(
                            modifier = Modifier.testTag("d14-nav-MORE"),
                            selected = currentDestination !in main, enabled = enabled,
                            onClick = openMore, icon = { Icon(Icons.Default.Menu, contentDescription = null) },
                            label = { Text("Más", modifier = Modifier.testTag("d14-label-MORE")) },
                        )
                    }
                    if (largeText) {
                        // Do not inherit the standard bar's fixed measurement or item spacing
                        // at amplified font sizes. Measure the complete label and icon naturally.
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().testTag("d14-navigation")) {
                            Row(
                                modifier = Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup(),
                                verticalAlignment = Alignment.CenterVertically,
                                content = items,
                            )
                        }
                    } else NavigationBar(modifier = Modifier.testTag("d14-navigation"), content = items)
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        if (productVisual && currentDestination == FaroV5ShellDestination.INICIO &&
                            LocalDensity.current.fontScale <= 1.2f) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("FARO", style = MaterialTheme.typography.titleLarge)
                                    Text("Inicio", modifier = Modifier.testTag("ux01-title"),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else Text(
                            if (productVisual && currentDestination == FaroV5ShellDestination.CHAT)
                                "FARO" else currentDestination.label,
                            modifier = if (productVisual) Modifier.testTag("ux01-title") else Modifier,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (s4NavigationMode && currentDestination != FaroV5ShellDestination.BUSCAR) {
                            IconButton(onClick = { navigate(FaroV5ShellDestination.BUSCAR) }) {
                                Icon(Icons.Default.Search, contentDescription = "Buscar en FARO")
                            }
                        }
                        if (productVisual && s4NavigationMode && currentDestination == FaroV5ShellDestination.INICIO) {
                            IconButton(onClick = { navigate(FaroV5ShellDestination.AVISOS) }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Avisos")
                            }
                        }
                    },
                    navigationIcon = {
                        if (productDrawerMode == FaroV5DrawerMode.MODAL) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Abrir menú",
                                )
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            NavDisplay(
                backStack = backStack,
                onBack = {
                    sourceTarget = null; sourceVerified = false; sourceUncertain = false; pendingProductSource = null
                    if (privateAlphaVisual && currentDestination == FaroV5ShellDestination.CHAT && alphaReturnStack != null) {
                        returnFromAlphaChat()
                    } else {
                        val next = faroV5BackShellStack(backStack)
                        if (next != backStack.toList()) {
                            backStack.clear(); backStack.addAll(next)
                        }
                    }
                },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                entryProvider = { key ->
                    NavEntry(key) {
                        val entryContent: @Composable () -> Unit = {
                            if (key == FaroV5ShellDestination.BUSCAR) {
                                FaroV5SearchScreen(
                                    readPort = searchReadPort,
                                    onOpenConversation = { target ->
                                        // Selection is committed by the Workspace owner in
                                        // SearchAdapter, but the shell still has the old
                                        // active ID. Invalidate that UI cache BEFORE read.
                                        sourceTarget = null; sourceVerified = false; sourceUncertain = false; pendingProductSource = null
                                        if (!searchSelectionAwaitingRead) {
                                            searchConfirmedTarget = target
                                            workspaceReadState = FaroV5WorkspaceReadState.Loading
                                            searchSelectionAwaitingRead = true
                                            workspaceRefresh++
                                        }
                                    },
                                )
                            } else if (key == FaroV5ShellDestination.AVISOS) {
                                if (productVisual && s4NavigationMode) {
                                    FaroV5ProductAvisosSurface(readPort = productAvisosReadPort)
                                } else FaroV5AvisosScreen(readPort = avisosReadPort)
                            } else if (key == FaroV5ShellDestination.AGENDA) {
                                if (productVisual && s4NavigationMode) FaroV5AgendaSurface(onNavigate = ::navigate, readPort = agendaReadPort)
                                else FaroV5UnavailableDestination(key)
                            } else if (key == FaroV5ShellDestination.ACTIVIDAD) {
                                FaroV5ActivityScreen(readPort = if (productVisual) productActivityReadPort ?: activityReadPort else activityReadPort)
                            } else if (key == FaroV5ShellDestination.INICIO) {
                                FaroV5HomeScreen(
                                    readPort = homeReadPort,
                                    onNavigate = { destination -> navigate(destination) },
                                )
                            } else if (key == FaroV5ShellDestination.CHAT && privateAlphaVisual) {
                                if (alphaChat != null) {
                                    // NavEntry can retain its initial content lambda. Observe
                                    // the live controller inside the entry, not a captured value.
                                    val entryAlphaState by alphaChat.state.collectAsState()
                                    FaroV5PrivateAlphaChatContent(entryAlphaState, alphaChat)
                                } else FaroV5PrivateAlphaChatUnavailable()
                            } else if (key == FaroV5ShellDestination.CHAT && timelineReadPort != null) {
                                if (sourceUncertainForEntry.value) {
                                    Text("No disponible. Volvé a consultar Guardados.")
                                } else if (s4NavigationMode && activeConversationForEntry.value == null) {
                                    FaroV5FirstConversationState(
                                        state = workspaceStateForEntry.value,
                                        selectionAvailable = firstUseEnabledForEntry.value,
                                        onCreate = { firstUseCreateForEntry.value() },
                                    )
                                } else FaroV5ActiveChatScreen(
                                    activeConversationId = activeConversationForEntry.value,
                                    timelineReadPort = requireNotNull(timelinePortForEntry.value),
                                    composerPort = composerPort,
                                    reviewPort = reviewPort,
                                    applyRequestPort = applyRequestPort,
                                    assistantTurnPort = assistantTurnPort,
                                    assistantRequestMode = assistantRequestMode,
                                    explicitLocalDraftSave = s4NavigationMode,
                        reviewDisclosureMode = reviewDisclosureMode,
                                    attachmentIngress = attachmentIngress,
                                    focusMessageId = if (sourceVerifiedForEntry.value && sourceTargetForEntry.value?.conversationId == activeConversationForEntry.value)
                                        sourceTargetForEntry.value?.messageId else searchConfirmedTarget,
                                    bookmarkChatActions = LocalFaroV5BookmarkChatActions.current,
                                )
                            } else if (key == FaroV5ShellDestination.AJUSTES && productVisual && s4NavigationMode) {
                                FaroV5AjustesSurface()
                            } else if (key == FaroV5ShellDestination.AJUSTES &&
                                onOpenAiSettings != null) {
                                Column(modifier = Modifier.fillMaxSize().padding(FaroV5Spacing.large)) {
                                    Text("Ajustes", style = MaterialTheme.typography.headlineSmall)
                                    Text("IA remota: consentimiento y clave local protegida.")
                                    TextButton(onClick = onOpenAiSettings) {
                                        Text("Configurar IA")
                                    }
                                }
                            } else {
                                destinationContent(key)
                            }
                        }
                        // Cocina is a ProductFirst-native Compose surface. The historical
                        // wrapper intentionally resets LocalFaroV5ProductVisual for other entries.
                        if (productVisual && key != FaroV5ShellDestination.CHAT &&
                            key != FaroV5ShellDestination.INICIO && key != FaroV5ShellDestination.COCINA) {
                            FaroV5Theme(content = entryContent)
                        } else entryContent()
                    }
                },
            )
        }
    }

    val drawerContent: @Composable () -> Unit = {
        FaroV5ShellDrawerContent(
            currentRoot = currentRoot,
            currentDestination = currentDestination,
            workspaceProjection = workspaceProjection,
            workspaceReadFailed = visibleWorkspaceState == FaroV5WorkspaceReadState.Failed,
            s4NavigationMode = s4NavigationMode,
            selectionAvailable = selectionPort != null && !selectionBusy && !selectionUncertain,
            onNewChat = { selectChat(true) },
            onSelectConversation = { selectChat(false, it) },
            onRestoreArchived = if (archiveRestorer != null) ::restoreArchived else null,
            onNavigate = ::navigate,
        )
    }

    when (productDrawerMode) {
        FaroV5DrawerMode.MODAL ->
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    if (productVisual) {
                        ModalDrawerSheet(
                            drawerState = drawerState,
                            modifier = Modifier.fillMaxHeight(),
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) { drawerContent() }
                    } else ModalDrawerSheet(
                        drawerState = drawerState,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        drawerContent()
                    }
                },
                content = shellContent,
            )

        FaroV5DrawerMode.PERMANENT ->
            PermanentNavigationDrawer(
                drawerContent = {
                    if (productVisual) {
                        PermanentDrawerSheet(
                            modifier = Modifier.fillMaxHeight(),
                            drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ) { drawerContent() }
                    } else PermanentDrawerSheet(
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        drawerContent()
                    }
                },
                content = shellContent,
            )
    }
}

/** Wider Finance label only for large user text in a compact window. The font scale
 * remains the user's; full labels and selectable semantics are retained. */
@Composable
private fun RowScope.FaroV5LargeTextNavigationItem(
    key: String, label: String, icon: ImageVector, selected: Boolean, enabled: Boolean,
    widthWeight: Float, onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.weight(widthWeight).heightIn(min = 72.dp)
            .testTag("d14-nav-$key")
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Icon(icon, contentDescription = null,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        }
        // Center-aligned text must own the full measured paragraph width, not
        // shrink its drawing bounds to the intrinsic glyph width.
        Text(label, modifier = Modifier.fillMaxWidth().testTag("d14-label-$key"),
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else
                MaterialTheme.colorScheme.onSurface.copy(alpha = .38f), maxLines = 2)
    }
}

@Composable
private fun FaroV5ShellDrawerContent(
    currentRoot: FaroV5ShellDestination,
    currentDestination: FaroV5ShellDestination,
    workspaceProjection: ConversationWorkspaceDrawerProjection?,
    workspaceReadFailed: Boolean,
    s4NavigationMode: Boolean,
    selectionAvailable: Boolean,
    onNewChat: () -> Unit,
    onSelectConversation: (ConversationId) -> Unit,
    onRestoreArchived: ((ConversationId) -> Unit)?,
    onNavigate: (FaroV5ShellDestination) -> Unit,
) {
    val productVisual = LocalFaroV5ProductVisual.current
    var showAllConversations by rememberSaveable { mutableStateOf(false) }
    var toolsExpanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier =
            Modifier
                .fillMaxHeight()
                .then(if (productVisual) Modifier.testTag("ux01-drawer") else Modifier)
                .padding(vertical = FaroV5Spacing.small),
    ) {
        Text(
            text = "FARO",
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            modifier =
                Modifier
                    .padding(
                        horizontal = FaroV5Spacing.large,
                        vertical = FaroV5Spacing.medium,
                    )
                    .semantics { heading() },
        )

        if (productVisual) FaroV5ProductDrawerDivider()
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
        ) {
            if (LocalFaroV5PrivateAlphaVisual.current) {
                NavigationDrawerItem(
                    label = { Text("Chat") },
                    icon = { Icon(ProductChatIcon, contentDescription = null) },
                    selected = currentRoot == FaroV5ShellDestination.CHAT,
                    onClick = { onNavigate(FaroV5ShellDestination.CHAT) },
                    modifier = Modifier.padding(horizontal = FaroV5Spacing.small).testTag("alpha-g1-drawer-chat"),
                )
            }
            faroV5CatalogRoots(productVisual).forEach { target ->
                NavigationDrawerItem(
                    label = { Text(target.label) },
                    icon = if (productVisual) ({
                        Icon(
                            imageVector = requireNotNull(faroV5ProductRootIcon(target)),
                            contentDescription = null,
                            modifier = Modifier.testTag("ux01-icon-" + target.name),
                        )
                    }) else null,
                    selected = faroV5DrawerRootIsSelected(
                        currentRoot, target, workspaceProjection?.activeConversationId
                    ),
                    onClick = { onNavigate(target) },
                    modifier = Modifier.padding(horizontal = FaroV5Spacing.small),
                )
            }
            if (productVisual && s4NavigationMode) {
                NavigationDrawerItem(
                    label = { Text("Agenda") },
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                    selected = currentDestination == FaroV5ShellDestination.AGENDA,
                    onClick = { onNavigate(FaroV5ShellDestination.AGENDA) },
                    modifier = Modifier.padding(horizontal = FaroV5Spacing.small).testTag("agenda-drawer"),
                )
            }
            if (s4NavigationMode) {
                if (productVisual) FaroV5ProductDrawerDivider()
                TextButton(
                    onClick = { toolsExpanded = !toolsExpanded },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                        stateDescription = if (toolsExpanded) "Expandido" else "Contraído"
                    },
                ) {
                    if (productVisual) Icon(
                        if (toolsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.padding(end = FaroV5Spacing.small),
                    )
                    Text("Herramientas")
                }
            }
            val secondary = when {
                !s4NavigationMode -> faroV5DrawerSecondaryDestinations
                toolsExpanded -> faroV5DrawerSecondaryDestinations.filterNot { it == FaroV5ShellDestination.BUSCAR }
                else -> emptyList()
            }
            secondary.forEach { target ->
                NavigationDrawerItem(
                    label = { Text(target.label) },
                    selected = currentDestination == target,
                    onClick = { onNavigate(target) },
                    modifier = if (productVisual) Modifier.padding(
                        start = FaroV5Spacing.large, end = FaroV5Spacing.small
                    ) else Modifier.padding(horizontal = FaroV5Spacing.small),
                )
            }
            if (workspaceReadFailed) {
                Text(
                    "No se pudieron cargar las conversaciones",
                    modifier = Modifier.padding(FaroV5Spacing.large),
                )
            }
            // Read-only presentation: rows are deliberately not clickable while
            // the canonical Workspace mutation/activation owner is unavailable.
            if (workspaceProjection != null) {
                if (productVisual) FaroV5ProductDrawerDivider()
                FaroV5WorkspaceGroup(
                    heading = "Fijados",
                    entries = workspaceProjection.pinned,
                    activeId = workspaceProjection.activeConversationId,
                    onSelect = if (selectionAvailable) onSelectConversation else null,
                )
                FaroV5WorkspaceGroup(
                    heading = "Recientes",
                    entries = workspaceProjection.recent,
                    activeId = workspaceProjection.activeConversationId,
                    onSelect = if (selectionAvailable) onSelectConversation else null,
                )
                if (workspaceProjection.hasMore) {
                    TextButton(
                        onClick = { showAllConversations = !showAllConversations },
                        modifier = Modifier.padding(horizontal = FaroV5Spacing.small),
                    ) {
                        Text(if (showAllConversations) "Ocultar anteriores" else "Ver todos…")
                    }
                    FaroV5WorkspaceGroup(
                        heading = "Anteriores y archivados",
                        entries = faroV5AdditionalWorkspaceEntries(
                            workspaceProjection, showAllConversations
                        ),
                        activeId = workspaceProjection.activeConversationId,
                        onSelect = if (selectionAvailable) onSelectConversation else null,
                        onRestore = onRestoreArchived,
                        restoreEnabled = selectionAvailable,
                    )
                }
            }
        }

        HorizontalDivider(
            modifier =
                Modifier.padding(
                    horizontal = FaroV5Spacing.large,
                    vertical = FaroV5Spacing.small,
                ),
        )

        val canCreateConversation = workspaceProjection != null && selectionAvailable
        if (s4NavigationMode || canCreateConversation) {
            val action = Modifier.padding(horizontal = FaroV5Spacing.small)
            TextButton(
                onClick = onNewChat,
                enabled = canCreateConversation,
                modifier = if (s4NavigationMode) action.heightIn(min = 48.dp).semantics {
                    contentDescription = "Crear una conversación nueva"
                    if (!canCreateConversation) stateDescription =
                        "No disponible hasta verificar las conversaciones"
                } else action,
            ) {
                if (s4NavigationMode) {
                    Icon(Icons.Default.Add, contentDescription = null,
                        modifier = Modifier.padding(end = FaroV5Spacing.small))
                }
                Text("Nuevo chat")
            }
        }
        NavigationDrawerItem(
            label = { Text(FaroV5ShellDestination.AJUSTES.label) },
            icon = if (productVisual) ({ Icon(Icons.Default.Settings, contentDescription = null) }) else null,
            selected = currentRoot == FaroV5ShellDestination.AJUSTES,
            onClick = { onNavigate(FaroV5ShellDestination.AJUSTES) },
            modifier = Modifier.padding(horizontal = FaroV5Spacing.small)
                .then(if (productVisual && s4NavigationMode) Modifier.testTag("ajustes-drawer") else Modifier),
        )
    }
}

@Composable
private fun FaroV5ProductDrawerDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = FaroV5Spacing.large, vertical = FaroV5Spacing.small),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

private fun faroV5ProductRootIcon(target: FaroV5ShellDestination): ImageVector? = when (target) {
    FaroV5ShellDestination.INICIO -> Icons.Default.Home
    FaroV5ShellDestination.FINANZAS -> ProductWalletIcon
    FaroV5ShellDestination.OBJETIVOS -> ProductGoalIcon
    FaroV5ShellDestination.ASUNTOS -> Icons.Default.List
    FaroV5ShellDestination.SMART_COMPRA -> Icons.Default.ShoppingCart
    FaroV5ShellDestination.COCINA -> ProductKitchenIcon
    else -> null
}

private val ProductKitchenIcon = ImageVector.Builder("Cocina", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(3f, 3f); lineTo(5f, 3f); lineTo(5f, 8f); lineTo(6.5f, 8f); lineTo(6.5f, 3f)
        lineTo(8.5f, 3f); lineTo(8.5f, 8f); lineTo(10f, 8f); lineTo(10f, 3f); lineTo(12f, 3f)
        lineTo(12f, 9f); lineTo(9f, 12f); lineTo(9f, 21f); lineTo(7f, 21f)
        lineTo(7f, 12f); lineTo(3f, 9f); close()
        moveTo(18f, 3f); curveTo(14f, 5f, 14f, 11f, 14f, 14f)
        lineTo(18f, 14f); lineTo(18f, 21f); lineTo(20f, 21f); lineTo(20f, 3f); close()
    }
}.build()

internal val ProductChatIcon = ImageVector.Builder("Chat", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(3f, 3f); lineTo(21f, 3f); lineTo(21f, 17f); lineTo(9f, 17f)
        lineTo(3f, 22f); close()
        moveTo(5f, 5f); lineTo(5f, 18f); lineTo(8f, 15f); lineTo(19f, 15f)
        lineTo(19f, 5f); close()
    }
}.build()

internal val ProductWalletIcon = ImageVector.Builder("Billetera", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(4f, 5f); lineTo(19f, 5f); lineTo(19f, 9f); lineTo(22f, 9f)
        lineTo(22f, 17f); lineTo(19f, 17f); lineTo(19f, 20f); lineTo(4f, 20f)
        lineTo(2f, 18f); lineTo(2f, 7f); lineTo(4f, 5f); close()
        moveTo(4f, 7f); lineTo(17f, 7f); lineTo(17f, 9f); lineTo(12f, 9f)
        lineTo(12f, 17f); lineTo(17f, 17f); lineTo(17f, 18f); lineTo(4f, 18f); close()
        moveTo(14f, 11f); lineTo(20f, 11f); lineTo(20f, 15f); lineTo(14f, 15f); close()
    }
}.build()

private val ProductGoalIcon = ImageVector.Builder("Meta", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
        moveTo(12f, 2f); curveTo(17.5f, 2f, 22f, 6.5f, 22f, 12f)
        curveTo(22f, 17.5f, 17.5f, 22f, 12f, 22f); curveTo(6.5f, 22f, 2f, 17.5f, 2f, 12f)
        curveTo(2f, 6.5f, 6.5f, 2f, 12f, 2f); close()
        moveTo(12f, 4f); curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
        curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f); curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
        curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f); close()
        moveTo(12f, 7f); curveTo(14.8f, 7f, 17f, 9.2f, 17f, 12f)
        curveTo(17f, 14.8f, 14.8f, 17f, 12f, 17f); curveTo(9.2f, 17f, 7f, 14.8f, 7f, 12f)
        curveTo(7f, 9.2f, 9.2f, 7f, 12f, 7f); close()
        moveTo(12f, 9f); curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f)
        curveTo(15f, 13.7f, 13.7f, 15f, 12f, 15f); curveTo(10.3f, 15f, 9f, 13.7f, 9f, 12f)
        curveTo(9f, 10.3f, 10.3f, 9f, 12f, 9f); close()
    }
}.build()

internal sealed interface FaroV5WorkspaceReadState {
    data object Unbound : FaroV5WorkspaceReadState
    data object Loading : FaroV5WorkspaceReadState
    data object Failed : FaroV5WorkspaceReadState
    data class Ready(val projection: ConversationWorkspaceDrawerProjection) : FaroV5WorkspaceReadState
}

/** An acknowledged search open may navigate only after a fresh Workspace read. */
internal fun faroV5SearchConfirmedDestination(
    state: FaroV5WorkspaceReadState,
): FaroV5ShellDestination? =
    if (state is FaroV5WorkspaceReadState.Ready &&
        state.projection.activeConversationId != null
    ) FaroV5ShellDestination.CHAT else null

/** A root is never highlighted simultaneously with a selected conversation. */
internal fun faroV5DrawerRootIsSelected(
    currentRoot: FaroV5ShellDestination,
    target: FaroV5ShellDestination,
    activeConversationId: ConversationId?,
): Boolean =
    currentRoot == target &&
        (currentRoot != FaroV5ShellDestination.CHAT || activeConversationId == null)

/** Archived and older remain recoverable without contaminating seven recents. */
internal fun faroV5AdditionalWorkspaceEntries(
    projection: ConversationWorkspaceDrawerProjection?,
    expanded: Boolean,
): List<ConversationWorkspaceEntry> =
    if (projection != null && expanded) projection.older + projection.archived else emptyList()

@Composable
private fun FaroV5WorkspaceGroup(
    heading: String,
    entries: List<ConversationWorkspaceEntry>,
    activeId: ConversationId?,
    onSelect: ((ConversationId) -> Unit)? = null,
    onRestore: ((ConversationId) -> Unit)? = null,
    restoreEnabled: Boolean = false,
) {
    if (entries.isEmpty()) return
    val productVisual = LocalFaroV5ProductVisual.current
    Text(
        text = heading,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(
            horizontal = FaroV5Spacing.large,
            vertical = FaroV5Spacing.small,
        ),
    )
    entries.forEach { entry ->
        Text(
            text = entry.title +
                (if (entry.archived) " · Archivado" else "") +
                (if (entry.hasPendingReview) " · Cambios pendientes" else ""),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (entry.id == activeId) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier
                .clickable(enabled = onSelect != null && !entry.archived) { onSelect?.invoke(entry.id) }
                .then(if (productVisual) Modifier.semantics { selected = entry.id == activeId } else Modifier)
                .padding(
                    horizontal = FaroV5Spacing.large,
                    vertical = FaroV5Spacing.small,
                ),
        )
        if (entry.archived && onRestore != null) {
            TextButton(
                onClick = { onRestore(entry.id) },
                enabled = restoreEnabled,
                modifier = Modifier
                    .padding(horizontal = FaroV5Spacing.large)
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "Desarchivar ${entry.title}" },
            ) { Text("Desarchivar") }
        }
    }
}

/** Product-first empty Chat: no draft, conversation ID or permission is fabricated. */
@Composable
private fun FaroV5FirstConversationState(
    state: FaroV5WorkspaceReadState,
    selectionAvailable: Boolean,
    onCreate: () -> Unit,
) {
    val visual = LocalFaroV5ProductVisual.current
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(if (visual) 28.dp else FaroV5Spacing.large),
    ) {
        when (state) {
            is FaroV5WorkspaceReadState.Ready -> {
                Text("Tu espacio para conversar con FARO", style = MaterialTheme.typography.headlineSmall)
                Text("Empezá una conversación local. Tus mensajes se guardan en este dispositivo.",
                    modifier = Modifier.padding(vertical = FaroV5Spacing.large))
                Button(
                    onClick = onCreate,
                    enabled = selectionAvailable,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = "Empezar una conversación"
                        if (!selectionAvailable) stateDescription = "No disponible hasta verificar Workspace"
                    },
                ) { Text("Empezar una conversación") }
            }
            FaroV5WorkspaceReadState.Loading -> Text("Cargando conversaciones…")
            FaroV5WorkspaceReadState.Failed -> Text("No se pudieron cargar las conversaciones.")
            FaroV5WorkspaceReadState.Unbound -> if (LocalFaroV5PrivateAlphaVisual.current) {
                Text("Tu espacio para conversar con FARO", style = MaterialTheme.typography.headlineSmall)
                Text("Chat todavía no está habilitado en este alfa.", modifier = Modifier.padding(vertical = FaroV5Spacing.large))
                Button(onClick = {}, enabled = false, modifier = Modifier.heightIn(min = 48.dp).semantics {
                    contentDescription = "Empezar una conversación"
                    stateDescription = "No disponible en esta versión"
                }) { Text("Empezar una conversación") }
            } else Text("Chat no disponible. Workspace no está conectado.")
        }
    }
}

@Composable
fun FaroV5UnavailableDestination(
    destination: FaroV5ShellDestination,
    modifier: Modifier = Modifier,
) {
    FaroV5EmptyState(
        title = destination.label,
        supportingText = "Esta sección todavía no está disponible en esta versión de prueba.",
        modifier = modifier,
    )
}

/** Minimal in-process handoff, never an Intent/deep link or persisted navigation argument. */
data class FaroV5BookmarkSourceTarget(val conversationId: ConversationId, val messageId: ConversationMessageId)

internal fun faroV5BookmarkSourceFocus(
    target: FaroV5BookmarkSourceTarget?, active: ConversationId?,
    timeline: ar.com.faro.v5.kernel.contracts.ConversationTimelineSnapshot?,
): ConversationMessageId? = target?.messageId?.takeIf { id ->
    active == target.conversationId && timeline?.conversationId == target.conversationId &&
        timeline.messages.any { it.id == id && it.conversationId == target.conversationId }
}
