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
import ar.com.faro.v5.workspace.*
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.nio.channels.OverlappingFileLockException
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidCanonicalReadGraphApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val workspace = BetaGenesisReadScope.WORKSPACE_READ
    private val finance = BetaGenesisReadScope.FINANCE_LEDGER_READ
    private val household = BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ
    private val objective = BetaGenesisReadScope.OBJECTIVE_READ
    private val matter = BetaGenesisReadScope.MATTER_READ
    private inner class Fixture {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c3"),
            StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
        val gate = SingleProcessMaterialWriteGate()
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(), gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(), gate)
        }
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        val identity get() = FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req)
        val root get() = identity.expectedRoot
        val stage get() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun open() = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate)
        fun confirmed(scope: BetaGenesisReadScope) = open().also {
            it.foregroundEnteredDev(); it.confirmLocalReadDev(scope, 60_000L)
        }
    }
    private fun <T> value(result: BetaGenesisReadResult<T>): T {
        assertTrue("Expected real authorized read, got " + result, result is BetaGenesisReadResult.Available<*>)
        return (result as BetaGenesisReadResult.Available<T>).value
    }
    private fun denied(result: BetaGenesisReadResult<*>) = assertEquals(BetaGenesisReadResult.Denied, result)
    private fun unavailable(result: BetaGenesisReadResult<*>) = assertEquals(BetaGenesisReadResult.Unavailable, result)
    private fun bytes(path: Path) = Files.list(path).use { stream ->
        stream.filter { Files.isRegularFile(it) && !it.fileName.toString().endsWith("-wal") && !it.fileName.toString().endsWith("-shm") }
            .toList().associate { it.fileName.toString() to java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it))) }
    }

    @Test fun e01FiveCanonicalHandlesUnderOneLeaseInitiallyDenied() {
        val f = Fixture()
        f.open().use { o ->
            denied(o.workspace()); denied(o.finance()); denied(o.household()); denied(o.objectives()); denied(o.matters())
            o.foregroundEnteredDev(); denied(o.workspace())
            o.confirmLocalReadDev(workspace, 60_000)
            var opened = 0
            assertEquals(0L, value(o.workspaceForTest {
                if (it == BetaGenesisCanonicalReadGraph.Edge.OPENED_ALL) {
                    opened++
                    assertTrue(runCatching { FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()) }
                        .exceptionOrNull() is OverlappingFileLockException)
                }
            }).revision)
            assertEquals(1, opened)
        }
        FileDevRootLease.acquireExisting(f.root, f.gate).use { }
    }

    @Test fun e02WorkspaceTypedEmptyAndRevokedNotEmpty() {
        val f = Fixture()
        f.confirmed(workspace).use { o ->
            val snapshot = value(o.workspace())
            assertEquals(0L, snapshot.revision)
            assertTrue(snapshot.workspace.conversations.isEmpty())
            o.revokeDev(workspace); denied(o.workspace())
        }
    }

    @Test fun e03FinanceAndHouseholdIndependent() {
        val f = Fixture()
        f.confirmed(finance).use { o ->
            val ledger = value(o.finance())
            assertTrue(ledger.accounts.isEmpty()); assertTrue(ledger.entries.isEmpty())
            denied(o.household())
            o.confirmLocalReadDev(household, 60_000)
            assertNotNull(value(o.household()).kitchen)
            o.revokeDev(finance); denied(o.finance()); assertNotNull(value(o.household()).stock)
        }
    }

    @Test fun e04ObjectivesAndMattersIndependent() {
        val f = Fixture()
        f.confirmed(objective).use { o ->
            assertTrue(value(o.objectives()).objectives.isEmpty()); denied(o.matters())
            o.confirmLocalReadDev(matter, 60_000)
            assertTrue(value(o.matters()).matters.isEmpty())
            o.revokeDev(objective); denied(o.objectives()); assertTrue(value(o.matters()).matters.isEmpty())
        }
    }

    @Test fun e05RootPrincipalSessionAndPurposeNotTransferable() {
        val f = Fixture(); val g = Fixture()
        f.confirmed(workspace).use { a ->
            f.open().use { b ->
                b.foregroundEnteredDev(); denied(b.workspace()); denied(b.finance())
                g.open().use { c ->
                    c.foregroundEnteredDev(); denied(c.workspace())
                    assertTrue(value(a.workspace()).workspace.conversations.isEmpty())
                }
            }
            denied(a.finance())
            a.foregroundLostDev(); a.foregroundEnteredDev(); denied(a.workspace())
        }
    }

    @Test fun e06RealActivityPauseRotationAndExpiryRevoke() {
        val f = Fixture()
        f.confirmed(workspace).use { o ->
            o.confirmLocalReadDev(workspace, 1)
            Thread.sleep(20)
            denied(o.workspace())
        }
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidReadAuthority
            scenario.onActivity {
                controller = FaroV5BetaAndroidReadAuthority.openDev(it, f.req, f.gate)
                controller.confirmLocalRead(workspace, 60_000)
            }
            assertEquals(0L, value(controller.workspace()).revision)
            scenario.moveToState(Lifecycle.State.CREATED)
            denied(controller.workspace())
            scenario.moveToState(Lifecycle.State.RESUMED)
            denied(controller.workspace())
            scenario.onActivity { controller.confirmLocalRead(workspace, 60_000) }
            scenario.recreate(); denied(controller.workspace())
            scenario.onActivity {
                FaroV5BetaAndroidReadAuthority.openDev(it, f.req, f.gate).use { fresh ->
                    denied(fresh.workspace())
                }
            }
        }
    }

    @Test fun e07OriginalPhasePointerReplacementAndConcurrentLeaseFailClosed() {
        val f = Fixture()
        f.confirmed(workspace).use { o ->
            FileDevRootLease.acquireExisting(f.root, f.gate).use { unavailable(o.workspace()) }
            denied(o.workspace())
        }
        val phase = f.identity.anchor.resolve(BetaGenesisMaterialAdmission.RECORD)
        f.confirmed(workspace).use { o ->
            Files.move(phase, f.identity.anchor.resolve("removed-original-phase"))
            unavailable(o.workspace()); denied(o.workspace())
        }
        assertTrue(runCatching { f.open() }.isFailure)
        val g = Fixture()
        g.confirmed(workspace).use { o ->
            val pointer = g.root.resolve("bootstrap/active/" + FileBetaGenesisFirstPointer.FINAL)
            val original = g.identity.anchor.parent.resolve("retained-" + UUID.randomUUID())
            Files.move(pointer, original); Files.copy(original, pointer, COPY_ATTRIBUTES)
            unavailable(o.workspace())
        }
    }

    @Test fun e08ActualWorkspaceWalRowSameInodeVisible() {
        val f = Fixture()
        f.confirmed(workspace).use { o ->
            val path = f.stage.resolve("workspace.db")
            val inode = Os.lstat(path.toString()).st_ino
            val db = FileDevRootLease.acquireExisting(f.root, f.gate).use {
                SQLiteDatabase.openDatabase(path.toString(), null, SQLiteDatabase.OPEN_READWRITE or
                    SQLiteDatabase.NO_LOCALIZED_COLLATORS or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING).also { database ->
                    database.rawQuery("PRAGMA wal_autocheckpoint=0", null).use { check(it.moveToFirst()) }
                    database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { check(it.moveToFirst() && it.getLong(0) == 0L) }
                    database.beginTransaction()
                    try {
                        database.execSQL("INSERT INTO workspace_conversation VALUES ('beta-c3-chat','Sintetico',1,0,0,0)")
                        database.execSQL("UPDATE workspace_meta SET revision=1,active_id='beta-c3-chat' WHERE singleton=1")
                        database.setTransactionSuccessful()
                    } finally { database.endTransaction() }
                }
            }
            // Independent synthetic fixture native handle ONLY, no writes during the read.
            // Keep it open to avoid implicit checkpoint; no copies of database/WAL.
            db.use {
                assertTrue(Files.size(f.stage.resolve("workspace.db-wal")) > 32)
                val before = Files.readAllBytes(path)
                val actual = value(o.workspace())
                assertEquals(1L, actual.revision)
                assertEquals("beta-c3-chat", actual.workspace.conversations.single().id.value)
                assertEquals(inode, Os.lstat(path.toString()).st_ino)
                assertArrayEquals(before, Files.readAllBytes(path))
            }
        }
    }

    @Test fun e09EscapedBorrowRevocationDuringQueryAndCloseQuarantine() {
        val f = Fixture()
        var escaped: BetaGenesisReadMaterialScope? = null
        BetaGenesisMaterialAdmission.borrowAndroidDev(f.proof(), f.gate) { escaped = it }
        assertTrue(runCatching { checkNotNull(escaped).requireLive() }.isFailure)
        f.confirmed(workspace).use { o ->
            denied(o.workspaceForTest {
                if (it == BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY) o.revokeDev(workspace)
            })
        }
        val g = Fixture()
        g.confirmed(workspace).use { o ->
            unavailable(o.workspaceForTest {
                if (it == BetaGenesisCanonicalReadGraph.Edge.BEFORE_CLOSE)
                    throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
            })
        }
        assertTrue(runCatching { FileDevRootLease.acquireExisting(g.root, SingleProcessMaterialWriteGate()) }
            .exceptionOrNull() is OverlappingFileLockException)
    }

    @Test fun e10NoApplyOrMutationNoInternet() {
        val f = Fixture()
        val before = bytes(f.stage); val history = bytes(f.identity.anchor)
        f.confirmed(workspace).use { o ->
            value(o.workspace())
            o.confirmLocalReadDev(finance, 60_000); value(o.finance())
            o.confirmLocalReadDev(objective, 60_000); value(o.objectives())
            o.confirmLocalReadDev(matter, 60_000); value(o.matters())
            o.confirmLocalReadDev(household, 60_000); value(o.household())
        }
        assertEquals(before, bytes(f.stage)); assertEquals(history, bytes(f.identity.anchor))
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
    }

    @Test fun e11SelectedReadbackActualTimelineDraftAndRevocation() {
        val f=Fixture();val first=ConversationId("beta-read-first");val second=ConversationId("beta-read-second")
        fun key(s:String)=IdempotencyKey("rb-"+s)
        fun context(r:BetaWorkspaceReceipt)=BetaWorkspaceContext(r.currentRevision,r.selectedDraft?.conversationId)
        var firstRev=0L
        var secondRev=0L
        BetaGenesisWorkspaceMutationDev.openAndroidDev(f.proof(),f.gate).use { o ->
            o.foregroundEnteredDev()
            fun run(i:BetaWorkspaceIntent):BetaWorkspaceReceipt {
                o.confirmLocalMutationDev(i,validForMillis=60_000L)
                return (o.execute(i) as BetaWorkspaceMutationResult.Committed).receipt
            }
            fun save(r:BetaWorkspaceReceipt,text:String,k:String):BetaWorkspaceReceipt {
                val draft=checkNotNull(r.selectedDraft)
                return run(BetaWorkspaceIntent.Save(context(r),ConversationDraftSaveRequest(
                    draft.conversationId,draft.authorityToken,draft.revision,text,key(k))))
            }
            val created=run(BetaWorkspaceIntent.Create(BetaWorkspaceContext(0,null),first,100,key("create")))
            val draft=save(created,"Mensaje local persistido","draft")
            val candidate=checkNotNull(draft.selectedDraft)
            val sent=run(BetaWorkspaceIntent.Send(context(draft),ConversationDraftSendRequest(
                ConversationDraftSendCandidate(first,candidate.authorityToken,candidate.revision,candidate.text),
                ConversationMessageId("rb-message"),ConversationTurnId("rb-turn"),200,key("send"))))
            val firstSaved=save(sent,"Borrador uno","draft-first")
            val next=run(BetaWorkspaceIntent.Create(context(firstSaved),second,300,key("second")))
            val secondSaved=save(next,"Borrador dos","draft-second");secondRev=secondSaved.currentRevision
            f.confirmed(workspace).use { r ->
                denied(r.selectedReadback(first,secondRev))
                val actual=value(r.selectedReadback(second,secondRev))
                assertEquals("Borrador dos",actual.draft.text);assertTrue(actual.timeline.messages.isEmpty())
            }
            firstRev=run(BetaWorkspaceIntent.Select(context(secondSaved),first,key("select"))).currentRevision
        }
        val before=bytes(f.stage);val anchor=bytes(f.identity.anchor)
        f.open().use { o ->
            o.foregroundEnteredDev();denied(o.selectedReadback(first,firstRev))
            o.confirmLocalReadDev(finance,60_000);denied(o.selectedReadback(first,firstRev))
            o.confirmLocalReadDev(workspace,60_000)
            val read=value(o.selectedReadback(first,firstRev))
            assertEquals(firstRev,read.workspaceRevision);assertEquals("Borrador uno",read.draft.text)
            val msg=read.timeline.messages.single()
            assertEquals("Mensaje local persistido",msg.text);assertEquals(ConversationMessageId("rb-message"),msg.id)
            denied(o.selectedReadback(first,secondRev));denied(o.selectedReadback(second,firstRev))
            denied(o.selectedReadbackForTest(first,firstRev) {
                if(it==BetaGenesisCanonicalReadGraph.Edge.AFTER_QUERY)o.revokeDev(workspace)
            })
            denied(o.selectedReadback(first,firstRev))
        }
        assertEquals(before,bytes(f.stage));assertEquals(anchor,bytes(f.identity.anchor))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { sc ->
            lateinit var c:FaroV5BetaAndroidReadAuthority
            sc.onActivity { c=FaroV5BetaAndroidReadAuthority.openDev(it,f.req,f.gate);c.confirmLocalRead(workspace,60_000) }
            assertEquals("Borrador uno",value(c.selectedReadback(first,firstRev)).draft.text)
            sc.moveToState(Lifecycle.State.CREATED);denied(c.selectedReadback(first,firstRev))
            sc.moveToState(Lifecycle.State.RESUMED);denied(c.selectedReadback(first,firstRev))
        }
    }
}
