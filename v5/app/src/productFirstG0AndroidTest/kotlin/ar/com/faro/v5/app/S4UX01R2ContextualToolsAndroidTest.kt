package ar.com.faro.v5.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click as tap
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.surface.FaroV5RadarUiPort
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** UX01-R2: only ProductFirst Chat Radar mounting changes, not owners, receipts or Apply.
 * API35 tests run against the real DEV launcher; synthetic review/expense ports
 * explicitly demonstrate presentation, not productive financial authority.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4UX01R2ContextualToolsAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction()
    private val editor = hasSetTextAction()
    private val noSources = hasText("Sin fuentes habilitadas")
    private val radarChat = hasText("Consultar Radar en Chat") and hasClickAction()

    @Test fun c01ChatHasTimelineComposerWithoutRadarPlaceholder() {
        prepareChat()
        assertApi()
        expect(editor)
        expect(noSources, 0)
        expect(radarChat, 0)
        expect(hasText("Enviar") and hasClickAction())
        expect(hasText("Consultar FARO"), 0)
    }

    @Test fun c02HomeRetainsRadarWithoutChatConsultation() {
        prepareChat()
        val before = snapshot()
        click(menu)
        click(hasText("Inicio") and hasClickAction())
        expect(hasText("Inicio") and hasTestTag("ux01-title"))
        expect(hasText("Radar"))
        assertEquals(before.activeConversationId, snapshot().activeConversationId)
        // The home control is not an automatic consultation.
        expect(hasText("Consultar Radar en Chat"), 0)
    }

    @Test fun c03SyntheticExpenseMountAndNativeNoticesStayVisible() {
        prepareChat()
        val canonical = snapshot()
        val id = requireNotNull(canonical.activeConversationId)
        val created = AtomicInteger()
        host(
            workspace = ConversationWorkspaceReadPort { canonical },
            expense = { chat, _ ->
                assertEquals(id, chat)
                created.incrementAndGet()
                LinearLayout(InstrumentationRegistry.getInstrumentation().targetContext).apply {
                    tag = "ux01-r2-expense"
                    orientation = LinearLayout.VERTICAL
                    addView(Button(context).apply {
                        tag = "ux01-r2-start"
                        text = "Iniciar gasto ficticio"
                        isEnabled = false
                    })
                    addView(TextView(context).apply {
                        tag = "ux01-r2-notice"
                        text = "Aviso: revisión pendiente en Finanzas"
                    })
                }
            },
        )
        rule.waitUntil(30_000) { nativeVisible("ux01-r2-expense") && nativeVisible("ux01-r2-notice") }
        assertTrue(created.get() >= 1)
        assertEquals("Aviso: revisión pendiente en Finanzas", nativeText("ux01-r2-notice"))
        expect(noSources, 0)
        expect(hasText("Cambios propuestos"), 0)
    }

    @Test fun c04PendingAndRecoveringReviewRemainOutsideRadar() {
        prepareChat()
        val canonical = snapshot()
        val id = requireNotNull(canonical.activeConversationId)
        val decide = AtomicInteger()
        val apply = AtomicInteger()
        val pending = ConversationPlanReviewSnapshot(
            id, "r2-pending", "synthetic-owner", 0,
            PlanFingerprint("r2-pending-fingerprint"), "Revisión sintética pendiente",
        )
        val unknown = ConversationPlanReviewSnapshot(
            id, "r2-unknown", "synthetic-owner", 0,
            PlanFingerprint("r2-unknown-fingerprint"), "Resultado incierto sintético",
            state = ConversationPlanReviewState.RECOVERING_UNKNOWN,
            transactionId = TransactionId("r2-unknown-transaction"),
        )
        host(
            workspace = ConversationWorkspaceReadPort { canonical },
            review = object : ConversationReviewPort {
                override suspend fun reviews(conversationId: ConversationId) =
                    if (conversationId == id) listOf(pending, unknown) else emptyList()
                override suspend fun decide(intent: ConversationPlanReviewIntent, idempotencyKey: IdempotencyKey):
                    ConversationReviewDecision {
                    decide.incrementAndGet()
                    return ConversationReviewDecision.Rejected
                }
            },
            apply = object : ConversationApplyRequestPort {
                override suspend fun request(context: ConversationPlanReviewContext): ConversationApplyHostOutcome {
                    apply.incrementAndGet()
                    return ConversationApplyHostOutcome.RecoveryRequired
                }
            },
        )
        expect(hasText("Pendiente de revisión"))
        expect(hasText("Verificando si los cambios se aplicaron"))
        expect(hasText("Revisar cambios") and hasClickAction())
        expect(hasText("Revisar estado") and hasClickAction())
        expect(noSources, 0)
        assertEquals(0, decide.get())
        assertEquals(0, apply.get())
    }

    @Test fun c05NewConversationDoesNotReintroduceChatRadar() {
        prepareChat()
        val before = snapshot()
        val first = requireNotNull(before.activeConversationId)
        // ProductFirst intentionally reuses an empty chat. Verify the canonical
        // precondition rather than requiring a fabricated new conversation ID.
        val empty = runBlocking(Dispatchers.IO) {
            session().timelineReadPort.readTimeline(first)?.messages?.isEmpty() == true &&
                session().composerPort.read(first)?.text?.isEmpty() == true
        }
        assertTrue("C05 requires an actual empty Workspace conversation", empty)
        val newChat = hasContentDescription("Crear una conversación nueva") and hasClickAction()
        click(menu)
        click(newChat)
        // A successful Saved result closes the modal drawer, even when Workspace
        // legitimately keeps the same ID. Waiting for the drawer prevents a
        // false positive from reading Workspace before the callback completes.
        rule.waitUntil(45_000) {
            runCatching {
                if (count(newChat) == 0) true
                else {
                    rule.onNode(newChat).assertIsNotDisplayed()
                    true
                }
            }.getOrDefault(false)
        }
        val reused = snapshot()
        assertEquals(first, reused.activeConversationId)
        assertEquals(before.conversations.size, reused.conversations.size)
        expect(editor)
        expect(noSources, 0)
        expect(radarChat, 0)
        expect(hasText("No se pudo seleccionar el chat."), 0)
        expect(hasText("El chat cambió. Revisá la selección."), 0)
        expect(hasText("No se pudo verificar. Reabrí FARO."), 0)

        // Change the genuine owner state through the real local composer.
        // ProductFirst uses EXPLICIT_CONSULT: Enviar cannot invoke remote IA.
        val localMessage = "UX01-R2 C05 local " + java.util.UUID.randomUUID().toString().take(8)
        rule.onNode(editor).performTextInput(localMessage)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        rule.waitUntil(60_000) {
            runCatching {
                runBlocking(Dispatchers.IO) {
                    session().timelineReadPort.readTimeline(first)?.messages?.any {
                        it.role == ConversationMessageRole.USER && it.text == localMessage &&
                            it.state == ConversationMessageState.ACCEPTED
                    } == true
                }
            }.getOrDefault(false)
        }
        expect(hasText(localMessage))

        // Now the old chat is nonempty: a genuine new ID and a second canonical
        // Workspace row are required, without changing Radar or Review mounting.
        click(menu)
        click(newChat)
        rule.waitUntil(45_000) {
            runCatching {
                val current = snapshot()
                current.activeConversationId != null &&
                    current.activeConversationId != first &&
                    current.conversations.size == before.conversations.size + 1
            }.getOrDefault(false)
        }
        val created = snapshot()
        assertNotEquals(first, created.activeConversationId)
        assertEquals(before.conversations.size + 1, created.conversations.size)
        expect(editor)
        expect(noSources, 0)
        expect(radarChat, 0)
    }

    @Test fun c06LegacyHostKeepsRadarAndProductHostSuppressesIt() {
        prepareChat()
        val canonical = snapshot()
        val queries = AtomicInteger()
        val port = FaroV5RadarUiPort { queries.incrementAndGet(); null }
        host(ConversationWorkspaceReadPort { canonical }, visual = false, radar = port)
        expect(radarChat)
        assertEquals(0, queries.get())
        host(ConversationWorkspaceReadPort { canonical }, visual = true, radar = port)
        expect(radarChat, 0)
        expect(noSources, 0)
        assertEquals(0, queries.get())
    }

    @Test fun c07DarkLightFont200ImeAndRealScreenshots() {
        try {
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                shell("cmd uimode night " + mode)
                awaitTheme(dark)
                prepareChat()
                assertApi()
                expect(noSources, 0)
                capture("chat-" + if (dark) "dark" else "light")
                rule.onNode(editor).performTouchInput { tap() }
                val keyboard = AtomicBoolean()
                rule.waitUntil(20_000) {
                    rule.activityRule.scenario.onActivity {
                        keyboard.set(it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true)
                    }
                    keyboard.get()
                }
                rule.onNode(hasText("Enviar") and hasClickAction()).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                hideIme()
                val id = requireNotNull(snapshot().activeConversationId)
                val title = snapshot().conversations.single { it.id == id }.title
                click(menu)
                click(hasText("Inicio") and hasClickAction())
                expect(hasText("Radar"))
                capture("home-" + if (dark) "dark" else "light")
                click(menu)
                val recent = hasText(title) and hasClickAction() and isSelected()
                expect(recent)
                rule.onNode(recent).performScrollTo().performClick()
                expect(editor)
            }
        } finally { shell("cmd uimode night no") }
    }

    @Test fun c08UnknownApplyOutcomeStaysVisibleWithoutAutomaticRetry() {
        prepareChat()
        val canonical = snapshot()
        val id = requireNotNull(canonical.activeConversationId)
        val count = AtomicInteger()
        val approved = ConversationPlanReviewSnapshot(
            id, "r2-approved", "synthetic-owner", 0, PlanFingerprint("r2-approved-fingerprint"),
            "Revisión sintética aprobada", state = ConversationPlanReviewState.APPROVED,
        )
        host(
            workspace = ConversationWorkspaceReadPort { canonical },
            composer = session().composerPort,
            review = object : ConversationReviewPort {
                override suspend fun reviews(conversationId: ConversationId) =
                    if (conversationId == id) listOf(approved) else emptyList()
                override suspend fun decide(intent: ConversationPlanReviewIntent, idempotencyKey: IdempotencyKey) =
                    ConversationReviewDecision.Rejected
            },
            apply = object : ConversationApplyRequestPort {
                override suspend fun request(context: ConversationPlanReviewContext): ConversationApplyHostOutcome {
                    count.incrementAndGet()
                    return ConversationApplyHostOutcome.RecoveryRequired
                }
            },
        )
        click(hasText("Ver propuesta aprobada") and hasClickAction())
        click(hasText("Aplicar cambios") and hasClickAction())
        expect(hasText("Resultado pendiente de verificar. Reabrí FARO antes de reintentar."))
        expect(hasText("Aplicar cambios") and hasClickAction(), 0)
        assertEquals(1, count.get())
        expect(noSources, 0)
    }

    private fun host(
        workspace: ConversationWorkspaceReadPort?,
        visual: Boolean = true,
        radar: FaroV5RadarUiPort? = null,
        review: ConversationReviewPort? = null,
        apply: ConversationApplyRequestPort? = null,
        composer: ConversationComposerPort? = null,
        expense: ((ConversationId, () -> Boolean) -> View)? = null,
    ) = rule.activityRule.scenario.onActivity {
        FaroV5SurfaceHost.install(
            activity = it,
            workspaceReadPort = workspace,
            timelineReadPort = ConversationTimelineReadPort { null },
            composerPort = composer,
            reviewPort = review,
            applyRequestPort = apply,
            radarUiPort = radar,
            s4NavigationMode = visual,
            showRadarWithoutSources = true,
            reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
            productExpenseChatStartFactory = expense,
        )
    }

    private fun snapshot(): ConversationWorkspaceSnapshot = runBlocking(Dispatchers.IO) {
        session().workspaceReadPort.readSnapshot()
    }

    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var value: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity {
            val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            field.isAccessible = true
            value = field.get(it) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(value)
    }

    private fun prepareChat() {
        rule.waitUntil(60_000) {
            runCatching { count(editor) == 1 || count(start and isEnabled()) == 1 }.getOrDefault(false)
        }
        if (count(start and isEnabled()) == 1) click(start and isEnabled())
        expect(editor)
    }

    private fun nativeVisible(tag: String): Boolean {
        val result = AtomicBoolean()
        rule.activityRule.scenario.onActivity {
            result.set(it.window.decorView.findViewWithTag<View>(tag)?.isShown == true)
        }
        return result.get()
    }

    private fun nativeText(tag: String): String {
        var text = ""
        rule.activityRule.scenario.onActivity {
            text = (it.window.decorView.findViewWithTag<View>(tag) as? TextView)?.text?.toString() ?: ""
        }
        return text
    }

    private fun awaitTheme(dark: Boolean) {
        val ready = AtomicBoolean()
        rule.waitUntil(30_000) {
            rule.activityRule.scenario.onActivity {
                ready.set((it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            ready.get()
        }
    }

    private fun assertApi() {
        rule.activityRule.scenario.onActivity {
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2.0f, it.resources.configuration.fontScale, 0.01f)
            assertTrue(it.resources.configuration.screenWidthDp in 345..365)
        }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "ux01-r2").apply { mkdirs() }
        val bmp = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try { folder.resolve(name + ".png").outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bmp.recycle() }
    }

    private fun hideIme() {
        rule.activityRule.scenario.onActivity {
            it.getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(it.window.decorView.windowToken, 0)
        }
        rule.waitForIdle()
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText() }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher, wanted: Int = 1) {
        rule.waitUntil(conditionDescription = "r2-nodes=" + wanted + " " + matcher.description,
            timeoutMillis = 45_000) { runCatching { count(matcher) == wanted }.getOrDefault(false) }
    }

    private fun click(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }
}
