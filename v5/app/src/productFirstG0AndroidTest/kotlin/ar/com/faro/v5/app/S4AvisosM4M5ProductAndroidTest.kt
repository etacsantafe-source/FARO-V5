package ar.com.faro.v5.app

import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.delivery.api.*
import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.surface.*
import java.io.File
import java.nio.file.Path
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic fixture in the existing, verified empty private emulator installation.
 * All positive reads use the ordinary ProductFirst launcher and real Auxiliary. */
@RunWith(AndroidJUnit4::class)
class S4AvisosM4M5ProductAndroidTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private val root get() = ctx.noBackupFilesDir.toPath().toRealPath().resolve(FaroV5ProductFirstDevActivity.PRIVATE_ROOT)
    private val evidence get() = File(ctx.filesDir,"avisos-m4-m5").apply { mkdirs() }
    private val attention = "Aviso sintético de atención"
    private val normal = "Aviso sintético informativo"
    private val secret = "Contenido sintético privado no visible"
    private fun notice(id:String,summary:String,materiality:NoticeMateriality=NoticeMateriality.NOTICE,
        sensitivity:NoticeSensitivity=NoticeSensitivity.NORMAL,relevance:NoticeRelevance=NoticeRelevance.OPEN,
        status:NoticeAttention=NoticeAttention.UNSEEN) = NoticeSnapshot(
        NoticeId.of(id),NoticeKey.of("key-$id"),SourceRef.of("source-$id"),
        OccurrenceRef.of("occ-$id"),materiality,sensitivity,NoticeSummary.of(summary),
        DestinationRef.of("avisos"),relevance,status,1L,
        if(relevance==NoticeRelevance.RESOLVED) NoticeResolutionReason.SOURCE_RESOLVED else null,
    )
    private fun rows(large:Boolean) = (listOf(
        notice("attention",attention,NoticeMateriality.NEEDS_ATTENTION),
        notice("normal",normal),
        notice("private",secret,sensitivity=NoticeSensitivity.SENSITIVE),
        notice("resolved","Aviso resuelto oculto",relevance=NoticeRelevance.RESOLVED),
        notice("dismissed","Aviso descartado oculto",status=NoticeAttention.DISMISSED),
    ) + if(large) (0..99).map { notice("z-${it.toString().padStart(3,'0')}","Aviso sintético adicional $it") } else emptyList())
        .sortedBy { it.noticeKey.value }

    private fun canonicalFile(): Path {
        assertEquals("ar.com.faro.alpha.productfirstdev",ctx.packageName)
        assertEquals(35,android.os.Build.VERSION.SDK_INT)
        assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission("android.permission.INTERNET"))
        assertTrue(android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.HARDWARE.contains("ranchu"))
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        return FaroV5V2CoreDevAuthority(root).open().use { session ->
            val graph = session.javaClass.getDeclaredField("graph").apply { isAccessible = true }
                .get(session) as FaroV5GenerationStoreGraph
            assertNull(session.openProductAvisosAfterTrustedForegroundRequest(ctx.applicationContext as android.app.Application) { false })
            graph.generationDirectory.resolve("auxiliary.db")
        }
    }

    private fun seed(large:Boolean): Path {
        val file=canonicalFile()
        AuxiliaryDeliveryStore(file.toString()).use { store ->
            val blank=store.backup.snapshot()
            assertTrue(blank.notices.isEmpty())
            assertEquals(0L,store.maintenance.inspect().deliveryIntentCount)
            val fixture=blank.copy(notices=rows(large))
            assertEquals(fixture,store.backup.restoreOrVerify(fixture))
            assertEquals(fixture,store.backup.snapshot())
        }
        return file
    }

    private fun verifyOwner(file:Path, expected:List<NoticeSnapshot>) {
        assertEquals(file,canonicalFile())
        AuxiliaryDeliveryStore(file.toString()).use { store ->
            assertEquals(expected,store.readNotices())
            assertEquals(0L,store.maintenance.inspect().deliveryIntentCount)
        }
    }

    @Test fun t01ExplicitEmptyAndNoInheritedGrant() {
        val file=canonicalFile()
        verifyOwner(file,emptyList())
        themes { scenario, theme ->
            openAvisos()
            idle()
            capture("t01-unavailable-$theme")
            click("avisos-consult")
            expect(hasText("No hay avisos abiertos en la fuente autorizada."))
            tagged("avisos-count-attention").assertTextEquals("0")
            tagged("avisos-count-info").assertTextEquals("0")
            capture("t01-empty-$theme")
            click("d14-nav-CHAT");expect(title("FARO"))
            openAvisos();idle()
            assertEquals(0,count(hasTestTag("avisos-empty")))
            scenario.recreate();foreground(scenario);openAvisos();idle()
        }
        verifyOwner(file,emptyList())
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun t02CanonicalPriorityPartialAndContrast() {
        val file=seed(true)
        val before=AuxiliaryDeliveryStore(file.toString()).use{it.backup.snapshot()}
        themes { _,theme ->
            openAvisos();idle();click("avisos-consult")
            expect(hasTestTag("avisos-summary"))
            tagged("avisos-coverage").performScrollTo().assertTextEquals("Cobertura parcial: pueden existir más avisos.")
            tagged("avisos-count-attention").assertTextEquals("1")
            tagged("avisos-count-info").assertTextEquals("99")
            assertNoLeak()
            // Verify actual text ink (not just the priority dot), and contrast
            // against the range of canonical page/card backgrounds.
            verifyInk(rule.onNodeWithText("Tu bandeja de avisos"),theme,false)
            verifyInk(tagged("avisos-count-attention"),theme,true)
            click("avisos-tab-1")
            tagged("avisos-row-attention").performScrollTo().assertIsDisplayed()
            verifyInk(rule.onNodeWithText(attention),theme,true)
            val priority=rule.onNodeWithTag("avisos-priority-attention",useUnmergedTree=true)
            priority.performScrollTo().assertIsDisplayed()
            assertTrue(colorPixels(priority.captureToImage().asAndroidBitmap(),FaroV5ProductPalette.attention.resolve(theme=="dark"))>=32)
            capture("t02-list-$theme")
            click("avisos-summary-toggle")
            tagged("avisos-local-summary").performScrollTo().assertIsDisplayed()
            expect(hasText("Resumen solicitado: 1 requieren atención y 99 informativos",substring=true))
            capture("t02-partial-$theme")
            click("avisos-summary-toggle")
            click("avisos-tab-2")
            tagged("avisos-row-private").performScrollTo().assertIsDisplayed()
            expect(hasText("Aviso privado"))
            assertEquals(0,count(hasTestTag("avisos-row-attention")))
            assertEquals(0,count(hasTestTag("avisos-row-z-099")))
            assertNoLeak()
        }
        verifyOwner(file,rows(true))
        AuxiliaryDeliveryStore(file.toString()).use { assertEquals(before,it.backup.snapshot()) }
    }

    @Test fun t03FocusPauseAndDestinationRevocation() {
        val file=seed(false)
        val before=AuxiliaryDeliveryStore(file.toString()).use{it.backup.snapshot()}
        themes { scenario,theme ->
            openAvisos();idle();click("avisos-consult");expect(hasText(attention))
            click("avisos-summary-toggle");expect(hasTestTag("avisos-local-summary"))
            // Real native dialog takes foreground focus from the host.
            var dialog:AlertDialog?=null
            scenario.onActivity { dialog=AlertDialog.Builder(it).setMessage("Prueba de foco DEV").setPositiveButton("Cerrar",null).create().also{d->d.show()} }
            rule.waitUntil(20_000) {
                var lost=false
                scenario.onActivity { lost = !it.hasWindowFocus() }
                lost
            }
            scenario.onActivity { dialog?.dismiss() }
            foreground(scenario);idle()
            capture("t03-revoked-$theme")
            click("avisos-consult");expect(hasText(attention))
            click("d14-nav-CHAT");expect(title("FARO"));openAvisos();idle()
            // Rapid leave during an explicit query: a late completion may not
            // resurrect data or a summary when the destination is opened again.
            tagged("avisos-consult").performScrollTo().performClick()
            click("d14-nav-CHAT");openAvisos();idle()
            click("avisos-consult");expect(hasText(attention))
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            foreground(scenario);openAvisos();idle()
            click("avisos-consult");expect(hasText(attention))
            capture("t03-readmitted-$theme")
        }
        verifyOwner(file,rows(false))
        AuxiliaryDeliveryStore(file.toString()).use{ assertEquals(before,it.backup.snapshot()) }
        // m04 is a fresh instrumentation after force-stop, retaining exactly
        // this installation. A marker is evidence only, never a grant.
        evidence.resolve("restart-identity.txt").writeText(file.toString()+"\n"+android.os.Process.myPid()+"\n")
    }

    @Test fun t04NewProcessSameOwnerNoGrantReplay() {
        val marker=evidence.resolve("restart-identity.txt").readLines()
        assertEquals(2,marker.size)
        assertNotEquals(marker[1].toInt(),android.os.Process.myPid())
        val file=canonicalFile()
        assertEquals(marker[0],file.toString())
        verifyOwner(file,rows(false))
        val before=AuxiliaryDeliveryStore(file.toString()).use{it.backup.snapshot()}
        themes { _,theme ->
            openAvisos();idle()
            capture("t04-restart-$theme")
            click("avisos-consult");expect(hasText(attention));assertNoLeak()
            tagged("avisos-coverage").assertTextEquals("Cobertura completa de la fuente autorizada.")
            capture("t04-read-$theme")
            click("d14-nav-CHAT");expect(title("FARO"))
            assertEquals(0,count(hasText(attention)))
            openAvisos();idle()
        }
        verifyOwner(file,rows(false))
        AuxiliaryDeliveryStore(file.toString()).use{assertEquals(before,it.backup.snapshot())}
    }

    private fun title(value:String)=hasTestTag("ux01-title") and hasText(value)
    private fun count(m:SemanticsMatcher)=runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size}.getOrDefault(0)
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(55_000){count(m)>0}
    private fun tagged(tag:String):SemanticsNodeInteraction {expect(hasTestTag(tag));return rule.onNodeWithTag(tag)}
    private fun click(tag:String) {
        val node=tagged(tag);runCatching{node.performScrollTo()};node.performClick();rule.waitForIdle()
    }
    private fun openAvisos() {
        if(count(hasTestTag("avisos-m3"))>0) return
        click("d14-nav-INICIO");expect(title("Inicio"))
        val bell=hasContentDescription("Avisos") and hasClickAction()
        expect(bell);rule.onNode(bell).assertIsDisplayed().performTouchInput{click()}
        expect(hasTestTag("avisos-m3"))
    }
    private fun idle() {
        expect(hasText("No se consultaron avisos."))
        assertEquals(0,count(hasTestTag("avisos-summary")))
        assertEquals(0,count(hasTestTag("avisos-local-summary")))
        assertEquals(0,count(hasText(attention)))
        tagged("avisos-consult").performScrollTo().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        assertNoLeak()
    }
    private fun assertNoLeak() {
        for(text in listOf(secret,"Aviso resuelto oculto","Aviso descartado oculto","Revisar visto","Revisar descarte","Confirmar visto"))
            assertEquals(0,count(hasText(text)))
        assertEquals(0,count(hasTestTag("avisos-preview")))
    }
    private fun foreground(scenario:ActivityScenario<FaroV5ProductFirstDevActivity>) {
        rule.waitUntil(45_000) {
            var live=false
            scenario.onActivity{live=it.hasWindowFocus()&&it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
            live
        }
        expect(hasTestTag("d14-navigation"))
        rule.waitForIdle()
    }
    private fun themes(run:(ActivityScenario<FaroV5ProductFirstDevActivity>,String)->Unit) {
        try {
            for((mode,theme) in listOf("yes" to "dark","no" to "light")){
                shell("cmd uimode night $mode")
                ActivityScenario.launch(FaroV5ProductFirstDevActivity::class.java).use{ scenario ->
                    foreground(scenario)
                    val expected=if(mode=="yes") Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    scenario.onActivity{
                        assertEquals(expected,it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
                        assertEquals(requireNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat(),it.resources.configuration.fontScale,.01f)
                    }
                    run(scenario,theme)
                }
            }
        }catch(failure:Throwable){
            runCatching{capture("failure-before-cleanup")}
            runCatching{android.util.Log.e("FaroAvisosM4M5",rule.onRoot().printToString())}
            throw failure
        } finally{shell("cmd uimode night no")}
    }
    private fun colorPixels(image:Bitmap,target:Int):Int {
        var n=0
        for(y in 0 until image.height)for(x in 0 until image.width){
            val c=image.getPixel(x,y)
            if(kotlin.math.abs(Color.red(c)-Color.red(target))<=4 &&
                kotlin.math.abs(Color.green(c)-Color.green(target))<=4 &&
                kotlin.math.abs(Color.blue(c)-Color.blue(target))<=4)n++
        }
        return n
    }
    private fun contrast(a:Int,b:Int):Double {
        fun lum(c:Int):Double {
            fun linear(v:Int):Double { val f=v/255.0;return if(f<=.04045) f/12.92 else Math.pow((f+.055)/1.055,2.4) }
            return .2126*linear(Color.red(c))+.7152*linear(Color.green(c))+.0722*linear(Color.blue(c))
        }
        return (maxOf(lum(a),lum(b))+.05)/(minOf(lum(a),lum(b))+.05)
    }
    @OptIn(ExperimentalTestApi::class)
    private fun verifyInk(node:SemanticsNodeInteraction,theme:String,card:Boolean) {
        node.performScrollTo().assertIsDisplayed()
        val image=node.captureToImage().asAndroidBitmap()
        val dark=theme=="dark";val palette=FaroV5ProductPalette
        val ink=palette.ink.resolve(dark)
        assertTrue("Actual rendered text ink is missing",colorPixels(image,ink)>=20)
        val backgrounds=if(card)listOf(palette.card,palette.cardEnd,palette.elevatedEnd)else listOf(palette.composeBackground)
        for(bg in backgrounds) assertTrue("Text contrast",contrast(ink,bg.resolve(dark))>=4.5)
    }
    private fun capture(name:String) {
        rule.waitForIdle()
        val frames=java.util.concurrent.CountDownLatch(1)
        rule.runOnIdle{val c=android.view.Choreographer.getInstance();c.postFrameCallback{c.postFrameCallback{frames.countDown()}}}
        assertTrue(frames.await(5,java.util.concurrent.TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        val bmp=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try{evidence.resolve("$name.png").outputStream().use{assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,it))}}finally{bmp.recycle()}
    }
    private fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use{it.readText()}
}
