package ar.com.faro.v5.maintenance

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import ar.com.faro.v5.evidence.CommercialEvidence2DevReadScopeOwner
import ar.com.faro.v5.evidence.CommercialEvidenceStagedTypedPortabilityPort
import ar.com.faro.v5.evidence.CommercialEvidenceStagedTypedPortabilitySnapshot
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.evidence.SealedCommercialEvidence2SnapshotReader
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.household.spi.Household10DevReadScopeOwner
import ar.com.faro.v5.owner.household.spi.HouseholdNeedsSnapshot
import java.time.LocalDate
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
    val productWindow: Sql16DevSyntheticEnrollment.ProductFinanceWindow? = null,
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

/** One observation only; neither a selected-account ticket nor a reusable public grant. */
internal class Sql16DevProductFinanceInventoryTicket(
    val operation: MaintenanceOperationId, val pointer: ActiveGenerationPointer,
    val seal: String, val pin: String, val principalHash: String, val hostEpoch: String,
    val asOf: Long, val expiresAt: Long,
) {
    private val rejected = AtomicBoolean(false)
    private val used = AtomicBoolean(false)
    init {
        val hex64 = Regex("[a-f0-9]{64}")
        require(hex64.matches(seal) && hex64.matches(pin) && hex64.matches(principalHash))
        require(hostEpoch.length in 1..160 && hostEpoch == hostEpoch.trim() && hostEpoch.none(Char::isISOControl))
        require(asOf >= 0L && expiresAt == Math.addExact(asOf, 30_000L))
    }
    fun admitted(current: Sql16DevProductFinanceInventoryTicket?, now: Long): Boolean {
        if (current !== this || now !in asOf until expiresAt) rejected.set(true)
        return !rejected.get()
    }
    fun begin(current: Sql16DevProductFinanceInventoryTicket?, now: Long): Boolean {
        if (!admitted(current, now) || !used.compareAndSet(false, true)) {
            rejected.set(true)
            return false
        }
        return true
    }
    fun reject() { rejected.set(true) }
}

internal fun useSql16DevPinnedProductFinanceInventory(
    directory: Path, gate: SingleProcessMaterialWriteGate, requireFresh: () -> Unit,
    requireAdmission: () -> Unit, quarantine: (Throwable) -> Unit,
    ticket: Sql16DevProductFinanceInventoryTicket, zone: java.time.ZoneId,
    current: () -> Boolean,
): ar.com.faro.v5.store.reality.RealityProductFinanceInventory? =
    useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, _, live ->
        live()
        check(current())
        reality.snapshotPinnedSql16ProductFinanceInventoryDevOnly(
            ticket.pointer.generationId.value, ticket.pointer.sequence, zone, ticket.asOf, current,
        ).also { live() }
    }

/** Independent one-observation currency ticket: neither inventory nor account grants can enter. */
internal class Sql16DevProductFinanceDashboardTicket(
    val operation: MaintenanceOperationId, val pointer: ActiveGenerationPointer,
    val seal: String, val pin: String, val principalHash: String, val hostEpoch: String,
    val currency: ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode,
    val zone: java.time.ZoneId, val asOf: Long, val expiresAt: Long,
) {
    private val rejected = AtomicBoolean(false)
    private val used = AtomicBoolean(false)
    init {
        val hex64 = Regex("[a-f0-9]{64}")
        require(hex64.matches(seal) && hex64.matches(pin) && hex64.matches(principalHash))
        require(hostEpoch.length in 1..160 && hostEpoch == hostEpoch.trim() && hostEpoch.none(Char::isISOControl))
        require(currency.value in setOf("ARS","USD") && asOf >= 0 && expiresAt == Math.addExact(asOf,30_000L))
    }
    fun admitted(current: Sql16DevProductFinanceDashboardTicket?, now: Long): Boolean {
        if (current !== this || now !in asOf until expiresAt) rejected.set(true)
        return !rejected.get()
    }
    fun begin(current: Sql16DevProductFinanceDashboardTicket?, now: Long): Boolean {
        if (!admitted(current,now) || !used.compareAndSet(false,true)) {
            rejected.set(true)
            return false
        }
        return true
    }
    fun reject() { rejected.set(true) }
}

