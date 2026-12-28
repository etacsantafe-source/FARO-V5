package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.KitchenFoodChange
import ar.com.faro.v5.store.reality.KitchenPreparationChange
import ar.com.faro.v5.store.reality.projectHousehold16PreparedBalance
import ar.com.faro.v5.store.reality.KitchenMealChange
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.store.reality.RealityHousehold16PlanningSnapshot
import ar.com.faro.v5.store.reality.RealityHousehold15ConsumptionRows

data class KitchenMenuPreview(val mealRef: String, val day: Long, val title: String, val servings: Int)

data class KitchenIngredientForecast(
    val item: String, val unit: HouseholdNeedUnit,
    val required: Long, val available: Long, val missing: Long, val estimatedSurplus: Long,
    val pendingReceipt: Long, val requiresLotValidation: Boolean,
)

/** A quantitative suggestion from the verified planning cut, never an order or receipt. */
data class KitchenSupplyNeed(
    val item: String, val unit: HouseholdNeedUnit,
    val required: Long, val available: Long, val missingNow: Long,
    val pendingReceipt: Long, val missingIfReceived: Long, val requiresLotValidation: Boolean,
)

/** Pending receipt remains outside current availability, even when it could cover the gap. */
fun projectKitchenSupply(plan: KitchenPlanningPreview.Verified): List<KitchenSupplyNeed> =
    plan.ingredients.filter { it.missing > 0L }.map { f ->
        check(f.required >= 0L && f.available >= 0L && f.pendingReceipt >= 0L)
        KitchenSupplyNeed(f.item, f.unit, f.required, f.available, f.missing, f.pendingReceipt,
            if (f.pendingReceipt >= f.missing) 0L else f.missing - f.pendingReceipt,
            f.requiresLotValidation)
    }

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

/** Only authenticated scalar locators/amounts escape the read projection, never a grant. */
data class KitchenProductFoodUndo(
    val receipt: String, val measured: Boolean, val unit: HouseholdNeedUnit, val thousandths: Int,
    val sourceRef: String?,
)
data class KitchenProductPrepared(
    val preparationRef: String, val preparationReceipt: String, val title: String,
    val foodRevision: Long, val lotRef: String?, val unit: HouseholdNeedUnit?,
    val remainingThousandths: Long?, val undo: KitchenProductFoodUndo?,
)

data class KitchenProductRead internal constructor(
    val plan: KitchenPlanningPreview.Verified,
    val recipes: List<KitchenProductRecipe>,
    val stock: List<FaroV5StockPosition>,
    val prepared: List<KitchenProductPrepared> = emptyList(),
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
        val ownPreparations = rows.kitchen.preparations.filter { it.principal == principal }
        val undone = ownPreparations.filter { it.type == KitchenPreparationChange.UNDO }.mapNotNull { it.originRef }.toSet()
        val active = ownPreparations.filter { it.type == KitchenPreparationChange.PREPARED && it.eventRef !in undone }
        val food = rows.kitchen.preparedFood.filter { it.principal == principal }.groupBy { it.preparationEventRef }
        check(food.keys.all { key -> active.any { it.eventRef == key } })
        val recipeByEvent = rows.kitchen.recipes.filter { it.principal == principal }.associateBy { it.eventRef }
        val prepared = active.map { prep ->
            val events = food[prep.eventRef].orEmpty().sortedBy { it.revision }
            check(events.all { it.thousandths > 0 })
            val balance = projectHousehold16PreparedBalance(events)
            val lot = balance.lot
            val last = events.lastOrNull()
            val undo = last?.takeIf { row -> when (row.type) {
                KitchenFoodChange.CONFIRM_LEFTOVER -> lot?.eventRef == row.eventRef &&
                    balance.remaining == row.thousandths.toLong()
                KitchenFoodChange.USE -> true
                KitchenFoodChange.UNDO -> false
            } }?.takeIf { it.revision < Long.MAX_VALUE }?.let { row ->
                KitchenProductFoodUndo(row.transactionRef, row.type == KitchenFoodChange.CONFIRM_LEFTOVER,
                    row.unit, row.thousandths, row.originRef)
            }
            KitchenProductPrepared(prep.eventRef, prep.transactionRef,
                checkNotNull(recipeByEvent[prep.recipeEventRef]?.title),
                last?.revision ?: 0L, lot?.eventRef, lot?.unit,
                lot?.let { balance.remaining }, undo)
        }.sortedBy { it.preparationRef }
        KitchenProductRead(plan, recipes, stock.positions.toList(), prepared)
    } catch (_: RuntimeException) { null }
}

