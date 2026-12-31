package ar.com.faro.v5.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.function.Supplier
import java.util.function.Predicate
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Native test on synthetic data. No live Groq key, provider call or external payment. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaG3AApi35Test {
    @get:Rule val rule=createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get()=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instr.targetContext
    private fun expect(m:SemanticsMatcher)=rule.waitUntil(90_000){runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size==1}.getOrDefault(false)}
    private fun ledger():FinanceSnapshot {
        val p=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaFinanceRead.open(p,FaroV5PrivateAlphaFinanceRoot.materialGate).use {
            it.foregroundEntered();it.confirm()
            (it.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
    }
    @Test fun g3PopulatedLocalReasoningAndFinance() {
        assertEquals(80L,AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
        val worker=Executors.newSingleThreadExecutor()
        val fixture=ledger()
        val count=AtomicInteger()
        val raw=AtomicReference("""{"type":"finance.query","kind":"summary"}""")
        val response=ModelGateway { req,cancel ->
            assertFalse(cancel.isCancelled())
            // Only the user's literal turn may be in the remote request, not prior ledger facts.
            val input=String(req.input.copyBytes(),Charsets.UTF_8)
            assertFalse(input.contains("Sueldo prueba F6"))
            count.incrementAndGet()
            ReasoningResult.Success(ModelBindingId("groq-primary"),CanonicalPayload.fromEncoded("text/plain",raw.get().toByteArray()))
        }
        lateinit var c:FaroV5PrivateAlphaChatController
        lateinit var f:FaroV5PrivateAlphaFinanceController
        rule.activityRule.scenario.onActivity { a ->
            f=FaroV5PrivateAlphaFinanceController(a,{a.hasWindowFocus()},worker)
            c=FaroV5PrivateAlphaChatController(a,{a.hasWindowFocus()},worker,f) {
                FaroV5TrustedAssistantComponents(response,Supplier { FaroV5TrustedModelGatewayFactory.DEFAULT_PROFILE.profileId },
                    Predicate { message -> message.role==ConversationMessageRole.USER })
            }
            c.refreshAvailable()
        }
        fun waitFor(predicate:()->Boolean) = rule.waitUntil(300_000){predicate()}
        fun main(action:()->Unit)=rule.activityRule.scenario.onActivity{action()}
        fun send(text:String) {
            val savedConversation=c.state.value.selected!=null
            val expectedCalls=count.get()+1
            val started=android.os.SystemClock.elapsedRealtime()
            main { c.edit(text); c.send() }
            // Slow API35 runs spent >300s in authenticated material reads.
            // Wait for terminal state, not the expected answer (fail promptly on rejection).
            rule.waitUntil(if(savedConversation) 600_000L else 300_000L) { !c.state.value.busy }
            val elapsed=android.os.SystemClock.elapsedRealtime()-started
            android.util.Log.i("FARO_G3","G3_SEND_TERMINAL saved="+savedConversation+" elapsedMs="+elapsed)
            assertTrue(c.state.value.status,c.state.value.status.contains("Respuesta recibida"))
            val last=checkNotNull(c.state.value.timeline?.messages?.lastOrNull())
            assertEquals(ConversationMessageRole.FARO,last.role)
            assertEquals(ConversationMessageState.COMPLETED,last.state)
            assertEquals(expectedCalls,count.get())
        }
        try {
            waitFor { c.state.value.sendAvailable }
            send("Cuánto tengo de saldo?")
            assertTrue(c.state.value.timeline!!.messages.last().text.contains("Saldo ARS: 1200.00"))
            assertEquals(fixture,ledger())
            main { c.save() };waitFor { !c.state.value.busy && c.state.value.selected!=null }
            assertEquals(2,c.state.value.timeline!!.messages.size);assertEquals(1,count.get())
            val first=c.state.value.selected!!
            main{c.newTemporary();c.open(first)}
            waitFor { !c.state.value.busy&&c.state.value.selected==first }
            assertTrue(c.state.value.timeline!!.messages.last().text.contains("1200.00"))
            send("Consultá de nuevo mi saldo")
            assertEquals(4,c.state.value.timeline!!.messages.size)
            assertEquals(2,count.get())
            assertEquals(fixture,ledger())
            // New temporary proposal uses existing Finance local ledger and Review/Apply.
            main{c.newTemporary()}
            raw.set("""{"type":"finance.propose","op":"income","account":"Banco prueba F6","amount":"100","date":"${LocalDate.now()}","concept":"Ingreso G3 sintético","category":"Hogar"}""")
            send("Registrá ingreso sintético de 100 en Banco prueba F6")
            assertNotNull(c.state.value.proposal);assertEquals(fixture,ledger())
            main{c.prepareProposal()};waitFor{!c.state.value.busy && c.state.value.review!=null}
            assertEquals(fixture,ledger())
            main{c.financeGesture("confirm")};waitFor{!c.state.value.busy && c.state.value.review==null}
            assertTrue(c.state.value.status.contains("recibo"))
            val after=ledger()
            assertEquals(fixture.revision+1,after.revision)
            assertEquals(130000L,after.ledgerMinor(after.accounts.single().accountId))
            main{c.financeGesture("confirm")};assertEquals(after,ledger())
            fun register(json:String, utterance:String, delta:Long):FinanceSnapshot {
                val before=ledger()
                raw.set(json); main{c.newTemporary()};send(utterance)
                assertNotNull(c.state.value.proposal);assertEquals(before,ledger())
                main{c.prepareProposal()};waitFor{!c.state.value.busy && c.state.value.review!=null}
                assertEquals(before,ledger())
                main{c.financeGesture("confirm")};waitFor{!c.state.value.busy && c.state.value.review==null}
                assertTrue(c.state.value.status.contains("recibo"))
                val result=ledger()
                assertEquals(before.revision+delta,result.revision)
                return result
            }
            val account=register("""{"type":"finance.propose","op":"account","name":"Billetera G3","nature":"WALLET","opening":"0","currency":"ARS"}""","Creá una billetera G3",1)
            assertEquals(2,account.accounts.size)
            val expense=register("""{"type":"finance.propose","op":"expense","account":"Banco prueba F6","amount":"10","date":"${LocalDate.now()}","concept":"Gasto G3","category":"Hogar"}""","Registrá gasto G3",1)
            val bank=expense.accounts.single{it.displayName.value=="Banco prueba F6"}.accountId
            assertEquals(129000L,expense.ledgerMinor(bank))
            val transfer=register("""{"type":"finance.propose","op":"transfer","from":"Banco prueba F6","to":"Billetera G3","amount":"20","date":"${LocalDate.now()}","concept":"Transferencia G3"}""","Registrá transferencia G3",2)
            val wallet=transfer.accounts.single{it.displayName.value=="Billetera G3"}.accountId
            assertEquals(expense.accounts,transfer.accounts)
            assertEquals(expense.entries.size+2,transfer.entries.size)
            assertTrue(transfer.entries.containsAll(expense.entries))
            val newLegs=transfer.entries.filterNot{it in expense.entries}
            assertEquals(setOf(FinanceEntryKind.EXPENSE,FinanceEntryKind.INCOME),newLegs.map{it.kind}.toSet())
            assertEquals(bank,newLegs.single{it.kind==FinanceEntryKind.EXPENSE}.accountId)
            assertEquals(wallet,newLegs.single{it.kind==FinanceEntryKind.INCOME}.accountId)
            assertTrue(newLegs.all{it.amountMinor==2000L})
            assertEquals(127000L,transfer.ledgerMinor(bank))
            assertEquals(2000L,transfer.ledgerMinor(wallet))
            raw.set("""{"type":"finance.propose","op":"expense","account":"Banco prueba F6","amount":"10","date":"${LocalDate.now()}","concept":"Descartar G3","category":"Hogar"}""")
            main{c.newTemporary()};send("Prepará gasto para descartar")
            main{c.prepareProposal()};waitFor{!c.state.value.busy && c.state.value.review!=null}
            main{c.financeGesture("recover")};waitFor{!c.state.value.busy}
            assertEquals(transfer,ledger())
            main{c.financeGesture("discard")};waitFor{!c.state.value.busy && c.state.value.review==null}
            assertEquals(transfer,ledger())
            // Explicit negative, incomplete or unrecognized suggestion is not a financial execution.
            raw.set("""{"type":"finance.propose","op":"expense","amount":"50"}""")
            main{c.newTemporary()}
            send("No registrés nada")
            assertNull(c.state.value.proposal);assertEquals(transfer,ledger())
            android.util.Log.i("FARO_G3","G3_LOCAL_REASONING_FINANCE_RECEIPT_PASS")
        } finally {
            main{c.close();f.close()};worker.shutdownNow()
        }
    }
    @Test fun g3CleanFreeGateAndUi() {
        assertEquals(80L,AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
        expect(hasTestTag("alpha-g1-send"))
        rule.onNodeWithTag("alpha-g1-send").assertIsNotEnabled()
        val owner=FaroV5TrustedAssistantControlOwner.get(ctx)
        val before=runBlocking{owner.read()}
        assertNull(owner.alphaFreeConfirmedAt(before))
        assertNull(FaroV5TrustedModelGatewayFactory({runBlocking{owner.read()}},owner.secretReader(),owner::alphaFreeConfirmedAt).create())
        val changed=runBlocking{owner.enableWithCredential("G3_synthetic_key_not_live".toByteArray(),before.revision)}
        assertTrue(changed is FaroV5TrustedAssistantControlOwner.Change.Saved)
        val active=(changed as FaroV5TrustedAssistantControlOwner.Change.Saved).snapshot
        assertNull(FaroV5TrustedModelGatewayFactory({runBlocking{owner.read()}},owner.secretReader(),owner::alphaFreeConfirmedAt).create())
        assertTrue(runBlocking{owner.confirmAlphaFreeSession(active.revision)})
        assertNotNull(FaroV5TrustedModelGatewayFactory({runBlocking{owner.read()}},owner.secretReader(),owner::alphaFreeConfirmedAt).create())
        owner.revokeAlphaFreeSession()
        assertNull(FaroV5TrustedModelGatewayFactory({runBlocking{owner.read()}},owner.secretReader(),owner::alphaFreeConfirmedAt).create())
        assertTrue(runBlocking{owner.disable(active.revision)} is FaroV5TrustedAssistantControlOwner.Change.Saved)
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        val path="/data/local/tmp/faro-alpha-g3-chat-dark.png"
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand("screencap -p "+path)).use { it.readBytes() }
        val size=android.os.ParcelFileDescriptor.AutoCloseInputStream(instr.uiAutomation.executeShellCommand("stat -c %s "+path)).bufferedReader().use { it.readText() }
        assertTrue(size.trim().toLong()>10000L)
        android.util.Log.i("FARO_G3","G3_FREE_GATE_NO_PROVIDER_CALL_PASS")
    }
}
