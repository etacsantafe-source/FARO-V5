package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.OperationId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

enum class HouseholdKitchenLifecycleAction(val operationId: OperationId) {
    DELETE_RECIPE(OperationId("recipe.delete")),
    PLAN_MEAL(OperationId("meal.plan")),
    CANCEL_MEAL(OperationId("meal.cancel")),
}

data class HouseholdKitchenLifecycleChange(
    val action: HouseholdKitchenLifecycleAction,
    val ref: String,
    val expectedRevision: Long,
    val recipe: HouseholdRecipeId? = null,
    val recipeRevision: Long? = null,
    val day: Long? = null,
    val servings: Int? = null,
) {
    init {
        require(lifecycleRef(ref) && expectedRevision in 0L until Long.MAX_VALUE)
        if (action == HouseholdKitchenLifecycleAction.PLAN_MEAL) {
            require(recipe != null && lifecycleRef(recipe.value) && recipeRevision != null && recipeRevision > 0L &&
                day != null && day in -719162L..2932896L && servings != null && servings > 0)
        } else {
            require(expectedRevision > 0L && recipe == null && recipeRevision == null && day == null && servings == null)
        }
    }
}

data class HouseholdKitchenLifecycleReview(
    val principal: String,
    val chat: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    val requestId: String,
    val change: HouseholdKitchenLifecycleChange,
) {
    init {
        require(epoch > 0L && listOf(principal, chat, generation.id, requestId).all(::lifecycleRef))
    }

    val payload: CanonicalPayload
        get() = CanonicalPayload.fromEncoded(FORMAT, ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { out ->
                out.writeUTF(change.action.name)
                out.writeUTF(principal)
                out.writeUTF(chat)
                out.writeUTF(generation.id)
                out.writeLong(generation.sequence)
                out.writeLong(epoch)
                out.writeUTF(requestId)
                out.writeUTF(change.ref)
                out.writeLong(change.expectedRevision)
                change.recipe?.let {
                    out.writeUTF(it.value)
                    out.writeLong(checkNotNull(change.recipeRevision))
                    out.writeLong(checkNotNull(change.day))
                    out.writeInt(checkNotNull(change.servings))
                }
            }
        }.toByteArray())

    companion object {
        private const val FORMAT = "faro.household.kitchen.lifecycle.v1"

        fun decode(payload: CanonicalPayload): HouseholdKitchenLifecycleReview? {
            if (payload.formatId != FORMAT || payload.size !in 1..3072) return null
            return runCatching {
                DataInputStream(ByteArrayInputStream(payload.copyBytes())).use { input ->
                    val action = HouseholdKitchenLifecycleAction.valueOf(input.readUTF())
                    val principal = input.readUTF()
                    val chat = input.readUTF()
                    val generation = HouseholdReviewGeneration(input.readUTF(), input.readLong())
                    val epoch = input.readLong()
                    val nonce = input.readUTF()
                    val ref = input.readUTF()
                    val expected = input.readLong()
                    val change = if (action == HouseholdKitchenLifecycleAction.PLAN_MEAL)
                        HouseholdKitchenLifecycleChange(action, ref, expected, HouseholdRecipeId(input.readUTF()),
                            input.readLong(), input.readLong(), input.readInt())
                    else HouseholdKitchenLifecycleChange(action, ref, expected)
                    val decoded = HouseholdKitchenLifecycleReview(principal, chat, generation, epoch, nonce, change)
                    check(input.read() == -1 && decoded.payload == payload)
                    decoded
                }
            }.getOrNull()
        }
    }
}

private fun lifecycleRef(value: String): Boolean =
    value.length in 1..128 && value.none { it <= ' ' || it == '\u007f' } &&
        value.toByteArray(Charsets.UTF_8).let { it.size <= 384 && it.toString(Charsets.UTF_8) == value }
