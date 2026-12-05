package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.Sql16DevKitchenPrepAdmission
import ar.com.faro.v5.maintenance.Sql16DevKitchenPreparationOperator
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOutcome
import ar.com.faro.v5.maintenance.Sql16DevKitchenPrepReview
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.surface.FaroV5KitchenPrepDraft
import ar.com.faro.v5.surface.FaroV5KitchenPrepActions
import ar.com.faro.v5.surface.FaroV5KitchenPrepUndoChoice
import ar.com.faro.v5.surface.FaroV5KitchenOperatorUi
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Not restored by UI or inferred from read permission; installed only by trusted DEV provisioning. */
internal class FaroV5KitchenDevPreparationHandoff(
    val read: FaroV5KitchenDevTicket, val chat: ConversationId, val undoAuthorized: Boolean = false,
)

internal class FaroV5W05KitchenDevPreparation(
    context: Context,
    private val handoff: FaroV5KitchenDevPreparationHandoff,
    private val executor: Executor,
    private val foreground: () -> Boolean,
    private val isCurrentHandoff: () -> Boolean,
    private val refresh: () -> Unit,
) : AutoCloseable {
    private val app = context.applicationContext
    private val closed = AtomicBoolean()
    private val busy = AtomicBoolean()
    private val gate = SingleProcessMaterialWriteGate()
    private val epoch = generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 }
    private val grant = Sql16DevKitchenPrepAdmission(handoff.chat, handoff.read.principal, epoch, ::live) {
        live() && handoff.undoAuthorized
    }
    private val updates = MutableStateFlow(FaroV5KitchenOperatorUi())
    val state: StateFlow<FaroV5KitchenOperatorUi> get() = updates
    private data class Pending(val draft: Sql16DevKitchenPrepReview, val description: String)
    @Volatile private var pending: Pending? = null

    val actions = FaroV5KitchenPrepActions(
        ::submit, ::approve, ::confirm, ::checkReceipt, ::discard, if (handoff.undoAuthorized) ::undo else null,
    )

    private fun live(): Boolean = !closed.get() && foreground() && isCurrentHandoff() &&
        Build.VERSION.SDK_INT >= 35 && app.packageName == "ar.com.faro.alpha.v2coredev" &&
        (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
        app.applicationInfo.uid == Process.myUid() && !FaroV5HostCertification.V2_ACTIVE_ENABLED &&
        handoff.read.principal == FaroV5W05StockPanelPolicy.principal(app.packageName, app.applicationInfo.uid)

    private fun <T> useOperator(block: (Sql16DevKitchenPreparationOperator) -> T): T {
        check(live())
        val t = handoff.read
        val base = app.noBackupFilesDir.toPath().toRealPath()
        check(t.root.parent == base && t.root.toRealPath() == t.root)
        val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(t.root, gate, ::live, transport).use {
            block(it.bindKitchenPreparationDevOnly(t.operation, t.pointer, t.seal, t.pin, grant))
        }
    }

    private fun submit(edit: FaroV5KitchenPrepDraft) = submitTask {
        if (pending != null) return@submitTask
        val (intent, description) = command(edit)
        val draft = useOperator { it.review(intent, "kitchen-prep-ui:" + UUID.randomUUID()) }
        synchronized(updates) {
            if (!live()) return@synchronized
            if (draft == null) {
                updates.value = FaroV5KitchenOperatorUi(busy = true, message = "Preparación rechazada. Verificá los lotes, el stock y la versión del menú.")
            } else {
                pending = Pending(draft, description)
                updates.value = FaroV5KitchenOperatorUi(busy = true, draft = description)
            }
        }
    }

    private fun undo(choice: FaroV5KitchenPrepUndoChoice) = submitTask {
        if (!handoff.undoAuthorized || pending != null) return@submitTask
        val draft = useOperator { it.reviewUndo(choice.transactionRef, choice.recipeRef, "prep-undo-ui:" + UUID.randomUUID()) }
        val description = "Deshacer " + choice.label + "\nRecibo de origen: " + choice.transactionRef
        synchronized(updates) {
            if (!live()) return@synchronized
            if (draft == null) {
                updates.value = FaroV5KitchenOperatorUi(busy = true, message = "No se pudo deshacer esta preparación.")
            } else {
                pending = Pending(draft, description)
                updates.value = FaroV5KitchenOperatorUi(busy = true, draft = description, compensating = true)
            }
        }
    }

    private fun approve() = submitTask {
        val before = pending ?: return@submitTask
        if (before.draft.approved || updates.value.recovery) return@submitTask
        val approved = useOperator { it.approve(before.draft) }
        synchronized(updates) {
            if (!live()) return@synchronized
            if (approved == null) {
                pending = null
                updates.value = FaroV5KitchenOperatorUi(busy = true, message = "La revisión ya no se puede aprobar.")
            } else {
                pending = before.copy(draft = approved)
                updates.value = FaroV5KitchenOperatorUi(busy = true, draft = before.description, approved = true,
                    compensating = approved.compensating)
            }
        }
    }

    private fun confirm() = finishOrCheck(onlyCheck = false)
    private fun checkReceipt() = finishOrCheck(onlyCheck = true)

    private fun finishOrCheck(onlyCheck: Boolean) = submitTask {
        val before = pending ?: return@submitTask
        if (!before.draft.approved || onlyCheck != updates.value.recovery) return@submitTask
        val outcome = try {
            useOperator { if (onlyCheck) it.checkReceipt(before.draft) else it.confirm(before.draft) }
        } catch (_: Exception) {
            Sql16DevRecipeMenuOutcome.CheckRequired
        }
        synchronized(updates) {
            if (!live()) return@synchronized
            when (outcome) {
                is Sql16DevRecipeMenuOutcome.Committed -> {
                    pending = null
                    val verb = if (before.draft.compensating) "Preparación deshecha." else "Preparación confirmada."
                    updates.value = FaroV5KitchenOperatorUi(busy = true, message = verb + " Recibo: " + outcome.receipt)
                    refresh()
                }
                Sql16DevRecipeMenuOutcome.Denied -> {
                    if (!onlyCheck) pending = null
                    updates.value = if (onlyCheck) updates.value.copy(
                        message = "Recibo todavía no verificado. No se volvió a aplicar.",
                    ) else FaroV5KitchenOperatorUi(message = "Preparación rechazada. No se registró otro consumo.")
                }
                Sql16DevRecipeMenuOutcome.CheckRequired -> updates.value = FaroV5KitchenOperatorUi(
                    busy = true, message = "Resultado incierto. Consultá el recibo sin volver a aplicar.",
                    draft = before.description, approved = true, recovery = true, compensating = before.draft.compensating,
                )
            }
        }
    }

    private fun discard() {
        synchronized(updates) {
            if (!live() || busy.get() || updates.value.recovery) return
            pending = null
            updates.value = FaroV5KitchenOperatorUi(message = "Revisión cerrada sin confirmar cambios.")
        }
    }

    private fun submitTask(work: () -> Unit) {
        if (!live() || !busy.compareAndSet(false, true)) return
        synchronized(updates) {
            if (live()) updates.value = updates.value.copy(busy = true)
        }
        try {
            executor.execute {
                try {
                    if (live()) work()
                } catch (_: Exception) {
                    synchronized(updates) {
                        if (live()) updates.value = updates.value.copy(message = "No se pudo abrir la revisión. Verificá los datos.")
                    }
                } finally {
                    busy.set(false)
                    synchronized(updates) {
                        if (live()) updates.value = updates.value.copy(busy = false)
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            busy.set(false)
            close()
        }
    }

    private fun command(edit: FaroV5KitchenPrepDraft): Pair<HouseholdKitchenPreparationReview, String> {
        val choice = edit.menu
        check(choice.needs.isNotEmpty() && choice.needs.size == edit.lots.size && choice.needs.size <= 64)
        data class Key(val item: String, val unit: HouseholdNeedUnit, val lot: String)
        val byLot = mutableMapOf<Key, Long>()
        for ((i, line) in choice.needs.withIndex()) {
            val lot = line.pinnedLot ?: edit.lots[i].trim()
            check(lot.isNotBlank() && line.thousandths > 0L)
            val key = Key(line.item, HouseholdNeedUnit.valueOf(line.unit), lot)
            byLot[key] = Math.addExact(byLot[key] ?: 0L, line.thousandths)
        }
        val lines = byLot.map { (key, amount) ->
            HouseholdPreparationAllocation(HouseholdRecipeStockItemRef(key.item), HouseholdNeedQuantity(amount, key.unit),
                HouseholdRecipeSourceRef(key.lot))
        }
        val ticket = handoff.read
        val intent = HouseholdKitchenPreparationReview(ticket.principal, handoff.chat.value,
            HouseholdReviewGeneration(ticket.pointer.generationId.value, ticket.pointer.sequence), epoch,
            HouseholdRecipeId(choice.recipeRef), choice.recipeRevision, choice.servings,
            choice.mealRef, choice.mealRevision, choice.ledgerRevision, lines)
        val description = choice.label + "\nConsumir del inventario DEV:\n" + lines.joinToString("\n") {
            val amount = java.math.BigDecimal.valueOf(it.quantity.thousandths, 3).stripTrailingZeros().toPlainString()
            it.item.value + ": " + amount + " " + it.quantity.unit.name + " · lote " + it.lot.value
        }
        return intent to description
    }

    override fun close() {
        closed.set(true)
        synchronized(updates) {
            pending = null
            updates.value = FaroV5KitchenOperatorUi(live = false)
        }
    }

    private companion object { val entropy = SecureRandom() }
}
