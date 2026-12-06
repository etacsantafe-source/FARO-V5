package ar.com.faro.v5.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Original signed read view, plus an independently authorized section for one Objective in the separate synthetic root. */
internal class FaroV5W10SyntheticObjectiveView(
    private val activity: FaroV5V2CoreDevActivity,
    private val sessionCurrent: () -> Boolean,
) : ScrollView(activity) {
    private val page = column()
    private val controls = column()
    private val data = column()
    private val status = label(NOT_AUTHORIZED)
    private var controller: SyntheticRadarControls? = null
    private var serial = 0L
    private var scope: CoroutineScope? = null
    private var read: Job? = null
    private var freshness: Job? = null
    private val revokeOnTopLoss: () -> Unit = {
        redact()
        controller?.revoke()
    }

    private val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_DESTROY) {
            redact()
            controller?.revoke()
        }
    }

    init {
        page.setPadding(dp(16), dp(12), dp(16), dp(16))
        addView(page)
        page.addView(label("Objetivos DEV · datos exclusivamente sintéticos", true))
        page.addView(controls)
        page.addView(Button(activity).apply {
            text = "Consultar objetivo seleccionado"
            minHeight = dp(48)
            setOnClickListener { consult() }
        })
        page.addView(status)
        page.addView(data)
        if (FaroV5W10ReviewSyntheticSetup.isOffered(activity)) {
            page.addView(FaroV5W10SyntheticObjectiveReviewControls(activity, ::foreground))
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        activity.lifecycle.addObserver(observer)
        activity.onSyntheticFocusLoss(revokeOnTopLoss)
        val native = SyntheticRadarControls(activity, ::foreground, onlyGoal = true)
        controller = native
        controls.addView(native.create())
    }

    override fun onDetachedFromWindow() {
        activity.lifecycle.removeObserver(observer)
        activity.removeSyntheticFocusLossListener(revokeOnTopLoss)
        redact()
        controller?.close()
        controller = null
        controls.removeAllViews()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun foreground() = activity.hasSyntheticTopFocus() && isShown && isAttachedToWindow && sessionCurrent() &&
        !activity.isFinishing && !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    private fun redact() {
        serial++
        read?.cancel()
        freshness?.cancel()
        data.removeAllViews()
        status.text = NOT_AUTHORIZED
    }

    private fun consult() {
        if (!foreground()) return
        redact()
        val query = controller?.beginGoal() ?: return
        val attempt = serial
        status.text = "Consultando la copia sintética…"
        read = scope?.launch {
            val value = withContext(Dispatchers.IO) { query.read() }
            if (attempt != serial || !foreground()) return@launch
            if (value == null) {
                status.text = "No se pudo verificar el objetivo seleccionado."
                return@launch
            }
            val due = value.due?.let { LocalDate.ofEpochDay(it) }
            status.text = "Objetivo sintético verificado · revisión ${value.revision}"
            data.addView(label(value.title, true))
            data.addView(label(if (due == null) "Sin fecha registrada" else "Vencimiento: $due"))
            data.addView(label(when {
                !value.open -> "Sin plazo abierto"
                due == null -> "Plazo sin fecha definida"
                due < query.civilDay -> "Plazo vencido"
                due == query.civilDay -> "Vence hoy"
                else -> "Plazo pendiente"
            }))
            data.addView(label("El progreso no está disponible en esta vista de solo lectura."))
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

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private fun label(textValue: String, heading: Boolean = false) = TextView(activity).apply {
        text = textValue
        if (heading) isAccessibilityHeading = true
        setPadding(0, dp(6), 0, dp(6))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private companion object {
        const val NOT_AUTHORIZED = "Sin autorización de lectura de Objetivos para esta vista."
    }
}
