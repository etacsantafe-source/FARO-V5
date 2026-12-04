package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import ar.com.faro.v5.generation.KitchenPlanningPreview
import ar.com.faro.v5.generation.projectKitchenPlanning
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.surface.FaroV5KitchenUiState
import java.math.BigDecimal
import java.nio.file.Path
import java.time.LocalDate
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Trusted runtime handoff; never inferred from files by the panel or accepted from UI arguments. */
internal data class FaroV5KitchenDevTicket(
    val root: Path, val operation: MaintenanceOperationId, val pointer: ActiveGenerationPointer,
    val seal: String, val pin: String, val principal: String,
)

internal class FaroV5W05KitchenDevPanel(
    context: Context, private val ticket: FaroV5KitchenDevTicket?, private val executor: Executor,
    private val foreground: () -> Boolean,
) : AutoCloseable {
    private val app = context.applicationContext
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val result = MutableStateFlow<FaroV5KitchenUiState>(FaroV5KitchenUiState.Loading)
    val state: StateFlow<FaroV5KitchenUiState> get() = result

    fun open() {
        if (!live() || !started.compareAndSet(false, true)) return
        val admitted = ticket
        if (admitted == null) {
            result.value = FaroV5KitchenUiState.Hidden("Cocina DEV no disponible. Falta una copia SQL16 validada.")
        } else {
            executor.execute {
                val value = runCatching {
                    check(live() && app.packageName == "ar.com.faro.alpha.v2coredev" &&
                        (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                        app.applicationInfo.uid == Process.myUid() && !FaroV5HostCertification.V2_ACTIVE_ENABLED &&
                        admitted.principal == FaroV5W05StockPanelPolicy.principal(app.packageName, app.applicationInfo.uid))
                    val privateRoot = app.noBackupFilesDir.toPath().toRealPath()
                    check(admitted.root.toRealPath() == admitted.root && admitted.root.parent == privateRoot)
                    val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
                    FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
                        admitted.root, SingleProcessMaterialWriteGate(), ::live, transport,
                    ).use { owner ->
                        owner.withPinnedKitchenPlanningReadDevOnly(admitted.operation, admitted.pointer, admitted.seal, admitted.pin,
                            ::live) { rows ->
                            val today = LocalDate.now().toEpochDay()
                            val plan = projectKitchenPlanning(rows, admitted.principal, admitted.pointer,
                                System.currentTimeMillis(), today, today + 6L) as? KitchenPlanningPreview.Verified
                                ?: error("Unverified planning")
                            val recipes = rows.kitchen.recipes.filter { it.principal == admitted.principal }
                                .groupBy { it.recipeRef }.values.mapNotNull {
                                    it.maxByOrNull { row -> row.revision }?.takeIf { row -> row.type == KitchenRecipeChange.SAVE }?.title
                                }.sorted()
                            val receipts = rows.kitchen.recipes.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                                rows.kitchen.meals.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                                rows.kitchen.preparations.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                                rows.kitchen.preparedFood.filter { it.principal == admitted.principal }.map { it.transactionRef }
                            FaroV5KitchenUiState.Ready(
                                recipes,
                                plan.menus.map { it.title + " · " + LocalDate.ofEpochDay(it.day) + " · " + it.servings + " porciones" },
                                plan.ingredients.map {
                                    it.item + " · Faltan: " + amount(it.missing, it.unit) +
                                        (if (it.requiresLotValidation) " · Lote a confirmar" else "")
                                },
                                rows.kitchen.preparations.count { it.principal == admitted.principal }, receipts.toSet().size,
                            )
                        }
                    }
                }.getOrElse { FaroV5KitchenUiState.Hidden("Cocina DEV no disponible. No hay una lectura autorizada.") }
                synchronized(result) {
                    if (live()) result.value = value
                }
            }
        }
    }

    private fun live() = !closed.get() && foreground()

    private fun amount(qty: Long, unit: HouseholdNeedUnit): String =
        BigDecimal.valueOf(qty, 3).stripTrailingZeros().toPlainString() + " " + when (unit) {
            HouseholdNeedUnit.UNIT -> "unidades"
            HouseholdNeedUnit.GRAM -> "g"
            HouseholdNeedUnit.KILOGRAM -> "kg"
            HouseholdNeedUnit.MILLILITER -> "ml"
            HouseholdNeedUnit.LITER -> "l"
            HouseholdNeedUnit.PACKAGE -> "paquetes"
        }

    override fun close() = synchronized(result) {
        closed.set(true)
        result.value = FaroV5KitchenUiState.Hidden("Cocina no disponible. Falta autorización de lectura.")
    }
}
