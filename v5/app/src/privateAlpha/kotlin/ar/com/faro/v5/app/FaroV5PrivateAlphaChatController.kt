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
        mutable.value = mutable.value.copy(busy=false, saved=emptyList(), timeline=null, proposal=null, review=null, sendAvailable=false)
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
        check(!hasPendingFile() && cut.revision.workspace.conversations.none {
            it.id == ALPHA_FINANCE_WORKSPACE && it.hasPendingReview
        }) { "Finance pending" }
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
        check(!hasPendingFile())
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
    private fun selected(platform: BetaGenesisAlphaFinancePlatform,token:Long,initial:Cut,id:ConversationId): Cut {
        requireChatMutationAllowed(initial)
        check(isAlphaChatId(id) && initial.revision.workspace.conversations.any{it.id==id&&!it.archived})
        if(initial.revision.workspace.activeConversationId!=id) {
            mutate(platform,token,initial,BetaWorkspaceIntent.Select(context(initial),id,key("alpha-chat-select-")))
        }
        return read(platform,token,id)
    }
    private data class Result(val list: List<ConversationWorkspaceEntry>,val readback: BetaWorkspaceSelectedReadback?=null,
        val status: String, val transcript:ConversationTimelineSnapshot?=null,val clearComposer:Boolean=false,
        val suggestion:FaroV5PrivateAlphaFinanceChatBridge.Proposal?=null,val financeState:AlphaFinanceUiState?=null,
        val reviewOrigin:String?=null)
    private fun work(block: (Long) -> Result, replaceDraft: Boolean = false) {
        main(); if (!canEdit()) { trace("WORK_NOT_ADMITTED");return }
        val token=epoch.get()
        mutable.value=mutable.value.copy(busy=true,status="Consultando Workspace local…")
        executor.execute {
            trace("WORK_START")
            val answer=runCatching { live(token); block(token) }
            answer.exceptionOrNull()?.let { failure ->
                val frame=failure.stackTrace.firstOrNull { it.className.startsWith("ar.com.faro.v5.") }
                trace("WORK_FAILED_"+failure.javaClass.simpleName+"@"+frame?.className+":"+frame?.lineNumber)
            }
            trace(if(answer.isSuccess) "WORK_COMPLETE" else "WORK_FAILED")
            activity.runOnUiThread {
                if (!closed && token==epoch.get() && foreground()) {
                    val r=answer.getOrNull()
                    if (r==null) {
                        mutable.value=mutable.value.copy(busy=false,status=if(pending.get()!=null)
                            "Resultado pendiente. Consultá chats guardados para verificar el original."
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
                        mutable.value=mutable.value.copy(saved=r.list,busy=false,status=r.status)
                    }
                    trace("WORK_RENDERED")
                } else trace("WORK_RENDER_REVOKED")
            }
        }
    }
    override fun refresh() {
        main()
        if(persisted==null && temp.snapshot().messages.isNotEmpty())
            mutable.value=mutable.value.copy(timeline=temp.snapshot())
        work({ token ->
            if (!FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(app))
                Result(emptyList(),status="No hay conversaciones guardadas.")
            else {
                val platform=platform();reconcile(platform,token)
                val cut=read(platform,token)
                Result(list(cut),status=if(hasPendingFile() || cut.revision.workspace.conversations.any{it.id==ALPHA_FINANCE_WORKSPACE&&it.hasPendingReview})
                    "Review pendiente en Finanzas. Resolvelo antes de cambiar de chat."
                    else "Chats guardados actualizados.")
            }
        })
    }
    override fun open(id: String) {
        main();if(!canEdit()||mutable.value.dirty||pending.get()!=null || proposal!=null || mutable.value.review!=null ||
            (persisted==null && temp.snapshot().messages.isNotEmpty())) return
        val target=ConversationId(id); if(!isAlphaChatId(target)) return
        work({ token ->
            val platform=platform();val initial=read(platform,token)
            var cut=selected(platform,token,initial,target)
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
        main();if(!canEdit() || pending.get()!=null || mutable.value.text.isBlank() ||
            !mutable.value.sendAvailable || mutable.value.review!=null || proposal!=null) return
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
    override fun save() {
        main();trace("SAVE_GESTURE");if(!canEdit()||pending.get()!=null || mutable.value.review!=null || proposal!=null) { trace("SAVE_NOT_ADMITTED");return }
        val text=mutable.value.text;val base=persisted
        val transcript=if(base==null) temp.snapshot().takeIf{it.messages.isNotEmpty()} else null
        if((text.isBlank()||!mutable.value.dirty) && transcript==null) { trace("SAVE_NO_EDIT");return }
        val target=base?.conversationId ?: newTarget ?: (transcript?.conversationId ?: ConversationId("alpha-chat-"+UUID.randomUUID())).also{newTarget=it}
        work({token->
            val (platform,initial)=ensureRoot(token)
            var cut=initial
            requireChatMutationAllowed(cut)
            if(cut.revision.workspace.conversations.none{it.id==target}) {
                check(base==null)
                mutate(platform,token,cut,BetaWorkspaceIntent.Create(context(cut),target,System.currentTimeMillis(),
                    key("alpha-chat-create-"),distinct=true))
                cut=read(platform,token,target)
            } else cut=selected(platform,token,cut,target)
            if(transcript!=null) {
                for(user in transcript.messages.filter { it.role==ConversationMessageRole.USER }) {
                    val reply=transcript.messages.singleOrNull { it.turnId==user.turnId && it.role==ConversationMessageRole.FARO }
                    check(reply!=null && reply.state!=ConversationMessageState.PROCESSING)
                    if(cut.selected!!.timeline.messages.none{it.id==user.id})
                        cut=sendCanonical(platform,token,cut,user.text,user.id,user.turnId,user.createdAtEpochMillis)
                    val stored=cut.selected!!.timeline.messages.singleOrNull{it.id==reply.id}
                    if(stored==null) {
                        val tl=cut.selected!!.timeline
                        val start=ConversationTimelineWriteRequest(target,tl.authorityToken,tl.revision,
                            IdempotencyKey("alpha-save-start-"+user.turnId.value),ConversationTimelineIntent.StartFaro(
                                reply.copy(state=ConversationMessageState.PROCESSING,text="")))
                        check(timelineWrite(platform,token,start) is ConversationTimelineWriteResult.Saved)
                        cut=read(platform,token,target)
                    }
                    val tl=cut.selected!!.timeline
                    if(tl.messages.single{it.id==reply.id}.state==ConversationMessageState.PROCESSING) {
                        val resolve=ConversationTimelineWriteRequest(target,tl.authorityToken,tl.revision,
                            IdempotencyKey("alpha-save-resolve-"+user.turnId.value),ConversationTimelineIntent.ResolveFaro(reply.id,user.turnId,reply.state,reply.text))
                        check(timelineWrite(platform,token,resolve) is ConversationTimelineWriteResult.Saved)
                        cut=read(platform,token,target)
                    }
                    check(cut.selected!!.timeline.messages.single{it.id==reply.id}==reply)
                }
            }
            val before=checkNotNull(cut.selected).draft
            if(base!=null) check(before==base)
            if(before.text!=text) {
                val request=ConversationDraftSaveRequest(target,before.authorityToken,before.revision,text,key("alpha-chat-save-"))
                mutate(platform,token,cut,BetaWorkspaceIntent.Save(context(cut),request))
                cut=read(platform,token,target)
            }
            check(cut.selected?.draft?.text==text)
            Result(list(cut),checkNotNull(cut.selected),"Conversación guardada localmente.")
        },true)
    }
    override fun discard() {
        main();if(!canEdit()||pending.get()!=null) return
        setText(persisted?.text ?: "")
        if(persisted==null) newTarget=null
        mutable.value=mutable.value.copy(status="Cambios sin guardar descartados.")
    }
    override fun newTemporary() {
        main();if(!canEdit()||mutable.value.dirty||pending.get()!=null) return
        if(mutable.value.review!=null || proposal!=null) return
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
