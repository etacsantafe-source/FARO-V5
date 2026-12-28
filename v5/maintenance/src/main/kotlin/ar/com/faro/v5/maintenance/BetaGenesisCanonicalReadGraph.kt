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
import ar.com.faro.v5.workspace.WorkspaceSearchSnapshot
import ar.com.faro.v5.owner.finance.api.FinanceEntrySnapshot
import ar.com.faro.v5.owner.objectives.api.ObjectiveRecord
import ar.com.faro.v5.owner.matters.api.MatterRecord
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.kernel.contracts.ExecutionReceipt
import ar.com.faro.v5.kernel.contracts.ApplyAttemptJournalState
import ar.com.faro.v5.store.reality.RealityTimedReceiptQuery
import ar.com.faro.v5.store.reality.RealityTimedReceiptPage
import ar.com.faro.v5.workspace.WorkspaceHistoryQuery
import ar.com.faro.v5.workspace.WorkspaceHistoryPage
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
    WORKSPACE_READ, FINANCE_LEDGER_READ, HOUSEHOLD_PLANNING_READ, OBJECTIVE_READ, MATTER_READ, SMARTCOMPRA_PRODUCT_READ, FINANCE_PRODUCT_READ, KITCHEN_PRODUCT_READ,
    WORKSPACE_SEARCH, FINANCE_SEARCH, OBJECTIVE_SEARCH, MATTER_SEARCH,
    WORKSPACE_HISTORY, REALITY_HISTORY, HISTORY_RECEIPT
}

/** Inert purpose-minimal search rows, no ledger amounts, account IDs or live owner handles.
 * Internal raw identity is used only to derive the canonical opaque locator in the app. */
