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
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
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
class S4P0BExactIncomeAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val freshChat = hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val drawerCreate = hasContentDescription("Crear una conversación nueva")
    private val marker = "P0-B: ingreso ficticio sin conexión"

    @Test fun recordsOneSyntheticIncomeThroughSelectedChat() {
        val root = verifyLauncher()
        val income = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_INCOME_ROOT)
        val expense = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        val account = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_ROOT)
        val read = root.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        val budget = root.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertFalse(Files.exists(income))
        assertFalse(Files.exists(budget))

        click(freshChat)
        val editor = hasSetTextAction()
        rule.waitUntil(45_000) { count(editor) > 0 }
        rule.onAllNodes(editor)[count(editor) - 1].performTextInput(marker)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        expect(hasText(marker))
        rule.activityRule.scenario.onActivity { it.window.insetsController?.hide(WindowInsets.Type.ime()) }
        val chat = observeMarkerChat().first
        navigate("Finanzas")
        awaitView { text("p0b-status") != null }
        nativePress(label = "Consultar cuenta demo ARS")
        awaitView { text("p003a-current") == "Saldo al corte: ARS 50,00" }
        val readSeal = realDigests(read)
        assertTrue(readSeal.size >= 2)
        assertFalse("Read cannot install income", Files.exists(income))
        // Unmount the read gesture before starting the separate write Review.
        returnToChat()
        navigate("Finanzas")
        awaitView { text("p003a-current") == null && text("p0b-status") != null }
        nativePress(tag = "p0b-open")
        awaitView { findViewWithTag<Button>("p0b-approve") != null }
        assertFalse("Income must not install D1B", Files.exists(account))
        val companion = companionDigests(income)
        assertFalse(nativeVisible("p0b-apply"))
        // The visible gesture is revoked on going to a different destination.
        navigate("Inicio")
        navigate("Finanzas")
        awaitView { text("p0b-status") == "Ingreso ficticio separado. No cambia tus saldos." }
        assertFalse(nativeVisible("p0b-approve"))
        nativePress(tag = "p0b-open")
        awaitView { findViewWithTag<Button>("p0b-approve") != null }
        nativePress(tag = "p0b-approve")
        awaitView { findViewWithTag<Button>("p0b-apply") != null }
        assertFalse(requireNotNull(nativeText("p0b-status")).contains("Recibo confirmado:"))
        nativePress(tag = "p0b-apply")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p0b-apply"))
        assertLedger(income, receipt)
        assertFalse(Files.exists(account))
        assertFalse("Income must not install the expense profile", Files.exists(expense))
        assertEquals(companion, companionDigests(income))
        assertEquals(readSeal, realDigests(read))
        assertFalse("Income cannot install budget", Files.exists(budget))
        Log.i("FaroP0BTest", "P0B phase=1 pid=${Process.myPid()} receipt=$receipt chat=$chat")
    }

    @Test fun newProcessReadsSameIncomeReceiptWithoutWritingAgain() {
        val root = verifyLauncher()
        val income = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_INCOME_ROOT)
        val expense = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        val account = root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_ROOT)
        val read = root.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        val budget = root.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        assertTrue(Files.isDirectory(income) && Files.isDirectory(read))
        assertFalse("Income must not install D1B", Files.exists(account))
        val companion = companionDigests(income)
        val readSeal = realDigests(read)

        // A distinct chat must not inherit the original result, even with the same title.
        expect(menu)
        rule.onNode(menu).performClick()
        val create = drawerCreate and hasClickAction()
        expect(create)
        rule.onNode(create).performClick()
        navigate("Finanzas")
        nativePress(tag = "p0b-open")
        awaitView { text("p0b-status")?.startsWith("No se confirmó ningún resultado.") == true }
        assertFalse(nativeVisible("p0b-apply"))

        returnToChat()
        navigate("Finanzas")
        nativePress(tag = "p0b-open")
        val receipt = readReceipt()
        assertFalse(nativeVisible("p0b-apply"))
        assertLedger(income, receipt)
        assertFalse(Files.exists(account))
        assertFalse("Income must not install the expense profile", Files.exists(expense))
        assertEquals(companion, companionDigests(income))
        assertEquals(readSeal, realDigests(read))
        assertFalse(Files.exists(budget))
        Log.i("FaroP0BTest", "P0B phase=2 pid=${Process.myPid()} receipt=$receipt chat=${observeMarkerChat().first}")
    }

    private fun selectedDirectory(root: Path): Path {
        val generation = Sql16DevSyntheticEnrollment.PRODUCT_INCOME_GENERATION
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
            assertEquals(1L, number("SELECT count(*) FROM finance_account WHERE account_id='p0b-fixture-ars' AND currency_code='ARS'"))
            assertEquals(1L, number("SELECT count(*) FROM finance_account_opening WHERE amount_minor=5000"))
            assertEquals(1L, number("SELECT count(*) FROM finance_opening_confirmation WHERE amount_minor=5000 AND provenance='fixture-only'"))
            assertEquals(2L, number("SELECT revision FROM finance_state"))
            assertEquals(1L, number("SELECT count(*) FROM finance_entry"))
            assertEquals(1L, number("SELECT count(*) FROM finance_entry WHERE entry_id='p0b-single-income' " +
                "AND account_id='p0b-fixture-ars' AND amount_minor=1234 AND kind='INCOME' " +
                "AND currency_code='ARS' AND concept='Ingreso ficticio DEV' AND category='prueba-dev' " +
                "AND effective_at_epoch_millis=4102488000000 AND recorded_at_epoch_millis=4102488000000 " +
                "AND provenance_label='p0b-dev-fixture'"))
            assertEquals(6234L, number("SELECT sum(amount_minor) FROM finance_account_opening") +
                number("SELECT sum(CASE kind WHEN 'INCOME' THEN amount_minor ELSE -amount_minor END) FROM finance_entry"))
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
        Log.i("FaroP0BTest", "Finance destination observed before native controls")
        awaitView { findViewWithTag<View>("p003a-finance") != null }
    }

    private fun readReceipt(): String {
        awaitView(60_000) { text("p0b-status")?.contains("Recibo confirmado: ") == true }
        return Regex("Recibo confirmado: ([A-Za-z0-9:_-]{1,160})")
            .find(requireNotNull(nativeText("p0b-status")))?.groupValues?.get(1)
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
        throw AssertionError("P0-B UI not ready; finance=${nativeText("p003a-status")} , account=${nativeText("p0b-status")}")
    }

    private fun realDigests(root: Path): Map<String, List<Byte>> = Files.walk(root).use { tree ->
        tree.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }
}
