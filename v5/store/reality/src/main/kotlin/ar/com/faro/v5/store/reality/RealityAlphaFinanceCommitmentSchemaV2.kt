package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Fresh authenticated Alpha v2 SQL16 profile only; never a migration of selected material. */
object RealityAlphaFinanceCommitmentSchemaV2 {
    const val FINGERPRINT = "alpha-finance-sql16-v2"
    private val tables = listOf("finance_schedule","finance_plan_item")
    private const val TRIGGER="finance_plan_payment_guard"
    private val triggerDdl = """
        CREATE TRIGGER finance_plan_payment_guard
        BEFORE INSERT ON finance_plan_item_payment
        BEGIN
            SELECT CASE WHEN NOT EXISTS (
                SELECT 1 FROM finance_entry e
                JOIN finance_plan_item p ON p.plan_item_id=NEW.plan_item_id
                WHERE e.entry_id=NEW.entry_id AND p.state='PLANNED'
                  AND e.kind=p.direction AND e.amount_minor=NEW.amount_minor
                  AND e.currency_code=p.currency_code
            ) THEN RAISE(ABORT,'finance payment is not matching commitment direction') END;
        END
    """.trimIndent()
    private fun scalar(db:SQLiteConnection,sql:String):Long=db.prepare(sql).use {
        check(it.step());val n=it.getLong(0);check(!it.step());n
    }
    private data class Column(val type:String,val notNull:Long,val defaultValue:String?)
    private fun columns(db:SQLiteConnection,table:String):Map<String,Column> =
        db.prepare("PRAGMA table_info($table)").use { st ->
            buildMap { while(st.step()) put(st.getText(1),Column(st.getText(2),st.getLong(3),if(st.isNull(4))null else st.getText(4))) }
        }
    private fun normal(sql:String)=sql.trim().replace(Regex("\\s+")," ")
    internal fun isInstalled(db:SQLiteConnection):Boolean {
        val cols=tables.map { columns(db,it) }
        check(cols.all{it.isNotEmpty()})
        val present=cols.sumOf { (if("title" in it)1 else 0)+(if("direction" in it)1 else 0) }
        if(present==0)return false
        check(present==4) { "Partial Alpha Finance commitment schema" }
        for(col in cols) {
            check(col.getValue("title")==Column("TEXT",0L,null))
            check(col.getValue("direction")==Column("TEXT",1L,"'EXPENSE'"))
        }
        val sql=db.prepare("SELECT sql FROM sqlite_schema WHERE type='trigger' AND name='$TRIGGER'").use {
            check(it.step());val value=it.getText(0);check(!it.step());value
        }
        check(normal(sql)==normal(triggerDdl)) { "Unexpected Alpha Finance payment trigger" }
        return true
    }
    internal fun verifyProfile(db:SQLiteConnection,alphaV2:Boolean) {
        check(isInstalled(db)==alphaV2) { "Finance schema extension differs from authenticated profile" }
    }
    private fun unrelatedSchema(db:SQLiteConnection):List<List<String?>> =
        db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_schema ORDER BY type,name,tbl_name").use { st ->
            buildList { while(st.step()) if(st.getText(1)!=TRIGGER && st.getText(1) !in tables)
                add((0..3).map{if(st.isNull(it))null else st.getText(it)}) }
        }
    fun prepareFreshStagedSixteen(file:Path,requireExclusiveStage:()->Unit) {
        requireExclusiveStage()
        check(file.isAbsolute && file==file.normalize() && file.fileName.toString()=="reality.db")
        val path=Household11ReceiptRowsSql.checkFile(file)
        check(path.parent.parent.fileName.toString()=="generations")
        val active=path.parent.parent.parent.resolve("bootstrap/active")
        fun fence() {
            requireExclusiveStage()
            check(Files.isDirectory(active,NOFOLLOW_LINKS)&&active.toRealPath()==active &&
                Files.list(active).use{!it.findAny().isPresent}) { "Refuse existing material or selected root" }
        }
        fence()
        BundledSQLiteDriver().open(path.toString(),SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW)
            .trackBundledResources().use { db ->
                db.execSQL("PRAGMA foreign_keys=ON");db.execSQL("PRAGMA synchronous=FULL")
                check(scalar(db,"PRAGMA user_version")==16L && scalar(db,"PRAGMA foreign_keys")==1L)
                db.prepare("PRAGMA journal_mode").use { check(it.step()&&it.getText(0)=="wal"&&!it.step()) }
                db.execSQL("BEGIN IMMEDIATE TRANSACTION")
                try {
                    fence();verifyProfile(db,false)
                    for(t in tables+listOf("finance_plan_item_payment","finance_account","finance_entry","execution_receipt"))
                        check(scalar(db,"SELECT count(*) FROM $t")==0L)
                    check(scalar(db,"SELECT revision FROM finance_state WHERE singleton_id=1")==0L)
                    val before=unrelatedSchema(db)
                    for(t in tables) {
                        db.execSQL("ALTER TABLE $t ADD COLUMN title TEXT CHECK(title IS NULL OR length(trim(title)) BETWEEN 1 AND 160)")
                        db.execSQL("ALTER TABLE $t ADD COLUMN direction TEXT NOT NULL DEFAULT 'EXPENSE' CHECK(direction IN ('INCOME','EXPENSE') AND (debt_id IS NULL OR direction='EXPENSE'))")
                    }
                    db.execSQL("DROP TRIGGER $TRIGGER");db.execSQL(triggerDdl)
                    verifyProfile(db,true);check(unrelatedSchema(db)==before)
                    db.prepare("PRAGMA integrity_check").use{check(it.step()&&it.getText(0)=="ok"&&!it.step())}
                    db.prepare("PRAGMA foreign_key_check").use{check(!it.step())}
                    fence();db.execSQL("COMMIT TRANSACTION")
                } catch(failure:Throwable) {
                    try { db.execSQL("ROLLBACK TRANSACTION") } catch(rollback:Throwable){failure.addSuppressed(rollback)}
                    throw failure
                }
                db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use{check(it.step()&&it.getLong(0)==0L)}
                fence()
            }
        Household11ReceiptRowsSql.checkFile(path);fence()
    }
}
