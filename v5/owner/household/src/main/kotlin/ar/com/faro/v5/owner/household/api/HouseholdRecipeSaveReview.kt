package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.OperationId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Canonical review intent. Decoding does not grant an approval or an owner lease. */
class HouseholdRecipeSaveReview(
    val principal: String,
    val conversation: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    val requestId: String,
    val recipe: HouseholdRecipe,
) {
    init {
        fun token(s: String) = s.length in 1..128 &&
            s.none { it <= ' ' || it == '\u007f' } &&
            s.toByteArray(Charsets.UTF_8).let { it.size <= 384 && it.toString(Charsets.UTF_8) == s }
        require(listOf(principal, conversation, generation.id, requestId, recipe.id.value).all(::token))
        require(epoch > 0L && recipe.revision < Long.MAX_VALUE && recipe.ingredients.size in 1..128)
        require(recipe.ingredients.all {
            token(it.stockItemRef.value) && (it.sourceRef == null || token(it.sourceRef.value)) &&
                it.quantity.thousandths in 1L..Int.MAX_VALUE.toLong()
        })
        require(recipe.ingredients.distinctBy { Triple(it.stockItemRef, it.quantity.unit, it.sourceRef) }
            .size == recipe.ingredients.size)
    }

    val payload: CanonicalPayload
        get() = CanonicalPayload.fromEncoded(FORMAT, ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { out ->
                for (field in listOf(principal, conversation, generation.id)) out.writeUTF(field)
                out.writeLong(generation.sequence)
                out.writeLong(epoch)
                out.writeUTF(requestId)
                out.writeUTF(recipe.id.value)
                out.writeUTF(recipe.name)
                out.writeInt(recipe.baseServings)
                out.writeLong(recipe.revision)
                out.writeInt(recipe.ingredients.size)
                for (line in recipe.ingredients) {
                    out.writeUTF(line.stockItemRef.value)
                    out.writeUTF(line.quantity.unit.name)
                    out.writeLong(line.quantity.thousandths)
                    out.writeUTF(line.sourceRef?.value.orEmpty())
                }
            }
        }.toByteArray())

    companion object {
        val OPERATION = OperationId("recipe.save")
        private const val FORMAT = "faro.household.recipe.save.v1"

        fun decode(payload: CanonicalPayload): HouseholdRecipeSaveReview? {
            if (payload.formatId != FORMAT || payload.size !in 1..112_000) return null
            return runCatching {
                DataInputStream(ByteArrayInputStream(payload.copyBytes())).use { input ->
                    val principal = input.readUTF()
                    val chat = input.readUTF()
                    val generation = HouseholdReviewGeneration(input.readUTF(), input.readLong())
                    val epoch = input.readLong()
                    val request = input.readUTF()
                    val id = HouseholdRecipeId(input.readUTF())
                    val name = input.readUTF()
                    val servings = input.readInt()
                    val revision = input.readLong()
                    val count = input.readInt()
                    check(count in 1..128)
                    val ingredients = List(count) {
                        val stock = HouseholdRecipeStockItemRef(input.readUTF())
                        val unit = HouseholdNeedUnit.valueOf(input.readUTF())
                        val quantity = HouseholdNeedQuantity(input.readLong(), unit)
                        val source = input.readUTF().takeIf { it.isNotEmpty() }?.let(::HouseholdRecipeSourceRef)
                        HouseholdRecipeIngredient(stock, quantity, source)
                    }
                    val result = HouseholdRecipeSaveReview(principal, chat, generation, epoch, request,
                        HouseholdRecipe(id, name, servings, ingredients, revision))
                    check(input.read() == -1 && result.payload == payload)
                    result
                }
            }.getOrNull()
        }
    }
}
