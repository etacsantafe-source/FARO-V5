package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuAdmission
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuIntent
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOperator
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuOutcome
import ar.com.faro.v5.maintenance.Sql16DevRecipeMenuReview
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.surface.FaroV5KitchenEdit
import ar.com.faro.v5.surface.FaroV5KitchenOperatorActions
import ar.com.faro.v5.surface.FaroV5KitchenOperatorUi
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Not restored by UI or inferred from read permission; installed only by trusted DEV provisioning. */
internal class FaroV5KitchenDevOperatorHandoff(val read: FaroV5KitchenDevTicket, val chat: ConversationId)

internal class FaroV5W05KitchenDevOperator(
    context: Context,
    private val handoff: FaroV5KitchenDevOperatorHandoff,
    private val executor: Executor,
    private val foreground: () -> Boolean,
    private val isCurrentHandoff: () -> Boolean,
    private val refresh: () -> Unit,
) : AutoCloseable {
    private val app = context.applicationContext
    private val closed = AtomicBoolean()
    private val busy = AtomicBoolean()
    private val gate = SingleProcessMaterialWriteGate()
    private val grant = Sql16DevRecipeMenuAdmission(
        handoff.chat, handoff.read.principal, generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 },
        ::live,
    )
    private val updates = MutableStateFlow(FaroV5KitchenOperatorUi())
    val state: StateFlow<FaroV5KitchenOperatorUi> get() = updates
    private data class Pending(val draft: Sql16DevRecipeMenuReview, val description: String)
    @Volatile private var pending: Pending? = null

    val actions = FaroV5KitchenOperatorActions(::submit, ::approve, ::confirm, ::checkReceipt, ::discard)

    private fun live(): Boolean = !closed.get() && foreground() && isCurrentHandoff() &&
        Build.VERSION.SDK_INT >= 35 && app.packageName == "ar.com.faro.alpha.v2coredev" &&
        (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
        app.applicationInfo.uid == Process.myUid() && !FaroV5HostCertification.V2_ACTIVE_ENABLED &&
        handoff.read.principal == FaroV5W05StockPanelPolicy.principal(app.packageName, app.applicationInfo.uid)

    private fun <T> useOperator(block: (Sql16DevRecipeMenuOperator) -> T): T {
        check(live())
        val t = handoff.read
        val base = app.noBackupFilesDir.toPath().toRealPath()
        check(t.root.parent == base && t.root.toRealPath() == t.root)
        val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(t.root, gate, ::live, transport).use {
            block(it.bindRecipeMenuOperatorDevOnly(t.operation, t.pointer, t.seal, t.pin, grant))
        }
    }

    private fun submit(edit: FaroV5KitchenEdit) = submitTask {
        if (pending != null) return@submitTask
        val (intent, description) = command(edit)
        val draft = useOperator { it.review(intent, "kitchen-ui:" + UUID.randomUUID()) }
        synchronized(updates) {
            if (!live()) return@synchronized
            if (draft == null) {
                updates.value = FaroV5KitchenOperatorUi(busy = true, message = "Cambio rechazado. Revisá la versión y las referencias.")
            } else {
                pending = Pending(draft, description)
                updates.value = FaroV5KitchenOperatorUi(busy = true, draft = description)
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
                updates.value = FaroV5KitchenOperatorUi(busy = true, draft = before.description, approved = true)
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
                    updates.value = FaroV5KitchenOperatorUi(busy = true, message = "Confirmado. Recibo: " + outcome.receipt)
                    refresh()
                }
                Sql16DevRecipeMenuOutcome.Denied -> {
                    if (!onlyCheck) pending = null
                    updates.value = if (onlyCheck) updates.value.copy(
                        message = "Recibo todavía no verificado. No se volvió a aplicar.",
                    ) else FaroV5KitchenOperatorUi(message = "Cambio rechazado. No hay un nuevo recibo.")
                }
                Sql16DevRecipeMenuOutcome.CheckRequired -> updates.value = FaroV5KitchenOperatorUi(
                    busy = true, message = "Resultado incierto. Consultá el recibo sin volver a aplicar.",
                    draft = before.description, approved = true, recovery = true,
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

    private fun command(edit: FaroV5KitchenEdit): Pair<Sql16DevRecipeMenuIntent, String> = when (edit) {
        is FaroV5KitchenEdit.Save -> {
            val rows = edit.ingredients.lines().map(String::trim).filter(String::isNotEmpty)
            check(rows.size in 1..30)
            val ingredients = rows.map { line ->
                val bits = line.split(';').map(String::trim)
                check(bits.size in 3..4)
                val q = checkNotNull(FaroV5W05StockPanelPolicy.quantity(bits[1]))
                val unit = when (bits[2].lowercase(java.util.Locale.ROOT)) {
                    "u" -> HouseholdNeedUnit.UNIT
                    "g" -> HouseholdNeedUnit.GRAM
                    "kg" -> HouseholdNeedUnit.KILOGRAM
                    "ml" -> HouseholdNeedUnit.MILLILITER
                    "l" -> HouseholdNeedUnit.LITER
                    "paquetes" -> HouseholdNeedUnit.PACKAGE
                    else -> error("Unrecognized ingredient unit")
                }
                HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(bits[0]), HouseholdNeedQuantity(q, unit),
                    bits.getOrNull(3)?.takeIf(String::isNotEmpty)?.let(::HouseholdRecipeSourceRef))
            }
            val servings = checkNotNull(edit.servings.toIntOrNull()).also { check(it in 1..9999) }
            val recipe = HouseholdRecipe(HouseholdRecipeId(edit.base?.key ?: "recipes:" + UUID.randomUUID()),
                edit.title.trim(), servings, ingredients, edit.base?.revision ?: 0L)
            Sql16DevRecipeMenuIntent.Save(recipe) to
                ((if (edit.base == null) "Crear " else "Editar ") + recipe.name + ", " + servings + " porciones.\n" +
                    rows.joinToString("\n"))
        }
        is FaroV5KitchenEdit.Delete -> Sql16DevRecipeMenuIntent.Change(HouseholdKitchenLifecycleChange(
            HouseholdKitchenLifecycleAction.DELETE_RECIPE, edit.base.key, edit.base.revision,
        )) to ("Eliminar receta: " + edit.base.title)
        is FaroV5KitchenEdit.Plan -> {
            val day = LocalDate.parse(edit.date)
            val servings = checkNotNull(edit.servings.toIntOrNull()).also { check(it in 1..9999) }
            Sql16DevRecipeMenuIntent.Change(HouseholdKitchenLifecycleChange(
                HouseholdKitchenLifecycleAction.PLAN_MEAL, "menu:" + UUID.randomUUID(), 0L,
                HouseholdRecipeId(edit.base.key), edit.base.revision, day.toEpochDay(), servings,
            )) to ("Planificar " + edit.base.title + " para " + day + " · " + servings + " porciones")
        }
        is FaroV5KitchenEdit.Cancel -> Sql16DevRecipeMenuIntent.Change(HouseholdKitchenLifecycleChange(
            HouseholdKitchenLifecycleAction.CANCEL_MEAL, edit.base.key, edit.base.revision,
        )) to ("Cancelar menú: " + edit.base.label)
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
