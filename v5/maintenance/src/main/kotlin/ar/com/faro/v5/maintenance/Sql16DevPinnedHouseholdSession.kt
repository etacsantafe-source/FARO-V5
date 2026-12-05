package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import java.util.concurrent.atomic.AtomicBoolean
import java.nio.file.Path

/** Thread-confined, read-only handoff. No connection, path, write gate or Apply port escapes. */
internal interface Sql16DevPinnedHouseholdSession {
    fun snapshotKitchen(): Household16KitchenBackupRows
    fun snapshotPlanning(): RealityHousehold16PlanningSnapshot
}

/** Internal Finance owner read witness, never a public issuer or a Kitchen conversion. */
internal class Sql16DevFinanceProjectionTicket(
    val operation: MaintenanceOperationId,
    val pointer: ActiveGenerationPointer,
    val seal: String,
    val pin: String,
    val principalHash: String,
    val hostEpoch: String,
    val selection: W08BalanceProjection.Selection,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
) {
    private val rejected = AtomicBoolean(false)

    init {
        val hex64 = Regex("[a-f0-9]{64}")
        require(hex64.matches(seal) && hex64.matches(pin) && hex64.matches(principalHash))
        require(hostEpoch.length in 1..160 && hostEpoch == hostEpoch.trim() && hostEpoch.none(Char::isISOControl))
        require(selection.account != null && issuedAtMs >= 0 && expiresAtMs > issuedAtMs &&
            expiresAtMs - issuedAtMs <= 60_000L)
    }

    fun admitted(current: Sql16DevFinanceProjectionTicket?, now: Long): Boolean {
        if (current !== this || now !in issuedAtMs until expiresAtMs) rejected.set(true)
        return !rejected.get()
    }
}

internal fun <T> useSql16DevPinnedHouseholdStores(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    block: (Sql16DevPinnedHouseholdSession) -> T,
): T = useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, live ->
    val scope = object : Sql16DevPinnedHouseholdSession {
        override fun snapshotKitchen(): Household16KitchenBackupRows {
            live()
            return reality.snapshotActiveHousehold16KitchenForTrustedHost().also { live() }
        }
        override fun snapshotPlanning(): RealityHousehold16PlanningSnapshot {
            live()
            return reality.snapshotActiveHousehold16PlanningForTrustedHost().also { live() }
        }
    }
    block(scope)
}

/** A Kitchen scope never exposes this separate typed Finance projection. */
internal fun useSql16DevPinnedFinanceProjection(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    ticket: Sql16DevFinanceProjectionTicket,
    request: RealityW08ProjectionReadPort.Request,
    currentFinanceRead: () -> Boolean,
): W08BalanceProjection.Result? =
    useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, live ->
        live()
        check(request.selection == ticket.selection && currentFinanceRead())
        reality.snapshotPinnedSql16FinanceProjectionDevOnly(
            ticket.pointer.generationId.value, ticket.pointer.sequence, request, currentFinanceRead,
        ).also { live() }
    }

private fun <T> useSql16DevPinnedReadStores(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    read: (RealityStore, () -> Unit) -> T,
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
        fun requireLive() {
            check(Thread.currentThread() === thread && live) { "Pinned read session expired or on another thread" }
            requireFresh()
        }
        return read(reality, ::requireLive).also { requireLive() }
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
