package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdNeedQuantity
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class Sql16DevW06CanonicalReviewTest {
    private val generation = HouseholdReviewGeneration("dev-generation", 5L)
    private val ars = FinanceCurrencyCode.of("ARS")
    private val account = FinanceAccountSnapshot(FinanceAccountId.of("cash"), FinanceAccountDisplayName.of("Efectivo"),
        ars, FinanceAccountNature.CASH, 0L)
    private val household = Sql16DevW06CanonicalReview.HouseholdFact(
        HouseholdManualPurchaseReview(generation, "local", "epoch", "purchase", "rice",
            HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT)), ars, 150L, 20L,
    )
    private val finance = Sql16DevW06CanonicalReview.FinanceFact("local", generation, account, 73L, FinanceEntryRecord(
        FinanceEntryId.of("ui-draft"), account.accountId, 150L, FinanceEntryKind.EXPENSE,
        FinanceEntryConcept.of("Compra"), FinanceEntryCategory.of("Cocina"), 1L, 1L,
    ))
    private val householdContract = OperationContractDescriptor(HouseholdManualPurchaseReview.OPERATION,
        CapabilityId("N-036"), ExecutorId("household"), ExecutionProfile.REALITY_MUTATION,
        ContractVersion("1"), ContractFingerprint("household-v1"), ContractExposure.BINDABLE)
    private val financeContract = OperationContractDescriptor(FinanceOperations.ENTRY_RECORD,
        FinanceOperations.CAPABILITY_ID, FinanceOperations.EXECUTOR_ID, ExecutionProfile.REALITY_MUTATION,
        ContractVersion("1"), ContractFingerprint("finance-v1"), ContractExposure.BINDABLE)

    private fun review(hc: OperationContractDescriptor = householdContract, fc: OperationContractDescriptor = financeContract) =
        Sql16DevW06CanonicalReview(OperationContractLookupPort { operation ->
            when (operation) {
                HouseholdManualPurchaseReview.OPERATION -> hc
                FinanceOperations.ENTRY_RECORD -> fc
                else -> null
            }
        })

    @Test
    fun hasTwoStableOrderedNodesAndDeterministicExpenseIdentity() {
        val r = review()
        val a = requireNotNull(r.prepare(household, finance))
        val b = requireNotNull(r.prepare(household, finance.copy(expense = finance.expense.copy(entryId = FinanceEntryId.of("other-ui-draft")))))
        val nodes = PreparedPlanEnvelopeCodec.decode(a.envelope()).applyPlan.nodesInTopologicalOrder()
        assertArrayEquals(a.envelope(), b.envelope())
        assertEquals(listOf("w06.purchase", "w06.expense"), nodes.map { it.nodeId.value })
        assertEquals(setOf(nodes[0].nodeId), nodes[1].dependsOn)
        assertEquals(setOf("household", "finance"), nodes.flatMap { n ->
            n.preparedOperation.dependencyStamps.asCanonicalList().map { it.authorityBoundary.value }
        }.toSet())
        val expense = requireNotNull(FinanceEntryRecordPayload.decode(nodes[1].preparedOperation.payload))
        assertEquals(a.key.value, expense.entryId.value)
        assertEquals(a.key.value, expense.provenanceLabel)
    }

    @Test
    fun priceAndCurrencyAreBoundButDoNotChangePurchaseIdentity() {
        val r = review()
        val a = requireNotNull(r.prepare(household, finance))
        val dollar = FinanceCurrencyCode.of("USD")
        assertNull(r.prepare(household.copy(currency = dollar), finance))
        assertNull(r.prepare(household.copy(totalMinor = 199L), finance))
        for (q in listOf(
            requireNotNull(r.prepare(household.copy(currency = dollar), finance.copy(account = account.copy(currency = dollar)))),
            requireNotNull(r.prepare(household.copy(totalMinor = 199L), finance.copy(expense = finance.expense.copy(amountMinor = 199L)))),
        )) {
            assertEquals(a.key, q.key)
            assertNotEquals(a.plan.planFingerprint, q.plan.planFingerprint)
        }
    }

    @Test
    fun accountAndRevisionsInvalidateAnExistingReview() {
        val r = review()
        val a = requireNotNull(r.prepare(household, finance))
        val newAccount = account.copy(accountId = FinanceAccountId.of("different"))
        assertNull(r.prepare(household, finance.copy(account = newAccount)))
        val changedFinance = finance.copy(account = newAccount, expense = finance.expense.copy(accountId = newAccount.accountId))
        assertEquals(a.key, requireNotNull(r.prepare(household, changedFinance)).key)
        assertNull(r.verify(a.envelope(), a.plan.planFingerprint, household, changedFinance))
        assertNull(r.verify(a.envelope(), a.plan.planFingerprint, household.copy(quoteRevision = 21L), finance))
        assertNull(r.verify(a.envelope(), a.plan.planFingerprint, household, finance.copy(accountRevision = 74L)))
    }

    @Test
    fun refusesCrossOwnerFactsWrongCapabilityAndIncome() {
        val r = review()
        assertNull(r.prepare(household, finance.copy(principal = "other")))
        assertNull(r.prepare(household, finance.copy(generation = generation.copy(sequence = 6L))))
        assertNull(r.prepare(household.copy(totalMinor = 0L), finance))
        assertNull(r.prepare(household, finance.copy(expense = finance.expense.copy(kind = FinanceEntryKind.INCOME))))
        assertNull(review(fc = financeContract.copy(operationId = FinanceOperations.DEBT_PAYMENT_RECORD)).prepare(household, finance))
        assertNull(review(hc = householdContract.copy(capabilityId = CapabilityId("other"))).prepare(household, finance))
    }

    @Test
    fun verifiesOnlyExactEnvelopeAndCurrentContracts() {
        val r = review()
        val a = requireNotNull(r.prepare(household, finance))
        val accepted = requireNotNull(r.verify(a.envelope(), a.plan.planFingerprint, household, finance))
        assertEquals(a.key, accepted.key)
        val altered = a.envelope().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertNull(r.verify(altered, a.plan.planFingerprint, household, finance))
        val single = PreparedPlan.of(a.plan.applyPlan.nodesInTopologicalOrder().first())
        assertNull(r.verify(PreparedPlanEnvelopeCodec.encode(single), single.planFingerprint, household, finance))
        assertNull(review(fc = financeContract.copy(contractVersion = ContractVersion("2")))
            .verify(a.envelope(), a.plan.planFingerprint, household, finance))
    }
}
