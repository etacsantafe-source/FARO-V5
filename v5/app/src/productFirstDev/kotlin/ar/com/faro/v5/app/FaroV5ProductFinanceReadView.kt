package ar.com.faro.v5.app

import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.ProductFinanceAccount
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.ProductFinanceWindow
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.math.BigDecimal
import java.security.MessageDigest
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only the admitted current real point can be shown as the selected account balance. */
internal fun selectedFinanceAccountMinor(point: W.Point): Long? =
    point.valueMinor.takeIf { point.certainty == W.Certainty.REAL && point.coverage == W.Coverage.COMPLETE }

/** Inventory opens only an existing exact account selection; a new gesture still gates its read. */
internal fun inventoryAccountSelection(id: String, currency: String, minor: Long?): ProductFinanceAccount? =
    if (minor == null) null else ProductFinanceAccount.entries.singleOrNull { it.id == id && it.currency == currency }

/** Navigation to existing reads; Review remains separately authorized. */
internal class FaroV5ProductFinanceReadView(
    activity: FaroV5ProductFirstDevActivity,
    reviewSession: FaroV5V2CoreDevAuthority.Session,
    reviewCommitMonitor: Any,
    private val visibleDestination: () -> Boolean,  // Main only
    private val verifyForegroundOnGesture: () -> Boolean, // Main only
    private val hostLive: () -> Boolean, // Published by the Activity for workers
) : ScrollView(activity) {
    private val app = activity.applicationContext
    // Presentation-only colors: the owner, Finance9, review and lifecycle stay unchanged.
    private val style = FinanceProductStyle(context)
    private val pageInk = style.ink
    private val mutedInk = style.muted
    private val pageBackground = style.page
    private val contents = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val d25 = FaroV5ProductFinanceD25Presentation(context)
    private val selectedAccountPanel = d25.selectedAccountPanel()
    private val balanceCards = d25.balances()
    private val inventoryPanel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; tag = "m4b-inventory" }
    private val inventoryCurrent = AtomicReference<InventoryAttempt?>(null)
    private var inventoryJob: Job? = null
    private var inventoryFreshness: Job? = null
    private var inventoryExpiry: Job? = null
    private data class InventoryAttempt(val epoch: String, val asOf: Long, val started: Long, val zone: ZoneId)
    private fun reviewForeground(): Boolean {
        clearInventory()
        return verifyForegroundOnGesture()
    }
    private val statusLine = label(IDLE).apply { tag = "p003a-status"; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val current = AtomicReference<Attempt?>(null)
    private var scope: CoroutineScope? = null
    private var pending: Job? = null
    private var freshness: Job? = null
    private var obligationJob: Job? = null
    private var obligationResult: Sql16DevSyntheticEnrollment.ProductObligationObservation? = null
    private val budget = FaroV5ProductBudgetReviewControls(activity, reviewSession, reviewCommitMonitor,
        visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)

    private val account = if (FaroV5ProductFinanceSyntheticRead.accountIsOffered(app))
        FaroV5ProductAccountReviewControls(activity, reviewSession, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
        else null

    private val expense = if (FaroV5ProductFinanceSyntheticRead.expenseIsOffered(app))
        FaroV5ProductExpenseReviewControls(activity, reviewSession, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
        else null

    private val income = if (FaroV5ProductFinanceSyntheticRead.incomeIsOffered(app))
        FaroV5ProductIncomeReviewControls(activity, reviewSession, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
        else null

    private val transfer = if (FaroV5ProductFinanceSyntheticRead.transferIsOffered(app))
        FaroV5ProductTransferReviewControls(activity, reviewSession, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
        else null

    private data class Attempt(
        val account: ProductFinanceAccount, val window: ProductFinanceWindow,
        val epoch: String, val asOf: Long, val started: Long, val zone: ZoneId,
    )

    init {
        tag = "p003a-finance"
        addView(contents)
        setBackgroundColor(pageBackground)
        isFillViewport = true
        contents.setBackgroundColor(pageBackground)
        val margin = if (resources.configuration.screenWidthDp >= 400) 16 else 12
        contents.setPadding(dp(margin), dp(6), dp(margin), dp(12))
        rows.tag = "ux02-read-sections"
        val shortcuts = d25.shortcutBar()
        val movements = d25.section("Detalle de movimientos", "d25-movement-detail")
        val accounts = d25.section("Detalle de cuentas", "d25-account-detail")
        val plan = d25.section("Plan", "d25-plan")
        val analysis = d25.section("Análisis anual por cuenta", "d25-analysis")
        // Navigation alone does not authorize an owner operation.
        contents.addView(d25.header { jump(shortcuts) })
        contents.addView(balanceCards)
        contents.addView(d25.evolution { jump(accounts) })
        contents.addView(d25.attention())
        // Dashboard summaries contain no diagnostic panels or Review forms.
        contents.addView(d25.summarySection("Cuentas", "d25-accounts",
            "Distribución del dinero: No disponible.", "Ver cuentas") { jump(accounts) }.apply {
            removeViewAt(childCount - 1)
            addView(inventoryPanel)
            addView(d25.action("Consultar saldo y cuentas") { consultInventory() }.apply { tag = "m4b-query" })
        })
        d25.showInventory(balanceCards, inventoryPanel, null)
        contents.addView(d25.summarySection("Movimientos recientes", "d25-movements",
            "Historial de movimientos: No disponible.", "Ver todos") { jump(movements) })
        val analysisAction = d25.action("Ver análisis") { jump(if (analysisReady()) analysis else accounts) }
        val planAction = d25.action("Plan") { jump(plan) }
        val offeredMovement: View? = expense ?: income ?: transfer
        val loadAction = d25.action("Cargar movimiento") { offeredMovement?.let { jump(it) } }.apply {
            isEnabled = offeredMovement != null
            if (!isEnabled) contentDescription = "Cargar movimiento: no disponible"
        }
        if (resources.configuration.screenWidthDp >= 400 && resources.configuration.fontScale < 1.5f) {
            shortcuts.addView(d25.actions(analysisAction, planAction, loadAction))
        } else {
            shortcuts.addView(d25.actions(analysisAction, planAction))
            shortcuts.addView(loadAction)
        }
        contents.addView(shortcuts)

        ProductFinanceAccount.entries.forEach { account ->
            accounts.addView(d25.rowAction("Consultar cuenta demo ${account.currency}", "wallet") {
                consult(account, ProductFinanceWindow.CURRENT)
            })
        }
        statusLine.textSize = 12f
        statusLine.setPadding(dp(3), dp(3), dp(3), dp(3))
        accounts.addView(statusLine)
        accounts.addView(selectedAccountPanel)
        accounts.addView(d25.rowAction("Ver análisis anual por cuenta", "chart") {
            if (analysisReady()) jump(analysis) else jump(accounts)
        })
        accounts.addView(d25.rowAction("Volver a saldo y cuentas", "bank") { jump(inventoryPanel) })
        account?.let { accounts.addView(it) }
        contents.addView(accounts)

        movements.addView(d25.note("Historial de movimientos: No disponible."))
        expense?.let { movements.addView(it) }
        income?.let { movements.addView(it) }
        transfer?.let { movements.addView(it) }
        contents.addView(movements)

        plan.addView(d25.note("Calendario global y dinero comprometido: No disponible."))
        budget.let { plan.addView(it) }
        plan.addView(d25.action("Ver ventanas y obligaciones por cuenta") {
            if (analysisReady()) jump(rows.findViewWithTag<View>("p0a-obligation-query") ?: analysis)
            else jump(accounts)
        })
        contents.addView(plan)

        analysis.addView(d25.note("Serie mensual por cuenta. Elegí una cuenta en Cuentas."))
        analysis.addView(rows)
        contents.addView(analysis)

    }

    private fun analysisReady(): Boolean {
        val attempt = current.get() ?: return false
        return visibleNow() && live(attempt) && rows.childCount > 0
    }

    // Clearing inventory changes the destination's Y coordinate; resolve
    // against the next laid-out frame rather than the stale dashboard.
    private var navigationSerial = 0L
    private fun jump(target: View) {
        val serial = ++navigationSerial
        fun move() {
            if (serial != navigationSerial || !visibleNow() || !target.isAttachedToWindow) return
            val rect = android.graphics.Rect(0, 0, target.width, target.height)
            contents.offsetDescendantRectToMyCoords(target, rect)
            scrollTo(0, rect.top)
        }
        val observer = contents.viewTreeObserver
        if (contents.isLayoutRequested && observer.isAlive) {
            observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (observer.isAlive) observer.removeOnPreDrawListener(this)
                    else if (contents.viewTreeObserver.isAlive) contents.viewTreeObserver.removeOnPreDrawListener(this)
                    move()
                    return true
                }
            })
        } else move()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    override fun onDetachedFromWindow() {
        revoke()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    fun revoke() {
        check(Looper.myLooper() == Looper.getMainLooper())
        current.set(null)
        clearInventory()
        budget.revoke()
        account?.revoke()
        expense?.revoke()
        income?.revoke()
        transfer?.revoke()
        pending?.cancel()
        freshness?.cancel()
        obligationJob?.cancel()
        obligationJob = null
        obligationResult = null
        pending = null
        freshness = null
        rows.removeAllViews()
        d25.showSelectedAccount(selectedAccountPanel)
        statusLine.text = IDLE
    }

    private fun clearInventory() {
        inventoryCurrent.set(null)
        inventoryJob?.cancel()
        inventoryFreshness?.cancel()
        inventoryExpiry?.cancel()
        inventoryJob = null
        inventoryFreshness = null
        inventoryExpiry = null
        d25.showInventory(balanceCards, inventoryPanel, null)
    }

    private fun inventoryLive(attempt: InventoryAttempt): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - attempt.started
        return inventoryCurrent.get() === attempt && hostLive() && elapsed in 0L until 30_000L &&
            abs((System.currentTimeMillis() - attempt.asOf) - elapsed) < 2_000L
    }

    private fun consultInventory() {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        revoke()
        val active = scope ?: return
        if (!visibleNow() || !verifyForegroundOnGesture() || !hostLive()) return
        val attempt = InventoryAttempt(UUID.randomUUID().toString(), System.currentTimeMillis(),
            SystemClock.elapsedRealtime(), ZoneId.systemDefault())
        inventoryCurrent.set(attempt)
        // A separate deadline clears the display even if a freshness I/O check stalls.
        inventoryExpiry = active.launch {
            delay((30_000L - (SystemClock.elapsedRealtime() - attempt.started)).coerceAtLeast(0L))
            if (inventoryCurrent.get() === attempt) clearInventory()
        }
        d25.showInventory(balanceCards, inventoryPanel, null, status = "Consultando…")
        inventoryJob = active.launch {
            val answer = withContext(Dispatchers.IO) {
                val principal = MessageDigest.getInstance("SHA-256")
                    .digest("${app.packageName}:${app.applicationInfo.uid}:${attempt.epoch}".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                FaroV5ProductFinanceSyntheticRead.readInventory(app, principal, attempt.epoch, attempt.zone,
                    attempt.asOf) { inventoryLive(attempt) }
            }
            if (inventoryCurrent.get() !== attempt) return@launch
            if (!visibleNow() || !inventoryLive(attempt)) { clearInventory(); return@launch }
            if (answer == null || answer.asOfMillis != attempt.asOf ||
                answer.generation != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION ||
                answer.sequence != Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_SEQUENCE) {
                clearInventory()
                d25.showInventory(balanceCards, inventoryPanel, null, status = "Consulta no disponible.")
                return@launch
            }
            val groups = answer.currencies.map { currency ->
                FaroV5ProductFinanceD25Presentation.InventoryCurrency(currency.code,
                    currency.totalMinor?.let { formatMinor(currency.code, it) },
                    currency.rows.map { row ->
                        val selection = inventoryAccountSelection(row.id, currency.code, row.minor)
                        val open: (() -> Unit)? = selection?.let { exact ->
                            {
                                if (visibleNow() && inventoryLive(attempt)) {
                                    consult(exact, ProductFinanceWindow.CURRENT)
                                    jump(selectedAccountPanel)
                                }
                            }
                        }
                        FaroV5ProductFinanceD25Presentation.InventoryRow(row.name,
                            row.minor?.let { formatMinor(currency.code, it) }, row.minor, open)
                    }, currency.canDistribute)
            }
            val cutoff = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-AR"))
                .withZone(attempt.zone).format(Instant.ofEpochMilli(attempt.asOf))
            d25.showInventory(balanceCards, inventoryPanel, groups, status = "Corte DEV · $cutoff",
                canInteract = { visibleNow() && inventoryLive(attempt) })
            inventoryFreshness = active.launch {
                while (inventoryCurrent.get() === attempt) {
                    delay(1_000)
                    val verified = inventoryLive(attempt) && visibleNow() &&
                        withContext(Dispatchers.IO) {
                            FaroV5ProductFinanceSyntheticRead.isStillVerified(app) { inventoryLive(attempt) }
                        }
                    if (inventoryCurrent.get() !== attempt) break
                    if (!verified || !inventoryLive(attempt) || !visibleNow()) { clearInventory(); break }
                }
            }
        }
    }

    private fun visibleNow(): Boolean = isAttachedToWindow && isShown && visibleDestination()

    private fun live(attempt: Attempt): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - attempt.started
        return current.get() === attempt && hostLive() && elapsed in 0L until 30_000L &&
            abs((System.currentTimeMillis() - attempt.asOf) - elapsed) < 2_000L
    }

    private fun consult(account: ProductFinanceAccount, window: ProductFinanceWindow) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        revoke()
        val active = scope ?: return
        if (!visibleNow() || !verifyForegroundOnGesture() || !hostLive()) return
        val attempt = Attempt(account, window, UUID.randomUUID().toString(), System.currentTimeMillis(),
            SystemClock.elapsedRealtime(), ZoneId.systemDefault())
        current.set(attempt)
        statusLine.text = "Consultando cuenta demo ${account.currency}…"
        d25.showSelectedAccount(selectedAccountPanel, detail = "Consultando…")
        pending = active.launch {
            val model = withContext(Dispatchers.IO) {
                val principal = MessageDigest.getInstance("SHA-256")
                    .digest("${app.packageName}:${app.applicationInfo.uid}:${attempt.epoch}".toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                FaroV5ProductFinanceSyntheticRead.read(app, account, attempt.window, principal, attempt.epoch,
                    attempt.zone, attempt.asOf) { live(attempt) }
            }
            if (current.get() !== attempt) return@launch
            if (!visibleNow() || !live(attempt)) {
                revoke()
                return@launch
            }
            val month = YearMonth.from(Instant.ofEpochMilli(attempt.asOf).atZone(attempt.zone))
            if (model == null || model.stamp?.asOfMillis != attempt.asOf || model.selection != account.selection() ||
                model.chart.map { it.period } != (-6L..5L).map(month::plusMonths) ||
                model.details.map { it.point.period } != (0L..5L).map { month.plusMonths(window.offset + it) }
            ) {
                statusLine.text = "Proyección no disponible. No se muestran importes."
                d25.showSelectedAccount(selectedAccountPanel, detail = "Consulta no disponible.")
                return@launch
            }
            render(attempt, model)
            freshness = active.launch {
                while (current.get() === attempt) {
                    delay(1_000)
                    val shown = obligationResult
                    val obligationBusy = obligationJob?.isActive == true
                    val verified = live(attempt) && visibleNow() &&
                        withContext(Dispatchers.IO) {
                            FaroV5ProductFinanceSyntheticRead.isStillVerified(app) { live(attempt) } &&
                                (shown == null || obligationBusy || verifiedObligation(attempt, shown))
                        }
                    if (current.get() !== attempt) break
                    if (!verified || !live(attempt) || !visibleNow()) {
                        revoke()
                        break
                    }
                }
            }
        }
    }

    private fun render(attempt: Attempt, answer: W.Result) {
        val currency = attempt.account.currency
        val locale = Locale.forLanguageTag("es-AR")
        val cutoff = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", locale).withZone(attempt.zone)
        statusLine.text = "Cuenta demo $currency · corte ${cutoff.format(Instant.ofEpochMilli(attempt.asOf))}"
        // Same admitted W08 result and lifetime as the annual rows. Never use
        // presentClose (estimated), a currency aggregate, or a second read.
        val currentPoint = answer.chart[6]
        val minor = selectedFinanceAccountMinor(currentPoint)
        if (minor != null) {
            d25.showSelectedAccount(selectedAccountPanel, "Cuenta demo $currency",
                formatMinor(currency, minor),
                "Saldo al corte · Observado · cobertura completa\nW08 DEV · ${cutoff.format(Instant.ofEpochMilli(attempt.asOf))}")
        } else {
            val reason = when (currentPoint.coverage) {
                W.Coverage.PARTIAL -> "Cobertura parcial."
                W.Coverage.NOT_AUTHORIZED -> "Lectura no autorizada."
                else -> "Saldo observado no disponible."
            }
            d25.showSelectedAccount(selectedAccountPanel, detail = reason)
        }
        // Approved U03/U04 hierarchy: chart first, account summary, then month details.
        rows.addView(label("Gráfico anual de saldos", heading = true))
        rows.addView(label("Eje cero. En rojo sólo los saldos bajo cero. Línea discontinua: estimado."))
        val chart = FinanceChart(context, answer.chart).apply { tag = "p003a-chart" }
        var expanded = false
        val enlarge = button("Ampliar gráfico anual") {}
        enlarge.setOnClickListener {
            if (!visibleNow() || !live(attempt)) {
                revoke()
                return@setOnClickListener
            }
            expanded = !expanded
            chart.layoutParams = chart.layoutParams.apply { height = dp(if (expanded) 290 else 172) }
            enlarge.text = if (expanded) "Reducir gráfico anual" else "Ampliar gráfico anual"
        }
        rows.addView(enlarge)
        rows.addView(chart, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(172)))
        rows.addView(label("Resumen de cuenta", heading = true))
        rows.addView(label("Saldo al corte: ${amount(currency, answer.chart[6])}").apply { tag = "p003a-current" })
        rows.addView(label("Cierre estimado del mes: ${amount(currency, answer.presentClose)}"))
        val month = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
        val points = answer.details.map { it.point }
        rows.addView(label("Detalle mensual", heading = true))
        rows.addView(label("Meses M+${attempt.window.offset} a M+${attempt.window.offset + 5} · " +
            "${month.format(points.first().period)} a ${month.format(points.last().period)}", heading = true)
            .apply { tag = "p003b-window" })
        points.forEachIndexed { index, point ->
            rows.addView(label("${month.format(point.period)}: ${amount(currency, point)} · ${certainty(point)}",
                heading = index == 0).apply { tag = "p003b-detail" })
        }
        // Keep the exact extended windows, explicit gestures and operations below reading.
        rows.addView(label("Ventana de cierres estimados", heading = true))
        for (window in ProductFinanceWindow.entries) {
            val title = if (window.offset == 0) "Mes actual" else "Desde +${window.offset} meses"
            rows.addView(button(title) {
                if (current.get() === attempt && live(attempt) && visibleNow()) consult(attempt.account, window)
                else if (current.get() === attempt) revoke()
            }.apply { isEnabled = window != attempt.window })
        }

        if (FaroV5ProductFinanceSyntheticRead.obligationIsOffered(app)) {
            val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            rows.addView(button("Consultar obligaciones de este período") queryClick@{
                if (!obligationForeground(attempt)) return@queryClick
                val work = scope ?: return@queryClick
                obligationJob?.cancel()
                obligationResult = null
                panel.removeAllViews()
                obligationJob = work.launch {
                    val result = withContext(Dispatchers.IO) { readObligation(attempt, null, provision = true) }
                    if (!obligationStillVisible(attempt)) return@launch
                    obligationResult = result
                    when {
                        result == null -> panel.addView(label("Obligaciones no disponibles; no se muestran datos."))
                        result.item == null -> panel.addView(label("Sin obligaciones asignadas en esta copia y período."))
                        else -> {
                            val item = checkNotNull(result.item)
                            panel.addView(button("Abrir obligación ${item.id.value}") detailClick@{
                                if (!obligationForeground(attempt) || obligationResult !== result) return@detailClick
                                obligationJob?.cancel()
                                panel.removeAllViews()
                                obligationJob = work.launch {
                                    val confirmed = withContext(Dispatchers.IO) {
                                        readObligation(attempt, item.id.value, provision = false)
                                    }
                                    if (!obligationStillVisible(attempt)) return@launch
                                    if (confirmed != result) {
                                        obligationResult = null
                                        panel.addView(label("Detalle no disponible; no se muestran datos."))
                                    } else {
                                        val currency = attempt.account.currency
                                        val state = when (item.state) {
                                            ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.DUE ->
                                                if (item.dueDate.isBefore(Instant.ofEpochMilli(attempt.asOf)
                                                        .atZone(attempt.zone).toLocalDate())) "Vencida" else "Vence hoy"
                                            ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.PLANNED -> "Planificada"
                                            ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.PARTIAL -> "Parcial"
                                            ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.PAID_CONFIRMED -> "Pagada"
                                            ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.CANCELLED -> "Cancelada"
                                        }
                                        panel.addView(label("Obligación ${item.id.value} · ${result.period} · ${item.dueDate}\n" +
                                            "Cuenta ${attempt.account.id} · $currency · $state\n" +
                                            "Importe ${formatMinor(currency, item.expectedMinor)} · Pendiente ${formatMinor(currency, item.outstandingMinor)}",
                                            heading = true).apply { tag = "p0a-obligation-detail" })
                                    }
                                }
                            }.apply { tag = "p0a-obligation-row" })
                        }
                    }
                }
            }.apply { tag = "p0a-obligation-query" })
            rows.addView(panel)
        }
        rows.addView(label("Tabla anual de saldos · 12 meses", heading = true))
        answer.chart.forEach { point ->
            rows.addView(label("${month.format(point.period)}: ${amount(currency, point)} · ${certainty(point)}")
                .apply { tag = "p003a-month" })
        }
    }

    private fun obligationStillVisible(attempt: Attempt): Boolean =
        current.get() === attempt && live(attempt) && visibleNow()

    private fun obligationForeground(attempt: Attempt): Boolean =
        obligationStillVisible(attempt) && verifyForegroundOnGesture() && live(attempt)

    private fun readObligation(attempt: Attempt, id: String?, provision: Boolean) =
        FaroV5ProductFinanceSyntheticRead.readObligation(app, attempt.account, attempt.window,
            attempt.zone, attempt.asOf, id, provision) { live(attempt) }

    private fun verifiedObligation(attempt: Attempt, prior: Sql16DevSyntheticEnrollment.ProductObligationObservation): Boolean =
        readObligation(attempt, prior.item?.id?.value, provision = false) == prior

    private fun formatMinor(currency: String, amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "$currency ${formatter.format(BigDecimal.valueOf(amount, 2))}"
    }

    private fun amount(currency: String, point: W.Point) =
        point.valueMinor?.let { minor ->
            val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR")).apply {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
            "$currency ${formatter.format(BigDecimal.valueOf(minor, 2))}"
        } ?: "Importe no disponible"

    private fun certainty(point: W.Point): String = when (point.certainty) {
        W.Certainty.REAL -> "Observado"
        W.Certainty.COMMITTED -> "Comprometido"
        W.Certainty.ESTIMATED -> "Estimado"
        W.Certainty.SIMULATED -> "Simulado"
    } + if (point.coverage == W.Coverage.COMPLETE) "" else " · ${point.note}"

    private fun label(value: String, heading: Boolean = false) = TextView(context).apply {
        text = value
        setTextColor(if (heading) pageInk else mutedInk)
        textSize = if (heading) 18f else 14f
        if (heading) {
            isAccessibilityHeading = true
            setTypeface(typeface, Typeface.BOLD)
        }
        setPadding(dp(3), dp(if (heading) 9 else 5), dp(3), dp(if (heading) 6 else 5))
    }

    private fun button(value: String, action: () -> Unit) = Button(context).apply {
        text = value
        isAllCaps = false
        val primary = value.startsWith("Consultar cuenta demo")
        style.button(this, primaryAction = primary, symbol = if (primary) "wallet" else null)
        setOnClickListener { action() }
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()

    private companion object { const val IDLE = "Elegí una cuenta para consultar." }

    /** Decorative chart: the same owner points have a complete text alternative immediately below. */
    private class FinanceChart(context: android.content.Context, private val points: List<W.Point>) : View(context) {
        private val graph = W.chart(points)
        private val darkGraph = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        private val graphStyle = FinanceProductStyle(context)
        private val graphBackground = graphStyle.card
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        private val dash = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(graphBackground)
            val left = 29f * density
            val pad = 11f * density
            val w = (width - left - pad).coerceAtLeast(1f)
            val h = (height - 2 * pad).coerceAtLeast(1f)
            val range = (graph.upper - graph.lower).coerceAtLeast(1.0)
            fun x(value: Double) = left + w * value.toFloat()
            fun y(value: Double) = pad + h * ((graph.upper - value) / range).toFloat()
            paint.style = Paint.Style.FILL
            paint.color = graphStyle.muted
            paint.strokeWidth = density
            paint.textSize = 13f * density
            canvas.drawLine(left, y(0.0), x(1.0), y(0.0), paint)
            canvas.drawText("0", 5f * density, y(0.0) + 4f * density, paint)
            graph.segments.forEach {
                paint.color = ink(it.belowZero)
                paint.strokeWidth = 2.5f * density
                paint.pathEffect = if (it.estimated) dash else null
                canvas.drawLine(x(it.from.x), y(it.from.minor), x(it.to.x), y(it.to.minor), paint)
            }
            paint.pathEffect = null
            val steps = (points.size - 1).coerceAtLeast(1)
            points.forEachIndexed { index, point ->
                val value = point.valueMinor ?: return@forEachIndexed
                paint.color = ink(value < 0L)
                paint.style = if (point.certainty == W.Certainty.REAL) Paint.Style.FILL else Paint.Style.STROKE
                canvas.drawCircle(x(index.toDouble() / steps), y(value.toDouble()), 3f * density, paint)
            }
        }

        private fun ink(negative: Boolean) = when {
            negative && darkGraph -> Color.rgb(255, 107, 119)
            negative -> Color.rgb(164, 29, 31)
            else -> graphStyle.primary
        }
    }
}
