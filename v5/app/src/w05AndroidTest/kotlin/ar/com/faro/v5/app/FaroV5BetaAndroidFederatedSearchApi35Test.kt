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
import ar.com.faro.v5.control.search.CanonicalSearchCoordinator.Coverage
import ar.com.faro.v5.control.search.CanonicalSearchCoordinator.MatchField
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.workspace.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidFederatedSearchApi35Test {
    private val app:Context get()=InstrumentationRegistry.getInstrumentation().targetContext
    private val chat=ConversationId("beta-search-first")
    private val second=ConversationId("beta-search-second")
    private val ar=FinanceCurrencyCode.of("ARS")
    private val account=FinanceAccountCreate(FinanceAccountId.of("private-search-account-id"),
        FinanceAccountDisplayName.of("Caja sintética"),ar,FinanceAccountNature.CASH,0L)
    private val ws=BetaGenesisReadScope.WORKSPACE_SEARCH
    private val fin=BetaGenesisReadScope.FINANCE_SEARCH
    private val obj=BetaGenesisReadScope.OBJECTIVE_SEARCH
    private val mat=BetaGenesisReadScope.MATTER_SEARCH
    private val searchScopes=listOf(ws,fin,obj,mat)
    private val namespace=FaroV5WorkspaceSearchReadSource.NAMESPACE
    private val financeNamespace=FaroV5FinanceSearchReadSource.NAMESPACE
    private fun key(v:String)=IdempotencyKey("beta-search-"+v)
    private fun <T> value(r:BetaGenesisReadResult<T>):T {
        assertTrue("Authorized authentic search expected: "+r::class.simpleName,r is BetaGenesisReadResult.Available<*>)
        return (r as BetaGenesisReadResult.Available<T>).value
    }
    private fun display(r:BetaFinanceResult):BetaFinanceDisplay {
        assertTrue("Actual finance result expected: "+r::class.simpleName,r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun committed(r:BetaWorkspaceMutationResult):BetaWorkspaceReceipt {
        assertTrue("Actual Workspace receipt expected: "+r::class.simpleName,r is BetaWorkspaceMutationResult.Committed)
        return (r as BetaWorkspaceMutationResult.Committed).receipt
    }
    private fun BetaGenesisWorkspaceMutationDev.perform(i:BetaWorkspaceIntent):BetaWorkspaceReceipt {
        confirmLocalMutationDev(i);return committed(execute(i))
    }
    private fun context(r:BetaWorkspaceReceipt)=BetaWorkspaceContext(r.currentRevision,r.selectedDraft?.conversationId)
    private fun save(r:BetaWorkspaceReceipt,text:String,id:String):BetaWorkspaceIntent.Save {
        val d=checkNotNull(r.selectedDraft)
        return BetaWorkspaceIntent.Save(context(r),ConversationDraftSaveRequest(d.conversationId,d.authorityToken,d.revision,text,key(id)))
    }
    private fun send(r:BetaWorkspaceReceipt):BetaWorkspaceIntent.Send {
        val d=checkNotNull(r.selectedDraft)
        return BetaWorkspaceIntent.Send(context(r),ConversationDraftSendRequest(
            ConversationDraftSendCandidate(d.conversationId,d.authorityToken,d.revision,d.text),
            ConversationMessageId("beta-search-msg"),ConversationTurnId("beta-search-turn"),200L,key("send")))
    }

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-federated-search"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val identity get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req)
        val root get()=identity.expectedRoot
        val stage get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun reader()=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun writer()=BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun controller(scenario:ActivityScenario<FaroV5V2CoreDevActivity>):FaroV5BetaAndroidReadAuthority {
            lateinit var c:FaroV5BetaAndroidReadAuthority
            scenario.onActivity { c=FaroV5BetaAndroidReadAuthority.openDev(it,req,gate) };return c
        }
        fun count(file:String,sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve(file).toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db -> db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) } }
        }
        fun workspace():WorkspaceRevisionSnapshot=reader().use { o ->
            o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000L);value(o.workspace())
        }
        fun finance():FinanceSnapshot=reader().use { o ->
            o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L);value(o.finance())
        }
        fun counts()=listOf(workspace().revision,finance().revision,
            count("workspace.db","SELECT count(*) FROM workspace_receipt"),
            count("workspace.db","SELECT count(*) FROM workspace_message"),
            count("reality.db","SELECT count(*) FROM execution_receipt"),
            count("reality.db","SELECT count(*) FROM finance_entry"),
            count("reality.db","SELECT count(*) FROM apply_attempt"),
            count("reality.db","SELECT count(*) FROM reality_outbox"))
        fun create(title:String):BetaWorkspaceReceipt=writer().use { o ->
            val c=o.perform(BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,key("create")))
            o.perform(BetaWorkspaceIntent.Rename(context(c),chat,title,key("rename")))
        }
        fun financeEntry(workspaceRevision:Long):BetaFinanceDisplay {
            val created=BetaGenesisFinanceAccountDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                val i=BetaFinanceAccountIntent("search-account",chat,account,0L)
                fun run(a:BetaFinanceAction):BetaFinanceDisplay {
                    o.confirmWorkspaceGestureDev(a);if(a.requiresFinance)o.confirmFinanceGestureDev(a)
                    return display(o.execute(a))
                }
                val p=run(BetaFinanceAction(i,BetaFinanceGesture.OPEN_REVIEW,workspaceRevision))
                val a=run(BetaFinanceAction(i,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
                run(BetaFinanceAction(i,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context))
            }
            assertEquals(ConversationPlanReviewState.COMMITTED,created.state);assertNotNull(created.receipt)
            val now=System.currentTimeMillis()-1000L
            val intent=BetaFinanceEntryIntent("search-income",chat,FinanceEntryRecord(
                FinanceEntryId.of("hidden-search-entry-id"),account.accountId,87654321L,FinanceEntryKind.INCOME,
                FinanceEntryConcept.of("Café ingreso"),FinanceEntryCategory.of("searchcategory"),
                now,now,"beta-local-synthetic-dev"),1L,ar)
            return BetaGenesisFinanceEntryDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                fun run(a:BetaFinanceEntryAction):BetaFinanceDisplay {
                    o.confirmWorkspaceGestureDev(a);if(a.requiresFinance)o.confirmFinanceGestureDev(a)
                    return display(o.execute(a))
                }
                val p=run(BetaFinanceEntryAction(intent,BetaFinanceGesture.OPEN_REVIEW,created.workspaceRevision))
                val a=run(BetaFinanceEntryAction(intent,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
                run(BetaFinanceEntryAction(intent,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context)).also {
                    assertEquals(ConversationPlanReviewState.COMMITTED,it.state)
                    assertNotNull(it.receipt);assertNotEquals(created.receipt?.receiptId,it.receipt?.receiptId)
                }
            }
        }
    }
    private fun confirm(s:ActivityScenario<FaroV5V2CoreDevActivity>,c:FaroV5BetaAndroidReadAuthority,vararg scopes:BetaGenesisReadScope) =
        s.onActivity { for(scope in scopes)c.confirmLocalRead(scope,60_000L) }

    @Test fun s01AuthenticEmptyScopesAndLifecycle() {
        val f=Fixture();val before=f.counts()
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { s ->
            val c=f.controller(s)
            assertEquals(BetaGenesisReadResult.Denied,c.federatedSearch("anything"))
            confirm(s,c,BetaGenesisReadScope.WORKSPACE_READ,BetaGenesisReadScope.FINANCE_LEDGER_READ,
                BetaGenesisReadScope.OBJECTIVE_READ,BetaGenesisReadScope.MATTER_READ)
            assertEquals(BetaGenesisReadResult.Denied,c.federatedSearch("anything"))
            s.onActivity { for(scope in listOf(BetaGenesisReadScope.WORKSPACE_READ,BetaGenesisReadScope.FINANCE_LEDGER_READ,
                BetaGenesisReadScope.OBJECTIVE_READ,BetaGenesisReadScope.MATTER_READ))c.revoke(scope) }
            confirm(s,c,ws)
            val partial=value(c.federatedSearch("anything"));assertEquals(Coverage.PARTIAL,partial.coverage)
            assertEquals(4,partial.coverageBySource.size);assertEquals(Coverage.COMPLETE,partial.coverageBySource[namespace])
            assertEquals(3,partial.coverageBySource.values.count { it==Coverage.UNAVAILABLE });assertTrue(partial.hits.isEmpty())
            confirm(s,c,*searchScopes.toTypedArray())
            val empty=value(c.federatedSearch("anything"))
            assertEquals(Coverage.COMPLETE,empty.coverage);assertEquals(4,empty.coverageBySource.size);assertTrue(empty.hits.isEmpty())
            assertEquals(BetaGenesisReadResult.Denied,c.workspace());assertEquals(BetaGenesisReadResult.Denied,c.finance())
            assertEquals(BetaGenesisReadResult.Denied,c.objectives());assertEquals(BetaGenesisReadResult.Denied,c.matters())
            assertEquals(BetaGenesisReadResult.Unavailable,c.federatedSearch(" ",20))
            confirm(s,c,ws);s.moveToState(Lifecycle.State.CREATED)
            assertEquals(BetaGenesisReadResult.Denied,c.conversationSearch("anything"))
            s.moveToState(Lifecycle.State.RESUMED);assertEquals(BetaGenesisReadResult.Denied,c.conversationSearch("anything"))
            confirm(s,c,ws);s.recreate();assertEquals(BetaGenesisReadResult.Denied,c.conversationSearch("anything"))
            assertEquals(BetaGenesisReadResult.Denied,f.controller(s).conversationSearch("anything"))
        }
        assertEquals(before,f.counts())
    }

    @Test fun s02ArchivedCanonicalTextBoundsAndDraftExclusion() {
        val f=Fixture();val first=f.create("Archivo técnico")
        f.writer().use { o ->
            val saved=o.perform(save(first,"Café histórico "+ "x".repeat(5000)+" endtruncated","long"))
            val sent=o.perform(send(saved));assertEquals(ConversationMessageState.ACCEPTED,sent.selectedTimeline?.messages?.single()?.state)
            val archived=o.perform(BetaWorkspaceIntent.Archive(context(sent),chat,true,key("archive")))
            assertNull(archived.selectedDraft)
            val created=o.perform(BetaWorkspaceIntent.Create(BetaWorkspaceContext(archived.currentRevision,null),second,300L,key("second")))
            val hidden=o.perform(save(created,"secretodraft","draft"))
            assertEquals("secretodraft",hidden.selectedDraft?.text)
        }
        val before=f.counts()
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { s ->
            val c=f.controller(s);confirm(s,c,ws)
            val q=value(c.conversationSearch("cafe historico"))
            assertEquals(Coverage.PARTIAL,q.coverage);assertEquals(1,q.hits.size)
            assertEquals(namespace,q.hits.single().key.namespace);assertEquals("Archivo técnico",q.hits.single().title)
            assertEquals(MatchField.BODY,q.hits.single().match);assertTrue(q.hits.single().key.documentId.matches(Regex("c:[0-9a-f]{64}")))
            assertEquals(before[0],q.hits.single().ownerRevision)
            confirm(s,c,ws);val hidden=value(c.conversationSearch("secretodraft"))
            assertTrue(hidden.hits.isEmpty());assertEquals(Coverage.PARTIAL,hidden.coverage)
            confirm(s,c,ws);val clipped=value(c.conversationSearch("endtruncated"))
            assertTrue(clipped.hits.isEmpty());assertEquals(Coverage.PARTIAL,clipped.coverage)
            assertEquals(second,f.workspace().workspace.activeConversationId)
        }
        assertEquals(before,f.counts())
    }

    @Test fun s03TwoPopulatedOwnersFederationIndependentAndMinimal() {
        val f=Fixture();val chatReceipt=f.create("Café conversación")
        val receipt=f.financeEntry(chatReceipt.currentRevision);assertNotNull(receipt.receipt)
        val before=f.counts()
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { s ->
            val c=f.controller(s);confirm(s,c,*searchScopes.toTypedArray())
            val all=value(c.federatedSearch("cafe"))
            assertEquals(Coverage.COMPLETE,all.coverage)
            assertEquals(setOf(namespace,financeNamespace),all.hits.map { it.key.namespace }.toSet())
            assertEquals(2,all.hits.size)
            assertTrue(all.hits.any { it.key.namespace==financeNamespace && it.title=="Café ingreso" &&
                it.key.documentId.matches(Regex("f:[0-9a-f]{64}")) && it.ownerRevision==before[1] })
            assertEquals(Coverage.COMPLETE,all.coverageBySource[FaroV5ObjectivesSearchReadSource.NAMESPACE])
            assertEquals(Coverage.COMPLETE,all.coverageBySource[FaroV5MattersSearchReadSource.NAMESPACE])
            for(secret in listOf("hidden-search-entry-id","private-search-account-id","87654321")) {
                confirm(s,c,*searchScopes.toTypedArray());assertTrue(value(c.federatedSearch(secret)).hits.isEmpty())
            }
            confirm(s,c,*searchScopes.toTypedArray());s.onActivity { c.revoke(fin) }
            val remaining=value(c.federatedSearch("cafe"));assertEquals(Coverage.PARTIAL,remaining.coverage)
            assertEquals(namespace,remaining.hits.single().key.namespace)
            assertEquals(Coverage.UNAVAILABLE,remaining.coverageBySource[financeNamespace])
            assertEquals(BetaGenesisReadResult.Denied,c.finance())
            confirm(s,c,*searchScopes.toTypedArray())
            assertEquals(BetaGenesisReadResult.Denied,c.federatedSearchForTest("cafe") { s.onActivity { c.revoke(fin) } })
        }
        assertEquals(before,f.counts())
    }

    @Test fun s05FourPopulatedOwnersAuthenticAndRevocable() {
        val f=Fixture()
        val finance=f.financeEntry(f.create("Café conversación").currentRevision)
        val oi=BetaPlanningCreateIntent.Objective("search-objective", chat,
            ObjectiveEditIntent(0L,300L,ObjectiveReviewedEdit(ObjectiveId.of("secret-obj-search"),
                ObjectiveTitle.of("Café objetivo"),ObjectiveDetail.of("detalle privado"))))
        val mi=BetaPlanningCreateIntent.Matter("search-matter",chat,
            MatterReviewIntent(MatterId.of("secret-matter-search"),0L,301L,MatterReviewChange.Create(
                MatterReviewForm(MatterTitle.of("Café asunto"),MatterDetail.of("detalle privado")))))
        val receipts=BetaGenesisPlanningCreateDev.openAndroidDev(f.proof(),f.gate).use { owner ->
            owner.foregroundEnteredDev()
            fun run(a:BetaPlanningAction):BetaPlanningDisplay {
                owner.confirmWorkspaceGestureDev(a)
                if(a.requiresOwner) {
                    if(a.intent is BetaPlanningCreateIntent.Objective)owner.confirmObjectiveGestureDev(a)
                    else owner.confirmMatterGestureDev(a)
                }
                val r=owner.execute(a);assertTrue(r is BetaPlanningResult.Observed)
                return (r as BetaPlanningResult.Observed).display
            }
            fun create(i:BetaPlanningCreateIntent,rev:Long):BetaPlanningDisplay {
                val p=run(BetaPlanningAction(i,BetaPlanningGesture.OPEN_REVIEW,rev))
                val a=run(BetaPlanningAction(i,BetaPlanningGesture.APPROVE,p.workspaceRevision,p.context))
                return run(BetaPlanningAction(i,BetaPlanningGesture.APPLY,a.workspaceRevision,a.context)).also {
                    assertEquals(ConversationPlanReviewState.COMMITTED,it.state);assertNotNull(it.receipt)
                }
            }
            val o=create(oi,finance.workspaceRevision)
            val m=create(mi,o.workspaceRevision)
            listOf(o.receipt,m.receipt)
        }
        assertNotEquals(receipts[0],receipts[1])
        assertEquals(1L,f.count("reality.db","SELECT count(*) FROM objective_record"))
        assertEquals(1L,f.count("reality.db","SELECT count(*) FROM matter_record"))
        val before=f.counts()
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            val c=f.controller(scenario)
            confirm(scenario,c,*searchScopes.toTypedArray())
            val result=value(c.federatedSearch("cafe"))
            val on=FaroV5ObjectivesSearchReadSource.NAMESPACE
            val mn=FaroV5MattersSearchReadSource.NAMESPACE
            assertEquals(Coverage.COMPLETE,result.coverage)
            assertEquals(setOf(namespace,financeNamespace,on,mn),result.hits.map { it.key.namespace }.toSet())
            assertEquals(4,result.hits.size)
            assertTrue(result.hits.any { it.key.namespace==on && it.title=="Café objetivo" &&
                it.key.documentId.matches(Regex("o:[a-f0-9]{64}")) && it.ownerRevision==1L })
            assertTrue(result.hits.any { it.key.namespace==mn && it.title=="Café asunto" &&
                it.key.documentId.matches(Regex("m:[a-f0-9]{64}")) && it.ownerRevision==1L })
            for(scope in listOf(obj,mat)) {
                confirm(scenario,c,*searchScopes.toTypedArray());scenario.onActivity { c.revoke(scope) }
                val partial=value(c.federatedSearch("cafe"))
                val denied=if(scope==obj)on else mn
                assertEquals(Coverage.PARTIAL,partial.coverage)
                assertEquals(Coverage.UNAVAILABLE,partial.coverageBySource[denied])
                assertTrue(partial.hits.none { it.key.namespace==denied })
                assertEquals(3,partial.hits.size)
            }
            confirm(scenario,c,*searchScopes.toTypedArray())
            assertTrue(value(c.federatedSearch("secret-obj-search")).hits.isEmpty())
            confirm(scenario,c,*searchScopes.toTypedArray())
            assertTrue(value(c.federatedSearch("secret-matter-search")).hits.isEmpty())
            confirm(scenario,c,*searchScopes.toTypedArray())
            assertEquals(BetaGenesisReadResult.Denied,c.federatedSearchForTest("cafe") {
                scenario.onActivity { c.revoke(mat) }
            })
        }
        assertEquals(before,f.counts())
    }

    @Test fun s04NativeRevisionForeignRootExpiryAndFinalRevocation() {
        val f=Fixture();val g=Fixture();val original=f.create("Título original")
        f.reader().use { a ->
            a.confirmLocalReadDev(ws,60_000L)
            val cut=value(a.searchCuts(setOf(ws)));assertEquals(Unit,value(a.validateSearchCuts(cut)))
            f.reader().use { b -> b.confirmLocalReadDev(ws,60_000L);assertEquals(BetaGenesisReadResult.Denied,b.validateSearchCuts(cut)) }
            g.reader().use { b -> b.confirmLocalReadDev(ws,60_000L);assertEquals(BetaGenesisReadResult.Denied,b.validateSearchCuts(cut)) }
            a.foregroundLostDev();a.foregroundEnteredDev();a.confirmLocalReadDev(ws,60_000L)
            assertEquals(BetaGenesisReadResult.Denied,a.validateSearchCuts(cut))
            assertEquals(BetaGenesisReadResult.Denied,a.searchCutsForTest(setOf(ws)) {
                if(it==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY)a.revokeDev(ws)
            })
            a.confirmLocalReadDev(ws,1L);Thread.sleep(20);assertEquals(BetaGenesisReadResult.Denied,a.searchCuts(setOf(ws)))
        }
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { s ->
            val c=f.controller(s);confirm(s,c,ws)
            var renamed:BetaWorkspaceReceipt?=null
            assertEquals(BetaGenesisReadResult.Unavailable,c.conversationSearchForTest("original") {
                f.writer().use { o -> renamed=o.perform(BetaWorkspaceIntent.Rename(context(original),chat,"Título nuevo",key("new-title"))) }
            })
            assertNotNull(renamed);confirm(s,c,ws)
            val now=value(c.conversationSearch("nuevo"));assertEquals("Título nuevo",now.hits.single().title)
            confirm(s,c,ws);assertEquals(BetaGenesisReadResult.Denied,c.conversationSearchForTest("nuevo") { s.onActivity { c.revoke(ws) } })
            val phase=f.identity.anchor.resolve(BetaGenesisMaterialAdmission.RECORD)
            confirm(s,c,ws);java.nio.file.Files.move(phase,phase.resolveSibling("removed-search-phase"))
            assertEquals(BetaGenesisReadResult.Unavailable,c.conversationSearch("nuevo"))
            assertEquals(BetaGenesisReadResult.Denied,c.conversationSearch("nuevo"))
        }
    }
}
