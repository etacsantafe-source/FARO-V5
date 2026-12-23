package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.generation.projectSmartCompraHistory
import ar.com.faro.v5.generation.FaroV5StockEventType
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.Sql16DevSmartCompraCommand
import ar.com.faro.v5.surface.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.math.BigDecimal
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executor

/** Separate synthetic writer. No M4A/MENU grant, stock, or data is adopted. */
internal class FaroV5ProductSmartCompraWriteController(
    context: Context, private val executor: Executor,
    private val foregroundGesture: () -> Boolean, private val hostLive: () -> Boolean,
    private val nativeFence: ProductChatCommitFence,
) : FaroV5SmartCompraWritePort {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val random = SecureRandom()
    private val spec = Sql16DevSyntheticEnrollment
    private val generation = HouseholdReviewGeneration(spec.PRODUCT_SMARTCOMPRA_GENERATION, spec.PRODUCT_SMARTCOMPRA_SEQUENCE)
    @Volatile private var visible = false
    @Volatile private var session: Session? = null
    private val mutable = MutableStateFlow(FaroV5SmartCompraWriteState())
    override val state: StateFlow<FaroV5SmartCompraWriteState> = mutable

    private class Session(val epoch: Long, val deadline: Long) {
        var pending: Pending? = null
        var purchases: List<FaroV5SmartCompraWritePurchase> = emptyList()
        var ledgerRevision: Long = 0L
        var provenSources: Map<String, String> = emptyMap()
        var undoOrigins: Map<String, UndoOrigin> = emptyMap()
    }
    private data class UndoOrigin(val review: ConversationPlanReviewSnapshot, val receipt: ExecutionReceipt,
        val command: Sql16DevSmartCompraCommand.Receive)
    private data class Locator(val request: String, val command: Sql16DevSmartCompraCommand,
        val sourceReview: String?, val reviewId: String) {
        fun bytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { out ->
                out.writeUTF(if (command is Sql16DevSmartCompraCommand.Undo) "FARO_SMARTCOMPRA_LOCATOR_V2"
                    else "FARO_SMARTCOMPRA_LOCATOR_V1")
                out.writeUTF(request); out.writeUTF(sourceReview.orEmpty()); out.writeUTF(reviewId)
                if (command is Sql16DevSmartCompraCommand.Undo) {
                    out.writeLong(command.epoch); out.writeLong(command.ledgerRevision)
                }
                out.writeUTF(command.payload.formatId)
                val payload = command.payload.copyBytes()
                out.writeInt(payload.size); out.write(payload)
            }
        }.toByteArray().also { check(it.size in 1..8192) }
        companion object {
            fun decode(bytes: ByteArray): Locator = DataInputStream(bytes.inputStream()).use { input ->
                val version = input.readUTF()
                check(version in setOf("FARO_SMARTCOMPRA_LOCATOR_V1", "FARO_SMARTCOMPRA_LOCATOR_V2"))
                val request = input.readUTF(); val source = input.readUTF().ifEmpty { null }; val review = input.readUTF()
                val v2 = version == "FARO_SMARTCOMPRA_LOCATOR_V2"
                val epoch = if (v2) input.readLong() else 0L
                val revision = if (v2) input.readLong() else 0L
                val format = input.readUTF(); val size = input.readInt()
                check(size in 1..(if (v2) 7000 else 4096) && review.matches(Regex("smartcompra:[a-f0-9]{64}")))
                val payload = CanonicalPayload.fromEncoded(format, input.readNBytes(size).also { check(it.size == size) })
                check(input.read() == -1)
                val command = if (v2) {
                    val intent = checkNotNull(UndoExecutePayload.decode(payload))
                    check(intent.sourceReview.reviewId == source)
                    Sql16DevSmartCompraCommand.Undo(intent, request, revision, epoch)
                } else {
                    val purchase = HouseholdManualPurchaseReview.decode(payload)
                    if (purchase != null) Sql16DevSmartCompraCommand.Purchase(purchase)
                    else Sql16DevSmartCompraCommand.Receive(checkNotNull(HouseholdStockReceiveReview.decode(payload)))
                }
                Locator(request, command, source, review).also { check(it.bytes().contentEquals(bytes)) }
            }
        }
    }
    private data class Pending(val locator: Locator, val context: ConversationPlanReviewContext)

    override fun enter() { synchronized(lock) { visible = true } }
    override fun leave() { synchronized(lock) { visible = false; session = null }; mutable.value = FaroV5SmartCompraWriteState() }
    fun revoke() { synchronized(lock) { session = null }; mutable.value = FaroV5SmartCompraWriteState() }
    override fun closeProfile() = revoke()
    private fun live(s: Session) = visible && session === s && hostLive() && SystemClock.elapsedRealtime() < s.deadline
    private fun fresh(s: Session) = check(live(s))
    private fun nextEpoch(): Long {
        var value: Long
        do { value = random.nextLong() and Long.MAX_VALUE } while (value == 0L)
        return value
    }
    private fun usable(): Session? {
        check(Looper.myLooper() == Looper.getMainLooper())
        return session?.takeIf { live(it) && foregroundGesture() && !mutable.value.busy && !mutable.value.blocked }
    }
    private fun dispatch(s: Session, action: () -> FaroV5SmartCompraWriteState) {
        mutable.value = mutable.value.copy(busy = true)
        try {
            executor.execute {
                val result = runCatching { fresh(s); action().also { fresh(s) } }.getOrElse {
                    FaroV5SmartCompraWriteState(open = true, blocked = true,
                        message = "Resultado no verificable. Consultá la recuperación; no se reenvió Apply.")
                }
                main.post {
                    if (live(s) && foregroundGesture()) mutable.value = result.copy(busy = false)
                    else if (session === s) revoke()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }

    private fun grant(s: Session, locator: Locator, receiptOnly: Boolean): Sql16DevSmartCompraGrant {
        val fence = ProductChatCommitFence { action ->
            nativeFence.commitWhileCurrent {
                synchronized(lock) { fresh(s); action() }
            }
        }
        return Sql16DevSmartCompraGrant(ConversationId(spec.PRODUCT_SMARTCOMPRA_CHAT),
            locator.request, locator.command, s.epoch, { if (live(s)) s.epoch else 0L },
            { live(s) }, receiptOnly, fence, System::currentTimeMillis, locator.sourceReview)
    }
    private fun <T> use(s: Session, enroll: Boolean = false,
        body: (Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner,
            FaroV5ProductKitchenSyntheticRead.SmartCompraVault) -> T): T =
        FaroV5ProductKitchenSyntheticRead.useSmartCompra(app, { live(s) }, enroll, body)

    private fun observe(s: Session, expected: Sql16DevSyntheticEnrollment.Expected, pin: String,
        owner: FileSql16DevRootLeaseOwner, vault: FaroV5ProductKitchenSyntheticRead.SmartCompraVault,
    ): FaroV5SmartCompraWriteState {
        fresh(s)
        val locators = vault.read().map(Locator.Companion::decode)
        check(locators.map { it.reviewId }.distinct().size == locators.size)
        val proven = linkedSetOf<String>()
        val sources = mutableMapOf<String, String>()
        val receipts = ArrayList<FaroV5SmartCompraWriteReceipt>()
        val origins = mutableMapOf<String, UndoOrigin>()
        val reversed = mutableSetOf<String>()
        for (locator in locators) {
            fresh(s)
            val outcome = owner.productSmartCompraActionDevOnly(expected, pin, grant(s, locator, true),
                Sql16DevSmartCompraGesture.RECOVER)
            val receipt = outcome.receipt
            if (outcome.status != Sql16DevSmartCompraStatus.COMMITTED || outcome.review?.reviewId != locator.reviewId ||
                receipt == null) return FaroV5SmartCompraWriteState(open = true, blocked = true,
                    message = "Operación incierta. No se reenvió Apply.")
            check(proven.add(locator.reviewId))
            when (val command = locator.command) {
                is Sql16DevSmartCompraCommand.Purchase -> {
                    check(sources.put(command.review.purchaseRef, locator.reviewId) == null)
                    receipts.add(FaroV5SmartCompraWriteReceipt(receipt.receiptId.value, "Compra", command.review.purchaseRef))
                }
                is Sql16DevSmartCompraCommand.Receive -> {
                    val original = UndoOrigin(checkNotNull(outcome.review), receipt, command)
                    check(origins.put(receipt.receiptId.value, original) == null)
                    receipts.add(FaroV5SmartCompraWriteReceipt(receipt.receiptId.value, "Recepción",
                        command.review.request.purchaseReference, canUndo = true))
                }
                is Sql16DevSmartCompraCommand.Undo -> {
                    val originalId = command.intent.sourceReceipt.receiptId.value
                    val original = checkNotNull(origins[originalId])
                    check(original.receipt == command.intent.sourceReceipt &&
                        original.review.context() == command.intent.sourceReview && original.command.review == command.source &&
                        reversed.add(originalId))
                    receipts.add(FaroV5SmartCompraWriteReceipt(receipt.receiptId.value, "Deshacer recepción",
                        command.source.request.purchaseReference, originalReceiptId = originalId))
                }
            }
        }
        if (owner.productSmartCompraBlockedDevOnly(expected, pin, proven) { live(s) })
            return FaroV5SmartCompraWriteState(open = true, blocked = true, message = "Revisión incierta o locator faltante. No se reenvió Apply.")
        val purchases = owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal,
            pin, { live(s) }) { rows ->
            val history = checkNotNull(projectSmartCompraHistory(rows, spec.PRODUCT_SMARTCOMPRA_PRINCIPAL,
                expected.pointer, System.currentTimeMillis()))
            val ledger = rows.stock.historical.historical.historical.receipts.revision
            check(history.purchases.map { it.ref }.toSet() == sources.keys)
            val receiveCommands = locators.mapNotNull { it.command as? Sql16DevSmartCompraCommand.Receive }
            val undoCommands = locators.mapNotNull { it.command as? Sql16DevSmartCompraCommand.Undo }
            val allIds = receiveCommands.map { it.review.request.intentKey } + undoCommands.map { it.undoIntentKey }
            check(allIds.distinct().size == allIds.size && history.movements.map { it.eventId }.toSet() == allIds.toSet())
            for (row in history.purchases) {
                val received = receiveCommands.filter { it.review.request.purchaseReference == row.ref }
                val undone = undoCommands.filter { it.source.request.purchaseReference == row.ref }
                val expectedIds = received.map { it.review.request.intentKey } + undone.map { it.undoIntentKey }
                check(row.events.size == expectedIds.size && row.events.map { it.eventId }.toSet() == expectedIds.toSet())
                received.forEach { c ->
                    val e = row.events.single { it.eventId == c.review.request.intentKey }
                    check(e.type == FaroV5StockEventType.RECEIPT && e.quantityThousandths == c.review.request.quantity.thousandths &&
                        e.stockItemRef == c.review.request.stockItem && e.unit == c.review.request.quantity.unit.name)
                }
                undone.forEach { c ->
                    val e = row.events.single { it.eventId == c.undoIntentKey }
                    check(e.type == FaroV5StockEventType.RECEIPT_UNDO && e.originEventId == c.intent.targetObjectId &&
                        e.quantityThousandths == c.source.request.quantity.thousandths &&
                        e.stockItemRef == c.source.request.stockItem && e.unit == c.source.request.quantity.unit.name)
                }
                val net = Math.subtractExact(received.sumOf { it.review.request.quantity.thousandths },
                    undone.sumOf { it.source.request.quantity.thousandths })
                check(net == row.received)
            }
            s.ledgerRevision = ledger
            history.purchases.map { FaroV5SmartCompraWritePurchase(it.ref, it.item, it.unit, it.purchased, it.received, it.pending) }
        }
        s.purchases = purchases; s.provenSources = sources.toMap(); s.pending = null
        s.undoOrigins = origins.filterKeys { it !in reversed }
        val displayedReceipts = receipts.map { if (it.id in reversed) it.copy(canUndo = false, reversed = true) else it }
        return FaroV5SmartCompraWriteState(open = true, purchases = purchases, receipts = displayedReceipts,
            blocked = locators.size >= 32, message = if (locators.size >= 32) "Límite DEV verificado; no se crearán nuevas operaciones"
                else if (receipts.isEmpty()) "Sin operaciones registradas en esta raíz" else "Recibos verificados")
    }
    override fun openProfile() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible || session != null) {
            android.util.Log.i("FaroSmartCompraWrite", "open denied: inactive destination or existing session")
            return
        }
        // Activity can obtain native focus before its cached callback is published.
        // Sample the explicit gesture first; all ticket and lifecycle checks remain mandatory.
        if (!foregroundGesture()) {
            android.util.Log.i("FaroSmartCompraWrite", "open denied: native foreground")
            return
        }
        if (!hostLive()) {
            android.util.Log.i("FaroSmartCompraWrite", "open denied: host ticket or lifecycle")
            return
        }
        val s = Session(nextEpoch(), SystemClock.elapsedRealtime() + 180_000L)
        synchronized(lock) { if (!visible) return; session = s }
        mutable.value = FaroV5SmartCompraWriteState(open = true, busy = true)
        main.postDelayed({ if (session === s) revoke() }, 180_000L)
        dispatch(s) { use(s, true) { expected, pin, owner, vault -> observe(s, expected, pin, owner, vault) } }
    }

    private fun quantity(text: String, unit: String): HouseholdNeedQuantity? = runCatching {
        check(text.trim().matches(Regex("[0-9]{1,9}([.,][0-9]{1,3})?")))
        val thousandths = BigDecimal(text.trim().replace(',', '.')).movePointRight(3).longValueExact()
        check(thousandths in 1..Int.MAX_VALUE.toLong())
        HouseholdNeedQuantity(thousandths, HouseholdNeedUnit.valueOf(unit))
    }.getOrNull()

    override fun purchase(item: String, amount: String, unit: String) {
        val s = usable() ?: return
        val key = item.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), "-")
        val qty = quantity(amount, unit)
        if (qty == null || !key.matches(Regex("[\\p{L}\\p{N}_-]{1,64}"))) {
            mutable.value = mutable.value.copy(message = "Producto o cantidad inválidos.")
            return
        }
        val ref = "sc-" + UUID.randomUUID()
        val command = Sql16DevSmartCompraCommand.Purchase(HouseholdManualPurchaseReview(generation,
            spec.PRODUCT_SMARTCOMPRA_PRINCIPAL, s.epoch.toString(), ref, key, qty))
        submit(s, ref, command, null)
    }
    override fun receive(ref: String, amount: String) {
        val s = usable() ?: return
        val row = s.purchases.singleOrNull { it.ref == ref } ?: return
        val source = s.provenSources[ref] ?: return
        val qty = quantity(amount, row.unit)
        if (qty == null || qty.thousandths > row.pending) {
            mutable.value = mutable.value.copy(message = "La recepción supera lo pendiente o la cantidad es inválida.")
            return
        }
        val intent = "sr-" + UUID.randomUUID()
        val request = HouseholdStockReceiveDevRequest(HouseholdStockReceiveReview.OPERATION,
            HouseholdStockReceiveDevContext(spec.PRODUCT_SMARTCOMPRA_PRINCIPAL, s.epoch, generation, true, true),
            row.item, ref, 1L, intent, qty)
        submit(s, intent, Sql16DevSmartCompraCommand.Receive(HouseholdStockReceiveReview(request, s.ledgerRevision)), source)
    }
    override fun undo(receiptId: String) {
        val s = usable() ?: return
        val original = s.undoOrigins[receiptId] ?: return
        val key = "su-" + UUID.randomUUID()
        val intent = UndoExecuteIntent(original.review.context(), original.receipt, HouseholdStockReceiveReview.OPERATION,
            original.command.review.request.intentKey, original.command.payload, System.currentTimeMillis())
        val command = Sql16DevSmartCompraCommand.Undo(intent, key, s.ledgerRevision, s.epoch)
        if (command.payload.size > 7000) {
            mutable.value = mutable.value.copy(message = "Recibo fuera del límite de recuperación DEV."); return
        }
        submit(s, key, command, original.review.reviewId)
    }
    private fun submit(s: Session, request: String, command: Sql16DevSmartCompraCommand, source: String?) {
        if (s.pending != null || mutable.value.review != null) return
        val previous = mutable.value
        dispatch(s) {
            use(s) { expected, pin, owner, vault ->
                val existing = vault.read().map(Locator.Companion::decode)
                check(existing.size < 32)
                // submit does not grant Apply; a temporary locator supplies the exact immutable command.
                val candidate = Locator(request, command, source, "")
                // Check the encoded durable bound before creating a canonical Review.
                candidate.copy(reviewId = "smartcompra:" + "0".repeat(64)).bytes()
                val result = owner.productSmartCompraActionDevOnly(expected, pin, grant(s, candidate, false),
                    Sql16DevSmartCompraGesture.SUBMIT)
                val review = result.review
                if (result.status != Sql16DevSmartCompraStatus.REVIEW || review == null ||
                    review.state != ConversationPlanReviewState.PENDING) return@use previous.copy(
                    message = "No se pudo crear la revisión; consultá el estado.", blocked = true)
                s.pending = Pending(candidate.copy(reviewId = review.reviewId), review.context())
                previous.copy(review = review.reviewText, message = "Revisión pendiente de confirmación")
            }
        }
    }
    override fun confirm() {
        val s = usable() ?: return
        val pending = s.pending ?: return
        dispatch(s) {
            use(s) { expected, pin, owner, vault ->
                check(vault.read().map(Locator.Companion::decode).none { it.reviewId == pending.locator.reviewId })
                // Durable locator before any approval or Apply. It never grants execution.
                vault.append(pending.locator.bytes())
                fresh(s)
                val grant = grant(s, pending.locator, false)
                val approval = owner.productSmartCompraActionDevOnly(expected, pin, grant,
                    Sql16DevSmartCompraGesture.APPROVE, pending.context)
                val reviewed = approval.review
                if (approval.status == Sql16DevSmartCompraStatus.APPROVED && reviewed != null) {
                    fresh(s)
                    owner.productSmartCompraActionDevOnly(expected, pin, grant,
                        Sql16DevSmartCompraGesture.APPLY, reviewed.context())
                }
                // Always observe the original canonical result through receipt-only, never replay.
                observe(s, expected, pin, owner, vault)
            }
        }
    }
}
