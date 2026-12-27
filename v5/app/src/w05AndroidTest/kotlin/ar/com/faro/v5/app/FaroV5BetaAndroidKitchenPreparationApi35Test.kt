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
import java.time.LocalDate
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import java.time.YearMonth
import java.time.ZoneOffset
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as DeferredFinance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidKitchenPreparationApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-c4g2b-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-c4g2b-cash"),
        FinanceAccountDisplayName.of("Caja beta"), FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val date = 4102488000000L
    private fun display(r: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Authentic review/result expected; actual " + r::class.simpleName, r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun denied(r: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4g2b"),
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
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-c4g2b-chat"))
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
    private data class Bought(val ref:String,val item:String,val result:BetaFinanceDisplay)
    private fun Fixture.buy(vararg items:Pair<String,Long>):List<Bought> {
        val d=funded()
        return owner().use { o ->
            val epoch=o.policy();var revision=d.workspaceRevision
            items.mapIndexed { index,(item,qty) ->
                val i=intent("buy"+index,2L+index).copy(itemRef=item,quantity=HouseholdNeedQuantity(qty,HouseholdNeedUnit.UNIT))
                val result=o.commitObserved(action(i,o.approved(i,revision),BetaFinanceGesture.APPLY,epoch),this)
                revision=result.workspaceRevision
                val ref=FileDevRootLease.acquireExisting(root,gate).use {
                    SQLiteDatabase.openDatabase(reality.toString(),null,SQLiteDatabase.OPEN_READONLY or
                        SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                        db.rawQuery("SELECT purchase_ref FROM household_confirmed_purchase WHERE stock_item_ref=?",arrayOf(item)).use { c ->
                            check(c.moveToFirst());val value=c.getString(0);check(!c.moveToNext());value
                        }
                    }
                }
                Bought(ref,item,result)
            }
        }
    }
    private fun Fixture.stockOwner()=BetaGenesisStockReceiptDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private fun Fixture.kitchenOwner()=BetaGenesisKitchenMenuDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private fun Fixture.received()=count("SELECT coalesce(sum(quantity_thousandths),0) FROM household_stock_receipt")
    private fun Fixture.consumed()=count("SELECT coalesce(sum(quantity_thousandths),0) FROM household_stock_consumption_event WHERE event_type='CONSUME'")
    private fun Fixture.pending()=count("SELECT coalesce(sum(quantity_thousandths),0) FROM household_confirmed_purchase")-received()
    private fun Fixture.physical()=received()-consumed()
    private fun Fixture.preps()=count("SELECT count(*) FROM household_kitchen_preparation_event")
    private fun Fixture.links()=count("SELECT count(*) FROM household_kitchen_preparation_consumption")
    private fun Fixture.household():RealityHousehold16PlanningSnapshot=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
        o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ,60_000L)
        (o.household() as BetaGenesisReadResult.Available<RealityHousehold16PlanningSnapshot>).value
    }
    private fun Fixture.stockRequest(b:Bought,id:String,qty:Long,ledger:Long)=BetaStockReceiptAction(
        id,chat,b.result.context,checkNotNull(b.result.receipt).receiptId,b.ref,b.item,
        HouseholdNeedQuantity(qty,HouseholdNeedUnit.UNIT),ledger,BetaStockReceiptGesture.OPEN_REVIEW,workspaceRevision())
    private fun seen(r:BetaStockReceiptResult):BetaStockReceiptDisplay {
        assertTrue("Expected authentic stock result "+r::class.simpleName,r is BetaStockReceiptResult.Observed)
        return (r as BetaStockReceiptResult.Observed).display
    }
    private fun next(a:BetaStockReceiptAction,d:BetaStockReceiptDisplay,g:BetaStockReceiptGesture,rev:Long=d.workspaceRevision)=
        a.copy(gesture=g,reviewContext=d.context,expectedWorkspaceRevision=rev)
    private fun BetaGenesisStockReceiptDev.perform(a:BetaStockReceiptAction):BetaStockReceiptResult {
        confirmWorkspaceGestureDev(a);confirmHouseholdGestureDev(a);return execute(a)
    }
    private fun Fixture.receive(a:BetaStockReceiptAction):BetaStockReceiptDisplay=stockOwner().use { o ->
        val p=seen(o.perform(a));val approved=seen(o.perform(next(a,p,BetaStockReceiptGesture.APPROVE)))
        val done=seen(o.perform(next(a,approved,BetaStockReceiptGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED,done.state);assertNotNull(done.receipt);done
    }

    private val recipeId=HouseholdRecipeId("beta-preparation-recipe")
    private fun ingredient(item:String,qty:Long)=HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(item),HouseholdNeedQuantity(qty,HouseholdNeedUnit.UNIT))
    private fun allocation(b:Bought,qty:Long)=HouseholdPreparationAllocation(HouseholdRecipeStockItemRef(b.item),
        HouseholdNeedQuantity(qty,HouseholdNeedUnit.UNIT),HouseholdRecipeSourceRef(b.ref))
    private fun recipe(vararg lines:HouseholdRecipeIngredient)=BetaKitchenMenuCommand.Save(
        HouseholdRecipe(recipeId,"Preparación DEV",2,lines.toList(),0L))
    private fun plan(id:String)=BetaKitchenMenuCommand.Change(HouseholdKitchenLifecycleChange(
        HouseholdKitchenLifecycleAction.PLAN_MEAL,id,0L,recipeId,1L,LocalDate.now(ZoneOffset.UTC).plusDays(1).toEpochDay(),2))
    private fun cancel(id:String)=BetaKitchenMenuCommand.Change(HouseholdKitchenLifecycleChange(
        HouseholdKitchenLifecycleAction.CANCEL_MEAL,id,1L))
    private fun prepare(ledger:Long,vararg lines:HouseholdPreparationAllocation,meal:String?=null)=
        BetaKitchenMenuCommand.Prepare(recipeId,1L,2,meal,if(meal==null)null else 1L,ledger,lines.toList())
    private fun Fixture.openKitchen(id:String,command:BetaKitchenMenuCommand)=
        BetaKitchenMenuAction(id,chat,command,BetaKitchenMenuGesture.OPEN_REVIEW,workspaceRevision())
    private fun next(a:BetaKitchenMenuAction,d:BetaKitchenMenuDisplay,g:BetaKitchenMenuGesture,rev:Long=d.workspaceRevision)=
        a.copy(gesture=g,reviewContext=d.context,expectedWorkspaceRevision=rev)
    private fun seen(r:BetaKitchenMenuResult):BetaKitchenMenuDisplay {
        assertTrue("Expected authentic kitchen result "+r::class.simpleName,r is BetaKitchenMenuResult.Observed)
        return (r as BetaKitchenMenuResult.Observed).display
    }
    private fun deniedKitchen(r:BetaKitchenMenuResult)=assertEquals(BetaKitchenMenuResult.Denied,r)
    private fun BetaGenesisKitchenMenuDev.grant(a:BetaKitchenMenuAction) {
        confirmWorkspaceGestureDev(a);confirmHouseholdGestureDev(a)
    }
    private fun BetaGenesisKitchenMenuDev.perform(a:BetaKitchenMenuAction):BetaKitchenMenuResult {grant(a);return execute(a)}
    private fun BetaGenesisKitchenMenuDev.approved(a:BetaKitchenMenuAction):BetaKitchenMenuDisplay {
        val p=seen(perform(a));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        return seen(perform(next(a,p,BetaKitchenMenuGesture.APPROVE))).also {assertEquals(ConversationPlanReviewState.APPROVED,it.state);assertNull(it.receipt)}
    }
    private fun BetaGenesisKitchenMenuDev.commit(a:BetaKitchenMenuAction,d:BetaKitchenMenuDisplay,f:Fixture):BetaKitchenMenuDisplay {
        val apply=next(a,d,BetaKitchenMenuGesture.APPLY);grant(apply)
        val phases=mutableListOf<String>()
        val r=executeForTest(apply){phases.add(it.name)}
        if(r !is BetaKitchenMenuResult.Observed)fail("Prep Apply "+r::class.simpleName+" edges="+phases+" stock="+f.physical()+
            " receipts="+f.receipts()+" journal="+f.prepared())
        return seen(r).also {assertEquals(ConversationPlanReviewState.COMMITTED,it.state);assertNotNull(it.receipt)}
    }
    private fun Fixture.kitchenCommit(id:String,c:BetaKitchenMenuCommand):BetaKitchenMenuDisplay=kitchenOwner().use { o ->
        val a=openKitchen(id,c);o.commit(a,o.approved(a),this)
    }

    @Test fun p01BuyReceivePlanCancelPrepareThenReceiveGlobalRevision() {
        val f=Fixture();val b=f.buy("synthetic-apple" to 5000L).single()
        val money=f.ledger();assertEquals(0L,f.physical());assertEquals(5000L,f.pending())
        f.kitchenCommit("recipe",recipe(ingredient(b.item,2000L)))
        f.kitchenCommit("plan-cancelled",plan("cancelled-meal"))
        f.kitchenCommit("cancel",cancel("cancelled-meal"))
        assertEquals(0L,f.consumed());assertEquals(0L,f.preps());assertEquals(money,f.ledger())
        f.kitchenOwner().use { o -> deniedKitchen(o.perform(f.openKitchen("no-received",prepare(0L,allocation(b,2000L))))) }
        val first=f.stockRequest(b,"receive-first",3000L,0L);val stock=f.receive(first)
        assertEquals(3000L,f.physical());assertEquals(2000L,f.pending())
        f.kitchenOwner().use { o -> deniedKitchen(o.perform(f.openKitchen("cancelled",prepare(1L,allocation(b,2000L),meal="cancelled-meal")))) }
        f.kitchenCommit("plan-live",plan("live-meal"));assertEquals(3000L,f.physical())
        val prep=f.openKitchen("prepare",prepare(1L,allocation(b,2000L),meal="live-meal"))
        val n=f.receipts()
        val committed=f.kitchenOwner().use { o ->
            val approved=o.approved(prep);assertEquals(3000L,f.physical());assertEquals(n,f.receipts())
            o.commit(prep,approved,f)
        }
        assertEquals(1000L,f.physical());assertEquals(2000L,f.pending());assertEquals(1L,f.preps());assertEquals(1L,f.links())
        f.stockOwner().use { o ->
            assertEquals(stock.receipt,seen(o.perform(next(first,stock,BetaStockReceiptGesture.RECOVER,f.workspaceRevision()))).receipt)
            assertEquals(BetaStockReceiptResult.Denied,o.perform(f.stockRequest(b,"stale-receive",2000L,1L)))
        }
        val rest=f.stockRequest(b,"receive-rest",2000L,2L);val r=f.receive(rest)
        assertNotEquals(stock.receipt,r.receipt)
        assertEquals(3000L,f.physical());assertEquals(0L,f.pending());assertEquals(2000L,f.consumed())
        assertEquals(3L,f.count("SELECT revision FROM household_stock_receipt_state WHERE singleton_id=1"))
        assertEquals(3L,f.count("SELECT count(*) FROM (SELECT revision FROM household_stock_receipt UNION SELECT revision FROM household_stock_consumption_event)"))
        f.kitchenOwner().use { o ->
            assertEquals(committed.receipt,seen(o.perform(next(prep,committed,BetaKitchenMenuGesture.RECOVER,f.workspaceRevision()))).receipt)
            assertFalse(o.perform(next(prep,committed,BetaKitchenMenuGesture.APPLY,f.workspaceRevision())) is BetaKitchenMenuResult.Observed)
        }
        val actual=f.household()
        assertEquals(1,actual.stock.consumptions.size);assertEquals(1,actual.kitchen.preparations.size)
        assertEquals(money,f.ledger());assertEquals(n+2L,f.receipts());assertEquals(0L,f.count("SELECT count(*) FROM reality_outbox"))
    }
    private fun Fixture.twoLots():List<Bought> {
        val l=buy("synthetic-apple" to 2000L,"synthetic-rice" to 2000L)
        receive(stockRequest(l[0],"first",2000L,0L));receive(stockRequest(l[1],"second",2000L,1L))
        kitchenCommit("recipe",recipe(ingredient(l[0].item,1000L),ingredient(l[1].item,1000L)))
        assertEquals(4000L,physical());return l
    }
    @Test fun p02TwoLotsLostAckAndCanonicalRecovery() {
        val f=Fixture();val l=f.twoLots();val money=f.ledger();val n=f.receipts()
        val a=f.openKitchen("prep",prepare(2L,allocation(l[0],1000L),allocation(l[1],1000L)))
        lateinit var approved:BetaKitchenMenuDisplay
        f.kitchenOwner().use { o ->
            deniedKitchen(o.perform(f.openKitchen("stale",prepare(1L,allocation(l[0],1000L),allocation(l[1],1000L)))))
            deniedKitchen(o.perform(f.openKitchen("wrong-lot",prepare(2L,allocation(l[0],1000L),
                HouseholdPreparationAllocation(HouseholdRecipeStockItemRef(l[1].item),HouseholdNeedQuantity(1000L,HouseholdNeedUnit.UNIT),HouseholdRecipeSourceRef(l[0].ref))))))
            approved=o.approved(a);val apply=next(a,approved,BetaKitchenMenuGesture.APPLY);o.grant(apply)
            var reached=false
            assertEquals(BetaKitchenMenuResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisKitchenMenuDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}
            });assertTrue(reached);deniedKitchen(o.execute(apply))
        }
        assertEquals(2000L,f.physical());assertEquals(2000L,f.consumed());assertEquals(2L,f.links());assertEquals(n+1L,f.receipts())
        val recovered=f.kitchenOwner().use { o ->
            val done=seen(o.perform(next(a,approved,BetaKitchenMenuGesture.RECOVER,f.workspaceRevision())))
            assertEquals(done.receipt,seen(o.perform(next(a,done,BetaKitchenMenuGesture.RECOVER))).receipt);done
        }
        val foreign=Fixture()
        foreign.kitchenOwner().use { o -> deniedKitchen(o.perform(next(a,recovered,BetaKitchenMenuGesture.RECOVER,foreign.revision))) }
        assertEquals(0L,foreign.receipts());assertEquals(1L,f.preps());assertEquals(n+1L,f.receipts());assertEquals(money,f.ledger())
    }
    @Test fun p03FirstLineRevocationRollsBackBothLots() {
        val f=Fixture();val l=f.twoLots();val money=f.ledger();val n=f.receipts()
        val a=f.openKitchen("prep",prepare(2L,allocation(l[0],1000L),allocation(l[1],1000L)))
        f.kitchenOwner().use { o ->
            val approved=o.approved(a);val apply=next(a,approved,BetaKitchenMenuGesture.APPLY);o.grant(apply)
            var reached=false
            assertEquals(BetaKitchenMenuResult.Unknown,o.executeForTest(apply){
                if(it==BetaGenesisKitchenMenuDev.Edge.AFTER_PREPARATION_LINE && !reached){reached=true;o.revokeHouseholdDev()}
            });assertTrue(reached);deniedKitchen(o.execute(apply))
            assertEquals(BetaKitchenMenuResult.Unknown,o.perform(next(a,approved,BetaKitchenMenuGesture.RECOVER,f.workspaceRevision())))
        }
        assertEquals(4000L,f.physical());assertEquals(0L,f.consumed());assertEquals(0L,f.links());assertEquals(0L,f.preps())
        assertEquals(n,f.receipts());assertEquals(money,f.ledger())
    }
    @Test fun p04FinalCommitRevocationAndIndependentLifecycle() {
        val f=Fixture();val b=f.buy("synthetic-apple" to 2000L).single()
        f.receive(f.stockRequest(b,"stock",2000L,0L));f.kitchenCommit("recipe",recipe(ingredient(b.item,1000L)))
        val money=f.ledger();val n=f.receipts()
        val a=f.openKitchen("prep",prepare(1L,allocation(b,1000L)))
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var c:FaroV5BetaAndroidKitchenMenuAuthority
            scenario.onActivity {c=FaroV5BetaAndroidKitchenMenuAuthority.openDev(it,f.req,f.gate);c.confirmWorkspace(a);c.confirmHousehold(a)}
            scenario.moveToState(Lifecycle.State.CREATED);deniedKitchen(c.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);deniedKitchen(c.execute(a))
            scenario.onActivity {c.confirmWorkspace(a);c.confirmHousehold(a)}
            scenario.recreate();deniedKitchen(c.execute(a))
        }
        f.kitchenOwner().use { o ->
            o.confirmWorkspaceGestureDev(a);deniedKitchen(o.execute(a));o.revokeWorkspaceDev()
            o.confirmHouseholdGestureDev(a);deniedKitchen(o.execute(a));o.revokeHouseholdDev()
            val approved=o.approved(a);val apply=next(a,approved,BetaKitchenMenuGesture.APPLY);o.grant(apply)
            var reached=false
            assertEquals(BetaKitchenMenuResult.Unknown,o.executeForTest(apply){
                if(it==BetaGenesisKitchenMenuDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeWorkspaceDev()}
            });assertTrue(reached)
            assertEquals(BetaKitchenMenuResult.Unknown,o.perform(next(a,approved,BetaKitchenMenuGesture.RECOVER,f.workspaceRevision())))
        }
        assertEquals(2000L,f.physical());assertEquals(0L,f.consumed());assertEquals(0L,f.preps());assertEquals(n,f.receipts());assertEquals(money,f.ledger())
    }
}
