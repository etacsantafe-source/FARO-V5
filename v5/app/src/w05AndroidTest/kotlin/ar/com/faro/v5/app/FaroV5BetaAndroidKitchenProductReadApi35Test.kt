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
import ar.com.faro.v5.generation.FaroV5StockCoverage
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
class FaroV5BetaAndroidKitchenProductReadApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-kitchen-product-read-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-kitchen-product-read-cash"),
        FinanceAccountDisplayName.of("Caja beta"), FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val date = System.currentTimeMillis() - 1000L
    private fun display(r: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Authentic review/result expected; actual " + r::class.simpleName, r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun denied(r: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-kitchen-product-read"),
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
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-kitchen-product-read-chat"))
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


    private val scope=BetaGenesisReadScope.KITCHEN_PRODUCT_READ
    private val day=LocalDate.now(ZoneOffset.UTC).toEpochDay()
    private fun <T> value(r:BetaGenesisReadResult<T>):T {
        assertTrue("Expected authorized Kitchen cut: "+r::class.simpleName,r is BetaGenesisReadResult.Available<*>)
        return (r as BetaGenesisReadResult.Available<T>).value
    }
    private fun Fixture.controller(s:ActivityScenario<FaroV5V2CoreDevActivity>):FaroV5BetaAndroidReadAuthority {
        lateinit var c:FaroV5BetaAndroidReadAuthority
        s.onActivity { c=FaroV5BetaAndroidReadAuthority.openDev(it,req,gate) }
        return c
    }
    private fun confirm(s:ActivityScenario<FaroV5V2CoreDevActivity>,c:FaroV5BetaAndroidReadAuthority)=
        s.onActivity { c.confirmLocalRead(scope,60_000L) }
    private fun Fixture.reader()=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).also{it.foregroundEnteredDev()}
    private fun Fixture.counts()=listOf(receipts(),committed(),prepared(),received(),consumed(),pending(),preps(),links(),
        count("SELECT count(*) FROM household_kitchen_recipe_revision"),count("SELECT count(*) FROM household_kitchen_meal_event"),
        count("SELECT count(*) FROM reality_outbox"))

    @Test fun k01AuthenticatedEmptyIndependentGrantAndLifecycle() {
        val f=Fixture();val before=f.counts()
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
            scenario.onActivity {
                c.confirmLocalRead(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ,60_000L)
                c.confirmLocalRead(BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ,60_000L)
                c.confirmLocalRead(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
                c.confirmLocalRead(BetaGenesisReadScope.WORKSPACE_READ,60_000L)
                c.confirmFinanceProductRead(account.currency,ZoneOffset.UTC,60_000L)
            }
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
            scenario.onActivity {
                for(s in listOf(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ,BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ,
                    BetaGenesisReadScope.FINANCE_LEDGER_READ,BetaGenesisReadScope.WORKSPACE_READ,BetaGenesisReadScope.FINANCE_PRODUCT_READ))c.revoke(s)
            }
            confirm(scenario,c)
            val empty=value(c.kitchenProduct(day,day+6))
            assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED,empty.coverage)
            assertEquals(f.req.descriptor.generationId,empty.pointer.generationId)
            assertTrue(empty.menus.isEmpty() && empty.ingredients.isEmpty() && empty.recipes.isEmpty() &&
                empty.stock.isEmpty() && empty.prepared.isEmpty())
            assertEquals(BetaGenesisReadResult.Unavailable,c.kitchenProduct(day+2,day))
            assertEquals(BetaGenesisReadResult.Unavailable,c.kitchenProduct(day,day+31))
            assertEquals(BetaGenesisReadResult.Denied,c.smartCompra())
            assertEquals(BetaGenesisReadResult.Denied,c.household())
            assertEquals(BetaGenesisReadResult.Denied,c.finance())
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProductForTest(day,day+6){scenario.onActivity{c.revoke(scope)}})
            confirm(scenario,c);scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
            confirm(scenario,c);scenario.recreate()
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
            assertEquals(BetaGenesisReadResult.Denied,f.controller(scenario).kitchenProduct(day,day+6))
        }
        assertEquals(before,f.counts())
    }

    @Test fun k02NativePlanKnownShortageReceiptPreparationCancelNoReadWrites() {
        val f=Fixture();val b=f.buy("synthetic-apple" to 5000L).single()
        val money=f.ledger()
        val recipe=f.kitchenCommit("product-recipe",recipe(ingredient(b.item,2000L)))
        val plan=f.kitchenCommit("product-plan",plan("product-meal"))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            fun observe(from:Long=day,to:Long=day+6):FaroV5BetaKitchenProductRead {
                val before=f.counts();val native=f.household();val rev=f.workspaceRevision()
                confirm(scenario,c);val result=value(c.kitchenProduct(from,to))
                assertEquals(before,f.counts());assertEquals(native,f.household())
                assertEquals(rev,f.workspaceRevision());assertEquals(money,f.ledger())
                scenario.onActivity { c.revoke(scope) }
                return result
            }
            val first=observe()
            assertEquals(FaroV5StockCoverage.READY,first.coverage)
            assertEquals("product-meal",first.menus.single().mealRef)
            val actualDay=first.menus.single().day
            assertEquals("Preparación DEV",first.recipes.single().title)
            val deficit=first.ingredients.single()
            assertEquals(b.item,deficit.item);assertEquals(2000L,deficit.required)
            assertEquals(0L,deficit.available);assertEquals(2000L,deficit.missing);assertEquals(5000L,deficit.pendingReceipt)
            assertTrue(observe(actualDay-1,actualDay-1).menus.isEmpty())
            assertEquals("product-meal",observe(actualDay,actualDay).menus.single().mealRef)
            val receipt=f.receive(f.stockRequest(b,"product-receipt",3000L,0L))
            val supplied=observe()
            assertEquals(first.pointer,supplied.pointer);assertTrue(supplied.asOfMs>=first.asOfMs)
            assertEquals(3000L,supplied.ingredients.single().available)
            assertEquals(0L,supplied.ingredients.single().missing)
            assertEquals(2000L,supplied.ingredients.single().pendingReceipt)
            assertEquals(2000L,first.ingredients.single().missing)
            val prep=f.kitchenCommit("product-prepared",prepare(1L,allocation(b,2000L),meal="product-meal"))
            val prepared=observe()
            assertEquals(1000L,prepared.stock.single().physicalThousandths)
            assertEquals(2000L,prepared.stock.single().pendingReceiptThousandths)
            val nativePrep=f.household().kitchen.preparations.single()
            assertEquals(nativePrep.eventRef,prepared.prepared.single().preparationRef)
            assertEquals(nativePrep.transactionRef,prepared.prepared.single().preparationReceipt)
            assertEquals("Preparación DEV",prepared.prepared.single().title)
            // Cancel only a new plan; prior actual preparation remains authentic.
            val second=f.kitchenCommit("product-second",plan("product-cancelled"))
            val cancelled=f.kitchenCommit("product-cancel",cancel("product-cancelled"))
            val final=observe()
            assertTrue(final.menus.none { it.mealRef=="product-cancelled" })
            assertEquals(prepared.prepared,final.prepared)
            assertEquals(prepared.stock,final.stock)
            val receiptIds = listOf(
                checkNotNull(recipe.receipt).receiptId, checkNotNull(plan.receipt).receiptId,
                checkNotNull(receipt.receipt).receiptId, checkNotNull(prep.receipt).receiptId,
                checkNotNull(second.receipt).receiptId, checkNotNull(cancelled.receipt).receiptId)
            assertEquals(6, receiptIds.toSet().size)
            assertEquals(0L,f.prepared());assertEquals(1L,f.preps())
        }
    }

    @Test fun k03ForeignCutNativeRevocationAndUnavailableNotShortage() {
        val f=Fixture();val g=Fixture()
        f.reader().use { a ->
            a.confirmLocalReadDev(scope,60_000L)
            val cut=value(a.kitchenProductCut())
            assertEquals(Unit,value(a.validateKitchenProduct(cut)))
            f.reader().use { b ->
                b.confirmLocalReadDev(scope,60_000L);assertEquals(BetaGenesisReadResult.Denied,b.validateKitchenProduct(cut))
            }
            g.reader().use { b ->
                b.confirmLocalReadDev(scope,60_000L);assertEquals(BetaGenesisReadResult.Denied,b.validateKitchenProduct(cut))
            }
            a.foregroundLostDev();a.foregroundEnteredDev();a.confirmLocalReadDev(scope,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,a.validateKitchenProduct(cut))
            assertEquals(BetaGenesisReadResult.Denied,a.kitchenProductCutForTest{edge->
                if(edge==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY)a.revokeDev(scope)
            })
            a.confirmLocalReadDev(scope,1L);Thread.sleep(20);assertEquals(BetaGenesisReadResult.Denied,a.kitchenProductCut())
        }
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario);confirm(scenario,c)
            val phase=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,f.req).anchor.resolve(BetaGenesisMaterialAdmission.RECORD)
            Files.move(phase,phase.resolveSibling("removed-kitchen-product-phase"))
            assertEquals(BetaGenesisReadResult.Unavailable,c.kitchenProduct(day,day+6))
            assertEquals(BetaGenesisReadResult.Denied,c.kitchenProduct(day,day+6))
        }
    }
}
