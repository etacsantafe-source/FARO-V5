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
class FaroV5BetaAndroidFinanceTransferApi35Test {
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
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4d1"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4d1-chat"))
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
        fun owner() = BetaGenesisFinanceTransferDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun funded(third: Boolean = false): BetaFinanceDisplay {
            val source = createAccount()
            val target = createAccount(destination, 1L, source.workspaceRevision)
            val last = if (third) createAccount(unrelated, 2L, target.workspaceRevision) else target
            return entryOwner().use { it.commit(entry("fund-source", amount = 8000L, financeRevision = if (third) 3L else 2L), last.workspaceRevision) }
        }
        fun transferCount() = count("SELECT count(*) FROM finance_transfer")
        fun exactLink(c: FinanceTransferRecord): Long = count(
            "SELECT count(*) FROM finance_transfer WHERE transfer_id='${c.transferId.value}' AND " +
                "from_account_id='${c.fromAccountId.value}' AND to_account_id='${c.toAccountId.value}' AND " +
                "debit_entry_id='${c.entry(FinanceEntryKind.EXPENSE).entryId.value}' AND " +
                "credit_entry_id='${c.entry(FinanceEntryKind.INCOME).entryId.value}' AND currency_code='ARS' " +
                "AND amount_minor=${c.amountMinor} AND effective_at_epoch_millis=${c.effectiveAtEpochMillis} " +
                "AND recorded_at_epoch_millis=${c.recordedAtEpochMillis}")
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


    private fun transfer(id: String = "first", amount: Long = 1234L, financeRevision: Long = 3L,
        from: FinanceAccountId = account.accountId, to: FinanceAccountId = destination.accountId,
        conversation: ConversationId = chat): BetaFinanceTransferIntent =
        BetaFinanceTransferIntent("request:$id", conversation, FinanceTransferRecord(
            FinanceTransferId("beta-transfer-$id"), from, to, FinanceCurrencyCode.of("ARS"), amount,
            4102488000000L, 4102488000000L, FinanceEntryConcept.of("Transferencia ficticia DEV $id"), false),
            financeRevision)
    private fun open(intent: BetaFinanceTransferIntent, revision: Long) =
        BetaFinanceTransferAction(intent, BetaFinanceGesture.OPEN_REVIEW, revision)
    private fun action(intent: BetaFinanceTransferIntent, display: BetaFinanceDisplay, gesture: BetaFinanceGesture,
        revision: Long = display.workspaceRevision) =
        BetaFinanceTransferAction(intent, gesture, revision, display.context)
    private fun BetaGenesisFinanceTransferDev.perform(action: BetaFinanceTransferAction): BetaFinanceResult {
        confirmWorkspaceGestureDev(action)
        if (action.requiresFinance) confirmFinanceGestureDev(action)
        return execute(action)
    }
    private fun BetaGenesisFinanceTransferDev.approved(intent: BetaFinanceTransferIntent, rev: Long): BetaFinanceDisplay {
        val p = display(perform(open(intent, rev)))
        assertEquals(ConversationPlanReviewState.PENDING, p.state)
        val a = display(perform(action(intent, p, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, a.state); assertNull(a.receipt)
        return a
    }
    private fun BetaGenesisFinanceTransferDev.commit(intent: BetaFinanceTransferIntent, rev: Long): BetaFinanceDisplay {
        val a = approved(intent, rev)
        val result = display(perform(action(intent, a, BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED, result.state)
        assertNotNull(result.receipt)
        assertEquals(a.context.planFingerprint, result.receipt?.planFingerprint)
        return result
    }

    @Test fun i01CanonicalFundedAccountsNoInheritedGrant() {
        val f = Fixture(); val funded = f.funded(); val req = open(transfer(), funded.workspaceRevision)
        val l = f.ledger(); assertEquals(3L, l.revision)
        assertEquals(8000L, l.ledgerMinor(account.accountId)); assertEquals(0L, l.ledgerMinor(destination.accountId))
        f.entryOwner().use { prior ->
            prior.confirmWorkspaceGestureDev(open(entry(financeRevision = 3L), funded.workspaceRevision))
            f.owner().use { fresh -> denied(fresh.execute(req)) }
        }
        assertEquals(1L, f.entryCount()); assertEquals(0L, f.transferCount()); assertEquals(3L, f.receiptCount())
    }

    @Test fun i02RealReviewApprovalOnlyIndependentGrants() {
        val f = Fixture(); val funded = f.funded(); val i = transfer(); val original = digest(f.reality)
        f.owner().use { o ->
            val approved = o.approved(i, funded.workspaceRevision)
            val apply = action(i, approved, BetaFinanceGesture.APPLY)
            denied(o.execute(apply))
            o.confirmWorkspaceGestureDev(apply); denied(o.execute(apply))
            o.revokeWorkspaceDev(); o.confirmFinanceGestureDev(apply); denied(o.execute(apply))
            o.confirmWorkspaceGestureDev(apply)
            o.confirmFinanceGestureDev(apply.copy(intent = i.copy(command = i.command.copy(amountMinor = 111L))))
            denied(o.execute(apply))
        }
        assertEquals(original, digest(f.reality)); assertEquals(0L, f.transferCount()); assertEquals(3L, f.receiptCount())
    }

    @Test fun i03AtomicActualTransferOneReceiptExactTwoLegsAndLink() {
        val f = Fixture(); val funded = f.funded(third = true); val i = transfer(financeRevision = 4L)
        val before = f.ledger(); val other = f.unaffected(); val inode = Os.lstat(f.reality.toString()).st_ino
        val saved = f.owner().use { it.commit(i, funded.workspaceRevision) }
        val after = f.ledger()
        assertEquals(6L, after.revision); assertEquals(before.accounts, after.accounts)
        assertEquals(6766L, after.ledgerMinor(account.accountId)); assertEquals(1234L, after.ledgerMinor(destination.accountId))
        assertEquals(0L, after.ledgerMinor(unrelated.accountId)); assertEquals(8000L, after.ledgerMinor(account.accountId)+after.ledgerMinor(destination.accountId))
        for (kind in listOf(FinanceEntryKind.EXPENSE, FinanceEntryKind.INCOME)) {
            val leg = i.command.entry(kind)
            assertEquals(FinanceEntrySnapshot(leg.entryId, leg.accountId, leg.amountMinor, leg.kind,
                i.command.currency, leg.concept, leg.category, leg.effectiveAtEpochMillis,
                leg.recordedAtEpochMillis, leg.provenanceLabel), after.entries.single { it.entryId == leg.entryId })
        }
        assertEquals(before.entries, after.entries.filter { e -> before.entries.any { it.entryId == e.entryId } })
        assertEquals(3L, f.entryCount()); assertEquals(1L, f.transferCount()); assertEquals(5L, f.receiptCount()); assertEquals(5L, f.committedCount())
        assertEquals(1L, f.exactLink(i.command)); assertEquals(inode, Os.lstat(f.reality.toString()).st_ino)
        assertEquals(other, f.unaffected()); assertNotNull(saved.receipt)
    }

    @Test fun i04SecondDistinctTransferRetainsHistoryAndOriginalReceipt() {
        val f = Fixture(); val funded = f.funded(); val first = transfer()
        f.owner().use { o ->
            val a = o.commit(first, funded.workspaceRevision)
            val second = transfer("second", 234L, 5L, destination.accountId, account.accountId)
            val b = o.commit(second, a.workspaceRevision)
            assertNotEquals(a.receipt, b.receipt)
            val recovered = display(o.perform(action(first, a, BetaFinanceGesture.RECOVER, b.workspaceRevision)))
            assertEquals(a.receipt, recovered.receipt)
            assertEquals(1L, f.exactLink(first.command)); assertEquals(1L, f.exactLink(second.command))
        }
        val l = f.ledger(); assertEquals(7L, l.revision)
        assertEquals(7000L, l.ledgerMinor(account.accountId)); assertEquals(1000L, l.ledgerMinor(destination.accountId))
        assertEquals(5L, f.entryCount()); assertEquals(2L, f.transferCount()); assertEquals(5L, f.receiptCount())
    }

    @Test fun i05WrongAccountCurrencyRevisionAmountConflictAndOverflow() {
        val f = Fixture(); val funded = f.funded(); val i = transfer()
        assertTrue(runCatching { i.copy(command = i.command.copy(currency = FinanceCurrencyCode.of("USD"))) }.isFailure)
        assertTrue(runCatching { i.copy(command = i.command.copy(amountMinor = 0L)) }.isFailure)
        assertTrue(runCatching { i.copy(command = i.command.copy(balanceWarningAccepted = true)) }.isFailure)
        assertTrue(runCatching { i.copy(command = i.command.copy(toAccountId = account.accountId)) }.isFailure)
        val committed = f.owner().use { o ->
            denied(o.perform(open(transfer(to = FinanceAccountId.of("missing")), funded.workspaceRevision)))
            denied(o.perform(open(transfer(financeRevision = 2L), funded.workspaceRevision)))
            denied(o.perform(open(transfer(amount = 8001L), funded.workspaceRevision)))
            val p = display(o.perform(open(i, funded.workspaceRevision)))
            val altered = i.copy(command = i.command.copy(amountMinor = 1000L))
            denied(o.perform(open(altered, p.workspaceRevision)))
            val a = display(o.perform(action(i, p, BetaFinanceGesture.APPROVE)))
            val c = display(o.perform(action(i, a, BetaFinanceGesture.APPLY)))
            assertEquals(ConversationPlanReviewState.COMMITTED, c.state)
            denied(o.perform(open(i.copy(requestId = "new-request", expectedFinanceRevision = 5L), c.workspaceRevision)))
            c
        }
        val max = f.entryOwner().use { it.commit(entry("fill", amount = Long.MAX_VALUE - 1234L,
            financeRevision = 5L, accountId = destination.accountId), committed.workspaceRevision) }
        f.owner().use { denied(it.perform(open(transfer("overflow", amount = 1L, financeRevision = 6L), max.workspaceRevision))) }
        assertEquals(Long.MAX_VALUE, f.ledger().ledgerMinor(destination.accountId))
        assertEquals(1L, f.transferCount()); assertEquals(5L, f.receiptCount())
    }

    @Test fun i06EitherRevocationAtRealCommitRollsBackBothLegsAndLink() {
        val f = Fixture(); val funded = f.funded(); val before = f.ledger()
        var revision = funded.workspaceRevision
        for (revokeFinance in listOf(true, false)) {
            f.owner().use { o ->
                val i = transfer("revoke-$revokeFinance"); val a = o.approved(i, revision)
                val apply = action(i, a, BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
                var reached = false
                val r = o.executeForTest(apply) {
                    if (it == BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {
                        reached = true
                        if (revokeFinance) o.revokeFinanceDev() else o.revokeWorkspaceDev()
                    }
                }
                assertTrue(reached); assertEquals(BetaFinanceResult.Unknown, r)
            }
            revision = f.workspaceRevision()
            assertEquals(before, f.ledger()); assertEquals(0L, f.transferCount())
            assertEquals(1L, f.entryCount()); assertEquals(3L, f.receiptCount()); assertEquals(3L, f.committedCount())
        }
    }

    @Test fun i07AcknowledgementLossReconcilesOriginalTransferExactlyOnce() {
        val f = Fixture(); val funded = f.funded(); val i = transfer()
        lateinit var a: BetaFinanceDisplay
        f.owner().use { o ->
            a = o.approved(i, funded.workspaceRevision)
            val apply = action(i, a, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT) { reached = true; error("lost original acknowledgement") }
            })
            assertTrue(reached); denied(o.execute(apply))
        }
        assertEquals(1L, f.exactLink(i.command)); assertEquals(4L, f.receiptCount())
        f.owner().use { fresh ->
            val recovered = display(fresh.perform(action(i, a, BetaFinanceGesture.RECOVER, f.workspaceRevision())))
            assertEquals(ConversationPlanReviewState.COMMITTED, recovered.state)
            assertNotNull(recovered.receipt)
            assertEquals(recovered.receipt, display(fresh.perform(action(i, recovered, BetaFinanceGesture.RECOVER))).receipt)
        }
        assertEquals(1L, f.transferCount()); assertEquals(3L, f.entryCount()); assertEquals(4L, f.receiptCount())
    }

    @Test fun i08PreparedUnknownNoRetryWrongChatDenied() {
        val f = Fixture(); val funded = f.funded(); val i = transfer(); lateinit var a: BetaFinanceDisplay
        f.owner().use { o ->
            a = o.approved(i, funded.workspaceRevision)
            val apply = action(i, a, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN) { reached = true; error("interrupted after original PREPARED") }
            })
            assertTrue(reached)
        }
        f.owner().use { fresh ->
            val rev = f.workspaceRevision()
            assertEquals(BetaFinanceResult.Unknown, fresh.perform(action(i, a, BetaFinanceGesture.RECOVER, rev)))
            val r = fresh.perform(action(i, a, BetaFinanceGesture.APPLY, rev))
            assertTrue(r == BetaFinanceResult.Denied || r == BetaFinanceResult.Unknown)
            denied(fresh.perform(open(transfer("foreign", conversation = ConversationId("foreign-chat")), rev)))
        }
        assertEquals(1L, f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        assertEquals(0L, f.transferCount()); assertEquals(1L, f.entryCount()); assertEquals(3L, f.receiptCount())
    }

    @Test fun i09LifecycleExpiryAndOneShotPermissions() {
        val f = Fixture(); val req = open(transfer(), f.revision)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidFinanceTransferAuthority
            scenario.onActivity {
                controller = FaroV5BetaAndroidFinanceTransferAuthority.openDev(it, f.req, f.gate)
                controller.confirmWorkspaceGesture(req)
            }
            scenario.moveToState(Lifecycle.State.CREATED); denied(controller.execute(req))
            scenario.moveToState(Lifecycle.State.RESUMED); denied(controller.execute(req))
            scenario.onActivity { controller.confirmWorkspaceGesture(req) }
            scenario.recreate(); denied(controller.execute(req))
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req, 1L); Thread.sleep(10L); denied(o.execute(req))
            o.confirmWorkspaceGestureDev(req); o.foregroundLostDev(); o.foregroundEnteredDev(); denied(o.execute(req))
        }
        assertEquals(0L, f.transferCount()); assertEquals(0L, f.receiptCount())
    }

    @Test fun i10WrongRootLegacyWitnessAndNoEgress() {
        val f = Fixture(); val funded = f.funded(); val req = open(transfer(), funded.workspaceRevision)
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
        FileDevRootLease.acquireExisting(f.root, f.gate).use { lease ->
            lease.withBorrowed(f.root, f.gate) {
                assertTrue(runCatching { lease.issueW06RealityWitness(f.gate, f.req.descriptor.generationId.value,
                    1L, f.phase.material.materialPinSha256) {} }.isFailure)
            }
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req)
            val foreign = app.noBackupFilesDir.toPath().toRealPath().resolve("retained-transfer-" + UUID.randomUUID())
            Files.move(f.reality, foreign); Files.copy(foreign, f.reality, COPY_ATTRIBUTES)
            assertEquals(BetaFinanceResult.Unavailable, o.execute(req))
        }
    }
}
