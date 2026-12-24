package ar.com.faro.v5.app

import ar.com.faro.v5.surface.*
import ar.com.faro.v5.workspace.WorkspaceHistoryEventKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive

/** One local, foreground-only read gesture. Never receives a cross-owner grant. */
internal class FaroV5ProductActivityReadController(
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5ExplicitActivityReadPort {
    private val lock = Any()
    private val epoch = MutableStateFlow(0L)
    private var granted: Long? = null
    private var revision: Long? = null
    override val authorizationEpoch: StateFlow<Long> = epoch.asStateFlow()

    private fun isCurrent(token: Long): Boolean =
        synchronized(lock) { granted == token && hostLive() }

    override fun requestRead() = synchronized(lock) {
        if (!foregroundGesture() || !hostLive()) {
            revoke()
            return@synchronized
        }
        val next = Math.addExact(epoch.value, 1)
        granted = next
        revision = null
        epoch.value = next
    }

    override fun revoke() = synchronized(lock) {
        if (granted != null) {
            granted = null
            revision = null
            epoch.value = Math.addExact(epoch.value, 1)
        }
    }

    private fun revokeIfCurrent(token: Long) = synchronized(lock) {
        if (granted == token) revoke()
    }

    // Only collected while the Activity destination is composed. No work in
    // background, no new read grant, no refresh without the explicit gesture.
    private val validityChecks = flow<Unit> {
        while (currentCoroutineContext().isActive) {
            delay(500)
            val grant = synchronized(lock) { granted?.let { it to revision } }
            if (grant != null && grant.second != null &&
                !runCatching {
                    session.isProductWorkspaceActivityCurrent(grant.second!!) { isCurrent(grant.first) }
                }.getOrDefault(false)) {
                revokeIfCurrent(grant.first)
            }
        }
    }.flowOn(Dispatchers.IO)

    override val invalidations: Flow<Unit> = merge(authorizationEpoch.map { Unit }, validityChecks)

    override suspend fun readActivity(): FaroV5ActivityPage? {
        val token = synchronized(lock) { granted } ?: return null
        if (!isCurrent(token)) { revokeIfCurrent(token); return null }
        val page = session.readProductWorkspaceActivity { isCurrent(token) }
            ?: run { revokeIfCurrent(token); return null }
        require(page.events.size <= 50 && page.canonicalSource == "workspace.message")
        val mapped = page.events.map { event ->
            require(event.timeProvenance == "workspace.message.created_ms")
            FaroV5ActivityEntry(
                source = FaroV5ActivitySource.WORKSPACE_MESSAGE,
                opaqueId = event.messageId.value,
                kind = when (event.kind) {
                    WorkspaceHistoryEventKind.USER_ACCEPTED -> FaroV5ActivityEventKind.WORKSPACE_USER_MESSAGE
                    WorkspaceHistoryEventKind.FARO_COMPLETED -> FaroV5ActivityEventKind.WORKSPACE_ASSISTANT_MESSAGE
                },
                timestampEpochMillis = event.createdAtEpochMillis,
                timeProvenance = FaroV5ActivityTimeProvenance.WORKSPACE_PRODUCER_DECLARED,
            )
        }
        return synchronized(lock) {
            if (!isCurrent(token)) null else {
                revision = page.ownerRevision
                FaroV5ActivityPage(mapped, page.complete, false, workspaceOnly = true)
            }
        }
    }
}
