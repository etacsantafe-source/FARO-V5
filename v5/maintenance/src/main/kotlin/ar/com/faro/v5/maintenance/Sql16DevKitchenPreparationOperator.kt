package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.owner.household.api.HouseholdKitchenPreparationReview
import kotlin.coroutines.startCoroutine

/** Separate from the Recipe/Menu or read grant. Holds no process or stock authority outside this binding. */
class Sql16DevKitchenPrepAdmission(
    internal val chat: ConversationId, internal val principal: String, internal val epoch: Long,
    internal val isCurrent: () -> Boolean,
) { init { require(principal.isNotBlank() && epoch > 0L) } }

class Sql16DevKitchenPrepReview internal constructor(
    internal val admission: Sql16DevKitchenPrepAdmission,
    internal val intent: HouseholdKitchenPreparationReview,
    internal val snapshot: ConversationPlanReviewSnapshot,
) { val approved get() = snapshot.state == ConversationPlanReviewState.APPROVED }

class Sql16DevKitchenPreparationOperator internal constructor(
    private val owner: FileSql16DevRootLeaseOwner, private val root: Sql16DevBootstrapImage.Result,
    private val operation: MaintenanceOperationId, private val pointer: ActiveGenerationPointer,
    private val pin: String, private val admission: Sql16DevKitchenPrepAdmission,
) {
    private fun <T> exact(intent: HouseholdKitchenPreparationReview, use: (Sql16DevRecipeSaveHost) -> T): T {
        check(admission.isCurrent() && intent.principal == admission.principal && intent.chat == admission.chat.value &&
            intent.epoch == admission.epoch && intent.generation.id == pointer.generationId.value &&
            intent.generation.sequence == pointer.sequence && intent.mealRef != null)
        val actor = Sql16DevRecipeActor(
            admission.principal, admission.epoch,
            { if (admission.isCurrent()) admission.epoch else 0L }, admission.isCurrent, { false },
            { op, ref -> op == HouseholdKitchenPreparationReview.OPERATION && ref == intent.recipe.value },
        )
        return owner.withPinnedRecipeSaveDevOnly(root, operation, pointer, pin, actor, block = use)
    }

    fun review(intent: HouseholdKitchenPreparationReview, requestId: String): Sql16DevKitchenPrepReview? =
        exact(intent) { host ->
            direct { host.submitPreparation(admission.chat, requestId, intent) }
                ?.takeIf { it.state == ConversationPlanReviewState.PENDING }
                ?.let { Sql16DevKitchenPrepReview(admission, intent, it) }
        }

    fun approve(review: Sql16DevKitchenPrepReview): Sql16DevKitchenPrepReview? {
        if (review.admission !== admission || review.snapshot.state != ConversationPlanReviewState.PENDING) return null
        return exact(review.intent) { host ->
            direct { host.approve(review.snapshot.context()) }
                ?.takeIf { it.state == ConversationPlanReviewState.APPROVED &&
                    it.planFingerprint == review.snapshot.planFingerprint }
                ?.let { Sql16DevKitchenPrepReview(admission, review.intent, it) }
        }
    }

    fun confirm(review: Sql16DevKitchenPrepReview): Sql16DevRecipeMenuOutcome {
        if (review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.intent) { it.apply(review.snapshot.context()).result() }
    }

    fun checkReceipt(review: Sql16DevKitchenPrepReview): Sql16DevRecipeMenuOutcome {
        if (review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.intent) { host ->
            val found = direct { host.reviews(admission.chat) }.singleOrNull {
                it.reviewId == review.snapshot.reviewId && it.planFingerprint == review.snapshot.planFingerprint
            } ?: return@exact Sql16DevRecipeMenuOutcome.Denied
            if (found.state == ConversationPlanReviewState.COMMITTED) {
                // Only read back the matching immutable receipt using the exact terminal revision.
                host.apply(found.context()).result()
            } else {
                host.reconcile(found.context()).result()
            }
        }
    }

    private fun ReviewedConversationApplyResult.result() = when (this) {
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
        return checkNotNull(result) { "SQL16 DEV preparation port suspended" }.getOrThrow()
    }
}
