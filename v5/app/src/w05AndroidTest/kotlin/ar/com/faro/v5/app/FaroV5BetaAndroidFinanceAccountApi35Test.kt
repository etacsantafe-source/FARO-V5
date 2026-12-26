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
class FaroV5BetaAndroidFinanceAccountApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-account-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-account-local"), FinanceAccountDisplayName.of("Caja beta"),
        FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private fun intent() = BetaFinanceAccountIntent("local-account", chat, account, 0L)
    private fun open(revision: Long) = BetaFinanceAction(intent(), BetaFinanceGesture.OPEN_REVIEW, revision)
    private fun action(display: BetaFinanceDisplay, gesture: BetaFinanceGesture, revision: Long = display.workspaceRevision) =
        BetaFinanceAction(intent(), gesture, revision, display.context)
    private fun display(result: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Expected authentic Review/result: " + result::class.simpleName, result is BetaFinanceResult.Observed)
        return (result as BetaFinanceResult.Observed).display
    }
    private fun denied(result: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied, result)
    private fun digest(path: Path) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)))

    private inner class Fixture(createChat: Boolean = true) {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4b"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4b-chat"))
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
        fun owner() = BetaGenesisFinanceAccountDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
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
    private fun BetaGenesisFinanceAccountDev.approved(f: Fixture): BetaFinanceDisplay {
        val pending = display(perform(open(f.revision)))
        assertEquals(ConversationPlanReviewState.PENDING, pending.state)
        val approved = display(perform(action(pending, BetaFinanceGesture.APPROVE)))
        assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
        return approved
    }

    @Test fun g01AuthenticatedWitnessFullPointerAndNoChallengeReplay() {
        val f = Fixture(false)
        lateinit var escaped: FileDevRootLease.BetaRealityWitness
        lateinit var challenge: FileDevRootLease.BetaRealityChallenge
        FileDevRootLease.acquireExisting(f.root, f.gate).use { lease ->
            lease.withBorrowed(f.root, f.gate) {
                assertTrue(runCatching {
                    lease.prepareBetaRealityChallenge(f.gate, f.req.installationId, f.req.descriptor.generationId.value,
                        2L, f.phase.phaseSha256, f.phase.material.materialPinSha256)
                }.isFailure)
                challenge = lease.prepareBetaRealityChallenge(f.gate, f.req.installationId,
                    f.req.descriptor.generationId.value, 1L, f.phase.phaseSha256, f.phase.material.materialPinSha256)
                assertTrue(runCatching { lease.issueBetaRealityWitness(f.gate, challenge, ByteArray(32)) }.isFailure)
                assertTrue(runCatching { lease.issueBetaRealityWitness(f.gate, challenge, ByteArray(32)) }.isFailure)
            }
        }
        BetaGenesisMaterialAdmission.borrowFinanceAccountAndroidDev(f.proof(), f.gate) { scope ->
            escaped = scope.physical
            assertEquals(f.reality, escaped.requireRealityFile(f.gate, f.req.descriptor.generationId.value, 1L))
            assertTrue(runCatching { escaped.requireRealityFile(f.gate, "wrong", 1L) }.isFailure)
        }
        assertTrue(runCatching { escaped.requireRealityFile(f.gate, f.req.descriptor.generationId.value, 1L) }.isFailure)
        FileDevRootLease.acquireExisting(f.root, f.gate).use { lease ->
            lease.withBorrowed(f.root, f.gate) {
                assertTrue(runCatching { lease.issueBetaRealityWitness(f.gate, challenge, ByteArray(32)) }.isFailure)
            }
        }
    }

    @Test fun g02RealReviewAndApprovalNoRealityEffect() {
        val f = Fixture()
        val original = digest(f.reality)
        f.owner().use { o ->
            denied(o.execute(open(f.revision)))
            val approved = o.approved(f)
            assertNotNull(approved.context.planFingerprint)
            assertNull(approved.receipt)
        }
        assertEquals(original, digest(f.reality)); f.noAccount()
        assertEquals(0L, f.count("SELECT count(*) FROM apply_attempt"))
    }

    @Test fun g03IndependentGrantsAndExactReviewIntent() {
        val f = Fixture()
        f.owner().use { o ->
            val approved = o.approved(f)
            val apply = action(approved, BetaFinanceGesture.APPLY)
            denied(o.execute(apply))
            o.confirmWorkspaceGestureDev(apply); denied(o.execute(apply))
            val changed = apply.copy(intent = apply.intent.copy(command = account.copy(displayName = FinanceAccountDisplayName.of("Otra caja"))))
            o.confirmFinanceGestureDev(changed); denied(o.execute(apply))
            o.revokeWorkspaceDev(); o.confirmFinanceGestureDev(apply); denied(o.execute(apply))
            o.foregroundLostDev(); o.foregroundEnteredDev(); denied(o.execute(apply))
            // A fresh owner cannot inherit an earlier owner's confirmation or any C3 read.
            assertTrue(f.ledger().accounts.isEmpty())
            f.owner().use { fresh -> denied(fresh.execute(apply)) }
        }
        f.noAccount()
    }

    @Test fun g04ActualApplyReceiptAndReadbackSameRootNoOtherEffect() {
        val f = Fixture()
        val inode = Os.lstat(f.reality.toString()).st_ino; val other = f.unaffected()
        f.owner().use { o ->
            val approved = o.approved(f)
            val committed = display(o.perform(action(approved, BetaFinanceGesture.APPLY)))
            assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
            assertNotNull(committed.receipt); assertEquals(approved.context.planFingerprint, committed.receipt?.planFingerprint)
        }
        val ledger = f.ledger()
        assertEquals(1L, ledger.revision); assertEquals(account.accountId, ledger.accounts.single().accountId)
        assertEquals(0L, ledger.accounts.single().openingBalanceMinor); assertTrue(ledger.entries.isEmpty())
        assertEquals(1L, f.count("SELECT count(*) FROM execution_receipt"))
        assertEquals(1L, f.count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        assertEquals(1L, f.count("SELECT count(*) FROM finance_opening_confirmation WHERE amount_minor=0 AND provenance LIKE 'beta-finance-account-review-receipt:%'"))
        assertEquals(inode, Os.lstat(f.reality.toString()).st_ino); assertEquals(other, f.unaffected())
    }

    @Test fun g05FreshRecoveryReturnsSameReceiptAndChangedRequestDenied() {
        val f = Fixture()
        lateinit var committed: BetaFinanceDisplay
        f.owner().use { o ->
            val approved = o.approved(f)
            val apply = action(approved, BetaFinanceGesture.APPLY)
            committed = display(o.perform(apply))
            denied(o.execute(apply))
        }
        f.owner().use { fresh ->
            val recovery = action(committed, BetaFinanceGesture.RECOVER)
            val again = display(fresh.perform(recovery))
            assertEquals(committed.receipt, again.receipt)
            val changed = recovery.copy(intent = recovery.intent.copy(command = account.copy(displayName = FinanceAccountDisplayName.of("No es la cuenta"))))
            denied(fresh.perform(changed))
        }
        assertEquals(1L, f.count("SELECT count(*) FROM finance_account")); assertEquals(1L, f.count("SELECT count(*) FROM execution_receipt"))
    }

    @Test fun g06EitherRevocationAtCommitRollsBackAccountAndReceipt() {
        for (revokeFinance in listOf(true, false)) {
            val f = Fixture()
            f.owner().use { o ->
                val approved = o.approved(f)
                val apply = action(approved, BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
                var reached = false
                val result = o.executeForTest(apply) {
                    if (it == BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {
                        reached = true
                        if (revokeFinance) o.revokeFinanceDev() else o.revokeWorkspaceDev()
                    }
                }
                assertTrue("Real COMMIT edge not reached", reached)
                assertEquals(BetaFinanceResult.Unknown, result)
            }
            f.noAccount()
            assertEquals(0L, f.count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        }
    }

    @Test fun g07LostAcknowledgementRecoveredFromActualJournalReceipt() {
        val f = Fixture(); lateinit var approved: BetaFinanceDisplay
        f.owner().use { o ->
            approved = o.approved(f)
            val apply = action(approved, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            val result = o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT) {
                    reached = true; error("injected lost acknowledgement after actual COMMIT")
                }
            }
            assertTrue(reached); assertEquals(BetaFinanceResult.Unknown, result)
            denied(o.execute(apply))
        }
        assertEquals(1L, f.count("SELECT count(*) FROM execution_receipt"))
        f.owner().use { fresh ->
            val recovered = display(fresh.perform(action(approved, BetaFinanceGesture.RECOVER, f.workspaceRevision())))
            assertEquals(ConversationPlanReviewState.COMMITTED, recovered.state)
            assertNotNull(recovered.receipt)
        }
        assertEquals(1L, f.count("SELECT count(*) FROM finance_account")); assertEquals(1L, f.count("SELECT count(*) FROM execution_receipt"))
    }

    @Test fun g08PreparedWithoutReceiptNeverReapplies() {
        val f = Fixture(); lateinit var approved: BetaFinanceDisplay
        f.owner().use { o ->
            approved = o.approved(f)
            val apply = action(approved, BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply); o.confirmFinanceGestureDev(apply)
            var reached = false
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(apply) {
                if (it == BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN) {
                    reached = true; error("injected interruption after durable BeginApply")
                }
            })
            assertTrue(reached)
        }
        f.noAccount()
        assertEquals(1L, f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        f.owner().use { fresh ->
            val recovery = action(approved, BetaFinanceGesture.RECOVER, f.workspaceRevision())
            assertEquals(BetaFinanceResult.Unknown, fresh.perform(recovery))
        }
        f.noAccount(); assertEquals(1L, f.count("SELECT count(*) FROM apply_attempt"))
    }

    @Test fun g09LifecycleConcurrentLeaseReplacementAndQuarantine() {
        val f = Fixture()
        val review = open(f.revision)
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller: FaroV5BetaAndroidFinanceAccountAuthority
            scenario.onActivity {
                controller = FaroV5BetaAndroidFinanceAccountAuthority.openDev(it, f.req, f.gate)
                controller.confirmWorkspaceGesture(review)
            }
            scenario.moveToState(Lifecycle.State.CREATED); denied(controller.execute(review))
            scenario.moveToState(Lifecycle.State.RESUMED); denied(controller.execute(review))
            scenario.onActivity { controller.confirmWorkspaceGesture(review) }
            scenario.recreate(); denied(controller.execute(review))
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(review)
            FileDevRootLease.acquireExisting(f.root, f.gate).use {
                assertEquals(BetaFinanceResult.Unavailable, o.execute(review))
            }
            o.confirmWorkspaceGestureDev(review)
            val original = app.noBackupFilesDir.toPath().toRealPath().resolve("retained-finance-" + UUID.randomUUID())
            Files.move(f.reality, original); Files.copy(original, f.reality, COPY_ATTRIBUTES)
            assertEquals(BetaFinanceResult.Unavailable, o.execute(review))
        }
        val g = Fixture()
        g.owner().use { o ->
            o.confirmWorkspaceGestureDev(open(g.revision))
            assertEquals(BetaFinanceResult.Unknown, o.executeForTest(open(g.revision)) {
                if (it == BetaGenesisFinanceAccountDev.Edge.BEFORE_CLOSE)
                    throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
            })
        }
        assertTrue(runCatching { FileDevRootLease.acquireExisting(g.root, g.gate) }.exceptionOrNull() is OverlappingFileLockException)
    }

    @Test fun g10NoRealFundsEgressOrLegacyWitnessOnBeta() {
        val f = Fixture(false)
        assertTrue(runCatching { intent().copy(command = account.copy(openingBalanceMinor = 1L)) }.isFailure)
        assertTrue(runCatching { intent().copy(command = account.copy(nature = FinanceAccountNature.BANK)) }.isFailure)
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission(Manifest.permission.INTERNET))
        FileDevRootLease.acquireExisting(f.root, f.gate).use { lease ->
            lease.withBorrowed(f.root, f.gate) {
                assertTrue(runCatching { lease.issueW06RealityWitness(f.gate, f.req.descriptor.generationId.value,
                    1L, f.phase.material.materialPinSha256) {} }.isFailure)
            }
        }
        f.noAccount()
    }
}
