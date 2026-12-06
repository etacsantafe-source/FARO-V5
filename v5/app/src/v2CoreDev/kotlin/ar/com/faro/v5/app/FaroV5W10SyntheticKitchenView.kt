package ar.com.faro.v5.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ar.com.faro.v5.generation.KitchenPlanningPreview
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Signed read-only forecast plus a separately scoped opt-in synthetic recipe experiment. */
internal class FaroV5W10SyntheticKitchenView(
    private val activity: FaroV5V2CoreDevActivity,
    private val sessionCurrent: () -> Boolean,
) : ScrollView(activity) {
    private val page = column()
    private val kitchen = column()
    private val controls = column()
    private val data = column()
    private val status = label(NOT_AUTHORIZED)
    private var controller: SyntheticRadarControls? = null
    private var serial = 0L
    private var scope: CoroutineScope? = null
    private var read: Job? = null
    private var freshness: Job? = null
    private val revokeOnTopLoss: () -> Unit = {
        showUnavailable()
        controller?.revoke()
    }

    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) {
            showUnavailable()
            controller?.revoke()
        }
    }

    init {
        page.setPadding(dp(16), dp(12), dp(16), dp(16))
        addView(page)
        page.addView(label("SmartCompra DEV · sólo datos sintéticos", true))
        page.addView(label("Compras, recepción y stock real no están habilitados en esta vista."))
        page.addView(button("Abrir Cocina de prueba", ::openKitchen))
        page.addView(kitchen)
        if (FaroV5W10ReviewSyntheticSetup.isOffered(activity)) {
            page.addView(FaroV5W10SyntheticRecipeReviewControls(activity, ::foreground))
        }
        kitchen.visibility = View.GONE
        kitchen.addView(label("Planificación de Cocina · 7 días", true))
        kitchen.addView(controls)
        kitchen.addView(button("Consultar plan de Cocina", ::consult))
        kitchen.addView(status)
        kitchen.addView(data)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
    }

    override fun onDetachedFromWindow() {
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        showUnavailable()
        controller?.close()
        controller = null
        controls.removeAllViews()
        kitchen.visibility = View.GONE
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun foreground() = activity.hasSyntheticTopFocus() && isShown && isAttachedToWindow && sessionCurrent() &&
        !activity.isFinishing && !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private fun openKitchen() {
        if (!foreground()) return
        kitchen.visibility = View.VISIBLE
        if (controller == null) {
            val native = SyntheticRadarControls(activity, ::foreground, onlyKitchen = true)
            controller = native
            controls.addView(native.create())
        }
    }

    private fun showUnavailable() {
        serial++
        read?.cancel()
        freshness?.cancel()
        data.removeAllViews()
        status.text = NOT_AUTHORIZED
    }

    private fun consult() {
        if (!foreground()) return
        showUnavailable()
        val query = controller?.beginKitchen() ?: return
        val attempt = serial
        status.text = "Consultando el plan sintético…"
        read = scope?.launch {
            val verified = withContext(Dispatchers.IO) { query.read() }
            if (attempt != serial || !foreground()) return@launch
            if (verified == null) {
                status.text = "Planificación no disponible; no se muestran estimaciones."
                return@launch
            }
            render(verified)
            freshness = scope?.launch {
                while (attempt == serial && foreground()) {
                    delay(200)
                    val live = withContext(Dispatchers.IO) { query.valid() }
                    if (attempt == serial && (!live || !foreground())) {
                        data.removeAllViews()
                        status.text = NOT_AUTHORIZED
                        break
                    }
                }
            }
        }
    }

    private fun render(value: KitchenPlanningPreview.Verified) {
        if (value.menus.isEmpty()) {
            status.text = "Sin menús en la copia sintética para los próximos 7 días."
            return
        }
        status.text = "Pronóstico sintético · revisión ${value.ledgerRevision}"
        data.addView(label("Menús planificados", true))
        for (menu in value.menus) {
            data.addView(label("${LocalDate.ofEpochDay(menu.day)} · ${menu.title} · ${menu.servings} porciones")
                .apply { tag = "faro-w10-kitchen-menu" })
        }
        data.addView(label("Ingredientes y faltantes estimados", true))
        for (row in value.ingredients) {
            fun quantity(n: Long) = BigDecimal.valueOf(n, 3).stripTrailingZeros().toPlainString()
            val unit = when (row.unit) {
                HouseholdNeedUnit.UNIT -> "unidades"
                HouseholdNeedUnit.GRAM -> "g"
                HouseholdNeedUnit.MILLILITER -> "ml"
                HouseholdNeedUnit.LITER -> "l"
                HouseholdNeedUnit.KILOGRAM -> "kg"
                HouseholdNeedUnit.PACKAGE -> "paquetes"
            }
            data.addView(label("${row.item} · requeridas: ${quantity(row.required)} $unit · " +
                "disponibles en la copia: ${quantity(row.available)} $unit · " +
                "faltan: ${quantity(row.missing)} $unit").apply { tag = "faro-w10-kitchen-ingredient" })
        }
    }

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun label(textValue: String, heading: Boolean = false) = TextView(activity).apply {
        text = textValue
        if (heading) isAccessibilityHeading = true
        setPadding(0, dp(6), 0, dp(6))
    }
    private fun button(textValue: String, action: () -> Unit) = Button(activity).apply {
        text = textValue
        minHeight = dp(48)
        setOnClickListener { action() }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private companion object {
        const val NOT_AUTHORIZED = "Sin autorización de lectura de Cocina para esta vista."
    }
}
