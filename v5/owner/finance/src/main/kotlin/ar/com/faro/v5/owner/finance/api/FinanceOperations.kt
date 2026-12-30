package ar.com.faro.v5.owner.finance.api

import ar.com.faro.v5.kernel.contracts.CapabilityId
import ar.com.faro.v5.kernel.contracts.ExecutorId
import ar.com.faro.v5.kernel.contracts.OperationId

object FinanceOperations {
    val CAPABILITY_ID = CapabilityId("N-025")
    val EXECUTOR_ID = ExecutorId("finance")
    val BUDGET_READ = OperationId("finance.budget.read")
    val BUDGET_SET = OperationId("finance.budget.set")
    val BUDGET_CLEAR = OperationId("finance.budget.clear")
    val RECONCILIATION_READ = OperationId("finance.reconciliation.read")
    val SAVINGS_FLOOR_READ = OperationId("finance.savings_floor.read")
    val SAVINGS_FLOOR_SET = OperationId("finance.savings_floor.set")
    val SAVINGS_FLOOR_CLEAR = OperationId("finance.savings_floor.clear")
    val SAFE_CAPACITY_READ = OperationId("finance.safe_capacity.read")
    val RESERVATION_CREATE = OperationId("finance.reservation.create")
    val RESERVATION_RELEASE = OperationId("finance.reservation.release")
    val RESERVATION_APPLY = OperationId("finance.reservation.apply")
    val PROTECTION_MUTATIONS = setOf(SAVINGS_FLOOR_SET,SAVINGS_FLOOR_CLEAR,RESERVATION_CREATE,RESERVATION_RELEASE,RESERVATION_APPLY)
    val CREDIT_LINE_CREATE = OperationId("finance.credit_line.create")
    val FINANCED_PURCHASE_RECORD = OperationId("finance.financed_purchase.record")
    val CREDIT_MUTATIONS = setOf(CREDIT_LINE_CREATE,FINANCED_PURCHASE_RECORD)
    val SNAPSHOT_READ = OperationId("finance.snapshot.read")
    val ACCOUNT_CREATE = OperationId("finance.account.create")
    val ENTRY_RECORD = OperationId("finance.entry.record")
    val DEBT_PAYMENT_RECORD = OperationId("finance.debt.payment.record")
    val PLAN_ITEM_EXECUTE = OperationId("finance.plan_item.execute")
    val DEBT_CREATE = OperationId("finance.debt.create")
    val SCHEDULE_READ = OperationId("finance.schedule.read")
    val SCHEDULE_UPDATE = OperationId("finance.schedule.update")
    val SCHEDULE_SET_ACTIVE = OperationId("finance.schedule.set_active")
    val SCHEDULE_DELETE = OperationId("finance.schedule.delete")
    val PLAN_ITEM_CANCEL = OperationId("finance.plan_item.cancel")
    val SCHEDULE_CREATE = OperationId("finance.schedule.create")
    val PLAN_ITEM_CREATE = OperationId("finance.plan_item.create")
    val FX_TRANSFER_RECORD = OperationId("finance.fx_transfer.record")
    val TRANSFER_RECORD = OperationId("finance.transfer.record")

    val ACTIVE_W01_ADDITIONAL_REVIEW = setOf(
        TRANSFER_RECORD, DEBT_CREATE, SCHEDULE_CREATE, PLAN_ITEM_CREATE,
        DEBT_PAYMENT_RECORD, PLAN_ITEM_EXECUTE, SCHEDULE_UPDATE, SCHEDULE_SET_ACTIVE,
        SCHEDULE_DELETE, PLAN_ITEM_CANCEL, BUDGET_SET, BUDGET_CLEAR,
    )
}
