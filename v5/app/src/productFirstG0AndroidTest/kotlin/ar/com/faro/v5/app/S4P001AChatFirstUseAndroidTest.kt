package ar.com.faro.v5.app

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationSelectionResult
import ar.com.faro.v5.kernel.contracts.ConversationTimelineReadPort
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceEntry
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceReadPort
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSelectionPort
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSnapshot
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** New P0-01A delta only. Runs on a disposable API35 emulator, not the G15. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4P001AChatFirstUseAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()

    companion object {
        @Volatile private var acceptedMessage: String? = null
        @Volatile private var acceptedConversationCount: Int = -1
    }

    private val start = hasContentDescription("Empezar una conversación")

    @Test fun p0cA01FreshWorkspaceOffersActionOutsideDrawer() {
        expect(start and hasClickAction() and isEnabled())
        expect(hasText("Tu espacio para conversar con FARO"))
        expect(hasSetTextAction(), 0)
        assertEquals(0, realCount())
    }

    @Test fun p0cA02ExplicitCreationEnablesRealLocalMessage() {
        press(start and isEnabled())
        val editor = hasSetTextAction()
        rule.waitUntil(60_000) { count(editor) >= 1 }
        val message = "P0-01A local " + UUID.randomUUID().toString().take(8)
        rule.onAllNodes(editor)[count(editor)-1].performTextInput(message)
        press(hasText("Enviar") and hasClickAction() and isEnabled())
        expect(hasText(message))
        acceptedMessage = message
        acceptedConversationCount = realCount()
        assertEquals(1, acceptedConversationCount)
        expect(start, 0)
    }

    @Test fun p0cA03BusySelectionPreventsConcurrentCreation() {
        val calls = AtomicInteger(0)
        val release = CompletableDeferred<Unit>()
        val port = object : ConversationWorkspaceSelectionPort {
            override suspend fun createAndSelect(
                id: ConversationId, atMillis: Long, key: IdempotencyKey
            ): ConversationSelectionResult {
                calls.incrementAndGet()
                release.await()
                return ConversationSelectionResult.Saved(
                    ConversationWorkspaceSnapshot(
                        listOf(ConversationWorkspaceEntry(id, "Prueba aislada", atMillis)), id
                    ), false
                )
            }
            override suspend fun select(id: ConversationId, key: IdempotencyKey):
                ConversationSelectionResult = ConversationSelectionResult.Rejected
        }
        // Wait until the Activity has finished its asynchronous real host admission.
        // Otherwise onResume may replace the synthetic test composition.
        expect(hasContentDescription("Abrir menú") and hasClickAction())
        showSyntheticEmpty(port)
        press(start and isEnabled())
        rule.waitUntil(60_000) { calls.get() == 1 }
        rule.onNode(start).assertIsNotEnabled()
        // A second attempted gesture, whether rejected by semantics or ignored, cannot write.
        runCatching { rule.onNode(start).performClick() }
        assertEquals(1, calls.get())
        release.complete(Unit)
        expect(start, 0)
        assertEquals(1, calls.get())
    }

    @Test fun p0cA04UnavailableOrNoPortFailsClosed() {
        expect(hasContentDescription("Abrir menú") and hasClickAction())
        rule.activityRule.scenario.onActivity { activity ->
            FaroV5SurfaceHost.install(
                activity = activity,
                workspaceReadPort = ConversationWorkspaceReadPort {
                    throw SecurityException("Synthetic denied read")
                },
                timelineReadPort = ConversationTimelineReadPort { null },
                s4NavigationMode = true,
            )
        }
        expect(hasText("No se pudieron cargar las conversaciones."))
        expect(start, 0)
        showSyntheticEmpty(null)
        expect(start)
        rule.onNode(start).assertIsNotEnabled()
        expect(hasSetTextAction(), 0)
    }

    @Test fun p0cA05ModuleReturnAndRecreationDoNotMultiplyChats() {
        val original = requireNotNull(acceptedMessage) { "P0-01A02 must run first" }
        expect(hasText(original))
        val before = realCount()
        assertEquals(acceptedConversationCount, before)
        val title = activeTitle()
        openRoot("Inicio")
        press(hasContentDescription("Abrir menú") and hasClickAction())
        val entry = hasText(title) and hasClickAction()
        rule.waitUntil(60_000) { count(entry) >= 1 }
        rule.onAllNodes(entry)[0].performClick()
        expect(hasText(original))
        assertEquals(before, realCount())
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        expect(hasText(original))
        rule.activityRule.scenario.recreate()
        expect(hasText(original))
        assertEquals(before, realCount())
    }

    @Test fun p0cA06TwoHundredPercentFontKeepsActionAccessible() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("settings put system font_scale 2.0").close()
        try {
            rule.activityRule.scenario.recreate()
            expect(hasContentDescription("Abrir menú") and hasClickAction())
            showSyntheticEmpty(object : ConversationWorkspaceSelectionPort {
                override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey):
                    ConversationSelectionResult = ConversationSelectionResult.Rejected
                override suspend fun select(id: ConversationId, key: IdempotencyKey):
                    ConversationSelectionResult = ConversationSelectionResult.Rejected
            })
            expect(start and isEnabled())
            rule.onNode(start).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            expect(hasSetTextAction(), 0)
        } finally {
            automation.executeShellCommand("settings put system font_scale 1.0").close()
        }
    }

    private fun showSyntheticEmpty(selection: ConversationWorkspaceSelectionPort?) {
        rule.activityRule.scenario.onActivity { activity ->
            FaroV5SurfaceHost.install(
                activity = activity,
                workspaceReadPort = ConversationWorkspaceReadPort {
                    ConversationWorkspaceSnapshot(emptyList(), null)
                },
                timelineReadPort = ConversationTimelineReadPort { null },
                selectionPort = selection,
                s4NavigationMode = true,
            )
        }
    }

    private fun realSession(): FaroV5V2CoreDevAuthority.Session {
        var result: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { activity ->
            val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            field.isAccessible = true
            result = field.get(activity) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(result) { "Canonical product owner session not open" }
    }

    private fun realCount(): Int = runBlocking(Dispatchers.IO) {
        realSession().workspaceReadPort.readSnapshot().conversations.size
    }

    private fun activeTitle(): String {
        val session = realSession()
        return runBlocking(Dispatchers.IO) {
            val snap = session.workspaceReadPort.readSnapshot()
            snap.conversations.single { it.id == snap.activeConversationId }.title
        }
    }

    private fun openRoot(name: String) {
        press(hasContentDescription("Abrir menú") and hasClickAction())
        press(hasText(name) and hasClickAction())
    }

    private fun count(matcher: SemanticsMatcher): Int =
        rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher, countWanted: Int = 1) {
        rule.waitUntil(60_000) { runCatching { count(matcher) == countWanted }.getOrDefault(false) }
    }

    private fun press(matcher: SemanticsMatcher) {
        rule.waitUntil(60_000) { runCatching { count(matcher) == 1 }.getOrDefault(false) }
        rule.onNode(matcher).performClick()
    }
}
