package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.KitchenMealChange
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot

data class KitchenMenuPreview(val mealRef: String, val day: Long, val title: String, val servings: Int)

data class KitchenIngredientForecast(
    val item: String, val unit: HouseholdNeedUnit,
    val required: Long, val available: Long, val missing: Long, val estimatedSurplus: Long,
    val pendingReceipt: Long, val requiresLotValidation: Boolean,
)

sealed interface KitchenPlanningPreview {
    data class Verified internal constructor(
        val pointer: ActiveGenerationPointer, val asOfMs: Long, val ledgerRevision: Long,
        val menus: List<KitchenMenuPreview>, val ingredients: List<KitchenIngredientForecast>,
    ) : KitchenPlanningPreview {
        val coverage: FaroV5StockCoverage get() =
            if (menus.isEmpty()) FaroV5StockCoverage.EMPTY_CONFIRMED else FaroV5StockCoverage.READY
    }
    enum class Hidden : KitchenPlanningPreview { DENIED, STALE, UNAVAILABLE, INVALID_WINDOW }
}

class FaroV5Household16KitchenPlanningRead(
    private val owner: FileSql16DevRootLeaseOwner,
    private val operation: MaintenanceOperationId,
    private val pointer: ActiveGenerationPointer,
    private val seal: String,
    private val pin: String,
    private val grant: FaroV5StockReadGrant,
    private val current: () -> FaroV5StockReadGrant?,
    private val asOf: () -> Long = System::currentTimeMillis,
) {
    fun preview(from: Long, to: Long): KitchenPlanningPreview {
        if (current() != grant) return KitchenPlanningPreview.Hidden.DENIED
        if (!validWindow(from, to)) return KitchenPlanningPreview.Hidden.INVALID_WINDOW
        return try {
            val result = owner.withPinnedKitchenPlanningReadDevOnly(operation, pointer, seal, pin,
                { current() == grant }) {
                projectKitchenPlanning(it, grant.principal, pointer, asOf(), from, to)
            }
            if (current() == grant) result else KitchenPlanningPreview.Hidden.DENIED
        } catch (_: Exception) {
            when {
                current() != grant -> KitchenPlanningPreview.Hidden.DENIED
                runCatching { !owner.hasSelectedKitchenPlanningPointerDevOnly(pointer) }.getOrDefault(false) ->
                    KitchenPlanningPreview.Hidden.STALE
                else -> KitchenPlanningPreview.Hidden.UNAVAILABLE
            }
        }
    }
}

private fun validWindow(from: Long, to: Long) = from in -719162L..2932896L && to in from..2932896L && to - from < 31L

fun projectKitchenPlanning(
    rows: RealityHousehold16PlanningSnapshot, principal: String, pointer: ActiveGenerationPointer,
    ms: Long, from: Long, to: Long,
): KitchenPlanningPreview {
    if (principal.isBlank()) return KitchenPlanningPreview.Hidden.DENIED
    if (!validWindow(from, to)) return KitchenPlanningPreview.Hidden.INVALID_WINDOW
    val stock = FaroV5Household15StockPositionProjection.fromVerifiedHistory(rows.stock, principal, pointer, ms)
    if (stock !is FaroV5StockReadResult.Verified) return KitchenPlanningPreview.Hidden.UNAVAILABLE
    return projectKitchenPlanningWithStock(rows, principal, pointer, ms, from, to, stock)
}

data class KitchenProductRecipe(val title: String, val baseServings: Int)

data class KitchenProductRead internal constructor(
    val plan: KitchenPlanningPreview.Verified,
    val recipes: List<KitchenProductRecipe>,
    val stock: List<FaroV5StockPosition>,
)

