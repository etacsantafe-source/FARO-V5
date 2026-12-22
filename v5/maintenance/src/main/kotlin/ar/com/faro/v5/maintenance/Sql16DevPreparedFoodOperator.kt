package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewSnapshot
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.owner.household.api.*
import kotlin.coroutines.startCoroutine

enum class Sql16DevFoodKind { MEASURE, USE, UNDO }

/** Separate typed grant; preparation and measurement share an operation ID, not authority. */
data class Sql16DevFoodTarget(
    val kind: Sql16DevFoodKind,
    val prepRef: String, val prepReceipt: String, val revision: Long,
    val unit: HouseholdNeedUnit, val thousandths: Int, val lotRef: String? = null,
    val originReceipt: String? = null, val originAction: HouseholdPreparedFoodAction? = null,
) {
    init {
        require(listOfNotNull(prepRef, prepReceipt, lotRef, originReceipt).all {
            it.length in 1..128 && it.none { c -> c <= ' ' || c.code == 127 }
        })
        require(revision in 0L until Long.MAX_VALUE && thousandths > 0)
        require(when (kind) {
            Sql16DevFoodKind.MEASURE -> lotRef == null && originReceipt == null && originAction == null
            Sql16DevFoodKind.USE -> lotRef != null && originReceipt == null && originAction == null
            Sql16DevFoodKind.UNDO -> originReceipt != null && originAction != null && revision > 0 &&
                (lotRef != null) == (originAction == HouseholdPreparedFoodAction.USE)
        })
    }

    val operation: OperationId get() = when (kind) {
        Sql16DevFoodKind.MEASURE -> HouseholdPreparedFoodAction.CONFIRM_LEFTOVER.operation
        Sql16DevFoodKind.USE -> HouseholdPreparedFoodAction.USE.operation
        Sql16DevFoodKind.UNDO -> HouseholdKitchenUndoReview.OPERATION
    }
    internal fun matchesFood(intent: HouseholdPreparedFoodReview): Boolean =
        kind != Sql16DevFoodKind.UNDO && intent.action ==
            (if (kind == Sql16DevFoodKind.MEASURE) HouseholdPreparedFoodAction.CONFIRM_LEFTOVER else HouseholdPreparedFoodAction.USE) &&
            prepRef == intent.prepRef && prepReceipt == intent.prepTransactionRef &&
            revision == intent.expectedRevision && unit == intent.unit && thousandths == intent.thousandths &&
            lotRef == intent.sourceRef

    internal fun matchesOrigin(intent: HouseholdPreparedFoodReview, receipt: String): Boolean =
        kind == Sql16DevFoodKind.UNDO && originReceipt == receipt && originAction == intent.action &&
            prepRef == intent.prepRef && prepReceipt == intent.prepTransactionRef &&
            revision == intent.expectedRevision + 1L && unit == intent.unit &&
            thousandths == intent.thousandths && lotRef == intent.sourceRef
}

data class Sql16DevFoodReceiptKey(val target: Sql16DevFoodTarget, val reviewId: String, val fingerprint: PlanFingerprint) {
    init { require(reviewId.length in 1..128 && reviewId.none { it <= ' ' || it.code == 127 }) }
}

class Sql16DevPreparedFoodAdmission(
    internal val chat: ConversationId, internal val principal: String, internal val epoch: Long,
    internal val isCurrent: () -> Boolean, internal val target: Sql16DevFoodTarget,
    internal val receiptOnly: Boolean = false,
) {
    init { require(principal.isNotBlank() && epoch > 0L) }
    internal fun actor(): Sql16DevRecipeActor = Sql16DevRecipeActor(
        principal, epoch, { if (isCurrent()) epoch else 0L }, isCurrent, { false },
        mayChange = { op, ref -> isCurrent() && target.kind != Sql16DevFoodKind.MEASURE &&
            op == target.operation && ref == target.prepRef },
        mayMeasureLeftover = { ref -> isCurrent() && target.kind == Sql16DevFoodKind.MEASURE && ref == target.prepRef },
        productFoodTarget = target, productFoodReceiptOnly = receiptOnly,
    )
}

