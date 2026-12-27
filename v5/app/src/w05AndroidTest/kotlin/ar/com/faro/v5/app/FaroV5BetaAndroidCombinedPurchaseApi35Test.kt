@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.household.api.W07EconomicQuote as EconomicQuote
import ar.com.faro.v5.store.reality.RealityW06Sql16PinnedCore
import ar.com.faro.v5.workspace.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.util.UUID
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as DeferredFinance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidCombinedPurchaseApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val chat = ConversationId("beta-c4e-chat")
    private val account = FinanceAccountCreate(FinanceAccountId.of("beta-c4e-cash"),
        FinanceAccountDisplayName.of("Caja beta"), FinanceCurrencyCode.of("ARS"), FinanceAccountNature.CASH, 0L)
    private val date = 4102488000000L
    private fun display(r: BetaFinanceResult): BetaFinanceDisplay {
        assertTrue("Authentic review/result expected; actual " + r::class.simpleName, r is BetaFinanceResult.Observed)
        return (r as BetaFinanceResult.Observed).display
    }
    private fun denied(r: BetaFinanceResult) = assertEquals(BetaFinanceResult.Denied,r)

    private inner class Fixture {
        val req=BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("beta-c4e"),
            StorageGenerationDescriptor(StorageGenerationId("beta-"+UUID.randomUUID()),"beta-genesis-api35",1L))
        val gate=SingleProcessMaterialWriteGate()
        val revision: Long
        init {
            FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app,req,gate,2L)
            FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app,req,gate)
            BetaGenesisMaterialPin.certifyAndroidDev(proof(),gate)
            BetaGenesisMaterialAdmission.prepareAndroidDev(proof(),gate)
            revision=BetaGenesisWorkspaceMutationDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                val c=BetaWorkspaceIntent.Create(BetaWorkspaceContext(0L,null),chat,100L,IdempotencyKey("beta-c4e-chat"))
                o.confirmLocalMutationDev(c)
                (o.execute(c) as BetaWorkspaceMutationResult.Committed).receipt.currentRevision
            }
        }
        fun proof()=FaroV5BetaAndroidGenesisIdentity.platformDev(app,req)
        val root get()=FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app,req).expectedRoot
        val stage get()=FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        val reality get()=stage.resolve("reality.db")
        fun owner()=BetaGenesisCombinedPurchaseDev.openAndroidDev(proof(),gate).also { it.foregroundEnteredDev() }
        fun createAccount(): BetaFinanceDisplay = BetaGenesisFinanceAccountDev.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev()
            val i=BetaFinanceAccountIntent("cash-create",chat,account,0L)
            fun run(a:BetaFinanceAction):BetaFinanceDisplay {
                o.confirmWorkspaceGestureDev(a); if(a.requiresFinance)o.confirmFinanceGestureDev(a); return display(o.execute(a))
            }
            val p=run(BetaFinanceAction(i,BetaFinanceGesture.OPEN_REVIEW,revision))
            val a=run(BetaFinanceAction(i,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
            run(BetaFinanceAction(i,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context))
        }
        fun funded(): BetaFinanceDisplay {
            val c=createAccount()
            val i=BetaFinanceEntryIntent("fund",chat,FinanceEntryRecord(FinanceEntryId.of("fund"),account.accountId,8000L,
                FinanceEntryKind.INCOME,FinanceEntryConcept.of("Fondo sintético"),FinanceEntryCategory.of("beta-dev"),
                date,date,"beta-local-synthetic-dev"),1L,account.currency)
            return BetaGenesisFinanceEntryDev.openAndroidDev(proof(),gate).use { o ->
                o.foregroundEnteredDev()
                fun run(a:BetaFinanceEntryAction):BetaFinanceDisplay {
                    o.confirmWorkspaceGestureDev(a);if(a.requiresFinance)o.confirmFinanceGestureDev(a);return display(o.execute(a))
                }
                val p=run(BetaFinanceEntryAction(i,BetaFinanceGesture.OPEN_REVIEW,c.workspaceRevision))
                val a=run(BetaFinanceEntryAction(i,BetaFinanceGesture.APPROVE,p.workspaceRevision,p.context))
                run(BetaFinanceEntryAction(i,BetaFinanceGesture.APPLY,a.workspaceRevision,a.context))
            }
        }
        fun count(sql:String):Long=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(reality.toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery(sql,null).use { c -> check(c.moveToFirst());c.getLong(0) }
            }
        }
        fun ledger():FinanceSnapshot=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.FINANCE_LEDGER_READ,60_000L)
            (o.finance() as BetaGenesisReadResult.Available<FinanceSnapshot>).value
        }
        fun workspaceRevision():Long=BetaGenesisReadGrantOwner.openAndroidDev(proof(),gate).use { o ->
            o.foregroundEnteredDev();o.confirmLocalReadDev(BetaGenesisReadScope.WORKSPACE_READ,60_000L)
            (o.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value.revision
        }
        fun reviewText(id:String):String=FileDevRootLease.acquireExisting(root,gate).use {
            SQLiteDatabase.openDatabase(stage.resolve("workspace.db").toString(),null,SQLiteDatabase.OPEN_READONLY or
                SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.rawQuery("SELECT review_text FROM workspace_plan_review WHERE review_id=?",arrayOf(id)).use { c ->
                    check(c.moveToFirst());val value=c.getString(0);check(!c.moveToNext());value
                }
            }
        }
        fun purchases()=count("SELECT count(*) FROM household_confirmed_purchase")
        fun receipts()=count("SELECT count(*) FROM execution_receipt")
        fun committed()=count("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'")
        fun prepared()=count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'")
        fun noStock() {
            assertEquals(0L,count("SELECT count(*) FROM household_stock_receipt"))
            assertEquals(0L,count("SELECT count(*) FROM reality_outbox"))
        }
        fun unchanged(before:FinanceSnapshot) {
            assertEquals(before,ledger());assertEquals(0L,purchases());assertEquals(2L,receipts());assertEquals(2L,committed());noStock()
        }
    }
    private fun intent(id:String="buy",rev:Long=2L,amount:Long=1500L)=
        BetaCombinedPurchaseIntent(id,chat,"synthetic-apple",HouseholdNeedQuantity(2000L,HouseholdNeedUnit.UNIT),
            account.accountId,amount,rev,1L,date,date)
    private fun open(i:BetaCombinedPurchaseIntent,rev:Long)=BetaCombinedPurchaseAction(i,BetaFinanceGesture.OPEN_REVIEW,rev)
    private fun action(i:BetaCombinedPurchaseIntent,d:BetaFinanceDisplay,g:BetaFinanceGesture,epoch:Long?=null,rev:Long=d.workspaceRevision)=
        BetaCombinedPurchaseAction(i,g,rev,d.context,epoch)
    private fun BetaGenesisCombinedPurchaseDev.grant(a:BetaCombinedPurchaseAction) {
        confirmWorkspaceGestureDev(a);if(a.requiresOwners){confirmHouseholdGestureDev(a);confirmFinanceGestureDev(a)}
    }
    private fun BetaGenesisCombinedPurchaseDev.perform(a:BetaCombinedPurchaseAction):BetaFinanceResult { grant(a);return execute(a) }
    /** On unexpected UNKNOWN report stage timings and actual durable counts; never replay Apply. */
    private fun BetaGenesisCombinedPurchaseDev.commitObserved(a:BetaCombinedPurchaseAction,f:Fixture):BetaFinanceDisplay {
        grant(a)
        val start=System.nanoTime()
        val edges=mutableListOf<String>()
        val r=executeForTest(a) { edge -> edges.add(edge.name + ":" + ((System.nanoTime()-start)/1_000_000L) + "ms") }
        if(r !is BetaFinanceResult.Observed) {
            val image=runCatching {
                "prepared="+f.prepared()+" committed="+f.committed()+" purchases="+f.purchases()+
                    " receipts="+f.receipts()+" balance="+f.ledger().ledgerMinor(account.accountId)
            }.getOrElse { "material unavailable: "+it::class.simpleName }
            fail("Exact Apply expected COMMITTED; got "+r::class.simpleName+" elapsedMs="+
                ((System.nanoTime()-start)/1_000_000L)+" stages="+edges+" "+image)
        }
        return display(r)
    }
    private fun BetaGenesisCombinedPurchaseDev.policy(financed:Boolean=false):Long {
        val a=BetaCombinedPurchasePolicyAction(account.accountId,RealityW06Sql16PinnedCore.PolicyChange.Admit(null,System.currentTimeMillis()+800_000L),financed)
        assertNull(changePolicy(a));confirmFinanceAdminDev(a);return checkNotNull(changePolicy(a))
    }
    private fun BetaGenesisCombinedPurchaseDev.approved(i:BetaCombinedPurchaseIntent,rev:Long):BetaFinanceDisplay {
        val p=display(perform(open(i,rev)));assertEquals(ConversationPlanReviewState.PENDING,p.state)
        return display(perform(action(i,p,BetaFinanceGesture.APPROVE))).also {
            assertEquals(ConversationPlanReviewState.APPROVED,it.state);assertNull(it.receipt)
        }
    }
    @Test fun m01FreshAndUnfundedDenied() {
        val f=Fixture();f.owner().use { o ->
            val a=open(intent(rev=0),f.revision);denied(o.execute(a));denied(o.perform(a))
        }
        assertEquals(0L,f.receipts());val c=f.createAccount()
        f.owner().use { denied(it.perform(open(intent(rev=1),c.workspaceRevision))) }
        assertEquals(0L,f.purchases());assertEquals(1L,f.receipts());f.noStock()
    }
    @Test fun m02ReviewIndependentOwnersAndExplicitPolicy() {
        val f=Fixture();val d=f.funded();val before=f.ledger();val i=intent()
        f.owner().use { o ->
            val a=open(i,d.workspaceRevision);o.confirmWorkspaceGestureDev(a);o.confirmFinanceGestureDev(a);denied(o.execute(a))
            o.confirmHouseholdGestureDev(a);o.revokeFinanceDev();denied(o.execute(a))
            val pending=display(o.perform(open(i,d.workspaceRevision)))
            val approve=action(i,pending,BetaFinanceGesture.APPROVE)
            o.confirmWorkspaceGestureDev(approve);o.confirmHouseholdGestureDev(approve);o.revokeFinanceDev()
            denied(o.execute(approve));assertEquals(pending.workspaceRevision,f.workspaceRevision())
            o.confirmFinanceGestureDev(approve);o.revokeHouseholdDev()
            denied(o.execute(approve));assertEquals(pending.workspaceRevision,f.workspaceRevision())
            val p=display(o.perform(approve));assertEquals(ConversationPlanReviewState.APPROVED,p.state)
            denied(o.perform(action(i,p,BetaFinanceGesture.APPLY,1L)))
            val second=intent("discard");val pendingDiscard=display(o.perform(open(second,p.workspaceRevision)))
            val discard=action(second,pendingDiscard,BetaFinanceGesture.DISCARD)
            o.confirmWorkspaceGestureDev(discard);o.revokeHouseholdDev();o.revokeFinanceDev()
            denied(o.execute(discard));assertEquals(pendingDiscard.workspaceRevision,f.workspaceRevision())
            assertEquals(ConversationPlanReviewState.DISCARDED,display(o.perform(discard)).state)
            assertTrue(o.policy()>0L)
        };f.unchanged(before)
    }
    @Test fun m03OnePurchaseOneExpenseOneReceipt() {
        val f=Fixture();val d=f.funded();val i=intent()
        f.owner().use { o ->
            val epoch=o.policy();val a=o.approved(i,d.workspaceRevision)
            val c=o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,epoch),f)
            assertEquals(ConversationPlanReviewState.COMMITTED,c.state);assertNotNull(c.receipt)
            assertEquals(a.context.planFingerprint,c.receipt?.planFingerprint)
            assertEquals(c.receipt,display(o.perform(action(i,c,BetaFinanceGesture.RECOVER))).receipt)
        }
        assertEquals(6500L,f.ledger().ledgerMinor(account.accountId))
        assertEquals(1L,f.purchases());assertEquals(3L,f.receipts());assertEquals(3L,f.committed())
        assertEquals(1L,f.count("SELECT count(*) FROM household_confirmed_purchase WHERE stock_item_ref='synthetic-apple' AND quantity_thousandths=2000 AND unit='UNIT' AND revision=1"))
        assertEquals(1L,f.count("SELECT count(*) FROM finance_entry WHERE amount_minor=1500 AND kind='EXPENSE' AND provenance_label LIKE 'w06:v2:%'"))
        f.noStock()
    }
    @Test fun m04IndependentRevocationAtRealCommitRollsBack() {
        val f=Fixture();val d=f.funded();val before=f.ledger();var wr=d.workspaceRevision
        f.owner().use { o ->
            val epoch=o.policy()
            for(owner in listOf("household","finance","workspace")) {
                val i=intent(owner);val a=o.approved(i,wr);val apply=action(i,a,BetaFinanceGesture.APPLY,epoch);o.grant(apply)
                var reached=false
                assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) { edge ->
                    if(edge==BetaGenesisCombinedPurchaseDev.Edge.BEFORE_REALITY_COMMIT) {
                        reached=true
                        when(owner){"household"->o.revokeHouseholdDev();"finance"->o.revokeFinanceDev();else->o.revokeWorkspaceDev()}
                    }
                });assertTrue(reached);wr=f.workspaceRevision();f.unchanged(before)
            }
        }
    }
    @Test fun m05SecondEffectDeniedAfterPurchaseRollsBack() {
        val f=Fixture();val d=f.funded();val before=f.ledger();val i=intent()
        f.owner().use { o ->
            val epoch=o.policy();val a=o.approved(i,d.workspaceRevision);val apply=action(i,a,BetaFinanceGesture.APPLY,epoch)
            o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisCombinedPurchaseDev.Edge.BEFORE_FINANCE_EFFECT){reached=true;o.revokeFinanceDev()}
            });assertTrue(reached)
        };f.unchanged(before);assertEquals(1L,f.prepared())
    }
    @Test fun m06StaleAndWrongScopeOrPolicy() {
        val f=Fixture();val d=f.funded();val i=intent();val before=f.ledger()
        f.owner().use { o ->
            for(bad in listOf(i.copy(amountMinor=8001L),i.copy(expectedFinanceRevision=1L),
                i.copy(account=FinanceAccountId.of("missing")),i.copy(chat=ConversationId("foreign"))))
                denied(o.perform(open(bad,d.workspaceRevision)))
            val epoch=o.policy();val a=o.approved(i,d.workspaceRevision)
            denied(o.perform(action(i,a,BetaFinanceGesture.APPLY,epoch+1)))
            val revoke=BetaCombinedPurchasePolicyAction(account.accountId,RealityW06Sql16PinnedCore.PolicyChange.Revoke(epoch))
            o.confirmFinanceAdminDev(revoke);val revoked=checkNotNull(o.changePolicy(revoke))
            val refresh=BetaCombinedPurchasePolicyAction(account.accountId,RealityW06Sql16PinnedCore.PolicyChange.Admit(revoked,System.currentTimeMillis()+800_000L))
            o.confirmFinanceAdminDev(refresh);assertNotEquals(epoch,checkNotNull(o.changePolicy(refresh)))
            denied(o.perform(action(i,a,BetaFinanceGesture.APPLY,epoch)))
            denied(o.perform(action(i.copy(quantity=HouseholdNeedQuantity(3000L,HouseholdNeedUnit.UNIT)),a,BetaFinanceGesture.APPLY,epoch)))
        };f.unchanged(before)
    }
    @Test fun m07DuplicateOrConflictingReferenceNeverReapplies() {
        val f=Fixture();val d=f.funded();val i=intent()
        f.owner().use { o ->
            val epoch=o.policy();val a=o.approved(i,d.workspaceRevision);val apply=action(i,a,BetaFinanceGesture.APPLY,epoch)
            val c=o.commitObserved(apply,f);denied(o.execute(apply))
            assertNotEquals(BetaFinanceResult.Observed(c),o.perform(apply))
            denied(o.perform(open(i.copy(amountMinor=1600L),c.workspaceRevision)))
            denied(o.perform(open(i,c.workspaceRevision)))
        };assertEquals(1L,f.purchases());assertEquals(3L,f.receipts());assertEquals(3L,f.committed())
    }
    @Test fun m08LostAckAndPreparedUnknownNeverReplay() {
        val f=Fixture();val d=f.funded();val i=intent();lateinit var approved:BetaFinanceDisplay
        f.owner().use { o ->
            val epoch=o.policy();approved=o.approved(i,d.workspaceRevision);val a=action(i,approved,BetaFinanceGesture.APPLY,epoch)
            o.grant(a);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(a){
                if(it==BetaGenesisCombinedPurchaseDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost ack")}
            });assertTrue(reached)
        }
        f.owner().use { o ->
            val recovered=display(o.perform(action(i,approved,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision())))
            assertNotNull(recovered.receipt);assertEquals(recovered.receipt,display(o.perform(action(i,recovered,BetaFinanceGesture.RECOVER))).receipt)
            // Existing policy remains active; query exact persisted epoch solely through fixture.
            val epoch=f.count("SELECT policy_epoch FROM finance_acl_policy WHERE revoked=0")
            val j=intent("prepared",3L,500L);val a=o.approved(j,recovered.workspaceRevision)
            val apply=action(j,a,BetaFinanceGesture.APPLY,epoch);o.grant(apply)
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){if(it==BetaGenesisCombinedPurchaseDev.Edge.AFTER_BEGIN)error("interrupted")})
            assertEquals(BetaFinanceResult.Unknown,o.perform(action(j,a,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision())))
        }
        assertEquals(1L,f.purchases());assertEquals(3L,f.receipts());assertEquals(1L,f.prepared())
    }
    @Test fun m09ReopenLifecycleAndForeignMaterialDenied() {
        val f=Fixture();val d=f.funded();val i=intent();val c=f.owner().use { o ->
            val epoch=o.policy();val a=o.approved(i,d.workspaceRevision)
            display(o.perform(action(i,a,BetaFinanceGesture.APPLY,epoch)))
        }
        val recover=action(i,c,BetaFinanceGesture.RECOVER)
        f.owner().use { o ->
            assertEquals(c.receipt,display(o.perform(recover)).receipt)
            o.grant(recover);o.foregroundLostDev();o.foregroundEnteredDev();denied(o.execute(recover))
            o.grant(recover)
            val foreign=app.noBackupFilesDir.toPath().toRealPath().resolve("retained-c4e-"+UUID.randomUUID())
            Files.move(f.reality,foreign);Files.copy(foreign,f.reality,COPY_ATTRIBUTES)
            assertEquals(BetaFinanceResult.Unavailable,o.execute(recover))
        }
    }
    @Test fun m10NoInternetAndAndroidLifecycle() {
        val f=Fixture();val a=open(intent(rev=0),f.revision)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
        ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
            lateinit var controller:FaroV5BetaAndroidCombinedPurchaseAuthority
            scenario.onActivity {
                controller=FaroV5BetaAndroidCombinedPurchaseAuthority.openDev(it,f.req,f.gate)
                controller.confirmWorkspace(a);controller.confirmHousehold(a);controller.confirmFinance(a)
            }
            scenario.moveToState(Lifecycle.State.CREATED);denied(controller.execute(a))
            scenario.moveToState(Lifecycle.State.RESUMED);denied(controller.execute(a))
            scenario.onActivity {controller.confirmWorkspace(a);controller.confirmHousehold(a);controller.confirmFinance(a)}
            scenario.recreate();denied(controller.execute(a))
        };assertEquals(0L,f.receipts());assertEquals(0L,f.purchases());f.noStock()
    }

    private fun paidIntent(id:String="w07-buy", benefit:Boolean=false, lifetime:Long=600_000L):BetaCombinedPurchaseIntent {
        val now=System.currentTimeMillis()
        val until=Math.addExact(now,lifetime)
        fun source(ref:String)=EconomicQuote.Source("beta-local:"+ref,1L,now-1000L,now-2000L,until)
        val terms=BetaW07PaidTermsDeclaration(account.currency,2000L,source("manual-price"),
            EconomicQuote.Eligibility("local-eligibility",source("manual-eligibility")),until,
            BetaW07ImmediateDeclaration(500L,"local-eligibility",source("manual-discount")),
            if(benefit)BetaW07DeferredDeclaration(300L,"local-eligibility","beneficio condicionado no acreditado",
                source("manual-benefit"),"synthetic-campaign",now+1000L,until+300_000L) else null)
        return intent(id).copy(effectiveAt=now,recordedAt=now,paidTerms=terms)
    }
    @Test fun p01DeclaredPriceImmediateDiscountSinglePaidReceipt() {
        val f=Fixture();val d=f.funded()
        f.owner().use { o ->
            val epoch=o.policy();val i=paidIntent()
            val p=display(o.perform(open(i,d.workspaceRevision)));val text=f.reviewText(p.context.reviewId)
            assertTrue(text.contains("base 2000")&&text.contains("descuento inmediato 500")&&text.contains("ARS 1500"))
            assertTrue(text.contains("Fuente local declarada beta-local:manual-price"))
            assertTrue(text.contains("Sin stock, precio externo verificado ni dinero real"))
            val a=display(o.perform(action(i,p,BetaFinanceGesture.APPROVE)))
            assertEquals(2L,f.receipts());assertEquals(0L,f.purchases())
            val c=o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,epoch),f)
            assertEquals(ConversationPlanReviewState.COMMITTED,c.state);assertNotNull(c.receipt)
            assertEquals(c.receipt,display(o.perform(action(i,c,BetaFinanceGesture.RECOVER))).receipt)
        }
        assertEquals(6500L,f.ledger().ledgerMinor(account.accountId));assertEquals(1L,f.purchases())
        assertEquals(3L,f.receipts());assertEquals(3L,f.committed());f.noStock()
    }
    @Test fun p02ExpectedBenefitIsNotDiscountOrIncome() {
        val f=Fixture();val d=f.funded()
        f.owner().use { o ->
            val epoch=o.policy();val i=paidIntent(benefit=true)
            val a=o.approved(i,d.workspaceRevision)
            val text=f.reviewText(a.context.reviewId)
            assertTrue(text.contains("Reintegro condicionado esperado 300")&&text.contains("no acreditado"))
            assertTrue(text.contains("no ingreso")&&text.contains("ARS 1500"))
            assertNotNull(o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,epoch),f).receipt)
        }
        val ledger=f.ledger()
        assertEquals(6500L,ledger.ledgerMinor(account.accountId))
        assertEquals(1,ledger.entries.count{it.kind==FinanceEntryKind.INCOME})
        assertEquals(1,ledger.entries.count{it.kind==FinanceEntryKind.EXPENSE&&it.amountMinor==1500L})
        assertEquals(1L,f.purchases());assertEquals(3L,f.receipts());f.noStock()
    }
    @Test fun p03InvalidTermsNoFallbackSamePriceSourceChangeAndAtomicRevoke() {
        val f=Fixture();val d=f.funded();val before=f.ledger()
        f.owner().use { o ->
            val epoch=o.policy();val i=paidIntent(lifetime=900_000L);val terms=checkNotNull(i.paidTerms)
            val stale=terms.priceSource.copy(validUntil=i.effectiveAt-1L)
            val invalid=listOf(i.copy(amountMinor=1499L),i.copy(expectedFinanceRevision=1L),
                i.copy(account=FinanceAccountId.of("missing")),
                i.copy(paidTerms=terms.copy(currency=FinanceCurrencyCode.of("USD"))),
                i.copy(paidTerms=terms.copy(priceSource=stale)),
                i.copy(paidTerms=terms.copy(eligibility=terms.eligibility.copy(scope="other"))),
                i.copy(paidTerms=terms.copy(priceSource=terms.priceSource.copy(reference="external-source"))))
            invalid.forEach { denied(o.perform(open(it,d.workspaceRevision))) }
            val pending=display(o.perform(open(i,d.workspaceRevision)))
            val changed=i.copy(paidTerms=terms.copy(priceSource=terms.priceSource.copy(reference="beta-local:changed-source")))
            denied(o.perform(open(changed,pending.workspaceRevision)))
            denied(o.perform(open(i.copy(paidTerms=null),pending.workspaceRevision)))
            val approved=display(o.perform(action(i,pending,BetaFinanceGesture.APPROVE)))
            val apply=action(i,approved,BetaFinanceGesture.APPLY,epoch);o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisCombinedPurchaseDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeFinanceDev()}
            });assertTrue(reached)
        };f.unchanged(before)
    }
    @Test fun p04LostAckHistoricalTermsAfterRealExpiryAndForeignRoot() {
        val f=Fixture();val d=f.funded();lateinit var i:BetaCombinedPurchaseIntent;lateinit var a:BetaFinanceDisplay
        f.owner().use { o ->
            val epoch=o.policy();i=paidIntent(benefit=true,lifetime=300_000L);a=o.approved(i,d.workspaceRevision)
            val apply=action(i,a,BetaFinanceGesture.APPLY,epoch);o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){
                if(it==BetaGenesisCombinedPurchaseDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost acknowledgement")}
            });assertTrue(reached);denied(o.execute(apply))
            assertFalse(o.perform(apply) is BetaFinanceResult.Observed)
        }
        assertEquals(1L,f.purchases());assertEquals(3L,f.receipts())
        val terms=checkNotNull(i.paidTerms)
        // Real wall-clock expiry of declared commercial/payment terms, no
        // synthetic receipt or injected business authorization clock.
        val remaining=terms.paymentValidUntil-System.currentTimeMillis()
        if(remaining>=0L)Thread.sleep(remaining+10L)
        assertTrue(System.currentTimeMillis()>=terms.paymentValidUntil)
        val recovered=f.owner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision())))
            assertNotNull(r.receipt);assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER))).receipt)
            val changed=i.copy(paidTerms=terms.copy(priceSource=terms.priceSource.copy(reference="beta-local:altered")))
            denied(o.perform(action(changed,r,BetaFinanceGesture.RECOVER)))
            r
        }
        val foreign=Fixture();val foreignAccount=foreign.createAccount()
        foreign.owner().use { o ->
            denied(o.perform(action(i,recovered,BetaFinanceGesture.RECOVER,rev=foreignAccount.workspaceRevision)))
        }
        assertEquals(0L,foreign.purchases());assertEquals(1L,foreign.receipts())
        assertEquals(1L,f.purchases());assertEquals(3L,f.receipts());assertEquals(6500L,f.ledger().ledgerMinor(account.accountId))
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET));f.noStock()
    }

    private fun financedIntent(id:String="financed",rev:Long=2L,lifetime:Long=900_000L):BetaCombinedPurchaseIntent {
        val now=System.currentTimeMillis()
        val accepted=YearMonth.from(Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC))
        return intent(id,rev,3000L).copy(effectiveAt=now,recordedAt=now,financedTerms=BetaW07FinancedTermsDeclaration(
            account.currency,3000L,3,DeferredFinance.Observation("beta-local:manual-financing",1L,now),
            accepted,accepted.plusMonths(1),now+lifetime))
    }
    private fun Fixture.exactFinancing(before:FinanceSnapshot, i:BetaCombinedPurchaseIntent, receiptCount:Long) {
        val terms=checkNotNull(i.financedTerms)
        assertEquals(before.copy(revision=before.revision+1L),ledger())
        assertEquals(1L,purchases());assertEquals(receiptCount,receipts());assertEquals(receiptCount,committed())
        assertEquals(1L,count("SELECT count(*) FROM finance_schedule"))
        assertEquals(1L,count("SELECT count(*) FROM finance_schedule WHERE schedule_id LIKE 'w07-installments:%' AND debt_id IS NULL AND currency_code='ARS' AND installment_minor=1000 AND total_count=3 AND recurrence='MONTHLY' AND version=1 AND active=1 AND start_period='"+terms.firstDuePeriod+"'"))
        assertEquals(0L,count("SELECT count(*) FROM finance_plan_item"))
        assertEquals(0L,count("SELECT count(*) FROM finance_entry WHERE kind='EXPENSE'"))
        assertEquals(1L,count("SELECT count(*) FROM finance_apply_grant WHERE operation_id='finance.schedule.create' AND receipt_id IS NOT NULL AND used_at_ms IS NOT NULL"))
        noStock()
    }
    @Test fun q01ZeroCashFinancedPurchaseOneScheduleNoExpense() {
        val f=Fixture();val d=f.createAccount();val before=f.ledger();val i=financedIntent(rev=1L)
        assertEquals(0L,before.ledgerMinor(account.accountId))
        f.owner().use { o ->
            val epoch=o.policy(financed=true);val p=display(o.perform(open(i,d.workspaceRevision)))
            val text=f.reviewText(p.context.reviewId)
            assertTrue(text.contains("ARS 3000 en 3 cuotas de 1000")&&text.contains("no se debita ni se paga"))
            assertTrue(text.contains("Fuente local declarada beta-local:manual-financing"))
            val a=display(o.perform(action(i,p,BetaFinanceGesture.APPROVE)))
            assertEquals(1L,f.receipts());assertEquals(0L,f.purchases())
            val c=o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,epoch),f)
            assertEquals(ConversationPlanReviewState.COMMITTED,c.state);assertNotNull(c.receipt)
            assertEquals(a.context.planFingerprint,c.receipt?.planFingerprint)
            assertEquals(c.receipt,display(o.perform(action(i,c,BetaFinanceGesture.RECOVER))).receipt)
        }
        f.exactFinancing(before,i,2L)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
    }
    @Test fun q02CashPolicyCannotGrantScheduleAndSharedIdentityRejectsSecondTender() {
        val f=Fixture();val d=f.funded();val before=f.ledger();val i=financedIntent()
        f.owner().use { o ->
            val cash=o.policy();val a=o.approved(i,d.workspaceRevision)
            denied(o.perform(action(i,a,BetaFinanceGesture.APPLY,cash)))
            assertEquals(0L,f.purchases());assertEquals(0L,f.count("SELECT count(*) FROM finance_schedule"))
            val schedule=o.policy(financed=true);assertNotEquals(cash,schedule)
            denied(o.perform(action(i,a,BetaFinanceGesture.APPLY,cash)))
            val c=o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,schedule),f)
            assertNotNull(c.receipt)
            val other=i.copy(financedTerms=null,expectedFinanceRevision=3L)
            denied(o.perform(open(other,c.workspaceRevision)))
            denied(o.perform(open(i,c.workspaceRevision)))
            // A new cash Review cannot use the schedule policy either.
            val cashOnly=intent("other-cash",rev=3L)
            val ca=o.approved(cashOnly,c.workspaceRevision)
            denied(o.perform(action(cashOnly,ca,BetaFinanceGesture.APPLY,schedule)))
        }
        f.exactFinancing(before,i,3L)
    }
    @Test fun q03InvalidTermsStaleScopeAndLateRevocationRollBackBoth() {
        val f=Fixture();val d=f.funded();val before=f.ledger();val i=financedIntent()
        val terms=checkNotNull(i.financedTerms)
        f.owner().use { o ->
            val epoch=o.policy(financed=true)
            val bad=listOf(i.copy(amountMinor=2999L),i.copy(expectedFinanceRevision=1L),
                i.copy(account=FinanceAccountId.of("missing")),i.copy(chat=ConversationId("wrong-chat")),
                i.copy(financedTerms=terms.copy(currency=FinanceCurrencyCode.of("USD"))),
                i.copy(financedTerms=terms.copy(firstDuePeriod=terms.acceptedPeriod)),
                i.copy(financedTerms=terms.copy(installments=7)),
                i.copy(financedTerms=terms.copy(expiresAt=i.effectiveAt-1L)),
                i.copy(financedTerms=terms.copy(source=terms.source.copy(source="external-finance"))))
            bad.forEach { denied(o.perform(open(it,d.workspaceRevision))) }
            val p=display(o.perform(open(i,d.workspaceRevision)))
            val changed=i.copy(financedTerms=terms.copy(source=terms.source.copy(source="beta-local:other")))
            denied(o.perform(open(changed,p.workspaceRevision)))
            denied(o.perform(open(i.copy(financedTerms=null),p.workspaceRevision)))
            val a=display(o.perform(action(i,p,BetaFinanceGesture.APPROVE)))
            val apply=action(i,a,BetaFinanceGesture.APPLY,epoch);o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisCombinedPurchaseDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeFinanceDev()}
            });assertTrue(reached)
        }
        f.unchanged(before);assertEquals(0L,f.count("SELECT count(*) FROM finance_schedule"))
    }
    @Test fun q04LostAckFinancingAfterRealExpiryNoReplayAndForeignRoot() {
        val f=Fixture();val d=f.funded();val before=f.ledger()
        lateinit var i:BetaCombinedPurchaseIntent;lateinit var a:BetaFinanceDisplay
        f.owner().use { o ->
            val epoch=o.policy(financed=true);i=financedIntent(lifetime=300_000L);a=o.approved(i,d.workspaceRevision)
            val apply=action(i,a,BetaFinanceGesture.APPLY,epoch);o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply) {
                if(it==BetaGenesisCombinedPurchaseDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost acknowledgement")}
            });assertTrue(reached);denied(o.execute(apply));assertFalse(o.perform(apply) is BetaFinanceResult.Observed)
        }
        f.exactFinancing(before,i,3L)
        val terms=checkNotNull(i.financedTerms);val remaining=terms.expiresAt-System.currentTimeMillis()
        if(remaining>=0L)Thread.sleep(remaining+10L)
        assertTrue(System.currentTimeMillis()>=terms.expiresAt)
        val recovered=f.owner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision())))
            assertNotNull(r.receipt);assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER))).receipt)
            val changed=i.copy(financedTerms=terms.copy(source=terms.source.copy(source="beta-local:changed")))
            denied(o.perform(action(changed,r,BetaFinanceGesture.RECOVER)))
            r
        }
        val foreign=Fixture();val foreignAccount=foreign.createAccount()
        foreign.owner().use { o -> denied(o.perform(action(i,recovered,BetaFinanceGesture.RECOVER,rev=foreignAccount.workspaceRevision))) }
        f.exactFinancing(before,i,3L)
        assertEquals(0L,foreign.purchases());assertEquals(0L,foreign.count("SELECT count(*) FROM finance_schedule"))
        assertEquals(1L,foreign.receipts())
    }

    private fun creditClaim(i:BetaCombinedPurchaseIntent, paid:BetaFinanceDisplay,f:Fixture):BetaW07LinkedCreditDeclaration {
        val t=checkNotNull(i.paidTerms?.deferred)
        val now=System.currentTimeMillis()
        assertTrue(now>=t.earliestAt && now<t.deadlineExclusive)
        return BetaW07LinkedCreditDeclaration(paid.context,checkNotNull(paid.receipt).receiptId,t.campaign,t.amountMinor,
            now,DeferredFinance.Observation("beta-local:accredited-manual",1L,now),f.ledger().revision)
    }
    private fun BetaGenesisCombinedPurchaseDev.creditPolicy():Long {
        val a=BetaCombinedPurchasePolicyAction(account.accountId,RealityW06Sql16PinnedCore.PolicyChange.Admit(null,System.currentTimeMillis()+800_000L),credit=true)
        assertNull(changePolicy(a));confirmFinanceAdminDev(a);return checkNotNull(changePolicy(a))
    }
    private fun BetaGenesisCombinedPurchaseDev.creditReview(i:BetaCombinedPurchaseIntent,c:BetaW07LinkedCreditDeclaration,rev:Long):BetaFinanceDisplay {
        val pending=display(perform(open(i,rev).copy(linkedCredit=c)))
        assertEquals(ConversationPlanReviewState.PENDING,pending.state)
        return display(perform(action(i,pending,BetaFinanceGesture.APPROVE).copy(linkedCredit=c)))
    }
    private fun Fixture.assertLinkedCredit(before:FinanceSnapshot) {
        val after=ledger()
        assertEquals(before.accounts,after.accounts)
        assertEquals(before.revision+1,after.revision)
        assertEquals(before.ledgerMinor(account.accountId)+300L,after.ledgerMinor(account.accountId))
        assertTrue(after.entries.containsAll(before.entries))
        assertEquals(before.entries.size+1,after.entries.size)
        val added=after.entries.single{ it !in before.entries }
        assertEquals(FinanceEntryKind.INCOME,added.kind)
        assertEquals(300L,added.amountMinor)
        assertTrue(checkNotNull(added.provenanceLabel).startsWith("w07-credit:v1:"))
        assertEquals(1L,purchases());assertEquals(4L,receipts());assertEquals(4L,committed());noStock()
    }
    @Test fun r01AccreditedBenefitOneIncomeAndOriginalReceipt() {
        val f=Fixture();val d=f.funded()
        f.owner().use { o ->
            val i=paidIntent(benefit=true);val cash=o.policy()
            val paid=o.commitObserved(action(i,o.approved(i,d.workspaceRevision),BetaFinanceGesture.APPLY,cash),f)
            val before=f.ledger();val claim=creditClaim(i,paid,f)
            val a=o.creditReview(i,claim,paid.workspaceRevision)
            val label=f.reviewText(a.context.reviewId)
            assertTrue(label.contains("Reintegro local sintético acreditado")&&label.contains(claim.originalReceipt.value))
            assertEquals(before,f.ledger())
            val epoch=o.creditPolicy()
            val c=o.commitObserved(action(i,a,BetaFinanceGesture.APPLY,epoch).copy(linkedCredit=claim),f)
            assertNotNull(c.receipt);assertNotEquals(paid.receipt,c.receipt)
            f.assertLinkedCredit(before)
            val recovered=display(o.perform(action(i,c,BetaFinanceGesture.RECOVER).copy(linkedCredit=claim)))
            assertEquals(c.receipt,recovered.receipt)
            val origin=display(o.perform(action(i,paid,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision())))
            assertEquals(paid.receipt,origin.receipt)
            denied(o.perform(open(i,f.workspaceRevision()).copy(linkedCredit=claim)))
            f.assertLinkedCredit(before)
        }
    }
    @Test fun r02OriginAccreditationAndPolicyStrictlyScoped() {
        val f=Fixture();val d=f.funded()
        f.owner().use { o ->
            val i=paidIntent(benefit=true);val cash=o.policy()
            val paid=o.commitObserved(action(i,o.approved(i,d.workspaceRevision),BetaFinanceGesture.APPLY,cash),f)
            val before=f.ledger();val claim=creditClaim(i,paid,f)
            val invalid=listOf(claim.copy(campaign="other"),claim.copy(amountMinor=301),
                claim.copy(originalReceipt=ReceiptId("foreign-receipt")),
                claim.copy(expectedFinanceRevision=claim.expectedFinanceRevision+1),
                claim.copy(receivedAt=checkNotNull(i.paidTerms?.deferred).deadlineExclusive),
                claim.copy(evidence=claim.evidence.copy(source="external-unverified")))
            invalid.forEach{denied(o.perform(open(i,paid.workspaceRevision).copy(linkedCredit=it)))}
            val changed=i.copy(paidTerms=checkNotNull(i.paidTerms).copy(priceSource=checkNotNull(i.paidTerms).priceSource.copy(reference="beta-local:changed")))
            denied(o.perform(open(changed,paid.workspaceRevision).copy(linkedCredit=claim)))
            denied(o.perform(open(i,paid.workspaceRevision)))
            val a=o.creditReview(i,claim,paid.workspaceRevision)
            val apply=action(i,a,BetaFinanceGesture.APPLY,cash).copy(linkedCredit=claim)
            o.confirmWorkspaceGestureDev(apply);o.confirmHouseholdGestureDev(apply)
            denied(o.execute(apply))
            denied(o.perform(apply))
            assertEquals(before,f.ledger());assertEquals(3L,f.receipts());assertEquals(1L,f.purchases())
            val epoch=o.creditPolicy()
            val c=o.commitObserved(apply.copy(expectedPolicyEpoch=epoch),f)
            assertNotNull(c.receipt);f.assertLinkedCredit(before)
        }
    }
    @Test fun r03LateRevocationRollbackCreditOnly() {
        val f=Fixture();val d=f.funded()
        f.owner().use { o ->
            val i=paidIntent(benefit=true);val cash=o.policy()
            val paid=o.commitObserved(action(i,o.approved(i,d.workspaceRevision),BetaFinanceGesture.APPLY,cash),f)
            val before=f.ledger();val claim=creditClaim(i,paid,f)
            val a=o.creditReview(i,claim,paid.workspaceRevision);val epoch=o.creditPolicy()
            val apply=action(i,a,BetaFinanceGesture.APPLY,epoch).copy(linkedCredit=claim)
            o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){
                if(it==BetaGenesisCombinedPurchaseDev.Edge.BEFORE_REALITY_COMMIT){reached=true;o.revokeHouseholdDev()}
            })
            assertTrue(reached);assertEquals(before,f.ledger());assertEquals(3L,f.receipts())
            assertEquals(3L,f.committed());assertEquals(1L,f.purchases())
            assertFalse(o.perform(apply.copy(expectedWorkspaceRevision=f.workspaceRevision())) is BetaFinanceResult.Observed)
            assertFalse(o.perform(action(i,a,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision()).copy(linkedCredit=claim)) is BetaFinanceResult.Observed)
            assertEquals(before,f.ledger());f.noStock()
        }
    }
    @Test fun r04LostCreditAckReopenRecoverNoReplayAndForeignRoot() {
        val f=Fixture();val d=f.funded();val i=paidIntent(benefit=true,lifetime=900_000L)
        lateinit var before:FinanceSnapshot;lateinit var claim:BetaW07LinkedCreditDeclaration;lateinit var a:BetaFinanceDisplay
        f.owner().use { o ->
            val cash=o.policy();val paid=o.commitObserved(action(i,o.approved(i,d.workspaceRevision),BetaFinanceGesture.APPLY,cash),f)
            before=f.ledger();claim=creditClaim(i,paid,f);a=o.creditReview(i,claim,paid.workspaceRevision)
            val apply=action(i,a,BetaFinanceGesture.APPLY,o.creditPolicy()).copy(linkedCredit=claim)
            o.grant(apply);var reached=false
            assertEquals(BetaFinanceResult.Unknown,o.executeForTest(apply){if(it==BetaGenesisCombinedPurchaseDev.Edge.AFTER_REALITY_COMMIT){reached=true;error("lost credit acknowledgement")}})
            assertTrue(reached);denied(o.execute(apply));f.assertLinkedCredit(before)
        }
        val recovered=f.owner().use { o ->
            val r=display(o.perform(action(i,a,BetaFinanceGesture.RECOVER,rev=f.workspaceRevision()).copy(linkedCredit=claim)))
            assertNotNull(r.receipt)
            assertEquals(r.receipt,display(o.perform(action(i,r,BetaFinanceGesture.RECOVER).copy(linkedCredit=claim))).receipt)
            r
        }
        val foreign=Fixture();val foreignAccount=foreign.createAccount()
        foreign.owner().use { o ->
            denied(o.perform(action(i,recovered,BetaFinanceGesture.RECOVER,rev=foreignAccount.workspaceRevision).copy(linkedCredit=claim)))
        }
        assertEquals(1L,foreign.receipts());assertEquals(0L,foreign.purchases())
        f.assertLinkedCredit(before)
        assertEquals(PackageManager.PERMISSION_DENIED,app.checkSelfPermission(Manifest.permission.INTERNET))
    }

}
