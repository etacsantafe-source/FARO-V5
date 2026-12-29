package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Alpha v4 adds credit tables only in a never-active authenticated stage. */
object RealityAlphaFinanceCreditSchemaV4 {
    const val FINGERPRINT="alpha-finance-sql16-v4"
    private val ddl=linkedMapOf(
        "finance_credit_line" to """CREATE TABLE finance_credit_line(
            line_id TEXT PRIMARY KEY NOT NULL,
            title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
            creditor TEXT NOT NULL CHECK(length(trim(creditor)) BETWEEN 1 AND 160),
            limit_minor INTEGER NOT NULL CHECK(limit_minor>0),
            revision INTEGER NOT NULL CHECK(revision>0))""".trimIndent(),
        "finance_financed_purchase" to """CREATE TABLE finance_financed_purchase(
            purchase_id TEXT PRIMARY KEY NOT NULL,
            line_id TEXT NOT NULL REFERENCES finance_credit_line(line_id),
            debt_id TEXT NOT NULL UNIQUE REFERENCES finance_debt(debt_id),
            title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
            category TEXT NOT NULL CHECK(length(trim(category)) BETWEEN 1 AND 160),
            principal_minor INTEGER NOT NULL CHECK(principal_minor>0),
            revision INTEGER NOT NULL CHECK(revision>0))""".trimIndent(),
        "finance_credit_event" to """CREATE TABLE finance_credit_event(
            event_id TEXT PRIMARY KEY NOT NULL,
            operation TEXT NOT NULL CHECK(operation IN ('finance.credit_line.create','finance.financed_purchase.record')),
            revision INTEGER NOT NULL UNIQUE CHECK(revision>0),
            payload TEXT NOT NULL CHECK(length(payload) BETWEEN 1 AND 12000),
            line_id TEXT NOT NULL REFERENCES finance_credit_line(line_id),
            purchase_id TEXT UNIQUE REFERENCES finance_financed_purchase(purchase_id),
            CHECK((operation='finance.financed_purchase.record')=(purchase_id IS NOT NULL)))""".trimIndent()
    )
    private fun scalar(db:SQLiteConnection,q:String):Long=db.prepare(q).use{check(it.step());val n=it.getLong(0);check(!it.step());n}
    private fun normal(s:String)=s.trim().replace(Regex("\\s+")," ")
    internal fun isInstalled(db:SQLiteConnection):Boolean {
        val actual=db.prepare("SELECT name,sql FROM sqlite_schema WHERE type='table' AND name IN ('finance_credit_line','finance_financed_purchase','finance_credit_event')").use { st ->
            buildMap { while(st.step()) put(st.getText(0),st.getText(1)) }
        }
        if(actual.isEmpty())return false
        check(actual.keys==ddl.keys && actual.all{(k,v)->normal(v)==normal(checkNotNull(ddl[k]))}){"Unexpected Alpha credit schema"}
        return true
    }
    internal fun verifyProfile(db:SQLiteConnection,alphaV4:Boolean) { check(isInstalled(db)==alphaV4){"Credit schema differs from authenticated profile"} }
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
                fence();RealityAlphaFinanceCommitmentSchemaV2.verifyProfile(db,true);RealityAlphaFinanceProtectionSchemaV3.verifyProfile(db,true);verifyProfile(db,false)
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
