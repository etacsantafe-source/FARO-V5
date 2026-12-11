package ar.com.faro.v5.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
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
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click as tap
import androidx.compose.ui.test.performTextInput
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** API35 only; no external data or authority. Screenshot captures use the real launcher. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4UX01R1VisualAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()

    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val global = hasContentDescription("Buscar en FARO") and hasClickAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction()
    private val editor = hasSetTextAction()
    private val drawer = hasTestTag("ux01-drawer")
    private val localSearch = hasContentDescription("Buscar en esta conversación") and hasClickAction()
    private val newChat = hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val baseline = "Mensaje visual local FARO 01"
    private val savedDraft = "UX01 borrador verificado"
    private val roots = linkedMapOf(
        "Inicio" to "INICIO", "Finanzas" to "FINANZAS", "Objetivos" to "OBJETIVOS",
        "Asuntos" to "ASUNTOS", "SmartCompra" to "SMART_COMPRA",
    )

    @Test fun v01RealChatAndDrawerInBothSystemThemes() {
        prepareChat()
        if (realTimeline().messages.none { it.text == baseline }) send(baseline)
        try {
            for ((mode, dark, palette) in listOf(
                Triple("yes", true, 0xFF141317.toInt()), Triple("no", false, 0xFFFAF8FC.toInt())
            )) {
                mode(mode, dark)
                val name = if (dark) "dark" else "light"
                assertViewport()
                expect(hasText(baseline))
                expect(hasText("FARO") and hasTestTag("ux01-title"))
                expect(hasText("Consultar FARO"), 0)
                capture("chat-" + name, palette)
                click(menu)
                assertRoots()
                capture("drawer-" + name, if (dark) 0xFF222026.toInt() else 0xFFF1EDF4.toInt())
                back()
                expect(hasText(baseline))
            }
            mode("yes", true)
            val canonical = snapshot()
            install(ConversationWorkspaceReadPort { canonical }, visual = false)
            expect(hasText("Chat"))
            expect(global, 0)
            // Same shared host, without opt-in: dark V5 navy remains intact.
            screenshot().also { bitmap ->
                try { assertPalette(bitmap, 0xFF0B1324.toInt()) } finally { bitmap.recycle() }
            }
        } finally {
            shell("cmd uimode night no")
        }
    }

    @Test fun v02OpeningReflectsReadyLoadingFailedAndUnbound() {
        prepareChat()
        val deferred = CompletableDeferred<Unit>()
        install(ConversationWorkspaceReadPort {
            deferred.await()
            ConversationWorkspaceSnapshot(emptyList(), null)
        }, selection = object : ConversationWorkspaceSelectionPort {
            override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey):
                ConversationSelectionResult = error("No synthetic create gesture expected")
            override suspend fun select(id: ConversationId, key: IdempotencyKey):
                ConversationSelectionResult = ConversationSelectionResult.Rejected
        })
        expect(hasText("Cargando conversaciones…"))
        expect(start, 0)
        deferred.complete(Unit)
        expect(start and isEnabled())
        expect(editor, 0)
        rule.onNode(start).assertHeightIsAtLeast(48.dp)
        install(ConversationWorkspaceReadPort { error("Owner unavailable in test") })
        expect(hasText("No se pudieron cargar las conversaciones."))
        expect(start, 0)
        install(null)
        expect(hasText("Chat no disponible. Workspace no está conectado."))
        expect(start, 0)
        expect(editor, 0)
    }

    @Test fun v03DrawerAtDoubleFontAndAfterRotation() {
        prepareChat()
        assertViewport()
        click(menu)
        assertRoots()
        expect(hasText("Chat") and hasClickAction(), 0)
        rule.onNode(newChat).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNode(hasText("Ajustes") and hasClickAction()).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        click(hasText("Herramientas") and hasClickAction())
        for (label in listOf("Guardados", "Actividad", "Avisos")) expect(hasText(label) and hasClickAction())
        click(hasText("Herramientas") and hasClickAction())
        expect(hasText("Guardados") and hasClickAction(), 0)
        back()
        try {
            shell("settings put system user_rotation 1")
            awaitConfig { it.orientation == Configuration.ORIENTATION_LANDSCAPE }
            prepareChat()
            // Adaptive layout may keep the drawer permanently visible.
            if (count(menu) == 1) click(menu)
            assertRoots()
            rule.onNode(newChat).assertIsDisplayed()
            rule.onNode(hasText("Ajustes") and hasClickAction()).assertIsDisplayed()
        } finally {
            shell("settings put system user_rotation 0")
            awaitConfig { it.orientation == Configuration.ORIENTATION_PORTRAIT }
        }
    }

    @Test fun v04LocalSearchDoesNotChangeChatOrDuplicateGlobalSearch() {
        prepareChat()
        ensureBaseline()
        val id = snapshot().activeConversationId
        expect(global)
        expect(editor)
        click(global)
        expect(editor)
        expect(hasText("Buscar en FARO"))
        expect(global, 0)
        back()
        expect(localSearch)
        click(localSearch)
        val localField = editor and hasTestTag("ux01-local-search")
        expect(localField)
        rule.onNode(localField).assertIsDisplayed().assertIsNotFocused()
        rule.onNode(localField).performTextInput("visual")
        expect(hasText("Coincidencia 1 de 1", substring = true))
        expect(editor and hasText("visual"))
        hideIme()
        click(hasText("Limpiar") and hasClickAction())
        expect(hasText("Coincidencia 1 de 1", substring = true), 0)
        click(hasText("Cerrar búsqueda") and hasClickAction())
        expect(editor)
        expect(global)
        assertEquals(id, snapshot().activeConversationId)
    }

    @Test fun v05MessageTimelineAndSendStayVisibleWithIme() {
        prepareChat()
        ensureBaseline()
        assertViewport()
        expect(hasText(baseline))
        rule.onNode(hasText(baseline)).assertIsDisplayed()
        rule.onNode(editor).performTouchInput { tap() }
        val visible = AtomicBoolean()
        rule.waitUntil(20_000) {
            rule.activityRule.scenario.onActivity {
                visible.set(it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true)
            }
            visible.get()
        }
        rule.onNode(editor).performTextInput("Prueba IME FARO")
        val send = hasText("Enviar") and hasClickAction() and isEnabled()
        expect(send)
        rule.onNode(send).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        click(send)
        hideIme()
        expect(hasText("Prueba IME FARO"))
        assertTrue(realTimeline().messages.any { it.text == "Prueba IME FARO" })
    }

    @Test fun v06ManualDraftPersistsButUnsavedEditorDoesNotWrite() {
        prepareChat()
        val id = requireNotNull(snapshot().activeConversationId)
        val original = draft(id)
        val testDraft = "UX01 borrador V06"
        val save = hasText("Guardar borrador") and hasClickAction()
        expect(save, 0)
        rule.onNode(editor).performTextClearance()
        rule.onNode(editor).performTextInput(testDraft)
        expect(hasText("Cambios sin guardar"))
        assertEquals(original, draft(id))
        hideIme()
        click(save and isEnabled())
        expect(hasText("Borrador guardado en este dispositivo."))
        val persisted = requireNotNull(draft(id))
        assertEquals(testDraft, persisted.text)
        assertTrue(persisted.revision > requireNotNull(original).revision)
        expect(save, 0)
        rule.activityRule.scenario.recreate()
        prepareChat()
        expect(editor and hasText(testDraft))
        assertEquals(persisted, draft(id))
    }

    @Test fun v07ReturnByRecentKeepsCanonicalSelectionAndCount() {
        prepareChat()
        val readyId = requireNotNull(snapshot().activeConversationId)
        if (draft(readyId)?.text != savedDraft) {
            rule.onNode(editor).performTextClearance()
            rule.onNode(editor).performTextInput(savedDraft)
            hideIme()
            click(hasText("Guardar borrador") and hasClickAction() and isEnabled())
            expect(hasText("Borrador guardado en este dispositivo."))
        }
        assertEquals(savedDraft, draft(readyId)?.text)
        val before = snapshot()
        val id = requireNotNull(before.activeConversationId)
        val title = before.conversations.single { it.id == id }.title
        click(menu)
        click(hasText("Inicio") and hasClickAction())
        expect(hasText("Inicio") and hasTestTag("ux01-title"))
        click(menu)
        val recent = hasText(title) and hasClickAction() and isSelected()
        scrollDrawerTo(recent)
        click(recent)
        expect(editor and hasText(savedDraft))
        val observed = snapshot()
        assertEquals(id, observed.activeConversationId)
        assertEquals(before.conversations.map { it.id }.toSet(), observed.conversations.map { it.id }.toSet())
        File(screenFolder(), "draft-identity.txt").writeText(id.value + "\n")
    }

    @Test fun v08PendingReviewAndAbsentPortsDoNotDispatchAnyEffect() {
        prepareChat()
        val canonical = snapshot()
        val id = requireNotNull(canonical.activeConversationId)
        expect(hasText("Consultar FARO"), 0)
        expect(hasText("Recibo", substring = true), 0)
        val decide = AtomicInteger()
        val apply = AtomicInteger()
        val radar = AtomicInteger()
        val pending = ConversationPlanReviewSnapshot(
            id, "visual-pending", "test-owner", 0, PlanFingerprint("visual-only-fingerprint"),
            "Resumen sintético de revisión sin autorización",
        )
        install(
            ConversationWorkspaceReadPort { canonical },
            review = object : ConversationReviewPort {
                override suspend fun reviews(conversationId: ConversationId) =
                    if (conversationId == id) listOf(pending) else emptyList()
                override suspend fun decide(intent: ConversationPlanReviewIntent, idempotencyKey: IdempotencyKey):
                    ConversationReviewDecision {
                    decide.incrementAndGet()
                    return ConversationReviewDecision.Rejected
                }
            },
            apply = object : ConversationApplyRequestPort {
                override suspend fun request(context: ConversationPlanReviewContext): ConversationApplyHostOutcome {
                    apply.incrementAndGet()
                    error("Apply must not be called by presentation")
                }
            },
            radar = FaroV5RadarUiPort { radar.incrementAndGet(); null },
        )
        click(hasText("Revisar cambios") and hasClickAction())
        expect(hasText("Confirmar propuesta") and hasClickAction())
        expect(hasText("Consultar FARO"), 0)
        expect(hasText("Recibo", substring = true), 0)
        assertEquals(listOf(0, 0, 0), listOf(decide.get(), apply.get(), radar.get()))
    }

    /** Separate workflow phase started after a verified force-stop, never a ninth V case. */
    @Test fun coldReopensSameDraftByCanonicalConversation() {
        expect(menu)
        val id = ConversationId(File(screenFolder(), "draft-identity.txt").readText().trim())
        val before = snapshot()
        assertEquals(savedDraft, requireNotNull(draft(id)).text)
        val projection = ConversationWorkspaceProjector.project(before)
        val visibleRows = projection.pinned + projection.recent
        val target = visibleRows.single { it.id == id }
        val equivalentRows = visibleRows.filter {
            it.title == target.title && it.hasPendingReview == target.hasPendingReview
        }
        val rowIndex = equivalentRows.indexOfFirst { it.id == id }
        assertTrue(rowIndex >= 0)
        val label = target.title + if (target.hasPendingReview) " · Cambios pendientes" else ""
        click(menu)
        val match = hasText(label) and hasClickAction() and
            !hasContentDescription("Crear una conversación nueva")
        expect(match, equivalentRows.size)
        rule.onAllNodes(match)[rowIndex].performScrollTo().assertIsDisplayed().performClick()
        expect(editor and hasText(savedDraft))
        val after = snapshot()
        assertEquals(id, after.activeConversationId)
        assertEquals(before.conversations.map { it.id }.toSet(), after.conversations.map { it.id }.toSet())
        File(screenFolder(), "cold-draft-result.txt").writeText(
            id.value + "\n" + "draft_verified=true\n" + "pid=" + android.os.Process.myPid() + "\n"
        )
    }

    private fun assertRoots() {
        expect(drawer)
        for ((label, key) in roots) {
            expect(hasText(label) and hasClickAction())
            expect(hasTestTag("ux01-icon-" + key), unmerged = true)
        }
    }

    private fun assertViewport() {
        rule.activityRule.scenario.onActivity {
            val config = it.resources.configuration
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2.0f, config.fontScale, 0.01f)
            assertTrue("compact dp: " + config.screenWidthDp, config.screenWidthDp in 345..365)
        }
    }

    private fun prepareChat() {
        rule.waitUntil(60_000) {
            runCatching { count(editor) == 1 || count(start and isEnabled()) == 1 }.getOrDefault(false)
        }
        if (count(start and isEnabled()) == 1) click(start and isEnabled())
        expect(editor)
    }

    private fun ensureBaseline() {
        if (realTimeline().messages.none { it.text == baseline }) {
            val id = requireNotNull(snapshot().activeConversationId)
            assertTrue("Test conversation must not contain a saved draft", draft(id)?.text.isNullOrEmpty())
            send(baseline)
        }
        expect(hasText(baseline))
    }

    private fun send(message: String) {
        rule.onNode(editor).performTextInput(message)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        hideIme()
        expect(hasText(message))
    }

    private fun install(
        workspace: ConversationWorkspaceReadPort?,
        visual: Boolean = true,
        selection: ConversationWorkspaceSelectionPort? = null,
        review: ConversationReviewPort? = null,
        apply: ConversationApplyRequestPort? = null,
        radar: FaroV5RadarUiPort? = null,
    ) = rule.activityRule.scenario.onActivity {
        FaroV5SurfaceHost.install(
            activity = it, s4NavigationMode = visual, workspaceReadPort = workspace,
            timelineReadPort = ConversationTimelineReadPort { null }, selectionPort = selection,
            reviewPort = review, applyRequestPort = apply, radarUiPort = radar,
            reviewDisclosureMode = FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
        )
    }

    private fun snapshot(): ConversationWorkspaceSnapshot {
        val session = session()
        return runBlocking(Dispatchers.IO) { session.workspaceReadPort.readSnapshot() }
    }

    private fun realTimeline(): ConversationTimelineSnapshot {
        val session = session()
        val id = requireNotNull(snapshot().activeConversationId)
        return requireNotNull(runBlocking(Dispatchers.IO) { session.timelineReadPort.readTimeline(id) })
    }

    private fun draft(id: ConversationId): ConversationDraftSnapshot? {
        val session = session()
        return runBlocking(Dispatchers.IO) { session.composerPort.read(id) }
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

    private fun mode(mode: String, dark: Boolean) {
        shell("cmd uimode night " + mode)
        awaitConfig {
            (it.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        }
        prepareChat()
    }

    private fun awaitConfig(valid: (Configuration) -> Boolean) {
        val ready = AtomicBoolean()
        rule.waitUntil(30_000) {
            runCatching {
                rule.activityRule.scenario.onActivity { ready.set(valid(it.resources.configuration)) }
                ready.get()
            }.getOrDefault(false)
        }
    }

    private fun screenFolder(): File =
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "ux01").apply { mkdirs() }

    private fun screenshot() = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())

    private fun capture(name: String, palette: Int) {
        rule.waitForIdle()
        screenshot().also { bitmap ->
            try {
                assertPalette(bitmap, palette)
                File(screenFolder(), name + ".png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }
    }

    private fun assertPalette(screenshot: Bitmap, target: Int) {
        val copy = requireNotNull(screenshot.copy(Bitmap.Config.ARGB_8888, false))
        try {
            var matches = 0
            var sampled = 0
            for (y in screenshot.height / 8 until screenshot.height * 7 / 8 step 12) {
                for (x in screenshot.width / 12 until screenshot.width * 11 / 12 step 12) {
                    if (copy.getPixel(x, y) == target) matches++
                    sampled++
                }
            }
            assertTrue("Theme color " + target.toUInt().toString(16) + " pixels: " + matches,
                matches > sampled / 35)
        } finally { copy.recycle() }
    }

    private fun scrollDrawerTo(matcher: SemanticsMatcher) {
        repeat(6) {
            if (runCatching { rule.onNode(matcher).assertIsDisplayed() }.isSuccess) return
            val display = screenshot()
            val w = display.width
            val h = display.height
            display.recycle()
            shell("input swipe " + (w / 3) + " " + (h * 2 / 3) + " " + (w / 3) + " " + (h / 3) + " 250")
        }
    }

    private fun hideIme() {
        rule.activityRule.scenario.onActivity {
            it.getSystemService(InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(it.window.decorView.windowToken, 0)
        }
        rule.waitForIdle()
    }

    private fun back() {
        shell("input keyevent KEYCODE_BACK")
        rule.waitForIdle()
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText() }

    private fun count(matcher: SemanticsMatcher, unmerged: Boolean = false) =
        rule.onAllNodes(matcher, useUnmergedTree = unmerged).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher, wanted: Int = 1, unmerged: Boolean = false) {
        rule.waitUntil(conditionDescription = "nodes=" + wanted + " for " + matcher.description,
            timeoutMillis = 45_000) { runCatching { count(matcher, unmerged) == wanted }.getOrDefault(false) }
    }

    private fun click(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }
}
