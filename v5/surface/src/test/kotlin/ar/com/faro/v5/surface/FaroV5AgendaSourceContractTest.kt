package ar.com.faro.v5.surface

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.*

class FaroV5AgendaSourceContractTest {
    private val week=LocalDate.of(2026,12,28)
    private val date=LocalDate.of(2026,12,31)
    private fun row(s:FaroV5AgendaSource,id:String,time:LocalTime?=null)=
        FaroV5AgendaOccurrence(s,id,date,time,"Tarea","Registrado")
    private fun page(s:FaroV5AgendaSource,vararg rows:FaroV5AgendaOccurrence)=
        FaroV5AgendaReadState.Ready(FaroV5AgendaPage(s,week,setOf(date),"Alcance acotado",rows.toList()))
    @Test fun civilAndTimedDateKeepSeparateSemantics() {
        val civil=LocalDate.of(2026,12,31)
        val (day,time)=faroAgendaTimedDate(Instant.parse("2027-01-01T00:30:00Z").toEpochMilli(),ZoneId.of("America/Argentina/Cordoba"))
        assertEquals(civil,day); assertEquals(LocalTime.of(21,30),time)
        assertEquals(civil,row(FaroV5AgendaSource.FINANCE,"due").date)
        assertEquals(LocalDate.of(2027,1,3),faroAgendaWeek(civil).last())
    }
    @Test fun sourcesAndKindsNeverCollapseAcrossOwners() {
        val a=row(FaroV5AgendaSource.MATTER,"same",LocalTime.of(9,0))
        val b=row(FaroV5AgendaSource.MATTER,"same-review")
        val c=row(FaroV5AgendaSource.FINANCE,"same")
        val states=mapOf(a.source to page(a.source,b,a),c.source to page(c.source,c))
        assertEquals(listOf(a,b,c),faroAgendaVisibleRows(states,week))
    }
    @Test fun revokeClearsOnlyOwnRowsAndDayDots() {
        val a=row(FaroV5AgendaSource.MATTER,"m"); val b=row(FaroV5AgendaSource.KITCHEN,"k")
        val states=mapOf(a.source to page(a.source,a), b.source to page(b.source,b))
        assertEquals(setOf(a,b),faroAgendaVisibleRows(states,week).toSet())
        val revoked=states+(a.source to FaroV5AgendaReadState.Revoked)
        assertEquals(listOf(b),faroAgendaVisibleRows(revoked,week))
        assertFalse(faroAgendaCoveredDay(revoked[a.source],week,date))
        assertTrue(faroAgendaCoveredDay(revoked[b.source],week,date))
        val none=revoked+(b.source to FaroV5AgendaReadState.Revoked)
        assertTrue(faroAgendaVisibleRows(none,week).isEmpty())
    }
    @Test fun scopeEmptyIsNotUnavailableOrUnconsulted() {
        val s=FaroV5AgendaSource.OBJECTIVE
        val empty=page(s)
        assertTrue(faroAgendaCoveredDay(empty,week,date))
        assertTrue(faroAgendaVisibleRows(mapOf(s to empty),week).isEmpty())
        for(x in listOf(null,FaroV5AgendaReadState.Unavailable,FaroV5AgendaReadState.Loading,
            FaroV5AgendaReadState.NotConsulted,FaroV5AgendaReadState.Revoked))
            assertFalse(faroAgendaCoveredDay(x,week,date))
        assertFalse(faroAgendaCoveredDay(empty,week,date.plusDays(1)))
    }
    @Test fun oldWeekAndWrongSourceNeverRender() {
        val s=FaroV5AgendaSource.MATTER; val r=row(s,"m")
        val ready=page(s,r)
        assertTrue(faroAgendaVisibleRows(mapOf(s to ready),week.plusWeeks(1)).isEmpty())
        assertTrue(faroAgendaVisibleRows(mapOf(FaroV5AgendaSource.FINANCE to ready),week).isEmpty())
    }
    @Test fun duplicateForeignAndOutsideCoverageRejected() {
        val s=FaroV5AgendaSource.MATTER; val r=row(s,"m")
        assertThrows(IllegalArgumentException::class.java) { page(s,r,r) }
        assertThrows(IllegalArgumentException::class.java) { page(s,row(FaroV5AgendaSource.KITCHEN,"k")) }
        assertThrows(IllegalArgumentException::class.java) { FaroV5AgendaPage(s,week,setOf(date.plusDays(1)),"Acotado",listOf(r)) }
    }
}
