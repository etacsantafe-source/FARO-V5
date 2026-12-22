package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.owner.household.api.HouseholdKitchenPreparationReview
import ar.com.faro.v5.owner.household.api.HouseholdKitchenUndoReview
import kotlin.coroutines.startCoroutine

/** Exact immutable selector; neither a UI selection nor a receipt is authority. */
data class Sql16DevPrepTarget(
    val operation: OperationId, val recipe: String, val selection: String,
    val recipeRevision: Long? = null, val mealRevision: Long? = null, val ledgerRevision: Long? = null,
) {
    init {
        require(listOf(recipe, selection).all { it.length in 1..128 && it.none { c -> c <= ' ' || c.code == 127 } })
        require(when (operation) {
            HouseholdKitchenPreparationReview.OPERATION ->
                recipeRevision != null && recipeRevision > 0 && mealRevision != null && mealRevision > 0 &&
                    ledgerRevision != null && ledgerRevision >= 0
            HouseholdKitchenUndoReview.OPERATION -> recipeRevision == null && mealRevision == null && ledgerRevision == null
            else -> false
        })
    }

    internal fun matches(intent: HouseholdKitchenPreparationReview): Boolean =
        operation == HouseholdKitchenPreparationReview.OPERATION && recipe == intent.recipe.value &&
            selection == intent.mealRef && recipeRevision == intent.recipeRevision &&
            mealRevision == intent.mealRevision && ledgerRevision == intent.ledgerRevision

    internal fun matches(undo: HouseholdKitchenUndoReview): Boolean =
        operation == HouseholdKitchenUndoReview.OPERATION && recipe == undo.target &&
            selection == undo.receipt.transactionId.value &&
            undo.originalOperation == HouseholdKitchenPreparationReview.OPERATION
}

data class Sql16DevPrepReceiptKey(val target: Sql16DevPrepTarget, val reviewId: String, val fingerprint: PlanFingerprint) {
    init { require(reviewId.length in 1..128) }
}

/** Separate from Recipe/Menu and read admission. Undo requires its own explicit grant. */
class Sql16DevKitchenPrepAdmission(
    internal val chat: ConversationId, internal val principal: String, internal val epoch: Long,
    internal val isCurrent: () -> Boolean,
    internal val productTarget: Sql16DevPrepTarget? = null,
    internal val receiptOnly: Boolean = false,
    internal val mayUndoPreparation: () -> Boolean = { false },
) {
    init { require(principal.isNotBlank() && epoch > 0L && (!receiptOnly || productTarget != null)) }
}

internal sealed interface Sql16DevKitchenPrepChange {
    data class Prepare(val intent: HouseholdKitchenPreparationReview) : Sql16DevKitchenPrepChange
    data class Undo(val receipt: String, val recipe: String) : Sql16DevKitchenPrepChange
}

class Sql16DevKitchenPrepReview internal constructor(
    internal val admission: Sql16DevKitchenPrepAdmission,
    internal val change: Sql16DevKitchenPrepChange,
    internal val snapshot: ConversationPlanReviewSnapshot,
) {
    val approved get() = snapshot.state == ConversationPlanReviewState.APPROVED
    val compensating get() = change is Sql16DevKitchenPrepChange.Undo
    fun receiptKey(): Sql16DevPrepReceiptKey = Sql16DevPrepReceiptKey(
        checkNotNull(admission.productTarget), snapshot.reviewId, snapshot.planFingerprint)
}

