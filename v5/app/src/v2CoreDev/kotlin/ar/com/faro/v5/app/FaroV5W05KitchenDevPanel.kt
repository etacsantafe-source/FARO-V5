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
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.surface.FaroV5RadarUiPort
import ar.com.faro.v5.surface.FaroV5KitchenMealChoice
import ar.com.faro.v5.surface.FaroV5KitchenRecipeChoice
import ar.com.faro.v5.surface.FaroV5KitchenPrepChoice
import ar.com.faro.v5.surface.FaroV5KitchenPrepNeed
import ar.com.faro.v5.surface.FaroV5KitchenPrepUndoChoice
import ar.com.faro.v5.surface.FaroV5KitchenUiState
import java.math.BigDecimal
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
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

    private val radar = FaroV5W05KitchenRadarRead(
        ticket = {
            ticket?.takeIf { live() && started.get() && result.value is FaroV5KitchenUiState.Ready &&
                (app as? FaroV5V2CoreDevApplication)?.kitchenDevTicket === it }
        },
        watchTicket = { observer ->
            (app as? FaroV5V2CoreDevApplication)?.onKitchenTicketInvalidated(observer)
        },
        plan = { selected, current, now, day ->
            withTrustedPlanning(selected, current) { rows ->
                projectKitchenPlanning(rows, selected.principal, selected.pointer,
                    now.toEpochMilli(), day.toEpochDay(), day.plusDays(6).toEpochDay()) as? KitchenPlanningPreview.Verified
            }
        },
        zone = ZoneId::systemDefault,
    )
    val radarPort: FaroV5RadarUiPort get() = radar

    fun open() {
        if (!live() || !started.compareAndSet(false, true)) return
        read()
    }

    fun refresh() {
        if (started.get() && live()) read()
    }

    private fun read() {
        val admitted = ticket
        if (admitted == null) {
            result.value = FaroV5KitchenUiState.Hidden("Cocina DEV no disponible. Falta una copia SQL16 validada.")
        } else {
            executor.execute {
                val value = runCatching {
                    withTrustedPlanning(admitted, ::live) { rows ->
                        val today = LocalDate.now().toEpochDay()
                        val plan = projectKitchenPlanning(rows, admitted.principal, admitted.pointer,
                            System.currentTimeMillis(), today, today + 6L) as? KitchenPlanningPreview.Verified
                            ?: error("Unverified planning")
                        val ownRecipes = rows.kitchen.recipes.filter { it.principal == admitted.principal }
                        val ingredients = rows.kitchen.ingredients.filter { it.principal == admitted.principal }
                            .groupBy { it.recipeEventRef }
                        val recipes = ownRecipes.groupBy { it.recipeRef }.values.mapNotNull {
                            it.maxByOrNull { row -> row.revision }?.takeIf { row -> row.type == KitchenRecipeChange.SAVE }
                        }.sortedWith(compareBy({ it.title }, { it.recipeRef }))
                        val meals = rows.kitchen.meals.filter { it.principal == admitted.principal }
                            .groupBy { it.mealRef }.mapValues { (_, rows) -> checkNotNull(rows.maxByOrNull { it.revision }) }
                        fun menuLabel(p: ar.com.faro.v5.generation.KitchenMenuPreview) =
                            p.title + " · " + LocalDate.ofEpochDay(p.day) + " · " + p.servings + " porciones"
                        val originalRecipes = ownRecipes.associateBy { it.eventRef }
                        val currentRecipes = recipes.associateBy { it.eventRef }
                        val ownMeals = meals.values.filter {
                            it.type == ar.com.faro.v5.store.reality.KitchenMealChange.PLAN && it.day >= today
                        }.sortedWith(compareBy({ it.day }, { it.mealRef }))
                        fun label(m: ar.com.faro.v5.store.reality.KitchenMealRow) =
                            checkNotNull(originalRecipes.getValue(m.recipeEventRef).title) + " · " +
                                LocalDate.ofEpochDay(m.day) + " · " + m.servings + " porciones"
                        val preparations = rows.kitchen.preparations.filter { it.principal == admitted.principal }
                        val byPrep = preparations.associateBy { it.eventRef }
                        val undone = preparations.filter {
                            it.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.UNDO
                        }.mapNotNull { it.originRef }.toSet()
                        val ownLots = rows.stock.historical.historical.historical.purchases
                            .filter { it.confirmedBy == admitted.principal }
                            .groupBy { it.stockItemRef to it.unit }
                        val prepChoices = ownMeals.mapNotNull { m ->
                            val recipe = currentRecipes[m.recipeEventRef] ?: return@mapNotNull null
                            if (preparations.any {
                                it.mealEventRef == m.eventRef &&
                                    it.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.PREPARED &&
                                    it.eventRef !in undone
                            }) return@mapNotNull null
                            val model = HouseholdRecipe(HouseholdRecipeId(recipe.recipeRef), checkNotNull(recipe.title),
                                checkNotNull(recipe.baseServings), ingredients.getValue(recipe.eventRef).map {
                                    HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(it.stockItemRef),
                                        HouseholdNeedQuantity(it.thousandths.toLong(), it.unit),
                                        it.sourceRef?.let(::HouseholdRecipeSourceRef))
                                }, recipe.revision)
                            FaroV5KitchenPrepChoice(m.mealRef, m.revision, recipe.recipeRef, recipe.revision,
                                m.servings, plan.ledgerRevision, label(m), model.preview(m.servings).ingredients.map {
                                    val key = it.stockItemRef.value to it.quantity.unit.name
                                    FaroV5KitchenPrepNeed(it.stockItemRef.value, it.quantity.unit.name,
                                        it.quantity.thousandths, it.sourceRef?.value,
                                        ownLots[key].orEmpty().map { lot -> lot.purchaseRef }.sorted().take(12))
                                })
                        }
                        val history = preparations.filter {
                            it.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.PREPARED
                        }.map { row ->
                            val title = checkNotNull(originalRecipes.getValue(row.recipeEventRef).title)
                            (if (row.eventRef in undone) "Deshecha: " else "Preparada: ") +
                                title + " · " + row.servings + " porciones"
                        } + rows.kitchen.preparedFood.filter { it.principal == admitted.principal }.map { food ->
                            val r = originalRecipes.getValue(byPrep.getValue(food.preparationEventRef).recipeEventRef)
                            val verb = when (food.type) {
                                ar.com.faro.v5.store.reality.KitchenFoodChange.CONFIRM_LEFTOVER -> "Sobrante medido"
                                ar.com.faro.v5.store.reality.KitchenFoodChange.USE -> "Preparado utilizado"
                                ar.com.faro.v5.store.reality.KitchenFoodChange.UNDO -> "Movimiento compensado"
                            }
                            "$verb · " + checkNotNull(r.title) + " · " + amount(food.thousandths.toLong(), food.unit)
                        }
                        val undoChoices = preparations.filter {
                            it.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.PREPARED &&
                                it.eventRef !in undone
                        }.map { row ->
                            val recipe = originalRecipes.getValue(row.recipeEventRef)
                            FaroV5KitchenPrepUndoChoice(recipe.recipeRef, row.transactionRef,
                                checkNotNull(recipe.title) + " · " + row.servings + " porciones")
                        }
                        val preparationReceipts = preparations.map { row ->
                            val undoRow = row.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.UNDO
                            (if (undoRow) "Recibo de compensación: " else "Recibo de preparación: ") + row.transactionRef
                        }
                        val receipts = rows.kitchen.recipes.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                            rows.kitchen.meals.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                            rows.kitchen.preparations.filter { it.principal == admitted.principal }.map { it.transactionRef } +
                            rows.kitchen.preparedFood.filter { it.principal == admitted.principal }.map { it.transactionRef }
                        FaroV5KitchenUiState.Ready(
                            recipes.map { checkNotNull(it.title) },
                            plan.menus.map(::menuLabel),
                            plan.ingredients.map {
                                it.item + " · Faltan: " + amount(it.missing, it.unit) +
                                    (if (it.requiresLotValidation) " · Lote a confirmar" else "")
                            },
                            rows.kitchen.preparations.count {
                                it.principal == admitted.principal &&
                                    it.type == ar.com.faro.v5.store.reality.KitchenPreparationChange.PREPARED
                            },
                            receipts.toSet().size,
                            recipes.map { r ->
                                FaroV5KitchenRecipeChoice(r.recipeRef, r.revision, checkNotNull(r.title),
                                    checkNotNull(r.baseServings), ingredients.getValue(r.eventRef)
                                        .sortedBy { it.line }.joinToString("\n") { line ->
                                            line.stockItemRef + "; " +
                                                BigDecimal.valueOf(line.thousandths.toLong(), 3).stripTrailingZeros().toPlainString() +
                                                "; " + unitToken(line.unit) + (line.sourceRef?.let { "; " + it } ?: "")
                                        })
                            },
                            ownMeals.map { m -> FaroV5KitchenMealChoice(m.mealRef, m.revision, label(m)) },
                            prepChoices, history, undoChoices, preparationReceipts,
                        )
                    }
                }.getOrElse { FaroV5KitchenUiState.Hidden("Cocina DEV no disponible. No hay una lectura autorizada.") }
                synchronized(result) {
                    if (live()) result.value = value
                }
            }
        }
    }

    private fun <T> withTrustedPlanning(
        admitted: FaroV5KitchenDevTicket,
        current: () -> Boolean,
        read: (RealityHousehold16PlanningSnapshot) -> T,
    ): T {
        check(live() && current() && app.packageName == "ar.com.faro.alpha.v2coredev" &&
            (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
            app.applicationInfo.uid == Process.myUid() && !FaroV5HostCertification.V2_ACTIVE_ENABLED &&
            admitted.principal == FaroV5W05StockPanelPolicy.principal(app.packageName, app.applicationInfo.uid))
        val privateRoot = app.noBackupFilesDir.toPath().toRealPath()
        check(admitted.root.toRealPath() == admitted.root && admitted.root.parent == privateRoot)
        val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
        val admission = { live() && current() }
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
            admitted.root, SingleProcessMaterialWriteGate(), admission, transport,
        ).use { owner ->
            owner.withPinnedKitchenPlanningReadDevOnly(
                admitted.operation, admitted.pointer, admitted.seal, admitted.pin, admission, read,
            ).also { check(admission() && owner.hasSelectedKitchenPlanningPointerDevOnly(admitted.pointer)) }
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

    private fun unitToken(unit: HouseholdNeedUnit) = when (unit) {
        HouseholdNeedUnit.UNIT -> "u"
        HouseholdNeedUnit.GRAM -> "g"
        HouseholdNeedUnit.KILOGRAM -> "kg"
        HouseholdNeedUnit.MILLILITER -> "ml"
        HouseholdNeedUnit.LITER -> "l"
        HouseholdNeedUnit.PACKAGE -> "paquetes"
    }

    override fun close() = synchronized(result) {
        closed.set(true)
        radar.close()
        result.value = FaroV5KitchenUiState.Hidden("Cocina no disponible. Falta autorización de lectura.")
    }
}
