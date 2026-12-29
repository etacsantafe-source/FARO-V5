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
    private val opening=field("Saldo inicial ARS", "alpha-account-opening", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
    private val natures=FinanceAccountNature.entries
    private val nature=spinner("alpha-account-nature",listOf("Efectivo","Banco","Billetera","Inversión registrada","Otra"))
    private val accountButton=d25.action("Revisar cuenta") {
        performInput {
            controller.prepare(AlphaFinanceDraft.Account(accountName.text.toString(),natures[nature.selectedItemPosition],
                parseMinor(opening.text.toString(),allowZero=true)))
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
            val accounts=checkNotNull(snapshot).accounts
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
    private val movementReview=reviewPanel("alpha-entry-pending")
    val accounts=column().apply {
        tag="alpha-manual-accounts"
        addView(d25.note("Crear cuenta manual en ARS"))
        addView(accountName); addView(nature); addView(opening); addView(accountButton); addView(accountError)
        addView(accountStatus); addView(accountReview.view)
    }
    val movements=column().apply {
        tag="alpha-manual-movements"
        addView(d25.note("Registrá un ingreso, gasto o transferencia interna. No envía dinero."))
        addView(kind); addView(d25.note("Cuenta de origen o del movimiento")); addView(from)
        addView(d25.note("Cuenta destino (solo transferencia)")); addView(to)
        addView(amount); addView(date); addView(concept); addView(category); addView(entryButton); addView(entryError)
        addView(entryStatus); addView(movementReview.view)
    }
    fun render(state: AlphaFinanceUiState) {
        accountStatus.text=state.status; entryStatus.text=state.status
        val before=snapshot?.accounts?.map { it.accountId }
        snapshot=state.snapshot
        if(before!=state.snapshot?.accounts?.map { it.accountId }) {
            val names=state.snapshot?.accounts?.map { it.displayName.value }.orEmpty()
            setChoices(from,names); setChoices(to,names)
        }
        val enabled=!state.busy && state.preview==null && state.snapshot!=null
        accountButton.isEnabled=enabled
        entryButton.isEnabled=enabled && state.snapshot!!.accounts.isNotEmpty()
        listOf(accountReview,movementReview).forEach { panel ->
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
