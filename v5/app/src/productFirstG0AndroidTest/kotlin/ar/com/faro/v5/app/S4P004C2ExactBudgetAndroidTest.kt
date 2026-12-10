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
class S4P004C2ExactBudgetAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val a = ConversationId("p004b-chat-a")
    private val b = ConversationId("p004b-chat-b")

    @Test fun exactSyntheticBudgetCommitsOnceAndShowsSameReceiptAfterRecreate() {
        mounted()
        lateinit var home: Path
        rule.activityRule.scenario.onActivity {
            home = it.noBackupFilesDir.toPath()
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
        }
        val seeded = session()
        val store = workspace(seeded)
        val create = store.javaClass.methods.single {
            it.parameterTypes.contentEquals(arrayOf(WorkspaceCreateRequest::class.java, ProductChatCommitFence::class.java))
        }
        for ((id, title) in listOf(a to "Chat presupuesto A", b to "Chat presupuesto B")) {
            assertTrue(create.invoke(store, WorkspaceCreateRequest(
                ConversationWorkspaceEntry(id, title, 100L), store.snapshot().revision,
                IdempotencyKey("seed-${id.value}"),
            ), null) is WorkspaceWriteResult.Committed)
        }
        select(seeded, a, "p004c2-start-a")
        rule.activityRule.scenario.recreate()
        mounted()
        val initial = realityBytes(home)
        assertTrue(initial.isNotEmpty())
        val write = home.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertFalse(Files.exists(write))
        finance()

        withFocus { button("p004c2-open").performClick() }
        awaitNative { buttonOrNull("p004c2-approve") != null && status()?.contains("Chat presupuesto A") == true }
        assertNull(buttonState("p004c2-apply"))
        val current = session()
        select(current, b, "p004c2-switch-b")
        select(current, a, "p004c2-return-a")
        withFocus { button("p004c2-approve").performClick() }
        awaitNative { status()?.startsWith("No se confirmó") == true }
        assertEquals(ConversationPlanReviewState.PENDING, readReviews(current, a).single().state)
        assertTrue(readReviews(current, b).isEmpty())

        withFocus { button("p004c2-open").performClick() }
        awaitNative { buttonOrNull("p004c2-approve") != null }
        withFocus { button("p004c2-approve").performClick() }
        awaitNative { buttonOrNull("p004c2-apply") != null }
        assertNull(readReviews(current, a).single().receipt)
        withFocus {
            val apply = button("p004c2-apply")
            apply.performClick()
            apply.performClick()
        }
        awaitNative { status()?.contains("Recibo confirmado: ") == true }
        val committed = readReviews(current, a).single()
        val receipt = checkNotNull(committed.receipt)
        assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
        assertEquals(committed.transactionId, receipt.transactionId)
        assertTrue(Files.exists(write))

        rule.activityRule.scenario.recreate()
        mounted()
        if (!hasPanel()) finance()
        withFocus { button("p004c2-open").performClick() }
        awaitNative { status()?.contains("Recibo confirmado: ${receipt.receiptId.value}") == true }
        assertNull(buttonState("p004c2-apply"))
        assertEquals(committed, readReviews(session(), a).single())
        val witness = home.resolve("faro-p004c2-exact-budget-intent-v1.witness")
        val authentic = Files.readAllBytes(witness)
        val changed = authentic.copyOf().apply { this[0] = (this[0].toInt() xor 1).toByte() }
        try {
            Files.write(witness, changed)
            withFocus { button("p004c2-open").performClick() }
            awaitNative { status()?.startsWith("No se confirmó") == true }
            assertTrue(Files.readAllBytes(witness).contentEquals(changed))
            assertEquals(committed, readReviews(session(), a).single())
        } finally { Files.write(witness, authentic) }
        assertEquals(initial, realityBytes(home).filterKeys { it in initial })
        assertFalse(Files.exists(home.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)))
    }

    private fun buttonState(tag: String): String? {
        var text: String? = null
        rule.activityRule.scenario.onActivity { text = it.window.decorView.buttonOrNull(tag)?.text?.toString() }
        return text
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
            awaitNative { findViewWithTag<View>("p004c2-open") != null }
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
        rule.activityRule.scenario.onActivity { present = it.window.decorView.findViewWithTag<View>("p004c2-open") != null }
        return present
    }
    private fun withFocus(block: View.() -> Unit) {
        awaitNative { hasWindowFocus() && buttonOrNull("p004c2-open") != null }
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
    private fun View.status() = findViewWithTag<TextView>("p004c2-status")?.text?.toString()
    private fun View.buttonOrNull(name: String) = findViewWithTag<Button>(name)
    private fun View.button(name: String) = checkNotNull(buttonOrNull(name))
    private fun realityBytes(home: Path): Map<String, List<Byte>> = Files.walk(home).use { files ->
        files.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            home.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }
}
