package ar.com.faro.v5.app

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.kernel.contracts.ConversationDraftSaveRequest
import ar.com.faro.v5.kernel.contracts.ConversationDraftWriteResult
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P002ACoverageAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and isEnabled()
    private val start = hasContentDescription("Empezar una conversación") and isEnabled()
    private val emptyCoverage = "Sin fuentes habilitadas"
    private val sample = "Borrador local de la prueba de cobertura"

    @Test fun productShowsUnavailableInHomeAndChatWithoutProvisionOrDataLoss() {
        mounted()
        rule.waitUntil(45_000) {
            rule.onAllNodes(start).fetchSemanticsNodes().size == 1 ||
                rule.onAllNodesWithText(emptyCoverage).fetchSemanticsNodes().size == 1
        }
        if (rule.onAllNodes(start).fetchSemanticsNodes().size == 1) rule.onNode(start).performClick()
        awaitChatCoverage()
        val initial = session()
        val chat = runBlocking(Dispatchers.IO) {
            val chat = checkNotNull(initial.workspaceReadPort.readSnapshot().activeConversationId)
            val old = checkNotNull(initial.composerPort.read(chat))
            val result = initial.composerPort.save(ConversationDraftSaveRequest(
                chat, old.authorityToken, old.revision, sample, IdempotencyKey("p002a-coverage-synthetic-draft"),
            ))
            assertTrue(result is ConversationDraftWriteResult.Saved)
            chat
        }
        val beforeLeaving = runBlocking(Dispatchers.IO) { initial.workspaceReadPort.readSnapshot() }
        assertNoUnsupportedControls()
        openHome()
        rule.onNodeWithText(emptyCoverage).assertIsDisplayed()
        assertNoUnsupportedControls()
        // Inicio is a root, not a subpage pushed above Chat. Reopen the existing row.
        rule.onNode(menu).performClick()
        val savedChat = hasText("Nuevo chat") and hasClickAction() and
            !hasContentDescription("Crear una conversación nueva")
        rule.waitUntil(45_000) { rule.onAllNodes(savedChat).fetchSemanticsNodes().size == 1 }
        rule.onNode(savedChat).performScrollTo().performClick()
        awaitChatCoverage()
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        mounted()
        awaitChatCoverage()
        rule.activityRule.scenario.recreate()
        mounted()
        awaitChatCoverage()
        val after = session()
        runBlocking(Dispatchers.IO) {
            assertEquals(beforeLeaving, after.workspaceReadPort.readSnapshot())
            assertEquals(chat, after.workspaceReadPort.readSnapshot().activeConversationId)
            assertEquals(sample, after.composerPort.read(chat)?.text)
        }
        rule.activityRule.scenario.onActivity {
            @Suppress("DEPRECATION")
            val launchables = it.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(it.packageName),
                PackageManager.MATCH_ALL,
            ).map { row -> row.activityInfo.name }
            assertEquals(listOf(FaroV5ProductFirstDevActivity::class.java.name), launchables)
            val files = it.noBackupFilesDir.list()?.toList().orEmpty()
            assertFalse(files.any { name -> name.startsWith("faro-p2-sql16-") ||
                name.startsWith("faro-w09-synthetic-enrollment") })
            assertFalse(it.assets.list("")?.any { name ->
                name.startsWith("faro-w09-synthetic-dev-enrollment")
            } ?: true)
        }
    }

    @Test fun defaultHostWithoutOptInLeavesExistingPresentationUnchanged() {
        mounted()
        // Reuse the same Activity and slot, but exercise the unchanged default host binding.
        rule.activityRule.scenario.onActivity { FaroV5SurfaceHost.install(it) }
        mounted()
        openHome()
        rule.onNodeWithText(emptyCoverage).assertDoesNotExist()
        assertNoUnsupportedControls()
    }

    private fun openHome() {
        rule.onNode(menu).performClick()
        val item = hasText("Inicio") and hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(item).fetchSemanticsNodes().size == 1 }
        rule.onNode(item).performClick()
        val unavailable = hasContentDescription("Pendientes: No disponible")
        rule.waitUntil(45_000) { rule.onAllNodes(unavailable).fetchSemanticsNodes().size == 1 }
        rule.onNode(unavailable).assertIsDisplayed()
        for (label in listOf("Avisos", "Actividad reciente", "Guardados"))
            rule.onNodeWithContentDescription("$label: No disponible").assertExists()
    }

    private fun assertNoUnsupportedControls() {
        val action = hasText("Consultar Radar", substring = true) or
            hasText("Radar de Finanzas", substring = true) or
            hasText("Elegir fuentes sintéticas")
        rule.onNode(action).assertDoesNotExist()
        rule.onNodeWithText("Sin hallazgos", substring = true).assertDoesNotExist()
    }

    private fun awaitChatCoverage() = rule.waitUntil(45_000) {
        rule.onAllNodesWithText("Chat").fetchSemanticsNodes().isNotEmpty() &&
            rule.onAllNodesWithContentDescription("Pendientes: No disponible").fetchSemanticsNodes().isEmpty() &&
            rule.onAllNodesWithText(emptyCoverage).fetchSemanticsNodes().size == 1
    }

    private fun mounted() = rule.waitUntil(60_000) {
        try {
            rule.onAllNodes(menu).fetchSemanticsNodes().size == 1
        } catch (error: IllegalStateException) {
            // Native opening/closing status can briefly precede installation of Compose.
            if (error.message?.startsWith("No compose hierarchies found in the app") != true) throw error
            false
        }
    }

    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var active: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { activity ->
            val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            field.isAccessible = true
            active = field.get(activity) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(active)
    }
}
