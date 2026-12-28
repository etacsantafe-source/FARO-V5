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
class FaroV5BetaAndroidPlanningCreateApi35Test {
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
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-planning-create"),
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
            if(a.intent is BetaPlanningCreateIntent.Objective)confirmObjectiveGestureDev(a)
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
    @Test fun p01TwoCreatesEachActualReceiptAndOtherOwnersUnchanged() {
        val f=Fixture();val unaffected=f.unaffected();val receipts=mutableSetOf<ExecutionReceipt>()
        val schema=BetaGenesisMaterialAdmission.inspectAndroidDev(f.proof(),f.gate).schemaFingerprints
        for(table in listOf("objective_details","objective_history","objective_measurement","objective_plan",
            "matter_details","matter_history")) assertEquals(0L,f.count("SELECT count(*) FROM $table"))
        var rev=f.revision
        f.owner().use { o ->
            val intents=listOf(objective("one",0L),matter("one",0L),objective("two",1L),matter("two",1L))
            for(i in intents) {
                val a=o.approve(i,rev)
                val d=display(o.perform(a));assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
                assertTrue(receipts.add(checkNotNull(d.receipt)));rev=d.workspaceRevision
                assertEquals(BetaPlanningResult.Denied,o.execute(a))
            }
        }
        val (_,objectiveSnap,matterSnap)=f.snapshot()
        assertEquals(2L,objectiveSnap.revision);assertEquals(2L,matterSnap.revision)
        assertEquals(setOf("one","two"),objectiveSnap.objectives.map { it.id.value }.toSet())
        assertEquals(setOf("one","two"),matterSnap.matters.map { it.id.value }.toSet())
        objectiveSnap.objectives.forEach {
            assertEquals(ObjectivePriority.HIGH,it.details.priority)
            assertEquals(LocalDate.of(2027,1,10),it.details.dueDate)
            assertEquals(40L,it.details.target?.value);assertEquals(ObjectiveStatus.PLANNED,it.status)
        }
        matterSnap.matters.forEach {
            assertEquals(MatterPriority.HIGH,it.details.priority)
            assertEquals(123456L,it.dueAtEpochMillis);assertEquals(MatterStatus.OPEN,it.status)
            assertEquals(MatterHistoryKind.CREATED,it.details.history.single().kind)
        }
        assertEquals(4L,f.count("SELECT count(*) FROM execution_receipt"))
        assertEquals(4L,f.count("SELECT count(*) FROM apply_attempt"))
        assertEquals(0L,f.count("SELECT count(*) FROM finance_account"))
        assertEquals(unaffected,f.unaffected())
        assertEquals(schema,BetaGenesisMaterialAdmission.inspectAndroidDev(f.proof(),f.gate).schemaFingerprints)
        f.owner().use { o ->
            // Same request identity with changed revision/payload cannot authenticate
            // the original sealed envelope. It is unavailable, not a new Review.
            val collision = objective("one",2L)
            assertEquals(BetaPlanningResult.Unavailable,o.perform(BetaPlanningAction(collision,
                BetaPlanningGesture.OPEN_REVIEW,rev)))
            // With a fresh request identity the envelope is valid but the existing
            // ObjectiveId makes a new CREATE explicitly denied.
            val duplicate = collision.copy(requestId = "request-o-duplicate-one")
            assertEquals(BetaPlanningResult.Denied,o.perform(BetaPlanningAction(duplicate,
                BetaPlanningGesture.OPEN_REVIEW,rev)))
        }
        val (finalRevision,finalObjectives,finalMatters)=f.snapshot()
        assertEquals(rev,finalRevision)
        assertEquals(objectiveSnap,finalObjectives)
        assertEquals(matterSnap,finalMatters)
        assertEquals(4L,f.count("SELECT count(*) FROM execution_receipt"))
        assertEquals(4L,f.count("SELECT count(*) FROM apply_attempt"))
        assertEquals(0L,f.count("SELECT count(*) FROM finance_account"))
        assertEquals(unaffected,f.unaffected())
        assertEquals(schema,BetaGenesisMaterialAdmission.inspectAndroidDev(f.proof(),f.gate).schemaFingerprints)
    }

