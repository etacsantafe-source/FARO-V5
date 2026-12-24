package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationMessageId
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceProjector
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

/** Ordinary ProductFirst host, actual local Workspace/Auxiliary, no mocked ports. */
@RunWith(AndroidJUnit4::class)
class S4ChatD13M4DBookmarksAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val editor = hasTestTag("chat-d13-composer-editor") and hasSetTextAction()
    private val start = hasContentDescription("Empezar una conversación") and hasClickAction() and isEnabled()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()

    data class Source(val chat:ConversationId, val msg:ConversationMessageId, val text:String)
    data class Saved(val chat:String,val msg:String,val folder:String?,val favorite:Int,val lifecycle:String)
    data class Aux(val items:List<Saved>,val folders:Map<String,String>,val receipts:Long)

    @Test fun d01RealBookmarkFolderLifecycleAndExactSource() {
        val root=environment()
        openChat()
        val initial=aux(root)
        assertTrue(initial.items.isEmpty()); assertEquals(0L,initial.receipts)
        val reality=realityHash(root)
        val a=send("Guardados M4D fuente A")
        openMessageTools(a)
        click(hasText("Guardar / Quitar") and hasClickAction())
        expect(hasText("Guardar mensaje"))
        assertEquals(initial,aux(root))
        click(hasText("Cancelar") and hasClickAction())
        assertEquals(initial,aux(root))

        save(a)
        val saved=aux(root)
        assertEquals(1L,saved.receipts)
        assertEquals(listOf(Saved(a.chat.value,a.msg.value,null,0,"ACTIVE")),saved.items)
        capture("d01-saved")

        // A different real conversation must not be mistaken for the saved source.
        newChat()
        val b=send("Guardados M4D fuente B")
        assertNotEquals(a.chat,b.chat);assertNotEquals(a.msg,b.msg)
        catalog()
        assertNoReadYet()
        assertEquals(saved,aux(root))
        press(tag="m4d-query")
        waitText("Referencias activas")
        capture("d01-catalog")

        press(label="Crear carpeta")
        enterName("Recetas")
        press(label="Revisar")
        waitText("Crear carpeta «Recetas»")
        confirmFolder()
        press(label="Ver activos")
        waitText("Carpeta: Recetas")
        val afterCreate=aux(root)
        val folder=afterCreate.folders.entries.single().key
        assertEquals("Recetas",afterCreate.folders[folder]);assertEquals(2L,afterCreate.receipts)

        press(label="Renombrar carpeta")
        enterName("Ideas")
        press(label="Revisar")
        waitText("Renombrar «Recetas» a «Ideas»")
        confirmFolder()
        press(label="Ver activos")
        waitText("Carpeta: Ideas")
        assertEquals("Ideas",aux(root).folders[folder]);assertEquals(3L,aux(root).receipts)
        press(label="Mover a «Ideas»")
        confirmFolder()
        press(label="Ver activos")
        waitText("Carpeta: Ideas")
        assertEquals(folder,aux(root).items.single().folder);assertEquals(4L,aux(root).receipts)

        press(label="Marcar favorito")
        confirmFolder()
        press(label="Ver activos")
        waitText("Referencias activas")
        assertEquals(1,aux(root).items.single().favorite);assertEquals(5L,aux(root).receipts)
        press(label="Quitar referencia")
        confirmFolder()
        press(label="Ver activos")
        waitText("Vacío")
        assertEquals("REMOVED",aux(root).items.single().lifecycle);assertEquals(6L,aux(root).receipts)
        press(label="Ver quitados")
        waitText("Referencias quitadas")
        press(label="Restaurar")
        confirmFolder()
        press(label="Ver activos")
        waitText("Referencias activas")
        assertEquals("ACTIVE",aux(root).items.single().lifecycle);assertEquals(7L,aux(root).receipts)
        press(label="Mover a raíz")
        confirmFolder()
        press(label="Ver activos")
        waitText("Referencias activas")
        assertNull(aux(root).items.single().folder);assertEquals(8L,aux(root).receipts)
        press(label="Eliminar carpeta vacía")
        confirmFolder()
        press(label="Ver activos")
        waitText("Referencias activas")
        val end=aux(root)
        assertEquals(emptyMap<String,String>(),end.folders)
        assertEquals(9L,end.receipts)
        assertEquals(listOf(Saved(a.chat.value,a.msg.value,null,1,"ACTIVE")),end.items)
        press(label="Abrir fuente")
        openChat()
        assertEquals(a.chat,selected())
        expect(hasText(a.text));assertEquals(0,count(hasText(b.text)))
        assertEquals(end,aux(root));assertEquals(reality,realityHash(root))
        capture("d01-exact-source")
    }

    @Test fun d02RevocationAndDurableLocalBookmarkAt200() {
        val root=environment()
        openChat()
        val a=send("Guardados M4D revocación")
        val initial=aux(root)
        val realityBefore=realityHash(root)
        openMessageTools(a)
        click(hasText("Favorito") and hasClickAction())
        expect(hasText("Guardar como favorito"))
        assertEquals(initial,aux(root))
        capture("d02-review")
        // Real lifecycle transition invalidates the old Session and its prepared grant.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        openChat()
        if(selected()!=a.chat) selectExisting(a)
        assertEquals(initial,aux(root))
        assertEquals(0,count(hasTestTag("m4d-bookmark-confirm-"+a.msg.value)))
        openMessageTools(a)
        click(hasText("Favorito") and hasClickAction())
        expect(hasText("Guardar como favorito"))
        click(hasTestTag("m4d-bookmark-confirm-"+a.msg.value))
        expect(hasText("Guardados actualizado"))
        val stored=aux(root)
        assertEquals(listOf(Saved(a.chat.value,a.msg.value,null,1,"ACTIVE")),stored.items)
        assertEquals(initial.receipts+1,stored.receipts)
        assertEquals(realityBefore,realityHash(root))
        rule.activityRule.scenario.recreate()
        openChat()
        catalog()
        assertNoReadYet()
        assertEquals(stored,aux(root))
        press(tag="m4d-query")
        waitText("Referencias activas")
        capture("d02-reopened")
        // Leaving the catalog clears the actual native reader; returning needs a new gesture.
        click(hasTestTag("d14-nav-CHAT") and hasClickAction())
        openChat()
        assertFalse(shown("m4d-bookmarks"))
        catalog();assertNoReadYet()
        press(tag="m4d-query")
        waitText("Referencias activas")
        press(label="Abrir fuente")
        openChat()
        assertEquals(a.chat,selected());expect(hasText(a.text))
        assertEquals(stored,aux(root))
        capture("d02-exact-source")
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

    private fun file(root:Path,name:String):Path {
        val base=root.resolve(FaroV5ProductFirstDevActivity.PRIVATE_ROOT).toRealPath()
        val f=FaroV5V2CoreDevAuthority.Session::class.java.getDeclaredField("graph").apply { isAccessible=true }
        val graph=f.get(session()) as ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
        val path=graph.generationDirectory.resolve(name).toRealPath()
        assertTrue(path.startsWith(base) && Files.isRegularFile(path))
        return path
    }

    /** Observe actual SQLite, never invoke mutation or seed a bookmark. */
    private fun aux(root:Path):Aux {
        android.database.sqlite.SQLiteDatabase.openDatabase(file(root,"auxiliary.db").toString(),null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
            val list=mutableListOf<Saved>()
            db.rawQuery("SELECT conversation_id,message_id,folder_id,favorite,lifecycle FROM bookmark_item ORDER BY bookmark_id",null).use { c ->
                while(c.moveToNext()) list.add(Saved(c.getString(0),c.getString(1),if(c.isNull(2)) null else c.getString(2),c.getInt(3),c.getString(4)))
            }
            val folders=mutableMapOf<String,String>()
            db.rawQuery("SELECT folder_id,name FROM bookmark_folder",null).use { c ->
                while(c.moveToNext()) folders[c.getString(0)]=c.getString(1)
            }
            val receipts=db.rawQuery("SELECT count(*) FROM bookmark_receipt",null).use { c -> assertTrue(c.moveToFirst());c.getLong(0) }
            return Aux(list,folders,receipts)
        }
    }
    private fun realityHash(root:Path)=MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file(root,"reality.db"))).toList()
    private fun session():FaroV5V2CoreDevAuthority.Session {
        var s:FaroV5V2CoreDevAuthority.Session?=null
        rule.activityRule.scenario.onActivity {
            val f=FaroV5ProductFirstDevActivity::class.java.getDeclaredField("session").apply { isAccessible=true }
            s=f.get(it) as? FaroV5V2CoreDevAuthority.Session
        }
        return checkNotNull(s)
    }
    private fun selected():ConversationId {
        val s=session()
        return checkNotNull(runBlocking(Dispatchers.IO) { s.workspaceReadPort.readSnapshot().activeConversationId })
    }
    private fun send(text:String):Source {
        val chat=selected()
        rule.onNode(editor).performTextInput(text)
        click(hasText("Enviar") and hasClickAction() and isEnabled())
        rule.activityRule.scenario.onActivity {
            it.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(it.window.decorView.windowToken,0)
        }
        rule.waitUntil(45_000) {
            var hidden=false
            rule.activityRule.scenario.onActivity { hidden=it.hasWindowFocus() && it.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==false }
            hidden && count(hasText(text))>0
        }
        val s=session()
        val msg=runBlocking(Dispatchers.IO) { checkNotNull(s.timelineReadPort.readTimeline(chat)).messages.single { it.text==text } }
        assertEquals(chat,selected())
        return Source(chat,msg.id,text)
    }
    private fun selectExisting(a:Source) {
        val s=session()
        val rows=runBlocking(Dispatchers.IO) { ConversationWorkspaceProjector.project(s.workspaceReadPort.readSnapshot()).recent.filterNot { it.hasPendingReview } }
        val original=rows.single { it.id==a.chat }
        val same=rows.filter{it.title==original.title}
        click(menu)
        val match=hasText(original.title) and hasClickAction() and !create and hasAnyAncestor(hasTestTag("ux01-drawer"))
        rule.waitUntil(45_000){count(match)==same.size}
        rule.onAllNodes(match)[same.indexOf(original)].performScrollTo().performClick()
        openChat();assertEquals(a.chat,selected())
    }
    private fun openMessageTools(a:Source) {
        assertEquals(a.chat,selected())
        click(hasTestTag("m4d-bookmark-menu-"+a.msg.value))
    }
    private fun save(a:Source) {
        openMessageTools(a)
        click(hasText("Guardar / Quitar") and hasClickAction())
        expect(hasText("Guardar mensaje"))
        click(hasTestTag("m4d-bookmark-confirm-"+a.msg.value))
        expect(hasText("Guardados actualizado"))
    }
    private fun newChat() {
        val old=selected()
        click(menu);click(create)
        rule.waitUntil(45_000){count(create)==0 || runCatching {rule.onNode(create).assertIsNotDisplayed();true}.getOrDefault(false)}
        rule.waitUntil(45_000){runCatching{selected()!=old}.getOrDefault(false)}
        openChat()
    }
    private fun catalog() {
        click(hasTestTag("d14-nav-MORE") and hasClickAction())
        expect(hasTestTag("ux01-drawer"))
        val entry=hasText("Guardados") and hasClickAction() and hasAnyAncestor(hasTestTag("ux01-drawer"))
        if(count(entry)==0) click(hasText("Herramientas") and hasClickAction() and hasAnyAncestor(hasTestTag("ux01-drawer")))
        click(entry)
        waitView { findViewWithTag<View>("m4d-bookmarks")?.isShown==true }
    }
    private fun assertNoReadYet() {
        waitText("No se consultaron Guardados.")
        assertFalse(nativeExists("Ver activos"))
    }
    private fun confirmFolder() {
        press(label="Confirmar")
        waitText("Guardados actualizado")
    }
    private fun enterName(label:String) {
        waitView { findViewWithTag<EditText>("m4d-folder-name")?.isShown==true }
        rule.activityRule.scenario.onActivity {
            val field=checkNotNull(it.window.decorView.findViewWithTag<EditText>("m4d-folder-name"))
            assertTrue(field.isShown);field.setText(label)
        }
    }
    private fun openChat() {
        rule.waitUntil(60_000){count(editor)==1 || count(start)==1}
        if(count(start)==1)click(start)
        expect(editor);waitView{hasWindowFocus()}
    }
    private fun count(m:SemanticsMatcher)=runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size}.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(45_000){count(m)==1}
    private fun click(m:SemanticsMatcher) {
        expect(m);val n=rule.onNode(m);runCatching{n.performScrollTo()};n.assertIsDisplayed().performClick();rule.waitForIdle()
    }
    private fun View.matchButton(tag:String?,label:String?):Button? {
        if(tag!=null)return findViewWithTag<Button>(tag)?.takeIf { it.isShown }
        val all=ArrayList<View>();findViewsWithText(all,requireNotNull(label),View.FIND_VIEWS_WITH_TEXT)
        return all.filterIsInstance<Button>().singleOrNull { it.text.toString()==label && it.isShown }
    }
    private fun press(tag:String?=null,label:String?=null) {
        waitView { hasWindowFocus() && matchButton(tag,label)?.isEnabled==true }
        rule.activityRule.scenario.onActivity {
            val v=checkNotNull(it.window.decorView.matchButton(tag,label));v.requestRectangleOnScreen(Rect(0,0,v.width,v.height),true)
        }
        waitView { hasWindowFocus() && matchButton(tag,label)?.getGlobalVisibleRect(Rect())==true }
        rule.activityRule.scenario.onActivity {
            val v=checkNotNull(it.window.decorView.matchButton(tag,label))
            assertTrue(it.hasWindowFocus() && v.isShown && v.isEnabled && v.performClick())
        }
    }
    private fun View.hasText(label:String):Boolean {
        val all=ArrayList<View>();findViewsWithText(all,label,View.FIND_VIEWS_WITH_TEXT)
        return all.filterIsInstance<TextView>().any { it.isShown && it.text.toString()==label }
    }
    private fun nativeExists(label:String):Boolean {
        var found=false;rule.activityRule.scenario.onActivity{found=it.window.decorView.hasText(label)};return found
    }
    private fun shown(tag:String):Boolean {
        var found=false;rule.activityRule.scenario.onActivity{found=it.window.decorView.findViewWithTag<View>(tag)?.isShown==true};return found
    }
    private fun waitText(label:String)=waitView { hasText(label) }
    private fun waitView(cond:View.()->Boolean) {
        val end=SystemClock.elapsedRealtime()+55_000
        while(SystemClock.elapsedRealtime()<end) {
            var ok=false;rule.activityRule.scenario.onActivity{ok=it.window.decorView.cond()}
            if(ok)return
            SystemClock.sleep(100)
        }
        throw AssertionError("Expected actual visible Guardados state not reached")
    }
    private fun capture(name:String) {
        rule.waitForIdle()
        val latch=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle { val c=android.view.Choreographer.getInstance();c.postFrameCallback { c.postFrameCallback { latch.countDown() } } }
        assertTrue(latch.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {File(instrumentation.targetContext.filesDir,"chat-d13-m4d").apply{mkdirs()}.resolve("$name.png").outputStream().use{
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}}
        finally {bitmap.recycle()}
    }
}