class Sql16DevPreparedFoodDraft internal constructor(
    internal val admission: Sql16DevPreparedFoodAdmission,
    internal val snapshot: ConversationPlanReviewSnapshot,
) {
    val approved get() = snapshot.state == ConversationPlanReviewState.APPROVED
    fun receiptKey() = Sql16DevFoodReceiptKey(admission.target, snapshot.reviewId, snapshot.planFingerprint)
}

class Sql16DevPreparedFoodOperator internal constructor(
    private val owner: FileSql16DevRootLeaseOwner, private val root: Sql16DevBootstrapImage.Result,
    private val operation: MaintenanceOperationId, private val pointer: ActiveGenerationPointer,
    private val pin: String, private val admission: Sql16DevPreparedFoodAdmission,
) {
    init {
        val spec = Sql16DevSyntheticEnrollment
        spec.requireProductKitchenMenuIdentity(root.root,
            Sql16DevSyntheticEnrollment.Expected(operation, pointer, root.expectedSealSha256))
        check(admission.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL &&
            admission.chat.value == spec.PRODUCT_KITCHEN_MENU_CHAT)
    }

    private fun <T> exact(block: (Sql16DevRecipeSaveHost) -> T): T {
        check(admission.isCurrent())
        return owner.withPinnedRecipeSaveDevOnly(root, operation, pointer, pin, admission.actor(), block = block)
    }

    fun review(intent: HouseholdPreparedFoodReview, requestId: String): Sql16DevPreparedFoodDraft? {
        if (admission.receiptOnly || !admission.target.matchesFood(intent) ||
            intent.principal != admission.principal || intent.chat != admission.chat.value ||
            intent.epoch != admission.epoch || intent.generation.id != pointer.generationId.value ||
            intent.generation.sequence != pointer.sequence) return null
        return exact { host -> direct { host.submitPreparedFood(admission.chat, requestId, intent) }
            ?.takeIf { it.state == ConversationPlanReviewState.PENDING }
            ?.let { Sql16DevPreparedFoodDraft(admission, it) } }
    }

    fun reviewUndo(requestId: String): Sql16DevPreparedFoodDraft? {
        if (admission.receiptOnly || admission.target.kind != Sql16DevFoodKind.UNDO) return null
        return exact { host ->
            val source = direct { host.reviews(admission.chat) }.singleOrNull {
                it.state == ConversationPlanReviewState.COMMITTED &&
                    it.receipt?.transactionId?.value == admission.target.originReceipt
            } ?: return@exact null
            direct { host.submitBoundFoodUndo(source.context(), admission.target, requestId) }
                ?.takeIf { it.state == ConversationPlanReviewState.PENDING }
                ?.let { Sql16DevPreparedFoodDraft(admission, it) }
        }
    }

    fun approve(draft: Sql16DevPreparedFoodDraft): Sql16DevPreparedFoodDraft? {
        if (admission.receiptOnly || draft.admission !== admission ||
            draft.snapshot.state != ConversationPlanReviewState.PENDING) return null
        return exact { host -> direct { host.approve(draft.snapshot.context()) }
            ?.takeIf { it.state == ConversationPlanReviewState.APPROVED &&
                it.planFingerprint == draft.snapshot.planFingerprint }
            ?.let { Sql16DevPreparedFoodDraft(admission, it) } }
    }

    fun confirm(draft: Sql16DevPreparedFoodDraft): Sql16DevRecipeMenuOutcome {
        if (admission.receiptOnly || draft.admission !== admission || !draft.approved)
            return Sql16DevRecipeMenuOutcome.Denied
        return exact { it.apply(draft.snapshot.context()).result() }
    }

    fun checkReceipt(key: Sql16DevFoodReceiptKey): Sql16DevRecipeMenuOutcome {
        if (!admission.receiptOnly || admission.target != key.target || !admission.isCurrent())
            return Sql16DevRecipeMenuOutcome.Denied
        return exact { host -> direct { host.checkExactFoodReceipt(admission.chat, key) }.result() }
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
        return checkNotNull(result) { "SQL16 DEV prepared food port suspended" }.getOrThrow()
    }
}
