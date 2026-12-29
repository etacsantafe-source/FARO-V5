@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.delivery.api.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.owner.reminders.api.*
import ar.com.faro.v5.store.auxiliary.S4W03NoticeAttentionReceiptV4Result
import ar.com.faro.v5.workspace.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidReminderNoticeApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat=ConversationId("reminder-chat")
    private val date=LocalDate.of(2027,1,1)
    private val start=java.time.Instant.parse("2027-01-01T00:00:00Z").toEpochMilli()
    private val day=86_400_000L
    private fun rule(link:String?=null)=ReminderRule(ReminderRuleId.of("rule-r3"),"Reminder DEV","UTC",date,
        LocalTime.MIDNIGHT,ReminderRecurrence.DAILY,true,link,100L)
    private fun display(r:BetaPlanningResult):BetaPlanningDisplay {
        assertTrue("Planning "+r::class.simpleName,r is BetaPlanningResult.Observed)
        return (r as BetaPlanningResult.Observed).display
    }
    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-reminder"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        var context=BetaWorkspaceContext(0L,null)
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                val intent=BetaWorkspaceIntent.Create(context,chat,100L,IdempotencyKey("create-reminder-chat"))
                w.confirmLocalMutationDev(intent)
                val result=w.execute(intent) as BetaWorkspaceMutationResult.Committed
                context=BetaWorkspaceContext(result.receipt.currentRevision,chat)
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val root get()=BetaReminderNoticeRoot(req.installationId,req.descriptor.generationId.value)
        val fsRoot get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req).expectedRoot
        val stage get()=FileStorageGenerationLayout(fsRoot).requireStaged(req.descriptor.generationId).directory
        fun count(file:String,sql:String):Long=FileDevRootLease.acquireExisting(fsRoot,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve(file).toString(),null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) }
            }
        }
        fun planning()=BetaGenesisPlanningCreateDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun notice()=BetaGenesisReminderNoticeDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun mutate(change:S4W03ReminderChange,revision:Long,links:Set<String> = emptySet()):ExecutionReceipt {
            val i=BetaPlanningCreateIntent.Reminder("req-r-$revision",chat,S4W03ReminderIntent(revision,change))
            return executePlan(i,links)
        }
        fun executePlan(i:BetaPlanningCreateIntent,links:Set<String> = emptySet()):ExecutionReceipt {
            planning().use { o ->
                fun perform(a:BetaPlanningAction):BetaPlanningDisplay {
                    o.confirmWorkspaceGestureDev(a)
                    links.forEach { o.confirmReminderMatterLinkDev(a,it) }
                    if(a.requiresOwner) {
                        if(i.isMatter)o.confirmMatterGestureDev(a) else o.confirmReminderGestureDev(a)
                    }
                    return display(o.execute(a))
                }
                val r=perform(BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,context.revision))
                assertEquals(ConversationPlanReviewState.PENDING,r.state)
                val a=perform(BetaPlanningAction(i,BetaPlanningGesture.APPROVE,r.workspaceRevision,r.context))
                assertEquals(ConversationPlanReviewState.APPROVED,a.state)
                val d=perform(BetaPlanningAction(i,BetaPlanningGesture.APPLY,a.workspaceRevision,a.context))
                assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
                context=BetaWorkspaceContext(d.workspaceRevision,chat)
                return checkNotNull(d.receipt)
            }
        }
        fun query(action:BetaReminderNoticeAction, linked:Set<String> = emptySet()):BetaReminderNoticeResult {
            notice().use { o ->
                o.confirmDev(action,BetaReminderNoticeGrant.REMINDER_READ)
                when(action) {
                    is BetaReminderNoticeAction.Notices -> o.confirmDev(action,BetaReminderNoticeGrant.NOTICE_READ)
                    is BetaReminderNoticeAction.Reconcile -> o.confirmDev(action,BetaReminderNoticeGrant.RECONCILE_LOCAL)
                    is BetaReminderNoticeAction.Attention -> {
                        o.confirmDev(action,BetaReminderNoticeGrant.NOTICE_READ);o.confirmDev(action,BetaReminderNoticeGrant.ATTENTION)
                    }
                    else -> Unit
                }
                linked.forEach { o.confirmLinkDev(action,it) }
                return o.execute(action)
            }
        }
        fun reminders(links:Set<String> = emptySet()) = query(BetaReminderNoticeAction.Reminders(root),links) as BetaReminderNoticeResult.ReminderPage
        fun notices(links:Set<String> = emptySet()) = query(BetaReminderNoticeAction.Notices(root),links) as BetaReminderNoticeResult.NoticePage
        fun reconcile(max:Int=64)= (query(BetaReminderNoticeAction.Reconcile(root,start,start+2*day,max)) as BetaReminderNoticeResult.Reconciled).result as ReminderLocalNoticeReconcileCore.Result.Saved
    }
    @Test fun r01CreateUpdateAndNoticeAttention() {
        val f=Fixture();val original=rule()
        val first=f.mutate(S4W03ReminderChange.Create(original),0)
        val revised=original.copy(title="Actualizado",updatedAtEpochMillis=200)
        val second=f.mutate(S4W03ReminderChange.Update(original,revised),1)
        assertNotEquals(first.transactionId,second.transactionId)
        assertEquals(listOf(revised),f.reminders().rules)
        val r=f.reconcile(1);assertEquals(1,r.created);assertFalse(r.complete)
        val r2=f.reconcile(1);assertEquals(1,r2.created);assertTrue(r2.complete)
        assertEquals(0,f.reconcile(1).created)
        val rows=f.notices().rows;assertEquals(2,rows.size)
        val n=rows.first()
        val seen=BetaReminderNoticeAction.Attention(f.root,n.noticeId,"seen-1",n.revision,NoticeAttention.SEEN)
        val seenResult=f.query(seen) as BetaReminderNoticeResult.AttentionResult
        assertEquals(S4W03NoticeAttentionReceiptV4Result.Committed(n.revision+1,false),seenResult.result)
        assertEquals(S4W03NoticeAttentionReceiptV4Result.Committed(n.revision+1,true),
            (f.query(seen) as BetaReminderNoticeResult.AttentionResult).result)
        val dismiss=seen.copy(key="dismiss-1",revision=n.revision+1,target=NoticeAttention.DISMISSED)
        assertEquals(S4W03NoticeAttentionReceiptV4Result.Committed(n.revision+2,false),
            (f.query(dismiss) as BetaReminderNoticeResult.AttentionResult).result)
        assertEquals(2L,f.count("auxiliary.db","SELECT count(*) FROM delivery_intent WHERE state='SUPPRESSED_POLICY'"))
        assertEquals(2L,f.count("reality.db","SELECT count(*) FROM execution_receipt"))
        assertEquals(listOf(revised),f.reminders().rules)
    }
    @Test fun r02AttendCancelAndResolveSourceOnly() {
        val f=Fixture();val original=rule(); f.mutate(S4W03ReminderChange.Create(original),0)
        assertEquals(2,f.reconcile().created)
        val civil=ReminderCivilExpansion.expand(original,start,start+day,offset=0,limit=2).single()
        val occ=ReminderOccurrence(civil.id,original.id,civil.dueAtEpochMillis,ReminderOccurrenceStatus.ACKNOWLEDGED,
            civil.dueAtEpochMillis+1,civil.dueAtEpochMillis+1)
        f.mutate(S4W03ReminderChange.Attend(occ),1)
        assertEquals(1,f.reconcile().resolved)
        assertEquals(listOf(occ),f.reminders().occurrences)
        f.mutate(S4W03ReminderChange.Cancel(original,300L),2)
        assertEquals(1,f.reconcile().resolved)
        assertTrue(f.notices().rows.all { it.relevance==NoticeRelevance.RESOLVED })
        assertEquals(2L,f.count("auxiliary.db","SELECT count(*) FROM delivery_intent WHERE state='SUPPRESSED_POLICY' AND desired_action='CANCEL'"))
        assertEquals(3L,f.count("reality.db","SELECT count(*) FROM execution_receipt"))
    }
    @Test fun r03ExactLinkAndIndependentLifecycle() {
        val f=Fixture()
        val m=BetaPlanningCreateIntent.Matter("create-matter",chat,MatterReviewIntent(MatterId.of("linked-matter"),0,150L,
            MatterReviewChange.Create(MatterReviewForm(MatterTitle.of("Asunto"),MatterDetail.of("DEV"),MatterPriority.HIGH,null,null))))
        f.executePlan(m)
        val linked=rule("linked-matter")
        val i=BetaPlanningCreateIntent.Reminder("link-review",chat,S4W03ReminderIntent(0,S4W03ReminderChange.Create(linked)))
        f.planning().use { o ->
            val a=BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,f.context.revision)
            o.confirmWorkspaceGestureDev(a);assertEquals(BetaPlanningResult.Denied,o.execute(a))
            assertTrue(runCatching { o.confirmMatterGestureDev(a.copy(gesture=BetaPlanningGesture.OPEN_REVIEW)) }.isFailure)
        }
        f.mutate(S4W03ReminderChange.Create(linked),0,setOf("linked-matter"))
        val hidden=f.reminders();assertTrue(hidden.rules.isEmpty());assertEquals(1,hidden.omitted)
        assertEquals(listOf(linked),f.reminders(setOf("linked-matter")).rules)
        assertFalse(f.reconcile().complete)
        val action=BetaReminderNoticeAction.Notices(f.root)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                FaroV5BetaAndroidReminderNoticeAuthority.openDev(activity,f.req,f.gate).use { o ->
                    o.confirm(action,BetaReminderNoticeGrant.NOTICE_READ)
                    assertEquals(BetaReminderNoticeResult.Denied,o.execute(action))
                    o.confirm(action,BetaReminderNoticeGrant.NOTICE_READ)
                    o.confirm(action,BetaReminderNoticeGrant.REMINDER_READ)
                    o.revoke(BetaReminderNoticeGrant.REMINDER_READ)
                    assertEquals(BetaReminderNoticeResult.Denied,o.execute(action))
                }
            }
        }
        assertTrue(f.notices().rows.isEmpty())
    }
    @Test fun r05LostAcknowledgementAndRevocation() {
        val f=Fixture()
        val i=BetaPlanningCreateIntent.Reminder("unknown-r",chat,S4W03ReminderIntent(0,S4W03ReminderChange.Create(rule())))
        lateinit var apply:BetaPlanningAction
        f.planning().use { o ->
            fun first(a:BetaPlanningAction):BetaPlanningDisplay {
                o.confirmWorkspaceGestureDev(a);return display(o.execute(a))
            }
            val review=first(BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,f.context.revision))
            val approved=first(BetaPlanningAction(i,BetaPlanningGesture.APPROVE,review.workspaceRevision,review.context))
            apply=BetaPlanningAction(i,BetaPlanningGesture.APPLY,approved.workspaceRevision,approved.context)
            o.confirmWorkspaceGestureDev(apply)
            assertEquals(BetaPlanningResult.Denied,o.execute(apply))
            o.confirmWorkspaceGestureDev(apply);o.confirmReminderGestureDev(apply)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisPlanningCreateDev.Edge.AFTER_REALITY_COMMIT) error("lost acknowledgement")
            })
        }
        assertEquals(1L,f.count("reality.db","SELECT count(*) FROM execution_receipt"))
        val revision=BetaGenesisReadGrantOwner.openAndroidDev(f.proof(),f.gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000)
            val observed=o.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>
            observed.value.revision
        }
        f.planning().use { o ->
            val recover=apply.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=revision)
            fun perform(a:BetaPlanningAction):BetaPlanningDisplay {
                o.confirmWorkspaceGestureDev(a);o.confirmReminderGestureDev(a);return display(o.execute(a))
            }
            val first=perform(recover)
            val second=perform(recover.copy(expectedWorkspaceRevision=first.workspaceRevision,reviewContext=first.context))
            assertEquals(first.receipt,second.receipt)
            assertNotNull(first.receipt)
            val update=BetaPlanningCreateIntent.Reminder("revoke-r",chat,S4W03ReminderIntent(1,
                S4W03ReminderChange.Update(rule(),rule().copy(title="No debe cambiar", updatedAtEpochMillis=400L))))
            val open=BetaPlanningAction(update,BetaPlanningGesture.OPEN_REVIEW,second.workspaceRevision)
            o.confirmWorkspaceGestureDev(open)
            val opened=display(o.execute(open))
            val approval=BetaPlanningAction(update,BetaPlanningGesture.APPROVE,opened.workspaceRevision,opened.context)
            o.confirmWorkspaceGestureDev(approval)
            val approved=display(o.execute(approval))
            val revoked=BetaPlanningAction(update,BetaPlanningGesture.APPLY,approved.workspaceRevision,approved.context)
            o.confirmWorkspaceGestureDev(revoked);o.confirmReminderGestureDev(revoked)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(revoked) {
                if(it==BetaGenesisPlanningCreateDev.Edge.BEFORE_REALITY_COMMIT)o.revokeOwnerDev()
            })
        }
        assertEquals(1L,f.count("reality.db","SELECT count(*) FROM execution_receipt"))
        assertEquals(listOf(rule()),f.reminders().rules)
    }
    @Test fun r04CivilLookaheadBeyondAcknowledged() {
        val r=rule()
        val civil=ReminderCivilExpansion.expand(r,start,start+200*day,offset=0,limit=128)
        val ack=civil.map { ReminderOccurrence(it.id,r.id,it.dueAtEpochMillis,ReminderOccurrenceStatus.ACKNOWLEDGED,it.dueAtEpochMillis,it.dueAtEpochMillis) }
        val plan=ReminderLocalNoticeReconcileCore.plan(ReminderSnapshot(0,listOf(r),ack),start,start+200*day,64,{false},{false})
        assertEquals(64,plan.work.size);assertTrue(plan.hasMore)
    }
}