/** Inert, principal-scoped history, from the same authenticated SQL16 cut as the stock view. */
data class SmartCompraPurchaseHistory(
    val ref: String, val item: String, val unit: String, val purchased: Long,
    val received: Long, val pending: Long, val confirmedAtMs: Long,
    val events: List<FaroV5StockHistoryEntry>,
)
data class SmartCompraHistory(
    val asOfMs: Long, val purchases: List<SmartCompraPurchaseHistory>,
    val movements: List<FaroV5StockHistoryEntry>,
)

/** A pure projection; caller must authenticate the root and authorize the principal independently.
 * Receipt event IDs here identify stock receipts, not AtomicApply execution receipts.
 */
fun projectSmartCompraHistory(
    rows: RealityHousehold16PlanningSnapshot, principal: String, pointer: ActiveGenerationPointer, ms: Long,
): SmartCompraHistory? {
    return projectSmartCompraStockAndHistory(rows.stock, principal, pointer, ms)?.history
}

/** Pure typed product projection: stock and purchase history use the SAME verified
 * native ledger cut, not a fabricated empty Kitchen snapshot. */
data class SmartCompraStockAndHistory internal constructor(
    val ledgerRevision: Long, val positions: List<FaroV5StockPosition>, val history: SmartCompraHistory,
)

fun projectSmartCompraStockAndHistory(
    rows: RealityHousehold15ConsumptionRows, principal: String, pointer: ActiveGenerationPointer, ms: Long,
): SmartCompraStockAndHistory? {
    val verified = FaroV5Household15StockPositionProjection.fromVerifiedHistory(rows, principal, pointer, ms)
        as? FaroV5StockReadResult.Verified ?: return null
    return try {
        val physical = rows.historical.historical
        val purchases = physical.historical
        val movements = verified.history.sortedByDescending { it.revision }
        val byId = movements.associateBy { it.eventId }
        val receipts = purchases.receipts.receipts.groupBy { it.purchaseRef }
        val reversals = physical.compensations.groupBy { it.purchaseRef }
        val own = purchases.purchases.filter { it.confirmedBy == principal }
            .sortedWith(compareByDescending<ar.com.faro.v5.store.reality.RealityHousehold12PurchaseRow> { it.confirmedAtMs }
                .thenByDescending { it.revision }.thenBy { it.purchaseRef })
            .map { purchase ->
                val events = (receipts[purchase.purchaseRef].orEmpty().map {
                    checkNotNull(byId[it.receiptId]).also { event -> check(event.type == FaroV5StockEventType.RECEIPT) }
                } + reversals[purchase.purchaseRef].orEmpty().map {
                    checkNotNull(byId[it.compensationId]).also { event -> check(event.type == FaroV5StockEventType.RECEIPT_UNDO) }
                }).sortedByDescending { it.revision }
                val net = events.fold(0L) { total, event ->
                    if (event.type == FaroV5StockEventType.RECEIPT) Math.addExact(total, event.quantityThousandths)
                    else Math.subtractExact(total, event.quantityThousandths)
                }
                val bought = purchase.quantityThousandths.toLong()
                check(net in 0L..bought)
                SmartCompraPurchaseHistory(purchase.purchaseRef, purchase.stockItemRef, purchase.unit,
                    bought, net, bought - net, purchase.confirmedAtMs, events)
            }
        SmartCompraStockAndHistory(verified.ledgerRevision, verified.positions,
            SmartCompraHistory(ms, java.util.Collections.unmodifiableList(own.map {
                it.copy(events=java.util.Collections.unmodifiableList(ArrayList(it.events)))
            }), java.util.Collections.unmodifiableList(ArrayList(movements))))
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
