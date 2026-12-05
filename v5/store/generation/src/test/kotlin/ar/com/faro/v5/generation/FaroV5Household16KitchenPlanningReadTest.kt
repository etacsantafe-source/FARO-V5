package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.StorageGenerationId
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.store.reality.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class FaroV5Household16KitchenPlanningReadTest {
    private val pointer = ActiveGenerationPointer(2L, StorageGenerationId("planner-dev"))
    private val recipe = KitchenRecipeRow("rice-v1", "rice", "owner", 1L, KitchenRecipeChange.SAVE,
        "Arroz", 2, "receipt-recipe")
    private val line = KitchenIngredientRow("rice-v1", "owner", 0, "rice", HouseholdNeedUnit.UNIT, 2000, null)
    private val meal = KitchenMealRow("plan-1", "lunch", "owner", 1L, KitchenMealChange.PLAN,
        recipe.eventRef, 20_001L, 2, "receipt-menu")
    private val purchase = RealityHousehold12PurchaseRow("p1", "rice", 10_000, "UNIT", "owner",
        1L, "MANUAL_EXPLICIT", 1L)
    private val receipt = RealityHousehold11ReceiptRow("r1", "i-r1", "p1", "rice", 7_000, "UNIT", 0, 2L, 1L)
    private val reserve = RealityHousehold14ReservationRow("s1", "i-s1", RealityHousehold14ReservationType.RESERVE,
        "s1", "rice", "UNIT", 2_000, "owner", 3L, 2L)
    private val stock = RealityHousehold15ConsumptionRows(RealityHousehold14ReservationRows(
        RealityHousehold13CompensationRows(RealityHousehold12PurchaseReceiptRows(listOf(purchase),
            RealityHousehold11ReceiptRows(1L, listOf(receipt))), emptyList()), listOf(reserve)), emptyList())

    @Test fun dayWindowAggregatesServingsOncePreservingPendingAndReservedStock() {
        val dinner = meal.copy(eventRef = "plan-2", mealRef = "dinner", day = 20_002L, servings = 4)
        val cancelled = meal.copy(eventRef = "cancel", mealRef = "other", revision = 2L, type = KitchenMealChange.CANCEL)
        val other = meal.copy(eventRef = "plan-other", mealRef = "other")
        val alien = meal.copy(eventRef = "alien", mealRef = "bad", principal = "other")
        val input = RealityHousehold16PlanningSnapshot(
            Household16KitchenBackupRows(listOf(recipe), listOf(line), listOf(dinner, cancelled, other, meal, alien)), stock)
        val projected = projectKitchenPlanning(input, "owner", pointer, 10L, 20_001L, 20_002L)
            as KitchenPlanningPreview.Verified
        assertEquals(listOf("lunch", "dinner"), projected.menus.map { it.mealRef })
        assertEquals(KitchenIngredientForecast("rice", HouseholdNeedUnit.UNIT, 6000L, 5000L, 1000L, 0L, 3000L, false),
            projected.ingredients.single())
        val one = projectKitchenPlanning(input, "owner", pointer, 10L, 20_001L, 20_001L) as KitchenPlanningPreview.Verified
        assertEquals(3000L, one.ingredients.single().estimatedSurplus)
    }

    @Test fun emptyCoverageInvalidWindowsAndDifferentUnitsAreNotConfused() {
        val pinned = line.copy(unit = HouseholdNeedUnit.GRAM, sourceRef = "lot-1")
        val input = RealityHousehold16PlanningSnapshot(
            Household16KitchenBackupRows(listOf(recipe), listOf(pinned), listOf(meal)), stock)
        val forecast = projectKitchenPlanning(input, "owner", pointer, 10L, 20_001L, 20_001L)
            as KitchenPlanningPreview.Verified
        assertEquals(0L, forecast.ingredients.single().available)
        assertEquals(2000L, forecast.ingredients.single().missing)
        assertTrue(forecast.ingredients.single().requiresLotValidation)
        assertEquals(KitchenPlanningPreview.Hidden.INVALID_WINDOW,
            projectKitchenPlanning(input, "owner", pointer, 10L, 20_001L, 20_032L))
        assertEquals(KitchenPlanningPreview.Hidden.UNAVAILABLE,
            projectKitchenPlanning(input.copy(kitchen = input.kitchen.copy(recipes = emptyList())),
                "owner", pointer, 10L, 20_001L, 20_001L))
        val empty = projectKitchenPlanning(input, "owner", pointer, 10L, 20_002L, 20_002L)
            as KitchenPlanningPreview.Verified
        assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED, empty.coverage)
    }
}
