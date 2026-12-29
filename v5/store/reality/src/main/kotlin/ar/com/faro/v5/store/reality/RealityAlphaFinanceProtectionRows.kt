package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import java.util.Base64

internal data class ProtectionFloor(val amount:Long,val revision:Long)
internal data class ProtectionEvent(val id:String,val operation:String,val revision:Long,val payload:String,val reservation:String?,val entry:String?)
internal data class ProtectionRows(val floor:ProtectionFloor?,val reservations:Map<String,FinanceReservation>,val events:List<ProtectionEvent>) {
    fun observation(revision:Long,basic:Long?):FinanceProtectionObservation {
        val result = runCatching {
            val reserved=reservations.values.fold(0L){sum,r->Math.addExact(sum,r.remainingMinor)}
            basic?.let{Math.subtractExact(Math.subtractExact(it,floor?.amount?:0L),reserved)}
        }.getOrNull()
        val shortfall=runCatching{result?.let{if(it<0L)Math.negateExact(it) else 0L}}.getOrNull()
        val headroom=result.takeIf{shortfall!=null}
        return FinanceProtectionObservation(FinanceCurrencyCode.of("ARS"),revision,floor?.amount,
            java.util.Collections.unmodifiableList(reservations.values.sortedBy{it.id}),basic,headroom,headroom?.coerceAtLeast(0),shortfall)
    }
    fun event(c:FinanceProtectionCommand)=ProtectionEvent(c.eventId,c.operation.value,Math.incrementExact(c.expectedRevision),
        Base64.getEncoder().encodeToString(c.payload.copyBytes()),c.reservationId,c.expense?.entryId?.value)
    /** Pure policy transition; checks identity, amount and terminal status. */
    fun changed(c:FinanceProtectionCommand):ProtectionRows {
        check(events.size<2500 && events.none{it.id==c.eventId || it.revision==c.expectedRevision+1})
        val r=reservations.toMutableMap();var f=floor;val next=Math.incrementExact(c.expectedRevision)
        when(c.operation) {
            FinanceOperations.SAVINGS_FLOOR_SET -> f=ProtectionFloor(checkNotNull(c.amountMinor),next)
            FinanceOperations.SAVINGS_FLOOR_CLEAR -> {check(f!=null);f=null}
            FinanceOperations.RESERVATION_CREATE -> {
                val id=checkNotNull(c.reservationId);val amount=checkNotNull(c.amountMinor);check(id !in r)
                r[id]=FinanceReservation(id,checkNotNull(c.label),c.currency,amount,amount,"ACTIVE",next)
            }
            FinanceOperations.RESERVATION_RELEASE -> {
                val row=checkNotNull(r[checkNotNull(c.reservationId)]);check(row.state=="ACTIVE")
                r[row.id]=row.copy(remainingMinor=0,state="RELEASED",revision=next)
            }
            FinanceOperations.RESERVATION_APPLY -> {
                val row=checkNotNull(r[checkNotNull(c.reservationId)]);val e=checkNotNull(c.expense)
                check(row.state=="ACTIVE" && e.amountMinor<=row.remainingMinor)
                val left=Math.subtractExact(row.remainingMinor,e.amountMinor)
                r[row.id]=row.copy(remainingMinor=left,state=if(left==0L)"APPLIED" else "ACTIVE",revision=next)
            }
            else -> error("Unknown operation")
        }
        return ProtectionRows(f,r,(events+event(c)).sortedBy{it.revision})
    }
    fun verify(ledger:FinanceSnapshot) {
        var reconstructed=ProtectionRows(null,emptyMap(),emptyList())
        val ids=hashSetOf<String>()
        for(e in events) {
            check(e.revision in 1..ledger.revision && ids.add(e.id))
            check(e.payload.length in 1..12000)
            val op=OperationId(e.operation)
            val c=checkNotNull(FinanceProtectionPayload.decode(op,CanonicalPayload.fromEncoded(e.operation+".v1",Base64.getDecoder().decode(e.payload))))
            check(e==event(c));c.expense?.let{expense -> check(ledger.entries.singleOrNull{it.entryId==expense.entryId}==c.entrySnapshot())}
            reconstructed=reconstructed.changed(c)
        }
        check(reconstructed==this){"Protection material/event mismatch"}
    }
}

