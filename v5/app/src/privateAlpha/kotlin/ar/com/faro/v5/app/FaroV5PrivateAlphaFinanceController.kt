package ar.com.faro.v5.app

import android.app.Activity
import android.os.Looper
import android.util.AtomicFile
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.workspace.*
import java.io.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentPaymentCommand
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductQuery
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductReadSnapshot
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Explicit manual Finance input. Not a bank connector or an alternate ledger. */
internal sealed interface AlphaFinanceDraft {
    data class Account(val name: String, val nature: FinanceAccountNature, val openingMinor: Long,val currency:FinanceCurrencyCode=FinanceCurrencyCode.of("ARS")) : AlphaFinanceDraft
    data class Entry(val account: FinanceAccountId, val kind: FinanceEntryKind, val amountMinor: Long,
        val date: LocalDate, val concept: String, val category: String) : AlphaFinanceDraft
    data class Transfer(val from: FinanceAccountId, val to: FinanceAccountId, val amountMinor: Long,
        val date: LocalDate, val concept: String) : AlphaFinanceDraft
    data class Fx(val from:FinanceAccountId,val to:FinanceAccountId,val debit:Long,val credit:Long,val date:LocalDate,val concept:String):AlphaFinanceDraft
    data class Budget(val key: FinanceBudgetKey,val limitMinor:Long?) : AlphaFinanceDraft
    data class Commitment(val value: BetaFinanceCommitmentCommand) : AlphaFinanceDraft
    data class CreditLine(val name:String,val creditor:String,val limit:Long):AlphaFinanceDraft
    data class FinancedPurchase(val lineId:String,val title:String,val category:String,val total:Long,val installments:Int,val firstDue:LocalDate):AlphaFinanceDraft
    data class Floor(val amount:Long?) : AlphaFinanceDraft
    data class Reserve(val label:String,val amount:Long) : AlphaFinanceDraft
    data class Release(val id:String) : AlphaFinanceDraft
    data class ApplyReserve(val id:String,val account:FinanceAccountId,val amount:Long,
        val date:LocalDate,val concept:String,val category:String) : AlphaFinanceDraft
    data class Payment(val item: FinanceCalendarItem, val account: FinanceAccountId, val amountMinor: Long,
        val date: LocalDate, val concept: String, val category: String) : AlphaFinanceDraft
}

internal data class AlphaFinancePreview(val text: String, val state: ConversationPlanReviewState)
internal data class AlphaFinanceUiState(val snapshot: FinanceSnapshot? = null, val preview: AlphaFinancePreview? = null,
    val status: String = "Activá o consultá Finanzas.", val busy: Boolean = false,
    val product: RealityBetaFinanceProductReadSnapshot? = null,val fxEnabled:Boolean=false)

