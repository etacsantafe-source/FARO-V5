package ar.com.faro.v5.app

import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.owner.finance.api.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import java.time.format.DateTimeFormatter

/** Manual forms inside the existing D25 pages. No simulated amounts or account choices. */
internal class FaroV5PrivateAlphaFinanceForms(private val context: Context,
    private val controller: FaroV5PrivateAlphaFinanceController,
    private val d25: FaroV5ProductFinanceD25Presentation) {
    private var snapshot: FinanceSnapshot? = null
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun field(hint: String, id: String, input: Int = InputType.TYPE_CLASS_TEXT) =
        EditText(context).apply { this.hint=hint; tag=id; inputType=input; isSingleLine=true }
    private fun spinner(id: String, values: List<String>) = Spinner(context).apply {
        tag=id; setChoices(this,values)
    }
    private fun setChoices(spinner: Spinner, values: List<String>) {
        spinner.adapter=ArrayAdapter(context,android.R.layout.simple_spinner_item,values).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }
    private val accountName=field("Nombre de cuenta", "alpha-account-name")
    private val currency=spinner("alpha-account-currency",listOf("ARS","USD"))
    private val opening=field("Saldo inicial", "alpha-account-opening", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val natures=FinanceAccountNature.entries
    private val nature=spinner("alpha-account-nature",listOf("Efectivo","Banco","Billetera","Inversión registrada","Otra"))
    private val accountButton=d25.action("Revisar cuenta") {
        performInput {
            controller.prepare(AlphaFinanceDraft.Account(accountName.text.toString(),natures[nature.selectedItemPosition],
                parseMinor(opening.text.toString(),allowZero=true),FinanceCurrencyCode.of(if(currency.selectedItemPosition==1)"USD" else "ARS")))
        }
    }.apply { tag="alpha-account-review" }
    private val kind=spinner("alpha-entry-kind",listOf("Ingreso","Gasto","Transferencia"))
    private val from=spinner("alpha-entry-from",emptyList())
    private val to=spinner("alpha-entry-to",emptyList())
    private val amount=field("Importe ARS","alpha-entry-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val date=field("Fecha AAAA-MM-DD","alpha-entry-date").apply { setText(LocalDate.now().toString()) }
    private val concept=field("Concepto","alpha-entry-concept")
    private val category=field("Categoría","alpha-entry-category")
    private val entryButton=d25.action("Revisar movimiento") {
        performInput {
            val accounts=checkNotNull(snapshot).accounts.filter{it.currency.value=="ARS"}
            val selected=accounts[from.selectedItemPosition].accountId
            val value=parseMinor(amount.text.toString(),allowZero=false)
            val day=LocalDate.parse(date.text.toString(),DateTimeFormatter.ISO_LOCAL_DATE)
            when(kind.selectedItemPosition) {
                0,1 -> controller.prepare(AlphaFinanceDraft.Entry(selected, if(kind.selectedItemPosition==0) FinanceEntryKind.INCOME else FinanceEntryKind.EXPENSE,
                    value,day,concept.text.toString(),category.text.toString()))
                2 -> controller.prepare(AlphaFinanceDraft.Transfer(selected,accounts[to.selectedItemPosition].accountId,
                    value,day,concept.text.toString()))
            }
        }
    }.apply { tag="alpha-entry-review" }
    private val fxFrom=spinner("alpha-fx-from",emptyList())
    private val fxTo=spinner("alpha-fx-to",emptyList())
    private val fxDebit=field("Importe entregado","alpha-fx-debit",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val fxCredit=field("Importe recibido","alpha-fx-credit",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val fxDate=field("Fecha del cambio AAAA-MM-DD","alpha-fx-date").apply{setText(LocalDate.now().toString())}
    private val fxConcept=field("Concepto del cambio","alpha-fx-concept")
    private val fxButton=d25.action("Revisar cambio entre monedas") { performInput {
        val accounts=checkNotNull(snapshot).accounts
        controller.prepare(AlphaFinanceDraft.Fx(accounts[fxFrom.selectedItemPosition].accountId,accounts[fxTo.selectedItemPosition].accountId,
            parseMinor(fxDebit.text.toString(),false),parseMinor(fxCredit.text.toString(),false),LocalDate.parse(fxDate.text.toString()),fxConcept.text.toString()))
    }}.apply{tag="alpha-fx-review"}
    private val fxPanel=column().apply{
        tag="alpha-fx-panel";visibility=View.GONE
        addView(d25.note("Cambio entre monedas: registrá los importes efectivamente entregado y recibido. No envía dinero."))
        addView(d25.note("Cuenta y moneda de origen"));addView(fxFrom);addView(fxDebit)
        addView(d25.note("Cuenta y moneda de destino"));addView(fxTo);addView(fxCredit)
        addView(fxDate);addView(fxConcept);addView(fxButton)
    }
    private val accountStatus=d25.note("").apply { tag="alpha-account-status" }
    private val entryStatus=d25.note("").apply { tag="alpha-entry-status" }
    private val accountError=d25.note("").apply { tag="alpha-account-input-error" }
    private val entryError=d25.note("").apply { tag="alpha-entry-input-error" }
    private fun performInput(action: () -> Unit) {
        accountError.text=""; entryError.text=""
        try { action() } catch (_: Exception) {
            accountError.text="Revisá campos e importe."; entryError.text="Revisá cuentas, fecha, concepto, categoría e importe."
        }
    }
    private fun reviewPanel(id: String): ReviewPanel {
        val box=column().apply { tag=id }
        val text=d25.note("").apply { tag=id+"-text" }
        val confirm=d25.action("Confirmar y guardar") { controller.confirm() }.apply { tag=id+"-confirm" }
        val discard=d25.action("Descartar Review") { controller.discard() }.apply { tag=id+"-discard" }
        val recover=d25.action("Recuperar registro pendiente") { controller.recover() }.apply { tag=id+"-recover" }
        box.addView(text); box.addView(confirm); box.addView(discard); box.addView(recover)
        box.visibility=View.GONE
        return ReviewPanel(box,text,confirm,discard,recover)
    }
    private data class ReviewPanel(val view: LinearLayout,val text: TextView,val confirm: Button,val discard: Button,val recover: Button)
    private val accountReview=reviewPanel("alpha-account-pending")
    private val planReview=reviewPanel("alpha-plan-pending")
    private val movementReview=reviewPanel("alpha-entry-pending")
    val accounts=column().apply {
        tag="alpha-manual-accounts"
        addView(d25.note("Crear cuenta manual"))
        addView(accountName); addView(nature); addView(currency); addView(opening); addView(accountButton); addView(accountError)
        addView(accountStatus); addView(accountReview.view)
    }
    val movements=column().apply {
        tag="alpha-manual-movements"
        addView(d25.note("Registrá un ingreso, gasto o transferencia interna. No envía dinero."))
        addView(kind); addView(d25.note("Cuenta de origen o del movimiento")); addView(from)
        addView(d25.note("Cuenta destino (solo transferencia)")); addView(to)
        addView(amount); addView(date); addView(concept); addView(category); addView(entryButton); addView(entryError)
        addView(fxPanel); addView(entryStatus); addView(movementReview.view)
    }
    // Named real selected-month calendar controls; income and expense remain distinct.
    private val planMonth=field("Mes AAAA-MM","alpha-plan-month").apply { setText(YearMonth.now().toString()) }
    private val planStatus=d25.note("").apply { tag="alpha-plan-status" }
    private val planError=d25.note("").apply { tag="alpha-plan-input-error" }
    private val planRead=d25.action("Consultar calendario y proyección") {
        planInput { controller.consultPlan(YearMonth.parse(planMonth.text.toString())) }
    }.apply { tag="alpha-plan-consult" }
    private val planForecast=d25.note("Proyección no disponible.").apply { tag="alpha-plan-forecast" }
    private val planRows=column().apply { tag="alpha-plan-rows" }
    private val budgetCategory=field("Categoría del presupuesto","alpha-budget-category")
    private val budgetLimit=field("Límite ARS (0 es un límite explícito)","alpha-budget-limit",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val budgetResult=d25.note("Consultá una categoría.").apply{tag="alpha-budget-result"}
    private val protectionResult=d25.note("Consultá protección de dinero.").apply{tag="alpha-protection-result"}
    private val protectionRead=d25.action("Consultar protección"){planInput{controller.consultPlan(YearMonth.parse(planMonth.text.toString()))}}.apply{tag="alpha-protection-read"}
    private val floorAmount=field("Piso de ahorro ARS","alpha-floor-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val floorSet=d25.action("Revisar piso de ahorro"){planInput{controller.prepare(AlphaFinanceDraft.Floor(parseMinor(floorAmount.text.toString(),true)))}}.apply{tag="alpha-floor-set"}
    private val floorClear=d25.action("Quitar piso de ahorro"){planInput{controller.prepare(AlphaFinanceDraft.Floor(null))}}.apply{tag="alpha-floor-clear"}
    private val reserveLabel=field("Nombre de reserva","alpha-reserve-label")
    private val reserveAmount=field("Monto de reserva ARS","alpha-reserve-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val reserveCreate=d25.action("Revisar reserva"){planInput{controller.prepare(AlphaFinanceDraft.Reserve(reserveLabel.text.toString(),parseMinor(reserveAmount.text.toString(),false)))}}.apply{tag="alpha-reserve-create"}
    private val reserveSelection=spinner("alpha-reserve-selection",emptyList())
    private var reservationRows:List<FinanceReservation> = emptyList()
    private val reserveHistory=column().apply{tag="alpha-reserve-history"}
    private val reserveRelease=d25.action("Liberar reserva"){planInput{controller.prepare(AlphaFinanceDraft.Release(reservationRows[reserveSelection.selectedItemPosition].id))}}.apply{tag="alpha-reserve-release"}
    private val reserveAccount=spinner("alpha-reserve-account",emptyList())
    private val reserveApplyAmount=field("Importe aplicado ARS","alpha-reserve-apply-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val reserveDate=field("Fecha del gasto AAAA-MM-DD","alpha-reserve-date").apply{setText(LocalDate.now().toString())}
    private val reserveConcept=field("Concepto del gasto","alpha-reserve-concept")
    private val reserveCategory=field("Categoría del gasto","alpha-reserve-category")
    private val reserveApply=d25.action("Registrar gasto con reserva"){planInput{
        controller.prepare(AlphaFinanceDraft.ApplyReserve(reservationRows[reserveSelection.selectedItemPosition].id,
            payAccounts[reserveAccount.selectedItemPosition].accountId,parseMinor(reserveApplyAmount.text.toString(),false),
            LocalDate.parse(reserveDate.text.toString()),reserveConcept.text.toString(),reserveCategory.text.toString()))
    }}.apply{tag="alpha-reserve-apply"}
    private val reconciliationRows=column().apply{tag="alpha-reconciliation-rows"}
    private val reconciliationStatus=d25.note("Conciliación no disponible.").apply{tag="alpha-reconciliation-status"}
    private fun budgetKey():FinanceBudgetKey=FinanceBudgetKey(selectedMonth(),FinanceEntryCategory.of(budgetCategory.text.toString().trim()),FinanceCurrencyCode.of("ARS"))
    private val budgetRead=d25.action("Consultar presupuesto"){planInput{controller.consultPlan(YearMonth.parse(planMonth.text.toString()),budgetCategory.text.toString().trim())}}.apply{tag="alpha-budget-read"}
    private val budgetSet=d25.action("Revisar límite"){planInput{controller.prepare(AlphaFinanceDraft.Budget(budgetKey(),parseMinor(budgetLimit.text.toString(),true)))}}.apply{tag="alpha-budget-set"}
    private val budgetClear=d25.action("Quitar límite"){planInput{controller.prepare(AlphaFinanceDraft.Budget(budgetKey(),null))}}.apply{tag="alpha-budget-clear"}
    private val schedules=spinner("alpha-schedule-selection",emptyList())
    private val items=spinner("alpha-plan-selection",emptyList())
    private val payAccount=spinner("alpha-plan-payment-account",emptyList())
    private val scheduleTitle=field("Nombre del ingreso o gasto","alpha-schedule-title")
    private val scheduleDirection=spinner("alpha-schedule-direction",listOf("Gasto previsto","Ingreso previsto"))
    private val installment=field("Importe de calendario ARS","alpha-schedule-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val recurrence=spinner("alpha-schedule-recurrence",listOf("Una vez","Mensual"))
    private val count=field("Cantidad (vacío: mensual sin límite)","alpha-schedule-count",InputType.TYPE_CLASS_NUMBER)
    private val dueDate=field("Fecha exacta AAAA-MM-DD","alpha-plan-due").apply { setText(LocalDate.now().toString()) }
    private val planTitle=field("Nombre del vencimiento","alpha-plan-title")
    private val planDirection=spinner("alpha-plan-direction",listOf("Gasto previsto","Ingreso previsto"))
    private val plannedAmount=field("Importe previsto ARS","alpha-plan-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val paidAmount=field("Importe pagado o cobrado ARS","alpha-plan-payment-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val paidDate=field("Fecha del pago o cobro AAAA-MM-DD","alpha-plan-payment-date").apply { setText(LocalDate.now().toString()) }
    private val paidConcept=field("Concepto de pago o cobro","alpha-plan-payment-concept")
    private val paidCategory=field("Categoría","alpha-plan-payment-category")
    private val creditName=field("Nombre de línea de crédito","alpha-credit-name")
    private val creditLender=field("Acreedor","alpha-credit-lender")
    private val creditLimit=field("Límite ARS","alpha-credit-limit",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val creditCreate=d25.action("Crear línea de crédito"){planInput{
        controller.prepare(AlphaFinanceDraft.CreditLine(creditName.text.toString(),creditLender.text.toString(),parseMinor(creditLimit.text.toString(),false)))
    }}.apply{tag="alpha-credit-create"}
    private val creditSelection=spinner("alpha-credit-selection",emptyList())
    private var creditLines:List<FinanceCreditLine> = emptyList()
    private val creditRows=column().apply{tag="alpha-credit-rows"}
    private val financedTitle=field("Nombre de compra financiada","alpha-financed-title")
    private val financedCategory=field("Categoría","alpha-financed-category")
    private val financedAmount=field("Total financiado ARS","alpha-financed-amount",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val financedCount=field("Cantidad de cuotas","alpha-financed-count",InputType.TYPE_CLASS_NUMBER)
    private val financedDate=field("Primera cuota AAAA-MM-DD","alpha-financed-date").apply{setText(LocalDate.now().toString())}
    private val financedCreate=d25.action("Registrar compra financiada"){planInput{
        controller.prepare(AlphaFinanceDraft.FinancedPurchase(creditLines[creditSelection.selectedItemPosition].id,
            financedTitle.text.toString(),financedCategory.text.toString(),parseMinor(financedAmount.text.toString(),false),
            financedCount.text.toString().toInt(),LocalDate.parse(financedDate.text.toString())))
    }}.apply{tag="alpha-financed-create"}
    private val debtTitle=field("Nombre de la deuda","alpha-debt-title")
    private val debtCreditor=field("Acreedor","alpha-debt-creditor")
    private val debtPrincipal=field("Capital declarado ARS","alpha-debt-principal",InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val debtSelection=spinner("alpha-debt-selection",listOf("Sin deuda"))
    private var debtRows:List<FinanceCommitmentCreate.Debt> = emptyList()
    private fun selectedDebt():FinanceCommitmentId? {
        selectedMonth()
        val position=debtSelection.selectedItemPosition
        require(position in 0..debtRows.size)
        return if(position==0)null else debtRows[position-1].id
    }
    private var displayedMonth:YearMonth? = null
    private var scheduleRows:List<FinanceCalendarSchedule> = emptyList()
    private var itemRows:List<FinanceCalendarItem> = emptyList()
    private var payAccounts:List<FinanceAccountSnapshot> = emptyList()
    private fun planInput(action:()->Unit) {
        planError.text=""
        try { action() } catch (_:Exception) { planError.text="Revisá los datos, selección y vigencia del calendario." }
    }
    private fun planCommand(v:FinanceCommitmentCreate) = controller.prepare(AlphaFinanceDraft.Commitment(BetaFinanceCommitmentCommand.Create(v)))
    private fun planCommand(v:FinanceCommitmentLifecycle) = controller.prepare(AlphaFinanceDraft.Commitment(BetaFinanceCommitmentCommand.Lifecycle(v)))
    private fun direction(spinner:Spinner)=if(spinner.selectedItemPosition==1) FinanceEntryKind.INCOME else FinanceEntryKind.EXPENSE
    private fun kindText(kind:FinanceEntryKind)=if(kind==FinanceEntryKind.INCOME)"Ingreso previsto" else "Gasto previsto"
    private fun selectedMonth():YearMonth=YearMonth.parse(planMonth.text.toString()).also { require(it==displayedMonth) }
    private fun selectedSchedule()=scheduleRows[schedules.selectedItemPosition].also { selectedMonth() }
    private fun selectedItem()=itemRows[items.selectedItemPosition].also { selectedMonth() }
    private fun scheduleDefinition(id:FinanceCommitmentId, debtId:FinanceCommitmentId?): FinanceCommitmentCreate.Schedule {
        val r=if(recurrence.selectedItemPosition==0) FinanceScheduleRecurrence.ONCE else FinanceScheduleRecurrence.MONTHLY
        val n=if(r==FinanceScheduleRecurrence.ONCE) 1 else count.text.toString().trim().takeIf{it.isNotEmpty()}?.toInt()
        return FinanceCommitmentCreate.Schedule(id,debtId,FinanceCurrencyCode.of("ARS"),
            parseMinor(installment.text.toString(),false),selectedMonth(),r,n,System.currentTimeMillis(),scheduleTitle.text.toString().trim(),direction(scheduleDirection))
    }
    private val debtCreate=d25.action("Declarar deuda") {
        planInput {
            selectedMonth()
            planCommand(FinanceCommitmentCreate.Debt(FinanceCommitmentId("alpha-debt-"+UUID.randomUUID()),
                debtTitle.text.toString().trim(),debtCreditor.text.toString().trim(),FinanceCurrencyCode.of("ARS"),
                parseMinor(debtPrincipal.text.toString(),false),System.currentTimeMillis()))
        }
    }.apply { tag="alpha-debt-create" }
    private val scheduleCreate=d25.action("Crear calendario") {
        planInput { planCommand(scheduleDefinition(FinanceCommitmentId("alpha-schedule-"+UUID.randomUUID()),selectedDebt())) }
    }.apply { tag="alpha-schedule-create" }
    private val scheduleEdit=d25.action("Modificar calendario seleccionado") {
        planInput { val old=selectedSchedule();val next=scheduleDefinition(old.definition.id,old.definition.debtId);require(next.direction==old.definition.direction);planCommand(FinanceCommitmentLifecycle.Edit(next,old.version)) }
    }.apply { tag="alpha-schedule-update" }
    private val scheduleActive=d25.action("Pausar / reactivar calendario") {
        planInput { val old=selectedSchedule();planCommand(FinanceCommitmentLifecycle.SetActive(old.definition.id,old.version,!old.active,System.currentTimeMillis())) }
    }.apply { tag="alpha-schedule-active" }
    private val scheduleRetire=d25.action("Retirar calendario sin historial") {
        planInput { val old=selectedSchedule();planCommand(FinanceCommitmentLifecycle.Retire(old.definition.id,old.version,System.currentTimeMillis())) }
    }.apply { tag="alpha-schedule-retire" }
    private val planCreate=d25.action("Crear vencimiento manual") {
        planInput {
            val due=LocalDate.parse(dueDate.text.toString())
            require(YearMonth.from(due)==selectedMonth())
            planCommand(FinanceCommitmentCreate.PlanItem(FinanceCommitmentId("alpha-plan-"+UUID.randomUUID()),null,selectedDebt(),
                YearMonth.from(due),1,due,FinanceCurrencyCode.of("ARS"),parseMinor(plannedAmount.text.toString(),false),System.currentTimeMillis(),planTitle.text.toString().trim(),direction(planDirection)))
        }
    }.apply { tag="alpha-plan-create" }
    private val planMaterialize=d25.action("Asignar fecha exacta a cuota") {
        planInput {
            val old=selectedSchedule();val due=LocalDate.parse(dueDate.text.toString());val month=YearMonth.from(due)
            require(month==selectedMonth())
            val ordinal=Math.toIntExact(ChronoUnit.MONTHS.between(old.definition.startPeriod,month)+1L)
            planCommand(FinanceCommitmentCreate.PlanItem(null,FinanceCommitmentCreate.ScheduleReference(old.definition.id,old.version),old.definition.debtId,
                month,ordinal,due,FinanceCurrencyCode.of("ARS"),old.definition.installmentMinor,System.currentTimeMillis(),checkNotNull(old.definition.title),old.definition.direction))
        }
    }.apply { tag="alpha-plan-materialize" }
    private val planCancel=d25.action("Cancelar vencimiento sin pagos") {
        planInput { planCommand(FinanceCommitmentLifecycle.Cancel(selectedItem().id,System.currentTimeMillis())) }
    }.apply { tag="alpha-plan-cancel" }
    private val planPayment=d25.action("Registrar pago / cobro local") {
        planInput {
            controller.prepare(AlphaFinanceDraft.Payment(selectedItem(),payAccounts[payAccount.selectedItemPosition].accountId,
                parseMinor(paidAmount.text.toString(),false),LocalDate.parse(paidDate.text.toString()),
                paidConcept.text.toString(),paidCategory.text.toString()))
        }
    }.apply { tag="alpha-plan-pay" }
    val plan=column().apply {
        tag="alpha-manual-plan"
        addView(d25.note("Calendario de ingresos y gastos previstos. Lo esperado no es saldo real."))
        addView(planMonth);addView(planRead);addView(planStatus);addView(planForecast);addView(planRows)
        addView(d25.note("Presupuesto por categoría y mes"))
        addView(budgetCategory);addView(budgetLimit);addView(budgetRead);addView(budgetSet);addView(budgetClear);addView(budgetResult)
        addView(d25.note("Protección de dinero · piso y reservas independientes"))
        addView(protectionRead);addView(protectionResult);addView(floorAmount);addView(floorSet);addView(floorClear)
        addView(reserveLabel);addView(reserveAmount);addView(reserveCreate);addView(reserveSelection);addView(reserveRelease)
        addView(reserveAccount);addView(reserveApplyAmount);addView(reserveDate);addView(reserveConcept);addView(reserveCategory);addView(reserveApply)
        addView(reserveHistory)
        addView(d25.note("Conciliación: previstos y realizados"))
        addView(reconciliationStatus);addView(reconciliationRows)
        addView(d25.note("Deudas locales. Declarar capital no mueve dinero; registrá las cuotas aparte."))
        addView(debtTitle);addView(debtCreditor);addView(debtPrincipal);addView(debtCreate)
        addView(d25.note("Líneas de crédito y compras financiadas · no son dinero disponible."))
        addView(creditName);addView(creditLender);addView(creditLimit);addView(creditCreate);addView(creditRows)
        addView(creditSelection);addView(financedTitle);addView(financedCategory);addView(financedAmount);addView(financedCount);addView(financedDate);addView(financedCreate)

        addView(d25.note("Vincular una deuda existente al nuevo calendario o vencimiento (opcional)."))
        addView(debtSelection)
        addView(d25.note("Calendario mensual sin día exacto hasta asignar fecha a una cuota."))
        addView(schedules);addView(scheduleTitle);addView(scheduleDirection);addView(installment);addView(recurrence);addView(count)
        addView(scheduleCreate);addView(scheduleEdit);addView(scheduleActive);addView(scheduleRetire)
        addView(d25.note("Vencimiento con fecha exacta"))
        addView(planTitle);addView(planDirection);addView(dueDate);addView(plannedAmount);addView(planCreate);addView(planMaterialize)
        addView(items);addView(planCancel)
        addView(d25.note("Registrar pago o cobro realizado. No envía ni solicita dinero."))
        addView(payAccount);addView(paidAmount);addView(paidDate);addView(paidConcept);addView(paidCategory);addView(planPayment)
        addView(planError);addView(planReview.view)
    }
    private fun money(v:Long?)=v?.let { "ARS "+BigDecimal.valueOf(it,2).toPlainString() } ?: "No disponible"
    private fun debtLabel(id:FinanceCommitmentId?)=id?.let { key -> debtRows.singleOrNull{it.id==key}?.title ?: key.value } ?: "Sin deuda"
    private fun renderPlan(state:AlphaFinanceUiState) {
        planStatus.text=state.status
        val product=state.product
        displayedMonth=product?.query?.from
        val newDebts=product?.calendar?.debts.orEmpty()
        if(debtRows!=newDebts) {
            val old=debtRows.getOrNull(debtSelection.selectedItemPosition-1)?.id
            debtRows=newDebts
            setChoices(debtSelection,listOf("Sin deuda")+debtRows.map{it.title+" · "+it.creditor+" · capital "+money(it.principalMinor)})
            val i=debtRows.indexOfFirst{it.id==old};debtSelection.setSelection(if(i>=0)i+1 else 0)
        }
        val newSchedules=product?.calendar?.schedules.orEmpty()
        val newItems=product?.calendar?.items.orEmpty()
        val newAccounts=state.snapshot?.accounts.orEmpty().filter{it.currency.value=="ARS"}
        if(scheduleRows!=newSchedules) {
            val old=scheduleRows.getOrNull(schedules.selectedItemPosition)?.definition?.id
            scheduleRows=newSchedules
            setChoices(schedules,scheduleRows.map{(it.definition.title ?: it.definition.id.value)+" · "+kindText(it.definition.direction)+" · "+money(it.definition.installmentMinor)+" · v"+it.version+" · "+(if(it.active)"Activo" else "Pausado")+" · "+debtLabel(it.definition.debtId)})
            val i=scheduleRows.indexOfFirst{it.definition.id==old};if(i>=0)schedules.setSelection(i)
        }
        if(itemRows!=newItems) {
            val old=itemRows.getOrNull(items.selectedItemPosition)?.id
            itemRows=newItems
            setChoices(items,itemRows.map{(it.title ?: it.id.value)+" · "+kindText(it.direction)+" · "+it.dueDate+" · "+it.state.name+" · resta "+money(it.outstandingMinor)+" · "+debtLabel(it.debtId)})
            val i=itemRows.indexOfFirst{it.id==old};if(i>=0)items.setSelection(i)
        }
        if(payAccounts!=newAccounts){payAccounts=newAccounts;setChoices(payAccount,payAccounts.map{it.displayName.value});setChoices(reserveAccount,payAccounts.map{it.displayName.value})}
        val enabled=!state.busy && state.preview==null && product!=null && state.snapshot!=null
        planRead.isEnabled=!state.busy
        budgetRead.isEnabled=!state.busy
        budgetSet.isEnabled=enabled;budgetClear.isEnabled=enabled
        val budget=product?.budget
        budgetResult.text=if(budget==null) "Consultá una categoría." else
            "${product?.query?.from} · ${product?.query?.budgetKey?.category?.value} · límite "+(budget.limitMinor?.let(::money)?:"Sin límite")+
            " · gasto "+money(budget.actualSpentMinor)+" · gastos previstos sin categoría "+money(budget.uncategorizedCommitmentsMinor)+
            " · disponible presupuestario "+money(budget.estimatedAvailableMinor)+" · "+budget.coverage.name
        val credit=product?.credit
        val lines=credit?.lines.orEmpty()
        if(creditLines!=lines){
            val old=creditLines.getOrNull(creditSelection.selectedItemPosition)?.id
            creditLines=lines;setChoices(creditSelection,lines.map{it.title+" · disponible "+money(it.availableMinor)})
            val i=lines.indexOfFirst{it.id==old};if(i>=0)creditSelection.setSelection(i)
        }
        creditCreate.isEnabled=enabled&&credit!=null
        financedCreate.isEnabled=enabled&&credit!=null&&lines.isNotEmpty()
        creditRows.removeAllViews()
        if(credit==null)creditRows.addView(d25.note("Crédito no disponible."))
        credit?.lines?.forEach{l->creditRows.addView(d25.note(l.title+" · límite "+money(l.limitMinor)+" · utilizado "+money(l.usedMinor)+" · disponible "+money(l.availableMinor)))}
        credit?.purchases?.forEach{v->creditRows.addView(d25.note(v.title+" · financiado "+money(v.principalMinor)+" · pagado "+money(v.paidMinor)+" · pendiente "+money(v.outstandingMinor)))}
        val protection=product?.protection
        val active=protection?.reservations?.filter{it.state=="ACTIVE"}.orEmpty()
        if(reservationRows!=active){
            val old=reservationRows.getOrNull(reserveSelection.selectedItemPosition)?.id
            reservationRows=active;setChoices(reserveSelection,active.map{it.label+" · resta "+money(it.remainingMinor)})
            val i=active.indexOfFirst{it.id==old};if(i>=0)reserveSelection.setSelection(i)
        }
        val protectEnabled=enabled&&protection!=null
        protectionRead.isEnabled=!state.busy
        floorSet.isEnabled=protectEnabled;floorClear.isEnabled=protectEnabled&&protection?.floorMinor!=null
        reserveCreate.isEnabled=protectEnabled&&protection?.availableMinor!=null
        reserveRelease.isEnabled=protectEnabled&&active.isNotEmpty()
        reserveApply.isEnabled=protectEnabled&&active.isNotEmpty()&&payAccounts.isNotEmpty()
        protectionResult.text=if(protection==null)"Protección no disponible." else
            "Libre básico 30 días "+money(protection.basicFreeMinor)+" · piso "+(protection.floorMinor?.let(::money)?:"Sin piso")+
            " · capacidad segura "+money(protection.availableMinor)+" · margen "+money(protection.headroomMinor)+" · faltante "+money(protection.shortfallMinor)
        reserveHistory.removeAllViews()
        protection?.reservations?.forEach{row->reserveHistory.addView(d25.note(row.label+" · reservado "+money(row.originalMinor)+" · resta "+money(row.remainingMinor)+" · "+row.state))}
        reconciliationRows.removeAllViews()
        val reconciliation=product?.reconciliation
        reconciliationStatus.text=if(reconciliation==null)"Conciliación no disponible." else
            "${reconciliation.month} · "+(if(reconciliation.complete)"Completa" else "Parcial")+
            " · ${reconciliation.rows.size} previsiones · ${reconciliation.unlinkedActual.size} movimientos sin vínculo"
        reconciliation?.rows?.forEach { row ->
            reconciliationRows.addView(d25.note((row.title?:row.identity)+" · "+kindText(row.direction)+
                " · previsto "+money(row.expectedMinor)+" · confirmado "+money(row.confirmedMinor)+
                " · pendiente "+money(row.outstandingMinor)+" · vínculos "+row.linkedEntryIds.size+
                if(row.materialized)"" else " · calendario sin fecha exacta"))
        }
        reconciliation?.unlinkedActual?.forEach { row ->
            reconciliationRows.addView(d25.note("Sin vínculo · "+row.concept.value+" · "+money(row.amountMinor)+" · "+row.kind.name))
        }
        listOf(debtCreate,scheduleCreate,planCreate).forEach{it.isEnabled=enabled}
        debtSelection.isEnabled=enabled
        listOf(scheduleEdit,scheduleActive,scheduleRetire,planMaterialize).forEach{it.isEnabled=enabled&&scheduleRows.isNotEmpty()}
        planCancel.isEnabled=enabled&&itemRows.isNotEmpty()
        planPayment.isEnabled=enabled&&itemRows.isNotEmpty()&&payAccounts.isNotEmpty()
        planRows.removeAllViews()
        val close=product?.monthClose
        planForecast.text=if(close==null) "Proyección no disponible." else
            "${close.period} · cierre estimado (ingresos y gastos previstos): "+money(close.valueMinor)+" · "+close.coverage.name
        if(product!=null) {
            debtRows.forEach { d -> planRows.addView(d25.note("Deuda "+d.title+" · "+d.creditor+" · capital declarado "+money(d.principalMinor))) }
            scheduleRows.forEach{r->planRows.addView(d25.note("Calendario "+(r.definition.title ?: r.definition.id.value)+" · "+kindText(r.definition.direction)+" · "+money(r.definition.installmentMinor)+" · "+(if(r.active)"Activo" else "Pausado")+" · "+debtLabel(r.definition.debtId)))}
            itemRows.forEach{r->planRows.addView(d25.note("Vencimiento "+(r.title ?: r.id.value)+" · "+kindText(r.direction)+" · "+r.dueDate+" · previsto "+money(r.expectedMinor)+" · registrado "+money(r.paidMinor)+" · resta "+money(r.outstandingMinor)+" · "+r.state.name+" · "+debtLabel(r.debtId)))}
        }
    }
    fun render(state: AlphaFinanceUiState) {
        renderPlan(state)
        accountStatus.text=state.status; entryStatus.text=state.status
        val before=snapshot?.accounts?.map { it.accountId }
        snapshot=state.snapshot
        if(before!=state.snapshot?.accounts?.map { it.accountId }) {
            val names=state.snapshot?.accounts?.filter{it.currency.value=="ARS"}?.map { it.displayName.value }.orEmpty()
            val fxNames=state.snapshot?.accounts?.map{it.displayName.value+" · "+it.currency.value}.orEmpty()
            setChoices(fxFrom,fxNames);setChoices(fxTo,fxNames)
            setChoices(from,names); setChoices(to,names)
        }
        val enabled=!state.busy && state.preview==null && state.snapshot!=null
        accountButton.isEnabled=enabled
        entryButton.isEnabled=enabled && state.snapshot!!.accounts.any{it.currency.value=="ARS"}
        currency.visibility=if(state.fxEnabled)View.VISIBLE else View.GONE
        if(!state.fxEnabled)currency.setSelection(0)
        fxPanel.visibility=if(state.fxEnabled)View.VISIBLE else View.GONE
        fxButton.isEnabled=enabled && state.fxEnabled && state.snapshot!!.accounts.map{it.currency.value}.toSet()==setOf("ARS","USD")
        listOf(accountReview,movementReview,planReview).forEach { panel ->
            val pending=state.preview
            panel.view.visibility=if(pending!=null) View.VISIBLE else View.GONE
            panel.text.text=pending?.text.orEmpty()
            val confirmable=pending?.state in setOf(ConversationPlanReviewState.PENDING,ConversationPlanReviewState.APPROVED)
            panel.confirm.isEnabled=!state.busy && confirmable
            panel.discard.isEnabled=!state.busy && confirmable
            panel.recover.isEnabled=!state.busy && pending!=null
        }
    }
    companion object {
        internal fun parseMinor(raw: String, allowZero: Boolean): Long {
            val canonical=raw.trim().replace(',','.')
            require(canonical.matches(Regex("[0-9]{1,16}(\\.[0-9]{1,2})?")))
            val value=BigDecimal(canonical).movePointRight(2).longValueExact()
            require(if(allowZero) value>=0 else value>0)
            return value
        }
    }
}
