package ar.com.faro.v5.workspace

import ar.com.faro.v5.kernel.contracts.*
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConversationColdStartPolicyTest {
    @TempDir lateinit var root: Path
    private val path get() = root.resolve("workspace.db").toString()
    private val fence = ProductChatCommitFence { it() }
    private fun id(value: String) = ConversationId(value)
    private fun key(value: String) = IdempotencyKey(value)
    private fun launch(s: ConversationWorkspaceStore, proposed: String, request: String = proposed,
                       stamp: String = "generation:1", witness: ProductChatCommitFence = fence) =
        s.openProductChat(id(proposed), 1, key("cold-$request"), stamp, witness)

    private fun create(s: ConversationWorkspaceStore, value: String, at: Long) {
        assertTrue(s.create(WorkspaceCreateRequest(ConversationWorkspaceEntry(id(value), value, at),
            s.snapshot().revision, key("create-$value"))) is WorkspaceWriteResult.Committed)
    }

    private fun change(s: ConversationWorkspaceStore, command: ConversationWorkspaceIntent, tag: String) {
        assertTrue(s.transition(WorkspaceTransitionRequest(command, s.snapshot().revision, key(tag)))
            is WorkspaceWriteResult.Committed)
    }

    private fun draft(s: ConversationWorkspaceStore, value: String): ConversationDraftSnapshot {
        val d = s.draftSnapshot(id(value))!!
        return (s.saveDraft(ConversationDraftSaveRequest(id(value), d.authorityToken, d.revision,
            "Guardado $value", key("draft-$value"))) as ConversationDraftWriteResult.Saved).snapshot
    }

    private fun request(d: ConversationDraftSnapshot, value: String) = ConversationDraftSendRequest(
        ConversationDraftSendCandidate(id(value), d.authorityToken, d.revision, d.text),
        ConversationMessageId("message-$value"), ConversationTurnId("turn-$value"), 2, key("send-$value"),
    )

    @Test fun virginLeavesExplicitFirstUseUnchanged() {
        ConversationWorkspaceStore(path).use { s ->
            val before = s.snapshot()
            assertNull((launch(s, "new") as ConversationSelectionResult.Saved).snapshot.activeConversationId)
            assertEquals(before, s.snapshot())
            assertTrue(s.createProductChat(id("explicit"), 2, key("gesture"), fence) is ConversationSelectionResult.Saved)
            assertEquals(id("explicit"), s.snapshot().workspace.activeConversationId)
        }
    }

    @Test fun recentDraftCreatesNewDespiteOlderActiveEmptyAndSurvivesReopen() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "old", 10)
            create(s, "recent", 20)
            change(s, ConversationWorkspaceIntent.Activate(id("old")), "old-active")
            draft(s, "recent")
            val opened = launch(s, "new") as ConversationSelectionResult.Saved
            assertEquals(id("new"), opened.snapshot.activeConversationId)
            assertEquals(3, opened.snapshot.conversations.size)
            assertEquals("Guardado recent", s.draftSnapshot(id("recent"))!!.text)
        }
        ConversationWorkspaceStore(path).use { s ->
            val reopened = launch(s, "other-launch") as ConversationSelectionResult.Saved
            assertEquals(id("new"), reopened.snapshot.activeConversationId)
            assertEquals(3, reopened.snapshot.conversations.size)
            assertEquals("Guardado recent", s.draftSnapshot(id("recent"))!!.text)
        }
    }

    @Test fun newestIncludesPinnedAndExcludesArchiveWithStableTie() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "old", 10)
            create(s, "a-pin", 20)
            create(s, "z-tie", 20)
            create(s, "archive", 99)
            change(s, ConversationWorkspaceIntent.Activate(id("old")), "old-active")
            change(s, ConversationWorkspaceIntent.SetPinned(id("a-pin"), true), "pin")
            change(s, ConversationWorkspaceIntent.SetArchived(id("archive"), true), "archive")
            val selected = launch(s, "unused") as ConversationSelectionResult.Saved
            assertEquals(id("a-pin"), selected.snapshot.activeConversationId)
            assertEquals(4, selected.snapshot.conversations.size)
        }
    }

    @Test fun sendPromotesOlderChatExactlyOnceAndAgainstAClockReversal() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "old", 10)
            create(s, "future", Long.MAX_VALUE - 10)
            val send = request(draft(s, "old"), "old")
            assertFalse((s.sendProductDraft(send, fence) as ConversationTimelineWriteResult.Saved).replayed)
            val after = s.snapshot()
            assertEquals(id("old"), ConversationWorkspaceProjector.newestUnarchived(after.workspace)?.id)
            assertTrue((s.sendProductDraft(send, fence) as ConversationTimelineWriteResult.Saved).replayed)
            assertEquals(after, s.snapshot())
            // Its real accepted message makes the newest ineligible, regardless of the old active chat.
            assertEquals(id("new"), (launch(s, "new") as ConversationSelectionResult.Saved).snapshot.activeConversationId)
        }
    }

    @Test fun replayRecognizesOnlyOriginalIntentAndNeverOverridesLaterSelection() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "old", 10)
            create(s, "recent", 20)
            assertEquals(id("recent"), (launch(s, "new") as ConversationSelectionResult.Saved).snapshot.activeConversationId)
            change(s, ConversationWorkspaceIntent.Activate(id("old")), "manual-active")
            val before = s.snapshot()
            val replay = launch(s, "new") as ConversationSelectionResult.Saved
            assertTrue(replay.replayed)
            assertEquals(id("old"), replay.snapshot.activeConversationId)
            assertEquals(ConversationSelectionResult.IdentityConflict, launch(s, "new", stamp = "generation:2"))
            assertEquals(before, s.snapshot())
        }
    }

    @Test fun revocationAtCommitRollsBackSelectionCreationAndReceipt() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "recent", 20)
            draft(s, "recent")
            val before = s.snapshot()
            assertThrows(SecurityException::class.java) {
                launch(s, "new", witness = ProductChatCommitFence { throw SecurityException("revoked") })
            }
            assertEquals(before, s.snapshot())
            val valid = launch(s, "new") as ConversationSelectionResult.Saved
            assertFalse(valid.replayed)
            assertEquals(id("new"), valid.snapshot.activeConversationId)
        }
    }

    @Test fun overlappingIntentsDoNotCreateTwoEmptyChats() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "recent", 20)
            draft(s, "recent")
            val pool = Executors.newFixedThreadPool(2)
            try {
                val jobs = listOf("one", "two").map { v -> pool.submit(Callable {
                    launch(s, v) as ConversationSelectionResult.Saved
                }) }
                val ids = jobs.map { it.get(10, TimeUnit.SECONDS).snapshot.activeConversationId }
                assertEquals(1, ids.toSet().size)
                assertEquals(2, s.snapshot().workspace.conversations.size)
            } finally {
                pool.shutdownNow()
            }
        }
    }

    @Test fun legacyDoesNotPromoteOrderOrEnableColdSelection() {
        ConversationWorkspaceStore(path).use { s ->
            create(s, "old", 10)
            create(s, "recent", 20)
            val send = request(draft(s, "old"), "old")
            assertTrue(s.sendCommittedDraft(send) is ConversationTimelineWriteResult.Saved)
            assertEquals(10L, s.snapshot().workspace.conversations.single { it.id == id("old") }.lastActivityEpochMillis)
            assertEquals(id("recent"), ConversationWorkspaceProjector.newestUnarchived(s.snapshot().workspace)?.id)
            create(s, "legacy-active", 15)
            change(s, ConversationWorkspaceIntent.Activate(id("legacy-active")), "manual-active")
            assertTrue(call { s.createAndSelect(id("ignored"), 22, key("legacy-new")) } is ConversationSelectionResult.Saved)
            assertEquals(id("legacy-active"), s.snapshot().workspace.activeConversationId)
            assertEquals(3, s.snapshot().workspace.conversations.size)
        }
    }

    private fun <T> call(action: suspend () -> T): T {
        var result: Result<T>? = null
        action.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return requireNotNull(result).getOrThrow()
    }
}
