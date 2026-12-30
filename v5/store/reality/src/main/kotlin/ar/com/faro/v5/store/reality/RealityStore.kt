package ar.com.faro.v5.store.reality

import ar.com.faro.v5.kernel.apply.ApplyBindingResolution
import ar.com.faro.v5.kernel.apply.ApplyTransactionAuthorizationPort
import ar.com.faro.v5.kernel.apply.ApplyTransactionExecution
import ar.com.faro.v5.kernel.apply.ApplyTransactionExecutor
import ar.com.faro.v5.kernel.apply.ApplyTransactionFinalCommitGate
import ar.com.faro.v5.kernel.apply.ApplyTransactionRejection
import ar.com.faro.v5.kernel.apply.ResolvedApplyBinding
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.ExecutionProfile
import ar.com.faro.v5.kernel.contracts.ApplyPlanNode
import ar.com.faro.v5.kernel.contracts.OperationBindingDescriptor
import ar.com.faro.v5.kernel.contracts.OperationBindingExecutionResult
import ar.com.faro.v5.kernel.contracts.PreparedOperation
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.owner.finance.api.FinanceProtectionCommand
import ar.com.faro.v5.owner.finance.api.FinanceCreditCommand
import ar.com.faro.v5.owner.finance.api.FinanceProtectionWritePort
import ar.com.faro.v5.owner.finance.api.FinanceCreditWritePort
import ar.com.faro.v5.owner.finance.api.FinanceProtectionObservation
import ar.com.faro.v5.owner.finance.api.FinanceCreditObservation
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenUndoReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenPreparationReview
import ar.com.faro.v5.owner.household.api.HouseholdPreparedFoodReview
import ar.com.faro.v5.owner.household.api.HouseholdPreparedFoodAction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.driver.bundled.SQLITE_OPEN_URI
import java.nio.file.Path
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.ConnectionResourceLifetime
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.kernel.contracts.suppressResourceClose
import ar.com.faro.v5.kernel.contracts.OperationBindingPort
import ar.com.faro.v5.kernel.contracts.OperationRevalidationPort
import ar.com.faro.v5.kernel.contracts.OperationContractLookupPort
import ar.com.faro.v5.kernel.contracts.ApplyAttemptIdentity
import ar.com.faro.v5.kernel.contracts.ApplyAttemptIdentityPort
import ar.com.faro.v5.kernel.contracts.ApplyAttemptJournalState
import ar.com.faro.v5.kernel.contracts.ApplyAttemptLookupPort
import ar.com.faro.v5.kernel.contracts.ApplyAttemptSnapshot
import ar.com.faro.v5.kernel.contracts.ApplyCommitPort
import ar.com.faro.v5.kernel.contracts.AtomicApplyTransactionDecision
import ar.com.faro.v5.kernel.contracts.AtomicApplyTransactionPort
import ar.com.faro.v5.kernel.contracts.AuthorityBoundaryId
import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.DependencyKey
import ar.com.faro.v5.kernel.contracts.DependencyStampLookupPort
import ar.com.faro.v5.kernel.contracts.DependencyStampValue
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.ExecutionReceiptLookupPort
import ar.com.faro.v5.kernel.contracts.EffectId
import ar.com.faro.v5.kernel.contracts.IdempotencyKey
import ar.com.faro.v5.kernel.contracts.OutboxEffectIntent
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.kernel.contracts.PreparedPlanView
import ar.com.faro.v5.kernel.contracts.RealityTransactionScope
import ar.com.faro.v5.kernel.contracts.ReceiptId
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview
import ar.com.faro.v5.owner.household.api.HouseholdStockReceiveReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration
import ar.com.faro.v5.owner.household.api.HouseholdNeedReview
import ar.com.faro.v5.owner.household.spi.HouseholdNeedChange
import ar.com.faro.v5.owner.household.spi.HouseholdNeedPersistencePort
import ar.com.faro.v5.owner.household.spi.HouseholdNeedsSnapshot
import ar.com.faro.v5.owner.profile.api.DeclaredDisplayName
import ar.com.faro.v5.owner.profile.api.ProfileFieldProvenance
import ar.com.faro.v5.owner.profile.api.ProfileSnapshot
import ar.com.faro.v5.owner.profile.spi.ProfilePersistencePort
import ar.com.faro.v5.owner.finance.api.FinanceBudgetChange
import ar.com.faro.v5.owner.finance.api.FinanceBudgetCoverage
import ar.com.faro.v5.owner.finance.api.FinanceBudgetObservation
import ar.com.faro.v5.owner.finance.api.FinanceBudgetKey
import ar.com.faro.v5.owner.finance.api.FinanceBudgetQuery
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentCalendar
import ar.com.faro.v5.owner.finance.api.FinanceBudgetReadPort
import ar.com.faro.v5.owner.finance.api.FinanceBudgetWritePort
import ar.com.faro.v5.owner.finance.api.FinanceAccountCreate
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceAccountNature
import ar.com.faro.v5.owner.finance.api.FinanceAccountSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceAccountDisplayName
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.FinanceFxCommand
import ar.com.faro.v5.owner.finance.api.FinanceFxWritePort
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceEntryRecord
import ar.com.faro.v5.owner.finance.api.FinanceCalendarItem
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentCalendarQuery
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentId
import ar.com.faro.v5.owner.finance.api.FinanceEntrySnapshot
import ar.com.faro.v5.owner.finance.api.FinanceEntryId
import ar.com.faro.v5.owner.finance.api.FinanceEntryKind
import ar.com.faro.v5.owner.finance.api.FinanceEntryConcept
import ar.com.faro.v5.owner.finance.api.FinanceEntryCategory
import ar.com.faro.v5.owner.finance.api.FinanceOperations
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentCreate
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentCalendarReadPort
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentLifecyclePort
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentPaymentPort
import ar.com.faro.v5.owner.finance.api.FinanceCommitmentWritePort
import ar.com.faro.v5.owner.finance.api.FinanceTransferRecord
import ar.com.faro.v5.owner.finance.api.FinanceTransferWritePort
import ar.com.faro.v5.owner.finance.spi.FinancePersistencePort
import ar.com.faro.v5.owner.objectives.api.ObjectiveDetail
import ar.com.faro.v5.owner.objectives.api.ObjectiveDetails
import ar.com.faro.v5.owner.objectives.api.ObjectiveId
import ar.com.faro.v5.owner.objectives.api.ObjectiveRecord
import ar.com.faro.v5.owner.objectives.api.ObjectiveSnapshot
import ar.com.faro.v5.owner.objectives.api.ObjectiveStatus
import ar.com.faro.v5.owner.objectives.api.ObjectiveTitle
import ar.com.faro.v5.owner.objectives.spi.ObjectivePersistencePort
import ar.com.faro.v5.owner.matters.api.MatterDetail
import ar.com.faro.v5.owner.matters.api.MatterDetails
import ar.com.faro.v5.owner.matters.api.MatterId
import ar.com.faro.v5.owner.matters.api.MatterRecord
import ar.com.faro.v5.owner.matters.api.MatterSnapshot
import ar.com.faro.v5.owner.matters.api.MatterStatus
import ar.com.faro.v5.owner.matters.api.MatterTitle
import ar.com.faro.v5.owner.matters.spi.MatterPersistencePort
import ar.com.faro.v5.owner.reminders.api.*
import ar.com.faro.v5.owner.monthlyplan.api.*
import ar.com.faro.v5.owner.reminders.spi.ReminderPersistencePort
import ar.com.faro.v5.owner.reminders.spi.ReminderMutationPersistencePort
import ar.com.faro.v5.owner.reminders.spi.ReminderCancellationPersistencePort
import ar.com.faro.v5.owner.reminders.spi.ReminderOwnerDependency
import ar.com.faro.v5.owner.monthlyplan.spi.MonthlyPlanPersistencePort
import ar.com.faro.v5.owner.monthlyplan.spi.MonthlyPlanCancellationPersistencePort
import ar.com.faro.v5.owner.monthlyplan.spi.MonthlyPlanOwnerDependency
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID

/**
 * N031: READ ONLY owner ports from one canonical Reality8 generation.
 * This type is not an ACL grant and is not a backup/export capability.
 */
data class RealityPlanningDueReadOwners(
    val reminders: ReminderSnapshotReadApi,
    val monthlyPlan: MonthlyPlanSnapshotReadApi,
)

data class RealityHousehold16PlanningSnapshot(
    val kitchen: Household16KitchenBackupRows,
    val stock: RealityHousehold15ConsumptionRows,
)

/** Inert immutable typed SQL16 read cut. Not an Apply admission or a Kitchen grant. */
data class RealitySmartCompraReadSnapshot(
    val needs: HouseholdNeedsSnapshot,
    val stock: RealityHousehold15ConsumptionRows,
    val asOfMs: Long,
)

/** Explicit read request; no caller-supplied principal, generation or clock. */
data class RealityBetaFinanceProductQuery(
    val currency: FinanceCurrencyCode,
    val zone: java.time.ZoneId,
    val from: YearMonth,
    val through: YearMonth,
    val budgetKey: FinanceBudgetKey? = null,
    val includeMonthClose: Boolean = false,
) {
    init {
        require(currency.value in setOf("ARS","USD"))
        require(from.year in 1..9999 && through.year in 1..9999 &&
            java.time.temporal.ChronoUnit.MONTHS.between(from,through) in 0L..120L)
        require(budgetKey == null || (budgetKey.currency == currency && budgetKey.period in from..through))
    }
}

/** All native projections captured in one authenticated SQL16 Reality read transaction.
 * The budget query is a native civil-month observation of this cut, not historical reconstruction. */
data class RealityBetaFinanceProductReadSnapshot(
    val query: RealityBetaFinanceProductQuery,
    val dashboard: RealityProductFinanceDashboard,
    val calendar: FinanceCommitmentCalendar,
    val budget: FinanceBudgetObservation?,
    val monthClose: ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Point? = null,
    val reconciliation: RealityAlphaFinanceReconciliation? = null,
    val protection: FinanceProtectionObservation? = null,
    val credit: FinanceCreditObservation? = null,
)

/** Inert actual-versus-expected read, exact links only, never payment authority. */
data class RealityAlphaFinanceReconciliationRow(
    val identity:String,val title:String?,val direction:FinanceEntryKind,
    val expectedMinor:Long,val confirmedMinor:Long,val outstandingMinor:Long,
    val linkedEntryIds:List<FinanceEntryId>,val materialized:Boolean,
)
data class RealityAlphaFinanceReconciliation(
    val month:YearMonth,val revision:Long,val complete:Boolean,
    val rows:List<RealityAlphaFinanceReconciliationRow>,val unlinkedActual:List<FinanceEntrySnapshot>,
)

class RealityStore(
    fileName: String,
    driver: SQLiteDriver = BundledSQLiteDriver(),
    private val transactionIdFactory: () -> TransactionId = {
        TransactionId("tx-" + UUID.randomUUID())
    },
    private val receiptIdFactory: () -> ReceiptId = {
        ReceiptId("receipt-" + UUID.randomUUID())
    },
    private val materialWriteGate: MaterialWriteGate? = null,
    private val receiptClockEpochMillis: () -> Long = System::currentTimeMillis,
    /** Explicit quarantined STAGED schema8 only; default schema7 remains untouched. */
    private val planningStage8: Boolean = false,
    /** STAGED schema9 only. Defaults OFF; cannot activate from normal openers. */
    private val financeStage9: Boolean = false,
    /** Exact schema9 already admitted by the isolated active generation owner. */
    private val financeActive9: Boolean = false,
    /** Explicit sealed Reality10 archive projection; the generation owner holds the lease. */
    private val householdStage10ReadOnly: Boolean = false,
    /** Trusted generation fence for the isolated, read-only Household10 session. */
    private val householdActive10Dev: (() -> Boolean)? = null,
    private val householdNeedsWritableDev: Boolean = false,
    private val householdStage12ReadOnly: Boolean = false,
    private val householdStage13ReadOnly: Boolean = false,
    private val householdActive13DevReadOnly: (() -> Boolean)? = null,
    private val householdActive12DevReadOnly: (() -> Boolean)? = null,
    private val householdPurchaseWritableDev: Boolean = false,
    private val householdStockReceiveWritableDev: Boolean = false,
    private val householdStockCompensationWritableDev: Boolean = false,
    private val householdStage14ReadOnly: Boolean = false,
    /** Exact SQL15 sealed archive capture only; no writes or ACTIVE owner. */
    private val householdStage15ReadOnly: Boolean = false,
    /** Exact SQL16 STAGED read-only profile. Never an ACTIVE or Apply admission. */
    private val householdStage16ReadOnly: Boolean = false,
    /** SQL16 WAL-aware DEV host read: no immutable URI, no stock writer or Apply grant. */
    private val householdActive16DevReadOnly: (() -> Boolean)? = null,
    /** Separate WAL-aware one-shot SQL15 DEV host read. Never supplies Apply. */
    private val householdActive15DevReadOnly: (() -> Boolean)? = null,
    private val householdActive14DevReadOnly: (() -> Boolean)? = null,
    /** Isolated DEV only; no shipping writer. */
    private val householdStockReservationWritableDev: Boolean = false,
    /** Separate SQL15 DEV-only reservation owner, never inherited from SQL14 or consumption. */
    private val householdStockReservation15WritableDev: Boolean = false,
    /** Explicit SQL15 DEV-only flag; never opened by shipping roots. */
    private val householdStockConsumptionWritableDev: Boolean = false,
    /** Isolated SQL15 Undo-only admission; never inherited from consumption. */
    private val householdStockConsumptionUndoWritableDev: Boolean = false,
    private val householdRecipeSaveWriteDev: Household16RecipeDevWriteAdmission? = null,
    private val w06AtomicDev: RealityW06Sql16AtomicAdmission? = null,
    private val objectiveCreateSql16Dev: Sql16DevObjectiveCreateAdmission? = null,
    private val matterCreateSql16Dev: Sql16DevMatterCreateAdmission? = null,
    private val reminderSql16Dev: Sql16DevReminderAdmission? = null,
    private val financeBudgetSql16Dev: Sql16DevFinanceBudgetAdmission? = null,
    private val financeAccountSql16Dev: Sql16DevFinanceAccountCreateAdmission? = null,
    private val financeExpenseSql16Dev: Sql16DevFinanceExpenseAdmission? = null,
    private val financeTransferSql16Dev: Sql16DevFinanceTransferAdmission? = null,
    private val financeIncomeSql16Dev: Sql16DevFinanceIncomeAdmission? = null,
    private val smartCompraSql16Dev: Sql16DevSmartCompraWriteAdmission? = null,
    private val householdNeedsSql16Dev: Sql16DevHouseholdNeedsAdmission? = null,
    private val financeCommitmentSql16Dev: Sql16DevFinanceCommitmentAdmission? = null,
    private val financeCommitmentPaymentSql16Dev: Sql16DevFinanceCommitmentPaymentAdmission? = null,
    private val financeProtectionSql16Dev: Sql16DevFinanceProtectionAdmission? = null,
    private val financeCreditSql16Dev: Sql16DevFinanceCreditAdmission? = null,
    private val financeFxSql16Dev: Sql16DevFinanceFxAdmission? = null,
) : AtomicApplyTransactionPort,
    ApplyCommitPort,
    DependencyStampLookupPort,
    ProfilePersistencePort,
    AutoCloseable {

    private val household12WritableDev get() = householdPurchaseWritableDev || householdStockReceiveWritableDev
    private val lock = Any()
    /** Opt-in staged V2; never activate without one shared five-owner gate. */
    private fun <T> withMaterialAdmission(block: () -> T): T =
        materialWriteGate?.withMaterialWrite(block) ?: block()
    private val financeBudgetWriteSql16 get() = financeBudgetSql16Dev?.writable == true
    private val exactWriteSql16 get() =
        reminderSql16Dev != null || objectiveCreateSql16Dev?.writable == true || matterCreateSql16Dev?.writable == true || financeBudgetWriteSql16 || financeCommitmentSql16Dev?.writable == true || financeCommitmentPaymentSql16Dev?.writable == true || financeProtectionSql16Dev?.writable == true || financeCreditSql16Dev?.writable == true || financeFxSql16Dev?.writable == true ||
            financeAccountSql16Dev?.writable == true || financeExpenseSql16Dev?.writable == true ||
            financeTransferSql16Dev?.writable == true || financeIncomeSql16Dev?.writable == true || smartCompraSql16Dev?.writable == true || householdNeedsSql16Dev?.writable == true
    private fun checkExactWriteSql16Live() {
        when {
            reminderSql16Dev != null -> reminderSql16Dev.checkLive()
            householdNeedsSql16Dev != null -> householdNeedsSql16Dev.checkLive()
            smartCompraSql16Dev != null -> smartCompraSql16Dev.checkLive()
            objectiveCreateSql16Dev != null -> objectiveCreateSql16Dev.checkLive()
            matterCreateSql16Dev != null -> matterCreateSql16Dev.checkLive()
            financeTransferSql16Dev != null -> financeTransferSql16Dev.checkLive()
            financeExpenseSql16Dev != null -> financeExpenseSql16Dev.checkLive()
            financeIncomeSql16Dev != null -> financeIncomeSql16Dev.checkLive()
            financeAccountSql16Dev != null -> financeAccountSql16Dev.checkLive()
            financeCommitmentSql16Dev != null -> financeCommitmentSql16Dev.checkLive()
            financeCommitmentPaymentSql16Dev != null -> financeCommitmentPaymentSql16Dev.checkLive()
            financeProtectionSql16Dev != null -> financeProtectionSql16Dev.checkLive()
            financeCreditSql16Dev != null -> financeCreditSql16Dev.checkLive()
            financeFxSql16Dev != null -> financeFxSql16Dev.checkLive()
            else -> checkNotNull(financeBudgetSql16Dev).checkLive()
        }
    }
    private val connection: SQLiteConnection = run {
        reminderSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdNeedsSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate); it.checkLive()
        }
        householdNeedsSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null &&
                financeExpenseSql16Dev == null && financeTransferSql16Dev == null && financeIncomeSql16Dev == null &&
                smartCompraSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate);it.checkLive()
        }
        smartCompraSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null &&
                objectiveCreateSql16Dev == null && matterCreateSql16Dev == null && financeBudgetSql16Dev == null &&
                financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null &&
                householdActive13DevReadOnly == null && householdActive14DevReadOnly == null &&
                householdActive15DevReadOnly == null && !householdStage10ReadOnly && !householdStage12ReadOnly &&
                !householdStage13ReadOnly && !householdStage14ReadOnly && !householdStage15ReadOnly &&
                !householdStage16ReadOnly && !householdNeedsWritableDev && !household12WritableDev &&
                !householdStockCompensationWritableDev && !householdStockReservationWritableDev &&
                !householdStockReservation15WritableDev && !householdStockConsumptionWritableDev &&
                !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeIncomeSql16Dev?.let {
            if (it.isBeta) check(smartCompraSql16Dev == null)
            check(planningStage8 && !financeStage9 && !financeActive9 &&
                householdActive16DevReadOnly != null && householdRecipeSaveWriteDev == null &&
                w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null &&
                financeExpenseSql16Dev == null && financeTransferSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null &&
                householdActive13DevReadOnly == null && householdActive14DevReadOnly == null &&
                householdActive15DevReadOnly == null && !householdStage10ReadOnly &&
                !householdStage12ReadOnly && !householdStage13ReadOnly && !householdStage14ReadOnly &&
                !householdStage15ReadOnly && !householdStage16ReadOnly && !householdNeedsWritableDev &&
                !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev) {
                "SQL16 Finance income requires its own isolated DEV profile"
            }
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeExpenseSql16Dev?.let {
            if (it.isBeta) check(planningStage8 && !financeStage9 && !financeActive9 &&
                financeIncomeSql16Dev == null && financeTransferSql16Dev == null && smartCompraSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null &&
                householdActive13DevReadOnly == null && householdActive14DevReadOnly == null &&
                householdActive15DevReadOnly == null && !householdStage10ReadOnly &&
                !householdStage12ReadOnly && !householdStage13ReadOnly && !householdStage14ReadOnly &&
                !householdStage15ReadOnly && !householdStage16ReadOnly && !householdNeedsWritableDev &&
                !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            check(householdActive16DevReadOnly != null && householdRecipeSaveWriteDev == null &&
                w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeTransferSql16Dev?.let {
            if (it.isBeta) check(financeIncomeSql16Dev == null && smartCompraSql16Dev == null)
            check(householdActive16DevReadOnly != null && householdRecipeSaveWriteDev == null &&
                w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeAccountSql16Dev?.let {
            check(householdActive16DevReadOnly != null && householdRecipeSaveWriteDev == null &&
                w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        check(financeBudgetSql16Dev == null || (householdActive16DevReadOnly != null &&
            householdRecipeSaveWriteDev == null && w06AtomicDev == null &&
            objectiveCreateSql16Dev == null && matterCreateSql16Dev == null)) {
            "SQL16 Finance budget requires its own isolated DEV profile"
        }
        financeCommitmentSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeCommitmentPaymentSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null && financeCommitmentSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeProtectionSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null && householdNeedsSql16Dev == null && reminderSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeCreditSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null && householdNeedsSql16Dev == null && reminderSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeFxSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeFxSql16Dev?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null && householdNeedsSql16Dev == null && reminderSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        financeBudgetSql16Dev?.takeIf { it.isBeta }?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                objectiveCreateSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        objectiveCreateSql16Dev?.takeIf { it.isScoped }?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && matterCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        matterCreateSql16Dev?.takeIf { it.isScoped }?.let {
            check(planningStage8 && !financeStage9 && !financeActive9 && householdActive16DevReadOnly != null &&
                householdRecipeSaveWriteDev == null && w06AtomicDev == null && objectiveCreateSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null && financeExpenseSql16Dev == null &&
                financeTransferSql16Dev == null && financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdActive10Dev == null && householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
                householdActive14DevReadOnly == null && householdActive15DevReadOnly == null &&
                !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && !householdStage15ReadOnly && !householdStage16ReadOnly &&
                !householdNeedsWritableDev && !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            it.requireFile(Path.of(fileName), materialWriteGate)
            it.checkLive()
        }
        check(matterCreateSql16Dev == null || (householdActive16DevReadOnly != null &&
            householdRecipeSaveWriteDev == null && w06AtomicDev == null && objectiveCreateSql16Dev == null)) {
            "SQL16 Matter creation requires its own isolated DEV profile"
        }
        check(objectiveCreateSql16Dev == null || (householdActive16DevReadOnly != null &&
            householdRecipeSaveWriteDev == null && w06AtomicDev == null)) {
            "SQL16 Objective creation requires its own isolated DEV profile"
        }
        check(w06AtomicDev == null || (householdActive16DevReadOnly != null && householdRecipeSaveWriteDev == null)) {
            "W06 requires its own SQL16 DEV profile"
        }
        check(householdRecipeSaveWriteDev == null || householdActive16DevReadOnly != null) {
            "SQL16 recipe profile requires the selected DEV generation fence"
        }
        check(!householdStage15ReadOnly || (
            planningStage8 && !financeStage9 && !financeActive9 &&
            materialWriteGate == null && householdActive10Dev == null &&
            householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
            householdActive14DevReadOnly == null && householdActive15DevReadOnly == null && !householdStage10ReadOnly &&
            !householdStage12ReadOnly && !householdStage13ReadOnly && !householdStage14ReadOnly && !householdStage16ReadOnly &&
            !householdNeedsWritableDev && !household12WritableDev &&
            !householdStockCompensationWritableDev && !householdStockReservationWritableDev &&
            !householdStockReservation15WritableDev && !householdStockConsumptionWritableDev &&
            !householdStockConsumptionUndoWritableDev
        )) { "Reality15 STAGED semantic snapshot requires sealed read-only admission" }
        check(!householdStage16ReadOnly || (
            planningStage8 && !financeStage9 && !financeActive9 &&
            materialWriteGate == null && householdActive10Dev == null &&
            householdActive12DevReadOnly == null && householdActive13DevReadOnly == null &&
            householdActive14DevReadOnly == null && householdActive15DevReadOnly == null && !householdStage10ReadOnly &&
            !householdStage12ReadOnly && !householdStage13ReadOnly && !householdStage14ReadOnly && !householdStage15ReadOnly &&
            !householdNeedsWritableDev && !household12WritableDev &&
            !householdStockCompensationWritableDev && !householdStockReservationWritableDev &&
            !householdStockReservation15WritableDev && !householdStockConsumptionWritableDev &&
            !householdStockConsumptionUndoWritableDev
        )) { "Reality16 STAGED semantic snapshot requires sealed read-only admission" }
        check(householdActive16DevReadOnly == null || (
            planningStage8 && !financeStage9 && !financeActive9 && materialWriteGate != null &&
            !householdStage16ReadOnly && !householdStage15ReadOnly &&
            !householdStage14ReadOnly && !householdStage13ReadOnly &&
            !householdStage12ReadOnly && !householdStage10ReadOnly &&
            householdActive15DevReadOnly == null && householdActive14DevReadOnly == null &&
            householdActive13DevReadOnly == null && householdActive12DevReadOnly == null &&
            householdActive10Dev == null && !householdNeedsWritableDev &&
            !household12WritableDev && !householdStockCompensationWritableDev &&
            !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
            !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev
        )) { "SQL16 ACTIVE-compatible DEV reader requires exclusive READ_ONLY profile" }
        check(householdActive15DevReadOnly == null || (
            planningStage8 && !financeStage9 && !financeActive9 && materialWriteGate != null &&
                !householdStage15ReadOnly && !householdStage14ReadOnly &&
                !householdStage13ReadOnly && !householdStage12ReadOnly &&
                !householdStage10ReadOnly && householdActive14DevReadOnly == null &&
                householdActive13DevReadOnly == null && householdActive12DevReadOnly == null &&
                householdActive10Dev == null && !householdNeedsWritableDev &&
                !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev
        )) { "SQL15 ACTIVE DEV requires explicit DEV admission" }
        check(!householdStockReservation15WritableDev || (householdActive15DevReadOnly != null &&
            materialWriteGate != null && !householdStockReservationWritableDev &&
            !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev &&
            !householdStockCompensationWritableDev && !household12WritableDev)) {
            "SQL15 reservation writer requires a distinct ACTIVE15 DEV admission"
        }
        check(!householdStockConsumptionWritableDev || (householdActive15DevReadOnly != null &&
            materialWriteGate != null && !householdStockReservationWritableDev &&
            !householdStockReservation15WritableDev &&
            !householdStockCompensationWritableDev && !household12WritableDev)) {
            "SQL15 consumption writer needs exclusive ACTIVE15 DEV admission"
        }
        check(!householdStockConsumptionUndoWritableDev || (householdActive15DevReadOnly != null &&
            materialWriteGate != null && !householdStockConsumptionWritableDev &&
            !householdStockReservationWritableDev && !householdStockReservation15WritableDev && !householdStockCompensationWritableDev &&
            !household12WritableDev)) {
            "SQL15 Undo requires exclusive ACTIVE15 DEV admission"
        }
        check(householdActive14DevReadOnly == null || (
            !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                !householdStage14ReadOnly && householdActive10Dev == null && householdActive12DevReadOnly == null &&
                householdActive13DevReadOnly == null && !householdNeedsWritableDev && !household12WritableDev &&
                !householdStockCompensationWritableDev && planningStage8 && !financeStage9 &&
                !financeActive9 && materialWriteGate != null
        )) { "Reality14 ACTIVE DEV read requires its own admission" }
        check(!householdStockReservationWritableDev || (householdActive14DevReadOnly != null &&
            materialWriteGate != null && !householdStockCompensationWritableDev && !household12WritableDev)) {
            "SQL14 reservation writer requires isolated ACTIVE14 admission"
        }
        check(!householdStage14ReadOnly || (
            !householdStage10ReadOnly && !householdStage12ReadOnly && !householdStage13ReadOnly &&
                householdActive10Dev == null && householdActive12DevReadOnly == null &&
                householdActive13DevReadOnly == null && !householdNeedsWritableDev &&
                !household12WritableDev && !householdStockCompensationWritableDev
        )) { "Reality14 STAGED requires a distinct read-only archive projection" }
        check(!householdNeedsWritableDev || (householdActive10Dev != null && !householdStage10ReadOnly))
        check(!financeActive9 || (planningStage8 && !financeStage9 && materialWriteGate != null)) {
            "Active Finance9 requires the shared gate and a distinct active mode"
        }
        check(!householdStage12ReadOnly || (!householdStage10ReadOnly && householdActive10Dev == null))
        check(!householdStage13ReadOnly || (!householdStage10ReadOnly && !householdStage12ReadOnly &&
            householdActive10Dev == null && householdActive12DevReadOnly == null &&
            householdActive13DevReadOnly == null))
        check(! (householdActive13DevReadOnly != null && (
            householdStage10ReadOnly || householdStage12ReadOnly || householdStage13ReadOnly || householdStage14ReadOnly ||
            householdActive10Dev != null || householdActive12DevReadOnly != null ||
            householdNeedsWritableDev || household12WritableDev || !planningStage8 ||
            financeStage9 || financeActive9 || materialWriteGate == null
        ))) { "Reality13 ACTIVE DEV is strictly read-only" }
        check(!(householdPurchaseWritableDev && householdStockReceiveWritableDev))
        check(!householdStockCompensationWritableDev ||
            (householdActive13DevReadOnly != null && !household12WritableDev &&
                householdActive10Dev == null && materialWriteGate != null))
        check(!household12WritableDev || householdActive12DevReadOnly != null)
        check(householdActive12DevReadOnly == null || (
            !householdStage12ReadOnly && !householdStage13ReadOnly && !householdStage10ReadOnly && householdActive10Dev == null &&
                !householdNeedsWritableDev && planningStage8 && !financeStage9 && !financeActive9 &&
                materialWriteGate != null
        )) { "Reality12 ACTIVE read requires its own admitted DEV mode" }
        if (householdStage10ReadOnly || householdStage12ReadOnly || householdStage13ReadOnly || householdStage14ReadOnly ||
            householdStage15ReadOnly || householdStage16ReadOnly) {
            check(planningStage8 && !financeStage9 && !financeActive9 && materialWriteGate == null)
            val file = Household10RowsSql.checkFile(Path.of(fileName))
            BundledSQLiteDriver().open(
                file.toUri().toString() + "?mode=ro&immutable=1",
                SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW or SQLITE_OPEN_URI,
            ).trackBundledResources()
        } else if (householdActive16DevReadOnly != null) {
            checkNotNull(materialWriteGate).withMaterialWrite {
                check(householdActive16DevReadOnly.invoke()) {
                    "SQL16 ACTIVE-compatible DEV reader lost its owner or lease"
                }
                if (w06AtomicDev != null) {
                    w06AtomicDev.checkLive()
                    if (w06AtomicDev.writable) BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                    else openHouseholdActiveRead(Path.of(fileName))
                } else if (exactWriteSql16) {
                    checkExactWriteSql16Live()
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                } else if (householdRecipeSaveWriteDev == null || householdRecipeSaveWriteDev.betaMenu?.writable == false) openHouseholdActiveRead(Path.of(fileName))
                else {
                    householdRecipeSaveWriteDev.checkLive()
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                }
            }
        } else if (householdActive15DevReadOnly != null) {
            checkNotNull(materialWriteGate).withMaterialWrite {
                check(householdActive15DevReadOnly.invoke()) { "SQL15 ACTIVE DEV selection changed" }
                if (householdStockReservation15WritableDev || householdStockConsumptionWritableDev ||
                    householdStockConsumptionUndoWritableDev)
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                else openHouseholdActiveRead(Path.of(fileName))
            }
        } else if (householdActive14DevReadOnly != null) {
            checkNotNull(materialWriteGate).withMaterialWrite {
                check(householdActive14DevReadOnly.invoke()) { "Reality14 ACTIVE DEV generation changed" }
                if (householdStockReservationWritableDev)
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                else openHouseholdActiveRead(Path.of(fileName))
            }
        } else if (householdActive13DevReadOnly != null) {
            checkNotNull(materialWriteGate).withMaterialWrite {
                check(householdActive13DevReadOnly.invoke()) { "Reality13 ACTIVE DEV generation changed" }
                if (householdStockCompensationWritableDev)
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                else openHouseholdActiveRead(Path.of(fileName))
            }
        } else if (householdActive12DevReadOnly != null) {
            checkNotNull(materialWriteGate).withMaterialWrite {
                check(householdActive12DevReadOnly.invoke()) { "Reality12 ACTIVE DEV generation changed" }
                if (household12WritableDev) {
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                } else openHouseholdActiveRead(Path.of(fileName))
            }
        } else if (householdActive10Dev != null) {
            check(planningStage8 && !financeStage9 && !financeActive9 && materialWriteGate != null)
            materialWriteGate.withMaterialWrite {
                check(householdActive10Dev.invoke()) { "Household10 active generation is stale" }
                if (householdNeedsWritableDev) {
                    BundledSQLiteDriver().open(fileName, SQLITE_OPEN_READWRITE or SQLITE_OPEN_NOFOLLOW).trackBundledResources()
                } else {
                    openHouseholdActiveRead(Path.of(fileName))
                }
            }
        } else {
            val opened = driver.open(fileName)
            if (driver is BundledSQLiteDriver) opened.trackBundledResources() else opened
        }
    }
    private var closed = false
    private var w06InFlight: RealityW06Sql16InFlight? = null
    private var w06Reserved: RealityW06Sql16InFlight? = null
    private var w06Poisoned = false
    private var activeTransactionId: TransactionId? = null
    /** Exact lease identity prevents stale scope reuse when a transaction ID repeats. */
    private var activeApplyScope: RealityTransactionScope? = null
    private var recipeSavedInTransaction: TransactionId? = null
    private var planningCreateAttempt: ApplyAttemptIdentity? = null
    private var planningCreateEditedAt: Long? = null
    private var planningCreatePromoted = false
    private var objectiveCreatedInTransaction: TransactionId? = null
    private var matterCreatedInTransaction: TransactionId? = null
    private var reminderInTransaction: TransactionId? = null
    private var budgetCommandReserved: FinanceBudgetChange? = null
    private var budgetSetInTransaction: TransactionId? = null
    private var commitmentInTransaction: TransactionId? = null
    private var commitmentPaymentInTransaction: TransactionId? = null
    private var protectionInTransaction: TransactionId? = null
    private var creditInTransaction: TransactionId? = null
    private var fxInTransaction: TransactionId? = null
    private var accountCreatedInTransaction: TransactionId? = null
    private var expenseRecordedInTransaction: TransactionId? = null
    private var incomeRecordedInTransaction: TransactionId? = null
    private var transferRecordedInTransaction: TransactionId? = null
    private var smartCompraEffectInTransaction: TransactionId? = null
    private var householdNeedsEffectInTransaction: TransactionId? = null
    private var householdNeedsPostimage: HouseholdNeedsSnapshot? = null
    private fun planningCreateEffect(): TransactionId? = when {
        reminderSql16Dev != null -> reminderInTransaction
        householdNeedsSql16Dev != null -> householdNeedsEffectInTransaction
        smartCompraSql16Dev != null -> smartCompraEffectInTransaction
        financeTransferSql16Dev != null -> transferRecordedInTransaction
        financeExpenseSql16Dev != null -> expenseRecordedInTransaction
        financeIncomeSql16Dev != null -> incomeRecordedInTransaction
        financeAccountSql16Dev != null -> accountCreatedInTransaction
        objectiveCreateSql16Dev != null -> objectiveCreatedInTransaction
        matterCreateSql16Dev != null -> matterCreatedInTransaction
        financeCommitmentSql16Dev != null -> commitmentInTransaction
        financeCommitmentPaymentSql16Dev != null -> commitmentPaymentInTransaction
        financeProtectionSql16Dev != null -> protectionInTransaction
        financeCreditSql16Dev != null -> creditInTransaction
        financeFxSql16Dev != null -> fxInTransaction
        else -> budgetSetInTransaction
    }
    private var planningCreatePoisoned = false

    /** The pinned dedicated host calls this only after the exact canonical Workspace APPLYING state. */
    fun promoteSql16ObjectiveCreateDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        check(checkNotNull(objectiveCreateSql16Dev).writable)
        objectiveCreateSql16Dev.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    /** Independent pinned Matter REVIEW promotion, not an Objective or Household credential. */
    fun promoteSql16MatterCreateDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        check(checkNotNull(matterCreateSql16Dev).writable)
        matterCreateSql16Dev.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16ReminderDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen(); checkNotNull(reminderSql16Dev).checkLive()
        promoteSql16PlanningCreate(identity)
    }

    /** Promotes the dedicated Finance scope after its canonical Workspace transition. */
    fun promoteSql16FinanceBudgetDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        check(financeBudgetWriteSql16)
        checkNotNull(financeBudgetSql16Dev).checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceCommitmentDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentSql16Dev)
        check(admission.writable); admission.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceCommitmentPaymentDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(admission.writable); admission.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceProtectionDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeProtectionSql16Dev)
        check(admission.writable); admission.checkLive(); promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceCreditDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeCreditSql16Dev)
        check(admission.writable); admission.checkLive(); promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceFxDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeFxSql16Dev)
        check(admission.writable); admission.checkLive(); promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceAccountDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        val account = checkNotNull(financeAccountSql16Dev)
        checkOpen()
        check(account.writable)
        account.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceExpenseDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        val expense = checkNotNull(financeExpenseSql16Dev)
        checkOpen()
        check(expense.writable)
        expense.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceIncomeDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        val income = checkNotNull(financeIncomeSql16Dev)
        checkOpen()
        check(income.writable)
        income.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16FinanceTransferDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        val transfer = checkNotNull(financeTransferSql16Dev)
        checkOpen()
        check(transfer.writable)
        transfer.checkLive()
        promoteSql16PlanningCreate(identity)
    }

    fun promoteSql16SmartCompraDevOnly(identity: ApplyAttemptIdentity) = synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        check(owner.writable); owner.checkLive()
        if (owner.beta) check(owner.betaReserved == identity)
        promoteSql16PlanningCreate(identity)
    }

    fun reserveBetaStockReceipt(plan: PreparedPlanView): ApplyAttemptIdentity = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        check(owner.beta && owner.writable && planningCreateAttempt == null && activeTransactionId == null)
        owner.checkPlan(plan)
        check(canApplyExactSmartCompraDevOnly() && findAttemptByPlan(plan.planFingerprint) == null)
        owner.reserveBeta {
            resolveAttemptIdentity(plan).also { planningCreateAttempt = it; planningCreateEditedAt = 0L }
        }
    } }

    fun proveBetaStockReceipt(tx: TransactionId, fingerprint: PlanFingerprint): ExecutionReceipt? =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val owner = checkNotNull(smartCompraSql16Dev); check(owner.beta); owner.checkLive()
            val attempt=findAttempt(tx) ?: return@synchronized null
            val receipt=findReceipt(tx) ?: return@synchronized null
            if(attempt.state!=ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint!=fingerprint ||
                receipt.planFingerprint!=fingerprint || !smartCompraEffectMatches()) return@synchronized null
            owner.checkLive(); receipt
        } }

    private fun promoteSql16PlanningCreate(identity: ApplyAttemptIdentity) {
        check(activeTransactionId == null && planningCreateAttempt == identity && !planningCreatePromoted)
        val journal = checkNotNull(findAttempt(identity.transactionId))
        check(journal.state == ApplyAttemptJournalState.PREPARED && journal.planFingerprint == identity.planFingerprint)
        planningCreatePromoted = true
    }

    /**
     * Durable Apply ports are exposed as adapters instead of implemented
     * directly because ApplyAttemptLookupPort and ExecutionReceiptLookupPort
     * intentionally share the same find(TransactionId) JVM signature with
     * different return types.
     */
    val applyAttemptIdentities: ApplyAttemptIdentityPort =
        ApplyAttemptIdentityPort { plan ->
            check(w06AtomicDev == null) { "W06 attempt creation requires its exact two-owner admission" }
            check(householdNeedsSql16Dev == null) { "Beta Needs uses exact fenced reservation" }
            check(smartCompraSql16Dev?.beta != true) { "Beta stock uses exact fenced reservation" }
            check(householdRecipeSaveWriteDev?.betaMenu == null) { "Beta Menu uses only exact fenced attempt reservation" }
            check(objectiveCreateSql16Dev?.writable != false && matterCreateSql16Dev?.writable != false && financeBudgetSql16Dev?.writable != false && financeAccountSql16Dev?.writable != false &&
                financeExpenseSql16Dev?.writable != false && financeTransferSql16Dev?.writable != false &&
                financeIncomeSql16Dev?.writable != false && smartCompraSql16Dev?.writable != false && financeCommitmentSql16Dev?.writable != false && financeCommitmentPaymentSql16Dev?.writable != false && financeProtectionSql16Dev?.writable != false && financeCreditSql16Dev?.writable != false && financeFxSql16Dev?.writable != false) {
                "Receipt-only profiles have no Apply authority"
            }
            if (exactWriteSql16) withMaterialAdmission {
                synchronized(lock) {
                    val smart = smartCompraSql16Dev
                    if (smart != null) {
                        smart.checkPlan(plan)
                        check(canApplyExactSmartCompraDevOnly())
                        // An existing PREPARED without receipt is uncertain: never restart it.
                        check(findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val commitment=financeCommitmentSql16Dev
                    if(commitment!=null) {
                        commitment.checkPlan(plan)
                        check(canChangeExactSql16FinanceCommitment(commitment.command))
                        check(findAttemptByPlan(plan.planFingerprint)==null)
                    }
                    val paymentAdmission=financeCommitmentPaymentSql16Dev
                    if(paymentAdmission!=null) {
                        paymentAdmission.checkPlan(plan)
                        check(canRecordExactSql16FinanceCommitmentPayment(paymentAdmission.command))
                        check(findAttemptByPlan(plan.planFingerprint)==null)
                    }
                    val protectionAdmission=financeProtectionSql16Dev
                    if(protectionAdmission!=null) {
                        protectionAdmission.checkPlan(plan)
                        check(canChangeExactSql16FinanceProtection(protectionAdmission.command))
                        check(findAttemptByPlan(plan.planFingerprint)==null)
                    }
                    val creditAdmission=financeCreditSql16Dev
                    if(creditAdmission!=null) {
                        creditAdmission.checkPlan(plan)
                        check(canChangeExactSql16FinanceCredit(creditAdmission.command))
                        check(findAttemptByPlan(plan.planFingerprint)==null)
                    }
                    val fxAdmission=financeFxSql16Dev
                    if(fxAdmission!=null) {
                        fxAdmission.checkPlan(plan)
                        check(canChangeExactSql16FinanceFx(fxAdmission.command))
                        check(findAttemptByPlan(plan.planFingerprint)==null)
                    }
                    val budget = financeBudgetSql16Dev?.checkPlan(plan)
                    val account = financeAccountSql16Dev
                    if (account != null) {
                        account.checkPlan(plan)
                        check(canCreateExactSql16FinanceAccount(account.command))
                        // Beta never restarts a surviving PREPARED attempt, even if
                        // acknowledgement failed before Workspace BeginApply.
                        if (account.isBeta) check(findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val expense = financeExpenseSql16Dev
                    if (expense != null) {
                        expense.checkPlan(plan)
                        check(canRecordExactSql16FinanceExpense(expense.command))
                        if (expense.isBeta) check(findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val income = financeIncomeSql16Dev
                    if (income != null) {
                        income.checkPlan(plan)
                        check(canRecordExactSql16FinanceIncome(income.command))
                        if (income.isBeta) check(findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val transfer = financeTransferSql16Dev
                    if (transfer != null) {
                        transfer.checkPlan(plan)
                        check(canRecordExactSql16FinanceTransfer(transfer.command))
                        if (transfer.isBeta) check(findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val editedAt = if (account != null || expense != null || transfer != null || income != null || smart != null || commitment != null || paymentAdmission != null || protectionAdmission != null || creditAdmission != null || fxAdmission != null) 0L else
                        budget?.recordedAtEpochMillis ?: objectiveCreateSql16Dev?.checkPlan(plan)
                            ?: reminderSql16Dev?.checkPlan(plan) ?: checkNotNull(matterCreateSql16Dev).checkPlan(plan)
                    if (budget != null) {
                        val admission = checkNotNull(financeBudgetSql16Dev)
                        if (admission.isBeta) {
                            check(admission.betaBefore(budget, readFinance(), RealityFinance9Budget(connection).betaRows(), readBetaTransferLinks()))
                            check(findAttemptByPlan(plan.planFingerprint) == null)
                        } else check(RealityFinance9Budget(connection).exactW10Status().canSet(budget))
                    }
                    if (objectiveCreateSql16Dev?.isScoped == true) {
                        objectiveCreateSql16Dev.checkBefore(readObjectives())
                        check(planningCreateAttempt != null || findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    if (matterCreateSql16Dev?.isScoped == true) {
                        matterCreateSql16Dev.checkBefore(readMatters())
                        check(planningCreateAttempt != null || findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    reminderSql16Dev?.let {
                        it.checkBefore(readPlanningSnapshot().reminders) { id -> readMatters().matters.any { m -> m.id.value == id } }
                        check(planningCreateAttempt != null || findAttemptByPlan(plan.planFingerprint) == null)
                    }
                    val reserved = planningCreateAttempt
                    check(reserved == null || (reserved.planFingerprint == plan.planFingerprint &&
                        planningCreateEditedAt == editedAt && budgetCommandReserved == budget))
                    (reserved ?: resolveAttemptIdentity(plan)).also {
                        planningCreateAttempt = it
                        planningCreateEditedAt = editedAt
                        budgetCommandReserved = budget
                    }
                }
            } else if (householdRecipeSaveWriteDev == null) resolveAttemptIdentity(plan)
            else withMaterialAdmission {
                householdRecipeSaveWriteDev.checkLive()
                val node = plan.applyPlan.nodesInTopologicalOrder().single()
                val operation = node.preparedOperation.contract.operationId
                val payload = node.preparedOperation.payload
                if (operation == HouseholdRecipeSaveReview.OPERATION) {
                    check(householdRecipeSaveWriteDev.matches(checkNotNull(HouseholdRecipeSaveReview.decode(payload))))
                } else if (operation == HouseholdKitchenUndoReview.OPERATION) {
                    check(verifiedKitchenUndoOrigin(checkNotNull(HouseholdKitchenUndoReview.decode(payload))))
                } else if (operation == HouseholdPreparedFoodAction.USE.operation || operation == HouseholdKitchenPreparationReview.OPERATION) {
                    val food = HouseholdPreparedFoodReview.decode(payload)
                    if (food != null) check(food.action.operation == operation && verifyHousehold16Food(food))
                    else {
                        check(operation == HouseholdKitchenPreparationReview.OPERATION)
                        check(verifyHousehold16Preparation(checkNotNull(HouseholdKitchenPreparationReview.decode(payload))))
                    }
                } else {
                    val command = checkNotNull(HouseholdKitchenLifecycleReview.decode(payload))
                    check(command.change.action.operationId == operation && householdRecipeSaveWriteDev.matches(command))
                }
                resolveAttemptIdentity(plan)
            }
        }

    val applyAttemptLookup: ApplyAttemptLookupPort =
        ApplyAttemptLookupPort(::findAttempt)

    val executionReceiptLookup: ExecutionReceiptLookupPort =
        ExecutionReceiptLookupPort(::findReceipt)

    /**
     * N-015 foundation: canonical Reality receipts only, never a chronological
     * cross-owner activity view. Read-only even when the MaterialWriteGate is closed.
     */
    val receiptHistory: RealityReceiptHistoryReadPort =
        RealityReceiptHistoryReadPort(::queryCommittedReceipts)

    /** Reality-only dated projection. No global history or Home ACL admission. */
    val timedReceiptHistory: RealityTimedReceiptHistoryReadPort =
        RealityTimedReceiptHistoryReadPort(::queryTimedReceipts)

    /** N015 owner feed: finance ledger dates, not globally completed Apply. */
    val financeActivity: RealityFinanceActivityReadPort =
        RealityFinanceActivityReadPort(::queryFinanceActivity)

    val financePersistence: FinancePersistencePort =
        object : FinancePersistencePort {
            override fun read(): FinanceSnapshot = synchronized(lock) {
                readFinance().also { ledger -> if(activeTransactionId==null && RealityAlphaFinanceFxSchemaV5.isInstalled(connection)) RealityAlphaFinanceFxRows(connection).read(ledger) }
            }

            override fun createAccount(
                create: FinanceAccountCreate,
                transactionScope: RealityTransactionScope,
            ): FinanceAccountSnapshot =
                createFinanceAccount(create, transactionScope)

            override fun recordEntry(
                record: FinanceEntryRecord,
                transactionScope: RealityTransactionScope,
            ): FinanceEntrySnapshot =
                recordFinanceEntry(record, transactionScope)
        }

    fun finance9TransferWriteForDevOnly(): FinanceTransferWritePort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) {
            "Registered transfers require ACTIVE9 DEV Reality"
        }
        FinanceTransferWritePort(::recordFinanceTransfer)
    }


    fun finance9CommitmentWriteForDevOnly(): FinanceCommitmentWritePort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) {
            "Commitment declarations require ACTIVE9 DEV Reality"
        }
        val writer = RealityFinance9CommitmentWriter(connection)
        FinanceCommitmentWritePort { command, scope ->
            synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                writer.create(command)
            }
        }
    }

    fun finance9CommitmentPaymentForDevOnly(): FinanceCommitmentPaymentPort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) {
            "Commitment payments require ACTIVE9 DEV Reality"
        }
        val writer = RealityFinance9CommitmentWriter(connection)
        FinanceCommitmentPaymentPort { payment, scope ->
            synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                writer.recordPayment(payment) {
                    recordFinanceEntry(payment.expense, scope)
                }
            }
        }
    }

    private fun betaCommitmentImage():BetaCommitmentImage {
        financeCommitmentSql16Dev?.let { RealityAlphaFinanceCommitmentSchemaV2.verifyProfile(connection,it.isAlphaManual) }
        financeCommitmentPaymentSql16Dev?.let { RealityAlphaFinanceCommitmentSchemaV2.verifyProfile(connection,it.isAlphaManual) }
        val ledger=readFinance()
        val raw=BetaCommitmentImage(ledger,RealityFinance9CommitmentWriter(connection).betaRows(),
            RealityFinance9Budget(connection).betaRows(),readBetaTransferLinks(),fxRows=RealityAlphaFinanceFxRows(connection).read(ledger))
        val fxIds=raw.fxRows.flatMap{listOf(it.debitId,it.creditId)}.toSet()
        check(raw.transfers.none{it.debit in fxIds || it.credit in fxIds} && raw.rows.payments.none{it.entry in fxIds})
        return if(RealityAlphaFinanceCreditSchemaV4.isInstalled(connection))
            raw.copy(creditRows=RealityAlphaFinanceCreditRows(connection).read(raw)) else raw
    }

    fun canReviewBetaSql16FinanceCommitment(command: BetaFinanceCommitmentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentSql16Dev)
        check(!admission.writable && activeTransactionId==null); admission.checkLive()
        (command==admission.command && admission.before(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun describeBetaSql16FinanceCommitment(command: BetaFinanceCommitmentCommand): String = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentSql16Dev)
        check(!admission.writable && activeTransactionId==null && command==admission.command); admission.checkLive()
        val image=betaCommitmentImage()
        check(admission.before(image))
        image.describe(command).also { admission.checkLive() }
    }
    fun canChangeExactSql16FinanceCommitment(command: BetaFinanceCommitmentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentSql16Dev)
        check(admission.writable); admission.checkLive()
        (command==admission.command && admission.before(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun provesBetaSql16FinanceCommitmentEffect(command: BetaFinanceCommitmentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentSql16Dev)
        check(activeTransactionId==null); admission.checkLive()
        (command==admission.command && admission.effect(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun canReviewBetaSql16FinanceCommitmentPayment(command: BetaFinanceCommitmentPaymentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(!admission.writable && activeTransactionId==null); admission.checkLive()
        (command==admission.command && hasConfirmedFinanceOpening(command.value.expense.accountId) && admission.before(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun describeBetaSql16FinanceCommitmentPayment(command: BetaFinanceCommitmentPaymentCommand): String = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(!admission.writable && activeTransactionId==null && command==admission.command); admission.checkLive()
        val image=betaCommitmentImage()
        check(hasConfirmedFinanceOpening(command.value.expense.accountId) && admission.before(image))
        image.describePayment(command.value, admission.isAlphaManual).also { admission.checkLive() }
    }
    fun canRecordExactSql16FinanceCommitmentPayment(command: BetaFinanceCommitmentPaymentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(admission.writable); admission.checkLive()
        (command==admission.command && hasConfirmedFinanceOpening(command.value.expense.accountId) && admission.before(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun provesBetaSql16FinanceCommitmentPaymentEffect(command: BetaFinanceCommitmentPaymentCommand): Boolean = synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(activeTransactionId==null); admission.checkLive()
        (command==admission.command && hasConfirmedFinanceOpening(command.value.expense.accountId) && admission.effect(betaCommitmentImage())).also { admission.checkLive() }
    }
    fun exactBetaFinanceCommitmentPaymentDevOnly(): FinanceCommitmentPaymentPort = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeCommitmentPaymentSql16Dev)
        check(admission.writable); admission.checkLive()
        FinanceCommitmentPaymentPort { payment,scope ->
            synchronized(lock) {
                checkOpen(); requireActiveScope(scope,exactCommitmentPayment=true)
                admission.checkLive()
                check(payment==admission.command.value && commitmentPaymentInTransaction==null &&
                    hasConfirmedFinanceOpening(payment.expense.accountId) && admission.before(betaCommitmentImage()))
                RealityFinance9CommitmentWriter(connection).recordPayment(payment) {
                    recordFinanceEntry(payment.expense,scope,commitmentPaymentLeg=true)
                }
                admission.after(betaCommitmentImage())
                commitmentPaymentInTransaction=scope.transactionId
            }
        }
    }

    private fun protectionImage():ProtectionImage {
        RealityAlphaFinanceProtectionSchemaV3.verifyProfile(connection,true)
        val finance=betaCommitmentImage()
        return ProtectionImage(finance,RealityAlphaFinanceProtectionRows(connection).read(finance.ledger))
    }
    private fun protectionBasic(admission:Sql16DevFinanceProtectionAdmission,image:ProtectionImage):Long? {
        if(admission.command.operation!=FinanceOperations.RESERVATION_CREATE)return null
        admission.checkLive()
        val zone=java.time.ZoneId.systemDefault()
        val currency=admission.command.currency
        val input=RealityW08ProjectionSources(connection).projectionInput(admission.generation,admission.sequence,image.finance.ledger,
            RealityW08ProjectionReadPort.Request(ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Selection(currency),zone,System.currentTimeMillis()))
        val projection=ar.com.faro.v5.owner.finance.api.W08BalanceProjection.dashboard(input,currency)
        val free=projection.days.single{it.date==projection.today}.free
        admission.checkLive()
        return free.minor.takeIf{free.coverage==ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Coverage.COMPLETE}
    }
    private fun protectionBefore(a:Sql16DevFinanceProtectionAdmission,c:FinanceProtectionCommand):Boolean {
        if(c!=a.command || c.expense?.let{!hasConfirmedFinanceOpening(it.accountId)}==true)return false
        a.checkLive()
        if(!RealityAlphaFinanceProtectionSchemaV3.isInstalled(connection))return false
        val image=protectionImage()
        return a.before(image,protectionBasic(a,image)).also{a.checkLive()}
    }
    fun canReviewBetaSql16FinanceProtection(c:FinanceProtectionCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeProtectionSql16Dev)
        check(!a.writable && activeTransactionId==null);protectionBefore(a,c)
    }
    fun describeBetaSql16FinanceProtection(c:FinanceProtectionCommand):String=synchronized(lock) {
        check(canReviewBetaSql16FinanceProtection(c))
        fun money(n:Long)="ARS "+n/100L+"."+(n%100L).toString().padStart(2,'0')
        val rows=protectionImage().rows
        val reservation=c.reservationId?.let{rows.reservations[it]}
        when(c.operation) {
            FinanceOperations.SAVINGS_FLOOR_SET -> "Fijar piso de ahorro "+money(checkNotNull(c.amountMinor))+". No mueve dinero."
            FinanceOperations.SAVINGS_FLOOR_CLEAR -> "Quitar piso de ahorro. No mueve dinero."
            FinanceOperations.RESERVATION_CREATE -> "Reservar "+money(checkNotNull(c.amountMinor))+" · "+c.label+". No mueve dinero."
            FinanceOperations.RESERVATION_RELEASE -> "Liberar "+money(checkNotNull(reservation).remainingMinor)+" · "+reservation.label+". No mueve dinero."
            FinanceOperations.RESERVATION_APPLY -> {
                val e=checkNotNull(c.expense); val account=readFinance().accounts.single{it.accountId==e.accountId}
                "Aplicar reserva "+checkNotNull(reservation).label+" · gasto "+money(e.amountMinor)+" · "+account.displayName.value+" · "+e.concept.value+" · saldo reservado después "+money(reservation.remainingMinor-e.amountMinor)+". Registro local, no envía dinero."
            }
            else -> error("Unknown protection command")
        }
    }
    fun canChangeExactSql16FinanceProtection(c:FinanceProtectionCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeProtectionSql16Dev);check(a.writable);protectionBefore(a,c)
    }
    fun provesBetaSql16FinanceProtectionEffect(c:FinanceProtectionCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeProtectionSql16Dev);check(activeTransactionId==null);a.checkLive()
        (c==a.command && RealityAlphaFinanceProtectionSchemaV3.isInstalled(connection) && a.effect(protectionImage())).also{a.checkLive()}
    }
    fun exactBetaFinanceProtectionDevOnly():FinanceProtectionWritePort=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeProtectionSql16Dev);check(a.writable);a.checkLive()
        FinanceProtectionWritePort { c,scope -> synchronized(lock){
            checkOpen();requireActiveScope(scope,exactProtection=true)
            check(protectionInTransaction==null && protectionBefore(a,c))
            val rows=protectionImage().rows
            if(c.expense!=null)recordFinanceEntry(checkNotNull(c.expense),scope,protectionLeg=true)
            else RealityFinance9CommitmentWriter(connection).advanceBetaRevision(c.expectedRevision)
            RealityAlphaFinanceProtectionRows(connection).write(c,rows,a.expectedRows())
            a.after(protectionImage());protectionInTransaction=scope.transactionId
        } }
    }

    private fun creditImage():CreditImage {
        val protection=protectionImage()
        return CreditImage(protection,checkNotNull(protection.finance.creditRows))
    }
    private fun creditBefore(a:Sql16DevFinanceCreditAdmission,c:FinanceCreditCommand):Boolean {
        if(c!=a.command)return false
        a.checkLive()
        if(!RealityAlphaFinanceCreditSchemaV4.isInstalled(connection))return false
        return a.before(creditImage()).also{a.checkLive()}
    }
    fun canReviewBetaSql16FinanceCredit(c:FinanceCreditCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeCreditSql16Dev)
        check(!a.writable && activeTransactionId==null);creditBefore(a,c)
    }
    fun describeBetaSql16FinanceCredit(c:FinanceCreditCommand):String=synchronized(lock) {
        check(canReviewBetaSql16FinanceCredit(c))
        fun money(n:Long)="ARS "+n/100L+"."+(n%100L).toString().padStart(2,'0')
        if(c.operation==FinanceOperations.CREDIT_LINE_CREATE)
            "Declarar línea de crédito "+c.title+" · "+c.creditor+" · límite "+money(c.amountMinor)+". No mueve dinero."
        else {
            val line=creditImage().rows.lines.getValue(c.lineId)
            "Compra financiada "+c.title+" · "+line.title+" · total "+money(c.amountMinor)+" · "+c.installments+
                " cuotas desde "+c.firstDue+" · categoría "+c.category+". No mueve dinero."
        }
    }
    fun canChangeExactSql16FinanceCredit(c:FinanceCreditCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeCreditSql16Dev);check(a.writable);creditBefore(a,c)
    }
    fun provesBetaSql16FinanceCreditEffect(c:FinanceCreditCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeCreditSql16Dev);check(activeTransactionId==null);a.checkLive()
        (c==a.command && RealityAlphaFinanceCreditSchemaV4.isInstalled(connection) && a.effect(creditImage())).also{a.checkLive()}
    }
    fun exactBetaFinanceCreditDevOnly():FinanceCreditWritePort=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeCreditSql16Dev);check(a.writable);a.checkLive()
        FinanceCreditWritePort { c,scope -> synchronized(lock) {
            checkOpen();requireActiveScope(scope,exactCredit=true)
            check(creditInTransaction==null && creditBefore(a,c))
            val rows=creditImage().rows
            val owner=RealityFinance9CommitmentWriter(connection)
            if(c.operation==FinanceOperations.FINANCED_PURCHASE_RECORD) {
                owner.create(c.debt(rows.lines.getValue(c.lineId).creditor))
                c.items().forEach(owner::create)
            }
            owner.advanceBetaRevision(c.expectedRevision)
            RealityAlphaFinanceCreditRows(connection).write(c,rows,a.expectedRows())
            a.after(creditImage());creditInTransaction=scope.transactionId
        } }
    }

    private fun fxImage()=FxImage(protectionImage())
    private fun fxBefore(a:Sql16DevFinanceFxAdmission,c:FinanceFxCommand):Boolean {
        if(c!=a.command)return false
        a.checkLive()
        if(!RealityAlphaFinanceFxSchemaV5.isInstalled(connection) || !hasConfirmedFinanceOpening(c.from) || !hasConfirmedFinanceOpening(c.to))return false
        return a.before(fxImage()).also{a.checkLive()}
    }
    fun canReviewBetaSql16FinanceFx(c:FinanceFxCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeFxSql16Dev)
        check(!a.writable && activeTransactionId==null);fxBefore(a,c)
    }
    fun describeBetaSql16FinanceFx(c:FinanceFxCommand):String=synchronized(lock) {
        check(canReviewBetaSql16FinanceFx(c));val l=readFinance()
        fun money(code:FinanceCurrencyCode,n:Long)=code.value+" "+java.math.BigDecimal.valueOf(n,2).toPlainString()
        "Cambio manual "+l.accounts.single{it.accountId==c.from}.displayName.value+" · "+money(c.fromCurrency,c.debit)+
            " → "+l.accounts.single{it.accountId==c.to}.displayName.value+" · "+money(c.toCurrency,c.credit)+
            " · "+c.concept.value+". Registro local; no envía dinero."
    }
    fun canChangeExactSql16FinanceFx(c:FinanceFxCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeFxSql16Dev);check(a.writable);fxBefore(a,c)
    }
    fun provesBetaSql16FinanceFxEffect(c:FinanceFxCommand):Boolean=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeFxSql16Dev);check(activeTransactionId==null);a.checkLive()
        (c==a.command && RealityAlphaFinanceFxSchemaV5.isInstalled(connection) && a.effect(fxImage())).also{a.checkLive()}
    }
    fun exactBetaFinanceFxDevOnly():FinanceFxWritePort=synchronized(lock) {
        checkOpen();val a=checkNotNull(financeFxSql16Dev);check(a.writable);a.checkLive()
        FinanceFxWritePort { c,scope -> synchronized(lock) {
            checkOpen();requireActiveScope(scope,exactFx=true)
            check(fxInTransaction==null && fxBefore(a,c))
            for(k in FinanceEntryKind.entries)check(recordFinanceEntry(c.entry(k),scope,fxLeg=true)==c.snapshot(k))
            RealityAlphaFinanceFxRows(connection).write(c)
            a.after(fxImage());fxInTransaction=scope.transactionId
        } }
    }

    private fun changeBetaCommitment(command: BetaFinanceCommitmentCommand,scope: RealityTransactionScope) = synchronized(lock) {
        checkOpen(); requireActiveScope(scope,exactCommitment=true)
        val admission=checkNotNull(financeCommitmentSql16Dev)
        admission.checkLive()
        check(admission.writable && command==admission.command && commitmentInTransaction==null && admission.before(betaCommitmentImage()))
        val owner=RealityFinance9CommitmentWriter(connection)
        when(command) {
            is BetaFinanceCommitmentCommand.Create -> owner.create(command.value)
            is BetaFinanceCommitmentCommand.Lifecycle -> owner.change(command.value)
        }
        owner.advanceBetaRevision(admission.expectedRevision)
        admission.after(betaCommitmentImage()); commitmentInTransaction=scope.transactionId
    }
    fun exactBetaFinanceCommitmentCreateDevOnly(): FinanceCommitmentWritePort = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeCommitmentSql16Dev)
        check(admission.writable && admission.command is BetaFinanceCommitmentCommand.Create); admission.checkLive()
        FinanceCommitmentWritePort { command,scope -> changeBetaCommitment(BetaFinanceCommitmentCommand.Create(command),scope) }
    }
    fun exactBetaFinanceCommitmentLifecycleDevOnly(): FinanceCommitmentLifecyclePort = synchronized(lock) {
        checkOpen(); val admission=checkNotNull(financeCommitmentSql16Dev)
        check(admission.writable && admission.command is BetaFinanceCommitmentCommand.Lifecycle); admission.checkLive()
        FinanceCommitmentLifecyclePort { command,scope -> changeBetaCommitment(BetaFinanceCommitmentCommand.Lifecycle(command),scope) }
    }

    fun canReviewBetaSql16FinanceBudget(command: FinanceBudgetChange): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeBudgetSql16Dev)
        check(admission.isBeta && !admission.writable && activeTransactionId == null)
        admission.checkLive()
        admission.betaBefore(command, readFinance(), RealityFinance9Budget(connection).betaRows(), readBetaTransferLinks()).also { admission.checkLive() }
    }
    fun canChangeExactSql16FinanceBudget(command: FinanceBudgetChange): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeBudgetSql16Dev)
        check(admission.isBeta && admission.writable)
        admission.checkLive()
        admission.betaBefore(command, readFinance(), RealityFinance9Budget(connection).betaRows(), readBetaTransferLinks()).also { admission.checkLive() }
    }
    fun provesBetaSql16FinanceBudgetEffect(command: FinanceBudgetChange): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeBudgetSql16Dev)
        check(admission.isBeta && activeTransactionId == null)
        admission.checkLive()
        admission.betaEffect(command, readFinance(), RealityFinance9Budget(connection).betaRows()).also { admission.checkLive() }
    }

    fun readExactSql16DevFinanceBudget(): Sql16DevFinanceBudgetAdmission.Status = synchronized(lock) {
        checkOpen()
        val profile = checkNotNull(financeBudgetSql16Dev)
        profile.checkLive()
        check(readSchemaVersion() == 16)
        RealityFinance9Budget(connection).exactW10Status().also { profile.checkLive() }
    }

    /** Read the same deterministic logical image that the Product DEV writer attests before COMMIT. */
    fun productFinanceLogicalDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeBudgetSql16Dev)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun canCreateExactSql16FinanceAccount(command: FinanceAccountCreate): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeAccountSql16Dev)
        admission.checkLive()
        val before = readFinance()
        admission.writable && command == admission.command && before.revision == admission.expectedRevision &&
            (command.currency.value=="ARS" || (admission.isAlphaManual && RealityAlphaFinanceFxSchemaV5.isInstalled(connection))) &&
            before.accounts.none { it.accountId == command.accountId }
    }

    fun productFinanceAccountDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeAccountSql16Dev)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun canRecordExactSql16FinanceExpense(command: FinanceEntryRecord): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeExpenseSql16Dev)
        admission.checkLive()
        val before = readFinance()
        if (admission.isBeta) return@synchronized admission.writable && command == admission.command &&
            (!admission.isAlphaManual || hasConfirmedFinanceOpening(command.accountId)) && admission.betaBefore(before)
        val account = before.accounts.singleOrNull()
        admission.writable && command == admission.command && before.revision == admission.expectedRevision &&
            account != null && account.accountId == command.accountId && account.currency == FinanceCurrencyCode.of("ARS") &&
            account.nature == FinanceAccountNature.CASH &&
            account.openingBalanceMinor == Sql16DevFinanceExpenseAdmission.SEED_BALANCE_MINOR &&
            before.entries.isEmpty()
    }

    fun productObjectiveCreateDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(objectiveCreateSql16Dev)
        check(admission.isProduct)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun productMatterCreateDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(matterCreateSql16Dev)
        check(admission.isProduct)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun productFinanceExpenseDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeExpenseSql16Dev)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun canRecordExactSql16FinanceIncome(command: FinanceEntryRecord): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeIncomeSql16Dev)
        admission.checkLive()
        val before = readFinance()
        if (admission.isBeta) return@synchronized admission.writable && command == admission.command &&
            (!admission.isAlphaManual || hasConfirmedFinanceOpening(command.accountId)) && admission.betaBefore(before)
        val account = before.accounts.singleOrNull()
        admission.writable && command == admission.command && before.revision == admission.expectedRevision &&
            account != null && account.accountId == command.accountId && account.currency == FinanceCurrencyCode.of("ARS") &&
            account.nature == FinanceAccountNature.CASH &&
            account.openingBalanceMinor == Sql16DevFinanceIncomeAdmission.SEED_BALANCE_MINOR &&
            before.entries.isEmpty()
    }

    fun productFinanceIncomeDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeIncomeSql16Dev)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    fun exactProductFinanceTransferWriteDevOnly(): FinanceTransferWritePort = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeTransferSql16Dev)
        admission.checkLive()
        check(admission.writable && readSchemaVersion() == 16)
        FinanceTransferWritePort(::recordFinanceTransfer)
    }

    fun canRecordExactSql16FinanceTransfer(command: FinanceTransferRecord): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeTransferSql16Dev)
        admission.checkLive()
        val before = readFinance()
        if (admission.isBeta) return@synchronized admission.writable && command == admission.command &&
            betaTransferConfirmedOpenings(command) && admission.betaBefore(before, readBetaTransferLinks())
        admission.writable && command == admission.command && before.revision == admission.expectedRevision &&
            before.entries.isEmpty() && before.accounts.size == 2 && command.matchesAccounts(before) &&
            before.accounts.all { it.nature == FinanceAccountNature.CASH && hasConfirmedFinanceOpening(it.accountId) } &&
            before.ledgerMinor(command.fromAccountId) == Sql16DevFinanceTransferAdmission.FROM_BALANCE &&
            before.ledgerMinor(command.toAccountId) == Sql16DevFinanceTransferAdmission.TO_BALANCE &&
            before.ledgerMinor(command.fromAccountId) >= command.amountMinor &&
            connection.prepare("SELECT count(*) FROM finance_transfer").use { it.step() && it.getLong(0) == 0L }
    }

    private fun betaTransferConfirmedOpenings(command: FinanceTransferRecord): Boolean =
        hasConfirmedFinanceOpening(command.fromAccountId) && hasConfirmedFinanceOpening(command.toAccountId)

    /** Exact read-only review admission. No widening to arbitrary link queries or writes. */
    fun canReviewBetaSql16FinanceTransfer(command: FinanceTransferRecord): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeTransferSql16Dev)
        check(admission.isBeta && !admission.writable && activeTransactionId == null)
        admission.checkLive()
        (command == admission.command && betaTransferConfirmedOpenings(command) &&
            admission.betaBefore(readFinance(), readBetaTransferLinks())).also { admission.checkLive() }
    }

    /** Reconcile only the exact command under the original material witness.
     * The caller independently verifies the canonical COMMITTED attempt and receipt. */
    fun provesBetaSql16FinanceTransferEffect(command: FinanceTransferRecord): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeTransferSql16Dev)
        check(admission.isBeta && activeTransactionId == null)
        admission.checkLive()
        (command == admission.command && betaTransferConfirmedOpenings(command) &&
            admission.betaEffect(readFinance(), readBetaTransferLinks())).also { admission.checkLive() }
    }

    private fun readBetaTransferLinks(): List<BetaTransferLink> =
        connection.prepare("""
            SELECT transfer_id, from_account_id, to_account_id, debit_entry_id, credit_entry_id,
                   currency_code, amount_minor, effective_at_epoch_millis, recorded_at_epoch_millis
            FROM finance_transfer ORDER BY transfer_id
        """.trimIndent()).use { row ->
            buildList {
                while (row.step()) add(BetaTransferLink(row.getText(0), row.getText(1), row.getText(2),
                    row.getText(3), row.getText(4), row.getText(5), row.getLong(6), row.getLong(7), row.getLong(8)))
            }
        }

    fun productFinanceTransferDigestDevOnly(): String = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(financeTransferSql16Dev)
        admission.checkLive()
        check(readSchemaVersion() == 16 && activeTransactionId == null)
        exactProductDigest().also { admission.checkLive() }
    }

    private fun verifyExactProductTransfer(command: FinanceTransferRecord, revision: Long) {
        val after = readFinance()
        val legs = listOf(FinanceEntryKind.EXPENSE, FinanceEntryKind.INCOME).map { kind ->
            val leg = command.entry(kind)
            FinanceEntrySnapshot(leg.entryId, leg.accountId, leg.amountMinor, leg.kind,
                command.currency, leg.concept, leg.category, leg.effectiveAtEpochMillis,
                leg.recordedAtEpochMillis, leg.provenanceLabel)
        }
        check(after.revision == Math.addExact(revision, 2L) && after.entries.size == 2 &&
            after.entries.toSet() == legs.toSet() &&
            after.ledgerMinor(command.fromAccountId) ==
                Math.subtractExact(Sql16DevFinanceTransferAdmission.FROM_BALANCE, command.amountMinor) &&
            after.ledgerMinor(command.toAccountId) ==
                Math.addExact(Sql16DevFinanceTransferAdmission.TO_BALANCE, command.amountMinor))
        connection.prepare("""
            SELECT transfer_id, from_account_id, to_account_id, debit_entry_id, credit_entry_id,
                   currency_code, amount_minor, effective_at_epoch_millis, recorded_at_epoch_millis
            FROM finance_transfer
        """.trimIndent()).use { row ->
            check(row.step() && row.getText(0) == command.transferId.value &&
                row.getText(1) == command.fromAccountId.value && row.getText(2) == command.toAccountId.value &&
                row.getText(3) == legs[0].entryId.value && row.getText(4) == legs[1].entryId.value &&
                row.getText(5) == command.currency.value && row.getLong(6) == command.amountMinor &&
                row.getLong(7) == command.effectiveAtEpochMillis && row.getLong(8) == command.recordedAtEpochMillis &&
                !row.step())
        }
    }

    private fun exactProductDigest(): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        fun add(bytes: ByteArray) {
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
            digest.update(bytes)
        }
        fun addText(text: String) = add(text.toByteArray(Charsets.UTF_8))
        fun ident(text: String): String {
            check(text.matches(Regex("[A-Za-z_][A-Za-z_0-9]{0,127}")))
            return "\"$text\""
        }
        val tables = mutableListOf<String>()
        connection.prepare("SELECT type,name,tbl_name,coalesce(sql,'') FROM sqlite_schema ORDER BY type,name").use { st ->
            while (st.step()) {
                check(tables.size <= 512)
                addText("schema")
                for (i in 0..3) addText(st.getText(i))
                if (st.getText(0) == "table") tables += st.getText(1)
            }
        }
        var total = 0L
        for (table in tables) {
            val name = ident(table)
            val columns = mutableListOf<String>()
            connection.prepare("SELECT name FROM pragma_table_xinfo(?) ORDER BY cid").use { st ->
                st.bindText(1, table)
                while (st.step()) columns += ident(st.getText(0))
            }
            check(columns.size in 1..128)
            val expressions = columns.flatMap { listOf("typeof($it)", "hex(CAST($it AS BLOB))") }
            val order = expressions.indices.joinToString(",") { (it + 1).toString() }
            addText("table")
            addText(table)
            val sql = "SELECT ${expressions.joinToString(",")} FROM $name ORDER BY $order"
            connection.prepare(sql).use { st ->
                while (st.step()) {
                    addText("row")
                    for (i in expressions.indices) {
                        val value = st.getText(i)
                        total += value.length
                        check(total <= 32L * 1024 * 1024)
                        addText(value)
                    }
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    fun exactSql16BudgetSetWriterDevOnly(): FinanceBudgetWritePort = synchronized(lock) {
        checkOpen()
        val profile = checkNotNull(financeBudgetSql16Dev)
        check(profile.writable && readSchemaVersion() == 16)
        profile.checkLive()
        val budget = RealityFinance9Budget(connection)
        FinanceBudgetWritePort { command, scope ->
            synchronized(lock) {
                checkOpen()
                requireActiveScope(scope, exactBudgetSet = true)
                profile.checkLive()
                check(budgetCommandReserved == command && budgetSetInTransaction == null &&
                    (if (profile.isBeta) profile.betaBefore(command, readFinance(), budget.betaRows(), readBetaTransferLinks()) else budget.exactW10Status().canSet(command)))
                budget.change(command)
                if (profile.isBeta) profile.betaAfter(readFinance(), budget.betaRows(), readBetaTransferLinks())
                else check(budget.exactW10Status().proves(command))
                budgetSetInTransaction = scope.transactionId
            }
        }
    }

    fun finance9BudgetWriteForDevOnly(): FinanceBudgetWritePort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) { "Budget changes require ACTIVE9 DEV Reality" }
        val budget = RealityFinance9Budget(connection)
        FinanceBudgetWritePort { command, scope ->
            synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                budget.change(command)
            }
        }
    }

    /** The ACTIVE9 host supplies live foreground and finance:all read admission. */
    fun finance9ActiveDevBudgetRead(ownerAdmission: () -> Boolean): FinanceBudgetReadPort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) { "Budget reads require ACTIVE9 DEV Reality" }
        val budget = RealityFinance9Budget(connection)
        val denied = FinanceBudgetObservation(FinanceBudgetCoverage.DENIED)
        val unavailable = FinanceBudgetObservation(FinanceBudgetCoverage.UNAVAILABLE)
        FinanceBudgetReadPort { query ->
            runCatching {
                withMaterialAdmission {
                    synchronized(lock) {
                        when {
                            closed || activeTransactionId != null || readSchemaVersion() != 9 -> unavailable
                            !ownerAdmission() -> denied
                            else -> {
                                connection.execSQL("BEGIN DEFERRED TRANSACTION")
                                val result = try {
                                    budget.observe(query)
                                } finally {
                                    connection.execSQL("ROLLBACK TRANSACTION")
                                }
                                if (ownerAdmission()) result else denied
                            }
                        }
                    }
                }
            }.getOrDefault(unavailable)
        }
    }

    fun finance9CommitmentLifecycleForDevOnly(): FinanceCommitmentLifecyclePort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) { "Calendar changes require ACTIVE9 DEV Reality" }
        val writer = RealityFinance9CommitmentWriter(connection)
        FinanceCommitmentLifecyclePort { command, scope ->
            synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                writer.change(command)
            }
        }
    }

    /** The ACTIVE9 host supplies live foreground and finance:all read admission. */
    fun finance9ActiveDevCommitmentCalendar(
        ownerAdmission: () -> Boolean,
    ): FinanceCommitmentCalendarReadPort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) { "Calendar reads require ACTIVE9 DEV Reality" }
        val owner = RealityFinance9CommitmentWriter(connection)
        FinanceCommitmentCalendarReadPort { query ->
            runCatching {
                withMaterialAdmission {
                    synchronized(lock) observation@{
                        if (closed || activeTransactionId != null || readSchemaVersion() != 9 ||
                            !ownerAdmission()
                        ) return@observation null
                        connection.execSQL("BEGIN DEFERRED TRANSACTION")
                        val result = try {
                            owner.readCalendar(query)
                        } finally {
                            connection.execSQL("ROLLBACK TRANSACTION")
                        }
                        result.takeIf { ownerAdmission() }
                    }
                }
            }.getOrNull()
        }
    }

    /** Read-only ADMITTED Finance9, never opens a connection or issues authority. */
    fun w08ProjectionInActiveFinance9Dev(
        generation: String, sequence: Long, admitted: () -> Boolean,
    ): RealityW08ProjectionReadPort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9)
        require(generation.isNotBlank() && sequence > 0)
        object : RealityW08ProjectionReadPort {
            override fun accounts() = w08Read(admitted) { RealityW08ProjectionSources(connection).accounts() }
            override fun observe(request: RealityW08ProjectionReadPort.Request) = w08Read(admitted) {
                val sources = RealityW08ProjectionSources(connection)
                sources.requireBoundedLedger()
                sources.observe(generation, sequence, readFinance(), request)
            }
        }
    }

    private fun <T> w08Read(admitted: () -> Boolean, work: () -> T): T? = runCatching {
        withMaterialAdmission {
            synchronized(lock) {
                if (closed || activeTransactionId != null || readSchemaVersion() != 9 || !admitted())
                    return@synchronized null
                connection.execSQL("BEGIN DEFERRED TRANSACTION")
                val value = try { work() } finally { connection.execSQL("ROLLBACK TRANSACTION") }
                value.takeIf { admitted() }
            }
        }
    }.getOrNull()

    /**
     * Exact-account projection on an already pinned SQL16 DEV READ_ONLY connection.
     * Does not select a generation, mint a grant, open a connection or accept Apply.
     */
    fun snapshotPinnedSql16FinanceProjectionDevOnly(
        generation: String,
        sequence: Long,
        request: RealityW08ProjectionReadPort.Request,
        currentFinanceRead: () -> Boolean,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? {
        require(request.offsetMonths == 0)
        return snapshotPinnedSql16BoundFinance(generation, sequence, request, false, currentFinanceRead)
    }

    /** Authenticated beta-only read called by the fixed canonical graph.
     * The ProductFirst synthetic dashboard gate remains exactly as before. */
    fun snapshotActiveBetaFinanceProductForTrustedHost(
        generation: String, sequence: Long, query: RealityBetaFinanceProductQuery,
        current: () -> Unit,
    ): RealityBetaFinanceProductReadSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null && activeApplyScope == null && readSchemaVersion() == 16 &&
            householdRecipeSaveWriteDev == null && w06AtomicDev == null &&
            objectiveCreateSql16Dev == null && matterCreateSql16Dev == null && reminderSql16Dev == null &&
            financeBudgetSql16Dev == null && financeAccountSql16Dev == null &&
            financeExpenseSql16Dev == null && financeTransferSql16Dev == null &&
            financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
            householdNeedsSql16Dev == null && financeCommitmentSql16Dev == null &&
            financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null)
        require(generation.isNotBlank() && sequence > 0)
        val fence = checkNotNull(householdActive16DevReadOnly)
        fun live():Boolean { check(fence()); current(); return true }
        live()
        connection.execSQL("BEGIN DEFERRED TRANSACTION")
        try {
            val asOf = System.currentTimeMillis()
            val today = java.time.Instant.ofEpochMilli(asOf).atZone(query.zone).toLocalDate()
            RealityW08ProjectionSources(connection).requireBoundedLedger()
            val ledger = readFinance()
            val dashboard = checkNotNull(productFinanceDashboard(connection,generation,sequence,
                ledger,query.currency,query.zone,asOf,::live))
            check(dashboard.currency == query.currency && dashboard.stamp.revision == ledger.revision &&
                dashboard.stamp.asOfMillis == asOf && dashboard.stamp.generation == generation &&
                dashboard.stamp.sequence == sequence && dashboard.zone == query.zone)
            live()
            val calendar = RealityFinance9CommitmentWriter(connection).readCalendar(
                FinanceCommitmentCalendarQuery(query.from,query.through,today,query.currency))
            check(calendar.debts.all { it.currency == query.currency } &&
                calendar.schedules.all { it.definition.currency == query.currency })
            check(calendar.items.all { YearMonth.from(it.dueDate) in query.from..query.through })
            live()
            val alpha = RealityAlphaFinanceCommitmentSchemaV2.isInstalled(connection)
            val offset = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(today),query.from)
            val selection = ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Selection(query.currency)
            val selectedInput = if(alpha && query.includeMonthClose) {
                require(query.from==query.through && offset in 0L..12L)
                RealityW08ProjectionSources(connection).projectionInput(generation,sequence,ledger,
                    RealityW08ProjectionReadPort.Request(selection,query.zone,asOf,offset.toInt())).also {
                    check(it.stamp.revision==ledger.revision && it.stamp.asOfMillis==asOf)
                }
            } else null
            val budget = query.budgetKey?.let { key ->
                if(selectedInput!=null) return@let RealityFinance9Budget(connection).observeAlpha(FinanceBudgetQuery(key,query.zone),selectedInput)
                val exact = RealityFinance9Budget(connection).observe(FinanceBudgetQuery(key,query.zone))
                check(exact.sourceRevision == ledger.revision)
                // The native dashboard observation has explicit asOf and source-coverage semantics.
                // Prefer that row if present; otherwise retain the exact native civil-month query,
                // but never infer safe capacity when the commitment projection is partial.
                val row = dashboard.budgets?.singleOrNull { it.period == key.period && it.category == key.category.value }
                val result = row?.observation ?: exact
                check(result.sourceRevision == ledger.revision)
                if (dashboard.projection.commitmentSource != ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Source.COMPLETE ||
                    dashboard.budgets == null)
                    result.copy(coverage=FinanceBudgetCoverage.PARTIAL,uncategorizedCommitmentsMinor=null,estimatedAvailableMinor=null)
                else result
            }
            val monthClose = if (query.includeMonthClose) {
                val offset = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(today), query.from)
                require(query.from == query.through && offset in 0L..114L)
                val selection = ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Selection(query.currency)
                val input = selectedInput ?: RealityW08ProjectionSources(connection).projectionInput(generation,sequence,ledger,
                    RealityW08ProjectionReadPort.Request(selection,query.zone,asOf,offset.toInt()))
                check(input.stamp.revision == ledger.revision && input.stamp.asOfMillis == asOf)
                ar.com.faro.v5.owner.finance.api.W08BalanceProjection.project(input,selection,offset.toInt())
                    .details.single { it.point.period == query.from }.point
            } else null
            fun <T> frozen(rows:List<T>):List<T> = java.util.Collections.unmodifiableList(ArrayList(rows))
            val reconciliation=selectedInput?.let { input ->
                val byId=ledger.entries.filter{it.currency==query.currency &&
                    it.recordedAtEpochMillis<=asOf && it.effectiveAtEpochMillis<=asOf}.associateBy{it.entryId.value}
                val rows=RealityFinance9CommitmentWriter(connection).betaRows()
                val transfers=readBetaTransferLinks().flatMap{listOf(it.debit,it.credit)}.toSet() + RealityAlphaFinanceFxRows(connection).read(ledger).flatMap{listOf(it.debitId,it.creditId)}
                val linked=rows.payments.map{it.entry}
                check(linked.size==linked.toSet().size && linked.none{it in transfers})
                val selected=calendar.items.filter{it.state!=ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.CANCELLED}
                val exact=selected.map { item ->
                    val links=rows.payments.filter{it.item==item.id.value}
                    val sum=links.fold(0L){total,link->
                        val actual=checkNotNull(byId[link.entry])
                        check(actual.kind==item.direction && actual.amountMinor==link.amount && actual.currency==query.currency)
                        Math.addExact(total,link.amount)
                    }
                    check(sum==item.paidMinor && Math.subtractExact(item.expectedMinor,sum)==item.outstandingMinor)
                    RealityAlphaFinanceReconciliationRow(item.id.value,item.title,item.direction,item.expectedMinor,
                        sum,item.outstandingMinor,frozen(links.map{FinanceEntryId.of(it.entry)}),true)
                }
                val estimated=input.commitments.filter{!it.exactDueDay && YearMonth.from(it.due)==query.from}
                    .map{ term->val amount=checkNotNull(term.minor);check(term.paidEntries.isEmpty())
                        RealityAlphaFinanceReconciliationRow(term.id,null,term.kind,amount,0L,amount,emptyList(),false)}
                val unlinked=byId.values.filter{it.entryId.value !in linked && it.entryId.value !in transfers &&
                    YearMonth.from(java.time.Instant.ofEpochMilli(it.effectiveAtEpochMillis).atZone(query.zone))==query.from}
                RealityAlphaFinanceReconciliation(query.from,ledger.revision,
                    input.commitmentSource==ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Source.COMPLETE,
                    frozen(exact+estimated),frozen(unlinked))
            }
            RealityBetaFinanceProductReadSnapshot(query,dashboard,
                calendar.copy(debts=frozen(calendar.debts),schedules=frozen(calendar.schedules),items=frozen(calendar.items)),budget,monthClose,reconciliation,
                if(alpha && query.currency.value=="ARS" && RealityAlphaFinanceProtectionSchemaV3.isInstalled(connection)) {
                    val free=dashboard.projection.days.single{it.date==dashboard.projection.today}.free
                    RealityAlphaFinanceProtectionRows(connection).read(ledger).observation(ledger.revision,
                        free.minor.takeIf{free.coverage==ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Coverage.COMPLETE})
                } else null,
                if(alpha && query.currency.value=="ARS" && RealityAlphaFinanceCreditSchemaV4.isInstalled(connection)) {
                    val finance=betaCommitmentImage()
                    check(finance.ledger.revision==ledger.revision)
                    checkNotNull(finance.creditRows).observation(finance)
                } else null)
                .also { live(); check(readFinance().revision == ledger.revision) }
        } finally {
            connection.execSQL("ROLLBACK TRANSACTION")
        }
    } }

    /** Separate ProductFirst inventory read; callers must hold its live owner ticket. */
    fun snapshotPinnedSql16ProductFinanceInventoryDevOnly(
        generation: String, sequence: Long, zone: java.time.ZoneId, asOf: Long,
        currentInventory: () -> Boolean,
    ): RealityProductFinanceInventory? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val fence = checkNotNull(householdActive16DevReadOnly) { "Pinned SQL16 read profile required" }
        check(w06AtomicDev == null && householdRecipeSaveWriteDev == null && activeApplyScope == null &&
            activeTransactionId == null && readSchemaVersion() == 16)
        require(generation == "p003a-product-finance-sql16" && sequence == 32L && asOf >= 0L)
        fun admitted() = fence() && currentInventory()
        if (!admitted()) return@synchronized null
        connection.execSQL("BEGIN DEFERRED TRANSACTION")
        val answer = try {
            val sources = RealityW08ProjectionSources(connection)
            sources.requireBoundedLedger()
            val ledger = readFinance()
            productFinanceInventory(
                ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Stamp(generation, sequence, ledger.revision, asOf),
                zone, ledger, sources.accounts(), sources.openings(asOf), ::admitted,
            )
        } finally {
            connection.execSQL("ROLLBACK TRANSACTION")
        }
        answer?.takeIf { admitted() }
    } }

    /** New independently ticketed D25 DEV read. Never extends the inventory or selected-account port. */
    fun snapshotPinnedSql16ProductFinanceDashboardDevOnly(
        generation: String, sequence: Long, currency: FinanceCurrencyCode,
        zone: java.time.ZoneId, asOf: Long, currentDashboard: () -> Boolean,
    ): RealityProductFinanceDashboard? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val fence = checkNotNull(householdActive16DevReadOnly) { "Pinned SQL16 read profile required" }
        check(w06AtomicDev == null && householdRecipeSaveWriteDev == null && activeApplyScope == null &&
            activeTransactionId == null && readSchemaVersion() == 16)
        require(generation == "d25-dashboard-sql16" && sequence == 32L && asOf >= 0L &&
            currency.value in setOf("ARS","USD"))
        fun admitted() = fence() && currentDashboard()
        if (!admitted()) return@synchronized null
        connection.execSQL("BEGIN DEFERRED TRANSACTION")
        val result = try {
            RealityW08ProjectionSources(connection).requireBoundedLedger()
            productFinanceDashboard(connection,generation,sequence,readFinance(),currency,zone,asOf,::admitted)
        } finally {
            connection.execSQL("ROLLBACK TRANSACTION")
        }
        result?.takeIf { admitted() }
    } }

    // The previously admitted ProductFirst ticket may only open its exact window.
    fun snapshotPinnedSql16ProductFinanceWindowDevOnly(
        generation: String,
        sequence: Long,
        request: RealityW08ProjectionReadPort.Request,
        admittedOffset: Int,
        currentFinanceRead: () -> Boolean,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? {
        require(generation == "p003a-product-finance-sql16" && sequence == 32L &&
            request.offsetMonths == admittedOffset && admittedOffset in setOf(0, 7, 12, 36))
        val account = request.selection.account?.value
        val currency = request.selection.currency.value
        require((account == "p003a-caja-ars" && currency == "ARS") ||
            (account == "p003a-caja-usd" && currency == "USD"))
        return snapshotPinnedSql16BoundFinance(generation, sequence, request, true, currentFinanceRead)
    }

    /** Called only under the separately authenticated synthetic owner's immutable custody. */
    fun readExactProductObligationDevOnly(
        accountId: FinanceAccountId, currency: FinanceCurrencyCode, id: FinanceCommitmentId,
        period: YearMonth, day: LocalDate, current: () -> Unit,
    ): FinanceCalendarItem? = synchronized(lock) {
        checkOpen()
        check(householdStage16ReadOnly && activeTransactionId == null && activeApplyScope == null &&
            readSchemaVersion() == 16)
        require(accountId.value == "p003a-caja-ars" && currency.value == "ARS" &&
            (id.value == "p0a-ars-current" || id.value == "p0a-ars-m36"))
        current()
        connection.execSQL("BEGIN DEFERRED TRANSACTION")
        try {
            val accountPresent = connection.prepare(
                "SELECT account_id FROM finance_account WHERE account_id=? AND currency_code=?"
            ).use { st ->
                st.bindText(1, accountId.value)
                st.bindText(2, currency.value)
                st.step() && st.getText(0) == accountId.value && !st.step()
            }
            if (!accountPresent) return@synchronized null
            val item = RealityFinance9CommitmentWriter(connection).readExactItem(
                FinanceCommitmentCalendarQuery(period, period, day, currency), id,
            ) ?: return@synchronized null
            check(item.id == id && YearMonth.from(item.dueDate) == period && item.schedule == null && item.debtId == null)
            current()
            item
        } finally {
            connection.execSQL("ROLLBACK TRANSACTION")
        }
    }

    private fun snapshotPinnedSql16BoundFinance(
        generation: String,
        sequence: Long,
        request: RealityW08ProjectionReadPort.Request,
        productWindow: Boolean,
        currentFinanceRead: () -> Boolean,
    ): ar.com.faro.v5.owner.finance.api.W08BalanceProjection.Result? =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val fence = checkNotNull(householdActive16DevReadOnly) { "Pinned SQL16 read profile required" }
            check(w06AtomicDev == null && householdRecipeSaveWriteDev == null &&
                activeApplyScope == null && activeTransactionId == null && readSchemaVersion() == 16)
            require(generation.isNotBlank() && sequence > 0 && request.selection.account != null)
            if (!fence() || !currentFinanceRead()) return@synchronized null
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            val answer = try {
                val sources = RealityW08ProjectionSources(connection)
                sources.requireBoundedLedger()
                val ledger = readFinance()
                val selected = sources.observe(generation, sequence, ledger, request)
                if (!productWindow) selected else {
                    // An extended horizon must not alter the current annual picture or disclose
                    // cross-account obligations. Keep partial estimates computed by W08.
                    val base = if (request.offsetMonths == 0) selected else
                        sources.observe(generation, sequence, ledger, request.copy(offsetMonths = 0))
                    selected.copy(chart = base.chart, presentClose = base.presentClose,
                        details = selected.details.map { detail ->
                            detail.copy(obligations = detail.obligations.filter { it.account == request.selection.account })
                        })
                }
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
            answer.takeIf { fence() && currentFinanceRead() && it.selection == request.selection }
        } }

    /** Real owner ports bound to the existing single Reality transaction gate. */
    val objectivePersistence: ObjectivePersistencePort =
        object : ObjectivePersistencePort {
            override fun read(): ObjectiveSnapshot = readObjectives()
            override fun upsert(
                record: ObjectiveRecord,
                transactionScope: RealityTransactionScope,
            ): ObjectiveRecord = upsertObjective(record, transactionScope)
        }

    val matterPersistence: MatterPersistencePort =
        object : MatterPersistencePort {
            override fun read(): MatterSnapshot = readMatters()
            override fun upsert(
                record: MatterRecord,
                transactionScope: RealityTransactionScope,
            ): MatterRecord = upsertMatter(record, transactionScope)
        }

    /** Internal-only snapshot; no export/restore contract yet. */
    val domainBackup: RealityDomainBackupReadPort =
        RealityDomainBackupReadPort {
            synchronized(lock) {
                checkOpen()
                RealityDomainBackupSnapshot(
                    schemaVersion = SCHEMA_VERSION,
                    objectives = readObjectives(),
                    matters = readMatters(),
                )
            }
        }

    /** Atomic paired read for FBS2 only; never use it to export FBS1. */
    val fbs2Backup: RealityFbs2BackupReadPort = RealityFbs2BackupReadPort {
        synchronized(lock) {
            checkOpen()
            check(activeTransactionId == null) {
                "FBS2 Reality snapshot cannot read an active write transaction"
            }
            RealityFbs2BackupSnapshot(
                legacy = readBackupSnapshot(allowG4 = true),
                g4Domains = domainBackup.snapshot(),
                planningDomains = if (planningStage8) readPlanningSnapshot() else null,
            )
        }
    }

    /** Private G4 restore primitive; external FBS2 binding is not implemented. */
    val domainBackupRestore: RealityDomainBackupRestorePort =
        RealityDomainBackupRestorePort(::restoreOrVerifyG4DomainBackup)

    /** Only available in isolated schema8 STAGED mode; NEVER a user CRUD API. */
    val planningBackup: RealityPlanningBackupReadPort =
        RealityPlanningBackupReadPort { synchronized(lock) {
            check(planningStage8) { "Planning Reality owner not mounted" }
            readPlanningSnapshot()
        } }

    /** Stage-only, authenticated caller must pin archive before this port is used. */
    val planningBackupRestore: RealityPlanningBackupRestorePort =
        RealityPlanningBackupRestorePort(::restoreOrVerifyPlanningStage8)

    /**
     * N032 strictly internal staging seam. Does not mint Apply receipts or
     * authorize Chat/Android operations. Serialized under the Reality mutex.
     */
    internal val planningStageInsert: RealityPlanningStageInsertPort =
        RealityPlanningStageInsertPort(::insertPlanningStage8)

    /** N033A isolated Reality8 scoped insert; NOT exposed to Chat or the app host. */
    internal val planningApplyInsert: RealityPlanningApplyInsertPort =
        RealityPlanningApplyInsertPort(::insertPlanningDuringApply)

    /** N033C3 internal cancellation lease shares the active Apply SQL transaction. */
    internal val planningApplyCancel: RealityPlanningApplyCancelPort =
        RealityPlanningApplyCancelPort(::cancelPlanningDuringApply)

    /**
     * N033B2: typed owner SPI adapters, INTERNAL to Reality and not installed
     * in any operation registry, Chat host or Android entry point.
     * N033A authenticates the active Apply lease and reuses one SQL transaction.
     */
    internal val reminderPersistence: ReminderPersistencePort =
        object : ReminderPersistencePort {
            override fun read(): ReminderSnapshot = planningBackup.snapshot().reminders

            override fun createRule(
                rule: ReminderRule,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): ReminderSnapshot =
                planningApplyInsert.insert(
                    RealityPlanningStageInsert.Rule(rule, expectedOwnerRevision),
                    transactionScope,
                ).reminders
        }

    /**
     * W03-D1: typed reviewed Reminder mutation SPI. ONLY available to a trusted
     * isolated DEV Review/Apply host; same active Reality transaction and receipt.
     * Never install in shipping, nor expose raw mutation from a UI.
     */
    internal val reminderMutationPersistence: ReminderMutationPersistencePort =
        object : ReminderMutationPersistencePort {
            override fun read(): ReminderSnapshot = planningBackup.snapshot().reminders

            override fun updateRule(
                original: ReminderRule,
                revised: ReminderRule,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): ReminderSnapshot = reviewedReminderMutation(
                ReviewedReminderMutation.Update(original, revised, expectedOwnerRevision),
                transactionScope,
            )

            override fun cancelReviewedRule(
                original: ReminderRule,
                cancelledAtEpochMillis: Long,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): ReminderSnapshot = reviewedReminderMutation(
                ReviewedReminderMutation.Cancel(original, cancelledAtEpochMillis, expectedOwnerRevision),
                transactionScope,
            )

            override fun attendOccurrence(
                acknowledged: ReminderOccurrence,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): ReminderSnapshot = reviewedReminderMutation(
                ReviewedReminderMutation.Attend(acknowledged, expectedOwnerRevision),
                transactionScope,
            )
        }

    internal val monthlyPlanPersistence: MonthlyPlanPersistencePort =
        object : MonthlyPlanPersistencePort {
            override fun read(): MonthlyPlanSnapshot = planningBackup.snapshot().monthlyPlan

            override fun createItem(
                item: MonthlyPlanItem,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): MonthlyPlanSnapshot =
                planningApplyInsert.insert(
                    RealityPlanningStageInsert.MonthlyItem(item, expectedOwnerRevision),
                    transactionScope,
                ).monthlyPlan
        }

    /**
     * N031 future trusted-host seam. Exposes ONLY read APIs, not CRUD,
     * write leases, backup-export or Apply. Never bind directly to UI.
     * The host MUST independently authorize each domain and revalidate
     * pointer/ACL before and after the owner's read. No built-in ACL here.
     *
     * Each read is synchronized with this RealityStore's SQLite connection;
     * TWO reads are NOT a single coherent two-owner snapshot.
     */
    fun planningDueReadOwnersForTrustedHost(): RealityPlanningDueReadOwners =
        synchronized(lock) {
            checkOpen()
            check(isPlanningBackupSchemaMounted()) {
                "Planning due read requires admitted Reality8/Finance9"
            }
            fun checkedSnapshot(): RealityPlanningBackupSnapshot = synchronized(lock) {
                checkOpen()
                check(isPlanningBackupSchemaMounted()) {
                    "Planning due source no longer mounted Reality8/Finance9"
                }
                check(activeTransactionId == null) {
                    "Planning due read cannot observe uncommitted Reality Apply"
                }
                readPlanningSnapshot()
            }
            RealityPlanningDueReadOwners(
                reminders = ReminderSnapshotReadApi { checkedSnapshot().reminders },
                monthlyPlan = MonthlyPlanSnapshotReadApi { checkedSnapshot().monthlyPlan },
            )
        }

    /** N033C3 separate internal owner cancellation ports, NOT registered bindings. */
    internal val reminderCancellation: ReminderCancellationPersistencePort =
        object : ReminderCancellationPersistencePort {
            override fun read(): ReminderSnapshot = planningBackup.snapshot().reminders

            override fun cancelRule(
                original: ReminderRule,
                cancelledAtEpochMillis: Long,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): ReminderSnapshot = planningApplyCancel.cancel(
                RealityPlanningApplyCancel.Rule(
                    original, cancelledAtEpochMillis, expectedOwnerRevision,
                ),
                transactionScope,
            ).reminders
        }

    internal val monthlyPlanCancellation: MonthlyPlanCancellationPersistencePort =
        object : MonthlyPlanCancellationPersistencePort {
            override fun read(): MonthlyPlanSnapshot = planningBackup.snapshot().monthlyPlan

            override fun cancelItem(
                original: MonthlyPlanItem,
                cancelledAtEpochMillis: Long,
                expectedOwnerRevision: Long,
                transactionScope: RealityTransactionScope,
            ): MonthlyPlanSnapshot = planningApplyCancel.cancel(
                RealityPlanningApplyCancel.MonthlyItem(
                    original, cancelledAtEpochMillis, expectedOwnerRevision,
                ),
                transactionScope,
            ).monthlyPlan
        }

    /**
     * N033C3 Undo binding is in a separate trusted-only composition factory.
     * It is NOT mounted in any Android Activity, shipping root or Chat.
     * The future host MUST verify source Workspace COMMITTED Review and a
     * distinct human-approved Undo Review + scoped owner grant first.
     */
    fun planningUndoBindingsForTrustedHost(
        catalog: OperationContractLookupPort,
    ): List<OperationBindingPort> = synchronized(lock) {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Undo bindings require explicitly mounted Reality8"
        }
        listOf(RealityPlanningUndoExecuteBinding(this, catalog))
    }

    fun planningUndoRevalidatorsForTrustedHost(
        catalog: OperationContractLookupPort,
    ): List<OperationRevalidationPort> = synchronized(lock) {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Undo revalidation requires explicitly mounted Reality8"
        }
        listOf(RealityPlanningUndoExecuteRevalidation(this, catalog))
    }

    /**
     * W03-D1 trusted DEV host factory. Retain all owner SPI ports INTERNAL to
     * Reality; expose only canonical-operation bindings (never raw CRUD).
     * The caller must still enforce Workspace Review, active generation,
     * foreground, independent Matter-link policy and same-Apply SQL PEP.
     */
    fun reminderMutationBindingsForTrustedHost(
        catalog: OperationContractLookupPort,
        linkedMatterGranted: (String) -> Boolean = { false },
    ): List<S4W03ReminderMutationBinding> = synchronized(lock) {
        checkOpen()
        check(isPlanningBackupSchemaMounted()) {
            "Reminder mutation bindings require admitted Reality8/Finance9"
        }
        S4W03ReminderOperations.supported.map { operation ->
            S4W03ReminderMutationBinding(
                operation, reminderPersistence, reminderMutationPersistence,
                catalog, linkedMatterGranted,
            )
        }
    }

    /**
     * N033C2B4 trusted-host composition ONLY: exposes the two EXISTING
     * owner SPI bindings, not raw CRUD nor a write/authorization capability.
     * The Android host must supply a canonical official descriptor catalog,
     * live human Review, scoped grant lease and SQL authorization PEP.
     * Never install in Surface, shipping or the v2CoreDev activity.
     */
    fun planningCreateBindingsForTrustedHost(
        catalog: OperationContractLookupPort,
    ): List<OperationBindingPort> = synchronized(lock) {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Planning CREATE bindings require existing Reality schema8"
        }
        listOf(
            ReminderCreateBinding(reminderPersistence, catalog),
            MonthlyPlanItemAddBinding(monthlyPlanPersistence, catalog),
        )
    }

    /** Official owner revalidators, under the identical schema8 admission. */
    fun planningCreateRevalidatorsForTrustedHost(
        catalog: OperationContractLookupPort,
    ): List<OperationRevalidationPort> = synchronized(lock) {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Planning CREATE revalidators require existing Reality schema8"
        }
        listOf(
            ReminderCreateRevalidation(reminderPersistence, catalog),
            MonthlyPlanItemAddRevalidation(monthlyPlanPersistence, catalog),
        )
    }

    val maintenance: RealityMaintenancePort =
        RealityMaintenancePort(::inspectForMaintenance)

    val semanticMigration: RealitySemanticMigrationPort =
        object : RealitySemanticMigrationPort {
            override fun snapshot(): RealitySemanticMigrationData =
                readSemanticMigrationSnapshot()

            override fun importFresh(
                data: RealitySemanticMigrationData,
            ): RealitySemanticMigrationData =
                importFreshSemanticMigration(data)
        }

    val backup: RealityBackupPort =
        object : RealityBackupPort {
            override fun snapshot(): RealityBackupSnapshot = readBackupSnapshot()

            override fun restoreOrVerify(
                snapshot: RealityBackupSnapshot,
            ): RealityBackupSnapshot = restoreOrVerifyBackup(snapshot)
        }

    init {
        try {
            withMaterialAdmission {
                synchronized(lock) {
                    if (householdStage10ReadOnly || householdStage12ReadOnly || householdStage13ReadOnly || householdStage14ReadOnly ||
                        householdStage15ReadOnly || householdStage16ReadOnly ||
                        householdActive16DevReadOnly != null || householdActive15DevReadOnly != null ||
                        householdActive14DevReadOnly != null ||
                        (householdActive13DevReadOnly != null && !householdStockCompensationWritableDev) ||
                        (householdActive12DevReadOnly != null && !household12WritableDev) ||
                        (householdActive10Dev != null && !householdNeedsWritableDev)) {
                        connection.execSQL("PRAGMA foreign_keys = ON")
                    } else {
                        configure(fileName)
                    }
                    when {
                        householdActive16DevReadOnly != null -> {
                            check(householdActive16DevReadOnly.invoke())
                            if (w06AtomicDev != null) {
                                w06AtomicDev.checkLive()
                                validateExistingFinanceLayout(16)
                                if (w06AtomicDev.writable) configure(fileName)
                                else connection.execSQL("PRAGMA query_only = ON")
                                w06AtomicDev.checkLive()
                            } else if (exactWriteSql16) {
                                checkExactWriteSql16Live()
                                validateExistingFinanceLayout(16)
                                if (reminderSql16Dev != null) readPlanningSnapshot().requireRestorable()
                                if (objectiveCreateSql16Dev?.isBeta == true || matterCreateSql16Dev?.isBeta == true)
                                    RealityBetaPlanningGenesisSchemaDev.requireDefinitions(connection)
                                configure(fileName)
                                checkExactWriteSql16Live()
                            } else if (householdRecipeSaveWriteDev == null || householdRecipeSaveWriteDev.betaMenu?.writable == false) connection.execSQL("PRAGMA query_only = ON")
                            else {
                                householdRecipeSaveWriteDev.checkLive()
                                validateExistingFinanceLayout(16)
                                configure(fileName)
                                householdRecipeSaveWriteDev.checkLive()
                            }
                            RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection)
                            smartCompraSql16Dev?.let { smartCompraLedger() }
                            RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection)
                            validateExistingFinanceLayout(16)
                            check(householdActive16DevReadOnly.invoke()) {
                                "SQL16 ACTIVE-compatible DEV reader owner changed during construction"
                            }
                        }
                        householdActive15DevReadOnly != null -> {
                            check(householdActive15DevReadOnly.invoke())
                            RealityHousehold15ConsumptionRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(15)
                            check(householdActive15DevReadOnly.invoke())
                        }
                        householdActive14DevReadOnly != null -> {
                            check(householdActive14DevReadOnly.invoke())
                            RealityHousehold14ReservationRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(14)
                            check(householdActive14DevReadOnly.invoke())
                        }
                        householdActive13DevReadOnly != null -> {
                            check(householdActive13DevReadOnly.invoke())
                            RealityHousehold13CompensationRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(13)
                            check(householdActive13DevReadOnly.invoke())
                        }
                        householdActive12DevReadOnly != null -> {
                            check(householdActive12DevReadOnly.invoke())
                            RealityHousehold12PurchaseRowsPort.readTrustedTwelveConnection(connection)
                            validateExistingFinanceLayout(12)
                            check(householdActive12DevReadOnly.invoke())
                        }
                        householdStage12ReadOnly -> {
                            Household11ReceiptRowsSql.checkTables(connection)
                            validateExistingFinanceLayout(12)
                        }
                        householdStage14ReadOnly -> {
                            RealityHousehold14ReservationRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(14)
                        }
                        householdStage16ReadOnly -> {
                            RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection)
                            RealityHousehold16KitchenSchema.requireDefinitions(connection)
                            validateExistingFinanceLayout(16)
                        }
                        householdStage15ReadOnly -> {
                            RealityHousehold15ConsumptionRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(15)
                        }
                        householdStage13ReadOnly -> {
                            RealityHousehold13CompensationRowsPort.captureConnection(connection)
                            validateExistingFinanceLayout(13)
                        }
                        householdStage10ReadOnly -> {
                            Household10RowsSql.checkSchema(connection)
                            validateExistingFinanceLayout(10)
                        }
                        householdActive10Dev != null -> {
                            check(householdActive10Dev.invoke())
                            Household10RowsSql.checkSchema(connection)
                            validateExistingFinanceLayout(10)
                        }
                        financeStage9 || financeActive9 -> validateExistingFinanceLayout(9)
                        planningStage8 -> initializePlanningStage8()
                        else -> initializeSchema()
                    }
                }
            }
        } catch (failure: Throwable) {
            failure.suppressResourceClose(connection)
            throw failure
        }
    }

    // SQL16 standalone root permits only exact purchase, receipt or receipt compensation.
    // Validate the full chronological history; reservations and consumption remain excluded.
    private fun smartCompraHistory(): RealityHousehold13CompensationRows {
        val owner = checkNotNull(smartCompraSql16Dev)
        owner.checkLive()
        val rows = RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection)
        if(owner.beta) requireCanonicalBetaConsumptionHistory(rows,owner.command.principal)
        else check(rows.consumptions.isEmpty() && rows.historical.reservations.isEmpty()) {
            "SmartCompra root has unsupported stock effects"
        }
        val history = rows.historical.historical
        val purchases = history.historical.purchases.associateBy { it.purchaseRef }
        val receipts = history.historical.receipts.receipts
        check(purchases.values.all { it.confirmedBy == owner.command.principal })
        check(receipts.all { row ->
            row.receiptId == row.intentKey && purchases[row.purchaseRef]?.let {
                it.stockItemRef == row.stockItemRef && it.unit == row.unit
            } == true
        })
        check(history.compensations.all { it.compensationId == it.intentKey })
        if (owner.beta) check(history.compensations.isEmpty())
        val ids = receipts.map { it.receiptId } + history.compensations.map { it.compensationId }
        check(ids.distinct().size == ids.size)
        owner.checkLive()
        return history
    }

    /** Existing beta only: every consumed line belongs to an authentic
     * committed preparation receipt, never a standalone or foreign event.
     * Preserve the independent legacy SmartCompra prohibition unchanged. */
    private fun requireCanonicalBetaConsumptionHistory(rows: RealityHousehold15ConsumptionRows, principal:String) {
        check(rows.historical.reservations.isEmpty() && rows.historical.historical.compensations.isEmpty())
        val ledger=rows.historical.historical.historical
        check(ledger.purchases.all { it.confirmedBy==principal } && ledger.receipts.receipts.all {
            it.receiptId==it.intentKey && it.receiptId.matches(Regex("beta-stock-receipt:[a-f0-9]{64}"))
        })
        val kitchen=RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection)
        val events=rows.consumptions.associateBy { it.eventId }
        check(events.size==rows.consumptions.size && kitchen.consumptionLinks.size==events.size &&
            kitchen.consumptionLinks.map { it.stockEventRef }.toSet()==events.keys)
        for(prep in kitchen.preparations) {
            check(prep.type==KitchenPreparationChange.PREPARED && prep.principal==principal)
            val tx=TransactionId(prep.transactionRef)
            val expectedPrep="kit-prep-"+CanonicalHashBuilder.domain("w05.kitchen.batch.preparation.v1")
                .string("transaction",tx.value).sha256Hex()
            val attempt=checkNotNull(findAttempt(tx));val receipt=checkNotNull(findReceipt(tx))
            check(prep.eventRef==expectedPrep && attempt.state==ApplyAttemptJournalState.COMMITTED &&
                receipt.transactionId==tx && receipt.planFingerprint==attempt.planFingerprint)
            val linked=kitchen.consumptionLinks.filter { it.preparationEventRef==prep.eventRef }
            check(linked.isNotEmpty() && linked.all { it.principal==principal && it.type==KitchenPreparationChange.PREPARED })
            val batch=linked.map { events.getValue(it.stockEventRef) }.sortedBy { it.revision }
            batch.forEachIndexed { index,row ->
                val id="kit-consume-"+CanonicalHashBuilder.domain("w05.kitchen.batch.consumption.v1")
                    .string("transaction",tx.value).string("index",index.toString()).sha256Hex()
                check(row.eventId==id && row.intentKey==id && row.consumptionRef==id &&
                    row.principal==principal && row.type==RealityHousehold15ConsumptionType.CONSUME &&
                    row.reservationRef==null && row.revision==Math.addExact(batch.first().revision,index.toLong()))
            }
        }
        check(kitchen.consumptionLinks.all { link -> kitchen.preparations.any { it.eventRef==link.preparationEventRef } })
    }

    /** Validate the complete existing prepared-food history before a new exact beta
     * operation or recovery. The original preparation and each food event must have
     * a canonical COMMITTED journal/receipt, not merely a matching row. */
    private fun requireCanonicalBetaPreparedFoodHistory(principal: String) {
        requireCanonicalBetaConsumptionHistory(RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection),principal)
        val k=RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection)
        for ((prepRef,rows) in k.preparedFood.groupBy { it.preparationEventRef }) {
            val parent=checkNotNull(k.preparations.singleOrNull { it.eventRef==prepRef &&
                it.principal==principal && it.type==KitchenPreparationChange.PREPARED })
            check(k.preparations.none { it.originRef==parent.eventRef })
            check(rows.map { it.transactionRef }.distinct().size==rows.size)
            for(row in rows) {
                val tx=TransactionId(row.transactionRef)
                val attempt=checkNotNull(findAttempt(tx));val receipt=checkNotNull(findReceipt(tx))
                val expected="kitchen-food-"+CanonicalHashBuilder.domain("w05.kitchen.prepared.food.event.v1")
                    .string("transaction",tx.value).sha256Hex()
                check(row.eventRef==expected && row.principal==principal && row.type!=KitchenFoodChange.UNDO &&
                    attempt.state==ApplyAttemptJournalState.COMMITTED && receipt.transactionId==tx &&
                    receipt.planFingerprint==attempt.planFingerprint)
            }
            projectHousehold16PreparedBalance(rows.sortedBy { it.revision })
        }
    }

    private fun smartCompraLedger() = smartCompraHistory().historical

    private fun smartUndoWriter(command: Sql16DevSmartCompraCommand.Undo) =
        RealityHousehold13CompensationSqlWriter(connection, command.principal, command.generation, exactSmartCompra16 = true)

    private fun smartReceiptEffect(ledger: RealityHousehold12PurchaseReceiptRows,
        review: HouseholdStockReceiveReview): Boolean {
        val request = review.request
        val source = ledger.purchases.singleOrNull { it.purchaseRef == request.purchaseReference }
        return source != null && source.confirmedBy == request.context.principal && source.revision == request.purchaseRevision &&
            ledger.receipts.receipts.singleOrNull { it.intentKey == request.intentKey }?.let {
                it.receiptId == request.intentKey && it.purchaseRef == request.purchaseReference &&
                it.stockItemRef == request.stockItem && it.unit == request.quantity.unit.name &&
                it.quantityThousandths.toLong() == request.quantity.thousandths &&
                it.revision == Math.addExact(review.ledgerRevision, 1L)
            } == true
    }

    /** Historical N-035 evidence only; does not grant Undo and remains true after a valid reversal. */
    fun smartCompraUndoSourceMatches(): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        val command = owner.command as? Sql16DevSmartCompraCommand.Undo ?: return@synchronized false
        smartReceiptEffect(smartCompraLedger(), command.source)
    } }

    /** Exact root and exact command; live position is not a permission to mutate. */
    fun smartCompraUndoPosition(): RealityHousehold13CompensationCandidate? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        val command = owner.command as? Sql16DevSmartCompraCommand.Undo ?: return@synchronized null
        if (!smartReceiptEffect(smartCompraLedger(), command.source)) return@synchronized null
        smartUndoWriter(command).position(command.intent.targetObjectId)
    } }

    fun smartCompraSourceMatches(purchase: HouseholdManualPurchaseReview): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        val command = owner.command as? Sql16DevSmartCompraCommand.Receive ?: return@synchronized false
        val request = command.review.request
        if (purchase.principal != command.principal || purchase.generation != command.generation ||
            purchase.purchaseRef != request.purchaseReference || purchase.itemRef != request.stockItem) return@synchronized false
        smartCompraLedger().purchases.singleOrNull { it.purchaseRef == purchase.purchaseRef }?.let {
            it.confirmedBy == purchase.principal && it.stockItemRef == purchase.itemRef &&
                it.quantityThousandths.toLong() == purchase.quantity.thousandths && it.unit == purchase.quantity.unit.name &&
                it.revision == request.purchaseRevision && it.provenance == HouseholdManualPurchaseReview.PROVENANCE
        } == true
    } }

    fun canApplyExactSmartCompraDevOnly(): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        if (!owner.writable && !owner.beta) return@synchronized false
        val history = smartCompraHistory()
        val ledger = history.historical
        when (val command = owner.command) {
            is Sql16DevSmartCompraCommand.Purchase ->
                ledger.purchases.none { it.purchaseRef == command.review.purchaseRef }
            is Sql16DevSmartCompraCommand.Receive -> {
                val review = command.review
                val request = review.request
                val position = RealityHousehold12StockReceiveRows(connection, command.principal, command.generation, exactSmartCompra16 = !owner.beta, betaStockReceipt16 = owner.beta)
                    .position(request.purchaseReference) ?: return@synchronized false
                val line = position.purchase
                position.ledgerRevision == review.ledgerRevision && line.revision == request.purchaseRevision &&
                    line.stockItem == request.stockItem && line.purchased.unit == request.quantity.unit &&
                    request.quantity.thousandths in 1L..position.pendingThousandths &&
                    ledger.receipts.receipts.none { it.intentKey == request.intentKey || it.receiptId == request.intentKey } &&
                    history.compensations.none { it.intentKey == request.intentKey || it.compensationId == request.intentKey }
            }
            is Sql16DevSmartCompraCommand.Undo -> {
                val pos = smartCompraUndoPosition() ?: return@synchronized false
                val request = command.source.request
                pos.ledgerRevision == command.ledgerRevision && pos.receiptId == command.intent.targetObjectId &&
                    pos.purchaseRef == request.purchaseReference && pos.stockItemRef == request.stockItem &&
                    pos.quantityThousandths.toLong() == request.quantity.thousandths && pos.unit == request.quantity.unit.name &&
                    command.intent.cancelledAtEpochMillis >= pos.receivedAtMs &&
                    ledger.receipts.receipts.none { it.intentKey == command.undoIntentKey || it.receiptId == command.undoIntentKey } &&
                    history.compensations.none { it.intentKey == command.undoIntentKey || it.compensationId == command.undoIntentKey }
            }
        }
    } }

    fun applyExactSmartCompraDevOnly(scope: RealityTransactionScope, atMs: Long): Boolean = synchronized(lock) {
        checkOpen()
        requireActiveScope(scope, exactSmartCompra = true)
        val owner = checkNotNull(smartCompraSql16Dev)
        check(owner.writable && activeApplyScope === scope && smartCompraEffectInTransaction == null)
        check(atMs >= 0L)
        if (!canApplyExactSmartCompraDevOnly()) return@synchronized false
        val applied = when (val command = owner.command) {
            is Sql16DevSmartCompraCommand.Purchase ->
                RealityHousehold12PurchaseRowsWriter(connection).insert(command.review, atMs)
            is Sql16DevSmartCompraCommand.Receive ->
                RealityHousehold12StockReceiveRows(connection, command.principal, command.generation, exactSmartCompra16 = !owner.beta, betaStockReceipt16 = owner.beta)
                    .receive(command.review, java.time.Instant.ofEpochMilli(atMs).atZone(java.time.ZoneOffset.UTC)
                        .toLocalDate().toEpochDay(), atMs)
            is Sql16DevSmartCompraCommand.Undo -> {
                if (atMs < command.intent.cancelledAtEpochMillis) return@synchronized false
                val request = command.source.request
                smartUndoWriter(command).compensate(RealityHousehold13CompensationRequest(
                    command.generation, command.intent.targetObjectId, request.purchaseReference,
                    command.undoIntentKey, command.undoIntentKey, request.quantity.thousandths.toInt(),
                    request.quantity.unit.name, command.ledgerRevision, command.intent.cancelledAtEpochMillis))
            }
        }
        if (applied) {
            check(smartCompraEffectMatches())
            smartCompraEffectInTransaction = scope.transactionId
        }
        applied
    }

    /** Effect alone is not a receipt: the host also proves canonical COMMITTED/receipt. */
    fun smartCompraEffectMatches(): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(smartCompraSql16Dev)
        val history = smartCompraHistory()
        val ledger = history.historical
        when (val command = owner.command) {
            is Sql16DevSmartCompraCommand.Purchase -> ledger.purchases.singleOrNull { it.purchaseRef == command.review.purchaseRef }
                ?.let { it.confirmedBy == command.principal && it.stockItemRef == command.review.itemRef &&
                    it.unit == command.review.quantity.unit.name && it.quantityThousandths.toLong() == command.review.quantity.thousandths &&
                    it.provenance == HouseholdManualPurchaseReview.PROVENANCE && it.revision == 1L } == true
            is Sql16DevSmartCompraCommand.Receive -> smartReceiptEffect(ledger, command.review)
            is Sql16DevSmartCompraCommand.Undo -> {
                val request = command.source.request
                smartReceiptEffect(ledger, command.source) &&
                    history.compensations.singleOrNull { it.intentKey == command.undoIntentKey }?.let {
                        it.compensationId == command.undoIntentKey && it.receiptId == command.intent.targetObjectId &&
                        it.purchaseRef == request.purchaseReference && it.principal == command.principal &&
                        it.unit == request.quantity.unit.name && it.quantityThousandths.toLong() == request.quantity.thousandths &&
                        it.revision == Math.addExact(command.ledgerRevision, 1L) &&
                        it.recordedAtMs == command.intent.cancelledAtEpochMillis
                    } == true
            }
        }
    } }

    fun household12PurchasePersistenceForTrustedDev(
        principal: String,
        generation: HouseholdReviewGeneration,
    ): RealityHousehold12PurchaseApplyPort {
        check(householdPurchaseWritableDev)
        val fence = checkNotNull(householdActive12DevReadOnly)
        val writer = RealityHousehold12PurchaseRowsWriter(connection)
        return object : RealityHousehold12PurchaseApplyPort {
            override fun find(purchaseRef: String): RealityHousehold12PurchaseRow? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = writer.find(purchaseRef)
                    check(fence())
                    result
                } }

            override fun insert(
                purchase: HouseholdManualPurchaseReview, confirmedAtMs: Long, scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                check(purchase.principal == principal && purchase.generation == generation)
                writer.insert(purchase, confirmedAtMs)
            }
        }
    }

    fun household12StockReceivePersistenceForTrustedDev(
        principal: String,
        generation: HouseholdReviewGeneration,
    ): RealityHousehold12StockReceiveApplyPort {
        check(householdStockReceiveWritableDev)
        val fence = checkNotNull(householdActive12DevReadOnly)
        val writer = RealityHousehold12StockReceiveRows(connection, principal, generation)
        return object : RealityHousehold12StockReceiveApplyPort {
            override fun position(purchaseRef: String): RealityHousehold12StockReceiptPosition? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = writer.position(purchaseRef)
                    check(fence())
                    result
                } }

            override fun receive(
                review: HouseholdStockReceiveReview, receivedDay: Long, recordedAtMs: Long,
                scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                writer.receive(review, receivedDay, recordedAtMs)
            }
        }
    }

    fun snapshotActiveHousehold12RowsForTrustedHost(): RealityHousehold12PurchaseReceiptRows =
        withMaterialAdmission {
            synchronized(lock) {
                checkOpen()
                val current = checkNotNull(householdActive12DevReadOnly) { "Reality12 ACTIVE DEV read required" }
                check(current()) { "Reality12 ACTIVE DEV admission revoked" }
                val snapshot = RealityHousehold12PurchaseRowsPort.readTrustedTwelveConnection(connection)
                check(current()) { "Reality12 ACTIVE DEV generation changed during read" }
                snapshot
            }
        }

    /** Internal SQL13 DEV write binding; N-016 Review, COMMITTED origin and consent belong to G1. */
    fun household13CompensationForTrustedDev(
        principal: String, generation: HouseholdReviewGeneration,
    ): RealityHousehold13CompensationApplyPort {
        check(householdStockCompensationWritableDev)
        val fence = checkNotNull(householdActive13DevReadOnly)
        val rows = RealityHousehold13CompensationSqlWriter(connection, principal, generation)
        return object : RealityHousehold13CompensationApplyPort {
            override fun position(receiptId: String): RealityHousehold13CompensationCandidate? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = rows.position(receiptId)
                    check(fence())
                    result
                } }

            override fun compensate(
                request: RealityHousehold13CompensationRequest, scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                rows.compensate(request)
            }
        }
    }

    /** Transaction-scoped SQL14 reservation writer; no separate commit. */
    fun household14ReservationForTrustedDev(
        principal: String, generation: HouseholdReviewGeneration,
    ): RealityHousehold14ReservationApplyPort {
        check(householdStockReservationWritableDev)
        val fence = checkNotNull(householdActive14DevReadOnly)
        val writer = RealityHousehold14ReservationSqlWriter(connection, principal, generation)
        return object : RealityHousehold14ReservationApplyPort {
            override fun position(stockItemRef: String, unit: String): RealityHousehold14ReservationPosition? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = writer.position(stockItemRef, unit)
                    check(fence())
                    result
                } }

            override fun apply(
                review: ar.com.faro.v5.owner.household.api.HouseholdStockReservationReview,
                recordedAtMs: Long, scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                writer.apply(review, recordedAtMs)
            }
        }
    }

    private fun betaHouseholdNeedsRows():HouseholdNeedsSnapshot =
        RealityHouseholdNeedPersistence.typedSnapshot(readValidatedHousehold10Rows(connection))

    fun readBetaHouseholdNeeds():HouseholdNeedsSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(householdNeedsSql16Dev);admission.checkLive()
        val rows=betaHouseholdNeedsRows()
        admission.checkLive();rows
    } }

    fun canMutateBetaHouseholdNeeds(review:HouseholdNeedReview):Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen();val admission=checkNotNull(householdNeedsSql16Dev);admission.checkLive()
        admission.matches(review) &&
            review.matchesCurrentSnapshot(admission.generation,betaHouseholdNeedsRows(),review.payload.fingerprint)
    } }

    fun reserveBetaHouseholdNeeds(plan:PreparedPlanView):ApplyAttemptIdentity = withMaterialAdmission { synchronized(lock) {
        checkOpen();val admission=checkNotNull(householdNeedsSql16Dev);admission.checkPlan(plan)
        check(admission.writable && planningCreateAttempt==null && activeTransactionId==null &&
            findAttemptByPlan(plan.planFingerprint)==null && canMutateBetaHouseholdNeeds(checkNotNull(admission.review)))
        admission.reserve { resolveAttemptIdentity(plan).also { planningCreateAttempt=it;planningCreateEditedAt=0L } }
    } }

    fun promoteBetaHouseholdNeeds(identity:ApplyAttemptIdentity)=synchronized(lock) {
        checkOpen();val admission=checkNotNull(householdNeedsSql16Dev);admission.checkLive()
        check(admission.writable && admission.reserved==identity)
        promoteSql16PlanningCreate(identity)
    }

    fun mutateBetaHouseholdNeeds(review:HouseholdNeedReview,scope:RealityTransactionScope):Boolean=synchronized(lock) {
        checkOpen();requireActiveScope(scope,exactHouseholdNeeds=true)
        val admission=checkNotNull(householdNeedsSql16Dev);admission.checkLive()
        check(admission.review?.payload==review.payload && householdNeedsEffectInTransaction==null)
        val before=betaHouseholdNeedsRows()
        if(!review.matchesCurrentSnapshot(admission.generation,before,review.payload.fingerprint))return@synchronized false
        val expected=HouseholdNeedsSnapshot(Math.addExact(before.revision,1L),
            (before.needs.filterNot { it.id==review.targetId }+listOfNotNull(review.after)).sortedBy { it.id.value })
        val actual=RealityHouseholdNeedPersistence(connection).mutate(readValidatedHousehold10Rows(connection),
            review.expectedRevision,review.toPersistenceChange())
        check(actual==expected && betaHouseholdNeedsRows()==expected)
        householdNeedsEffectInTransaction=scope.transactionId;householdNeedsPostimage=expected
        admission.checkLive();true
    }

    /** Exact originating plan/journal/receipt are immutable, current needs are not. */
    fun proveBetaHouseholdNeedsReceipt(tx:TransactionId,plan:PreparedPlanView):ExecutionReceipt? =
        withMaterialAdmission { synchronized(lock) {
            checkOpen();val admission=checkNotNull(householdNeedsSql16Dev);admission.checkPlan(plan)
            val review=checkNotNull(admission.review)
            val attempt=findAttempt(tx) ?: return@synchronized null
            val receipt=findReceipt(tx) ?: return@synchronized null
            if(attempt.state!=ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint!=plan.planFingerprint ||
                receipt.planFingerprint!=plan.planFingerprint || findAttemptByPlan(plan.planFingerprint)?.transactionId!=tx)
                return@synchronized null
            val current=betaHouseholdNeedsRows()
            val committedRevision=Math.addExact(review.expectedRevision,1L)
            if(current.revision<committedRevision || (current.revision==committedRevision &&
                current.needs.filter { it.id==review.targetId }!=listOfNotNull(review.after)))return@synchronized null
            admission.checkLive();receipt
        } }

    fun reserveBetaKitchenMenu(plan: PreparedPlanView): ApplyAttemptIdentity = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(householdRecipeSaveWriteDev)
        val beta=checkNotNull(admission.betaMenu)
        admission.checkLive();beta.checkPlan(plan)
        check(beta.writable && beta.reserved==null && findAttemptByPlan(plan.planFingerprint)==null && activeTransactionId==null)
        var result: ApplyAttemptIdentity?=null
        checkNotNull(beta.reserveFence).commitWhileCurrent {
            admission.checkLive();result=resolveAttemptIdentity(plan);beta.remember(checkNotNull(result))
        }
        checkNotNull(result)
    } }

    fun proveBetaKitchenMenuReceipt(tx: TransactionId, fingerprint: PlanFingerprint): ExecutionReceipt? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val admission=checkNotNull(householdRecipeSaveWriteDev);val beta=checkNotNull(admission.betaMenu)
        admission.checkLive()
        val attempt=findAttempt(tx) ?: return@synchronized null
        val receipt=findReceipt(tx) ?: return@synchronized null
        if(attempt.state!=ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint!=fingerprint || receipt.planFingerprint!=fingerprint ||
            !RealityHousehold16RecipeSave(connection).provesExactMenuEffect(beta,tx)) return@synchronized null
        if(HouseholdPreparedFoodReview.decode(beta.payload)!=null) requireCanonicalBetaPreparedFoodHistory(admission.principal)
        admission.checkLive();receipt
    } }

    fun canSaveHousehold16RecipeDev(review: HouseholdRecipeSaveReview): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        admission.matches(review) && RealityHousehold16RecipeSave(connection).canSave(review)
    } }

    fun saveHousehold16RecipeDev(review: HouseholdRecipeSaveReview, scope: RealityTransactionScope): Boolean = synchronized(lock) {
        checkOpen()
        requireActiveScope(scope)
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        check(recipeSavedInTransaction == null)
        (admission.matches(review) && RealityHousehold16RecipeSave(connection).insert(review, scope.transactionId)).also {
            if (it) recipeSavedInTransaction = scope.transactionId
        }
    }

    fun canChangeHousehold16KitchenDev(review: HouseholdKitchenLifecycleReview, today: Long): Boolean =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val admission = checkNotNull(householdRecipeSaveWriteDev)
            admission.checkLive()
            admission.matches(review) && RealityHousehold16RecipeSave(connection).canChange(review, today)
        } }

    fun changeHousehold16KitchenDev(
        review: HouseholdKitchenLifecycleReview, today: Long, scope: RealityTransactionScope,
    ): Boolean = synchronized(lock) {
        checkOpen()
        requireActiveScope(scope)
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        check(recipeSavedInTransaction == null)
        (admission.matches(review) && RealityHousehold16RecipeSave(connection)
            .change(review, today, scope.transactionId)).also {
            if (it) recipeSavedInTransaction = scope.transactionId
        }
    }

    private fun verifiedKitchenUndoOrigin(review: HouseholdKitchenUndoReview): Boolean = synchronized(lock) {
        checkOpen()
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        if(admission.betaMenu!=null)return@synchronized false
        val receipt = review.receipt
        if (review.principal != admission.principal || review.generation != admission.generation ||
            review.epoch != admission.epoch || findReceipt(receipt.transactionId) != receipt) return@synchronized false
        val attempt = findAttempt(receipt.transactionId)
        attempt?.state == ApplyAttemptJournalState.COMMITTED && attempt.planFingerprint == receipt.planFingerprint
    }

    fun canUndoHousehold16KitchenDev(review: HouseholdKitchenUndoReview, today: Long): Boolean =
        withMaterialAdmission { synchronized(lock) {
            val food = RealityHousehold16PreparedFoodApplyPort(connection)
            verifiedKitchenUndoOrigin(review) && (if (review.originalOperation == HouseholdPreparedFoodAction.USE.operation || food.isFoodOrigin(review))
                food.canUndo(review)
            else if (review.originalOperation == HouseholdKitchenPreparationReview.OPERATION)
                RealityHousehold16KitchenPreparationApplyPort(connection).canUndoPreparation(review)
            else RealityHousehold16KitchenUndo(connection).canUndo(review, today))
        } }

    fun undoHousehold16KitchenDev(
        review: HouseholdKitchenUndoReview, today: Long, scope: RealityTransactionScope,
        at: Long = System.currentTimeMillis(),
    ): Boolean = synchronized(lock) {
        requireActiveScope(scope)
        check(recipeSavedInTransaction == null)
        val food = RealityHousehold16PreparedFoodApplyPort(connection)
        (verifiedKitchenUndoOrigin(review) && (if (review.originalOperation == HouseholdPreparedFoodAction.USE.operation || food.isFoodOrigin(review))
            food.undo(review, scope.transactionId)
        else if (review.originalOperation == HouseholdKitchenPreparationReview.OPERATION)
            RealityHousehold16KitchenPreparationApplyPort(connection).undoPreparation(review, scope.transactionId,
                at, checkNotNull(householdRecipeSaveWriteDev)::checkLive)
        else RealityHousehold16KitchenUndo(connection).undo(review, today, scope.transactionId))).also {
            if (it) recipeSavedInTransaction = scope.transactionId
        }
    }

    private fun verifyHousehold16Preparation(review: HouseholdKitchenPreparationReview): Boolean {
        checkOpen()
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        val beta=admission.betaMenu
        if(beta!=null) {
            if(beta.operation!=HouseholdKitchenPreparationReview.OPERATION || beta.payload!=review.payload)return false
            requireCanonicalBetaConsumptionHistory(RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection),admission.principal)
        }
        return review.principal == admission.principal && review.generation == admission.generation &&
            review.epoch == admission.epoch
    }

    fun canPrepareHousehold16KitchenDev(review: HouseholdKitchenPreparationReview): Boolean =
        withMaterialAdmission { synchronized(lock) {
            verifyHousehold16Preparation(review) && RealityHousehold16KitchenPreparationApplyPort(connection).canPrepare(review)
        } }

    fun prepareHousehold16KitchenDev(
        review: HouseholdKitchenPreparationReview, scope: RealityTransactionScope, at: Long,
        afterLineFixture: (Int) -> Unit,
    ): Boolean = synchronized(lock) {
        requireActiveScope(scope)
        check(recipeSavedInTransaction == null)
        (verifyHousehold16Preparation(review) && RealityHousehold16KitchenPreparationApplyPort(connection)
            .prepare(review, scope.transactionId, at, checkNotNull(householdRecipeSaveWriteDev)::checkLive,
                afterLineFixture)).also {
            if (it) recipeSavedInTransaction = scope.transactionId
        }
    }

    private fun verifyHousehold16Food(review: HouseholdPreparedFoodReview): Boolean {
        checkOpen()
        val admission = checkNotNull(householdRecipeSaveWriteDev)
        admission.checkLive()
        admission.betaMenu?.let { beta ->
            if(beta.operation!=review.action.operation || beta.payload!=review.payload)return false
            requireCanonicalBetaPreparedFoodHistory(admission.principal)
        }
        return review.principal == admission.principal && review.generation == admission.generation &&
            review.epoch == admission.epoch
    }

    fun canWriteHousehold16PreparedFoodDev(review: HouseholdPreparedFoodReview): Boolean =
        withMaterialAdmission { synchronized(lock) {
            verifyHousehold16Food(review) && RealityHousehold16PreparedFoodApplyPort(connection).canWrite(review)
        } }

    fun writeHousehold16PreparedFoodDev(review: HouseholdPreparedFoodReview, scope: RealityTransactionScope): Boolean =
        synchronized(lock) {
            requireActiveScope(scope)
            check(recipeSavedInTransaction == null)
            (verifyHousehold16Food(review) && RealityHousehold16PreparedFoodApplyPort(connection)
                .write(review, scope.transactionId)).also {
                if (it) recipeSavedInTransaction = scope.transactionId
            }
        }

    /** SQL15 reservation/release DEV: distinct transactional lease, no consumption or Undo grant. */
    fun household15ReservationForTrustedDev(
        principal: String, generation: HouseholdReviewGeneration,
    ): RealityHousehold14ReservationApplyPort {
        check(householdStockReservation15WritableDev)
        val fence = checkNotNull(householdActive15DevReadOnly)
        val writer = RealityHousehold15ReservationSqlWriter(connection, principal, generation)
        return object : RealityHousehold14ReservationApplyPort {
            override fun position(stockItemRef: String, unit: String): RealityHousehold14ReservationPosition? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = writer.position(stockItemRef, unit)
                    check(fence())
                    result
                } }

            override fun apply(
                review: ar.com.faro.v5.owner.household.api.HouseholdStockReservationReview,
                recordedAtMs: Long, scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                writer.apply(review, recordedAtMs)
            }
        }
    }

    /** Isolated SQL15 DEV writer, not mounted in Android or shipping composition. */
    fun household15ConsumptionForTrustedDev(
        principal: String, generation: HouseholdReviewGeneration,
    ): RealityHousehold15ConsumptionApplyPort {
        check(householdStockConsumptionWritableDev)
        val fence = checkNotNull(householdActive15DevReadOnly)
        val writer = RealityHousehold15ConsumptionSqlWriter(connection, principal, generation)
        return object : RealityHousehold15ConsumptionApplyPort {
            override fun position(request: ar.com.faro.v5.owner.household.api.HouseholdStockConsumptionDevRequest):
                ar.com.faro.v5.owner.household.api.HouseholdStockConsumptionPosition? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val result = writer.position(request)
                    check(fence())
                    result
                } }

            override fun apply(review: ar.com.faro.v5.owner.household.api.HouseholdStockConsumptionReview,
                recordedAtMs: Long, scope: RealityTransactionScope): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                writer.apply(review, recordedAtMs)
            }
        }
    }


    /** Isolated SQL15 Undo FULL writer: separate from N-035 consumption, never shipping. */
    fun household15ConsumptionUndoForTrustedDev(
        principal: String, generation: HouseholdReviewGeneration,
    ): RealityHousehold15ConsumptionUndoApplyPort {
        check(householdStockConsumptionUndoWritableDev)
        val fence = checkNotNull(householdActive15DevReadOnly)
        val writer = RealityHousehold15ConsumptionUndoSqlWriter(connection, principal, generation)
        return object : RealityHousehold15ConsumptionUndoApplyPort {
            override fun position(
                consumptionRef: String,
            ): ar.com.faro.v5.owner.household.api.HouseholdStockConsumptionUndoCurrentPosition? =
                withMaterialAdmission { synchronized(lock) {
                    checkOpen()
                    check(fence())
                    val current = writer.position(consumptionRef)
                    check(fence())
                    current
                } }

            override fun apply(
                review: ar.com.faro.v5.owner.household.api.HouseholdStockConsumptionUndoDevDecision.ReviewOnly,
                recordedAtMs: Long, scope: RealityTransactionScope,
            ): Boolean = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope && fence())
                writer.apply(review, recordedAtMs)
            }
        }
    }

    /**
     * One-shot SQL16 WAL-aware DEV-only Kitchen snapshot on the SAME read-only
     * connection, under an external full-pointer/lease fence. This function
     * does not certify selected ACTIVE16 or expose any mutation capability.
     */
    fun snapshotActiveHousehold16KitchenForTrustedHost(): Household16KitchenBackupRows =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val fence = checkNotNull(householdActive16DevReadOnly) {
                "SQL16 ACTIVE-compatible reader profile not admitted"
            }
            check(fence()) { "SQL16 ACTIVE-compatible reader owner revoked" }
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                val snapshot = RealityHousehold16KitchenRowsPort
                    .captureConnectionForActiveReadOnly(connection)
                check(fence()) { "SQL16 ACTIVE-compatible reader lost its full-pointer lease" }
                snapshot
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
        } }

    /** SmartCompra needs, purchase and stock history from ONE canonical WAL read.
     * No Kitchen rows, direct SQL handle or mutation admission leaves this store. */
    fun snapshotActiveSmartCompra16ForTrustedHost(): RealitySmartCompraReadSnapshot =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(activeApplyScope == null && householdRecipeSaveWriteDev == null &&
                w06AtomicDev == null && objectiveCreateSql16Dev == null && matterCreateSql16Dev == null && reminderSql16Dev == null &&
                financeBudgetSql16Dev == null && financeAccountSql16Dev == null &&
                financeExpenseSql16Dev == null && financeTransferSql16Dev == null &&
                financeIncomeSql16Dev == null && smartCompraSql16Dev == null &&
                householdNeedsSql16Dev == null && financeCommitmentSql16Dev == null &&
                financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null && !householdNeedsWritableDev &&
                !household12WritableDev && !householdStockCompensationWritableDev &&
                !householdStockReservationWritableDev && !householdStockReservation15WritableDev &&
                !householdStockConsumptionWritableDev && !householdStockConsumptionUndoWritableDev)
            val fence = checkNotNull(householdActive16DevReadOnly)
            check(fence())
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                val needs = betaHouseholdNeedsRows()
                val history = RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection)
                // Copy and freeze every nested list before leaving the read lease.
                fun <T> frozen(rows:List<T>):List<T> = java.util.Collections.unmodifiableList(ArrayList(rows))
                val r14 = history.historical
                val r13 = r14.historical
                val r12 = r13.historical
                val immutable = history.copy(consumptions=frozen(history.consumptions),
                    historical=r14.copy(reservations=frozen(r14.reservations),
                        historical=r13.copy(compensations=frozen(r13.compensations),
                            historical=r12.copy(purchases=frozen(r12.purchases),
                                receipts=r12.receipts.copy(receipts=frozen(r12.receipts.receipts))))))
                RealitySmartCompraReadSnapshot(needs.copy(needs=frozen(needs.needs)), immutable,
                    System.currentTimeMillis()).also { check(fence()) }
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
        } }

    /** Menu and inventory from one pinned WAL-aware transaction, never a writer. */
    fun snapshotActiveHousehold16PlanningForTrustedHost(): RealityHousehold16PlanningSnapshot =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(householdRecipeSaveWriteDev == null && activeApplyScope == null)
            val fence = checkNotNull(householdActive16DevReadOnly)
            check(fence())
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                RealityHousehold16PlanningSnapshot(
                    RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection),
                    RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection),
                ).also { check(fence()) }
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
        } }

    /** One-shot SQL15 ACTIVE snapshot; read alone never grants Apply. */
    fun snapshotActiveHousehold15RowsForTrustedHost(): RealityHousehold15ConsumptionRows =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val fence = checkNotNull(householdActive15DevReadOnly) {
                "SQL15 ACTIVE DEV selection missing"
            }
            check(fence()) { "SQL15 ACTIVE DEV owner revoked" }
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                val snapshot = RealityHousehold15ConsumptionRowsPort.captureConnection(connection)
                check(fence()) { "SQL15 ACTIVE DEV selection changed during snapshot" }
                snapshot
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
        } }

    /** A consistent WAL snapshot bound to the selected SQL14 DEV generation. */
    fun snapshotActiveHousehold14RowsForTrustedHost(): RealityHousehold14ReservationRows =
        withMaterialAdmission {
            synchronized(lock) {
                checkOpen()
                val current = checkNotNull(householdActive14DevReadOnly) { "Reality14 ACTIVE DEV read required" }
                check(current()) { "Reality14 ACTIVE DEV admission revoked" }
                connection.execSQL("BEGIN DEFERRED TRANSACTION")
                try {
                    val rows = RealityHousehold14ReservationRowsPort.captureConnection(connection)
                    check(current()) { "Reality14 ACTIVE DEV owner changed during read" }
                    rows
                } finally {
                    connection.execSQL("ROLLBACK TRANSACTION")
                }
            }
        }

    /** Only an isolated SQL13 selected DEV read host may call this under its live gate. */
    fun snapshotActiveHousehold13RowsForTrustedHost(): RealityHousehold13CompensationRows =
        withMaterialAdmission {
            synchronized(lock) {
                checkOpen()
                val fence = checkNotNull(householdActive13DevReadOnly) {
                    "Reality13 ACTIVE DEV owner read required"
                }
                check(fence()) { "Reality13 ACTIVE DEV admission revoked" }
                val snapshot = RealityHousehold13CompensationRowsPort.captureConnection(connection)
                check(fence()) { "Reality13 ACTIVE DEV owner changed during read" }
                snapshot
            }
        }

    /** The caller is the isolated generation host and provides its live Household admission. */
    fun household10ActiveDevReadForTrustedHost(ownerAdmission: () -> Boolean): RealityHousehold10Rows =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val generationIsCurrent = checkNotNull(householdActive10Dev) { "Household10 ACTIVE DEV required" }
            check(ownerAdmission() && generationIsCurrent()) { "Household10 read admission denied" }
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            try {
                val snapshot = readValidatedHousehold10Rows(connection)
                check(ownerAdmission() && generationIsCurrent()) { "Household10 read admission changed" }
                snapshot
            } finally {
                connection.execSQL("ROLLBACK TRANSACTION")
            }
        } }

    /** Only the requested open need, from the existing SQL16 read-only custody. */
    fun snapshotPinnedSql16SelectedNeedDevOnly(
        selectedId: ar.com.faro.v5.owner.household.api.HouseholdNeedId,
        currentHouseholdRead: () -> Boolean,
    ): RealityHousehold10Rows? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val fence = checkNotNull(householdActive16DevReadOnly) { "Pinned SQL16 read profile required" }
        check(w06AtomicDev == null && householdRecipeSaveWriteDev == null && activeTransactionId == null &&
            activeApplyScope == null && readSchemaVersion() == 16)
        if (!currentHouseholdRead() || !fence()) return@synchronized null
        connection.execSQL("BEGIN DEFERRED TRANSACTION")
        val result = try {
            val snapshot = readValidatedHousehold10Rows(connection)
            val row = snapshot.needs.singleOrNull { it.id == selectedId.value && it.status == "OPEN" }
            row?.let { RealityHousehold10Rows(snapshot.revision, listOf(it)) }
        } finally {
            connection.execSQL("ROLLBACK TRANSACTION")
        }
        result?.takeIf { fence() && currentHouseholdRead() }
    } }

    /** Capability of the explicitly admitted Household10 DEV Apply graph. */
    fun householdNeedsPersistenceForTrustedDev(): HouseholdNeedPersistencePort {
        check(householdNeedsWritableDev) { "Household persistence requires its writable DEV mode" }
        val fence = checkNotNull(householdActive10Dev)
        val persistence = RealityHouseholdNeedPersistence(connection)
        return object : HouseholdNeedPersistencePort {
            override fun read(): HouseholdNeedsSnapshot = withMaterialAdmission { synchronized(lock) {
                checkOpen()
                check(fence()) { "Household generation changed" }
                val rows = if (activeApplyScope == null) {
                    household10ActiveDevReadForTrustedHost(fence)
                } else {
                    readValidatedHousehold10Rows(connection)
                }
                check(fence()) { "Household generation changed" }
                RealityHouseholdNeedPersistence.typedSnapshot(rows)
            } }

            override fun mutate(
                expectedRevision: Long,
                change: HouseholdNeedChange,
                scope: RealityTransactionScope,
            ): HouseholdNeedsSnapshot = synchronized(lock) {
                checkOpen()
                requireActiveScope(scope)
                check(activeApplyScope === scope) { "Household mutation requires the exact active SQL scope" }
                check(fence()) { "Household generation changed" }
                persistence.mutate(readValidatedHousehold10Rows(connection), expectedRevision, change)
            }
        }
    }

    /**
     * M1C1B1B: explicitly quarantined STAGED9-only cross-module bridge.
     * No public SQLite handle or policy/grant issuance. Closing this store,
     * using a foreign transaction scope or opening legacy 7/8 fails closed.
     * NEVER mount this factory in product Android composition.
     */
    fun finance9TrustedStageGrantPortForDevOnly(): RealityFinance9TrustedStageGrantPort =
        synchronized(lock) {
            checkOpen()
            check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
                "Finance9 trusted grant port requires explicit STAGED9-only Reality"
            }
            RealityFinance9TrustedStageGrantPort { scope, grant, identity, receipt, at ->
                finance9ConsumeGrantAgainstReceiptInsideApplyTransaction(
                    scope,
                    Finance9AclScope(
                        grant.principalHash, grant.generationId, grant.pointerSequence,
                        grant.operationId, grant.objectScope,
                    ),
                    grant.grantId, grant.expectedPolicyEpoch, identity, receipt, at,
                )
            }
        }

    /**
     * The isolated ACTIVE9 session owns the pinned identity and the live
     * foreground check. The check must never call Workspace or Reality.
     */
    fun finance9ActiveDevGrantIssuer(
        principalHash: String,
        generationId: String,
        pointerSequence: Long,
        ownerAdmission: () -> Boolean,
        nowMs: () -> Long = System::currentTimeMillis,
    ): RealityFinance9ActiveDevGrantIssuer = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) {
            "Finance grant issuer requires ACTIVE9 DEV Reality"
        }
        RealityFinance9ActiveDevGrantIssuer { operation, objectScope, fingerprint, intent, opening ->
            val validOpening = when (operation) {
                FinanceOperations.ACCOUNT_CREATE -> opening != null && opening >= 0L
                FinanceOperations.ENTRY_RECORD -> opening == null
                in FinanceOperations.ACTIVE_W01_ADDITIONAL_REVIEW -> opening == null
                else -> false
            }
            if (!validOpening) return@RealityFinance9ActiveDevGrantIssuer null

            runCatching {
                withMaterialAdmission {
                    synchronized(lock) transaction@{
                        if (closed || activeTransactionId != null || !ownerAdmission())
                            return@transaction null
                        val key = Finance9AclScope(
                            principalHash, generationId, pointerSequence, operation.value, objectScope,
                        )
                        val issued = nowMs()
                        val expires = Math.addExact(issued, 30_000L)
                        val grantId = UUID.randomUUID().toString()
                        val epoch = RealityFinance9Acl(
                            connection,
                            stagedAdmission = {
                                !closed && activeTransactionId == null && ownerAdmission()
                            },
                        ).issueActiveDevPolicyAndGrant(
                            key, grantId, fingerprint.value, intent.value, issued, expires,
                        )
                        RealityFinance9ActiveDevGrant finalize@{ scope, identity, receipt ->
                            if (identity.planFingerprint != fingerprint || !ownerAdmission()) return@finalize false
                            val consumedAt = nowMs()
                            val accepted = finance9ConsumeGrantAgainstReceiptInsideApplyTransaction(
                                scope, key, grantId, epoch, identity, receipt, consumedAt,
                                activeOwnerFence = ownerAdmission,
                            )
                            accepted && (opening == null || confirmFinance9Opening(
                                key.objectScope, opening, consumedAt, receipt,
                            )) && ownerAdmission()
                        }
                    }
                }
            }.getOrNull()
        }
    }

    /** Runs inside the Apply SQL transaction after the grant and receipt were verified. */
    private fun confirmFinance9Opening(
        accountId: String,
        openingMinor: Long,
        confirmedAt: Long,
        receipt: ExecutionReceipt,
        provenancePrefix: String = "w01-review-receipt:",
    ): Boolean {
        connection.prepare(
            """
            INSERT INTO finance_opening_confirmation(
                account_id, amount_minor, confirmation_state, confirmed_at_ms, provenance
            )
            SELECT a.account_id, ?, 'CONFIRMED', ?, ?
            FROM finance_account a
            LEFT JOIN finance_account_opening o ON o.account_id = a.account_id
            WHERE a.account_id = ? AND COALESCE(o.amount_minor, 0) = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindLong(1, openingMinor)
            statement.bindLong(2, confirmedAt)
            statement.bindText(3, provenancePrefix + receipt.receiptId.value)
            statement.bindText(4, accountId)
            statement.bindLong(5, openingMinor)
            statement.step()
        }
        return connection.prepare("SELECT changes()").use { it.step() && it.getLong(0) == 1L }
    }

    /**
     * W01-B3B1A: only an observed READ policy row, never a user ACL grant.
     * The fixed operation/scope cannot be replaced with a write Apply grant.
     * This port is not wired into the Android product or Finance UI.
     */
    fun finance9ReadPolicyObservationForDevOnly():
        RealityFinance9ReadPolicyObservationPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Finance read policy observation requires explicit STAGED9"
        }
        RealityFinance9ReadPolicyObservationPort { request ->
            observeFinance9ReadPolicyForDevOnly(request)
        }
    }

    private fun observeFinance9ReadPolicyForDevOnly(
        request: RealityFinance9ReadPolicyObservationRequest,
    ): RealityFinance9ObservedReadPolicy? = synchronized(lock) {
        if (closed || !financeStage9 || !planningStage8 ||
            activeTransactionId != null || readSchemaVersion() != 9
        ) return@synchronized null

        var beganRead = false
        var observation: RealityFinance9ObservedReadPolicy? = null
        try {
            // One stable SQLite WAL snapshot across policy row + global epoch.
            // Never take BEGIN IMMEDIATE or create/consume any Finance grant.
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            beganRead = true
            val scope = Finance9AclScope(
                principalHash = request.principalHash,
                generationId = request.generationId,
                pointerSequence = request.pointerSequence,
                operationId = RealityFinance9ReadPolicyObservationPort.OPERATION_ID,
                objectScope = RealityFinance9ReadPolicyObservationPort.OBJECT_SCOPE,
            )
            val acl = RealityFinance9Acl(
                connection,
                stagedAdmission = {
                    financeStage9 && planningStage8 && activeTransactionId == null &&
                        !closed && readSchemaVersion() == 9
                },
            )
            val observedEpoch = acl.observedCurrentEpochOrNull(
                scope, request.observedAtMs,
            )
            if (observedEpoch != null &&
                observedEpoch == request.expectedPolicyEpoch
            ) {
                val (nextEpoch, revision) = acl.observedCounterForStageTest()
                check(nextEpoch > observedEpoch && revision > 0L) {
                    "Observed Finance read policy epoch exceeds durable ACL state"
                }
                observation = RealityFinance9ObservedReadPolicy(
                    generationId = request.generationId,
                    pointerSequence = request.pointerSequence,
                    policyEpoch = observedEpoch,
                    globalPolicyRevision = revision,
                )
            }
        } catch (_: Exception) {
            observation = null // corrupt/expired/foreign/closed => fail-closed
        } finally {
            if (beganRead) {
                try {
                    connection.execSQL("ROLLBACK TRANSACTION")
                } catch (_: Exception) {
                    observation = null // rollback uncertainty cannot be admitted
                }
            }
        }
        observation
    }

    /**
     * B3B1B0: DEV-STAGED9 only, one SQL WAL snapshot for observed read policy
     * and Finance9 opening provenance. It is NOT Android/human read authority.
     * A later trusted app adapter must verify principal, active pointer and
     * revocation/restore invalidations before ANY product UI read.
     */
    fun finance9ObservedSourceReadForDevOnly():
        RealityFinance9ObservedSourceReadPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Finance9 observed source requires explicit STAGED9"
        }
        RealityFinance9ObservedSourceReadPort { request ->
            observeFinance9SourceInSingleSnapshotForDevOnly(request)
        }
    }

    private fun observeFinance9SourceInSingleSnapshotForDevOnly(
        request: RealityFinance9ReadPolicyObservationRequest,
    ): RealityFinance9ObservedSourceRead? = synchronized(lock) {
        if (closed || !financeStage9 || !planningStage8 ||
            activeTransactionId != null || readSchemaVersion() != 9
        ) return@synchronized null
        var beganRead = false
        var observed: RealityFinance9ObservedSourceRead? = null
        try {
            // ONE read transaction; do not call the other two public ports.
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            beganRead = true
            val scope = Finance9AclScope(
                principalHash = request.principalHash,
                generationId = request.generationId,
                pointerSequence = request.pointerSequence,
                operationId = RealityFinance9ReadPolicyObservationPort.OPERATION_ID,
                objectScope = RealityFinance9ReadPolicyObservationPort.OBJECT_SCOPE,
            )
            val acl = RealityFinance9Acl(
                connection,
                stagedAdmission = {
                    financeStage9 && planningStage8 && activeTransactionId == null &&
                        !closed && readSchemaVersion() == 9
                },
            )
            val epoch = acl.observedCurrentEpochOrNull(
                scope, request.observedAtMs,
            )
            if (epoch != null && epoch == request.expectedPolicyEpoch) {
                val (nextEpoch, revision) = acl.observedCounterForStageTest()
                check(nextEpoch > epoch && revision > 0L) {
                    "Observed Finance9 ACL state must stay monotonic"
                }
                // This helper MUST NOT execute a second BEGIN or COMMIT.
                val source = readFinance9OpeningProvenanceInsideReadTransaction()
                observed = RealityFinance9ObservedSourceRead(
                    observedPolicy = RealityFinance9ObservedReadPolicy(
                        generationId = request.generationId,
                        pointerSequence = request.pointerSequence,
                        policyEpoch = epoch,
                        globalPolicyRevision = revision,
                    ),
                    openingSource = source,
                )
            }
        } catch (_: Exception) {
            observed = null
        } finally {
            if (beganRead) {
                try {
                    connection.execSQL("ROLLBACK TRANSACTION")
                } catch (_: Exception) {
                    observed = null
                }
            }
        }
        observed
    }

    /**
     * W01-B3B0 DEV-STAGED9 ONLY: opening provenance reading in one WAL
     * snapshot. This does NOT check a user's ACL or prove human confirmation.
     * No ordinary Android CompositionRoot mounts this port.
     */
    fun finance9OpeningProvenanceReadForDevOnly():
        RealityFinance9OpeningProvenanceReadPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Finance opening provenance requires explicit STAGED9"
        }
        RealityFinance9OpeningProvenanceReadPort {
            readFinance9OpeningProvenanceForDevOnly()
        }
    }

    /** The ACTIVE9 session owns the live technical admission to this SQL read. */
    fun finance9ActiveDevOpeningProvenanceRead(
        ownerAdmission: () -> Boolean,
    ): RealityFinance9OpeningProvenanceReadPort = synchronized(lock) {
        checkOpen()
        check(financeActive9 && readSchemaVersion() == 9) {
            "Finance opening provenance requires ACTIVE9 DEV Reality"
        }
        RealityFinance9OpeningProvenanceReadPort {
            runCatching {
                withMaterialAdmission { readFinance9OpeningProvenanceForDevOnly(ownerAdmission) }
            }.getOrNull()
        }
    }

    private data class Finance9OpeningRow(
        val physicalOpeningMinor: Long?,
        val confirmationState: String?,
        val confirmationMinor: Long?,
        val confirmationAtMs: Long?,
        val confirmationProvenance: String?,
    )

    /**
     * BEGIN DEFERRED transaction pins ONE SQLite WAL read snapshot after the
     * first SELECT. The existing mutex alone cannot exclude OS-process writes.
     * Always ROLLBACK the read-only transaction, even when the read fails.
     */
    private fun readFinance9OpeningProvenanceForDevOnly(
        activeOwnerFence: (() -> Boolean)? = null,
    ): RealityFinance9OpeningProvenanceSnapshot? = synchronized(lock) {
        val ownerMode = if (activeOwnerFence == null) financeStage9 else financeActive9
        if (closed || !ownerMode || !planningStage8 ||
            activeTransactionId != null || readSchemaVersion() != 9
        ) return@synchronized null
        if (activeOwnerFence != null && !activeOwnerFence()) return@synchronized null

        var beganRead = false
        var result: RealityFinance9OpeningProvenanceSnapshot? = null
        try {
            connection.execSQL("BEGIN DEFERRED TRANSACTION")
            beganRead = true

            // Reuse the exact prior B3B0 SQL body, now inside this read transaction.
            result = readFinance9OpeningProvenanceInsideReadTransaction()
        } catch (_: Exception) {
            result = null // closed, malformed SQL, inconsistent source, overflow
        } finally {
            if (beganRead) {
                try {
                    connection.execSQL("ROLLBACK TRANSACTION")
                } catch (_: Exception) {
                    result = null // cannot trust a connection with failed rollback
                }
            }
        }
        result?.takeIf { activeOwnerFence?.invoke() ?: true }
    }

    /**
     * Pure B3B0 SQL body: caller MUST own the same RealityStore read transaction.
     * Kept byte-equivalent in query and provenance rules to the B3B0 B7 reader.
     */
    private fun readFinance9OpeningProvenanceInsideReadTransaction():
        RealityFinance9OpeningProvenanceSnapshot {
        // The first SELECT pins a snapshot, shared by Finance and opening.
        val finance = readFinance()
        check(finance.accounts.size <= 100) {
            "Bound Finance9 stage read to 100 accounts"
        }

        val openings = linkedMapOf<String, Finance9OpeningRow>()
        connection.prepare(
            """
            SELECT a.account_id, o.amount_minor, c.confirmation_state,
                   c.amount_minor, c.confirmed_at_ms, c.provenance
            FROM finance_account a
            LEFT JOIN finance_account_opening o ON o.account_id=a.account_id
            LEFT JOIN finance_opening_confirmation c ON c.account_id=a.account_id
            ORDER BY a.account_id
            """.trimIndent()
        ).use { st ->
            while (st.step()) {
                val accountId = st.getText(0)
                check(!openings.containsKey(accountId)) {
                    "Finance9 duplicate opening provenance identity"
                }
                openings[accountId] = Finance9OpeningRow(
                    physicalOpeningMinor = if (st.isNull(1)) null else st.getLong(1),
                    confirmationState = if (st.isNull(2)) null else st.getText(2),
                    confirmationMinor = if (st.isNull(3)) null else st.getLong(3),
                    confirmationAtMs = if (st.isNull(4)) null else st.getLong(4),
                    confirmationProvenance = if (st.isNull(5)) null else st.getText(5),
                )
            }
        }
        check(openings.size == finance.accounts.size) {
            "Finance9 account/provenance read identities must match"
        }
        val rows = finance.accounts.map { account ->
            val source = checkNotNull(openings[account.accountId.value])
            val state = when (source.confirmationState) {
                null -> {
                    check(source.confirmationMinor == null &&
                        source.confirmationAtMs == null &&
                        source.confirmationProvenance == null)
                    RealityFinance9OpeningProvenanceState.MISSING_CONFIRMATION
                }
                "LEGACY_UNVERIFIED" -> {
                    check(source.confirmationMinor == null &&
                        source.confirmationAtMs == null &&
                        !source.confirmationProvenance.isNullOrBlank())
                    RealityFinance9OpeningProvenanceState.LEGACY_UNVERIFIED
                }
                "CONFIRMED" -> {
                    val explicit = checkNotNull(source.confirmationMinor)
                    check(explicit >= 0L && source.confirmationAtMs != null &&
                        source.confirmationAtMs >= 0L &&
                        !source.confirmationProvenance.isNullOrBlank()) {
                        "Finance9 confirmed opening has invalid provenance"
                    }
                    // A physically absent opening is zero for arithmetic
                    // ONLY when an independent explicit CONFIRMED row says 0.
                    val physical = source.physicalOpeningMinor ?: 0L
                    check(explicit == physical &&
                        (physical == 0L || source.physicalOpeningMinor != null)) {
                        "Finance9 opening confirmation contradicts physical ledger"
                    }
                    RealityFinance9OpeningProvenanceState.CONFIRMED_IN_SQL
                }
                else -> error("Finance9 unexpected opening confirmation state")
            }
            val confirmed = if (
                state == RealityFinance9OpeningProvenanceState.CONFIRMED_IN_SQL
            ) source.confirmationMinor else null
            RealityFinance9OpeningProvenanceAccount(
                accountId = account.accountId.value,
                displayName = account.displayName.value,
                currencyCode = account.currency.value,
                state = state,
                confirmedOpeningMinor = confirmed,
                ledgerBalanceMinor = if (confirmed == null) null
                    else finance.ledgerMinor(account.accountId),
            )
        }
        return RealityFinance9OpeningProvenanceSnapshot(
            sourceRevision = finance.revision,
            accounts = rows,
        )
    }

    /**
     * M1C1B1C: DEV-only owner of SQL policy+grant issuance after EXTERNAL
     * trusted Android host admission. This does not validate a biometric
     * signature: the host must do that before requesting issuance.
     * The port is never installed in the productive composition.
     */
    fun finance9TrustedStageGrantIssuerForDevOnly():
        RealityFinance9TrustedStageGrantIssuerPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Finance9 grant issuer requires explicit STAGED9 Reality"
        }
        RealityFinance9TrustedStageGrantIssuerPort { request ->
            withMaterialAdmission {
                synchronized(lock) {
                    checkOpen()
                    if (!financeStage9 || !planningStage8 || readSchemaVersion() != 9) {
                        null
                    } else runCatching {
                        val key = Finance9AclScope(
                            request.principalHash, request.generationId,
                            request.pointerSequence, request.operationId,
                            request.objectScope,
                        )
                        val acl = RealityFinance9Acl(
                            connection,
                            stagedAdmission = {
                                financeStage9 && planningStage8 && readSchemaVersion() == 9
                            },
                        )
                        val epoch = acl.issueAfterTrustedStageAdmission(
                            key, request.issuedAtMs, request.expiresAtMs,
                        )
                        if (!acl.issueGrantAfterTrustedStageAdmission(
                            key, epoch, request.grantId, request.fingerprintHex,
                            request.intentKey, request.issuedAtMs, request.expiresAtMs,
                        )) null else Finance9TrustedStageGrant(
                            request.principalHash, request.generationId,
                            request.pointerSequence, request.operationId,
                            request.objectScope, request.grantId, epoch,
                        )
                    }.getOrNull()
                }
            }
        }
    }

    /**
     * W01-B3B1B1B1A: isolated Finance9 READ policy issuer, STAGED9 DEV ONLY.
     * A caller can forge the request/clock/principal: this port NEVER provides
     * AndroidKeyStore, human authorization, a shipping read grant or UI access.
     *
     * Emits only finance_acl_policy with fixed finance.snapshot.read/finance:all
     * via the existing monotonic SQLite ACL owner. No finance_apply_grant,
     * receipt or material Finance effect is issued here.
     */
    fun finance9TrustedReadPolicyIssuerForDevOnly():
        RealityFinance9TrustedReadPolicyIssuerPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Read policy issuer requires explicit STAGED9 Reality"
        }
        RealityFinance9TrustedReadPolicyIssuerPort { request ->
            runCatching {
                withMaterialAdmission {
                    synchronized(lock) {
                        if (closed || !financeStage9 || !planningStage8 ||
                            activeTransactionId != null || readSchemaVersion() != 9
                        ) null else {
                            val scope = Finance9AclScope(
                                principalHash = request.principalHash,
                                generationId = request.generationId,
                                pointerSequence = request.pointerSequence,
                                operationId = RealityFinance9ReadPolicyObservationPort.OPERATION_ID,
                                objectScope = RealityFinance9ReadPolicyObservationPort.OBJECT_SCOPE,
                            )
                            val epoch = RealityFinance9Acl(
                                connection,
                                stagedAdmission = {
                                    financeStage9 && planningStage8 && !closed &&
                                        activeTransactionId == null &&
                                        readSchemaVersion() == 9
                                },
                            ).issueAfterTrustedStageAdmission(
                                scope, request.issuedAtMs, request.expiresAtMs,
                            )
                            Finance9ReadPolicyIssueRecord(
                                request.principalHash, request.generationId,
                                request.pointerSequence, epoch, request.expiresAtMs,
                            )
                        }
                    }
                }
            }.getOrNull()
        }
    }


    /**
     * W01-B3B1B1B1B1A: isolated STAGED9 DEV-only READ revocation owner.
     * Reuses the existing SQLite BEGIN IMMEDIATE/COMMIT/ROLLBACK ACL and
     * fixed READ scope; no synthetic human authorization, Apply grant,
     * ContentObserver event, Finance mutation or UI read permission.
     * A repeated revoke returns the SAME observed revoked epoch, not a
     * new transition signal.
     */
    fun finance9TrustedReadPolicyRevokerForDevOnly():
        RealityFinance9TrustedReadPolicyRevocationPort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Read policy revoker requires explicit STAGED9 Reality"
        }
        RealityFinance9TrustedReadPolicyRevocationPort { request ->
            runCatching {
                withMaterialAdmission {
                    synchronized(lock) {
                        if (closed || !financeStage9 || !planningStage8 ||
                            activeTransactionId != null || readSchemaVersion() != 9
                        ) null else {
                            val scope = Finance9AclScope(
                                principalHash = request.principalHash,
                                generationId = request.generationId,
                                pointerSequence = request.pointerSequence,
                                operationId = RealityFinance9ReadPolicyObservationPort.OPERATION_ID,
                                objectScope = RealityFinance9ReadPolicyObservationPort.OBJECT_SCOPE,
                            )
                            RealityFinance9Acl(
                                connection,
                                stagedAdmission = {
                                    financeStage9 && planningStage8 && !closed &&
                                        activeTransactionId == null && readSchemaVersion() == 9
                                },
                            ).revoke(scope)?.let { epoch ->
                                Finance9ObservedRevokedReadPolicyRecord(
                                    principalHash = request.principalHash,
                                    generationId = request.generationId,
                                    pointerSequence = request.pointerSequence,
                                    observedRevokedPolicyEpoch = epoch,
                                )
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }

    /**
     * W01 B3B1B1B1B1B1C: only cooperative READ-policy changes from this
     * STAGED9 DEV Reality owner. Each result is produced after SQLite COMMIT.
     * A caller may send a *hint* after return; SQL and Android are not coupled.
     * No human auth, product rendering lease or Apply right is conferred.
     */
    fun finance9CommittedReadPolicyChangesForDevOnly():
        RealityFinance9CommittedReadPolicyChangePort = synchronized(lock) {
        checkOpen()
        check(financeStage9 && planningStage8 && readSchemaVersion() == 9) {
            "Read policy transition reporter requires explicit STAGED9 Reality"
        }
        val issuer = finance9TrustedReadPolicyIssuerForDevOnly()
        object : RealityFinance9CommittedReadPolicyChangePort {
            override fun issueAfterExternallyVerifiedReadAdmission(
                request: Finance9TrustedReadPolicyIssueRequest,
            ): Finance9CommittedReadPolicyChange? =
                issuer.issueAfterExternallyVerifiedReadAdmission(request)?.let { issued ->
                    Finance9CommittedReadPolicyChange(
                        observedPolicyEpoch = issued.policyEpoch,
                        changed = true,
                    )
                }

            override fun revokeAfterExternallyVerifiedReadAdmission(
                request: Finance9TrustedReadPolicyRevocationRequest,
            ): Finance9CommittedReadPolicyChange? = runCatching {
                withMaterialAdmission {
                    synchronized(lock) {
                        if (closed || !financeStage9 || !planningStage8 ||
                            activeTransactionId != null || readSchemaVersion() != 9
                        ) null else {
                            val scope = Finance9AclScope(
                                principalHash = request.principalHash,
                                generationId = request.generationId,
                                pointerSequence = request.pointerSequence,
                                operationId = RealityFinance9ReadPolicyObservationPort.OPERATION_ID,
                                objectScope = RealityFinance9ReadPolicyObservationPort.OBJECT_SCOPE,
                            )
                            RealityFinance9Acl(
                                connection,
                                stagedAdmission = {
                                    financeStage9 && planningStage8 && !closed &&
                                        activeTransactionId == null && readSchemaVersion() == 9
                                },
                            ).revokeWithCommittedTransition(scope)
                        }
                    }
                }
            }.getOrNull()
        }
    }

    /**
     * M1C0: STAGED9-only Finance policy check INSIDE this very Reality SQLite
     * BEGIN IMMEDIATE transaction. The caller must already hold this store's
     * actual Apply scope; this port neither creates a grant nor executes Apply.
     * A second OS process can only revoke once this transaction commits.
     * Never expose to the ordinary schema7/Planning8 or shipping composition.
     */
    internal fun finance9AclCurrentInsideApplyTransaction(
        transactionScope: RealityTransactionScope,
        key: Finance9AclScope,
        expectedPolicyEpoch: Long,
        observedAtEpochMillis: Long,
    ): Boolean = finance9AclCurrentInsideApplyTransaction(
        transactionScope, key, expectedPolicyEpoch, observedAtEpochMillis, null,
    )

    private fun finance9AclCurrentInsideApplyTransaction(
        transactionScope: RealityTransactionScope,
        key: Finance9AclScope,
        expectedPolicyEpoch: Long,
        observedAtEpochMillis: Long,
        activeOwnerFence: (() -> Boolean)?,
    ): Boolean = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope)
        check(activeApplyScope === transactionScope &&
            activeTransactionId == transactionScope.transactionId
        ) { "Finance9 policy check requires the exact active Reality SQL transaction" }
        checkFinance9GrantMode(activeOwnerFence)
        if (expectedPolicyEpoch <= 0L || observedAtEpochMillis < 0L)
            return@synchronized false
        RealityFinance9Acl(
            connection,
            stagedAdmission = {
                activeApplyScope === transactionScope && (activeOwnerFence?.invoke() ?: true)
            },
        ).observedCurrentEpochOrNull(key, observedAtEpochMillis) ==
            expectedPolicyEpoch
    }

    /**
     * M1C1B0 STAGED9 ONLY: bind a previously issued Finance grant to a REAL
     * receipt already inserted by RealityStore.commit, then consume the grant
     * in the SAME SQLite BEGIN IMMEDIATE transaction as Finance effects.
     *
     * This method cannot begin/commit a transaction and never authenticates a
     * human or supplies a product Apply grant. Caller MUST Rollback the active
     * Reality transaction if false. Product post-receipt hook is M1C1B1 STOP.
     */
    internal fun finance9ConsumeGrantAgainstReceiptInsideApplyTransaction(
        transactionScope: RealityTransactionScope,
        key: Finance9AclScope,
        grantId: String,
        expectedPolicyEpoch: Long,
        identity: ApplyAttemptIdentity,
        receipt: ExecutionReceipt,
        consumedAtEpochMillis: Long,
    ): Boolean = finance9ConsumeGrantAgainstReceiptInsideApplyTransaction(
        transactionScope, key, grantId, expectedPolicyEpoch, identity, receipt,
        consumedAtEpochMillis, null,
    )

    private fun finance9ConsumeGrantAgainstReceiptInsideApplyTransaction(
        transactionScope: RealityTransactionScope,
        key: Finance9AclScope,
        grantId: String,
        expectedPolicyEpoch: Long,
        identity: ApplyAttemptIdentity,
        receipt: ExecutionReceipt,
        consumedAtEpochMillis: Long,
        activeOwnerFence: (() -> Boolean)?,
    ): Boolean = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope)
        check(activeApplyScope === transactionScope &&
            transactionScope.transactionId == identity.transactionId &&
            activeTransactionId == identity.transactionId
        ) { "Finance9 grant requires exact active Reality transaction" }
        checkFinance9GrantMode(activeOwnerFence)
        if (consumedAtEpochMillis < 0L || expectedPolicyEpoch <= 0L ||
            grantId.length !in 1..128 || grantId != grantId.trim() ||
            grantId.any { it.code < 32 || it.code == 127 } ||
            !Regex("[0-9a-f]{64}").matches(identity.planFingerprint.value) ||
            receipt.transactionId != identity.transactionId ||
            receipt.planFingerprint != identity.planFingerprint ||
            findReceipt(identity.transactionId) != receipt
        ) return@synchronized false

        val attempt = findAttempt(identity.transactionId)
        if (attempt == null ||
            attempt.state != ApplyAttemptJournalState.COMMITTED ||
            attempt.planFingerprint != identity.planFingerprint ||
            !finance9AclCurrentInsideApplyTransaction(
                transactionScope, key, expectedPolicyEpoch, consumedAtEpochMillis, activeOwnerFence,
            )
        ) return@synchronized false

        connection.prepare(
            """
            UPDATE finance_apply_grant
            SET used_at_ms=?,receipt_id=?
            WHERE grant_id=? AND principal_hash=? AND generation_id=?
              AND pointer_sequence=? AND operation_id=? AND object_scope=?
              AND policy_epoch=? AND fingerprint=?
              AND used_at_ms IS NULL AND receipt_id IS NULL
              AND issued_at_ms<=? AND expires_at_ms>?
            """.trimIndent()
        ).use { st ->
            st.bindLong(1, consumedAtEpochMillis)
            st.bindText(2, receipt.receiptId.value)
            st.bindText(3, grantId)
            st.bindText(4, key.principalHash)
            st.bindText(5, key.generationId)
            st.bindLong(6, key.pointerSequence)
            st.bindText(7, key.operationId)
            st.bindText(8, key.objectScope)
            st.bindLong(9, expectedPolicyEpoch)
            st.bindText(10, identity.planFingerprint.value)
            st.bindLong(11, consumedAtEpochMillis)
            st.bindLong(12, consumedAtEpochMillis)
            st.step()
        }
        val changed = connection.prepare("SELECT changes()").use { st ->
            check(st.step())
            st.getLong(0)
        }
        if (changed != 1L) return@synchronized false
        connection.prepare(
            "SELECT used_at_ms,receipt_id FROM finance_apply_grant WHERE grant_id=?"
        ).use { st ->
            st.bindText(1, grantId)
            check(st.step() && st.getLong(0) == consumedAtEpochMillis &&
                st.getText(1) == receipt.receiptId.value && !st.step()
            ) { "Finance9 grant/receipt link not durable inside Reality transaction" }
        }
        true
    }

    private fun checkFinance9GrantMode(activeOwnerFence: (() -> Boolean)?) {
        val admittedMode = if (activeOwnerFence == null) financeStage9 else financeActive9
        check(admittedMode && planningStage8 && readSchemaVersion() == 9) {
            "Finance9 grant requires the corresponding admitted Reality mode"
        }
    }

    private fun w07CreditScope(owner: RealityW06Sql16AtomicAdmission, account: FinanceAccountId): Finance9AclScope =
        Finance9AclScope(
            CanonicalHashBuilder.domain("faro.w07.credit.principal.v1").string("principal", owner.principal).sha256Hex(),
            owner.generation.id, owner.generation.sequence, FinanceOperations.ENTRY_RECORD.value, account.value,
        )

    internal fun <T> withW07CreditPolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode,
        allowed: (RealityW06Sql16FinancePolicyOwner.Change) -> Boolean, clock: () -> Long,
        block: (RealityW06Sql16FinancePolicyOwner) -> T,
    ): T = withMaterialAdmission { synchronized(lock) {
        val owner = requireIdleW06PolicyOwner()
        check(!owner.financedMode && owner.historicalSeal && (!owner.beta || owner.betaCreditMode))
        block(RealityW06Sql16FinancePolicyOwner(connection, w07CreditScope(owner, account), currency,
            owner::checkLive, allowed, clock, owner.quarantine))
    } }

    internal fun canReviewBetaW07Credit(credit: RealityW07AfterSaleCredit): Boolean = withMaterialAdmission { synchronized(lock) {
        val owner = requireIdleW06PolicyOwner()
        val ledger = readFinance()
        owner.betaCreditMode && !owner.writable && owner.principal == credit.scope.principal &&
            owner.generation.id == credit.scope.generation && owner.generation.sequence == credit.scope.sequence &&
            ledger.revision == credit.financeRevision && hasConfirmedFinanceOpening(credit.record.accountId) &&
            ledger.accounts.singleOrNull { it.accountId == credit.record.accountId }?.currency == credit.scope.currency &&
            ledger.entries.none { it.entryId == credit.record.entryId }
    } }

    internal fun applyW07Credit(
        plan: PreparedPlanView, credit: RealityW07AfterSaleCredit, sourcePlan: PreparedPlanView, sourceKey: String,
        epoch: Long, issued: Long, clock: () -> Long, currentlyAllowed: () -> Boolean,
        before: (ApplyAttemptIdentity) -> Boolean,
    ): ApplyTransactionExecution = withMaterialAdmission {
        fun deny(code: String) = ApplyTransactionExecution.Rejected(ApplyTransactionRejection.AUTHORIZATION_REJECTED, code = code)
        val owner = checkNotNull(w06AtomicDev)
        val expires = Math.addExact(issued, if (owner.beta) 30_000L else 5_000L)
        val record = credit.record
        fun current(): Boolean {
            owner.checkLive()
            return clock() in issued until expires && currentlyAllowed()
        }
        val approved = synchronized(lock) {
            checkOpen()
            if (activeApplyScope != null || w06Reserved != null || w06InFlight != null)
                return@withMaterialAdmission deny("w06_existing_reservation")
            owner.checkLive()
            if (!owner.writable || (owner.beta && !owner.betaCreditMode) || owner.financedMode || !owner.historicalSeal || owner.principal != credit.scope.principal ||
                owner.generation.id != credit.scope.generation || owner.generation.sequence != credit.scope.sequence ||
                credit.fact.evidence.at > issued || !current()) return@withMaterialAdmission deny("w07_credit_scope")
            val (node, _) = RealityW07AfterSaleCredit.parse(plan, credit.key) ?: return@withMaterialAdmission deny("w07_credit_shape")
            if (node != credit.node(node.preparedOperation.contract)) return@withMaterialAdmission deny("w07_credit_envelope")
            val source = RealityW06Sql16Shape.fromCanonicalPlan(sourcePlan, owner) ?: return@withMaterialAdmission deny("w07_credit_source")
            if (source.intent != sourceKey || source.purchase.purchaseRef != credit.fact.origin.purchase.reference ||
                source.expense.accountId != record.accountId || source.expense.amountMinor != credit.fact.origin.paidMinor ||
                source.expense.effectiveAtEpochMillis != credit.fact.origin.paidAt ||
                credit.key != "w07-credit:" + CanonicalHashBuilder.domain("faro.w07-credit.v1")
                    .string("principal", owner.principal).string("generation", owner.generation.id)
                    .string("sequence", owner.generation.sequence.toString()).string("purchase", source.purchase.purchaseRef)
                    .string("receipt", credit.original.receiptId.value).sha256Hex() ||
                !w07CreditSourceCurrent(source, credit.original, credit.scope.currency) ||
                findHistoricalW06Sql16Commit(sourcePlan, sourceKey, credit.original.transactionId) != credit.original)
                return@withMaterialAdmission deny("w07_credit_source")
            if (findAttemptByPlan(plan.planFingerprint) != null)
                return@withMaterialAdmission deny("w06_prior_attempt_requires_reconciliation")
            if (readFinance().entries.any { it.entryId == record.entryId })
                return@withMaterialAdmission deny("w07_credit_already_recorded")
            if (owner.beta && (!hasConfirmedFinanceOpening(record.accountId) ||
                readFinance().revision != credit.financeRevision ||
                readFinance().accounts.singleOrNull { it.accountId == record.accountId }?.currency != credit.scope.currency))
                return@withMaterialAdmission deny("beta_w07_credit_account_stale")
            val fence = owner.betaReservationFence
            val identity = if (fence == null) resolveAttemptIdentity(plan) else {
                var result: ApplyAttemptIdentity? = null
                fence.commitWhileCurrent { check(current()); result = resolveAttemptIdentity(plan) }
                checkNotNull(result)
            }
            val flight = RealityW06Sql16InFlight(identity)
            w06Reserved = flight
            Triple(node, source, flight)
        }
        val (node, source, flight) = approved
        val identity = flight.identity
        try {
            if (!before(identity)) return@withMaterialAdmission deny("w06_review_cas_denied")
            synchronized(lock) {
                checkOpen()
                check(w06Reserved === flight && w06InFlight == null && activeApplyScope == null)
                val attempt = findAttempt(identity.transactionId)
                if (attempt == null || attempt.state != ApplyAttemptJournalState.PREPARED ||
                    attempt.planFingerprint != identity.planFingerprint || findReceipt(identity.transactionId) != null)
                    return@synchronized deny("w06_prior_attempt_requires_reconciliation")
                if (!current()) return@synchronized deny("w07_credit_revoked")
                val claim = RealityW06Sql16FinanceGrant.Claim(w07CreditScope(owner, record.accountId), epoch,
                    "w07-credit:" + CanonicalHashBuilder.domain("faro.w07.credit.grant.v1")
                        .string("key", credit.key).string("plan", plan.planFingerprint.value).string("epoch", epoch.toString()).sha256Hex(),
                    credit.key, identity, issued, expires, creditMode = true)
                fun exact(scope: RealityTransactionScope) {
                    requireActiveScope(scope)
                    check(w06InFlight === flight && scope.transactionId == identity.transactionId)
                    owner.checkLive()
                }
                fun grant(scope: RealityTransactionScope) = RealityW06Sql16FinanceGrant(connection) {
                    exact(scope); check(it == identity)
                }
                fun financeAt(revision: Long): Boolean {
                    val state = readFinance()
                    return state.revision == revision && state.accounts.singleOrNull { it.accountId == record.accountId }?.currency == credit.scope.currency
                }
                var imageBefore: BetaCommitmentImage? = null
                var added: FinanceEntrySnapshot? = null
                fun exactCreditEffects(): Boolean {
                    if (!owner.beta) return true
                    val beforeImage = imageBefore ?: return false
                    val expected = added ?: return false
                    val after = betaCommitmentImage()
                    return after.rows == beforeImage.rows && after.budgets == beforeImage.budgets &&
                        after.transfers == beforeImage.transfers && after.ledger.accounts == beforeImage.ledger.accounts &&
                        after.ledger.revision == Math.addExact(beforeImage.ledger.revision, 1L) &&
                        after.ledger.entries.associateBy { it.entryId } ==
                            (beforeImage.ledger.entries + expected).associateBy { it.entryId } &&
                        after.ledger.ledgerMinor(record.accountId) ==
                            Math.addExact(beforeImage.ledger.ledgerMinor(record.accountId), record.amountMinor)
                }
                val binding = ResolvedApplyBinding(node.nodeId, object : OperationBindingPort {
                    override val descriptor = OperationBindingDescriptor(FinanceOperations.ENTRY_RECORD,
                        FinanceOperations.EXECUTOR_ID, ExecutionProfile.REALITY_MUTATION)
                    override fun execute(preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope): OperationBindingExecutionResult {
                        exact(transactionScope)
                        if (preparedOperation != node.preparedOperation || !current() || !financeAt(credit.financeRevision) ||
                            !w07CreditSourceCurrent(source, credit.original, credit.scope.currency) || !grant(transactionScope).reserve(claim))
                            return OperationBindingExecutionResult.Rejected("w07_credit_gate")
                        if (owner.beta) {
                            owner.beforeFinanceFixture()
                            if (!current() || !hasConfirmedFinanceOpening(record.accountId) ||
                                !financeAt(credit.financeRevision)) return OperationBindingExecutionResult.Rejected("beta_w07_credit_revoked")
                            imageBefore = betaCommitmentImage()
                        }
                        added = recordFinanceEntry(record, transactionScope)
                        return OperationBindingExecutionResult.Completed
                    }
                })
                val auth = ApplyTransactionAuthorizationPort { p, a, n, scope ->
                    exact(scope)
                    p === plan && a == identity && n == node && current()
                }
                val final = ApplyTransactionFinalCommitGate { p, a, receipt, nodes, scope ->
                    exact(scope)
                    if (p !== plan || a != identity || nodes != listOf(node) || !current() ||
                        !financeAt(credit.financeRevision + 1) || !exactCreditEffects() || !w07CreditSourceCurrent(source, credit.original, credit.scope.currency) ||
                        !grant(scope).consume(claim, receipt, clock())) false
                    else {
                        flight.finalized = true
                        flight.revalidateBeforeCommit = {
                            exact(scope)
                            current() && exactCreditEffects() && w07CreditSourceCurrent(source, credit.original, credit.scope.currency) &&
                                grant(scope).spentStillCurrent(claim, receipt, clock())
                        }
                        owner.beforeCommitFixture()
                        true
                    }
                }
                w06Reserved = null
                w06InFlight = flight
                try {
                    ApplyTransactionExecutor(this, this, auth, final).execute(plan, identity,
                        ApplyBindingResolution.Resolved(listOf(binding)))
                } finally { w06InFlight = null }
            }
        } finally {
            synchronized(lock) { if (w06Reserved === flight) w06Reserved = null }
        }
    }

    private fun w07CreditSourceCurrent(source: RealityW06Sql16Shape, original: ExecutionReceipt, currency: FinanceCurrencyCode): Boolean {
        val purchase = RealityHousehold12PurchaseRowsWriter(connection).find(source.purchase.purchaseRef) ?: return false
        val expense = readFinance().entries.singleOrNull { it.entryId == source.expense.entryId } ?: return false
        val t = w06ReceiptTime(original) ?: return false
        return findReceipt(original.transactionId) == original &&
            findAttempt(original.transactionId)?.state == ApplyAttemptJournalState.COMMITTED &&
            purchase.stockItemRef == source.purchase.itemRef && purchase.quantityThousandths.toLong() == source.purchase.quantity.thousandths &&
            purchase.unit == source.purchase.quantity.unit.name && purchase.confirmedBy == source.purchase.principal &&
            purchase.revision == 1L && purchase.provenance == HouseholdManualPurchaseReview.PROVENANCE &&
            expense.currency == currency && sameW07Entry(expense, source.expense) &&
            expense.provenanceLabel == source.historicalSeal(original, currency, purchase.confirmedAtMs, t)
    }

    private fun sameW07Entry(actual: FinanceEntrySnapshot, wanted: FinanceEntryRecord) =
        actual.entryId == wanted.entryId && actual.accountId == wanted.accountId && actual.kind == wanted.kind &&
            actual.amountMinor == wanted.amountMinor && actual.concept == wanted.concept && actual.category == wanted.category &&
            actual.effectiveAtEpochMillis == wanted.effectiveAtEpochMillis && actual.recordedAtEpochMillis == wanted.recordedAtEpochMillis

    internal fun findW07Credit(
        plan: PreparedPlanView, key: String, tx: TransactionId, sourcePlan: PreparedPlanView, sourceKey: String,
        original: ExecutionReceipt,
    ): ExecutionReceipt? = withMaterialAdmission { synchronized(lock) {
        val owner = requireIdleW06PolicyOwner()
        if (owner.financedMode || !owner.historicalSeal || (owner.beta && !owner.betaCreditMode)) return@synchronized null
        val (_, record) = RealityW07AfterSaleCredit.parse(plan, key) ?: return@synchronized null
        if (record.provenanceLabel != RealityW07AfterSaleCredit.sourceLink(original, key)) return@synchronized null
        val source = RealityW06Sql16Shape.fromCanonicalPlan(sourcePlan, owner) ?: return@synchronized null
        if (source.intent != sourceKey || source.expense.accountId != record.accountId ||
            record.amountMinor > source.expense.amountMinor || record.effectiveAtEpochMillis < source.expense.effectiveAtEpochMillis) return@synchronized null
        val actual = readFinance().entries.singleOrNull { it.entryId == record.entryId } ?: return@synchronized null
        if (!sameW07Entry(actual, record) || actual.provenanceLabel != record.provenanceLabel ||
            !w07CreditSourceCurrent(source, original, actual.currency)) return@synchronized null
        val receipt = findReceipt(tx) ?: return@synchronized null
        val attempt = findAttempt(tx) ?: return@synchronized null
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != plan.planFingerprint ||
            receipt.planFingerprint != plan.planFingerprint) return@synchronized null
        val scope = w07CreditScope(owner, record.accountId)
        val valid = connection.prepare(
            "SELECT 1 FROM finance_apply_grant WHERE receipt_id=? AND intent_key=? AND fingerprint=? AND principal_hash=? " +
                "AND generation_id=? AND pointer_sequence=? AND operation_id=? AND object_scope=? AND used_at_ms IS NOT NULL",
        ).use {
            it.bindText(1, receipt.receiptId.value); it.bindText(2, key); it.bindText(3, plan.planFingerprint.value)
            it.bindText(4, scope.principalHash); it.bindText(5, scope.generationId); it.bindLong(6, scope.pointerSequence)
            it.bindText(7, scope.operationId); it.bindText(8, scope.objectScope)
            it.step() && !it.step()
        }
        owner.checkLive()
        receipt.takeIf { valid }
    } }

    /** A logical one-use reservation, never reconstructed from the PREPARED journal. */
    private fun betaW06Before(shape: RealityW06Sql16Shape, currency: FinanceCurrencyCode, revision: Long,
        expectedAccount: FinanceAccountId? = null): Boolean {
        if (currency.value != "ARS") return false
        val schedule = shape.schedule
        val accountId = if (schedule != null) expectedAccount ?: return false else shape.expense.accountId
        if (expectedAccount != null && expectedAccount != accountId) return false
        val ledger = readFinance()
        val account = ledger.accounts.singleOrNull { it.accountId == accountId } ?: return false
        if (ledger.revision != revision || account.currency != currency || account.nature != FinanceAccountNature.CASH ||
            account.openingBalanceMinor != 0L || !hasConfirmedFinanceOpening(account.accountId) ||
            RealityHousehold12PurchaseRowsWriter(connection).find(shape.purchase.purchaseRef) != null) return false
        if (schedule != null)
            return schedule.currency == currency && betaCommitmentImage().changed(BetaFinanceCommitmentCommand.Create(schedule)) != null
        return ledger.entries.none { it.entryId == shape.expense.entryId } &&
            runCatching { ledger.ledgerMinor(account.accountId) >= shape.expense.amountMinor }.getOrDefault(false)
    }

    internal fun canReviewBetaW06Purchase(plan: PreparedPlanView, currency: FinanceCurrencyCode, revision: Long,
        expectedAccount: FinanceAccountId? = null): Boolean =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            val owner = checkNotNull(w06AtomicDev)
            check(owner.beta && activeTransactionId == null)
            owner.checkLive()
            val shape = RealityW06Sql16Shape.fromCanonicalPlan(plan, owner) ?: return@synchronized false
            betaW06Before(shape, currency, revision, expectedAccount).also { owner.checkLive() }
        } }

    internal fun applyW06Sql16Atomic(
        plan: PreparedPlanView, approval: RealityW06Sql16Authorization,
        beforeBusiness: ((ApplyAttemptIdentity) -> Boolean)? = null,
    ): ApplyTransactionExecution = withMaterialAdmission {
        fun denied(code: String) = ApplyTransactionExecution.Rejected(ApplyTransactionRejection.AUTHORIZATION_REJECTED, code = code)
        val owner = checkNotNull(w06AtomicDev)
        val (shape, reserved) = synchronized(lock) {
            checkOpen()
            if (!owner.writable || owner.betaCreditMode || activeApplyScope != null || w06InFlight != null || w06Reserved != null)
                return@withMaterialAdmission denied("w06_existing_reservation")
            owner.checkLive()
            val shape = RealityW06Sql16Shape.verify(plan, owner, approval)
                ?: return@withMaterialAdmission denied("w06_plan_mismatch")
            if (!approval.householdAllows(shape.purchase) || !approval.financeLeaseAllows() || approval.clock() !in approval.issuedAt until approval.expiresAt)
                return@withMaterialAdmission denied("w06_household_or_clock_denied")
            if (findAttemptByPlan(plan.planFingerprint) != null)
                return@withMaterialAdmission denied("w06_prior_attempt_requires_reconciliation")
            if (owner.beta && !betaW06Before(shape, approval.currency, approval.financeRevision, approval.scheduleAccount))
                return@withMaterialAdmission denied("beta_w06_funds_or_identity_stale")
            val fence = owner.betaReservationFence
            val identity = if (fence == null) resolveAttemptIdentity(plan) else {
                var result: ApplyAttemptIdentity? = null
                fence.commitWhileCurrent {
                    owner.checkLive()
                    check(approval.householdAllows(shape.purchase) && approval.financeLeaseAllows() &&
                        approval.clock() in approval.issuedAt until approval.expiresAt)
                    result = resolveAttemptIdentity(plan)
                }
                checkNotNull(result)
            }
            val reservation = RealityW06Sql16InFlight(identity)
            w06Reserved = reservation
            shape to reservation
        }
        try {
            // Workspace may synchronously look up Reality. Never hold the Reality mutex here.
            if (beforeBusiness?.invoke(reserved.identity) == false) return@withMaterialAdmission denied("w06_review_cas_denied")
            synchronized(lock) {
                checkOpen()
                check(w06Reserved === reserved && activeApplyScope == null && w06InFlight == null)
                owner.checkLive()
                if (beforeBusiness != null &&
                    (!approval.householdAllows(shape.purchase) || !approval.financeLeaseAllows() || approval.clock() !in approval.issuedAt until approval.expiresAt))
                    return@synchronized denied("w06_owner_revoked_after_review")
                val attempt = findAttempt(reserved.identity.transactionId)
                if (attempt == null || attempt.state != ApplyAttemptJournalState.PREPARED ||
                    attempt.planFingerprint != reserved.identity.planFingerprint || findReceipt(reserved.identity.transactionId) != null)
                    return@synchronized denied("w06_prior_attempt_requires_reconciliation")
                w06Reserved = null
                executeW06Sql16Reserved(plan, approval, shape, reserved, owner)
            }
        } finally {
            synchronized(lock) { if (w06Reserved === reserved) w06Reserved = null }
        }
    }

    private fun executeW06Sql16Reserved(
        plan: PreparedPlanView, approval: RealityW06Sql16Authorization, shape: RealityW06Sql16Shape,
        inFlight: RealityW06Sql16InFlight, owner: RealityW06Sql16AtomicAdmission,
    ): ApplyTransactionExecution {
        val identity = inFlight.identity
        fun householdCurrent(): Boolean {
            owner.checkLive()
            return approval.householdAllows(shape.purchase)
        }
        val purchaseWriter = RealityHousehold12PurchaseRowsWriter(connection)
        val schedule = shape.schedule
        val account = if (schedule == null) shape.expense.accountId else checkNotNull(approval.scheduleAccount)
        val operation = if (schedule == null) FinanceOperations.ENTRY_RECORD else FinanceOperations.SCHEDULE_CREATE
        val claim = RealityW06Sql16FinanceGrant.Claim(
            Finance9AclScope(owner.financePrincipalHash(), owner.generation.id, owner.generation.sequence,
                operation.value, account.value),
            approval.policyEpoch, approval.grantId, shape.intent, identity, approval.issuedAt, approval.expiresAt,
            financedMode = owner.financedMode,
        )
        fun requireExact(scope: RealityTransactionScope) {
            checkOpen()
            requireActiveScope(scope)
            check(w06InFlight === inFlight && activeApplyScope === scope && scope.transactionId == identity.transactionId)
            owner.checkLive()
        }
        fun exactFinance(revision: Long): Boolean {
            val snapshot = readFinance()
            return snapshot.revision == revision &&
                snapshot.accounts.singleOrNull { it.accountId == account }?.currency == approval.currency
        }
        fun binding(node: ApplyPlanNode, action: (RealityTransactionScope) -> String?): ResolvedApplyBinding =
            ResolvedApplyBinding(node.nodeId, object : OperationBindingPort {
                override val descriptor = node.preparedOperation.contract.let {
                    OperationBindingDescriptor(it.operationId, it.canonicalExecutor, it.executionProfile)
                }
                override fun execute(preparedOperation: PreparedOperation, transactionScope: RealityTransactionScope): OperationBindingExecutionResult {
                    requireExact(transactionScope)
                    if (preparedOperation != node.preparedOperation)
                        return OperationBindingExecutionResult.Rejected("w06_binding_mismatch")
                    return action(transactionScope)?.let { OperationBindingExecutionResult.Rejected(it) }
                        ?: OperationBindingExecutionResult.Completed
                }
            })

        var recordedPurchase = false
        var recordedFinancialEffect = false
        var betaBefore: BetaCommitmentImage? = null
        var betaExpense: FinanceEntrySnapshot? = null
        fun betaExactEffects(): Boolean {
            if (!owner.beta) return true
            val before = betaBefore ?: return false
            val after = betaCommitmentImage()
            val purchase = purchaseWriter.find(shape.purchase.purchaseRef) ?: return false
            if (purchase != RealityHousehold12PurchaseRow(shape.purchase.purchaseRef, shape.purchase.itemRef,
                shape.purchase.quantity.thousandths.toInt(), shape.purchase.quantity.unit.name,
                shape.purchase.principal, approval.issuedAt, ar.com.faro.v5.owner.household.api.HouseholdManualPurchaseReview.PROVENANCE, 1L)) return false
            if (schedule != null) return before.changed(BetaFinanceCommitmentCommand.Create(schedule)) == after
            val expected = betaExpense ?: return false
            return after.rows == before.rows && after.budgets == before.budgets && after.transfers == before.transfers &&
                after.ledger.accounts == before.ledger.accounts &&
                after.ledger.revision == Math.addExact(before.ledger.revision, 1L) &&
                after.ledger.entries.associateBy { it.entryId } ==
                    (before.ledger.entries + expected).associateBy { it.entryId } &&
                after.ledger.ledgerMinor(account) == Math.subtractExact(before.ledger.ledgerMinor(account), shape.expense.amountMinor)
        }
        fun financeGate(scope: RealityTransactionScope) =
            RealityW06Sql16FinanceGrant(connection) { wanted ->
                requireExact(scope)
                check(wanted == identity)
            }
        val purchaseBinding = binding(shape.nodes[0]) {
            if (owner.beta && !betaW06Before(shape, approval.currency, approval.financeRevision, approval.scheduleAccount))
                return@binding "beta_w06_before_stale"
            if (owner.beta) betaBefore = betaCommitmentImage()
            if (!exactFinance(approval.financeRevision) || !purchaseWriter.insert(shape.purchase, approval.issuedAt))
                "w06_purchase_or_finance_stale"
            else {
                recordedPurchase = true
                null
            }
        }
        val financeBinding = binding(shape.nodes[1]) { scope ->
            if (!recordedPurchase || !exactFinance(approval.financeRevision) || !financeGate(scope).reserve(claim))
                "w06_finance_policy_denied"
            else {
                if (owner.beta) {
                    owner.beforeFinanceFixture()
                    if (!householdCurrent() || !approval.financeLeaseAllows() || approval.clock() !in approval.issuedAt until approval.expiresAt)
                        return@binding "beta_w06_second_effect_denied"
                }
                if (schedule == null) {
                    val expense = recordFinanceEntry(shape.expense, scope)
                    if (owner.beta) betaExpense = expense
                } else {
                    val commitments = RealityFinance9CommitmentWriter(connection)
                    commitments.create(schedule)
                    if (owner.beta) commitments.advanceBetaRevision(approval.financeRevision)
                }
                recordedFinancialEffect = true
                null
            }
        }
        val authorization = ApplyTransactionAuthorizationPort { checkedPlan, attempt, node, scope ->
            requireExact(scope)
            checkedPlan === plan && attempt == identity && node in shape.nodes && householdCurrent() && approval.financeLeaseAllows()
        }
        val finalGate = ApplyTransactionFinalCommitGate { checkedPlan, attempt, receipt, nodes, scope ->
            requireExact(scope)
            if (checkedPlan !== plan || attempt != identity || nodes != shape.nodes ||
                !recordedPurchase || !recordedFinancialEffect || !householdCurrent() || !approval.financeLeaseAllows() ||
                !exactFinance(approval.financeRevision + if (schedule == null || owner.beta) 1L else 0L) || !betaExactEffects() ||
                !financeGate(scope).consume(claim, receipt, approval.clock())) {
                false
            } else {
                if (schedule == null) connection.prepare(
                    "UPDATE finance_entry SET provenance_label=? WHERE entry_id=? AND account_id=? AND provenance_label=?",
                ).use {
                    val label = if (owner.historicalSeal) {
                        val committedAt = checkNotNull(w06ReceiptTime(receipt))
                        check(committedAt >= approval.issuedAt)
                        shape.historicalSeal(receipt, approval.currency, approval.issuedAt, committedAt)
                    } else shape.sealLabel(receipt)
                    it.bindText(1, label)
                    it.bindText(2, shape.expense.entryId.value)
                    it.bindText(3, shape.expense.accountId.value)
                    it.bindText(4, shape.intent)
                    check(!it.step())
                }
                inFlight.finalized = if (schedule == null)
                    connection.prepare("SELECT changes()").use { it.step() && it.getLong(0) == 1L }
                else w07ExactSchedule(schedule)
                if (inFlight.finalized) {
                    inFlight.revalidateBeforeCommit = {
                        requireExact(scope)
                        householdCurrent() && approval.financeLeaseAllows() && financeGate(scope).spentStillCurrent(claim, receipt, approval.clock())
                    }
                    owner.beforeCommitFixture()
                }
                inFlight.finalized
            }
        }
        w06InFlight = inFlight
        return try {
            ApplyTransactionExecutor(this, this, authorization, finalGate)
                .execute(plan, identity, ApplyBindingResolution.Resolved(listOf(purchaseBinding, financeBinding)))
        } finally {
            w06InFlight = null
        }
    }

    private fun requireIdleW06PolicyOwner(): RealityW06Sql16AtomicAdmission {
        checkOpen()
        check(w06Reserved == null && w06InFlight == null && activeApplyScope == null)
        return checkNotNull(w06AtomicDev).also { it.checkLive() }
    }

    internal fun <T> withW06FinancePolicy(
        account: FinanceAccountId, currency: FinanceCurrencyCode,
        allowed: (RealityW06Sql16FinancePolicyOwner.Change) -> Boolean, clock: () -> Long,
        block: (RealityW06Sql16FinancePolicyOwner) -> T,
    ): T = withMaterialAdmission { synchronized(lock) {
        val owner = requireIdleW06PolicyOwner()
        check(!owner.betaCreditMode)
        val operation = if (owner.financedMode) FinanceOperations.SCHEDULE_CREATE else FinanceOperations.ENTRY_RECORD
        val key = Finance9AclScope(owner.financePrincipalHash(), owner.generation.id,
            owner.generation.sequence, operation.value, account.value)
        block(RealityW06Sql16FinancePolicyOwner(connection, key, currency, owner::checkLive, allowed, clock,
            owner.quarantine, financedMode = owner.financedMode))
    } }

    /** Exact durable witness; does not grant policy, write, or admit a retry. */
    internal fun hasExactW06Sql16Commit(
        plan: PreparedPlanView, approval: RealityW06Sql16Authorization, receipt: ExecutionReceipt,
    ): Boolean = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(w06AtomicDev)
        owner.checkLive()
        val shape = RealityW06Sql16Shape.verify(plan, owner, approval) ?: return@synchronized false
        if (shape.schedule != null) return@synchronized w07ExactFinancedCommit(plan, shape, receipt, owner,
            approval.scheduleAccount, approval.issuedAt).also { owner.checkLive() }
        val found = readW06Effects(plan, shape, receipt) ?: return@synchronized false
        val (purchase, expense) = found
        owner.checkLive()
        val label = if (owner.historicalSeal)
            shape.historicalSeal(receipt, expense.currency, purchase.confirmedAtMs, w06ReceiptTime(receipt) ?: return@synchronized false)
        else shape.sealLabel(receipt)
        purchase.confirmedAtMs == approval.issuedAt && expense.currency == approval.currency && expense.provenanceLabel == label
    } }

    /** No current clock, grants, owner quote or attempt identity resolution. Same generation only. */
    internal fun findHistoricalW06Sql16Commit(
        plan: PreparedPlanView, reviewId: String, tx: TransactionId,
    ): ExecutionReceipt? = findHistoricalW06Sql16Commit(plan, reviewId, tx, null)

    internal fun findHistoricalW06Sql16Commit(
        plan: PreparedPlanView, reviewId: String, tx: TransactionId, expectedScheduleAccount: FinanceAccountId?,
    ): ExecutionReceipt? = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        val owner = checkNotNull(w06AtomicDev)
        owner.checkLive()
        val shape = RealityW06Sql16Shape.fromCanonicalPlan(plan, owner) ?: return@synchronized null
        if (reviewId != shape.intent) return@synchronized null
        val receipt = findReceipt(tx) ?: return@synchronized null
        if (shape.schedule != null) {
            if (owner.beta && expectedScheduleAccount == null) return@synchronized null
            return@synchronized receipt.takeIf { w07ExactFinancedCommit(plan, shape, it, owner, expectedScheduleAccount) && it.transactionId == tx }
                .also { owner.checkLive() }
        }
        if (expectedScheduleAccount != null) return@synchronized null
        val (purchase, expense) = readW06Effects(plan, shape, receipt) ?: return@synchronized null
        val committedAt = w06ReceiptTime(receipt) ?: return@synchronized null
        if (purchase.confirmedAtMs < 0L || committedAt < purchase.confirmedAtMs ||
            expense.provenanceLabel != shape.historicalSeal(receipt, expense.currency, purchase.confirmedAtMs, committedAt))
            return@synchronized null
        owner.checkLive()
        receipt
    } }

    private fun w07ExactSchedule(s: FinanceCommitmentCreate.Schedule): Boolean =
        connection.prepare(
            "SELECT debt_id,currency_code,installment_minor,start_period,total_count,recurrence,version,active,updated_at_ms " +
                "FROM finance_schedule WHERE schedule_id=?",
        ).use {
            it.bindText(1, s.id.value)
            it.step() && it.isNull(0) && it.getText(1) == s.currency.value && it.getLong(2) == s.installmentMinor &&
                it.getText(3) == s.startPeriod.toString() && !it.isNull(4) && it.getLong(4) == s.totalCount?.toLong() &&
                it.getText(5) == s.recurrence.name && it.getLong(6) == 1L && it.getLong(7) == 1L &&
                it.getLong(8) == s.recordedAtEpochMillis && !it.step()
        }

    private fun w07ExactFinancedCommit(
        plan: PreparedPlanView, shape: RealityW06Sql16Shape, receipt: ExecutionReceipt, owner: RealityW06Sql16AtomicAdmission,
        expectedAccount: FinanceAccountId? = null, expectedStart: Long? = null,
    ): Boolean {
        if (!owner.financedMode || activeApplyScope != null || w06Reserved != null || w06InFlight != null) return false
        val attempt = findAttempt(receipt.transactionId) ?: return false
        if (attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != plan.planFingerprint ||
            receipt.planFingerprint != plan.planFingerprint || findReceipt(receipt.transactionId) != receipt) return false
        val schedule = checkNotNull(shape.schedule)
        val purchase = RealityHousehold12PurchaseRowsWriter(connection).find(shape.purchase.purchaseRef) ?: return false
        val t = w06ReceiptTime(receipt) ?: return false
        if (purchase.stockItemRef != shape.purchase.itemRef || purchase.quantityThousandths.toLong() != shape.purchase.quantity.thousandths ||
            purchase.unit != shape.purchase.quantity.unit.name || purchase.confirmedBy != shape.purchase.principal ||
            purchase.provenance != HouseholdManualPurchaseReview.PROVENANCE || purchase.revision != 1L ||
            purchase.confirmedAtMs < schedule.recordedAtEpochMillis || t < purchase.confirmedAtMs ||
            (expectedStart != null && purchase.confirmedAtMs != expectedStart) || !w07ExactSchedule(schedule)) return false
        return connection.prepare("""
            SELECT g.object_scope,g.issued_at_ms,g.used_at_ms,g.expires_at_ms
            FROM finance_apply_grant g JOIN finance_account a ON a.account_id=g.object_scope
            WHERE g.receipt_id=? AND g.fingerprint=? AND g.intent_key=? AND g.operation_id=?
              AND g.principal_hash=? AND g.generation_id=? AND g.pointer_sequence=? AND a.currency_code=?
        """.trimIndent()).use {
            it.bindText(1, receipt.receiptId.value)
            it.bindText(2, plan.planFingerprint.value)
            it.bindText(3, shape.intent)
            it.bindText(4, FinanceOperations.SCHEDULE_CREATE.value)
            it.bindText(5, owner.financePrincipalHash())
            it.bindText(6, owner.generation.id)
            it.bindLong(7, owner.generation.sequence)
            it.bindText(8, schedule.currency.value)
            it.step() && (expectedAccount == null || expectedAccount.value == it.getText(0)) &&
                it.getLong(1) == purchase.confirmedAtMs && !it.isNull(2) &&
                t in purchase.confirmedAtMs until it.getLong(3) &&
                it.getLong(2) in t until it.getLong(3) && !it.step()
        }
    }

    private fun readW06Effects(
        plan: PreparedPlanView, shape: RealityW06Sql16Shape, receipt: ExecutionReceipt,
    ): Pair<RealityHousehold12PurchaseRow, FinanceEntrySnapshot>? {
        val attempt = findAttempt(receipt.transactionId)
        if (activeApplyScope != null || w06Reserved != null || w06InFlight != null || attempt == null ||
            attempt.state != ApplyAttemptJournalState.COMMITTED || attempt.planFingerprint != plan.planFingerprint ||
            receipt.planFingerprint != plan.planFingerprint || findReceipt(receipt.transactionId) != receipt) return null
        val purchase = RealityHousehold12PurchaseRowsWriter(connection).find(shape.purchase.purchaseRef) ?: return null
        val expense = readFinance().entries.singleOrNull { it.entryId == shape.expense.entryId } ?: return null
        if (purchase.stockItemRef != shape.purchase.itemRef || purchase.quantityThousandths.toLong() != shape.purchase.quantity.thousandths ||
            purchase.unit != shape.purchase.quantity.unit.name || purchase.confirmedBy != shape.purchase.principal ||
            purchase.provenance != HouseholdManualPurchaseReview.PROVENANCE || purchase.revision != 1L ||
            expense.accountId != shape.expense.accountId || expense.amountMinor != shape.expense.amountMinor ||
            expense.kind != shape.expense.kind || expense.concept != shape.expense.concept || expense.category != shape.expense.category ||
            expense.effectiveAtEpochMillis != shape.expense.effectiveAtEpochMillis ||
            expense.recordedAtEpochMillis != shape.expense.recordedAtEpochMillis) return null
        return purchase to expense
    }

    private fun w06ReceiptTime(receipt: ExecutionReceipt): Long? = connection.prepare(
        "SELECT commit_recorded_at_epoch_millis FROM execution_receipt WHERE receipt_id=? AND transaction_id=? AND plan_fingerprint=?",
    ).use {
        it.bindText(1, receipt.receiptId.value)
        it.bindText(2, receipt.transactionId.value)
        it.bindText(3, receipt.planFingerprint.value)
        if (!it.step() || it.isNull(0)) null else it.getLong(0).also { _ -> check(!it.step()) }
    }

    override fun <T> run(
        transactionId: TransactionId,
        block: (RealityTransactionScope) -> AtomicApplyTransactionDecision<T>,
    ): T = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null) {
            "nested Reality transactions are forbidden"
        }

        if (householdActive10Dev != null) {
            check(householdNeedsWritableDev && householdActive10Dev.invoke()) { "Household10 DEV write admission denied" }
        }
        if (householdActive12DevReadOnly != null) {
            check(household12WritableDev && householdActive12DevReadOnly.invoke()) {
                "Reality12 DEV write admission denied"
            }
        }
        if (householdActive13DevReadOnly != null) {
            check(householdStockCompensationWritableDev && householdActive13DevReadOnly.invoke()) {
                "Reality13 DEV compensation write admission denied"
            }
        }
        if (householdActive14DevReadOnly != null) {
            check(householdStockReservationWritableDev && householdActive14DevReadOnly.invoke()) {
                "Reality14 DEV reservation write admission denied"
            }
        }
        if (householdActive15DevReadOnly != null) {
            check((householdStockReservation15WritableDev || householdStockConsumptionWritableDev ||
                householdStockConsumptionUndoWritableDev) && householdActive15DevReadOnly.invoke()) {
                "SQL15 ACTIVE DEV has no default Apply authority"
            }
        }
        val w06 = if (w06AtomicDev == null) null else checkNotNull(w06InFlight).also {
            check(w06AtomicDev.writable && !it.started && it.identity.transactionId == transactionId) { "W06 transaction was not admitted" }
            it.started = true
            w06AtomicDev.checkLive()
        }
        if (exactWriteSql16) {
            checkExactWriteSql16Live()
            check(planningCreatePromoted && planningCreateAttempt?.transactionId == transactionId) {
                "Isolated SQL16 transaction was not promoted by its pinned Review"
            }
        }
        if (householdActive16DevReadOnly != null && w06 == null && !exactWriteSql16) {
            val admission=checkNotNull(householdRecipeSaveWriteDev)
            admission.checkLive()
            admission.betaMenu?.let { check(it.writable && it.reserved?.transactionId==transactionId) }
        }
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        activeTransactionId = transactionId
        val scope = SqliteRealityTransactionScope(
            transactionId = transactionId,
            owner = this,
        )
        activeApplyScope = scope

        try {
            val needsMoneyBefore=if(householdNeedsSql16Dev!=null) readFinance() else null
            val needsStockBefore=if(householdNeedsSql16Dev!=null) RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection) else null
            val needsKitchenBefore=if(householdNeedsSql16Dev!=null) RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection) else null
            val betaFood=householdRecipeSaveWriteDev?.betaMenu?.let { HouseholdPreparedFoodReview.decode(it.payload) }
            val betaFoodStockBefore=if(betaFood!=null)
                RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection) else null
            val betaStockFinanceBefore = if (smartCompraSql16Dev?.beta == true || betaFood!=null ||
                householdRecipeSaveWriteDev?.betaMenu?.operation==HouseholdKitchenPreparationReview.OPERATION) readFinance() else null
            when (val decision = block(scope)) {
                is AtomicApplyTransactionDecision.Commit -> {
                    check(householdActive10Dev?.invoke() != false &&
                        householdActive12DevReadOnly?.invoke() != false &&
                        householdActive13DevReadOnly?.invoke() != false &&
                        householdActive14DevReadOnly?.invoke() != false &&
                        householdActive15DevReadOnly?.invoke() != false) {
                        "Household generation changed before commit"
                    }
                    householdRecipeSaveWriteDev?.let {
                        it.checkLive()
                        check(recipeSavedInTransaction == transactionId && findReceipt(transactionId) != null)
                        RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection)
                        it.checkLive()
                    }
                    if (exactWriteSql16) {
                        checkExactWriteSql16Live()
                        val receipt = checkNotNull(findReceipt(transactionId))
                        check(planningCreateEffect() == transactionId && receipt.planFingerprint == planningCreateAttempt?.planFingerprint)
                        if (financeBudgetWriteSql16) {
                            val admission = checkNotNull(financeBudgetSql16Dev)
                            if (admission.isBeta) admission.betaAfter(readFinance(), RealityFinance9Budget(connection).betaRows(), readBetaTransferLinks())
                            else check(RealityFinance9Budget(connection).exactW10Status().proves(checkNotNull(budgetCommandReserved)))
                            checkExactWriteSql16Live()
                        }
                    }
                    if (w06 != null) {
                        check(w06.finalized && activeApplyScope === scope && findReceipt(transactionId) != null)
                        checkNotNull(w06AtomicDev).checkLive()
                        check(w06.revalidateBeforeCommit?.invoke() == true) {
                            "W06 owner authorization no longer current before commit"
                        }
                    }
                    val account = financeAccountSql16Dev
                    val finance = financeBudgetSql16Dev
                    if (householdNeedsSql16Dev != null) {
                        check(householdNeedsEffectInTransaction==transactionId && householdNeedsPostimage==betaHouseholdNeedsRows() &&
                            householdNeedsSql16Dev.reserved==planningCreateAttempt &&
                            needsMoneyBefore==readFinance() &&
                            needsStockBefore==RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection) &&
                            needsKitchenBefore==RealityHousehold16KitchenRowsPort.captureConnectionForActiveReadOnly(connection))
                        householdNeedsSql16Dev.commit { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (smartCompraSql16Dev != null) {
                        val receipt = checkNotNull(findReceipt(transactionId))
                        check(smartCompraEffectInTransaction == transactionId && smartCompraEffectMatches() &&
                            receipt.planFingerprint == planningCreateAttempt?.planFingerprint)
                        if (smartCompraSql16Dev.beta) check(betaStockFinanceBefore == readFinance() &&
                            smartCompraSql16Dev.betaReserved == planningCreateAttempt)
                        smartCompraSql16Dev.commit { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (account != null) {
                        val receipt = checkNotNull(findReceipt(transactionId))
                        check(accountCreatedInTransaction == transactionId &&
                            readFinance().revision == Math.addExact(account.expectedRevision, 1L))
                        check(confirmFinance9Opening(account.command.accountId.value, account.command.openingBalanceMinor,
                            receiptClockEpochMillis(), receipt, account.openingProvenancePrefix))
                        account.commit(receipt, exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeTransferSql16Dev != null) {
                        val transfer = financeTransferSql16Dev
                        check(transferRecordedInTransaction == transactionId)
                        if (transfer.isBeta) {
                            check(betaTransferConfirmedOpenings(transfer.command))
                            transfer.betaAfter(readFinance(), readBetaTransferLinks())
                            check(checkNotNull(findReceipt(transactionId)).planFingerprint == planningCreateAttempt?.planFingerprint)
                        } else verifyExactProductTransfer(transfer.command, transfer.expectedRevision)
                        val receipt = checkNotNull(findReceipt(transactionId))
                        transfer.commit(receipt, exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (objectiveCreateSql16Dev?.isScoped == true) {
                        val objective = objectiveCreateSql16Dev
                        val after = readObjectives()
                        check(objectiveCreatedInTransaction == transactionId)
                        objective.checkAfter(after, checkNotNull(planningCreateEditedAt))
                        check(checkNotNull(findReceipt(transactionId)).planFingerprint == planningCreateAttempt?.planFingerprint)
                        objective.commitProduct(checkNotNull(findReceipt(transactionId)), exactProductDigest()) {
                            connection.execSQL("COMMIT TRANSACTION")
                        }
                    } else if (reminderSql16Dev != null) {
                        check(reminderInTransaction == transactionId)
                        reminderSql16Dev.checkAfter(readPlanningSnapshot().reminders)
                        val receipt = checkNotNull(findReceipt(transactionId))
                        check(receipt.planFingerprint == planningCreateAttempt?.planFingerprint)
                        reminderSql16Dev.commit(receipt, exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (matterCreateSql16Dev?.isScoped == true) {
                        val matter = matterCreateSql16Dev
                        val after = readMatters()
                        check(matterCreatedInTransaction == transactionId)
                        matter.checkAfter(after, checkNotNull(planningCreateEditedAt))
                        check(checkNotNull(findReceipt(transactionId)).planFingerprint == planningCreateAttempt?.planFingerprint)
                        matter.commitProduct(checkNotNull(findReceipt(transactionId)), exactProductDigest()) {
                            connection.execSQL("COMMIT TRANSACTION")
                        }
                    } else if (financeExpenseSql16Dev != null) {
                        val expense = financeExpenseSql16Dev
                        val command = expense.command
                        val after = readFinance()
                        if (expense.isBeta) {
                            check(expenseRecordedInTransaction == transactionId)
                            expense.betaAfter(after)
                            check(checkNotNull(findReceipt(transactionId)).planFingerprint == planningCreateAttempt?.planFingerprint)
                        } else {
                            val row = after.entries.single()
                            check(expenseRecordedInTransaction == transactionId &&
                                after.revision == Math.addExact(expense.expectedRevision, 1L) &&
                                row == FinanceEntrySnapshot(command.entryId, command.accountId, command.amountMinor,
                                    command.kind, FinanceCurrencyCode.of("ARS"), command.concept, command.category,
                                    command.effectiveAtEpochMillis, command.recordedAtEpochMillis, command.provenanceLabel))
                        }
                        val receipt = checkNotNull(findReceipt(transactionId))
                        expense.commit(receipt, exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeIncomeSql16Dev != null) {
                        val income = financeIncomeSql16Dev
                        val command = income.command
                        val after = readFinance()
                        if (income.isBeta) {
                            check(incomeRecordedInTransaction == transactionId)
                            income.betaAfter(after)
                            check(checkNotNull(findReceipt(transactionId)).planFingerprint == planningCreateAttempt?.planFingerprint)
                        } else {
                            val row = after.entries.single()
                            check(incomeRecordedInTransaction == transactionId &&
                                after.revision == Math.addExact(income.expectedRevision, 1L) &&
                                after.ledgerMinor(command.accountId) == Math.addExact(
                                    Sql16DevFinanceIncomeAdmission.SEED_BALANCE_MINOR, command.amountMinor) &&
                                row == FinanceEntrySnapshot(command.entryId, command.accountId, command.amountMinor,
                                    command.kind, FinanceCurrencyCode.of("ARS"), command.concept, command.category,
                                    command.effectiveAtEpochMillis, command.recordedAtEpochMillis, command.provenanceLabel))
                        }
                        val receipt = checkNotNull(findReceipt(transactionId))
                        income.commit(receipt, exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeCommitmentSql16Dev != null) {
                        val admission=financeCommitmentSql16Dev
                        check(commitmentInTransaction==transactionId)
                        admission.after(betaCommitmentImage())
                        admission.commit(checkNotNull(findReceipt(transactionId)),exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeCommitmentPaymentSql16Dev != null) {
                        val admission=financeCommitmentPaymentSql16Dev
                        check(commitmentPaymentInTransaction==transactionId)
                        admission.after(betaCommitmentImage())
                        admission.commit(checkNotNull(findReceipt(transactionId)),exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeProtectionSql16Dev != null) {
                        val admission=financeProtectionSql16Dev
                        check(protectionInTransaction==transactionId)
                        admission.after(protectionImage())
                        admission.commit(checkNotNull(findReceipt(transactionId)),exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeCreditSql16Dev != null) {
                        val admission=financeCreditSql16Dev
                        check(creditInTransaction==transactionId)
                        admission.after(creditImage())
                        admission.commit(checkNotNull(findReceipt(transactionId)),exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (financeFxSql16Dev != null) {
                        val admission=financeFxSql16Dev
                        check(fxInTransaction==transactionId)
                        admission.after(fxImage())
                        admission.commit(checkNotNull(findReceipt(transactionId)),exactProductDigest()) { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (finance?.witnessesProductCommit == true) {
                        // This image is measured on the same uncommitted SQLite connection.
                        // A witness without the matching durable attempt is not a receipt.
                        finance.witnessProductCommit(checkNotNull(findReceipt(transactionId)), exactProductDigest())
                        finance.finishWhileCurrent { connection.execSQL("COMMIT TRANSACTION") }
                    } else if (w06 != null && checkNotNull(w06AtomicDev).beta) {
                        checkNotNull(w06AtomicDev.betaCommitFence).commitWhileCurrent {
                            check(w06.revalidateBeforeCommit?.invoke() == true)
                            connection.execSQL("COMMIT TRANSACTION")
                        }
                    } else if (householdRecipeSaveWriteDev?.betaMenu != null) {
                        val admission=checkNotNull(householdRecipeSaveWriteDev)
                        val beta=checkNotNull(admission.betaMenu)
                        val r=checkNotNull(findReceipt(transactionId))
                        check(beta.reserved?.planFingerprint==r.planFingerprint &&
                            RealityHousehold16RecipeSave(connection).provesExactMenuEffect(beta,transactionId))
                        beta.beforeCommit()
                        checkNotNull(beta.commitFence).commitWhileCurrent {
                            admission.checkLive()
                            if(betaFood!=null) {
                                check(betaStockFinanceBefore==readFinance() && betaFoodStockBefore==
                                    RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection))
                                requireCanonicalBetaPreparedFoodHistory(admission.principal)
                            } else if(beta.operation==HouseholdKitchenPreparationReview.OPERATION) {
                                check(betaStockFinanceBefore==readFinance())
                                requireCanonicalBetaConsumptionHistory(
                                    RealityHousehold15ConsumptionRowsPort.captureConnectionOnSixteen(connection),admission.principal)
                            }
                            check(recipeSavedInTransaction==transactionId &&
                                RealityHousehold16RecipeSave(connection).provesExactMenuEffect(beta,transactionId))
                            connection.execSQL("COMMIT TRANSACTION")
                        }
                    } else connection.execSQL("COMMIT TRANSACTION")
                    decision.value
                }

                is AtomicApplyTransactionDecision.Rollback -> {
                    connection.execSQL("ROLLBACK TRANSACTION")
                    decision.value
                }
            }
        } catch (failure: Throwable) {
            val rollbackFailure = runCatching { connection.execSQL("ROLLBACK TRANSACTION") }.exceptionOrNull()
            if (exactWriteSql16 && rollbackFailure != null) {
                if (rollbackFailure !== failure) failure.addSuppressed(rollbackFailure)
                planningCreatePoisoned = true
                try {
                    when {
                        householdNeedsSql16Dev != null -> householdNeedsSql16Dev.quarantine(failure)
                        smartCompraSql16Dev != null -> smartCompraSql16Dev.quarantine(failure)
                        objectiveCreateSql16Dev != null -> objectiveCreateSql16Dev.quarantine(failure)
                        matterCreateSql16Dev != null -> matterCreateSql16Dev.quarantine(failure)
                        reminderSql16Dev != null -> reminderSql16Dev.quarantine(failure)
                        financeTransferSql16Dev != null -> financeTransferSql16Dev.quarantine(failure)
                        financeExpenseSql16Dev != null -> financeExpenseSql16Dev.quarantine(failure)
                        financeIncomeSql16Dev != null -> financeIncomeSql16Dev.quarantine(failure)
                        financeAccountSql16Dev != null -> financeAccountSql16Dev.quarantine(failure)
                        financeCommitmentSql16Dev != null -> financeCommitmentSql16Dev.quarantine(failure)
                        financeCommitmentPaymentSql16Dev != null -> financeCommitmentPaymentSql16Dev.quarantine(failure)
                        financeProtectionSql16Dev != null -> financeProtectionSql16Dev.quarantine(failure)
                        financeCreditSql16Dev != null -> financeCreditSql16Dev.quarantine(failure)
                        financeFxSql16Dev != null -> financeFxSql16Dev.quarantine(failure)
                        else -> checkNotNull(financeBudgetSql16Dev).quarantine(failure)
                    }
                } catch (quarantineFailure: Throwable) {
                    if (quarantineFailure !== failure) failure.addSuppressed(quarantineFailure)
                }
            }
            if (w06 != null && rollbackFailure != null) {
                if (rollbackFailure !== failure) failure.addSuppressed(rollbackFailure)
                w06Poisoned = true
                try {
                    checkNotNull(w06AtomicDev).quarantine(failure)
                } catch (quarantineFailure: Throwable) {
                    if (quarantineFailure !== failure) failure.addSuppressed(quarantineFailure)
                }
            }
            throw failure
        } finally {
            recipeSavedInTransaction = null
            householdNeedsEffectInTransaction=null
            householdNeedsPostimage=null
            smartCompraEffectInTransaction = null
            objectiveCreatedInTransaction = null
            matterCreatedInTransaction = null
            reminderInTransaction = null
            budgetSetInTransaction = null
            commitmentInTransaction = null
            commitmentPaymentInTransaction = null
            protectionInTransaction = null
            creditInTransaction = null
            fxInTransaction = null
            accountCreatedInTransaction = null
            expenseRecordedInTransaction = null
            incomeRecordedInTransaction = null
            transferRecordedInTransaction = null
            planningCreatePromoted = false
            activeApplyScope = null
            activeTransactionId = null
        }
    } }

    override fun read(): ProfileSnapshot = synchronized(lock) {
        checkOpen()
        readProfile()
    }

    override fun updateDeclared(
        displayName: DeclaredDisplayName,
        transactionScope: RealityTransactionScope,
    ): ProfileSnapshot = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope)

        connection.prepare(
            """
            UPDATE profile_state
            SET display_name = ?,
                provenance = ?,
                revision = revision + 1
            WHERE singleton_id = 1
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, displayName.value)
            statement.bindText(2, ProfileFieldProvenance.DECLARED_BY_USER.name)
            statement.step()
        }

        readProfile()
    }

    override fun current(
        authorityBoundary: AuthorityBoundaryId,
        dependencyKey: DependencyKey,
    ): DependencyStampValue? = synchronized(lock) {
        checkOpen()
        when {
            authorityBoundary == ProfileSnapshot.PROFILE_AUTHORITY &&
                dependencyKey == ProfileSnapshot.PROFILE_DECLARED_KEY ->
                readProfile().dependencyStamp().observedValue

            authorityBoundary == FinanceSnapshot.FINANCE_AUTHORITY &&
                dependencyKey == FinanceSnapshot.FINANCE_ACCOUNTS_KEY ->
                readFinance().accountsDependencyStamp().observedValue

            authorityBoundary == FinanceSnapshot.FINANCE_AUTHORITY &&
                dependencyKey.value.startsWith("finance:account:") ->
                readFinanceAccountDependencyValue(dependencyKey)

            // N033B2: real schema8-only owner revisions, never ACL/host grants.
            planningStage8 &&
                authorityBoundary == ReminderOwnerDependency.AUTHORITY &&
                dependencyKey == ReminderOwnerDependency.STATE_KEY ->
                ReminderOwnerDependency.stamp(
                    readPlanningSnapshot().reminders
                ).observedValue

            planningStage8 &&
                authorityBoundary == MonthlyPlanOwnerDependency.AUTHORITY &&
                dependencyKey == MonthlyPlanOwnerDependency.STATE_KEY ->
                MonthlyPlanOwnerDependency.stamp(
                    readPlanningSnapshot().monthlyPlan
                ).observedValue

            else -> null
        }
    }


    override fun commit(
        transactionScope: RealityTransactionScope,
        identity: ApplyAttemptIdentity,
        outboxIntents: List<OutboxEffectIntent>,
    ): ExecutionReceipt = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactObjectiveWrite = true, exactMatterWrite = true, exactReminderWrite = true,
            exactBudgetSet = true, exactAccountCreate = true, exactExpenseRecord = true,
            exactTransferRecord = true, exactIncomeRecord = true, exactSmartCompra = true, exactCommitment = true, exactCommitmentPayment = true, exactProtection = true, exactCredit = true, exactFx = true, exactHouseholdNeeds = true)
        if (exactWriteSql16) {
            checkExactWriteSql16Live()
            check(planningCreateAttempt == identity && planningCreatePromoted &&
                planningCreateEffect() == identity.transactionId && outboxIntents.isEmpty())
        }
        check(transactionScope.transactionId == identity.transactionId) {
            "Apply commit transaction identity mismatch"
        }
        if (w06AtomicDev != null) {
            check(w06InFlight?.identity == identity && activeApplyScope === transactionScope && outboxIntents.isEmpty())
            w06AtomicDev.checkLive()
        }

        householdRecipeSaveWriteDev?.let {
            it.checkLive()
            check(recipeSavedInTransaction == identity.transactionId && outboxIntents.isEmpty())
        }
        val attempt = findAttempt(identity.transactionId)
            ?: error("Apply commit requires an existing durable attempt")
        check(attempt.planFingerprint == identity.planFingerprint) {
            "Apply commit plan fingerprint mismatch"
        }
        check(attempt.state == ApplyAttemptJournalState.PREPARED) {
            "Apply commit requires PREPARED attempt"
        }
        check(findReceipt(identity.transactionId) == null) {
            "Apply commit receipt already exists"
        }
        check(outboxIntents.all { it.sourceTransactionId == identity.transactionId }) {
            "Reality Outbox source transaction mismatch"
        }

        val receiptRecordedAt = receiptClockEpochMillis()
        require(receiptRecordedAt >= 0L) { "receipt clock must be nonnegative" }
        val receipt = ExecutionReceipt(
            receiptId = receiptIdFactory(),
            transactionId = identity.transactionId,
            planFingerprint = identity.planFingerprint,
        )

        connection.prepare(
            """
            INSERT INTO execution_receipt(
                receipt_id,
                transaction_id,
                plan_fingerprint,
                commit_recorded_at_epoch_millis
            ) VALUES (?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, receipt.receiptId.value)
            statement.bindText(2, receipt.transactionId.value)
            statement.bindText(3, receipt.planFingerprint.value)
            statement.bindLong(4, receiptRecordedAt)
            statement.step()
        }

        outboxIntents.forEach { intent ->
            connection.prepare(
                """
                INSERT INTO reality_outbox(
                    effect_id,
                    source_transaction_id,
                    idempotency_key,
                    payload_format_id,
                    payload_bytes
                ) VALUES (?, ?, ?, ?, ?)
                """.trimIndent()
            ).use { statement ->
                statement.bindText(1, intent.effectId.value)
                statement.bindText(2, intent.sourceTransactionId.value)
                statement.bindText(3, intent.idempotencyKey.value)
                statement.bindText(4, intent.payload.formatId)
                statement.bindBlob(5, intent.payload.copyBytes())
                statement.step()
            }
        }

        connection.prepare(
            """
            UPDATE apply_attempt
            SET state = ?
            WHERE transaction_id = ?
              AND plan_fingerprint = ?
              AND state = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, ApplyAttemptJournalState.COMMITTED.name)
            statement.bindText(2, identity.transactionId.value)
            statement.bindText(3, identity.planFingerprint.value)
            statement.bindText(4, ApplyAttemptJournalState.PREPARED.name)
            statement.step()
        }

        val committed = findAttempt(identity.transactionId)
            ?: error("Apply attempt disappeared during commit")
        check(committed.state == ApplyAttemptJournalState.COMMITTED) {
            "Apply attempt did not transition to COMMITTED"
        }
        check(committed.planFingerprint == identity.planFingerprint) {
            "Committed Apply attempt fingerprint mismatch"
        }

        receipt
    }

    internal fun readOutboxEffect(
        effectId: EffectId,
    ): OutboxEffectIntent? = synchronized(lock) {
        checkOpen()
        connection.prepare(
            """
            SELECT source_transaction_id,
                   idempotency_key,
                   payload_format_id,
                   payload_bytes
            FROM reality_outbox
            WHERE effect_id = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, effectId.value)
            if (!statement.step()) {
                return@synchronized null
            }
            OutboxEffectIntent(
                effectId = effectId,
                sourceTransactionId = TransactionId(statement.getText(0)),
                idempotencyKey = IdempotencyKey(statement.getText(1)),
                payload = CanonicalPayload.fromEncoded(
                    statement.getText(2),
                    statement.getBlob(3),
                ),
            )
        }
    }

    internal fun integrityCheck(): String = synchronized(lock) {
        checkOpen()
        readIntegrityCheck()
    }

    private fun inspectForMaintenance(): RealityMaintenanceInspection =
        synchronized(lock) {
            checkOpen()
            RealityMaintenanceInspection(
                schemaVersion = readSchemaVersion(),
                integrityHealthy = readIntegrityCheck().equals("ok", ignoreCase = true),
                foreignKeysHealthy = readForeignKeysHealthy(),
                profilePresent = readProfile().displayName != null,
                financeAccountCount = readRowCount("finance_account"),
                financeEntryCount = readRowCount("finance_entry"),
                applyAttemptCount = readRowCount("apply_attempt"),
                executionReceiptCount = readRowCount("execution_receipt"),
                outboxEffectCount = readRowCount("reality_outbox"),
                profileRevision = readProfile().revision,
                financeRevision = readFinance().revision,
                objectiveCount = readRowCount("objective_record"),
                matterCount = readRowCount("matter_record"),
                objectiveRevision = readObjectives().revision,
                matterRevision = readMatters().revision,
            )
        }

    private fun readIntegrityCheck(): String =
        connection.prepare("PRAGMA integrity_check").use { statement ->
            check(statement.step()) { "integrity_check returned no row" }
            statement.getText(0)
        }

    private fun readForeignKeysHealthy(): Boolean =
        connection.prepare("PRAGMA foreign_key_check").use { statement ->
            !statement.step()
        }

    private fun readRowCount(table: String): Long {
        require(
            table in
                setOf(
                    "finance_account",
                    "finance_entry",
                    "objective_record",
                    "matter_record",
                    "apply_attempt",
                    "execution_receipt",
                    "reality_outbox",
                )
        ) {
            "unsupported Reality maintenance table"
        }
        return connection.prepare("SELECT COUNT(*) FROM $table").use { statement ->
            check(statement.step()) { "row count returned no row for $table" }
            statement.getLong(0)
        }
    }

    internal fun schemaVersion(): Int = synchronized(lock) {
        checkOpen()
        readSchemaVersion()
    }

    override fun close() = synchronized(lock) {
        if (closed) return@synchronized
        check(activeTransactionId == null && w06Reserved == null) {
            "cannot close RealityStore during active transaction or pending W06 Review CAS"
        }
        connection.close()
        closed = true
    }

    private fun resolveAttemptIdentity(
        preparedPlan: PreparedPlanView,
    ): ApplyAttemptIdentity = synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null) {
            "Apply attempt identity must be resolved before Reality transaction entry"
        }

        findAttemptByPlan(preparedPlan.planFingerprint)?.let { existing ->
            return@synchronized ApplyAttemptIdentity(
                transactionId = existing.transactionId,
                planFingerprint = existing.planFingerprint,
            )
        }

        val identity = ApplyAttemptIdentity(
            transactionId = transactionIdFactory(),
            planFingerprint = preparedPlan.planFingerprint,
        )

        connection.prepare(
            """
            INSERT INTO apply_attempt(
                transaction_id,
                plan_fingerprint,
                state
            ) VALUES (?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, identity.transactionId.value)
            statement.bindText(2, identity.planFingerprint.value)
            statement.bindText(3, ApplyAttemptJournalState.PREPARED.name)
            statement.step()
        }

        identity
    }

    private fun findAttempt(
        transactionId: TransactionId,
    ): ApplyAttemptSnapshot? = synchronized(lock) {
        checkOpen()
        connection.prepare(
            """
            SELECT plan_fingerprint, state
            FROM apply_attempt
            WHERE transaction_id = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, transactionId.value)
            if (!statement.step()) {
                return@synchronized null
            }
            ApplyAttemptSnapshot(
                transactionId = transactionId,
                planFingerprint = PlanFingerprint(statement.getText(0)),
                state = parseAttemptState(statement.getText(1)),
            )
        }
    }

    private fun findAttemptByPlan(
        planFingerprint: PlanFingerprint,
    ): ApplyAttemptSnapshot? {
        connection.prepare(
            """
            SELECT transaction_id, state
            FROM apply_attempt
            WHERE plan_fingerprint = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, planFingerprint.value)
            if (!statement.step()) {
                return null
            }
            return ApplyAttemptSnapshot(
                transactionId = TransactionId(statement.getText(0)),
                planFingerprint = planFingerprint,
                state = parseAttemptState(statement.getText(1)),
            )
        }
    }

    private fun findReceipt(
        transactionId: TransactionId,
    ): ExecutionReceipt? = synchronized(lock) {
        checkOpen()
        connection.prepare(
            """
            SELECT receipt_id, plan_fingerprint
            FROM execution_receipt
            WHERE transaction_id = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, transactionId.value)
            if (!statement.step()) {
                return@synchronized null
            }
            ExecutionReceipt(
                receiptId = ReceiptId(statement.getText(0)),
                transactionId = transactionId,
                planFingerprint = PlanFingerprint(statement.getText(1)),
            )
        }
    }

    /**
     * A committed Reality receipt is authoritative only when the paired Apply
     * attempt is COMMITTED. SQLite's same-connection lock supplies a coherent
     * page; pagination is lexical by transaction ID, NOT by commit time.
     * The current durable schema stores no commit timestamp.
     */
    private fun queryCommittedReceipts(
        query: RealityReceiptHistoryQuery,
    ): RealityReceiptHistoryPage = synchronized(lock) {
        checkOpen()
        // A same-thread observer must not expose a receipt that COMMIT can still
        // roll back. Other threads already wait for the Reality store lock.
        check(activeTransactionId == null) {
            "receipt history is unavailable during an uncommitted Reality transaction"
        }
        val rows = mutableListOf<ExecutionReceipt>()
        connection.prepare(
            """
            SELECT r.receipt_id, r.transaction_id, r.plan_fingerprint
            FROM execution_receipt r
            JOIN apply_attempt a
              ON a.transaction_id = r.transaction_id
             AND a.plan_fingerprint = r.plan_fingerprint
            WHERE a.state = 'COMMITTED'
              AND (? IS NULL OR r.transaction_id > ?)
            ORDER BY r.transaction_id ASC
            LIMIT ?
            """.trimIndent()
        ).use { statement ->
            val cursor = query.afterTransactionId
            if (cursor == null) {
                statement.bindNull(1)
                statement.bindNull(2)
            } else {
                statement.bindText(1, cursor)
                statement.bindText(2, cursor)
            }
            statement.bindLong(3, query.limit.toLong() + 1L)
            while (statement.step()) {
                rows += ExecutionReceipt(
                    receiptId = ReceiptId(statement.getText(0)),
                    transactionId = TransactionId(statement.getText(1)),
                    planFingerprint = PlanFingerprint(statement.getText(2)),
                )
            }
        }
        val page = rows.take(query.limit)
        RealityReceiptHistoryPage(
            receipts = page,
            nextCursor = if (rows.size > query.limit) page.last().transactionId.value else null,
        )
    }

    /** Canonical receipt cut identity, not a row count or a connection-local data_version.
     * Stream all committed identities (including legacy undated receipts) without retaining rows.
     * Only the physically read-only SQL16 owner profile may use this Beta projection. */
    fun betaHistoryReceiptCutIdentity(requireAuthorized: () -> Unit): String = synchronized(lock) {
        checkOpen()
        val fence = checkNotNull(householdActive16DevReadOnly)
        check(activeTransactionId == null && readSchemaVersion() == 16)
        fun admitted() { check(fence()); requireAuthorized() }
        admitted()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        fun field(value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
            digest.update(bytes)
        }
        field("faro.beta.history.receipt.cut.v1")
        connection.prepare("""
            SELECT r.transaction_id, r.receipt_id, r.plan_fingerprint, r.commit_recorded_at_epoch_millis
            FROM execution_receipt r JOIN apply_attempt a
              ON a.transaction_id = r.transaction_id AND a.plan_fingerprint = r.plan_fingerprint
            WHERE a.state = 'COMMITTED' ORDER BY r.transaction_id ASC
        """.trimIndent()).use { statement ->
            while (statement.step()) {
                admitted()
                field(statement.getText(0)); field(statement.getText(1)); field(statement.getText(2))
                if (statement.isNull(3)) field("absent") else {
                    field("present"); field(statement.getLong(3).toString())
                }
            }
        }
        admitted()
        java.util.HexFormat.of().formatHex(digest.digest())
    }

    /** Receipt times are observed within the same COMMITTED Reality transaction. */
    private fun queryTimedReceipts(
        query: RealityTimedReceiptQuery,
    ): RealityTimedReceiptPage = synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null) {
            "timed receipt history is unavailable inside an uncommitted transaction"
        }
        val legacyUndated = connection.prepare(
            """
            SELECT 1 FROM execution_receipt r
            JOIN apply_attempt a ON a.transaction_id = r.transaction_id
                AND a.plan_fingerprint = r.plan_fingerprint
            WHERE a.state = 'COMMITTED' AND r.commit_recorded_at_epoch_millis IS NULL
            LIMIT 1
            """.trimIndent()
        ).use { it.step() }
        val rows = mutableListOf<RealityTimedReceipt>()
        connection.prepare(
            """
            SELECT r.receipt_id, r.transaction_id, r.plan_fingerprint,
                   r.commit_recorded_at_epoch_millis
            FROM execution_receipt r
            JOIN apply_attempt a ON a.transaction_id = r.transaction_id
                AND a.plan_fingerprint = r.plan_fingerprint
            WHERE a.state = 'COMMITTED'
              AND r.commit_recorded_at_epoch_millis IS NOT NULL
              AND (? IS NULL OR r.commit_recorded_at_epoch_millis < ?
                   OR (r.commit_recorded_at_epoch_millis = ? AND r.transaction_id > ?))
            ORDER BY r.commit_recorded_at_epoch_millis DESC, r.transaction_id ASC
            LIMIT ?
            """.trimIndent()
        ).use { statement ->
            val cursor = query.before
            if (cursor == null) {
                for (index in 1..4) statement.bindNull(index)
            } else {
                statement.bindLong(1, cursor.recordedAtEpochMillis)
                statement.bindLong(2, cursor.recordedAtEpochMillis)
                statement.bindLong(3, cursor.recordedAtEpochMillis)
                statement.bindText(4, cursor.transactionId)
            }
            statement.bindLong(5, query.limit.toLong() + 1L)
            while (statement.step()) {
                rows += RealityTimedReceipt(
                    receipt = ExecutionReceipt(
                        receiptId = ReceiptId(statement.getText(0)),
                        transactionId = TransactionId(statement.getText(1)),
                        planFingerprint = PlanFingerprint(statement.getText(2)),
                    ),
                    recordedAtEpochMillis = statement.getLong(3),
                )
            }
        }
        val page = rows.take(query.limit)
        val last = page.lastOrNull()
        RealityTimedReceiptPage(
            receipts = page,
            nextCursor = if (rows.size > query.limit && last != null)
                RealityTimedReceiptCursor(last.recordedAtEpochMillis, last.receipt.transactionId.value)
                else null,
            legacyUndated = legacyUndated,
        )
    }

    private fun queryFinanceActivity(
        query: RealityFinanceActivityQuery,
    ): RealityFinanceActivityPage = synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null) {
            "finance activity cannot expose uncommitted Reality transaction content"
        }
        val owner = readFinance()
        financeActivityPage(owner.entries, owner.revision, query)
    }

    private fun parseAttemptState(value: String): ApplyAttemptJournalState =
        runCatching { ApplyAttemptJournalState.valueOf(value) }
            .getOrElse { error("unsupported ApplyAttempt state: $value") }

    private fun configure(fileName: String) {
        connection.execSQL("PRAGMA foreign_keys = ON")
        connection.execSQL("PRAGMA synchronous = FULL")

        if (fileName != ":memory:") {
            connection.prepare("PRAGMA journal_mode = WAL").use { statement ->
                check(statement.step()) { "journal_mode returned no row" }
                check(statement.getText(0).equals("wal", ignoreCase = true)) {
                    "RealityStore requires WAL journal mode"
                }
            }
        }
    }

    private fun initializeSchema() {
        val version = readSchemaVersion()
        check(version in 0..SCHEMA_VERSION) {
            "unsupported RealityStore schema version: $version"
        }

        when (version) {
            0 -> schemaTransaction {
                createProfileSchema()
                createApplyRecoverySchema()
                createApplyCommitSchema()
                createFinanceSchema()
                createFinanceEntrySchema()
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            1 -> schemaTransaction {
                createApplyRecoverySchema()
                createApplyCommitSchema()
                createFinanceSchema()
                createFinanceEntrySchema()
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            2 -> schemaTransaction {
                createApplyCommitSchema()
                createFinanceSchema()
                createFinanceEntrySchema()
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            3 -> schemaTransaction {
                createFinanceSchema()
                createFinanceEntrySchema()
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            4 -> schemaTransaction {
                createFinanceEntrySchema()
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            5 -> schemaTransaction {
                createDomainSchemas()
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }

            6 -> schemaTransaction {
                ensureReceiptTimeColumn()
                setSchemaVersion(SCHEMA_VERSION)
            }
            SCHEMA_VERSION -> Unit
        }

        validateRequiredSchema()
    }

    /**
     * Stage-only opt-in. From historical 5/6/7 migrate to 7 with the existing
     * tested semantics first, then add 8. A crash after the first transaction
     * leaves valid schema7 and the explicit staged opener may resume.
     * Ordinary RealityStore remains schema7 and rejects schema8.
     */
    private fun initializePlanningStage8() {
        val observed = readSchemaVersion()
        check(observed in 0..PLANNING_SCHEMA_VERSION) {
            "unknown Reality schema for isolated Planning stage"
        }
        if (observed != PLANNING_SCHEMA_VERSION) {
            initializeSchema()
            schemaTransaction {
                createPlanningStage8Tables()
                setSchemaVersion(PLANNING_SCHEMA_VERSION)
            }
        }
        validatePlanningStage8Tables()
    }

    /**
     * Exact schema9 validation shared by separately admitted STAGED and ACTIVE graphs.
     * This path never creates tables or upgrades an older Reality schema.
     */
    private fun validateExistingFinanceLayout(expectedSchema: Int) {
        check(planningStage8)
        check(readSchemaVersion() == expectedSchema) {
            "Reality projection requires its exact already-installed schema"
        }
        check(receiptTimeColumnExists()) {
            "Finance9 graph missing historical receipt commit timestamp"
        }
        listOf(
            "profile_state", "apply_attempt", "execution_receipt",
            "reality_outbox", "finance_state", "finance_account",
            "finance_account_opening", "finance_entry",
            "objective_state", "objective_record", "matter_state", "matter_record",
            "reminder_state", "reminder_rule", "reminder_occurrence",
            "monthly_plan_state", "monthly_plan_item",
            "finance_acl_state", "finance_acl_policy", "finance_apply_grant",
            "finance_opening_confirmation", "finance_transfer", "finance_debt",
            "finance_schedule", "finance_plan_item", "finance_plan_item_payment",
            "finance_budget_limit", "finance_schema_migration_audit",
        ).forEach { table ->
            check(tableExists(table)) { "Finance9 graph missing: $table" }
        }
        check(readIntegrityCheck() == "ok" && readForeignKeysHealthy()) {
            "Finance9 graph SQLite integrity or FKs invalid"
        }
        readPlanningSnapshot().requireRestorable()
    }

    private fun isPlanningBackupSchemaMounted(): Boolean =
        planningStage8 && (
            readSchemaVersion() == PLANNING_SCHEMA_VERSION ||
                ((financeStage9 || financeActive9) && readSchemaVersion() == 9) ||
                ((householdStage10ReadOnly || householdActive10Dev != null) && readSchemaVersion() == 10) ||
                ((householdStage12ReadOnly || householdActive12DevReadOnly != null) && readSchemaVersion() == 12) ||
                ((householdStage13ReadOnly || householdActive13DevReadOnly != null) && readSchemaVersion() == 13) ||
                ((householdStage14ReadOnly || householdActive14DevReadOnly != null) && readSchemaVersion() == 14) ||
                ((householdStage15ReadOnly || householdActive15DevReadOnly != null) && readSchemaVersion() == 15) ||
                ((householdStage16ReadOnly || householdActive16DevReadOnly != null) &&
                    readSchemaVersion() == 16)
        )

    private fun createPlanningStage8Tables() {
        connection.execSQL("""
            CREATE TABLE IF NOT EXISTS reminder_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id=1),
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision>=0)
            )
        """.trimIndent())
        connection.execSQL("INSERT OR IGNORE INTO reminder_state VALUES (1,0)")
        connection.execSQL("""
            CREATE TABLE IF NOT EXISTS reminder_rule (
                rule_id TEXT NOT NULL PRIMARY KEY CHECK(length(trim(rule_id)) BETWEEN 1 AND 128),
                title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
                zone_id TEXT NOT NULL CHECK(length(zone_id) BETWEEN 1 AND 128),
                anchor_local_date TEXT NOT NULL,
                anchor_local_time TEXT NOT NULL,
                recurrence TEXT NOT NULL CHECK(recurrence IN ('ONCE','DAILY','WEEKLY','MONTHLY')),
                enabled INTEGER NOT NULL CHECK(enabled IN (0,1)),
                linked_matter_id TEXT,
                updated_at_epoch_millis INTEGER NOT NULL CHECK(updated_at_epoch_millis>=0),
                FOREIGN KEY(linked_matter_id) REFERENCES matter_record(matter_id) ON DELETE RESTRICT
            )
        """.trimIndent())
        connection.execSQL("""
            CREATE TABLE IF NOT EXISTS reminder_occurrence (
                occurrence_id TEXT NOT NULL PRIMARY KEY CHECK(length(trim(occurrence_id)) BETWEEN 1 AND 128),
                rule_id TEXT NOT NULL,
                due_at_epoch_millis INTEGER NOT NULL CHECK(due_at_epoch_millis>=0),
                status TEXT NOT NULL CHECK(status IN ('PENDING','ACKNOWLEDGED','CANCELLED')),
                acknowledged_at_epoch_millis INTEGER CHECK(acknowledged_at_epoch_millis IS NULL OR acknowledged_at_epoch_millis>=0),
                updated_at_epoch_millis INTEGER NOT NULL CHECK(updated_at_epoch_millis>=0),
                CHECK((status='ACKNOWLEDGED')=(acknowledged_at_epoch_millis IS NOT NULL)),
                FOREIGN KEY(rule_id) REFERENCES reminder_rule(rule_id) ON DELETE RESTRICT
            )
        """.trimIndent())
        connection.execSQL("""
            CREATE TABLE IF NOT EXISTS monthly_plan_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id=1),
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision>=0)
            )
        """.trimIndent())
        connection.execSQL("INSERT OR IGNORE INTO monthly_plan_state VALUES (1,0)")
        connection.execSQL("""
            CREATE TABLE IF NOT EXISTS monthly_plan_item (
                item_id TEXT NOT NULL PRIMARY KEY CHECK(length(trim(item_id)) BETWEEN 1 AND 128),
                title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
                period TEXT NOT NULL,
                due_local_date TEXT NOT NULL,
                status TEXT NOT NULL CHECK(status IN ('PLANNED','PAID_CONFIRMED','CANCELLED')),
                expected_amount_minor INTEGER CHECK(expected_amount_minor IS NULL OR expected_amount_minor>=0),
                currency_code TEXT CHECK(currency_code IS NULL OR currency_code GLOB '[A-Z][A-Z][A-Z]'),
                payment_confirmed_at_epoch_millis INTEGER CHECK(payment_confirmed_at_epoch_millis IS NULL OR payment_confirmed_at_epoch_millis>=0),
                updated_at_epoch_millis INTEGER NOT NULL CHECK(updated_at_epoch_millis>=0),
                CHECK((expected_amount_minor IS NULL)=(currency_code IS NULL)),
                CHECK((status='PAID_CONFIRMED')=(payment_confirmed_at_epoch_millis IS NOT NULL))
            )
        """.trimIndent())
    }

    private fun validatePlanningStage8Tables() {
        check(readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "isolated Reality Planning schema must be exactly 8"
        }
        check(receiptTimeColumnExists()) { "historical commit-time column missing" }
        listOf("profile_state", "apply_attempt", "execution_receipt", "reality_outbox",
            "finance_state", "finance_account", "finance_account_opening", "finance_entry",
            "objective_state", "objective_record", "matter_state", "matter_record",
            "reminder_state", "reminder_rule", "reminder_occurrence",
            "monthly_plan_state", "monthly_plan_item"
        ).forEach { table ->
            check(tableExists(table)) { "Reality8 staged table missing: $table" }
        }
        check(readIntegrityCheck() == "ok" && readForeignKeysHealthy()) {
            "isolated Reality8 stage integrity or FK invalid"
        }
        readPlanningSnapshot().requireRestorable()
    }

    private fun createProfileSchema() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS profile_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id = 1),
                display_name TEXT NOT NULL DEFAULT '',
                provenance TEXT NOT NULL DEFAULT '',
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0),
                CHECK(
                    (display_name = '' AND provenance = '')
                    OR
                    (display_name <> '' AND provenance = 'DECLARED_BY_USER')
                )
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT OR IGNORE INTO profile_state(
                singleton_id,
                display_name,
                provenance,
                revision
            ) VALUES (1, '', '', 0)
            """.trimIndent()
        )
    }

    private fun createApplyRecoverySchema() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS apply_attempt (
                transaction_id TEXT NOT NULL PRIMARY KEY,
                plan_fingerprint TEXT NOT NULL UNIQUE,
                state TEXT NOT NULL CHECK(state IN ('PREPARED', 'COMMITTED')),
                UNIQUE(transaction_id, plan_fingerprint)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS execution_receipt (
                receipt_id TEXT NOT NULL PRIMARY KEY,
                transaction_id TEXT NOT NULL UNIQUE,
                plan_fingerprint TEXT NOT NULL,
                FOREIGN KEY(transaction_id, plan_fingerprint)
                    REFERENCES apply_attempt(transaction_id, plan_fingerprint)
                    ON UPDATE RESTRICT
                    ON DELETE RESTRICT
            )
            """.trimIndent()
        )
    }


    private fun createApplyCommitSchema() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reality_outbox (
                effect_id TEXT NOT NULL PRIMARY KEY,
                source_transaction_id TEXT NOT NULL,
                idempotency_key TEXT NOT NULL UNIQUE,
                payload_format_id TEXT NOT NULL,
                payload_bytes BLOB NOT NULL,
                FOREIGN KEY(source_transaction_id)
                    REFERENCES apply_attempt(transaction_id)
                    ON UPDATE RESTRICT
                    ON DELETE RESTRICT
            )
            """.trimIndent()
        )
    }

    private fun createFinanceSchema() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS finance_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id = 1),
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            INSERT OR IGNORE INTO finance_state(singleton_id, revision)
            VALUES (1, 0)
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS finance_account (
                account_id TEXT NOT NULL PRIMARY KEY,
                display_name TEXT NOT NULL,
                currency_code TEXT NOT NULL
                    CHECK(currency_code GLOB '[A-Z][A-Z][A-Z]'),
                nature TEXT NOT NULL
                    CHECK(nature IN ('CASH', 'BANK', 'WALLET', 'INVESTMENT', 'OTHER')),
                CHECK(length(trim(account_id)) > 0),
                CHECK(length(trim(display_name)) > 0)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS finance_account_opening (
                account_id TEXT NOT NULL PRIMARY KEY,
                opening_cause_id TEXT NOT NULL UNIQUE,
                amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
                FOREIGN KEY(account_id)
                    REFERENCES finance_account(account_id)
                    ON UPDATE RESTRICT
                    ON DELETE RESTRICT
            )
            """.trimIndent()
        )
    }

    private fun createFinanceEntrySchema() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS finance_entry (
                entry_id TEXT NOT NULL PRIMARY KEY,
                account_id TEXT NOT NULL,
                amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
                kind TEXT NOT NULL CHECK(kind IN ('INCOME', 'EXPENSE')),
                currency_code TEXT NOT NULL
                    CHECK(currency_code GLOB '[A-Z][A-Z][A-Z]'),
                concept TEXT NOT NULL,
                category TEXT NOT NULL,
                effective_at_epoch_millis INTEGER NOT NULL,
                recorded_at_epoch_millis INTEGER NOT NULL,
                provenance_label TEXT,
                CHECK(effective_at_epoch_millis <= recorded_at_epoch_millis),
                CHECK(length(trim(entry_id)) > 0),
                CHECK(length(trim(concept)) > 0),
                CHECK(length(trim(category)) > 0),
                FOREIGN KEY(account_id)
                    REFERENCES finance_account(account_id)
                    ON UPDATE RESTRICT
                    ON DELETE RESTRICT
            )
            """.trimIndent()
        )
    }


    private fun createDomainSchemas() {
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS objective_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id = 1),
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0)
            )
            """.trimIndent()
        )
        connection.execSQL("INSERT OR IGNORE INTO objective_state VALUES (1, 0)")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS objective_record (
                objective_id TEXT NOT NULL PRIMARY KEY CHECK(length(trim(objective_id)) BETWEEN 1 AND 128),
                title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
                detail TEXT NOT NULL CHECK(length(detail) <= 4096),
                status TEXT NOT NULL CHECK(status IN ('PLANNED','ACTIVE','PAUSED','COMPLETED','ARCHIVED')),
                updated_at_epoch_millis INTEGER NOT NULL CHECK(updated_at_epoch_millis >= 0)
            )
            """.trimIndent()
        )
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS matter_state (
                singleton_id INTEGER NOT NULL PRIMARY KEY CHECK(singleton_id = 1),
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0)
            )
            """.trimIndent()
        )
        connection.execSQL("INSERT OR IGNORE INTO matter_state VALUES (1, 0)")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS matter_record (
                matter_id TEXT NOT NULL PRIMARY KEY CHECK(length(trim(matter_id)) BETWEEN 1 AND 128),
                title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 160),
                detail TEXT NOT NULL CHECK(length(detail) <= 4096),
                status TEXT NOT NULL CHECK(status IN ('OPEN','IN_PROGRESS','WAITING','RESOLVED','ARCHIVED')),
                due_at_epoch_millis INTEGER CHECK(due_at_epoch_millis IS NULL OR due_at_epoch_millis >= 0),
                updated_at_epoch_millis INTEGER NOT NULL CHECK(updated_at_epoch_millis >= 0)
            )
            """.trimIndent()
        )
    }

    /** Existing rows remain NULL: no historical commit time can be recovered from IDs. */
    private fun ensureReceiptTimeColumn() {
        check(tableExists("execution_receipt")) { "receipt history schema missing" }
        if (!receiptTimeColumnExists()) {
            connection.execSQL(
                "ALTER TABLE execution_receipt ADD COLUMN " +
                    "commit_recorded_at_epoch_millis INTEGER " +
                    "CHECK(commit_recorded_at_epoch_millis IS NULL OR commit_recorded_at_epoch_millis >= 0)"
            )
        }
    }

    private fun receiptTimeColumnExists(): Boolean =
        connection.prepare("PRAGMA table_info(execution_receipt)").use { statement ->
            var found = false
            while (statement.step()) {
                if (statement.getText(1) == "commit_recorded_at_epoch_millis") found = true
            }
            found
        }

    private fun validateRequiredSchema() {
        check(readSchemaVersion() == SCHEMA_VERSION) {
            "RealityStore schema version mismatch"
        }
        check(receiptTimeColumnExists()) { "Reality receipt time column missing" }
        listOf(
            "profile_state",
            "apply_attempt",
            "execution_receipt",
            "reality_outbox",
            "finance_state",
            "finance_account",
            "finance_account_opening",
            "finance_entry",
            "objective_state",
            "objective_record",
            "matter_state",
            "matter_record",
        ).forEach { table ->
            check(tableExists(table)) {
                "RealityStore required table missing: $table"
            }
        }
    }

    private fun tableExists(table: String): Boolean =
        connection.prepare(
            """
            SELECT 1
            FROM sqlite_master
            WHERE type = 'table' AND name = ?
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, table)
            statement.step()
        }

    private fun readSchemaVersion(): Int =
        connection.prepare("PRAGMA user_version").use { statement ->
            check(statement.step()) { "user_version returned no row" }
            statement.getLong(0).toInt()
        }

    private fun setSchemaVersion(version: Int) {
        connection.execSQL("PRAGMA user_version = $version")
    }

    private inline fun schemaTransaction(block: () -> Unit) {
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            block()
            connection.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }
    }

    private fun readProfile(): ProfileSnapshot =
        connection.prepare(
            """
            SELECT display_name, provenance, revision
            FROM profile_state
            WHERE singleton_id = 1
            """.trimIndent()
        ).use { statement ->
            check(statement.step()) { "profile singleton row missing" }
            val displayName = statement.getText(0)
            val provenance = statement.getText(1)
            val revision = statement.getLong(2)

            if (displayName.isEmpty()) {
                check(provenance.isEmpty()) {
                    "empty profile name cannot carry provenance"
                }
                ProfileSnapshot(
                    displayName = null,
                    revision = revision,
                    provenance = null,
                )
            } else {
                check(provenance == ProfileFieldProvenance.DECLARED_BY_USER.name) {
                    "unsupported profile provenance: $provenance"
                }
                ProfileSnapshot(
                    displayName = DeclaredDisplayName.of(displayName),
                    revision = revision,
                    provenance = ProfileFieldProvenance.DECLARED_BY_USER,
                )
            }
        }

    private fun readFinance(): FinanceSnapshot = synchronized(lock) {
        checkOpen()
        val revision = connection.prepare(
            "SELECT revision FROM finance_state WHERE singleton_id = 1"
        ).use { statement ->
            check(statement.step()) { "finance singleton row missing" }
            statement.getLong(0)
        }

        val accounts = buildList {
            connection.prepare(
                """
                SELECT a.account_id,
                       a.display_name,
                       a.currency_code,
                       a.nature,
                       COALESCE(o.amount_minor, 0)
                FROM finance_account a
                LEFT JOIN finance_account_opening o
                  ON o.account_id = a.account_id
                ORDER BY a.account_id
                """.trimIndent()
            ).use { statement ->
                while (statement.step()) {
                    add(
                        FinanceAccountSnapshot(
                            accountId = FinanceAccountId.of(statement.getText(0)),
                            displayName = FinanceAccountDisplayName.of(statement.getText(1)),
                            currency = FinanceCurrencyCode.of(statement.getText(2)),
                            nature = FinanceAccountNature.valueOf(statement.getText(3)),
                            openingBalanceMinor = statement.getLong(4),
                        )
                    )
                }
            }
        }

        val entries = buildList {
            connection.prepare(
                """
                SELECT entry_id,
                       account_id,
                       amount_minor,
                       kind,
                       currency_code,
                       concept,
                       category,
                       effective_at_epoch_millis,
                       recorded_at_epoch_millis,
                       provenance_label
                FROM finance_entry
                ORDER BY effective_at_epoch_millis,
                         recorded_at_epoch_millis,
                         entry_id
                """.trimIndent()
            ).use { statement ->
                while (statement.step()) {
                    add(
                        FinanceEntrySnapshot(
                            entryId = FinanceEntryId.of(statement.getText(0)),
                            accountId = FinanceAccountId.of(statement.getText(1)),
                            amountMinor = statement.getLong(2),
                            kind = FinanceEntryKind.valueOf(statement.getText(3)),
                            currency = FinanceCurrencyCode.of(statement.getText(4)),
                            concept = FinanceEntryConcept.of(statement.getText(5)),
                            category = FinanceEntryCategory.of(statement.getText(6)),
                            effectiveAtEpochMillis = statement.getLong(7),
                            recordedAtEpochMillis = statement.getLong(8),
                            provenanceLabel =
                                if (statement.isNull(9)) null else statement.getText(9),
                        )
                    )
                }
            }
        }

        FinanceSnapshot(
            accounts = accounts,
            revision = revision,
            entries = entries,
        )
    }

    private fun readFinanceAccountDependencyValue(
        dependencyKey: DependencyKey,
    ): DependencyStampValue? {
        val raw = dependencyKey.value
        val prefix = "finance:account:"
        if (!raw.startsWith(prefix)) return null
        val accountId = runCatching {
            FinanceAccountId.of(raw.removePrefix(prefix))
        }.getOrNull() ?: return null
        val finance = readFinance()
        val account = finance.accounts.singleOrNull { it.accountId == accountId }
            ?: return null
        return finance.accountDependencyStamp(account.accountId).observedValue
    }

    private fun createFinanceAccount(
        create: FinanceAccountCreate,
        transactionScope: RealityTransactionScope,
    ): FinanceAccountSnapshot = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactAccountCreate = true)
        if (financeAccountSql16Dev != null) {
            check(accountCreatedInTransaction == null && canCreateExactSql16FinanceAccount(create))
        }

        connection.prepare(
            """
            INSERT INTO finance_account(
                account_id,
                display_name,
                currency_code,
                nature
            ) VALUES (?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, create.accountId.value)
            statement.bindText(2, create.displayName.value)
            statement.bindText(3, create.currency.value)
            statement.bindText(4, create.nature.name)
            statement.step()
        }

        if (create.openingBalanceMinor > 0L) {
            connection.prepare(
                """
                INSERT INTO finance_account_opening(
                    account_id,
                    opening_cause_id,
                    amount_minor
                ) VALUES (?, ?, ?)
                """.trimIndent()
            ).use { statement ->
                statement.bindText(1, create.accountId.value)
                statement.bindText(
                    2,
                    "finance-opening:" + create.accountId.value,
                )
                statement.bindLong(3, create.openingBalanceMinor)
                statement.step()
            }
        }

        connection.execSQL(
            """
            UPDATE finance_state
            SET revision = revision + 1
            WHERE singleton_id = 1
            """.trimIndent()
        )

        if (financeAccountSql16Dev != null) accountCreatedInTransaction = transactionScope.transactionId
        FinanceAccountSnapshot(
            accountId = create.accountId,
            displayName = create.displayName,
            currency = create.currency,
            nature = create.nature,
            openingBalanceMinor = create.openingBalanceMinor,
        )
    }

    private fun recordFinanceEntry(
        record: FinanceEntryRecord,
        transactionScope: RealityTransactionScope,
        transferLeg: Boolean = false,
        commitmentPaymentLeg: Boolean = false,
        protectionLeg: Boolean = false,
        fxLeg:Boolean=false,
    ): FinanceEntrySnapshot = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactExpenseRecord = true, exactTransferRecord = transferLeg,
            exactIncomeRecord = !transferLeg, exactCommitmentPayment = commitmentPaymentLeg, exactProtection=protectionLeg,exactFx=fxLeg)
        if (financeExpenseSql16Dev != null) {
            check(expenseRecordedInTransaction == null && canRecordExactSql16FinanceExpense(record))
        }

        if (financeIncomeSql16Dev != null) {
            check(incomeRecordedInTransaction == null && canRecordExactSql16FinanceIncome(record))
        }

        val account = readFinance().accounts
            .singleOrNull { it.accountId == record.accountId }
            ?: error("Finance entry requires existing account")

        connection.prepare(
            """
            INSERT INTO finance_entry(
                entry_id,
                account_id,
                amount_minor,
                kind,
                currency_code,
                concept,
                category,
                effective_at_epoch_millis,
                recorded_at_epoch_millis,
                provenance_label
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, record.entryId.value)
            statement.bindText(2, record.accountId.value)
            statement.bindLong(3, record.amountMinor)
            statement.bindText(4, record.kind.name)
            statement.bindText(5, account.currency.value)
            statement.bindText(6, record.concept.value)
            statement.bindText(7, record.category.value)
            statement.bindLong(8, record.effectiveAtEpochMillis)
            statement.bindLong(9, record.recordedAtEpochMillis)
            record.provenanceLabel?.let { statement.bindText(10, it) }
                ?: statement.bindNull(10)
            statement.step()
        }

        connection.execSQL(
            """
            UPDATE finance_state
            SET revision = revision + 1
            WHERE singleton_id = 1
            """.trimIndent()
        )

        if (financeExpenseSql16Dev != null) expenseRecordedInTransaction = transactionScope.transactionId
        if (financeIncomeSql16Dev != null) incomeRecordedInTransaction = transactionScope.transactionId
        FinanceEntrySnapshot(
            entryId = record.entryId,
            accountId = record.accountId,
            amountMinor = record.amountMinor,
            kind = record.kind,
            currency = account.currency,
            concept = record.concept,
            category = record.category,
            effectiveAtEpochMillis = record.effectiveAtEpochMillis,
            recordedAtEpochMillis = record.recordedAtEpochMillis,
            provenanceLabel = record.provenanceLabel,
        )
    }


    /** Both ledger entries and their link belong to the caller's Apply transaction. */
    private fun recordFinanceTransfer(
        transfer: FinanceTransferRecord,
        transactionScope: RealityTransactionScope,
    ) = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactTransferRecord = true)
        val exact = financeTransferSql16Dev != null
        if (exact) check(transferRecordedInTransaction == null && canRecordExactSql16FinanceTransfer(transfer))
        val snapshot = readFinance()
        check(transfer.matchesAccounts(snapshot)) { "Transfer accounts must share the declared currency" }

        val debitBalance = Math.subtractExact(
            snapshot.ledgerMinor(transfer.fromAccountId), transfer.amountMinor,
        )
        Math.addExact(snapshot.ledgerMinor(transfer.toAccountId), transfer.amountMinor)
        check(transfer.balanceWarningAccepted ||
            (debitBalance >= 0L && hasConfirmedFinanceOpening(transfer.fromAccountId))
        ) { "Transfer requires explicit acceptance of the source balance warning" }

        val debit = recordFinanceEntry(transfer.entry(FinanceEntryKind.EXPENSE), transactionScope, transferLeg = exact)
        val credit = recordFinanceEntry(transfer.entry(FinanceEntryKind.INCOME), transactionScope, transferLeg = exact)
        connection.prepare(
            """
            INSERT INTO finance_transfer(
                transfer_id, from_account_id, to_account_id, debit_entry_id, credit_entry_id,
                currency_code, amount_minor, effective_at_epoch_millis, recorded_at_epoch_millis
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, transfer.transferId.value)
            statement.bindText(2, transfer.fromAccountId.value)
            statement.bindText(3, transfer.toAccountId.value)
            statement.bindText(4, debit.entryId.value)
            statement.bindText(5, credit.entryId.value)
            statement.bindText(6, transfer.currency.value)
            statement.bindLong(7, transfer.amountMinor)
            statement.bindLong(8, transfer.effectiveAtEpochMillis)
            statement.bindLong(9, transfer.recordedAtEpochMillis)
            statement.step()
        }
        check(connection.prepare("SELECT changes()").use { it.step() && it.getLong(0) == 1L })
        if (exact) transferRecordedInTransaction = transactionScope.transactionId
    }

    private fun hasConfirmedFinanceOpening(accountId: FinanceAccountId): Boolean =
        connection.prepare(
            """
            SELECT 1 FROM finance_opening_confirmation c
            LEFT JOIN finance_account_opening o ON o.account_id = c.account_id
            WHERE c.account_id = ? AND c.confirmation_state = 'CONFIRMED'
              AND c.amount_minor = COALESCE(o.amount_minor, 0)
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, accountId.value)
            statement.step()
        }

    private fun objectiveRevision(): Long = connection.prepare(
        "SELECT revision FROM objective_state WHERE singleton_id = 1"
    ).use { statement ->
        check(statement.step()) { "objective state missing" }
        statement.getLong(0)
    }

    private fun readObjectives(): ObjectiveSnapshot = synchronized(lock) {
        checkOpen()
        val revision = objectiveRevision()
        val details = RealityObjectiveDetails(connection).read().toMutableMap()
        val records = buildList {
            connection.prepare(
                """
                SELECT objective_id, title, detail, status, updated_at_epoch_millis
                FROM objective_record ORDER BY objective_id
                """.trimIndent()
            ).use { statement ->
                while (statement.step()) {
                    val id = ObjectiveId.of(statement.getText(0))
                    add(ObjectiveRecord(
                        id = id,
                        title = ObjectiveTitle.of(statement.getText(1)),
                        detail = ObjectiveDetail.of(statement.getText(2)),
                        status = ObjectiveStatus.valueOf(statement.getText(3)),
                        updatedAtEpochMillis = statement.getLong(4),
                        details = details.remove(id) ?: ObjectiveDetails(),
                    ))
                }
            }
        }
        check(objectiveRevision() == revision) { "Objective state changed during read" }
        check(details.isEmpty()) { "Orphan objective details" }
        ObjectiveSnapshot(revision, records)
    }

    private fun readMatters(): MatterSnapshot = synchronized(lock) {
        checkOpen()
        val revision = connection.prepare(
            "SELECT revision FROM matter_state WHERE singleton_id = 1"
        ).use { statement ->
            check(statement.step()) { "matter state missing" }
            statement.getLong(0)
        }
        val extended = RealityMatterDetails(connection).read()
        val records = buildList {
            connection.prepare(
                """
                SELECT matter_id, title, detail, status, due_at_epoch_millis,
                       updated_at_epoch_millis
                FROM matter_record ORDER BY matter_id
                """.trimIndent()
            ).use { statement ->
                while (statement.step()) {
                    val id = MatterId.of(statement.getText(0))
                    add(MatterRecord(
                        id = id,
                        title = MatterTitle.of(statement.getText(1)),
                        detail = MatterDetail.of(statement.getText(2)),
                        status = MatterStatus.valueOf(statement.getText(3)),
                        dueAtEpochMillis = if (statement.isNull(4)) null else statement.getLong(4),
                        updatedAtEpochMillis = statement.getLong(5),
                        details = extended.remove(id) ?: MatterDetails(),
                    ))
                }
            }
        }
        check(extended.isEmpty()) { "Orphan Matter details" }
        MatterSnapshot(revision, records)
    }

    private fun upsertObjective(
        record: ObjectiveRecord,
        transactionScope: RealityTransactionScope,
    ): ObjectiveRecord = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactObjectiveWrite = true)
        val existing = readObjectives().objectives.firstOrNull { it.id == record.id }
        objectiveCreateSql16Dev?.let {
            it.checkEffect(record, checkNotNull(planningCreateEditedAt))
            if (it.isScoped) it.checkBefore(readObjectives()) else check(existing == null)
            check(planningCreatePromoted && objectiveCreatedInTransaction == null)
        }
        if (existing == record) return@synchronized record
        val previousDetails = existing?.details ?: ObjectiveDetails()
        if (existing != null) {
            require(record.updatedAtEpochMillis > existing.updatedAtEpochMillis) {
                "objective update timestamp must advance"
            }
        }
        require(record.details.retainsHistoryOf(previousDetails)) { "Objective history is append-only" }
        connection.prepare(
            """
            INSERT INTO objective_record(
                objective_id, title, detail, status, updated_at_epoch_millis
            ) VALUES (?, ?, ?, ?, ?)
            ON CONFLICT(objective_id) DO UPDATE SET
                title=excluded.title, detail=excluded.detail,
                status=excluded.status,
                updated_at_epoch_millis=excluded.updated_at_epoch_millis
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, record.id.value)
            statement.bindText(2, record.title.value)
            statement.bindText(3, record.detail.value)
            statement.bindText(4, record.status.name)
            statement.bindLong(5, record.updatedAtEpochMillis)
            statement.step()
        }
        RealityObjectiveDetails(connection).write(record.id, previousDetails, record.details)
        connection.execSQL(
            "UPDATE objective_state SET revision = revision + 1 WHERE singleton_id = 1"
        )
        if (objectiveCreateSql16Dev != null) objectiveCreatedInTransaction = transactionScope.transactionId
        record
    }

    private fun upsertMatter(
        record: MatterRecord,
        transactionScope: RealityTransactionScope,
    ): MatterRecord = synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactMatterWrite = true)
        val existing = readMatters().matters.firstOrNull { it.id == record.id }
        matterCreateSql16Dev?.let {
            it.checkEffect(record, checkNotNull(planningCreateEditedAt))
            if (it.isScoped) it.checkBefore(readMatters()) else check(existing == null)
            check(planningCreatePromoted && matterCreatedInTransaction == null)
        }
        if (existing == record) return@synchronized record
        if (existing != null) {
            require(record.updatedAtEpochMillis > existing.updatedAtEpochMillis) {
                "matter update timestamp must advance"
            }
        }
        connection.prepare(
            """
            INSERT INTO matter_record(
                matter_id, title, detail, status, due_at_epoch_millis,
                updated_at_epoch_millis
            ) VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(matter_id) DO UPDATE SET
                title=excluded.title, detail=excluded.detail,
                status=excluded.status,
                due_at_epoch_millis=excluded.due_at_epoch_millis,
                updated_at_epoch_millis=excluded.updated_at_epoch_millis
            """.trimIndent()
        ).use { statement ->
            statement.bindText(1, record.id.value)
            statement.bindText(2, record.title.value)
            statement.bindText(3, record.detail.value)
            statement.bindText(4, record.status.name)
            record.dueAtEpochMillis?.let { statement.bindLong(5, it) }
                ?: statement.bindNull(5)
            statement.bindLong(6, record.updatedAtEpochMillis)
            statement.step()
        }
        RealityMatterDetails(connection).write(
            record.id, existing?.details ?: MatterDetails(), record.details,
        )
        connection.execSQL(
            "UPDATE matter_state SET revision = revision + 1 WHERE singleton_id = 1"
        )
        if (matterCreateSql16Dev != null) matterCreatedInTransaction = transactionScope.transactionId
        record
    }

    /** Atomic, idempotent internal restore of the two G4 Reality domains.
     * The caller must authenticate and pin the staged archive before invoking.
     * This method deliberately does not modify the old FBS1 wire protocol.
     */
    private fun restoreOrVerifyG4DomainBackup(
        backup: RealityDomainBackupSnapshot,
    ): RealityDomainBackupSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(activeTransactionId == null) {
            "G4 domain restore cannot run in an active Reality transaction"
        }
        check(backup.schemaVersion == SCHEMA_VERSION) { "G4 schema version mismatch" }
        check(backup.objectives.objectives.size <= 100_000 &&
            backup.matters.matters.size <= 100_000
        ) { "G4 backup has too many records" }
        check(backup.objectives.revision >= backup.objectives.objectives.size.toLong() &&
            backup.matters.revision >= backup.matters.matters.size.toLong()
        ) { "G4 owner revision predates record count" }
        check(isCanonicalG4Order(backup.objectives.objectives.map { it.id.value }) &&
            isCanonicalG4Order(backup.matters.matters.map { it.id.value })
        ) { "G4 record order not canonical" }

        val before = inspectForMaintenance()
        check(before.integrityHealthy && before.foreignKeysHealthy) {
            "unhealthy Reality restore target"
        }
        val existing = domainBackup.snapshot()
        if (existing == backup) return@synchronized existing
        check(before.objectiveCount == 0L && before.matterCount == 0L &&
            before.objectiveRevision == 0L && before.matterRevision == 0L
        ) { "nonempty G4 target cannot be replaced" }

        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            for (record in backup.objectives.objectives) {
                connection.prepare(
                    """
                    INSERT INTO objective_record(
                        objective_id, title, detail, status, updated_at_epoch_millis
                    ) VALUES (?, ?, ?, ?, ?)
                    """.trimIndent()
                ).use { statement ->
                    statement.bindText(1, record.id.value)
                    statement.bindText(2, record.title.value)
                    statement.bindText(3, record.detail.value)
                    statement.bindText(4, record.status.name)
                    statement.bindLong(5, record.updatedAtEpochMillis)
                    statement.step()
                }
            }
            val objectiveDetails = RealityObjectiveDetails(connection)
            for (record in backup.objectives.objectives) {
                objectiveDetails.write(record.id, ObjectiveDetails(), record.details)
            }
            for (record in backup.matters.matters) {
                connection.prepare(
                    """
                    INSERT INTO matter_record(
                        matter_id, title, detail, status, due_at_epoch_millis,
                        updated_at_epoch_millis
                    ) VALUES (?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                ).use { statement ->
                    statement.bindText(1, record.id.value)
                    statement.bindText(2, record.title.value)
                    statement.bindText(3, record.detail.value)
                    statement.bindText(4, record.status.name)
                    record.dueAtEpochMillis?.let { statement.bindLong(5, it) }
                        ?: statement.bindNull(5)
                    statement.bindLong(6, record.updatedAtEpochMillis)
                    statement.step()
                }
            }
            val matterDetails = RealityMatterDetails(connection)
            for (record in backup.matters.matters) {
                matterDetails.write(record.id, MatterDetails(), record.details)
            }
            connection.prepare(
                "UPDATE objective_state SET revision = ? WHERE singleton_id = 1"
            ).use { statement ->
                statement.bindLong(1, backup.objectives.revision)
                statement.step()
            }
            connection.prepare(
                "UPDATE matter_state SET revision = ? WHERE singleton_id = 1"
            ).use { statement ->
                statement.bindLong(1, backup.matters.revision)
                statement.step()
            }
            connection.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }
        val after = inspectForMaintenance()
        check(after.integrityHealthy && after.foreignKeysHealthy &&
            domainBackup.snapshot() == backup
        ) { "G4 domain exact restore verification failed" }
        domainBackup.snapshot()
    } }

    /** Direct SQL snapshot under the SAME Reality mutex as legacy and G4. */
    private fun readPlanningSnapshot(): RealityPlanningBackupSnapshot = synchronized(lock) {
        checkOpen()
        check(isPlanningBackupSchemaMounted()) {
            "Planning snapshot available only in isolated Reality8/Finance9 staging"
        }
        fun revision(table: String): Long =
            connection.prepare("SELECT revision FROM $table WHERE singleton_id=1").use { st ->
                check(st.step()) { "planning owner revision row missing" }
                st.getLong(0)
            }
        val rules = buildList {
            connection.prepare("""
                SELECT rule_id,title,zone_id,anchor_local_date,anchor_local_time,
                    recurrence,enabled,linked_matter_id,updated_at_epoch_millis
                FROM reminder_rule ORDER BY rule_id COLLATE BINARY
            """.trimIndent()).use { st ->
                while (st.step()) {
                    val enabled = st.getLong(6)
                    check(enabled in 0L..1L)
                    add(ReminderRule(
                        ReminderRuleId.of(st.getText(0)), st.getText(1), st.getText(2),
                        LocalDate.parse(st.getText(3)), LocalTime.parse(st.getText(4)),
                        ReminderRecurrence.valueOf(st.getText(5)), enabled == 1L,
                        if (st.isNull(7)) null else st.getText(7), st.getLong(8),
                    ))
                }
            }
        }
        val occurrences = buildList {
            connection.prepare("""
                SELECT occurrence_id,rule_id,due_at_epoch_millis,status,
                    acknowledged_at_epoch_millis,updated_at_epoch_millis
                FROM reminder_occurrence ORDER BY occurrence_id COLLATE BINARY
            """.trimIndent()).use { st ->
                while (st.step()) {
                    add(ReminderOccurrence(
                        ReminderOccurrenceId.of(st.getText(0)), ReminderRuleId.of(st.getText(1)),
                        st.getLong(2), ReminderOccurrenceStatus.valueOf(st.getText(3)),
                        if (st.isNull(4)) null else st.getLong(4), st.getLong(5),
                    ))
                }
            }
        }
        val items = buildList {
            connection.prepare("""
                SELECT item_id,title,period,due_local_date,status,expected_amount_minor,
                    currency_code,payment_confirmed_at_epoch_millis,updated_at_epoch_millis
                FROM monthly_plan_item ORDER BY item_id COLLATE BINARY
            """.trimIndent()).use { st ->
                while (st.step()) {
                    add(MonthlyPlanItem(
                        MonthlyPlanItemId.of(st.getText(0)), st.getText(1),
                        YearMonth.parse(st.getText(2)), LocalDate.parse(st.getText(3)),
                        MonthlyPlanItemStatus.valueOf(st.getText(4)),
                        if (st.isNull(5)) null else st.getLong(5),
                        if (st.isNull(6)) null else st.getText(6),
                        if (st.isNull(7)) null else st.getLong(7), st.getLong(8),
                    ))
                }
            }
        }
        RealityPlanningBackupSnapshot(
            PLANNING_SCHEMA_VERSION,
            ReminderSnapshot(revision("reminder_state"), rules, occurrences),
            MonthlyPlanSnapshot(revision("monthly_plan_state"), items),
        )
    }

    /**
     * STAGED-ONLY atomic create. This does NOT substitute for AtomicApply:
     * no user-facing actor, receipt, Review, or catalog operation is exposed.
     * BEGIN IMMEDIATE precedes all revision reads; complete PLN1 size and
     * FK validation happens before COMMIT, with whole-transaction rollback.
     */
    /**
     * N032 staged-only caller still opens/closes its own transaction and must
     * reject nesting within an Apply transaction. N033A shares the SQL+PLN1
     * validator below without crossing transaction boundaries.
     */
    private fun insertPlanningStage8(
        command: RealityPlanningStageInsert,
    ): RealityPlanningBackupSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Planning insert requires an explicit isolated schema8 stage"
        }
        check(activeTransactionId == null) {
            "Planning insert cannot nest inside AtomicApply"
        }
        require(command.expectedOwnerRevision in 0 until Long.MAX_VALUE) {
            "Planning owner CAS revision cannot be negative or overflow"
        }
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            val after = insertPlanningWithinCurrentTransaction(command)
            connection.execSQL("COMMIT TRANSACTION")
            after
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }
    } }

    /**
     * N033A INTERNAL ONLY: writes under the SAME Reality8 transaction as the
     * durable Apply attempt/receipt; never begins, commits or rolls back SQL.
     * The transactionScope lease must be the exact object from the active run.
     */
    private fun insertPlanningDuringApply(
        command: RealityPlanningStageInsert,
        transactionScope: RealityTransactionScope,
    ): RealityPlanningBackupSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope, exactReminderWrite = command is RealityPlanningStageInsert.Rule)
        check(activeApplyScope === transactionScope) {
            "Planning Apply transaction scope lease is stale"
        }
        reminderSql16Dev?.let {
            check(reminderInTransaction == null)
            val rule = command as RealityPlanningStageInsert.Rule
            it.checkChange(S4W03ReminderChange.Create(rule.record), rule.expectedOwnerRevision)
            it.checkBefore(readPlanningSnapshot().reminders) { id -> readMatters().matters.any { m -> m.id.value == id } }
        }
        val after = insertPlanningWithinCurrentTransaction(command)
        reminderSql16Dev?.let { it.checkAfter(after.reminders); reminderInTransaction = transactionScope.transactionId }
        after
    } }

    /** SQL mutation + complete precommit owner/FK/PLN1 checks; caller owns transaction. */
    private fun insertPlanningWithinCurrentTransaction(
        command: RealityPlanningStageInsert,
    ): RealityPlanningBackupSnapshot {
        checkOpen()
        check(isPlanningBackupSchemaMounted()) {
            "Planning Apply insert requires admitted Reality8/Finance9"
        }
        require(command.expectedOwnerRevision in 0 until Long.MAX_VALUE) {
            "Planning owner CAS revision cannot be negative or overflow"
        }
        val before = readPlanningSnapshot()
        val stateTable = when (command) {
            is RealityPlanningStageInsert.Rule -> {
                check(before.reminders.revision == command.expectedOwnerRevision) {
                    "stale Reminder owner revision"
                }
                check(before.reminders.rules.none { it.id == command.record.id }) {
                    "duplicate Reminder rule ID"
                }
                val rule = command.record
                connection.prepare("""
                    INSERT INTO reminder_rule(
                        rule_id,title,zone_id,anchor_local_date,anchor_local_time,
                        recurrence,enabled,linked_matter_id,updated_at_epoch_millis
                    ) VALUES (?,?,?,?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1, rule.id.value)
                    st.bindText(2, rule.title)
                    st.bindText(3, rule.zoneId)
                    st.bindText(4, rule.anchorLocalDate.toString())
                    st.bindText(5, rule.anchorLocalTime.toString())
                    st.bindText(6, rule.recurrence.name)
                    st.bindLong(7, if (rule.enabled) 1L else 0L)
                    rule.linkedMatterId?.let { st.bindText(8, it) } ?: st.bindNull(8)
                    st.bindLong(9, rule.updatedAtEpochMillis)
                    st.step()
                }
                "reminder_state"
            }
            is RealityPlanningStageInsert.Occurrence -> {
                check(before.reminders.revision == command.expectedOwnerRevision) {
                    "stale Reminder owner revision"
                }
                check(before.reminders.occurrences.none { it.id == command.record.id }) {
                    "duplicate Reminder occurrence ID"
                }
                check(before.reminders.rules.any { it.id == command.record.ruleId }) {
                    "Reminder occurrence requires a canonical source rule"
                }
                val occurrence = command.record
                connection.prepare("""
                    INSERT INTO reminder_occurrence(
                        occurrence_id,rule_id,due_at_epoch_millis,status,
                        acknowledged_at_epoch_millis,updated_at_epoch_millis
                    ) VALUES (?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1, occurrence.id.value)
                    st.bindText(2, occurrence.ruleId.value)
                    st.bindLong(3, occurrence.dueAtEpochMillis)
                    st.bindText(4, occurrence.status.name)
                    occurrence.acknowledgedAtEpochMillis?.let {
                        st.bindLong(5, it)
                    } ?: st.bindNull(5)
                    st.bindLong(6, occurrence.updatedAtEpochMillis)
                    st.step()
                }
                "reminder_state"
            }
            is RealityPlanningStageInsert.MonthlyItem -> {
                check(before.monthlyPlan.revision == command.expectedOwnerRevision) {
                    "stale MonthlyPlan owner revision"
                }
                check(before.monthlyPlan.items.none { it.id == command.record.id }) {
                    "duplicate MonthlyPlan item ID"
                }
                val item = command.record
                connection.prepare("""
                    INSERT INTO monthly_plan_item(
                        item_id,title,period,due_local_date,status,
                        expected_amount_minor,currency_code,
                        payment_confirmed_at_epoch_millis,updated_at_epoch_millis
                    ) VALUES (?,?,?,?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1, item.id.value)
                    st.bindText(2, item.title)
                    st.bindText(3, item.period.toString())
                    st.bindText(4, item.dueDate.toString())
                    st.bindText(5, item.status.name)
                    item.expectedAmountMinor?.let { st.bindLong(6, it) } ?: st.bindNull(6)
                    item.currencyCode?.let { st.bindText(7, it) } ?: st.bindNull(7)
                    item.paymentConfirmedAtEpochMillis?.let {
                        st.bindLong(8, it)
                    } ?: st.bindNull(8)
                    st.bindLong(9, item.updatedAtEpochMillis)
                    st.step()
                }
                "monthly_plan_state"
            }
        }
        // Only the two closed, hard-coded table names selected above.
        connection.prepare(
            "UPDATE $stateTable SET revision=revision+1 " +
                "WHERE singleton_id=1 AND revision=?"
        ).use { st ->
            st.bindLong(1, command.expectedOwnerRevision)
            st.step()
        }
        connection.prepare("SELECT changes()").use { st ->
            check(st.step() && st.getLong(0) == 1L) {
                "Planning CAS update missed the expected owner revision"
            }
        }
        // Read AFTER SQL but BEFORE COMMIT. Constructor validates full
        // canonical PLN1 budget and all owner rows; failure ROLLBACKs.
        val after = readPlanningSnapshot()
        check(readForeignKeysHealthy()) { "Planning stage has broken foreign keys" }
        check(
            if (stateTable == "reminder_state") {
                after.reminders.revision == before.reminders.revision + 1 &&
                    after.monthlyPlan == before.monthlyPlan
            } else {
                after.monthlyPlan.revision == before.monthlyPlan.revision + 1 &&
                    after.reminders == before.reminders
            }
        ) { "Planning write changed another owner or missed revision" }
        return after
    }

    /** W03-D1 one-owner atomic mutation within the PREPARED Apply SQL lease. */
    private sealed interface ReviewedReminderMutation {
        val expectedRevision: Long

        data class Update(
            val original: ReminderRule,
            val revised: ReminderRule,
            override val expectedRevision: Long,
        ) : ReviewedReminderMutation

        data class Cancel(
            val original: ReminderRule,
            val cancelledAt: Long,
            override val expectedRevision: Long,
        ) : ReviewedReminderMutation

        data class Attend(
            val acknowledged: ReminderOccurrence,
            override val expectedRevision: Long,
        ) : ReviewedReminderMutation
    }

    private fun reviewedReminderMutation(
        change: ReviewedReminderMutation,
        scope: RealityTransactionScope,
    ): ReminderSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        requireActiveScope(scope, exactReminderWrite = true)
        check(activeApplyScope === scope) { "Reminder mutation needs exact active Apply SQL lease" }
        reminderSql16Dev?.let {
            check(reminderInTransaction == null)
            val intentChange = when (change) {
                is ReviewedReminderMutation.Update -> S4W03ReminderChange.Update(change.original, change.revised)
                is ReviewedReminderMutation.Cancel -> S4W03ReminderChange.Cancel(change.original, change.cancelledAt)
                is ReviewedReminderMutation.Attend -> S4W03ReminderChange.Attend(change.acknowledged)
            }
            it.checkChange(intentChange, change.expectedRevision)
            it.checkBefore(readPlanningSnapshot().reminders) { id -> readMatters().matters.any { m -> m.id.value == id } }
        }
        check(isPlanningBackupSchemaMounted()) {
            "Reminder mutation requires admitted Reality8/Finance9"
        }
        check(change.expectedRevision in 0 until Long.MAX_VALUE)
        val before = readPlanningSnapshot()
        val original = before.reminders
        check(original.revision == change.expectedRevision) { "stale Reminder mutation CAS" }

        val expected: ReminderSnapshot = when (change) {
            is ReviewedReminderMutation.Update -> {
                val previous = change.original
                val revised = change.revised
                check(previous.id == revised.id && revised != previous &&
                    revised.updatedAtEpochMillis > previous.updatedAtEpochMillis &&
                    original.rules.singleOrNull { it.id == previous.id } == previous
                ) { "Reminder update source changed" }
                connection.prepare("""
                    UPDATE reminder_rule SET title=?,zone_id=?,anchor_local_date=?,
                        anchor_local_time=?,recurrence=?,enabled=?,linked_matter_id=?,
                        updated_at_epoch_millis=?
                    WHERE rule_id=? AND updated_at_epoch_millis=?
                """.trimIndent()).use { st ->
                    st.bindText(1, revised.title)
                    st.bindText(2, revised.zoneId)
                    st.bindText(3, revised.anchorLocalDate.toString())
                    st.bindText(4, revised.anchorLocalTime.toString())
                    st.bindText(5, revised.recurrence.name)
                    st.bindLong(6, if (revised.enabled) 1L else 0L)
                    revised.linkedMatterId?.let { st.bindText(7, it) } ?: st.bindNull(7)
                    st.bindLong(8, revised.updatedAtEpochMillis)
                    st.bindText(9, revised.id.value)
                    st.bindLong(10, previous.updatedAtEpochMillis)
                    st.step()
                }
                original.copy(
                    revision = original.revision + 1L,
                    rules = original.rules.map { if (it.id == previous.id) revised else it },
                )
            }
            is ReviewedReminderMutation.Cancel -> {
                val previous = change.original
                check(previous.enabled &&
                    change.cancelledAt > previous.updatedAtEpochMillis &&
                    original.rules.singleOrNull { it.id == previous.id } == previous
                ) { "Reminder cancel source changed" }
                connection.prepare("""
                    UPDATE reminder_rule SET enabled=0,updated_at_epoch_millis=?
                    WHERE rule_id=? AND enabled=1 AND updated_at_epoch_millis=?
                """.trimIndent()).use { st ->
                    st.bindLong(1, change.cancelledAt)
                    st.bindText(2, previous.id.value)
                    st.bindLong(3, previous.updatedAtEpochMillis)
                    st.step()
                }
                original.copy(
                    revision = original.revision + 1L,
                    rules = original.rules.map {
                        if (it.id == previous.id) it.copy(enabled = false,
                            updatedAtEpochMillis = change.cancelledAt) else it
                    },
                )
            }
            is ReviewedReminderMutation.Attend -> {
                val acknowledged = change.acknowledged
                check(S4W03ReminderIntent(original.revision,
                    S4W03ReminderChange.Attend(acknowledged)).validOn(original)
                ) { "Reminder ATTEND is not exact pending civil occurrence" }
                val was = original.occurrences.singleOrNull { it.id == acknowledged.id }
                if (was == null) {
                    connection.prepare("""
                        INSERT INTO reminder_occurrence(
                            occurrence_id,rule_id,due_at_epoch_millis,status,
                            acknowledged_at_epoch_millis,updated_at_epoch_millis
                        ) VALUES (?,?,?,?,?,?)
                    """.trimIndent()).use { st ->
                        st.bindText(1, acknowledged.id.value)
                        st.bindText(2, acknowledged.ruleId.value)
                        st.bindLong(3, acknowledged.dueAtEpochMillis)
                        st.bindText(4, acknowledged.status.name)
                        st.bindLong(5, requireNotNull(acknowledged.acknowledgedAtEpochMillis))
                        st.bindLong(6, acknowledged.updatedAtEpochMillis)
                        st.step()
                    }
                } else {
                    connection.prepare("""
                        UPDATE reminder_occurrence SET status='ACKNOWLEDGED',
                            acknowledged_at_epoch_millis=?,updated_at_epoch_millis=?
                        WHERE occurrence_id=? AND rule_id=? AND due_at_epoch_millis=?
                            AND status='PENDING' AND acknowledged_at_epoch_millis IS NULL
                    """.trimIndent()).use { st ->
                        st.bindLong(1, requireNotNull(acknowledged.acknowledgedAtEpochMillis))
                        st.bindLong(2, acknowledged.updatedAtEpochMillis)
                        st.bindText(3, acknowledged.id.value)
                        st.bindText(4, acknowledged.ruleId.value)
                        st.bindLong(5, acknowledged.dueAtEpochMillis)
                        st.step()
                    }
                }
                original.copy(
                    revision = original.revision + 1L,
                    occurrences = (
                        original.occurrences.filterNot { it.id == acknowledged.id } + acknowledged
                    ).sortedBy { it.id.value },
                )
            }
        }
        connection.prepare("SELECT changes()").use { st ->
            check(st.step() && st.getLong(0) == 1L) {
                "Reminder mutation must affect exactly one owner row"
            }
        }
        connection.prepare("""
            UPDATE reminder_state SET revision=revision+1
            WHERE singleton_id=1 AND revision=?
        """.trimIndent()).use { st ->
            st.bindLong(1, change.expectedRevision)
            st.step()
        }
        connection.prepare("SELECT changes()").use { st ->
            check(st.step() && st.getLong(0) == 1L) { "Reminder revision CAS failed" }
        }
        val after = readPlanningSnapshot()
        check(after.reminders == expected && after.monthlyPlan == before.monthlyPlan) {
            "Reminder mutation affected wrong owner or result"
        }
        check(readForeignKeysHealthy()) { "Reminder mutation broke FK" }
        reminderSql16Dev?.let { it.checkAfter(after.reminders); reminderInTransaction = scope.transactionId }
        after.reminders
    } }

    /**
     * N033C3 INTERNAL ONLY. Requires the exact active Apply SQL lease and
     * material gate. It does not begin or commit a separate transaction.
     */
    private fun cancelPlanningDuringApply(
        command: RealityPlanningApplyCancel,
        transactionScope: RealityTransactionScope,
    ): RealityPlanningBackupSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        requireActiveScope(transactionScope)
        check(activeApplyScope === transactionScope) {
            "Undo cancellation transaction scope is stale"
        }
        cancelPlanningWithinCurrentTransaction(command)
    } }

    /** Change only one canonical owner row + revision; preserve all history. */
    private fun cancelPlanningWithinCurrentTransaction(
        command: RealityPlanningApplyCancel,
    ): RealityPlanningBackupSnapshot {
        checkOpen()
        check(planningStage8 && readSchemaVersion() == PLANNING_SCHEMA_VERSION) {
            "Undo cancellation requires isolated Reality schema8"
        }
        require(command.expectedOwnerRevision in 0 until Long.MAX_VALUE)
        val before = readPlanningSnapshot()
        val stateTable = when (command) {
            is RealityPlanningApplyCancel.Rule -> {
                val original = command.original
                check(before.reminders.revision == command.expectedOwnerRevision) {
                    "stale Reminder undo owner revision"
                }
                check(original.enabled && original.linkedMatterId == null &&
                    before.reminders.rules.singleOrNull { it.id == original.id } == original &&
                    before.reminders.occurrences.none { it.ruleId == original.id }
                ) { "Reminder undo original changed or has dependent occurrences" }
                check(command.cancelledAtEpochMillis > original.updatedAtEpochMillis) {
                    "Reminder undo cancellation timestamp must advance"
                }
                connection.prepare("""
                    UPDATE reminder_rule SET enabled=0, updated_at_epoch_millis=?
                    WHERE rule_id=? AND enabled=1 AND updated_at_epoch_millis=?
                """.trimIndent()).use { st ->
                    st.bindLong(1, command.cancelledAtEpochMillis)
                    st.bindText(2, original.id.value)
                    st.bindLong(3, original.updatedAtEpochMillis)
                    st.step()
                }
                "reminder_state"
            }
            is RealityPlanningApplyCancel.MonthlyItem -> {
                val original = command.original
                check(before.monthlyPlan.revision == command.expectedOwnerRevision) {
                    "stale MonthlyPlan undo owner revision"
                }
                check(original.status == MonthlyPlanItemStatus.PLANNED &&
                    original.paymentConfirmedAtEpochMillis == null &&
                    before.monthlyPlan.items.singleOrNull { it.id == original.id } == original
                ) { "MonthlyPlan undo original changed, canceled or paid" }
                check(command.cancelledAtEpochMillis > original.updatedAtEpochMillis) {
                    "MonthlyPlan undo cancellation timestamp must advance"
                }
                connection.prepare("""
                    UPDATE monthly_plan_item SET status='CANCELLED',
                        updated_at_epoch_millis=?
                    WHERE item_id=? AND status='PLANNED'
                        AND payment_confirmed_at_epoch_millis IS NULL
                        AND updated_at_epoch_millis=?
                """.trimIndent()).use { st ->
                    st.bindLong(1, command.cancelledAtEpochMillis)
                    st.bindText(2, original.id.value)
                    st.bindLong(3, original.updatedAtEpochMillis)
                    st.step()
                }
                "monthly_plan_state"
            }
        }
        connection.prepare("SELECT changes()").use { st ->
            check(st.step() && st.getLong(0) == 1L) {
                "Undo owner conditional UPDATE did not affect exactly one row"
            }
        }
        connection.prepare(
            "UPDATE $stateTable SET revision=revision+1 " +
                "WHERE singleton_id=1 AND revision=?"
        ).use { st ->
            st.bindLong(1, command.expectedOwnerRevision)
            st.step()
        }
        connection.prepare("SELECT changes()").use { st ->
            check(st.step() && st.getLong(0) == 1L) {
                "Undo owner revision CAS failed"
            }
        }
        val after = readPlanningSnapshot()  // PLN1, owner rows and FK validation pre-COMMIT
        check(readForeignKeysHealthy()) { "Undo cancellation broke foreign keys" }
        when (command) {
            is RealityPlanningApplyCancel.Rule -> {
                val expected = before.reminders.copy(
                    revision = before.reminders.revision + 1,
                    rules = before.reminders.rules.map { original ->
                        if (original.id == command.original.id)
                            original.copy(enabled = false,
                                updatedAtEpochMillis = command.cancelledAtEpochMillis)
                        else original
                    },
                )
                check(after.reminders == expected &&
                    after.monthlyPlan == before.monthlyPlan
                ) { "Undo cancellation modified another Planning owner" }
            }
            is RealityPlanningApplyCancel.MonthlyItem -> {
                val expected = before.monthlyPlan.copy(
                    revision = before.monthlyPlan.revision + 1,
                    items = before.monthlyPlan.items.map { original ->
                        if (original.id == command.original.id)
                            original.copy(status = MonthlyPlanItemStatus.CANCELLED,
                                updatedAtEpochMillis = command.cancelledAtEpochMillis)
                        else original
                    },
                )
                check(after.monthlyPlan == expected &&
                    after.reminders == before.reminders
                ) { "Undo cancellation modified another Planning owner" }
            }
        }
        return after
    }

    /** Private stage-only port, always invoked AFTER an authenticated archive pin. */
    private fun restoreOrVerifyPlanningStage8(
        backup: RealityPlanningBackupSnapshot,
    ): RealityPlanningBackupSnapshot = withMaterialAdmission { synchronized(lock) {
        checkOpen()
        check(isPlanningBackupSchemaMounted()) {
            "Planning restore requires isolated Reality8/Finance9 staged graph"
        }
        check(activeTransactionId == null) { "Planning stage restore inside active Apply" }
        backup.requireRestorable() // wire size, row limits, revisions, FK intent, order
        val existing = readPlanningSnapshot()
        if (existing == backup) return@synchronized existing
        check(existing.isFresh) { "foreign or nonfresh Planning owner cannot be overwritten" }
        val before = inspectForMaintenance()
        check(before.integrityHealthy && before.foreignKeysHealthy) {
            "unhealthy Reality staged target"
        }
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        try {
            for (rule in backup.reminders.rules) {
                connection.prepare("""
                    INSERT INTO reminder_rule(rule_id,title,zone_id,anchor_local_date,
                        anchor_local_time,recurrence,enabled,linked_matter_id,updated_at_epoch_millis)
                    VALUES(?,?,?,?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1,rule.id.value)
                    st.bindText(2,rule.title)
                    st.bindText(3,rule.zoneId)
                    st.bindText(4,rule.anchorLocalDate.toString())
                    st.bindText(5,rule.anchorLocalTime.toString())
                    st.bindText(6,rule.recurrence.name)
                    st.bindLong(7,if(rule.enabled) 1L else 0L)
                    rule.linkedMatterId?.let { st.bindText(8,it) } ?: st.bindNull(8)
                    st.bindLong(9,rule.updatedAtEpochMillis)
                    st.step()
                }
            }
            for (occ in backup.reminders.occurrences) {
                connection.prepare("""
                    INSERT INTO reminder_occurrence(occurrence_id,rule_id,due_at_epoch_millis,
                        status,acknowledged_at_epoch_millis,updated_at_epoch_millis)
                    VALUES(?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1,occ.id.value)
                    st.bindText(2,occ.ruleId.value)
                    st.bindLong(3,occ.dueAtEpochMillis)
                    st.bindText(4,occ.status.name)
                    occ.acknowledgedAtEpochMillis?.let { st.bindLong(5,it) } ?: st.bindNull(5)
                    st.bindLong(6,occ.updatedAtEpochMillis)
                    st.step()
                }
            }
            for (item in backup.monthlyPlan.items) {
                connection.prepare("""
                    INSERT INTO monthly_plan_item(item_id,title,period,due_local_date,status,
                        expected_amount_minor,currency_code,payment_confirmed_at_epoch_millis,
                        updated_at_epoch_millis)
                    VALUES(?,?,?,?,?,?,?,?,?)
                """.trimIndent()).use { st ->
                    st.bindText(1,item.id.value)
                    st.bindText(2,item.title)
                    st.bindText(3,item.period.toString())
                    st.bindText(4,item.dueDate.toString())
                    st.bindText(5,item.status.name)
                    item.expectedAmountMinor?.let { st.bindLong(6,it) } ?: st.bindNull(6)
                    item.currencyCode?.let { st.bindText(7,it) } ?: st.bindNull(7)
                    item.paymentConfirmedAtEpochMillis?.let { st.bindLong(8,it) } ?: st.bindNull(8)
                    st.bindLong(9,item.updatedAtEpochMillis)
                    st.step()
                }
            }
            connection.prepare("UPDATE reminder_state SET revision=? WHERE singleton_id=1").use {
                it.bindLong(1,backup.reminders.revision)
                it.step()
            }
            connection.prepare("UPDATE monthly_plan_state SET revision=? WHERE singleton_id=1").use {
                it.bindLong(1,backup.monthlyPlan.revision)
                it.step()
            }
            connection.execSQL("COMMIT TRANSACTION")
        } catch (failure: Throwable) {
            runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
            throw failure
        }
        check(readIntegrityCheck()=="ok" && readForeignKeysHealthy() &&
            readPlanningSnapshot()==backup) { "Planning stage restore failed exact verification" }
        readPlanningSnapshot()
    } }

    /** SQLite BINARY comparison is unsigned UTF-8, not UTF-16 String ordering. */
    private fun isCanonicalG4Order(ids: List<String>): Boolean =
        ids.zipWithNext().all { (left, right) ->
            val a = left.toByteArray(Charsets.UTF_8)
            val b = right.toByteArray(Charsets.UTF_8)
            val n = minOf(a.size, b.size)
            var i = 0
            while (i < n && a[i] == b[i]) i++
            if (i == n) a.size < b.size
            else (a[i].toInt() and 255) < (b[i].toInt() and 255)
        }

    /** The unchanged FBS1 format CANNOT carry Objective/Matter data. */
    private fun requireLegacyDomainEmpty() {
        if (planningStage8) {
            check(readPlanningSnapshot().isFresh) {
                "FBS1/legacy Reality backup cannot represent Planning rows"
            }
        }
        val inspection = inspectForMaintenance()
        check(inspection.objectiveCount == 0L && inspection.matterCount == 0L &&
            inspection.objectiveRevision == 0L && inspection.matterRevision == 0L) {
            "legacy Reality/FBS1 backup cannot represent G4 rows"
        }
    }

    private fun readSemanticMigrationSnapshot(
        allowG4: Boolean = false,
    ): RealitySemanticMigrationData =
        synchronized(lock) {
            checkOpen()
            if (!allowG4) requireLegacyDomainEmpty()
            val profile = readProfile()
            val finance = readFinance()
            RealitySemanticMigrationData(
                declaredDisplayName = profile.displayName?.value,
                accounts =
                    finance.accounts.map { account ->
                        RealityMigrationAccount(
                            accountId = account.accountId.value,
                            displayName = account.displayName.value,
                            currencyCode = account.currency.value,
                            nature = account.nature.name,
                            openingBalanceMinor = account.openingBalanceMinor,
                        )
                    },
                entries =
                    finance.entries.map { entry ->
                        RealityMigrationEntry(
                            entryId = entry.entryId.value,
                            accountId = entry.accountId.value,
                            amountMinor = entry.amountMinor,
                            kind = entry.kind.name,
                            concept = entry.concept.value,
                            category = entry.category.value,
                            effectiveAtEpochMillis = entry.effectiveAtEpochMillis,
                            recordedAtEpochMillis = entry.recordedAtEpochMillis,
                            provenanceLabel = entry.provenanceLabel,
                        )
                    },
            )
        }

    private fun importFreshSemanticMigration(
        data: RealitySemanticMigrationData,
    ): RealitySemanticMigrationData =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(activeTransactionId == null) {
                "semantic migration cannot run inside an active Reality transaction"
            }

            val before = inspectForMaintenance()
            check(before.integrityHealthy && before.foreignKeysHealthy) {
                "Reality target must be healthy before semantic migration"
            }
            check(before.freshForSemanticMigration) {
                "Reality target must be fresh before semantic migration"
            }

            val accountById = data.accounts.associateBy { it.accountId }

            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                data.declaredDisplayName?.let { displayName ->
                    connection.prepare(
                        """
                        UPDATE profile_state
                        SET display_name = ?,
                            provenance = ?,
                            revision = 1
                        WHERE singleton_id = 1
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, displayName)
                        statement.bindText(2, ProfileFieldProvenance.DECLARED_BY_USER.name)
                        statement.step()
                    }
                }

                data.accounts.forEach { account ->
                    connection.prepare(
                        """
                        INSERT INTO finance_account(
                            account_id,
                            display_name,
                            currency_code,
                            nature
                        ) VALUES (?, ?, ?, ?)
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, account.accountId)
                        statement.bindText(2, account.displayName)
                        statement.bindText(3, account.currencyCode)
                        statement.bindText(4, account.nature)
                        statement.step()
                    }

                    if (account.openingBalanceMinor > 0L) {
                        connection.prepare(
                            """
                            INSERT INTO finance_account_opening(
                                account_id,
                                opening_cause_id,
                                amount_minor
                            ) VALUES (?, ?, ?)
                            """.trimIndent()
                        ).use { statement ->
                            statement.bindText(1, account.accountId)
                            statement.bindText(
                                2,
                                "migration-opening:" + account.accountId,
                            )
                            statement.bindLong(3, account.openingBalanceMinor)
                            statement.step()
                        }
                    }
                }

                data.entries.forEach { entry ->
                    val account =
                        checkNotNull(accountById[entry.accountId]) {
                            "migration finance entry references missing account"
                        }
                    connection.prepare(
                        """
                        INSERT INTO finance_entry(
                            entry_id,
                            account_id,
                            amount_minor,
                            kind,
                            currency_code,
                            concept,
                            category,
                            effective_at_epoch_millis,
                            recorded_at_epoch_millis,
                            provenance_label
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, entry.entryId)
                        statement.bindText(2, entry.accountId)
                        statement.bindLong(3, entry.amountMinor)
                        statement.bindText(4, entry.kind)
                        statement.bindText(5, account.currencyCode)
                        statement.bindText(6, entry.concept)
                        statement.bindText(7, entry.category)
                        statement.bindLong(8, entry.effectiveAtEpochMillis)
                        statement.bindLong(9, entry.recordedAtEpochMillis)
                        entry.provenanceLabel
                            ?.let { statement.bindText(10, it) }
                            ?: statement.bindNull(10)
                        statement.step()
                    }
                }

                if (data.accounts.isNotEmpty() || data.entries.isNotEmpty()) {
                    connection.execSQL(
                        """
                        UPDATE finance_state
                        SET revision = 1
                        WHERE singleton_id = 1
                        """.trimIndent()
                    )
                }

                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }

            val after = inspectForMaintenance()
            check(after.integrityHealthy && after.foreignKeysHealthy) {
                "Reality target failed post-migration integrity checks"
            }
            readSemanticMigrationSnapshot()
        } }


    private fun readBackupSnapshot(
        allowG4: Boolean = false,
    ): RealityBackupSnapshot =
        synchronized(lock) {
            checkOpen()
            if (!allowG4) requireLegacyDomainEmpty()
            val profile = readProfile()
            val finance = readFinance()
            val receipts =
                buildList {
                    connection.prepare(
                        """
                        SELECT r.receipt_id,
                               r.transaction_id,
                               r.plan_fingerprint,
                               r.commit_recorded_at_epoch_millis
                        FROM execution_receipt r
                        JOIN apply_attempt a
                          ON a.transaction_id = r.transaction_id
                         AND a.plan_fingerprint = r.plan_fingerprint
                        WHERE a.state = 'COMMITTED'
                        ORDER BY r.transaction_id
                        """.trimIndent()
                    ).use { statement ->
                        while (statement.step()) {
                            add(
                                RealityCommittedReceiptBackup(
                                    receiptId = statement.getText(0),
                                    transactionId = statement.getText(1),
                                    planFingerprint = statement.getText(2),
                                    commitRecordedAtEpochMillis = if (statement.isNull(3)) null else statement.getLong(3),
                                )
                            )
                        }
                    }
                }
            RealityBackupSnapshot(
                schemaVersion = LEGACY_BACKUP_SCHEMA_VERSION,
                profileRevision = profile.revision,
                financeRevision = finance.revision,
                domain = readSemanticMigrationSnapshot(allowG4 = allowG4),
                committedReceipts = receipts,
            )
        }

    private fun restoreOrVerifyBackup(
        snapshot: RealityBackupSnapshot,
    ): RealityBackupSnapshot =
        withMaterialAdmission { synchronized(lock) {
            checkOpen()
            check(activeTransactionId == null) {
                "backup restore cannot run inside an active Reality transaction"
            }
            check(snapshot.schemaVersion == LEGACY_BACKUP_SCHEMA_VERSION) {
                "Reality backup schema requires explicit migration"
            }

            val current = readBackupSnapshot()
            if (current == snapshot) {
                return@synchronized current
            }

            val before = inspectForMaintenance()
            check(before.integrityHealthy && before.foreignKeysHealthy) {
                "Reality restore target must be healthy"
            }
            check(before.freshForSemanticMigration) {
                "Reality restore target must be fresh or exactly match the backup"
            }

            val accountById = snapshot.domain.accounts.associateBy { it.accountId }
            connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
            try {
                connection.prepare(
                    """
                    UPDATE profile_state
                    SET display_name = ?,
                        provenance = ?,
                        revision = ?
                    WHERE singleton_id = 1
                    """.trimIndent()
                ).use { statement ->
                    val displayName = snapshot.domain.declaredDisplayName
                    statement.bindText(1, displayName ?: "")
                    statement.bindText(
                        2,
                        if (displayName == null) "" else ProfileFieldProvenance.DECLARED_BY_USER.name,
                    )
                    statement.bindLong(3, snapshot.profileRevision)
                    statement.step()
                }

                snapshot.domain.accounts.forEach { account ->
                    connection.prepare(
                        """
                        INSERT INTO finance_account(
                            account_id, display_name, currency_code, nature
                        ) VALUES (?, ?, ?, ?)
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, account.accountId)
                        statement.bindText(2, account.displayName)
                        statement.bindText(3, account.currencyCode)
                        statement.bindText(4, account.nature)
                        statement.step()
                    }
                    if (account.openingBalanceMinor > 0L) {
                        connection.prepare(
                            """
                            INSERT INTO finance_account_opening(
                                account_id, opening_cause_id, amount_minor
                            ) VALUES (?, ?, ?)
                            """.trimIndent()
                        ).use { statement ->
                            statement.bindText(1, account.accountId)
                            statement.bindText(2, "backup-opening:" + account.accountId)
                            statement.bindLong(3, account.openingBalanceMinor)
                            statement.step()
                        }
                    }
                }

                snapshot.domain.entries.forEach { entry ->
                    val account =
                        checkNotNull(accountById[entry.accountId]) {
                            "backup finance entry references missing account"
                        }
                    connection.prepare(
                        """
                        INSERT INTO finance_entry(
                            entry_id, account_id, amount_minor, kind, currency_code,
                            concept, category, effective_at_epoch_millis,
                            recorded_at_epoch_millis, provenance_label
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, entry.entryId)
                        statement.bindText(2, entry.accountId)
                        statement.bindLong(3, entry.amountMinor)
                        statement.bindText(4, entry.kind)
                        statement.bindText(5, account.currencyCode)
                        statement.bindText(6, entry.concept)
                        statement.bindText(7, entry.category)
                        statement.bindLong(8, entry.effectiveAtEpochMillis)
                        statement.bindLong(9, entry.recordedAtEpochMillis)
                        entry.provenanceLabel?.let { statement.bindText(10, it) }
                            ?: statement.bindNull(10)
                        statement.step()
                    }
                }
                connection.prepare(
                    "UPDATE finance_state SET revision = ? WHERE singleton_id = 1"
                ).use { statement ->
                    statement.bindLong(1, snapshot.financeRevision)
                    statement.step()
                }

                snapshot.committedReceipts.forEach { receipt ->
                    connection.prepare(
                        """
                        INSERT INTO apply_attempt(
                            transaction_id, plan_fingerprint, state
                        ) VALUES (?, ?, 'COMMITTED')
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, receipt.transactionId)
                        statement.bindText(2, receipt.planFingerprint)
                        statement.step()
                    }
                    connection.prepare(
                        """
                        INSERT INTO execution_receipt(
                            receipt_id, transaction_id, plan_fingerprint,
                            commit_recorded_at_epoch_millis
                        ) VALUES (?, ?, ?, ?)
                        """.trimIndent()
                    ).use { statement ->
                        statement.bindText(1, receipt.receiptId)
                        statement.bindText(2, receipt.transactionId)
                        statement.bindText(3, receipt.planFingerprint)
                        receipt.commitRecordedAtEpochMillis?.let { statement.bindLong(4, it) }
                            ?: statement.bindNull(4)
                        statement.step()
                    }
                }

                connection.execSQL("COMMIT TRANSACTION")
            } catch (failure: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TRANSACTION") }
                throw failure
            }

            val afterInspection = inspectForMaintenance()
            check(afterInspection.integrityHealthy && afterInspection.foreignKeysHealthy) {
                "Reality restore target failed integrity checks"
            }
            check(afterInspection.outboxEffectCount == 0L) {
                "Reality restore must not recreate Class D Outbox effects"
            }
            val restored = readBackupSnapshot()
            check(restored == snapshot) {
                "Reality restore semantic verification failed"
            }
            restored
        } }

    private fun requireActiveScope(scope: RealityTransactionScope, exactObjectiveWrite: Boolean = false,
        exactMatterWrite: Boolean = false, exactReminderWrite: Boolean = false, exactBudgetSet: Boolean = false, exactAccountCreate: Boolean = false,
        exactExpenseRecord: Boolean = false, exactTransferRecord: Boolean = false, exactIncomeRecord: Boolean = false, exactSmartCompra: Boolean = false, exactCommitment: Boolean = false, exactCommitmentPayment: Boolean = false, exactProtection:Boolean=false, exactCredit:Boolean=false, exactFx:Boolean=false, exactHouseholdNeeds: Boolean = false,
    ) {
        check(objectiveCreateSql16Dev?.writable != false && matterCreateSql16Dev?.writable != false && financeAccountSql16Dev?.writable != false && financeExpenseSql16Dev?.writable != false &&
            financeTransferSql16Dev?.writable != false && financeIncomeSql16Dev?.writable != false &&
            householdNeedsSql16Dev?.writable != false && smartCompraSql16Dev?.writable != false && financeBudgetSql16Dev?.writable != false && financeCommitmentSql16Dev?.writable != false && financeCommitmentPaymentSql16Dev?.writable != false && financeProtectionSql16Dev?.writable != false && financeCreditSql16Dev?.writable != false && financeFxSql16Dev?.writable != false) { "Receipt-only admission" }
        if (exactWriteSql16) {
            val isOwnerWrite = when {
                householdNeedsSql16Dev != null -> exactHouseholdNeeds
                smartCompraSql16Dev != null -> exactSmartCompra
                objectiveCreateSql16Dev != null -> exactObjectiveWrite
                matterCreateSql16Dev != null -> exactMatterWrite
                reminderSql16Dev != null -> exactReminderWrite
                financeAccountSql16Dev != null -> exactAccountCreate
                financeTransferSql16Dev != null -> exactTransferRecord
                financeExpenseSql16Dev != null -> exactExpenseRecord
                financeIncomeSql16Dev != null -> exactIncomeRecord
                financeCommitmentSql16Dev != null -> exactCommitment
                financeCommitmentPaymentSql16Dev != null -> exactCommitmentPayment
                financeProtectionSql16Dev != null -> exactProtection
                financeCreditSql16Dev != null -> exactCredit
                financeFxSql16Dev != null -> exactFx
                else -> exactBudgetSet
            }
            check(isOwnerWrite && planningCreatePromoted && planningCreateAttempt?.transactionId == scope.transactionId)
        }
        val sqliteScope = scope as? SqliteRealityTransactionScope
            ?: error("Reality write requires RealityStore transaction scope")
        check(sqliteScope.owner === this) {
            "Reality transaction scope belongs to another store"
        }
        check(activeTransactionId == sqliteScope.transactionId &&
            ((w06AtomicDev == null && reminderSql16Dev == null && !financeBudgetWriteSql16 && financeAccountSql16Dev == null &&
                financeExpenseSql16Dev == null && financeTransferSql16Dev == null &&
                financeIncomeSql16Dev == null && smartCompraSql16Dev == null && householdNeedsSql16Dev == null && financeCommitmentSql16Dev == null && financeCommitmentPaymentSql16Dev == null && financeProtectionSql16Dev == null && financeCreditSql16Dev == null && financeFxSql16Dev == null) || activeApplyScope === sqliteScope)) {
            "Reality transaction identity mismatch"
        }
    }

    private fun checkOpen() {
        check(!closed && !w06Poisoned && !planningCreatePoisoned) { "RealityStore is closed or transaction is quarantined" }
    }

    private class SqliteRealityTransactionScope(
        override val transactionId: TransactionId,
        val owner: RealityStore,
    ) : RealityTransactionScope

    companion object {
        private fun openHouseholdActiveRead(file: Path): SQLiteConnection =
            BundledSQLiteDriver().open(
                file.toAbsolutePath().normalize().toString(),
                SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW,
            ).trackBundledResources()

        /** WAL-aware domain preflight before companion stores are opened. */
        fun requireHealthyHousehold10ActiveDev(file: Path) {
            openHouseholdActiveRead(file).use { db ->
                db.execSQL("PRAGMA foreign_keys = ON")
                Household10RowsSql.checkSchema(db)
                Household10RowsSql.checkIntegrity(db)
                readValidatedHousehold10Rows(db)
            }
        }

        /** WAL-aware SQL13 active preflight; never use immutable=1 on the live generation. */
        fun requireHealthyHousehold13ActiveDev(file: Path) {
            openHouseholdActiveRead(file).use { db ->
                db.execSQL("PRAGMA foreign_keys = ON")
                RealityHousehold13CompensationRowsPort.captureConnection(db)
            }
        }

        fun requireHealthyHousehold12ActiveDev(file: Path) {
            openHouseholdActiveRead(file).use { db ->
                db.execSQL("PRAGMA foreign_keys = ON")
                RealityHousehold12PurchaseRowsPort.readTrustedTwelveConnection(db)
            }
        }

        private fun readValidatedHousehold10Rows(db: SQLiteConnection): RealityHousehold10Rows {
            // Reject invalid UTF-8 before SQLite's text conversion can replace it.
            db.prepare("""
                SELECT length(CAST(need_id AS BLOB)),length(CAST(name AS BLOB)),
                    CAST(need_id AS BLOB),CAST(name AS BLOB)
                FROM household_need LIMIT 8193
            """.trimIndent()).use { stmt ->
                val decoder = Charsets.UTF_8.newDecoder()
                var count = 0
                while (stmt.step()) {
                    check(++count <= 8192 && stmt.getLong(0) in 1L..384L && stmt.getLong(1) in 1L..480L) {
                        "Household10 SQL rows exceed their bounds"
                    }
                    decoder.decode(java.nio.ByteBuffer.wrap(stmt.getBlob(2)))
                    decoder.decode(java.nio.ByteBuffer.wrap(stmt.getBlob(3)))
                }
            }
            return Household10RowsSql.readRows(db)
        }

        const val SCHEMA_VERSION: Int = 7
        const val PLANNING_SCHEMA_VERSION: Int = 8
        const val LEGACY_BACKUP_SCHEMA_VERSION: Int = 5
    }
}

internal fun SQLiteConnection.trackBundledResources(): SQLiteConnection {
    val native = this
    val lifetime = ConnectionResourceLifetime(native::close)
    return object : SQLiteConnection by native {
        override fun prepare(sql: String): SQLiteStatement {
            val resource = lifetime.track { native.prepare(sql) }
            return object : SQLiteStatement by resource.value {
                override fun close() = resource.close()
            }
        }

        override fun close() {
            try {
                lifetime.close()
            } catch (failure: Throwable) {
                throw StoreCloseUnverified(failure, this)
            }
        }
    }
}
