package ar.com.faro.v5.workspace

import ar.com.faro.v5.kernel.contracts.*
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConversationRestoreProductTest {
    @TempDir lateinit var root: Path
    private val file get() = root.resolve("drawer-workspace.db").toString()
    private val live = ProductChatCommitFence { it() }
    private fun id(raw: String) = ConversationId(raw)
    private fun key(raw: String) = IdempotencyKey(raw)
    private fun restore(s: ConversationWorkspaceStore, chat: String = "archive", intent: String = "restore",
                        stamp: String = "generation:1", fence: ProductChatCommitFence = live) =
        s.restoreProductArchivedChat(id(chat), key(intent), stamp, fence)

    private fun mutate(s: ConversationWorkspaceStore, intent: ConversationWorkspaceIntent, tag: String) =
        s.transition(WorkspaceTransitionRequest(intent, s.snapshot().revision, key(tag)))

    private fun seed(s: ConversationWorkspaceStore) {
        for ((i, name) in listOf("archive", "active", "archive-other").withIndex()) {
            assertTrue(s.create(WorkspaceCreateRequest(ConversationWorkspaceEntry(id(name), name, i.toLong()),
                s.snapshot().revision, key("create-$name"))) is WorkspaceWriteResult.Committed)
        }
        val first = checkNotNull(s.draftSnapshot(id("archive")))
        val saved = save(s, first, "historial", "history")
        assertTrue(s.sendCommittedDraft(ConversationDraftSendRequest(
            ConversationDraftSendCandidate(id("archive"), saved.authorityToken, saved.revision, saved.text),
            ConversationMessageId("msg-history"), ConversationTurnId("turn-history"), 3L, key("send-history"),
        )) is ConversationTimelineWriteResult.Saved)
        save(s, checkNotNull(s.draftSnapshot(id("archive"))), "borrador durable", "draft")
        assertTrue(mutate(s, ConversationWorkspaceIntent.Activate(id("active")), "select")
            is WorkspaceWriteResult.Committed)
        for (chat in listOf("archive", "archive-other"))
            assertTrue(mutate(s, ConversationWorkspaceIntent.SetArchived(id(chat), true), "hide-$chat")
                is WorkspaceWriteResult.Committed)
    }

    private fun save(s: ConversationWorkspaceStore, draft: ConversationDraftSnapshot, text: String, tag: String) =
        (s.saveDraft(ConversationDraftSaveRequest(id("archive"), draft.authorityToken,
            draft.revision, text, key(tag))) as ConversationDraftWriteResult.Saved).snapshot

    @Test fun restoresSameIdentityAndOnlyArchiveBitWithPersistentDraftAndHistory() {
        ConversationWorkspaceStore(file).use { s ->
            seed(s)
            val before = s.snapshot()
            val row = before.workspace.conversations.first { it.id == id("archive") }
            val restored = restore(s) as ConversationSelectionResult.Saved
            assertFalse(restored.replayed)
            assertEquals(before.workspace.copy(conversations = before.workspace.conversations.map {
                if (it.id == row.id) row.copy(archived = false) else it
            }), restored.snapshot)
            assertEquals(before.revision + 1, s.snapshot().revision)
        }
        ConversationWorkspaceStore(file).use { s ->
            assertEquals(id("active"), s.snapshot().workspace.activeConversationId)
            assertEquals("borrador durable", s.draftSnapshot(id("archive"))?.text)
            assertEquals(listOf("historial"), s.timelineSnapshot(id("archive"))?.messages?.map { it.text })
            assertTrue((restore(s) as ConversationSelectionResult.Saved).replayed)
        }
    }

    @Test fun bindsReceiptToChatAndFullGeneration() {
        ConversationWorkspaceStore(file).use { s ->
            seed(s)
            restore(s)
            val after = s.snapshot()
            assertTrue((restore(s) as ConversationSelectionResult.Saved).replayed)
            assertEquals(ConversationSelectionResult.IdentityConflict, restore(s, chat = "archive-other"))
            assertEquals(ConversationSelectionResult.IdentityConflict, restore(s, stamp = "generation:2"))
            assertEquals(after, s.snapshot())
        }
    }

    @Test fun rejectsAlreadyVisibleAndMissingWithoutConsumingIntent() {
        ConversationWorkspaceStore(file).use { s ->
            seed(s)
            val before = s.snapshot()
            assertEquals(ConversationSelectionResult.Rejected, restore(s, chat = "active"))
            assertEquals(ConversationSelectionResult.Rejected, restore(s, chat = "missing"))
            assertEquals(before, s.snapshot())
            assertFalse((restore(s) as ConversationSelectionResult.Saved).replayed)
        }
    }

    @Test fun revocationAtCommitRollsBackArchiveBitAndReceipt() {
        ConversationWorkspaceStore(file).use { s ->
            seed(s)
            val before = s.snapshot()
            assertThrows(SecurityException::class.java) {
                restore(s, fence = ProductChatCommitFence { throw SecurityException("test revocation") })
            }
            assertEquals(before, s.snapshot())
            assertFalse((restore(s) as ConversationSelectionResult.Saved).replayed)
        }
    }

    @Test fun ownerFailureAfterUpdateLeavesNoPartialRestore() {
        var fail = false
        ConversationWorkspaceStore(file, faultInjector = {
            if (fail && it == WorkspaceFaultPoint.AFTER_AUTHORITY_UPDATE) error("test fault")
        }).use { s ->
            seed(s)
            val before = s.snapshot()
            fail = true
            assertThrows(IllegalStateException::class.java) { restore(s) }
            assertEquals(before, s.snapshot())
            fail = false
            assertFalse((restore(s) as ConversationSelectionResult.Saved).replayed)
        }
    }

    @Test fun competingIntentsRestoreOnceAndDoNotBroadenLegacySelection() {
        ConversationWorkspaceStore(file).use { s ->
            seed(s)
            val legacy: ConversationWorkspaceSelectionPort = s
            assertFalse(legacy is ProductConversationRestorePort)
            assertEquals(WorkspaceWriteRejection.ARCHIVED_CONVERSATION,
                (mutate(s, ConversationWorkspaceIntent.Activate(id("archive")), "activate-hidden")
                    as WorkspaceWriteResult.Rejected).reason)
            val before = s.snapshot()
            val pool = Executors.newFixedThreadPool(2)
            try {
                val results = listOf("one", "two").map { tag -> pool.submit(Callable {
                    restore(s, intent = tag)
                }) }.map { it.get(10, TimeUnit.SECONDS) }
                assertEquals(1, results.count { it is ConversationSelectionResult.Saved && !it.replayed })
                assertEquals(1, results.count { it == ConversationSelectionResult.Rejected })
                assertEquals(before.revision + 1, s.snapshot().revision)
                assertEquals(before.workspace.activeConversationId, s.snapshot().workspace.activeConversationId)
            } finally { pool.shutdownNow() }
        }
    }
}
