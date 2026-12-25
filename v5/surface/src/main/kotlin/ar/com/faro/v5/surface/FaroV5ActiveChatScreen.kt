package ar.com.faro.v5.surface

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ar.com.faro.v5.kernel.contracts.ConversationReviewPort
import ar.com.faro.v5.kernel.contracts.ConversationApplyRequestPort
import ar.com.faro.v5.kernel.contracts.ConversationApplyHostOutcome
import ar.com.faro.v5.kernel.contracts.ConversationReviewDecision
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewIntent
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationAssistantTurnDispatchPort
import ar.com.faro.v5.kernel.contracts.ConversationAssistantTurnOutcomePort
import ar.com.faro.v5.kernel.contracts.ConversationAssistantTurnCompletion
import ar.com.faro.v5.kernel.contracts.ConversationAcceptedUserTurn
import ar.com.faro.v5.kernel.contracts.ConversationComposerPort
import ar.com.faro.v5.kernel.contracts.ConversationDraftEditorState
import ar.com.faro.v5.kernel.contracts.ConversationDraftPolicy
import ar.com.faro.v5.kernel.contracts.ConversationAttachmentDraftConsentPolicy
import ar.com.faro.v5.kernel.contracts.DraftConsent
import ar.com.faro.v5.kernel.contracts.AttachmentDraftDecision
import ar.com.faro.v5.kernel.contracts.ConversationDraftSendRequest
import ar.com.faro.v5.kernel.contracts.ConversationDraftWriteResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationMessageId
import ar.com.faro.v5.kernel.contracts.ConversationTimelineReadPort
import ar.com.faro.v5.kernel.contracts.ConversationTimelineWriteResult
import ar.com.faro.v5.kernel.contracts.ConversationTurnId
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FaroV5ReviewDisclosureMode { LEGACY_EXPANDED, EXPLICIT_OPEN }

enum class FaroV5AssistantRequestMode { AUTOMATIC_ON_SEND, EXPLICIT_CONSULT }

/**
 * Each conversation/generation-bound port set owns a distinct Compose lifetime.
 * A previous screen's IO callbacks must not update the new conversation editor,
 * review state or timeline after the user switches conversations or authority.
 * Disposal cancels rememberCoroutineScope and LaunchedEffect work together.
 * Canonical Workspace and generation gates still own all durable mutations.
 */
@Composable
fun FaroV5ActiveChatScreen(
    activeConversationId: ConversationId?,
    timelineReadPort: ConversationTimelineReadPort,
    composerPort: ConversationComposerPort?,
    reviewPort: ConversationReviewPort? = null,
    applyRequestPort: ConversationApplyRequestPort? = null,
    assistantTurnPort: ConversationAssistantTurnDispatchPort? = null,
    attachmentIngress: (suspend (ConversationId, String, List<Uri>) -> FaroV5AttachmentIngressResult)? = null,
    focusMessageId: ConversationMessageId? = null,
    bookmarkChatActions: FaroV5BookmarkChatActions? = null,
    assistantRequestMode: FaroV5AssistantRequestMode = FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND,
    reviewDisclosureMode: FaroV5ReviewDisclosureMode = FaroV5ReviewDisclosureMode.LEGACY_EXPANDED,
    explicitLocalDraftSave: Boolean = false,
) {
    key(activeConversationId, timelineReadPort, composerPort, reviewPort, applyRequestPort, assistantTurnPort, attachmentIngress, assistantRequestMode, reviewDisclosureMode, explicitLocalDraftSave) {
        FaroV5ActiveChatScreenSession(
            activeConversationId = activeConversationId,
            timelineReadPort = timelineReadPort,
            composerPort = composerPort,
            reviewPort = reviewPort,
            applyRequestPort = applyRequestPort,
            assistantTurnPort = assistantTurnPort,
            assistantRequestMode = assistantRequestMode,
            reviewDisclosureMode = reviewDisclosureMode,
            explicitLocalDraftSave = explicitLocalDraftSave,
            attachmentIngress = attachmentIngress,
            focusMessageId = focusMessageId,
            bookmarkChatActions = bookmarkChatActions,
        )
    }
}

/**
 * Real Chat → authoritative Workspace path. Composer never holds a second
 * authority, and the user message appears only after the owner acknowledges
 * the atomic send. No synthetic FARO reply, model call or Apply side effect.
 */
