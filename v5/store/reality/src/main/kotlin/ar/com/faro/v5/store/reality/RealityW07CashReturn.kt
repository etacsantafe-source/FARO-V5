package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.W07DeferredFinance as D

/** The Finance owner supplies a positive returned-money fact and observed linked-credit state. */
data class RealityW07CashReturn(
    val fact: D.ReturnFact,
    val creditHistory: D.CreditHistory,
) {
    internal fun seal(db: SQLiteConnection, origin: RealityW06DevUndoOriginReader.Origin, paidAt: Long, now: Long): String? {
        val scope = D.Scope(origin.principal, origin.source.id, origin.source.sequence, FinanceAccountId.of(origin.accountId), origin.currency)
        val paid = D.PaidOrigin(D.Purchase(scope, origin.purchaseRef), origin.receipt.receiptId, origin.amountMinor, paidAt)
        if (fact.origin != paid || fact.returnedAt < origin.committedAtMs) return null
        val candidate = D.reversal(fact, creditHistory, scope, now) ?: return null
        if (now - candidate.noCreditEvidence.at > 30_000L || hasCredit(db, origin)) return null
        return CanonicalHashBuilder.domain("faro.w07.return.proof.v1")
            .string("key", candidate.key).string("receipt", origin.receipt.receiptId.value)
            .string("tx", origin.receipt.transactionId.value).string("plan", origin.receipt.planFingerprint.value)
            .string("minor", fact.returnedMinor.toString()).string("returnedAt", fact.returnedAt.toString())
            .string("returnSource", fact.evidence.source).string("returnRevision", fact.evidence.revision.toString())
            .string("returnObserved", fact.evidence.at.toString()).string("creditSource", candidate.noCreditEvidence.source)
            .string("creditRevision", candidate.noCreditEvidence.revision.toString())
            .string("creditObserved", candidate.noCreditEvidence.at.toString()).sha256Hex()
    }

    companion object {
        internal fun keyOfLinkedCredit(origin: RealityW06DevUndoOriginReader.Origin): String =
            "w07-credit:" + CanonicalHashBuilder.domain("faro.w07-credit.v1")
                .string("principal", origin.principal).string("generation", origin.source.id)
                .string("sequence", origin.source.sequence.toString()).string("purchase", origin.purchaseRef)
                .string("receipt", origin.receipt.receiptId.value).sha256Hex()

        internal fun hasCredit(db: SQLiteConnection, origin: RealityW06DevUndoOriginReader.Origin): Boolean {
            val key = keyOfLinkedCredit(origin)
            return db.prepare("SELECT 1 FROM finance_entry WHERE entry_id=? OR provenance_label=? LIMIT 1").use {
                it.bindText(1, key)
                it.bindText(2, RealityW07AfterSaleCredit.sourceLink(origin.receipt, key))
                it.step()
            }
        }

        internal fun marker(key: String, seal: String) = DependencyStamp(
            AuthorityBoundaryId("w07-cash-return"), DependencyKey(key + ":return"), DependencyStampValue(seal),
        )

        internal fun sealedReturn(plan: PreparedPlanView, key: String): String? =
            plan.applyPlan.nodesInTopologicalOrder().firstOrNull()?.preparedOperation?.dependencyStamps?.asCanonicalList()
                ?.singleOrNull { it.authorityBoundary.value == "w07-cash-return" && it.dependencyKey.value == key + ":return" }
                ?.observedValue?.value?.takeIf { Regex("[0-9a-f]{64}").matches(it) }
    }
}
