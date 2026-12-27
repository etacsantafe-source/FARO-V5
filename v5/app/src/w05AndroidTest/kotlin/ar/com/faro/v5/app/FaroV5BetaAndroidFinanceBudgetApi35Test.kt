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
class FaroV5BetaAndroidFinanceBudgetApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-transfer-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-transfer-source"), FinanceAccountDisplayName.of("Caja beta"),
        FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val destination = account.copy(accountId = FinanceAccountId.of("beta-transfer-destination"),
        displayName = FinanceAccountDisplayName.of("Caja destino"))
    private val unrelated = account.copy(accountId = FinanceAccountId.of("beta-transfer-unrelated"),
        displayName = FinanceAccountDisplayName.of("Otra caja"))
    private fun display(result: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Expected authentic Review/result: " + result::class.simpleName, result is BetaFinanceResult.Observed)
        return (result as BetaFinanceResult.Observed).display
    }
    private fun denied(result: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied, result)
    private fun digest(path: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))

    private inner class Fixture(createChat: Boolean = true) {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4d2"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4d2-chat"))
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
        fun entryOwner() = BetaGenesisFinanceEntryDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun owner() = BetaGenesisFinanceBudgetDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun funded(third: Boolean = false): BetaFinanceDisplay {
            val source = createAccount()
            val target = createAccount(destination, 1L, source.workspaceRevision)
            val last = if (third) createAccount(unrelated, 2L, target.workspaceRevision) else target
            return entryOwner().use { it.commit(entry("fund-source", amount = 8000L, financeRevision = if (third) 3L else 2L), last.workspaceRevision) }
        }
        fun budgetCount() = count("SELECT count(*) FROM finance_budget_limit")
        fun limit(category: String = "food", period: String = "2027-01") = count(
            "SELECT limit_minor FROM finance_budget_limit WHERE category='$category' AND period='$period' AND currency_code='ARS'")
        fun exactRow(c: FinanceBudgetChange) = count("SELECT count(*) FROM finance_budget_limit WHERE period='${c.key.period}' AND category='${c.key.category.value}' AND currency_code='ARS' AND limit_minor=${c.limitMinor} AND revision=${c.expectedFinanceRevision+1} AND updated_at_ms=${c.recordedAtEpochMillis} AND source='MANUAL'")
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



    private fun budget(id: String = "first", revision: Long = 0L, limit: Long? = 12345L,
        category: String = "food", period: String = "2027-01", conversation: ConversationId = chat) =
        BetaFinanceBudgetIntent("request:$id", conversation, FinanceBudgetChange(
            FinanceBudgetKey(java.time.YearMonth.parse(period), FinanceEntryCategory.of(category), FinanceCurrencyCode.of("ARS")),
            revision, limit, 4102488000000L))
    private fun open(i: BetaFinanceBudgetIntent, rev: Long) = BetaFinanceBudgetAction(i, BetaFinanceGesture.OPEN_REVIEW, rev)
    private fun action(i: BetaFinanceBudgetIntent, d: BetaFinanceDisplay, gesture: BetaFinanceGesture, rev: Long = d.workspaceRevision) =
        BetaFinanceBudgetAction(i, gesture, rev, d.context)
    private fun BetaGenesisFinanceBudgetDev.perform(a: BetaFinanceBudgetAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(a)
        if (a.requiresFinance) confirmFinanceGestureDev(a)
        return execute(a)
    }
    private fun BetaGenesisFinanceBudgetDev.approved(i: BetaFinanceBudgetIntent, rev: Long): BetaFinanceDisplay {
        val p = display(perform(open(i, rev)))
        assertEquals(ConversationPlanReviewState.PENDING, p.state)
        val a = display(perform(action(i, p, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, a.state); assertNull(a.receipt)
        return a
    }
    private fun BetaGenesisFinanceBudgetDev.commit(i: BetaFinanceBudgetIntent, rev: Long): BetaFinanceDisplay {
        val a = approved(i, rev)
        val c = display(perform(action(i, a, BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED, c.state); assertNotNull(c.receipt)
        assertEquals(a.context.planFingerprint, c.receipt?.planFingerprint)
        return c
    }
    @Test fun j01IndependentGrantsAndReviewReadOnly() {
        val f = Fixture(); val i = budget(); val original = digest(f.reality)
        f.accountOwner().use { old ->
            old.confirmWorkspaceGestureDev(BetaFinanceAction(BetaFinanceAccountIntent("account",chat,account,0L),BetaFinanceGesture.OPEN_REVIEW,f.revision))
            f.owner().use { o -> denied(o.execute(open(i, f.revision))) }
        }
        f.owner().use { o ->
            val a = o.approved(i, f.revision); val apply = action(i,a,BetaFinanceGesture.APPLY)
            denied(o.execute(apply)); o.confirmWorkspaceGestureDev(apply); denied(o.execute(apply))
            o.revokeWorkspaceDev(); o.confirmFinanceGestureDev(apply); denied(o.execute(apply))
        }
        assertEquals(original,digest(f.reality)); assertEquals(0L,f.budgetCount()); assertEquals(0L,f.receiptCount())
    }
    @Test fun j02AuthenticSetNoLedgerChange() {
        val f = Fixture(); val funded = f.funded(); val i = budget(revision=3L)
        val before = f.ledger(); val other = f.unaffected()
        val d = f.owner().use { it.commit(i,funded.workspaceRevision) }
        val after = f.ledger()
        assertEquals(before.copy(revision=4L),after); assertEquals(1L,f.exactRow(i.command))
        assertEquals(12345L,f.limit()); assertEquals(4L,f.receiptCount()); assertEquals(4L,f.committedCount())
        assertEquals(other,f.unaffected()); assertNotNull(d.receipt)
    }
    @Test fun j03ExplicitZeroAndUpdate() {
        val f = Fixture()
        f.owner().use { o ->
            val a = o.commit(budget(limit=0L),f.revision)
            assertEquals(1L,f.budgetCount()); assertEquals(0L,f.limit())
            val i = budget("update",1L,500L)
            val b = o.commit(i,a.workspaceRevision)
            assertEquals(500L,f.limit()); assertEquals(1L,f.exactRow(i.command)); assertNotEquals(a.receipt,b.receipt)
        }
        assertEquals(2L,f.receiptCount()); assertEquals(2L,f.ledger().revision)
    }
    @Test fun j04ClearExistingOnlyAndOriginalReceipt() {
        val f=Fixture()
        f.owner().use { o ->
            denied(o.perform(open(budget("absent",limit=null),f.revision)))
            val a=o.commit(budget(),f.revision); val clear=budget("clear",1L,null)
            val b=o.commit(clear,a.workspaceRevision)
            assertEquals(0L,f.budgetCount())
            val r=display(o.perform(action(clear,b,BetaFinanceGesture.RECOVER)))
            assertEquals(b.receipt,r.receipt)
            denied(o.perform(open(budget("again",2L,null),r.workspaceRevision)))
        }
        assertEquals(2L,f.receiptCount()); assertEquals(2L,f.ledger().revision)
    }
    @Test fun j05DistinctKeysAndConflict() {
        val f=Fixture(); val i=budget()
        assertTrue(runCatching { i.copy(command=i.command.copy(key=i.command.key.copy(currency=FinanceCurrencyCode.of("USD")))) }.isFailure)
        assertTrue(runCatching { i.copy(command=i.command.copy(limitMinor=-1L)) }.isFailure)
        f.owner().use { o ->
            denied(o.perform(open(budget(revision=1L),f.revision)))
            val p=display(o.perform(open(i,f.revision)))
            denied(o.perform(open(i.copy(command=i.command.copy(limitMinor=1L)),p.workspaceRevision)))
            val a=display(o.perform(action(i,p,BetaFinanceGesture.APPROVE)))
            val c=display(o.perform(action(i,a,BetaFinanceGesture.APPLY)))
            val d=o.commit(budget("other",1L,789L,"rent","2027-02"),c.workspaceRevision)
            assertNotNull(d.receipt); assertEquals(12345L,f.limit()); assertEquals(789L,f.limit("rent","2027-02"))
        }
        assertEquals(2L,f.budgetCount()); assertEquals(2L,f.receiptCount())
    }
    @Test fun j06EitherGrantRevokedRollsBack() {
        val f=Fixture(); val before=f.ledger(); var rev=f.revision
        for (finance in listOf(true,false)) {
            f.owner().use { o ->
                val i=budget("revoked-$finance"); val a=o.approved(i,rev); val apply=action(i,a,BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
                var reached=false
                assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                    if(it==BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {
                        reached=true; if(finance)o.revokeFinanceDev() else o.revokeWorkspaceDev()
                    }
                })
                assertTrue(reached)
            }
            rev=f.workspaceRevision(); assertEquals(before,f.ledger()); assertEquals(0L,f.budgetCount()); assertEquals(0L,f.receiptCount())
        }
    }
    @Test fun j07LostAckRecoversOnce() {
        val f=Fixture(); val i=budget(); lateinit var a: BetaFinanceDisplay
        f.owner().use { o ->
            a=o.approved(i,f.revision); val apply=action(i,a,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT) { reached=true; error("lost ack") }
            })
            assertTrue(reached); denied(o.execute(apply))
        }
        assertEquals(1L,f.exactRow(i.command)); assertEquals(1L,f.receiptCount())
        f.owner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertEquals(ConversationPlanReviewState.COMMITTED,r.state)
            assertNotNull(r.receipt); assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER))).receipt)
        }
        assertEquals(1L,f.budgetCount()); assertEquals(1L,f.receiptCount())
    }
    @Test fun j08PreparedUnknownNoRepeatAndSupersededClear() {
        val f=Fixture(); val i=budget(); lateinit var a: BetaFinanceDisplay
        f.owner().use { o ->
            a=o.approved(i,f.revision); val apply=action(i,a,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN) { reached=true; error("PREPARED interruption") }
            })
            assertTrue(reached)
        }
        f.owner().use { o ->
            val r=f.workspaceRevision()
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(i,a,BetaFinanceGesture.RECOVER,r)))
            assertTrue(o.perform(action(i,a,BetaFinanceGesture.APPLY,r)) in listOf(BetaFinanceResult.Denied,BetaFinanceResult.Unknown))
            denied(o.perform(open(budget("foreign",conversation=ConversationId("wrong-chat")),r)))
        }
        assertEquals(1L,f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        assertEquals(0L,f.receiptCount()); assertEquals(0L,f.budgetCount())
        val g=Fixture()
        g.owner().use { o ->
            val x=o.commit(budget(),g.revision); val clear=budget("clear",1L,null)
            val y=o.commit(clear,x.workspaceRevision)
            val z=o.commit(budget("another",2L,1L,"other"),y.workspaceRevision)
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(clear,y,BetaFinanceGesture.RECOVER,z.workspaceRevision)))
        }
    }
    @Test fun j09LifecycleExpiryWrongRootNoEgress() {
        val f=Fixture(); val req=open(budget(),f.revision)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidFinanceBudgetAuthority
            scenario.onActivity { controller=FaroV5BetaAndroidFinanceBudgetAuthority.openDev(it,f.req,f.gate); controller.confirmWorkspaceGesture(req) }
            scenario.moveToState(Lifecycle.State.CREATED); denied(controller.execute(req))
            scenario.moveToState(Lifecycle.State.RESUMED); denied(controller.execute(req))
            scenario.onActivity { controller.confirmWorkspaceGesture(req) }; scenario.recreate(); denied(controller.execute(req))
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req,1L); Thread.sleep(10L); denied(o.execute(req))
            o.confirmWorkspaceGestureDev(req)
            val foreign=app.noBackupFilesDir.toPath().toRealPath().resolve("retained-budget-"+UUID.randomUUID())
            Files.move(f.reality,foreign); Files.copy(foreign,f.reality,COPY_ATTRIBUTES)
            assertEquals(BetaFinanceResult.Unavailable,o.execute(req))
        }
    }
}
