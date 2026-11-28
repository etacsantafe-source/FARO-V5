package ar.com.faro.v5.store.reality

import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit

enum class KitchenRecipeChange { SAVE, DELETE }
enum class KitchenMealChange { PLAN, CANCEL }
enum class KitchenPreparationChange { PREPARED, UNDO }
enum class KitchenFoodChange { CONFIRM_LEFTOVER, USE, UNDO }

data class KitchenRecipeRow(
    val eventRef: String, val recipeRef: String, val principal: String, val revision: Long,
    val type: KitchenRecipeChange, val title: String?, val baseServings: Int?, val transactionRef: String,
)

data class KitchenIngredientRow(
    val recipeEventRef: String, val principal: String, val line: Int, val stockItemRef: String,
    val unit: HouseholdNeedUnit, val thousandths: Int, val sourceRef: String?,
)

data class KitchenMealRow(
    val eventRef: String, val mealRef: String, val principal: String, val revision: Long,
    val type: KitchenMealChange, val recipeEventRef: String, val day: Long, val servings: Int,
    val transactionRef: String,
)

data class KitchenPreparationRow(
    val eventRef: String, val principal: String, val type: KitchenPreparationChange,
    val recipeEventRef: String, val mealEventRef: String?, val originRef: String?,
    val servings: Int, val transactionRef: String,
)

data class KitchenConsumptionLink(
    val stockEventRef: String, val preparationEventRef: String, val principal: String,
    val type: KitchenPreparationChange,
)

data class KitchenPreparedFoodRow(
    val eventRef: String, val preparationEventRef: String, val principal: String,
    val type: KitchenFoodChange, val originRef: String?, val unit: HouseholdNeedUnit,
    val thousandths: Int, val revision: Long, val transactionRef: String,
)

data class Household16KitchenBackupRows(
    val recipes: List<KitchenRecipeRow> = emptyList(),
    val ingredients: List<KitchenIngredientRow> = emptyList(),
    val meals: List<KitchenMealRow> = emptyList(),
    val preparations: List<KitchenPreparationRow> = emptyList(),
    val consumptionLinks: List<KitchenConsumptionLink> = emptyList(),
    val preparedFood: List<KitchenPreparedFoodRow> = emptyList(),
)