@Composable
private fun FaroV5ActiveChatScreenSession(
    activeConversationId: ConversationId?,
    timelineReadPort: ConversationTimelineReadPort,
    composerPort: ConversationComposerPort?,
    reviewPort: ConversationReviewPort? = null,
    applyRequestPort: ConversationApplyRequestPort? = null,
    assistantTurnPort: ConversationAssistantTurnDispatchPort? = null,
    attachmentIngress: (suspend (ConversationId, String, List<Uri>) -> FaroV5AttachmentIngressResult)? = null,
    focusMessageId: ConversationMessageId? = null,
    bookmarkChatActions: FaroV5BookmarkChatActions? = null,
    assistantRequestMode: FaroV5AssistantRequestMode = FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND,
    reviewDisclosureMode: FaroV5ReviewDisclosureMode = FaroV5ReviewDisclosureMode.LEGACY_EXPANDED,
    explicitLocalDraftSave: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var editor by remember(activeConversationId, composerPort) {
        mutableStateOf<ConversationDraftEditorState?>(null)
    }
    var loading by remember(activeConversationId, composerPort) { mutableStateOf(composerPort != null) }
    var busy by remember(activeConversationId, composerPort) { mutableStateOf(false) }
    var uncertain by remember(activeConversationId, composerPort) { mutableStateOf(false) }
    var message by remember(activeConversationId, composerPort) { mutableStateOf<String?>(null) }
    var timelineVersion by remember(activeConversationId, composerPort) { mutableStateOf(0L) }
    var reviewVersion by remember(activeConversationId, reviewPort) { mutableStateOf(0L) }
    // Serialize Review commands; a double tap cannot mint a second idempotency key.
    var reviewBusy by remember(activeConversationId, reviewPort) { mutableStateOf(false) }
    var applyBusy by remember(activeConversationId, applyRequestPort) { mutableStateOf(false) }
    var attachmentBusy by remember(activeConversationId, attachmentIngress) { mutableStateOf(false) }
    var pendingTextAttachment by remember(activeConversationId, attachmentIngress) {
        mutableStateOf<FaroV5AttachmentIngressResult.TextPendingApproval?>(null)
    }
    var applyUncertain by remember(activeConversationId, applyRequestPort) { mutableStateOf(false) }
    var canonicalReviews by remember(activeConversationId, reviewPort) {
        mutableStateOf<List<ConversationPlanReviewSnapshot>>(emptyList())
    }

    // Visual disclosure is ephemeral, bound to the entire canonical context.
    // It never replaces the owner's generation/fingerprint/revision CAS.
    var openedReview by remember { mutableStateOf<ar.com.faro.v5.kernel.contracts.ConversationPlanReviewContext?>(null) }
    val reviewEpoch = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val explicitReview = reviewDisclosureMode == FaroV5ReviewDisclosureMode.EXPLICIT_OPEN

    // Fresh receipts only; never reconstruct a pending request after recreation.
    var pendingConsult by remember { mutableStateOf<ar.com.faro.v5.kernel.contracts.ConversationTimelineSnapshot?>(null) }
    var consultEpoch by remember { mutableStateOf(0L) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
                openedReview = null
                reviewEpoch.incrementAndGet()
                pendingConsult = null
                consultEpoch++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    suspend fun dispatchAccepted(accepted: ConversationAcceptedUserTurn) {
        val port = assistantTurnPort ?: return
        val requestEpoch = consultEpoch
        val queued = try {
            withContext(Dispatchers.IO) {
                val typed = port as?
                    ConversationAssistantTurnOutcomePort
                if (typed != null) {
                    typed.dispatchAcceptedTurnWithOutcome(accepted) { result ->
                        // A disposed chat scope cannot publish
                        // stale UI state or start a model retry.
                        scope.launch {
                            if (assistantRequestMode == FaroV5AssistantRequestMode.EXPLICIT_CONSULT && requestEpoch != consultEpoch) return@launch
                            timelineVersion++
                            // A new durable turn may invalidate review context/authority.
                            // Refresh canonical Workspace reviews before any human Apply.
                            reviewVersion++
                            message = when (result) {
                                ConversationAssistantTurnCompletion.OFFLINE ->
                                    "Sin conexión. Tu mensaje quedó guardado, pero FARO no pudo responder."
                                ConversationAssistantTurnCompletion.FAILED ->
                                    "FARO no pudo generar una respuesta. Revisá el chat."
                                ConversationAssistantTurnCompletion.NOT_AUTHORIZED ->
                                    "No se autorizó enviar este mensaje a la IA."
                                ConversationAssistantTurnCompletion.INVALID_TURN ->
                                    "La conversación cambió. Revisá el chat."
                                ConversationAssistantTurnCompletion.STALE,
                                ConversationAssistantTurnCompletion.RECOVERY_REQUIRED ->
                                    "No se pudo verificar la respuesta. Reabrí el chat antes de reintentar."
                                else -> message
                            }
                        }
                    }
                } else {
                    port.dispatchAcceptedTurn(accepted) {
                        scope.launch {
                            if (assistantRequestMode == FaroV5AssistantRequestMode.EXPLICIT_CONSULT && requestEpoch != consultEpoch) return@launch
                            timelineVersion++
                            reviewVersion++
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { false }
        if (!queued && (assistantRequestMode == FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND || requestEpoch == consultEpoch)) {
            message = "Mensaje enviado. La respuesta de FARO no pudo iniciarse."
        }
    }

    LaunchedEffect(activeConversationId, reviewPort, reviewVersion) {
        if (activeConversationId == null || reviewPort == null) {
            canonicalReviews = emptyList()
        } else {
            try {
                canonicalReviews = withContext(Dispatchers.IO) {
                    reviewPort.reviews(activeConversationId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                canonicalReviews = emptyList()
                message = "No se pudo recuperar la revisión del plan."
            }
        }
    }

    LaunchedEffect(activeConversationId, composerPort) {
        if (activeConversationId != null && composerPort != null) {
            try {
                val snapshot = withContext(Dispatchers.IO) { composerPort.read(activeConversationId) }
                editor = snapshot?.let(::ConversationDraftEditorState)
                message = if (snapshot == null) "La conversación ya no está disponible." else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "No se pudo recuperar el borrador desde Workspace."
            } finally {
                loading = false
            }
        } else {
            loading = false
        }
    }

    // Scaffold already applies navigation-bar padding to this destination.
    // Consume that inset before adding the remaining real keyboard inset.
    val productVisual = LocalFaroV5ProductVisual.current
    BoxWithConstraints(Modifier.fillMaxSize()
        .consumeWindowInsets(WindowInsets.navigationBars).imePadding()) {
    // Bound the two independently scrollable regions by the actual remaining
    // viewport, including IME inset. Keep canonical Review/status in the same
    // action region as the composer, instead of hiding them behind an editor dialog.
    val controlsCap = if (maxHeight < 360.dp) maxHeight * 0.90f else maxHeight * 0.78f
    val editorCap = (maxHeight * 0.46f).coerceIn(56.dp, 320.dp)
    Column(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
            FaroV5ActiveChatTimeline(
                activeConversationId = activeConversationId,
                timelineReadPort = timelineReadPort,
                refreshRevision = timelineVersion,
                focusMessageId = focusMessageId,
                bookmarkChatActions = bookmarkChatActions,
            )
        }
        val controls: @Composable () -> Unit = {
        if (activeConversationId != null) androidx.compose.runtime.key(activeConversationId) {
            // ProductFirst mounts only the selected Chat's separate W03 contextual port.
            // Preserve existing receipts, expense entry, canonical Review and uncertainty.
            if (!LocalFaroV5ProductVisual.current) {
                FaroV5RadarPanel(inChat = true)
            } else {
                FaroV5ProductMatterChatRadar(activeConversationId)
                FaroV5ProductObjectiveChatRadar(activeConversationId)
            }
            FaroV5DevRecipeReceiptPeek(FaroV5ShellDestination.CHAT, activeConversationId)
            FaroV5ProductExpenseChatStart(activeConversationId)
        }
        if (activeConversationId != null && reviewPort != null) {
            canonicalReviews.forEach { review ->
                val disclosed = !explicitReview || openedReview == review.context()
                FaroV5PlanReview(
                    review = review,
                    reviewExpanded = disclosed,
                    onOpenReview = if (!explicitReview) null else ({
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            openedReview = review.context()
                        }
                    }),
                    onConfirm = if (!disclosed) null else { context ->
                        if (!reviewBusy && !applyBusy && !applyUncertain &&
                            (!explicitReview || (openedReview == context &&
                                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)))) {
                            val admittedEpoch = reviewEpoch.get()
                            reviewBusy = true
                            scope.launch {
                                try {
                                    val decided = withContext(Dispatchers.IO) {
                                        check(!explicitReview || reviewEpoch.get() == admittedEpoch) { "Review session paused" }
                                        reviewPort.decide(
                                            ConversationPlanReviewIntent.Approve(context),
                                            IdempotencyKey(UUID.randomUUID().toString()),
                                        )
                                    }
                                    if (explicitReview && reviewEpoch.get() != admittedEpoch) return@launch
                                    openedReview = null
                                    if (decided is ConversationReviewDecision.Saved) {
                                        message = "Propuesta confirmada. Todavía no se aplicaron cambios."
                                    } else message = "La propuesta cambió. Volvé a revisarla."
                                    reviewVersion++
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = "No se pudo confirmar la propuesta."
                                    reviewVersion++
                                } finally {
                                    reviewBusy = false
                                }
                            }
                        }
                    },
                    onDiscard = if (!disclosed) null else { context ->
                        if (!reviewBusy && !applyBusy && !applyUncertain &&
                            (!explicitReview || (openedReview == context &&
                                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)))) {
                            val admittedEpoch = reviewEpoch.get()
                            reviewBusy = true
                            scope.launch {
                                try {
                                    val decided = withContext(Dispatchers.IO) {
                                        check(!explicitReview || reviewEpoch.get() == admittedEpoch) { "Review session paused" }
                                        reviewPort.decide(
                                            ConversationPlanReviewIntent.Discard(context),
                                            IdempotencyKey(UUID.randomUUID().toString()),
                                        )
                                    }
                                    if (explicitReview && reviewEpoch.get() != admittedEpoch) return@launch
                                    openedReview = null
                                    if (decided is ConversationReviewDecision.Saved) {
                                        message = "Propuesta descartada."
                                    } else message = "La propuesta cambió. Volvé a revisarla."
                                    reviewVersion++
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = "No se pudo descartar la propuesta."
                                    reviewVersion++
                                } finally {
                                    reviewBusy = false
                                }
                            }
                        }
                    },
                    // Only a certified V2 host can expose this port. Never trust UI as authority.
                    onRequestApply = applyRequestPort?.takeIf { disclosed && !reviewBusy && !applyBusy && !applyUncertain }?.let { requestPort ->
                        { context ->
                            if (!reviewBusy && !applyBusy && !applyUncertain) {
                                applyBusy = true
                                scope.launch {
                                    try {
                                        when (withContext(Dispatchers.IO) { requestPort.request(context) }) {
                                            is ConversationApplyHostOutcome.Committed -> {
                                                message = "Cambios aplicados y registrados."
                                                reviewVersion++
                                                timelineVersion++
                                            }
                                            is ConversationApplyHostOutcome.Denied -> {
                                                message = "No se aplicaron cambios. Volvé a revisar la propuesta."
                                                reviewVersion++
                                            }
                                            ConversationApplyHostOutcome.RecoveryRequired -> {
                                                applyUncertain = true
                                                message = "Resultado pendiente de verificar. Reabrí FARO antes de reintentar."
                                                reviewVersion++
                                            }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        applyUncertain = true
                                        message = "No se pudo verificar la aplicación. Reabrí FARO antes de reintentar."
                                        reviewVersion++
                                    } finally {
                                        applyBusy = false
                                    }
                                }
                            }
                            Unit
                        }
                    },
                )
            }
        }
        if (assistantRequestMode == FaroV5AssistantRequestMode.EXPLICIT_CONSULT &&
            assistantTurnPort != null && pendingConsult != null) {
            TextButton(enabled = !busy && !uncertain, onClick = {
                val source = pendingConsult
                // Consume before launching IO: a double tap cannot enqueue twice.
                pendingConsult = null
                val requestEpoch = consultEpoch
                if (source != null && !busy && !uncertain &&
                    lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    scope.launch {
                        try {
                            val latest = withContext(Dispatchers.IO) {
                                timelineReadPort.readTimeline(source.conversationId)
                            }
                            val user = latest?.messages?.lastOrNull {
                                it.role == ar.com.faro.v5.kernel.contracts.ConversationMessageRole.USER
                            }
                            if (requestEpoch == consultEpoch && latest != null && latest == source &&
                                source.conversationId == activeConversationId && user != null &&
                                user.state == ar.com.faro.v5.kernel.contracts.ConversationMessageState.ACCEPTED &&
                                latest.messages.none { it.turnId == user.turnId &&
                                    it.role == ar.com.faro.v5.kernel.contracts.ConversationMessageRole.FARO } &&
                                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                dispatchAccepted(ConversationAcceptedUserTurn(
                                    user.conversationId, user.id, user.turnId, user.createdAtEpochMillis,
                                ))
                            } else if (requestEpoch == consultEpoch) {
                                message = "La conversación cambió. Revisá el chat."
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            if (requestEpoch == consultEpoch)
                                message = "No se pudo verificar la consulta. Reabrí el chat antes de reintentar."
                        }
                    }
                }
            }) { Text("Consultar FARO") }
        }
        if (activeConversationId != null && composerPort != null) {
            if (loading) {
                Text("Recuperando borrador…", modifier = Modifier.padding(FaroV5Spacing.small))
            }
            val currentEditor = editor
            if (currentEditor != null) {
                FaroV5TextComposer(
                    editor = currentEditor,
                    onTextChanged = { text ->
                        if (!busy && !uncertain && !attachmentBusy && pendingTextAttachment == null) {
                            editor = editor?.let { ConversationDraftPolicy.edit(it, text) }
                            if (message == "Borrador guardado en este dispositivo.") message = null
                        }
                    },
                    onSend = null,
                    onSaveDraft = if (!explicitLocalDraftSave) null else saveDraft@{ submitted ->
                        if (busy || uncertain || attachmentBusy || pendingTextAttachment != null ||
                            !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) ||
                            activeConversationId != submitted.persisted.conversationId ||
                            editor != submitted || submitted.text.isBlank()) return@saveDraft
                        val request = ConversationDraftPolicy.saveRequest(
                            submitted, IdempotencyKey(UUID.randomUUID().toString()),
                        ) ?: return@saveDraft
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                when (val result = withContext(Dispatchers.IO) { composerPort.save(request) }) {
                                    is ConversationDraftWriteResult.Saved -> {
                                        val acknowledged = ConversationDraftPolicy.acknowledge(submitted, request, result.snapshot)
                                        editor = acknowledged
                                        message = if (!acknowledged.conflict && !acknowledged.hasUnsavedChanges) {
                                            "Borrador guardado en este dispositivo."
                                        } else {
                                            uncertain = true
                                            "No se pudo verificar el borrador. Reabrí el chat antes de reintentar."
                                        }
                                    }
                                    is ConversationDraftWriteResult.Stale -> {
                                        editor = ConversationDraftPolicy.reconcile(submitted, result.current).copy(conflict = true)
                                        message = "El borrador cambió. Revisalo antes de guardar."
                                    }
                                    ConversationDraftWriteResult.CapacityExceeded ->
                                        message = "No hay espacio para guardar este borrador."
                                    ConversationDraftWriteResult.IdentityConflict -> {
                                        uncertain = true
                                        message = "No se pudo verificar el borrador. Reabrí el chat antes de reintentar."
                                    }
                                    else -> message = "No se guardó el borrador."
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                uncertain = true
                                message = "No se pudo verificar el borrador. Reabrí el chat antes de reintentar."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    onSubmitEditor = { submitted ->
                        if (!busy && !uncertain && !attachmentBusy && pendingTextAttachment == null &&
                            activeConversationId == submitted.persisted.conversationId) {
                            pendingConsult = null
                            val sendEpoch = consultEpoch
                            scope.launch {
                                busy = true
                                message = null
                                try {
                                    // Recheck canonical revision before saving. An outdated
                                    // editor is never silently rebased after a restore.
                                    val latest = withContext(Dispatchers.IO) {
                                        composerPort.read(activeConversationId)
                                    } ?: error("Workspace conversation is no longer available")
                                    if (latest != submitted.persisted) {
                                        editor = ConversationDraftPolicy.reconcile(submitted, latest)
                                        message = "El borrador cambió. Revisalo antes de enviar."
                                    } else {
                                        val save = ConversationDraftPolicy.saveRequest(
                                            submitted, IdempotencyKey(UUID.randomUUID().toString()),
                                        )
                                        val acknowledged = if (save == null) submitted.persisted else
                                            when (val result = withContext(Dispatchers.IO) { composerPort.save(save) }) {
                                                is ConversationDraftWriteResult.Saved -> result.snapshot
                                                is ConversationDraftWriteResult.Stale -> {
                                                    editor = ConversationDraftPolicy.reconcile(submitted, result.current)
                                                    message = "El borrador cambió. Revisalo antes de enviar."
                                                    null
                                                }
                                                else -> {
                                                    message = "Workspace rechazó guardar el borrador."
                                                    null
                                                }
                                            }
                                        if (acknowledged != null) {
                                            val committed = ConversationDraftPolicy.sendCandidate(
                                                ConversationDraftEditorState(acknowledged)
                                            )
                                            if (committed != null) {
                                                val request = ConversationDraftSendRequest(
                                                    candidate = committed,
                                                    messageId = ConversationMessageId(UUID.randomUUID().toString()),
                                                    turnId = ConversationTurnId(UUID.randomUUID().toString()),
                                                    createdAtEpochMillis = System.currentTimeMillis(),
                                                    idempotencyKey = IdempotencyKey(UUID.randomUUID().toString()),
                                                )
                                                when (val sendResult = withContext(Dispatchers.IO) { composerPort.sendDraft(request) }) {
                                                    is ConversationTimelineWriteResult.Saved -> {
                                                        // The host may start reasoning only after Workspace
                                                        // confirms the user turn. Never replay a sent receipt.
                                                        if (!sendResult.replayed && assistantTurnPort != null) {
                                                            val accepted = ConversationAcceptedUserTurn(
                                                                activeConversationId,
                                                                request.messageId,
                                                                request.turnId,
                                                                request.createdAtEpochMillis,
                                                            )
                                                            if (assistantRequestMode == FaroV5AssistantRequestMode.AUTOMATIC_ON_SEND) {
                                                                dispatchAccepted(accepted)
                                                            } else if (sendEpoch == consultEpoch && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                                                                // Saved snapshot came from the canonical owner, not the draft.
                                                                pendingConsult = sendResult.snapshot
                                                            }
                                                        }
                                                        val cleared = withContext(Dispatchers.IO) {
                                                            composerPort.read(activeConversationId)
                                                        }
                                                        editor = cleared?.let(::ConversationDraftEditorState)
                                                        timelineVersion++
                                                        // Sending a user turn changes Workspace revision.
                                                        // Re-read reviews instead of approving a stale context.
                                                        reviewVersion++
                                                    }
                                                    is ConversationTimelineWriteResult.Stale -> {
                                                        message = "El borrador quedó desactualizado. Revisalo."
                                                        editor = editor?.copy(conflict = true)
                                                    }
                                                    else -> {
                                                        message = "No se pudo confirmar el envío; revisá el chat."
                                                        uncertain = true
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    // The owner may have committed before callback failed.
                                    // Fail closed; do not issue another user message blindly.
                                    message = "No se pudo verificar el envío. Reabrí el chat antes de reintentar."
                                    uncertain = true
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    onReviewConflict = {
                        val pending = editor
                        if (pending != null && !busy) scope.launch {
                            try {
                                val remote = withContext(Dispatchers.IO) {
                                    composerPort.read(pending.persisted.conversationId)
                                } ?: return@launch
                                editor = ConversationDraftPolicy.resolveAfterReview(
                                    pending, remote, keepLocalText = true,
                                )
                                message = null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                message = "No se pudo revisar el borrador."
                            }
                        }
                    },
                    saving = busy || uncertain || attachmentBusy || pendingTextAttachment != null,
                    expandedMaxHeight = editorCap,
                )
            }
            if (attachmentIngress != null) {
                FaroV5AttachmentPicker(
                    conversationId = activeConversationId,
                    newPickerRequestId = { UUID.randomUUID().toString() },
                    onPicked = { pickedConversation, pickerRequest, uris ->
                        if (!busy && !uncertain && !attachmentBusy && pendingTextAttachment == null &&
                            pickedConversation == activeConversationId) {
                            attachmentBusy = true
                            scope.launch {
                                try {
                                    when (val result = attachmentIngress(
                                        pickedConversation, pickerRequest, uris,
                                    )) {
                                        is FaroV5AttachmentIngressResult.LocalPreview ->
                                            message = result.message
                                        is FaroV5AttachmentIngressResult.TextPendingApproval -> {
                                            pendingTextAttachment = result
                                            message = null
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    message = "No se pudieron verificar los adjuntos. No se envió contenido."
                                } finally {
                                    attachmentBusy = false
                                }
                            }
                        } else {
                            message = "El chat cambió. Volvé a seleccionar los archivos."
                        }
                    },
                    onError = { message = it },
                    enabled = !busy && !uncertain && !attachmentBusy && pendingTextAttachment == null,
                )
            }
            val pending = pendingTextAttachment
            if (pending != null) {
                val item = pending.ingress.items.singleOrNull()
                AlertDialog(
                    onDismissRequest = { pendingTextAttachment = null },
                    title = { Text("Confirmar texto para el mensaje") },
                    text = {
                        Text(
                            "Archivo: ${item?.displayName ?: "desconocido"} " +
                                "(${item?.sizeBytes ?: 0} bytes). SHA-256: " +
                                "${item?.sha256Hex?.take(12) ?: "?"}…\n" +
                                "Contenido (inicio): ${pending.text.take(180)}\n\n" +
                                "Si confirmás, el contenido íntegro se incorpora al " +
                                "borrador de esta conversación. Solo se enviará a Groq " +
                                "si después pulsás Enviar, y si la política de egreso " +
                                "lo permite. Cancelar descarta este texto."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !busy && !uncertain && !attachmentBusy,
                            onClick = {
                                if (attachmentBusy) return@TextButton
                                attachmentBusy = true
                                scope.launch {
                                    try {
                                        val current = editor
                                        val selected = pending.ingress.items.singleOrNull()
                                        // Revalidate the exact UTF-8 payload after
                                        // confirmation; no URI or raw file bytes survive
                                        // the picker callback.
                                        val payloadBytes = pending.text.toByteArray(Charsets.UTF_8)
                                        val contentMatches = try {
                                            val digestBytes = MessageDigest.getInstance("SHA-256")
                                                .digest(payloadBytes)
                                            val hash = try {
                                                digestBytes.joinToString("") {
                                                    "%02x".format(it.toInt() and 0xff)
                                                }
                                            } finally { digestBytes.fill(0) }
                                            selected != null &&
                                                selected.sizeBytes == payloadBytes.size.toLong() &&
                                                selected.sha256Hex == hash
                                        } finally { payloadBytes.fill(0) }
                                        val approval = if (!contentMatches || selected == null)
                                            null else ConversationAttachmentDraftConsentPolicy.evaluate(
                                                ingress = pending.ingress,
                                                activeConversationId = activeConversationId
                                                    ?: pending.ingress.conversationId,
                                                activePickerRequestId = pending.ingress.pickerRequestId,
                                                consent = DraftConsent(
                                                    pending.ingress.conversationId,
                                                    pending.ingress.pickerRequestId,
                                                    selected.sha256Hex,
                                                    selected.sizeBytes,
                                                    explicitlyConfirmed = true,
                                                ),
                                            )
                                        val latest = if (activeConversationId != null &&
                                            composerPort != null
                                        ) withContext(Dispatchers.IO) {
                                            composerPort.read(activeConversationId)
                                        } else null
                                        if (approval !is AttachmentDraftDecision.ApprovedForDraftOnly ||
                                            current == null || latest != current.persisted ||
                                            current.conflict || editor != current
                                        ) {
                                            message = "La autorización o el borrador cambió. " +
                                                "Volvé a seleccionar el archivo."
                                        } else {
                                            val addition = "\n\n[Texto de archivo: " +
                                                selected!!.displayName + "; SHA-256: " +
                                                selected.sha256Hex + "]\n" +
                                                pending.text + "\n[/Fin del archivo]\n"
                                            val merged = current.text + addition
                                            if (merged.length > ConversationDraftPolicy.MAX_TEXT_CHARS) {
                                                message = "El texto supera el límite del borrador."
                                            } else {
                                                editor = ConversationDraftPolicy.edit(current, merged)
                                                message = "Texto agregado solo al borrador. " +
                                                    "Revisalo y pulsá Enviar para solicitar IA."
                                            }
                                        }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        message = "No se pudo verificar el texto. No se envió."
                                    } finally {
                                        pendingTextAttachment = null
                                        attachmentBusy = false
                                    }
                                }
                            },
                        ) { Text("Incorporar al borrador") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingTextAttachment = null }) {
                            Text("Cancelar")
                        }
                    },
                )
            }
            if (message != null) {
                Text(message!!, modifier = Modifier.padding(FaroV5Spacing.small))
            }
        }
        }
        if (productVisual) {
            Column(Modifier.fillMaxWidth().heightIn(max = controlsCap)
                .testTag("chat-d13-controls").verticalScroll(rememberScrollState())) {
                controls()
            }
        } else {
            // The legacy host retains its existing direct layout and controls.
            controls()
        }
    }
    }
}
