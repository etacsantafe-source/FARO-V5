@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.workspace.*
import ar.com.faro.v5.store.reality.RealityTimedReceiptQuery
import java.nio.file.Files
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidHistoryApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("history-chat1")
    private val chat2 = ConversationId("history-chat2")
    private fun key(s:String)=IdempotencyKey("beta-history-$s")
    private fun <T> available(r:BetaGenesisReadResult<T>):T {
        assertTrue("Expected actual authorized result: "+r::class.simpleName,r is BetaGenesisReadResult.Available)
        return (r as BetaGenesisReadResult.Available<T>).value
    }
    private fun display(r:BetaPlanningResult):BetaPlanningDisplay {
        assertTrue(r is BetaPlanningResult.Observed)
        return (r as BetaPlanningResult.Observed).display
    }
    private fun BetaGenesisWorkspaceMutationDev.perform(i:BetaWorkspaceIntent):BetaWorkspaceReceipt {
        confirmLocalMutationDev(i)
        val result=execute(i)
        assertTrue("Workspace mutation: "+result::class.simpleName,result is BetaWorkspaceMutationResult.Committed)
        return (result as BetaWorkspaceMutationResult.Committed).receipt
    }
    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-history"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        val phase:BetaGenesisMaterialAdmission.Evidence
        var context=BetaWorkspaceContext(0L,null)
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            phase=BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val identity get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req)
        val root get()=identity.expectedRoot
        val stage get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun readOwner()=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun send(id:ConversationId,n:Int) {
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                val made=w.perform(BetaWorkspaceIntent.Create(context,id,100L+n,key("create$n")))
                val d=checkNotNull(made.selectedDraft)
                val saved=w.perform(BetaWorkspaceIntent.Save(BetaWorkspaceContext(made.currentRevision,id),
                    ConversationDraftSaveRequest(id,d.authorityToken,d.revision,"Sintético privado $n",key("draft$n"))))
                val sd=checkNotNull(saved.selectedDraft)
                val sent=w.perform(BetaWorkspaceIntent.Send(BetaWorkspaceContext(saved.currentRevision,id),
                    ConversationDraftSendRequest(ConversationDraftSendCandidate(id,sd.authorityToken,sd.revision,sd.text),
                        ConversationMessageId("history-message$n"),ConversationTurnId("history-turn$n"),200L,key("send$n"))))
                context=BetaWorkspaceContext(sent.currentRevision,id)
            }
        }
        fun select(id:ConversationId) {
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                val r=w.perform(BetaWorkspaceIntent.Select(context,id,key("select-"+id.value+context.revision)))
                context=BetaWorkspaceContext(r.currentRevision,id)
            }
        }
        fun archive(id:ConversationId) {
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                val r=w.perform(BetaWorkspaceIntent.Archive(context,id,true,key("archive-"+id.value)))
                context=BetaWorkspaceContext(r.currentRevision,context.selected)
            }
        }
        fun create(intent:BetaPlanningCreateIntent,failBeforeCommit:Boolean=false):ExecutionReceipt? {
            BetaGenesisPlanningCreateDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                fun grant(a:BetaPlanningAction) {
                    o.confirmWorkspaceGestureDev(a)
                    if(a.requiresOwner) {
                        if(a.intent is BetaPlanningCreateIntent.Objective)o.confirmObjectiveGestureDev(a)
                        else o.confirmMatterGestureDev(a)
                    }
                }
                fun perform(a:BetaPlanningAction):BetaPlanningDisplay {
                    grant(a); return display(o.execute(a))
                }
                val p=perform(BetaPlanningAction(intent,BetaPlanningGesture.OPEN_REVIEW,context.revision))
                assertEquals(ConversationPlanReviewState.PENDING,p.state)
                val a=perform(BetaPlanningAction(intent,BetaPlanningGesture.APPROVE,p.workspaceRevision,p.context))
                assertEquals(ConversationPlanReviewState.APPROVED,a.state)
                val apply=BetaPlanningAction(intent,BetaPlanningGesture.APPLY,a.workspaceRevision,a.context)
                grant(apply)
                if(failBeforeCommit) {
                    assertEquals(BetaPlanningResult.Unknown,o.executeForTest(apply) {
                        if(it==BetaGenesisPlanningCreateDev.Edge.BEFORE_REALITY_COMMIT)o.revokeOwnerDev()
                    })
                    return null
                }
                val d=display(o.execute(apply));assertEquals(ConversationPlanReviewState.COMMITTED,d.state)
                context=BetaWorkspaceContext(d.workspaceRevision,context.selected)
                return checkNotNull(d.receipt)
            }
        }
        fun objective(id:String,rev:Long=0)=BetaPlanningCreateIntent.Objective("request-o-$id",chat,
            ObjectiveEditIntent(rev,1000L+rev,ObjectiveReviewedEdit(ObjectiveId.of(id),
                ObjectiveTitle.of("Meta $id"),ObjectiveDetail.of("Detalle"),ObjectiveMetric(40L,
                    ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.QUANTITY,"unidades")),
                LocalDate.of(2027,1,10),ObjectivePriority.HIGH)))
        fun matter(id:String,rev:Long=0)=BetaPlanningCreateIntent.Matter("request-m-$id",chat,
            MatterReviewIntent(MatterId.of(id),rev,2000L+rev,MatterReviewChange.Create(
                MatterReviewForm(MatterTitle.of("Asunto $id"),MatterDetail.of("Detalle"),MatterPriority.HIGH,
                    LocalDate.of(2027,1,15),123456L))))
        fun seed():List<ExecutionReceipt> {
            send(chat,1); send(chat2,2); select(chat)
            return listOf(checkNotNull(create(objective("one"))),checkNotNull(create(matter("one"))))
        }
        fun count(sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) }
            }
        }
        fun preparedTransactions():List<TransactionId> = FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve("reality.db").toString(),null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery("SELECT transaction_id FROM apply_attempt WHERE state = 'PREPARED'",null).use { c ->
                    buildList { while(c.moveToNext()) add(TransactionId(c.getString(0))) }
                }
            }
        }
        fun hashes()=listOf("reality.db","workspace.db","auxiliary.db","commercial-evidence.db","web-evidence.db").associateWith {
            java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(stage.resolve(it))))
        }
        fun withAuthority(block:(FaroV5BetaAndroidHistoryAuthority)->Unit) {
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    FaroV5BetaAndroidHistoryAuthority.openDev(activity,req,gate).use(block)
                }
            }
        }
    }
    private fun FaroV5BetaAndroidHistoryAuthority.confirmBoth() { confirmWorkspaceHistory(60_000);confirmRealityHistory(60_000) }
    private fun BetaGenesisReadGrantOwner.confirmBoth() {
        confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_HISTORY,60_000)
        confirmLocalReadDev(BetaGenesisReadScope.REALITY_HISTORY,60_000)
    }

    @Test fun h01EmptyAndIndependentGrants() {
        val f=Fixture();val hashes=f.hashes()
        f.readOwner().use { o ->
            o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ)
            o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ)
            o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_SEARCH)
            assertEquals(BetaGenesisReadResult.Denied,o.historyCut(WorkspaceHistoryQuery(),RealityTimedReceiptQuery()))
            assertTrue(runCatching { o.confirmLocalReadDev(BetaGenesisReadScope.HISTORY_RECEIPT) }.isFailure)
        }
        f.withAuthority { a ->
            assertEquals(BetaGenesisReadResult.Denied,a.history())
            a.confirmWorkspaceHistory(); assertEquals(BetaGenesisReadResult.Denied,a.history())
            // Expiry remains fail-closed, even with both independent scopes.
            a.confirmWorkspaceHistory(1L);a.confirmRealityHistory(1L)
            android.os.SystemClock.sleep(10L)
            assertEquals(BetaGenesisReadResult.Denied,a.history())
            a.confirmBoth()
            val started=System.nanoTime()
            val result=a.history()
            System.out.println("H01 authentic history elapsed ms="+(System.nanoTime()-started)/1_000_000L+" "+result::class.simpleName)
            val p=available(result)
            assertTrue(p.items.isEmpty());assertTrue(p.completeWithinTwoSources);assertFalse(p.globallyComplete)
            assertFalse(p.legacyUndatedReality);assertNull(p.next);assertEquals(2,p.canonicalSources.size)
        }
        assertEquals(hashes,f.hashes())
    }

    @Test fun h02NativeReceiptsAndTiedMessagesPaginateWithoutLoss() {
        val f=Fixture();f.send(chat,1);f.send(chat2,2)
        // Two real tied USER messages, limit1 cursor across the tie, one live grant session.
        f.withAuthority { a ->
            a.confirmBoth()
            val started=System.nanoTime()
            val first=available(a.history(1));val cursor=checkNotNull(first.next)
            val result=a.history(1,cursor)
            System.out.println("H02 tie two pages elapsed ms="+(System.nanoTime()-started)/1_000_000L+" "+result::class.simpleName)
            val second=available(result)
            assertEquals(listOf("history-message1","history-message2"),(first.items+second.items).map { it.opaqueId })
            assertEquals(setOf(200L),(first.items+second.items).map { it.timestampEpochMillis }.toSet())
            assertNull(second.next);assertTrue(second.completeWithinTwoSources)
        }
        f.select(chat)
        val receipts=listOf(checkNotNull(f.create(f.objective("one"))),checkNotNull(f.create(f.matter("one"))))
        f.archive(chat2);val hashes=f.hashes()
        f.withAuthority { a ->
            a.confirmBoth()
            val rows=mutableListOf<FaroV5ActivityItem>()
            var cursor:FaroBetaHistoryCursor?=null
            val started=System.nanoTime()
            do {
                val result=a.history(2,cursor)
                System.out.println("H02 mixed page elapsed ms="+(System.nanoTime()-started)/1_000_000L+" "+result::class.simpleName)
                val page=available(result);assertTrue(page.items.size<=2)
                rows+=page.items;cursor=page.next
                assertTrue(rows.size<=20)
            } while(cursor!=null)
            // Independent fresh explicit consent ONLY after completed pagination.
            a.confirmBoth();val whole=available(a.history(100))
            assertEquals(whole.items,rows);assertEquals(rows.size,rows.distinct().size)
            val messages=rows.filter { it.domain==FaroV5ActivityDomain.WORKSPACE_MESSAGE }
            assertEquals(listOf("history-message1","history-message2"),messages.filter { it.eventKind=="USER_ACCEPTED" }.map { it.opaqueId })
            assertEquals(setOf(200L),messages.filter { it.eventKind=="USER_ACCEPTED" }.map { it.timestampEpochMillis }.toSet())
            val committed=rows.filter { it.domain==FaroV5ActivityDomain.REALITY_RECEIPT }
            assertEquals(receipts.map { it.transactionId.value }.toSet(),committed.map { it.opaqueId }.toSet())
            assertTrue(committed.all { it.timeProvenance=="reality.receipt.commit_recorded_at_epoch_millis" && it.timestampEpochMillis>200L })
            assertFalse(whole.globallyComplete)
        }
        assertEquals(2L,f.count("SELECT count(*) FROM execution_receipt"))
        assertEquals(hashes,f.hashes())
    }

    @Test fun h03ReceiptExactConsentAndOriginalIdentity() {
        val f=Fixture();val receipts=f.seed();val hashes=f.hashes()
        f.withAuthority { a ->
            a.confirmBoth();assertTrue(available(a.history()).items.isNotEmpty())
            assertEquals(BetaGenesisReadResult.Denied,a.receipt(receipts[0].transactionId))
            a.confirmReceipt(receipts[0].transactionId,60_000)
            assertEquals(BetaGenesisReadResult.Denied,a.receipt(receipts[1].transactionId))
            a.revokeWorkspace();assertEquals(BetaGenesisReadResult.Denied,a.history())
            val start=System.nanoTime();val read=a.receipt(receipts[0].transactionId)
            System.out.println("H03 exact receipt after Workspace revocation elapsed ms="+(System.nanoTime()-start)/1_000_000L+" "+read::class.simpleName)
            assertEquals(receipts[0],available(read))
            a.revokeReceipt();assertEquals(BetaGenesisReadResult.Denied,a.receipt(receipts[0].transactionId))
        }
        assertEquals(hashes,f.hashes())
    }

    @Test fun h04CursorStaleAfterWorkspaceMutation() {
        val f=Fixture();f.seed()
        f.withAuthority { a ->
            a.confirmBoth();val next=checkNotNull(available(a.history(1)).next)
            f.send(ConversationId("history-chat3"),3)
            assertFalse(a.history(1,next) is BetaGenesisReadResult.Available)
            a.confirmBoth();assertTrue(available(a.history()).items.any { it.opaqueId=="history-message3" })
        }
    }

    @Test fun h05CutInvalidatedByNewActualReceipt() {
        val f=Fixture();f.seed()
        f.readOwner().use { o ->
            o.confirmBoth()
            val old=available(o.historyCut(WorkspaceHistoryQuery(limit=1),RealityTimedReceiptQuery(limit=1)))
            val start=System.nanoTime()
            val receipt=checkNotNull(f.create(f.objective("two",1)))
            val stale=o.validateHistoryCut(old)
            System.out.println("H05 actual new reviewed commit elapsed ms="+(System.nanoTime()-start)/1_000_000L+" stale="+stale::class.simpleName)
            // Real Apply can outlive the prior exact read grant on API35. Both
            // stale and expired must fail closed; consent afresh to measure the new cut.
            assertFalse(stale is BetaGenesisReadResult.Available)
            o.confirmBoth()
            val fresh=available(o.projectHistoryCut(WorkspaceHistoryQuery(limit=1),RealityTimedReceiptQuery(limit=1),null) { it })
            assertNotEquals(old.realityIdentity,fresh.realityIdentity)
            assertEquals(BetaGenesisReadResult.Denied,o.validateHistoryCut(old))
            o.confirmReceiptReadDev(receipt.transactionId,60_000);assertEquals(receipt,available(o.exactHistoryReceipt(receipt.transactionId)))
        }
    }

    @Test fun h06RevocationMidCutAndBeforePublication() {
        val f=Fixture();f.seed()
        f.readOwner().use { o ->
            o.confirmBoth()
            assertEquals(BetaGenesisReadResult.Denied,o.historyCutForTest(WorkspaceHistoryQuery(),RealityTimedReceiptQuery()) {
                if(it==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY)o.revokeDev(BetaGenesisReadScope.REALITY_HISTORY)
            })
        }
        f.withAuthority { a ->
            a.confirmBoth()
            assertEquals(BetaGenesisReadResult.Denied,a.historyForTest { a.revokeWorkspace() })
            assertEquals(BetaGenesisReadResult.Denied,a.history())
        }
    }

    @Test fun h07LifecycleForeignAndForgedCursorDenied() {
        val f=Fixture();f.seed();val g=Fixture()
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { s ->
            lateinit var old:FaroV5BetaAndroidHistoryAuthority
            lateinit var cursor:FaroBetaHistoryCursor
            s.onActivity { activity ->
                old=FaroV5BetaAndroidHistoryAuthority.openDev(activity,f.req,f.gate)
                old.confirmBoth();cursor=checkNotNull(available(old.history(1)).next)
                val forged=FaroBetaHistoryCursor(cursor.native,cursor.cut)
                assertEquals(BetaGenesisReadResult.Denied,old.history(1,forged))
            }
            s.moveToState(Lifecycle.State.CREATED)
            s.moveToState(Lifecycle.State.RESUMED)
            s.onActivity { assertEquals(BetaGenesisReadResult.Denied,old.history(1,cursor)) }
            s.recreate()
            s.onActivity { activity ->
                FaroV5BetaAndroidHistoryAuthority.openDev(activity,g.req,g.gate).use { fresh ->
                    fresh.confirmBoth();assertEquals(BetaGenesisReadResult.Denied,fresh.history(1,cursor))
                    assertTrue(available(fresh.history()).items.isEmpty())
                }
            }
        }
    }

    @Test fun h08UnknownBeforeCommitCannotProduceReceipt() {
        val f=Fixture();f.send(chat,1)
        assertNull(f.create(f.objective("not-committed"),true))
        assertEquals(0L,f.count("SELECT count(*) FROM execution_receipt"))
        f.readOwner().use { o ->
            o.confirmBoth()
            val cut=available(o.historyCut(WorkspaceHistoryQuery(),RealityTimedReceiptQuery()))
            assertTrue(cut.reality.receipts.isEmpty())
            for (prepared in f.preparedTransactions()) {
                o.confirmReceiptReadDev(prepared);assertNull(available(o.exactHistoryReceipt(prepared)))
            }
            val missing=TransactionId("missing-history-transaction")
            o.confirmReceiptReadDev(missing);assertNull(available(o.exactHistoryReceipt(missing)))
            assertEquals(BetaGenesisReadResult.Denied,o.exactHistoryReceipt(TransactionId("other-missing")))
        }
        assertEquals(0L,f.count("SELECT count(*) FROM execution_receipt"))
    }
}
