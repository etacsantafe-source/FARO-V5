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
import ar.com.faro.v5.owner.household.spi.HouseholdNeedFields
import ar.com.faro.v5.generation.FaroV5StockCoverage
import ar.com.faro.v5.generation.FaroV5StockEventType
import ar.com.faro.v5.generation.projectSmartCompraStockAndHistory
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
class FaroV5BetaAndroidSmartCompraProductReadApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-product-read-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-product-read-cash"),
        FinanceAccountDisplayName.of("Caja beta"), FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val date = System.currentTimeMillis() - 1000L
    private fun display(r: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Authentic review/result expected; actual " + r::class.simpleName, r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun denied(r: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-product-read"),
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
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-product-read-chat"))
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

    private val shopping = BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ
    private val kitchen = BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ
    private val finance = BetaGenesisReadScope.FINANCE_LEDGER_READ
    private val workspace = BetaGenesisReadScope.WORKSPACE_READ
    private fun <T> value(r: BetaGenesisReadResult<T>): T {
        assertTrue("Authorized same-root read expected: " + r::class.simpleName, r is BetaGenesisReadResult.Available<*>)
        return (r as BetaGenesisReadResult.Available<T>).value
    }
    private fun Fixture.readOwner()=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private fun Fixture.controller(s:ActivityScenario<FaroV5V2CoreDevActivity>):FaroV5BetaAndroidReadAuthority {
        lateinit var result:FaroV5BetaAndroidReadAuthority
        s.onActivity { result=FaroV5BetaAndroidReadAuthority.openDev(it,req,gate) }
        return result
    }
    private fun confirm(s:ActivityScenario<FaroV5V2CoreDevActivity>, c:FaroV5BetaAndroidReadAuthority, scope:BetaGenesisReadScope=shopping) {
        s.onActivity { c.confirmLocalRead(scope,60_000L) }
    }
    private fun Fixture.needsRevision()=count("SELECT revision FROM household_need_state WHERE singleton_id=1")
    private fun Fixture.readFingerprint()=listOf(receipts(),committed(),prepared(),purchases(),stockRows(),
        count("SELECT count(*) FROM reality_outbox"),count("SELECT count(*) FROM household_need"),needsRevision())
    private val needName=HouseholdNeedName("Arroz DEV")
    private val editedName=HouseholdNeedName("Arroz integral DEV")
    private fun needFields(n:HouseholdNeedName)=HouseholdNeedFields(n,HouseholdNeedQuantity(2000L,HouseholdNeedUnit.UNIT),HouseholdNeedPriority.HIGH,null)
    private fun Fixture.mutateNeed(id:String,op:HouseholdNeedReviewAction,request:HouseholdNeedReviewRequest):BetaHouseholdNeedsDisplay {
        val a=BetaHouseholdNeedsAction(id,chat,op,BetaHouseholdNeedsGesture.OPEN_REVIEW,workspaceRevision(),needsRevision(),request)
        return BetaGenesisHouseholdNeedsDev.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev()
            fun run(action:BetaHouseholdNeedsAction):BetaHouseholdNeedsDisplay {
                o.confirmWorkspaceGestureDev(action);o.confirmHouseholdGestureDev(action)
                val r=o.execute(action)
                assertTrue("Need action: "+r::class.simpleName,r is BetaHouseholdNeedsResult.Observed)
                return (r as BetaHouseholdNeedsResult.Observed).display
            }
            fun next(d:BetaHouseholdNeedsDisplay,g:BetaHouseholdNeedsGesture)=
                a.copy(gesture=g,expectedWorkspaceRevision=d.workspaceRevision,request=null,payload=d.payload,reviewContext=d.context)
            val pending=run(a);assertEquals(ConversationPlanReviewState.PENDING,pending.state)
            val approved=run(next(pending,BetaHouseholdNeedsGesture.APPROVE));assertEquals(ConversationPlanReviewState.APPROVED,approved.state)
            run(next(approved,BetaHouseholdNeedsGesture.APPLY)).also {
                assertEquals(ConversationPlanReviewState.COMMITTED,it.state);assertNotNull(it.receipt)
            }
        }
    }

    @Test fun p01AuthenticatedEmptyIndependentGrantsAndLifecycle() {
        val f=Fixture()
        val original=f.readFingerprint()
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            for(scope in listOf(kitchen,finance,workspace)) {
                confirm(scenario,c,scope)
                assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
                scenario.onActivity { c.revoke(scope) }
            }
            confirm(scenario,c)
            val empty=value(c.smartCompra())
            assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED,empty.needsCoverage)
            assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED,empty.stockCoverage)
            assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED,empty.purchaseCoverage)
            assertTrue(empty.needs.isEmpty() && empty.stock.isEmpty() && empty.purchases.isEmpty() && empty.movements.isEmpty())
            assertEquals(0L,empty.needsRevision);assertEquals(0L,empty.stockRevision)
            assertEquals(f.req.descriptor.generationId,empty.pointer.generationId)
            assertEquals(BetaGenesisReadResult.Denied,c.finance())
            assertEquals(BetaGenesisReadResult.Denied,c.household())
            assertEquals(BetaGenesisReadResult.Denied,c.workspace())
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompraForTest { scenario.onActivity { c.revoke(shopping) } })
            confirm(scenario,c);scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            confirm(scenario,c);scenario.recreate()
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            val fresh=f.controller(scenario);assertEquals(BetaGenesisReadResult.Denied,fresh.smartCompra())
        }
        assertEquals(original,f.readFingerprint())
    }

    @Test fun p02RealPurchaseAndPartialReceiptOneCutNoWrites() {
        val f=Fixture()
        val p=f.purchase(intent())
        val pendingRef=f.purchaseRef()
        val need=f.mutateNeed("read-add",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(needFields(needName)))
        val needId=checkNotNull(HouseholdNeedReview.decode(need.payload)).targetId
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            confirm(scenario,c)
            val before=f.readFingerprint()
            val initial=value(c.smartCompra())
            assertEquals(before,f.readFingerprint())
            assertEquals(needId,initial.needs.single().id)
            assertEquals(FaroV5StockCoverage.READY,initial.needsCoverage)
            assertEquals(FaroV5StockCoverage.READY,initial.stockCoverage)
            assertEquals(FaroV5StockCoverage.READY,initial.purchaseCoverage)
            val row=initial.stock.single()
            assertEquals("synthetic-apple",row.stockItemRef);assertEquals(0L,row.physicalThousandths)
            assertEquals(0L,row.availableThousandths);assertEquals(2000L,row.pendingReceiptThousandths)
            assertEquals(pendingRef,initial.purchases.single().ref)
            assertEquals(2000L,initial.purchases.single().pending)
            assertTrue(initial.movements.isEmpty())
            scenario.onActivity { c.revoke(shopping) }
            val a=f.stockRequest(p,"read-partial",1000L)
            val done=f.stockOwner().use { o -> o.stockCommit(a,o.stockApproved(a),f) }
            assertNotNull(done.receipt)
            val ledger=f.ledger();val after=f.readFingerprint();val rev=f.workspaceRevision()
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            confirm(scenario,c)
            val result=value(c.smartCompra())
            assertEquals(initial.pointer,result.pointer);assertEquals(initial.needs,result.needs)
            assertEquals(initial.needsRevision,result.needsRevision)
            assertTrue(result.asOfMs>=initial.asOfMs);assertTrue(result.stockRevision>=initial.stockRevision)
            val pos=result.stock.single();assertEquals(1000L,pos.physicalThousandths)
            assertEquals(1000L,pos.availableThousandths);assertEquals(1000L,pos.pendingReceiptThousandths)
            val purchase=result.purchases.single();assertEquals(pendingRef,purchase.ref)
            assertEquals(2000L,purchase.purchased);assertEquals(1000L,purchase.received);assertEquals(1000L,purchase.pending)
            assertEquals(purchase.events.single(),result.movements.single())
            assertEquals(FaroV5StockEventType.RECEIPT,result.movements.single().type)
            assertEquals(after,f.readFingerprint());assertEquals(ledger,f.ledger());assertEquals(rev,f.workspaceRevision())
            assertEquals(2000L,initial.purchases.single().pending) // retained immutable cut, no mutation
            // Negative projection only: a foreign principal never sees the genuine stock rows;
            // corrupted typed history cannot be projected into plausible balances.
            f.readOwner().use { o ->
                o.confirmLocalReadDev(shopping,60_000L)
                val cut=value(o.smartCompraCut())
                val foreign=checkNotNull(projectSmartCompraStockAndHistory(cut.rows.stock,"foreign-principal",cut.pointer,cut.rows.asOfMs))
                assertTrue(foreign.positions.isEmpty() && foreign.history.purchases.isEmpty())
                val r14=cut.rows.stock.historical;val r13=r14.historical;val r12=r13.historical
                val bad=r12.receipts.receipts.single().copy(quantityThousandths=3000)
                val broken=cut.rows.stock.copy(historical=r14.copy(historical=r13.copy(historical=r12.copy(
                    receipts=r12.receipts.copy(receipts=listOf(bad))))))
                assertNull(projectSmartCompraStockAndHistory(broken,cut.principal,cut.pointer,cut.rows.asOfMs))
            }
            assertEquals(after,f.readFingerprint())
        }
    }

    @Test fun p03NeedsRefreshEditCompleteRemoveOriginalReceiptsRemain() {
        val f=Fixture()
        val first=f.mutateNeed("product-add",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(needFields(needName)))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            fun cut():FaroV5BetaSmartCompraProductRead {
                val before=f.readFingerprint()
                confirm(scenario,c);val result=value(c.smartCompra())
                assertEquals(before,f.readFingerprint())
                scenario.onActivity { c.revoke(shopping) }
                return result
            }
            val initial=cut()
            assertEquals(needName,initial.needs.single().name)
            assertEquals(HouseholdNeedStatus.OPEN,initial.needs.single().status)
            val second=f.mutateNeed("product-edit",HouseholdNeedReviewAction.UPDATE,HouseholdNeedReviewRequest.Edit(needName,needFields(editedName)))
            val edited=cut();assertEquals(editedName,edited.needs.single().name)
            assertEquals(initial.needs.single().id,edited.needs.single().id)
            assertEquals(initial.needsRevision+1,edited.needsRevision)
            val third=f.mutateNeed("product-complete",HouseholdNeedReviewAction.COMPLETE,HouseholdNeedReviewRequest.Complete(editedName))
            val completed=cut();assertEquals(HouseholdNeedStatus.COMPLETED,completed.needs.single().status)
            assertEquals(edited.needsRevision+1,completed.needsRevision)
            val fourth=f.mutateNeed("product-remove",HouseholdNeedReviewAction.REMOVE,HouseholdNeedReviewRequest.Remove(editedName))
            val removed=cut();assertTrue(removed.needs.isEmpty());assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED,removed.needsCoverage)
            assertEquals(completed.needsRevision+1,removed.needsRevision)
            assertEquals(needName,initial.needs.single().name)
            assertEquals(4,listOf(first,second,third,fourth).map{it.receipt}.toSet().size)
            assertEquals(4L,f.receipts());assertEquals(4L,f.committed());assertEquals(0L,f.prepared())
            assertEquals(initial.stock,removed.stock);assertEquals(initial.purchases,removed.purchases)
        }
    }

    @Test fun p04CutStampRevocationExpiryForeignRootAndTamperFailClosed() {
        val f=Fixture();val g=Fixture()
        f.readOwner().use { a ->
            a.confirmLocalReadDev(shopping,60_000L)
            val cut=value(a.smartCompraCut())
            assertEquals(Unit,value(a.validateSmartCompraProjection(cut)))
            f.readOwner().use { b ->
                b.confirmLocalReadDev(shopping,60_000L)
                assertEquals(BetaGenesisReadResult.Denied,b.validateSmartCompraProjection(cut))
            }
            g.readOwner().use { b ->
                b.confirmLocalReadDev(shopping,60_000L)
                assertEquals(BetaGenesisReadResult.Denied,b.validateSmartCompraProjection(cut))
            }
            a.foregroundLostDev();a.foregroundEnteredDev();a.confirmLocalReadDev(shopping,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,a.validateSmartCompraProjection(cut))
            val revoked=a.smartCompraCutForTest { edge ->
                if(edge==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY) a.revokeDev(shopping)
            }
            assertEquals(BetaGenesisReadResult.Denied,revoked)
            a.confirmLocalReadDev(shopping,1L);Thread.sleep(20)
            assertEquals(BetaGenesisReadResult.Denied,a.smartCompraCut())
            a.confirmLocalReadDev(shopping,60_000L)
            val fresh=value(a.smartCompraCut())
            val phase=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,f.req).anchor.resolve(BetaGenesisMaterialAdmission.RECORD)
            Files.move(phase,phase.resolveSibling("removed-product-read-phase"))
            assertEquals(BetaGenesisReadResult.Unavailable,a.validateSmartCompraProjection(fresh))
            assertEquals(BetaGenesisReadResult.Denied,a.smartCompraCut())
        }
    }
}
