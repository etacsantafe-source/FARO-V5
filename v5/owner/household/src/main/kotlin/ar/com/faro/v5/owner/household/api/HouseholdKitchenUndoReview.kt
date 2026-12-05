package ar.com.faro.v5.owner.household.api

import ar.com.faro.v5.kernel.contracts.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Untrusted bounded locator; the owner must re-read both original stores. */
data class HouseholdKitchenUndoReview(
    val principal: String,
    val generation: HouseholdReviewGeneration,
    val epoch: Long,
    val source: ConversationPlanReviewContext,
    val receipt: ExecutionReceipt,
    val originalOperation: OperationId,
    val target: String,
    val sourcePayloadSha256: String,
) {
    init {
        fun token(v: String) = v.length in 1..128 && v.none { it <= ' ' || it == '\u007f' } &&
            v.toByteArray(Charsets.UTF_8).let { it.size <= 384 && it.toString(Charsets.UTF_8) == v }
        require(epoch > 0L && token(principal) && token(generation.id) && token(target))
        require(source.planFingerprint == receipt.planFingerprint && originalOperation in SOURCES &&
            Regex("[a-f0-9]{64}").matches(sourcePayloadSha256))
    }

    val payload: CanonicalPayload get() =
        CanonicalPayload.fromEncoded(FORMAT, ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { out ->
                out.writeUTF(principal)
                out.writeUTF(generation.id)
                out.writeLong(generation.sequence)
                out.writeLong(epoch)
                out.writeUTF(source.conversationId.value)
                out.writeUTF(source.reviewId)
                out.writeUTF(source.authorityToken)
                out.writeLong(source.expectedRevision)
                out.writeUTF(source.planFingerprint.value)
                out.writeUTF(receipt.receiptId.value)
                out.writeUTF(receipt.transactionId.value)
                out.writeUTF(originalOperation.value)
                out.writeUTF(target)
                out.writeUTF(sourcePayloadSha256)
            }
        }.toByteArray())

    override fun toString(): String = "HouseholdKitchenUndoReview(redacted)"

    companion object {
        val OPERATION = OperationId("undo.execute")
        val SOURCES = HouseholdKitchenLifecycleAction.entries.map { it.operationId }.toSet() +
            setOf(HouseholdRecipeSaveReview.OPERATION, HouseholdKitchenPreparationReview.OPERATION, HouseholdPreparedFoodAction.USE.operation)
        private const val FORMAT = "faro.household.kitchen.undo.locator.v1"

        fun sourceDigest(payload: CanonicalPayload): String = payload.fingerprint.value

        fun decode(payload: CanonicalPayload): HouseholdKitchenUndoReview? {
            if (payload.formatId != FORMAT || payload.size !in 1..4096) return null
            return runCatching {
                DataInputStream(ByteArrayInputStream(payload.copyBytes())).use { input ->
                    val principal = input.readUTF()
                    val gen = HouseholdReviewGeneration(input.readUTF(), input.readLong())
                    val epoch = input.readLong()
                    val ctx = ConversationPlanReviewContext(ConversationId(input.readUTF()), input.readUTF(), input.readUTF(),
                        input.readLong(), PlanFingerprint(input.readUTF()))
                    val receipt = ExecutionReceipt(ReceiptId(input.readUTF()), TransactionId(input.readUTF()), ctx.planFingerprint)
                    val u = HouseholdKitchenUndoReview(principal, gen, epoch, ctx, receipt,
                        OperationId(input.readUTF()), input.readUTF(), input.readUTF())
                    check(input.read() == -1 && u.payload == payload)
                    u
                }
            }.getOrNull()
        }
    }
}
