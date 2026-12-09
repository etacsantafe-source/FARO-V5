package ar.com.faro.v5.app

import android.app.KeyguardManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.surface.FaroV5RadarContext
import ar.com.faro.v5.surface.FaroV5RadarUiQuery
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P002BObjectiveRadarAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and isEnabled()
    private val start = hasContentDescription("Empezar una conversación") and isEnabled()
    private val query = "Consultar Objetivos en Inicio"
    private val finding = "Objetivo vencido: Practicar dibujo técnico"
    private val coverage = "Cobertura parcial · 1 de 6 fuentes vigentes"
    private val passive = "Sin fuentes habilitadas"

    @Test fun onlyHomeGestureReadsAuthenticSyntheticOwnerAndRevokesAfterFocusOrNavigation() {
        var root: Path? = null
        var record: Path? = null
        rule.activityRule.scenario.onActivity {
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            val parent = it.noBackupFilesDir.toPath()
            root = parent.resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
            record = parent.resolve(FaroV5ProductObjectiveSyntheticEnrollment.RECORD)
            assertTrue(it.assets.list("")!!.contains("faro-product-objective-enrollment.zip"))
            assertFalse(it.assets.list("")!!.any { entry ->
                entry.startsWith("faro-w09-synthetic-dev-enrollment") ||
                    entry.startsWith("faro-w10-synthetic-review-enrollment")
            })
        }
        val imageRoot = checkNotNull(root)
        val receipt = checkNotNull(record)
        assertFalse(Files.exists(imageRoot))
        assertFalse(Files.exists(receipt))
        mounted()
        rule.onNodeWithText(query).assertDoesNotExist()

        // Enter Home directly before selecting or creating a conversation.
        // Use actual input, not semantics actions that can run on an unfocused window.
        home()
        rule.onNodeWithText(finding).assertDoesNotExist()
        assertFalse(Files.exists(imageRoot))
        speak()
        rule.waitUntil(45_000) {
            val denied = rule.onAllNodesWithText("Radar no disponible").fetchSemanticsNodes().isNotEmpty()
            val unknown = rule.onAllNodesWithText("Cobertura no disponible", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
            if (denied || unknown) {
                throw AssertionError("Objective result denied; root=${Files.exists(imageRoot)}, " +
                    "enrolled=${Files.isRegularFile(receipt)}, denied=$denied, unknown=$unknown")
            }
            rule.onAllNodesWithText(finding).fetchSemanticsNodes().size == 1
        }
        rule.onNodeWithText(coverage).assertExists()
        rule.onNodeWithText("objective:p002b-demo-objective:snapshot:", substring = true).assertExists()
        assertTrue(Files.isRegularFile(receipt))
        val originalDatabases = databaseDigests(imageRoot)
        assertTrue(originalDatabases.size >= 2)

        // Exercise Activity's top-resumed callback independently of onPause.
        // This is callback coverage, not a physical or split-screen acceptance.
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        awaitGone(finding)
        rule.onNodeWithText(query).performScrollTo().performClick()
        awaitText("Radar no disponible")
        // The positive gesture never forces foreground=true: let Android
        // reacquire top-resumed and focus on a new real Activity.
        rule.activityRule.scenario.recreate()
        chat()
        home()
        speak()
        awaitText(finding)
        assertEquals(originalDatabases, databaseDigests(imageRoot))

        chat()
        rule.onNodeWithText(passive).assertExists()
        rule.onNodeWithText(finding).assertDoesNotExist()
        rule.onNodeWithText(query).assertDoesNotExist()
        home()
        rule.onNodeWithText(finding).assertDoesNotExist()
        speak()
        awaitText(finding)

        // A damaged installation witness invalidates an already rendered finding.
        // Only the disposable ProductFirst test installation is modified.
        val originalRecord = Files.readAllBytes(receipt)
        val damagedRecord = "not an installation witness".toByteArray(Charsets.US_ASCII)
        val observed = activeQuery()
        assertTrue(observed.live.value)
        try {
            Files.write(receipt, damagedRecord)
            // Let the real integrity recheck revoke its query before interrogating
            // Compose while the rendered snapshot is being invalidated.
            val stop = SystemClock.elapsedRealtime() + 10_000L
            rule.mainClock.advanceTimeBy(1_250L)
            while (observed.live.value && SystemClock.elapsedRealtime() < stop) {
                SystemClock.sleep(50L)
                rule.mainClock.advanceTimeBy(50L)
            }
            assertFalse("Tampered installation must revoke its live query", observed.live.value)
            rule.waitForIdle()
            rule.onNodeWithText(finding).assertDoesNotExist()
            speak()
            awaitText("Cobertura no disponible · 0 de 6 fuentes vigentes")
            assertArrayEquals(damagedRecord, Files.readAllBytes(receipt))
            rule.onNodeWithText(finding).assertDoesNotExist()
        } finally {
            Files.write(receipt, originalRecord)
        }
        assertEquals(originalDatabases, databaseDigests(imageRoot))

        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        chat()
        rule.onNodeWithText(finding).assertDoesNotExist()
        home()
        rule.onNodeWithText(finding).assertDoesNotExist()
        speak()
        awaitText(finding)
        rule.activityRule.scenario.recreate()
        chat()
        rule.onNodeWithText(finding).assertDoesNotExist()
    }

    @Test fun objectivePortRejectsChatMatterAndNonForegroundWithoutIssuingQuery() {
        // Wait for this rule's real host before teardown; do not strand its async
        // Workspace opener while the following test creates a second Activity.
        mounted()
        rule.activityRule.scenario.onActivity {
            val port = FaroV5ProductObjectiveRadarPort(it.applicationContext) { false }
            assertTrue(port.supports(FaroV5RadarContext.Home))
            assertFalse(port.supports(FaroV5RadarContext.Chat()))
            assertFalse(port.supports(FaroV5RadarContext.Matter("synthetic-unrelated-matter")))
            assertNull(port.begin(FaroV5RadarContext.Home))
            val foreground = FaroV5ProductObjectiveRadarPort(it.applicationContext) { true }
            assertNull(foreground.begin(FaroV5RadarContext.Chat()))
            assertNull(foreground.begin(FaroV5RadarContext.Matter("synthetic-unrelated-matter")))
        }
    }

    private fun activeQuery(): FaroV5RadarUiQuery {
        var result: FaroV5RadarUiQuery? = null
        rule.activityRule.scenario.onActivity { activity ->
            val port = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("objectiveRadar").let {
                it.isAccessible = true
                checkNotNull(it.get(activity))
            }
            val slot = port.javaClass.getDeclaredField("current").let {
                it.isAccessible = true
                it.get(port) as AtomicReference<*>
            }
            result = slot.get() as? FaroV5RadarUiQuery
        }
        return checkNotNull(result)
    }

    private fun speak() {
        val topResumed = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("topResumed").apply {
            isAccessible = true
        }
        val focusPublished = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("focused").apply {
            isAccessible = true
        }
        var last = ""
        val deadline = SystemClock.elapsedRealtime() + 12_000L
        rule.waitUntil(18_000) {
            var valid = false
            var status = "Activity not observed"
            rule.activityRule.scenario.onActivity { app ->
                val top = topResumed.getBoolean(app)
                val published = focusPublished.getBoolean(app)
                val focus = app.hasWindowFocus()
                val locked = app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked
                val interactive = app.getSystemService(PowerManager::class.java)?.isInteractive
                val lifecycle = app.lifecycle.currentState
                val flags = app.window.attributes.flags
                val focusable = flags and android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0
                status = "top=$top, publishedFocus=$published, windowFocus=$focus, " +
                    "locked=$locked, interactive=$interactive, lifecycle=$lifecycle, windowFocusable=$focusable"
                // Gate on native facts. ProductFirst refreshes the witness on the next
                // touch, not on an instrumentation callback or a cached grant.
                valid = top && focus && locked == false && interactive == true
            }
            if (last != status) {
                Log.i("FaroP002BDev", "Focus probe: $status")
                last = status
            }
            // Fail before Compose's own timeout, which does not preserve the predicate state.
            if (!valid && SystemClock.elapsedRealtime() >= deadline) {
                throw AssertionError("El emulador no concedió foco real a ProductFirst: $status")
            }
            valid
        }
        rule.onNodeWithText(query).performScrollTo().performTouchInput { click() }
    }

    private fun mounted() {
        try {
            rule.waitUntil(60_000) {
                try {
                    rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 ||
                        rule.onAllNodes(start).fetchSemanticsNodes().size == 1
                } catch (e: IllegalStateException) {
                    if (e.message?.startsWith("No compose hierarchies found in the app") != true) throw e
                    false
                }
            }
        } catch (failure: AssertionError) {
            var nativeStatus: CharSequence? = null
            rule.activityRule.scenario.onActivity {
                val root = it.findViewById<ViewGroup>(android.R.id.content)
                nativeStatus = (root?.getChildAt(0) as? TextView)?.text
            }
            throw AssertionError("ProductFirst did not mount; native status=$nativeStatus", failure)
        }
    }

    private fun home() {
        mounted()
        rule.onNode(menu).performTouchInput { click() }
        val entry = hasText("Inicio") and hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(entry).fetchSemanticsNodes().size == 1 }
        rule.onNode(entry).performScrollTo().performTouchInput { click() }
        awaitText(query)
        // This heading has no click action and must never qualify as a read gesture.
        rule.onNode(hasText("Radar") and !hasClickAction()).performScrollTo().performTouchInput { click() }
    }

    private fun chat() {
        mounted()
        if (rule.onAllNodesWithText(query).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNode(menu).performTouchInput { click() }
            val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
            val recent = hasText("Nuevo chat") and hasClickAction() and !create
            rule.waitUntil(45_000) {
                rule.onAllNodes(recent).fetchSemanticsNodes().size == 1 ||
                    rule.onAllNodes(create).fetchSemanticsNodes().size == 1
            }
            // Chat is not a primary drawer row. Prefer the real saved conversation.
            if (rule.onAllNodes(recent).fetchSemanticsNodes().size == 1) {
                rule.onNode(recent).performScrollTo().performTouchInput { click() }
            } else {
                rule.onNode(create).performTouchInput { click() }
            }
        }
        rule.waitUntil(45_000) {
            rule.onAllNodes(start).fetchSemanticsNodes().size == 1 ||
                rule.onAllNodesWithText(passive).fetchSemanticsNodes().size == 1
        }
        if (rule.onAllNodes(start).fetchSemanticsNodes().size == 1) rule.onNode(start).performClick()
        awaitText(passive)
    }

    private fun awaitText(text: String) = rule.waitUntil(45_000) {
        rule.onAllNodesWithText(text).fetchSemanticsNodes().size == 1
    }
    private fun awaitGone(text: String) = rule.waitUntil(15_000) {
        rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
    }

    private fun databaseDigests(root: Path): Map<String, List<Byte>> = Files.walk(root).use { tree ->
        tree.filter { file -> file.fileName.toString() == GenerationStoreFiles.REALITY }
            .toList().associate { file ->
                root.relativize(file).toString() to
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)).toList()
            }
    }
}