internal fun useSql16DevPinnedProductFinanceDashboard(
    directory: Path, gate: SingleProcessMaterialWriteGate, requireFresh: () -> Unit,
    requireAdmission: () -> Unit, quarantine: (Throwable) -> Unit,
    ticket: Sql16DevProductFinanceDashboardTicket, current: () -> Boolean,
): ar.com.faro.v5.store.reality.RealityProductFinanceDashboard? =
    useSql16DevPinnedReadStores(directory,gate,requireFresh,requireAdmission,quarantine) { reality,_,live ->
        live()
        check(current())
        reality.snapshotPinnedSql16ProductFinanceDashboardDevOnly(ticket.pointer.generationId.value,
            ticket.pointer.sequence,ticket.currency,ticket.zone,ticket.asOf,current).also { live() }
    }

/** Join identity alone confers neither of the independent owner decisions. */
internal class Sql16DevCommerceReadContext(
    val operation: MaintenanceOperationId,
    val pointer: ActiveGenerationPointer,
    val seal: String,
    val pin: String,
    val principal: String,
    val hostEpoch: String,
    val issuedAtMs: Long,
    val expiresAtMs: Long,
) {
    init {
        val hex64 = Regex("[a-f0-9]{64}")
        require(hex64.matches(seal) && hex64.matches(pin) && hex64.matches(principal))
        require(hostEpoch.isNotBlank() && hostEpoch.length <= 160 && hostEpoch == hostEpoch.trim() &&
            hostEpoch.none(Char::isISOControl))
        require(issuedAtMs >= 0 && expiresAtMs > issuedAtMs && expiresAtMs - issuedAtMs <= 60_000L)
    }
}

internal sealed class Sql16DevCommerceReadTicket(val context: Sql16DevCommerceReadContext) {
    private val rejected = AtomicBoolean(false)
    fun admitted(current: Sql16DevCommerceReadTicket?, now: Long): Boolean {
        if (current !== this || now !in context.issuedAtMs until context.expiresAtMs) rejected.set(true)
        return !rejected.get()
    }

    class Need(context: Sql16DevCommerceReadContext, val id: HouseholdNeedId) : Sql16DevCommerceReadTicket(context)
    class Product(context: Sql16DevCommerceReadContext, val key: CommercialProductKey) : Sql16DevCommerceReadTicket(context)
}

internal data class Sql16DevSelectedCommerceRead(
    val pointer: ActiveGenerationPointer,
    val householdRevision: Long,
    val need: HouseholdNeed,
    val evidence: CommercialEvidenceStagedTypedPortabilitySnapshot,
    val comparison: ar.com.faro.v5.evidence.CommercialTypedPriceComparisonResult? = null,
)

internal fun <T> useSql16DevPinnedHouseholdStores(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    block: (Sql16DevPinnedHouseholdSession) -> T,
): T = useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, _, live ->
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
    useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, _, live ->
        live()
        check(request.selection == ticket.selection && currentFinanceRead())
        val generation = ticket.pointer.generationId.value
        val sequence = ticket.pointer.sequence
        val window = ticket.productWindow
        val answer = if (window == null) {
            reality.snapshotPinnedSql16FinanceProjectionDevOnly(generation, sequence, request, currentFinanceRead)
        } else {
            reality.snapshotPinnedSql16ProductFinanceWindowDevOnly(
                generation, sequence, request, window.offset, currentFinanceRead,
            )
        }
        answer.also { live() }
    }

