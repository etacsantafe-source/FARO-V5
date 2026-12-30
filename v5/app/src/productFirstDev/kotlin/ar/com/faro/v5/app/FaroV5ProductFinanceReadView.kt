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
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceEntryKind
import ar.com.faro.v5.store.reality.RealityProductFinanceDashboard
import ar.com.faro.v5.store.reality.RealityProductFinanceActivityCursor
import ar.com.faro.v5.store.reality.RealityProductFinanceActivityPage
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

/** W09: a negative observed or conditioned balance with complete coverage is preventive ATTENTION. */
internal fun d25BalanceIconState(value: W.DailyValue): D25IconState {
    val minor=value.minor
    return when {
        value.coverage!=W.Coverage.COMPLETE || minor==null ||
            value.certainty !in listOf(W.Certainty.REAL,W.Certainty.ESTIMATED) -> D25IconState.UNAVAILABLE
        minor<0L -> D25IconState.ATTENTION
        else -> D25IconState.NORMAL
    }
}

/** Navigation to existing reads; Review remains separately authorized. */
internal class FaroV5ProductFinanceReadView(
    activity: androidx.activity.ComponentActivity,
    reviewSession: FaroV5V2CoreDevAuthority.Session?,
    reviewCommitMonitor: Any,
    private val visibleDestination: () -> Boolean,  // Main only
    private val verifyForegroundOnGesture: () -> Boolean, // Main only
    private val hostLive: () -> Boolean, // Published by the Activity for workers
    private val alphaFinance: FaroV5PrivateAlphaFinanceController? = null,
) : ScrollView(activity) {
    private val app = activity.applicationContext
    private val visualOnly = reviewSession == null
    private val manualAlpha = alphaFinance != null
    init {
        require(!manualAlpha || visualOnly)
        require(if (visualOnly) app.packageName == "ar.com.faro.alpha.productbeta" &&
            activity.javaClass.name == "ar.com.faro.v5.app.FaroV5PrivateAlphaActivity" &&
            (app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0
            else activity is FaroV5ProductFirstDevActivity) { "Unexpected Finance presentation host" }
    }
    // Presentation-only colors: the owner, Finance9, review and lifecycle stay unchanged.
    private val style = FinanceProductStyle(context)
    private val pageInk = style.ink
    private val mutedInk = style.muted
    private val pageBackground = style.page
    private val contents = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; tag = "d25-account-analysis-rows" }
    private val d25 = FaroV5ProductFinanceD25Presentation(context)
    private val manualForms = alphaFinance?.let { FaroV5PrivateAlphaFinanceForms(context, it, d25) }
    private val selectedAccountPanel = d25.selectedAccountPanel()
    private val balanceCards = d25.balances()
    private val inventoryPanel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; tag = "m4b-inventory" }
    private fun dashboardSlot(id: String)=LinearLayout(context).apply {
        tag=id; orientation=LinearLayout.VERTICAL; visibility=View.GONE
    }
    private val dashboardDaily=dashboardSlot("d25-dashboard-daily")
    private val dashboardAttention=dashboardSlot("d25-dashboard-attention")
    private val dashboardAttentionFull=dashboardSlot("d25-dashboard-attention-full")
    private fun page(id: String)=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL; tag=id; visibility=View.GONE
    }
    private val home=page("d25-home")
    private val accounts=d25.section("Detalle de cuentas", "d25-account-detail")
    private val movements=d25.section("Detalle de movimientos", "d25-movement-detail")
    private val plan=d25.section("Plan", "d25-plan")
    private val analysis=d25.section("Análisis", "d25-analysis")
    private val attentionDetail=d25.section("Atención · Todos los avisos", "d25-attention-detail")
    private val load=d25.section("Cargar movimiento", "d25-load-detail")
    private val pages=listOf(home,accounts,movements,plan,analysis,attentionDetail,load)
    private var activePage: LinearLayout=home
    private var preferAccountObligations = false
    private val back=d25.rowAction("Volver a Finanzas", "next") { jump(home) }.apply {
        tag="d25-back"; visibility=View.GONE
    }
    private val detailContext=d25.note(if (manualAlpha) "Finanzas manuales · datos locales." else if (visualOnly) "Alfa visual · datos no disponibles." else "Vista previa DEV · Datos sintéticos.").apply {
        tag="d25-detail-context"; visibility=View.GONE
    }
    private val homeInventoryHost=page("d25-home-inventory-host").apply { visibility=View.VISIBLE }
    private val accountInventoryHost=page("d25-account-inventory-host").apply { visibility=View.VISIBLE }
    private val homeEvolutionHost=page("d25-home-evolution-host").apply { visibility=View.VISIBLE }
    private val analysisEvolutionHost=page("d25-analysis-evolution-host").apply { visibility=View.VISIBLE }
    private val evolutionCard=d25.evolution { jump(accounts) }.apply { addView(dashboardDaily) }
    private val dashboardRecent=dashboardSlot("d25-dashboard-recent")
    private val dashboardMovements=dashboardSlot("d25-dashboard-movements")
    private val dashboardPlan=dashboardSlot("d25-dashboard-plan")
    private val dashboardStatus=d25.note("Panel DEV: consulta explícita por moneda.").apply {
        tag="d25-dashboard-status"; accessibilityLiveRegion=ACCESSIBILITY_LIVE_REGION_POLITE
        textSize=if(resources.configuration.fontScale>=1.5f) 13f else 11f
    }
    private data class DashboardAttempt(val currency: FinanceCurrencyCode,val epoch: String,val asOf: Long,val started: Long,val zone: ZoneId)
    private val dashboardCurrent=AtomicReference<DashboardAttempt?>(null)
    private var dashboardModel: RealityProductFinanceDashboard?=null
    private var dashboardJob: Job?=null
    private var dashboardFreshness: Job?=null
    private var dashboardExpiry: Job?=null
    private val inventoryCurrent = AtomicReference<InventoryAttempt?>(null)
    private var inventoryJob: Job? = null
    private var inventoryFreshness: Job? = null
    private var inventoryExpiry: Job? = null
    private data class InventoryAttempt(val epoch: String, val asOf: Long, val started: Long, val zone: ZoneId)
    private fun reviewForeground(): Boolean {
        clearDashboard()
        clearInventory()
        return verifyForegroundOnGesture()
    }
    private val alphaHomeStatus = label("Consultá Finanzas.").apply { tag = "alpha-finance-home-status"; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val statusLine = label(if (manualAlpha) "Consultá Finanzas." else if (visualOnly) "Cuentas todavía no habilitadas." else IDLE).apply { tag = "p003a-status"; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val current = AtomicReference<Attempt?>(null)
    private var scope: CoroutineScope? = null
    private var pending: Job? = null
    private var freshness: Job? = null
    private var obligationJob: Job? = null
    private var obligationResult: Sql16DevSyntheticEnrollment.ProductObligationObservation? = null
    private val budget = reviewSession?.let { session ->
        FaroV5ProductBudgetReviewControls(activity, session, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
    }

    private val account = reviewSession?.takeIf { FaroV5ProductFinanceSyntheticRead.accountIsOffered(app) }?.let { session ->
        FaroV5ProductAccountReviewControls(activity, session, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
    }

    private val expense = reviewSession?.takeIf { FaroV5ProductFinanceSyntheticRead.expenseIsOffered(app) }?.let { session ->
        FaroV5ProductExpenseReviewControls(activity, session, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
    }

    private val income = reviewSession?.takeIf { FaroV5ProductFinanceSyntheticRead.incomeIsOffered(app) }?.let { session ->
        FaroV5ProductIncomeReviewControls(activity, session, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
    }

    private val transfer = reviewSession?.takeIf { FaroV5ProductFinanceSyntheticRead.transferIsOffered(app) }?.let { session ->
        FaroV5ProductTransferReviewControls(activity, session, reviewCommitMonitor,
            visible = { visibleNow() }, foregroundGesture = ::reviewForeground, hostLive = hostLive)
    }

    private data class Attempt(
        val account: ProductFinanceAccount, val window: ProductFinanceWindow,
        val epoch: String, val asOf: Long, val started: Long, val zone: ZoneId,
    )

    init {
        tag = "p003a-finance"
        addView(contents)
        background = style.pageSurface()
        isFillViewport = true
        contents.setBackgroundColor(Color.TRANSPARENT)
        val margin = if (resources.configuration.screenWidthDp >= 400) 16 else 10
        contents.setPadding(dp(margin), dp(5), dp(margin), dp(10))
        rows.tag = "ux02-read-sections"
        val shortcuts = d25.shortcutBar()
        // Only one page is mounted visibly; navigation alone never authorizes an owner operation.
        contents.addView(back)
        contents.addView(detailContext)
        pages.forEach { page -> contents.addView(page); page.visibility=if(page===home) View.VISIBLE else View.GONE }
        home.addView(d25.header { jump(shortcuts) }.apply {
            if (visualOnly) {
                requireNotNull(findViewWithTag<TextView>("d25-dev-badge")).text = "FARO Alfa"
                requireNotNull(findViewWithTag<TextView>("d25-dev-disclosure")).text =
                    if (manualAlpha) "Registro manual local. Los datos no salen de FARO." else
                        "Sin datos cargados. La carga manual se habilitará en una próxima actualización."
            }
        })
        if(!visualOnly && FaroV5ProductFinanceSyntheticRead.dashboardIsOffered(app)) {
            fun queryButton(code:String)=d25.action("Consultar panel DEV $code"){consultDashboard(code)}.apply {
                if(resources.configuration.fontScale<1.5f) {
                    textSize=12f
                    setPadding(dp(4),dp(4),dp(4),dp(4))
                }
                tag="d25-dashboard-query-$code"
            }
            home.addView(d25.actions(queryButton("ARS"),queryButton("USD")))
            home.addView(dashboardStatus)
        }
        if (manualAlpha) {
            home.addView(d25.action("Activar / consultar Finanzas") { alphaFinance?.consult() }
                .apply { tag = "alpha-finance-activate" })
            home.addView(alphaHomeStatus)
        }
        home.addView(balanceCards)
        homeEvolutionHost.addView(evolutionCard)
        home.addView(homeEvolutionHost)
        home.addView(d25.attention(onAll={ jump(attentionDetail) }).apply { addView(dashboardAttention) })
        attentionDetail.addView(d25.note("Estado global: No disponible").apply { tag="d25-attention-detail-state" })
        attentionDetail.addView(dashboardAttentionFull)
        // Dashboard summaries contain no diagnostic panels or Review forms.
        homeInventoryHost.addView(inventoryPanel)
        home.addView(d25.summarySection("Cuentas", "d25-accounts",
            "Distribución del dinero: No disponible.", "Ver cuentas") { jump(accounts) }.apply {
            removeViewAt(childCount - 1)
            addView(homeInventoryHost)
        })
        d25.showInventory(balanceCards, inventoryPanel, null)

        home.addView(d25.summarySection("Movimientos recientes", "d25-movements",
            "Historial de movimientos: No disponible.", "Ver todos") { jump(movements) }.apply {
            getChildAt(childCount-1).tag="d25-dashboard-recent-empty"
            addView(dashboardRecent)
        })
        val analysisAction = d25.action("Ver análisis") {
            jump(if(visualOnly || dashboardModel!=null || analysisReady()) analysis else accounts)
        }
        val planAction = d25.action("Plan") { jump(plan) }
        val offeredMovement: View? = expense ?: income ?: transfer

        val loadAction = d25.action("Cargar movimiento") {
            if (visualOnly || offeredMovement != null) jump(load)
        }.apply {
            isEnabled = visualOnly || offeredMovement != null
            if (!isEnabled) contentDescription = "Cargar movimiento: no disponible"
        }
        if (resources.configuration.screenWidthDp >= 360 && resources.configuration.fontScale < 1.5f) {
            listOf(analysisAction,planAction,loadAction).forEach {
                it.textSize=12f
                it.setPadding(dp(4),dp(4),dp(4),dp(4))
                it.compoundDrawablePadding=dp(3)
            }
            shortcuts.addView(d25.actions(analysisAction, planAction, loadAction))
        } else {
            shortcuts.addView(d25.actions(analysisAction, planAction))
            shortcuts.addView(loadAction)
        }
        home.addView(shortcuts)
        accounts.addView(accountInventoryHost)
        // Independent legacy inventory remains an explicitly requested read.
        accounts.addView(d25.action("Consultar saldo y cuentas") {
            if (manualAlpha) alphaFinance?.consult() else consultInventory()
        }.apply { tag = "m4b-query"; isEnabled = manualAlpha || !visualOnly })

        if (!visualOnly) ProductFinanceAccount.entries.forEach { account ->
            accounts.addView(d25.rowAction("Consultar cuenta demo ${account.currency}", "wallet") {
                consult(account, ProductFinanceWindow.CURRENT)
            })
        }
        statusLine.textSize = 12f
        statusLine.setPadding(dp(3), dp(3), dp(3), dp(3))
        accounts.addView(statusLine)
        accounts.addView(selectedAccountPanel)
        accounts.addView(d25.rowAction("Ver análisis anual por cuenta", "chart") {
            if (visualOnly || analysisReady()) jump(analysis) else jump(accounts)
        })
        accounts.addView(d25.rowAction("Volver a saldo y cuentas", "bank") { jump(home) })
        account?.let { accounts.addView(it) }
        manualForms?.let { accounts.addView(it.accounts) }

        movements.addView(d25.note("Historial de movimientos: No disponible.").apply { tag="d25-dashboard-movements-empty" })
        movements.addView(dashboardMovements)
        if (visualOnly || offeredMovement!=null) movements.addView(d25.action("Cargar movimiento") { jump(load) })
        if (visualOnly && !manualAlpha) {
            load.addView(d25.note("La carga manual llegará en una próxima actualización."))
            load.addView(d25.action("Guardar movimiento") {}.apply { isEnabled = false })
        }
        expense?.let { load.addView(it) }
        income?.let { load.addView(it) }
        transfer?.let { load.addView(it) }
        manualForms?.let { load.addView(it.movements) }

        plan.addView(d25.note("Calendario global y dinero comprometido: No disponible.").apply { tag="d25-dashboard-plan-empty" })
        plan.addView(dashboardPlan)
        manualForms?.let { plan.addView(it.plan) }
        budget?.let { plan.addView(it) }
        plan.addView(d25.action("Ver ventanas y obligaciones por cuenta") {
            clearDashboard()
            if (visualOnly) jump(analysis)
            else if (analysisReady()) {
                preferAccountObligations = true
                orderAccountAnalysis(true)
                jump(analysis)
            } else jump(accounts)
        })
        analysis.addView(analysisEvolutionHost)
        analysis.addView(d25.note("Serie mensual por cuenta. Elegí una cuenta en Cuentas."))
        analysis.addView(d25.rowAction("Ver cuentas", "bank") { jump(accounts) })
        analysis.addView(rows)
        resetDashboardIcons()

        // Adopt the existing Finance style for the initial Review entry points.
        // No listener, enablement, authorization, lifecycle or Review form is changed.
        fun styleReviewEntry(view:View) {
            if(view is Button && (view.text.toString().startsWith("Revisar ") ||
                    view.text.toString().startsWith("Abrir cuenta ficticia "))) {
                style.button(view,primaryAction=true)
            }
            if(view is android.view.ViewGroup) for(i in 0 until view.childCount) styleReviewEntry(view.getChildAt(i))
        }
        listOfNotNull<View>(account,expense,income,transfer,budget).forEach { styleReviewEntry(it) }
    }

    private fun analysisReady(): Boolean {
        val attempt = current.get() ?: return false
        return visibleNow() && live(attempt) && rows.childCount > 0
    }

    // Reorder only the existing live controls for the Plan entry. Normal analysis
    // keeps its chart-first hierarchy; navigating cannot renew or acquire a read.
    private fun orderAccountAnalysis(preferObligations: Boolean) {
        val table = rows.findViewWithTag<View>("d25-account-table-heading") ?: return
        val windows = rows.findViewWithTag<View>("d25-account-windows")
        val obligations = rows.findViewWithTag<View>("d25-account-obligations")
        val groups = if (preferObligations) listOfNotNull(obligations, windows)
            else listOfNotNull(windows, obligations)
        groups.forEach { rows.removeView(it) }
        val start = if (preferObligations) 0 else rows.indexOfChild(table)
        groups.forEachIndexed { index, group -> rows.addView(group, start + index) }
    }

    // Move the same native read view, never copy a model or extend its lifetime.
    private fun moveTo(view: View, host: LinearLayout) {
        if(view.parent===host)return
        (view.parent as? LinearLayout)?.removeView(view)
        host.addView(view)
    }

    private fun syncDashboardHosts() {
        moveTo(inventoryPanel,if(activePage===accounts) accountInventoryHost else homeInventoryHost)
        val expanded=activePage===analysis && (visualOnly || dashboardModel!=null)
        moveTo(evolutionCard,if(expanded) analysisEvolutionHost else homeEvolutionHost)
        dashboardDaily.findViewWithTag<View>("d25-daily-more")?.visibility=if(expanded) View.VISIBLE else View.GONE
    }

    private fun setPage(page: LinearLayout) {
        if(activePage===page)return
        // Leaving a Review destination revokes its foreground token using its
        // existing fence; navigating never commits or resurrects a proposal.
        when(activePage) {
            accounts -> account?.revoke()
            load -> { expense?.revoke(); income?.revoke(); transfer?.revoke() }
            plan -> budget?.revoke()
            analysis -> {
                preferAccountObligations = false
                orderAccountAnalysis(false)
            }
        }
        activePage=page
        pages.forEach { it.visibility=if(it===page) View.VISIBLE else View.GONE }
        back.visibility=if(page===home) View.GONE else View.VISIBLE
        detailContext.visibility=back.visibility
        syncDashboardHosts()
        scrollTo(0,0)
    }

    private var navigationSerial = 0L
    private fun jump(target: View) {
        if(!visibleNow())return
        dashboardCurrent.get()?.let { if(!dashboardLive(it)) clearDashboard() }
        inventoryCurrent.get()?.let { if(!inventoryLive(it)) clearInventory() }
        var parent: View?=target
        while(parent!=null && pages.none { it===parent }) parent=parent.parent as? View
        val page=parent as? LinearLayout ?: return
        val changed=page!==activePage
        setPage(page)
        val serial = ++navigationSerial
        fun move() {
            if (serial != navigationSerial || !visibleNow() || !target.isAttachedToWindow || !target.isShown) return
            if(changed && target===page) { scrollTo(0,0);return }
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

    private fun icon(tag: String, symbol: String, state: D25IconState) =
        d25.iconState(contents.findViewWithTag<TextView>(tag),symbol,state)

    private fun resetDashboardIcons() {
        icon("d25-evolution-title","chart",D25IconState.UNAVAILABLE)
        icon("d25-attention-title","attention",D25IconState.UNAVAILABLE)
        icon("d25-movements-title","movement",D25IconState.UNAVAILABLE)
        icon("d25-accounts-title","bank",D25IconState.UNAVAILABLE)
    }

    private fun accountIcon(groups: List<FaroV5ProductFinanceD25Presentation.InventoryCurrency>?) {
        icon("d25-accounts-title","bank",
            if(!groups.isNullOrEmpty() && groups.all { it.amount!=null && it.rows.all { row -> row.minor!=null } })
                D25IconState.NORMAL else D25IconState.UNAVAILABLE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        alphaFinance?.bind(::visibleNow, ::renderManualAlpha)
    }

    override fun onDetachedFromWindow() {
        revoke()
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    fun revoke() {
        check(Looper.myLooper() == Looper.getMainLooper())
        alphaFinance?.revoke()
        current.set(null)
        clearDashboard()
        clearInventory()
        budget?.revoke()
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
        statusLine.text = if (manualAlpha) "Consultá Finanzas." else if (visualOnly) "Cuentas todavía no habilitadas." else IDLE
    }

    private fun renderManualAlpha(state: AlphaFinanceUiState) {
        manualForms?.render(state)
        val shownStatus = if (state.busy) "Consultando Finanzas…" else state.status
        statusLine.text = shownStatus
        alphaHomeStatus.text = shownStatus
        val snap = state.snapshot
        val groups = snap?.let { ledger -> ledger.accounts.groupBy { it.currency.value }.map { (code, list) ->
            val balances = list.map { ledger.ledgerMinor(it.accountId) }
            val sum = runCatching { balances.fold(0L) { a,b -> Math.addExact(a,b) } }.getOrNull()
            FaroV5ProductFinanceD25Presentation.InventoryCurrency(code, sum?.let { formatMinor(code,it) },
                list.mapIndexed { i,a -> FaroV5ProductFinanceD25Presentation.InventoryRow(a.displayName.value,
                    formatMinor(code,balances[i]),balances[i]) {
                    d25.showSelectedAccount(selectedAccountPanel,a.displayName.value,formatMinor(code,balances[i]),"Saldo observado local")
                    jump(selectedAccountPanel)
                } }, sum!=null && balances.all { it>=0L })
        } }
        d25.showInventory(balanceCards,inventoryPanel,groups,status=state.status,canInteract={visibleNow() && !state.busy})
        val projection=state.product?.dashboard?.projection
        val today=projection?.let { model -> model.days.singleOrNull { it.date==model.today } }
        d25.showDashboardFree(balanceCards,today?.free?.minor?.let { formatMinor("ARS",it) },projection!=null)
        dashboardDaily.removeAllViews()
        dashboardDaily.visibility=if(projection!=null) View.VISIBLE else View.GONE
        if(projection!=null) {
            d25.showDaily(dashboardDaily,projection.days,{formatMinor("ARS",it)},{visibleNow()&&!state.busy})
            dashboardDaily.addView(d25.note("Proyección según ingresos y gastos previstos. El libre básico excluye ingresos no realizados; el piso y las reservas se calculan aparte."))
        }
        dashboardPlan.removeAllViews()
        dashboardPlan.visibility=if(projection!=null) View.VISIBLE else View.GONE
        if(projection!=null) dashboardPlan.addView(d25.note("Comprometido a 30 días · "+(today?.commitments?.minor?.let { formatMinor("ARS",it) } ?: "No disponible")))
        state.product?.protection?.let{p->dashboardPlan.addView(d25.note("Capacidad segura · "+(p.availableMinor?.let{formatMinor("ARS",it)}?:"No disponible")+
            " · faltante "+(p.shortfallMinor?.let{formatMinor("ARS",it)}?:"No disponible")))}
        state.product?.credit?.lines?.forEach{line->dashboardPlan.addView(d25.note("Crédito "+line.title+
            " · disponible "+formatMinor("ARS",line.availableMinor)+" (no es saldo de cuenta)"))}
        plan.findViewWithTag<View>("d25-dashboard-plan-empty")?.visibility=if(projection==null) View.VISIBLE else View.GONE
        accountIcon(groups)
        val entries=snap?.entries?.sortedByDescending { it.effectiveAtEpochMillis }.orEmpty()
        fun renderEntries(panel: LinearLayout, limit: Int) {
            panel.removeAllViews()
            panel.visibility=if(snap!=null) View.VISIBLE else View.GONE
            if(snap!=null && entries.isEmpty()) panel.addView(d25.note("Sin movimientos"))
            entries.take(limit).forEach { e ->
                val name=snap?.accounts?.singleOrNull { it.accountId==e.accountId }?.displayName?.value.orEmpty()
                val sign=if(e.kind==FinanceEntryKind.INCOME) "+" else "−"
                val label=if(e.provenanceLabel?.startsWith("fx:")==true) "Cambio entre monedas · " else ""
                panel.addView(d25.note(name+" · "+label+e.concept.value+" · "+sign+formatMinor(e.currency.value,e.amountMinor)))
            }
        }
        renderEntries(dashboardRecent,4); renderEntries(dashboardMovements,200)
        home.findViewWithTag<View>("d25-dashboard-recent-empty")?.visibility=if(snap==null) View.VISIBLE else View.GONE
        movements.findViewWithTag<View>("d25-dashboard-movements-empty")?.visibility=if(snap==null) View.VISIBLE else View.GONE
    }

    private fun dashboardLive(attempt: DashboardAttempt): Boolean {
        val elapsed=SystemClock.elapsedRealtime()-attempt.started
        return dashboardCurrent.get()===attempt && hostLive() && elapsed in 0L until 30_000L &&
            abs((System.currentTimeMillis()-attempt.asOf)-elapsed)<2_000L && ZoneId.systemDefault()==attempt.zone
    }

    private fun dashboardSlots(active: Boolean) {
        listOf(dashboardDaily,dashboardAttention,dashboardAttentionFull,dashboardRecent,dashboardMovements,dashboardPlan).forEach {
            it.visibility=if(active) View.VISIBLE else View.GONE
            if(!active) it.removeAllViews()
        }
        listOf("d25-layer-labels","d25-daily-unavailable","d25-dashboard-recent-empty",
            "d25-dashboard-movements-empty","d25-dashboard-plan-empty").forEach { tag ->
            contents.findViewWithTag<View>(tag)?.visibility=if(active) View.GONE else View.VISIBLE
        }
    }

    private fun clearDashboard() {
        val had=dashboardCurrent.getAndSet(null)!=null || dashboardModel!=null
        dashboardModel=null
        dashboardJob?.cancel();dashboardFreshness?.cancel();dashboardExpiry?.cancel()
        dashboardJob=null;dashboardFreshness=null;dashboardExpiry=null
        if(!had) return
        dashboardSlots(false)
        contents.findViewWithTag<TextView>("d25-attention-state")?.text="Estado global: No disponible"
        contents.findViewWithTag<TextView>("d25-attention-detail-state")?.text="Estado global: No disponible"
        resetDashboardIcons()
        syncDashboardHosts()
        d25.showDashboardFree(balanceCards,null,false)
        d25.showInventory(balanceCards,inventoryPanel,null)
        d25.showSelectedAccount(selectedAccountPanel)
        dashboardStatus.text="Panel DEV: consulta explícita por moneda."
        detailContext.text="Vista previa DEV · Datos sintéticos."
    }

    private fun consultDashboard(code: String) {
        if (visualOnly) return
        if(Looper.myLooper()!=Looper.getMainLooper())return
        revoke()
        val active=scope ?: return
        if(!visibleNow() || !verifyForegroundOnGesture() || !hostLive())return
        val attempt=DashboardAttempt(FinanceCurrencyCode.of(code),UUID.randomUUID().toString(),
            System.currentTimeMillis(),SystemClock.elapsedRealtime(),ZoneId.systemDefault())
        dashboardCurrent.set(attempt)
        dashboardStatus.text="Consultando panel DEV $code…"
        dashboardExpiry=active.launch {
            delay((30_000L-(SystemClock.elapsedRealtime()-attempt.started)).coerceAtLeast(0L))
            if(dashboardCurrent.get()===attempt)clearDashboard()
        }
        dashboardJob=active.launch {
            val result=withContext(Dispatchers.IO) {
                val principal=MessageDigest.getInstance("SHA-256")
                    .digest("${app.packageName}:${app.applicationInfo.uid}:${attempt.epoch}".toByteArray(Charsets.UTF_8))
                    .joinToString(""){"%02x".format(it)}
                FaroV5ProductFinanceSyntheticRead.readDashboard(app,attempt.currency,principal,attempt.epoch,
                    attempt.zone,attempt.asOf){dashboardLive(attempt)}
            }
            if(dashboardCurrent.get()!==attempt)return@launch
            if(!visibleNow()||!dashboardLive(attempt)){clearDashboard();return@launch}
            if(result==null||result.currency!=attempt.currency||result.zone!=attempt.zone||
                result.stamp.generation!=Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_GENERATION||
                result.stamp.sequence!=Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_SEQUENCE||
                result.stamp.asOfMillis!=attempt.asOf||result.projection.stamp!=result.stamp||
                result.activity.stamp!=result.stamp) {
                clearDashboard();dashboardStatus.text="Consulta del panel no disponible.";return@launch
            }
            dashboardModel=result
            renderDashboard(result,attempt)
            dashboardFreshness=active.launch {
                while(dashboardCurrent.get()===attempt) {
                    delay(1000)
                    val verified=dashboardLive(attempt)&&visibleNow()&&withContext(Dispatchers.IO){
                        FaroV5ProductFinanceSyntheticRead.dashboardStillVerified(app){dashboardLive(attempt)}
                    }
                    if(dashboardCurrent.get()!==attempt)break
                    if(!verified||!dashboardLive(attempt)||!visibleNow()){clearDashboard();break}
                }
            }
        }
    }

    private fun renderDashboard(result: RealityProductFinanceDashboard,attempt: DashboardAttempt) {
        fun live()=visibleNow()&&dashboardLive(attempt)&&dashboardModel===result
        val code=result.currency.value
        fun money(n:Long?)=n?.let{formatMinor(code,it)} ?: "No disponible"
        val projection=result.projection
        val today=projection.days.single { it.date==projection.today }
        val cutoff=DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",Locale.forLanguageTag("es-AR"))
            .withZone(attempt.zone).format(Instant.ofEpochMilli(attempt.asOf))
        dashboardStatus.text="Panel DEV $code · Corte $cutoff · Revisión ${result.stamp.revision}\nPerfil independiente; no representa tu cartera real."
        detailContext.text="Panel DEV $code · Corte $cutoff · Datos sintéticos"
        dashboardSlots(true)
        val groups=result.accounts?.let { group ->
            listOf(FaroV5ProductFinanceD25Presentation.InventoryCurrency(group.code,
                group.totalMinor?.let{formatMinor(code,it)},group.rows.map { row ->
                    val open:(()->Unit)?=row.minor?.let {
                        {
                            if(live()) {
                                d25.showSelectedAccount(selectedAccountPanel,row.name,money(row.minor),"Cuenta del panel DEV · Corte $cutoff")
                                jump(accounts)
                                jump(selectedAccountPanel)
                            }
                        }
                    }
                    FaroV5ProductFinanceD25Presentation.InventoryRow(row.name,row.minor?.let{formatMinor(code,it)},row.minor,open)
                },group.canDistribute))
        } ?: emptyList()
        d25.showInventory(balanceCards,inventoryPanel,groups,status="Corte dashboard DEV · $cutoff",canInteract=::live)
        accountIcon(groups)
        d25.showDashboardFree(balanceCards,today.free.minor?.let{formatMinor(code,it)},true)
        d25.showDaily(dashboardDaily,projection.days,{formatMinor(code,it)},::live)

        data class Fact(val label: String, val state: D25IconState, val symbol: String)
        val facts=mutableListOf<Fact>()
        // W09 admitted negative saldo with COMPLETE coverage is the only
        // canonically documented ATTENTION rule in this dashboard contract.
        val negativeReal=d25BalanceIconState(today.balance)==D25IconState.ATTENTION && today.balance.certainty==W.Certainty.REAL
        if(negativeReal) facts+=Fact("Saldo negativo al corte · ${money(today.balance.minor)}",
            D25IconState.ATTENTION,"attention")
        val negativeFuture=projection.days.firstOrNull { it.date>projection.today &&
            d25BalanceIconState(it.balance)==D25IconState.ATTENTION && it.balance.certainty==W.Certainty.ESTIMATED }
        negativeFuture?.let { facts+=Fact("Saldo negativo condicionado · ${it.date} · ${money(it.balance.minor)}",
            D25IconState.ATTENTION,"attention") }
        projection.pending.filter { p -> p.commitment.exactDueDay && p.commitment.kind==FinanceEntryKind.EXPENSE &&
            (p.outstandingMinor ?: 0L)>0L && p.commitment.due<=projection.today.plusDays(1) }.forEach { p ->
            val due=p.commitment.due
            val label=when{due<projection.today->"Vencido";due==projection.today->"Vence hoy";else->"Vence mañana"}
            // The date is canonical, but the owner supplies no severity for this obligation.
            facts+=Fact("$label · $due · ${money(p.outstandingMinor)}",D25IconState.NORMAL,"calendar")
        }
        val complete=today.balance.coverage==W.Coverage.COMPLETE && projection.commitmentSource==W.Source.COMPLETE &&
            projection.pending.all{it.outstandingMinor!=null}
        val attentionState=when {
            !complete -> "Cobertura parcial o no disponible"
            facts.isEmpty()->"Sin avisos en las fuentes consultadas"
            else->"${facts.size} avisos de fuentes consultadas"
        }
        contents.findViewWithTag<TextView>("d25-attention-state").text=attentionState
        contents.findViewWithTag<TextView>("d25-attention-detail-state").text=attentionState
        icon("d25-attention-title","attention",when {
            facts.any { it.state==D25IconState.ATTENTION } -> D25IconState.ATTENTION
            complete -> D25IconState.NORMAL
            else -> D25IconState.UNAVAILABLE
        })
        icon("d25-evolution-title","chart",when {
            negativeReal || negativeFuture!=null -> D25IconState.ATTENTION
            projection.days.all { it.balance.coverage==W.Coverage.COMPLETE } -> D25IconState.NORMAL
            else -> D25IconState.UNAVAILABLE
        })
        if(negativeReal) icon("d25-total-title","coins",D25IconState.ATTENTION)
        facts.take(3).forEach { dashboardAttention.addView(d25.dashboardAttentionRow(it.label,it.state,it.symbol)) }
        fun attentionPage(offset: Int) {
            dashboardAttentionFull.removeAllViews()
            facts.drop(offset).take(30).forEach { fact ->
                dashboardAttentionFull.addView(d25.dashboardAttentionRow(fact.label,fact.state,fact.symbol).apply {
                    findViewWithTag<TextView>("d25-dashboard-attention-row").tag="d25-dashboard-attention-detail-row"
                })
            }
            if(offset>0) dashboardAttentionFull.addView(d25.action("Avisos anteriores"){if(live())attentionPage((offset-30).coerceAtLeast(0))})
            if(offset+30<facts.size) dashboardAttentionFull.addView(d25.action("Más avisos"){if(live())attentionPage(offset+30)})
        }
        attentionPage(0)

        fun movementRow(page:RealityProductFinanceActivityPage,index:Int):View {
            val row=page.page.entries[index]
            val transfer=row.entryId.value in page.transferEntryIds
            val date=Instant.ofEpochMilli(row.effectiveAtEpochMillis).atZone(attempt.zone).toLocalDate()
            val recorded=Instant.ofEpochMilli(row.recordedAtEpochMillis).atZone(attempt.zone).toLocalDate()
            val sign=if(row.kind==FinanceEntryKind.INCOME)"+" else "−"
            return d25.dashboardMovementRow(row.concept.value,"$sign${money(row.amountMinor)}",
                (if(transfer)"Traspaso interno · " else "")+"Fecha $date · Registro $recorded",
                row.kind==FinanceEntryKind.INCOME,transfer)
        }
        val recent=result.activity.page(limit=3)
        icon("d25-movements-title","movement",D25IconState.NORMAL)
        if(recent.page.entries.isEmpty())dashboardRecent.addView(d25.note("Sin movimientos registrados al corte."))
        recent.page.entries.indices.forEach { i -> dashboardRecent.addView(movementRow(recent,i)) }
        val cursors=mutableListOf<RealityProductFinanceActivityCursor?>(null)
        fun movementsPage() {
            dashboardMovements.removeAllViews()
            val page=result.activity.page(cursors.last(),3)
            dashboardMovements.addView(d25.note("Registros de $code · Página ${cursors.size} · No es historial de Apply."))
            if(page.page.entries.isEmpty())dashboardMovements.addView(d25.note("Sin movimientos registrados."))
            page.page.entries.indices.forEach { i -> dashboardMovements.addView(movementRow(page,i).apply { tag="d25-dashboard-full-movement" }) }
            if(cursors.size>1)dashboardMovements.addView(d25.action("Movimientos anteriores"){if(live()){cursors.removeAt(cursors.lastIndex);movementsPage()}})
            page.next?.let { next -> dashboardMovements.addView(d25.action("Más movimientos"){if(live()){cursors.add(next);movementsPage()}}) }
        }
        movementsPage()

        dashboardPlan.addView(d25.note("Comprometido a 30 días · ${money(today.commitments.minor)}").apply { tag="d25-dashboard-committed" })
        dashboardPlan.addView(d25.note("Según compromisos registrados. Reservas independientes no verificadas; presupuesto no descontado del libre."))
        val terms=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        dashboardPlan.addView(terms)
        fun planPage(offset:Int) {
            terms.removeAllViews()
            if(projection.pending.isEmpty())terms.addView(d25.note(if(projection.commitmentSource==W.Source.COMPLETE)"Sin compromisos pendientes registrados." else "Compromisos no disponibles."))
            projection.pending.drop(offset).take(10).forEach { p ->
                val c=p.commitment
                val due=if(c.exactDueDay)c.due.toString() else "${YearMonth.from(c.due)} · Día no confirmado"
                val kind=if(c.kind==FinanceEntryKind.EXPENSE)"Egreso pendiente" else "Ingreso comprometido"
                terms.addView(d25.note("$kind · $due · ${money(p.outstandingMinor)}").apply { tag="d25-dashboard-obligation" })
            }
            if(offset>0)terms.addView(d25.action("Obligaciones anteriores"){if(live())planPage((offset-10).coerceAtLeast(0))})
            if(offset+10<projection.pending.size)terms.addView(d25.action("Más obligaciones"){if(live())planPage(offset+10)})
        }
        planPage(0)
        dashboardPlan.addView(d25.note("Presupuesto por mes y categoría (separado del efectivo)."))
        val budgets=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        dashboardPlan.addView(budgets)
        fun budgetPage(offset:Int) {
            budgets.removeAllViews()
            val rows=result.budgets
            if(rows==null){budgets.addView(d25.note("Presupuesto no disponible."));return}
            if(rows.isEmpty())budgets.addView(d25.note("Sin presupuesto ni gasto registrado para la ventana."))
            rows.drop(offset).take(10).forEach { row ->
                val o=row.observation
                budgets.addView(d25.note("${row.period} · ${row.category}\nLímite: ${money(o.limitMinor)} · Gasto: ${money(o.actualSpentMinor)}\nDisponible presupuestario: ${money(o.estimatedAvailableMinor)}").apply { tag="d25-dashboard-budget-row" })
            }
            if(offset>0)budgets.addView(d25.action("Presupuestos anteriores"){if(live())budgetPage((offset-10).coerceAtLeast(0))})
            if(offset+10<rows.size)budgets.addView(d25.action("Más presupuestos"){if(live())budgetPage(offset+10)})
        }
        budgetPage(0)
        syncDashboardHosts()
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
        accountIcon(null)
    }

    private fun inventoryLive(attempt: InventoryAttempt): Boolean {
        val elapsed = SystemClock.elapsedRealtime() - attempt.started
        return inventoryCurrent.get() === attempt && hostLive() && elapsed in 0L until 30_000L &&
            abs((System.currentTimeMillis() - attempt.asOf) - elapsed) < 2_000L
    }

    private fun consultInventory() {
        if (visualOnly) return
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
            accountIcon(groups)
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
        if (visualOnly) return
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
        val windows = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "d25-account-windows"
        }
        windows.addView(label("Ventana de cierres estimados", heading = true))
        for (window in ProductFinanceWindow.entries) {
            val title = if (window.offset == 0) "Mes actual" else "Desde +${window.offset} meses"
            windows.addView(button(title) {
                if (current.get() === attempt && live(attempt) && visibleNow()) consult(attempt.account, window)
                else if (current.get() === attempt) revoke()
            }.apply { isEnabled = window != attempt.window })
        }
        rows.addView(windows)

        if (FaroV5ProductFinanceSyntheticRead.obligationIsOffered(app)) {
            val obligations = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = "d25-account-obligations"
            }
            val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            obligations.addView(button("Consultar obligaciones de este período") queryClick@{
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
            obligations.addView(panel)
            rows.addView(obligations)
        }
        rows.addView(label("Tabla anual de saldos · 12 meses", heading = true)
            .apply { tag = "d25-account-table-heading" })
        answer.chart.forEach { point ->
            rows.addView(label("${month.format(point.period)}: ${amount(currency, point)} · ${certainty(point)}")
                .apply { tag = "p003a-month" })
        }
        // An explicit window change may rebuild the rows while Plan analysis is open.
        if (activePage === analysis && preferAccountObligations) orderAccountAnalysis(true)
    }

    private fun obligationStillVisible(attempt: Attempt): Boolean =
        current.get() === attempt && live(attempt) && visibleNow()

    private fun obligationForeground(attempt: Attempt): Boolean =
        obligationStillVisible(attempt) && verifyForegroundOnGesture() && live(attempt)

    private fun readObligation(attempt: Attempt, id: String?, provision: Boolean): Sql16DevSyntheticEnrollment.ProductObligationObservation? {
        if (visualOnly) return null
        return FaroV5ProductFinanceSyntheticRead.readObligation(app, attempt.account, attempt.window,
            attempt.zone, attempt.asOf, id, provision) { live(attempt) }
    }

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
