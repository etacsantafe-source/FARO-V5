package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.surface.*
import ar.com.faro.v5.owner.matters.api.MatterStatus
import ar.com.faro.v5.owner.objectives.api.ObjectiveStatus
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentState
import java.time.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Independent, expiring foreground tickets. The projected list never supplies authority. */
internal class FaroV5ProductAgendaReadController(
    private val context: Context, private val executor: Executor,
    private val foregroundGesture: () -> Boolean, private val hostLive: () -> Boolean,
) : FaroV5AgendaReadPort, AutoCloseable {
    private class Ticket(val source: FaroV5AgendaSource, val week: LocalDate, val zone: ZoneId,
        val created: Long, val cut: Long)
    private class Observation(val page: FaroV5AgendaPage, val verify: () -> Boolean)
    private val main = Handler(Looper.getMainLooper())
    private val tickets = ConcurrentHashMap<FaroV5AgendaSource, Ticket>()
    private val mutable = MutableStateFlow<Map<FaroV5AgendaSource, FaroV5AgendaReadState>>(emptyMap())
    override val state = mutable.asStateFlow()
    @Volatile private var activeWeek: LocalDate? = null
    @Volatile private var closed = false
    private fun requireMain() = check(Looper.myLooper() == Looper.getMainLooper())
    private fun live(t: Ticket) = !closed && activeWeek == t.week && tickets[t.source] === t &&
        hostLive() && ZoneId.systemDefault() == t.zone &&
        SystemClock.elapsedRealtime() - t.created in 0L until 30_000L
    private fun set(source: FaroV5AgendaSource, value: FaroV5AgendaReadState) {
        requireMain(); mutable.value = mutable.value + (source to value)
    }
    override fun enter(week: LocalDate) {
        requireMain(); require(week.dayOfWeek == DayOfWeek.MONDAY)
        if (!closed && activeWeek != week) { tickets.clear(); mutable.value = emptyMap(); activeWeek = week }
    }
    override fun leave() { requireMain(); activeWeek = null; tickets.clear(); mutable.value = emptyMap() }
    override fun revoke(source: FaroV5AgendaSource) {
        requireMain(); tickets.remove(source)
        if (activeWeek != null) set(source,FaroV5AgendaReadState.Revoked)
    }
    override fun revokeAll() {
        requireMain(); tickets.clear()
        mutable.value = mutable.value.mapValues { FaroV5AgendaReadState.Revoked }
    }
    override fun close() { requireMain(); closed = true; leave() }
    override fun consult(source: FaroV5AgendaSource, week: LocalDate) {
        requireMain()
        if (closed || activeWeek != week || !foregroundGesture() || !hostLive()) { revoke(source); return }
        val t=Ticket(source,week,ZoneId.systemDefault(),SystemClock.elapsedRealtime(),System.currentTimeMillis())
        tickets[source]=t; set(source,FaroV5AgendaReadState.Loading)
        main.postDelayed({ if (tickets[source] === t) revoke(source) },30_000L)
        try {
            executor.execute {
                val result=runCatching { if(live(t)) read(t) else null }.getOrNull()
                val ok=result!=null && live(t) && runCatching { result.verify() }.getOrDefault(false)
                main.post {
                    if(tickets[source] !== t) return@post
                    if(!live(t) || !foregroundGesture()) revoke(source)
                    else if(!ok || result==null) { tickets.remove(source,t); set(source,FaroV5AgendaReadState.Unavailable) }
                    else { set(source,FaroV5AgendaReadState.Ready(result.page)); recheck(t,result) }
                }
            }
        } catch (_: RejectedExecutionException) { revoke(source) }
    }
    private fun recheck(t: Ticket, observation: Observation) {
        main.postDelayed({
            if(tickets[t.source] !== t) return@postDelayed
            if(!live(t) || !foregroundGesture()) { revoke(t.source); return@postDelayed }
            val done=AtomicBoolean(false)
            main.postDelayed({ if(tickets[t.source] === t && !done.get()) revoke(t.source) },4_000L)
            try {
                executor.execute {
                    val ok=live(t) && runCatching { observation.verify() }.getOrDefault(false)
                    main.post {
                        done.set(true)
                        if(tickets[t.source] !== t) return@post
                        if(!ok || !live(t) || !foregroundGesture()) revoke(t.source) else recheck(t,observation)
                    }
                }
            } catch (_: RejectedExecutionException) { revoke(t.source) }
        },2_000L)
    }
    private fun days(t: Ticket)=(0L..6L).map { t.week.plusDays(it) }.toSet()
    private fun row(t: Ticket,id: String,date: LocalDate,title: String,status: String,
        priority: FaroV5AgendaPriority=FaroV5AgendaPriority.NONE,time: LocalTime?=null) =
        FaroV5AgendaOccurrence(t.source,id,date,time,title,status,priority)
    private fun page(t: Ticket,covered: Set<LocalDate>,scope: String,rows: List<FaroV5AgendaOccurrence>,
        verify: () -> Boolean)=Observation(FaroV5AgendaPage(t.source,t.week,covered,scope,
        rows.filter { it.date in covered }.distinct()),verify)
    private fun read(t: Ticket): Observation? {
        val current={live(t)}
        return when(t.source) {
            FaroV5AgendaSource.MATTER -> {
                val snap=FaroV5ProductMatterSyntheticEnrollment.readAgendaDetails(context,current) ?: return null
                val rows=snap.rows.flatMap { selected ->
                    val r=selected.record
                    if(r.status==MatterStatus.RESOLVED || r.status==MatterStatus.ARCHIVED) emptyList()
                    else {
                        val priority=if(selected.priorityRecorded) FaroV5AgendaPriority.valueOf(r.details.priority.name)
                            else FaroV5AgendaPriority.UNKNOWN
                        buildList {
                            r.dueAtEpochMillis?.let {
                                val (date,time)=faroAgendaTimedDate(it,t.zone)
                                add(row(t,"matter-${r.id.value}-due",date,r.title.value,"Vencimiento registrado",priority,time))
                            }
                            r.details.reviewDate?.let { add(row(t,"matter-${r.id.value}-review",it,r.title.value,"Revisión registrada",priority)) }
                        }
                    }
                }
                page(t,days(t),"Alcance: 6 asuntos DEV autorizados",rows) {
                    FaroV5ProductMatterSyntheticEnrollment.verifyAgendaDetails(context,snap,current)
                }
            }
            FaroV5AgendaSource.OBJECTIVE -> {
                val snap=FaroV5ProductObjectiveSyntheticEnrollment.readAgendaDetails(context,current) ?: return null
                val r=snap.record
                val rows=if(r.status==ObjectiveStatus.COMPLETED || r.status==ObjectiveStatus.ARCHIVED) emptyList()
                else {
                    val priority=if(snap.detailsRecorded) FaroV5AgendaPriority.valueOf(r.details.priority.name)
                        else FaroV5AgendaPriority.UNKNOWN
                    buildList {
                        r.details.dueDate?.let { add(row(t,"objective-${r.id.value}-due",it,r.title.value,"Fecha objetivo registrada",priority)) }
                        for(step in r.details.plan.steps.filterNot { it.done }) {
                            step.dueDate?.let { add(row(t,"objective-${r.id.value}-step-${step.id}",it,step.title,"Paso pendiente",priority)) }
                        }
                    }
                }
                page(t,days(t),"Alcance: 1 objetivo DEV y sus pasos",rows) {
                    FaroV5ProductObjectiveSyntheticEnrollment.verifyAgendaDetails(context,snap,current)
                }
            }
            FaroV5AgendaSource.KITCHEN -> {
                val start=Instant.ofEpochMilli(t.cut).atZone(ZoneOffset.UTC).toLocalDate()
                val covered=days(t).filter { !it.isBefore(start) && !it.isAfter(start.plusDays(6)) }.toSet()
                val original=FaroV5ProductKitchenSyntheticRead.readAgendaPlan(context,t.cut,true,current) ?: return null
                val rows=original.menus.map { row(t,"menu-${it.mealRef}",LocalDate.ofEpochDay(it.day),it.title,"Planificado") }
                page(t,covered,"Alcance: Cocina DEV $start a ${start.plusDays(6)} (UTC)",rows) {
                    FaroV5ProductKitchenSyntheticRead.readAgendaPlan(context,t.cut,false,current)==original && current()
                }
            }
            FaroV5AgendaSource.FINANCE -> {
                val original=FaroV5ProductFinanceSyntheticRead.readAgendaObligation(context,t.zone,t.cut,true,current) ?: return null
                val covered=days(t).filter { YearMonth.from(it)==original.period }.toSet()
                val item=original.item
                val rows=if(item==null || item.state==FinanceCommitmentState.PAID_CONFIRMED ||
                    item.state==FinanceCommitmentState.CANCELLED) emptyList() else listOf(
                    row(t,"finance-${item.id.value}",item.dueDate,"Obligación registrada","Vencimiento registrado"))
                page(t,covered,"Alcance: cuenta pesos DEV · ${original.period} · obligación exacta",rows) {
                    FaroV5ProductFinanceSyntheticRead.readAgendaObligation(context,t.zone,t.cut,false,current)==original && current()
                }
            }
        }
    }
}
