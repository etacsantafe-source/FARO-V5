package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleAction
import ar.com.faro.v5.owner.household.api.HouseholdKitchenLifecycleChange
import ar.com.faro.v5.owner.household.api.HouseholdRecipe
import ar.com.faro.v5.owner.household.api.HouseholdRecipeId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSaveReview
import kotlin.coroutines.startCoroutine

/** An immutable selector, not a grant or an Apply capability. */
data class Sql16DevMenuTarget(val operation: OperationId, val ref: String) {
    init {
        require(ref.isNotBlank() && ref.length <= 128 &&
            (operation == HouseholdRecipeSaveReview.OPERATION ||
                HouseholdKitchenLifecycleAction.entries.any { it.operationId == operation }))
    }
}

data class Sql16DevMenuReceiptKey(val target: Sql16DevMenuTarget, val reviewId: String, val fingerprint: PlanFingerprint) {
    init { require(reviewId.isNotBlank() && reviewId.length <= 128) }
}

/** Trusted DEV admission, separate from the pin or any read ticket. No UI payload can create it. */
class Sql16DevRecipeMenuAdmission(
    internal val chat: ConversationId, internal val principal: String, internal val epoch: Long,
    internal val isCurrent: () -> Boolean,
    internal val exactSave: HouseholdRecipeId? = null,
    internal val receiptOnly: Boolean = false,
    internal val allowReconciliation: Boolean = false,
    internal val menuTarget: Sql16DevMenuTarget? = null,
) {
    init {
        require(principal.isNotBlank() && epoch > 0 && (!receiptOnly || exactSave != null || menuTarget != null) &&
            (!allowReconciliation || receiptOnly) && (exactSave == null || menuTarget == null))
    }
}

/** Narrow commands. There is intentionally no preparation, stock, Undo, or generic Apply method. */
sealed interface Sql16DevRecipeMenuIntent {
    data class Save(val recipe: HouseholdRecipe) : Sql16DevRecipeMenuIntent
    data class Change(val change: HouseholdKitchenLifecycleChange) : Sql16DevRecipeMenuIntent
}

class Sql16DevRecipeMenuReview internal constructor(
    internal val admission: Sql16DevRecipeMenuAdmission,
    internal val operation: OperationId,
    internal val ref: String,
    internal val snapshot: ConversationPlanReviewSnapshot,
) {
    fun receiptKey(): Sql16DevMenuReceiptKey = Sql16DevMenuReceiptKey(
        Sql16DevMenuTarget(operation, ref), snapshot.reviewId, snapshot.planFingerprint)
    val approved: Boolean get() = snapshot.state == ConversationPlanReviewState.APPROVED
}

sealed interface Sql16DevRecipeMenuOutcome {
    data class Committed(val receipt: String) : Sql16DevRecipeMenuOutcome
    data object Denied : Sql16DevRecipeMenuOutcome
    data object CheckRequired : Sql16DevRecipeMenuOutcome
}

