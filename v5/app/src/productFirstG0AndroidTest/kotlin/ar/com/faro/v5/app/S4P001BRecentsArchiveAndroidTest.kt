package ar.com.faro.v5.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspaceCreateRequest
import ar.com.faro.v5.workspace.WorkspaceTransitionRequest
import ar.com.faro.v5.workspace.WorkspaceWriteResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P001BRecentsArchiveAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and isEnabled()
    private val archive = ConversationId("case-archived")
    private val old = ConversationId("case-1")
    private val recent = ConversationId("case-9")
    private val draft = "Borrador guardado del archivado"
    private val history = "Mensaje previo del archivado"

    @Test fun drawerRestoresCanonicalChatWithoutSelectingAtLargeFont() {
        mounted()
        rule.activityRule.scenario.onActivity {
            assertTrue("expected system font size 200%", it.resources.configuration.fontScale >= 1.99f)
        }
        val previousPort = session().selectionPort as ProductConversationRestorePort
        val original = seed(session())
        rule.activityRule.scenario.recreate()
        mounted()
        val stale = runBlocking(Dispatchers.IO) {
            runCatching { previousPort.restoreArchived(archive, IdempotencyKey("stale-fixture")) }
        }
        assertTrue("old host session must deny restore", stale.exceptionOrNull() is IllegalStateException)
        assertEquals(original, snapshot().conversations.single { it.id == archive })
        openDrawer()
        rule.onNodeWithText("Fijados").assertExists()
        rule.onNodeWithText("Recientes").assertExists()
        rule.onNodeWithText("Chat fijado").assertExists()
        // One accessible label each, seven ordinary rows, the pin does not consume a slot.
        for (i in 3..9) rule.onNodeWithText("Chat $i").assertExists()
        rule.onNodeWithText("Chat 1").assertDoesNotExist()
        rule.onNodeWithText("Chat 2").assertDoesNotExist()
        rule.onNodeWithText("Chat archivado · Archivado").assertDoesNotExist()

        fun expand() = rule.onNodeWithText("Ver todos…").performScrollTo().performClick()
        expand()
        rule.onNodeWithText("Chat 1").assertExists()
        rule.onNodeWithText("Chat 2").assertExists()
        rule.onNodeWithText("Chat archivado · Archivado").assertIsNotEnabled()
        rule.onNodeWithText("Ocultar anteriores").performScrollTo().performClick()
        rule.onNodeWithText("Chat archivado · Archivado").assertDoesNotExist()
        expand()

        rule.onNodeWithText("Chat 1").performScrollTo().performClick()
        rule.waitUntil(45_000) { snapshot().activeConversationId == old }
        rule.waitUntil(45_000) {
            rule.onAllNodesWithText("Borrador del anterior").fetchSemanticsNodes().isNotEmpty()
        }
        openDrawer()
        if (rule.onAllNodesWithText("Ver todos…").fetchSemanticsNodes().isNotEmpty()) expand()

        val restore = rule.onNodeWithContentDescription("Desarchivar Chat archivado")
        restore.performScrollTo().assertIsEnabled().performClick()
        rule.waitUntil(45_000) { snapshot().conversations.any { it.id == archive && !it.archived } }
        val after = snapshot()
        assertEquals(old, after.activeConversationId)
        assertEquals(original.copy(archived = false), after.conversations.single { it.id == archive })
        assertEquals(11, after.conversations.size)
        rule.waitUntil(45_000) {
            rule.onAllNodesWithContentDescription("Desarchivar Chat archivado").fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithText("Chat archivado").performScrollTo().performClick()
        rule.waitUntil(45_000) { snapshot().activeConversationId == archive }
        rule.waitUntil(45_000) {
            rule.onAllNodesWithText(draft).fetchSemanticsNodes().isNotEmpty()
        }
        runBlocking(Dispatchers.IO) {
            val s = session()
            assertEquals(draft, s.composerPort.read(archive)?.text)
            assertEquals(listOf(history), s.timelineReadPort.readTimeline(archive)?.messages?.map { it.text })
        }
    }

    private fun openDrawer() {
        rule.waitUntil(45_000) { rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 }
        rule.onNode(menu).performClick()
        rule.waitUntil(45_000) { rule.onAllNodesWithText("Fijados").fetchSemanticsNodes().size == 1 }
    }

    private fun mounted() = rule.waitUntil(60_000) { rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 }

    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var live: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { activity ->
            val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            field.isAccessible = true
            live = field.get(activity) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(live)
    }

    private fun snapshot(): ConversationWorkspaceSnapshot {
        val s = session()
        return runBlocking(Dispatchers.IO) { s.workspaceReadPort.readSnapshot() }
    }

    // Test-only fixture reaches the same canonical owner as the UI, not a fake port or direct SQL.
    private fun seed(s: FaroV5V2CoreDevAuthority.Session): ConversationWorkspaceEntry = runBlocking(Dispatchers.IO) {
        assertTrue(s.selectionPort is ProductConversationRestorePort)
        assertTrue(s.workspaceReadPort.readSnapshot().conversations.isEmpty())
        val field = s.javaClass.getDeclaredField("graph").apply { isAccessible = true }
        val store = checkNotNull((field.get(s) as FaroV5GenerationStoreGraph).workspace)
        val create = store.javaClass.methods.single {
            it.parameterTypes.contentEquals(arrayOf(WorkspaceCreateRequest::class.java, ProductChatCommitFence::class.java))
        }
        val transition = store.javaClass.methods.single {
            it.parameterTypes.contentEquals(arrayOf(WorkspaceTransitionRequest::class.java))
        }
        fun add(id: ConversationId, title: String, millis: Long) {
            assertTrue(create.invoke(store, WorkspaceCreateRequest(
                ConversationWorkspaceEntry(id, title, millis), store.snapshot().revision,
                IdempotencyKey("fixture-create-${id.value}"),
            ), null) is WorkspaceWriteResult.Committed)
        }
        fun update(intent: ConversationWorkspaceIntent, tag: String) {
            assertTrue(transition.invoke(store, WorkspaceTransitionRequest(intent, store.snapshot().revision,
                IdempotencyKey(tag))) is WorkspaceWriteResult.Committed)
        }
        suspend fun save(id: ConversationId, text: String, tag: String): ConversationDraftSnapshot {
            val prev = checkNotNull(s.composerPort.read(id))
            return (s.composerPort.save(ConversationDraftSaveRequest(
                id, prev.authorityToken, prev.revision, text, IdempotencyKey(tag),
            )) as ConversationDraftWriteResult.Saved).snapshot
        }
        add(archive, "Chat archivado", 1L)
        val seedDraft = save(archive, history, "fixture-history")
        assertTrue(s.composerPort.sendDraft(ConversationDraftSendRequest(
            ConversationDraftSendCandidate(archive, seedDraft.authorityToken, seedDraft.revision, seedDraft.text),
            ConversationMessageId("case-history"), ConversationTurnId("case-history-turn"), 2L,
            IdempotencyKey("fixture-send"),
        )) is ConversationTimelineWriteResult.Saved)
        save(archive, draft, "fixture-durable")
        update(ConversationWorkspaceIntent.SetArchived(archive, true), "fixture-archive")
        for (i in 1..9) add(ConversationId("case-$i"), "Chat $i", 100L + i)
        val pin = ConversationId("case-pin")
        add(pin, "Chat fijado", 1000L)
        update(ConversationWorkspaceIntent.SetPinned(pin, true), "fixture-pin")
        save(old, "Borrador del anterior", "fixture-old-draft")
        assertTrue(s.selectionPort.select(recent, IdempotencyKey("fixture-select")) is ConversationSelectionResult.Saved)
        val state = s.workspaceReadPort.readSnapshot()
        val projection = ConversationWorkspaceProjector.project(state)
        assertEquals((9 downTo 3).map { ConversationId("case-$it") }, projection.recent.map { it.id })
        assertEquals(listOf(pin), projection.pinned.map { it.id })
        assertEquals(11, projection.allConversations.map { it.id }.toSet().size)
        state.conversations.single { it.id == archive }
    }
}
