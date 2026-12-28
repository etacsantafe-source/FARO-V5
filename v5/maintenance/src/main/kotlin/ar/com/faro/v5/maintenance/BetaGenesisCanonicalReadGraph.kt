package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.store.reality.RealitySmartCompraReadSnapshot
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductQuery
import ar.com.faro.v5.store.reality.RealityBetaFinanceProductReadSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceSnapshot
import ar.com.faro.v5.owner.objectives.api.ObjectiveSnapshot
import ar.com.faro.v5.owner.matters.api.MatterSnapshot
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot
import ar.com.faro.v5.workspace.BetaWorkspaceSelectedReadback
import ar.com.faro.v5.kernel.contracts.ConversationId
import java.nio.file.Path

/** Only the original material custodian can construct this lease-local borrow.
 * No handle/path/authority escapes through the public read API. */
internal class BetaGenesisReadMaterialScope(
    internal val directory: Path,
    internal val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val fence: () -> Unit,
    internal val quarantine: (Throwable) -> Unit,
) {
    private val thread = Thread.currentThread()
    private var live = true
    private var used = false
    fun requireLive() { check(live && Thread.currentThread() === thread); fence() }
    fun claimGraph() { requireLive(); check(!used); used = true }
    fun invalidate() { check(Thread.currentThread() === thread); live = false }
}

enum class BetaGenesisReadScope {
    WORKSPACE_READ, FINANCE_LEDGER_READ, HOUSEHOLD_PLANNING_READ, OBJECTIVE_READ, MATTER_READ, SMARTCOMPRA_PRODUCT_READ, FINANCE_PRODUCT_READ, KITCHEN_PRODUCT_READ
}

sealed interface BetaGenesisReadResult<out T> {
    data class Available<T>(val value: T) : BetaGenesisReadResult<T>
    data object Denied : BetaGenesisReadResult<Nothing>
    data object Unavailable : BetaGenesisReadResult<Nothing>
}

/** Exactly one Reality16 and one Workspace4 plus the three other existing stores.
 * Fixed typed readers only; no writable ports, callbacks or generic SQL in the public API. */
internal object BetaGenesisCanonicalReadGraph {
    internal enum class Edge { OPENED_ALL, BEFORE_QUERY, AFTER_QUERY, BEFORE_CLOSE }

    internal class Readers(val workspace: () -> WorkspaceRevisionSnapshot,
        val selectedReadback: (ConversationId,Long) -> BetaWorkspaceSelectedReadback?, val finance: () -> FinanceSnapshot,
        val household: () -> RealityHousehold16PlanningSnapshot, val objectives: () -> ObjectiveSnapshot,
        val matters: () -> MatterSnapshot, val smartCompra: () -> RealitySmartCompraReadSnapshot,
        val financeProduct: (RealityBetaFinanceProductQuery) -> RealityBetaFinanceProductReadSnapshot,
        val kitchenProduct: () -> RealityHousehold16PlanningSnapshot)

    internal fun <T> read(material: BetaGenesisReadMaterialScope, scope: BetaGenesisReadScope, requireAuthorized: () -> Unit,
        fault: (Edge) -> Unit = {}, block: (Readers) -> T): T {
        material.claimGraph()
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        var live = true
        fun fence() { check(live); material.requireLive() }
        fun authorized() { fence(); requireAuthorized() }
        fun <R> opened(factory: () -> R): R where R : AutoCloseable {
            authorized()
            val result = try { factory() } catch (failure: Throwable) {
                if (failure.suppressed.isNotEmpty()) material.quarantine(failure)
                throw failure
            }
            resources.add(AutoCloseable {
                // Close even if the boundary fence fails; retain both errors if needed.
                var boundary: Throwable? = null
                try { material.requireLive() } catch (failure: Throwable) { boundary = failure }
                try { result.close() } catch (failure: Throwable) {
                    val uncertain = StoreCloseUnverified(failure, result)
                    boundary?.let { uncertain.addSuppressed(it) }
                    throw uncertain
                }
                material.requireLive()
                boundary?.let { throw it }
            })
            authorized()
            return result
        }
        fun <R> query(expected: BetaGenesisReadScope, get: () -> R): R {
            check(scope == expected)
            authorized(); fault(Edge.BEFORE_QUERY)
            authorized()
            val result = get()
            fault(Edge.AFTER_QUERY); authorized()
            return result
        }
        try {
            val driver = BundledSQLiteDriver()
            for (name in GenerationStoreFiles.WORKSPACE_V2.filterNot {
                    it == GenerationStoreFiles.REALITY || it == GenerationStoreFiles.WORKSPACE
                }) {
                val connection = opened { driver.open(material.directory.resolve(name).toString(), SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW) }
                authorized()
                Sql16DevOfflineStageValidation.requireHealthyDatabase(connection,
                    Sql16DevOfflineStageValidation.expectedVersion(name, target = true))
                authorized()
            }
            val workspace = opened {
                ConversationWorkspaceStore.openBetaReadOnlyExistingDev(
                    material.directory.resolve(GenerationStoreFiles.WORKSPACE).toString(), ::fence)
            }
            val reality = opened {
                RealityStore(material.directory.resolve(GenerationStoreFiles.REALITY).toString(),
                    planningStage8 = true, materialWriteGate = material.gate,
                    householdActive16DevReadOnly = { fence(); true })
            }
            check(resources.size == 5)
            val inspection = reality.maintenance.inspect()
            check(inspection.schemaVersion == 16 && inspection.integrityHealthy && inspection.foreignKeysHealthy)
            authorized(); fault(Edge.OPENED_ALL); authorized()
            val result = block(Readers(
                { query(BetaGenesisReadScope.WORKSPACE_READ) { workspace.snapshot() } },
                { id,revision -> query(BetaGenesisReadScope.WORKSPACE_READ) { workspace.selectedReadback(id,revision) } },
                { query(BetaGenesisReadScope.FINANCE_LEDGER_READ) { reality.financePersistence.read() } },
                { query(BetaGenesisReadScope.HOUSEHOLD_PLANNING_READ) { reality.snapshotActiveHousehold16PlanningForTrustedHost() } },
                { query(BetaGenesisReadScope.OBJECTIVE_READ) { reality.objectivePersistence.read() } },
                { query(BetaGenesisReadScope.MATTER_READ) { reality.matterPersistence.read() } },
                { query(BetaGenesisReadScope.SMARTCOMPRA_PRODUCT_READ) { reality.snapshotActiveSmartCompra16ForTrustedHost() } },
                { request -> query(BetaGenesisReadScope.FINANCE_PRODUCT_READ) {
                    reality.snapshotActiveBetaFinanceProductForTrustedHost(material.evidence.material.pointer.generationId.value,
                        material.evidence.material.pointer.sequence,request,::authorized)
                } },
                { query(BetaGenesisReadScope.KITCHEN_PRODUCT_READ) { reality.snapshotActiveHousehold16PlanningForTrustedHost() } }))
            authorized()
            fault(Edge.BEFORE_CLOSE)
            return result
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            live = false
            closePinnedHouseholdStoresDevOnly(resources, primary, material.quarantine)
            try { material.requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}
