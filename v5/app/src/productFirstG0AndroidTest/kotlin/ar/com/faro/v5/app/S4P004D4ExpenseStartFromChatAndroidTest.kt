package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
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
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceProjector
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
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
class S4P004D4ExpenseStartFromChatAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val freshChat = hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val drawerCreate = hasContentDescription("Crear una conversación nueva")
    private val marker = "D4: gasto ficticio sin conexión"

    @Test fun startsOnlyPendingInChatAndAppliesOnceInFinance() {
        val root = verifyLauncher()
        val expense = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        val siblingRoots = listOf(Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_ROOT,
            FaroV5ProductFinanceWriteEnrollment.ROOT, Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_ROOT)
        assertFalse("No active Chat means no expense starter", nativeVisible("p004d4-chat-start"))
        assertFalse(Files.exists(expense))

        // A Compose tree can exist while the emulator home activity still owns the window.
        awaitView { hasWindowFocus() }
        expect(freshChat)
        rule.onNode(freshChat).performClick()
        rule.waitUntil(45_000) { count(hasSetTextAction()) > 0 }
        awaitStartEnabled()
        val selectedBeforeRotation = selectedChat()
        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        checkRotatedChat(selectedBeforeRotation)
        assertFalse("Landscape without a gesture cannot initialize expense", Files.exists(expense))
        rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)
        checkRotatedChat(selectedBeforeRotation)
        assertFalse("Rotation without a gesture cannot initialize expense", Files.exists(expense))

        // Change the canonical revision while this start control is already armed.
        val editor = hasSetTextAction()
        rule.waitUntil(45_000) { count(editor) > 0 }
        rule.onAllNodes(editor)[count(editor) - 1].performTextInput(marker)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        expect(hasText(marker))
        rule.activityRule.scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.ime()) }
        val chat = selectedBeforeRotation.value
        assertEquals(selectedBeforeRotation, selectedChat())
        val owner = observeSession()
        rule.waitUntil(35_000) {
            runBlocking(Dispatchers.IO) {
                owner.timelineReadPort.readTimeline(selectedBeforeRotation)?.messages?.count { it.text == marker } == 1
            }
        }
        assertTrue(reviews(chat).isEmpty())
        assertFalse(Files.exists(expense))
        nativePress(tag = "p004d4-chat-start")
        awaitView { text("p004d4-chat-status")?.startsWith("El chat cambió.") == true }
        assertTrue(reviews(chat).isEmpty())
        assertFalse("Stale gesture must not enroll", Files.exists(expense))
        Log.i("FaroD4", "Stale gesture stopped before enrollment")

        doubleStart()
        awaitView { text("p004d4-chat-status")?.startsWith("Revisión pendiente en Finanzas.") == true }
        val pending = reviews(chat).single()
        assertEquals(ConversationPlanReviewState.PENDING, pending.state)
        assertTrue(pending.reviewId.startsWith("p004d2:"))
        assertNull(pending.receipt)
        assertFalse(nativeVisible("p004d2-approve"))
        assertFalse(nativeVisible("p004d2-apply"))
        assertSealedSeed(expense)
        val companion = companionDigests(expense)
        for (sibling in siblingRoots) assertFalse(Files.exists(root.resolve(sibling)))

        navigate("Finanzas")
        assertFalse(nativeVisible("p004d4-chat-start"))
        nativePress(tag = "p004d2-open")
        awaitView { findViewWithTag<Button>("p004d2-approve") != null }
        assertEquals(pending, reviews(chat).single())
        assertFalse(nativeVisible("p004d2-apply"))
        assertSealedSeed(expense)
        nativePress(tag = "p004d2-approve")
        awaitView { findViewWithTag<Button>("p004d2-apply") != null }
        val approved = reviews(chat).single()
        assertEquals(pending.reviewId, approved.reviewId)
        assertEquals(pending.planFingerprint, approved.planFingerprint)
        assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
        assertSealedSeed(expense)
        nativePress(tag = "p004d2-apply")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p004d2-apply"))
        assertLedger(expense, receipt)
        assertEquals(companion, companionDigests(expense))
        for (sibling in siblingRoots) assertFalse(Files.exists(root.resolve(sibling)))
        val committed = reviews(chat).single()
        assertEquals(pending.reviewId, committed.reviewId)
        assertEquals(pending.planFingerprint, committed.planFingerprint)
        assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
        assertEquals(receipt, committed.receipt?.receiptId?.value)
        Log.i("FaroD4", "D4 phase=1 pid=${Process.myPid()} receipt=$receipt chat=$chat")
    }

    private fun awaitStartEnabled() =
        awaitView { hasWindowFocus() && findViewWithTag<Button>("p004d4-chat-start")?.isEnabled == true }

    private fun selectedChat(): ConversationId {
        val session = observeSession()
        return checkNotNull(runBlocking(Dispatchers.IO) { session.workspaceReadPort.readSnapshot().activeConversationId })
    }

    private fun checkRotatedChat(expectedChat: ConversationId) {
        // Landscape may use a permanent drawer and intentionally omit the compact menu.
        rule.waitUntil(45_000) { count(hasSetTextAction()) > 0 }
        awaitStartEnabled()
        assertEquals("Rotation changed the owner selection", expectedChat, selectedChat())
        Log.i("FaroD4", "Orientation, focus, editor, and original selection confirmed")
    }

    private fun rotate(target: Int, expected: Int) {
        var original: FaroV5ProductFirstDevActivity? = null
        rule.activityRule.scenario.onActivity {
            original = it
            it.requestedOrientation = target
        }
        rule.waitUntil(45_000) {
            var recreatedAndFocused = false
            rule.activityRule.scenario.onActivity {
                recreatedAndFocused = it !== original && it.hasWindowFocus() &&
                    it.resources.configuration.orientation == expected
            }
            recreatedAndFocused
        }
    }

    private fun doubleStart() {
        awaitStartEnabled()
        rule.activityRule.scenario.onActivity {
            val button = checkNotNull(it.window.decorView.findViewWithTag<Button>("p004d4-chat-start"))
            assertTrue(button.performClick())
            assertFalse(button.isEnabled)
            // Even a queued accessibility click cannot re-enter the same action.
            button.performClick()
        }
    }

    private fun reviews(chat: String): List<ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot> =
        observeSession().let { session ->
            runBlocking(Dispatchers.IO) {
                val noMutation = ProductChatCommitFence { error("read-only test observation") }
                checkNotNull(session.withExactProductExpenseWorkspace(noMutation, { true }) { workspace, _, _, _ ->
                    runBlocking { workspace.reviews(ConversationId(chat)) }
                })
            }
        }

    private fun assertSealedSeed(expense: Path) {
        val file = selectedDirectory(expense).resolve(GenerationStoreFiles.REALITY)
        for (suffix in listOf("-wal", "-shm", "-journal"))
            assertFalse(Files.exists(file.resolveSibling(file.fileName.toString() + suffix)))
        val rel = expense.relativize(file).joinToString("/")
        val sealed = Files.readAllLines(expense.resolve(".sql16-bootstrap-image")).map { it.split('\t') }
            .single { it.size == 4 && it[0] == "F" && it[1] == rel }[3]
        val hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        // Read bytes only: an SQLite probe here could change pristine sidecar state.
        assertEquals(sealed, hash)
    }

    @Test fun newProcessReadsSameExpenseReceiptWithoutWritingAgain() {
        val root = verifyLauncher()
        val expense = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        val account = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_ROOT)
        val budget = root.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertTrue(Files.isDirectory(expense))
        assertFalse("Expense must not install D1B", Files.exists(account))
        val companion = companionDigests(expense)

        // A distinct chat must not inherit the original result, even with the same title.
        expect(menu)
        rule.onNode(menu).performClick()
        val create = drawerCreate and hasClickAction()
        expect(create)
        rule.onNode(create).performClick()
        navigate("Finanzas")
        nativePress(tag = "p004d2-open")
        awaitView { text("p004d2-status")?.startsWith("No se confirmó ningún resultado.") == true }
        assertFalse(nativeVisible("p004d2-apply"))

        returnToChat()
        navigate("Finanzas")
        nativePress(tag = "p004d2-open")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p004d2-apply"))
        assertLedger(expense, receipt)
        assertFalse(Files.exists(account))
        assertEquals(companion, companionDigests(expense))
        assertFalse(Files.exists(budget))
        Log.i("FaroD4", "D4 phase=2 pid=${Process.myPid()} receipt=$receipt chat=${observeMarkerChat().id}")
    }

    private fun selectedDirectory(root: Path): Path {
        val generation = Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_GENERATION
        val hash = MessageDigest.getInstance("SHA-256").digest(generation.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return root.resolve("generations").resolve("generation-$hash")
    }

    private fun companionDigests(root: Path): Map<String, List<Byte>> {
        val dir = selectedDirectory(root)
        return GenerationStoreFiles.WORKSPACE_V2.filterNot { it == GenerationStoreFiles.REALITY }.associateWith {
            MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(dir.resolve(it))).toList()
        }.also { assertEquals(4, it.size) }
    }

    private fun assertLedger(root: Path, receipt: String) {
        val file = selectedDirectory(root).resolve(GenerationStoreFiles.REALITY)
        // Observation after a confirmed commit only; never use a probe that can create
        // SQLite sidecars before the pristine enrollment check.
        android.database.sqlite.SQLiteDatabase.openDatabase(file.toString(), null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { sql ->
            fun number(query: String, args: Array<String>? = null): Long =
                sql.rawQuery(query, args).use { row -> assertTrue(row.moveToFirst()); row.getLong(0) }
            assertEquals(1L, number("SELECT count(*) FROM finance_account"))
            assertEquals(1L, number("SELECT count(*) FROM finance_account WHERE account_id='p004d2-fixture-ars' AND currency_code='ARS'"))
            assertEquals(1L, number("SELECT count(*) FROM finance_account_opening WHERE amount_minor=5000"))
            assertEquals(1L, number("SELECT count(*) FROM finance_opening_confirmation WHERE amount_minor=5000 AND provenance='fixture-only'"))
            assertEquals(2L, number("SELECT revision FROM finance_state"))
            assertEquals(1L, number("SELECT count(*) FROM finance_entry"))
            assertEquals(1L, number("SELECT count(*) FROM finance_entry WHERE entry_id='p004d2-single-expense' " +
                "AND account_id='p004d2-fixture-ars' AND amount_minor=1234 AND kind='EXPENSE' " +
                "AND currency_code='ARS' AND concept='Gasto ficticio DEV' AND category='prueba-dev' " +
                "AND effective_at_epoch_millis=4102488000000 AND recorded_at_epoch_millis=4102488000000 " +
                "AND provenance_label='p004d2-dev-fixture'"))
            assertEquals(1L, number("SELECT count(*) FROM execution_receipt WHERE receipt_id=?", arrayOf(receipt)))
            assertEquals(1L, number("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
            for (table in listOf("finance_transfer", "finance_budget_limit", "reality_outbox"))
                assertEquals(0L, number("SELECT count(*) FROM $table"))
        }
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

    private data class DrawerIdentity(val id: String, val title: String, val index: Int, val count: Int)

    private fun returnToChat() {
        // Resolve identity by the exact durable message, not an assumed drawer title.
        val row = observeMarkerChat()
        val existing = hasText(row.title) and hasClickAction() and !drawerCreate
        expect(menu)
        rule.onNode(menu).performClick()
        rule.waitUntil(45_000) { count(existing) == row.count }
        rule.onAllNodes(existing)[row.index].performScrollTo().performClick()
        rule.waitUntil(45_000) { count(hasText(marker)) > 0 }
        assertEquals(row.id, selectedChat().value)
    }

    private fun observeSession(): FaroV5V2CoreDevAuthority.Session {
        val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            .apply { isAccessible = true }
        var session: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { session = field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return checkNotNull(session)
    }

    private fun observeMarkerChat(): DrawerIdentity {
        val owner = observeSession()
        return runBlocking(Dispatchers.IO) {
            val projected = ConversationWorkspaceProjector.project(owner.workspaceReadPort.readSnapshot())
            val rows = projected.recent.filterNot { it.hasPendingReview }
            val selected = rows.single { row ->
                owner.timelineReadPort.readTimeline(row.id)?.messages?.count { it.text == marker } == 1
            }
            val sameTitle = rows.filter { it.title == selected.title }
            DrawerIdentity(selected.id.value, selected.title, sameTitle.indexOf(selected), sameTitle.size)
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
        Log.i("FaroD4", "Finance destination observed before native controls")
        awaitView { findViewWithTag<View>("p003a-finance") != null }
    }

    private fun readReceipt(): String {
        awaitView(60_000) { text("p004d2-status")?.contains("Recibo confirmado: ") == true }
        return Regex("Recibo confirmado: ([A-Za-z0-9:_-]{1,160})")
            .find(requireNotNull(nativeText("p004d2-status")))?.groupValues?.get(1)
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
        var summary = ""
        rule.activityRule.scenario.onActivity { activity ->
            val decor = activity.window.decorView
            val start = decor.findViewWithTag<Button>("p004d4-chat-start")
            summary = "focus=${activity.hasWindowFocus()}, start=${start != null}, enabled=${start?.isEnabled}, " +
                "chat=${decor.text("p004d4-chat-status")}, finance=${decor.text("p004d2-status")}"
        }
        throw AssertionError("P0-04D4 UI did not reach the expected state: $summary")
    }
}
