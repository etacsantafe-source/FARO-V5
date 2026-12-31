package ar.com.faro.v5.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Supplier
import java.util.function.Predicate
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Diagnostic only: installed public Alpha80, clean root, synthetic local model, no network. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaG3ACleanSaveApi35Test {
    @get:Rule val rule=createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val ctx get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun firstCompletedTemporaryReplySaveAndReopen() {
        assertEquals(80L,AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
        assertFalse("Initial root must be absent",FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        val worker=Executors.newSingleThreadExecutor()
        val calls=AtomicInteger()
        val input="Hola FARO"
        val answer="FARO OK"
        val gateway=ModelGateway { req,cancel ->
            assertFalse(cancel.isCancelled())
            assertEquals(input,String(req.input.copyBytes(),Charsets.UTF_8))
            calls.incrementAndGet()
            ReasoningResult.Success(ModelBindingId("groq-primary"),CanonicalPayload.fromEncoded("text/plain",answer.toByteArray()))
        }
        lateinit var c:FaroV5PrivateAlphaChatController
        lateinit var f:FaroV5PrivateAlphaFinanceController
        fun main(action:()->Unit)=rule.activityRule.scenario.onActivity { action() }
        fun mark(stage:String) { android.util.Log.i("FARO_G3_DIAG",stage) }
        fun setup() {
            rule.waitUntil(90_000) {
                var focused=false
                rule.activityRule.scenario.onActivity { focused=it.hasWindowFocus() }
                focused
            }
            rule.activityRule.scenario.onActivity { a ->
                f=FaroV5PrivateAlphaFinanceController(a,{a.hasWindowFocus()},worker)
                c=FaroV5PrivateAlphaChatController(a,{a.hasWindowFocus()},worker,f) {
                    FaroV5TrustedAssistantComponents(gateway,Supplier { FaroV5TrustedModelGatewayFactory.DEFAULT_PROFILE.profileId },
                        Predicate { message -> message.role==ConversationMessageRole.USER })
                }
                c.refreshAvailable()
            }
            rule.waitUntil(90_000){c.state.value.sendAvailable}
        }
        fun waitTerminal(stage:String) {
            val started=android.os.SystemClock.elapsedRealtime()
            rule.waitUntil(600_000){!c.state.value.busy}
            mark(stage+"_TERMINAL elapsedMs="+(android.os.SystemClock.elapsedRealtime()-started)+" status="+c.state.value.status)
        }
        try {
            setup()
            mark("FIRST_SEND_BEGIN")
            main { c.edit(input); c.send() }
            waitTerminal("FIRST_SEND")
            assertTrue(c.state.value.status,c.state.value.status.contains("Respuesta recibida"))
            val temporary=checkNotNull(c.state.value.timeline)
            assertEquals(listOf(input,answer),temporary.messages.map{it.text})
            assertEquals(ConversationMessageState.COMPLETED,temporary.messages.last().state)
            assertEquals(1,calls.get())
            assertFalse("Temporary chat cannot enroll Finance",FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
            mark("FIRST_SAVE_BEGIN")
            main { c.save() }
            waitTerminal("FIRST_SAVE")
            assertTrue(c.state.value.status,c.state.value.status.contains("guardada localmente"))
            val id=checkNotNull(c.state.value.selected)
            assertEquals(temporary.messages,c.state.value.timeline!!.messages)
            assertTrue(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
            assertEquals(1,calls.get())
            mark("FIRST_SAVE_PASS")
            main { c.close();f.close() }
            // New activity and controller, not just rendering the old memory.
            rule.activityRule.scenario.recreate()
            setup()
            mark("REOPEN_BEGIN")
            main { c.open(id) }
            waitTerminal("REOPEN")
            assertTrue(c.state.value.status,c.state.value.status.contains("Conversación abierta"))
            assertEquals(id,c.state.value.selected)
            assertEquals(temporary.messages,c.state.value.timeline!!.messages)
            assertEquals(1,calls.get())
            val p=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
            BetaGenesisAlphaFinanceRead.open(p,FaroV5PrivateAlphaFinanceRoot.materialGate).use { owner ->
                owner.foregroundEntered();owner.confirm()
                val ledger=(owner.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
                assertTrue(ledger.accounts.isEmpty())
                assertTrue(ledger.entries.isEmpty())
            }
            mark("G3A_CLEAN_FIRST_SAVE_REOPEN_PASS")
        } finally {
            runCatching { main { c.close();f.close() } }
            worker.shutdownNow()
        }
    }
}
