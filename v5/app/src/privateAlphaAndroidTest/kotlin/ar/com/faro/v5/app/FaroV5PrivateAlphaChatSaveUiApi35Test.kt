package ar.com.faro.v5.app

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.function.Predicate
import java.util.function.Supplier
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Actual Activity, Compose buttons, production worker and owner. The sole synthetic
 * seam lives in signed instrumentation; no shipped injection switch or live network. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaChatSaveUiApi35Test {
    @get:Rule val rule=createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get()=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instr.targetContext
    private val gate get()=FaroV5PrivateAlphaFinanceRoot.materialGate
    private val calls=AtomicInteger()
    private val expected=AtomicReference("")
    private val answer="Respuesta local sintética"
    private val fixture get()=ctx.filesDir.resolve("alpha81-donor-proof")
    private lateinit var controller:FaroV5PrivateAlphaChatController
    private fun log(s:String)=android.util.Log.i("FARO_G81",s)
    private fun shell(s:String)=ParcelFileDescriptor.AutoCloseInputStream(
        instr.uiAutomation.executeShellCommand(s)).bufferedReader().use { it.readText() }
    private fun version(v:Long)=assertEquals(v,AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
    private fun focused():Boolean {
        var result=false
        rule.activityRule.scenario.onActivity {
            result=it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        return result
    }
    private fun foreground()=rule.waitUntil(90_000){focused()}
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(90_000){runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size==1}.getOrDefault(false)}
    private fun click(tag:String) {
        val match=hasTestTag(tag)
        expect(match)
        if(tag.startsWith("alpha-g2-")) {
            rule.activityRule.scenario.onActivity { it.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
            rule.waitUntil(90_000) {
                var ok=false
                rule.activityRule.scenario.onActivity { a -> ok=a.hasWindowFocus() &&
                    a.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false }
                ok
            }
        }
        foreground()
        val node=rule.onNode(match)
        if(!node.isDisplayed()) node.performScrollTo()
        node.assertIsDisplayed().assertIsEnabled().performTouchInput{click(center)}
        rule.waitForIdle()
    }
    private fun chat() {
        expect(hasTestTag("alpha-g1-draft"))
        if(rule.onAllNodes(hasTestTag("alpha-g2-chat")).fetchSemanticsNodes().isEmpty())
            click("alpha-g1-expand")
        expect(hasTestTag("alpha-g2-chat"))
    }
    private fun bindSynthetic() {
        foreground();chat()
        // The existing constructor seam is unused in the Play/Alpha runtime.
        // Instrumentation binds it on the actual Activity instance, not a parallel controller.
        val gateway=ModelGateway { request,cancel ->
            assertFalse(cancel.isCancelled())
            assertEquals(expected.get(),String(request.input.copyBytes(),Charsets.UTF_8))
            calls.incrementAndGet()
            ReasoningResult.Success(ModelBindingId("groq-primary"),CanonicalPayload.fromEncoded("text/plain",answer.toByteArray()))
        }
        val factory:()->FaroV5TrustedAssistantComponents? = {
            FaroV5TrustedAssistantComponents(gateway,Supplier { FaroV5TrustedModelGatewayFactory.DEFAULT_PROFILE.profileId },
                Predicate { it.role==ConversationMessageRole.USER })
        }
        rule.activityRule.scenario.onActivity { activity ->
            val c=FaroV5PrivateAlphaActivity::class.java.getDeclaredField("chatController").apply{isAccessible=true}
            controller=checkNotNull(c.get(activity)) as FaroV5PrivateAlphaChatController
            val f=FaroV5PrivateAlphaChatController::class.java.getDeclaredField("testComponents").apply{isAccessible=true}
            assertNull("Seam must not be populated by production",f.get(controller))
            f.set(controller,factory)
            assertSame(factory,f.get(controller))
            controller.refreshAvailable()
        }
        rule.waitUntil(90_000){controller.state.value.sendAvailable}
        log("ACTUAL_ACTIVITY_SYNTHETIC_SEAM_VERIFIED")
    }
    private fun type(value:String) {
        val node=rule.onNodeWithTag("alpha-g1-draft")
        foreground()
        node.assertIsEnabled().performClick()
        node.performTextReplacement(value)
        rule.waitUntil(90_000){controller.state.value.text==value}
    }
    private fun waitTerminal(part:String,limit:Long=600_000L) {
        rule.waitUntil(limit){!controller.state.value.busy}
        assertTrue(controller.state.value.status,controller.state.value.status.contains(part))
        expect(hasTestTag("alpha-g2-status") and hasText(part,substring=true))
    }
    private fun send(input:String):ConversationTimelineSnapshot {
        expected.set(input)
        val before=calls.get()
        type(input)
        // Hide IME explicitly, preserving foreground and the actual send button.
        rule.activityRule.scenario.onActivity{it.window.insetsController?.hide(android.view.WindowInsets.Type.ime())}
        rule.waitUntil(90_000) {
            var ok=false
            rule.activityRule.scenario.onActivity { a -> ok=a.hasWindowFocus() &&
                a.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false }
            ok
        }
        foreground()
        rule.waitUntil(90_000){controller.state.value.sendAvailable}
        click("alpha-g1-send")
        waitTerminal("Respuesta recibida")
        assertEquals(before+1,calls.get())
        val timeline=checkNotNull(controller.state.value.timeline)
        assertEquals(listOf(input,answer),timeline.messages.map{it.text})
        assertEquals(ConversationMessageState.COMPLETED,timeline.messages.last().state)
        return timeline
    }
    private fun save():Long {
        val start=SystemClock.elapsedRealtime()
        click("alpha-g2-save")
        waitTerminal("Conversación guardada localmente")
        return SystemClock.elapsedRealtime()-start
    }
    private fun ledger():FinanceSnapshot {
        val platform=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(platform,gate).use {
            it.foregroundEntered();it.confirm()
            (it.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
    }
    private fun digest(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun durableDigest():String {
        val identity=FaroV5PrivateAlphaFinanceRoot.inspect(ctx).identitySha256
        return digest(identity+"|"+ledger().toString()+"|"+controller.state.value.timeline.toString()+"|"+controller.state.value.text)
    }
    private fun refresh() {
        click("alpha-g2-refresh")
        waitTerminal("Chats guardados actualizados")
    }
    private fun reopen(id:String) {
        click("alpha-g2-new")
        click("alpha-g2-open-"+id)
        waitTerminal("Conversación abierta")
        assertEquals(id,controller.state.value.selected)
    }
    private fun seedDonorLedger() {
        foreground()
        val state=AtomicReference(AlphaFinanceUiState())
        lateinit var finance:FaroV5PrivateAlphaFinanceController
        rule.activityRule.scenario.onActivity { a ->
            finance=FaroV5PrivateAlphaFinanceController(a,{a.hasWindowFocus()})
            finance.bind({true}){state.set(it)}
            finance.consult()
        }
        try {
            rule.waitUntil(300_000){!state.get().busy && state.get().snapshot!=null}
            assertTrue(state.get().snapshot!!.accounts.isEmpty())
            rule.activityRule.scenario.onActivity {
                finance.prepare(AlphaFinanceDraft.Account("Cuenta sintética Alfa81",FinanceAccountNature.BANK,123400L))
            }
            rule.waitUntil(300_000){!state.get().busy}
            assertEquals(ConversationPlanReviewState.PENDING,state.get().preview?.state)
            rule.activityRule.scenario.onActivity { finance.confirm() }
            rule.waitUntil(300_000){!state.get().busy}
            assertEquals("Cuenta sintética Alfa81",state.get().snapshot!!.accounts.single().displayName.value)
        } finally { rule.activityRule.scenario.onActivity { finance.close() } }
    }
    @Test fun donor80SavedBeforeUpdate() {
        version(80)
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        seedDonorLedger()
        bindSynthetic()
        val original=send("Donante Alfa80")
        save()
        val id=checkNotNull(controller.state.value.selected)
        assertEquals(original.messages,controller.state.value.timeline!!.messages)
        type("Borrador conservado Alfa80")
        save()
        assertEquals(1,calls.get())
        val existing=ledger()
        assertEquals("Cuenta sintética Alfa81",existing.accounts.single().displayName.value)
        assertTrue(existing.entries.isEmpty())
        val proof=durableDigest()
        fixture.writeText(id+"\n"+proof+"\n")
        log("ALPHA80_DONOR_CHAT_LEDGER_SHA256="+proof)
    }
    @Test fun populated81AfterSignedUpdate() {
        version(81)
        val lines=fixture.readLines()
        assertEquals(2,lines.size)
        bindSynthetic()
        refresh()
        click("alpha-g2-open-"+lines[0])
        waitTerminal("Conversación abierta")
        assertEquals("Borrador conservado Alfa80",controller.state.value.text)
        assertEquals(listOf("Donante Alfa80",answer),controller.state.value.timeline!!.messages.map{it.text})
        val proof=durableDigest()
        assertEquals(lines[1],proof)
        assertEquals(0,calls.get())
        log("ALPHA81_DONOR_CHAT_LEDGER_SHA256="+proof)
    }
    @Test fun clean81SaveReopenAndInterrupt() {
        version(81)
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        bindSynthetic()
        val original=send("Primer chat Alfa81")
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        val elapsed=save()
        log("ALPHA81_FIRST_SAVE_MS="+elapsed)
        assertTrue("Expected >=25% latency reduction; observed "+elapsed,elapsed<=184_000L)
        val id=checkNotNull(controller.state.value.selected)
        assertEquals(original.messages,controller.state.value.timeline!!.messages)
        // Genuine cold UI/controller recreation; no provider call on reopen.
        rule.activityRule.scenario.recreate()
        bindSynthetic()
        refresh()
        click("alpha-g2-open-"+id)
        waitTerminal("Conversación abierta")
        assertEquals(original.messages,controller.state.value.timeline!!.messages)
        assertEquals(1,calls.get())
        val before=ledger()
        assertTrue(before.accounts.isEmpty() && before.entries.isEmpty())
        log("ALPHA81_CLEAN_FIRST_SAVE_REOPEN_PASS")
        click("alpha-g2-new")
        val interrupted=send("Segundo chat interrumpido")
        click("alpha-g2-save")
        assertTrue("Need actual in-flight save",controller.state.value.busy)
        // Controlled real window focus loss, before the first expensive read finishes.
        shell("cmd statusbar expand-notifications")
        try {
            rule.waitUntil(30_000){!focused()}
        } finally { shell("cmd statusbar collapse") }
        foreground()
        rule.waitUntil(600_000){!controller.state.value.busy}
        assertTrue(controller.state.value.status,controller.state.value.status.contains("CHAT-SAVE-INT"))
        log("ALPHA81_CONTROLLED_FOCUS_LOSS_PASS")
        // Explicit recovery/verification, never an automatic resend.
        refresh()
        assertEquals(interrupted.messages,controller.state.value.timeline!!.messages)
        assertEquals(2,calls.get())
        save()
        val second=checkNotNull(controller.state.value.selected)
        assertNotEquals(id,second)
        assertEquals(interrupted.messages,controller.state.value.timeline!!.messages)
        assertEquals(2,controller.state.value.saved.size)
        reopen(second)
        assertEquals(interrupted.messages,controller.state.value.timeline!!.messages)
        assertEquals(2,calls.get())
        assertEquals(before,ledger())
        log("ALPHA81_INTERRUPT_RECONCILE_NO_DUPLICATE_PASS")
    }
}
