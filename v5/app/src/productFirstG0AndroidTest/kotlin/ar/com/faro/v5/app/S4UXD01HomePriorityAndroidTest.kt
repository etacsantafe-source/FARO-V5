package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceSnapshot
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4UXD01HomePriorityAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val home = hasTestTag("home-product")
    private val hero = hasTestTag("home-chat-cta")
    private val activity = hasTestTag("home-activity")
    private val editor = hasSetTextAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val query = "Consultar Asuntos en Inicio"
    private val objectiveQuery = "Consultar Objetivos en Inicio"
    private val objective = "Objetivo vencido: Practicar dibujo técnico"
    private val coverage = "Cobertura parcial · 1 de 6 fuentes vigentes"
    private val iconProfile get() = InstrumentationRegistry.getArguments().getString("faroD01IconProfile") == "true"
    private fun priorityIcon(index: Int) = rule.onNodeWithTag("home-priority-icon-$index", useUnmergedTree = true)
    private fun matter(i: Int) = "Asunto vencido: Asunto demo $i"
    private fun nav(key: String) = hasTestTag("d14-nav-$key")
    private fun title(value: String) = hasTestTag("ux01-title") and hasText(value)

    @Test fun h01HomePrimaryChatAndUnknownActivity() {
        enterHome(); rule.onNode(hero).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText(matter(1)).assertDoesNotExist()
        rule.onNodeWithText(objective).assertDoesNotExist()
        expect(hasText("Panorama incompleto"))
        expect(hasText("Saldo total")); expect(hasText("Dinero libre"))
        rule.onNodeWithTag("home-quick-cocina").assertIsNotEnabled()
        rule.onNodeWithTag("home-quick-plan").assertIsNotEnabled()
        rule.onNodeWithTag("home-quick-finance").assertIsEnabled()
        rule.onNode(activity).assert(hasContentDescription("Actividad reciente: No disponible"))
        touch(activity, scroll = true); expect(title("Actividad"))
        enterHome(); touch(hero, scroll = true); ensureChat()
        val before = snapshot(); val id = requireNotNull(before.activeConversationId)
        enterHome(); touch(hero, scroll = true); ensureChat()
        val after = snapshot()
        assertEquals(id, after.activeConversationId)
        assertEquals(before.conversations.map { it.id }.toSet(), after.conversations.map { it.id }.toSet())
    }

    @Test fun h02TwoPrioritiesExpandAllAndExactMatter() {
        val root = matterRoot(); enterHome()
        rule.onNodeWithText(matter(1)).assertDoesNotExist()
        touch(hasText(query) and hasClickAction(), scroll = true)
        expect(hasText(matter(1))); expect(hasText(matter(2))); expect(hasText("Prioridad principal")); expect(hasText("Prioridad secundaria")); expect(hasText(coverage))
        assertVisibleMatters(2)
        if (iconProfile) {
            priorityIcon(0).assert(hasContentDescription("Atención prioritaria"))
            priorityIcon(1).assert(hasContentDescription("Atención preventiva"))
            touch(hasTestTag("home-priority-evidence-1"), scroll = true)
            expect(hasText("Vencimiento pendiente", substring = true))
            touch(hasTestTag("home-priority-evidence-1"), scroll = true)
        }
        rule.onNodeWithText("Consulta:", substring = true).assertDoesNotExist()
        touch(hasTestTag("home-priority-evidence-0"), scroll = true)
        expect(hasText("matter:p0c-matter-1:snapshot:", substring = true))
        if (iconProfile) expect(hasText("Vencido hace al menos siete días", substring = true))
        touch(hasTestTag("home-priority-evidence-0"), scroll = true)
        rule.onNodeWithText("Consulta:", substring = true).assertDoesNotExist()
        val before = dbHashes(root); assertTrue(before.size >= 5)
        touch(hasText("Ver todas (4)") and hasClickAction(), scroll = true); expect(hasText(matter(4))); assertVisibleMatters(4)
        touch(hasText("Ver menos") and hasClickAction(), scroll = true); expect(hasText("Ver todas (4)")); assertVisibleMatters(2)
        touch(hasText("Abrir Asunto demo 1") and hasClickAction(), scroll = true)
        val detailQuery = "Consultar Radar de este asunto"
        expect(hasText(detailQuery)); rule.onNodeWithText("Asunto seleccionado: Asunto demo 1").assertDoesNotExist()
        touch(hasText(detailQuery) and hasClickAction(), scroll = true)
        expect(hasText("Asunto seleccionado: Asunto demo 1")); rule.onNodeWithText("Asunto seleccionado: Asunto demo 2").assertDoesNotExist()
        assertEquals(before, dbHashes(root))
        enterHome(); rule.onNodeWithText(matter(1)).assertDoesNotExist(); rule.onNodeWithText("Ver todas (4)").assertDoesNotExist()
        assertEquals(before, dbHashes(root))
    }

    @Test fun h03ExpandedQueryRevocationFailsClosed() {
        enterHome(); touch(hasText(query) and hasClickAction(), scroll = true); expect(hasText(matter(1)))
        touch(hasText("Ver todas (4)") and hasClickAction(), scroll = true); expect(hasText(matter(4)))
        touch(hasTestTag("home-priority-evidence-0"), scroll = true)
        expect(hasTestTag("home-priority-trace-0"))
        lateinit var witness: Path
        lateinit var app: Context
        rule.activityRule.scenario.onActivity { app = it.applicationContext; witness = it.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterSyntheticEnrollment.RECORD) }
        val before = dbHashes(matterRoot()); val original = Files.readAllBytes(witness)
        assertNull(FaroV5ProductMatterSyntheticEnrollment.read(app, listOf("p0c-matter-forbidden")) { true })
        try {
            Files.write(witness, "invalid Home test witness".toByteArray())
            rule.waitUntil(20_000) { count(hasText(matter(1))) == 0 && count(hasText(matter(4))) == 0 }
            expect(hasText("Ver menos"), 0); expect(hasText("Ver todas (4)"), 0)
            expect(hasTestTag("home-priority-trace-0"), 0)
            priorityIcon(0).assertDoesNotExist()
            priorityIcon(1).assertDoesNotExist()
            touch(hasText(query) and hasClickAction(), scroll = true)
            expect(hasText("Cobertura no disponible", substring = true) or hasText("Radar no disponible"))
            rule.onNodeWithText("Abrir Asunto demo 1").assertDoesNotExist()
        } finally { Files.write(witness, original) }
        assertEquals(before, dbHashes(matterRoot()))
    }

    @Test fun h04IndependentObjectivesAndNoChatInheritance() {
        enterHome(); rule.onNodeWithText(objective).assertDoesNotExist()
        val before = dbHashes(matterRoot())
        touch(hasText(objectiveQuery) and hasClickAction(), scroll = true); expect(hasText(objective)); expect(hasText(coverage))
        priorityIcon(0).assert(hasContentDescription("Atención prioritaria"))
        rule.onNodeWithText("objective:p002b-demo-objective:snapshot:", substring = true).assertDoesNotExist()
        touch(hasTestTag("home-priority-evidence-0"), scroll = true)
        expect(hasText("objective:p002b-demo-objective:snapshot:", substring = true)); rule.onNodeWithText(matter(1)).assertDoesNotExist()
        rule.onNodeWithText("Ver todas (4)").assertDoesNotExist()
        assertEquals(before, dbHashes(matterRoot()))
        touch(nav("CHAT"), scroll = false); ensureChat(); rule.onNodeWithText(objective).assertDoesNotExist(); rule.onNodeWithText(objectiveQuery).assertDoesNotExist()
        priorityIcon(0).assertDoesNotExist()
        enterHome(); rule.onNodeWithText(objective).assertDoesNotExist()
        touch(hasText(objectiveQuery) and hasClickAction(), scroll = true); expect(hasText(objective))
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        expect(hasText(objective),0)
        assertEquals(before, dbHashes(matterRoot()))
    }

    @Test fun h05FullFinanceLabelAt200AndFourUsableAccesses() {
        enterHome()
        rule.activityRule.scenario.onActivity {
            assertEquals(35, android.os.Build.VERSION.SDK_INT); assertEquals(2f, it.resources.configuration.fontScale, 0.01f)
            assertTrue(it.resources.configuration.screenWidthDp in 345..365)
        }
        val keys = listOf("INICIO","CHAT","FINANZAS","MORE")
        val bounds = keys.map { key -> rule.onNode(nav(key)).assertIsDisplayed().assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot }
        assertTrue(bounds.zipWithNext().all { (a,b) -> a.left < b.left && a.right <= b.left + 1f })
        keys.zip(listOf("Inicio","Chat","Finanzas","Más")).forEach { (key,label) ->
            val layouts = mutableListOf<TextLayoutResult>()
            rule.onNode(hasTestTag("d14-label-$key"), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action -> assertTrue(action(layouts)) }
            val result = layouts.single(); assertEquals(label, result.layoutInput.text.text)
            val layoutEvidence = "label=$label size=${result.size} constraints=${result.layoutInput.constraints} " +
                "paragraphWidth=${result.multiParagraph.width} widthOverflow=${result.didOverflowWidth} " +
                "heightOverflow=${result.didOverflowHeight}"
            assertEquals("Full label must fit at font200: $layoutEvidence", 1, result.lineCount)
            assertFalse("Label must not overflow: $layoutEvidence", result.hasVisualOverflow)
            assertEquals("Full visible label: $layoutEvidence", label.length, result.getLineEnd(0, visibleEnd = true))
        }
    }

    @Test fun h06HomeLightDarkOriginalScreenshotsOffline() {
        var normalFont = false
        rule.activityRule.scenario.onActivity { normalFont = it.resources.configuration.fontScale == 1f }
        if (iconProfile) File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "d01home/priority-colors.txt").delete()
        try {
            // Wait for the actual first Workspace session before disrupting it with a theme recreation.
            if (normalFont) {
                captureNavigate100("INICIO", "Inicio")
                expect(home); expect(hero)
            }
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                shell("cmd uimode night $mode")
                rule.waitUntil(45_000) { var ok = false; rule.activityRule.scenario.onActivity { ok = (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == if(dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO }; ok }
                // Leaving Home clears an earlier query even if configuration was retained.
                if (normalFont) {
                    captureNavigate100("CHAT", "Chat")
                    captureNavigate100("INICIO", "Inicio")
                    expect(home); expect(hero)
                } else {
                    touch(nav("CHAT"), scroll = false); enterHome()
                }
                rule.onNode(hero).performScrollTo(); expect(hasText("Panorama incompleto")); capture(if(dark) "home-dark" else "home-light")
                if (normalFont) {
                    val objectiveControl = hasTestTag("home-radar-objetivos")
                    val matterControl = hasTestTag("home-radar-asuntos")
                    rule.onNode(objectiveControl).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                        .assert(hasContentDescription(objectiveQuery))
                    rule.onNode(matterControl).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                        .assert(hasContentDescription(query))
                    touch(matterControl and hasClickAction(), scroll = false)
                    expect(hasText(matter(1))); expect(hasText(matter(2))); assertVisibleMatters(2)
                    // No scrolling here: the normal-font viewport contains both priorities, panorama and activity.
                    rule.onNodeWithText(matter(1), useUnmergedTree = true).assertIsDisplayed()
                    rule.onNodeWithText(matter(2), useUnmergedTree = true).assertIsDisplayed()
                    rule.onNodeWithText("Panorama", useUnmergedTree = true).assertIsDisplayed()
                    rule.onNodeWithTag("home-finance-overview").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    rule.onNode(activity).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                        .assert(hasContentDescription("Actividad reciente: No disponible"))
                    rule.onNodeWithText("Consulta:", substring = true).assertDoesNotExist()
                    rule.onNode(matterControl).assertDoesNotExist()
                    val sources = hasTestTag("home-radar-sources")
                    rule.onNode(sources).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    touch(sources and hasClickAction(), scroll = false)
                    rule.onNode(matterControl).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                        .assert(hasContentDescription(query))
                    rule.onNode(objectiveControl).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                        .assert(hasContentDescription(objectiveQuery))
                    assertVisibleMatters(2)
                    touch(sources and hasClickAction(), scroll = false)
                    rule.onNode(activity).assertIsDisplayed()
                } else {
                    touch(hasText(query) and hasClickAction(), scroll = true)
                    expect(hasText(matter(1))); assertVisibleMatters(2)
                    rule.onNodeWithText("Prioridad principal").performScrollTo()
                }
                capture(if(dark) "priorities-dark" else "priorities-light")
                if (iconProfile) {
                    assertPriorityPixels(0, dark, urgent = true, scroll = !normalFont)
                    assertPriorityPixels(1, dark, urgent = false, scroll = !normalFont)
                }
            }
            rule.activityRule.scenario.onActivity {
                assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
                assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
            }
        } catch (failure: Throwable) {
            if (normalFont) {
                runCatching { capture("failure-font100") }
                runCatching { android.util.Log.e("D01Font100", rule.onRoot(useUnmergedTree = true).printToString()) }
            }
            throw failure
        } finally { shell("cmd uimode night no") }
    }

    // Capture the rendered glyph, not a theme value or a screenshot mock.
    @OptIn(ExperimentalTestApi::class)
    private fun assertPriorityPixels(index: Int, dark: Boolean, urgent: Boolean, scroll: Boolean) {
        val node = priorityIcon(index)
        if (scroll) node.performScrollTo()
        node.assertIsDisplayed().assert(hasContentDescription(if (urgent) "Atención prioritaria" else "Atención preventiva"))
        val expected = android.graphics.Color.parseColor(when {
            dark && urgent -> "#FB923C"
            dark -> "#FACC45"
            urgent -> "#A23D00"
            else -> "#866100"
        })
        val bitmap = node.captureToImage().asAndroidBitmap()
        val background = bitmap.getPixel(0, 0)
        var interior = 0
        // Ignore antialiased edges; require at least 5% of the icon region to match
        // the expected solid tint (RGB tolerance 3 for capture/color conversion).
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            if (kotlin.math.abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(expected)) <= 3 &&
                kotlin.math.abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(expected)) <= 3 &&
                kotlin.math.abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(expected)) <= 3) interior++
        }
        assertTrue("Rendered tint $index: $interior pixels", interior >= bitmap.width * bitmap.height / 20)
        val fg = android.graphics.Color.luminance(expected)
        val bg = android.graphics.Color.luminance(background)
        val ratio = (maxOf(fg, bg) + .05f) / (minOf(fg, bg) + .05f)
        assertTrue("Rendered icon contrast $ratio", ratio >= 3f)
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "d01home").apply { mkdirs() }
        folder.resolve("priority-colors.txt").appendText(
            "${if (dark) "dark" else "light"} ${if (urgent) "URGENT" else "ATTENTION"} pixels=$interior contrast=$ratio\n")
    }

    private fun captureNavigate100(key: String, label: String) {
        // Standard Material navigation has distinct semantics from the 200% custom row.
        // Close the real IME, which intentionally hides navigation on Chat.
        rule.activityRule.scenario.onActivity { a ->
            a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(a.window.decorView.windowToken, 0)
        }
        val tagged = nav(key) and hasClickAction()
        val named = hasText(label) and hasClickAction()
        rule.waitUntil(60_000) {
            runCatching {
                rule.onAllNodes(tagged).fetchSemanticsNodes().size == 1 ||
                    rule.onAllNodes(tagged, useUnmergedTree = true).fetchSemanticsNodes().size == 1 ||
                    rule.onAllNodes(named).fetchSemanticsNodes().size == 1
            }.getOrDefault(false)
        }
        val node = when {
            rule.onAllNodes(tagged).fetchSemanticsNodes().size == 1 -> rule.onNode(tagged)
            rule.onAllNodes(tagged, useUnmergedTree = true).fetchSemanticsNodes().size == 1 ->
                rule.onNode(tagged, useUnmergedTree = true)
            else -> rule.onNode(named)
        }
        node.assertIsDisplayed().assertHasClickAction()
        rule.activityRule.scenario.onActivity { assertTrue("Real foreground gesture", it.hasWindowFocus()) }
        node.performTouchInput { click() }
        rule.waitForIdle()
    }

    private fun enterHome() { expect(nav("INICIO")); touch(nav("INICIO"), scroll = false); expect(home); expect(hero) }
    private fun ensureChat() {
        expect(title("FARO")); rule.waitUntil(60_000) { count(editor)==1 || count(start)==1 }
        if(count(start)==1) touch(start,scroll=false); expect(editor)
    }
    private fun assertVisibleMatters(n: Int) {
        for(i in 1..5) rule.onNodeWithText(matter(i)).let { if(i<=n) it.assertExists() else it.assertDoesNotExist() }
    }
    private fun count(m: SemanticsMatcher) = runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m: SemanticsMatcher, n: Int=1) = rule.waitUntil(60_000) { count(m)==n }
    private fun touch(m: SemanticsMatcher, scroll: Boolean) { expect(m); val node=rule.onNode(m); if(scroll) node.performScrollTo(); rule.activityRule.scenario.onActivity { assertTrue("Real foreground gesture",it.hasWindowFocus()) }; node.performTouchInput { click() }; rule.waitForIdle() }
    private fun matterRoot(): Path { lateinit var p:Path; rule.activityRule.scenario.onActivity { p=it.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterSyntheticEnrollment.ROOT) }; return p }
    private fun dbHashes(root: Path): Map<String,List<Byte>> = if(!Files.isDirectory(root)) emptyMap() else Files.walk(root).use { tree -> tree.filter { it.fileName.toString().endsWith(".db") }.toList().associate { root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList() } }
    private fun snapshot(): ConversationWorkspaceSnapshot {
        var s: FaroV5V2CoreDevAuthority.Session?=null
        rule.activityRule.scenario.onActivity { s=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible=true }.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return runBlocking(Dispatchers.IO) { requireNotNull(s).workspaceReadPort.readSnapshot() }
    }
    private fun capture(name: String) {
        rule.waitForIdle(); val folder=File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,"d01home").apply { mkdirs() }
        val bmp=requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try { folder.resolve("$name.png").outputStream().use { assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) } } finally { bmp.recycle() }
    }
    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
}
