package ar.com.faro.v5.store.reality

import androidx.sqlite.SQLiteConnection
import ar.com.faro.v5.kernel.contracts.CanonicalHashBuilder
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleAction
import ar.com.faro.v5.owner.household.api.HouseholdKitchenUndoReview
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview

/** Compensation only. The caller independently authenticates the origin receipt and the active transaction. */
internal class RealityHousehold16KitchenUndo(private val db: SQLiteConnection) {
    private data class Head(
        val event: String, val revision: Long, val kind: String, val transaction: String,
        val recipeEvent: String = "", val day: Long = 0L, val servings: Long = 0L,
    )

    private data class Change(val revision: Long, val recipe: Boolean, val kind: String, val from: Head?)

    private fun head(table: String, column: String, principal: String, ref: String, before: Long? = null): Head? {
        val recipe = table == "household_kitchen_recipe_revision" && column == "recipe_ref"
        check(recipe || (table == "household_kitchen_meal_event" && column == "meal_ref"))
        val extra = if (recipe) "" else ",recipe_event_ref,meal_day,servings"
        return db.prepare(
            "SELECT event_ref,revision,event_type,transaction_ref$extra FROM $table WHERE principal=? AND $column=?" +
                (if (before == null) "" else " AND revision<?") + " ORDER BY revision DESC LIMIT 1",
        ).use {
            it.bindText(1, principal)
            it.bindText(2, ref)
            before?.let { value -> it.bindLong(3, value) }
            if (!it.step()) null else if (recipe) Head(it.getText(0), it.getLong(1), it.getText(2), it.getText(3))
            else Head(it.getText(0), it.getLong(1), it.getText(2), it.getText(3), it.getText(4), it.getLong(5), it.getLong(6))
        }
    }

    private fun availableRecipeEvent(principal: String, event: String): Boolean =
        db.prepare(
            "SELECT 1 FROM household_kitchen_recipe_revision r WHERE r.principal=? AND r.event_ref=? AND " +
                "r.event_type='SAVE' AND NOT EXISTS (SELECT 1 FROM household_kitchen_recipe_revision n " +
                "WHERE n.principal=r.principal AND n.recipe_ref=r.recipe_ref AND n.revision>r.revision)",
        ).use { it.bindText(1, principal); it.bindText(2, event); it.step() }

    private fun activeMenuReferences(principal: String, recipe: String): Boolean =
        db.prepare(
            "SELECT 1 FROM household_kitchen_meal_event m JOIN household_kitchen_recipe_revision r " +
                "ON r.event_ref=m.recipe_event_ref AND r.principal=m.principal " +
                "WHERE m.principal=? AND r.recipe_ref=? AND m.event_type='PLAN' AND NOT EXISTS " +
                "(SELECT 1 FROM household_kitchen_meal_event n WHERE n.principal=m.principal " +
                "AND n.meal_ref=m.meal_ref AND n.revision>m.revision) LIMIT 1",
        ).use { it.bindText(1, principal); it.bindText(2, recipe); it.step() }

    private fun resolve(u: HouseholdKitchenUndoReview, today: Long): Change? {
        val recipe = u.originalOperation == HouseholdRecipeSaveReview.OPERATION ||
            u.originalOperation == HouseholdKitchenLifecycleAction.DELETE_RECIPE.operationId
        val table = if (recipe) "household_kitchen_recipe_revision" else "household_kitchen_meal_event"
        val column = if (recipe) "recipe_ref" else "meal_ref"
        val current = head(table, column, u.principal, u.target) ?: return null
        val expected = when (u.originalOperation) {
            HouseholdRecipeSaveReview.OPERATION -> "SAVE"
            HouseholdKitchenLifecycleAction.DELETE_RECIPE.operationId -> "DELETE"
            HouseholdKitchenLifecycleAction.PLAN_MEAL.operationId -> "PLAN"
            HouseholdKitchenLifecycleAction.CANCEL_MEAL.operationId -> "CANCEL"
            else -> return null
        }
        if (current.transaction != u.receipt.transactionId.value || current.kind != expected || current.revision == Long.MAX_VALUE)
            return null
        val predecessor = head(table, column, u.principal, u.target, current.revision)
        if ((predecessor?.revision ?: 0L) != current.revision - 1L) return null
        val next = current.revision + 1
        if (recipe) {
            if (predecessor?.kind == "SAVE") return Change(next, true, "SAVE", predecessor)
            if (current.kind == "SAVE" && predecessor == null &&
                !activeMenuReferences(u.principal, u.target)) return Change(next, true, "DELETE", null)
            return null
        }
        if (current.kind == "PLAN" && (predecessor == null || predecessor.kind == "CANCEL"))
            return Change(next, false, "CANCEL", current)
        if (predecessor?.kind == "PLAN" && predecessor.day >= today &&
            availableRecipeEvent(u.principal, predecessor.recipeEvent)) return Change(next, false, "PLAN", predecessor)
        return null
    }

    fun canUndo(u: HouseholdKitchenUndoReview, today: Long): Boolean = resolve(u, today) != null

    fun undo(u: HouseholdKitchenUndoReview, today: Long, transaction: TransactionId): Boolean {
        val next = resolve(u, today) ?: return false
        val event = "kitchen-undo-" + CanonicalHashBuilder.domain("w05.household.kitchen.undo.event.v1")
            .string("transaction", transaction.value).sha256Hex()
        if (next.recipe) {
            val source = next.from
            val valueSQL = if (source == null) "VALUES (?,?,?,?, 'DELETE',NULL,NULL,?)"
                else "SELECT ?,?,?,?,'SAVE',title,base_servings,? FROM household_kitchen_recipe_revision WHERE event_ref=? AND principal=?"
            db.prepare(
                "INSERT INTO household_kitchen_recipe_revision " +
                    "(event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref) " + valueSQL,
            ).use {
                it.bindText(1, event)
                it.bindText(2, u.target)
                it.bindText(3, u.principal)
                it.bindLong(4, next.revision)
                it.bindText(5, transaction.value)
                if (source != null) { it.bindText(6, source.event); it.bindText(7, u.principal) }
                it.step()
            }
            if (source != null) db.prepare(
                "INSERT INTO household_kitchen_recipe_ingredient " +
                    "(recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref) " +
                    "SELECT ?,principal,'SAVE',line,stock_item_ref,unit,quantity_thousandths,source_ref " +
                    "FROM household_kitchen_recipe_ingredient WHERE recipe_event_ref=? AND principal=?",
            ).use { it.bindText(1, event); it.bindText(2, source.event); it.bindText(3, u.principal); it.step() }
        } else {
            val source = checkNotNull(next.from)
            db.prepare(
                "INSERT INTO household_kitchen_meal_event " +
                    "(event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,recipe_event_type,meal_day,servings,transaction_ref) " +
                    "VALUES (?,?,?,?,?,?,'SAVE',?,?,?)",
            ).use {
                it.bindText(1, event)
                it.bindText(2, u.target)
                it.bindText(3, u.principal)
                it.bindLong(4, next.revision)
                it.bindText(5, next.kind)
                it.bindText(6, source.recipeEvent)
                it.bindLong(7, source.day)
                it.bindLong(8, source.servings)
                it.bindText(9, transaction.value)
                it.step()
            }
        }
        return true
    }
}
