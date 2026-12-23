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

    @Test fun supplyKeepsCurrentGapAndConditionalReceiptSeparate() {
        fun forecast(missing: Long, pending: Long) = KitchenPlanningPreview.Verified(
            pointer, 10L, 1L, listOf(KitchenMenuPreview("plan", 20_001L, "Arroz", 2)),
            listOf(KitchenIngredientForecast("rice", HouseholdNeedUnit.UNIT, 6000, 6000 - missing,
                missing, 0, pending, false)))
        for ((pending, conditional) in listOf(0L to 3000L, 2000L to 1000L, 3000L to 0L, 9000L to 0L)) {
            val need = projectKitchenSupply(forecast(3000, pending)).single()
            assertEquals(3000L, need.missingNow)
            assertEquals(3000L, need.available)
            assertEquals(pending, need.pendingReceipt)
            assertEquals(conditional, need.missingIfReceived)
        }
    }

    @Test fun supplyVerifiedEmptyAndNoQuantitativeGapDoNotInventPurchases() {
        val empty = KitchenPlanningPreview.Verified(pointer, 10L, 1L, emptyList(), emptyList())
        assertTrue(projectKitchenSupply(empty).isEmpty())
        val sufficient = empty.copy(menus = listOf(KitchenMenuPreview("plan", 20_001L, "Arroz", 2)),
            ingredients = listOf(KitchenIngredientForecast("rice", HouseholdNeedUnit.UNIT,
                2000, 5000, 0, 3000, 1000, true)))
        assertTrue(projectKitchenSupply(sufficient).isEmpty())
        assertTrue(sufficient.ingredients.single().requiresLotValidation) // independent alert remains
    }

    @Test fun supplyKeepsItemUnitAndLotValidationIndependent() {
        val forecast = KitchenPlanningPreview.Verified(pointer, 10L, 1L,
            listOf(KitchenMenuPreview("plan", 20_001L, "Arroz", 2)), listOf(
                KitchenIngredientForecast("rice", HouseholdNeedUnit.GRAM, 1500, 0, 1500, 0, 0, true),
                KitchenIngredientForecast("rice", HouseholdNeedUnit.UNIT, 3000, 1000, 2000, 0, 1000, false),
                KitchenIngredientForecast("beans", HouseholdNeedUnit.UNIT, 1000, 0, 1000, 0, 0, false)))
        val rows = projectKitchenSupply(forecast)
        assertEquals(listOf("rice", "rice", "beans"), rows.map { it.item })
        assertEquals(listOf(HouseholdNeedUnit.GRAM, HouseholdNeedUnit.UNIT, HouseholdNeedUnit.UNIT), rows.map { it.unit })
        assertEquals(listOf(1500L, 1000L, 1000L), rows.map { it.missingIfReceived })
        assertEquals(listOf(true, false, false), rows.map { it.requiresLotValidation })
    }

    @Test fun supplyRefreshAfterCancellationExcludesForeignPlanAndNeverChangesStock() {
        val first = meal.copy(servings = 6)
        val cancelled = first.copy(eventRef = "cancel", revision = 2, type = KitchenMealChange.CANCEL)
        val alien = meal.copy(eventRef = "alien", mealRef = "foreign", principal = "alien", servings = 100)
        fun verified(ms: Long, meals: List<KitchenMealRow>) = checkNotNull(projectKitchenProductRead(
            RealityHousehold16PlanningSnapshot(Household16KitchenBackupRows(listOf(recipe), listOf(line), meals), stock),
            "owner", pointer, ms, 20_001L, 20_007L))
        val before = verified(10L, listOf(first, alien))
        val after = verified(11L, listOf(first, cancelled, alien))
        assertEquals(1000L, projectKitchenSupply(before.plan).single().missingNow)
        assertTrue(projectKitchenSupply(after.plan).isEmpty())
        assertEquals(before.stock, after.stock)
        assertEquals(before.plan.ledgerRevision, after.plan.ledgerRevision)
        assertEquals(pointer, after.plan.pointer)
    }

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

    @Test fun productReadCombinesCurrentRecipesPlansAndStockOnSameCut() {
        val deleted = recipe.copy(eventRef = "gone-v1", recipeRef = "gone")
        val deletion = deleted.copy(eventRef = "gone-v2", revision = 2L, type = KitchenRecipeChange.DELETE,
            title = null, baseServings = null)
        val foreign = recipe.copy(eventRef = "foreign-v1", recipeRef = "foreign", principal = "alien")
        val cancelled = meal.copy(eventRef = "cancel", revision = 2L, type = KitchenMealChange.CANCEL)
        val second = meal.copy(eventRef = "plan-2", mealRef = "dinner", servings = 4)
        val input = RealityHousehold16PlanningSnapshot(
            Household16KitchenBackupRows(listOf(recipe, deleted, deletion, foreign), listOf(line),
                listOf(meal, cancelled, second)), stock)
        val read = checkNotNull(projectKitchenProductRead(input, "owner", pointer, 10L, 20_001L, 20_007L))
        assertEquals(listOf(KitchenProductRecipe("Arroz", 2)), read.recipes)
        assertEquals(pointer, read.plan.pointer)
        assertEquals(10L, read.plan.asOfMs)
        assertEquals(4, read.plan.menus.single().servings)
        assertEquals(4000L, read.plan.ingredients.single().required)
        val position = read.stock.single()
        assertEquals("UNIT", position.unit)
        assertEquals(7000L, position.physicalThousandths)
        assertEquals(2000L, position.reservedThousandths)
        assertEquals(5000L, position.availableThousandths)
        assertEquals(3000L, position.pendingReceiptThousandths)
        assertEquals(position.availableThousandths, read.plan.ingredients.single().available)
    }

    @Test fun productReadDistinguishesVerifiedEmptyFromDeniedOrBrokenSnapshot() {
        val input = RealityHousehold16PlanningSnapshot(Household16KitchenBackupRows(emptyList(), emptyList(),
            emptyList()), stock)
        val empty = checkNotNull(projectKitchenProductRead(input, "owner", pointer, 10L, 20_001L, 20_007L))
        assertEquals(FaroV5StockCoverage.EMPTY_CONFIRMED, empty.plan.coverage)
        assertTrue(empty.recipes.isEmpty())
        assertTrue(empty.plan.menus.isEmpty())
        assertEquals(1, empty.stock.size)
        assertNull(projectKitchenProductRead(input, "", pointer, 10L, 20_001L, 20_007L))
        assertNull(projectKitchenProductRead(input, "owner", pointer, 10L, 20_007L, 20_001L))
        assertNull(projectKitchenProductRead(input.copy(kitchen = input.kitchen.copy(meals = listOf(meal))),
            "owner", pointer, 10L, 20_001L, 20_007L))
    }

    @Test fun productPreparedProjectionUsesMeasuredLedgerAndNeverInfersPortions() {
        val prep = KitchenPreparationRow("prep", "owner", KitchenPreparationChange.PREPARED,
            recipe.eventRef, meal.eventRef, null, 9, "prep-receipt")
        val other = prep.copy(eventRef = "other", principal = "alien")
        val measured = KitchenPreparedFoodRow("lot", prep.eventRef, "owner", KitchenFoodChange.CONFIRM_LEFTOVER,
            null, HouseholdNeedUnit.GRAM, 1500, 1, "measure-receipt")
        val use = measured.copy(eventRef = "used", type = KitchenFoodChange.USE, originRef = "lot",
            thousandths = 600, revision = 2, transactionRef = "use-receipt")
        val undo = use.copy(eventRef = "undo", type = KitchenFoodChange.UNDO, originRef = "used",
            revision = 3, transactionRef = "undo-receipt")
        val foreign = measured.copy(eventRef = "alien-lot", principal = "alien", preparationEventRef = other.eventRef)
        val rows = Household16KitchenBackupRows(listOf(recipe), listOf(line), listOf(meal),
            preparations = listOf(prep, other))
        fun read(food: List<KitchenPreparedFoodRow>) = checkNotNull(projectKitchenProductRead(
            RealityHousehold16PlanningSnapshot(rows.copy(preparedFood = food), stock), "owner",
            pointer, 10L, 20_001L, 20_007L)).prepared.single()
        val unknown = read(listOf(foreign))
        assertNull(unknown.remainingThousandths); assertNull(unknown.unit)
        val first = read(listOf(measured, foreign))
        assertEquals(1500L, first.remainingThousandths)
        assertEquals("measure-receipt", first.undo?.receipt)
        val second = read(listOf(use, foreign, measured))
        assertEquals(900L, second.remainingThousandths)
        assertEquals("use-receipt", second.undo?.receipt)
        assertEquals(1500L, read(listOf(undo, use, measured)).remainingThousandths)
        assertNull(read(listOf(undo, use, measured)).undo)
        val measureUndo = measured.copy(eventRef = "undo-measure", revision = 2, type = KitchenFoodChange.UNDO,
            originRef = measured.eventRef, transactionRef = "undo-measure-receipt")
        assertNull(read(listOf(measured, measureUndo)).remainingThousandths)
    }

    @Test fun productPreparedProjectionRejectsInvalidRevisionAndUnitAndKeepsSeparateLots() {
        val prep = KitchenPreparationRow("prep", "owner", KitchenPreparationChange.PREPARED,
            recipe.eventRef, meal.eventRef, null, 2, "prep-receipt")
        val another = prep.copy(eventRef = "prep2", transactionRef = "prep2-receipt")
        val measured = KitchenPreparedFoodRow("lot", prep.eventRef, "owner", KitchenFoodChange.CONFIRM_LEFTOVER,
            null, HouseholdNeedUnit.GRAM, 1500, 1, "measure-receipt")
        val second = measured.copy(eventRef = "lot2", preparationEventRef = another.eventRef,
            unit = HouseholdNeedUnit.LITER, thousandths = 2000, transactionRef = "other-measure")
        val rows = Household16KitchenBackupRows(listOf(recipe), listOf(line), listOf(meal),
            preparations = listOf(prep, another))
        fun result(food: List<KitchenPreparedFoodRow>) = projectKitchenProductRead(
            RealityHousehold16PlanningSnapshot(rows.copy(preparedFood = food), stock), "owner",
            pointer, 10L, 20_001L, 20_007L)
        assertEquals(setOf(HouseholdNeedUnit.GRAM to 1500L, HouseholdNeedUnit.LITER to 2000L),
            checkNotNull(result(listOf(measured, second))).prepared.map { it.unit to it.remainingThousandths }.toSet())
        assertNull(result(listOf(measured.copy(revision = 2))))
        assertNull(result(listOf(measured.copy(thousandths = 0))))
        val wrong = measured.copy(eventRef = "use", type = KitchenFoodChange.USE, originRef = "lot",
            revision = 2, unit = HouseholdNeedUnit.LITER, thousandths = 1)
        assertNull(result(listOf(measured, wrong)))
        assertNull(result(listOf(measured, wrong.copy(unit = HouseholdNeedUnit.GRAM, thousandths = 1501))))
    }
    private fun historyInput(purchases: List<RealityHousehold12PurchaseRow>,
        receipts: List<RealityHousehold11ReceiptRow>, reversals: List<RealityHousehold13CompensationRow> = emptyList()
    ): RealityHousehold16PlanningSnapshot {
        val revision = (receipts.map { it.revision } + reversals.map { it.revision }).maxOrNull() ?: 0L
        return RealityHousehold16PlanningSnapshot(Household16KitchenBackupRows(emptyList(), emptyList(), emptyList()),
            RealityHousehold15ConsumptionRows(RealityHousehold14ReservationRows(
                RealityHousehold13CompensationRows(RealityHousehold12PurchaseReceiptRows(purchases,
                    RealityHousehold11ReceiptRows(revision, receipts)), reversals), emptyList()), emptyList()))
    }

    @Test fun historyH01PartialAndSeparatePurchaseAndUnit() {
        val second = purchase.copy(purchaseRef = "p2", quantityThousandths = 5000, revision = 2L)
        val grams = purchase.copy(purchaseRef = "p3", unit = "GRAM", revision = 3L)
        val result = checkNotNull(projectSmartCompraHistory(historyInput(listOf(purchase, second, grams),
            listOf(receipt, receipt.copy(receiptId = "r2", intentKey = "i-r2", purchaseRef = "p2",
                quantityThousandths = 2000, revision = 2L))), "owner", pointer, 10L))
        val byRef = result.purchases.associateBy { it.ref }
        assertEquals(3000L, byRef.getValue("p1").pending)
        assertEquals(3000L, byRef.getValue("p2").pending)
        assertEquals("GRAM", byRef.getValue("p3").unit)
        assertEquals(10000L, byRef.getValue("p3").pending)
        assertEquals(listOf("r2", "r1"), result.movements.map { it.eventId })
    }

    @Test fun historyH02ReceiptReversalRestoresPending() {
        val undo = RealityHousehold13CompensationRow("u1","i-u1","r1","p1",7000,"UNIT","owner",3L,2L)
        val view = checkNotNull(projectSmartCompraHistory(historyInput(listOf(purchase), listOf(receipt), listOf(undo)),
            "owner", pointer, 10L))
        assertEquals(0L, view.purchases.single().received)
        assertEquals(10000L, view.purchases.single().pending)
        assertEquals(FaroV5StockEventType.RECEIPT_UNDO, view.movements.first().type)
        assertEquals("r1", view.movements.first().originEventId)
        assertEquals(listOf("u1", "r1"), view.purchases.single().events.map { it.eventId })
    }

    @Test fun historyH03NoForeignRowsAndConfirmedEmpty() {
        val alien = purchase.copy(purchaseRef = "alien", confirmedBy = "other", revision = 2L)
        val foreign = receipt.copy(receiptId = "r2", intentKey = "i-r2", purchaseRef = "alien", revision = 2L)
        val input = historyInput(listOf(purchase, alien), listOf(receipt, foreign))
        val view = checkNotNull(projectSmartCompraHistory(input, "owner", pointer, 10L))
        assertEquals(listOf("p1"), view.purchases.map { it.ref })
        assertEquals(listOf("r1"), view.movements.map { it.eventId })
        val empty = checkNotNull(projectSmartCompraHistory(input, "absent", pointer, 10L))
        assertTrue(empty.purchases.isEmpty() && empty.movements.isEmpty())
        assertNull(projectSmartCompraHistory(input, "", pointer, 10L))
    }

    @Test fun historyH04InvalidLedgerFailsClosed() {
        val undo = RealityHousehold13CompensationRow("u1","i-u1","r1","p1",7000,"UNIT","other",3L,2L)
        for (bad in listOf(
            historyInput(listOf(purchase), listOf(receipt.copy(purchaseRef = "missing"))),
            historyInput(listOf(purchase), listOf(receipt, receipt)),
            historyInput(listOf(purchase), listOf(receipt.copy(quantityThousandths = 10001))),
            historyInput(listOf(purchase), listOf(receipt.copy(recordedAtMs = 11L))),
            historyInput(listOf(purchase), listOf(receipt), listOf(undo)),
        )) assertNull(projectSmartCompraHistory(bad, "owner", pointer, 10L))
    }

}