internal fun FinanceProtectionCommand.entrySnapshot():FinanceEntrySnapshot?=expense?.let {
    FinanceEntrySnapshot(it.entryId,it.accountId,it.amountMinor,it.kind,currency,it.concept,it.category,
        it.effectiveAtEpochMillis,it.recordedAtEpochMillis,it.provenanceLabel)
}
internal data class ProtectionImage(val finance:BetaCommitmentImage,val rows:ProtectionRows) {
    fun changed(c:FinanceProtectionCommand,basic:Long?):ProtectionImage?=runCatching {
        val ledger=finance.ledger
        check(ledger.revision==c.expectedRevision && c.recordedAt<=System.currentTimeMillis())
        rows.verify(ledger)
        if(c.operation==FinanceOperations.RESERVATION_CREATE) check(checkNotNull(rows.observation(ledger.revision,basic).availableMinor)>=checkNotNull(c.amountMinor))
        val nextRows=rows.changed(c)
        val entry=c.entrySnapshot()
        val entries=if(entry==null)ledger.entries else {
            val account=ledger.accounts.single{it.accountId==entry.accountId}
            check(account.currency==c.currency && ledger.entries.none{it.entryId==entry.entryId})
            Math.subtractExact(ledger.ledgerMinor(account.accountId),entry.amountMinor)
            (ledger.entries+entry).sortedWith(compareBy({it.effectiveAtEpochMillis},{it.recordedAtEpochMillis},{it.entryId.value}))
        }
        val next=ledger.copy(revision=Math.incrementExact(ledger.revision),entries=entries)
        nextRows.verify(next)
        copy(finance=finance.copy(ledger=next),rows=nextRows)
    }.getOrNull()
    fun proves(c:FinanceProtectionCommand)=runCatching {
        rows.verify(finance.ledger)
        rows.events.singleOrNull{it.id==c.eventId}==rows.event(c) && finance.ledger.revision>=c.expectedRevision+1 &&
            (c.expense?.let{expense->finance.ledger.entries.singleOrNull{it.entryId==expense.entryId}==c.entrySnapshot()}?:true)
    }.getOrDefault(false)
}

/** Called only inside RealityStore's admitted transaction. */
internal class RealityAlphaFinanceProtectionRows(private val db:SQLiteConnection) {
    fun read(ledger:FinanceSnapshot):ProtectionRows {
        RealityAlphaFinanceProtectionSchemaV3.verifyProfile(db,true)
        val floor=db.prepare("SELECT amount_minor,revision FROM finance_savings_floor WHERE currency_code='ARS'").use{
            if(!it.step())null else ProtectionFloor(it.getLong(0),it.getLong(1)).also{_->check(!it.step())}
        }
        val reservations=db.prepare("SELECT reservation_id,label,currency_code,original_minor,remaining_minor,state,revision FROM finance_reservation ORDER BY reservation_id LIMIT 2501").use{st->
            buildMap { while(st.step()) {check(size<2500);val row=FinanceReservation(st.getText(0),st.getText(1),FinanceCurrencyCode.of(st.getText(2)),st.getLong(3),st.getLong(4),st.getText(5),st.getLong(6));check(put(row.id,row)==null)} }
        }
        val events=db.prepare("SELECT event_id,operation,revision,payload,reservation_id,entry_id FROM finance_protection_event ORDER BY revision LIMIT 2501").use{st->
            buildList { while(st.step()) { check(size<2500);add(ProtectionEvent(st.getText(0),st.getText(1),st.getLong(2),st.getText(3),if(st.isNull(4))null else st.getText(4),if(st.isNull(5))null else st.getText(5))) } }
        }
        return ProtectionRows(floor,reservations,events).also{it.verify(ledger)}
    }
    fun write(c:FinanceProtectionCommand,before:ProtectionRows,after:ProtectionRows) {
        check(after==before.changed(c))
        when(c.operation) {
            FinanceOperations.SAVINGS_FLOOR_SET -> db.prepare("INSERT INTO finance_savings_floor(currency_code,amount_minor,revision) VALUES('ARS',?,?) ON CONFLICT(currency_code) DO UPDATE SET amount_minor=excluded.amount_minor,revision=excluded.revision").use{
                it.bindLong(1,checkNotNull(after.floor).amount);it.bindLong(2,after.floor.revision);it.step()
            }
            FinanceOperations.SAVINGS_FLOOR_CLEAR -> db.prepare("DELETE FROM finance_savings_floor WHERE currency_code='ARS'").use{it.step()}
            FinanceOperations.RESERVATION_CREATE -> {
                val r=checkNotNull(after.reservations[checkNotNull(c.reservationId)])
                db.prepare("INSERT INTO finance_reservation(reservation_id,label,currency_code,original_minor,remaining_minor,state,revision) VALUES(?,?,?,?,?,?,?)").use{
                    it.bindText(1,r.id);it.bindText(2,r.label);it.bindText(3,r.currency.value);it.bindLong(4,r.originalMinor);it.bindLong(5,r.remainingMinor);it.bindText(6,r.state);it.bindLong(7,r.revision);it.step()
                }
            }
            FinanceOperations.RESERVATION_RELEASE,FinanceOperations.RESERVATION_APPLY -> {
                val r=checkNotNull(after.reservations[checkNotNull(c.reservationId)]);val old=checkNotNull(before.reservations[checkNotNull(c.reservationId)])
                db.prepare("UPDATE finance_reservation SET remaining_minor=?,state=?,revision=? WHERE reservation_id=? AND revision=? AND state='ACTIVE'").use{
                    it.bindLong(1,r.remainingMinor);it.bindText(2,r.state);it.bindLong(3,r.revision);it.bindText(4,r.id);it.bindLong(5,old.revision);it.step()
                }
            }
            else -> error("Unknown protection mutation")
        }
        val e=before.event(c)
        db.prepare("INSERT INTO finance_protection_event(event_id,operation,revision,payload,reservation_id,entry_id) VALUES(?,?,?,?,?,?)").use{
            it.bindText(1,e.id);it.bindText(2,e.operation);it.bindLong(3,e.revision);it.bindText(4,e.payload)
            e.reservation?.let{v->it.bindText(5,v)}?:it.bindNull(5);e.entry?.let{v->it.bindText(6,v)}?:it.bindNull(6);it.step()
        }
    }
}