/** No owner, callback-returned capability, or canonical Workspace port escapes this binding. */
class Sql16DevRecipeMenuOperator internal constructor(
    private val owner: FileSql16DevRootLeaseOwner,
    private val image: Sql16DevBootstrapImage.Result,
    private val operation: MaintenanceOperationId,
    private val generation: ActiveGenerationPointer,
    private val pin: String,
    private val admission: Sql16DevRecipeMenuAdmission,
) {
    init {
        if (admission.menuTarget != null) {
            val spec = Sql16DevSyntheticEnrollment
            spec.requireProductKitchenMenuIdentity(image.root,
                Sql16DevSyntheticEnrollment.Expected(operation, generation, image.expectedSealSha256))
            check(admission.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL &&
                admission.chat.value == spec.PRODUCT_KITCHEN_MENU_CHAT)
        }
    }

    private fun <T> exact(id: OperationId, ref: String, action: (Sql16DevRecipeSaveHost) -> T): T {
        check(admission.isCurrent())
        admission.exactSave?.let { check(id == HouseholdRecipeSaveReview.OPERATION && ref == it.value) }
        admission.menuTarget?.let { check(id == it.operation && ref == it.ref) }
        val actor = Sql16DevRecipeActor(
            admission.principal, admission.epoch, { if (admission.isCurrent()) admission.epoch else 0L },
            admission.isCurrent,
            { id == HouseholdRecipeSaveReview.OPERATION && it.value == ref },
            { actual, target -> actual == id && target == ref },
        )
        return owner.withPinnedRecipeSaveDevOnly(image, operation, generation, pin, actor, block = action)
    }

    fun review(intent: Sql16DevRecipeMenuIntent, requestId: String): Sql16DevRecipeMenuReview? {
        if (admission.receiptOnly) return null
        admission.exactSave?.let {
            val recipe = (intent as? Sql16DevRecipeMenuIntent.Save)?.recipe ?: return null
            if (recipe.id != it || recipe.revision != 0L || recipe.ingredients.any { line -> line.sourceRef != null }) return null
        }
        val (id, ref) = when (intent) {
            is Sql16DevRecipeMenuIntent.Save -> HouseholdRecipeSaveReview.OPERATION to intent.recipe.id.value
            is Sql16DevRecipeMenuIntent.Change -> intent.change.action.operationId to intent.change.ref
        }
        if (admission.menuTarget?.let { it.operation != id || it.ref != ref } == true) return null
        return exact(id, ref) { host ->
            direct {
                when (intent) {
                    is Sql16DevRecipeMenuIntent.Save -> host.submit(admission.chat, requestId, intent.recipe)
                    is Sql16DevRecipeMenuIntent.Change -> host.submitLifecycle(admission.chat, requestId, intent.change)
                }
            }?.takeIf { it.state == ConversationPlanReviewState.PENDING }?.let {
                Sql16DevRecipeMenuReview(admission, id, ref, it)
            }
        }
    }

    fun approve(review: Sql16DevRecipeMenuReview): Sql16DevRecipeMenuReview? {
        if (admission.receiptOnly || review.admission !== admission || review.snapshot.state != ConversationPlanReviewState.PENDING) return null
        return exact(review.operation, review.ref) { host ->
            direct { host.approve(review.snapshot.context()) }
                ?.takeIf { it.state == ConversationPlanReviewState.APPROVED && it.planFingerprint == review.snapshot.planFingerprint }
                ?.let { Sql16DevRecipeMenuReview(admission, review.operation, review.ref, it) }
        }
    }

    fun confirm(review: Sql16DevRecipeMenuReview): Sql16DevRecipeMenuOutcome {
        if (admission.receiptOnly || review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.operation, review.ref) { it.apply(review.snapshot.context()).outcome() }
    }

    fun checkReceipt(review: Sql16DevRecipeMenuReview): Sql16DevRecipeMenuOutcome {
        if (admission.receiptOnly || review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.operation, review.ref) { host ->
            val current = direct { host.reviews(admission.chat) }.singleOrNull {
                it.reviewId == review.snapshot.reviewId && it.planFingerprint == review.snapshot.planFingerprint
            } ?: return@exact Sql16DevRecipeMenuOutcome.Denied
            if (current.state == ConversationPlanReviewState.COMMITTED) {
                // This branch of apply only re-observes the exact durable receipt for COMMITTED.
                host.apply(current.context()).outcome()
            } else {
                host.reconcile(current.context()).outcome()
            }
        }
    }

    /** Fresh, receipt-only admission. The key merely selects immutable durable evidence. */
    fun checkMenuReceipt(key: Sql16DevMenuReceiptKey): Sql16DevRecipeMenuOutcome {
        if (!admission.receiptOnly || !admission.allowReconciliation || admission.menuTarget != key.target)
            return Sql16DevRecipeMenuOutcome.Denied
        return exact(key.target.operation, key.target.ref) { host ->
            direct { host.checkExactMenuReceipt(admission.chat, key) }.outcome()
        }
    }

    /** For the restricted single-recipe principal only. Never calls Apply or recovery writers. */
    fun observeExactRecipeReceipt(): Sql16DevRecipeMenuOutcome {
        val recipe = admission.exactSave ?: return Sql16DevRecipeMenuOutcome.Denied
        return exact(HouseholdRecipeSaveReview.OPERATION, recipe.value) {
            direct { it.observeExactRecipeReceipt(admission.chat, recipe) }.outcome()
        }
    }

    /** An explicit Cocina-only authorization can acknowledge an existing COMMITTED receipt in Workspace. */
    fun reconcileExactRecipeReceipt(): Sql16DevRecipeMenuOutcome {
        val recipe = admission.exactSave ?: return Sql16DevRecipeMenuOutcome.Denied
        if (!admission.receiptOnly || !admission.allowReconciliation) return Sql16DevRecipeMenuOutcome.Denied
        return exact(HouseholdRecipeSaveReview.OPERATION, recipe.value) {
            direct { it.reconcileExactRecipeReceipt(admission.chat, recipe) }.outcome()
        }
    }

    private fun ReviewedConversationApplyResult.outcome(): Sql16DevRecipeMenuOutcome = when (this) {
        is ReviewedConversationApplyResult.Committed -> Sql16DevRecipeMenuOutcome.Committed(receipt.transactionId.value)
        is ReviewedConversationApplyResult.Denied -> Sql16DevRecipeMenuOutcome.Denied
        ReviewedConversationApplyResult.RecoveryRequired -> Sql16DevRecipeMenuOutcome.CheckRequired
    }

    private fun <T> direct(call: suspend () -> T): T {
        var result: Result<T>? = null
        call.startCoroutine(object : kotlin.coroutines.Continuation<T> {
            override val context = kotlin.coroutines.EmptyCoroutineContext
            override fun resumeWith(outcome: Result<T>) { result = outcome }
        })
        // Only the current synchronous SQLite DEV port is admitted while the owner lock is borrowed.
        return checkNotNull(result) { "SQL16 DEV recipe menu command must not suspend" }.getOrThrow()
    }
}
