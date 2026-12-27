@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.household.api.W07EconomicQuote as EconomicQuote
import ar.com.faro.v5.store.reality.RealityW06Sql16PinnedCore
import ar.com.faro.v5.workspace.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.util.UUID
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as DeferredFinance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidStockReceiptApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-c4g2a-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-c4g2a-cash"),
        FinanceAccountDisplayName.of("Caja beta"), FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val date = 4102488000000L
    private fun display(r: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Authentic review/result expected; actual " + r::class.simpleName, r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun denied(r: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4g2a"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        val revision: Long
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
            revision=BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-c4g2a-chat"))
                o.confirmLocalMutationDev(c)
                (o.execute(c) as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val root get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req).expectedRoot
        val stage get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        val reality get()=stage.resolve("reality.db")
        fun owner()=BetaGenesisCombinedPurchaseDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun createAccount(): BetaFinanceDisplay = BetaGenesisFinanceAccountDev.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev()
            val i=BetaFinanceAccountIntent("cash-create",chat,account,0L)
            fun run(a:BetaFinanceAction):BetaFinanceDisplay {
                o.confirmWorkspaceGestureDev(a); if(a.requiresFinance)o.confirmFinanceGestureDev(a); return display(o.execute(a))
            }
            val p=run(BetaFinanceAction(i,BetaFinanceGesture.OPEN_REVIEW,revision))
            val a=run(BetaFinanceAction(i,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
            run(BetaFinanceAction(i,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context))
        }
        fun funded(): BetaFinanceDisplay {
            val c=createAccount()
            val i=BetaFinanceEntryIntent("fund",chat,FinanceEntryRecord(FinanceEntryId.of("fund"),account.accountId,8000L,
                FinanceEntryKind.INCOME,FinanceEntryConcept.of("Fondo sintético"),FinanceEntryCategory.of("beta-dev"),
                date,date,"beta-local-synthetic-dev"),1L,account.currency)
            return BetaGenesisFinanceEntryDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                fun run(a:BetaFinanceEntryAction):BetaFinanceDisplay {
                    o.confirmWorkspaceGestureDev(a);if(a.requiresFinance)o.confirmFinanceGestureDev(a);return display(o.execute(a))
                }
                val p=run(BetaFinanceEntryAction(i,BetaFinanceGesture.OPEN_REVIEW,c.workspaceRevision))
                val a=run(BetaFinanceEntryAction(i,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
                run(BetaFinanceEntryAction(i,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context))
            }
        }
        fun count(sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(reality.toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) }
            }
        }
        fun ledger():FinanceSnapshot=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
            (o.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
        fun workspaceRevision():Long=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000L)
            (o.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value.revision
        }
        fun reviewText(id:String):String=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve("workspace.db").toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery("SELECT review_text FROM workspace_plan_review WHERE review_id=?",arrayOf(id)).use { c ->
                    check(c.moveToFirst());val value=c.getString(0);check(!c.moveToNext());value
                }
            }
        }
        fun purchases()=count("SELECT count(*) FROM household_confirmed_purchase")
        fun receipts()=count("SELECT count(*) FROM execution_receipt")
        fun committed()=count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
        fun prepared()=count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'")
        fun noStock() {
            assertEquals(0L,count("SELECT count(*) FROM household_stock_receipt"))
            assertEquals(0L,count("SELECT count(*) FROM reality_outbox"))
        }
        fun unchanged(before:FinanceSnapshot) {
            assertEquals(before,ledger());assertEquals(0L,purchases());assertEquals(2L,receipts());assertEquals(2L,committed());noStock()
        }
    }
    private fun intent(id:String="buy",rev:Long=2L,amount:Long=1500L)=
        BetaCombinedPurchaseIntent(id,chat,"synthetic-apple",HouseholdNeedQuantity(2000L,HouseholdNeedUnit.UNIT),
            account.accountId,amount,rev,1L,date,date)
    private fun open(i:BetaCombinedPurchaseIntent,rev:Long)=BetaCombinedPurchaseAction(i,BetaFinanceGesture.OPEN_REVIEW,rev)
    private fun action(i:BetaCombinedPurchaseIntent,d:BetaFinanceDisplay,g:BetaFinanceGesture,epoch:Long?=null,rev:Long=d.workspaceRevision)=
        BetaCombinedPurchaseAction(i,g,rev,d.context,epoch)
    private fun BetaGenesisCombinedPurchaseDev.grant(a:BetaCombinedPurchaseAction) {
        confirmWorkspaceGestureDev(a);if(a.requiresOwners){confirmHouseholdGestureDev(a);confirmFinanceGestureDev(a)}
    }
    private fun BetaGenesisCombinedPurchaseDev.perform(a:BetaCombinedPurchaseAction):BetaFinanceResult { grant(a);return execute(a) }
    /** On unexpected UNKNOWN report stage timings and actual durable counts; never replay Apply. */
    private fun BetaGenesisCombinedPurchaseDev.commitObserved(a:BetaCombinedPurchaseAction,f:Fixture):BetaFinanceDisplay {
        grant(a)
        val start=System.nanoTime()
        val edges=mutableListOf<String>()
        val r=executeForTest(a) { edge -> edges.add(edge.name + ":" + ((System.nanoTime()-start)/1_000_000L) + "ms") }
        if(r !is BetaFinanceResult.Observed) {
            val image=runCatching {
                "prepared="+f.prepared()+" committed="+f.committed()+" purchases="+f.purchases()+
                    " receipts="+f.receipts()+" balance="+f.ledger().ledgerMinor(account.accountId)
            }.getOrElse { "material unavailable: "+it::class.simpleName }
            fail("Exact Apply expected COMMITTED; got "+r::class.simpleName+" elapsedMs="+
                ((System.nanoTime()-start)/1_000_000L)+" stages="+edges+" "+image)
        }
        return display(r)
    }
    private fun BetaGenesisCombinedPurchaseDev.policy(financed:Boolean=false):Long {
        val a=BetaCombinedPurchasePolicyAction(account.accountId,RealityW06Sql16PinnedCore.PolicyChange.Admit(null,System.currentTimeMillis()+800_000L),financed)
        assertNull(changePolicy(a));confirmFinanceAdminDev(a);return checkNotNull(changePolicy(a))
    }
    private fun BetaGenesisCombinedPurchaseDev.approved(i:BetaCombinedPurchaseIntent,rev:Long):BetaFinanceDisplay {
        val p=display(perform(open(i,rev)));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        return display(perform(action(i,p,BetaFinanceGesture.APPROVE))).also {
            assertEquals(ConversationPlanReviewState.APPROVED,it.state);assertNull(it.receipt)
        }
    }
    private fun paidIntent(id:String="w07-buy", benefit:Boolean=false, lifetime:Long=600_000L):BetaCombinedPurchaseIntent {
        val now=System.currentTimeMillis()
        val until=Math.addExact(now,lifetime)
        fun source(ref:String)=EconomicQuote.Source("beta-local:"+ref,1L,now-1000L,now-2000L,until)
        val terms=BetaW07PaidTermsDeclaration(account.currency,2000L,source("manual-price"),
            EconomicQuote.Eligibility("local-eligibility",source("manual-eligibility")),until,
            BetaW07ImmediateDeclaration(500L,"local-eligibility",source("manual-discount")),
            if(benefit)BetaW07DeferredDeclaration(300L,"local-eligibility","beneficio condicionado no acreditado",
                source("manual-benefit"),"synthetic-campaign",now+1000L,until+300_000L) else null)
        return intent(id).copy(effectiveAt=now,recordedAt=now,paidTerms=terms)
    }
    private fun financedIntent(id:String="financed",rev:Long=2L,lifetime:Long=900_000L):BetaCombinedPurchaseIntent {
        val now=System.currentTimeMillis()
        val accepted=YearMonth.from(Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC))
        return intent(id,rev,3000L).copy(effectiveAt=now,recordedAt=now,financedTerms=BetaW07FinancedTermsDeclaration(
            account.currency,3000L,3,DeferredFinance.Observation("beta-local:manual-financing",1L,now),
            accepted,accepted.plusMonths(1),now+lifetime))
    }
    private fun Fixture.purchase(i:BetaCombinedPurchaseIntent, financed:Boolean=false):BetaFinanceDisplay {
        val d=if(financed)createAccount() else funded()
        return owner().use { o ->
            val epoch=o.policy(financed);o.commitObserved(action(i,o.approved(i,d.workspaceRevision),BetaFinanceGesture.APPLY,epoch),this)
        }
    }
    private fun Fixture.purchaseRef():String=FileDevRootLease.acquireExisting(root,gate).use {
        SQLiteDatabase.openDatabase(reality.toString(),null,SQLiteDatabase.OPEN_READONLY or
            SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
            db.rawQuery("SELECT purchase_ref FROM household_confirmed_purchase",null).use { c ->
                check(c.moveToFirst());val value=c.getString(0);check(!c.moveToNext());value
            }
        }
    }
    private fun Fixture.stockOwner()=BetaGenesisStockReceiptDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private fun Fixture.received()=count("SELECT coalesce(sum(quantity_thousandths),0) FROM household_stock_receipt")
    private fun Fixture.stockRows()=count("SELECT count(*) FROM household_stock_receipt")
    private fun Fixture.stockRequest(p:BetaFinanceDisplay,id:String="receive",qty:Long=1000L,ledger:Long=0L,
        financed:Boolean=false)=BetaStockReceiptAction(id,chat,p.context,checkNotNull(p.receipt).receiptId,
            purchaseRef(),"synthetic-apple",HouseholdNeedQuantity(qty,HouseholdNeedUnit.UNIT),ledger,
            BetaStockReceiptGesture.OPEN_REVIEW,workspaceRevision(),sourceScheduleAccount=account.accountId.takeIf { financed })
    private fun seen(r:BetaStockReceiptResult):BetaStockReceiptDisplay {
        assertTrue("Expected real Review/receipt, got "+r::class.simpleName,r is BetaStockReceiptResult.Observed)
        return (r as BetaStockReceiptResult.Observed).display
    }
    private fun deniedStock(r:BetaStockReceiptResult)=assertEquals(BetaStockReceiptResult.Denied,r)
    private fun next(a:BetaStockReceiptAction,d:BetaStockReceiptDisplay,g:BetaStockReceiptGesture,rev:Long=d.workspaceRevision)=
        a.copy(gesture=g,reviewContext=d.context,expectedWorkspaceRevision=rev)
    private fun BetaGenesisStockReceiptDev.grant(a:BetaStockReceiptAction) {
        confirmWorkspaceGestureDev(a);confirmHouseholdGestureDev(a)
    }
    private fun BetaGenesisStockReceiptDev.perform(a:BetaStockReceiptAction):BetaStockReceiptResult {grant(a);return execute(a)}
    private fun BetaGenesisStockReceiptDev.stockApproved(a:BetaStockReceiptAction):BetaStockReceiptDisplay {
        val p=seen(perform(a));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        return seen(perform(next(a,p,BetaStockReceiptGesture.APPROVE))).also {
            assertEquals(ConversationPlanReviewState.APPROVED,it.state);assertNull(it.receipt)
        }
    }
    private fun BetaGenesisStockReceiptDev.stockCommit(a:BetaStockReceiptAction,approved:BetaStockReceiptDisplay,f:Fixture):BetaStockReceiptDisplay {
        val apply=next(a,approved,BetaStockReceiptGesture.APPLY);grant(apply)
        val stages=mutableListOf<String>()
        val r=executeForTest(apply) { stages.add(it.name) }
        if(r !is BetaStockReceiptResult.Observed)fail("Apply "+r::class.simpleName+" edges="+stages+
            " receipts="+f.receipts()+" stock="+f.received()+" prepared="+f.prepared())
        return seen(r).also { assertEquals(ConversationPlanReviewState.COMMITTED,it.state);assertNotNull(it.receipt) }
    }
    @Test fun r01CashPurchasePartialThenBalanceNoFinanceDelta() {
        val f=Fixture();val p=f.purchase(intent());val before=f.ledger();val n=f.receipts()
        assertEquals(0L,f.received())
        val a=f.stockRequest(p,"partial",1000L)
        f.stockOwner().use { o ->
            val approved=o.stockApproved(a);assertEquals(0L,f.received());assertEquals(n,f.receipts())
            val done=o.stockCommit(a,approved,f)
            deniedStock(o.execute(next(a,approved,BetaStockReceiptGesture.APPLY)))
            assertEquals(1000L,f.received());assertEquals(n+1L,f.receipts())
            val original=seen(o.perform(next(a,done,BetaStockReceiptGesture.RECOVER)))
            assertEquals(done.receipt,original.receipt)
            val second=f.stockRequest(p,"balance",1000L,1L)
            val end=o.stockCommit(second,o.stockApproved(second),f)
            assertNotEquals(done.receipt,end.receipt)
        }
        assertEquals(2000L,f.received());assertEquals(2L,f.stockRows());assertEquals(1L,f.purchases())
        assertEquals(n+2L,f.receipts());assertEquals(before,f.ledger())
        f.stockOwner().use { deniedStock(it.perform(f.stockRequest(p,"overfull",1000L,2L))) }
    }
    @Test fun r02WrongOriginQuantityRevisionGrantAndLifecycleDenied() {
        val f=Fixture();val p=f.purchase(intent());val before=f.ledger();val n=f.receipts()
        val a=f.stockRequest(p)
        f.stockOwner().use { o ->
            o.confirmWorkspaceGestureDev(a);deniedStock(o.execute(a))
            o.confirmHouseholdGestureDev(a);o.revokeWorkspaceDev();deniedStock(o.execute(a))
            for(bad in listOf(a.copy(sourceReceipt=ReceiptId("foreign-receipt")),
                a.copy(purchaseRef="beta-w06:"+"a".repeat(64)),a.copy(itemRef="foreign-item"),
                a.copy(quantity=HouseholdNeedQuantity(3000L,HouseholdNeedUnit.UNIT)),
                a.copy(expectedLedgerRevision=1L),a.copy(expectedWorkspaceRevision=a.expectedWorkspaceRevision-1L))) {
                deniedStock(o.perform(bad))
            }
        }
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var c:FaroV5BetaAndroidStockReceiptAuthority
            scenario.onActivity {
                c=FaroV5BetaAndroidStockReceiptAuthority.openDev(it,f.req,f.gate)
                c.confirmWorkspace(a);c.confirmHousehold(a)
            }
            scenario.moveToState(Lifecycle.State.CREATED);deniedStock(c.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);deniedStock(c.execute(a))
            scenario.onActivity {c.confirmWorkspace(a);c.confirmHousehold(a)}
            scenario.recreate();deniedStock(c.execute(a))
        }
        assertEquals(n,f.receipts());assertEquals(0L,f.received());assertEquals(before,f.ledger())
        assertEquals(a.expectedWorkspaceRevision,f.workspaceRevision())
    }
    @Test fun r03LateRevocationNoStockNoReplay() {
        val f=Fixture();val p=f.purchase(intent());val before=f.ledger();val n=f.receipts()
        val a=f.stockRequest(p)
        f.stockOwner().use { o ->
            val approved=o.stockApproved(a)
            val apply=next(a,approved,BetaStockReceiptGesture.APPLY)
            o.grant(apply);var reached=false
            assertEquals(BetaStockReceiptResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisStockReceiptDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeHouseholdDev()}
            })
            assertTrue(reached);deniedStock(o.execute(apply))
            assertEquals(n,f.receipts());assertEquals(0L,f.stockRows());assertEquals(before,f.ledger())
            val recovery=next(a,approved,BetaStockReceiptGesture.RECOVER,f.workspaceRevision())
            assertEquals(BetaStockReceiptResult.Unknown,o.perform(recovery))
        }
        assertEquals(n,f.receipts());assertEquals(0L,f.received());assertEquals(before,f.ledger())
    }
    @Test fun r04LostAckReopenExactReceiptAndForeignRoot() {
        val f=Fixture();val p=f.purchase(intent());val before=f.ledger();val n=f.receipts()
        val a=f.stockRequest(p);lateinit var approved:BetaStockReceiptDisplay
        f.stockOwner().use { o ->
            approved=o.stockApproved(a)
            val apply=next(a,approved,BetaStockReceiptGesture.APPLY);o.grant(apply);var reached=false
            assertEquals(BetaStockReceiptResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisStockReceiptDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}
            })
            assertTrue(reached);deniedStock(o.execute(apply))
        }
        assertEquals(n+1L,f.receipts());assertEquals(1000L,f.received())
        val recovered=f.stockOwner().use { o ->
            val d=seen(o.perform(next(a,approved,BetaStockReceiptGesture.RECOVER,f.workspaceRevision())))
            assertEquals(d.receipt,seen(o.perform(next(a,d,BetaStockReceiptGesture.RECOVER))).receipt);d
        }
        val foreign=Fixture()
        foreign.stockOwner().use { deniedStock(it.perform(next(a,recovered,BetaStockReceiptGesture.RECOVER,foreign.revision))) }
        assertEquals(0L,foreign.receipts());assertEquals(0L,foreign.received())
        assertEquals(n+1L,f.receipts());assertEquals(1L,f.stockRows());assertEquals(before,f.ledger())
    }
    @Test fun r05PaidAndFinancedOriginsKeepMoneySeparate() {
        for(financed in listOf(false,true)) {
            val f=Fixture();val i=if(financed)financedIntent(rev=1L) else paidIntent(lifetime=900_000L)
            val p=f.purchase(i,financed);val before=f.ledger();val n=f.receipts()
            val a=f.stockRequest(p,financed=financed)
            f.stockOwner().use { o ->
                deniedStock(o.perform(a.copy(sourceScheduleAccount=if(financed)null else account.accountId)))
                val r=o.stockCommit(a,o.stockApproved(a),f)
                assertEquals(r.receipt,seen(o.perform(next(a,r,BetaStockReceiptGesture.RECOVER))).receipt)
            }
            assertEquals(1L,f.purchases());assertEquals(1000L,f.received());assertEquals(n+1L,f.receipts())
            assertEquals(before,f.ledger())
            assertEquals(if(financed)1L else 0L,f.count("SELECT count(*) FROM finance_schedule"))
        }
    }
}
