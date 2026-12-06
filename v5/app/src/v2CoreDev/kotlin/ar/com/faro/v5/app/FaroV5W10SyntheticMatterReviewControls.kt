package ar.com.faro.v5.app

import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.Sql16DevMatterCreateGrant
import ar.com.faro.v5.maintenance.Sql16DevMatterCreateHost
import ar.com.faro.v5.owner.matters.api.MatterDetail
import ar.com.faro.v5.owner.matters.api.MatterId
import ar.com.faro.v5.owner.matters.api.MatterReviewForm
import ar.com.faro.v5.owner.matters.api.MatterTitle
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Fixed synthetic Matter commands. Neither the reading fixture nor another route grants this scope. */
internal class FaroV5W10SyntheticMatterReviewControls(
    private val activity: FaroV5V2CoreDevActivity,
    private val matterRouteLive: () -> Boolean,
) : LinearLayout(activity) {
    private class Session(val enrollment: FaroV5W10ReviewSyntheticSetup.Enrolled, val epoch: Long, val receiptOnly: Boolean, val reconciliationOnly: Boolean = false)
    private val app = activity.applicationContext
    private val gate = SingleProcessMaterialWriteGate()
    @Volatile private var admitted: Session? = null
    private var uiScope: CoroutineScope? = null
    private var draft: ConversationPlanReviewSnapshot? = null
    private var serial = 0L
    private var busy = false
    private var receiptPending = false
    private var canReconcile = false
    private val label = TextView(activity)
    private val admissionButton: Button = button("Autorizar alta de asunto sintético") { allow(false) }
    private val readButton: Button = button("Autorizar consulta del recibo de Asuntos") { allow(true) }
    private val reviewButton: Button = button("Revisar asunto sintético", ::review)
    private val approveButton: Button = button("Aprobar asunto sintético", ::approve)
    private val applyButton: Button = button("Aplicar asunto sintético", ::confirm)
    private val receiptButton: Button = button("Consultar recibo de Asuntos", ::observe)
    private val reconcileButton: Button = button("Reconciliar recibo de Asuntos sin reaplicar", ::reconcile)
    private val revokeOnTopLoss: () -> Unit = ::redact

    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) redact()
    }
    private val redraw = ViewTreeObserver.OnPreDrawListener {
        if (!foreground() && (admitted != null || busy)) redact()
        true
    }

    init {
        orientation = VERTICAL
        addView(TextView(activity).apply { text = "Review de Asuntos · copia DEV separada"; isAccessibilityHeading = true })
        listOf(admissionButton, readButton, reviewButton, approveButton, applyButton, receiptButton, reconcileButton).forEach { addView(it) }
        addView(label)
        redact()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
        viewTreeObserver.addOnPreDrawListener(redraw)
    }

    override fun onDetachedFromWindow() {
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(redraw)
        redact()
        uiScope?.cancel()
        uiScope = null
        super.onDetachedFromWindow()
    }

    private fun foreground() = activity.hasSyntheticTopFocus() && isShown && isAttachedToWindow && matterRouteLive()
    private fun redact() {
        serial++
        admitted = null
        draft = null
        busy = false
        receiptPending = false
        canReconcile = false
        label.text = "Sin permiso para Review de Asuntos."
        render()
    }

    private fun render() {
        val session = admitted
        val write = session?.receiptOnly == false && !receiptPending
        admissionButton.isEnabled = !busy
        readButton.isEnabled = !busy
        reviewButton.display(write && draft == null)
        approveButton.display(write && draft?.state == ConversationPlanReviewState.PENDING)
        applyButton.display(write && draft?.state == ConversationPlanReviewState.APPROVED)
        receiptButton.display(session?.receiptOnly == true)
        reconcileButton.display(session?.receiptOnly == true && canReconcile)
    }

    private fun Button.display(show: Boolean) {
        visibility = if (show) View.VISIBLE else View.GONE
        isEnabled = show && !busy
    }

    private fun <T> work(job: () -> T, result: (T) -> Unit) {
        val scope = uiScope ?: return
        if (!foreground() || busy) return
        val number = serial
        busy = true
        render()
        scope.launch {
            try {
                val value = withContext(Dispatchers.IO) { job() }
                if (number == serial && foreground()) result(value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (number == serial && foreground()) {
                    receiptPending = true
                    draft = null
                    label.text = "Resultado no verificado. Consultá el recibo antes de continuar."
                }
            } finally {
                if (number == serial && foreground()) {
                    busy = false
                    render()
                }
            }
        }
    }

    private fun allow(receiptOnly: Boolean) {
        if (!foreground() || busy) return
        redact()
        work({ FaroV5W10ReviewSyntheticSetup.existing(app) }) { root ->
            if (root == null) label.text = "Primero verificá la segunda copia sintética en el inicio DEV."
            else {
                admitted = Session(root, generateSequence { random.nextLong().ushr(1) }.first { it > 0 }, receiptOnly)
                label.text = if (receiptOnly) "Consulta del recibo de Asuntos autorizada. No permite Apply."
                    else "Alta de un asunto sintético autorizada. Todavía no aplicada."
            }
        }
    }

    private fun <T> scoped(session: Session, action: (Sql16DevMatterCreateHost) -> T): T {
        fun live() = admitted === session && foreground()
        check(live())
        val e = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        val a = session.enrollment
        check(e.root == a.root && e.pin == a.pin && e.manifestDigest == a.manifestDigest &&
            e.expected.operation == a.expected.operation && e.expected.pointer == a.expected.pointer &&
            e.expected.seal == a.expected.seal && live())
        val principal = CanonicalHashBuilder.domain("w10.matter.android.exact.v1")
            .string("package", app.packageName).string("uid", app.applicationInfo.uid.toString())
            .string("root", e.root.toString()).sha256Hex()
        val grant = Sql16DevMatterCreateGrant(principal, session.epoch, { if (live()) session.epoch else 0L },
            ::live, CHAT, TARGET, FORM, receiptOnly = session.receiptOnly, reconciliationOnly = session.reconciliationOnly)
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, gate, ::live,
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use {
            it.withPinnedMatterCreateDevOnly(e.expected.seal, e.expected.operation, e.expected.pointer, e.pin, grant, action)
        }
    }

    private fun review() {
        val session = admitted?.takeUnless { it.receiptOnly } ?: return
        if (receiptPending || draft != null) return
        work({ scoped(session) { runBlocking { it.submit("objc:" + UUID.randomUUID(), System.currentTimeMillis()) } } }) {
            draft = it
            label.text = if (it == null) "No se abrió una revisión. Consultá si ya existe un recibo."
                else "Revisá el alta de un asunto sintético, sin vínculos ni importes."
        }
    }

    private fun approve() {
        val session = admitted?.takeUnless { it.receiptOnly } ?: return
        val context = draft?.takeIf { it.state == ConversationPlanReviewState.PENDING }?.context() ?: return
        work({ scoped(session) { runBlocking { it.approve(context) } } }) {
            draft = it
            label.text = if (it == null) "Revisión de Asuntos no vigente."
                else "Revisión de Asuntos aprobada. Todavía no se creó el asunto."
        }
    }

    private fun confirm() {
        val session = admitted?.takeUnless { it.receiptOnly } ?: return
        if (receiptPending) return
        val context = draft?.takeIf { it.state == ConversationPlanReviewState.APPROVED }?.context() ?: return
        work({ scoped(session) { it.apply(context) } }) {
            draft = null
            receiptPending = it !is ReviewedConversationApplyResult.Denied
            when (it) {
                is ReviewedConversationApplyResult.Committed -> showReceipt(it.receipt, session)
                is ReviewedConversationApplyResult.Denied -> label.text = "Alta de Asuntos rechazada."
                ReviewedConversationApplyResult.RecoveryRequired -> label.text = "Resultado incierto. Consultá el recibo, no reapliques."
            }
        }
    }

    private fun observe() {
        val session = admitted?.takeIf { it.receiptOnly } ?: return
        work({ scoped(session) { host ->
            runBlocking {
                val proof = host.observe()
                proof to (proof == null && host.hasUnacknowledgedReceipt())
            }
        } }) { (proof, pending) ->
            canReconcile = pending
            if (proof != null) showReceipt(proof.receipt, session)
            else label.text = if (pending) "COMMIT de Asuntos verificado. Falta reconciliar el recibo."
                else "Sin recibo de Asuntos verificado."
        }
    }

    private fun reconcile() {
        val previous = admitted?.takeIf { it.receiptOnly } ?: return
        if (!foreground() || busy || !canReconcile) return
        val recovery = Session(previous.enrollment, generateSequence { random.nextLong().ushr(1) }.first { it > 0 },
            receiptOnly = true, reconciliationOnly = true)
        admitted = recovery
        canReconcile = false
        work({ scoped(recovery) { runBlocking { it.reconcileReceipt() } } }) {
            when (it) {
                is ReviewedConversationApplyResult.Committed -> showReceipt(it.receipt, recovery)
                else -> label.text = "No se pudo reconciliar. Consultá el recibo; no vuelvas a aplicar."
            }
        }
    }

    private fun showReceipt(receipt: ExecutionReceipt, session: Session) {
        val pointer = session.enrollment.expected.pointer
        label.text = "Recibo de Asuntos verificado: " + receipt.transactionId.value +
            "\nPlanning · matter.create · " + pointer.generationId.value + " / " + pointer.sequence
    }

    private fun button(textValue: String, action: () -> Unit): Button = Button(activity).apply {
        text = textValue
        minimumHeight = (48 * resources.displayMetrics.density).toInt()
        setOnClickListener { action() }
    }

    private companion object {
        val random = SecureRandom()
        val CHAT = ConversationId("kitchen-dev-chat")
        val TARGET = MatterId.of("w10-matter-fixed-dev")
        val FORM = MatterReviewForm(MatterTitle.of("Asunto sintético W10"),
            MatterDetail.of("Sólo DEV, sin vínculos ni importes"))
    }
}
