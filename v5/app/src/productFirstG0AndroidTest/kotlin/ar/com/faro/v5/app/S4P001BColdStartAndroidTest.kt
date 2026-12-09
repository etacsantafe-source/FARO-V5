package ar.com.faro.v5.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.kernel.contracts.ConversationDraftSaveRequest
import ar.com.faro.v5.kernel.contracts.ConversationDraftWriteResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Real isolated DEV host; ordered cases intentionally retain the canonical Workspace fixture. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4P001BColdStartAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val start = hasContentDescription("Empezar una conversación") and isEnabled()
    private val menu = hasContentDescription("Abrir menú")

    @Test fun p0bA01VirginRequiresGestureAndSavesRealDraft() {
        mounted()
        assertTrue(snapshot().conversations.isEmpty())
        rule.waitUntil(45_000) { rule.onAllNodes(start).fetchSemanticsNodes().size == 1 }
        rule.onNode(start).performClick()
        rule.waitUntil(45_000) { snapshot().activeConversationId != null }
        val first = requireNotNull(snapshot().activeConversationId)
        assertEquals(1, snapshot().conversations.size)
        val s = session()
        runBlocking(Dispatchers.IO) {
            val original = requireNotNull(s.composerPort.read(first))
            assertTrue(s.composerPort.save(ConversationDraftSaveRequest(first, original.authorityToken,
                original.revision, "Borrador durable D08", IdempotencyKey("p0b-fixture-draft")))
                is ConversationDraftWriteResult.Saved)
        }
    }

    @Test fun p0bA02ColdActivityDoesNotReuseDraftAndResumeKeepsSelection() {
        mounted()
        val initial = snapshot()
        val started = requireNotNull(initial.activeConversationId)
        assertEquals(2, initial.conversations.size)
        val old = initial.conversations.single { it.id != started }.id
        assertEquals("Borrador durable D08", draft(old))
        assertEquals("", draft(started))
        val s = session()
        runBlocking(Dispatchers.IO) { s.selectionPort.select(old, IdempotencyKey("p0b-select-old")) }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        mounted()
        assertEquals(old, snapshot().activeConversationId)
        rule.activityRule.scenario.recreate()
        mounted()
        assertEquals(old, snapshot().activeConversationId)
        assertEquals(2, snapshot().conversations.size)
        assertEquals("Borrador durable D08", draft(old))
    }

    @Test fun p0bA03NewActivityReusesNewestEmptyWithoutDuplicate() {
        mounted()
        val now = snapshot()
        assertEquals(2, now.conversations.size)
        val selected = requireNotNull(now.activeConversationId)
        assertEquals("", draft(selected))
        assertEquals("Borrador durable D08", draft(now.conversations.single { it.id != selected }.id))
    }

    private fun mounted() {
        rule.waitUntil(60_000) { rule.onAllNodes(menu).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var result: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { activity ->
            val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            field.isAccessible = true
            result = field.get(activity) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(result)
    }

    private fun snapshot() = session().let { s -> runBlocking(Dispatchers.IO) { s.workspaceReadPort.readSnapshot() } }
    private fun draft(id: ConversationId) = session().let { s -> runBlocking(Dispatchers.IO) { s.composerPort.read(id)?.text } }
}
