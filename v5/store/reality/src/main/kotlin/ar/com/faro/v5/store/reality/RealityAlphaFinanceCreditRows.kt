package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.*
import java.util.Base64

internal data class CreditLineRow(val id:String,val title:String,val creditor:String,val limit:Long,val revision:Long)
internal data class CreditPurchaseRow(val id:String,val line:String,val debt:String,val title:String,val category:String,val principal:Long,val revision:Long)
internal data class CreditEvent(val id:String,val operation:String,val revision:Long,val payload:String,val line:String,val purchase:String?)
internal data class CreditRows(val lines:Map<String,CreditLineRow>,val purchases:Map<String,CreditPurchaseRow>,val events:List<CreditEvent>) {
    fun event(c:FinanceCreditCommand)=CreditEvent(c.eventId,c.operation.value,Math.incrementExact(c.expectedRevision),
        Base64.getEncoder().encodeToString(c.payload.copyBytes()),c.lineId,c.purchaseId.takeIf{c.operation==FinanceOperations.FINANCED_PURCHASE_RECORD})
    fun changed(c:FinanceCreditCommand):CreditRows {
        check(events.size<2500 && events.none{it.id==c.eventId || it.revision==c.expectedRevision+1})
        val next=Math.incrementExact(c.expectedRevision)
        return when(c.operation){
            FinanceOperations.CREDIT_LINE_CREATE -> {
                check(c.lineId !in lines)
                copy(lines=lines+(c.lineId to CreditLineRow(c.lineId,c.title,checkNotNull(c.creditor),c.amountMinor,next)),
                    events=(events+event(c)).sortedBy{it.revision})
            }
            FinanceOperations.FINANCED_PURCHASE_RECORD -> {
                check(c.lineId in lines && c.purchaseId !in purchases && purchases.values.none{it.debt==c.debtId.value})
                copy(purchases=purchases+(c.purchaseId to CreditPurchaseRow(c.purchaseId,c.lineId,c.debtId.value,c.title,
                    checkNotNull(c.category),c.amountMinor,next)),events=(events+event(c)).sortedBy{it.revision})
            }
            else -> error("Unknown credit operation")
        }
    }
    private fun paid(p:CreditPurchaseRow, finance:BetaCommitmentImage):Long {
        val items=finance.rows.items.values.filter{it.debt==p.debt}
        val itemsById=items.associateBy{it.id}
        val byEntry=finance.ledger.entries.associateBy{it.entryId.value}
        val links=finance.rows.payments.filter{it.item in itemsById}
        check(links.map{it.entry}.distinct().size==links.size)
        for(i in items){
            val sum=links.filter{it.item==i.id}.fold(0L){n,l->
                val e=checkNotNull(byEntry[l.entry]);check(l.amount>0 && l.amount==e.amountMinor &&
                    e.kind==FinanceEntryKind.EXPENSE && e.currency.value=="ARS")
                Math.addExact(n,l.amount)
            }
            check(sum<=i.amount && i.state=="PLANNED")
        }
        return links.fold(0L){n,l->Math.addExact(n,l.amount)}.also{check(it<=p.principal)}
    }
    fun observation(finance:BetaCommitmentImage):FinanceCreditObservation {
        verify(finance)
        val rows=purchases.values.sortedBy{it.id}.map{p->
            val n=paid(p,finance)
            FinanceFinancedPurchase(p.id,p.line,p.debt,p.title,p.category,p.principal,n,Math.subtractExact(p.principal,n))
        }
        val out=lines.values.sortedBy{it.id}.map{l->
            val used=rows.filter{it.lineId==l.id}.fold(0L){n,p->Math.addExact(n,p.outstandingMinor)}
            check(used<=l.limit)
            FinanceCreditLine(l.id,l.title,l.creditor,l.limit,used,Math.subtractExact(l.limit,used))
        }
        return FinanceCreditObservation(finance.ledger.revision,java.util.Collections.unmodifiableList(out),
            java.util.Collections.unmodifiableList(rows))
    }
    fun verify(finance:BetaCommitmentImage) {
        var rebuilt=CreditRows(emptyMap(),emptyMap(),emptyList())
        for(e in events) {
            check(e.revision in 1..finance.ledger.revision && e.payload.length in 1..12000)
            val c=checkNotNull(FinanceCreditPayload.decode(OperationId(e.operation),CanonicalPayload.fromEncoded(e.operation+".v1",Base64.getDecoder().decode(e.payload))))
            check(e==event(c))
            if(c.operation==FinanceOperations.FINANCED_PURCHASE_RECORD) {
                val line=checkNotNull(rebuilt.lines[c.lineId]);val d=c.debt(line.creditor)
                check(finance.rows.debts[d.id.value]==BetaDebtRow(d.id.value,d.title,d.creditor,"ARS",d.principalMinor,0,d.recordedAtEpochMillis,d.recordedAtEpochMillis))
                val expected=c.items().map { i-> BetaPlanItemRow(i.id.value,null,null,d.id.value,i.period.toString(),i.ordinal.toLong(),
                    i.dueDate.toString(),"ARS",i.expectedMinor,"PLANNED",i.recordedAtEpochMillis,i.title,i.direction) }.associateBy{it.id}
                check(finance.rows.items.filterValues{it.debt==d.id.value}==expected)
                check(finance.rows.schedules.values.none{it.debt==d.id.value})
            }
            rebuilt=rebuilt.changed(c)
        }
        check(rebuilt==this)
        purchases.values.forEach{paid(it,finance)}
        lines.values.forEach { l->
            val used=purchases.values.filter{it.line==l.id}.fold(0L){n,p->Math.addExact(n,Math.subtractExact(p.principal,paid(p,finance)))}
            check(used<=l.limit)
        }
    }
}
internal data class CreditImage(val protection:ProtectionImage,val rows:CreditRows) {
    val finance get()=protection.finance
    fun changed(c:FinanceCreditCommand):CreditImage?=runCatching{
        check(finance.ledger.revision==c.expectedRevision && c.recordedAt<=System.currentTimeMillis())
        rows.verify(finance)
        val nextRows=rows.changed(c)
        var next=finance
        if(c.operation==FinanceOperations.FINANCED_PURCHASE_RECORD) {
            val line=rows.observation(finance).lines.single{it.id==c.lineId}
            check(c.amountMinor<=line.availableMinor)
            val debt=c.debt(line.creditor)
            next=checkNotNull(next.changed(BetaFinanceCommitmentCommand.Create(debt)))
            c.items().forEach{item->next=checkNotNull(next.changed(BetaFinanceCommitmentCommand.Create(item)))}
        }
        next=next.copy(ledger=next.ledger.copy(revision=Math.incrementExact(c.expectedRevision)),creditRows=nextRows)
        nextRows.verify(next)
        copy(protection=protection.copy(finance=next),rows=nextRows)
    }.getOrNull()
    fun proves(c:FinanceCreditCommand)=runCatching{
        rows.verify(finance)
        rows.events.singleOrNull{it.id==c.eventId}==rows.event(c) && finance.ledger.revision>=c.expectedRevision+1
    }.getOrDefault(false)
}
internal class RealityAlphaFinanceCreditRows(private val db:SQLiteConnection) {
    fun read(finance:BetaCommitmentImage):CreditRows {
        RealityAlphaFinanceCreditSchemaV4.verifyProfile(db,true)
        val lines=db.prepare("SELECT line_id,title,creditor,limit_minor,revision FROM finance_credit_line ORDER BY line_id LIMIT 2501").use{st->
            buildMap {while(st.step()){check(size<2500);val r=CreditLineRow(st.getText(0),st.getText(1),st.getText(2),st.getLong(3),st.getLong(4));check(put(r.id,r)==null)}}
        }
        val purchases=db.prepare("SELECT purchase_id,line_id,debt_id,title,category,principal_minor,revision FROM finance_financed_purchase ORDER BY purchase_id LIMIT 2501").use{st->
            buildMap {while(st.step()){check(size<2500);val r=CreditPurchaseRow(st.getText(0),st.getText(1),st.getText(2),st.getText(3),st.getText(4),st.getLong(5),st.getLong(6));check(put(r.id,r)==null)}}
        }
        val events=db.prepare("SELECT event_id,operation,revision,payload,line_id,purchase_id FROM finance_credit_event ORDER BY revision LIMIT 2501").use{st->
            buildList {while(st.step()){check(size<2500);add(CreditEvent(st.getText(0),st.getText(1),st.getLong(2),st.getText(3),st.getText(4),if(st.isNull(5))null else st.getText(5)))}}
        }
        return CreditRows(lines,purchases,events).also{it.verify(finance)}
    }
    fun write(c:FinanceCreditCommand,before:CreditRows,after:CreditRows) {
        check(after==before.changed(c))
        if(c.operation==FinanceOperations.CREDIT_LINE_CREATE) {
            val l=checkNotNull(after.lines[c.lineId])
            db.prepare("INSERT INTO finance_credit_line(line_id,title,creditor,limit_minor,revision) VALUES(?,?,?,?,?)").use{
                it.bindText(1,l.id);it.bindText(2,l.title);it.bindText(3,l.creditor);it.bindLong(4,l.limit);it.bindLong(5,l.revision);it.step()
            }
        } else {
            val p=checkNotNull(after.purchases[c.purchaseId])
            db.prepare("INSERT INTO finance_financed_purchase(purchase_id,line_id, debt_id,title,category,principal_minor,revision) VALUES(?,?,?,?,?,?,?)").use{
                it.bindText(1,p.id);it.bindText(2,p.line);it.bindText(3,p.debt);it.bindText(4,p.title);it.bindText(5,p.category);it.bindLong(6,p.principal);it.bindLong(7,p.revision);it.step()
            }
        }
        val e=before.event(c)
        db.prepare("INSERT INTO finance_credit_event(event_id,operation,revision,payload,line_id,purchase_id) VALUES(?,?,?,?,?,?)").use{
            it.bindText(1,e.id);it.bindText(2,e.operation);it.bindLong(3,e.revision);it.bindText(4,e.payload);it.bindText(5,e.line)
            e.purchase?.let{v->it.bindText(6,v)}?:it.bindNull(6);it.step()
        }
    }
}
