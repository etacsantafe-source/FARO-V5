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
import ar.com.faro.v5.surface.FaroV5ActivityEventKind
import ar.com.faro.v5.surface.FaroV5ActivitySource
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

/** Ordinary ProductFirst launcher; real committed Workspace, no synthetic Activity rows. */
@RunWith(AndroidJUnit4::class)
class S4ChatD13M4AWorkspaceActivityAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val editor = hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val newChat = hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val send = hasText("Enviar") and hasClickAction() and isEnabled()
    private val consult = hasText("Consultar actividad local") and hasClickAction()
    private val denied = hasText("Actividad no disponible. No se consultaron datos.")
    private val userEvent = hasText("Mensaje de usuario")
    private val summary = hasText("Ver resumen local") and hasClickAction()

    private fun activity() {
        clickTag("d14-nav-MORE")
        expect(hasTestTag("ux01-drawer"))
        val entry = hasText("Actividad") and hasClickAction()
        if (count(entry)==0) click(hasText("Herramientas") and hasClickAction())
        click(entry)
        expect(consult)
    }
    private fun controller(): FaroV5ProductActivityReadController {
        var c: FaroV5ProductActivityReadController? = null
        rule.activityRule.scenario.onActivity {
            val f = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("activityRead")
            f.isAccessible = true
            c = f.get(it) as? FaroV5ProductActivityReadController
        }
        return requireNotNull(c)
    }
    private fun read(c: FaroV5ProductActivityReadController = controller()) =
        runBlocking(Dispatchers.IO) { c.readActivity() }
    private fun backToChat() { clickTag("d14-nav-CHAT"); open() }
    private fun post(text:String) {
        val id=requireNotNull(snapshot().activeConversationId)
        edit(text); click(send); hideIme()
        rule.waitUntil(45_000) { runCatching { timeline(id)?.messages?.any { it.text==text && it.role==ConversationMessageRole.USER && it.state==ConversationMessageState.ACCEPTED }==true }.getOrDefault(false) }
    }
    private fun addMessages(count:Int) {
        val s=session(); val id=requireNotNull(snapshot().activeConversationId)
        runBlocking(Dispatchers.IO) {
            repeat(count) { i ->
                val key="m4a-"+UUID.randomUUID().toString()
                val prior=requireNotNull(s.composerPort.read(id))
                val saved=(s.composerPort.save(ConversationDraftSaveRequest(id,prior.authorityToken,prior.revision,"Dato local $i",IdempotencyKey("$key-save"))) as ConversationDraftWriteResult.Saved).snapshot
                assertTrue(s.composerPort.sendDraft(ConversationDraftSendRequest(
                    ConversationDraftSendCandidate(id,saved.authorityToken,saved.revision,saved.text),
                    ConversationMessageId(key),ConversationTurnId("$key-turn"),System.currentTimeMillis(),IdempotencyKey("$key-send"),
                )) is ConversationTimelineWriteResult.Saved)
            }
            val prior=requireNotNull(s.composerPort.read(id))
            assertTrue(s.composerPort.save(ConversationDraftSaveRequest(id, prior.authorityToken,prior.revision,"BORRADOR PRIVADO M4A",IdempotencyKey("m4a-draft"))) is ConversationDraftWriteResult.Saved)
        }
    }

    private fun activityA01() {
        // IME can deliver an onShown after an earlier hide request. The shell
        // intentionally removes bottom navigation during that transition.
        // Require the real window, keyboard and target to be stable first.
        open()
        hideIme()
        val more=hasTestTag("d14-nav-MORE")
        var firstStable:Long?=null
        rule.waitUntil(45_000) {
            var nativeReady=false
            rule.activityRule.scenario.onActivity {
                nativeReady=it.hasWindowFocus() &&
                    it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==false
            }
            val visible=nativeReady && count(more)==1 &&
                runCatching { rule.onNode(more).assertIsDisplayed();true }.getOrDefault(false)
            if (!visible) firstStable=null
            val now=android.os.SystemClock.elapsedRealtime()
            if (visible && firstStable==null) firstStable=now
            visible && now-requireNotNull(firstStable)>=700
        }
        rule.waitForIdle()
        activity()
    }

    @Test fun a01RealHistoryCoverageAndBoundedPage() {
        open(); assertEnvironment()
        val original=session()
        activityA01(); inspect(denied); assertNull(read())
        click(consult); inspect(hasText("No hay mensajes registrados en el Chat local. No se consultaron otros módulos."))
        assertTrue(requireNotNull(read()).entries.isEmpty()); capture("a01-empty")
        backToChat(); assertNull(read())
        val text="Mensaje auténtico privado "+UUID.randomUUID().toString()
        post(text)
        activityA01(); inspect(denied); click(consult); inspect(userEvent)
        val one=requireNotNull(read())
        assertTrue(one.workspaceOnly); assertTrue(one.completeWithinSources); assertEquals(1,one.entries.size)
        assertEquals(FaroV5ActivityEventKind.WORKSPACE_USER_MESSAGE,one.entries.single().kind)
        assertEquals(FaroV5ActivitySource.WORKSPACE_MESSAGE,one.entries.single().source)
        assertTrue(one.entries.single().timestampEpochMillis>0)
        assertEquals(0,count(hasText(text))); capture("a01-message")
        backToChat(); click(menu); click(newChat); drawerClosed(); open()
        addMessages(50)
        activityA01(); inspect(denied); click(consult)
        inspect(hasText("Actividad del Chat local. Cobertura parcial: hasta 50 mensajes; pueden existir más. No se consultaron otros módulos."))
        val page=requireNotNull(read())
        assertEquals(50,page.entries.size); assertFalse(page.completeWithinSources)
        assertTrue(page.entries.zipWithNext().all { (a,b) -> a.timestampEpochMillis>=b.timestampEpochMillis })
        assertEquals(50,page.entries.map { it.opaqueId }.distinct().size)
        assertTrue(page.entries.all { it.source==FaroV5ActivitySource.WORKSPACE_MESSAGE && it.kind==FaroV5ActivityEventKind.WORKSPACE_USER_MESSAGE })
        assertEquals(0,count(hasText("BORRADOR PRIVADO M4A"))); click(summary)
        inspect(hasText("Resumen local solicitado: 50 mensajes registrados.",substring=true))
        assertEquals(0,count(hasText("aplicaciones confirmadas",substring=true))); capture("a01-bounded")
        assertNull(original.readProductWorkspaceActivity { false })
    }

    @Test fun a02RevocationOnNavigationAndRecreation() {
        open(); assertEnvironment(); post("Mensaje visible para Actividad local")
        activity(); inspect(denied); val first=controller(); assertNull(read(first))
        click(consult); inspect(userEvent); assertEquals(1,requireNotNull(read(first)).entries.size)
        capture("a02-authorized")
        backToChat(); rule.waitUntil(30_000) { read(first)==null }
        activity(); inspect(denied); assertNull(read()); capture("a02-revoked")
        click(consult); inspect(userEvent)
        val staleSession=session(); val stale=controller()
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertNull(read(stale)); assertNull(staleSession.readProductWorkspaceActivity { true })
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        open(); activity(); inspect(denied); assertNull(read())
        click(consult); inspect(userEvent); assertEquals(1,requireNotNull(read()).entries.size)
        rule.activityRule.scenario.recreate(); open(); activity(); inspect(denied)
        assertNull(read()); capture("a02-recreated")
    }

    private fun count(m:SemanticsMatcher)=runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(45_000) { count(m)>0 }
    private fun inspect(m:SemanticsMatcher) {
        val list=hasTestTag("product-activity-list")
        rule.waitUntil(45_000) {
            count(m)>0 || (count(list)==1 && runCatching {
                rule.onNode(list).performScrollToNode(m)
                count(m)>0
            }.getOrDefault(false))
        }
        val n=rule.onNode(m)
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
        try {File(ctx.filesDir,"chat-d13-m4a").apply{mkdirs()}.resolve("$name.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
        }} finally {bitmap.recycle()}
    }
    private fun shell(command:String)=ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
