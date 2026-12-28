package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.auxiliary.RequestScopedBookmarkAuthorityGate
import ar.com.faro.v5.workspace.BetaWorkspaceContext
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.nio.file.Path
import java.util.UUID

/** Metadata only; the canonical Workspace token never crosses this host boundary. */
data class BetaBookmarkSource(val conversation: ConversationId, val message: ConversationMessageId)
data class BetaBookmarkRow(val id: BookmarkId, val source: BetaBookmarkSource,
    val folder: BookmarkFolderId?, val favorite: Boolean, val lifecycle: BookmarkLifecycle, val revision: Long)

sealed interface BetaBookmarkChange {
    data class Add(val id: BookmarkId, val source: BetaBookmarkSource, val folder: BookmarkFolderId? = null) : BetaBookmarkChange
    data class Favorite(val id: BookmarkId, val source: BetaBookmarkSource, val value: Boolean) : BetaBookmarkChange
    data class Assign(val id: BookmarkId, val source: BetaBookmarkSource, val folder: BookmarkFolderId?) : BetaBookmarkChange
    data class Lifecycle(val id: BookmarkId, val source: BetaBookmarkSource, val value: BookmarkLifecycle) : BetaBookmarkChange
    data class CreateFolder(val folder: BookmarkFolder) : BetaBookmarkChange { init { require(folder.revision == 1L) } }
    data class RenameFolder(val id: BookmarkFolderId, val name: String) : BetaBookmarkChange { init { BookmarkPolicy.requireFolderName(name) } }
    data class DeleteFolder(val id: BookmarkFolderId) : BetaBookmarkChange
}

data class BetaBookmarkRoot(val installationId: String, val generation: String)

sealed interface BetaBookmarkAction {
    val root: BetaBookmarkRoot
    val context: BetaWorkspaceContext
    data class Read(override val root: BetaBookmarkRoot, override val context: BetaWorkspaceContext, val cursor: BookmarkId? = null,
        val limit: Int = BookmarkPolicy.MAX_READ_PAGE) : BetaBookmarkAction {
        init { require(limit in 1..BookmarkPolicy.MAX_READ_PAGE) }
    }
    data class Mutation(override val root: BetaBookmarkRoot, override val context: BetaWorkspaceContext, val expectedRevision: Long,
        val key: IdempotencyKey, val change: BetaBookmarkChange, val recoveryOnly: Boolean = false) : BetaBookmarkAction {
        init {
            require(expectedRevision in 0L until Long.MAX_VALUE)
            BookmarkPolicy.requireOpaque(key.value, "bookmark key")
            if (change is BetaBookmarkChange.Add) require(change.source.conversation == context.selected)
        }
    }
}

sealed interface BetaBookmarkResult {
    data class Page(val rows: List<BetaBookmarkRow>, val folders: List<BookmarkFolder>,
        val hasMore: Boolean, val revision: Long) : BetaBookmarkResult
    data class Saved(val revision: Long, val replayed: Boolean) : BetaBookmarkResult
    data class Stale(val revision: Long?) : BetaBookmarkResult
    data class Rejected(val reason: BookmarkRejection) : BetaBookmarkResult
    data object IdentityConflict : BetaBookmarkResult
    data object Denied : BetaBookmarkResult
    data object Unavailable : BetaBookmarkResult
    data object Unknown : BetaBookmarkResult
}

