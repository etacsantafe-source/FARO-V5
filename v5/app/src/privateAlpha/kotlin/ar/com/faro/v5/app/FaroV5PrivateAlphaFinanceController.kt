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
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Explicit manual Finance input. Not a bank connector or an alternate ledger. */
internal sealed interface AlphaFinanceDraft {
    data class Account(val name: String, val nature: FinanceAccountNature, val openingMinor: Long) : AlphaFinanceDraft
    data class Entry(val account: FinanceAccountId, val kind: FinanceEntryKind, val amountMinor: Long,
        val date: LocalDate, val concept: String, val category: String) : AlphaFinanceDraft
    data class Transfer(val from: FinanceAccountId, val to: FinanceAccountId, val amountMinor: Long,
        val date: LocalDate, val concept: String) : AlphaFinanceDraft
}

internal data class AlphaFinancePreview(val text: String, val state: ConversationPlanReviewState)
internal data class AlphaFinanceUiState(val snapshot: FinanceSnapshot? = null, val preview: AlphaFinancePreview? = null,
    val status: String = "Activá o consultá Finanzas.", val busy: Boolean = false)

internal class FaroV5PrivateAlphaFinanceController(private val activity: Activity,
    private val foreground: () -> Boolean) : AutoCloseable {
    private val app = activity.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val epoch = AtomicLong()
    private val revoker = AtomicReference<(() -> Unit)?>(null)
    private val gate get() = FaroV5PrivateAlphaFinanceRoot.materialGate
    private val pendingFile = AtomicFile(File(app.noBackupFilesDir, "faro-alpha-finance-pending-v1.bin"))
    private var visible: () -> Boolean = { false }
    private var listener: (AlphaFinanceUiState) -> Unit = {}
    private var state = AlphaFinanceUiState()
    private var closed = false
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
        revoke(); closed = true; visible = { false }; listener = {}; executor.shutdown()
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
        check(cut.workspace.workspace.activeConversationId == ALPHA_FINANCE_WORKSPACE &&
            cut.workspace.workspace.conversations.map { it.id } == listOf(ALPHA_FINANCE_WORKSPACE))
        return platform to cut
    }

    private sealed interface Command {
        val payload: CanonicalPayload
        data class Account(val value: FinanceAccountCreate) : Command {
            override val payload get() = FinanceAccountCreatePayload.payload(value) }
        data class Entry(val value: FinanceEntryRecord) : Command {
            override val payload get() = FinanceEntryRecordPayload.payload(value) }
        data class Transfer(val value: FinanceTransferRecord) : Command {
            override val payload get() = FinanceTransferRecordPayload.payload(value) }
    }
    private data class Pending(val root: String, val requestId: String, val ledgerRevision: Long,
        val command: Command, val context: ConversationPlanReviewContext, val state: ConversationPlanReviewState)

    private fun command(draft: AlphaFinanceDraft, cut: Cut): Command {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        fun time(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            .also { require(it in 0..now) }
        fun known(account: FinanceAccountId) { require(cut.snapshot.accounts.any { it.accountId == account }) }
        return when (draft) {
            is AlphaFinanceDraft.Account -> Command.Account(FinanceAccountCreate(
                FinanceAccountId.of("alpha-account-" + id), FinanceAccountDisplayName.of(draft.name),
                FinanceCurrencyCode.of("ARS"), draft.nature, draft.openingMinor))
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
        }
    }
    private fun preview(p: Pending, snapshot: FinanceSnapshot): AlphaFinancePreview {
        fun name(id: FinanceAccountId) = snapshot.accounts.singleOrNull { it.accountId == id }?.displayName?.value ?: id.value
        fun money(minor: Long) = "ARS " + BigDecimal.valueOf(minor, 2).toPlainString()
        fun date(ms:Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val text = when(val cmd = p.command) {
            is Command.Account -> "Cuenta: ${cmd.value.displayName.value} · ${cmd.value.nature.name} · saldo inicial ${money(cmd.value.openingBalanceMinor)}"
            is Command.Entry -> "${if(cmd.value.kind == FinanceEntryKind.INCOME) "Ingreso" else "Gasto"} · ${name(cmd.value.accountId)} · ${money(cmd.value.amountMinor)} · ${cmd.value.concept.value} · ${cmd.value.category.value} · ${date(cmd.value.effectiveAtEpochMillis)}"
            is Command.Transfer -> "Transferencia: ${name(cmd.value.fromAccountId)} → ${name(cmd.value.toAccountId)} · ${money(cmd.value.amountMinor)} · ${cmd.value.concept.value} · ${date(cmd.value.effectiveAtEpochMillis)}"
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
                FinanceTransferRecordPayload.FORMAT_ID -> Command.Transfer(checkNotNull(FinanceTransferRecordPayload.decode(payload)))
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
        p?.let { preview(it,cut.snapshot) },status)

    fun consult() = work { token ->
        val (platform, cut) = activate(token)
        val p = readPending()
        check(p == null || p.root == platform.identitySha256)
        state(cut,p, if(p == null) "Saldos locales actualizados." else "Hay un Review pendiente. Recuperá el original.")
    }
    fun prepare(draft: AlphaFinanceDraft) = work { token ->
        check(readPending() == null) { "Resolver el Review pendiente primero" }
        val platform = platform()
        val cut = read(platform,token)
        val cmd = command(draft,cut); val request = UUID.randomUUID().toString()
        val result = act(platform,token,cmd,request,cut.snapshot.revision,cut.workspace.revision,
            BetaFinanceGesture.OPEN_REVIEW,null)
        if(result !is BetaFinanceResult.Observed) return@work state(cut,null,"No se pudo crear el Review. No se guardó.")
        check(result.display.state == ConversationPlanReviewState.PENDING)
        val p = Pending(platform.identitySha256,request,cut.snapshot.revision,cmd,result.display.context,result.display.state)
        savePending(p)
        state(cut,p,"Revisá y confirmá el registro.")
    }
    fun confirm() = work { token ->
        val platform = platform(); var cut = read(platform,token); var p = checkNotNull(readPending())
        check(p.root == platform.identitySha256)
        if(p.state == ConversationPlanReviewState.PENDING) {
            val approved = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
                BetaFinanceGesture.APPROVE,p.context)
            if(approved !is BetaFinanceResult.Observed || approved.display.state != ConversationPlanReviewState.APPROVED)
                return@work state(cut,p,"Review no aprobado. Recuperá el original.")
            p = p.copy(context=approved.display.context,state=approved.display.state)
            savePending(p); cut = read(platform,token)
        }
        check(p.state == ConversationPlanReviewState.APPROVED)
        // Original exact pending envelope is durable BEFORE Apply; never manufacture a replacement request.
        val result = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.APPLY,p.context)
        if(result is BetaFinanceResult.Observed && result.display.state == ConversationPlanReviewState.COMMITTED && result.display.receipt != null) {
            cut = read(platform,token); clearPending()
            state(cut,null,"Registro guardado · recibo " + checkNotNull(result.display.receipt).receiptId.value.takeLast(12))
        } else {
            p = p.copy(state = ConversationPlanReviewState.RECOVERING_UNKNOWN)
            savePending(p)
            val latest = read(platform,token)
            state(latest,p,"Resultado pendiente. Recuperá el original antes de otro registro.")
        }
    }
    fun recover() = work { token ->
        val platform = platform(); var cut = read(platform,token); var p = checkNotNull(readPending())
        check(p.root == platform.identitySha256)
        val observed = act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.RECOVER,p.context)
        if(observed is BetaFinanceResult.Observed && observed.display.state==ConversationPlanReviewState.COMMITTED && observed.display.receipt!=null) {
            cut=read(platform,token); clearPending(); return@work state(cut,null,"Recibo recuperado. Sin duplicar.")
        }
        state(cut,p,"No se verificó un recibo. No se repetirá el Apply.")
    }
    fun discard() = work { token ->
        val platform=platform(); val cut=read(platform,token); val p=checkNotNull(readPending())
        check(p.root == platform.identitySha256 && p.state in setOf(ConversationPlanReviewState.PENDING,ConversationPlanReviewState.APPROVED))
        val result=act(platform,token,p.command,p.requestId,p.ledgerRevision,cut.workspace.revision,
            BetaFinanceGesture.DISCARD,p.context)
        if(result is BetaFinanceResult.Observed && result.display.state == ConversationPlanReviewState.DISCARDED) {
            clearPending(); state(read(platform,token),null,"Review descartado.")
        } else state(cut,p,"No se verificó el descarte. Recuperá el original.")
    }
}
