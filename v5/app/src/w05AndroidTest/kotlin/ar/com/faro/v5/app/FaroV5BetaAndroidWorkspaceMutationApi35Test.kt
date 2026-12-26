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
import ar.com.faro.v5.workspace.*
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidWorkspaceMutationApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val initial = BetaWorkspaceContext(0L, null)
    private val chat = ConversationId("beta-local-chat")
    private val second = ConversationId("beta-local-second")
    private fun key(s: String) = IdempotencyKey("beta-c4a-" + s)
    private fun create() = BetaWorkspaceIntent.Create(initial, chat, 100L, key("create"))
    private fun denied(result: BetaWorkspaceMutationResult) = assertEquals(BetaWorkspaceMutationResult.Denied, result)
    private fun committed(result: BetaWorkspaceMutationResult): BetaWorkspaceReceipt {
        assertTrue("Expected canonical receipt, got " + result::class.simpleName, result is BetaWorkspaceMutationResult.Committed)
        return (result as BetaWorkspaceMutationResult.Committed).receipt
    }
    private fun context(receipt: BetaWorkspaceReceipt) =
        BetaWorkspaceContext(receipt.currentRevision, receipt.selectedDraft?.conversationId)
    private fun save(receipt: BetaWorkspaceReceipt, text: String = "Mensaje sintético", id: String = "draft"): BetaWorkspaceIntent.Save {
        val draft = checkNotNull(receipt.selectedDraft)
        return BetaWorkspaceIntent.Save(context(receipt), ConversationDraftSaveRequest(
            draft.conversationId, draft.authorityToken, draft.revision, text, key(id)))
    }
    private fun send(receipt: BetaWorkspaceReceipt): BetaWorkspaceIntent.Send {
        val draft = checkNotNull(receipt.selectedDraft)
        return BetaWorkspaceIntent.Send(context(receipt), ConversationDraftSendRequest(
            ConversationDraftSendCandidate(draft.conversationId, draft.authorityToken, draft.revision, draft.text),
            ConversationMessageId("beta-local-message"), ConversationTurnId("beta-local-turn"), 200L, key("send")))
    }

    private inner class Fixture {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4a"),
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
        val db get() = stage.resolve("workspace.db")
        fun owner() = BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun read() = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate).use { o ->
            o.foregroundEnteredDev(); o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ, 60_000L)
            val result = o.workspace()
            assertTrue(result is BetaGenesisReadResult.Available<*>)
            (result as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value
        }
        // Independent read-only native SQLite oracle under the same root lease.
        fun count(sql: String, args: Array<String> = emptyArray()): Long =
            FileDevRootLease.acquireExisting(root, gate).use {
                SQLiteDatabase.openDatabase(db.toString(), null, SQLiteDatabase.OPEN_READONLY or
                    SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { native ->
                    native.rawQuery(sql, args).use { c -> check(c.moveToFirst()); c.getLong(0) }
                }
            }
        fun receipts(op: IdempotencyKey) = count("SELECT count(*) FROM workspace_receipt WHERE key=?", arrayOf(op.value))
        fun untouched(): Map<String, String> = listOf("reality.db", "commercial-evidence.db", "web-evidence.db", "auxiliary.db")
            .associateWith { name -> hash(stage.resolve(name)) } + Files.list(identity.anchor).use { stream ->
            stream.toList().associate { it.fileName.toString() to hash(it) }
        }
    }
    private fun hash(p: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)))
    private fun BetaGenesisWorkspaceMutationDev.perform(i: BetaWorkspaceIntent, recover: Boolean = false): BetaWorkspaceMutationResult {
        confirmLocalMutationDev(i, recover, 60_000L)
        return execute(i, recover)
    }

    @Test fun f01InitiallyEmptyReadGrantDoesNotWrite() {
        val f = Fixture()
        f.owner().use { w ->
            denied(w.execute(create()))
            val snapshot = f.read()
            assertEquals(0L, snapshot.revision); assertTrue(snapshot.workspace.conversations.isEmpty())
            denied(w.execute(create()))
            assertEquals(0L, f.receipts(create().key))
        }
    }

    @Test fun f02ExplicitCreateSelectStableInodeAndIdempotentReopen() {
        val f = Fixture(); val inode = Os.lstat(f.db.toString()).st_ino
        val i = create()
        f.owner().use { o ->
            val first = committed(o.perform(i))
            assertTrue(first.changed); assertFalse(first.replayed); assertEquals(1L, first.committedRevision)
            assertEquals(chat, first.selectedDraft?.conversationId); assertEquals("", first.selectedDraft?.text)
            denied(o.execute(i))
        }
        f.owner().use { o ->
            val original = committed(o.perform(i, true))
            assertTrue(original.replayed); assertEquals(1L, original.committedRevision)
            val reused = committed(o.perform(BetaWorkspaceIntent.Create(context(original), second, 102L, key("reuse"))))
            assertFalse(reused.changed); assertEquals(chat, reused.selectedDraft?.conversationId)
        }
        assertEquals(1L, f.receipts(i.key)); assertEquals(inode, Os.lstat(f.db.toString()).st_ino)
        val state = f.read(); assertEquals(chat, state.workspace.activeConversationId)
        assertEquals(1, state.workspace.conversations.size)
    }

    @Test fun f03DraftAuthorityRevisionSelectionAndConflict() {
        val f = Fixture()
        f.owner().use { o ->
            val first = committed(o.perform(create()))
            val draft = save(first)
            val saved = committed(o.perform(draft))
            assertEquals("Mensaje sintético", saved.selectedDraft?.text)
            val changed = draft.copy(request = draft.request.copy(text = "conflicting"))
            assertEquals(BetaWorkspaceMutationResult.Rejected, o.perform(changed))
            val stale = draft.copy(request = draft.request.copy(idempotencyKey = key("stale")))
            assertEquals(BetaWorkspaceMutationResult.Rejected, o.perform(stale))
            val wrong = save(saved, "wrong", "foreign").let { it.copy(request = it.request.copy(authorityToken = "foreign")) }
            assertEquals(BetaWorkspaceMutationResult.Rejected, o.perform(wrong))
            val next = committed(o.perform(BetaWorkspaceIntent.Create(context(saved), second, 103, key("second"))))
            assertEquals(second, next.selectedDraft?.conversationId)
            val selected = committed(o.perform(BetaWorkspaceIntent.Select(context(next), chat, key("select"))))
            assertEquals(chat, selected.selectedDraft?.conversationId)
            assertEquals("Mensaje sintético", selected.selectedDraft?.text)
            assertEquals(0L, f.receipts(stale.key)); assertEquals(0L, f.receipts(wrong.key))
        }
    }

    @Test fun f04ActualSendClearsDraftAndUniqueReceipt() {
        val f = Fixture()
        f.owner().use { o ->
            val created = committed(o.perform(create()))
            val saved = committed(o.perform(save(created)))
            val message = send(saved)
            val sent = committed(o.perform(message))
            assertEquals("", sent.selectedDraft?.text)
            val actual = checkNotNull(sent.selectedTimeline).messages.single()
            assertEquals(message.request.messageId, actual.id)
            assertEquals(ConversationMessageRole.USER, actual.role)
            assertEquals(ConversationMessageState.ACCEPTED, actual.state)
            assertEquals(message.request.candidate.text, actual.text)
            val replay = committed(o.perform(message)); assertTrue(replay.replayed)
            assertEquals(sent.committedRevision, replay.committedRevision)
            val changed = message.copy(request = message.request.copy(messageId = ConversationMessageId("changed")))
            assertEquals(BetaWorkspaceMutationResult.Rejected, o.perform(changed))
            assertEquals(1L, f.receipts(message.key))
            assertEquals(1L, f.count("SELECT count(*) FROM workspace_message"))
        }
    }

    @Test fun f05RevocationAndExpiryAtCommitRollBackEverything() {
        val f = Fixture(); val untouched = f.untouched()
        f.owner().use { o ->
            val first = committed(o.perform(create()))
            val draft = save(first)
            o.confirmLocalMutationDev(draft)
            var reached = false
            denied(o.executeForTest(draft) {
                if (it == BetaGenesisWorkspaceMutationDev.Edge.BEFORE_COMMIT) { reached = true; o.revokeDev() }
            })
            assertTrue(reached); assertEquals(0L, f.receipts(draft.key))
            val saved = committed(o.perform(draft))
            val message = send(saved)
            val started = System.nanoTime()
            o.confirmLocalMutationDev(message, validForMillis = 60_000)
            var expiryAtCommit = false
            denied(o.executeForTest(message) {
                if (it == BetaGenesisWorkspaceMutationDev.Edge.BEFORE_COMMIT) {
                    expiryAtCommit = true
                    while (System.nanoTime() - started < 60_100_000_000L) Thread.sleep(25)
                }
            })
            assertTrue(expiryAtCommit); assertEquals(0L, f.receipts(message.key))
            assertEquals(0L, f.count("SELECT count(*) FROM workspace_message"))
            val stillSaved = committed(o.perform(draft, true))
            assertEquals("Mensaje sintético", stillSaved.selectedDraft?.text)
            assertEquals(saved.currentRevision, stillSaved.currentRevision)
            assertEquals(untouched, f.untouched())
        }
    }

    @Test fun f06RealLifecycleRevokesExactGrantAndWrongRootDenied() {
        val f = Fixture(); val g = Fixture()
        val intent = create()
        f.owner().use { a -> g.owner().use { b ->
            a.confirmLocalMutationDev(intent)
            denied(b.execute(intent))
            val altered = intent.copy(atMillis = 999L)
            denied(a.execute(altered))
            a.revokeDev()
        } }
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidWorkspaceAuthority
            scenario.onActivity {
                controller = FaroV5BetaAndroidWorkspaceAuthority.openDev(it, f.req, f.gate)
                controller.confirmLocalMutation(intent)
            }
            scenario.moveToState(Lifecycle.State.CREATED); denied(controller.execute(intent))
            scenario.moveToState(Lifecycle.State.RESUMED); denied(controller.execute(intent))
            scenario.onActivity { controller.confirmLocalMutation(intent) }
            scenario.recreate(); denied(controller.execute(intent))
            scenario.onActivity {
                FaroV5BetaAndroidWorkspaceAuthority.openDev(it, f.req, f.gate).use { fresh ->
                    denied(fresh.execute(intent))
                }
            }
        }
        assertEquals(0L, f.receipts(intent.key)); assertEquals(0L, g.receipts(intent.key))
    }

    @Test fun f07UnknownAfterCommitReconcilesReadOnlyWithoutNewTurn() {
        val f = Fixture(); lateinit var request: BetaWorkspaceIntent.Send
        f.owner().use { o ->
            val missing = create()
            assertEquals(BetaWorkspaceMutationResult.Unknown, o.perform(missing, true))
            assertEquals(0L, f.receipts(missing.key))
            val created = committed(o.perform(missing))
            val draft = committed(o.perform(save(created)))
            request = send(draft)
            o.confirmLocalMutationDev(request)
            var committedEdge = false
            val lost = o.executeForTest(request) {
                if (it == BetaGenesisWorkspaceMutationDev.Edge.AFTER_COMMIT) {
                    committedEdge = true; error("injected lost acknowledgement")
                }
            }
            assertTrue(committedEdge); assertEquals(BetaWorkspaceMutationResult.Unknown, lost)
            denied(o.execute(request))
        }
        f.owner().use { fresh ->
            val proof = committed(fresh.perform(request, true))
            assertTrue(proof.replayed)
            assertEquals(1, checkNotNull(proof.selectedTimeline).messages.size)
            assertEquals("", proof.selectedDraft?.text)
            assertEquals(proof.committedRevision, committed(fresh.perform(request)).committedRevision)
        }
        assertEquals(1L, f.receipts(request.key))
        assertEquals(1L, f.count("SELECT count(*) FROM workspace_message"))
    }

    @Test fun f08ConcurrentLeasePhysicalReplacementCloseQuarantineAndNoOtherWrite() {
        val f = Fixture(); val untouched = f.untouched()
        val intent = create()
        f.owner().use { o ->
            o.confirmLocalMutationDev(intent)
            FileDevRootLease.acquireExisting(f.root, f.gate).use {
                assertEquals(BetaWorkspaceMutationResult.Unavailable, o.execute(intent))
            }
            assertEquals(0L, f.receipts(intent.key))
            assertEquals(untouched, f.untouched())
        }
        f.owner().use { o ->
            o.confirmLocalMutationDev(intent)
            val original = app.noBackupFilesDir.toPath().toRealPath().resolve("retained-workspace-" + UUID.randomUUID())
            Files.move(f.db, original); Files.copy(original, f.db, COPY_ATTRIBUTES)
            assertEquals(BetaWorkspaceMutationResult.Unavailable, o.execute(intent))
        }
        val g = Fixture(); val other = g.untouched()
        g.owner().use { o ->
            val result = committed(o.perform(create()))
            val draft = save(result)
            o.confirmLocalMutationDev(draft)
            val uncertain = o.executeForTest(draft) {
                if (it == BetaGenesisWorkspaceMutationDev.Edge.BEFORE_CLOSE)
                    throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
            }
            assertEquals(BetaWorkspaceMutationResult.Unknown, uncertain)
        }
        assertTrue(runCatching { FileDevRootLease.acquireExisting(g.root, SingleProcessMaterialWriteGate()) }
            .exceptionOrNull() is OverlappingFileLockException)
        assertEquals(other, g.untouched())
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
    }
}
