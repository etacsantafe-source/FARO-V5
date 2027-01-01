package ar.com.faro.v5.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Looper
import androidx.activity.ComponentActivity
import ar.com.faro.v5.control.voice.VoiceInputPort
import ar.com.faro.v5.control.voice.VoiceInputRequest
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.platform.android.voice.AndroidVoiceRecognitionIntentAdapter
import ar.com.faro.v5.surface.FaroV5AlphaChatPort
import ar.com.faro.v5.surface.FaroV5AlphaChatState
import ar.com.faro.v5.workspace.*
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One local Alpha editor, one canonical Workspace. No Send, model, Review/Apply or raw DB. */
internal class FaroV5PrivateAlphaChatController(
    private val activity: ComponentActivity,
    private val foreground: () -> Boolean,
    private val executor: ExecutorService,
    private val finance: FaroV5PrivateAlphaFinanceController,
    private val testComponents: (() -> FaroV5TrustedAssistantComponents?)?=null,
) : FaroV5AlphaChatPort, AutoCloseable {
    private val app = activity.applicationContext
    private val gate get() = FaroV5PrivateAlphaFinanceRoot.materialGate
    private val adapter = AndroidVoiceRecognitionIntentAdapter()
    private fun available() = runCatching { adapter.isOnDeviceAvailable(app) }.getOrDefault(false)
    private val mutable = MutableStateFlow(FaroV5AlphaChatState(voiceAvailable = available()))
    override val state = mutable.asStateFlow()
    private val epoch = AtomicLong()
    private val revokeOwner = AtomicReference<(() -> Unit)?>(null)
    private val pending = AtomicReference<BetaWorkspaceIntent?>(null)
    private val bridge=FaroV5PrivateAlphaFinanceChatBridge(finance)
    private var temp=FaroV5PrivateAlphaReasoningPort.Temporary()
    private var proposal: FaroV5PrivateAlphaFinanceChatBridge.Proposal?=null
    private var reviewTurn:String?=null
    private var persisted: ConversationDraftSnapshot? = null // Main thread only
    private var newTarget: ConversationId? = null
    private var recording: AndroidVoiceRecognitionIntentAdapter.OnDeviceSession? = null
    private var voiceEpoch = 0L
    private var closed = false
    // Only Main mutates these flags. A revoked save keeps the worker slot busy
    // until the original terminates; subsequent gestures cannot race it.
    private var saveActive = false
    private var saveNeedsCheck = false
    private val savePhase = AtomicReference("ROOT")
    private class SaveBlocked(val code: String) : IllegalStateException(code)
    private fun phase(code: String) { savePhase.set(code); trace("SAVE_PHASE_"+code) }
    private fun needsOriginalCheck(): Boolean = saveNeedsCheck || pending.get()!=null
    private fun showCheckRequired() {
        mutable.value=mutable.value.copy(status="Verificá el guardado original en Consultar chats guardados. [CHAT-SAVE-CHECK]")
    }
    private fun main() = check(Looper.myLooper() == Looper.getMainLooper())
    // Fixed phase codes only: no draft, identity, keys, amounts or exception messages.
    private fun trace(phase: String) { android.util.Log.i("FARO_G2_CHAT", phase) }
    private fun key(prefix: String) = IdempotencyKey(prefix + UUID.randomUUID())
    private fun live(token: Long) = check(epoch.get() == token) { "Alpha Chat revoked" }
    private fun canEdit() = !closed && foreground() && !mutable.value.busy && !mutable.value.recording
    internal fun refreshAvailable() {
        main()
        executor.execute {
            val allowed=runCatching {
                if(testComponents!=null) testComponents.invoke()!=null else {
                    val owner=FaroV5TrustedAssistantControlOwner.get(app)
                    val snapshot=kotlinx.coroutines.runBlocking { owner.read() }
                    owner.alphaFreeConfirmedAt(snapshot)!=null
                }
            }.getOrDefault(false)
            activity.runOnUiThread { if(!closed && foreground()) mutable.value=mutable.value.copy(sendAvailable=allowed) }
        }
    }
    private fun setText(text: String) {
        val bounded = text.take(12_000)
        mutable.value = mutable.value.copy(text=bounded, dirty=bounded != (persisted?.text ?: ""))
    }
    override fun edit(text: String) {
        main()
        // IME composition is an ephemeral UI edit, not a material authority grant.
        // Window focus can briefly transfer to the keyboard while this Activity remains RESUMED.
        // Keep the strict foreground check for save/open/refresh/voice and every material mutation.
        if (closed || activity.isFinishing || activity.isDestroyed ||
            !activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) ||
            mutable.value.busy || mutable.value.recording) {
            trace("DRAFT_EDIT_NOT_ADMITTED")
            return
        }
        setText(text)
        trace("DRAFT_EDIT_ACCEPTED")
    }

    fun revoke() {
        main()
        epoch.incrementAndGet()
        revokeOwner.get()?.invoke()
        cancelVoice()
        if(saveActive) saveNeedsCheck=true
        mutable.value = mutable.value.copy(busy=saveActive, saved=emptyList(), timeline=null, proposal=null, review=null, sendAvailable=false,
            status=if(saveActive || saveNeedsCheck) "Guardado interrumpido. Verificá el original. [CHAT-SAVE-INT]" else mutable.value.status)
        proposal=null
    }
    override fun close() { main(); revoke(); closed = true }
    private fun <R> authority(token: Long, loss: () -> Unit, enter: () -> Unit, close: () -> Unit, block: () -> R): R {
        check(revokeOwner.compareAndSet(null,loss))
        try { live(token); enter(); live(token); return block().also { live(token) } }
        finally { revokeOwner.compareAndSet(loss,null); close() }
    }
    private data class Cut(val revision: WorkspaceRevisionSnapshot, val selected: BetaWorkspaceSelectedReadback? = null)
    private fun read(platform: BetaGenesisAlphaFinancePlatform, token: Long, target: ConversationId? = null): Cut {
        val owner=BetaGenesisAlphaChatRead.open(platform,gate)
        return authority(token, owner::foregroundLost, owner::foregroundEntered, owner::close) {
            owner.confirm()
            trace("READ_WORKSPACE_START")
            val v=(owner.workspace() as? BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>)?.value
                ?: error("Workspace no disponible")
            trace("READ_WORKSPACE_DONE")
            val selected=target?.let {
                check(isAlphaChatId(it) && v.workspace.activeConversationId==it)
                // Same explicit user gesture and exact revision, but a fresh bounded grant
                // for the second authenticated cut; never reuse an expired read grant.
                owner.confirm()
                trace("READ_SELECTED_START")
                (owner.selected(it,v.revision) as? BetaGenesisReadResult.Available<BetaWorkspaceSelectedReadback>)?.value
                    ?: error("Conversación no disponible")
            }
            trace("READ_CUT_DONE")
            Cut(v,selected)
        }
    }
    private fun platform() = FaroV5PrivateAlphaFinanceRoot.financePlatform(app)
    private fun hasPendingFile(): Boolean =
        listOf("",".bak",".new").any { File(app.noBackupFilesDir, "faro-alpha-finance-pending-v1.bin"+it).exists() }
    private fun requireChatMutationAllowed(cut: Cut) {
        if(hasPendingFile() || cut.revision.workspace.conversations.any {
            it.id == ALPHA_FINANCE_WORKSPACE && it.hasPendingReview
        }) throw SaveBlocked("REVIEW")
    }
    private fun context(cut: Cut) = BetaWorkspaceContext(cut.revision.revision,cut.revision.workspace.activeConversationId)
    private fun list(cut: Cut) = cut.revision.workspace.conversations.filter { isAlphaChatId(it.id) && !it.archived }
        .sortedWith(compareByDescending<ConversationWorkspaceEntry> { it.lastActivityEpochMillis }.thenBy { it.id.value })
    private fun mutate(platform: BetaGenesisAlphaFinancePlatform, token: Long, cut: Cut, intent: BetaWorkspaceIntent) {
        requireChatMutationAllowed(cut)
        trace("MUTATION_OPEN_"+intent.javaClass.simpleName)
        check(pending.compareAndSet(null,intent))
        val owner=BetaGenesisAlphaChatWorkspace.open(platform,gate)
        val outcome=authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
            owner.confirm(intent)
            owner.execute(intent)
        }
        trace("MUTATION_RESULT_"+outcome.javaClass.simpleName)
        when(outcome) {
            is BetaWorkspaceMutationResult.Committed -> pending.compareAndSet(intent,null)
            BetaWorkspaceMutationResult.Denied, BetaWorkspaceMutationResult.Rejected -> {
                pending.compareAndSet(intent,null); error("No guardado")
            }
            else -> error("Resultado no verificado")
        }
    }
    // Every step still obtains the exact canonical mutation grant and checks
    // the reserved Review atomically in the Workspace owner. No cached grant.
    private fun executeMutation(platform: BetaGenesisAlphaFinancePlatform, token: Long, intent: BetaWorkspaceIntent): BetaWorkspaceReceipt {
        live(token)
        if(hasPendingFile()) throw SaveBlocked("REVIEW")
        trace("MUTATION_OPEN_"+intent.javaClass.simpleName)
        val owner=BetaGenesisAlphaChatWorkspace.open(platform,gate)
        val outcome=authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
            owner.confirm(intent)
            live(token)
            check(pending.compareAndSet(null,intent))
            owner.execute(intent).also { result ->
                if(result==BetaWorkspaceMutationResult.Denied || result==BetaWorkspaceMutationResult.Rejected)
                    pending.compareAndSet(intent,null)
            }
        }
        trace("MUTATION_RESULT_"+outcome.javaClass.simpleName)
        return when(outcome) {
            is BetaWorkspaceMutationResult.Committed -> {
                check(pending.compareAndSet(intent,null))
                outcome.receipt
            }
            BetaWorkspaceMutationResult.Denied, BetaWorkspaceMutationResult.Rejected -> {
                pending.compareAndSet(intent,null); throw SaveBlocked("DENIED")
            }
            else -> throw SaveBlocked("UNKNOWN")
        }
    }
    // Reconcile exact original only; never automatically issue a new mutation.
    private fun reconcile(platform: BetaGenesisAlphaFinancePlatform, token: Long) {
        val original=pending.get() ?: return
        val owner=BetaGenesisAlphaChatWorkspace.open(platform,gate)
        val result=authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
            owner.confirm(original,true)
            owner.execute(original,true)
        }
        check(result is BetaWorkspaceMutationResult.Committed) { "No se verificó el intento original" }
        pending.compareAndSet(original,null)
    }
    private fun ensureRoot(token: Long): Pair<BetaGenesisAlphaFinancePlatform,Cut> {
        live(token)
        if(hasPendingFile()) throw SaveBlocked("REVIEW")
        if (!FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(app)) FaroV5PrivateAlphaFinanceRoot.enroll(app)
        val platform=platform()
        var cut=read(platform,token)
        // Exact historical reserved creation first, even for a clean Chat-first installation.
        if(cut.revision.workspace.conversations.isEmpty()) {
            check(cut.revision.revision==0L && cut.revision.workspace.activeConversationId==null)
            val intent=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0,null),ALPHA_FINANCE_WORKSPACE,
                System.currentTimeMillis(),IdempotencyKey("alpha-finance-workspace-create-v1"))
            val owner=BetaGenesisAlphaFinanceWorkspace.open(platform,gate)
            authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
                owner.confirmCreate(intent)
                check(owner.create(intent) is BetaWorkspaceMutationResult.Committed)
            }
            cut=read(platform,token)
        }
        check(cut.revision.workspace.conversations.any{it.id==ALPHA_FINANCE_WORKSPACE && !it.archived})
        return platform to cut
    }
    private fun selected(platform: BetaGenesisAlphaFinancePlatform,token:Long,initial:Cut,id:ConversationId, reuseExactRead:Boolean=false): Cut {
        requireChatMutationAllowed(initial)
        check(isAlphaChatId(id) && initial.revision.workspace.conversations.any{it.id==id&&!it.archived})
        if(initial.revision.workspace.activeConversationId!=id) {
            mutate(platform,token,initial,BetaWorkspaceIntent.Select(context(initial),id,key("alpha-chat-select-")))
            return read(platform,token,id)
        }
        if(!reuseExactRead) return read(platform,token,id)
        // Exact selected readback at the already authenticated workspace revision.
        // Never reconstitute metadata; the owner denies a stale cut.
        val owner=BetaGenesisAlphaChatRead.open(platform,gate)
        return authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
            owner.confirm()
            trace("READ_SELECTED_START")
            val selected=(owner.selected(id,initial.revision.revision) as? BetaGenesisReadResult.Available<BetaWorkspaceSelectedReadback>)?.value
                ?: error("Conversación no disponible")
            check(selected.workspaceRevision==initial.revision.revision)
            trace("READ_CUT_DONE")
            Cut(initial.revision,selected)
        }
    }
    private data class Result(val list: List<ConversationWorkspaceEntry>,val readback: BetaWorkspaceSelectedReadback?=null,
        val status: String, val transcript:ConversationTimelineSnapshot?=null,val clearComposer:Boolean=false,
        val suggestion:FaroV5PrivateAlphaFinanceChatBridge.Proposal?=null,val financeState:AlphaFinanceUiState?=null,
        val reviewOrigin:String?=null, val verifiedSave:Boolean=false)
    private fun work(block: (Long) -> Result, replaceDraft: Boolean = false, saving: Boolean = false) {
        main(); if (!canEdit()) { trace("WORK_NOT_ADMITTED");return }
        val token=epoch.get()
        if(saving) { saveActive=true; phase("ROOT") }
        mutable.value=mutable.value.copy(busy=true,status=if(saving) "Guardando conversación localmente…" else "Consultando Workspace local…")
        executor.execute {
            trace("WORK_START")
            val answer=runCatching { live(token); block(token) }
            answer.exceptionOrNull()?.let { failure ->
                val frame=failure.stackTrace.firstOrNull { it.className.startsWith("ar.com.faro.v5.") }
                trace("WORK_FAILED_"+failure.javaClass.simpleName+"@"+frame?.className+":"+frame?.lineNumber)
            }
            trace(if(answer.isSuccess) "WORK_COMPLETE" else "WORK_FAILED")
            activity.runOnUiThread {
                if(saving) saveActive=false
                if (!closed && token==epoch.get() && foreground()) {
                    val r=answer.getOrNull()
                    if (r==null) {
                        if(saving) saveNeedsCheck=true
                        val code=if(pending.get()!=null) "UNKNOWN" else
                            (answer.exceptionOrNull() as? SaveBlocked)?.code ?: savePhase.get()
                        val support=when(code) {
                            "REVIEW" -> "Review pendiente en Finanzas. [CHAT-SAVE-REVIEW]"
                            "UNKNOWN" -> "Guardado sin confirmar. Consultá chats guardados. [CHAT-SAVE-UNKNOWN]"
                            "DENIED" -> "Guardado rechazado. Consultá chats guardados. [CHAT-SAVE-DENIED]"
                            else -> "Guardado no confirmado. Consultá chats guardados. [CHAT-SAVE-"+code+"]"
                        }
                        mutable.value=mutable.value.copy(busy=false,status=if(saving || saveNeedsCheck) support
                            else if(pending.get()!=null) "Resultado pendiente. Consultá chats guardados para verificar el original."
                        else "No disponible. Si hay un Review pendiente, resolvelo en Finanzas.")
                    } else {
                        if(replaceDraft && r.readback!=null) {
                            persisted=r.readback.draft;newTarget=null;temp=FaroV5PrivateAlphaReasoningPort.Temporary()
                            mutable.value=mutable.value.copy(text=r.readback.draft.text,
                                selected=r.readback.draft.conversationId.value,timeline=r.readback.timeline,dirty=false)
                        }
                        if(r.clearComposer) {
                            proposal=r.suggestion
                            mutable.value=mutable.value.copy(text="",dirty=false,timeline=r.transcript,proposal=r.suggestion?.summary)
                        }
                        r.financeState?.let { financeState ->
                            finance.publishChatState(financeState)
                            proposal=null;reviewTurn=if(financeState.preview!=null) r.reviewOrigin else null
                            mutable.value=mutable.value.copy(proposal=null,review=financeState.preview?.text,
                                reviewState=financeState.preview?.state?.name)
                        }
                        if(saving || r.verifiedSave) saveNeedsCheck=false
                        mutable.value=mutable.value.copy(saved=r.list,busy=false,status=r.status)
                    }
                    trace("WORK_RENDERED")
                } else {
                    if(saving && !closed) {
                        saveNeedsCheck=true
                        mutable.value=mutable.value.copy(busy=false,status="Guardado interrumpido. Verificá el original. [CHAT-SAVE-INT]")
                    }
                    trace("WORK_RENDER_REVOKED")
                }
            }
        }
    }
    override fun refresh() {
        main()
        if(persisted==null && temp.snapshot().messages.isNotEmpty())
            mutable.value=mutable.value.copy(timeline=temp.snapshot())
        work({ token ->
            if (!FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(app)) {
                check(pending.get()==null)
                Result(emptyList(),status="No hay conversaciones guardadas.",verifiedSave=true)
            } else {
                val platform=platform();reconcile(platform,token)
                val cut=read(platform,token)
                val blocked=hasPendingFile() || cut.revision.workspace.conversations.any{it.id==ALPHA_FINANCE_WORKSPACE&&it.hasPendingReview}
                Result(list(cut),status=if(blocked) "Review pendiente en Finanzas. [CHAT-SAVE-REVIEW]"
                    else "Chats guardados actualizados.",verifiedSave=!blocked)
            }
        })
    }
    override fun open(id: String) {
        main();if(!canEdit()) return
        if(needsOriginalCheck()) { showCheckRequired();return }
        if(mutable.value.dirty||proposal!=null || mutable.value.review!=null ||
            (persisted==null && temp.snapshot().messages.isNotEmpty())) return
        val target=ConversationId(id); if(!isAlphaChatId(target)) return
        work({ token ->
            val platform=platform();val initial=read(platform,token)
            var cut=selected(platform,token,initial,target,reuseExactRead=true)
            // Worker is serial: opening an interrupted original is an explicit
            // recovery gesture, never a repeat request to Groq.
            for(reply in checkNotNull(cut.selected).timeline.messages.filter { it.state==ConversationMessageState.PROCESSING }) {
                val tl=checkNotNull(cut.selected).timeline
                val request=ConversationTimelineWriteRequest(target,tl.authorityToken,tl.revision,
                    IdempotencyKey("alpha-interrupted-"+reply.id.value),
                    ConversationTimelineIntent.ResolveFaro(reply.id,reply.turnId,ConversationMessageState.FAILED,""))
                check(timelineWrite(platform,token,request) is ConversationTimelineWriteResult.Saved)
                cut=read(platform,token,target)
            }
            Result(list(cut),checkNotNull(cut.selected),"Conversación abierta. Borrador local.")
        },true)
    }
    private fun sendCanonical(platform:BetaGenesisAlphaFinancePlatform,token:Long,initial:Cut,text:String,
        messageId:ConversationMessageId,turnId:ConversationTurnId,at:Long):Cut {
        var cut=initial
        val draft=checkNotNull(cut.selected).draft
        if(draft.text!=text) {
            mutate(platform,token,cut,BetaWorkspaceIntent.Save(context(cut),
                ConversationDraftSaveRequest(draft.conversationId,draft.authorityToken,draft.revision,text,key("alpha-send-save-"))))
            cut=read(platform,token,draft.conversationId)
        }
        val committed=checkNotNull(cut.selected).draft
        mutate(platform,token,cut,BetaWorkspaceIntent.Send(context(cut),ConversationDraftSendRequest(
            ConversationDraftSendCandidate(committed.conversationId,committed.authorityToken,committed.revision,text),
            messageId,turnId,at,IdempotencyKey("alpha-send-"+turnId.value))))
        return read(platform,token,committed.conversationId)
    }
    private fun timelineWrite(platform:BetaGenesisAlphaFinancePlatform,token:Long,request:ConversationTimelineWriteRequest):ConversationTimelineWriteResult {
        live(token);check(!hasPendingFile())
        val owner=BetaGenesisAlphaChatWorkspace.open(platform,gate)
        return authority(token,owner::foregroundLost,owner::foregroundEntered,owner::close) {
            owner.timeline(request) { epoch.get()==token }
        }
    }
    override fun send() {
        main();if(!canEdit()) return
        if(needsOriginalCheck()) { showCheckRequired();return }
        if(mutable.value.text.isBlank() || !mutable.value.sendAvailable || mutable.value.review!=null || proposal!=null) return
        val input=mutable.value.text
        val base=persisted
        val originalTemp=temp
        if(base==null && originalTemp.snapshot().messages.any { it.state==ConversationMessageState.PROCESSING }) {
            mutable.value=mutable.value.copy(status="Consulta interrumpida. Iniciá una nueva consulta explícitamente; no se repite el envío.")
            return
        }
        work({ token ->
            val control=FaroV5TrustedAssistantControlOwner.get(app)
            val components=(testComponents?.invoke() ?: if(testComponents==null)
                FaroV5TrustedModelGatewayFactory({ kotlinx.coroutines.runBlocking { control.read() } },
                    control.secretReader(),control::alphaFreeConfirmedAt).create() else null)
                ?: error("Free authorization unavailable")
            val accepted:ConversationMessage
            val port:FaroV5PrivateAlphaReasoningPort
            var platform:BetaGenesisAlphaFinancePlatform?=null
            if(base==null) {
                accepted=originalTemp.accept(input)
                port=FaroV5PrivateAlphaReasoningPort({ id -> originalTemp.snapshot().takeIf { it.conversationId==id } },
                    originalTemp::write,{ epoch.get()==token })
            } else {
                val (p,initial)=ensureRoot(token); platform=p
                val cut=selected(p,token,initial,base.conversationId)
                check(cut.selected?.draft==base)
                val turn=ConversationTurnId("alpha-turn-"+UUID.randomUUID())
                val user=ConversationMessageId("alpha-user-"+UUID.randomUUID())
                val after=sendCanonical(p,token,cut,input,user,turn,System.currentTimeMillis())
                accepted=checkNotNull(after.selected).timeline.messages.single { it.id==user }
                port=FaroV5PrivateAlphaReasoningPort(
                    { id -> read(p,token,id).selected?.timeline },
                    { request -> timelineWrite(p,token,request) },{ epoch.get()==token })
            }
            var suggested:FaroV5PrivateAlphaFinanceChatBridge.Proposal?=null
            val localGateway=ModelGateway { request,cancel ->
                val result=components.gateway.reason(request,cancel)
                if(result !is ReasoningResult.Success || cancel.isCancelled()) result
                else {
                    live(token)
                    check(result.output.formatId=="text/plain" && result.output.size<=32_000)
                    val bytes=result.output.copyBytes()
                    val original=try {
                        Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                    } finally { bytes.fill(0) }
                    val interpreted=bridge.evaluate(original,accepted.turnId.value)
                    val answer=when(interpreted) {
                        is FaroV5PrivateAlphaFinanceChatBridge.Answer.Text -> interpreted.text
                        is FaroV5PrivateAlphaFinanceChatBridge.Answer.Suggested -> {
                            suggested=interpreted.proposal;interpreted.proposal.summary
                        }
                    }
                    live(token)
                    result.copy(output=CanonicalPayload.fromEncoded("text/plain",answer.toByteArray(Charsets.UTF_8)))
                }
            }
            val outcome=port.reason(accepted,components,localGateway)
            live(token)
            // The same freshly authorized cut supplies timeline, draft and list.
            // Never reopen the root for redundant presentation reads after resolution.
            val finalCut=platform?.let { read(it,token,accepted.conversationId) }
            val readback=finalCut?.selected
            val transcript=if(platform==null) originalTemp.snapshot() else checkNotNull(readback).timeline
            val saved=finalCut?.let { list(it) }?:emptyList()
            Result(saved,readback,if(outcome==FaroV5AssistantTurnOutcome.COMPLETED) "Respuesta recibida. No se registró ninguna operación."
                else "Envío sin respuesta confirmada. No se reintentará automáticamente.",
                transcript=transcript,clearComposer=true,suggestion=if(outcome==FaroV5AssistantTurnOutcome.COMPLETED)suggested else null)
        },base!=null)
    }
    override fun prepareProposal() {
        main();val p=proposal?:return
        if(!canEdit() || mutable.value.review!=null) return
        work({token ->
            live(token);val result=finance.prepareForChat(p.draft,p.revision,p.turn);live(token)
            Result(mutable.value.saved,status=result.status,financeState=result,reviewOrigin=p.turn)
        })
    }
    override fun financeGesture(gesture:String) {
        main();if(!canEdit() || mutable.value.review==null || reviewTurn==null) return
        val origin=checkNotNull(reviewTurn)
        work({token ->
            live(token)
            val result=when(gesture) {
                "confirm" -> finance.confirmForChat(origin)
                "recover" -> finance.recoverForChat(origin)
                "discard" -> finance.discardForChat(origin)
                else -> error("unsupported")
            }
            live(token);Result(mutable.value.saved,status=result.status,financeState=result,reviewOrigin=origin)
        })
    }
    override fun dismissProposal() { main(); if(canEdit()) {proposal=null;mutable.value=mutable.value.copy(proposal=null)} }
    // Ephemeral cursor from the *authoritative* receipt, not a synthetic
    // workspace snapshot. It is never reused across gestures or published as UI.
    private data class SaveCursor(val context: BetaWorkspaceContext,
        val draft: ConversationDraftSnapshot, val timeline: ConversationTimelineSnapshot)
    private fun cursor(cut: Cut): SaveCursor {
        val v=checkNotNull(cut.selected)
        check(v.workspaceRevision==cut.revision.revision && v.timeline.revision==v.workspaceRevision)
        check(v.draft.conversationId==v.timeline.conversationId && v.draft.authorityToken==v.timeline.authorityToken)
        return SaveCursor(context(cut),v.draft,v.timeline)
    }
    private fun receiptCursor(platform: BetaGenesisAlphaFinancePlatform,token:Long,intent:BetaWorkspaceIntent,
        prior:SaveCursor?=null):SaveCursor {
        val receipt=executeMutation(platform,token,intent)
        val draft=receipt.selectedDraft
        val timeline=receipt.selectedTimeline
        if(receipt.key==intent.key && !receipt.replayed && receipt.committedRevision==receipt.currentRevision &&
            receipt.currentRevision==intent.context.revision+(if(receipt.changed)1L else 0L) &&
            draft!=null && timeline!=null && draft.conversationId==intent.target && timeline.conversationId==intent.target &&
            draft.authorityToken==timeline.authorityToken && timeline.revision==receipt.currentRevision &&
            (prior==null || draft.authorityToken==prior.draft.authorityToken)) {
            trace("SAVE_RECEIPT_CURSOR")
            return SaveCursor(BetaWorkspaceContext(receipt.currentRevision,intent.target),draft,timeline)
        }
        // A committed receipt that is not a fresh selected cut is never guessed.
        val actual=read(platform,token,intent.target)
        requireChatMutationAllowed(actual)
        val result=cursor(actual)
        check(result.context.revision==receipt.currentRevision && receipt.key==intent.key &&
            (prior==null || result.draft.authorityToken==prior.draft.authorityToken))
        return result
    }
    private fun timelineCursor(platform:BetaGenesisAlphaFinancePlatform,token:Long,prior:SaveCursor,
        request:ConversationTimelineWriteRequest):SaveCursor {
        val outcome=timelineWrite(platform,token,request)
        if(outcome !is ConversationTimelineWriteResult.Saved) throw SaveBlocked("TIMELINE")
        val snap=outcome.snapshot
        if(!outcome.replayed && snap.conversationId==prior.draft.conversationId &&
            snap.authorityToken==prior.draft.authorityToken && snap.revision==prior.context.revision+1L) {
            trace("SAVE_TIMELINE_CURSOR")
            return SaveCursor(BetaWorkspaceContext(snap.revision,snap.conversationId),prior.draft,snap)
        }
        val actual=cursor(read(platform,token,prior.draft.conversationId))
        check(actual.timeline==snap && actual.draft==prior.draft)
        return actual
    }
    override fun save() {
        main();trace("SAVE_GESTURE");if(!canEdit()) { trace("SAVE_NOT_ADMITTED");return }
        if(needsOriginalCheck()) { showCheckRequired();return }
        if(mutable.value.review!=null || proposal!=null) { trace("SAVE_NOT_ADMITTED");return }
        val text=mutable.value.text;val base=persisted
        val transcript=if(base==null) temp.snapshot().takeIf{it.messages.isNotEmpty()} else null
        if((text.isBlank()||!mutable.value.dirty) && transcript==null) { trace("SAVE_NO_EDIT");return }
        val target=base?.conversationId ?: newTarget ?: (transcript?.conversationId ?: ConversationId("alpha-chat-"+UUID.randomUUID())).also{newTarget=it}
        work({token->
            phase("ROOT")
            val (platform,initial)=ensureRoot(token)
            requireChatMutationAllowed(initial)
            phase("SELECT")
            var cur=if(initial.revision.workspace.conversations.none{it.id==target}) {
                check(base==null)
                receiptCursor(platform,token,BetaWorkspaceIntent.Create(context(initial),target,System.currentTimeMillis(),
                    key("alpha-chat-create-"),distinct=true))
            } else if(initial.revision.workspace.activeConversationId!=target) {
                receiptCursor(platform,token,BetaWorkspaceIntent.Select(context(initial),target,key("alpha-chat-select-")))
            } else cursor(selected(platform,token,initial,target,reuseExactRead=true))
            if(base!=null) check(cur.draft==base)
            if(transcript!=null) {
                for(user in transcript.messages.filter { it.role==ConversationMessageRole.USER }) {
                    val reply=transcript.messages.singleOrNull { it.turnId==user.turnId && it.role==ConversationMessageRole.FARO }
                    check(reply!=null && reply.state!=ConversationMessageState.PROCESSING)
                    val existing=cur.timeline.messages.singleOrNull{it.id==user.id}
                    if(existing==null) {
                        phase("DRAFT")
                        if(cur.draft.text!=user.text) {
                            val req=ConversationDraftSaveRequest(target,cur.draft.authorityToken,cur.draft.revision,user.text,key("alpha-send-save-"))
                            cur=receiptCursor(platform,token,BetaWorkspaceIntent.Save(cur.context,req),cur)
                        }
                        check(cur.draft.text==user.text)
                        phase("USER")
                        val req=ConversationDraftSendRequest(ConversationDraftSendCandidate(target,cur.draft.authorityToken,cur.draft.revision,user.text),
                            user.id,user.turnId,user.createdAtEpochMillis,IdempotencyKey("alpha-send-"+user.turnId.value))
                        cur=receiptCursor(platform,token,BetaWorkspaceIntent.Send(cur.context,req),cur)
                    }
                    check(cur.timeline.messages.single{it.id==user.id}==user)
                    if(cur.timeline.messages.none{it.id==reply.id}) {
                        phase("REPLY_START")
                        val start=ConversationTimelineWriteRequest(target,cur.timeline.authorityToken,cur.timeline.revision,
                            IdempotencyKey("alpha-save-start-"+user.turnId.value),ConversationTimelineIntent.StartFaro(
                                reply.copy(state=ConversationMessageState.PROCESSING,text="")))
                        cur=timelineCursor(platform,token,cur,start)
                    }
                    if(cur.timeline.messages.single{it.id==reply.id}.state==ConversationMessageState.PROCESSING) {
                        phase("REPLY_END")
                        val resolve=ConversationTimelineWriteRequest(target,cur.timeline.authorityToken,cur.timeline.revision,
                            IdempotencyKey("alpha-save-resolve-"+user.turnId.value),ConversationTimelineIntent.ResolveFaro(reply.id,user.turnId,reply.state,reply.text))
                        cur=timelineCursor(platform,token,cur,resolve)
                    }
                    check(cur.timeline.messages.single{it.id==reply.id}==reply)
                }
                check(cur.timeline.messages==transcript.messages)
            }
            if(cur.draft.text!=text) {
                phase("DRAFT")
                val request=ConversationDraftSaveRequest(target,cur.draft.authorityToken,cur.draft.revision,text,key("alpha-chat-save-"))
                cur=receiptCursor(platform,token,BetaWorkspaceIntent.Save(cur.context,request),cur)
            }
            phase("FINAL")
            val final=read(platform,token,target)
            requireChatMutationAllowed(final)
            val verified=cursor(final)
            check(verified==cur && verified.draft.text==text)
            if(transcript!=null) check(verified.timeline.messages==transcript.messages)
            trace("SAVE_FINAL_READBACK")
            Result(list(final),checkNotNull(final.selected),"Conversación guardada localmente.")
        },replaceDraft=true,saving=true)
    }
    override fun discard() {
        main();if(!canEdit()) return
        if(needsOriginalCheck()) { showCheckRequired();return }
        setText(persisted?.text ?: "")
        if(persisted==null) newTarget=null
        mutable.value=mutable.value.copy(status="Cambios sin guardar descartados.")
    }
    override fun newTemporary() {
        main();if(!canEdit()) return
        if(needsOriginalCheck()) { showCheckRequired();return }
        if(mutable.value.dirty || mutable.value.review!=null || proposal!=null) return
        persisted=null;newTarget=null;temp=FaroV5PrivateAlphaReasoningPort.Temporary()
        mutable.value=mutable.value.copy(text="",selected=null,timeline=null,dirty=false,status="Consulta temporal · no se guarda sola.")
    }
    override fun toggleVoice() {
        main()
        if(mutable.value.recording) { cancelVoice();return }
        if(!canEdit()) return
        if(!available()) {mutable.value=mutable.value.copy(voiceAvailable=false,status="Dictado local no disponible.");return}
        if(activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            mutable.value=mutable.value.copy(status="Autorizá el micrófono y volvé a tocarlo.")
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),703)
            return
        }
        val token=++voiceEpoch
        mutable.value=mutable.value.copy(recording=true,status="Escuchando en el dispositivo…")
        val session=adapter.startOnDevice(activity,VoiceInputRequest("Hablar con FARO","es-AR",12_000)) { result ->
            if(!closed && voiceEpoch==token && foreground()) {
                recording=null
                mutable.value=mutable.value.copy(recording=false)
                if(result.kind()==VoiceInputPort.Kind.TRANSCRIPT) {
                    val prior=mutable.value.text
                    val spoken=result.transcript()
                    val joined=if(prior.isBlank()) spoken else prior+" "+spoken
                    if(joined.length<=12_000) {
                        setText(joined);mutable.value=mutable.value.copy(status="Dictado local. Revisá el texto antes de guardar.")
                    } else mutable.value=mutable.value.copy(status="El dictado supera el límite; no se agregó.")
                } else mutable.value=mutable.value.copy(status="Dictado local no disponible o cancelado.")
            }
        }
        if(mutable.value.recording && voiceEpoch==token) recording=session else session.close()
    }
    fun permissionResult(granted: Boolean) {
        main();if(!closed) mutable.value=mutable.value.copy(voiceAvailable=available(),
            status=if(granted) "Permiso concedido. Tocá el micrófono para dictar." else "Permiso denegado. Podés escribir.")
    }
    override fun cancelVoice() {
        main();voiceEpoch++
        recording?.close();recording=null
        if(mutable.value.recording) mutable.value=mutable.value.copy(recording=false,status="Dictado cancelado.")
    }
}