/** One verified snapshot and one stock projection; never return raw owner rows. */
fun projectKitchenProductRead(
    rows: RealityHousehold16PlanningSnapshot, principal: String, pointer: ActiveGenerationPointer,
    ms: Long, from: Long, to: Long,
): KitchenProductRead? {
    if (principal.isBlank() || !validWindow(from, to)) return null
    val stock = FaroV5Household15StockPositionProjection.fromVerifiedHistory(rows.stock, principal, pointer, ms)
    if (stock !is FaroV5StockReadResult.Verified) return null
    val plan = projectKitchenPlanningWithStock(rows, principal, pointer, ms, from, to, stock)
        as? KitchenPlanningPreview.Verified ?: return null
    return try {
        val recipes = rows.kitchen.recipes.filter { it.principal == principal }.groupBy { it.recipeRef }.values
            .map { checkNotNull(it.maxByOrNull { version -> version.revision }) }
            .filter { it.type == KitchenRecipeChange.SAVE }
            .map { KitchenProductRecipe(checkNotNull(it.title), checkNotNull(it.baseServings)) }
            .sortedBy { it.title }
        KitchenProductRead(plan, recipes, stock.positions.toList())
    } catch (_: RuntimeException) { null }
}

private fun projectKitchenPlanningWithStock(
    rows: RealityHousehold16PlanningSnapshot, principal: String, pointer: ActiveGenerationPointer,
    ms: Long, from: Long, to: Long, stock: FaroV5StockReadResult.Verified,
): KitchenPlanningPreview {
    return try {
        data class Key(val item: String, val unit: HouseholdNeedUnit)
        data class Need(val amount: Long, val lot: Boolean)
        val recipes = rows.kitchen.recipes.filter { it.principal == principal }.associateBy { it.eventRef }
        val ingredients = rows.kitchen.ingredients.filter { it.principal == principal }.groupBy { it.recipeEventRef }
        val plans = rows.kitchen.meals.filter { it.principal == principal }.groupBy { it.mealRef }.values
            .map { checkNotNull(it.maxByOrNull { version -> version.revision }) }
            .filter { it.type == KitchenMealChange.PLAN && it.day in from..to }
            .sortedWith(compareBy({ it.day }, { it.mealRef }))
        val sums = mutableMapOf<Key, Need>()
        val menus = plans.map { m ->
            val r = checkNotNull(recipes[m.recipeEventRef])
            check(r.type == KitchenRecipeChange.SAVE)
            val title = checkNotNull(r.title)
            val recipe = HouseholdRecipe(HouseholdRecipeId(r.recipeRef), title, checkNotNull(r.baseServings),
                checkNotNull(ingredients[r.eventRef]).map {
                    HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(it.stockItemRef),
                        HouseholdNeedQuantity(it.thousandths.toLong(), it.unit), it.sourceRef?.let(::HouseholdRecipeSourceRef))
                }, r.revision)
            for (line in recipe.preview(m.servings).ingredients) {
                val key = Key(line.stockItemRef.value, line.quantity.unit)
                val before = sums[key] ?: Need(0L, false)
                sums[key] = Need(Math.addExact(before.amount, line.quantity.thousandths), before.lot || line.sourceRef != null)
            }
            KitchenMenuPreview(m.mealRef, m.day, title, m.servings)
        }
        val indexed = stock.positions.associateBy { it.stockItemRef to it.unit }
        val forecast = sums.entries.sortedWith(compareBy({ it.key.item }, { it.key.unit.name })).map { (k, n) ->
            val row = indexed[k.item to k.unit.name]
            val available = row?.availableThousandths ?: 0L
            KitchenIngredientForecast(k.item, k.unit, n.amount, available,
                maxOf(0L, Math.subtractExact(n.amount, available)), maxOf(0L, Math.subtractExact(available, n.amount)),
                row?.pendingReceiptThousandths ?: 0L, n.lot)
        }
        KitchenPlanningPreview.Verified(pointer, ms, stock.ledgerRevision, menus, forecast)
    } catch (_: RuntimeException) {
        KitchenPlanningPreview.Hidden.UNAVAILABLE
    }
}
