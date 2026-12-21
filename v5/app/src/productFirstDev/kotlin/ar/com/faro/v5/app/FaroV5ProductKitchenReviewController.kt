package ar.com.faro.v5.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import ar.com.faro.v5.generation.projectKitchenProductRead
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.OperationId
import ar.com.faro.v5.kernel.contracts.PlanFingerprint
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.KitchenMealChange
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.surface.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.*
import java.security.SecureRandom
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

/** ProductFirst's independent synthetic root; no W05 handoff or M4A ticket is an admission. */
internal class FaroV5ProductKitchenReviewController(
    context: Context, private val executor: Executor,
    private val foregroundGesture: () -> Boolean, private val hostLive: () -> Boolean,
) : FaroV5KitchenReviewPort {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val epoch = AtomicLong()
    @Volatile private var visible = false
    @Volatile private var active: Session? = null
    private val mutable = MutableStateFlow(FaroV5KitchenReviewState())
    override val state: StateFlow<FaroV5KitchenReviewState> = mutable
    private val spec = Sql16DevSyntheticEnrollment
    private val chat = ConversationId(spec.PRODUCT_KITCHEN_MENU_CHAT)
    private val marker get() = app.noBackupFilesDir.toPath().resolve("faro-m4b-menu-confirmation-v1.ref")

    private data class Session(val ticket: Long, val end: Long) {
        var pending: Pending? = null
    }
    private data class Pending(val admission: Sql16DevRecipeMenuAdmission, val review: Sql16DevRecipeMenuReview,
        val description: String, val edit: FaroV5KitchenEdit)
    private data class Snapshot(val preview: FaroV5KitchenProductPreview,
        val recipes: List<FaroV5KitchenRecipeChoice>, val meals: List<FaroV5KitchenMealChoice>)

    override fun enter() { visible = true }
    override fun leave() { visible = false; revoke() }
    fun revoke() {
        epoch.incrementAndGet()
        active = null
        mutable.value = FaroV5KitchenReviewState()
    }
    override fun closeProfile() = revoke()

    private fun live(s: Session): Boolean =
        visible && active === s && epoch.get() == s.ticket && hostLive() && SystemClock.elapsedRealtime() < s.end

    private fun use(s: Session, enrollment: Boolean = false, body: (Sql16DevSyntheticEnrollment.Expected, String, FileSql16DevRootLeaseOwner) -> Unit) =
        FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }, enrollment, body)

    private fun snapshot(s: Session, enrollment: Boolean = false): Snapshot {
        var result: Snapshot? = null
        use(s, enrollment) { expected, pin, owner ->
            val now = System.currentTimeMillis()
            val day = LocalDate.now(ZoneOffset.UTC).toEpochDay()
            result = owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, expected.pointer, expected.seal, pin,
                { live(s) }) { rows ->
                val read = checkNotNull(projectKitchenProductRead(rows, spec.PRODUCT_KITCHEN_MENU_PRINCIPAL,
                    expected.pointer, now, day, day + 6L))
                val mine = rows.kitchen.recipes.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }
                val recipes = mine.groupBy { it.recipeRef }.values.map { it.maxBy { x -> x.revision } }
                    .filter { it.type == KitchenRecipeChange.SAVE }.map { r ->
                        val lines = rows.kitchen.ingredients.filter {
                            it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL && it.recipeEventRef == r.eventRef
                        }.sortedBy { it.line }.joinToString("\n") { line ->
                            val amount = java.math.BigDecimal.valueOf(line.thousandths.toLong(), 3).stripTrailingZeros().toPlainString()
                            val unit = when (line.unit) {
                                HouseholdNeedUnit.UNIT -> "u"
                                HouseholdNeedUnit.GRAM -> "g"
                                HouseholdNeedUnit.KILOGRAM -> "kg"
                                HouseholdNeedUnit.MILLILITER -> "ml"
                                HouseholdNeedUnit.LITER -> "l"
                                HouseholdNeedUnit.PACKAGE -> "paquetes"
                            }
                            listOfNotNull(line.stockItemRef, amount, unit, line.sourceRef).joinToString("; ")
                        }
                        FaroV5KitchenRecipeChoice(r.recipeRef, r.revision, checkNotNull(r.title),
                            checkNotNull(r.baseServings), lines)
                    }.sortedWith(compareBy({ it.title }, { it.key }))
                val meals = rows.kitchen.meals.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }
                    .groupBy { it.mealRef }.values.map { it.maxBy { x -> x.revision } }
                    .filter { it.type == KitchenMealChange.PLAN }.sortedBy { it.day }.map { m ->
                        val name = checkNotNull(mine.singleOrNull { it.eventRef == m.recipeEventRef }?.title)
                        FaroV5KitchenMealChoice(m.mealRef, m.revision,
                            "$name · ${LocalDate.ofEpochDay(m.day)} · ${m.servings} porciones")
                    }
                Snapshot(read.presentation(), recipes, meals)
            }
        }
        return checkNotNull(result)
    }

    private fun presentation(s: Snapshot, message: String = "", recovery: Boolean = false) =
        FaroV5KitchenReviewState(open = true, snapshot = s.preview, recipes = s.recipes, meals = s.meals,
            message = message, recovery = recovery)

    override fun openProfile() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!visible || !foregroundGesture() || !hostLive() || active != null) return
        val s = Session(epoch.incrementAndGet(), SystemClock.elapsedRealtime() + 180_000L)
        active = s
        mutable.value = FaroV5KitchenReviewState(open = true, busy = true)
        main.postDelayed({ if (active === s) revoke() }, 180_000L)
        execute(s) {
            val view = snapshot(s, enrollment = true)
            val pending = !Files.notExists(marker, NOFOLLOW_LINKS)
            presentation(view, if (pending) "Hay una confirmación pendiente de verificar. Consultá el recibo." else "",
                recovery = pending)
        }
    }

    private fun task(work: (Session) -> FaroV5KitchenReviewState) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val s = active ?: return
        if (!foregroundGesture() || !live(s)) { revoke(); return }
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true)
        execute(s) { work(s) }
    }

    private fun execute(s: Session, work: () -> FaroV5KitchenReviewState) {
        try {
            executor.execute {
                val result = runCatching {
                    check(live(s))
                    work()
                }.getOrElse {
                    val uncertain = !Files.notExists(marker, NOFOLLOW_LINKS)
                    s.pending = null
                    mutable.value.copy(busy = false, draft = null, approved = false, recovery = uncertain,
                        message = if (uncertain) "Resultado incierto. Sólo consultar recibo." else "No se verificó la operación.")
                }
                main.post {
                    if (active === s) {
                        if (!live(s) || !foregroundGesture()) revoke()
                        else mutable.value = result.copy(busy = false)
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { revoke() }
    }

    private fun grant(s: Session, target: Sql16DevMenuTarget, receiptOnly: Boolean = false) =
        Sql16DevRecipeMenuAdmission(chat, spec.PRODUCT_KITCHEN_MENU_PRINCIPAL,
            generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 },
            { live(s) }, receiptOnly = receiptOnly, allowReconciliation = receiptOnly, menuTarget = target)

    private fun <T> operator(s: Session, admission: Sql16DevRecipeMenuAdmission, call: (Sql16DevRecipeMenuOperator) -> T): T =
        FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }) { expected, pin, owner ->
            call(owner.bindRecipeMenuOperatorDevOnly(expected.operation, expected.pointer, expected.seal, pin, admission))
        }

    private fun validateSelection(edit: FaroV5KitchenEdit, current: Snapshot) {
        when (edit) {
            is FaroV5KitchenEdit.Save -> edit.base?.let { check(it in current.recipes) }
            is FaroV5KitchenEdit.Delete -> check(edit.base in current.recipes)
            is FaroV5KitchenEdit.Plan -> check(edit.base in current.recipes)
            is FaroV5KitchenEdit.Cancel -> check(edit.base in current.meals)
        }
    }

    private data class Command(val intent: Sql16DevRecipeMenuIntent, val target: Sql16DevMenuTarget, val description: String)
    private fun command(edit: FaroV5KitchenEdit, current: Snapshot): Command {
        fun requireRecipe(r: FaroV5KitchenRecipeChoice) { check(r in current.recipes) }
        fun change(c: HouseholdKitchenLifecycleChange, title: String) =
            Command(Sql16DevRecipeMenuIntent.Change(c), Sql16DevMenuTarget(c.action.operationId, c.ref), title)
        return when (edit) {
            is FaroV5KitchenEdit.Save -> {
                edit.base?.let(::requireRecipe)
                val ingredients = edit.ingredients.lines().filter(String::isNotBlank).map { line ->
                    val p = line.split(';').map(String::trim)
                    check(p.size == 3 || p.size == 4)
                    val unit = when (p[2]) {
                        "u" -> HouseholdNeedUnit.UNIT; "g" -> HouseholdNeedUnit.GRAM; "kg" -> HouseholdNeedUnit.KILOGRAM
                        "ml" -> HouseholdNeedUnit.MILLILITER; "l" -> HouseholdNeedUnit.LITER; "paquetes" -> HouseholdNeedUnit.PACKAGE
                        else -> error("unidad")
                    }
                    val q = p[1].replace(',', '.').toBigDecimal().movePointRight(3).longValueExact()
                    // New lot/source references are not admitted by this bounded lifecycle interface.
                    check(p.size == 3)
                    HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(p[0]), HouseholdNeedQuantity(q, unit))
                }
                val recipe = HouseholdRecipe(HouseholdRecipeId(edit.base?.key ?: "m4b-recipe:" + UUID.randomUUID()),
                    edit.title.trim(), edit.servings.toInt().also { check(it in 1..9999) }, ingredients, edit.base?.revision ?: 0)
                Command(Sql16DevRecipeMenuIntent.Save(recipe), Sql16DevMenuTarget(HouseholdRecipeSaveReview.OPERATION, recipe.id.value),
                    "${if (edit.base == null) "Crear" else "Editar"} ${recipe.name} · ${recipe.baseServings} porciones\n${edit.ingredients}")
            }
            is FaroV5KitchenEdit.Delete -> {
                requireRecipe(edit.base)
                change(HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.DELETE_RECIPE, edit.base.key,
                    edit.base.revision), "Eliminar receta: ${edit.base.title}")
            }
            is FaroV5KitchenEdit.Plan -> {
                requireRecipe(edit.base)
                val date = LocalDate.parse(edit.date)
                val count = edit.servings.toInt().also { check(it in 1..9999) }
                change(HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.PLAN_MEAL,
                    "m4b-meal:" + UUID.randomUUID(), 0L, HouseholdRecipeId(edit.base.key), edit.base.revision,
                    date.toEpochDay(), count), "Planificar ${edit.base.title} · $date · $count porciones")
            }
            is FaroV5KitchenEdit.Cancel -> {
                check(edit.base in current.meals)
                change(HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL, edit.base.key,
                    edit.base.revision), "Cancelar jornada: ${edit.base.label}")
            }
        }
    }

    override fun submit(edit: FaroV5KitchenEdit) = task { s ->
        check(s.pending == null && Files.notExists(marker, NOFOLLOW_LINKS))
        val view = snapshot(s)
        val command = command(edit, view)
        val admission = grant(s, command.target)
        val review = operator(s, admission) { it.review(command.intent, "m4b:" + UUID.randomUUID()) }
        if (review == null) presentation(view, "Cambio rechazado. Revisá la versión y los datos.")
        else {
            s.pending = Pending(admission, review, command.description, edit)
            presentation(view).copy(draft = command.description)
        }
    }

    override fun approve() = task { s ->
        val pending = checkNotNull(s.pending)
        check(!pending.review.approved && Files.notExists(marker, NOFOLLOW_LINKS))
        validateSelection(pending.edit, snapshot(s))
        val approved = checkNotNull(operator(s, pending.admission) { it.approve(pending.review) })
        s.pending = pending.copy(review = approved)
        mutable.value.copy(approved = true)
    }

    override fun discard() = task { s ->
        check(Files.notExists(marker, NOFOLLOW_LINKS))
        s.pending = null
        presentation(snapshot(s), "Revisión cerrada sin confirmar cambios.")
    }

    override fun confirm() = task { s ->
        val pending = checkNotNull(s.pending)
        check(pending.review.approved && live(s))
        validateSelection(pending.edit, snapshot(s))
        check(live(s))
        val key = pending.review.receiptKey()
        writeMarker(key) // sync BEFORE any Apply. Restarts cannot silently reapply.
        val outcome = operator(s, pending.admission) { it.confirm(pending.review) }
        s.pending = null
        finish(s, outcome)
    }

    override fun checkReceipt() = task { s ->
        val key = readMarker()
        val outcome = operator(s, grant(s, key.target, receiptOnly = true)) { it.checkMenuReceipt(key) }
        finish(s, outcome)
    }

    private fun finish(s: Session, outcome: Sql16DevRecipeMenuOutcome): FaroV5KitchenReviewState {
        val view = snapshot(s)
        if (outcome is Sql16DevRecipeMenuOutcome.Committed && live(s)) {
            Files.delete(marker)
            syncParent()
            return presentation(view, "Confirmado · Recibo: ${outcome.receipt}")
        }
        return presentation(view, "Resultado no verificado. No se volvió a aplicar.", recovery = true)
    }

    private fun writeMarker(key: Sql16DevMenuReceiptKey) {
        val content = listOf(key.target.operation.value, key.target.ref, key.reviewId, key.fingerprint.value).joinToString("\n")
        check(!content.contains('\r'))
        FileChannel.open(marker, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
            val bytes = ByteBuffer.wrap(content.toByteArray(Charsets.UTF_8))
            while (bytes.hasRemaining()) check(out.write(bytes) > 0)
            out.force(true)
        }
        syncParent()
    }
    private fun readMarker(): Sql16DevMenuReceiptKey {
        check(Files.isRegularFile(marker, NOFOLLOW_LINKS) &&
            (Files.getAttribute(marker, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        val data = Files.newInputStream(marker, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
        check(data.size in 1..4096)
        val lines = data.toString(Charsets.UTF_8).split('\n')
        check(lines.size == 4)
        return Sql16DevMenuReceiptKey(Sql16DevMenuTarget(OperationId(lines[0]), lines[1]), lines[2], PlanFingerprint(lines[3]))
    }
    private fun syncParent() = FileChannel.open(marker.parent, READ, NOFOLLOW_LINKS).use { it.force(true) }

    private companion object { val entropy = SecureRandom() }
}