internal fun useSql16DevPinnedSelectedCommerce(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    needTicket: Sql16DevCommerceReadTicket.Need,
    productTicket: Sql16DevCommerceReadTicket.Product,
    householdCurrent: () -> Boolean,
    evidenceCurrent: () -> Boolean,
    comparisonAsOf: Long? = null,
): Sql16DevSelectedCommerceRead? =
    useSql16DevPinnedReadStores(directory, gate, requireFresh, requireAdmission, quarantine) { reality, evidenceDb, live ->
        val ctx = needTicket.context
        check(ctx === productTicket.context)
        live()
        evidenceDb.execSQL("PRAGMA query_only=ON")
        val generation = ctx.pointer.generationId.value
        val sequence = ctx.pointer.sequence
        val householdIdentity = Household10DevReadScopeOwner.Identity(ctx.principal, generation, sequence, ctx.hostEpoch)
        val evidenceIdentity = CommercialEvidence2DevReadScopeOwner.Identity(ctx.principal, generation, sequence, ctx.hostEpoch)
        fun selectedNeed(): HouseholdNeedsSnapshot? {
            live()
            val rows = reality.snapshotPinnedSql16SelectedNeedDevOnly(needTicket.id, householdCurrent) ?: return null
            val n = rows.needs.single()
            val need = HouseholdNeed(
                HouseholdNeedId(n.id), HouseholdNeedName(n.name), HouseholdNeedQuantity(n.quantityThousandths.toLong(),
                    HouseholdNeedUnit.valueOf(n.unit)), HouseholdNeedPriority.valueOf(n.priority),
                HouseholdNeedStatus.valueOf(n.status), n.revision, n.dueEpochDay?.let(LocalDate::ofEpochDay),
            )
            return HouseholdNeedsSnapshot(rows.revision, listOf(need))
        }
        fun selectedEvidence(): CommercialEvidenceStagedTypedPortabilitySnapshot? {
            live()
            return SealedCommercialEvidence2SnapshotReader.readPinnedActiveSelectionForTrustedOwner(
                evidenceDb, productTicket.key, evidenceCurrent,
            )
        }
        var issuedNeed: HouseholdNeedsSnapshot? = null
        var issuedEvidence: CommercialEvidenceStagedTypedPortabilitySnapshot? = null
        Household10DevReadScopeOwner(ctx.principal, generation, sequence, ctx.hostEpoch,
            { householdIdentity.takeIf { householdCurrent() } }, householdCurrent,
            { selectedNeed().also { if (issuedNeed == null) issuedNeed = it } },
        ).use { household ->
            CommercialEvidence2DevReadScopeOwner(ctx.principal, generation, sequence, ctx.hostEpoch,
                { evidenceIdentity.takeIf { evidenceCurrent() } }, evidenceCurrent,
                CommercialEvidenceStagedTypedPortabilityPort {
                    checkNotNull(selectedEvidence()).also { if (issuedEvidence == null) issuedEvidence = it }
                },
            ).use { commercial ->
                val h = household.issueAfterTrustedOwnerDecision(needTicket.id, householdCurrent)
                    ?: return@useSql16DevPinnedReadStores null
                val c = commercial.issueAfterTrustedOwnerDecision(productTicket.key, evidenceCurrent)
                    ?: return@useSql16DevPinnedReadStores null
                fun admitted(): Boolean = household.admitted(needTicket.id, h) && commercial.admitted(productTicket.key, c)
                if (!admitted()) return@useSql16DevPinnedReadStores null
                val need = selectedNeed() ?: return@useSql16DevPinnedReadStores null
                val evidence = selectedEvidence() ?: return@useSql16DevPinnedReadStores null
                if (need != issuedNeed || evidence != issuedEvidence || !admitted())
                    return@useSql16DevPinnedReadStores null
                val comparison = comparisonAsOf?.let { cut ->
                    live()
                    val projected = SealedCommercialEvidence2SnapshotReader.comparePinnedActiveForTrustedOwner(
                        evidenceDb, productTicket.key, cut, 7L * 24 * 60 * 60 * 1000,
                        { admitted() },
                    ) ?: return@useSql16DevPinnedReadStores null
                    if (projected.sourceWatermark != evidence.sourceWatermark || !admitted())
                        return@useSql16DevPinnedReadStores null
                    projected
                }
                live()
                if (!admitted()) return@useSql16DevPinnedReadStores null
                Sql16DevSelectedCommerceRead(ctx.pointer, need.revision, need.needs.single(), evidence, comparison)
            }
        }
    }

private fun <T> useSql16DevPinnedReadStores(
    directory: Path,
    gate: SingleProcessMaterialWriteGate,
    requireFresh: () -> Unit,
    requireAdmission: () -> Unit,
    quarantine: (Throwable) -> Unit,
    read: (RealityStore, SQLiteConnection, () -> Unit) -> T,
): T {
    val opened = mutableListOf<AutoCloseable>()
    var primary: Throwable? = null
    val thread = Thread.currentThread()
    var live = true
    try {
        val driver = BundledSQLiteDriver()
        var typedEvidenceDb: SQLiteConnection? = null
        for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot { it == GenerationStoreFiles.REALITY }) {
            requireAdmission()
            val db = driver.open(directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW)
            opened.add(db)
            if (name == GenerationStoreFiles.COMMERCIAL_EVIDENCE) typedEvidenceDb = db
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
        return read(reality, checkNotNull(typedEvidenceDb), ::requireLive).also { requireLive() }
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
