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
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.store.reality.*
import ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot
import ar.com.faro.v5.workspace.BetaWorkspaceIntent
import ar.com.faro.v5.workspace.BetaWorkspaceContext
import ar.com.faro.v5.workspace.BetaWorkspaceMutationResult
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidKitchenMenuApi35Test {
    private val app:Context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val chat=ConversationId("beta-c4g1-chat")
    private val recipeId=HouseholdRecipeId("beta-menu-recipe")
    private fun recipe(rev:Long=0L,title:String="Arroz DEV")=HouseholdRecipe(recipeId,title,2,listOf(
        HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("arroz"),HouseholdNeedQuantity(1000L,HouseholdNeedUnit.UNIT))
    ),rev)
    private fun save(rev:Long=0L,title:String="Arroz DEV")=BetaKitchenMenuCommand.Save(recipe(rev,title))
    private fun plan(recipeRevision:Long)=BetaKitchenMenuCommand.Change(HouseholdKitchenLifecycleChange(
        HouseholdKitchenLifecycleAction.PLAN_MEAL,"beta-meal",0L,recipeId,recipeRevision,
        LocalDate.now(ZoneOffset.UTC).plusDays(2).toEpochDay(),2))
    private fun cancel()=BetaKitchenMenuCommand.Change(HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL,"beta-meal",1L))
    private fun delete(rev:Long)=BetaKitchenMenuCommand.Change(HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.DELETE_RECIPE,recipeId.value,rev))
    private fun observed(r:BetaKitchenMenuResult):BetaKitchenMenuDisplay {
        assertTrue("expected exact Review or COMMITTED, got "+r::class.simpleName,r is BetaKitchenMenuResult.Observed)
        return (r as BetaKitchenMenuResult.Observed).display
    }
    private fun denied(r:BetaKitchenMenuResult)=assertEquals(BetaKitchenMenuResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-c4g1"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        val revision:Long
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
            revision=BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-c4g1-chat"))
                o.confirmLocalMutationDev(c)
                (o.execute(c) as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val root get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req).expectedRoot
        val file get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory.resolve("reality.db")
        fun owner()=BetaGenesisKitchenMenuDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun count(sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(file.toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use{c->check(c.moveToFirst());c.getLong(0)}
            }
        }
        fun receipts()=count("SELECT count(*) FROM execution_receipt")
        fun committed()=count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
        fun prepared()=count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'")
        fun recipeEvents()=count("SELECT count(*) FROM household_kitchen_recipe_revision")
        fun mealEvents()=count("SELECT count(*) FROM household_kitchen_meal_event")
        fun readHousehold():RealityHousehold16PlanningSnapshot=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ,60_000L)
            (o.household() as BetaGenesisReadResult.Available<RealityHousehold16PlanningSnapshot>).value
        }
        fun ledger():FinanceSnapshot=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
            (o.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
        fun ws():Long=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000L)
            (o.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value.revision
        }
    }
    private fun open(id:String,command:BetaKitchenMenuCommand,rev:Long)=BetaKitchenMenuAction(id,chat,command,BetaKitchenMenuGesture.OPEN_REVIEW,rev)
    private fun next(a:BetaKitchenMenuAction,d:BetaKitchenMenuDisplay,g:BetaKitchenMenuGesture,rev:Long=d.workspaceRevision)=
        a.copy(gesture=g,expectedWorkspaceRevision=rev,reviewContext=d.context)
    private fun BetaGenesisKitchenMenuDev.grant(a:BetaKitchenMenuAction){confirmWorkspaceGestureDev(a);confirmHouseholdGestureDev(a)}
    private fun BetaGenesisKitchenMenuDev.perform(a:BetaKitchenMenuAction):BetaKitchenMenuResult {grant(a);return execute(a)}
    private fun BetaGenesisKitchenMenuDev.approved(a:BetaKitchenMenuAction):BetaKitchenMenuDisplay {
        val p=observed(perform(a));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val approved=observed(perform(next(a,p,BetaKitchenMenuGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED,approved.state);assertNull(approved.receipt)
        return approved
    }
    private fun BetaGenesisKitchenMenuDev.commit(a:BetaKitchenMenuAction,d:BetaKitchenMenuDisplay,f:Fixture):BetaKitchenMenuDisplay {
        val apply=next(a,d,BetaKitchenMenuGesture.APPLY)
        grant(apply);val edges=mutableListOf<BetaGenesisKitchenMenuDev.Edge>()
        val r=executeForTest(apply){edges.add(it)}
        if(r !is BetaKitchenMenuResult.Observed)fail("Apply result "+r::class.simpleName+" edges="+edges+
            " prepared="+f.prepared()+" committed="+f.committed()+" receipts="+f.receipts())
        val result=observed(r)
        assertEquals(ConversationPlanReviewState.COMMITTED,result.state);assertNotNull(result.receipt)
        return result
    }

    @Test fun k01RecipeCreateEditExactReviewAndReceipt() {
        val f=Fixture();val before=f.readHousehold();val money=f.ledger()
        f.owner().use{ o ->
            val a=open("save",save(),f.revision);denied(o.execute(a))
            o.confirmWorkspaceGestureDev(a);denied(o.execute(a))
            val p=observed(o.perform(a))
            assertEquals(0L,f.recipeEvents());assertEquals(0L,f.receipts())
            assertFalse(o.perform(next(a,p,BetaKitchenMenuGesture.APPLY)) is BetaKitchenMenuResult.Observed)
            val approved=observed(o.perform(next(a,p,BetaKitchenMenuGesture.APPROVE)))
            assertEquals(0L,f.recipeEvents());assertEquals(0L,f.receipts())
            val r=o.commit(a,approved,f)
            val b=open("edit",save(1,"Arroz editado"),r.workspaceRevision)
            val r2=o.commit(b,o.approved(b),f)
            assertNotEquals(r.receipt,r2.receipt)
            assertEquals(r2.receipt,observed(o.perform(next(b,r2,BetaKitchenMenuGesture.RECOVER))).receipt)
            assertFalse(o.perform(next(b,r2,BetaKitchenMenuGesture.APPLY)) is BetaKitchenMenuResult.Observed)
        }
        val after=f.readHousehold();assertEquals(2L,f.receipts());assertEquals(2L,f.committed())
        assertEquals(2,after.kitchen.recipes.size);assertEquals("Arroz editado",after.kitchen.recipes.maxBy{it.revision}.title)
        assertEquals(before.stock,after.stock);assertEquals(money,f.ledger())
    }
    @Test fun k02MenuPlanCancelAndDeleteDependency() {
        val f=Fixture()
        f.owner().use{ o->
            val a=open("save",save(),f.revision);val r=o.commit(a,o.approved(a),f)
            val b=open("plan",plan(1),r.workspaceRevision);val menu=o.commit(b,o.approved(b),f)
            denied(o.perform(open("blocked-delete",delete(1),menu.workspaceRevision)))
            val c=open("cancel",cancel(),menu.workspaceRevision);val cancelled=o.commit(c,o.approved(c),f)
            val d=open("delete",delete(1),cancelled.workspaceRevision);val removed=o.commit(d,o.approved(d),f)
            assertEquals(removed.receipt,observed(o.perform(next(d,removed,BetaKitchenMenuGesture.RECOVER))).receipt)
        }
        val h=f.readHousehold()
        assertEquals(listOf(KitchenMealChange.PLAN,KitchenMealChange.CANCEL),h.kitchen.meals.sortedBy{it.revision}.map{it.type})
        assertEquals(KitchenRecipeChange.DELETE,h.kitchen.recipes.maxBy{it.revision}.type)
        assertEquals(4L,f.receipts());assertEquals(4L,f.committed())
    }
    @Test fun k03ChangedPayloadAndLateRevocationFailClosed() {
        val f=Fixture()
        f.owner().use{o->
            val a=open("save",save(),f.revision)
            val p=observed(o.perform(a));val approve=next(a,p,BetaKitchenMenuGesture.APPROVE)
            denied(o.perform(approve.copy(command=save(title="changed"))))
            denied(o.perform(approve.copy(expectedWorkspaceRevision=p.workspaceRevision+1)))
            val d=observed(o.perform(approve))
            val apply=next(a,d,BetaKitchenMenuGesture.APPLY)
            o.confirmHouseholdGestureDev(apply);o.confirmWorkspaceGestureDev(apply);o.foregroundLostDev();o.foregroundEnteredDev()
            denied(o.execute(apply));assertEquals(0L,f.prepared())
            o.grant(apply);var reached=false
            val result=o.executeForTest(apply){if(it==BetaGenesisKitchenMenuDev.Edge.BEFORE_REALITY_COMMIT){
                reached=true;o.revokeHouseholdDev()
            }}
            assertTrue(reached);assertEquals(BetaKitchenMenuResult.Unknown,result)
            assertEquals(0L,f.receipts());assertEquals(0L,f.committed());assertEquals(0L,f.recipeEvents())
            assertFalse(o.perform(apply.copy(expectedWorkspaceRevision=f.ws())) is BetaKitchenMenuResult.Observed)
            assertFalse(o.perform(next(a,d,BetaKitchenMenuGesture.RECOVER,rev=f.ws())) is BetaKitchenMenuResult.Observed)
            assertEquals(0L,f.recipeEvents())
        }
    }
    @Test fun k04LostAckReopenExactReceiptNoReplayAndForeignRoot() {
        val f=Fixture();val a=open("save",save(),f.revision);lateinit var approved:BetaKitchenMenuDisplay
        f.owner().use{o->
            approved=o.approved(a);val apply=next(a,approved,BetaKitchenMenuGesture.APPLY)
            o.grant(apply);var reached=false
            assertEquals(BetaKitchenMenuResult.Unknown,o.executeForTest(apply){
                if(it==BetaGenesisKitchenMenuDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}
            });assertTrue(reached);denied(o.execute(apply))
        }
        assertEquals(1L,f.receipts());assertEquals(1L,f.recipeEvents())
        val r=f.owner().use{o->
            val result=observed(o.perform(next(a,approved,BetaKitchenMenuGesture.RECOVER,rev=f.ws())))
            assertNotNull(result.receipt)
            assertEquals(result.receipt,observed(o.perform(next(a,result,BetaKitchenMenuGesture.RECOVER))).receipt)
            result
        }
        val foreign=Fixture()
        foreign.owner().use{o->denied(o.perform(next(a,r,BetaKitchenMenuGesture.RECOVER,rev=foreign.revision)))}
        assertEquals(0L,foreign.receipts());assertEquals(1L,f.receipts());assertEquals(1L,f.recipeEvents())
    }
    @Test fun k05LifecycleAndReadScopesIndependentNoStockOrInternet() {
        val f=Fixture();val a=open("save",save(),f.revision)
        val before=f.readHousehold();val ledger=f.ledger()
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use{scenario->
            lateinit var controller:FaroV5BetaAndroidKitchenMenuAuthority
            scenario.onActivity{
                controller=FaroV5BetaAndroidKitchenMenuAuthority.openDev(it,f.req,f.gate)
                controller.confirmWorkspace(a);controller.confirmHousehold(a)
            }
            scenario.moveToState(Lifecycle.State.CREATED);denied(controller.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);denied(controller.execute(a))
            scenario.onActivity{controller.confirmWorkspace(a);controller.confirmHousehold(a)}
            scenario.recreate();denied(controller.execute(a))
        }
        assertEquals(0L,f.receipts())
        f.owner().use{o->o.commit(a,o.approved(a),f)}
        BetaGenesisReadGrantOwner.openAndroidDev(f.proof(),f.gate).use{o->
            o.foregroundEnteredDev();assertEquals(BetaGenesisReadResult.Denied,o.household())
            o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,o.household())
            assertEquals(ledger,(o.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value)
            o.confirmLocalReadDev(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ,60_000L)
            val h=(o.household() as BetaGenesisReadResult.Available<RealityHousehold16PlanningSnapshot>).value
            assertEquals(1,h.kitchen.recipes.size);assertEquals(before.stock,h.stock)
            o.revokeDev(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ)
            assertEquals(BetaGenesisReadResult.Denied,o.household())
        }
        assertEquals(1L,f.receipts());assertEquals(1L,f.recipeEvents())
    }
}
