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
import ar.com.faro.v5.store.reality.KitchenPreparationChange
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
        var prepPending: PrepPending? = null
        var foodPending: FoodPending? = null
    }
    private data class Pending(val admission: Sql16DevRecipeMenuAdmission, val review: Sql16DevRecipeMenuReview,
        val description: String, val edit: FaroV5KitchenEdit)
    private data class PrepPending(val admission: Sql16DevKitchenPrepAdmission, val review: Sql16DevKitchenPrepReview,
        val draft: FaroV5KitchenPrepDraft? = null, val undo: FaroV5KitchenPrepUndoChoice? = null)
    private data class FoodPending(val admission: Sql16DevPreparedFoodAdmission, val review: Sql16DevPreparedFoodDraft,
        val edit: FaroV5KitchenFoodEdit)
    private data class Snapshot(val preview: FaroV5KitchenProductPreview,
        val recipes: List<FaroV5KitchenRecipeChoice>, val meals: List<FaroV5KitchenMealChoice>,
        val preparations: List<FaroV5KitchenPrepChoice>, val history: List<String>, val undo: List<FaroV5KitchenPrepUndoChoice>,
        val food: List<FaroV5KitchenFoodChoice>)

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
                val plan = read.plan
                val currentRecipes = mine.groupBy { it.recipeRef }.values.map { it.maxBy { x -> x.revision } }
                    .filter { it.type == KitchenRecipeChange.SAVE }.associateBy { it.eventRef }
                val originalRecipes = mine.associateBy { it.eventRef }
                val ownMeals = rows.kitchen.meals.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }
                    .groupBy { it.mealRef }.values.map { it.maxBy { x -> x.revision } }
                    .filter { it.type == KitchenMealChange.PLAN && it.day >= day }
                    .sortedWith(compareBy({ it.day }, { it.mealRef }))
                val preparations = rows.kitchen.preparations.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }
                val undone = preparations.filter { it.type == KitchenPreparationChange.UNDO }.mapNotNull { it.originRef }.toSet()
                val ownLots = rows.stock.historical.historical.historical.purchases
                    .filter { it.confirmedBy == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }.groupBy { it.stockItemRef to it.unit }
                val prepChoices = ownMeals.mapNotNull { m ->
                    val recipe = currentRecipes[m.recipeEventRef] ?: return@mapNotNull null
                    if (preparations.any { it.mealEventRef == m.eventRef &&
                            it.type == KitchenPreparationChange.PREPARED && it.eventRef !in undone }) return@mapNotNull null
                    val lines = rows.kitchen.ingredients.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL &&
                        it.recipeEventRef == recipe.eventRef }
                    val model = HouseholdRecipe(HouseholdRecipeId(recipe.recipeRef), checkNotNull(recipe.title),
                        checkNotNull(recipe.baseServings), lines.map {
                            HouseholdRecipeIngredient(HouseholdRecipeStockItemRef(it.stockItemRef),
                                HouseholdNeedQuantity(it.thousandths.toLong(), it.unit), it.sourceRef?.let(::HouseholdRecipeSourceRef))
                        }, recipe.revision)
                    val label = model.name + " · " + LocalDate.ofEpochDay(m.day) + " · " + m.servings + " porciones"
                    FaroV5KitchenPrepChoice(m.mealRef, m.revision, recipe.recipeRef, recipe.revision,
                        m.servings, plan.ledgerRevision, label, model.preview(m.servings).ingredients.map {
                            val key = it.stockItemRef.value to it.quantity.unit.name
                            FaroV5KitchenPrepNeed(it.stockItemRef.value, it.quantity.unit.name, it.quantity.thousandths,
                                it.sourceRef?.value, ownLots[key].orEmpty().map { lot -> lot.purchaseRef }.sorted().take(12))
                        })
                }
                val prepared = preparations.filter { it.type == KitchenPreparationChange.PREPARED }
                val history = prepared.map { row ->
                    (if (row.eventRef in undone) "Deshecha: " else "Preparada: ") +
                        checkNotNull(originalRecipes.getValue(row.recipeEventRef).title) + " · " + row.servings +
                        " porciones · Recibo: " + row.transactionRef
                } + preparations.filter { it.type == KitchenPreparationChange.UNDO }.map { "Recibo de compensación: " + it.transactionRef }
                val foodHistory = rows.kitchen.preparedFood.filter { it.principal == spec.PRODUCT_KITCHEN_MENU_PRINCIPAL }
                    .map { it.preparationEventRef }.toSet()
                val undo = prepared.filter { it.eventRef !in undone && it.eventRef !in foodHistory }.map {
                    val recipe = originalRecipes.getValue(it.recipeEventRef)
                    FaroV5KitchenPrepUndoChoice(recipe.recipeRef, it.transactionRef,
                        checkNotNull(recipe.title) + " · " + it.servings + " porciones")
                }
                val food = read.prepared.map { row ->
                    FaroV5KitchenFoodChoice(row.preparationRef, row.preparationReceipt, row.title, row.foodRevision,
                        row.lotRef, row.unit?.name, row.remainingThousandths,
                        row.undo?.let { FaroV5KitchenFoodUndo(it.receipt, it.measured, it.unit.name, it.thousandths, it.sourceRef) })
                }
                Snapshot(read.presentation(), recipes, meals, prepChoices, history, undo, food)
            }
        }
        return checkNotNull(result)
    }

    private fun presentation(s: Snapshot, message: String = "", recovery: Boolean = false) =
        FaroV5KitchenReviewState(open = true, snapshot = s.preview, recipes = s.recipes, meals = s.meals,
            message = message, recovery = recovery, preparations = s.preparations, preparationHistory = s.history,
            preparationUndo = s.undo, preparedFood = s.food)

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
                    s.prepPending = null
                    s.foodPending = null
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
        check(s.pending == null && s.prepPending == null && s.foodPending == null && Files.notExists(marker, NOFOLLOW_LINKS))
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

    private fun prepGrant(s: Session, target: Sql16DevPrepTarget, receiptOnly: Boolean = false,
        grantEpoch: Long = generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 }) =
        Sql16DevKitchenPrepAdmission(chat, spec.PRODUCT_KITCHEN_MENU_PRINCIPAL,
            grantEpoch, { live(s) },
            productTarget = target, receiptOnly = receiptOnly,
            mayUndoPreparation = { live(s) && target.operation == HouseholdKitchenUndoReview.OPERATION })

    private fun <T> prepOperator(s: Session, admission: Sql16DevKitchenPrepAdmission,
        call: (Sql16DevKitchenPreparationOperator) -> T): T =
        FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }) { expected, pin, owner ->
            call(owner.bindKitchenPreparationDevOnly(expected.operation, expected.pointer, expected.seal, pin, admission))
        }

    private fun allocation(edit: FaroV5KitchenPrepDraft): List<HouseholdPreparationAllocation> {
        val choice = edit.menu
        check(choice.needs.size in 1..64 && choice.needs.size == edit.lots.size)
        data class Key(val item: String, val unit: HouseholdNeedUnit, val lot: String)
        val amounts = mutableMapOf<Key, Long>()
        for ((i, line) in choice.needs.withIndex()) {
            val lot = edit.lots[i]
            check(lot in line.knownLots && (line.pinnedLot == null || lot == line.pinnedLot) && line.thousandths > 0)
            val key = Key(line.item, HouseholdNeedUnit.valueOf(line.unit), lot)
            amounts[key] = Math.addExact(amounts[key] ?: 0, line.thousandths)
        }
        return amounts.map { (key, amount) ->
            HouseholdPreparationAllocation(HouseholdRecipeStockItemRef(key.item), HouseholdNeedQuantity(amount, key.unit),
                HouseholdRecipeSourceRef(key.lot))
        }
    }

    override fun submitPreparation(edit: FaroV5KitchenPrepDraft) = task { s ->
        check(s.pending == null && s.prepPending == null && s.foodPending == null && Files.notExists(marker, NOFOLLOW_LINKS))
        val view = snapshot(s)
        val c = edit.menu
        check(c in view.preparations)
        val lines = allocation(edit)
        val target = Sql16DevPrepTarget(HouseholdKitchenPreparationReview.OPERATION, c.recipeRef, c.mealRef,
            c.recipeRevision, c.mealRevision, c.ledgerRevision)
        val grantEpoch = generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 }
        val admission = prepGrant(s, target, grantEpoch = grantEpoch)
        val draft = FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }) { expected, pin, owner ->
            val intent = HouseholdKitchenPreparationReview(spec.PRODUCT_KITCHEN_MENU_PRINCIPAL, chat.value,
                HouseholdReviewGeneration(expected.pointer.generationId.value, expected.pointer.sequence),
                grantEpoch, HouseholdRecipeId(c.recipeRef), c.recipeRevision, c.servings,
                c.mealRef, c.mealRevision, c.ledgerRevision, lines)
            owner.bindKitchenPreparationDevOnly(expected.operation, expected.pointer, expected.seal, pin, admission)
                .review(intent, "m4b2-prep:" + UUID.randomUUID())
        }
        if (draft == null) presentation(view, "Preparación rechazada. Verificá los lotes, el stock y la jornada.")
        else {
            s.prepPending = PrepPending(admission, draft, draft = edit)
            presentation(view).copy(draft = c.label + "\nConsumir del inventario DEV:\n" + lines.joinToString("\n") {
                val amount = java.math.BigDecimal.valueOf(it.quantity.thousandths, 3).stripTrailingZeros().toPlainString()
                "${it.item.value}: $amount ${it.quantity.unit.name} · lote ${it.lot.value}"
            })
        }
    }

    override fun submitUndo(choice: FaroV5KitchenPrepUndoChoice) = task { s ->
        check(s.pending == null && s.prepPending == null && s.foodPending == null && Files.notExists(marker, NOFOLLOW_LINKS))
        val view = snapshot(s)
        check(choice in view.undo)
        val target = Sql16DevPrepTarget(HouseholdKitchenUndoReview.OPERATION, choice.recipeRef, choice.transactionRef)
        val admission = prepGrant(s, target)
        val draft = prepOperator(s, admission) { it.reviewUndo(choice.transactionRef, choice.recipeRef, "m4b2-undo:" + UUID.randomUUID()) }
        if (draft == null) presentation(view, "No se pudo deshacer esta preparación.")
        else {
            s.prepPending = PrepPending(admission, draft, undo = choice)
            presentation(view).copy(draft = "Deshacer ${choice.label}\nRecibo de origen: ${choice.transactionRef}")
        }
    }

    private fun foodGrant(s: Session, target: Sql16DevFoodTarget, receiptOnly: Boolean = false,
        grantEpoch: Long = generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 }) =
        Sql16DevPreparedFoodAdmission(chat, spec.PRODUCT_KITCHEN_MENU_PRINCIPAL, grantEpoch,
            { live(s) }, target, receiptOnly)

    private fun <T> foodOperator(s: Session, admission: Sql16DevPreparedFoodAdmission,
        call: (Sql16DevPreparedFoodOperator) -> T): T =
        FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }) { expected, pin, owner ->
            call(owner.bindPreparedFoodDevOnly(expected.operation, expected.pointer, expected.seal, pin, admission))
        }

    private fun foodAmount(raw: String): Int {
        check(raw.length in 1..24 && Regex("[0-9]+([.,][0-9]{1,3})?").matches(raw))
        return raw.replace(',', '.').toBigDecimal().movePointRight(3).intValueExact().also { check(it > 0) }
    }

    private fun foodTarget(edit: FaroV5KitchenFoodEdit, view: Snapshot): Sql16DevFoodTarget {
        val c = edit.choice
        check(c in view.food)
        return when (edit) {
            is FaroV5KitchenFoodEdit.Measure -> {
                check(c.lotRef == null && c.remaining == null)
                Sql16DevFoodTarget(Sql16DevFoodKind.MEASURE, c.prepRef, c.prepReceipt, c.revision,
                    HouseholdNeedUnit.valueOf(edit.unit), foodAmount(edit.quantity))
            }
            is FaroV5KitchenFoodEdit.Use -> {
                val qty = foodAmount(edit.quantity)
                check(qty.toLong() <= checkNotNull(c.remaining))
                Sql16DevFoodTarget(Sql16DevFoodKind.USE, c.prepRef, c.prepReceipt, c.revision,
                    HouseholdNeedUnit.valueOf(checkNotNull(c.unit)), qty, checkNotNull(c.lotRef))
            }
            is FaroV5KitchenFoodEdit.Undo -> {
                val origin = checkNotNull(c.undo)
                Sql16DevFoodTarget(Sql16DevFoodKind.UNDO, c.prepRef, c.prepReceipt, c.revision,
                    HouseholdNeedUnit.valueOf(origin.unit), origin.thousandths, origin.sourceRef, origin.receipt,
                    if (origin.measured) HouseholdPreparedFoodAction.CONFIRM_LEFTOVER else HouseholdPreparedFoodAction.USE)
            }
        }
    }

    override fun submitFood(edit: FaroV5KitchenFoodEdit) = task { s ->
        check(s.pending == null && s.prepPending == null && s.foodPending == null && Files.notExists(marker, NOFOLLOW_LINKS))
        val view = snapshot(s)
        val target = foodTarget(edit, view)
        val grantEpoch = generateSequence { entropy.nextLong().ushr(1) }.first { it > 0 }
        val admission = foodGrant(s, target, grantEpoch = grantEpoch)
        val draft = if (target.kind == Sql16DevFoodKind.UNDO) {
            foodOperator(s, admission) { it.reviewUndo("m4b2-food-undo:" + UUID.randomUUID()) }
        } else FaroV5ProductKitchenSyntheticRead.useMenu(app, { live(s) }) { expected, pin, owner ->
            val action = if (target.kind == Sql16DevFoodKind.MEASURE) HouseholdPreparedFoodAction.CONFIRM_LEFTOVER
                else HouseholdPreparedFoodAction.USE
            val intent = HouseholdPreparedFoodReview(action, spec.PRODUCT_KITCHEN_MENU_PRINCIPAL, chat.value,
                HouseholdReviewGeneration(expected.pointer.generationId.value, expected.pointer.sequence),
                grantEpoch, target.prepRef, target.prepReceipt, target.revision,
                target.unit, target.thousandths, target.lotRef)
            owner.bindPreparedFoodDevOnly(expected.operation, expected.pointer, expected.seal, pin, admission)
                .review(intent, "m4b2-food:" + UUID.randomUUID())
        }
        if (draft == null) presentation(view, "Sobrante no admitido. Verificá cantidad, unidad y recibo.")
        else {
            s.foodPending = FoodPending(admission, draft, edit)
            val verb = when (target.kind) {
                Sql16DevFoodKind.MEASURE -> "Registrar sobrante medido"
                Sql16DevFoodKind.USE -> "Usar preparado"
                Sql16DevFoodKind.UNDO -> "Deshacer " + if (target.originAction == HouseholdPreparedFoodAction.USE) "uso" else "medición"
            }
            val qty = java.math.BigDecimal.valueOf(target.thousandths.toLong(), 3).stripTrailingZeros().toPlainString()
            presentation(view).copy(draft = "$verb: ${edit.choice.title} · $qty ${target.unit.name}" +
                "\nRecibo de origen: ${target.originReceipt ?: target.prepReceipt}\nNo modifica ingredientes.")
        }
    }

    private fun validatePreparation(p: PrepPending, view: Snapshot) {
        p.draft?.let { check(it.menu in view.preparations); allocation(it) }
        p.undo?.let { check(it in view.undo) }
    }

    override fun approve() = task { s ->
        s.foodPending?.let { p ->
            check(!p.review.approved && Files.notExists(marker, NOFOLLOW_LINKS))
            check(foodTarget(p.edit, snapshot(s)) == p.review.receiptKey().target)
            val approved = checkNotNull(foodOperator(s, p.admission) { it.approve(p.review) })
            s.foodPending = p.copy(review = approved)
            return@task mutable.value.copy(approved = true)
        }
        s.prepPending?.let { p ->
            check(!p.review.approved && Files.notExists(marker, NOFOLLOW_LINKS))
            validatePreparation(p, snapshot(s))
            val approved = checkNotNull(prepOperator(s, p.admission) { it.approve(p.review) })
            s.prepPending = p.copy(review = approved)
            return@task mutable.value.copy(approved = true)
        }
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
        s.prepPending = null
        s.foodPending = null
        presentation(snapshot(s), "Revisión cerrada sin confirmar cambios.")
    }

    override fun confirm() = task { s ->
        s.foodPending?.let { p ->
            check(p.review.approved && live(s))
            val key = p.review.receiptKey()
            check(foodTarget(p.edit, snapshot(s)) == key.target && live(s))
            writeFoodMarker(key)
            val outcome = foodOperator(s, p.admission) { it.confirm(p.review) }
            s.foodPending = null
            return@task finish(s, outcome)
        }
        s.prepPending?.let { p ->
            check(p.review.approved && live(s))
            validatePreparation(p, snapshot(s))
            check(live(s))
            writePrepMarker(p.review.receiptKey())
            val outcome = prepOperator(s, p.admission) { it.confirm(p.review) }
            s.prepPending = null
            return@task finish(s, outcome)
        }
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
        val lines = readMarker()
        val outcome = if (lines.size == 4) {
            val key = Sql16DevMenuReceiptKey(Sql16DevMenuTarget(OperationId(lines[0]), lines[1]), lines[2], PlanFingerprint(lines[3]))
            operator(s, grant(s, key.target, receiptOnly = true)) { it.checkMenuReceipt(key) }
        } else if (lines.size == 12 && lines[0] == "food-v1") {
            val key = Sql16DevFoodReceiptKey(Sql16DevFoodTarget(Sql16DevFoodKind.valueOf(lines[1]),
                lines[2], lines[3], lines[4].toLong(), HouseholdNeedUnit.valueOf(lines[5]), lines[6].toInt(),
                lines[7].takeIf(String::isNotEmpty), lines[8].takeIf(String::isNotEmpty),
                lines[9].takeIf(String::isNotEmpty)?.let { HouseholdPreparedFoodAction.valueOf(it) }),
                lines[10], PlanFingerprint(lines[11]))
            foodOperator(s, foodGrant(s, key.target, receiptOnly = true)) { it.checkReceipt(key) }
        } else {
            check(lines.size == 9 && lines[0] == "prep-v1")
            val key = Sql16DevPrepReceiptKey(Sql16DevPrepTarget(OperationId(lines[1]), lines[2], lines[3],
                lines[4].takeIf(String::isNotEmpty)?.toLong(), lines[5].takeIf(String::isNotEmpty)?.toLong(),
                lines[6].takeIf(String::isNotEmpty)?.toLong()), lines[7], PlanFingerprint(lines[8]))
            prepOperator(s, prepGrant(s, key.target, receiptOnly = true)) { it.checkProductReceipt(key) }
        }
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
        writeMarkerLines(listOf(key.target.operation.value, key.target.ref, key.reviewId, key.fingerprint.value))
    }
    private fun writePrepMarker(key: Sql16DevPrepReceiptKey) = with(key.target) {
        writeMarkerLines(listOf("prep-v1", operation.value, recipe, selection, recipeRevision?.toString().orEmpty(),
            mealRevision?.toString().orEmpty(), ledgerRevision?.toString().orEmpty(), key.reviewId, key.fingerprint.value))
    }
    private fun writeFoodMarker(key: Sql16DevFoodReceiptKey) = with(key.target) {
        writeMarkerLines(listOf("food-v1", kind.name, prepRef, prepReceipt, revision.toString(), unit.name,
            thousandths.toString(), lotRef.orEmpty(), originReceipt.orEmpty(), originAction?.name.orEmpty(),
            key.reviewId, key.fingerprint.value))
    }
    private fun writeMarkerLines(lines: List<String>) {
        check(lines.none { it.contains('\r') || it.contains('\n') })
        val content = lines.joinToString("\n")
        FileChannel.open(marker, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
            val bytes = ByteBuffer.wrap(content.toByteArray(Charsets.UTF_8))
            while (bytes.hasRemaining()) check(out.write(bytes) > 0)
            out.force(true)
        }
        syncParent()
    }
    private fun readMarker(): List<String> {
        check(Files.isRegularFile(marker, NOFOLLOW_LINKS) &&
            (Files.getAttribute(marker, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        val data = Files.newInputStream(marker, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
        check(data.size in 1..4096)
        val lines = data.toString(Charsets.UTF_8).split('\n')
        check(lines.size == 4 || (lines.size == 9 && lines[0] == "prep-v1") ||
            (lines.size == 12 && lines[0] == "food-v1"))
        return lines
    }
    private fun syncParent() = FileChannel.open(marker.parent, READ, NOFOLLOW_LINKS).use { it.force(true) }

    private companion object { val entropy = SecureRandom() }
}
