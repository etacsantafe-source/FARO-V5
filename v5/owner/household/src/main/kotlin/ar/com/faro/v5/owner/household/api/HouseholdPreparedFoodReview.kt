package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.CanonicalPayload
import ar.com.faro.v5.kernel.contracts.OperationId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

enum class HouseholdPreparedFoodAction(val operation: OperationId) {
    CONFIRM_LEFTOVER(OperationId("prepared_food.mark_prepared")),
    USE(OperationId("prepared_food.use")),
}

data class HouseholdPreparedFoodReview(
    val action: HouseholdPreparedFoodAction,
    val principal: String, val chat: String, val generation: HouseholdReviewGeneration, val epoch: Long,
    val prepRef: String, val prepTransactionRef: String, val expectedRevision: Long,
    val unit: HouseholdNeedUnit, val thousandths: Int, val sourceRef: String? = null,
) {
    init {
        fun token(v: String) = v.length in 1..128 && v.none { it <= ' ' || it.code == 127 } &&
            v.toByteArray(Charsets.UTF_8).let { it.size <= 384 && it.toString(Charsets.UTF_8) == v }
        require(listOf(principal, chat, generation.id, prepRef, prepTransactionRef).all(::token))
        require(epoch > 0 && expectedRevision in 0L until Long.MAX_VALUE && thousandths > 0)
        require(if (action == HouseholdPreparedFoodAction.USE) sourceRef != null && token(sourceRef) else sourceRef == null)
    }

    val payload: CanonicalPayload get() = CanonicalPayload.fromEncoded(FORMAT, ByteArrayOutputStream().also { b ->
        DataOutputStream(b).use {
            it.writeUTF(action.name)
            it.writeUTF(principal); it.writeUTF(chat); it.writeUTF(generation.id); it.writeLong(generation.sequence)
            it.writeLong(epoch); it.writeUTF(prepRef); it.writeUTF(prepTransactionRef); it.writeLong(expectedRevision)
            it.writeUTF(unit.name); it.writeInt(thousandths); it.writeUTF(sourceRef.orEmpty())
        }
    }.toByteArray())

    companion object {
        private const val FORMAT = "faro.household.kitchen.prepared.measure-and-use.v1"
        fun decode(payload: CanonicalPayload): HouseholdPreparedFoodReview? {
            if (payload.formatId != FORMAT || payload.size !in 1..3500) return null
            return runCatching {
                DataInputStream(ByteArrayInputStream(payload.copyBytes())).use {
                    val value = HouseholdPreparedFoodReview(HouseholdPreparedFoodAction.valueOf(it.readUTF()),
                        it.readUTF(), it.readUTF(), HouseholdReviewGeneration(it.readUTF(), it.readLong()), it.readLong(),
                        it.readUTF(), it.readUTF(), it.readLong(), HouseholdNeedUnit.valueOf(it.readUTF()),
                        it.readInt(), it.readUTF().ifEmpty { null })
                    check(it.read() == -1 && value.payload == payload)
                    value
                }
            }.getOrNull()
        }
    }
}
