package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import java.util.Collections

@JvmInline
value class HouseholdRecipeId(val value: String) {
    init { requireRecipeToken(value) }
}

@JvmInline
value class HouseholdRecipeStockItemRef(val value: String) {
    init { requireRecipeToken(value) }
}

@JvmInline
value class HouseholdRecipeSourceRef(val value: String) {
    init { requireRecipeToken(value) }
}

private fun requireRecipeToken(value: String) {
    require(value.length in 1..128 && value.none { it.isWhitespace() || it.isISOControl() } &&
        Charsets.UTF_8.newEncoder().canEncode(value)) {
        "Recipe references must be opaque tokens of 1..128 characters"
    }
}

data class HouseholdRecipeIngredient(
    val stockItemRef: HouseholdRecipeStockItemRef,
    val quantity: HouseholdNeedQuantity,
    val sourceRef: HouseholdRecipeSourceRef? = null,
)

class HouseholdRecipe(
    val id: HouseholdRecipeId,
    val name: String,
    val baseServings: Int,
    ingredients: List<HouseholdRecipeIngredient>,
    val revision: Long,
) {
    val ingredients: List<HouseholdRecipeIngredient> = Collections.unmodifiableList(ingredients.toList())

    init {
        require(name.length in 1..160 && name.isNotBlank() && name == name.trim() &&
            name.none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(name)) { "Recipe name must be nonblank and trimmed" }
        require(baseServings > 0) { "Base servings must be positive" }
        require(this.ingredients.isNotEmpty()) { "A recipe requires at least one ingredient" }
        require(revision >= 0) { "Recipe revision must be nonnegative" }
    }
}

enum class HouseholdRecipeAvailability { UNKNOWN }

data class HouseholdRecipePreview(
    val recipeId: HouseholdRecipeId,
    val revision: Long,
    val servings: Int,
    val ingredients: List<HouseholdRecipeIngredient>,
    val fingerprint: String,
) {
    val availability: HouseholdRecipeAvailability get() = HouseholdRecipeAvailability.UNKNOWN
}

private data class RecipeIngredientKey(
    val stockItemRef: HouseholdRecipeStockItemRef,
    val unit: HouseholdNeedUnit,
    val sourceRef: HouseholdRecipeSourceRef?,
)

private val recipeIngredientOrder = compareBy<RecipeIngredientKey>(
    { it.stockItemRef.value }, { it.unit.name }, { it.sourceRef?.value },
)

/** Projects requested quantities in thousandths, rounding each combined line up. */
fun HouseholdRecipe.preview(servings: Int): HouseholdRecipePreview {
    require(servings > 0) { "Requested servings must be positive" }
    val baseLines = sortedMapOf<RecipeIngredientKey, Long>(recipeIngredientOrder)
    for (ingredient in ingredients) {
        val key = RecipeIngredientKey(ingredient.stockItemRef, ingredient.quantity.unit, ingredient.sourceRef)
        val total = baseLines.getOrDefault(key, 0L) + ingredient.quantity.thousandths
        require(total <= Int.MAX_VALUE) { "Combined recipe ingredient quantity overflow" }
        baseLines[key] = total
    }
    val scaledLines = baseLines.map { (key, quantity) ->
        val numerator = quantity * servings
        val rounded = numerator / baseServings + if (numerator % baseServings == 0L) 0L else 1L
        HouseholdRecipeIngredient(key.stockItemRef, HouseholdNeedQuantity(rounded, key.unit), key.sourceRef)
    }
    return HouseholdRecipePreview(
        id, revision, servings, Collections.unmodifiableList(scaledLines), previewFingerprint(servings, baseLines),
    )
}

private fun HouseholdRecipe.previewFingerprint(servings: Int, baseLines: Map<RecipeIngredientKey, Long>): String {
    val hash = CanonicalHashBuilder.domain("household.recipe.preview.v1")
        .string("recipe-id", id.value)
        .string("name", name)
        .string("revision", revision.toString())
        .string("base-servings", baseServings.toString())
        .string("servings", servings.toString())
    for ((key, quantity) in baseLines) {
        hash.string("stock-item", key.stockItemRef.value)
            .string("unit", key.unit.name)
            .string("source-ref", key.sourceRef?.value.orEmpty())
            .string("base-thousandths", quantity.toString())
    }
    return hash.sha256Hex()
}
