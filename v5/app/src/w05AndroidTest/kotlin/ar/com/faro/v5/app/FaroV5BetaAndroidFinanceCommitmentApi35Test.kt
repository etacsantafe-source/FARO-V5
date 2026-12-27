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
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import java.time.YearMonth
import java.time.LocalDate
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.MessageDigest
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidFinanceCommitmentApi35Test {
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
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4d3"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4d3-chat"))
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
        fun owner() = BetaGenesisFinanceCommitmentDev.openAndroidDev(proof(), gate).also { it.foregroundEnteredDev() }
        fun funded(third: Boolean = false): BetaFinanceDisplay {
            val source = createAccount()
            val target = createAccount(destination, 1L, source.workspaceRevision)
            val last = if (third) createAccount(unrelated, 2L, target.workspaceRevision) else target
            return entryOwner().use { it.commit(entry("fund-source", amount = 8000L, financeRevision = if (third) 3L else 2L), last.workspaceRevision) }
        }
        fun debtCount()=count("SELECT count(*) FROM finance_debt")
        fun scheduleCount()=count("SELECT count(*) FROM finance_schedule")
        fun itemCount()=count("SELECT count(*) FROM finance_plan_item")
        fun paymentCount()=count("SELECT count(*) FROM finance_plan_item_payment")
        fun exactDebt(d: FinanceCommitmentCreate.Debt)=count("SELECT count(*) FROM finance_debt WHERE debt_id='${d.id.value}' AND currency_code='ARS' AND title='${d.title}' AND creditor='${d.creditor}' AND principal_minor=${d.principalMinor} AND revision=0 AND created_at_ms=${d.recordedAtEpochMillis} AND updated_at_ms=${d.recordedAtEpochMillis}")
        fun exactSchedule(d: FinanceCommitmentCreate.Schedule,version:Long=1L,active:Long=1L)=count("SELECT count(*) FROM finance_schedule WHERE schedule_id='${d.id.value}' AND currency_code='ARS' AND installment_minor=${d.installmentMinor} AND start_period='${d.startPeriod}' AND recurrence='${d.recurrence}' AND version=$version AND active=$active AND updated_at_ms=${d.recordedAtEpochMillis} AND "+(d.debtId?.let { "debt_id='${it.value}'" } ?: "debt_id IS NULL")+" AND "+(d.totalCount?.let{"total_count=$it"} ?: "total_count IS NULL"))
        fun exactItem(d: FinanceCommitmentCreate.PlanItem,state:String="PLANNED",updated:Long=d.recordedAtEpochMillis)=count("SELECT count(*) FROM finance_plan_item WHERE plan_item_id='${d.id.value}' AND currency_code='ARS' AND period='${d.period}' AND ordinal=${d.ordinal} AND due_local_date='${d.dueDate}' AND expected_minor=${d.expectedMinor} AND state='$state' AND updated_at_ms=$updated AND "+(d.debtId?.let { "debt_id='${it.value}'" } ?: "debt_id IS NULL")+" AND "+(d.schedule?.let{"schedule_id='${it.id.value}' AND schedule_version=${it.version}"} ?: "schedule_id IS NULL AND schedule_version IS NULL"))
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




    private val ars=FinanceCurrencyCode.of("ARS")
    private val date=4102488000000L
    private fun debt(id:String="debt")=FinanceCommitmentCreate.Debt(FinanceCommitmentId(id),"Deuda DEV","Acreedor DEV",ars,36000L,date)
    private fun schedule(id:String="schedule",debt:FinanceCommitmentId?=null,amount:Long=1000L)=FinanceCommitmentCreate.Schedule(
        FinanceCommitmentId(id),debt,ars,amount,YearMonth.of(2027,1),FinanceScheduleRecurrence.MONTHLY,36,date)
    private fun item(schedule:FinanceCommitmentCreate.Schedule?=null,ord:Int=1,version:Long=1L,id:String="manual") : FinanceCommitmentCreate.PlanItem {
        val month=(schedule?.startPeriod ?: YearMonth.of(2027,1)).plusMonths(ord.toLong()-1)
        return FinanceCommitmentCreate.PlanItem(if(schedule==null)FinanceCommitmentId(id) else null,
            schedule?.let { FinanceCommitmentCreate.ScheduleReference(it.id,version) },schedule?.debtId,month,ord,month.atDay(15),ars,schedule?.installmentMinor?:1000L,date)
    }
    private fun create(v:FinanceCommitmentCreate,rev:Long,id:String="op-$rev",conversation:ConversationId=chat)=
        BetaFinanceCommitmentIntent(id,conversation,BetaFinanceCommitmentCommand.Create(v),rev)
    private fun change(v:FinanceCommitmentLifecycle,rev:Long,id:String="op-$rev")=
        BetaFinanceCommitmentIntent(id,chat,BetaFinanceCommitmentCommand.Lifecycle(v),rev)
    private fun open(i:BetaFinanceCommitmentIntent,rev:Long)=BetaFinanceCommitmentAction(i,BetaFinanceGesture.OPEN_REVIEW,rev)
    private fun action(i:BetaFinanceCommitmentIntent,d:BetaFinanceDisplay,g:BetaFinanceGesture,rev:Long=d.workspaceRevision)=
        BetaFinanceCommitmentAction(i,g,rev,d.context)
    private fun BetaGenesisFinanceCommitmentDev.perform(a:BetaFinanceCommitmentAction):BetaFinanceResult {
        confirmWorkspaceGestureDev(a); if(a.requiresFinance)confirmFinanceGestureDev(a); return execute(a)
    }
    private fun BetaGenesisFinanceCommitmentDev.approved(i:BetaFinanceCommitmentIntent,rev:Long):BetaFinanceDisplay {
        val p=display(perform(open(i,rev))); assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val a=display(perform(action(i,p,BetaFinanceGesture.APPROVE))); assertEquals(ConversationPlanReviewState.APPROVED,a.state); assertNull(a.receipt); return a
    }
    private fun BetaGenesisFinanceCommitmentDev.commit(i:BetaFinanceCommitmentIntent,rev:Long):BetaFinanceDisplay {
        val a=approved(i,rev); val c=display(perform(action(i,a,BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED,c.state); assertNotNull(c.receipt); assertEquals(a.context.planFingerprint,c.receipt?.planFingerprint); return c
    }
    @Test fun k01IndependentGrantsAndReviewNoWrite() {
        val f=Fixture(); val i=create(debt(),0L); val original=digest(f.reality)
        f.accountOwner().use { prior ->
            prior.confirmWorkspaceGestureDev(BetaFinanceAction(BetaFinanceAccountIntent("account",chat,account,0L),BetaFinanceGesture.OPEN_REVIEW,f.revision))
            f.owner().use { denied(it.execute(open(i,f.revision))) }
        }
        f.owner().use { o ->
            val a=o.approved(i,f.revision); val apply=action(i,a,BetaFinanceGesture.APPLY)
            denied(o.execute(apply)); o.confirmWorkspaceGestureDev(apply); denied(o.execute(apply))
            o.revokeWorkspaceDev(); o.confirmFinanceGestureDev(apply); denied(o.execute(apply))
        }
        assertEquals(original,digest(f.reality)); assertEquals(0L,f.debtCount()); assertEquals(0L,f.receiptCount())
    }
    @Test fun k02DebtAuthenticReceiptNoMovement() {
        val f=Fixture(); val funded=f.funded(); val before=f.ledger();val d=debt()
        val other=f.unaffected()
        val c=f.owner().use { it.commit(create(d,3L),funded.workspaceRevision) }
        assertEquals(1L,f.exactDebt(d)); assertEquals(before.copy(revision=4L),f.ledger())
        assertEquals(4L,f.receiptCount());assertEquals(4L,f.committedCount());assertEquals(0L,f.paymentCount());assertEquals(other,f.unaffected());assertNotNull(c.receipt)
    }
    @Test fun k03ScheduleDerivedInstallmentsSevenTwelveThirtySix() {
        val f=Fixture();val d=debt();val s=schedule(debt=d.id)
        f.owner().use { o ->
            val a=o.commit(create(d,0L),f.revision);val b=o.commit(create(s,1L),a.workspaceRevision)
            assertEquals(1L,f.exactSchedule(s));var rev=b.workspaceRevision
            for((index,ord) in listOf(7,12,36).withIndex()) {
                val p=item(s,ord);rev=o.commit(create(p,2L+index),rev).workspaceRevision
                assertEquals(1L,f.exactItem(p))
            }
        }
        assertEquals(3L,f.itemCount());assertEquals(5L,f.ledger().revision);assertEquals(0L,f.entryCount());assertEquals(0L,f.paymentCount());assertEquals(5L,f.receiptCount())
    }
    @Test fun k04ManualItemAndDuplicateConflict() {
        val f=Fixture();val p=item();val i=create(p,0L)
        f.owner().use { o ->
            val a=o.commit(i,f.revision);assertEquals(1L,f.exactItem(p))
            denied(o.perform(open(create(p,1L,"duplicate"),a.workspaceRevision)))
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER)));assertEquals(a.receipt,r.receipt)
        }
        assertEquals(1L,f.itemCount());assertEquals(1L,f.receiptCount());assertEquals(0L,f.entryCount())
    }
    @Test fun k05EditVersionPreservesHistoricalItem() {
        val f=Fixture();val s=schedule();val p=item(s);val edit=s.copy(installmentMinor=2000L,recordedAtEpochMillis=date+1L)
        f.owner().use { o ->
            val a=o.commit(create(s,0L),f.revision);val b=o.commit(create(p,1L),a.workspaceRevision)
            val c=o.commit(change(FinanceCommitmentLifecycle.Edit(edit,1L),2L),b.workspaceRevision)
            assertEquals(1L,f.exactSchedule(edit,2L));assertEquals(1L,f.exactItem(p))
            denied(o.perform(open(change(FinanceCommitmentLifecycle.Edit(edit.copy(installmentMinor=2500L),1L),3L),c.workspaceRevision)))
            denied(o.perform(open(create(item(s,2),3L,"old-version"),c.workspaceRevision)))
        }
        assertEquals(3L,f.receiptCount());assertEquals(0L,f.entryCount())
    }
    @Test fun k06PauseReactivateRetireAndDependencyDenial() {
        val f=Fixture();val s=schedule()
        f.owner().use { o ->
            val a=o.commit(create(s,0L),f.revision)
            val b=o.commit(change(FinanceCommitmentLifecycle.SetActive(s.id,1L,false,date+1),1L),a.workspaceRevision)
            assertEquals(1L,f.exactSchedule(s.copy(recordedAtEpochMillis=date+1),2L,0L))
            denied(o.perform(open(create(item(s,1,2L),2L,"paused"),b.workspaceRevision)))
            val c=o.commit(change(FinanceCommitmentLifecycle.SetActive(s.id,2L,true,date+2),2L),b.workspaceRevision)
            val d=o.commit(change(FinanceCommitmentLifecycle.Retire(s.id,3L,date+3),3L),c.workspaceRevision)
            assertEquals(1L,f.exactSchedule(s.copy(recordedAtEpochMillis=date+3),Long.MAX_VALUE,0L))
            denied(o.perform(open(create(item(s,1,3L),4L,"retired"),d.workspaceRevision)))
            val dependent=schedule("dependent");val e=o.commit(create(dependent,4L),d.workspaceRevision);val item=item(dependent)
            val x=o.commit(create(item,5L),e.workspaceRevision)
            denied(o.perform(open(change(FinanceCommitmentLifecycle.Retire(dependent.id,1L,date+3),6L),x.workspaceRevision)))
            assertEquals(1L,f.exactItem(item))
        }
        assertEquals(6L,f.receiptCount());assertEquals(0L,f.entryCount())
    }
    @Test fun k07CancelUnpaidAndRecoverNoSecondOperation() {
        val f=Fixture();val p=item();val cmd=change(FinanceCommitmentLifecycle.Cancel(p.id,date+1),1L)
        f.owner().use { o ->
            val a=o.commit(create(p,0L),f.revision);val c=o.commit(cmd,a.workspaceRevision)
            assertEquals(1L,f.exactItem(p,"CANCELLED",date+1))
            val r=display(o.perform(action(cmd,c,BetaFinanceGesture.RECOVER)));assertEquals(c.receipt,r.receipt)
            denied(o.perform(open(change(FinanceCommitmentLifecycle.Cancel(p.id,date+2),2L),r.workspaceRevision)))
        }
        assertEquals(2L,f.receiptCount());assertEquals(0L,f.entryCount());assertEquals(0L,f.paymentCount())
    }
    @Test fun k08InvalidReferencesAmountCurrencyAndStaleReview() {
        val f=Fixture();val s=schedule()
        assertTrue(runCatching { create(debt().copy(currency=FinanceCurrencyCode.of("USD")),0L) }.isFailure)
        assertTrue(runCatching { create(debt().copy(principalMinor=0L),0L) }.isFailure)
        f.owner().use { o ->
            denied(o.perform(open(create(s.copy(debtId=FinanceCommitmentId("missing")),0L),f.revision)))
            denied(o.perform(open(create(debt(),1L),f.revision)))
            val a=o.commit(create(s,0L),f.revision)
            val p=item(s,2);denied(o.perform(open(create(p.copy(expectedMinor=99L),1L,"wrong-amount"),a.workspaceRevision)))
            denied(o.perform(open(create(p.copy(period=YearMonth.of(2027,3),dueDate=LocalDate.of(2027,3,1)),1L,"wrong-month"),a.workspaceRevision)))
            val reserved=create(p,1L);val r=display(o.perform(open(reserved,a.workspaceRevision)))
            denied(o.perform(open(reserved.copy(command=BetaFinanceCommitmentCommand.Create(p.copy(expectedMinor=99L))),r.workspaceRevision)))
            val approved=display(o.perform(action(reserved,r,BetaFinanceGesture.APPROVE)))
            val result=display(o.perform(action(reserved,approved,BetaFinanceGesture.APPLY)));assertNotNull(result.receipt)
        }
        assertEquals(2L,f.receiptCount());assertEquals(1L,f.itemCount())
    }
    @Test fun k09EitherGrantRevokedAtCommit() {
        val f=Fixture();val before=f.ledger();var rev=f.revision
        for(finance in listOf(true,false)) {
            f.owner().use { o ->
                val i=create(debt("debt-$finance"),0L,"revoked-$finance");val a=o.approved(i,rev);val apply=action(i,a,BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
                assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                    if(it==BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {reached=true;if(finance)o.revokeFinanceDev() else o.revokeWorkspaceDev()}
                });assertTrue(reached)
            }
            rev=f.workspaceRevision();assertEquals(before,f.ledger());assertEquals(0L,f.debtCount());assertEquals(0L,f.receiptCount())
        }
    }
    @Test fun k10AcknowledgementLostOriginalReceiptAndPreparedUnknown() {
        val f=Fixture();val i=create(debt(),0L);lateinit var a:BetaFinanceDisplay
        f.owner().use { o ->
            a=o.approved(i,f.revision);val apply=action(i,a,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}})
            assertTrue(reached);denied(o.execute(apply))
        }
        f.owner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER))).receipt)
            val j=create(debt("prepared"),1L);val b=o.approved(j,r.workspaceRevision);val apply=action(j,b,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN){reached=true;error("PREPARED interruption")}});assertTrue(reached)
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(j,b,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertTrue(o.perform(action(j,b,BetaFinanceGesture.APPLY,f.workspaceRevision())) in listOf(BetaFinanceResult.Denied,BetaFinanceResult.Unknown))
        }
        assertEquals(1L,f.debtCount());assertEquals(1L,f.receiptCount());assertEquals(1L,f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
    }
    @Test fun k11SupersededEffectFailsClosed() {
        val f=Fixture();val s=schedule();val i=create(s,0L)
        f.owner().use { o ->
            val a=o.commit(i,f.revision);val b=o.commit(change(FinanceCommitmentLifecycle.SetActive(s.id,1L,false,date+1),1L),a.workspaceRevision)
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(i,a,BetaFinanceGesture.RECOVER,b.workspaceRevision)))
            denied(o.perform(open(create(debt(),2L,"foreign",ConversationId("wrong-chat")),b.workspaceRevision)))
        }
        assertEquals(2L,f.receiptCount())
    }
    @Test fun k12LifecycleExpiryPhysicalReplacementNoEgress() {
        val f=Fixture();val req=open(create(debt(),0L),f.revision)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller:FaroV5BetaAndroidFinanceCommitmentAuthority
            scenario.onActivity {controller=FaroV5BetaAndroidFinanceCommitmentAuthority.openDev(it,f.req,f.gate);controller.confirmWorkspaceGesture(req)}
            scenario.moveToState(Lifecycle.State.CREATED);denied(controller.execute(req));scenario.moveToState(Lifecycle.State.RESUMED);denied(controller.execute(req))
            scenario.onActivity {controller.confirmWorkspaceGesture(req)};scenario.recreate();denied(controller.execute(req))
        }
        f.owner().use { o ->
            o.confirmWorkspaceGestureDev(req,1L);Thread.sleep(10L);denied(o.execute(req));o.confirmWorkspaceGestureDev(req)
            val foreign=app.noBackupFilesDir.toPath().toRealPath().resolve("retained-commitment-"+UUID.randomUUID())
            Files.move(f.reality,foreign);Files.copy(foreign,f.reality,COPY_ATTRIBUTES);assertEquals(BetaFinanceResult.Unavailable,o.execute(req))
        }
    }
}
