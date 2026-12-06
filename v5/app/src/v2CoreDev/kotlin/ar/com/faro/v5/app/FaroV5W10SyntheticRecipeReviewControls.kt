package ar.com.faro.v5.app

import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuAdmission
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuIntent
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOperator
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOutcome
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuReview
import ar.com.faro.v5.owner.household.api.HouseholdNeedQuantity
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.owner.household.api.HouseholdRecipe
import ar.com.faro.v5.owner.household.api.HouseholdRecipeId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeIngredient
import ar.com.faro.v5.owner.household.api.HouseholdRecipeStockItemRef
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The enrollment is technical only. This screen admits one fixed Household action after an explicit gesture. */
internal class FaroV5W10SyntheticRecipeReviewControls(
    private val activity: FaroV5V2CoreDevActivity,
    private val ownerSurfaceLive: () -> Boolean,
    private val receiptOnlyPanel: Boolean = false,
) : LinearLayout(activity) {
    private class Granted(val root: FaroV5W10ReviewSyntheticSetup.Enrolled, val epoch: Long, val receiptOnly: Boolean) {
        lateinit var scope: Sql16DevRecipeMenuAdmission
    }
    private val app = activity.applicationContext
    private val gate = SingleProcessMaterialWriteGate()
    private var uiScope: CoroutineScope? = null
    @Volatile private var grant: Granted? = null
    private var draft: Sql16DevRecipeMenuReview? = null
    private var busy = false
    private var serial = 0L
    private var needsReceipt = false
    private var uncertainReceipt = false
    private val label = TextView(activity)
    private val writeButton: Button = button("Autorizar guardado de receta sintética") { admit(receiptOnly = false) }
    private val readButton: Button = button("Autorizar consulta del recibo sintético") { admit(receiptOnly = true) }
    private val reviewButton: Button = button("Revisar receta sintética", ::submit)
    private val approveButton: Button = button("Aprobar receta sintética", ::approveDraft)
    private val applyButton: Button = button("Aplicar receta sintética", ::applyDraft)
    private val receiptButton: Button = button("Consultar recibo de receta sintética", ::lookup)
    private val reconcileButton: Button = button("Reconciliar recibo sin reaplicar", ::recoverReceipt)
    // The navigation animation can still hold an Android View after its route lost ownership.
    private val redactOutgoing = ViewTreeObserver.OnPreDrawListener {
        if (!foreground() && (grant != null || busy)) revoke()
        true
    }
    private val revokeOnTopLoss: () -> Unit = ::revoke

    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) revoke()
    }

    init {
        orientation = VERTICAL
        addView(TextView(activity).apply {
            text = if (receiptOnlyPanel) "Recibo de Cocina · sólo consulta"
                else "Review de Cocina · copia DEV separada"
            isAccessibilityHeading = true
        })
        val offered = if (receiptOnlyPanel) listOf(readButton, receiptButton)
            else listOf(writeButton, readButton, reviewButton, approveButton, applyButton, receiptButton, reconcileButton)
        offered.forEach { addView(it) }
        addView(label)
        revoke()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
        viewTreeObserver.addOnPreDrawListener(redactOutgoing)
    }

    override fun onDetachedFromWindow() {
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(redactOutgoing)
        revoke()
        uiScope?.cancel()
        uiScope = null
        super.onDetachedFromWindow()
    }

    private fun foreground() = activity.hasSyntheticTopFocus() && isAttachedToWindow && isShown && ownerSurfaceLive()

    private fun revoke() {
        serial++
        grant = null
        draft = null
        busy = false
        needsReceipt = false
        uncertainReceipt = false
        label.text = "Sin permiso para Review de Cocina."
        render()
    }

    private fun render() {
        val current = grant
        writeButton.isEnabled = !busy
        readButton.isEnabled = !busy
        reviewButton.visible(current?.receiptOnly == false && draft == null && !needsReceipt)
        approveButton.visible(current?.receiptOnly == false && draft?.approved == false && !needsReceipt)
        applyButton.visible(current?.receiptOnly == false && draft?.approved == true && !needsReceipt)
        receiptButton.visible(current != null && (current.receiptOnly || needsReceipt))
        reconcileButton.visible(!receiptOnlyPanel && current?.receiptOnly == true && uncertainReceipt)
    }

    private fun Button.visible(show: Boolean) {
        visibility = if (show) View.VISIBLE else View.GONE
        isEnabled = show && !busy
    }

    private fun <T> task(work: () -> T, done: (T) -> Unit) {
        val scope = uiScope ?: return
        if (!foreground() || busy) return
        busy = true
        render()
        val attempt = serial
        scope.launch {
            try {
                val value = withContext(Dispatchers.IO) { work() }
                if (serial == attempt && foreground()) done(value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (serial == attempt && foreground()) {
                    label.text = "No se pudo verificar el resultado. No se volverá a aplicar."
                    draft = null
                    needsReceipt = true
                }
            } finally {
                if (serial == attempt && foreground()) {
                    busy = false
                    render()
                }
            }
        }
    }

    private fun admit(receiptOnly: Boolean) {
        if (receiptOnlyPanel && !receiptOnly || !foreground() || busy) return
        revoke()
        task({ FaroV5W10ReviewSyntheticSetup.existing(app) }) { enrollment ->
            if (enrollment == null) {
                label.text = "Primero verificá la copia sintética de Review en el inicio DEV."
            } else {
                val fresh = Granted(enrollment, generateSequence { random.nextLong().ushr(1) }.first { it > 0 }, receiptOnly)
                val principal = CanonicalHashBuilder.domain("w10.household.fixed-recipe.synthetic.v1")
                    .string("package", app.packageName).string("uid", app.applicationInfo.uid.toString())
                    .string("root", enrollment.root.toString())
                    .string("generation", enrollment.expected.pointer.generationId.value)
                    .string("operation", enrollment.expected.operation.value).sha256Hex()
                fresh.scope = Sql16DevRecipeMenuAdmission(
                    CHAT, principal, fresh.epoch, { grant === fresh && foreground() }, RECIPE_ID, receiptOnly,
                    allowReconciliation = receiptOnly && !receiptOnlyPanel,
                )
                grant = fresh
                label.text = if (receiptOnly) "Consulta del recibo autorizada. No permite Apply."
                    else "Guardado de una receta autorizado. Falta Review y confirmación."
            }
        }
    }

    private fun <T> operate(admitted: Granted, work: (Sql16DevRecipeMenuOperator) -> T): T {
        fun live() = grant === admitted && foreground()
        check(live())
        val e = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        val original = admitted.root
        check(e.root == original.root && e.expected.pointer == original.expected.pointer &&
            e.expected.operation == original.expected.operation && e.expected.seal == original.expected.seal &&
            e.manifestDigest == original.manifestDigest && e.pin == original.pin && live())
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            e.root, gate, ::live, FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app),
        ).use { owner ->
            work(owner.bindRecipeMenuOperatorDevOnly(e.expected.operation, e.expected.pointer, e.expected.seal, e.pin, admitted.scope))
        }
    }

    private fun submit() {
        val admitted = grant?.takeUnless { it.receiptOnly } ?: return
        if (draft != null || needsReceipt) return
        task({
            operate(admitted) { owner ->
                val history = owner.observeExactRecipeReceipt()
                val pending = if (history == Sql16DevRecipeMenuOutcome.Denied)
                    owner.review(Sql16DevRecipeMenuIntent.Save(RECIPE), "w10-recipe:" + UUID.randomUUID()) else null
                history to pending
            }
        }) { (history, pending) ->
            if (history != Sql16DevRecipeMenuOutcome.Denied) renderReceipt(history, admitted)
            else {
                draft = pending
                label.text = if (pending == null) "No se abrió la revisión."
                    else "Revisá: arroz sintético, 2 porciones. Sin consumir stock."
            }
        }
    }

    private fun approveDraft() {
        val admitted = grant?.takeUnless { it.receiptOnly } ?: return
        val observed = draft?.takeUnless { it.approved } ?: return
        task({ operate(admitted) { it.approve(observed) } }) {
            draft = it
            label.text = if (it == null) "La revisión ya no está vigente."
                else "Revisión aprobada. Todavía no se guardó la receta."
        }
    }

    private fun applyDraft() {
        val admitted = grant?.takeUnless { it.receiptOnly } ?: return
        val observed = draft?.takeIf { it.approved } ?: return
        if (needsReceipt) return
        task({ operate(admitted) { it.confirm(observed) } }) {
            draft = null
            renderReceipt(it, admitted)
        }
    }

    private fun lookup() {
        val admitted = grant ?: return
        task({ operate(admitted, Sql16DevRecipeMenuOperator::observeExactRecipeReceipt) }) { renderReceipt(it, admitted) }
    }

    private fun recoverReceipt() {
        val admitted = grant?.takeIf { it.receiptOnly } ?: return
        if (receiptOnlyPanel || !uncertainReceipt) return
        task({ operate(admitted, Sql16DevRecipeMenuOperator::reconcileExactRecipeReceipt) }) { renderReceipt(it, admitted) }
    }

    private fun renderReceipt(outcome: Sql16DevRecipeMenuOutcome, admitted: Granted) {
        uncertainReceipt = outcome == Sql16DevRecipeMenuOutcome.CheckRequired
        needsReceipt = outcome != Sql16DevRecipeMenuOutcome.Denied || needsReceipt
        val pointer = admitted.root.expected.pointer
        label.text = when (outcome) {
            is Sql16DevRecipeMenuOutcome.Committed ->
                "Recibo verificado: " + outcome.receipt + "\nHousehold · recipe.save · " +
                    pointer.generationId.value + " / " + pointer.sequence
            Sql16DevRecipeMenuOutcome.CheckRequired -> "Resultado incierto. Sólo se puede consultar el recibo."
            Sql16DevRecipeMenuOutcome.Denied -> "No hay recibo verificado para esta receta."
        }
    }

    private fun button(label: String, action: () -> Unit): Button {
        val control = Button(activity)
        control.text = label
        control.minimumHeight = (48 * resources.displayMetrics.density).toInt()
        control.setOnClickListener { action() }
        return control
    }

    private companion object {
        val random = SecureRandom()
        val CHAT = ConversationId("kitchen-dev-chat")
        val RECIPE_ID = HouseholdRecipeId("w10-recipe-fixed-dev")
        val RECIPE = HouseholdRecipe(RECIPE_ID, "Arroz sintético W10", 2, listOf(
            HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("arroz-dev"), HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT)),
        ), 0L)
    }
}
