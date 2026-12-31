package ar.com.faro.v5.app

import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.store.reality.BetaFinanceCommitmentCommand
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Untrusted model output is only a suggestion. Existing Finance owns all values,
 * dependencies, review, confirmation, Apply and receipt. No ledger content is
 * ever put into the model request. */
internal class FaroV5PrivateAlphaFinanceChatBridge(private val finance:FaroV5PrivateAlphaFinanceController) {
    data class Proposal(val draft:AlphaFinanceDraft,val revision:Long,val turn:String,val summary:String)
    sealed interface Answer {
        data class Text(val text:String):Answer
        data class Suggested(val proposal:Proposal):Answer
    }
    private fun money(minor:Long?) = minor?.let { BigDecimal.valueOf(it,2).toPlainString() } ?: "no disponible"
    private fun parse(raw:String):JsonObject? = runCatching {
        require(raw.length<=8192);Json.parseToJsonElement(raw) as JsonObject
    }.getOrNull()
    private fun JsonObject.field(key:String):String {
        val v=get(key) as? JsonPrimitive ?: error("missing")
        require(v.isString)
        return v.content.trim().also { require(it.isNotEmpty() && it.length<=160 && it.none(Char::isISOControl)) }
    }
    private fun JsonObject.keysExactly(vararg extra:String) { require(keys==setOf("type","op",*extra)) }
    private fun JsonObject.amount(key:String):Long {
        val raw=field(key);require(raw.matches(Regex("[0-9]{1,12}(\\.[0-9]{1,2})?")))
        return BigDecimal(raw).movePointRight(2).longValueExact()
    }
    private fun JsonObject.date(key:String="date")=LocalDate.parse(field(key))
    private fun JsonObject.month()=if(containsKey("month")) YearMonth.parse(field("month")) else YearMonth.now()
    private fun account(s:FinanceSnapshot,name:String):FinanceAccountId =
        s.accounts.single { it.displayName.value.equals(name,true) || it.accountId.value==name }.accountId
    private fun direction(obj:JsonObject)=FinanceEntryKind.valueOf(obj.field("direction").uppercase())
    fun evaluate(raw:String,turn:String):Answer {
        val obj=parse(raw) ?: return Answer.Text(if(raw.trim().startsWith("{")) "No pude interpretar la respuesta. Revisá la consulta." else raw)
        return try {
            when(obj.field("type")) {
                "finance.query" -> query(obj)
                "finance.propose" -> proposal(obj,turn)
                else -> Answer.Text("La operación solicitada no está disponible desde Chat.")
            }
        } catch (_:Exception) { Answer.Text("Faltan datos, hay una ambigüedad o la información local no está disponible. No se registró nada.") }
    }
    private fun query(o:JsonObject):Answer {
        require(o.keys.all { it in setOf("type","kind","month","category") })
        val month=o.month();val category=if(o.containsKey("category"))o.field("category") else null
        val st=finance.inspectForChat(month,category);val snap=checkNotNull(st.snapshot);val p=checkNotNull(st.product)
        val text=when(o.field("kind")) {
            "summary" -> {
                val d=p.dashboard.projection.days.single { it.date==p.dashboard.projection.today }
                "Finanzas local · "+month+"\nSaldo ARS: "+money(d.balance.minor)+"\nDisponible ARS: "+money(d.free.minor)+
                    "\nCierre previsto ARS: "+money(p.monthClose?.valueMinor)
            }
            "movements" -> snap.entries.filter { YearMonth.from(java.time.Instant.ofEpochMilli(it.effectiveAtEpochMillis).atZone(ZoneId.systemDefault()))==month }
                .sortedByDescending { it.effectiveAtEpochMillis }.take(30).joinToString("\n","Movimientos locales · $month (hasta 30)\n") {
                    it.kind.name+" "+it.currency.value+" "+money(it.amountMinor)+" · "+it.concept.value }
            "plan" -> p.calendar.items.sortedBy { it.dueDate }.take(30).joinToString("\n","Calendario local · $month (hasta 30)\n") {
                it.dueDate.toString()+" · "+(it.title?:"Compromiso")+" · ARS "+money(it.outstandingMinor) }
            "budget" -> if(category==null) "¿Qué categoría querés consultar?" else
                "Presupuesto local · $month · $category\n"+(p.budget?.let { "Límite ARS: "+money(it.limitMinor) } ?: "No disponible.")
            else -> "Consulta financiera no disponible."
        }
        return Answer.Text(text)
    }
    private fun proposal(o:JsonObject,turn:String):Answer {
        val op=o.field("op")
        val month=when(op) {
            "budget","schedule" -> o.month()
            "plan_item" -> YearMonth.from(o.date())
            else -> YearMonth.now()
        }
        val cat=if(op=="budget") o.field("category") else null
        val st=finance.inspectForChat(month,cat);check(st.preview==null)
        val s=checkNotNull(st.snapshot);val p=checkNotNull(st.product)
        fun a(k:String)=account(s,o.field(k))
        val ars=FinanceCurrencyCode.of("ARS")
        val draft=when(op) {
            "account" -> { o.keysExactly("name","nature","opening","currency");AlphaFinanceDraft.Account(o.field("name"),
                FinanceAccountNature.valueOf(o.field("nature").uppercase()),o.amount("opening"),FinanceCurrencyCode.of(o.field("currency"))) }
            "income","expense" -> {o.keysExactly("account","amount","date","concept","category");AlphaFinanceDraft.Entry(a("account"),
                if(op=="income")FinanceEntryKind.INCOME else FinanceEntryKind.EXPENSE,o.amount("amount"),o.date(),o.field("concept"),o.field("category")) }
            "transfer" -> {o.keysExactly("from","to","amount","date","concept");AlphaFinanceDraft.Transfer(a("from"),a("to"),o.amount("amount"),o.date(),o.field("concept"))}
            "fx" -> {o.keysExactly("from","to","debit","credit","date","concept");AlphaFinanceDraft.Fx(a("from"),a("to"),o.amount("debit"),o.amount("credit"),o.date(),o.field("concept"))}
            "budget" -> {o.keysExactly("month","category","amount");AlphaFinanceDraft.Budget(FinanceBudgetKey(month,FinanceEntryCategory.of(checkNotNull(cat)),ars),o.amount("amount"))}
            "reserve" -> {o.keysExactly("label","amount");AlphaFinanceDraft.Reserve(o.field("label"),o.amount("amount"))}
            "floor" -> {o.keysExactly("amount");AlphaFinanceDraft.Floor(o.amount("amount"))}
            "release" -> {o.keysExactly("id");AlphaFinanceDraft.Release(o.field("id"))}
            "apply_reserve" -> {o.keysExactly("id","account","amount","date","concept","category");AlphaFinanceDraft.ApplyReserve(o.field("id"),a("account"),o.amount("amount"),o.date(),o.field("concept"),o.field("category"))}
            "credit_line" -> {o.keysExactly("name","creditor","amount");AlphaFinanceDraft.CreditLine(o.field("name"),o.field("creditor"),o.amount("amount"))}
            "financed_purchase" -> {o.keysExactly("line","title","category","amount","installments","date");AlphaFinanceDraft.FinancedPurchase(o.field("line"),o.field("title"),o.field("category"),o.amount("amount"),o.field("installments").toInt(),o.date())}
            "debt" -> {o.keysExactly("title","creditor","amount");AlphaFinanceDraft.Commitment(BetaFinanceCommitmentCommand.Create(
                FinanceCommitmentCreate.Debt(FinanceCommitmentId("alpha-debt-"+java.util.UUID.randomUUID()),o.field("title"),o.field("creditor"),ars,o.amount("amount"),System.currentTimeMillis())))}
            "plan_item" -> {o.keysExactly("title","direction","amount","date");AlphaFinanceDraft.Commitment(BetaFinanceCommitmentCommand.Create(
                FinanceCommitmentCreate.PlanItem(FinanceCommitmentId("alpha-plan-"+java.util.UUID.randomUUID()),null,null,month,1,o.date(),ars,o.amount("amount"),System.currentTimeMillis(),o.field("title"),direction(o))))}
            "schedule" -> {o.keysExactly("title","direction","amount","month","count");AlphaFinanceDraft.Commitment(BetaFinanceCommitmentCommand.Create(
                FinanceCommitmentCreate.Schedule(FinanceCommitmentId("alpha-schedule-"+java.util.UUID.randomUUID()),null,ars,o.amount("amount"),month,
                    FinanceScheduleRecurrence.MONTHLY,o.field("count").toInt(),System.currentTimeMillis(),o.field("title"),direction(o))))}
            "payment" -> {o.keysExactly("item","account","amount","date","concept","category");AlphaFinanceDraft.Payment(p.calendar.items.single { it.id.value==o.field("item") || it.title==o.field("item") },a("account"),o.amount("amount"),o.date(),o.field("concept"),o.field("category"))}
            else -> return Answer.Text("Esa operación todavía no está conectada desde Chat. No se registró nada.")
        }
        val summary=o.entries.filter { it.key !in setOf("type","op") }.joinToString(" · ") { it.key+": "+(it.value as JsonPrimitive).content }
        return Answer.Suggested(Proposal(draft,s.revision,turn,"Propuesta de "+op+": "+summary+". Revisala antes de preparar."))
    }
}
