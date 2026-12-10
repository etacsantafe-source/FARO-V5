package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceProjector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Two independent instrumentation runs. All business actions enter the ordinary launcher UI. */
@RunWith(AndroidJUnit4::class)
class S4G5AProductOfflineJourneyAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val freshChat = hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val drawerCreate = hasContentDescription("Crear una conversación nueva")
    private val marker = "G5A: mensaje sintético sin conexión"
    private val radarQuery = "Consultar Objetivos en Inicio"
    private val radarFinding = "Objetivo vencido: Practicar dibujo técnico"

    @Test fun offlineChatRadarFinanceAppliesOneSyntheticBudget() {
        val root = verifyLauncher()
        val read = root.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        val write = root.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertFalse(Files.exists(read))
        assertFalse(Files.exists(write))

        click(freshChat)
        val editor = hasSetTextAction()
        rule.waitUntil(45_000) { count(editor) > 0 }
        rule.onAllNodes(editor)[count(editor) - 1].performTextInput(marker)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        expect(hasText(marker))
        rule.activityRule.scenario.onActivity {
            it.window.insetsController?.hide(WindowInsets.Type.ime())
        }

        expect(hasText("Sin fuentes habilitadas"))
        navigate("Inicio")
        expect(hasText(radarQuery))
        assertEquals(0, count(hasText(radarFinding)))
        focused()
        rule.onNodeWithText(radarQuery).performScrollTo().performTouchInput { click() }
        expect(hasText(radarFinding))
        expect(hasText("Cobertura parcial · 1 de 6 fuentes vigentes"))
        returnToChat()
        assertEquals(0, count(hasText(radarFinding)))
        assertEquals(0, count(hasText(radarQuery)))
        navigate("Inicio")
        expect(hasText(radarQuery))
        assertEquals(0, count(hasText(radarFinding)))

        navigate("Finanzas")
        awaitView { text("p003a-status") == "Elegí una cuenta para consultar." }
        assertFalse(Files.exists(read))
        nativePress(label = "Consultar cuenta demo ARS")
        awaitView { text("p003a-current") == "Saldo al corte: ARS 50,00" }
        nativePress(label = "Desde +7 meses")
        awaitView { text("p003b-window")?.startsWith("Meses M+7 a M+12") == true }
        val readBaseline = realDigests(read)
        assertTrue(readBaseline.size >= 2)
        assertFalse("Reading cannot enroll the write root", Files.exists(write))

        returnToChat()
        navigate("Finanzas")
        awaitView { text("p003a-current") == null && text("p004c2-status") != null }
        nativePress(tag = "p004c2-open")
        awaitView { findViewWithTag<Button>("p004c2-approve") != null }
        assertFalse(nativeVisible("p004c2-apply"))
        nativePress(tag = "p004c2-approve")
        awaitView { findViewWithTag<Button>("p004c2-apply") != null }
        assertFalse(requireNotNull(nativeText("p004c2-status")).contains("Recibo confirmado:"))
        nativePress(tag = "p004c2-apply")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p004c2-apply"))
        assertTrue(Files.isDirectory(write))
        assertEquals(readBaseline, realDigests(read))
        Log.i("FaroG5A", "G5A phase=1 pid=${Process.myPid()} receipt=$receipt chat=${observeMarkerChat().first}")
    }

    @Test fun freshProcessReopensSameChatAndOriginalReceiptWithoutApply() {
        val root = verifyLauncher()
        val read = root.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        val write = root.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertTrue("Phase one must persist in the same install", Files.isDirectory(write) && Files.isDirectory(read))
        val readBaseline = realDigests(read)
        assertTrue(readBaseline.size >= 2)
        if (count(hasText(marker)) == 0) returnToChat() else expect(hasText(marker))
        navigate("Inicio")
        expect(hasText(radarQuery))
        assertEquals(0, count(hasText(radarFinding)))
        returnToChat()
        navigate("Finanzas")
        awaitView { text("p003a-current") == null && text("p004c2-status") != null }
        assertFalse(nativeVisible("p004c2-apply"))
        nativePress(tag = "p004c2-open")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p004c2-apply"))
        assertEquals(readBaseline, realDigests(read))
        Log.i("FaroG5A", "G5A phase=2 pid=${Process.myPid()} receipt=$receipt chat=${observeMarkerChat().first}")
    }

    private fun verifyLauncher(): Path {
        var root: Path? = null
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            root = it.noBackupFilesDir.toPath()
        }
        expect(menu)
        return checkNotNull(root)
    }

    private fun returnToChat() {
        // The cold-launch contract may create a new empty chat with the same
        // title. Identify the original through read-only owner ports, then
        // exercise the matching drawer row through the ordinary UI.
        val (_, rows) = observeMarkerChat()
        val existing = hasText("Nuevo chat") and hasClickAction() and !drawerCreate
        expect(menu)
        rule.onNode(menu).performClick()
        rule.waitUntil(45_000) { count(existing) == rows.second }
        rule.onAllNodes(existing)[rows.first].performScrollTo().performClick()
        expect(hasText(marker))
    }

    private fun observeMarkerChat(): Pair<String, Pair<Int, Int>> {
        val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            .apply { isAccessible = true }
        var session: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { session = field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        val owner = checkNotNull(session)
        return runBlocking(Dispatchers.IO) {
            val projected = ConversationWorkspaceProjector.project(owner.workspaceReadPort.readSnapshot())
            val rows = projected.recent.filter { it.title == "Nuevo chat" && !it.hasPendingReview }
            val matched = rows.withIndex().filter { (_, row) ->
                owner.timelineReadPort.readTimeline(row.id)?.messages?.any { it.text == marker } == true
            }.single()
            matched.value.id.value to (matched.index to rows.size)
        }
    }

    private fun navigate(name: String) {
        if (name != "Finanzas") {
            click(menu)
            click(hasText(name) and hasClickAction(), scroll = true)
            return
        }
        // Finance uses its certified drawer accessibility action, not a touch
        // at a coordinate that may still be moving under the drawer animation.
        expect(menu)
        rule.onNode(menu).performClick()
        val entry = hasText(name) and hasClickAction()
        expect(entry)
        rule.onNode(entry).performScrollTo().performClick()
        val destination = hasText(name) and !hasClickAction()
        rule.waitUntil(45_000) { count(destination) > 0 }
        Log.i("FaroG5A", "Finance destination observed before native controls")
        awaitView { findViewWithTag<View>("p003a-finance") != null }
    }

    private fun readReceipt(): String {
        awaitView(60_000) { text("p004c2-status")?.contains("Recibo confirmado: ") == true }
        return Regex("Recibo confirmado: ([A-Za-z0-9:_-]{1,160})")
            .find(requireNotNull(nativeText("p004c2-status")))?.groupValues?.get(1)
            ?: error("Original receipt identifier not shown")
    }

    private fun count(m: SemanticsMatcher): Int =
        runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)

    private fun expect(m: SemanticsMatcher) =
        rule.waitUntil(55_000) { count(m) == 1 }

    private fun click(m: SemanticsMatcher, scroll: Boolean = false) {
        expect(m)
        val node = rule.onNode(m)
        if (scroll) node.performScrollTo()
        node.performTouchInput { click() }
    }

    private fun focused() = awaitView { hasWindowFocus() }

    private fun nativePress(tag: String? = null, label: String? = null) {
        fun View.match(): Button? = if (tag != null) findViewWithTag<Button>(tag) else {
            val matches = ArrayList<View>()
            findViewsWithText(matches, requireNotNull(label), View.FIND_VIEWS_WITH_TEXT)
            matches.filterIsInstance<Button>().singleOrNull { it.text.toString() == label }
        }
        awaitView(50_000) { hasWindowFocus() && match()?.isEnabled == true }
        rule.activityRule.scenario.onActivity {
            val control = checkNotNull(it.window.decorView.match())
            assertTrue("Real Android window lacks focus", it.hasWindowFocus())
            control.requestRectangleOnScreen(Rect(0, 0, control.width, control.height), true)
            assertTrue(control.performClick())
        }
    }

    private fun View.text(tag: String): String? = findViewWithTag<TextView>(tag)?.text?.toString()

    private fun nativeText(tag: String): String? {
        var t: String? = null
        rule.activityRule.scenario.onActivity { t = it.window.decorView.text(tag) }
        return t
    }

    private fun nativeVisible(tag: String): Boolean {
        var visible = false
        rule.activityRule.scenario.onActivity {
            visible = it.window.decorView.findViewWithTag<View>(tag)?.isShown == true
        }
        return visible
    }

    private fun awaitView(ms: Long = 45_000, condition: View.() -> Boolean) {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            var ok = false
            rule.activityRule.scenario.onActivity { ok = it.window.decorView.condition() }
            if (ok) return
            SystemClock.sleep(100)
        }
        throw AssertionError("G5A UI not ready; finance=${nativeText("p003a-status")}, budget=${nativeText("p004c2-status")}")
    }

    private fun realDigests(root: Path): Map<String, List<Byte>> = Files.walk(root).use { tree ->
        tree.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }
}
