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
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.workspace.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidFinanceEntryApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-entry-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-entry-cash"), FinanceAccountDisplayName.of("Caja beta"),
        FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private fun display(result: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Expected authentic Review/result: " + result::class.simpleName, result is BetaFinanceResult.Observed)
        return (result as BetaFinanceResult.Observed).display
    }
    private fun denied(result: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied, result)
    private fun digest(path: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))

    private inner class Fixture(createChat: Boolean = true) {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4c"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4c-chat"))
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
        fun accountOwner() = BetaGenesisFinanceAccountDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun owner() = BetaGenesisFinanceEntryDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun createAccount(create: FinanceAccountCreate = account, expectedFinance: Long = 0L, workspace: Long = revision): BetaFinanceDisplay {
            val intent = BetaFinanceAccountIntent("create:" + create.accountId.value, chat, create, expectedFinance)
            return accountOwner().use { o ->
                val pending = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.OPEN_REVIEW, workspace)))
                val approved = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.APPROVE, pending.workspaceRevision, pending.context)))
                val committed = display(o.perform(BetaFinanceAction(intent, BetaFinanceGesture.APPLY, approved.workspaceRevision, approved.context)))
                assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
                assertNotNull(committed.receipt)
                committed
            }
        }
        fun entryCount() = count("SELECT count(*) FROM finance_entry")
        fun receiptCount() = count("SELECT count(*) FROM execution_receipt")
        fun committedCount() = count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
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
        fun noAccount() {
            assertEquals(0L, count("SELECT count(*) FROM finance_account"))
            assertEquals(0L, count("SELECT count(*) FROM execution_receipt"))
        }
        fun ledger(): FinanceSnapshot = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate).use { owner ->
            owner.foregroundEnteredDev(); owner.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ, 60_000L)
            val result = owner.finance()
            assertTrue(result is BetaGenesisReadResult.Available<*>)
            (result as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
        fun workspaceRevision(): Long = BetaGenesisReadGrantOwner.openAndroidDev(proof(), gate).use { owner ->
            owner.foregroundEnteredDev(); owner.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ, 60_000L)
            val result = owner.workspace()
            assertTrue(result is BetaGenesisReadResult.Available<*>)
            (result as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value.revision
        }
    }
    private fun BetaGenesisFinanceAccountDev.perform(action: BetaFinanceAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(action)
        if (action.requiresFinance) confirmFinanceGestureDev(action)
        return execute(action)
    }

    private fun entry(id: String = "income", kind: FinanceEntryKind = FinanceEntryKind.INCOME,
        amount: Long = 5000L, financeRevision: Long = 1L, accountId: FinanceAccountId = account.accountId,
        conversation: ConversationId = chat): BetaFinanceEntryIntent =
        BetaFinanceEntryIntent("request:$id", conversation, FinanceEntryRecord(
            FinanceEntryId.of(id), accountId, amount, kind, FinanceEntryConcept.of("Prueba sintética $id"),
            FinanceEntryCategory.of("beta-dev"), 4102488000000L, 4102488000000L, "beta-local-synthetic-dev"),
            financeRevision, FinanceCurrencyCode.of("ARS"))
    private fun open(intent: BetaFinanceEntryIntent, revision: Long) =
        BetaFinanceEntryAction(intent, BetaFinanceGesture.OPEN_REVIEW, revision)
    private fun action(intent: BetaFinanceEntryIntent, display: BetaFinanceDisplay, gesture: BetaFinanceGesture,
        revision: Long = display.workspaceRevision) =
        BetaFinanceEntryAction(intent, gesture, revision, display.context)
    private fun BetaGenesisFinanceEntryDev.perform(action: BetaFinanceEntryAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(action)
        if (action.requiresFinance) confirmFinanceGestureDev(action)
        return execute(action)
    }
    private fun BetaGenesisFinanceEntryDev.approved(intent: BetaFinanceEntryIntent, rev: Long): BetaFinanceDisplay {
        val pending = display(perform(open(intent, rev)))
        assertEquals(ConversationPlanReviewState.PENDING, pending.state)
        val approved = display(perform(action(intent, pending, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
        assertNull(approved.receipt)
        return approved
    }
    private fun BetaGenesisFinanceEntryDev.commit(intent: BetaFinanceEntryIntent, rev: Long): BetaFinanceDisplay {
        val approved = approved(intent, rev)
        val saved = display(perform(action(intent, approved, BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED, saved.state)
        assertNotNull(saved.receipt)
        assertEquals(approved.context.planFingerprint, saved.receipt?.planFingerprint)
        return saved
    }

    @Test fun h01CanonicalAccountAndNoInheritedGrant() {
        val f = Fixture(); val original = f.createAccount(); val req = open(entry(), original.workspaceRevision)
        f.accountOwner().use { old ->
            val prior = BetaFinanceAction(BetaFinanceAccountIntent("other", chat, account, 1L),
                BetaFinanceGesture.OPEN_REVIEW, original.workspaceRevision)
            old.confirmWorkspaceGestureDev(prior)
            assertEquals(0L, f.ledger().ledgerMinor(account.accountId))
            f.owner().use { fresh -> denied(fresh.execute(req)) }
        }
        assertEquals(0L, f.entryCount()); assertEquals(1L, f.receiptCount())
    }

    @Test fun h02ActualIncomeReviewApprovalApplyAndReadback() {
        val f = Fixture(); val existing = f.createAccount()
        val i = entry(); val original = digest(f.reality); val other = f.unaffected()
        f.owner().use { o ->
            val a = o.approved(i, existing.workspaceRevision)
            assertEquals(original, digest(f.reality))
            val apply = action(i, a, BetaFinanceGesture.APPLY)
            denied(o.execute(apply))
            o.confirmWorkspaceGestureDev(apply); denied(o.execute(apply))
            o.confirmFinanceGestureDev(apply)
            val saved = display(o.execute(apply))
            assertEquals(ConversationPlanReviewState.COMMITTED, saved.state)
            assertEquals(a.context.planFingerprint, saved.receipt?.planFingerprint)
            denied(o.execute(apply))
        }
        val ledger = f.ledger()
        assertEquals(2L, ledger.revision); assertEquals(5000L, ledger.ledgerMinor(account.accountId))
        assertEquals(i.command.entryId, ledger.entries.single().entryId)
        assertEquals(FinanceEntryKind.INCOME, ledger.entries.single().kind)
        assertEquals(2L, f.receiptCount()); assertEquals(2L, f.committedCount())
        assertEquals(other, f.unaffected())
    }

    @Test fun h03ActualExpenseRetainsIncomeAndUniqueReceipts() {
        val f = Fixture(); val c = f.createAccount()
        f.owner().use { o ->
            val inc = o.commit(entry(), c.workspaceRevision)
            val out = entry("expense", FinanceEntryKind.EXPENSE, 1234L, 2L)
            val exp = o.commit(out, inc.workspaceRevision)
            assertNotEquals(inc.receipt, exp.receipt)
            val recovered = display(o.perform(action(out, exp, BetaFinanceGesture.RECOVER)))
            assertEquals(exp.receipt, recovered.receipt)
        }
        val ledger = f.ledger()
        assertEquals(3L, ledger.revision); assertEquals(3766L, ledger.ledgerMinor(account.accountId))
        assertEquals(setOf(FinanceEntryKind.INCOME, FinanceEntryKind.EXPENSE), ledger.entries.map { it.kind }.toSet())
        assertEquals(3L, f.receiptCount()); assertEquals(3L, f.committedCount())
    }

    @Test fun h04WrongAccountCurrencyRevisionConflictAndInsufficientBalance() {
        val f = Fixture(); val c = f.createAccount()
        val i = entry()
        assertTrue(runCatching { i.copy(currency = FinanceCurrencyCode.of("USD")) }.isFailure)
        assertTrue(runCatching { i.copy(command = i.command.copy(amountMinor = 0L)) }.isFailure)
        f.owner().use { o ->
            denied(o.perform(open(entry(accountId = FinanceAccountId.of("missing")), c.workspaceRevision)))
            denied(o.perform(open(entry(financeRevision = 0L), c.workspaceRevision)))
            denied(o.perform(open(entry("expense", FinanceEntryKind.EXPENSE, 1L), c.workspaceRevision)))
            val pending = display(o.perform(open(i, c.workspaceRevision)))
            val altered = i.copy(command = i.command.copy(amountMinor = 4000L))
            denied(o.perform(open(altered, pending.workspaceRevision)))
            denied(o.perform(action(altered, pending, BetaFinanceGesture.APPROVE)))
            val approved = display(o.perform(action(i, pending, BetaFinanceGesture.APPROVE)))
            val wrong = action(i.copy(command = i.command.copy(kind = FinanceEntryKind.EXPENSE)), approved, BetaFinanceGesture.APPLY)
            denied(o.perform(wrong))
            val committed = display(o.perform(action(i, approved, BetaFinanceGesture.APPLY)))
            denied(o.perform(open(i.copy(requestId = "different", expectedFinanceRevision = 2L), committed.workspaceRevision)))
            denied(o.perform(open(entry("overflow", amount = Long.MAX_VALUE, financeRevision = 2L), committed.workspaceRevision)))
        }
        assertEquals(1L, f.entryCount()); assertEquals(5000L, f.ledger().ledgerMinor(account.accountId))
        assertEquals(2L, f.receiptCount())
    }

    @Test fun h05IndependentRevocationAtRealCommitRollsBack() {
        val f = Fixture(); val c = f.createAccount()
        val funded = f.owner().use { it.commit(entry("fund", amount = 8000L), c.workspaceRevision) }
        var workspace = funded.workspaceRevision
        for (revokeFinance in listOf(true, false)) {
            f.owner().use { o ->
                val i = entry("revoke-$revokeFinance",
                    if (revokeFinance) FinanceEntryKind.INCOME else FinanceEntryKind.EXPENSE,
                    1234L, 2L)
                val a = o.approved(i, workspace)
                val apply = action(i, a, BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
                var reached = false
                val result = o.executeForTest(apply) {
                    if (it == BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {
                        reached = true
                        if (revokeFinance) o.revokeFinanceDev() else o.revokeWorkspaceDev()
                    }
                }
                assertTrue("Final SQLite COMMIT boundary reached", reached)
                assertEquals(BetaFinanceResult.Unknown, result)
            }
            workspace = f.workspaceRevision()
            assertEquals(1L, f.entryCount()); assertEquals(2L, f.receiptCount())
            assertEquals(8000L, f.ledger().ledgerMinor(account.accountId))
        }
    }

    @Test fun h06LostAcknowledgementRecoveryUsesOriginalCommittedEntry() {
        val f = Fixture(); val c = f.createAccount(); val i = entry()
        lateinit var approved: BetaFinanceDisplay
        f.owner().use { o ->
            approved = o.approved(i, c.workspaceRevision)
            val apply = action(i, approved, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT) {
                    reached = true; error("lost acknowledgement after actual COMMIT")
                }
            })
            assertTrue(reached); denied(o.execute(apply))
        }
        assertEquals(1L, f.entryCount()); assertEquals(2L, f.receiptCount())
        f.owner().use { fresh ->
            val recover = action(i, approved, BetaFinanceGesture.RECOVER, f.workspaceRevision())
            val saved = display(fresh.perform(recover))
            assertEquals(ConversationPlanReviewState.COMMITTED, saved.state); assertNotNull(saved.receipt)
            assertEquals(saved.receipt, display(fresh.perform(action(i, saved, BetaFinanceGesture.RECOVER))).receipt)
        }
        assertEquals(1L, f.entryCount()); assertEquals(2L, f.receiptCount())
    }

    @Test fun h07PreparedUnknownNeverRestartsAndWrongChatDenied() {
        val f = Fixture(); val c = f.createAccount(); val i = entry()
        lateinit var approved: BetaFinanceDisplay
        f.owner().use { o ->
            approved = o.approved(i, c.workspaceRevision)
            val apply = action(i, approved, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN) {
                    reached = true; error("interruption before Reality transaction")
                }
            })
            assertTrue(reached)
        }
        assertEquals(1L, f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        f.owner().use { fresh ->
            val rev = f.workspaceRevision()
            assertEquals(BetaFinanceResult.Unknown, fresh.perform(action(i, approved, BetaFinanceGesture.RECOVER, rev)))
            val replay = fresh.perform(action(i, approved, BetaFinanceGesture.APPLY, rev))
            assertTrue(replay == BetaFinanceResult.Denied || replay == BetaFinanceResult.Unknown)
            denied(fresh.perform(open(entry("other", conversation = ConversationId("foreign-chat")), rev)))
        }
        assertEquals(0L, f.entryCount()); assertEquals(1L, f.receiptCount())
        assertEquals(2L, f.count("SELECT count(*) FROM apply_attempt"))
    }

    @Test fun h08TwoAccountsOnlySelectedCashChanged() {
        val f = Fixture(); val c = f.createAccount()
        val second = account.copy(accountId = FinanceAccountId.of("beta-other-cash"), displayName = FinanceAccountDisplayName.of("Otra caja"))
        val d = f.createAccount(second, 1L, c.workspaceRevision)
        val other = f.unaffected(); val inode = Os.lstat(f.reality.toString()).st_ino
        f.owner().use { o ->
            val inc = o.commit(entry(financeRevision = 2L), d.workspaceRevision)
            assertEquals(0L, f.ledger().ledgerMinor(second.accountId))
            o.commit(entry("other-income", amount = 1000L, financeRevision = 3L, accountId = second.accountId), inc.workspaceRevision)
        }
        val l = f.ledger()
        assertEquals(4L, l.revision); assertEquals(5000L, l.ledgerMinor(account.accountId))
        assertEquals(1000L, l.ledgerMinor(second.accountId)); assertEquals(2, l.accounts.size)
        assertEquals(4L, f.receiptCount()); assertEquals(other, f.unaffected())
        assertEquals(inode, Os.lstat(f.reality.toString()).st_ino)
    }

    @Test fun h09LifecycleAndExpiryNoPermissionInheritance() {
        val f = Fixture(); val c = f.createAccount(); val req = open(entry(), c.workspaceRevision)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidFinanceEntryAuthority
            scenario.onActivity {
                controller = FaroV5BetaAndroidFinanceEntryAuthority.openDev(it, f.req, f.gate)
                controller.confirmWorkspaceGesture(req)
            }
            scenario.moveToState(Lifecycle.State.CREATED); denied(controller.execute(req))
            scenario.moveToState(Lifecycle.State.RESUMED); denied(controller.execute(req))
            scenario.onActivity { controller.confirmWorkspaceGesture(req) }
            scenario.recreate(); denied(controller.execute(req))
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req, 1L)
            Thread.sleep(10L); denied(o.execute(req))
            o.confirmWorkspaceGestureDev(req); o.foregroundLostDev(); o.foregroundEnteredDev(); denied(o.execute(req))
        }
        assertEquals(0L, f.entryCount()); assertEquals(1L, f.receiptCount())
    }

    @Test fun h10NoEgressWrongRootOrUntrustedLegacyWitness() {
        val f = Fixture(); val c = f.createAccount(); val req = open(entry(), c.workspaceRevision)
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
        assertTrue(runCatching { entry().copy(command = entry().command.copy(provenanceLabel = "external")) }.isFailure)
        FileDevRootLease.acquireExisting(f.root, f.gate).use { lease ->
            lease.withBorrowed(f.root, f.gate) {
                assertTrue(runCatching { lease.issueW06RealityWitness(f.gate, f.req.descriptor.generationId.value,
                    1L, f.phase.material.materialPinSha256) {} }.isFailure)
            }
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req)
            val foreign = app.noBackupFilesDir.toPath().toRealPath().resolve("retained-entry-" + UUID.randomUUID())
            Files.move(f.reality, foreign); Files.copy(foreign, f.reality, COPY_ATTRIBUTES)
            assertEquals(BetaFinanceResult.Unavailable, o.execute(req))
        }
    }
}
