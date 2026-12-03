package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.OperationId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Collections

data class HouseholdPreparationAllocation(
    val item: HouseholdRecipeStockItemRef, val quantity: HouseholdNeedQuantity, val lot: HouseholdRecipeSourceRef,
) { init { require(quantity.thousandths in 1L..Int.MAX_VALUE.toLong()) } }

/** Reviewed quantities and lot identities, not a grant or a snapshot. */
class HouseholdKitchenPreparationReview(
    val principal: String, val chat: String, val generation: HouseholdReviewGeneration, val epoch: Long,
    val recipe: HouseholdRecipeId, val recipeRevision: Long, val servings: Int,
    val mealRef: String?, val mealRevision: Long?, val ledgerRevision: Long,
    allocations: List<HouseholdPreparationAllocation>,
) {
    val allocations: List<HouseholdPreparationAllocation> = Collections.unmodifiableList(
        allocations.sortedWith(compareBy({ it.item.value }, { it.quantity.unit.name }, { it.lot.value })),
    )
    init {
        fun valid(s: String) = s.length in 1..128 && s.none { it <= ' ' || it.code == 127 } &&
            s.toByteArray(Charsets.UTF_8).let { it.size <= 384 && it.toString(Charsets.UTF_8) == s }
        require(listOf(principal, chat, generation.id, recipe.value).all(::valid))
        require(epoch > 0 && recipeRevision > 0 && servings > 0 && ledgerRevision >= 0)
        require((mealRef == null) == (mealRevision == null))
        require(mealRef == null || (valid(mealRef) && checkNotNull(mealRevision) > 0))
        require(this.allocations.size in 1..64 &&
            this.allocations.all { valid(it.item.value) && valid(it.lot.value) } &&
            this.allocations.distinctBy { Triple(it.item, it.quantity.unit, it.lot) }.size == this.allocations.size)
    }

    val payload: CanonicalPayload get() = CanonicalPayload.fromEncoded(FORMAT, ByteArrayOutputStream().also { buf ->
        DataOutputStream(buf).use { out ->
            out.writeUTF(principal)
            out.writeUTF(chat)
            out.writeUTF(generation.id)
            out.writeLong(generation.sequence)
            out.writeLong(epoch)
            out.writeUTF(recipe.value)
            out.writeLong(recipeRevision)
            out.writeInt(servings)
            out.writeUTF(mealRef.orEmpty())
            out.writeLong(mealRevision ?: 0L)
            out.writeLong(ledgerRevision)
            out.writeInt(allocations.size)
            for (a in allocations) {
                out.writeUTF(a.item.value)
                out.writeUTF(a.quantity.unit.name)
                out.writeLong(a.quantity.thousandths)
                out.writeUTF(a.lot.value)
            }
        }
    }.toByteArray())

    companion object {
        val OPERATION = OperationId("prepared_food.mark_prepared")
        private const val FORMAT = "faro.household.kitchen.atomic.preparation.v1"
        fun decode(payload: CanonicalPayload): HouseholdKitchenPreparationReview? {
            if (payload.formatId != FORMAT || payload.size !in 1..54_000) return null
            return runCatching {
                DataInputStream(ByteArrayInputStream(payload.copyBytes())).use { input ->
                    val principal = input.readUTF()
                    val chat = input.readUTF()
                    val generation = HouseholdReviewGeneration(input.readUTF(), input.readLong())
                    val epoch = input.readLong()
                    val recipe = HouseholdRecipeId(input.readUTF())
                    val revision = input.readLong()
                    val servings = input.readInt()
                    val meal = input.readUTF().ifEmpty { null }
                    val mrev = input.readLong().takeIf { it != 0L }
                    val ledger = input.readLong()
                    val count = input.readInt()
                    check(count in 1..64)
                    val lines = List(count) {
                        val item = HouseholdRecipeStockItemRef(input.readUTF())
                        val unit = HouseholdNeedUnit.valueOf(input.readUTF())
                        val quantity = HouseholdNeedQuantity(input.readLong(), unit)
                        HouseholdPreparationAllocation(item, quantity, HouseholdRecipeSourceRef(input.readUTF()))
                    }
                    val review = HouseholdKitchenPreparationReview(principal, chat, generation, epoch, recipe,
                        revision, servings, meal, mrev, ledger, lines)
                    check(input.read() == -1 && review.payload == payload)
                    review
                }
            }.getOrNull()
        }
    }
}
