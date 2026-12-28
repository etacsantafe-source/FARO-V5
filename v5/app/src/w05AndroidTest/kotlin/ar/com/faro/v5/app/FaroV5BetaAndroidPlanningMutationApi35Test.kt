@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.system.Os
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.owner.matters.api.*
import java.time.LocalDate
import ar.com.faro.v5.workspace.*
import ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.BetaMutationIntent
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidPlanningMutationApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-planning-chat")
    private fun objective(id:String,rev:Long)=BetaPlanningCreateIntent.Objective("request-o-$id",chat,
        ObjectiveEditIntent(rev,1000L+rev,ObjectiveReviewedEdit(ObjectiveId.of(id),
            ObjectiveTitle.of("Meta $id"),ObjectiveDetail.of("Detalle"),ObjectiveMetric(40L,
                ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.QUANTITY,"unidades")),
            LocalDate.of(2027,1,10),ObjectivePriority.HIGH)))
    private fun matter(id:String,rev:Long)=BetaPlanningCreateIntent.Matter("request-m-$id",chat,
        MatterReviewIntent(MatterId.of(id),rev,2000L+rev,MatterReviewChange.Create(
            MatterReviewForm(MatterTitle.of("Asunto $id"),MatterDetail.of("Detalle"),MatterPriority.HIGH,
                LocalDate.of(2027,1,15),123456L))))
    private fun display(r:BetaPlanningResult):BetaPlanningDisplay {
        assertTrue("Expected authentic result, got "+r::class.simpleName,r is BetaPlanningResult.Observed)
        return (r as BetaPlanningResult.Observed).display
    }
    private fun digest(path: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))
    private inner class Fixture(createChat: Boolean = true) {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-planning-mutation"),
            StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
        val gate = SingleProcessMaterialWriteGate()
        val phase: BetaGenesisMaterialAdmission.Evidence
        val revision: Long
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(), gate)
            phase = BetaGenesisMaterialAdmission.prepareAndroidDev(proof(), gate)
            revision = if (createChat) {
                BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(), gate).use { local ->
                    local.foregroundEnteredDev()
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-planning-create-chat"))
                    local.confirmLocalMutationDev(create)
                    val result = local.execute(create)
                    assertTrue(result is BetaWorkspaceMutationResult.Committed)
                    (result as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
                }
            } else 0L
        }
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        val identity get() = FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req)
        val root get() = identity.expectedRoot
        val stage get() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        val reality get() = stage.resolve("reality.db")
        fun owner() = BetaGenesisPlanningCreateDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun unaffected(): Map<String, String> = listOf("commercial-evidence.db", "web-evidence.db", "auxiliary.db")
            .associateWith { digest(stage.resolve(it)) } + Files.list(identity.anchor).use { stream ->
            stream.toList().associate { it.fileName.toString() to digest(it) }
        }
        fun count(sql: String): Long = FileDevRootLease.acquireExisting(root, gate).use {
            SQLiteDatabase.openDatabase(reality.toString(), null, SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { native ->
                native.rawQuery(sql, null).use { c -> check(c.moveToFirst()); c.getLong(0) }
            }
        }
        fun snapshot():Triple<Long,ObjectiveSnapshot,MatterSnapshot> =
            BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { reader ->
                reader.foregroundEnteredDev()
                reader.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000L)
                val w=(reader.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value
                reader.confirmLocalReadDev(BetaGenesisReadScope.OBJECTIVE_READ,60_000L)
                val o=(reader.objectives() as BetaGenesisReadResult.Available<ObjectiveSnapshot>).value
                reader.confirmLocalReadDev(BetaGenesisReadScope.MATTER_READ,60_000L)
                val m=(reader.matters() as BetaGenesisReadResult.Available<MatterSnapshot>).value
                Triple(w.revision,o,m)
            }
    }
    private fun BetaGenesisPlanningCreateDev.grant(a:BetaPlanningAction) {
        confirmWorkspaceGestureDev(a)
        if(a.requiresOwner) {
            if(a.intent.isObjective)confirmObjectiveGestureDev(a)
            else confirmMatterGestureDev(a)
        }
    }
    private fun BetaGenesisPlanningCreateDev.perform(a:BetaPlanningAction):BetaPlanningResult {
        grant(a);return execute(a)
    }
    private fun BetaGenesisPlanningCreateDev.approve(i:BetaPlanningCreateIntent,rev:Long):BetaPlanningAction {
        val p=display(perform(BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,rev)))
        assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val a=display(perform(BetaPlanningAction(i,BetaPlanningGesture.APPROVE,p.workspaceRevision,p.context)))
        assertEquals(ConversationPlanReviewState.APPROVED,a.state)
        return BetaPlanningAction(i,BetaPlanningGesture.APPLY,a.workspaceRevision,a.context)
    }

    private fun edit(rev:Long,at:Long=3000L,request:String="obj-edit",id:String="one",
        title:String="Meta editada"):BetaPlanningCreateIntent.ObjectiveMutation {
        val f=objective(id,0L).intent.form.copy(title=ObjectiveTitle.of(title),
            detail=ObjectiveDetail.of("Detalle editado"),priority=ObjectivePriority.LOW,
            dueDate=LocalDate.of(2027,2,10))
        return BetaPlanningCreateIntent.ObjectiveMutation(request,chat,
            BetaMutationIntent.Edit(ObjectiveEditIntent(rev,at,f)))
    }
    private fun history(rev:Long,at:Long,seq:Int,change:ObjectiveHistoryChange,request:String) =
        BetaPlanningCreateIntent.ObjectiveMutation(request,chat,BetaMutationIntent.History(
            ObjectiveHistoryIntent(ObjectiveId.of("one"),rev,ObjectiveHistoryEntry(seq,at,change))))
    private fun plan(rev:Long,at:Long,change:ObjectivePlanChange,request:String)=
        BetaPlanningCreateIntent.ObjectiveMutation(request,chat,BetaMutationIntent.Plan(
            ObjectivePlanIntent(ObjectiveId.of("one"),rev,at,change)))
    private fun matterMutation(rev:Long,at:Long,change:MatterReviewChange,request:String)=
        BetaPlanningCreateIntent.MatterMutation(request,chat,MatterReviewIntent(MatterId.of("one"),rev,at,change))
    private fun matterEdit(rev:Long,at:Long=4000L,request:String="matter-edit")=
        matterMutation(rev,at,MatterReviewChange.Edit(
            MatterReviewForm(MatterTitle.of("Asunto editado"),MatterDetail.of("Otro detalle"),MatterPriority.LOW,
                LocalDate.of(2027,2,20),900000L),"Corrección de datos"),request)
    private fun BetaGenesisPlanningCreateDev.commit(i:BetaPlanningCreateIntent,rev:Long,
        receipts:MutableSet<ExecutionReceipt>):BetaPlanningDisplay {
        val a=approve(i,rev)
        val d=display(perform(a))
        assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
        assertTrue(receipts.add(checkNotNull(d.receipt)))
        // The consumed grants cannot be reused; even with new grants, Apply of an
        // already committed review must never create a second effect.
        assertEquals(BetaPlanningResult.Denied,execute(a))
        return d
    }
    private fun Fixture.counts(expected:Long) {
        assertEquals(expected,count("SELECT count(*) FROM execution_receipt"))
        assertEquals(expected,count("SELECT count(*) FROM apply_attempt"))
        assertEquals(0L,count("SELECT count(*) FROM finance_account"))
    }

    @Test fun m01ObjectiveEditLifecycleHistoryAndStepsActualReceipts() {
        val f=Fixture();val initial=f.unaffected();val schema=f.phase.schemaFingerprints
        val receipts=mutableSetOf<ExecutionReceipt>();var rev=f.revision
        f.owner().use { o ->
            for(i in listOf(objective("one",0L),objective("two",1L),matter("other",0L)))
                rev=o.commit(i,rev,receipts).workspaceRevision
            val before=f.snapshot()
            val initialTarget=before.second.objectives.single { it.id.value=="one" }
            rev=o.commit(edit(2L),rev,receipts).workspaceRevision
            val afterEdit=f.snapshot().second
            val changed=afterEdit.objectives.single { it.id.value=="one" }
            assertEquals("Meta editada",changed.title.value);assertEquals("Detalle editado",changed.detail.value)
            assertEquals(ObjectivePriority.LOW,changed.details.priority)
            assertEquals(LocalDate.of(2027,2,10),changed.details.dueDate)
            assertEquals(initialTarget.status,changed.status);assertEquals(initialTarget.details.target,changed.details.target)
            assertEquals(initialTarget.details.history,changed.details.history)
            val unit=checkNotNull(changed.details.target).unit
            val progress=ObjectiveProgressReport(LocalDate.of(2027,1,2),"Avance medido",ObjectiveReading(12L,unit))
            val corrected=progress.copy(explanation="Avance corregido",reading=ObjectiveReading(14L,unit))
            val entries=listOf(
                ObjectiveHistoryChange.Progress(progress),
                ObjectiveHistoryChange.Correction(1,corrected,"Medición corregida"),
                ObjectiveHistoryChange.Lifecycle(ObjectiveStatus.PLANNED,ObjectiveStatus.ACTIVE,"Comenzar"))
            for((index,event) in entries.withIndex())
                rev=o.commit(history(3L+index,3001L+index,index+1,event,"obj-history-$index"),rev,receipts).workspaceRevision
            val step=ObjectiveNextStep("next","Paso concreto",LocalDate.of(2027,2,5),false)
            rev=o.commit(plan(6L,3004L,ObjectivePlanChange.PutStep(step),"obj-step-add"),rev,receipts).workspaceRevision
            val afterPut=f.snapshot().second.objectives.single { it.id.value=="one" }
            assertEquals(listOf(step),afterPut.details.plan.steps)
            rev=o.commit(plan(7L,3005L,ObjectivePlanChange.RemoveStep(step.id),"obj-step-remove"),rev,receipts).workspaceRevision
            val final=f.snapshot()
            assertEquals(rev,final.first);assertEquals(8L,final.second.revision)
            val record=final.second.objectives.single { it.id.value=="one" }
            assertEquals(ObjectiveStatus.ACTIVE,record.status)
            assertEquals(entries,record.details.history.map { it.change })
            assertEquals(14L,record.confirmedProgress()?.observed)
            assertEquals(emptyList<ObjectiveNextStep>(),record.details.plan.steps)
            assertEquals(initialTarget.details.plan.links,record.details.plan.links)
            assertEquals(before.second.objectives.single { it.id.value=="two" },final.second.objectives.single { it.id.value=="two" })
            assertEquals(before.third,final.third)
        }
        assertEquals(9,receipts.size);f.counts(9L)
        assertEquals(2L,f.count("SELECT count(*) FROM objective_record"))
        assertEquals(initial,f.unaffected())
        assertEquals(schema,BetaGenesisMaterialAdmission.inspectAndroidDev(f.proof(),f.gate).schemaFingerprints)
    }

    @Test fun m02MatterEditLifecycleSnoozeActualReceipts() {
        val f=Fixture();val unaffected=f.unaffected();val schema=f.phase.schemaFingerprints
        val receipts=mutableSetOf<ExecutionReceipt>();var rev=f.revision
        f.owner().use { o ->
            for(i in listOf(matter("one",0L),matter("two",1L),objective("other",0L)))
                rev=o.commit(i,rev,receipts).workspaceRevision
            val before=f.snapshot()
            val invalid=matterMutation(2L,3999L,MatterReviewChange.Transition(
                MatterStatus.WAITING,MatterStatus.RESOLVED,"Estado anterior incorrecto"),"matter-stale-state")
            assertEquals(BetaPlanningResult.Denied,o.perform(BetaPlanningAction(invalid,BetaPlanningGesture.OPEN_REVIEW,rev)))
            assertEquals(before,f.snapshot());f.counts(3L)
            val i=matterEdit(2L);rev=o.commit(i,rev,receipts).workspaceRevision
            val edited=f.snapshot().third.matters.single { it.id.value=="one" }
            assertEquals("Asunto editado",edited.title.value);assertEquals("Otro detalle",edited.detail.value)
            assertEquals(MatterPriority.LOW,edited.details.priority)
            assertEquals(LocalDate.of(2027,2,20),edited.details.reviewDate)
            assertEquals(900000L,edited.dueAtEpochMillis)
            val transition=matterMutation(3L,4001L,MatterReviewChange.Transition(
                MatterStatus.OPEN,MatterStatus.WAITING,"Esperar respuesta"),"matter-state")
            rev=o.commit(transition,rev,receipts).workspaceRevision
            val snooze=matterMutation(4L,4002L,MatterReviewChange.Snooze(1200000L,"Reprogramar aviso"),"matter-snooze")
            rev=o.commit(snooze,rev,receipts).workspaceRevision
            val final=f.snapshot();assertEquals(rev,final.first);assertEquals(5L,final.third.revision)
            val record=final.third.matters.single { it.id.value=="one" }
            assertEquals(MatterStatus.WAITING,record.status);assertEquals(1200000L,record.dueAtEpochMillis)
            assertEquals(listOf(MatterHistoryKind.CREATED,MatterHistoryKind.EDITED,
                MatterHistoryKind.STATUS_CHANGED,MatterHistoryKind.EDITED),record.details.history.map { it.kind })
            assertEquals(listOf("","Corrección de datos","Esperar respuesta","Reprogramar aviso"),record.details.history.map { it.reason })
            assertEquals(before.third.matters.single { it.id.value=="two" },final.third.matters.single { it.id.value=="two" })
            assertEquals(before.second,final.second)
        }
        assertEquals(6,receipts.size);f.counts(6L);assertEquals(2L,f.count("SELECT count(*) FROM matter_record"))
        assertEquals(unaffected,f.unaffected());assertEquals(schema,BetaGenesisMaterialAdmission.inspectAndroidDev(f.proof(),f.gate).schemaFingerprints)
    }

    @Test fun m03ObjectiveAckLossRecoverOriginalThenLaterMutationFailsClosed() {
        val f=Fixture();val receipts=mutableSetOf<ExecutionReceipt>()
        lateinit var a:BetaPlanningAction
        f.owner().use { o ->
            val created=o.commit(objective("one",0L),f.revision,receipts)
            a=o.approve(edit(1L),created.workspaceRevision);o.grant(a)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(a) {
                if(it==BetaGenesisPlanningCreateDev.Edge.AFTER_REALITY_COMMIT)error("lost acknowledgement")
            })
        }
        val before=f.snapshot();assertEquals(2L,before.second.revision);f.counts(2L)
        val recovery=a.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=before.first)
        f.owner().use { o ->
            val d=display(o.perform(recovery));assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
            assertTrue(receipts.add(checkNotNull(d.receipt)))
            val again=display(o.perform(recovery.copy(expectedWorkspaceRevision=d.workspaceRevision,reviewContext=d.context)))
            assertEquals(d.receipt,again.receipt)
            f.counts(2L);assertEquals(before.second,f.snapshot().second)
            val newer=o.commit(edit(2L,3001L,"obj-edit-new",title="Meta nueva"),again.workspaceRevision,receipts)
            val old=recovery.copy(expectedWorkspaceRevision=newer.workspaceRevision,reviewContext=d.context)
            assertEquals(BetaPlanningResult.Unknown,o.perform(old))
        }
        f.counts(3L);assertEquals(3L,f.snapshot().second.revision)
    }

    @Test fun m04MatterAckLossRecoveryAndRevokedMutationNoSecondApply() {
        val f=Fixture();val receipts=mutableSetOf<ExecutionReceipt>()
        lateinit var a:BetaPlanningAction
        f.owner().use { o ->
            val create=o.commit(matter("one",0L),f.revision,receipts)
            a=o.approve(matterEdit(1L),create.workspaceRevision);o.grant(a)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(a) {
                if(it==BetaGenesisPlanningCreateDev.Edge.AFTER_REALITY_COMMIT)error("lost acknowledgement")
            })
        }
        val before=f.snapshot();f.counts(2L);assertEquals(2L,before.third.revision)
        f.owner().use { o ->
            val recovery=a.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=before.first)
            val d=display(o.perform(recovery));assertTrue(receipts.add(checkNotNull(d.receipt)))
            val again=display(o.perform(recovery.copy(expectedWorkspaceRevision=d.workspaceRevision,reviewContext=d.context)))
            assertEquals(d.receipt,again.receipt);assertEquals(before.third,f.snapshot().third);f.counts(2L)
            val revoked=o.approve(matterMutation(2L,4001L,MatterReviewChange.Snooze(1200000L,"Reprogramar"),"revoked"),again.workspaceRevision)
            o.grant(revoked)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(revoked) {
                if(it==BetaGenesisPlanningCreateDev.Edge.BEFORE_REALITY_COMMIT)o.revokeOwnerDev()
            })
            assertEquals(before.third,f.snapshot().third)
            assertEquals(2L,f.count("SELECT count(*) FROM execution_receipt"))
            val rec=revoked.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=f.snapshot().first)
            assertEquals(BetaPlanningResult.Unknown,o.perform(rec))
            assertEquals(2L,f.count("SELECT count(*) FROM execution_receipt"))
        }
    }

    @Test fun m05MutationExactGrantsStaleWrongRootAndScopeDenials() {
        val f=Fixture();val foreign=Fixture();val receipts=mutableSetOf<ExecutionReceipt>()
        f.owner().use { o ->
            val d=o.commit(objective("one",0L),f.revision,receipts);val rev=d.workspaceRevision
            val before=f.snapshot();val i=edit(1L)
            val open=BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,rev)
            assertEquals(BetaPlanningResult.Denied,o.execute(open))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(expectedWorkspaceRevision=rev+1)))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=i.copy(chat=ConversationId("other-chat")))))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=edit(2L,request="stale"))))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=edit(1L,request="missing",id="missing"))))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=edit(1L,1000L,request="old-timestamp"))))
            val noOp=BetaPlanningCreateIntent.ObjectiveMutation("no-op",chat,
                BetaMutationIntent.Edit(ObjectiveEditIntent(1L,3000L,objective("one",0L).intent.form)))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=noOp)))
            val invalid=history(1L,3000L,1,ObjectiveHistoryChange.Progress(ObjectiveProgressReport(
                LocalDate.of(2027,1,2),"Unidad incorrecta",ObjectiveReading(1L,ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.MONETARY,"ARS")))),"wrong-unit")
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=invalid)))
            assertTrue(runCatching { plan(1L,3000L,ObjectivePlanChange.SetLink(ObjectiveLink(ObjectiveLinkOwner.MATTER,"external"),true),"link") }.isFailure)
            assertTrue(runCatching { BetaPlanningCreateIntent.MatterMutation("undo",chat,
                MatterReviewIntent(MatterId.of("one"),1L,4000L,MatterReviewChange.Snooze(9999L,"Undo"),1)) }.isFailure)
            val a=o.approve(i,rev)
            o.confirmWorkspaceGestureDev(a);assertEquals(BetaPlanningResult.Denied,o.execute(a))
            assertTrue(runCatching { o.confirmMatterGestureDev(a) }.isFailure)
            val changed=a.copy(intent=edit(1L,request="obj-edit",title="Otro objetivo"))
            o.grant(changed);assertEquals(BetaPlanningResult.Denied,o.execute(a))
            assertEquals(BetaPlanningResult.Denied,o.perform(changed))
            foreign.owner().use { other ->
                assertEquals(BetaPlanningResult.Denied,other.perform(a.copy(expectedWorkspaceRevision=foreign.revision)))
            }
            o.grant(a);o.foregroundLostDev();o.foregroundEnteredDev()
            assertEquals(BetaPlanningResult.Denied,o.execute(a))
            assertEquals(before.second,f.snapshot().second);f.counts(1L)
            val committed=display(o.perform(a));assertNotNull(committed.receipt)
            assertEquals(ConversationPlanReviewState.COMMITTED,committed.state)
            val duplicate=a.copy(expectedWorkspaceRevision=committed.workspaceRevision,reviewContext=committed.context)
            assertEquals(BetaPlanningResult.Unknown,o.perform(duplicate))
            f.counts(2L)
        }
        foreign.counts(0L)
        val next=BetaPlanningAction(edit(2L,3001L,"after-lifecycle",title="Meta tras pausa"),
            BetaPlanningGesture.OPEN_REVIEW,f.snapshot().first)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var authority:FaroV5BetaAndroidPlanningCreateAuthority
            scenario.onActivity { authority=FaroV5BetaAndroidPlanningCreateAuthority.openDev(it,f.req,f.gate)
                authority.confirmWorkspaceGesture(next) }
            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaPlanningResult.Denied,authority.execute(next))
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(BetaPlanningResult.Denied,authority.execute(next))
        }
        f.counts(2L)
    }
}
