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
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentPaymentCommand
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
class FaroV5BetaAndroidFinanceCommitmentPaymentApi35Test {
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
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4d4"),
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
                    val create = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), chat, 100L, IdempotencyKey("beta-c4d4-chat"))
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

    private fun Fixture.paymentOwner()=BetaGenesisFinanceCommitmentPaymentDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
    private data class Prepared(val item:FinanceCommitmentCreate.PlanItem,val display:BetaFinanceDisplay,val revision:Long)
    private fun Fixture.prepare(linked:Boolean=false,scheduled:Boolean=false,amount:Long=1000L):Prepared {
        val funded=funded()
        val d=debt()
        return owner().use { o ->
            var wr=funded.workspaceRevision;var fr=3L
            if(linked) { wr=o.commit(create(d,fr),wr).workspaceRevision;fr++ }
            val sc=if(scheduled)schedule(debt=if(linked)d.id else null,amount=amount) else null
            if(sc!=null) { wr=o.commit(create(sc,fr),wr).workspaceRevision;fr++ }
            val p=item(sc).let { if(sc==null)it.copy(debtId=if(linked)d.id else null,expectedMinor=amount) else it }
            Prepared(p,o.commit(create(p,fr),wr),fr+1L)
        }
    }
    private fun payment(p:Prepared,id:String="pay1",amount:Long=350L,prior:Long=0,revision:Long=p.revision,
        accountId:FinanceAccountId=account.accountId,operation:OperationId=FinanceOperations.PLAN_ITEM_EXECUTE,
        conversation:ConversationId=chat):BetaFinanceCommitmentPaymentIntent =
        BetaFinanceCommitmentPaymentIntent("payment:$id",conversation,BetaFinanceCommitmentPaymentCommand(operation,
            FinanceCommitmentPayment(p.item.id,p.item.debtId,ars,prior,entry(id,FinanceEntryKind.EXPENSE,amount,revision,accountId).command)),revision)
    private fun open(i:BetaFinanceCommitmentPaymentIntent,rev:Long)=BetaFinanceCommitmentPaymentAction(i,BetaFinanceGesture.OPEN_REVIEW,rev)
    private fun action(i:BetaFinanceCommitmentPaymentIntent,d:BetaFinanceDisplay,g:BetaFinanceGesture,rev:Long=d.workspaceRevision)=
        BetaFinanceCommitmentPaymentAction(i,g,rev,d.context)
    private fun BetaGenesisFinanceCommitmentPaymentDev.perform(a:BetaFinanceCommitmentPaymentAction):BetaFinanceResult {
        confirmWorkspaceGestureDev(a);if(a.requiresFinance)confirmFinanceGestureDev(a);return execute(a)
    }
    private fun BetaGenesisFinanceCommitmentPaymentDev.approved(i:BetaFinanceCommitmentPaymentIntent,rev:Long):BetaFinanceDisplay {
        val p=display(perform(open(i,rev)));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        val a=display(perform(action(i,p,BetaFinanceGesture.APPROVE)));assertEquals(ConversationPlanReviewState.APPROVED,a.state);assertNull(a.receipt);return a
    }
    private fun BetaGenesisFinanceCommitmentPaymentDev.commit(i:BetaFinanceCommitmentPaymentIntent,rev:Long):BetaFinanceDisplay {
        val a=approved(i,rev);val c=display(perform(action(i,a,BetaFinanceGesture.APPLY)))
        assertEquals(ConversationPlanReviewState.COMMITTED,c.state);assertNotNull(c.receipt);assertEquals(a.context.planFingerprint,c.receipt?.planFingerprint);return c
    }
    private fun Fixture.exactPayment(i:BetaFinanceCommitmentPaymentIntent):Long {
        val p=i.command.value;val e=p.expense
        return count("SELECT count(*) FROM finance_plan_item_payment p JOIN finance_entry e ON e.entry_id=p.entry_id WHERE p.plan_item_id='${p.planItemId.value}' AND p.entry_id='${e.entryId.value}' AND p.amount_minor=${e.amountMinor} AND e.amount_minor=p.amount_minor AND e.kind='EXPENSE' AND e.currency_code='ARS' AND e.account_id='${e.accountId.value}' AND e.provenance_label='beta-local-synthetic-dev'")
    }
    @Test fun l01ReviewAndIndependentGrantsNoRealityWrite() {
        val f=Fixture();val p=f.prepare();val i=payment(p);val original=digest(f.reality)
        f.owner().use { prior ->
            prior.confirmWorkspaceGestureDev(open(create(debt(),p.revision),p.display.workspaceRevision))
            f.paymentOwner().use { denied(it.execute(open(i,p.display.workspaceRevision))) }
        }
        f.paymentOwner().use { o ->
            val a=o.approved(i,p.display.workspaceRevision);val apply=action(i,a,BetaFinanceGesture.APPLY)
            denied(o.execute(apply));o.confirmWorkspaceGestureDev(apply);denied(o.execute(apply))
            o.revokeWorkspaceDev();o.confirmFinanceGestureDev(apply);denied(o.execute(apply))
        }
        assertEquals(original,digest(f.reality));assertEquals(0L,f.paymentCount());assertEquals(p.revision,f.receiptCount())
    }
    @Test fun l02PartialPaymentExactAtomicExpenseLinkAndReceipt() {
        val f=Fixture();val p=f.prepare();val i=payment(p);val before=f.ledger();val unaffected=f.unaffected()
        val c=f.paymentOwner().use { it.commit(i,p.display.workspaceRevision) }
        val after=f.ledger()
        assertEquals(1L,f.exactPayment(i));assertEquals(1L,f.paymentCount());assertEquals(2L,f.entryCount())
        assertEquals(p.revision+1L,after.revision);assertEquals(7650L,after.ledgerMinor(account.accountId))
        assertEquals(before.accounts,after.accounts);assertEquals(before.entries,after.entries.filter { it.entryId!=i.command.value.expense.entryId })
        assertEquals(1L,f.exactItem(p.item));assertEquals(p.revision+1L,f.committedCount());assertEquals(p.revision+1L,f.receiptCount())
        assertEquals(unaffected,f.unaffected());assertNotNull(c.receipt)
    }
    @Test fun l03CompleteRemainderAndRecoverBothOriginalReceipts() {
        val f=Fixture();val p=f.prepare();val i=payment(p)
        f.paymentOwner().use { o ->
            val a=o.commit(i,p.display.workspaceRevision)
            val j=payment(p,"pay2",650L,350L,p.revision+1L)
            val b=o.commit(j,a.workspaceRevision)
            val recovered=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,b.workspaceRevision)))
            assertEquals(a.receipt,recovered.receipt)
            val second=display(o.perform(action(j,b,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertEquals(b.receipt,second.receipt)
            denied(o.perform(open(payment(p,"excess",1L,1000L,p.revision+2L),f.workspaceRevision())))
            assertTrue(o.perform(action(j,b,BetaFinanceGesture.APPLY,f.workspaceRevision())) in listOf(BetaFinanceResult.Denied,BetaFinanceResult.Unknown))
            assertEquals(1L,f.exactPayment(i));assertEquals(1L,f.exactPayment(j))
        }
        assertEquals(2L,f.paymentCount());assertEquals(3L,f.entryCount());assertEquals(7000L,f.ledger().ledgerMinor(account.accountId));assertEquals(p.revision+2L,f.receiptCount())
    }
    @Test fun l04DebtPaymentExistingManualItemOnly() {
        val f=Fixture();val p=f.prepare(linked=true);val i=payment(p,operation=FinanceOperations.DEBT_PAYMENT_RECORD)
        f.paymentOwner().use { o ->
            val bad=i.copy(command=i.command.copy(value=i.command.value.copy(debtId=FinanceCommitmentId("wrong"))))
            denied(o.perform(open(bad,p.display.workspaceRevision)))
            val missing=i.copy(command=i.command.copy(value=i.command.value.copy(planItemId=FinanceCommitmentId("missing"))))
            denied(o.perform(open(missing,p.display.workspaceRevision)))
            assertNotNull(o.commit(i,p.display.workspaceRevision).receipt)
        }
        assertEquals(1L,f.debtCount());assertEquals(1L,f.itemCount());assertEquals(0L,f.scheduleCount());assertEquals(1L,f.exactPayment(i))
    }
    @Test fun l05WrongAccountPriorRevisionAmountAndConflictingReview() {
        val f=Fixture();val p=f.prepare(amount=10000L);val i=payment(p);val wr=p.display.workspaceRevision
        f.paymentOwner().use { o ->
            for(bad in listOf(payment(p,prior=1L),payment(p,revision=p.revision-1L),payment(p,accountId=destination.accountId),
                payment(p,accountId=FinanceAccountId.of("missing-account")),payment(p,amount=9000L),
                payment(p,conversation=ConversationId("wrong-chat")))) denied(o.perform(open(bad,wr)))
            val pending=display(o.perform(open(i,wr)))
            denied(o.perform(open(payment(p,amount=400L),pending.workspaceRevision)))
        }
        assertEquals(0L,f.paymentCount());assertEquals(1L,f.entryCount());assertEquals(p.revision,f.receiptCount())
        assertTrue(runCatching { i.command.copy(value=i.command.value.copy(currency=FinanceCurrencyCode.of("USD"))) }.isFailure)
    }
    @Test fun l06PaidItemCannotCancelOrRetire() {
        val f=Fixture();val p=f.prepare(scheduled=true);val i=payment(p)
        val c=f.paymentOwner().use { it.commit(i,p.display.workspaceRevision) }
        f.owner().use { o ->
            denied(o.perform(open(change(FinanceCommitmentLifecycle.Cancel(p.item.id,date+1),p.revision+1L),c.workspaceRevision)))
            denied(o.perform(open(change(FinanceCommitmentLifecycle.Retire(checkNotNull(p.item.schedule).id,1L,date+1),p.revision+1L),c.workspaceRevision)))
        }
        assertEquals(1L,f.exactItem(p.item));assertEquals(1L,f.exactPayment(i));assertEquals(p.revision+1L,f.receiptCount())
    }
    @Test fun l07CancelledItemCannotBePaid() {
        val f=Fixture();val p=f.prepare()
        val c=f.owner().use { it.commit(change(FinanceCommitmentLifecycle.Cancel(p.item.id,date+1),p.revision),p.display.workspaceRevision) }
        f.paymentOwner().use { denied(it.perform(open(payment(p,revision=p.revision+1L),c.workspaceRevision))) }
        assertEquals(1L,f.exactItem(p.item,"CANCELLED",date+1));assertEquals(0L,f.paymentCount());assertEquals(1L,f.entryCount())
    }
    @Test fun l08EitherGrantRevokedBeforeCommitRollsBackBothEffects() {
        val f=Fixture();val p=f.prepare();val before=f.ledger();var rev=p.display.workspaceRevision
        for(finance in listOf(true,false)) {
            f.paymentOwner().use { o ->
                val i=payment(p,"revoke-$finance");val a=o.approved(i,rev);val apply=action(i,a,BetaFinanceGesture.APPLY)
                o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
                assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                    if(it==BetaGenesisFinanceAccountDev.Edge.BEFORE_REALITY_COMMIT) {reached=true;if(finance)o.revokeFinanceDev() else o.revokeWorkspaceDev()}
                });assertTrue(reached)
            }
            rev=f.workspaceRevision();assertEquals(before,f.ledger());assertEquals(0L,f.paymentCount());assertEquals(p.revision,f.receiptCount());assertEquals(p.revision,f.committedCount())
        }
    }
    @Test fun l09LostAckAndPreparedUnknownNeverReplay() {
        val f=Fixture();val p=f.prepare();val i=payment(p);lateinit var a:BetaFinanceDisplay
        f.paymentOwner().use { o ->
            a=o.approved(i,p.display.workspaceRevision);val apply=action(i,a,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}})
            assertTrue(reached);denied(o.execute(apply))
        }
        f.paymentOwner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER))).receipt)
            val j=payment(p,"prepared",650L,350L,p.revision+1L)
            val b=o.approved(j,r.workspaceRevision);val apply=action(j,b,BetaFinanceGesture.APPLY)
            o.confirmWorkspaceGestureDev(apply);o.confirmFinanceGestureDev(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){if(it==BetaGenesisFinanceAccountDev.Edge.AFTER_BEGIN){reached=true;error("PREPARED interruption")}});assertTrue(reached)
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(j,b,BetaFinanceGesture.RECOVER,f.workspaceRevision())))
            assertTrue(o.perform(action(j,b,BetaFinanceGesture.APPLY,f.workspaceRevision())) in listOf(BetaFinanceResult.Denied,BetaFinanceResult.Unknown))
        }
        assertEquals(1L,f.exactPayment(i));assertEquals(1L,f.paymentCount());assertEquals(p.revision+1L,f.receiptCount())
        assertEquals(1L,f.count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
    }
    @Test fun l10LifecycleExpiryWrongRootAndNoEgress() {
        val f=Fixture();val p=f.prepare();val req=open(payment(p),p.display.workspaceRevision)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller:FaroV5BetaAndroidFinanceCommitmentPaymentAuthority
            scenario.onActivity {controller=FaroV5BetaAndroidFinanceCommitmentPaymentAuthority.openDev(it,f.req,f.gate);controller.confirmWorkspaceGesture(req)}
            scenario.moveToState(Lifecycle.State.CREATED);denied(controller.execute(req));scenario.moveToState(Lifecycle.State.RESUMED);denied(controller.execute(req))
            scenario.onActivity {controller.confirmWorkspaceGesture(req)};scenario.recreate();denied(controller.execute(req))
        }
        f.paymentOwner().use { o ->
            o.confirmWorkspaceGestureDev(req,1L);Thread.sleep(10L);denied(o.execute(req));o.confirmWorkspaceGestureDev(req)
            val foreign=app.noBackupFilesDir.toPath().toRealPath().resolve("retained-payment-"+UUID.randomUUID())
            Files.move(f.reality,foreign);Files.copy(foreign,f.reality,COPY_ATTRIBUTES);assertEquals(BetaFinanceResult.Unavailable,o.execute(req))
        }
    }
}
