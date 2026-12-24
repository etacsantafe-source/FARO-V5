package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.click as tap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.surface.FaroV5AssistantRequestMode
import ar.com.faro.v5.surface.FaroV5ReviewDisclosureMode
import ar.com.faro.v5.surface.FaroV5SurfaceHost
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** D13/D05 ProductFirst only. Real local Workspace, no remote IA or business writes. */
@RunWith(AndroidJUnit4::class)
class S4ChatD13M3AComposerAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val editor = hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
    private val expand = hasTestTag("chat-d13-expand-editor")
    private val reduce = hasTestTag("chat-d13-reduce-editor")
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val newChat = hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val send = hasText("Enviar") and hasClickAction() and isEnabled()
    private val save = hasText("Guardar borrador") and hasClickAction() and isEnabled()

    @Test fun e01ExpandedEditorRealImeAndSingleAcceptedMessage() {
        open(); assertEnvironment()
        val id = requireNotNull(snapshot().activeConversationId)
        val original = requireNotNull(draft(id))
        assertTrue(original.text.isEmpty())
        val before = requireNotNull(timeline(id)).messages
        val initial = "Texto local D13 " + UUID.randomUUID().toString().take(8)
        val long = (1..9).joinToString("\n") { "$initial · línea $it" }
        inspect(editor); capture("e01-compact-light")
        theme(true)
        assertEquals(id, snapshot().activeConversationId)
        edit(long); waitIme(true)
        assertEquals(long, contents()); assertEquals(original, draft(id))
        assertEquals(before, timeline(id)?.messages)
        click(expand)
        expect(reduce); assertEquals(long, contents())
        inspect(editor); waitIme(true); capture("e01-expanded-dark")
        val edited = long.replace("línea 1", "primera corregida").replace("línea 9", "última corregida")
        edit(edited); assertEquals(edited, contents())
        click(reduce); expect(expand); assertEquals(edited, contents())
        assertEquals(original, draft(id)); assertEquals(before, timeline(id)?.messages)
        inspect(send); rule.onNode(send).assertHeightIsAtLeast(48.dp)
        waitIme(true)
        click(send)
        hideIme()
        rule.waitUntil(60_000) {
            runCatching { timeline(id)?.messages?.count { it.role==ConversationMessageRole.USER &&
                it.state==ConversationMessageState.ACCEPTED && it.text==edited } == 1 }.getOrDefault(false)
        }
        val after = requireNotNull(timeline(id)).messages
        assertEquals(before.size+1, after.size)
        assertEquals(1, after.count { it.text==edited && it.role==ConversationMessageRole.USER })
        assertTrue(after.none { it.role==ConversationMessageRole.FARO && it.turnId==after.last().turnId })
        expect(editor); assertEquals("", contents())
        capture("e01-sent")
        theme(false)
    }

    @Test fun e02CanonicalDraftSurvivesConversationAndRecreation() {
        open(); assertEnvironment()
        val a = requireNotNull(snapshot().activeConversationId)
        val seed = "Identidad D13 " + UUID.randomUUID().toString().take(8)
        edit(seed); click(send); hideIme()
        rule.waitUntil(60_000) { runCatching { timeline(a)?.messages?.any { it.text==seed } == true }.getOrDefault(false) }
        val text = "Borrador D13 propio\nSegunda línea\nTercera línea"
        val initial = requireNotNull(draft(a))
        edit(text); click(expand); assertEquals(text, contents())
        assertEquals(initial, draft(a))
        hideIme(); click(save)
        rule.waitUntil(45_000) { runCatching { draft(a)?.text==text }.getOrDefault(false) }
        val persisted = requireNotNull(draft(a))
        assertTrue(persisted.revision>initial.revision)
        inspect(hasText("Borrador guardado en este dispositivo.")); capture("e02-saved")
        clickTag("d14-nav-INICIO")
        expect(hasText("Inicio") and hasTestTag("ux01-title"))
        clickTag("d14-nav-CHAT"); open()
        assertEquals(a,snapshot().activeConversationId); assertEquals(text,contents())
        expect(expand)
        val title = snapshot().conversations.single { it.id==a }.title
        click(menu); click(newChat)
        rule.waitUntil(45_000) { runCatching { snapshot().activeConversationId?.let { it!=a } == true }.getOrDefault(false) }
        drawerClosed(); open()
        val b = requireNotNull(snapshot().activeConversationId)
        assertNotEquals(a,b); assertEquals("",contents()); expect(expand)
        assertEquals(persisted,draft(a))
        click(menu)
        click(hasText(title) and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Selected,false))
        rule.waitUntil(45_000) { runCatching { snapshot().activeConversationId==a }.getOrDefault(false) }
        drawerClosed(); open(); assertEquals(text,contents()); expect(expand)
        click(expand)
        rule.activityRule.scenario.recreate(); open()
        assertEquals(a,snapshot().activeConversationId); assertEquals(text,contents()); expect(expand)
        try {
            shell("settings put system accelerometer_rotation 0")
            shell("settings put system user_rotation 1")
            awaitOrientation(Configuration.ORIENTATION_LANDSCAPE); open()
            assertEquals(a,snapshot().activeConversationId); assertEquals(text,contents()); expect(expand)
        } finally {
            shell("settings put system user_rotation 0")
            awaitOrientation(Configuration.ORIENTATION_PORTRAIT); open()
        }
        assertEquals(a,snapshot().activeConversationId); assertEquals(text,contents()); expect(expand)
        assertEquals(persisted,draft(a)); assertTrue(draft(b)?.text.isNullOrEmpty())
        capture("e02-restored")
    }

    @Test fun e03ReviewAndUnknownReachableWithExpandedEditorAndIme() {
        open(); assertEnvironment()
        val canonical = session()
        val id = requireNotNull(snapshot().activeConversationId)
        val decisions=AtomicInteger(); val applies=AtomicInteger()
        val pending=ConversationPlanReviewSnapshot(id,"d13-pending","synthetic-owner",0,
            PlanFingerprint("d13-pending-fingerprint"),"Revisión sintética pendiente")
        val unknown=ConversationPlanReviewSnapshot(id,"d13-unknown","synthetic-owner",0,
            PlanFingerprint("d13-unknown-fingerprint"),"Resultado incierto sintético",
            state=ConversationPlanReviewState.RECOVERING_UNKNOWN,transactionId=TransactionId("d13-unknown-transaction"))
        val rejected=ConversationPlanReviewSnapshot(id,"d13-rejected","synthetic-owner",0,
            PlanFingerprint("d13-rejected-fingerprint"),"Resultado rechazado sintético",
            state=ConversationPlanReviewState.REJECTED,transactionId=TransactionId("d13-rejected-transaction"))
        val review=object:ConversationReviewPort {
            override suspend fun reviews(conversationId:ConversationId)=
                if(conversationId==id) listOf(pending,unknown,rejected) else emptyList()
            override suspend fun decide(intent:ConversationPlanReviewIntent,idempotencyKey:IdempotencyKey):ConversationReviewDecision {
                decisions.incrementAndGet(); return ConversationReviewDecision.Rejected
            }
        }
        val apply=object:ConversationApplyRequestPort {
            override suspend fun request(context:ConversationPlanReviewContext):ConversationApplyHostOutcome {
                applies.incrementAndGet(); return ConversationApplyHostOutcome.RecoveryRequired
            }
        }
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(activity=it,workspaceReadPort=canonical.workspaceReadPort,
                timelineReadPort=canonical.timelineReadPort,composerPort=canonical.composerPort,
                selectionPort=canonical.selectionPort,reviewPort=review,applyRequestPort=apply,
                reviewDisclosureMode=FaroV5ReviewDisclosureMode.EXPLICIT_OPEN,
                assistantRequestMode=FaroV5AssistantRequestMode.EXPLICIT_CONSULT,s4NavigationMode=true)
        }
        expect(editor)
        val initial = draft(id)
        edit("Borrador sintético sin efecto\n" + (1..6).joinToString("\n") { "Línea de edición $it" })
        waitIme(true); click(expand); expect(reduce)
        inspect(hasText("Pendiente de revisión"))
        inspect(hasText("Revisar cambios") and hasClickAction()); capture("e03-pending")
        click(hasText("Revisar cambios") and hasClickAction())
        inspect(hasText("Confirmar propuesta") and hasClickAction())
        inspect(hasText("Verificando si los cambios se aplicaron"))
        inspect(hasText("Revisar estado") and hasClickAction()); capture("e03-unknown")
        click(hasText("Revisar estado") and hasClickAction())
        inspect(hasText("Verificar resultado") and hasClickAction())
        inspect(hasText("No se aplicaron los cambios")); capture("e03-rejected")
        inspect(editor); expect(reduce); assertTrue(contents().contains("Línea de edición 6"))
        assertEquals(initial,draft(id)); assertEquals(0,decisions.get()); assertEquals(0,applies.get())
        hideIme()
        // Same shared surface with ProductVisual off: no new editor action or modified authority.
        rule.activityRule.scenario.onActivity {
            FaroV5SurfaceHost.install(activity=it,workspaceReadPort=canonical.workspaceReadPort,
                timelineReadPort=canonical.timelineReadPort,composerPort=canonical.composerPort,
                selectionPort=canonical.selectionPort,s4NavigationMode=false)
        }
        expect(hasSetTextAction()); assertEquals(0,count(expand)); assertEquals(0,count(reduce))
        assertEquals(0,decisions.get()); assertEquals(0,applies.get())
    }

    private fun count(m:SemanticsMatcher)=runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(45_000) { count(m)>0 }
    private fun inspect(m:SemanticsMatcher) {
        expect(m); val n=rule.onNode(m)
        runCatching { n.performScrollTo() }; n.assertIsDisplayed()
    }
    private fun click(m:SemanticsMatcher) {
        inspect(m); rule.onNode(m).performClick();rule.waitForIdle()
    }
    private fun clickTag(tag:String)=click(hasTestTag(tag))
    private fun contents()=rule.onNode(editor).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun edit(text:String) {
        inspect(editor); val n=rule.onNode(editor); n.performTouchInput { tap() }; n.performTextClearance();n.performTextInput(text)
        rule.waitForIdle()
    }
    private fun open() {
        rule.waitUntil(60_000) { count(editor)==1 || count(start and isEnabled())==1 }
        if(count(start and isEnabled())==1)click(start and isEnabled())
        expect(editor)
        rule.waitUntil(45_000) {
            var ok=false;rule.activityRule.scenario.onActivity {ok=it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
            ok
        }
    }
    private fun drawerClosed() {
        rule.waitUntil(45_000) {
            count(newChat)==0 || runCatching { rule.onNode(newChat).assertIsNotDisplayed(); true }.getOrDefault(false)
        }
    }
    private fun awaitOrientation(want:Int) {
        rule.waitUntil(45_000) {
            var ok=false
            rule.activityRule.scenario.onActivity { ok=it.resources.configuration.orientation==want }
            ok
        }
    }
    private fun assertEnvironment() = rule.activityRule.scenario.onActivity {
        assertEquals(35,android.os.Build.VERSION.SDK_INT)
        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,0.01f)
        assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
    }
    private fun waitIme(visible:Boolean) {
        rule.waitUntil(30_000) {
            var actual=false
            rule.activityRule.scenario.onActivity {actual=it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true}
            actual==visible
        }
    }
    private fun hideIme() {
        rule.activityRule.scenario.onActivity {a->a.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(a.window.decorView.windowToken,0)}
        waitIme(false);rule.waitForIdle()
    }
    private fun theme(dark:Boolean) {
        shell("cmd uimode night "+(if(dark) "yes" else "no"))
        rule.waitUntil(45_000) {
            var ok=false;rule.activityRule.scenario.onActivity {ok=(it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==
                (if(dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)}
            ok
        }
        open()
    }
    private fun session():FaroV5V2CoreDevAuthority.Session {
        var value:FaroV5V2CoreDevAuthority.Session?=null
        rule.activityRule.scenario.onActivity {
            val f=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session")
            f.isAccessible=true; value=f.get(it) as? FaroV5V2CoreDevAuthority.Session
        }
        return requireNotNull(value)
    }
    private fun snapshot()=session().let {s->runBlocking(Dispatchers.IO){s.workspaceReadPort.readSnapshot()}}
    private fun draft(id:ConversationId)=session().let {s->runBlocking(Dispatchers.IO){s.composerPort.read(id)}}
    private fun timeline(id:ConversationId)=session().let {s->runBlocking(Dispatchers.IO){s.timelineReadPort.readTimeline(id)}}
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle {val c=android.view.Choreographer.getInstance();c.postFrameCallback {c.postFrameCallback {frames.countDown()}}}
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {File(ctx.filesDir,"chat-d13-m3a").apply{mkdirs()}.resolve("$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
        }} finally {bitmap.recycle()}
    }
    private fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
