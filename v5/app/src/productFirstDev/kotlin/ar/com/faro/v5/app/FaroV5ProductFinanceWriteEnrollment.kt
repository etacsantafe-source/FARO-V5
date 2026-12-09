package ar.com.faro.v5.app

import android.content.Context
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment

/** Technical enrollment only. No write owner, business operation, receipt or raw store is exposed. */
internal object FaroV5ProductFinanceWriteEnrollment {
    const val ROOT = Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_ROOT
    const val RECORD = "faro-p004c1-finance-write-installation-v1.witness"

    fun prepareFromExplicitDevGesture(context: Context, live: () -> Boolean): Boolean =
        FaroV5ProductFinanceSyntheticRead.checkWriteSeed(context, live, prepare = true)

    /** Read-only: cannot create a missing root, install a key or reseal a partial installation. */
    fun verifyExisting(context: Context, live: () -> Boolean): Boolean =
        FaroV5ProductFinanceSyntheticRead.checkWriteSeed(context, live, prepare = false)
}