/** Existing authenticated Workspace/Auxiliary4 root, one lease and one bounded operation. */
internal class BetaGenesisBookmarkMaterialScope(
    private val workspace: Path, private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val witness: FileDevRootLease.BetaAuxiliaryWitness, private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val thread = Thread.currentThread()
    private var live = true
    private var used = false
    private val generation = evidence.material.pointer.generationId.value
    private val sequence = evidence.material.pointer.sequence
    fun requireLive() {
        check(live && Thread.currentThread() === thread)
        fence()
        witness.requireAuxiliaryFile(gate, generation, sequence)
    }
    fun invalidate() { check(Thread.currentThread() === thread); live = false }

    private fun <T : AutoCloseable, R> using(open: () -> T, operation: (T) -> R): R {
        val handle = try { open() } catch (failure: Throwable) {
            if (failure.suppressed.isNotEmpty()) {
                try { quarantine(failure) } catch (retention: Throwable) {
                    if (retention !== failure) failure.addSuppressed(retention)
                }
            }
            throw failure
        }
        var primary: Throwable? = null
        try {
            return operation(handle)
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            try { handle.close() } catch (failure: Throwable) {
                val uncertain = StoreCloseUnverified(failure, handle)
                try { quarantine(uncertain) } catch (retention: Throwable) {
                    if (retention !== uncertain) uncertain.addSuppressed(retention)
                }
                if (primary == null) throw uncertain else primary.addSuppressed(uncertain)
            }
            try { requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }

    fun execute(action: BetaBookmarkAction, current: () -> Unit, commit: ProductChatCommitFence): BetaBookmarkResult {
        requireLive(); check(!used); used = true
        current()
        check(action.root == BetaBookmarkRoot(evidence.material.request.installationId, generation))
        return using({ ConversationWorkspaceStore.openBetaReadOnlyExistingDev(workspace.toString(), ::requireLive) }) { ws ->
            fun currentWorkspace(): Boolean {
                current(); requireLive()
                val snapshot = ws.snapshot()
                return snapshot.revision == action.context.revision &&
                    snapshot.workspace.activeConversationId == action.context.selected
            }
            if (!currentWorkspace()) return@using BetaBookmarkResult.Stale(null)
            val scope = ws.bookmarkAdmission(null, null)
            check(scope.ownerRevision == action.context.revision)
            val token = scope.authorityToken
            fun target(source: BetaBookmarkSource) = BookmarkTarget(source.conversation, source.message, generation, token)
            val change = (action as? BetaBookmarkAction.Mutation)?.change
            val expectedSource = when (change) {
                is BetaBookmarkChange.Add -> change.source
                is BetaBookmarkChange.Favorite -> change.source
                is BetaBookmarkChange.Assign -> change.source
                is BetaBookmarkChange.Lifecycle -> change.source
                else -> null
            }
            val request = if (action is BetaBookmarkAction.Mutation) {
                val mutation = when (val c = action.change) {
                    is BetaBookmarkChange.Add -> BookmarkMutation.Add(BookmarkMetadata(c.id, target(c.source), c.folder))
                    is BetaBookmarkChange.Favorite -> BookmarkMutation.FavoriteSet(c.id, c.value)
                    is BetaBookmarkChange.Assign -> BookmarkMutation.FolderAssign(c.id, c.folder)
                    is BetaBookmarkChange.Lifecycle -> BookmarkMutation.LifecycleSet(c.id, c.value)
                    is BetaBookmarkChange.CreateFolder -> BookmarkMutation.FolderCreate(c.folder)
                    is BetaBookmarkChange.RenameFolder -> BookmarkMutation.FolderRename(c.id, c.name)
                    is BetaBookmarkChange.DeleteFolder -> BookmarkMutation.FolderDelete(c.id)
                }
                BookmarkMutationRequest(generation, token, action.expectedRevision, action.key, mutation)
            } else null
            val authority = object : RequestScopedBookmarkAuthorityGate {
                override fun isScopeActive(generationId: String, authorityToken: String): Boolean =
                    generationId == generation && authorityToken == token && currentWorkspace() &&
                        ws.bookmarkAdmission(null, null).let { it.ownerRevision == action.context.revision && it.authorityToken == token }
                override fun isTargetAvailable(target: BookmarkTarget): Boolean =
                    isScopeActive(target.generationId, target.authorityToken) &&
                        ws.bookmarkAdmission(target.conversationId, target.messageId).let {
                            it.ownerRevision == action.context.revision && it.authorityToken == token && it.targetAvailable == true
                        }
                override fun isMutationAuthorized(candidate: BookmarkMutationRequest, resolvedTarget: BookmarkTarget?): Boolean =
                    request != null && candidate == request && isScopeActive(candidate.generationId, candidate.authorityToken) &&
                        resolvedTarget == expectedSource?.let(::target) &&
                        (resolvedTarget == null || isTargetAvailable(resolvedTarget))
            }
            val readOnly = action is BetaBookmarkAction.Read || (action is BetaBookmarkAction.Mutation && action.recoveryOnly)
            using({ AuxiliaryDeliveryStore.openBetaBookmarksExistingDev(witness, gate, generation, sequence, authority, readOnly) }) { aux ->
                check(currentWorkspace())
                val result = when (action) {
                    is BetaBookmarkAction.Read -> {
                        val (read, rev) = aux.read(BookmarkReadRequest(generation, token, action.cursor, action.limit))
                        when (read) {
                            is BookmarkReadResult.Available -> BetaBookmarkResult.Page(
                                read.page.bookmarks.map { b ->
                                    BetaBookmarkRow(b.id, BetaBookmarkSource(b.target.conversationId, b.target.messageId),
                                        b.folderId, b.favorite, b.lifecycle, b.revision)
                                }, read.page.folders.toList(), read.page.hasMore, rev)
                            BookmarkReadResult.Stale -> BetaBookmarkResult.Stale(null)
                            BookmarkReadResult.Unavailable -> BetaBookmarkResult.Unavailable
                        }
                    }
                    is BetaBookmarkAction.Mutation -> {
                        val r = if (action.recoveryOnly) aux.reconcile(checkNotNull(request)) else aux.apply(checkNotNull(request), commit)
                        when (r) {
                            is BookmarkMutationResult.Saved -> BetaBookmarkResult.Saved(r.revision, r.replayed)
                            is BookmarkMutationResult.Stale -> BetaBookmarkResult.Stale(r.currentRevision)
                            is BookmarkMutationResult.Rejected -> BetaBookmarkResult.Rejected(r.reason)
                            BookmarkMutationResult.IdentityConflict -> BetaBookmarkResult.IdentityConflict
                            BookmarkMutationResult.Unavailable -> if (action.recoveryOnly) BetaBookmarkResult.Unknown else BetaBookmarkResult.Unavailable
                        }
                    }
                }
                check(currentWorkspace())
                current()
                result
            }
        }
    }
}

/** Two independent consent gestures for one exact action. No grant survives background or recreation. */
class BetaGenesisBookmarkDev private constructor(
    private val platform: BetaGenesisAndroidPlatform, private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var session = UUID.randomUUID()
    private var foreground = false
    private var closed = false
    private var running = false
    private class Grant(val action: BetaBookmarkAction, val session: UUID,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspace: Grant? = null
    private var bookmark: Grant? = null
    private class Revoked : IllegalStateException("Beta bookmark authority lost")
    internal enum class Edge { BEFORE_COMMIT, AFTER_COMMIT }
    private fun reset() { session = UUID.randomUUID(); workspace = null; bookmark = null }
    fun foregroundEnteredDev() = synchronized(mutex) { check(!closed); if (!foreground) { reset(); foreground = true } }
    fun foregroundLostDev() = synchronized(mutex) { foreground = false; reset() }
    override fun close() = synchronized(mutex) { closed = true; foreground = false; reset() }
    private val root = BetaBookmarkRoot(phase.material.request.installationId, phase.material.pointer.generationId.value)
    private fun issue(action: BetaBookmarkAction, millis: Long): Grant {
        check(!closed && foreground && !running && action.root == root); require(millis in 1L..60_000L)
        return Grant(action, session, phase, System.nanoTime(), millis * 1_000_000L)
    }
    fun confirmWorkspaceDev(action: BetaBookmarkAction, millis: Long = 60_000L) = synchronized(mutex) { workspace = issue(action, millis) }
    fun confirmBookmarksDev(action: BetaBookmarkAction, millis: Long = 60_000L) = synchronized(mutex) { bookmark = issue(action, millis) }
    fun revokeWorkspaceDev() = synchronized(mutex) { workspace = null }
    fun revokeBookmarksDev() = synchronized(mutex) { bookmark = null }
    private fun valid(g: Grant?, action: BetaBookmarkAction) =
        g != null && !closed && foreground && g.session == session && g.phase == phase &&
            g.action == action && (System.nanoTime() - g.issued) in 0L until g.lifetime
    fun execute(action: BetaBookmarkAction) = executeInternal(action) {}
    internal fun executeForTest(action: BetaBookmarkAction, fault: (Edge) -> Unit) = executeInternal(action, fault)
    private fun executeInternal(action: BetaBookmarkAction, fault: (Edge) -> Unit): BetaBookmarkResult {
        val pair = synchronized(mutex) {
            if (running || !valid(workspace, action) || !valid(bookmark, action)) return BetaBookmarkResult.Denied
            running = true
            workspace to bookmark
        }
        fun current() = synchronized(mutex) {
            if (workspace !== pair.first || bookmark !== pair.second ||
                !valid(workspace, action) || !valid(bookmark, action)) throw Revoked()
        }
        var commitAttempted = false
        var result: BetaBookmarkResult = BetaBookmarkResult.Unavailable
        return try {
            current()
            BetaGenesisMaterialAdmission.borrowBookmarksAndroidDev(platform, gate) { scope ->
                check(scope.evidence == phase); current()
                val commit = ProductChatCommitFence { write ->
                    fault(Edge.BEFORE_COMMIT)
                    synchronized(mutex) {
                        current(); scope.requireLive(); current()
                        check(action is BetaBookmarkAction.Mutation && !action.recoveryOnly && !commitAttempted)
                        commitAttempted = true
                        write()
                    }
                    fault(Edge.AFTER_COMMIT)
                }
                result = scope.execute(action, ::current, commit)
                current()
            }
            current()
            result
        } catch (_: Revoked) {
            if (commitAttempted) BetaBookmarkResult.Unknown else BetaBookmarkResult.Denied
        } catch (_: Exception) {
            if (commitAttempted || (action is BetaBookmarkAction.Mutation && action.recoveryOnly)) BetaBookmarkResult.Unknown
            else BetaBookmarkResult.Unavailable
        } finally {
            synchronized(mutex) { running = false; workspace = null; bookmark = null }
        }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate) =
            BetaGenesisBookmarkDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
    }
}
