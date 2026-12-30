package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import java.util.Base64
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Alpha v5 adds FX links only in a never-active authenticated stage. */
object RealityAlphaFinanceFxSchemaV5 {
    const val FINGERPRINT="alpha-finance-sql16-v5"
    private val ddl=linkedMapOf(
        "finance_fx_transfer" to """CREATE TABLE finance_fx_transfer(
            fx_id TEXT PRIMARY KEY NOT NULL,
            debit_entry_id TEXT NOT NULL UNIQUE REFERENCES finance_entry(entry_id),
            credit_entry_id TEXT NOT NULL UNIQUE REFERENCES finance_entry(entry_id),
            revision INTEGER NOT NULL UNIQUE CHECK(revision>1),
            payload TEXT NOT NULL CHECK(length(payload) BETWEEN 1 AND 12000),
            CHECK(debit_entry_id<>credit_entry_id))""".trimIndent()
    )
    private fun scalar(db:SQLiteConnection,q:String):Long=db.prepare(q).use{check(it.step());val n=it.getLong(0);check(!it.step());n}
    private fun normal(s:String)=s.trim().replace(Regex("\\s+")," ")
    internal fun isInstalled(db:SQLiteConnection):Boolean {
        val actual=db.prepare("SELECT name,sql FROM sqlite_schema WHERE type='table' AND name IN ('finance_fx_transfer')").use { st ->
            buildMap { while(st.step()) put(st.getText(0),st.getText(1)) }
        }
        if(actual.isEmpty())return false
        check(actual.keys==ddl.keys && actual.all{(k,v)->normal(v)==normal(checkNotNull(ddl[k]))}){"Unexpected Alpha FX schema"}
        return true
    }
    internal fun verifyProfile(db:SQLiteConnection,alphaV5:Boolean) { check(isInstalled(db)==alphaV5){"FX schema differs from authenticated profile"} }
    private fun unrelated(db:SQLiteConnection)=db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_schema ORDER BY type,name,tbl_name").use{st->
        buildList { while(st.step()) if(st.getText(2) !in ddl.keys) add((0..3).map{if(st.isNull(it))null else st.getText(it)}) }
    }
    fun prepareFreshStagedSixteen(file:Path,requireExclusiveStage:()->Unit) {
        requireExclusiveStage()
        check(file.isAbsolute && file==file.normalize() && file.fileName.toString()=="reality.db")
        val path=Household11ReceiptRowsSql.checkFile(file)
        check(path.parent.parent.fileName.toString()=="generations")
        val active=path.parent.parent.parent.resolve("bootstrap/active")
        fun fence(){requireExclusiveStage();check(Files.isDirectory(active,NOFOLLOW_LINKS)&&active.toRealPath()==active&&Files.list(active).use{!it.findAny().isPresent})}
        fence()
        BundledSQLiteDriver().open(path.toString(),SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources().use{db->
            db.execSQL("PRAGMA foreign_keys=ON");db.execSQL("PRAGMA synchronous=FULL")
            check(scalar(db,"PRAGMA user_version")==16L && scalar(db,"PRAGMA foreign_keys")==1L)
            db.prepare("PRAGMA journal_mode").use{check(it.step()&&it.getText(0)=="wal"&&!it.step())}
            db.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                fence();RealityAlphaFinanceCommitmentSchemaV2.verifyProfile(db,true);RealityAlphaFinanceProtectionSchemaV3.verifyProfile(db,true);RealityAlphaFinanceCreditSchemaV4.verifyProfile(db,true);verifyProfile(db,false)
                listOf("finance_account","finance_entry","execution_receipt","finance_plan_item","finance_schedule").forEach{check(scalar(db,"SELECT count(*) FROM $it")==0L)}
                check(scalar(db,"SELECT revision FROM finance_state WHERE singleton_id=1")==0L)
                val before=unrelated(db);ddl.values.forEach{db.execSQL(it)}
                verifyProfile(db,true);check(unrelated(db)==before)
                db.prepare("PRAGMA integrity_check").use{check(it.step()&&it.getText(0)=="ok"&&!it.step())}
                db.prepare("PRAGMA foreign_key_check").use{check(!it.step())}
                fence();db.execSQL("COMMIT TRANSACTION")
            } catch(failure:Throwable) {
                try{db.execSQL("ROLLBACK TRANSACTION")}catch(rollback:Throwable){failure.addSuppressed(rollback)}
                throw failure
            }
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use{check(it.step()&&it.getLong(0)==0L)}
            fence()
        }
        Household11ReceiptRowsSql.checkFile(path);fence()
    }
}

internal data class FxRow(val id:String,val debitId:String,val creditId:String,val revision:Long,val payload:String) {
    fun command()=checkNotNull(FinanceFxPayload.decode(CanonicalPayload.fromEncoded(FinanceFxPayload.FORMAT_ID,Base64.getDecoder().decode(payload))))
    companion object { fun of(c:FinanceFxCommand)=FxRow(c.id,c.entry(FinanceEntryKind.EXPENSE).entryId.value,
        c.entry(FinanceEntryKind.INCOME).entryId.value,Math.addExact(c.expectedRevision,2),Base64.getEncoder().encodeToString(c.payload.copyBytes())) }
}
internal class RealityAlphaFinanceFxRows(private val db:SQLiteConnection) {
    fun read(ledger:FinanceSnapshot):List<FxRow> {
        if(!RealityAlphaFinanceFxSchemaV5.isInstalled(db))return emptyList()
        val rows=db.prepare("SELECT fx_id,debit_entry_id,credit_entry_id,revision,payload FROM finance_fx_transfer ORDER BY revision LIMIT 2501").use{st->
            buildList{while(st.step()){check(size<2500);add(FxRow(st.getText(0),st.getText(1),st.getText(2),st.getLong(3),st.getText(4)))}}
        }
        val ids=mutableSetOf<String>()
        for(row in rows) {
            val c=row.command();check(row==FxRow.of(c) && row.revision<=ledger.revision)
            for(k in FinanceEntryKind.entries){val e=c.snapshot(k);check(ledger.entries.singleOrNull{it.entryId==e.entryId}==e &&
                ledger.accounts.singleOrNull{it.accountId==e.accountId}?.currency==e.currency && ids.add(e.entryId.value))}
        }
        check(ledger.entries.filter{it.provenanceLabel?.startsWith("fx:")==true}.map{it.entryId.value}.toSet()==ids)
        return rows
    }
    fun write(c:FinanceFxCommand) {
        RealityAlphaFinanceFxSchemaV5.verifyProfile(db,true)
        val r=FxRow.of(c)
        db.prepare("INSERT INTO finance_fx_transfer(fx_id,debit_entry_id,credit_entry_id,revision,payload) VALUES(?,?,?,?,?)").use{
            it.bindText(1,r.id);it.bindText(2,r.debitId);it.bindText(3,r.creditId);it.bindLong(4,r.revision);it.bindText(5,r.payload);it.step()
        }
    }
}
