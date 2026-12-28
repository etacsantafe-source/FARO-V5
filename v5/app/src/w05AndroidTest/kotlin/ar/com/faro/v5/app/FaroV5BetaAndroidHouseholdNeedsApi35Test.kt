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

import ar.com.faro.v5.owner.household.spi.HouseholdNeedFields

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidHouseholdNeedsApi35Test {
    private val app:Context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val chat=ConversationId("beta-needs-chat")
    private val name=HouseholdNeedName("Arroz DEV")
    private val edited=HouseholdNeedName("Arroz integral DEV")
    private fun fields(n:HouseholdNeedName=name)=HouseholdNeedFields(n,HouseholdNeedQuantity(2000L,HouseholdNeedUnit.UNIT),
        HouseholdNeedPriority.HIGH,null)
    private fun observed(r:BetaHouseholdNeedsResult):BetaHouseholdNeedsDisplay {
        assertTrue("Expected exact observed: "+r::class.simpleName,r is BetaHouseholdNeedsResult.Observed)
        return (r as BetaHouseholdNeedsResult.Observed).display
    }
    private fun denied(r:BetaHouseholdNeedsResult)=assertEquals(BetaHouseholdNeedsResult.Denied,r)
    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-needs"),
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
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-needs-chat"))
                o.confirmLocalMutationDev(c)
                (o.execute(c) as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val root get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req).expectedRoot
        val file get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory.resolve("reality.db")
        fun owner()=BetaGenesisHouseholdNeedsDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun count(sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(file.toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use{c->check(c.moveToFirst());c.getLong(0)}
            }
        }
        fun row(id:HouseholdNeedId):List<String>?=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(file.toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery("SELECT name,status,revision FROM household_need WHERE need_id=?",arrayOf(id.value)).use { c ->
                    if(!c.moveToFirst())null else listOf(c.getString(0),c.getString(1),c.getLong(2).toString()).also { check(!c.moveToNext()) }
                }
            }
        }
        fun receipts()=count("SELECT count(*) FROM execution_receipt")
        fun committed()=count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
        fun prepared()=count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'")
        fun needs()=count("SELECT count(*) FROM household_need")
        fun listRevision()=count("SELECT revision FROM household_need_state WHERE singleton_id=1")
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

    private fun open(id:String,op:HouseholdNeedReviewAction,request:HouseholdNeedReviewRequest,f:Fixture)=
        BetaHouseholdNeedsAction(id,chat,op,BetaHouseholdNeedsGesture.OPEN_REVIEW,f.ws(),f.listRevision(),request)
    private fun next(a:BetaHouseholdNeedsAction,d:BetaHouseholdNeedsDisplay,g:BetaHouseholdNeedsGesture,rev:Long=d.workspaceRevision)=
        a.copy(gesture=g,expectedWorkspaceRevision=rev,request=null,payload=d.payload,reviewContext=d.context)
    private fun BetaGenesisHouseholdNeedsDev.grant(a:BetaHouseholdNeedsAction) {
        confirmWorkspaceGestureDev(a);confirmHouseholdGestureDev(a)
    }
    private fun BetaGenesisHouseholdNeedsDev.perform(a:BetaHouseholdNeedsAction):BetaHouseholdNeedsResult { grant(a);return execute(a) }
    private fun BetaGenesisHouseholdNeedsDev.approved(a:BetaHouseholdNeedsAction):BetaHouseholdNeedsDisplay {
        val p=observed(perform(a));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val d=observed(perform(next(a,p,BetaHouseholdNeedsGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED,d.state);assertNull(d.receipt)
        return d
    }
    private fun BetaGenesisHouseholdNeedsDev.commit(a:BetaHouseholdNeedsAction,f:Fixture):BetaHouseholdNeedsDisplay {
        val d=approved(a);val apply=next(a,d,BetaHouseholdNeedsGesture.APPLY)
        grant(apply);val edges=mutableListOf<BetaGenesisHouseholdNeedsDev.Edge>()
        val result=executeForTest(apply){edges.add(it)}
        if(result !is BetaHouseholdNeedsResult.Observed)fail("Apply "+result+" edges="+edges+
            " prepared="+f.prepared()+" committed="+f.committed()+" receipts="+f.receipts())
        val r=observed(result);assertEquals(ConversationPlanReviewState.COMMITTED,r.state);assertNotNull(r.receipt)
        return r
    }

    @Test fun n01GroupedCrudOriginalReceiptsAcrossLaterMutations() {
        val f=Fixture();val before=f.readHousehold();val money=f.ledger()
        val rev=f.listRevision();val count=f.needs()
        val results=mutableListOf<Pair<BetaHouseholdNeedsAction,BetaHouseholdNeedsDisplay>>()
        f.owner().use { o ->
            val a=open("add",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
            denied(o.execute(a));o.confirmWorkspaceGestureDev(a);denied(o.execute(a))
            val first=o.commit(a,f);results.add(a to first)
            assertEquals(count+1,f.needs());assertEquals(rev+1,f.listRevision())
            val add=checkNotNull(HouseholdNeedReview.decode(first.payload))
            assertEquals(name,add.after?.name);assertEquals(HouseholdNeedStatus.OPEN,add.after?.status)
            assertEquals(listOf(name.value,"OPEN",(rev+1).toString()),f.row(add.targetId))
            val b=open("edit",HouseholdNeedReviewAction.UPDATE,HouseholdNeedReviewRequest.Edit(name,fields(edited)),f)
            val second=o.commit(b,f);results.add(b to second)
            assertEquals(add.targetId,HouseholdNeedReview.decode(second.payload)?.targetId)
            assertEquals(listOf(edited.value,"OPEN",(rev+2).toString()),f.row(add.targetId))
            val c=open("complete",HouseholdNeedReviewAction.COMPLETE,HouseholdNeedReviewRequest.Complete(edited),f)
            val third=o.commit(c,f);results.add(c to third)
            assertEquals(HouseholdNeedStatus.COMPLETED,HouseholdNeedReview.decode(third.payload)?.after?.status)
            assertEquals(listOf(edited.value,"COMPLETED",(rev+3).toString()),f.row(add.targetId))
            val d=open("remove",HouseholdNeedReviewAction.REMOVE,HouseholdNeedReviewRequest.Remove(edited),f)
            val fourth=o.commit(d,f);results.add(d to fourth)
            assertEquals(count,f.needs());assertEquals(rev+4,f.listRevision());assertNull(f.row(add.targetId))
            assertEquals(4L,f.committed());assertEquals(4L,f.receipts())
        }
        f.owner().use { o -> results.forEach { (a,d) ->
            assertEquals(d.receipt,observed(o.perform(next(a,d,BetaHouseholdNeedsGesture.RECOVER,f.ws()))).receipt)
            assertFalse(o.perform(next(a,d,BetaHouseholdNeedsGesture.APPLY,f.ws())) is BetaHouseholdNeedsResult.Observed)
        } }
        assertEquals(4,results.map{it.second.receipt}.toSet().size)
        assertEquals(4L,f.receipts());assertEquals(4L,f.committed())
        assertEquals(before.stock,f.readHousehold().stock);assertEquals(before.kitchen,f.readHousehold().kitchen);assertEquals(money,f.ledger())
    }

    @Test fun n02StaleDuplicateAmbiguousAndWrongGrant() {
        val f=Fixture()
        f.owner().use { o ->
            val a=open("one",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
            val pending=observed(o.perform(a));assertEquals(0L,f.receipts())
            denied(o.perform(a.copy(expectedWorkspaceRevision=f.ws())))
            val approve=next(a,pending,BetaHouseholdNeedsGesture.APPROVE)
            val otherChat=ConversationId("foreign-chat")
            denied(o.perform(approve.copy(chat=otherChat,reviewContext=pending.context.copy(conversationId=otherChat))))
            val original=checkNotNull(HouseholdNeedReview.decode(pending.payload))
            val altered=(HouseholdNeedReview.propose(original.generation,ar.com.faro.v5.owner.household.spi.HouseholdNeedsSnapshot(
                original.expectedRevision,emptyList()),HouseholdNeedReviewRequest.Add(fields(edited)),"changed-request") as HouseholdNeedReviewResult.Ready).review
            denied(o.perform(approve.copy(payload=altered.payload)))
            val first=observed(o.perform(approve))
            val b=open("two",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
            o.commit(b,f)
            denied(o.perform(next(a,first,BetaHouseholdNeedsGesture.APPLY,f.ws())))
            val c=open("three",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
            val d=c.copy(requestId="other")
            o.confirmWorkspaceGestureDev(c);o.confirmHouseholdGestureDev(d);denied(o.execute(c))
            o.commit(c,f)
            denied(o.perform(open("ambiguous",HouseholdNeedReviewAction.REMOVE,HouseholdNeedReviewRequest.Remove(name),f)))
            assertEquals(2L,f.receipts());assertEquals(2L,f.committed())
        }
    }

    @Test fun n03LateRevocationAndUnknownNoReplay() {
        val f=Fixture();val rev=f.listRevision();val count=f.needs()
        f.owner().use { o ->
            val a=open("late",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
            val d=o.approved(a);val apply=next(a,d,BetaHouseholdNeedsGesture.APPLY)
            o.grant(apply);o.foregroundLostDev();o.foregroundEnteredDev();denied(o.execute(apply))
            o.grant(apply);var reached=false
            assertEquals(BetaHouseholdNeedsResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisHouseholdNeedsDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeHouseholdDev()}
            });assertTrue(reached)
            assertEquals(0L,f.receipts());assertEquals(0L,f.committed());assertEquals(count,f.needs());assertEquals(rev,f.listRevision())
            assertFalse(o.perform(apply.copy(expectedWorkspaceRevision=f.ws())) is BetaHouseholdNeedsResult.Observed)
            assertFalse(o.perform(next(a,d,BetaHouseholdNeedsGesture.RECOVER,f.ws())) is BetaHouseholdNeedsResult.Observed)
            assertEquals(0L,f.receipts());assertEquals(rev,f.listRevision())
        }
    }

    @Test fun n04LostAckReopenWrongRootAndExactRecovery() {
        val f=Fixture();val a=open("lost",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
        lateinit var d:BetaHouseholdNeedsDisplay
        f.owner().use { o ->
            d=o.approved(a);val apply=next(a,d,BetaHouseholdNeedsGesture.APPLY);o.grant(apply)
            var reached=false
            assertEquals(BetaHouseholdNeedsResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisHouseholdNeedsDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}
            });assertTrue(reached);denied(o.execute(apply))
        }
        assertEquals(1L,f.receipts());val receipt=f.owner().use { o ->
            val result=observed(o.perform(next(a,d,BetaHouseholdNeedsGesture.RECOVER,f.ws())))
            assertEquals(result.receipt,observed(o.perform(next(a,result,BetaHouseholdNeedsGesture.RECOVER))).receipt)
            result.receipt
        }
        assertNotNull(receipt)
        val foreign=Fixture();foreign.owner().use { o -> denied(o.perform(next(a,d,BetaHouseholdNeedsGesture.RECOVER,foreign.ws()))) }
        assertEquals(0L,foreign.receipts());assertEquals(1L,f.receipts());assertEquals(1L,f.committed())
    }

    @Test fun n05ActivityAndIndependentOwnerScopes() {
        val f=Fixture();val a=open("focus",HouseholdNeedReviewAction.ADD,HouseholdNeedReviewRequest.Add(fields()),f)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var owner:FaroV5BetaAndroidHouseholdNeedsAuthority
            scenario.onActivity { owner=FaroV5BetaAndroidHouseholdNeedsAuthority.openDev(it,f.req,f.gate);owner.confirmWorkspace(a);owner.confirmHousehold(a) }
            scenario.moveToState(Lifecycle.State.CREATED);denied(owner.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);denied(owner.execute(a))
            scenario.onActivity { owner.confirmWorkspace(a);owner.confirmHousehold(a) }
            scenario.recreate();denied(owner.execute(a))
        }
        assertEquals(0L,f.receipts())
        BetaGenesisReadGrantOwner.openAndroidDev(f.proof(),f.gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,o.household())
        }
    }
}
