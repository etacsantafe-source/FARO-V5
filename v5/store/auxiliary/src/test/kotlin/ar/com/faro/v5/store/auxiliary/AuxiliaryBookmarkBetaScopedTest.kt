package ar.com.faro.v5.store.auxiliary

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** Differential owner-oracle tests; native root witness itself is tested on Android. */
class AuxiliaryBookmarkBetaScopedTest {
    @TempDir lateinit var root: Path
    private val source1 = BookmarkTarget(ConversationId("chat1"), ConversationMessageId("msg1"), "generation", "token")
    private val source2 = BookmarkTarget(ConversationId("chat2"), ConversationMessageId("msg2"), "generation", "token")
    private val read = BookmarkReadRequest("generation", "token", limit = 1)
    private fun add(source: BookmarkTarget, id: String, revision: Long) =
        BookmarkMutationRequest("generation", "token", revision, IdempotencyKey("key-$id"), BookmarkMutation.Add(BookmarkMetadata(BookmarkId(id), source)))
    private class Authority : RequestScopedBookmarkAuthorityGate {
        var live = true
        var allowed: Set<BookmarkTarget> = emptySet()
        var exact: BookmarkMutationRequest? = null
        override fun isScopeActive(generationId: String, authorityToken: String) =
            live && generationId == "generation" && authorityToken == "token"
        override fun isTargetAvailable(target: BookmarkTarget) = live && target in allowed
        override fun isMutationAuthorized(request: BookmarkMutationRequest, resolvedTarget: BookmarkTarget?) =
            live && request == exact && (resolvedTarget == null || resolvedTarget in allowed)
    }
    private fun withStore(body: (AuxiliaryBookmarkStore, Authority) -> Unit) {
        val file = root.resolve("aux.db").toString()
        AuxiliaryDeliveryStore.open(file).close()
        BundledSQLiteDriver().open(file).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            val a = Authority().also { it.allowed = setOf(source1, source2) }
            body(AuxiliaryBookmarkStore(db, Any(), SingleProcessMaterialWriteGate(), a, { true }), a)
        }
    }
    private val commit = ProductChatCommitFence { it() }

    @Test fun strictReadDoesNotLeakLookaheadAfterRevocation() = withStore { s,a ->
        val first = add(source1,"a",0); a.exact = first
        assertEquals(BookmarkMutationResult.Saved(1,false), s.mutateBeta(first,commit))
        val second = add(source2,"b",1); a.exact = second
        assertEquals(BookmarkMutationResult.Saved(2,false),s.mutateBeta(second,commit))
        assertTrue((s.readBeta(read).first as BookmarkReadResult.Available).page.hasMore)
        a.allowed = setOf(source1)
        assertEquals(BookmarkReadResult.Unavailable,s.readBeta(read).first)
    }
    @Test fun fenceRevokeRollsBackItemRevisionReceipt() = withStore { s,a ->
        val action=add(source1,"a",0); a.exact=action
        assertThrows(IllegalStateException::class.java) {
            s.mutateBeta(action,ProductChatCommitFence { a.live=false; it() })
        }
        a.live=true
        assertEquals(BookmarkMutationResult.Unavailable,s.reconcileBeta(action))
        val (page,revision)=s.readBeta(read)
        assertEquals(0L,revision)
        assertTrue((page as BookmarkReadResult.Available).page.bookmarks.isEmpty())
    }
    @Test fun exactReceiptRecoveryNeverCreatesMissingOrChangedRequest() = withStore { s,a ->
        val action=add(source1,"a",0); a.exact=action
        assertEquals(BookmarkMutationResult.Unavailable,s.reconcileBeta(action))
        assertThrows(IllegalStateException::class.java) {
            s.mutateBeta(action,ProductChatCommitFence { it(); error("lost acknowledgement") })
        }
        assertEquals(BookmarkMutationResult.Saved(1,true),s.reconcileBeta(action))
        val changed=action.copy(mutation=BookmarkMutation.Add(BookmarkMetadata(BookmarkId("b"),source2)))
        a.exact=changed
        assertEquals(BookmarkMutationResult.IdentityConflict,s.reconcileBeta(changed))
        assertEquals(1L,s.readBeta(read).second)
        a.allowed=emptySet(); a.exact=action
        assertEquals(BookmarkMutationResult.Unavailable,s.reconcileBeta(action))
    }
}