data class BetaGenesisSearchRow(val id:String,val title:String,val body:String,val atMillis:Long)
class BetaGenesisSearchRows private constructor(
    val revision:Long,rows:List<BetaGenesisSearchRow>,val complete:Boolean
) {
    val rows:List<BetaGenesisSearchRow> = java.util.Collections.unmodifiableList(ArrayList(rows))
    companion object {
        private fun bound(max:Int) { require(max in 1..500) }
        fun workspace(snapshot:WorkspaceSearchSnapshot):BetaGenesisSearchRows =
            BetaGenesisSearchRows(snapshot.revision,snapshot.rows.map {
                BetaGenesisSearchRow(it.id.value,it.title,it.text,it.lastActivityEpochMillis)
            },snapshot.complete)
        fun finance(snapshot:FinanceSnapshot,max:Int):BetaGenesisSearchRows {
            bound(max)
            val ordered=snapshot.entries.sortedWith(compareByDescending<FinanceEntrySnapshot> {
                it.recordedAtEpochMillis }.thenBy { it.entryId.value })
            val valid=ordered.filter { it.recordedAtEpochMillis>=0L }
            return BetaGenesisSearchRows(snapshot.revision,valid.take(max).map {
                BetaGenesisSearchRow(it.entryId.value,it.concept.value,it.category.value,it.recordedAtEpochMillis)
            },valid.size==ordered.size && valid.size<=max)
        }
        fun objectives(snapshot:ObjectiveSnapshot,max:Int):BetaGenesisSearchRows {
            bound(max)
            val ordered=snapshot.objectives.sortedWith(compareByDescending<ObjectiveRecord> {
                it.updatedAtEpochMillis }.thenBy { it.id.value })
            return BetaGenesisSearchRows(snapshot.revision,ordered.take(max).map {
                BetaGenesisSearchRow(it.id.value,it.title.value,it.detail.value+" "+it.status.name,it.updatedAtEpochMillis)
            },ordered.size<=max)
        }
        fun matters(snapshot:MatterSnapshot,max:Int):BetaGenesisSearchRows {
            bound(max)
            val ordered=snapshot.matters.sortedWith(compareByDescending<MatterRecord> {
                it.updatedAtEpochMillis }.thenBy { it.id.value })
            return BetaGenesisSearchRows(snapshot.revision,ordered.take(max).map {
                BetaGenesisSearchRow(it.id.value,it.title.value,it.detail.value+" "+it.status.name,it.updatedAtEpochMillis)
            },ordered.size<=max)
        }
    }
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
        val kitchenProduct: () -> RealityHousehold16PlanningSnapshot,
        val searchRows:(BetaGenesisReadScope)->BetaGenesisSearchRows,
        val searchRevision:(BetaGenesisReadScope)->Long,
        val workspaceHistory:(WorkspaceHistoryQuery)->WorkspaceHistoryPage,
        val workspaceHistoryRevision:()->Long,
        val realityHistory:(RealityTimedReceiptQuery)->RealityTimedReceiptPage,
        val realityHistoryIdentity:()->String,
        val exactHistoryReceipt:(TransactionId)->ExecutionReceipt?)

    internal fun <T> read(material: BetaGenesisReadMaterialScope, scope: BetaGenesisReadScope, requireAuthorized: () -> Unit,
        fault: (Edge) -> Unit = {}, block: (Readers) -> T): T =
        readGraph(material,setOf(scope),requireAuthorized,fault,block)

    /** Grouped search only; a single material lease across independent admitted scopes
     * prevents an earlier native revision from changing during final validation. */
    internal fun <T> readSearch(material:BetaGenesisReadMaterialScope,scopes:Set<BetaGenesisReadScope>,
        requireAuthorized:()->Unit,fault:(Edge)->Unit={},block:(Readers)->T):T {
        require(scopes.isNotEmpty() && scopes.all { it in searchScopes })
        return readGraph(material,scopes,requireAuthorized,fault,block)
    }
    internal val searchScopes=setOf(BetaGenesisReadScope.WORKSPACE_SEARCH,BetaGenesisReadScope.FINANCE_SEARCH,
        BetaGenesisReadScope.OBJECTIVE_SEARCH,BetaGenesisReadScope.MATTER_SEARCH)

    internal val historyScopes = setOf(BetaGenesisReadScope.WORKSPACE_HISTORY, BetaGenesisReadScope.REALITY_HISTORY)
    internal fun <T> readHistory(material: BetaGenesisReadMaterialScope, requireAuthorized: () -> Unit,
        fault: (Edge) -> Unit = {}, block: (Readers) -> T): T =
        readGraph(material, historyScopes, requireAuthorized, fault, block)

    private fun <T> readGraph(material:BetaGenesisReadMaterialScope,scopes:Set<BetaGenesisReadScope>,
        requireAuthorized:()->Unit,fault:(Edge)->Unit,block:(Readers)->T):T {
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
            check(expected in scopes)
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
                { query(BetaGenesisReadScope.KITCHEN_PRODUCT_READ) { reality.snapshotActiveHousehold16PlanningForTrustedHost() } },
                { scope -> query(scope) { when(scope) {
                    BetaGenesisReadScope.WORKSPACE_SEARCH -> BetaGenesisSearchRows.workspace(workspace.searchSnapshot(500))
                    BetaGenesisReadScope.FINANCE_SEARCH -> BetaGenesisSearchRows.finance(reality.financePersistence.read(),500)
                    BetaGenesisReadScope.OBJECTIVE_SEARCH -> BetaGenesisSearchRows.objectives(reality.objectivePersistence.read(),500)
                    BetaGenesisReadScope.MATTER_SEARCH -> BetaGenesisSearchRows.matters(reality.matterPersistence.read(),500)
                    else -> error("Not a search scope")
                } } },
                { scope -> query(scope) { when(scope) {
                    BetaGenesisReadScope.WORKSPACE_SEARCH -> workspace.snapshot().revision
                    BetaGenesisReadScope.FINANCE_SEARCH -> reality.financePersistence.read().revision
                    BetaGenesisReadScope.OBJECTIVE_SEARCH -> reality.objectivePersistence.read().revision
                    BetaGenesisReadScope.MATTER_SEARCH -> reality.matterPersistence.read().revision
                    else -> error("Not a search scope")
                } } },
                { request -> query(BetaGenesisReadScope.WORKSPACE_HISTORY) { workspace.historyPage(request) } },
                { query(BetaGenesisReadScope.WORKSPACE_HISTORY) {
                    workspace.historyPage(WorkspaceHistoryQuery(limit=1)).ownerRevision
                } },
                { request -> query(BetaGenesisReadScope.REALITY_HISTORY) { reality.timedReceiptHistory.query(request) } },
                { query(BetaGenesisReadScope.REALITY_HISTORY) { reality.betaHistoryReceiptCutIdentity(::authorized) } },
                { tx -> query(BetaGenesisReadScope.HISTORY_RECEIPT) {
                    val attempt = reality.applyAttemptLookup.find(tx)
                    if (attempt == null || attempt.state != ApplyAttemptJournalState.COMMITTED ||
                        attempt.transactionId != tx) null
                    else {
                        val receipt = reality.executionReceiptLookup.find(tx)
                        check(receipt != null && receipt.transactionId == tx && receipt.planFingerprint == attempt.planFingerprint)
                        check(reality.applyAttemptLookup.find(tx) == attempt)
                        receipt
                    }
                } }))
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
