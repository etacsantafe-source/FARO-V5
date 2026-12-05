package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit.GRAM
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit.KILOGRAM
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HouseholdRecipePreviewTest {
    @Test
    fun scalesAnExactRatio() {
        val snapshot = recipe().preview(3)
        assertEquals(1500L, snapshot.ingredients.single().quantity.thousandths)
        assertEquals(3, snapshot.servings)
    }

    @Test
    fun roundsFractionalThousandthsUp() {
        assertEquals(2L, recipe(3, listOf(line(5))).preview(1).ingredients.single().quantity.thousandths)
    }

    @Test
    fun rejectsNonpositiveServings() {
        assertThrows(IllegalArgumentException::class.java) { recipe(0) }
        assertThrows(IllegalArgumentException::class.java) { recipe().preview(0) }
        assertThrows(IllegalArgumentException::class.java) { recipe().preview(-1) }
    }

    @Test
    fun rejectsAggregateAndScaledOverflow() {
        val maximum = Int.MAX_VALUE.toLong()
        assertThrows(IllegalArgumentException::class.java) { recipe(1, listOf(line(maximum), line(1))).preview(1) }
        assertThrows(IllegalArgumentException::class.java) { recipe(1, listOf(line(maximum))).preview(2) }
        assertEquals(maximum, recipe(Int.MAX_VALUE, listOf(line(maximum))).preview(Int.MAX_VALUE)
            .ingredients.single().quantity.thousandths)
    }

    @Test
    fun combinesOnlyMatchingStockUnitAndSourceBeforeRounding() {
        val snapshot = recipe(3, listOf(line(1, source = "x"), line(2, source = "x"), line(1, source = "y")))
            .preview(1)
        assertEquals(listOf(line(1, source = "x"), line(1, source = "y")), snapshot.ingredients)
    }

    @Test
    fun isolatesEachPreviewFromInputChanges() {
        val input = mutableListOf(line(1000))
        val recipe = recipe(2, input)
        val first = recipe.preview(2)
        input.clear()
        assertEquals(2000L, recipe.preview(4).ingredients.single().quantity.thousandths)
        assertEquals(listOf(line(1000)), first.ingredients)
        assertEquals(first, recipe.preview(2))
    }

    @Test
    fun keepsGramsAndKilogramsSeparate() {
        val lines = listOf(line(1000), line(1, unit = KILOGRAM))
        assertEquals(lines, recipe(1, lines).preview(1).ingredients)
    }

    @Test
    fun ordersLinesCanonically() {
        val lines = listOf(line(3, stock = "pear"), line(2, source = "b"), line(1))
        val preview = recipe(1, lines).preview(1)
        assertEquals(lines.reversed(), preview.ingredients)
        assertEquals(preview, recipe(1, lines.reversed()).preview(1))
    }

    @Test
    fun rejectsMalformedReferencesAndRevision() {
        assertThrows(IllegalArgumentException::class.java) { HouseholdRecipeId("") }
        assertThrows(IllegalArgumentException::class.java) { line(1, stock = "bad ref") }
        assertThrows(IllegalArgumentException::class.java) { line(1, source = "bad\nref") }
        assertThrows(IllegalArgumentException::class.java) { recipe(revision = -1) }
    }

    @Test
    fun distinguishesUnspecifiedAndEmptySource() {
        assertNull(recipe().preview(2).ingredients.single().sourceRef)
        assertThrows(IllegalArgumentException::class.java) { line(1, source = "") }
        assertThrows(IllegalArgumentException::class.java) { recipe(ingredients = emptyList()) }
    }

    @Test
    fun leavesAvailabilityUnknownAndNeverSuppliesAnOrigin() {
        val preview = recipe().preview(4)
        assertEquals(HouseholdRecipeAvailability.UNKNOWN, preview.availability)
        assertNull(preview.ingredients.single().sourceRef)
    }

    @Test
    fun fingerprintIsStableForEquivalentInputsAndBoundToRevisionAndServings() {
        val original = recipe(1, listOf(line(1), line(2)))
        val fingerprint = original.preview(1).fingerprint
        assertTrue(fingerprint.matches(Regex("[a-f0-9]{64}")))
        assertEquals(fingerprint, recipe(1, listOf(line(3))).preview(1).fingerprint)
        assertNotEquals(fingerprint, original.preview(2).fingerprint)
        assertNotEquals(fingerprint, recipe(1, listOf(line(3)), revision = 2).preview(1).fingerprint)
    }

    private fun recipe(
        servings: Int = 2,
        ingredients: List<HouseholdRecipeIngredient> = listOf(line(1000)),
        revision: Long = 1,
    ) = HouseholdRecipe(HouseholdRecipeId("recipe-1"), "Fruit salad", servings, ingredients, revision)

    private fun line(
        quantity: Long,
        unit: HouseholdNeedUnit = GRAM,
        stock: String = "apple",
        source: String? = null,
    ) = HouseholdRecipeIngredient(
        HouseholdRecipeStockItemRef(stock), HouseholdNeedQuantity(quantity, unit),
        source?.let(::HouseholdRecipeSourceRef),
    )
}
