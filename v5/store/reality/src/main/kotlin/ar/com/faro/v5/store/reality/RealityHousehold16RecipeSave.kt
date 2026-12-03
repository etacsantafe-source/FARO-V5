package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview
import ar.com.faro.v5.owner.household.api.HouseholdReviewGeneration

/** Trusted DEV host binding. This is not a plan approval or a production grant. */
class Household16RecipeDevWriteAdmission(
    val principal: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    private val requireLive: () -> Unit,
) {
    init { require(principal.isNotBlank() && epoch > 0L) }

    internal fun checkLive() = requireLive()
    internal fun matches(review: HouseholdRecipeSaveReview): Boolean =
        review.principal == principal && review.generation == generation && review.epoch == epoch
}

internal class RealityHousehold16RecipeSave(private val db: SQLiteConnection) {
    fun canSave(review: HouseholdRecipeSaveReview): Boolean {
        val recipe = review.recipe
        return db.prepare(
            "SELECT revision,event_type FROM household_kitchen_recipe_revision " +
                "WHERE principal=? AND recipe_ref=? ORDER BY revision DESC LIMIT 1",
        ).use {
            it.bindText(1, review.principal)
            it.bindText(2, recipe.id.value)
            if (!it.step()) recipe.revision == 0L
            else it.getLong(0) == recipe.revision && it.getText(1) == "SAVE"
        }
    }

    /** Must run in the real Apply transaction. The deferred FK rejects a no-receipt commit. */
    fun insert(review: HouseholdRecipeSaveReview, transaction: TransactionId): Boolean {
        if (!canSave(review)) return false
        val recipe = review.recipe
        val event = "recipe-save-" + CanonicalHashBuilder.domain("w05.household.recipe.save.event.v1")
            .string("principal", review.principal).string("transaction", transaction.value).sha256Hex()
        db.prepare(
            "INSERT INTO household_kitchen_recipe_revision " +
                "(event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref) " +
                "VALUES (?,?,?,?,'SAVE',?,?,?)",
        ).use {
            it.bindText(1, event)
            it.bindText(2, recipe.id.value)
            it.bindText(3, review.principal)
            it.bindLong(4, Math.addExact(recipe.revision, 1L))
            it.bindText(5, recipe.name)
            it.bindLong(6, recipe.baseServings.toLong())
            it.bindText(7, transaction.value)
            it.step()
        }
        db.prepare(
            "INSERT INTO household_kitchen_recipe_ingredient " +
                "(recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref) " +
                "VALUES (?,?,'SAVE',?,?,?,?,?)",
        ).use { insert ->
            recipe.ingredients.forEachIndexed { index, line ->
                insert.bindText(1, event)
                insert.bindText(2, review.principal)
                insert.bindLong(3, index.toLong())
                insert.bindText(4, line.stockItemRef.value)
                insert.bindText(5, line.quantity.unit.name)
                insert.bindLong(6, line.quantity.thousandths)
                val source = line.sourceRef
                if (source == null) insert.bindNull(7) else insert.bindText(7, source.value)
                insert.step()
                insert.reset()
            }
        }
        return true
    }
}
