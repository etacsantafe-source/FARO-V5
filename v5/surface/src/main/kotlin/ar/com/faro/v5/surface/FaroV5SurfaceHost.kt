package ar.com.faro.v5.surface

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import android.view.View
import androidx.activity.compose.setContent
import android.net.Uri
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceReadPort
import ar.com.faro.v5.kernel.contracts.ConversationTimelineReadPort
import ar.com.faro.v5.kernel.contracts.ConversationAssistantTurnDispatchPort
import ar.com.faro.v5.kernel.contracts.ConversationComposerPort
import ar.com.faro.v5.kernel.contracts.ConversationReviewPort
import ar.com.faro.v5.kernel.contracts.ConversationApplyRequestPort
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSelectionPort

private class FaroV5SyntheticReceiptMount(
    val chat: ConversationId,
    val current: (FaroV5ShellDestination) -> Boolean,
    val create: (() -> Boolean) -> View,
)

internal val LocalFaroV5PrivateAlphaVisual = staticCompositionLocalOf { false }

private val LocalFaroV5SyntheticReceiptMount = staticCompositionLocalOf<FaroV5SyntheticReceiptMount?> { null }

@Composable
internal fun FaroV5DevRecipeReceiptPeek(destination: FaroV5ShellDestination, chat: ConversationId? = null) {
    val mount = LocalFaroV5SyntheticReceiptMount.current ?: return
    if (!mount.current(destination) || (destination == FaroV5ShellDestination.CHAT && chat != mount.chat)) return
    val open = remember(mount, destination, chat) { mutableStateOf(false) }
    TextButton(onClick = { open.value = !open.value }) {
        Text(if (open.value) "Cerrar consulta de recibo de Cocina" else "Ver recibo sintético de Cocina")
    }
    if (open.value) {
        val live = remember(mount, destination, chat) { AtomicBoolean(true) }
        DisposableEffect(live) {
            live.set(true)
            onDispose { live.set(false) }
        }
        AndroidView(
            factory = { mount.create { live.get() && mount.current(destination) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private class ProductExpenseChatStartMount(
    val current: () -> Boolean,
    val create: (ConversationId, () -> Boolean) -> View,
)

private val LocalProductExpenseChatStart = staticCompositionLocalOf<ProductExpenseChatStartMount?> { null }

@Composable
internal fun FaroV5ProductExpenseChatStart(chat: ConversationId) {
    val mount = LocalProductExpenseChatStart.current ?: return
    if (!mount.current()) return
    val live = remember(mount, chat) { AtomicBoolean(true) }
    DisposableEffect(live) {
        live.set(true)
        onDispose { live.set(false) }
    }
    AndroidView(
        factory = { mount.create(chat) { live.get() && mount.current() } },
        modifier = Modifier.fillMaxWidth(),
    )
}

private class ProductMatterChatRadarMount(
    val current: () -> Boolean,
    val create: (ConversationId, () -> Boolean) -> FaroV5RadarNativeControls,
)
private val LocalProductMatterChatRadar = staticCompositionLocalOf<ProductMatterChatRadarMount?> { null }

@Composable
internal fun FaroV5ProductMatterChatRadar(chat: ConversationId) {
    val mount = LocalProductMatterChatRadar.current ?: return
    if (!mount.current()) return
    val live = remember(mount, chat) { AtomicBoolean(true) }
    val port = remember(mount, chat, live) { mount.create(chat) { live.get() && mount.current() } }
    DisposableEffect(port, live) {
        onDispose { live.set(false); port.close() }
    }
    CompositionLocalProvider(LocalFaroV5RadarUiPort provides port, LocalFaroV5RadarPortFactory provides null) {
        FaroV5RadarPanel(inChat = true, productMatterChat = true)
    }
}

private class ProductObjectiveChatRadarMount(
    val current: () -> Boolean,
    val create: (ConversationId, () -> Boolean) -> FaroV5RadarNativeControls,
)
private val LocalProductObjectiveChatRadar = staticCompositionLocalOf<ProductObjectiveChatRadarMount?> { null }

@Composable
internal fun FaroV5ProductObjectiveChatRadar(chat: ConversationId) {
    val mount = LocalProductObjectiveChatRadar.current ?: return
    if (!mount.current()) return
    val live = remember(mount, chat) { AtomicBoolean(true) }
    val port = remember(mount, chat, live) { mount.create(chat) { live.get() && mount.current() } }
    DisposableEffect(port, live) {
        onDispose { live.set(false); port.close() }
    }
    CompositionLocalProvider(LocalFaroV5RadarUiPort provides port, LocalFaroV5RadarPortFactory provides null) {
        FaroV5RadarPanel(inChat = true, productObjectiveChat = true)
    }
}

/** Ephemeral delivery of a one-shot exact source; no saved state or new authority. */
class FaroV5ProductBookmarkSourceRequest internal constructor(
    internal val target: FaroV5BookmarkSourceTarget,
    internal val current: () -> Boolean,
)

internal val LocalFaroV5ProductBookmarkSourceRequest =
    androidx.compose.runtime.compositionLocalOf<FaroV5ProductBookmarkSourceRequest?> { null }

object FaroV5SurfaceHost {
    @JvmStatic
    @JvmOverloads
    fun install(
        activity: ComponentActivity,
        workspaceReadPort: ConversationWorkspaceReadPort? = null,
        timelineReadPort: ConversationTimelineReadPort? = null,
        composerPort: ConversationComposerPort? = null,
        reviewPort: ConversationReviewPort? = null,
        selectionPort: ConversationWorkspaceSelectionPort? = null,
        applyRequestPort: ConversationApplyRequestPort? = null,
        assistantTurnPort: ConversationAssistantTurnDispatchPort? = null,
        onOpenAiSettings: Runnable? = null,
        attachmentIngress: (suspend (ConversationId, String, List<Uri>) -> FaroV5AttachmentIngressResult)? = null,
        homeReadPort: FaroV5HomeReadPort? = null,
        searchReadPort: FaroV5SearchReadPort? = null,
        avisosReadPort: FaroV5AvisosReadPort? = null,
        activityReadPort: FaroV5ActivityReadPort? = null,
        productActivityReadPort: FaroV5ExplicitActivityReadPort? = null,
        bookmarkChatActions: FaroV5BookmarkChatActions? = null,
        bookmarkSourceTarget: FaroV5BookmarkSourceTarget? = null,
        assistantRequestMode: FaroV5AssistantRequestMode = FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND,
        reviewDisclosureMode: FaroV5ReviewDisclosureMode = FaroV5ReviewDisclosureMode.LEGACY_EXPANDED,
        objectivesViewFactory: ((openChat: () -> Unit) -> View)? = null,
        mattersViewFactory: ((openChat: () -> Unit) -> View)? = null,
        stockReadState: StateFlow<FaroV5StockUiState>? = null,
        kitchenReadState: StateFlow<FaroV5KitchenUiState>? = null,
        onOpenKitchen: (() -> Unit)? = null,
        kitchenOperatorState: StateFlow<FaroV5KitchenOperatorUi>? = null,
        kitchenActions: FaroV5KitchenOperatorActions? = null,
        kitchenPreparationState: StateFlow<FaroV5KitchenOperatorUi>? = null,
        kitchenPreparationActions: FaroV5KitchenPrepActions? = null,
        radarUiPort: FaroV5RadarUiPort? = null,
        onOpenOwnerRadar: (() -> Boolean)? = null,
        radarPortFactory: (() -> FaroV5RadarNativeControls)? = null,
        exactMatterRadar: FaroV5ExactMatterRadarMount? = null,
        s4NavigationMode: Boolean = false,
        syntheticFinanceViewFactory: ((() -> Boolean) -> View)? = null,
        syntheticKitchenViewFactory: ((() -> Boolean) -> View)? = null,
        syntheticObjectiveViewFactory: ((() -> Boolean) -> View)? = null,
        syntheticMatterReviewViewFactory: ((() -> Boolean) -> View)? = null,
        syntheticReceiptPeekChatId: ConversationId? = null,
        syntheticReceiptPeekFactory: ((() -> Boolean) -> View)? = null,
        showRadarWithoutSources: Boolean = false,
        productExpenseChatStartFactory: ((ConversationId, () -> Boolean) -> View)? = null,
        productMatterHomeQuery: (() -> FaroV5RadarUiQuery?)? = null,
        productMatterMount: ((String, () -> Boolean) -> FaroV5ExactMatterRadarMount?)? = null,
        // Only instrumentation supplies this illustrative UI snapshot. No owner/Apply port.
        productKitchenPreview: FaroV5KitchenProductPreview? = null,
        productKitchenReadPort: FaroV5KitchenReadPort? = null,
        productKitchenReviewPort: FaroV5KitchenReviewPort? = null,
        productSmartCompraSupplyPort: FaroV5SmartCompraSupplyPort? = null,
        // Explicit instrumentation-only presentation sample; ordinary host supplies null.
        productSmartCompraPreview: FaroV5SmartCompraProductPreview? = null,
        productSmartCompraReadPort: FaroV5SmartCompraReadPort? = null,
        productSmartCompraWritePort: FaroV5SmartCompraWritePort? = null,
        productBookmarkRevocations: StateFlow<Long>? = null,
        productBookmarkChatActionsFactory: ((() -> Boolean) -> FaroV5BookmarkChatActions)? = null,
        onProductBookmarkChatLeave: (() -> Unit)? = null,
        productBookmarksViewFactory: ((() -> Boolean, (FaroV5BookmarkSourceTarget, () -> Boolean) -> Unit) -> View)? = null,
        // Explicit instrumentation-only visual fixture; ordinary ProductFirst supplies null.
        productMatterPreview: FaroV5MatterProductPreview? = null,
        productMatterReadPort: FaroV5MatterReadPort? = null,
        productMatterCreatePort: FaroV5MatterCreatePort? = null,
        productMatterChatRadarFactory: ((ConversationId, () -> Boolean) -> FaroV5RadarNativeControls)? = null,
        productObjectivePreview: FaroV5ObjectiveProductPreview? = null,
        productObjectiveReadPort: FaroV5ObjectiveReadPort? = null,
        productObjectiveCreatePort: FaroV5ObjectiveCreatePort? = null,
        productObjectiveChatRadarFactory: ((ConversationId, () -> Boolean) -> FaroV5RadarNativeControls)? = null,
        agendaReadPort: FaroV5AgendaReadPort? = null,
        ajustesPort: FaroV5AjustesPort? = null,
        alphaChatPort: FaroV5AlphaChatPort? = null,
    ) {
        val alphaPackage = activity.packageName == "ar.com.faro.alpha.productbeta"
        val privateAlphaVisual = alphaPackage &&
            activity.javaClass.name == "ar.com.faro.v5.app.FaroV5PrivateAlphaActivity" &&
            (activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0
        require(!alphaPackage || (privateAlphaVisual && s4NavigationMode)) { "Private alpha requires its dedicated visual host" }
        require(alphaChatPort == null || privateAlphaVisual) { "G2 port is private Alpha only" }
        if (privateAlphaVisual) {
            // No owner/fixture data binding is permitted in the A1 presentation.
            require(listOf<Any?>(
                workspaceReadPort, timelineReadPort, composerPort, reviewPort, selectionPort,
                applyRequestPort, assistantTurnPort, onOpenAiSettings, attachmentIngress,
                homeReadPort, searchReadPort, avisosReadPort, activityReadPort, productActivityReadPort,
                bookmarkChatActions, bookmarkSourceTarget, objectivesViewFactory, mattersViewFactory,
                stockReadState, kitchenReadState, onOpenKitchen, kitchenOperatorState, kitchenActions,
                kitchenPreparationState, kitchenPreparationActions, radarUiPort, onOpenOwnerRadar,
                radarPortFactory, exactMatterRadar, syntheticKitchenViewFactory, syntheticObjectiveViewFactory,
                syntheticMatterReviewViewFactory, syntheticReceiptPeekChatId, syntheticReceiptPeekFactory,
                productExpenseChatStartFactory, productMatterHomeQuery, productMatterMount,
                productKitchenPreview, productKitchenReadPort, productKitchenReviewPort, productSmartCompraSupplyPort,
                productSmartCompraPreview, productSmartCompraReadPort, productSmartCompraWritePort,
                productBookmarkRevocations, productBookmarkChatActionsFactory, onProductBookmarkChatLeave,
                productMatterPreview, productMatterReadPort, productMatterCreatePort, productMatterChatRadarFactory,
                productObjectivePreview, productObjectiveReadPort, productObjectiveCreatePort, productObjectiveChatRadarFactory,
                agendaReadPort
            ).all { it == null }) { "Private alpha cannot mount owner or fixture ports" }
        }
        val productVisual = s4NavigationMode && (privateAlphaVisual || activity.packageName == "ar.com.faro.alpha.productfirstdev")
        val productAjustes = ajustesPort.takeIf { productVisual }
        activity.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalFaroV5PrivateAlphaVisual provides privateAlphaVisual,
                LocalFaroV5AlphaChatPort provides alphaChatPort,
                LocalFaroV5AjustesPort provides productAjustes,
                LocalFaroV5ProductThemeOverride provides productAjustes?.appliedTheme?.darkOverride,
                LocalFaroV5BookmarkChatActions provides bookmarkChatActions,
                LocalFaroV5RadarUiPort provides radarUiPort,
                LocalFaroV5RadarPortFactory provides radarPortFactory,
                LocalFaroV5OwnerRadarNavigation provides onOpenOwnerRadar,
                LocalFaroV5ShowRadarWithoutSources provides showRadarWithoutSources,
            ) {
            FaroV5PresentationTheme(
                productVisual = productVisual,
            ) {
                val backStack = rememberFaroV5ShellBackStack(
                    if (stockReadState == null) FaroV5ShellDestination.CHAT else FaroV5ShellDestination.SMART_COMPRA,
                )
                val selectedMatter = remember { mutableStateOf<FaroV5ExactMatterRadarMount?>(null) }
                val currentDestination = backStack.toList().lastOrNull()
                DisposableEffect(productMatterReadPort, productMatterCreatePort, currentDestination, selectedMatter.value) {
                    val generic = s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                        currentDestination == FaroV5ShellDestination.ASUNTOS && selectedMatter.value == null &&
                        exactMatterRadar == null && mattersViewFactory == null && productMatterPreview == null
                    if (generic) {
                        productMatterReadPort?.enter()
                        productMatterCreatePort?.enter()
                        onDispose { productMatterReadPort?.leave(); productMatterCreatePort?.leave() }
                    } else onDispose { }
                }
                DisposableEffect(productObjectiveReadPort, productObjectiveCreatePort, currentDestination, productObjectivePreview) {
                    val generic = s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                        currentDestination == FaroV5ShellDestination.OBJETIVOS &&
                        objectivesViewFactory == null && productObjectivePreview == null
                    if (generic) {
                        productObjectiveReadPort?.enter()
                        productObjectiveCreatePort?.enter()
                        onDispose { productObjectiveReadPort?.leave(); productObjectiveCreatePort?.leave() }
                    } else onDispose { }
                }
                val productBookmarkEpoch = productBookmarkRevocations?.collectAsState()?.value ?: 0L
                val bookmarkChatLifetime = remember(currentDestination, productBookmarkEpoch, productBookmarkChatActionsFactory) {
                    AtomicBoolean(currentDestination == FaroV5ShellDestination.CHAT)
                }
                val productBookmarkActions = remember(bookmarkChatLifetime, productBookmarkChatActionsFactory) {
                    if (!bookmarkChatLifetime.get()) null else productBookmarkChatActionsFactory?.invoke {
                        bookmarkChatLifetime.get() && backStack.toList().lastOrNull() == FaroV5ShellDestination.CHAT
                    }?.let { actions ->
                        object : FaroV5BookmarkChatActions by actions {
                            override val inlineConfirmation = true
                        }
                    }
                }
                DisposableEffect(bookmarkChatLifetime, productBookmarkActions) {
                    onDispose {
                        bookmarkChatLifetime.set(false)
                        if (productBookmarkActions != null) onProductBookmarkChatLeave?.invoke()
                    }
                }
                val productBookmarkRequest = remember { mutableStateOf<FaroV5ProductBookmarkSourceRequest?>(null) }
                val selectedSupply = remember { mutableStateOf<FaroV5SupplyProfile?>(null) }
                DisposableEffect(productSmartCompraSupplyPort, currentDestination, selectedSupply.value) {
                    val profile = selectedSupply.value
                    if (currentDestination == FaroV5ShellDestination.SMART_COMPRA && profile != null) {
                        productSmartCompraSupplyPort?.enter(profile)
                        onDispose {
                            productSmartCompraSupplyPort?.leave()
                            selectedSupply.value = null
                        }
                    } else onDispose { }
                }
                DisposableEffect(productSmartCompraReadPort, productSmartCompraWritePort, currentDestination, selectedSupply.value) {
                    val direct = s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                        currentDestination == FaroV5ShellDestination.SMART_COMPRA && selectedSupply.value == null &&
                        stockReadState == null && syntheticKitchenViewFactory == null && productSmartCompraPreview == null
                    if (direct) {
                        productSmartCompraReadPort?.enter()
                        productSmartCompraWritePort?.enter()
                        onDispose { productSmartCompraReadPort?.leave(); productSmartCompraWritePort?.leave() }
                    } else onDispose { }
                }
                val openSupply: ((FaroV5SupplyProfile) -> Boolean)? = productSmartCompraSupplyPort?.let {
                    { profile ->
                        val review = productKitchenReviewPort?.state?.value
                        val correctSource = when (profile) {
                            FaroV5SupplyProfile.READ -> review?.open != true && productKitchenReadPort?.state?.value is FaroV5KitchenReadState.Ready
                            FaroV5SupplyProfile.MENU -> review != null && review.open && review.snapshot != null &&
                                !review.busy && review.draft == null && !review.approved && !review.recovery
                        }
                        if (!correctSource || backStack.toList().lastOrNull() != FaroV5ShellDestination.COCINA ||
                            !activity.hasWindowFocus()) false
                        else {
                            selectedSupply.value = profile
                            backStack.add(FaroV5ShellDestination.SMART_COMPRA)
                            true
                        }
                    }
                }
                DisposableEffect(productKitchenReadPort, productKitchenReviewPort, currentDestination) {
                    val active = currentDestination == FaroV5ShellDestination.COCINA
                    if (active) productKitchenReadPort?.enter() else productKitchenReadPort?.leave()
                    if (active) productKitchenReviewPort?.enter() else productKitchenReviewPort?.leave()
                    onDispose { if (active) {
                        productKitchenReadPort?.leave()
                        productKitchenReviewPort?.leave()
                    } }
                }
                LaunchedEffect(currentDestination) {
                    if (currentDestination != FaroV5ShellDestination.ASUNTOS) selectedMatter.value = null
                }
                val openSelectedMatter: ((String) -> Boolean)? = productMatterMount?.let { mount ->
                    { id ->
                        if (backStack.toList().lastOrNull() != FaroV5ShellDestination.INICIO ||
                            !activity.hasWindowFocus()) false
                        else {
                            val candidate = mount(id) {
                                selectedMatter.value?.id == id &&
                                    backStack.toList().lastOrNull() == FaroV5ShellDestination.ASUNTOS
                            }
                            if (candidate == null || candidate.id != id) false
                            else {
                                selectedMatter.value = candidate
                                backStack.add(FaroV5ShellDestination.ASUNTOS)
                                true
                            }
                        }
                    }
                }
                val objectivesReviewRefresh = remember { mutableIntStateOf(0) }
                val currentReviewPort = remember(reviewPort, objectivesReviewRefresh.intValue) {
                    if (objectivesReviewRefresh.intValue == 0) reviewPort
                    else reviewPort?.let { base -> object : ConversationReviewPort by base {} }
                }
                val receiptMount: FaroV5SyntheticReceiptMount? = remember(backStack, syntheticReceiptPeekFactory, syntheticReceiptPeekChatId) {
                    if (syntheticReceiptPeekFactory == null || syntheticReceiptPeekChatId == null) null
                    else FaroV5SyntheticReceiptMount(syntheticReceiptPeekChatId,
                        { destination -> backStack.toList().lastOrNull() == destination }, syntheticReceiptPeekFactory)
                }
                val expenseChatStartMount = remember(backStack, productExpenseChatStartFactory) {
                    productExpenseChatStartFactory?.let { factory ->
                        ProductExpenseChatStartMount(
                            { backStack.toList().lastOrNull() == FaroV5ShellDestination.CHAT }, factory,
                        )
                    }
                }
                val matterChatRadarMount = remember(backStack, productMatterChatRadarFactory) {
                    productMatterChatRadarFactory?.let { factory ->
                        if (s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev")
                            ProductMatterChatRadarMount({ backStack.toList().lastOrNull() == FaroV5ShellDestination.CHAT }, factory)
                        else null
                    }
                }
                val objectiveChatRadarMount = remember(backStack, productObjectiveChatRadarFactory) {
                    productObjectiveChatRadarFactory?.let { factory ->
                        if (s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev")
                            ProductObjectiveChatRadarMount({ backStack.toList().lastOrNull() == FaroV5ShellDestination.CHAT }, factory)
                        else null
                    }
                }
                CompositionLocalProvider(
                    LocalProductMatterChatRadar provides matterChatRadarMount,
                    LocalProductObjectiveChatRadar provides objectiveChatRadarMount,
                    LocalFaroV5BookmarkChatActions provides (productBookmarkActions ?: bookmarkChatActions),
                    LocalFaroV5ProductBookmarkSourceRequest provides productBookmarkRequest.value,
                    LocalFaroV5SyntheticReceiptMount provides receiptMount,
                    LocalProductExpenseChatStart provides expenseChatStartMount,
                    LocalProductMatterHomeQuery provides productMatterHomeQuery,
                    LocalProductMatterNavigation provides openSelectedMatter,
                ) {
                FaroV5AdaptiveShell(
                    backStack = backStack,
                    s4NavigationMode = s4NavigationMode,
                    destinationContent = { destination ->
                        if (destination == FaroV5ShellDestination.COCINA && LocalFaroV5ProductVisual.current) {
                            FaroV5KitchenProductSurface(preview = productKitchenPreview, readPort = productKitchenReadPort,
                                reviewPort = productKitchenReviewPort, onOpenSmartCompraSupply = openSupply)
                        // NavEntry wraps legacy destinations in FaroV5Theme, resetting the visual local.
                        // Gate by the actual ProductFirst host and contextual navigation, not that nested local.
                        } else if (destination == FaroV5ShellDestination.SMART_COMPRA && s4NavigationMode &&
                            activity.packageName == "ar.com.faro.alpha.productfirstdev" &&
                            currentDestination == FaroV5ShellDestination.SMART_COMPRA &&
                            productSmartCompraSupplyPort != null && selectedSupply.value != null) {
                            FaroV5PresentationTheme(productVisual = true) {
                                FaroV5SmartCompraSupplySurface(productSmartCompraSupplyPort)
                            }
                        } else if (destination == FaroV5ShellDestination.SMART_COMPRA && productVisual &&
                            currentDestination == FaroV5ShellDestination.SMART_COMPRA &&
                            selectedSupply.value == null && stockReadState == null && syntheticKitchenViewFactory == null) {
                            FaroV5PresentationTheme(productVisual = true) {
                                FaroV5SmartCompraProductSurface(productSmartCompraPreview, productSmartCompraReadPort, productSmartCompraWritePort)
                            }
                        } else if (destination == FaroV5ShellDestination.SMART_COMPRA && stockReadState != null) {
                            if (kitchenReadState == null) {
                                FaroV5StockReadSurface(stockReadState.collectAsState().value)
                            } else {
                                val tab = remember { mutableIntStateOf(0) }
                                Column(Modifier.fillMaxSize()) {
                                    Row {
                                        TextButton(onClick = { tab.intValue = 0 }) { Text("Ver Stock") }
                                        TextButton(onClick = { onOpenKitchen?.invoke(); tab.intValue = 1 }) { Text("Ver Cocina") }
                                    }
                                    if (tab.intValue == 0) {
                                        FaroV5StockReadSurface(stockReadState.collectAsState().value, Modifier.weight(1f))
                                    } else {
                                        FaroV5KitchenSurface(
                                            kitchenReadState.collectAsState().value, Modifier.weight(1f),
                                            kitchenOperatorState?.collectAsState()?.value, kitchenActions,
                                            kitchenPreparationState?.collectAsState()?.value, kitchenPreparationActions,
                                        )
                                    }
                                }
                            }
                        } else if (destination == FaroV5ShellDestination.SMART_COMPRA && syntheticKitchenViewFactory != null) {
                            if (backStack.toList().lastOrNull() == FaroV5ShellDestination.SMART_COMPRA) {
                                AndroidView(factory = {
                                    syntheticKitchenViewFactory {
                                        backStack.toList().lastOrNull() == FaroV5ShellDestination.SMART_COMPRA
                                    }
                                }, modifier = Modifier.fillMaxSize())
                            }
                        } else if (destination == FaroV5ShellDestination.GUARDADOS && productBookmarksViewFactory != null) {
                            if (backStack.toList().lastOrNull() == FaroV5ShellDestination.GUARDADOS) {
                                AndroidView(factory = {
                                    productBookmarksViewFactory(
                                        { backStack.toList().lastOrNull() == FaroV5ShellDestination.GUARDADOS },
                                        { target, current ->
                                            if (backStack.toList().lastOrNull() == FaroV5ShellDestination.GUARDADOS &&
                                                activity.hasWindowFocus() && current()) {
                                                productBookmarkRequest.value = FaroV5ProductBookmarkSourceRequest(target, current)
                                            }
                                        },
                                    )
                                }, modifier = Modifier.fillMaxSize())
                            }
                        } else if (destination == FaroV5ShellDestination.FINANZAS && syntheticFinanceViewFactory != null) {
                            if (backStack.toList().lastOrNull() == FaroV5ShellDestination.FINANZAS) {
                                AndroidView(factory = {
                                    syntheticFinanceViewFactory {
                                        backStack.toList().lastOrNull() == FaroV5ShellDestination.FINANZAS
                                    }
                                }, modifier = Modifier.fillMaxSize())
                            }
                        } else if (destination == FaroV5ShellDestination.OBJETIVOS && objectivesViewFactory != null) {
                            AndroidView(
                                factory = {
                                    objectivesViewFactory {
                                        backStack.clear()
                                        backStack.add(FaroV5ShellDestination.CHAT)
                                        objectivesReviewRefresh.intValue++
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (destination == FaroV5ShellDestination.OBJETIVOS && syntheticObjectiveViewFactory != null) {
                            if (backStack.toList().lastOrNull() == FaroV5ShellDestination.OBJETIVOS) {
                                AndroidView(factory = {
                                    syntheticObjectiveViewFactory {
                                        backStack.toList().lastOrNull() == FaroV5ShellDestination.OBJETIVOS
                                    }
                                }, modifier = Modifier.fillMaxSize())
                            }
                        } else if (destination == FaroV5ShellDestination.OBJETIVOS && productVisual &&
                            currentDestination == FaroV5ShellDestination.OBJETIVOS) {
                            FaroV5PresentationTheme(productVisual = true) {
                                FaroV5ObjectiveProductSurface(productObjectivePreview, productObjectiveReadPort, productObjectiveCreatePort,
                                    onConsultInChat = if (productObjectiveChatRadarFactory != null) ({
                                        backStack.clear()
                                        backStack.add(FaroV5ShellDestination.CHAT)
                                    }) else null)
                            }
                        } else if (destination == FaroV5ShellDestination.ASUNTOS && selectedMatter.value != null) {
                            val mount = selectedMatter.value
                            if (mount != null && backStack.toList().lastOrNull() == FaroV5ShellDestination.ASUNTOS) {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FaroV5Spacing.large)) {
                                    Text("Asunto demo seleccionado · sólo lectura")
                                    FaroV5RadarPanel(inChat = false, exactMatter = mount)
                                }
                            }
                        } else if (destination == FaroV5ShellDestination.ASUNTOS && exactMatterRadar != null) {
                            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FaroV5Spacing.large)) {
                                Text("Asunto demo seleccionado · sólo lectura")
                                FaroV5RadarPanel(inChat = false, exactMatter = exactMatterRadar)
                                if (syntheticMatterReviewViewFactory != null &&
                                    backStack.toList().lastOrNull() == FaroV5ShellDestination.ASUNTOS) {
                                    AndroidView(factory = {
                                        syntheticMatterReviewViewFactory {
                                            backStack.toList().lastOrNull() == FaroV5ShellDestination.ASUNTOS
                                        }
                                    }, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        } else if (destination == FaroV5ShellDestination.ASUNTOS && mattersViewFactory != null) {
                            AndroidView(
                                factory = {
                                    mattersViewFactory {
                                        backStack.clear()
                                        backStack.add(FaroV5ShellDestination.CHAT)
                                        objectivesReviewRefresh.intValue++
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (destination == FaroV5ShellDestination.ASUNTOS && productVisual &&
                            currentDestination == FaroV5ShellDestination.ASUNTOS && selectedMatter.value == null &&
                            exactMatterRadar == null && mattersViewFactory == null) {
                            FaroV5PresentationTheme(productVisual = true) {
                                FaroV5MatterProductSurface(productMatterPreview, productMatterReadPort, productMatterCreatePort)
                            }
                        } else {
                            FaroV5UnavailableDestination(destination)
                        }
                    },
                    workspaceReadPort = workspaceReadPort,
                    timelineReadPort = timelineReadPort,
                    composerPort = composerPort,
                    reviewPort = currentReviewPort,
                    selectionPort = selectionPort,
                    applyRequestPort = applyRequestPort,
                    assistantTurnPort = assistantTurnPort,
                    assistantRequestMode = assistantRequestMode,
                    reviewDisclosureMode = reviewDisclosureMode,
                    onOpenAiSettings = onOpenAiSettings?.let { launcher -> { launcher.run() } },
                    attachmentIngress = attachmentIngress,
                    homeReadPort = homeReadPort,
                    searchReadPort = searchReadPort,
                    avisosReadPort = avisosReadPort,
                    agendaReadPort = if (s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev") agendaReadPort else null,
                    activityReadPort = if (s4NavigationMode && activity.packageName == "ar.com.faro.alpha.productfirstdev")
                        productActivityReadPort ?: activityReadPort else activityReadPort,
                    bookmarkSourceTarget = bookmarkSourceTarget,
                )
                }
            }
            }
        }
    }
}
