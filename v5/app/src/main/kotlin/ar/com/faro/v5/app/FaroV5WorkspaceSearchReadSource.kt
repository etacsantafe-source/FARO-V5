package ar.com.faro.v5.app

import ar.com.faro.v5.control.search.SearchAuthorityStamp
import ar.com.faro.v5.control.search.SearchCanonicalDocument
import ar.com.faro.v5.control.search.SearchCanonicalReadPort
import ar.com.faro.v5.control.search.SearchCanonicalSnapshot
import ar.com.faro.v5.control.search.SearchProjectionKey
import ar.com.faro.v5.maintenance.BetaGenesisSearchRows
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationMessageId
import ar.com.faro.v5.surface.FaroV5InChatSearchPolicy
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.security.MessageDigest

/**
 * S3.A2 genuine Workspace-backed canonical search source; V2 is NOT enabled
 * by constructing this adapter. Callers must supply real recovery admission,
 * active-generation authority and ACL epoch. No ACL source => unavailable.
 *
 * Only authorized Workspace metadata is projected, never drafts, hidden
 * messages or index copies. No search read mutates the canonical owner.
 */
class FaroV5WorkspaceSearchReadSource(
    private val selectedGenerationId: String,
    private val store: ConversationWorkspaceStore,
    private val currentGenerationId: () -> String?,
    private val aclEpoch: () -> String?,
    private val admitted: () -> Boolean,
) : SearchCanonicalReadPort {
    init {
        require(selectedGenerationId.isNotBlank()) { "selected generation required" }
    }

    override fun authorityStamp(): SearchAuthorityStamp? {
        if (!admitted() || currentGenerationId() != selectedGenerationId) return null
        val authorizedAcl = aclEpoch()?.takeIf { it.isNotBlank() } ?: return null
        val revision = store.snapshot().revision
        if (!admitted() || currentGenerationId() != selectedGenerationId ||
            aclEpoch() != authorizedAcl) return null
        return SearchAuthorityStamp(selectedGenerationId, authorizedAcl, revision)
    }

    override fun readAuthorized(
        namespace: String,
        maxDocuments: Int,
    ): SearchCanonicalSnapshot {
        require(namespace == NAMESPACE) { "Workspace search namespace mismatch" }
        require(maxDocuments in 1..500) { "invalid bounded Workspace scan" }
        val before = checkNotNull(authorityStamp()) {
            "Workspace read authority unavailable"
        }
        val state=store.searchSnapshot(maxDocuments)
        check(state.revision==before.ownerRevision) { "Workspace changed during authorized read" }
        val result=projectSearchRows(NAMESPACE,"c:",SearchCanonicalDocument.Kind.CONVERSATION,before,
            BetaGenesisSearchRows.workspace(state))
        check(before==authorityStamp()) { "Workspace generation, ACL or revision changed during read" }
        return result
    }

    /**
     * A search locator is NEVER open authorization. Resolve it through fresh
     * canonical Workspace data and a fresh ACL/generation check on navigation.
     */
    fun resolveAuthorizedConversation(key: SearchProjectionKey): ConversationId? {
        if (key.namespace != NAMESPACE) return null
        val before = authorityStamp() ?: return null
        val current = store.snapshot()
        if (current.revision != before.ownerRevision) return null
        val resolved = current.workspace.conversations.firstOrNull { conversation ->
            opaqueKey(conversation.id) == key.documentId
        }?.id
        return if (before == authorityStamp()) resolved else null
    }

    /**
     * One-shot advisory message target for a verified canonical conversation.
     * Destination Chat must validate ID against its own fresh timeline.
     */
    suspend fun resolveAuthorizedMessageTarget(
        conversationId: ConversationId,
        query: String,
    ): ConversationMessageId? {
        if (query.isBlank() || query.length > FaroV5InChatSearchPolicy.MAX_QUERY_CHARS) return null
        val before = authorityStamp() ?: return null
        val timeline = store.readTimeline(conversationId) ?: return null
        if (timeline.conversationId != conversationId ||
            timeline.revision != before.ownerRevision ||
            before != authorityStamp()) return null
        val target = FaroV5InChatSearchPolicy.search(timeline, query).messageIds.lastOrNull()
        return target?.takeIf { before == authorityStamp() }
    }

    private fun opaqueKey(id: ConversationId): String = "c:" + sha256(id.value)

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val NAMESPACE: String = "workspace.conversations"
    }
}

/** Shared pure projection; no caller may create access by constructing these rows.
 * Preserve legacy opaque locator/stamp algorithm and title/body bounds. */
internal fun projectSearchRows(namespace:String,prefix:String,kind:SearchCanonicalDocument.Kind,
    authority:SearchAuthorityStamp,rows:BetaGenesisSearchRows):SearchCanonicalSnapshot {
    require(rows.revision==authority.ownerRevision && rows.rows.size<=500)
    fun hash(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    val documents=rows.rows.map { row ->
        SearchCanonicalDocument(SearchProjectionKey(namespace,prefix+hash(row.id)),kind,row.title,row.body,
            hash(authority.generationId+":"+rows.revision+":"+row.id+":"+row.atMillis),row.atMillis)
    }
    return SearchCanonicalSnapshot(authority,documents,rows.complete)
}