    @Test fun p02ExactIndependentGrantsWrongRootChatRevisionAndReplay() {
        val f=Fixture();val foreign=Fixture();val i=objective("grant",0L)
        f.owner().use { o ->
            val open=BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,f.revision)
            assertEquals(BetaPlanningResult.Denied,o.execute(open))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(expectedWorkspaceRevision=f.revision+1)))
            val wrong=i.copy(chat=ConversationId("not-selected"))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=wrong)))
            assertEquals(BetaPlanningResult.Denied,o.perform(open.copy(intent=objective("stale",1L))))
            val a=o.approve(i,f.revision)
            o.confirmWorkspaceGestureDev(a)
            assertEquals(BetaPlanningResult.Denied,o.execute(a))
            assertTrue(runCatching { o.confirmMatterGestureDev(a) }.isFailure)
            val other=a.copy(intent=i.copy(intent=i.intent.copy(form=i.intent.form.copy(title=ObjectiveTitle.of("Changed")))))
            o.grant(other)
            assertEquals(BetaPlanningResult.Denied,o.execute(a))
            foreign.owner().use { x ->
                val foreignAction=a.copy(expectedWorkspaceRevision=foreign.revision)
                assertEquals(BetaPlanningResult.Denied,x.perform(foreignAction))
            }
            o.grant(a);o.foregroundLostDev();o.foregroundEnteredDev()
            assertEquals(BetaPlanningResult.Denied,o.execute(a))
            val d=display(o.perform(a));assertNotNull(d.receipt)
            assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
        }
        assertEquals(1L,f.count("SELECT count(*) FROM objective_record"))
        assertEquals(0L,foreign.count("SELECT count(*) FROM execution_receipt"))
    }

    @Test fun p03AckLossReopenAndRecoverActualReceiptWithoutSecondApply() {
        val f=Fixture();val i=matter("recover",0L)
        lateinit var a:BetaPlanningAction
        f.owner().use { o ->
            a=o.approve(i,f.revision);o.grant(a)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(a) {
                if(it==BetaGenesisPlanningCreateDev.Edge.AFTER_REALITY_COMMIT)error("lost acknowledgement")
            })
        }
        val rev=f.snapshot().first
        assertEquals(1L,f.count("SELECT count(*) FROM matter_record"))
        assertEquals(1L,f.count("SELECT count(*) FROM execution_receipt"))
        f.owner().use { o ->
            val recovery=a.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=rev)
            val d=display(o.perform(recovery));assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
            assertNotNull(d.receipt)
            val again=display(o.perform(recovery.copy(expectedWorkspaceRevision=d.workspaceRevision,reviewContext=d.context)))
            assertEquals(d.receipt,again.receipt)
        }
        assertEquals(1L,f.count("SELECT count(*) FROM execution_receipt"))
        assertEquals(1L,f.count("SELECT count(*) FROM apply_attempt"))
    }

    @Test fun p04RevokedBeforeCommitAndAndroidLifecycle() {
        val f=Fixture();val i=objective("revoked",0L)
        f.owner().use { o ->
            val a=o.approve(i,f.revision);o.grant(a)
            assertEquals(BetaPlanningResult.Unknown,o.executeForTest(a) {
                if(it==BetaGenesisPlanningCreateDev.Edge.BEFORE_REALITY_COMMIT)o.revokeOwnerDev()
            })
            assertEquals(0L,f.count("SELECT count(*) FROM objective_record"))
            assertEquals(0L,f.count("SELECT count(*) FROM execution_receipt"))
            val rec=a.copy(gesture=BetaPlanningGesture.RECOVER,expectedWorkspaceRevision=f.snapshot().first)
            assertEquals(BetaPlanningResult.Unknown,o.perform(rec))
        }
        val g=Fixture()
        val open=BetaPlanningAction(matter("lifecycle",0L),BetaPlanningGesture.OPEN_REVIEW,g.revision)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var c:FaroV5BetaAndroidPlanningCreateAuthority
            scenario.onActivity { c=FaroV5BetaAndroidPlanningCreateAuthority.openDev(it,g.req,g.gate)
                c.confirmWorkspaceGesture(open) }
            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaPlanningResult.Denied,c.execute(open))
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertEquals(BetaPlanningResult.Denied,c.execute(open))
            scenario.onActivity { c.confirmWorkspaceGesture(open) }
            scenario.recreate()
            assertEquals(BetaPlanningResult.Denied,c.execute(open))
        }
        assertEquals(0L,g.count("SELECT count(*) FROM execution_receipt"))
    }
}
