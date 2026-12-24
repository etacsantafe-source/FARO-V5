package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.RippleDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.click as tap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationMessageId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceProjector
import ar.com.faro.v5.kernel.contracts.ProductChatCommitFence
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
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

/** Differential combined journeys. No injected owner, model, Review or Apply. */
@RunWith(AndroidJUnit4::class)
class S4ChatD13M5IntegratedAndroidTest {
    @get:Rule val rule=createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private val editor=hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
    private val start=hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val menu=hasContentDescription("Abrir menú") and hasClickAction()
    private val create=hasContentDescription("Crear una conversación nueva") and hasClickAction()
    private val save=hasText("Guardar borrador") and hasClickAction()
    private val denied=hasText("Actividad no disponible. No se consultaron datos.")
    private val consult=hasText("Consultar actividad local") and hasClickAction()
    data class Source(val chat:ConversationId,val msg:ConversationMessageId,val text:String)

    @Test fun m01DraftBookmarkActivityAndThemesAt100() {
        val root=environment()
        theme(false);openChat()
        val a=send("M5 fuente local A")
        bookmark(a)
        val textA="Borrador A, no enviar\nConservar al abrir la fuente"
        saveDraft(a.chat,textA)
        val persistedA=draft(a.chat)
        newChat()
        val b=send("M5 fuente local B")
        assertNotEquals(a.chat,b.chat)
        val textB="Borrador B independiente"
        saveDraft(b.chat,textB)
        val persistedB=draft(b.chat)
        assertEquals(persistedA,draft(a.chat))
        val activity=activityRead()
        assertEquals(2,requireNotNull(activity.second).entries.size)
        assertTrue(activity.second!!.workspaceOnly)
        assertEquals(0,count(hasText(textA)));assertEquals(0,count(hasText(textB)))
        capture("m01-activity")
        catalog()
        assertNull(runBlocking(Dispatchers.IO){activity.first.readActivity()})
        assertStyled(tag="m4d-query")
        press(tag="m4d-query");waitText("Referencias activas")
        assertStyled(label="Abrir fuente")
        capture("m01-guardados-light")
        press(label="Abrir fuente");openChat()
        assertEquals(a.chat,selected());assertEquals(textA,contents());expect(hasText(a.text))
        assertEquals(persistedA,draft(a.chat));assertEquals(persistedB,draft(b.chat))
        assertEquals(1L,bookmarkReceipts(root))
        assertFalse(Files.exists(root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)))
        theme(true);openChat()
        // Reopen the saved source explicitly if the normal cold-start chooses another conversation.
        catalog();press(tag="m4d-query");waitText("Referencias activas")
        assertStyled(tag="m4d-query");assertStyled(label="Abrir fuente")
        capture("m01-guardados-dark")
        press(label="Abrir fuente");openChat()
        assertEquals(a.chat,selected());assertEquals(textA,contents())
        assertEquals(persistedA,draft(a.chat));assertEquals(persistedB,draft(b.chat))
        assertEquals(1L,bookmarkReceipts(root))
        assertFalse(Files.exists(root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)))
        capture("m01-draft-restored")
        theme(false)
    }

    @Test fun m02PendingReviewDraftAndCombinedNavigationAt200() {
        val root=environment();theme(true);openChat()
        val a=send("M5 revisión real y Guardados")
        bookmark(a)
        val expense=root.resolve(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
        assertFalse(Files.exists(expense))
        val pending=prepare(a.chat)
        assertSeed(expense)
        val text="Borrador pendiente M5\n"+(1..6).joinToString("\n"){"Línea $it sin enviar"}
        edit(text)
        click(hasTestTag("chat-d13-expand-editor"))
        expect(hasTestTag("chat-d13-reduce-editor"));assertEquals(text,contents())
        rule.waitUntil(45_000){imeVisible()}
        capture("m02-editor-dark")
        hideIme()
        click(hasTestTag("chat-d13-reduce-editor"));click(save)
        rule.waitUntil(45_000){runCatching{draft(a.chat)?.text==text}.getOrDefault(false)}
        val persisted=draft(a.chat)
        assertPending(a.chat,pending)
        press(tag="chat-m4b-expense-consult")
        waitText("Revisión pendiente en el Chat.",prefix=true)
        assertStyled(tag="chat-m4b-expense-consult")
        capture("m02-pending-dark")

        val activity=activityRead()
        assertEquals(1,requireNotNull(activity.second).entries.size)
        catalog()
        assertNull(runBlocking(Dispatchers.IO){activity.first.readActivity()})
        press(tag="m4d-query");waitText("Referencias activas")
        assertStyled(label="Abrir fuente")
        capture("m02-guardados-dark")
        press(label="Abrir fuente");openChat()
        assertEquals(a.chat,selected());assertEquals(text,contents())
        assertEquals(persisted,draft(a.chat));assertPending(a.chat,pending)
        waitText("Hay cambios pendientes en este Chat.",prefix=true)
        assertStartClosed()

        // The authenticated existing Finance dialog is reached via the real D25 page.
        hideIme()
        rule.activityRule.scenario.onActivity {
            assertTrue("Authenticated synthetic Finance fixture not offered",
                FaroV5ProductFinanceSyntheticRead.isOffered(it.applicationContext))
        }
        val financeNav=hasTestTag("d14-nav-FINANZAS") and hasClickAction()
        expect(financeNav)
        rule.onNode(financeNav).assertIsDisplayed().performClick()
        expect(hasTestTag("ux01-title") and hasText("Finanzas"))
        rule.onNode(financeNav).assertIsSelected()
        try {
            rule.waitUntil(60_000) {
                var mounted=false
                rule.activityRule.scenario.onActivity {
                    mounted=it.hasWindowFocus() && it.window.decorView.findViewWithTag<View>("p003a-finance")?.isShown==true
                }
                mounted
            }
        } catch (failure:Throwable) {
            var diagnostic=""
            rule.activityRule.scenario.onActivity {
                diagnostic="offer=${FaroV5ProductFinanceSyntheticRead.isOffered(it.applicationContext)} focus=${it.hasWindowFocus()} lifecycle=${it.lifecycle.currentState} mount=${it.window.decorView.findViewWithTag<View>("p003a-finance")!=null}"
            }
            throw AssertionError("Native Finance not mounted after canonical D14 destination: $diagnostic",failure)
        }
        press(label="Cargar movimiento")
        press(tag="p004d2-open")
        waitView{findViewWithTag<Button>("p004d2-approve")?.isShown==true}
        assertFalse(nativeShown("p004d2-apply"))
        assertPending(a.chat,pending);assertSeed(expense)
        click(hasTestTag("d14-nav-CHAT") and hasClickAction());openChat()
        assertEquals(a.chat,selected());assertEquals(text,contents())
        assertEquals(persisted,draft(a.chat));assertPending(a.chat,pending)
        assertStartClosed();press(tag="chat-m4b-expense-consult")
        waitText("Revisión pendiente en el Chat.",prefix=true)
        theme(false);openChat()
        if(selected()!=a.chat) selectExisting(a)
        assertEquals(a.chat,selected());assertEquals(text,contents())
        assertEquals(persisted,draft(a.chat));assertPending(a.chat,pending)
        waitText("Hay cambios pendientes en este Chat.",prefix=true)
        assertStartClosed();assertStyled(tag="chat-m4b-expense-consult")
        press(tag="chat-m4b-expense-consult")
        waitText("Revisión pendiente en el Chat.",prefix=true)
        assertSeed(expense);assertEquals(1L,bookmarkReceipts(root))
        capture("m02-pending-light")
    }

    private fun environment():Path {
        var root:Path?=null
        rule.activityRule.scenario.onActivity {
            assertEquals(35,android.os.Build.VERSION.SDK_INT)
            assertEquals("ar.com.faro.alpha.productfirstdev",it.packageName)
            assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,0.01f)
            assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
            root=it.noBackupFilesDir.toPath()
        }
        return checkNotNull(root)
    }
    private fun session():FaroV5V2CoreDevAuthority.Session {
        var s:FaroV5V2CoreDevAuthority.Session?=null
        rule.activityRule.scenario.onActivity {
            val f=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply{isAccessible=true}
            s=f.get(it) as? FaroV5V2CoreDevAuthority.Session
        }
        return checkNotNull(s)
    }
    private fun selected():ConversationId {val s=session();return checkNotNull(runBlocking(Dispatchers.IO){s.workspaceReadPort.readSnapshot().activeConversationId})}
    private fun draft(id:ConversationId)=session().let{s->runBlocking(Dispatchers.IO){s.composerPort.read(id)}}
    private fun contents()=rule.onNode(editor).fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    private fun edit(text:String) {
        expect(editor);val n=rule.onNode(editor);n.performTouchInput{tap()};n.performTextClearance();n.performTextInput(text);rule.waitForIdle()
    }
    private fun saveDraft(id:ConversationId,text:String) {
        edit(text);hideIme();click(save)
        rule.waitUntil(45_000){runCatching{draft(id)?.text==text}.getOrDefault(false)}
        assertEquals(text,contents())
    }
    private fun send(text:String):Source {
        val chat=selected()
        edit(text);click(hasText("Enviar") and hasClickAction() and isEnabled());hideIme()
        val s=session()
        rule.waitUntil(45_000){runCatching{runBlocking(Dispatchers.IO){s.timelineReadPort.readTimeline(chat)?.messages?.any{it.text==text}==true}}.getOrDefault(false)}
        val message=runBlocking(Dispatchers.IO){checkNotNull(s.timelineReadPort.readTimeline(chat)).messages.single{it.text==text}}
        assertEquals(chat,selected());return Source(chat,message.id,text)
    }
    private fun bookmark(a:Source) {
        click(hasTestTag("m4d-bookmark-menu-"+a.msg.value))
        click(hasText("Guardar / Quitar") and hasClickAction())
        expect(hasText("Guardar mensaje"));click(hasTestTag("m4d-bookmark-confirm-"+a.msg.value))
        expect(hasText("Guardados actualizado"))
    }
    private fun newChat() {
        val old=selected();hideIme();click(menu);click(create)
        rule.waitUntil(45_000){runCatching{selected()!=old}.getOrDefault(false)}
        rule.waitUntil(45_000){count(create)==0 || runCatching{rule.onNode(create).assertIsNotDisplayed();true}.getOrDefault(false)}
        openChat()
    }
    private fun selectExisting(a:Source) {
        val s=session()
        val rows=runBlocking(Dispatchers.IO){ConversationWorkspaceProjector.project(s.workspaceReadPort.readSnapshot()).recent}
        val row=rows.single{it.id==a.chat}
        val same=rows.filter{it.title==row.title && it.hasPendingReview==row.hasPendingReview}
        val label=row.title+(if(row.hasPendingReview)" · Cambios pendientes" else "")
        click(menu)
        val m=hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("ux01-drawer"))
        rule.waitUntil(45_000){count(m)==same.size}
        rule.onAllNodes(m)[same.indexOf(row)].performScrollTo().performClick()
        openChat();assertEquals(a.chat,selected())
    }
    private fun more(label:String) {
        hideIme();click(hasTestTag("d14-nav-MORE") and hasClickAction());expect(hasTestTag("ux01-drawer"))
        val m=hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("ux01-drawer"))
        if(count(m)==0)click(hasText("Herramientas") and hasClickAction() and hasAnyAncestor(hasTestTag("ux01-drawer")))
        click(m)
    }
    private fun catalog() {
        more("Guardados");waitView{findViewWithTag<View>("m4d-bookmarks")?.isShown==true}
        waitText("No se consultaron Guardados.")
    }
    private fun activityRead():Pair<FaroV5ProductActivityReadController,ar.com.faro.v5.surface.FaroV5ActivityPage?> {
        more("Actividad");expect(denied)
        var late:FaroV5ProductActivityReadController?=null
        rule.activityRule.scenario.onActivity {
            val f=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("activityRead").apply{isAccessible=true}
            late=f.get(it) as? FaroV5ProductActivityReadController
        }
        val c=checkNotNull(late);assertNull(runBlocking(Dispatchers.IO){c.readActivity()})
        click(consult)
        rule.waitUntil(45_000){count(hasText("Mensaje de usuario"))>0}
        return c to runBlocking(Dispatchers.IO){c.readActivity()}
    }
    private fun reviews(id:ConversationId)=session().let{s->runBlocking(Dispatchers.IO){
        checkNotNull(s.withExactProductExpenseWorkspace(ProductChatCommitFence{error("read-only")},{true}){ owner,_,_,_->runBlocking{owner.reviews(id)}})
    }}
    private fun prepare(id:ConversationId):ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot {
        press(tag="p004d4-chat-start")
        waitView{val t=text("p004d4-chat-status");t?.startsWith("El chat cambió.")==true || t?.startsWith("Revisión pendiente en Finanzas.")==true}
        if(nativeText("p004d4-chat-status")?.startsWith("El chat cambió.")==true){
            assertTrue(reviews(id).isEmpty());press(tag="p004d4-chat-start")
        }
        waitText("Revisión pendiente en Finanzas.",prefix=true)
        val p=reviews(id).single();assertEquals(ConversationPlanReviewState.PENDING,p.state);assertNull(p.receipt);return p
    }
    private fun assertPending(id:ConversationId,old:ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot) {
        val p=reviews(id).single()
        assertEquals(old.reviewId,p.reviewId);assertEquals(old.planFingerprint,p.planFingerprint)
        assertEquals(ConversationPlanReviewState.PENDING,p.state);assertNull(p.transactionId);assertNull(p.receipt)
    }
    private fun assertSeed(root:Path) {
        val generation=Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_GENERATION
        val sha=MessageDigest.getInstance("SHA-256").digest(generation.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)}
        val f=root.resolve("generations/generation-$sha").resolve(GenerationStoreFiles.REALITY)
        for(s in listOf("-wal","-shm","-journal"))assertFalse(Files.exists(f.resolveSibling(f.fileName.toString()+s)))
        val rel=root.relativize(f).joinToString("/")
        val hash=Files.readAllLines(root.resolve(".sql16-bootstrap-image")).map{it.split('\t')}.single{it.size==4 && it[0]=="F" && it[1]==rel}[3]
        assertEquals(hash,MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f)).joinToString(""){"%02x".format(it.toInt() and 255)})
    }
    private fun bookmarkReceipts(root:Path):Long {
        val f=FaroV5V2CoreDevAuthority.Session::class.java.getDeclaredField("graph").apply{isAccessible=true}
        val graph=f.get(session()) as ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
        val path=graph.generationDirectory.resolve("auxiliary.db").toRealPath()
        assertTrue(path.startsWith(root.resolve(FaroV5ProductFirstDevActivity.PRIVATE_ROOT).toRealPath()))
        return android.database.sqlite.SQLiteDatabase.openDatabase(path.toString(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use {db->
            db.rawQuery("SELECT count(*) FROM bookmark_receipt",null).use{c->assertTrue(c.moveToFirst());c.getLong(0)}
        }
    }
    private fun assertStartClosed()=waitView{findViewWithTag<Button>("p004d4-chat-start")?.let{it.isShown && !it.isEnabled}==true}
    private fun openChat(){rule.waitUntil(60_000){count(editor)==1 || count(start)==1};if(count(start)==1)click(start);expect(editor);waitView{hasWindowFocus()}}
    private fun count(m:SemanticsMatcher)=runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size}.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(45_000){count(m)==1}
    private fun click(m:SemanticsMatcher){expect(m);val n=rule.onNode(m);runCatching{n.performScrollTo()};n.assertIsDisplayed().performClick();rule.waitForIdle()}
    private fun imeVisible():Boolean {var v=false;rule.activityRule.scenario.onActivity{v=it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true};return v}
    private fun hideIme() {
        var stable:Long?=null
        rule.waitUntil(45_000){
            var hidden=false
            rule.activityRule.scenario.onActivity{
                val decor=it.window.decorView
                if(decor.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true)
                    it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(decor.windowToken,0)
                hidden=it.hasWindowFocus() && decor.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==false
            }
            if(!hidden)stable=null
            if(hidden && stable==null)stable=SystemClock.elapsedRealtime()
            hidden && SystemClock.elapsedRealtime()-requireNotNull(stable)>=600
        }
    }
    private fun theme(dark:Boolean) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("cmd uimode night "+(if(dark)"yes" else "no"))).bufferedReader().use{it.readText()}
        rule.waitUntil(45_000){var ok=false;rule.activityRule.scenario.onActivity{ok=(it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==(if(dark)Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)};ok}
    }
    private fun View.matchButton(tag:String?,label:String?):Button?{
        if(tag!=null)return findViewWithTag<Button>(tag)?.takeIf{it.isShown}
        val all=ArrayList<View>();findViewsWithText(all,requireNotNull(label),View.FIND_VIEWS_WITH_TEXT)
        return all.filterIsInstance<Button>().singleOrNull{it.text.toString()==label && it.isShown}
    }
    private fun press(tag:String?=null,label:String?=null){
        waitView{hasWindowFocus() && matchButton(tag,label)?.isEnabled==true}
        rule.activityRule.scenario.onActivity{val v=checkNotNull(it.window.decorView.matchButton(tag,label));v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true)}
        waitView{hasWindowFocus() && matchButton(tag,label)?.getGlobalVisibleRect(Rect())==true}
        rule.activityRule.scenario.onActivity{val v=checkNotNull(it.window.decorView.matchButton(tag,label));assertTrue(it.hasWindowFocus() && v.isShown && v.isEnabled && v.performClick())}
    }
    private fun assertStyled(tag:String?=null,label:String?=null){
        waitView{matchButton(tag,label)?.isShown==true}
        rule.activityRule.scenario.onActivity{
            val v=checkNotNull(it.window.decorView.matchButton(tag,label));val style=FaroV5ProductNativeStyle(it)
            assertTrue(v.background is RippleDrawable);assertEquals(0f,v.elevation,0.01f)
            assertTrue(v.minimumHeight>=style.dp(48));assertTrue(v.currentTextColor in setOf(style.primary,style.onPrimaryContainer,style.muted))
        }
    }
    private fun View.text(tag:String)=findViewWithTag<TextView>(tag)?.text?.toString()
    private fun nativeText(tag:String):String?{var s:String?=null;rule.activityRule.scenario.onActivity{s=it.window.decorView.text(tag)};return s}
    private fun nativeShown(tag:String):Boolean{var b=false;rule.activityRule.scenario.onActivity{b=it.window.decorView.findViewWithTag<View>(tag)?.isShown==true};return b}
    private fun waitText(label:String,prefix:Boolean=false)=waitView{
        val views=ArrayList<View>();findViewsWithText(views,label,View.FIND_VIEWS_WITH_TEXT)
        views.filterIsInstance<TextView>().any{it.isShown && if(prefix)it.text.toString().startsWith(label) else it.text.toString()==label}
    }
    private fun waitView(condition:View.()->Boolean){
        val end=SystemClock.elapsedRealtime()+55_000
        while(SystemClock.elapsedRealtime()<end){var ok=false;rule.activityRule.scenario.onActivity{ok=it.window.decorView.condition()};if(ok)return;SystemClock.sleep(100)}
        throw AssertionError("Expected current visible integrated Chat state not reached")
    }
    private fun capture(name:String){
        rule.waitForIdle();val latch=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle{val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{latch.countDown()}}}
        assertTrue(latch.await(5,java.util.concurrent.TimeUnit.SECONDS));instrumentation.waitForIdleSync()
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try{File(instrumentation.targetContext.filesDir,"chat-d13-m5").apply{mkdirs()}.resolve("$name.png").outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}}
        finally{bitmap.recycle()}
    }
}
