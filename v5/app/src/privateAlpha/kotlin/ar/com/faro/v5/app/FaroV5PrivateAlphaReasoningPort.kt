package ar.com.faro.v5.app

import ar.com.faro.v5.kernel.contracts.*
import java.util.UUID
import java.util.function.BooleanSupplier
import java.util.function.Supplier
import kotlinx.coroutines.runBlocking

/** The canonical Alpha owner borrows its own material gate per exact CAS.
 * Never wrap its exclusive root custody in the reasoning session's read lock.
 * The session outer fence checks lifetime; the real inner port commits under
 * the original root/material gate and revision fence. No SQL or network under this adapter. */
internal class FaroV5PrivateAlphaReasoningPort(
    private val readCut: (ConversationId) -> ConversationTimelineSnapshot?,
    private val writeCut: (ConversationTimelineWriteRequest) -> ConversationTimelineWriteResult,
    private val live: () -> Boolean,
) : ConversationTimelinePort {
    override suspend fun readTimeline(conversationId: ConversationId): ConversationTimelineSnapshot? =
        if (live()) readCut(conversationId)?.takeIf { live() } else null
    override suspend fun writeTimeline(request: ConversationTimelineWriteRequest): ConversationTimelineWriteResult =
        if (live() && request.intent !is ConversationTimelineIntent.AcceptUser) writeCut(request)
        else ConversationTimelineWriteResult.Unavailable

    internal fun reason(accepted: ConversationMessage, components: FaroV5TrustedAssistantComponents,
        gateway: ModelGateway=components.gateway): FaroV5AssistantTurnOutcome {
        val generation = UUID.randomUUID().toString()
        val lifetime = object : MaterialWriteGate {
            override fun <T> withMaterialWrite(block: () -> T): T { check(live()); return block().also { check(live()) } }
            override fun <T> withQuiescedMaterialWrites(block: () -> T): T = error("No maintenance authority")
        }
        val session = FaroV5ActiveChatReasoningSession(generation,this,lifetime,
            Supplier { if(live()) generation else "revoked" }, BooleanSupplier { live() },gateway,
            // Explicit send admits only the current user message, not prior local financial results.
            { it.id==accepted.id && components.egressAdmission.test(it) && live() })
        val req = FaroV5AssistantTurnRequest(accepted.conversationId,accepted.id,accepted.turnId,
            ConversationMessageId("alpha-faro-"+UUID.randomUUID()), components.profile.get(),System.currentTimeMillis(),
            IdempotencyKey("alpha-start-"+accepted.turnId.value),IdempotencyKey("alpha-resolve-"+accepted.turnId.value))
        return session.run(req,CancellationSignal { !live() })
    }

    /** Ephemeral transcript, same timeline policy as Workspace, no persistent database. */
    internal class Temporary {
        private val id=ConversationId("alpha-chat-"+UUID.randomUUID())
        @Volatile private var current=ConversationTimelineSnapshot(id,"temporary-alpha-"+UUID.randomUUID(),0,emptyList())
        private val replay=mutableMapOf<IdempotencyKey,ConversationTimelineWriteRequest>()
        fun snapshot()=current
        @Synchronized fun accept(text:String):ConversationMessage {
            val m=ConversationMessage(ConversationMessageId("alpha-user-"+UUID.randomUUID()),id,
                ConversationTurnId("alpha-turn-"+UUID.randomUUID()),ConversationMessageRole.USER,
                ConversationMessageState.ACCEPTED,text,System.currentTimeMillis())
            val result=ConversationTimelinePolicy.evaluate(current,ConversationTimelineIntent.AcceptUser(m))
            check(result is ConversationTimelineTransition.Accepted)
            current=current.copy(revision=current.revision+1,messages=result.messages)
            return m
        }
        @Synchronized fun write(request:ConversationTimelineWriteRequest):ConversationTimelineWriteResult {
            if(request.conversationId!=id || request.authorityToken!=current.authorityToken ||
                request.intent is ConversationTimelineIntent.AcceptUser) return ConversationTimelineWriteResult.Unavailable
            replay[request.idempotencyKey]?.let { return if(it==request) ConversationTimelineWriteResult.Saved(current,true)
                else ConversationTimelineWriteResult.IdentityConflict }
            if(request.expectedRevision!=current.revision) return ConversationTimelineWriteResult.Stale(current)
            return when(val transition=ConversationTimelinePolicy.evaluate(current,request.intent)) {
                is ConversationTimelineTransition.Rejected -> ConversationTimelineWriteResult.Rejected(transition.reason)
                is ConversationTimelineTransition.Accepted -> {
                    current=current.copy(revision=current.revision+1,messages=transition.messages)
                    replay[request.idempotencyKey]=request
                    ConversationTimelineWriteResult.Saved(current,false)
                }
            }
        }
    }
}
