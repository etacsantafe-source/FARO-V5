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
import ar.com.faro.v5.workspace.*
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidBookmarksApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat1=ConversationId("bookmark-chat1")
    private val chat2=ConversationId("bookmark-chat2")
    private val source1=BetaBookmarkSource(chat1,ConversationMessageId("bookmark-msg1"))
    private val source2=BetaBookmarkSource(chat2,ConversationMessageId("bookmark-msg2"))
    private val folder=BookmarkFolderId("folder")
    private val id1=BookmarkId("a")
    private val id2=BookmarkId("b")
    private fun key(s:String)=IdempotencyKey("beta-bookmark-$s")
    private fun receiptContext(r:BetaWorkspaceReceipt)=BetaWorkspaceContext(r.currentRevision,r.selectedDraft?.conversationId)
    private fun BetaGenesisWorkspaceMutationDev.perform(i:BetaWorkspaceIntent):BetaWorkspaceReceipt {
        confirmLocalMutationDev(i)
        val result=execute(i)
        assertTrue("Canonical Workspace mutation: "+result::class.simpleName,result is BetaWorkspaceMutationResult.Committed)
        return (result as BetaWorkspaceMutationResult.Committed).receipt
    }
    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(),MaintenanceOperationId("beta-bookmarks"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        val phase:BetaGenesisMaterialAdmission.Evidence
        val actionRoot=BetaBookmarkRoot(req.installationId,req.descriptor.generationId.value)
        var context:BetaWorkspaceContext
        lateinit var canonicalToken:String
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            phase=BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
            context=BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                var ctx=BetaWorkspaceContext(0,null)
                for ((n,source) in listOf(source1,source2).withIndex()) {
                    val create=w.perform(BetaWorkspaceIntent.Create(ctx,source.conversation,100L+n,key("create$n")))
                    val d=checkNotNull(create.selectedDraft)
                    assertEquals(source.conversation,d.conversationId)
                    val saved=w.perform(BetaWorkspaceIntent.Save(receiptContext(create),ConversationDraftSaveRequest(
                        d.conversationId,d.authorityToken,d.revision,"Mensaje sintético $n",key("draft$n"))))
                    val sd=checkNotNull(saved.selectedDraft)
                    canonicalToken=sd.authorityToken
                    val sent=w.perform(BetaWorkspaceIntent.Send(receiptContext(saved),ConversationDraftSendRequest(
                        ConversationDraftSendCandidate(sd.conversationId,sd.authorityToken,sd.revision,sd.text),
                        source.message,ConversationTurnId("bookmark-turn$n"),200L+n,key("send$n"))))
                    ctx=receiptContext(sent)
                }
                ctx
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val identity get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req)
        val root get()=identity.expectedRoot
        val stage get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun owner()=BetaGenesisBookmarkDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun select(chat:ConversationId) {
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                context=receiptContext(w.perform(BetaWorkspaceIntent.Select(context,chat,key("select-"+chat.value+context.revision))))
            }
        }
        fun archive(chat:ConversationId) {
            BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { w ->
                w.foregroundEnteredDev()
                val before=context
                val result=w.perform(BetaWorkspaceIntent.Archive(before,chat,true,key("archive-"+chat.value)))
                context=BetaWorkspaceContext(result.currentRevision, before.selected)
            }
        }
        fun action(revision:Long,name:String,change:BetaBookmarkChange)=BetaBookmarkAction.Mutation(actionRoot,context,revision,key(name),change)
        fun read(limit:Int=50)=BetaBookmarkAction.Read(actionRoot,context,limit=limit)
        fun count(sql:String,args:Array<String> = emptyArray()):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve("auxiliary.db").toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,args).use { c -> check(c.moveToFirst());c.getLong(0) }
            }
        }
        fun receipts()=count("SELECT count(*) FROM bookmark_receipt")
        fun untouched()=listOf("reality.db","workspace.db","commercial-evidence.db","web-evidence.db").associateWith { name ->
            java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(stage.resolve(name))))
        }
        fun both(o:BetaGenesisBookmarkDev) {
            select(chat1);saved(o.perform(action(0,"add1",BetaBookmarkChange.Add(id1,source1))),1)
            select(chat2);saved(o.perform(action(1,"add2",BetaBookmarkChange.Add(id2,source2))),2)
        }
    }
    private fun BetaGenesisBookmarkDev.grant(action:BetaBookmarkAction) { confirmWorkspaceDev(action);confirmBookmarksDev(action) }
    private fun BetaGenesisBookmarkDev.perform(action:BetaBookmarkAction):BetaBookmarkResult { grant(action);return execute(action) }
    private fun saved(r:BetaBookmarkResult,rev:Long,replay:Boolean=false)=assertEquals(BetaBookmarkResult.Saved(rev,replay),r)
    private fun page(r:BetaBookmarkResult):BetaBookmarkResult.Page {
        assertTrue("Expected page: "+r::class.simpleName,r is BetaBookmarkResult.Page)
        return r as BetaBookmarkResult.Page
    }

    @Test fun b01AllEightOperationsNativeAtomicReceipts() {
        val f=Fixture()
        assertEquals(4L,f.count("PRAGMA user_version"))
        f.owner().use { o ->
            assertTrue(page(o.perform(f.read())).rows.isEmpty())
            assertEquals(0L,f.receipts())
            f.both(o)
            val untouched=f.untouched()
            val first=page(o.perform(f.read(1)));assertEquals(listOf(id1),first.rows.map { it.id });assertTrue(first.hasMore)
            val second=page(o.perform(BetaBookmarkAction.Read(f.actionRoot,f.context,id1,1)));assertEquals(listOf(id2),second.rows.map { it.id });assertFalse(second.hasMore)
            saved(o.perform(f.action(2,"folder-create",BetaBookmarkChange.CreateFolder(BookmarkFolder(folder,"Trabajo")))),3)
            saved(o.perform(f.action(3,"folder-rename",BetaBookmarkChange.RenameFolder(folder,"Importante"))),4)
            saved(o.perform(f.action(4,"favorite",BetaBookmarkChange.Favorite(id1,source1,true))),5)
            saved(o.perform(f.action(5,"assign",BetaBookmarkChange.Assign(id1,source1,folder))),6)
            assertEquals(BetaBookmarkResult.Rejected(BookmarkRejection.FOLDER_NOT_EMPTY),
                o.perform(f.action(6,"nonempty",BetaBookmarkChange.DeleteFolder(folder))))
            val p=page(o.perform(f.read()));assertEquals(6L,p.revision);assertEquals("Importante",p.folders.single().name)
            assertEquals(source1,p.rows.first().source);assertTrue(p.rows.first().favorite);assertEquals(folder,p.rows.first().folder)
            saved(o.perform(f.action(6,"remove",BetaBookmarkChange.Lifecycle(id1,source1,BookmarkLifecycle.REMOVED))),7)
            assertEquals(listOf(id2),page(o.perform(f.read())).rows.map { it.id })
            saved(o.perform(f.action(7,"restore",BetaBookmarkChange.Lifecycle(id1,source1,BookmarkLifecycle.ACTIVE))),8)
            saved(o.perform(f.action(8,"unassign",BetaBookmarkChange.Assign(id1,source1,null))),9)
            saved(o.perform(f.action(9,"delete",BetaBookmarkChange.DeleteFolder(folder))),10)
            val final=page(o.perform(f.read()));assertEquals(10L,final.revision);assertEquals(2,final.rows.size);assertTrue(final.folders.isEmpty())
            assertEquals(10L,f.receipts());assertEquals(2L,f.count("SELECT count(*) FROM bookmark_item"))
            assertEquals(1L,f.count("SELECT count(*) FROM bookmark_scope WHERE length(authority_digest)=64 AND revision=10"))
            assertEquals(0L,f.count("SELECT count(*) FROM bookmark_scope WHERE authority_digest=?",arrayOf(f.canonicalToken)))
            assertEquals(0L,f.count("SELECT count(*) FROM bookmark_receipt WHERE request_hash=?",arrayOf(f.canonicalToken)))
            assertEquals(untouched,f.untouched())
        }
    }
    @Test fun b02ExactGrantsSourceRevisionAndDuplicateDenial() {
        val f=Fixture(); f.owner().use { f.both(it) }
        f.owner().use { o ->
            val action=f.action(2,"favorite",BetaBookmarkChange.Favorite(id1,source1,true))
            o.confirmWorkspaceDev(action);assertEquals(BetaBookmarkResult.Denied,o.execute(action))
            o.revokeWorkspaceDev();o.confirmBookmarksDev(action);assertEquals(BetaBookmarkResult.Denied,o.execute(action))
            o.grant(action);assertEquals(BetaBookmarkResult.Denied,o.execute(action.copy(key=key("different"))))
            o.grant(action);o.revokeBookmarksDev();assertEquals(BetaBookmarkResult.Denied,o.execute(action))
            assertEquals(BetaBookmarkResult.Unavailable,o.perform(action.copy(change=BetaBookmarkChange.Favorite(id1,source2,true))))
            assertEquals(BetaBookmarkResult.Stale(2),o.perform(action.copy(expectedRevision=1)))
            assertEquals(BetaBookmarkResult.Rejected(BookmarkRejection.ALREADY_EXISTS),o.perform(f.action(2,"dup",BetaBookmarkChange.Add(BookmarkId("c"),source2))))
            val p=page(o.perform(f.read()));assertEquals(2L,p.revision);assertFalse(p.rows.first().favorite)
            assertEquals(2L,f.receipts())
        }
    }
    @Test fun b03RevokedLookaheadAndArchivedSourceFailClosed() {
        val f=Fixture()
        f.owner().use { o ->
            f.both(o);f.select(chat1);f.archive(chat2)
            assertEquals(BetaBookmarkResult.Unavailable,o.perform(f.read(1)))
            assertEquals(BetaBookmarkResult.Unavailable,o.perform(f.action(2,"archived",BetaBookmarkChange.Favorite(id2,source2,true))))
            assertEquals(2L,f.receipts())
        }
    }
    @Test fun b04UnknownReceiptReadOnlyAndNoDuplicate() {
        val f=Fixture();val action=f.action(0,"add",BetaBookmarkChange.Add(id2,source2))
        f.owner().use { o ->
            assertEquals(BetaBookmarkResult.Unknown,o.perform(action.copy(recoveryOnly=true)))
            assertEquals(0L,f.receipts())
            o.grant(action)
            assertEquals(BetaBookmarkResult.Denied,o.executeForTest(action) { if(it==BetaGenesisBookmarkDev.Edge.BEFORE_COMMIT)o.revokeBookmarksDev() })
            assertEquals(0L,f.receipts())
            o.grant(action)
            assertEquals(BetaBookmarkResult.Unknown,o.executeForTest(action) { if(it==BetaGenesisBookmarkDev.Edge.AFTER_COMMIT)error("lost ack") })
            assertEquals(1L,f.receipts())
        }
        f.owner().use { o ->
            saved(o.perform(action.copy(recoveryOnly=true)),1,true)
            assertEquals(BetaBookmarkResult.IdentityConflict,o.perform(action.copy(recoveryOnly=true,change=BetaBookmarkChange.Add(BookmarkId("different"),source2))))
            assertEquals(1L,page(o.perform(f.read())).revision)
            assertEquals(1L,f.receipts());assertEquals(1L,f.count("SELECT count(*) FROM bookmark_item"))
        }
    }
    @Test fun b05AndroidLifecycleAndIndependentRoot() {
        val f=Fixture();val g=Fixture()
        val a=f.action(0,"add",BetaBookmarkChange.Add(id2,source2))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller:FaroV5BetaAndroidBookmarkAuthority
            scenario.onActivity { controller=FaroV5BetaAndroidBookmarkAuthority.openDev(it,f.req,f.gate)
                controller.confirmWorkspace(a);controller.confirmBookmarks(a) }
            scenario.moveToState(Lifecycle.State.CREATED);assertEquals(BetaBookmarkResult.Denied,controller.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);assertEquals(BetaBookmarkResult.Denied,controller.execute(a))
            scenario.onActivity { controller.confirmWorkspace(a);controller.confirmBookmarks(a) }
            scenario.recreate();assertEquals(BetaBookmarkResult.Denied,controller.execute(a))
            scenario.onActivity { FaroV5BetaAndroidBookmarkAuthority.openDev(it,g.req,g.gate).use { fresh ->
                assertTrue(runCatching { fresh.confirmWorkspace(a) }.isFailure)
                assertTrue(runCatching { fresh.confirmBookmarks(a) }.isFailure)
                assertEquals(BetaBookmarkResult.Denied,fresh.execute(a))
            } }
        }
        assertEquals(0L,f.receipts());assertEquals(0L,g.receipts())
    }
    @Test fun b06AuxiliaryWitnessPurposeRootGateAndLifetime() {
        val f=Fixture()
        val generation=f.req.descriptor.generationId.value
        lateinit var old:FileDevRootLease.BetaAuxiliaryWitness
        lateinit var oldSignature:ByteArray
        FileDevRootLease.acquireExisting(f.root,f.gate).use { lease ->
            lease.withBorrowed(f.root,f.gate) {
                val a=lease.prepareBetaAuxiliaryChallenge(f.gate,f.req.installationId,generation,1L,
                    f.phase.phaseSha256,f.phase.material.materialPinSha256)
                assertTrue(runCatching { lease.prepareBetaRealityChallenge(f.gate,f.req.installationId,generation,1L,
                    f.phase.phaseSha256,f.phase.material.materialPinSha256) }.isFailure)
                val signature=javax.crypto.Mac.getInstance("HmacSHA256").apply { init(f.proof().key) }.doFinal(a.bytesToAuthenticate())
                oldSignature=signature.clone()
                old=lease.issueBetaAuxiliaryWitness(f.gate,a,signature)
                assertEquals(f.stage.resolve("auxiliary.db"),old.requireAuxiliaryFile(f.gate,generation,1L))
                assertTrue(runCatching { old.requireAuxiliaryFile(SingleProcessMaterialWriteGate(),generation,1L) }.isFailure)
                assertTrue(runCatching { old.requireAuxiliaryFile(f.gate,"wrong-generation",1L) }.isFailure)
                assertTrue(runCatching { lease.issueBetaAuxiliaryWitness(f.gate,a,signature) }.isFailure)
            }
            assertTrue(runCatching { old.requireAuxiliaryFile(f.gate,generation,1L) }.isFailure)
        }
        FileDevRootLease.acquireExisting(f.root,f.gate).use { lease ->
            lease.withBorrowed(f.root,f.gate) {
                val fresh=lease.prepareBetaAuxiliaryChallenge(f.gate,f.req.installationId,generation,1L,
                    f.phase.phaseSha256,f.phase.material.materialPinSha256)
                assertTrue(runCatching { lease.issueBetaAuxiliaryWitness(f.gate,fresh,oldSignature) }.isFailure)
            }
        }
        assertEquals(0L,f.receipts())
    }
}