internal class FaroV5PrivateAlphaFinanceController(private val activity: Activity,
    private val foreground: () -> Boolean,
    sharedExecutor: java.util.concurrent.ExecutorService? = null) : AutoCloseable {
    private val app = activity.applicationContext
    private val ownsExecutor = sharedExecutor == null
    private val executor = sharedExecutor ?: Executors.newSingleThreadExecutor()
    private val epoch = AtomicLong()
    private val revoker = AtomicReference<(() -> Unit)?>(null)
    private val gate get() = FaroV5PrivateAlphaFinanceRoot.materialGate
    private val pendingFile = AtomicFile(File(app.noBackupFilesDir, "faro-alpha-finance-pending-v1.bin"))
    private var visible: () -> Boolean = { false }
    private var listener: (AlphaFinanceUiState) -> Unit = {}
    private var state = AlphaFinanceUiState()
    private var closed = false
    // Worker-only explicit selected month and authenticated read cut; never persisted as Reality.
    private var plannedMonth: YearMonth? = null
    private var budgetKey: FinanceBudgetKey? = null
    private var product: RealityBetaFinanceProductReadSnapshot? = null
    // Fixed-code local diagnostics: never log exception messages, amounts, IDs or inputs.
    private fun diagnostic(stage: String, failure: Exception? = null) {
        val frame = failure?.stackTrace?.firstOrNull { it.className.startsWith("ar.com.faro.v5.") }
        android.util.Log.i("FAROAlphaFinance", stage + (failure?.let { " " + it.javaClass.simpleName + " @" + frame?.className + ":" + frame?.lineNumber } ?: ""))
    }

    fun bind(isVisible: () -> Boolean, onState: (AlphaFinanceUiState) -> Unit) {
        check(Looper.myLooper() == Looper.getMainLooper())
        visible = isVisible; listener = onState
        listener(state)
    }
    fun revoke() {
        check(Looper.myLooper() == Looper.getMainLooper())
        diagnostic("FOREGROUND_REVOKED")
        epoch.incrementAndGet()
        revoker.get()?.invoke()
        state = AlphaFinanceUiState(status = "Consultá Finanzas para actualizar.")
        listener(state)
    }
    override fun close() {
        revoke(); closed = true; visible = { false }; listener = {}; if (ownsExecutor) executor.shutdown()
    }
    private fun alive(token: Long) { check(epoch.get() == token) { "Foreground Finance authorization lost" } }
    private fun <R> withAuthority(token: Long, close: () -> Unit, loss: () -> Unit,
        enter: () -> Unit, run: () -> R): R {
        check(revoker.compareAndSet(null, loss))
        try { alive(token); enter(); alive(token); return run().also { alive(token) } }
        finally { revoker.compareAndSet(loss, null); close() }
    }
    private data class Cut(val snapshot: FinanceSnapshot, val workspace: WorkspaceRevisionSnapshot)
    private fun read(platform: BetaGenesisAlphaFinancePlatform, token: Long): Cut {
        diagnostic("READ_OPEN")
        val owner = BetaGenesisAlphaFinanceRead.open(platform, gate)
        return withAuthority(token, owner::close, owner::foregroundLost, owner::foregroundEntered) {
            owner.confirm()
            diagnostic("READ_LEDGER")
            val ledgerResult = owner.finance()
            diagnostic("READ_LEDGER_" + ledgerResult.javaClass.simpleName)
            val snapshot = ledgerResult as? BetaGenesisReadResult.Available<FinanceSnapshot> ?: error("Libro no disponible")
            diagnostic("READ_CONTEXT")
            val contextResult = owner.financeWorkspace()
            diagnostic("READ_CONTEXT_" + contextResult.javaClass.simpleName)
            val workspace = contextResult as? BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot> ?: error("Contexto no disponible")
            Cut(snapshot.value, workspace.value)
        }
    }
    private fun readProduct(platform: BetaGenesisAlphaFinancePlatform, token: Long, month: YearMonth,
        expectedRevision: Long): RealityBetaFinanceProductReadSnapshot {
        val owner = BetaGenesisAlphaFinanceRead.open(platform, gate)
        return withAuthority(token, owner::close, owner::foregroundLost, owner::foregroundEntered) {
            val q = RealityBetaFinanceProductQuery(FinanceCurrencyCode.of("ARS"),ZoneId.systemDefault(),month,month,
                budgetKey=budgetKey?.takeIf{it.period==month},includeMonthClose=true)
            val result = owner.financeProduct(q) as? BetaGenesisReadResult.Available<RealityBetaFinanceProductReadSnapshot>
                ?: error("Calendario no disponible")
            check(result.value.dashboard.stamp.revision == expectedRevision && result.value.query == q)
            result.value
        }
    }
    private fun refreshProduct(platform: BetaGenesisAlphaFinancePlatform, token: Long, cut: Cut) {
        val month = plannedMonth ?: return
        product = try { readProduct(platform,token,month,cut.snapshot.revision) }
        catch (failure: Exception) { diagnostic("PLAN_READ_FAILED",failure); null }
        alive(token)
    }
    private fun platform(): BetaGenesisAlphaFinancePlatform =
        FaroV5PrivateAlphaFinanceRoot.financePlatform(app)

    private fun activate(token: Long): Pair<BetaGenesisAlphaFinancePlatform, Cut> {
        alive(token)
        diagnostic("ACTIVATE_START")
        if (!FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(app)) {
            diagnostic("ENROLL_START")
            FaroV5PrivateAlphaFinanceRoot.enroll(app)
            diagnostic("ENROLL_DONE")
        }
        val platform = platform()
        diagnostic("PLATFORM_READY")
        var cut = read(platform, token)
        if (cut.workspace.workspace.conversations.isEmpty()) {
            check(cut.workspace.revision == 0L && cut.workspace.workspace.activeConversationId == null)
            val intent = BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L, null), ALPHA_FINANCE_WORKSPACE,
                System.currentTimeMillis(), IdempotencyKey("alpha-finance-workspace-create-v1"))
            val owner = BetaGenesisAlphaFinanceWorkspace.open(platform, gate)
            withAuthority(token, owner::close, owner::foregroundLost, owner::foregroundEntered) {
                owner.confirmCreate(intent)
                diagnostic("CONTEXT_CREATE")
                val result = owner.create(intent)
                diagnostic("CONTEXT_CREATE_" + result.javaClass.simpleName)
                check(result is BetaWorkspaceMutationResult.Committed)
            }
            cut = read(platform, token)
        }
        return platform to selectReserved(platform, token, cut)
    }

    /** The original Finance Review context is never a normal Chat. A local Finance gesture
     * may select it, even for recovery; no restoration of a stale Workspace revision. */
    private fun selectReserved(platform: BetaGenesisAlphaFinancePlatform, token: Long, initial: Cut): Cut {
        check(initial.workspace.workspace.conversations.any { it.id == ALPHA_FINANCE_WORKSPACE && !it.archived })
        if (initial.workspace.workspace.activeConversationId == ALPHA_FINANCE_WORKSPACE) return initial
        val intent = BetaWorkspaceIntent.Select(BetaWorkspaceContext(initial.workspace.revision,
            initial.workspace.workspace.activeConversationId), ALPHA_FINANCE_WORKSPACE,
            IdempotencyKey("alpha-finance-select-" + UUID.randomUUID()))
        val owner = BetaGenesisAlphaFinanceWorkspace.open(platform, gate)
        withAuthority(token, owner::close, owner::foregroundLost, owner::foregroundEntered) {
            owner.confirmSelect(intent)
            check(owner.select(intent) is BetaWorkspaceMutationResult.Committed)
        }
        return read(platform, token).also {
            check(it.workspace.workspace.activeConversationId == ALPHA_FINANCE_WORKSPACE)
        }
    }

    private sealed interface Command {
        val payload: CanonicalPayload
        data class Account(val value: FinanceAccountCreate) : Command {
            override val payload get() = FinanceAccountCreatePayload.payload(value) }
        data class Entry(val value: FinanceEntryRecord) : Command {
            override val payload get() = FinanceEntryRecordPayload.payload(value) }
        data class Transfer(val value: FinanceTransferRecord) : Command {
            override val payload get() = FinanceTransferRecordPayload.payload(value) }
        data class Fx(val value:FinanceFxCommand):Command { override val payload get()=value.payload }
        data class Budget(val value: FinanceBudgetChange) : Command {
            override val payload get()=FinanceBudgetChangePayload.payload(value) }
        data class Commitment(val value: BetaFinanceCommitmentCommand) : Command {
            override val payload get() = value.payload }
        data class Protection(val value:FinanceProtectionCommand) : Command { override val payload get()=value.payload }
        data class Credit(val value:FinanceCreditCommand) : Command { override val payload get()=value.payload }
        data class Payment(val value: BetaFinanceCommitmentPaymentCommand) : Command {
            override val payload get() = value.payload }
    }
    private data class Pending(val root: String, val requestId: String, val ledgerRevision: Long,
        val command: Command, val context: ConversationPlanReviewContext, val state: ConversationPlanReviewState)

    private fun command(draft: AlphaFinanceDraft, cut: Cut): Command {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        fun time(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            .also { require(it in 0..now) }
        fun known(account: FinanceAccountId) { require(cut.snapshot.accounts.any { it.accountId == account && it.currency.value=="ARS" }) }
        fun protection(op:OperationId,target:String?=null,label:String?=null,amount:Long?=null,expense:FinanceEntryRecord?=null):Command {
            val p=checkNotNull(product?.protection)
            check(p.revision==cut.snapshot.revision)
            if(target!=null && op!=FinanceOperations.RESERVATION_CREATE)
                check(p.reservations.any{it.id==target && it.state=="ACTIVE"})
            return Command.Protection(FinanceProtectionCommand(op,"alpha-protection-"+id,cut.snapshot.revision,now,
                FinanceCurrencyCode.of("ARS"),target,label,amount,expense))
        }
        return when (draft) {
            is AlphaFinanceDraft.Account -> Command.Account(FinanceAccountCreate(
                FinanceAccountId.of("alpha-account-" + id), FinanceAccountDisplayName.of(draft.name),
                draft.currency, draft.nature, draft.openingMinor))
            is AlphaFinanceDraft.Entry -> {
                known(draft.account)
                Command.Entry(FinanceEntryRecord(FinanceEntryId.of("alpha-entry-" + id), draft.account,
                    draft.amountMinor, draft.kind, FinanceEntryConcept.of(draft.concept),
                    FinanceEntryCategory.of(draft.category), time(draft.date), now, "alpha-local-manual"))
            }
            is AlphaFinanceDraft.Transfer -> {
                known(draft.from); known(draft.to)
                Command.Transfer(FinanceTransferRecord(FinanceTransferId("alpha-transfer-" + id),
                    draft.from, draft.to, FinanceCurrencyCode.of("ARS"), draft.amountMinor,
                    time(draft.date), now, FinanceEntryConcept.of(draft.concept), false))
            }
            is AlphaFinanceDraft.Fx -> {
                require(FaroV5PrivateAlphaFinanceRoot.supportsFx(app))
                val from=cut.snapshot.accounts.single{it.accountId==draft.from}
                val to=cut.snapshot.accounts.single{it.accountId==draft.to}
                Command.Fx(FinanceFxCommand("alpha-fx-"+id,cut.snapshot.revision,from.accountId,to.accountId,
                    from.currency,to.currency,draft.debit,draft.credit,time(draft.date),now,FinanceEntryConcept.of(draft.concept)))
            }
            is AlphaFinanceDraft.Budget -> {
                check(product?.dashboard?.stamp?.revision==cut.snapshot.revision && product?.query?.from==draft.key.period)
                require(draft.key.currency.value=="ARS" && draft.key.category.value.isNotBlank() && draft.key.category.value.length<=160)
                budgetKey=draft.key
                Command.Budget(FinanceBudgetChange(draft.key,cut.snapshot.revision,draft.limitMinor,now))
            }
            is AlphaFinanceDraft.Commitment -> {
                check(product?.dashboard?.stamp?.revision == cut.snapshot.revision)
                Command.Commitment(draft.value)
            }
            is AlphaFinanceDraft.CreditLine -> {
                check(product?.credit?.revision==cut.snapshot.revision)
                Command.Credit(FinanceCreditCommand(FinanceOperations.CREDIT_LINE_CREATE,"alpha-credit-event-"+id,cut.snapshot.revision,now,
                    "alpha-credit-line-"+id,draft.name.trim(),draft.limit,creditor=draft.creditor.trim()))
            }
            is AlphaFinanceDraft.FinancedPurchase -> {
                val credit=checkNotNull(product?.credit);check(credit.revision==cut.snapshot.revision)
                val line=credit.lines.single{it.id==draft.lineId};require(draft.total<=line.availableMinor)
                Command.Credit(FinanceCreditCommand(FinanceOperations.FINANCED_PURCHASE_RECORD,"alpha-credit-event-"+id,cut.snapshot.revision,now,
                    line.id,draft.title.trim(),draft.total,category=draft.category.trim(),installments=draft.installments,firstDue=draft.firstDue))
            }
            is AlphaFinanceDraft.Floor -> protection(if(draft.amount==null)FinanceOperations.SAVINGS_FLOOR_CLEAR else FinanceOperations.SAVINGS_FLOOR_SET,amount=draft.amount)
            is AlphaFinanceDraft.Reserve -> protection(FinanceOperations.RESERVATION_CREATE,"alpha-reservation-"+id,draft.label.trim(),draft.amount)
            is AlphaFinanceDraft.Release -> protection(FinanceOperations.RESERVATION_RELEASE,draft.id)
            is AlphaFinanceDraft.ApplyReserve -> {
                known(draft.account)
                protection(FinanceOperations.RESERVATION_APPLY,draft.id,expense=FinanceEntryRecord(
                    FinanceEntryId.of("alpha-entry-"+id),draft.account,draft.amount,FinanceEntryKind.EXPENSE,
                    FinanceEntryConcept.of(draft.concept),FinanceEntryCategory.of(draft.category),time(draft.date),now,"alpha-local-manual"))
            }
            is AlphaFinanceDraft.Payment -> {
                known(draft.account)
                check(product?.dashboard?.stamp?.revision == cut.snapshot.revision &&
                    product?.calendar?.items?.singleOrNull { it.id == draft.item.id } == draft.item)
                require(draft.item.title!=null && draft.amountMinor in 1..draft.item.outstandingMinor)
                require(draft.item.debtId==null || draft.item.direction==FinanceEntryKind.EXPENSE)
                val expense = FinanceEntryRecord(FinanceEntryId.of("alpha-entry-" + id),draft.account,
                    draft.amountMinor,draft.item.direction,FinanceEntryConcept.of(draft.concept),
                    FinanceEntryCategory.of(draft.category),time(draft.date),now,"alpha-local-manual")
                Command.Payment(BetaFinanceCommitmentPaymentCommand(
                    if(draft.item.debtId==null) FinanceOperations.PLAN_ITEM_EXECUTE else FinanceOperations.DEBT_PAYMENT_RECORD,
                    FinanceCommitmentPayment(draft.item.id,draft.item.debtId,FinanceCurrencyCode.of("ARS"),draft.item.paidMinor,expense)))
            }
        }
    }
    private fun preview(p: Pending, snapshot: FinanceSnapshot): AlphaFinancePreview {
        fun name(id: FinanceAccountId) = snapshot.accounts.singleOrNull { it.accountId == id }?.displayName?.value ?: id.value
        fun money(minor: Long) = "ARS " + BigDecimal.valueOf(minor, 2).toPlainString()
        fun date(ms:Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        fun kind(k:FinanceEntryKind)=if(k==FinanceEntryKind.INCOME)"Ingreso previsto" else "Gasto previsto"
        fun scheduleName(id:FinanceCommitmentId)=product?.calendar?.schedules?.singleOrNull{it.definition.id==id}?.definition?.title ?: id.value
        fun itemName(id:FinanceCommitmentId)=product?.calendar?.items?.singleOrNull{it.id==id}?.title ?: id.value
        fun debtName(id:FinanceCommitmentId?)=id?.let { key -> product?.calendar?.debts?.singleOrNull{it.id==key}?.title ?: key.value } ?: "Sin deuda"
        val text = when(val cmd = p.command) {
            is Command.Account -> "Cuenta: ${cmd.value.displayName.value} · ${cmd.value.nature.name} · saldo inicial ${cmd.value.currency.value} ${BigDecimal.valueOf(cmd.value.openingBalanceMinor,2).toPlainString()}"
            is Command.Entry -> "${if(cmd.value.kind == FinanceEntryKind.INCOME) "Ingreso" else "Gasto"} · ${name(cmd.value.accountId)} · ${money(cmd.value.amountMinor)} · ${cmd.value.concept.value} · ${cmd.value.category.value} · ${date(cmd.value.effectiveAtEpochMillis)}"
            is Command.Transfer -> "Transferencia: ${name(cmd.value.fromAccountId)} → ${name(cmd.value.toAccountId)} · ${money(cmd.value.amountMinor)} · ${cmd.value.concept.value} · ${date(cmd.value.effectiveAtEpochMillis)}"
            is Command.Fx -> cmd.value.let { q ->
                "Cambio manual · "+name(q.from)+" "+q.fromCurrency.value+" "+BigDecimal.valueOf(q.debit,2).toPlainString()+
                    " → "+name(q.to)+" "+q.toCurrency.value+" "+BigDecimal.valueOf(q.credit,2).toPlainString()+
                    " · "+q.concept.value+" · "+date(q.effectiveAt)+". No envía dinero."
            }
            is Command.Budget -> cmd.value.let { b ->
                (b.limitMinor?.let { "Fijar presupuesto "+money(it) } ?: "Quitar presupuesto")+
                    " · "+b.key.period+" · "+b.key.category.value+". No mueve dinero."
            }
            is Command.Commitment -> when(val v = cmd.value) {
                is BetaFinanceCommitmentCommand.Create -> when(val q=v.value) {
                    is FinanceCommitmentCreate.Schedule -> "Crear calendario ${q.title ?: q.id.value} · ${kind(q.direction)} · ${money(q.installmentMinor)} · desde ${q.startPeriod} · ${q.recurrence} · cuotas ${q.totalCount ?: "sin límite"} · deuda ${debtName(q.debtId)}"
                    is FinanceCommitmentCreate.PlanItem -> "Crear vencimiento ${q.title ?: q.id.value} · ${kind(q.direction)} · ${money(q.expectedMinor)} · ${q.dueDate} · calendario ${q.schedule?.id?.let(::scheduleName) ?: "manual"} · deuda ${debtName(q.debtId)}"
                    is FinanceCommitmentCreate.Debt -> "Declarar deuda ${q.title} · acreedor ${q.creditor} · capital declarado ${money(q.principalMinor)}. No registra ingreso ni gasto."
                }
                is BetaFinanceCommitmentCommand.Lifecycle -> when(val q=v.value) {
                    is FinanceCommitmentLifecycle.Edit -> "Modificar calendario ${scheduleName(q.id)} v${q.expectedVersion} · nuevo nombre ${q.replacement.title} · ${kind(q.replacement.direction)} · nuevo importe ${money(q.replacement.installmentMinor)} · desde ${q.replacement.startPeriod} · ${q.replacement.recurrence} · cuotas ${q.replacement.totalCount ?: "sin límite"} · deuda ${debtName(q.replacement.debtId)}"
                    is FinanceCommitmentLifecycle.SetActive -> (if(q.active) "Reactivar " else "Pausar ") + scheduleName(q.id) + " v" + q.expectedVersion
                    is FinanceCommitmentLifecycle.Retire -> "Retirar calendario sin historial ${scheduleName(q.id)} v${q.expectedVersion}"
                    is FinanceCommitmentLifecycle.Cancel -> "Cancelar vencimiento sin registros ${itemName(q.id)}"
                }
            }
            is Command.Credit -> cmd.value.let { q ->
                if(q.operation==FinanceOperations.CREDIT_LINE_CREATE)
                    "Línea de crédito "+q.title+" · "+q.creditor+" · límite "+money(q.amountMinor)+". No mueve dinero."
                else "Compra financiada "+q.title+" · "+(product?.credit?.lines?.singleOrNull{it.id==q.lineId}?.title?:q.lineId)+
                    " · "+money(q.amountMinor)+" · "+q.installments+" cuotas desde "+q.firstDue+" · "+q.category+". No mueve dinero."
            }
            is Command.Protection -> cmd.value.let { q ->
                val reservation=product?.protection?.reservations?.singleOrNull{it.id==q.reservationId}
                when(q.operation) {
                    FinanceOperations.SAVINGS_FLOOR_SET -> "Fijar piso de ahorro "+money(checkNotNull(q.amountMinor))+". No mueve dinero."
                    FinanceOperations.SAVINGS_FLOOR_CLEAR -> "Quitar piso de ahorro. No mueve dinero."
                    FinanceOperations.RESERVATION_CREATE -> "Reservar "+money(checkNotNull(q.amountMinor))+" · "+q.label+". No mueve dinero."
                    FinanceOperations.RESERVATION_RELEASE -> "Liberar reserva "+(reservation?.label?:q.reservationId)+(reservation?.let{" · "+money(it.remainingMinor)}?:"")+". No mueve dinero."
                    FinanceOperations.RESERVATION_APPLY -> checkNotNull(q.expense).let{e->"Aplicar reserva "+(reservation?.label?:q.reservationId)+" · "+money(e.amountMinor)+" · "+name(e.accountId)+" · "+e.concept.value+" · "+e.category.value+" · "+date(e.effectiveAtEpochMillis)+". Registro local; no envía dinero."}
                    else -> error("Unknown protection action")
                }
            }
            is Command.Payment -> cmd.value.value.let { q ->
                "${if(q.expense.kind==FinanceEntryKind.INCOME)"Cobro local" else "Pago local"} ${money(q.expense.amountMinor)} · ${name(q.expense.accountId)} · vencimiento ${itemName(q.planItemId)} · deuda ${debtName(q.debtId)} · registrado antes ${money(q.expectedPreviouslyPaidMinor)} · ${q.expense.concept.value} · ${date(q.expense.effectiveAtEpochMillis)}. No envía dinero."
            }
        }
        return AlphaFinancePreview(text, p.state)
    }

    /** A pending UI envelope is not authority. Recovery always revalidates original canonical Review/receipt. */
    private fun encode(p: Pending): ByteArray = ByteArrayOutputStream().use { b ->
        DataOutputStream(b).use { d ->
            d.writeUTF("FARO_ALPHA_MANUAL_PENDING_V1"); d.writeUTF(p.root); d.writeUTF(p.requestId)
            d.writeLong(p.ledgerRevision)
            val payload = p.command.payload; d.writeUTF(payload.formatId)
            val bytes = payload.copyBytes(); check(bytes.size in 1..8192); d.writeInt(bytes.size); d.write(bytes)
            d.writeUTF(p.context.reviewId); d.writeUTF(p.context.authorityToken)
            d.writeLong(p.context.expectedRevision); d.writeUTF(p.context.planFingerprint.value)
            d.writeUTF(p.state.name)
        }; b.toByteArray()
    }
    private fun decode(bytes: ByteArray): Pending {
        check(bytes.size in 1..16384)
        return DataInputStream(ByteArrayInputStream(bytes)).use { d ->
            check(d.readUTF() == "FARO_ALPHA_MANUAL_PENDING_V1")
            val root = d.readUTF(); val id = d.readUTF(); val revision = d.readLong()
            val format = d.readUTF(); val size = d.readInt(); check(size in 1..8192)
            val payload = CanonicalPayload.fromEncoded(format, ByteArray(size).also { d.readFully(it) })
            val cmd = when(format) {
                FinanceAccountCreatePayload.FORMAT_ID -> Command.Account(checkNotNull(FinanceAccountCreatePayload.decode(payload)))
                FinanceEntryRecordPayload.FORMAT_ID -> Command.Entry(checkNotNull(FinanceEntryRecordPayload.decode(payload)))
                FinanceFxPayload.FORMAT_ID -> Command.Fx(checkNotNull(FinanceFxPayload.decode(payload)))
                FinanceTransferRecordPayload.FORMAT_ID -> Command.Transfer(checkNotNull(FinanceTransferRecordPayload.decode(payload)))
                "${FinanceOperations.BUDGET_SET.value}.v1", "${FinanceOperations.BUDGET_CLEAR.value}.v1" -> {
                    val op=if(format.startsWith(FinanceOperations.BUDGET_SET.value+".")) FinanceOperations.BUDGET_SET else FinanceOperations.BUDGET_CLEAR
                    Command.Budget(checkNotNull(FinanceBudgetChangePayload.decode(op,payload)))
                }
                "${FinanceOperations.DEBT_CREATE.value}.v1" -> Command.Commitment(BetaFinanceCommitmentCommand.Create(
                    checkNotNull(FinanceCommitmentCreatePayload.decode(FinanceOperations.DEBT_CREATE,payload))))
                "${FinanceOperations.SCHEDULE_CREATE.value}.v1", "${FinanceOperations.PLAN_ITEM_CREATE.value}.v1",
                "${FinanceOperations.SCHEDULE_CREATE.value}.v2", "${FinanceOperations.PLAN_ITEM_CREATE.value}.v2" -> {
                    val op=if(format.substringBeforeLast('.')==FinanceOperations.SCHEDULE_CREATE.value) FinanceOperations.SCHEDULE_CREATE else FinanceOperations.PLAN_ITEM_CREATE
                    Command.Commitment(BetaFinanceCommitmentCommand.Create(checkNotNull(FinanceCommitmentCreatePayload.decode(op,payload))))
                }
                "${FinanceOperations.SCHEDULE_UPDATE.value}.v1", "${FinanceOperations.SCHEDULE_UPDATE.value}.v2", "${FinanceOperations.SCHEDULE_SET_ACTIVE.value}.v1",
                "${FinanceOperations.SCHEDULE_DELETE.value}.v1", "${FinanceOperations.PLAN_ITEM_CANCEL.value}.v1" -> {
                    val op = listOf(FinanceOperations.SCHEDULE_UPDATE,FinanceOperations.SCHEDULE_SET_ACTIVE,
                        FinanceOperations.SCHEDULE_DELETE,FinanceOperations.PLAN_ITEM_CANCEL).single { it.value==format.substringBeforeLast('.') }
                    Command.Commitment(BetaFinanceCommitmentCommand.Lifecycle(checkNotNull(FinanceCommitmentLifecyclePayload.decode(op,payload))))
                }
                "${FinanceOperations.CREDIT_LINE_CREATE.value}.v1", "${FinanceOperations.FINANCED_PURCHASE_RECORD.value}.v1" -> {
                    val op=FinanceOperations.CREDIT_MUTATIONS.single{it.value==format.substringBeforeLast('.')}
                    Command.Credit(checkNotNull(FinanceCreditPayload.decode(op,payload)))
                }
                "${FinanceOperations.SAVINGS_FLOOR_SET.value}.v1", "${FinanceOperations.SAVINGS_FLOOR_CLEAR.value}.v1",
                "${FinanceOperations.RESERVATION_CREATE.value}.v1", "${FinanceOperations.RESERVATION_RELEASE.value}.v1",
                "${FinanceOperations.RESERVATION_APPLY.value}.v1" -> {
                    val op=FinanceOperations.PROTECTION_MUTATIONS.single{it.value==format.substringBeforeLast('.')}
                    Command.Protection(checkNotNull(FinanceProtectionPayload.decode(op,payload)))
                }
                "${FinanceOperations.DEBT_PAYMENT_RECORD.value}.v1" -> Command.Payment(BetaFinanceCommitmentPaymentCommand(
                    FinanceOperations.DEBT_PAYMENT_RECORD,checkNotNull(FinanceCommitmentPaymentPayload.decode(FinanceOperations.DEBT_PAYMENT_RECORD,payload))))
                "${FinanceOperations.PLAN_ITEM_EXECUTE.value}.v1", "${FinanceOperations.PLAN_ITEM_EXECUTE.value}.v2" -> Command.Payment(BetaFinanceCommitmentPaymentCommand(
                    FinanceOperations.PLAN_ITEM_EXECUTE,checkNotNull(FinanceCommitmentPaymentPayload.decode(FinanceOperations.PLAN_ITEM_EXECUTE,payload))))
                else -> error("Unknown pending action")
            }
            val context = ConversationPlanReviewContext(ALPHA_FINANCE_WORKSPACE, d.readUTF(), d.readUTF(),
                d.readLong(), PlanFingerprint(d.readUTF()))
            val result = Pending(root, id, revision, cmd, context, ConversationPlanReviewState.valueOf(d.readUTF()))
            check(d.read() == -1 && encode(result).contentEquals(bytes))
            result
        }
    }
    private fun readPending(): Pending? {
        val file = pendingFile.baseFile
        if (!file.exists() && !File(file.path+".bak").exists() && !File(file.path+".new").exists()) return null
        return pendingFile.openRead().use { decode(it.readNBytes(16385)) }
    }
    private fun savePending(p: Pending) {
        val f = pendingFile.startWrite()
        try { f.write(encode(p)); pendingFile.finishWrite(f) }
        catch (t: Throwable) { pendingFile.failWrite(f); throw t }
    }
    private fun clearPending() { pendingFile.delete(); check(readPending() == null) }

    private fun act(platform: BetaGenesisAlphaFinancePlatform, token: Long, cmd: Command, request: String,
        ledgerRevision: Long, workspaceRevision: Long, gesture: BetaFinanceGesture,
        review: ConversationPlanReviewContext?): BetaFinanceResult {
        val owner = BetaGenesisAlphaFinanceLedger.open(platform, gate)
        val lane = BetaFinanceInputLane.ALPHA_MANUAL
        return withAuthority(token, owner::close, owner::foregroundLost, owner::foregroundEntered) {
            alive(token)
            when(cmd) {
                is Command.Account -> BetaFinanceAction(BetaFinanceAccountIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Entry -> BetaFinanceEntryAction(BetaFinanceEntryIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,
                    FinanceCurrencyCode.of("ARS"),lane),gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Transfer -> BetaFinanceTransferAction(BetaFinanceTransferIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Fx -> BetaFinanceFxAction(BetaFinanceFxIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Budget -> BetaFinanceBudgetAction(BetaFinanceBudgetIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Commitment -> BetaFinanceCommitmentAction(BetaFinanceCommitmentIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Protection -> BetaFinanceProtectionAction(BetaFinanceProtectionIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Credit -> BetaFinanceCreditAction(BetaFinanceCreditIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
                is Command.Payment -> BetaFinanceCommitmentPaymentAction(BetaFinanceCommitmentPaymentIntent(request,ALPHA_FINANCE_WORKSPACE,cmd.value,ledgerRevision,lane),
                    gesture,workspaceRevision,review).let { owner.confirm(it); alive(token); owner.execute(it) }
            }
        }
    }
    private fun work(block: (Long) -> AlphaFinanceUiState) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed || state.busy || !visible() || !foreground()) {
            diagnostic("GESTURE_DENIED closed=$closed busy=${state.busy} visible=${visible()} foreground=${foreground()}")
            return
        }
        val token = epoch.get()
        state = state.copy(busy=true); listener(state)
        executor.execute {
            val answer = try { alive(token); block(token) }
            catch (failure: Exception) {
                diagnostic("WORK_FAILED", failure)
                AlphaFinanceUiState(status="Operación no disponible o pendiente. Consultá o recuperá el original; no se repite automáticamente.")
            }
            activity.runOnUiThread {
                if (!closed && epoch.get() == token && visible() && foreground()) {
                    state = answer.copy(busy=false); listener(state)
                    diagnostic("RESULT_RENDERED")
                } else diagnostic("RESULT_REVOKED")
            }
        }
    }
    private fun state(cut: Cut,p: Pending?,status: String) = AlphaFinanceUiState(cut.snapshot,
        p?.let { preview(it,cut.snapshot) },status, product=product?.takeIf { it.dashboard.stamp.revision == cut.snapshot.revision },fxEnabled=FaroV5PrivateAlphaFinanceRoot.supportsFx(app))

    fun consult() = work { token ->
        plannedMonth=null; budgetKey=null; product=null
        val (platform, cut) = activate(token)
        val p = readPending()
        check(p == null || p.root == platform.identitySha256)
        state(cut,p, if(p == null) "Saldos locales actualizados." else "Hay un Review pendiente. Recuperá el original.")
    }
    fun consultPlan(month: YearMonth, category: String? = null) = work { token ->
        val distance = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.now(), month)
        require(distance in 0L..12L)
        val (platform,cut) = activate(token)
        val pending = readPending()
        check(pending == null || pending.root == platform.identitySha256)
        plannedMonth=month; product=null
        budgetKey=category?.let{require(it.isNotBlank() && it.length<=160)
            FinanceBudgetKey(month,FinanceEntryCategory.of(it),FinanceCurrencyCode.of("ARS"))}
        product=readProduct(platform,token,month,cut.snapshot.revision)
        state(cut,pending,if(pending == null) "Calendario local actualizado." else "Hay un Review pendiente. Recuperá el original.")
    }
    fun prepare(draft: AlphaFinanceDraft) = work { token -> prepareCanonical(draft,token,null,null) }
    private fun prepareCanonical(draft: AlphaFinanceDraft, token: Long, expectedRevision: Long?, originatingTurn: String?): AlphaFinanceUiState {
        check(readPending() == null) { "Resolver el Review pendiente primero" }
        val platform = platform()
        val cut = selectReserved(platform,token,read(platform,token))
        check(expectedRevision==null || cut.snapshot.revision==expectedRevision) { "Finance revision changed" }
        val cmd = command(draft,cut); val request = originatingTurn ?: UUID.randomUUID().toString()
        val result = act(platform,token,cmd,request,cut.snapshot.revision,cut.workspace.revision,
            BetaFinanceGesture.OPEN_REVIEW,null)
        if(result !is BetaFinanceResult.Observed) return state(cut,null,"No se pudo crear el Review. No se guardó.")
        check(result.display.state == ConversationPlanReviewState.PENDING)
        val p = Pending(platform.identitySha256,request,cut.snapshot.revision,cmd,result.display.context,result.display.state)
        savePending(p)
        return state(cut,p,"Revisá y confirmá el registro.")
    }
    fun confirm() = work { token -> confirmCanonical(token) }
    private fun confirmCanonical(token: Long): AlphaFinanceUiState {
        val platform = platform(); var cut = selectReserved(platform,token,read(platform,token)); var p = checkNotNull(readPending())
        check(p.root == platform.identitySha256)
        if(p.state == ConversationPlanReviewState.PENDING) {
            val approved = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
                BetaFinanceGesture.APPROVE,p.context)
            if(approved !is BetaFinanceResult.Observed || approved.display.state != ConversationPlanReviewState.APPROVED)
                return state(cut,p,"Review no aprobado. Recuperá el original.")
            p = p.copy(context=approved.display.context,state=approved.display.state)
            savePending(p); cut = read(platform,token)
        }
        check(p.state == ConversationPlanReviewState.APPROVED)
        // Original exact pending envelope is durable BEFORE Apply; never manufacture a replacement request.
        val result = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.APPLY,p.context)
        return if(result is BetaFinanceResult.Observed && result.display.state == ConversationPlanReviewState.COMMITTED && result.display.receipt != null) {
            cut = read(platform,token); clearPending()
            (p.command as? Command.Budget)?.value?.key?.let{plannedMonth=it.period;budgetKey=it}
            refreshProduct(platform,token,cut)
            state(cut,null,"Registro guardado · recibo " + checkNotNull(result.display.receipt).receiptId.value.takeLast(12))
        } else {
            p = p.copy(state = ConversationPlanReviewState.RECOVERING_UNKNOWN)
            savePending(p)
            val latest = read(platform,token)
            state(latest,p,"Resultado pendiente. Recuperá el original antes de otro registro.")
        }
    }
    fun recover() = work { token -> recoverCanonical(token) }
    private fun recoverCanonical(token: Long): AlphaFinanceUiState {
        val platform = platform(); var cut = selectReserved(platform,token,read(platform,token)); var p = checkNotNull(readPending())
        check(p.root == platform.identitySha256)
        val observed = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.RECOVER,p.context)
        if(observed is BetaFinanceResult.Observed && observed.display.state==ConversationPlanReviewState.COMMITTED && observed.display.receipt!=null) {
            cut=read(platform,token); clearPending()
            (p.command as? Command.Budget)?.value?.key?.let{plannedMonth=it.period;budgetKey=it}
            refreshProduct(platform,token,cut)
            return state(cut,null,"Recibo recuperado. Sin duplicar.")
        }
        return state(cut,p,"No se verificó un recibo. No se repetirá el Apply.")
    }
    fun discard() = work { token -> discardCanonical(token) }
    private fun discardCanonical(token: Long): AlphaFinanceUiState {
        val platform=platform(); val cut=selectReserved(platform,token,read(platform,token)); val p=checkNotNull(readPending())
        check(p.root == platform.identitySha256 && p.state in setOf(ConversationPlanReviewState.PENDING,ConversationPlanReviewState.APPROVED))
        val result=act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.DISCARD,p.context)
        return if(result is BetaFinanceResult.Observed && result.display.state == ConversationPlanReviewState.DISCARDED) {
            clearPending(); state(read(platform,token),null,"Review descartado.")
        } else state(cut,p,"No se verificó el descarte. Recuperá el original.")
    }
    internal fun inspectForChat(month: YearMonth, category: String? = null): AlphaFinanceUiState {
        val token=epoch.get(); check(!closed); alive(token)
        val distance=java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.now(),month)
        require(distance in 0L..12L)
        val (platform,cut)=if(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(app)) {
            val p=platform(); p to read(p,token)
        } else activate(token)
        val pending=readPending()
        check(pending==null || pending.root==platform.identitySha256)
        plannedMonth=month
        budgetKey=category?.let { FinanceBudgetKey(month,FinanceEntryCategory.of(it),FinanceCurrencyCode.of("ARS")) }
        product=readProduct(platform,token,month,cut.snapshot.revision)
        return state(cut,pending,if(pending==null) "Lectura local." else "Hay un Review pendiente.")
    }
    internal fun prepareForChat(draft:AlphaFinanceDraft,expectedRevision:Long,turn:String):AlphaFinanceUiState {
        check(!closed && turn.startsWith("alpha-turn-"))
        return prepareCanonical(draft,epoch.get(),expectedRevision,turn)
    }
    internal fun publishChatState(result:AlphaFinanceUiState) {
        check(Looper.myLooper()==Looper.getMainLooper())
        if(closed) return
        state=result
        if(visible()) listener(state)
    }
    internal fun confirmForChat(turn:String):AlphaFinanceUiState { check(readPending()?.requestId==turn); return confirmCanonical(epoch.get()) }
    internal fun recoverForChat(turn:String):AlphaFinanceUiState { check(readPending()?.requestId==turn); return recoverCanonical(epoch.get()) }
    internal fun discardForChat(turn:String):AlphaFinanceUiState { check(readPending()?.requestId==turn); return discardCanonical(epoch.get()) }

}
