package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import java.nio.file.Path

/** Thread-confined, read-only handoff. No connection, path, write gate or Apply port escapes. */
internal interface Sql16DevPinnedHouseholdSession {
    fun snapshotKitchen(): Household16KitchenBackupRows
    fun snapshotPlanning(): RealityHousehold16PlanningSnapshot
}

internal fun <T> useSql16DevPinnedHouseholdStores(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    block: (Sql16DevPinnedHouseholdSession) -> T,
): T {
    val opened = mutableListOf<AutoCloseable>()
    var primary: Throwable? = null
    val thread = Thread.currentThread()
    var live = true
    try {
        val driver = BundledSQLiteDriver()
        for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot { it == GenerationStoreFiles.REALITY }) {
            requireAdmission()
            val db = driver.open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW)
            opened.add(db)
            Sql16DevOfflineStageValidation.requireHealthyDatabase(
                db, Sql16DevOfflineStageValidation.expectedVersion(name, target = true),
            )
        }
        requireFresh()
        val reality = try {
            RealityStore(
                directory.resolve(GenerationStoreFiles.REALITY).toString(),
                planningStage8 = true,
                materialWriteGate = gate,
                householdActive16DevReadOnly = { requireAdmission(); true },
            )
        } catch (failure: Throwable) {
            // RealityStore attaches any failed constructor cleanup to the original failure.
            if (failure.suppressed.isNotEmpty()) {
                quarantineWithPrimaryDevOnly(failure, failure, quarantine)
            }
            throw failure
        }
        opened.add(reality)
        val inspection = reality.maintenance.inspect()
        check(inspection.schemaVersion == 16 && inspection.integrityHealthy && inspection.foreignKeysHealthy) {
            "Pinned DEV Household Reality16 failed its integrity checks"
        }
        requireFresh()
        val scope = object : Sql16DevPinnedHouseholdSession {
            override fun snapshotKitchen(): Household16KitchenBackupRows {
                check(Thread.currentThread() === thread) { "Pinned Household session belongs to its owner thread" }
                check(live) { "Pinned Household session expired" }
                requireFresh()
                return reality.snapshotActiveHousehold16KitchenForTrustedHost().also { requireFresh() }
            }
            override fun snapshotPlanning(): RealityHousehold16PlanningSnapshot {
                check(Thread.currentThread() === thread && live)
                requireFresh()
                return reality.snapshotActiveHousehold16PlanningForTrustedHost().also { requireFresh() }
            }
        }
        return block(scope).also { requireFresh() }
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        live = false
        closePinnedHouseholdStoresDevOnly(opened, primary, quarantine)
    }
}

private fun quarantineWithPrimaryDevOnly(
    cause: Throwable,
    primary: Throwable,
    quarantine: (Throwable) -> Unit,
) {
    try {
        quarantine(cause)
    } catch (failure: Throwable) {
        if (failure !== primary) primary.addSuppressed(failure)
    }
}

internal fun closePinnedHouseholdStoresDevOnly(
    opened: List<AutoCloseable>,
    primary: Throwable?,
    quarantine: (Throwable) -> Unit,
) {
    var firstCloseFailure: Throwable? = null
    for (store in opened.asReversed()) {
        try {
            store.close()
        } catch (failure: Throwable) {
            if (firstCloseFailure == null) {
                firstCloseFailure = failure
            } else if (firstCloseFailure !== failure) {
                firstCloseFailure.addSuppressed(failure)
            }
        }
    }
    firstCloseFailure?.let { failure ->
        val report = primary ?: failure
        if (failure !== report) report.addSuppressed(failure)
        quarantineWithPrimaryDevOnly(failure, report, quarantine)
        if (primary == null) throw failure
    }
}
