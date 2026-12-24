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

import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import android.view.inputmethod.InputMethodManager
import java.io.File
import java.util.UUID
/** New contextual read only. Real expense/receipt belongs to the existing isolated Finance controller. */
@RunWith(AndroidJUnit4::class)
class S4ChatD13M4BContextualExpenseReviewAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val editor=hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
    private val start=hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val menu=hasContentDescription("Abrir menú") and hasClickAction()
    private val queryTag="chat-m4b-expense-consult"
    private val statusTag="chat-m4b-expense-status"
    private fun root():Path {
        var path:Path?=null
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
            assertEquals(35,android.os.Build.VERSION.SDK_INT)
            assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,0.01f)
            assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
            path=it.noBackupFilesDir.toPath()
        }
        return checkNotNull(path)
    }
    private fun openChat() {
        rule.waitUntil(60_000) { count(editor)==1 || count(start)==1 }
        if(count(start)==1)rule.onNode(start).performClick()
        expect(editor)
        awaitView { hasWindowFocus() && findViewWithTag<Button>(queryTag)?.isEnabled==true }
    }
    private fun selectedChat():ConversationId {
        val s=observeSession()
        return checkNotNull(runBlocking(Dispatchers.IO) { s.workspaceReadPort.readSnapshot().activeConversationId })
    }
    private fun consult(expected:String) {
        nativePress(tag=queryTag)
        awaitView { text(statusTag)?.startsWith(expected)==true }
    }
    private fun navigate(key:String) {
        if (key=="FINANZAS") {
            // Same real drawer route as the certified P0-04D4 journey.
            expect(menu)
            rule.onNode(menu).performClick()
            val entry=hasText("Finanzas") and hasClickAction()
            expect(entry)
            rule.onNode(entry).performScrollTo().performClick()
            rule.waitUntil(45_000) { count(hasText("Finanzas") and !hasClickAction())>0 }
            awaitView { hasWindowFocus() && findViewWithTag<View>("p003a-finance")?.isShown==true }
            // D25 keeps Review controls on the separate Cargar movimiento page.
            assertFalse(nativeVisible("p004d2-open"))
            financePress(label="Cargar movimiento")
            awaitView { findViewWithTag<View>("d25-load-detail")?.isShown==true &&
                findViewWithTag<Button>("p004d2-open")?.isShown==true }
        } else {
            require(key=="CHAT")
            val m=hasTestTag("d14-nav-CHAT") and hasClickAction()
            expect(m)
            rule.onNode(m).assertIsDisplayed().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            openChat()
        }
    }
    private fun marker():String {
        val text="M4B marcador local "+UUID.randomUUID().toString().take(8)
        rule.onNode(editor).performTextInput(text)
        rule.onNode(hasText("Enviar") and hasClickAction() and isEnabled()).performClick()
        rule.activityRule.scenario.onActivity { a -> a.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(a.window.decorView.windowToken,0) }
        rule.waitUntil(45_000) {
            var hidden=false
            rule.activityRule.scenario.onActivity { hidden=it.hasWindowFocus() && it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==false }
            hidden && count(hasTestTag("d14-nav-MORE"))==1 && count(hasText(text))>0
        }
        rule.waitForIdle()
        return text
    }
    private fun prepare(chat:String,expense:Path): ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot {
        nativePress(tag="p004d4-chat-start")
        awaitView { text("p004d4-chat-status")?.let { it.startsWith("Revisión pendiente en Finanzas.") || it.startsWith("El chat cambió.") }==true }
        if(nativeText("p004d4-chat-status")?.startsWith("El chat cambió.")==true) {
            assertTrue(reviews(chat).isEmpty()); assertFalse(Files.exists(expense))
            nativePress(tag="p004d4-chat-start")
        }
        awaitView { text("p004d4-chat-status")?.startsWith("Revisión pendiente en Finanzas.")==true }
        val pending=reviews(chat).single()
        assertEquals(ConversationPlanReviewState.PENDING,pending.state); assertNull(pending.receipt)
        assertSealedSeed(expense)
        return pending
    }
    private fun capture(name:String) {
        rule.activityRule.scenario.onActivity { a ->
            val v=a.window.decorView.findViewWithTag<TextView>(statusTag)
            if(v?.isShown==true) v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true)
        }
        rule.waitForIdle()
        val latch=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val c=android.view.Choreographer.getInstance(); c.postFrameCallback { c.postFrameCallback { latch.countDown() } } }
        assertTrue(latch.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(instrumentation.targetContext.filesDir,"chat-d13-m4b").apply { mkdirs() }.resolve("$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        } finally {bitmap.recycle()}
    }

    @Test fun b01SelectedChatReferenceMatchesAuthenticFinanceReceipt() {
        val root=root();openChat(); val expense=root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        val chat=selectedChat().value
        assertFalse(Files.exists(expense)); assertTrue(reviews(chat).isEmpty())
        consult("No hay revisión de gasto registrada")
        assertFalse(Files.exists(expense)); assertTrue(reviews(chat).isEmpty());capture("b01-empty")
        val marker=marker(); val pending=prepare(chat,expense)
        consult("Revisión pendiente en el Chat.")
        assertEquals(pending,reviews(chat).single()); assertSealedSeed(expense);capture("b01-pending")
        assertFalse(nativeVisible("p004d2-approve"));assertFalse(nativeVisible("p004d2-apply"))
        navigate("FINANZAS"); assertFalse(nativeVisible(queryTag))
        financePress(tag="p004d2-open"); awaitView { findViewWithTag<Button>("p004d2-approve")?.isShown==true }
        financePress(tag="p004d2-approve"); awaitView { findViewWithTag<Button>("p004d2-apply")?.isShown==true }
        val approved=reviews(chat).single()
        assertEquals(pending.reviewId,approved.reviewId); assertEquals(ConversationPlanReviewState.APPROVED,approved.state);assertNull(approved.receipt)
        navigate("CHAT"); assertEquals(chat,selectedChat().value)
        consult("Revisión confirmada en el Chat.")
        assertEquals(approved,reviews(chat).single());assertSealedSeed(expense)
        navigate("FINANZAS");financePress(tag="p004d2-open")
        awaitView { findViewWithTag<Button>("p004d2-apply")?.isShown==true }
        financePress(tag="p004d2-apply")
        val receipt=readReceipt();assertLedger(expense,receipt)
        val committed=reviews(chat).single()
        assertEquals(approved.reviewId,committed.reviewId);assertEquals(approved.planFingerprint,committed.planFingerprint)
        assertEquals(ConversationPlanReviewState.COMMITTED,committed.state);assertEquals(receipt,committed.receipt?.receiptId?.value)
        navigate("CHAT");assertEquals(chat,selectedChat().value)
        consult("Recibo registrado en el Chat: $receipt.")
        assertTrue(requireNotNull(nativeText(statusTag)).contains("Consultá Finanzas para verificarlo."))
        assertFalse(nativeVisible("p004d2-apply"));assertEquals(committed,reviews(chat).single());capture("b01-receipt")
        rule.activityRule.scenario.recreate();openChat()
        // ProductFirst cold-start may select an eligible empty chat. Reopen the exact
        // durable original using its recorded identity, never an inferred title.
        if (selectedChat().value != chat) reopenOriginal(chat,marker)
        assertEquals(chat,selectedChat().value);expect(hasText(marker));assertFalse(nativeVisible(statusTag))
        consult("Recibo registrado en el Chat: $receipt.")
        assertEquals(committed,reviews(chat).single())
        expect(menu);rule.onNode(menu).performClick()
        val create=hasContentDescription("Crear una conversación nueva") and hasClickAction()
        expect(create);rule.onNode(create).performClick()
        rule.waitUntil(45_000) { count(create)==0 ||
            runCatching { rule.onNode(create).assertIsNotDisplayed();true }.getOrDefault(false) }
        rule.waitUntil(45_000){runCatching { selectedChat().value!=chat }.getOrDefault(false)}
        openChat();val other=selectedChat().value;assertNotEquals(chat,other);assertFalse(nativeVisible(statusTag))
        consult("No hay revisión de gasto registrada");assertTrue(reviews(other).isEmpty())
        assertFalse(requireNotNull(nativeText(statusTag)).contains(receipt))
        assertLedger(expense,receipt);capture("b01-other")
    }

    @Test fun b02PendingAt200AndReadRevocation() {
        val expense=root().resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT);openChat();val chat=selectedChat().value
        consult("No hay revisión de gasto registrada")
        assertFalse(Files.exists(expense));assertTrue(reviews(chat).isEmpty());capture("b02-empty")
        val pending=prepare(chat,expense)
        consult("Revisión pendiente en el Chat.");assertEquals(pending,reviews(chat).single());capture("b02-pending")
        val stale=observeSession()
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertNull(runBlocking(Dispatchers.IO){stale.readProductExpenseReviewForSelectedChat(ConversationId(chat)){true}})
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED);openChat()
        assertEquals(chat,selectedChat().value);assertFalse(nativeVisible(statusTag));capture("b02-revoked")
        consult("Revisión pendiente en el Chat.")
        assertEquals(pending,reviews(chat).single());assertSealedSeed(expense)
        assertFalse(nativeVisible("p004d2-apply"));capture("b02-reopened")
    }

    private fun reopenOriginal(chat:String,marker:String) {
        val owner=observeSession()
        val row=runBlocking(Dispatchers.IO) {
            val recent=ConversationWorkspaceProjector.project(owner.workspaceReadPort.readSnapshot()).recent
                .filterNot { it.hasPendingReview }
            val original=recent.single { it.id.value==chat &&
                owner.timelineReadPort.readTimeline(it.id)?.messages?.count { msg -> msg.text==marker }==1 }
            val same=recent.filter { it.title==original.title }
            Triple(original.title,same.indexOf(original),same.size)
        }
        expect(menu);rule.onNode(menu).performClick()
        val m=hasText(row.first) and hasClickAction() and !hasContentDescription("Crear una conversación nueva")
        rule.waitUntil(45_000) { count(m)==row.third }
        rule.onAllNodes(m)[row.second].performScrollTo().performClick()
        openChat();expect(hasText(marker));assertEquals(chat,selectedChat().value)
    }

    /** Use only actual visible D25 controls; do not invoke GONE views through tags. */
    private fun financePress(tag:String?=null,label:String?=null) {
        fun View.match():Button? = if(tag!=null) findViewWithTag<Button>(tag)?.takeIf { it.isShown } else {
            val matches=ArrayList<View>()
            findViewsWithText(matches,requireNotNull(label),View.FIND_VIEWS_WITH_TEXT)
            matches.filterIsInstance<Button>().singleOrNull { it.text.toString()==label && it.isShown }
        }
        awaitView(50_000) { hasWindowFocus() && match()?.isEnabled==true }
        rule.activityRule.scenario.onActivity {
            val v=checkNotNull(it.window.decorView.match())
            assertTrue(it.hasWindowFocus() && v.isShown && v.isEnabled)
            v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true)
        }
        awaitView(10_000) { hasWindowFocus() && match()?.getGlobalVisibleRect(Rect())==true }
        rule.activityRule.scenario.onActivity {
            val v=checkNotNull(it.window.decorView.match())
            assertTrue(it.hasWindowFocus() && v.isShown && v.isEnabled && v.getGlobalVisibleRect(Rect()))
            assertTrue(v.performClick())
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

    private fun observeSession(): FaroV5V2CoreDevAuthority.Session {
        val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            .apply { isAccessible = true }
        var session: FaroV5V2CoreDevAuthority.Session? = null
        rule.activityRule.scenario.onActivity { session = field.get(it) as? FaroV5V2CoreDevAuthority.Session }
        return checkNotNull(session)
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
