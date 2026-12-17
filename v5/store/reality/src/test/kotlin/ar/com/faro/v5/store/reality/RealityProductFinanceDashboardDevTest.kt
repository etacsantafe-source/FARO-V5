package ar.com.faro.v5.store.reality

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.time.Instant
import java.time.ZoneId
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class RealityProductFinanceDashboardDevTest {
    @TempDir lateinit var root: Path
    private val ars=FinanceCurrencyCode.of("ARS")
    private val usd=FinanceCurrencyCode.of("USD")
    private val zone=ZoneId.of("UTC")
    private val cut=Instant.parse("2026-04-15T12:00:00Z").toEpochMilli()
    private fun account(id: String,currency: FinanceCurrencyCode,n: Long) =
        FinanceAccountSnapshot(FinanceAccountId.of(id),FinanceAccountDisplayName.of(id),currency,FinanceAccountNature.CASH,n)
    private fun entry(id: String, amount: Long, kind: FinanceEntryKind, recorded: Long, effective: Long=recorded) =
        FinanceEntrySnapshot(FinanceEntryId.of(id),FinanceAccountId.of("ars"),amount,kind,ars,
            FinanceEntryConcept.of(id),FinanceEntryCategory.of("dev"),effective,recorded)

    @Test fun oneCurrencySnapshotPaymentBudgetCursorAndCut() {
        val file=root.resolve("finance.db")
        RealityStore(file.toString(),planningStage8=true).close()
        BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            RealityFinance9Schema.installOnStagedEightConnection(db,"d25-stage","a".repeat(64),1L)
            val accounts=listOf(account("ars",ars,900),account("ars-other",ars,100),account("usd",usd,2000))
            for(a in accounts) {
                val id=a.accountId.value
                db.execSQL("INSERT INTO finance_account VALUES ('$id','$id','${a.currency.value}','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('$id','$id-opening',${a.openingBalanceMinor})")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('$id',${a.openingBalanceMinor},'CONFIRMED',1,'fixture')")
            }
            val paid=entry("paid",100,FinanceEntryKind.EXPENSE,cut-500)
            val income=entry("income",200,FinanceEntryKind.INCOME,cut-500)
            val future=entry("future-record",50,FinanceEntryKind.EXPENSE,recorded=cut+1,effective=cut-100)
            val debit=entry("transfer-debit",40,FinanceEntryKind.EXPENSE,cut-600)
            val credit=entry("transfer-credit",40,FinanceEntryKind.INCOME,cut-600).copy(accountId=FinanceAccountId.of("ars-other"))
            for(e in listOf(paid,income,future,debit,credit)) db.execSQL("INSERT INTO finance_entry(entry_id,account_id,amount_minor,kind,currency_code,concept,category,effective_at_epoch_millis,recorded_at_epoch_millis,provenance_label) VALUES ('${e.entryId.value}','${e.accountId.value}',${e.amountMinor},'${e.kind}','ARS','${e.concept.value}','dev',${e.effectiveAtEpochMillis},${e.recordedAtEpochMillis},'fixture')")
            db.execSQL("INSERT INTO finance_transfer VALUES ('transfer','ars','ars-other','transfer-debit','transfer-credit','ARS',40,${cut-600},${cut-600})")
            db.execSQL("INSERT INTO finance_plan_item VALUES ('term',NULL,NULL,NULL,'2026-04',1,'2026-04-16','ARS',300,'PLANNED',1)")
            db.execSQL("INSERT INTO finance_plan_item_payment VALUES ('term','paid',100)")
            db.execSQL("INSERT INTO finance_budget_limit VALUES ('2026-04','dev','ARS',700,4,1,'fixture')")
            db.execSQL("UPDATE finance_state SET revision=5 WHERE singleton_id=1")
            val ledger=FinanceSnapshot(accounts,5,listOf(paid,income,future,debit,credit))
            db.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                val result=checkNotNull(productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,ars,zone,cut){true})
                assertEquals(result.stamp,result.projection.stamp)
                assertEquals(1100L,result.accounts?.totalMinor)
                assertEquals(900L,result.projection.days[10].free.minor)
                val first=result.activity.page(limit=1)
                assertEquals("income",first.page.entries.single().entryId.value)
                val next=result.activity.page(checkNotNull(first.next),1)
                assertEquals("paid",next.page.entries.single().entryId.value)
                val last=result.activity.page(checkNotNull(next.next),2)
                assertEquals(setOf("transfer-debit","transfer-credit"),last.page.entries.map { it.entryId.value }.toSet())
                assertEquals(setOf("transfer-debit","transfer-credit"),result.activity.page().transferEntryIds)
                assertEquals(4,result.activity.page().page.entries.size)
                assertNull(last.next)
                assertEquals(result.stamp,result.activity.stamp)
                assertFalse(first.page.certifiesApplyCommit)
                assertThrows(IllegalArgumentException::class.java){ result.activity.page(first.next!!.copy(currency=usd)) }
                val budget=checkNotNull(result.budgets).single()
                assertEquals(5L,budget.observation.sourceRevision)
                assertEquals(700L,budget.observation.limitMinor)
                assertEquals(100L,budget.observation.actualSpentMinor)
                assertEquals(200L,budget.observation.uncategorizedCommitmentsMinor)
                assertNull(budget.observation.estimatedAvailableMinor)
                val dollars=checkNotNull(productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,usd,zone,cut){true})
                assertEquals(2000L,dollars.projection.days[10].free.minor)
                assertTrue(dollars.activity.page().page.entries.isEmpty())
                assertNull(productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,ars,zone,cut){false})
                db.execSQL("SAVEPOINT bounds")
                try {
                    db.execSQL("WITH RECURSIVE n(x) AS (VALUES(1) UNION ALL SELECT x+1 FROM n WHERE x<1999) INSERT INTO finance_plan_item SELECT 'bound-plan-'||x,NULL,NULL,NULL,'2026-04',1,'2026-04-16','ARS',1,'PLANNED',1 FROM n")
                    assertNotNull(productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,ars,zone,cut){true})
                    db.execSQL("INSERT INTO finance_plan_item VALUES ('overflow-plan',NULL,NULL,NULL,'2026-04',1,'2026-04-16','ARS',1,'PLANNED',1)")
                    assertThrows(IllegalStateException::class.java) {
                        productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,ars,zone,cut){true}
                    }
                } finally {
                    db.execSQL("ROLLBACK TO bounds")
                    db.execSQL("RELEASE bounds")
                }
                db.execSQL("SAVEPOINT ledger_bounds")
                try {
                    db.execSQL("WITH RECURSIVE n(x) AS (VALUES(1) UNION ALL SELECT x+1 FROM n WHERE x<4995) INSERT INTO finance_entry(entry_id,account_id,amount_minor,kind,currency_code,concept,category,effective_at_epoch_millis,recorded_at_epoch_millis,provenance_label) SELECT 'bound-entry-'||x,'ars',1,'INCOME','ARS','bound','dev',1,1,'fixture' FROM n")
                    RealityW08ProjectionSources(db).requireBoundedLedger()
                    db.execSQL("INSERT INTO finance_entry(entry_id,account_id,amount_minor,kind,currency_code,concept,category,effective_at_epoch_millis,recorded_at_epoch_millis,provenance_label) VALUES ('overflow-entry','ars',1,'INCOME','ARS','bound','dev',1,1,'fixture')")
                    assertThrows(IllegalStateException::class.java) {
                        productFinanceDashboard(db,"d25-dashboard-sql16",32,ledger,ars,zone,cut){true}
                    }
                } finally {
                    db.execSQL("ROLLBACK TO ledger_bounds")
                    db.execSQL("RELEASE ledger_bounds")
                }
            } finally { db.execSQL("ROLLBACK TRANSACTION") }
            assertEquals(5L,db.prepare("SELECT count(*) FROM finance_entry").use { check(it.step());it.getLong(0) })
        }
    }

    @Test fun ordinaryRealityCannotOpenDashboard() {
        RealityStore(root.resolve("denied.db").toString()).use { store ->
            val before=store.financePersistence.read()
            assertThrows(IllegalStateException::class.java){
                store.snapshotPinnedSql16ProductFinanceDashboardDevOnly("d25-dashboard-sql16",32,ars,zone,cut){true}
            }
            assertEquals(before,store.financePersistence.read())
        }
    }
}