class Sql16DevKitchenPreparationOperator internal constructor(
    private val owner: FileSql16DevRootLeaseOwner, private val root: Sql16DevBootstrapImage.Result,
    private val operation: MaintenanceOperationId, private val pointer: ActiveGenerationPointer,
    private val pin: String, private val admission: Sql16DevKitchenPrepAdmission,
) {
    init {
        val spec = Sql16DevSyntheticEnrollment
        if (root.root.fileName.toString() == spec.PRODUCT_KITCHEN_MENU_ROOT) check(admission.productTarget != null)
        if (admission.productTarget != null) {
            spec.requireProductKitchenMenuIdentity(root.root,
                Sql16DevSyntheticEnrollment.Expected(operation, pointer, root.expectedSealSha256))
            check(admission.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL &&
                admission.chat.value == spec.PRODUCT_KITCHEN_MENU_CHAT)
        }
    }

    private fun <T> exactActor(scope: OperationId, recipe: String, use: (Sql16DevRecipeSaveHost) -> T): T {
        fun allowed(): Boolean = admission.isCurrent() &&
            (scope != HouseholdKitchenUndoReview.OPERATION || admission.mayUndoPreparation())
        check(allowed())
        val actor = Sql16DevRecipeActor(
            admission.principal, admission.epoch,
            { if (allowed()) admission.epoch else 0L }, ::allowed, { false },
            { op, ref -> allowed() && op == scope && ref == recipe },
        )
        return owner.withPinnedRecipeSaveDevOnly(root, operation, pointer, pin, actor, block = use)
    }

    private fun <T> exact(change: Sql16DevKitchenPrepChange, use: (Sql16DevRecipeSaveHost) -> T): T {
        check(!admission.receiptOnly)
        admission.productTarget?.let {
            check(when (change) {
                is Sql16DevKitchenPrepChange.Prepare -> it.matches(change.intent)
                is Sql16DevKitchenPrepChange.Undo -> it.operation == HouseholdKitchenUndoReview.OPERATION &&
                    it.recipe == change.recipe && it.selection == change.receipt
            })
        }
        val (scope, recipe) = when (change) {
            is Sql16DevKitchenPrepChange.Prepare -> {
                val intent = change.intent
                check(intent.principal == admission.principal && intent.chat == admission.chat.value &&
                    intent.epoch == admission.epoch && intent.generation.id == pointer.generationId.value &&
                    intent.generation.sequence == pointer.sequence && intent.mealRef != null)
                HouseholdKitchenPreparationReview.OPERATION to intent.recipe.value
            }
            is Sql16DevKitchenPrepChange.Undo -> HouseholdKitchenUndoReview.OPERATION to change.recipe
        }
        return exactActor(scope, recipe, use)
    }

    fun review(intent: HouseholdKitchenPreparationReview, requestId: String): Sql16DevKitchenPrepReview? {
        if (admission.receiptOnly || admission.productTarget?.matches(intent) == false) return null
        val change = Sql16DevKitchenPrepChange.Prepare(intent)
        return exact(change) { host ->
            direct { host.submitPreparation(admission.chat, requestId, intent) }
                ?.takeIf { it.state == ConversationPlanReviewState.PENDING }
                ?.let { Sql16DevKitchenPrepReview(admission, change, it) }
        }
    }

    fun reviewUndo(receipt: String, recipe: String, requestId: String): Sql16DevKitchenPrepReview? {
        if (admission.receiptOnly || !admission.isCurrent() || !admission.mayUndoPreparation()) return null
        admission.productTarget?.let {
            if (it.operation != HouseholdKitchenUndoReview.OPERATION || it.recipe != recipe || it.selection != receipt) return null
        }
        if (receipt.isBlank() || receipt.length > 128 || recipe.isBlank() || recipe.length > 128) return null
        val change = Sql16DevKitchenPrepChange.Undo(receipt, recipe)
        return exact(change) { host ->
            val source = direct { host.reviews(admission.chat) }.singleOrNull {
                it.state == ConversationPlanReviewState.COMMITTED && it.receipt?.transactionId?.value == receipt
            } ?: return@exact null
            direct { host.submitBoundPreparationUndo(source.context(), recipe, requestId) }
                ?.takeIf { it.state == ConversationPlanReviewState.PENDING }
                ?.let { Sql16DevKitchenPrepReview(admission, change, it) }
        }
    }

    fun approve(review: Sql16DevKitchenPrepReview): Sql16DevKitchenPrepReview? {
        if (admission.receiptOnly || review.admission !== admission || review.snapshot.state != ConversationPlanReviewState.PENDING) return null
        return exact(review.change) { host ->
            direct { host.approve(review.snapshot.context()) }
                ?.takeIf { it.state == ConversationPlanReviewState.APPROVED &&
                    it.planFingerprint == review.snapshot.planFingerprint }
                ?.let { Sql16DevKitchenPrepReview(admission, review.change, it) }
        }
    }

    fun confirm(review: Sql16DevKitchenPrepReview): Sql16DevRecipeMenuOutcome {
        if (admission.receiptOnly || review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.change) { it.apply(review.snapshot.context()).result() }
    }

    fun checkReceipt(review: Sql16DevKitchenPrepReview): Sql16DevRecipeMenuOutcome {
        if (admission.productTarget != null || admission.receiptOnly || review.admission !== admission || !review.approved) return Sql16DevRecipeMenuOutcome.Denied
        return exact(review.change) { host ->
            val found = direct { host.reviews(admission.chat) }.singleOrNull {
                it.reviewId == review.snapshot.reviewId && it.planFingerprint == review.snapshot.planFingerprint
            } ?: return@exact Sql16DevRecipeMenuOutcome.Denied
            if (found.state == ConversationPlanReviewState.COMMITTED) {
                // The terminal context can only re-observe its own immutable receipt.
                host.apply(found.context()).result()
            } else {
                host.reconcile(found.context()).result()
            }
        }
    }

    /** No live Review or new Apply is accepted on this recovery-only path. */
    fun checkProductReceipt(key: Sql16DevPrepReceiptKey): Sql16DevRecipeMenuOutcome {
        if (!admission.receiptOnly || admission.productTarget != key.target || !admission.isCurrent() ||
            (key.target.operation == HouseholdKitchenUndoReview.OPERATION && !admission.mayUndoPreparation()))
            return Sql16DevRecipeMenuOutcome.Denied
        return exactActor(key.target.operation, key.target.recipe) { host ->
            direct { host.checkExactPrepReceipt(admission.chat, key) }.result()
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
