package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.workspace.*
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
class S4P004BBudgetPreviewReviewAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val a = ConversationId("p004b-chat-a")
    private val b = ConversationId("p004b-chat-b")
    private val idle = "Revisión de prueba. No aplica cambios."

    @Test fun budgetPreviewUsesCanonicalChatAndRevokesWithoutApply() {
        mounted()
        lateinit var home: Path
        rule.activityRule.scenario.onActivity {
            home = it.noBackupFilesDir.toPath()
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            assertTrue("Expected certified Finance read-only assets",
                FaroV5ProductFinanceSyntheticRead.isOffered(it))
        }
        val financeRoot = home.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        assertFalse(Files.exists(financeRoot))
        val seededSession = session()
        val store = workspace(seededSession)
        val create = store.javaClass.methods.single {
            it.parameterTypes.contentEquals(arrayOf(WorkspaceCreateRequest::class.java, ProductChatCommitFence::class.java))
        }
        for ((id, name) in listOf(a to "Chat demo A", b to "Chat demo B")) {
            assertTrue(create.invoke(store, WorkspaceCreateRequest(
                ConversationWorkspaceEntry(id, name, 100L), store.snapshot().revision,
                IdempotencyKey("seed-${id.value}"),
            ), null) is WorkspaceWriteResult.Committed)
        }
        select(seededSession, a, "initial-a")
        rule.activityRule.scenario.recreate()
        mounted()
        val active = session()
        assertEquals(a, workspace(active).snapshot().workspace.activeConversationId)
        val before = realityBytes(home)
        assertTrue(before.isNotEmpty())
        finance()
        awaitNative { status() == idle }
        assertTrue(readReviews(active, a).isEmpty())
        withFocus {
            val opening = button("p004b-open")
            assertTrue(opening.performClick())
            opening.performClick()
        }
        awaitNative { status()?.contains("Chat demo A") == true && buttonOrNull("p004b-confirm") != null }
        val original = readReviews(active, a).single()
        assertEquals(ConversationPlanReviewState.PENDING, original.state)
        assertTrue(readReviews(active, b).isEmpty())
        // Switch the actual canonical Workspace, without replacing the captured native control.
        select(active, b, "switch-b")
        select(active, a, "return-a")
        withFocus { button("p004b-confirm").performClick() }
        awaitNative { status()?.startsWith("Revisión no disponible") == true }
        assertEquals(original, readReviews(active, a).single())

        withFocus { button("p004b-open").performClick() }
        awaitNative { buttonOrNull("p004b-confirm") != null }
        rule.activityRule.scenario.onActivity {
            val view = it.window.decorView
            val old = view.button("p004b-confirm")
            it.onTopResumedActivityChanged(false)
            old.performClick()
            assertEquals(idle, view.status())
            assertNull(view.buttonOrNull("p004b-confirm"))
        }
        assertEquals(original, readReviews(active, a).single())

        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        mounted()
        if (!hasPanel()) finance()
        awaitNative { status() == idle }
        assertEquals(original, readReviews(session(), a).single())
        withFocus { button("p004b-open").performClick() }
        awaitNative { status()?.contains("Chat demo A") == true && buttonOrNull("p004b-confirm") != null }
        withFocus { button("p004b-confirm").performClick() }
        awaitNative { status()?.contains("Revisión confirmada. No se aplicó nada.") == true }
        val confirmed = readReviews(session(), a).single()
        assertEquals(original.reviewId, confirmed.reviewId)
        assertEquals(ConversationPlanReviewState.APPROVED, confirmed.state)
        assertNull(confirmed.receipt)
        assertNull(confirmed.transactionId)
        assertTrue(readReviews(session(), b).isEmpty())

        rule.activityRule.scenario.recreate()
        mounted()
        if (!hasPanel()) finance()
        awaitNative { status() == idle }
        withFocus { button("p004b-open").performClick() }
        awaitNative { status()?.contains("Revisión confirmada. No se aplicó nada.") == true && buttonOrNull("p004b-confirm") == null }
        assertEquals(confirmed, readReviews(session(), a).single())
        assertTrue(workspace(session()).snapshot().workspace.conversations.single { it.id == a }.hasPendingReview)
        withFocus { button("p004b-discard").performClick() }
        awaitNative { status()?.contains("Revisión descartada.") == true }
        val released = readReviews(session(), a).single()
        assertEquals(confirmed.reviewId, released.reviewId)
        assertEquals(ConversationPlanReviewState.DISCARDED, released.state)
        assertNull(released.receipt)
        assertFalse(workspace(session()).snapshot().workspace.conversations.single { it.id == a }.hasPendingReview)

        select(session(), b, "choose-b")
        withFocus { button("p004b-open").performClick() }
        awaitNative { status()?.contains("Chat demo B") == true && buttonOrNull("p004b-discard") != null }
        withFocus { button("p004b-discard").performClick() }
        awaitNative { status()?.contains("Revisión descartada.") == true }
        val discarded = readReviews(session(), b).single()
        assertEquals(ConversationPlanReviewState.DISCARDED, discarded.state)
        assertNull(discarded.receipt)
        assertNull(discarded.transactionId)
        assertFalse(Files.exists(financeRoot))
        assertEquals(before, realityBytes(home))
    }

    private fun select(s: FaroV5V2CoreDevAuthority.Session, id: ConversationId, key: String) =
        runBlocking(Dispatchers.IO) { assertTrue(s.selectionPort.select(id, IdempotencyKey(key)) is ConversationSelectionResult.Saved) }

    private fun session(): FaroV5V2CoreDevAuthority.Session {
        var found: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity {
            val field = it.javaClass.getDeclaredField("session").apply { isAccessible = true }
            found = field.get(it) as? FaroV5V2CoreDevAuthority.Session
        }
        return checkNotNull(found)
    }
    private fun workspace(s: FaroV5V2CoreDevAuthority.Session): ConversationWorkspaceStore {
        val field = s.javaClass.getDeclaredField("graph").apply { isAccessible = true }
        return checkNotNull((field.get(s) as FaroV5GenerationStoreGraph).workspace)
    }
    private fun readReviews(s: FaroV5V2CoreDevAuthority.Session, chat: ConversationId) =
        runBlocking(Dispatchers.IO) { workspace(s).reviews(chat) }

    private fun mounted() = rule.waitUntil(60_000) {
        try { rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 }
        catch (e: IllegalStateException) {
            if (e.message?.startsWith("No compose hierarchies found in the app") != true) throw e
            false
        }
    }
    private fun finance() {
        rule.onNode(menu).performClick()
        val entry = hasText("Finanzas") and hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(entry).fetchSemanticsNodes().size == 1 }
        rule.onNode(entry).performScrollTo().performClick()
        val destination = hasText("Finanzas") and !hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(destination).fetchSemanticsNodes().isNotEmpty() }
        try {
            awaitNative { findViewWithTag<View>("p004b-controls") != null }
        } catch (failure: AssertionError) {
            var nativeMount = false
            var sdkOffered = false
            rule.activityRule.scenario.onActivity {
                val f = it.javaClass.getDeclaredField("financeView").apply { isAccessible = true }
                nativeMount = f.get(it) != null
                sdkOffered = FaroV5ProductFinanceSyntheticRead.isOffered(it)
            }
            throw AssertionError("Finance destination reached: nativeMount=$nativeMount, imageOffered=$sdkOffered", failure)
        }
    }
    private fun hasPanel(): Boolean {
        var present = false
        rule.activityRule.scenario.onActivity { present = it.window.decorView.findViewWithTag<View>("p004b-controls") != null }
        return present
    }
    private fun withFocus(block: View.() -> Unit) {
        awaitNative { hasWindowFocus() && buttonOrNull("p004b-open") != null }
        rule.activityRule.scenario.onActivity {
            assertTrue(it.hasWindowFocus())
            it.window.decorView.block()
        }
    }
    private fun awaitNative(condition: View.() -> Boolean) {
        val stop = SystemClock.elapsedRealtime() + 40_000
        while (SystemClock.elapsedRealtime() < stop) {
            var ready = false
            rule.activityRule.scenario.onActivity { ready = it.window.decorView.condition() }
            if (ready) return
            SystemClock.sleep(100)
        }
        var status: String? = null
        rule.activityRule.scenario.onActivity { status = it.window.decorView.status() }
        throw AssertionError("Estado de revisión no alcanzado: $status")
    }
    private fun View.status() = findViewWithTag<TextView>("p004b-status")?.text?.toString()
    private fun View.buttonOrNull(name: String) = findViewWithTag<Button>(name)
    private fun View.button(name: String) = checkNotNull(buttonOrNull(name))
    private fun realityBytes(home: Path): Map<String, List<Byte>> = Files.walk(home).use { files ->
        files.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            home.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }
}
