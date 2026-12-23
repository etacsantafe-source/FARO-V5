package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Illustrative presentation snapshot only, supplied explicitly by instrumented
 * tests. No persisted/owner identifiers, permission, callback or Apply port.
 * ProductFirstActivity supplies none: every absent field remains unknown.
 */
data class FaroV5KitchenPreviewRow(
    val title: String, val detail: String, val trailing: String? = null,
    val tone: FaroV5ProductIndicatorTone? = null,
)

data class FaroV5KitchenPreviewSpace(val name: String, val occupiedPercent: Int?)

data class FaroV5KitchenProductPreview(
    val readyPortions: Int? = null,
    val readyCount: Int? = null,
    val nextDay: String? = null,
    val nextCount: Int? = null,
    val suggestions: List<FaroV5KitchenPreviewRow>? = null,
    val attention: List<FaroV5KitchenPreviewRow>? = null,
    val storage: List<FaroV5KitchenPreviewSpace>? = null,
    val supply: FaroV5KitchenPreviewRow? = null,
    val weekTitle: String? = null,
    val weekDays: List<String>? = null,
    val weekCaption: String? = null,
    val plannedPortions: Int? = null,
    val plannedTime: String? = null,
    val planned: List<FaroV5KitchenPreviewRow>? = null,
    val coverage: String? = null,
    val projected: FaroV5KitchenPreviewSpace? = null,
    val recipes: List<FaroV5KitchenPreviewRow>? = null,
    val readyItems: List<FaroV5KitchenPreviewRow>? = null,
    val foods: List<FaroV5KitchenPreviewRow>? = null,
    val preservation: List<FaroV5KitchenPreviewRow>? = null,
    val ingredientForecast: List<FaroV5KitchenPreviewRow>? = null,
    val calendarPlans: List<FaroV5KitchenPreviewRow>? = null,
    val supplyRows: List<FaroV5KitchenPreviewRow>? = null,
)

/** Read state is separate from the illustrative fixture. It contains no owner or grant. */
sealed interface FaroV5KitchenReadState {
    data object Idle : FaroV5KitchenReadState
    data object Loading : FaroV5KitchenReadState
    data object Unavailable : FaroV5KitchenReadState
    data class Ready(val snapshot: FaroV5KitchenProductPreview) : FaroV5KitchenReadState
}

interface FaroV5KitchenReadPort {
    val state: StateFlow<FaroV5KitchenReadState>
    fun enter()
    fun leave()
    fun consult()
}

/** Scalar choices from the same pinned read; these locators are never write authority. */
data class FaroV5KitchenFoodUndo(val receipt: String, val measured: Boolean, val unit: String,
    val thousandths: Int, val sourceRef: String?)
data class FaroV5KitchenFoodChoice(val prepRef: String, val prepReceipt: String, val title: String,
    val revision: Long, val lotRef: String?, val unit: String?, val remaining: Long?,
    val undo: FaroV5KitchenFoodUndo?)
sealed interface FaroV5KitchenFoodEdit {
    val choice: FaroV5KitchenFoodChoice
    data class Measure(override val choice: FaroV5KitchenFoodChoice, val unit: String, val quantity: String) : FaroV5KitchenFoodEdit
    data class Use(override val choice: FaroV5KitchenFoodChoice, val quantity: String) : FaroV5KitchenFoodEdit
    data class Undo(override val choice: FaroV5KitchenFoodChoice) : FaroV5KitchenFoodEdit
}

/** Separate M4B profile. No raw owner rows, authority tokens or Apply ports enter the surface. */
data class FaroV5KitchenReviewState(
    val open: Boolean = false, val busy: Boolean = false,
    val snapshot: FaroV5KitchenProductPreview? = null,
    val recipes: List<FaroV5KitchenRecipeChoice> = emptyList(),
    val meals: List<FaroV5KitchenMealChoice> = emptyList(),
    val draft: String? = null, val approved: Boolean = false,
    val recovery: Boolean = false, val message: String = "",
    val preparations: List<FaroV5KitchenPrepChoice> = emptyList(),
    val preparationHistory: List<String> = emptyList(),
    val preparationUndo: List<FaroV5KitchenPrepUndoChoice> = emptyList(),
    val preparedFood: List<FaroV5KitchenFoodChoice> = emptyList(),
)

interface FaroV5KitchenReviewPort {
    val state: StateFlow<FaroV5KitchenReviewState>
    fun enter()
    fun leave()
    fun openProfile()
    fun closeProfile()
    fun submit(edit: FaroV5KitchenEdit)
    fun submitPreparation(edit: FaroV5KitchenPrepDraft)
    fun submitUndo(choice: FaroV5KitchenPrepUndoChoice)
    fun submitFood(edit: FaroV5KitchenFoodEdit)
    fun approve()
    fun confirm()
    fun discard()
    fun checkReceipt()
}

private const val Unknown = "No disponible"
private const val NoSource = "Sin fuente conectada"
private data class KitchenDetail(val title: String, val lines: List<String>)
private val StorageTypes = listOf("Heladera", "Freezer", "Despensa")

private fun Int?.display(suffix: String): String = this?.takeIf { it >= 0 }?.let { "$it $suffix" } ?: Unknown
private fun rowsText(rows: List<FaroV5KitchenPreviewRow>?, connected: Boolean = false): List<String> =
    rows?.map { listOfNotNull(it.title, it.detail, it.trailing).joinToString(" · ") }
        ?.ifEmpty { listOf(if (connected) "Sin elementos verificados" else "Sin elementos en la muestra") } ?: listOf(NoSource)
private fun spaceText(space: FaroV5KitchenPreviewSpace): String {
    val percent = space.occupiedPercent?.takeIf { it in 0..100 }
    return if (percent == null) "${space.name} · Sin dato" else "${space.name} · $percent% ocupado · ${100-percent}% libre"
}

@Composable
fun FaroV5KitchenProductSurface(
    preview: FaroV5KitchenProductPreview?,
    modifier: Modifier = Modifier,
    readPort: FaroV5KitchenReadPort? = null,
    reviewPort: FaroV5KitchenReviewPort? = null,
    onOpenSmartCompraSupply: ((FaroV5SupplyProfile) -> Boolean)? = null,
) {
    val read = readPort?.state?.collectAsState()?.value
    val review = reviewPort?.state?.collectAsState()?.value
    val menuOpen = review?.open == true
    val connected = if (menuOpen) review?.snapshot != null else read is FaroV5KitchenReadState.Ready
    val shown = if (menuOpen) review?.snapshot else if (readPort == null) preview else (read as? FaroV5KitchenReadState.Ready)?.snapshot
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by if (readPort == null) rememberSaveable { mutableStateOf("") } else remember(read) { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    var detail by remember(shown, read) { mutableStateOf<KitchenDetail?>(null) }
    val open: (String, List<String>) -> Unit = { title, lines -> detail = KitchenDetail(title, lines) }

    Column(modifier.fillMaxSize().testTag("cocina-m3")
        .padding(horizontal = FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
        FaroV5ProductTabs(listOf("Resumen", "Planificación", "Inventario"), tab,
            onSelect = { tab = it; detail = null }, tagPrefix = "cocina-tab")
        Text(
            when {
                menuOpen -> if (connected) "Recetas y jornadas DEV · Datos sintéticos" else "Verificando perfil de recetas DEV…"
                connected -> "Lectura DEV verificada · Datos sintéticos"
                read == FaroV5KitchenReadState.Loading -> "Verificando Cocina DEV…"
                read == FaroV5KitchenReadState.Unavailable -> "Lectura no disponible · No hay datos verificados."
                shown == null -> "Conexión pendiente · No hay datos de Cocina disponibles."
                else -> "Vista de prueba · Datos sintéticos. No representan tu cocina."
            },
            modifier = Modifier.testTag("cocina-source"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (reviewPort != null && !menuOpen) {
            FaroV5ProductDetailLink(if (tab == 2) "Gestionar sobrantes DEV" else "Gestionar recetas y jornadas DEV", {
                readPort?.leave(); readPort?.enter(); reviewPort.openProfile()
            }, Modifier.testTag("cocina-menu-open"), compact = true)
        }
        if (menuOpen && reviewPort != null) {
            FaroV5ProductDetailLink("Volver a lectura de Cocina", {
                reviewPort.closeProfile(); readPort?.enter()
            }, Modifier.testTag("cocina-menu-close"), compact = true)
        }
        if (readPort != null && !menuOpen) {
            FaroV5ProductDetailLink("Consultar Cocina DEV", { readPort.consult() },
                Modifier.testTag("cocina-read"), compact = true)
        }
        key(tab, connected) {
            Column(Modifier.weight(1f).fillMaxWidth()
                .testTag("cocina-panel-$tab").verticalScroll(rememberScrollState())
                .padding(bottom = FaroV5Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                val item = detail
                if (connected && item != null) {
                    FaroV5ProductCard(Modifier.testTag("cocina-detail"), dense = true) {
                        FaroV5ProductSectionTitle(item.title)
                        item.lines.forEach { Text(it) }
                        val canHandoff = item.title == "Abastecimiento" && connected &&
                            onOpenSmartCompraSupply != null &&
                            (!menuOpen || (review != null && !review.busy && review.draft == null && !review.approved && !review.recovery))
                        if (canHandoff) {
                            val profile = if (menuOpen) FaroV5SupplyProfile.MENU else FaroV5SupplyProfile.READ
                            FaroV5ProductDetailLink("Abrir en SmartCompra", {
                                if (onOpenSmartCompraSupply?.invoke(profile) == true) detail = null
                            }, Modifier.testTag("cocina-open-smartcompra-supply"))
                        }
                        FaroV5ProductDetailLink("Cerrar", { detail = null }, Modifier.testTag("cocina-close-detail"))
                    }
                } else if (menuOpen && review != null && reviewPort != null && tab != 2) {
                    KitchenMenuEditor(review, reviewPort)
                    if (tab == 0 && connected) KitchenSupplyCard(shown, open, connected)
                } else when (tab) {
                    0 -> KitchenOverview(shown, open, connected)
                    1 -> KitchenPlanning(shown, open, connected)
                    else -> KitchenInventory(shown, query, { query = it }, filter, { filter = it }, open, connected,
                        if (menuOpen && review != null && reviewPort != null) {
                            { KitchenFoodEditor(review, reviewPort) }
                        } else null)
                }
            }
        }
    }
    if (!connected) detail?.let { item ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(item.title) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                    .testTag("cocina-detail"), verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                    item.lines.forEach { Text(it) }
                    Text("Consulta de presentación. No ejecuta operaciones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                FaroV5ProductDetailLink("Cerrar", { detail = null }, Modifier.testTag("cocina-close-detail"))
            },
        )
    }
}

@Composable
private fun KitchenMenuEditor(s: FaroV5KitchenReviewState, port: FaroV5KitchenReviewPort) {
    var mode by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var selected by remember(s.snapshot, s.draft) { mutableStateOf<FaroV5KitchenRecipeChoice?>(null) }
    var title by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var servings by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var ingredients by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var date by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var preparation by remember(s.snapshot, s.draft) { mutableStateOf<FaroV5KitchenPrepChoice?>(null) }
    var lots by remember(s.snapshot, s.draft) { mutableStateOf<List<String>>(emptyList()) }
    val enabled = !s.busy
    FaroV5ProductCard(Modifier.testTag("cocina-menu-editor"), dense = true) {
        FaroV5ProductSectionTitle("Recetas y jornadas")
        if (s.message.isNotBlank()) Text(s.message, Modifier.testTag("cocina-menu-message"))
        if (s.busy) Text("Verificando…")
        when {
            s.recovery -> FaroV5ProductDetailLink("Consultar recibo", port::checkReceipt,
                Modifier.testTag("cocina-menu-receipt"), enabled = enabled)
            s.draft != null -> {
                Text("Revisá el cambio", style = MaterialTheme.typography.titleMedium)
                Text(s.draft, Modifier.testTag("cocina-menu-draft"))
                if (s.approved) FaroV5ProductDetailLink("Confirmar cambio DEV", port::confirm,
                    Modifier.testTag("cocina-menu-confirm"), enabled = enabled)
                else FaroV5ProductDetailLink("Aprobar cambio", port::approve,
                    Modifier.testTag("cocina-menu-approve"), enabled = enabled)
                FaroV5ProductDetailLink("Cerrar revisión", port::discard,
                    Modifier.testTag("cocina-menu-discard"), enabled = enabled)
            }
            s.snapshot == null -> Text("No hay datos verificados.")
            mode == "prepare" -> {
                preparation?.let { choice ->
                    Text(choice.label, style = MaterialTheme.typography.titleSmall)
                    choice.needs.forEachIndexed { i, need ->
                        val amount = java.math.BigDecimal.valueOf(need.thousandths, 3).stripTrailingZeros().toPlainString()
                        Text("${need.item} · $amount ${need.unit}")
                        val options = need.knownLots.filter { need.pinnedLot == null || it == need.pinnedLot }
                        if (options.isEmpty()) Text("No hay lote propio verificado")
                        options.forEachIndexed { j, lot ->
                            FaroV5ProductDetailLink((if (lots.getOrNull(i) == lot) "Seleccionado: " else "Elegir lote: ") + lot,
                                { lots = lots.toMutableList().also { it[i] = lot } },
                                Modifier.testTag("cocina-prep-lot-$i-$j"), enabled = enabled)
                        }
                    }
                    FaroV5ProductDetailLink("Revisar preparación", { port.submitPreparation(FaroV5KitchenPrepDraft(choice, lots)) },
                        Modifier.testTag("cocina-prep-review"), enabled = enabled && lots.size == choice.needs.size &&
                            choice.needs.indices.all { i -> lots[i] in choice.needs[i].knownLots &&
                                (choice.needs[i].pinnedLot == null || lots[i] == choice.needs[i].pinnedLot) })
                }
            }
            mode == "save" -> {
                OutlinedTextField(title, { title = it.take(160) }, label = { Text("Nombre de la receta") },
                    singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-menu-title"))
                OutlinedTextField(servings, { servings = it.take(4) }, label = { Text("Porciones") },
                    singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-menu-servings"))
                OutlinedTextField(ingredients, { ingredients = it.take(3000) }, label = { Text("Ingredientes y cantidades") },
                    supportingText = { Text("Una línea por ingrediente: arroz; 1,5; kg. Unidades: u, g, kg, ml, l, paquetes.") },
                    enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-menu-ingredients"))
                FaroV5ProductDetailLink("Revisar receta",
                    { port.submit(FaroV5KitchenEdit.Save(selected, title, servings, ingredients)) },
                    Modifier.testTag("cocina-menu-review"), enabled = enabled)
            }
            mode == "plan" -> {
                Text(selected?.title.orEmpty())
                OutlinedTextField(date, { date = it.take(10) }, label = { Text("Fecha: AAAA-MM-DD") },
                    singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-menu-date"))
                OutlinedTextField(servings, { servings = it.take(4) }, label = { Text("Porciones") },
                    singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-menu-servings"))
                FaroV5ProductDetailLink("Revisar jornada", { selected?.let {
                    port.submit(FaroV5KitchenEdit.Plan(it, date, servings))
                } }, Modifier.testTag("cocina-menu-review"), enabled = enabled && selected != null)
            }
            else -> {
                FaroV5ProductDetailLink("Nueva receta", {
                    selected = null; title = ""; servings = ""; ingredients = ""; mode = "save"
                }, Modifier.testTag("cocina-menu-create"), enabled = enabled)
                if (s.recipes.isEmpty()) Text("Sin recetas vigentes.")
                s.recipes.forEachIndexed { index, r ->
                    HorizontalDivider()
                    Text(r.title, style = MaterialTheme.typography.titleSmall)
                    Text("${r.servings} porciones base", style = MaterialTheme.typography.bodySmall)
                    FaroV5ProductDetailLink("Editar receta", {
                        selected = r; title = r.title; servings = r.servings.toString(); ingredients = r.ingredients; mode = "save"
                    }, Modifier.testTag("cocina-menu-edit-$index"), enabled = enabled)
                    FaroV5ProductDetailLink("Planificar jornada", {
                        selected = r; servings = r.servings.toString(); date = ""; mode = "plan"
                    }, Modifier.testTag("cocina-menu-plan-$index"), enabled = enabled)
                    FaroV5ProductDetailLink("Eliminar receta", { port.submit(FaroV5KitchenEdit.Delete(r)) },
                        Modifier.testTag("cocina-menu-delete-$index"), enabled = enabled)
                }
                HorizontalDivider()
                FaroV5ProductSectionTitle("Jornadas vigentes")
                if (s.meals.isEmpty()) Text("Sin jornadas vigentes.")
                s.meals.forEachIndexed { index, m ->
                    Text(m.label)
                    FaroV5ProductDetailLink("Cancelar jornada", { port.submit(FaroV5KitchenEdit.Cancel(m)) },
                        Modifier.testTag("cocina-menu-cancel-$index"), enabled = enabled)
                }
                HorizontalDivider()
                FaroV5ProductSectionTitle("Preparar")
                if (s.preparations.isEmpty()) Text("Sin jornadas disponibles para preparar.")
                s.preparations.forEachIndexed { i, choice ->
                    Text(choice.label)
                    FaroV5ProductDetailLink("Seleccionar lotes", {
                        preparation = choice
                        lots = choice.needs.map { it.pinnedLot?.takeIf { lot -> lot in it.knownLots }.orEmpty() }
                        mode = "prepare"
                    }, Modifier.testTag("cocina-prep-select-$i"), enabled = enabled)
                }
                HorizontalDivider()
                FaroV5ProductSectionTitle("Historial de preparación")
                if (s.preparationHistory.isEmpty()) Text("Sin preparaciones confirmadas.")
                s.preparationHistory.forEachIndexed { i, item -> Text(item, Modifier.testTag("cocina-prep-history-$i")) }
                s.preparedFood.filter { it.revision > 0 }.forEach {
                    Text("${it.title} · Preparación con historial de sobrantes; no se puede deshacer la preparación.",
                        style = MaterialTheme.typography.bodySmall)
                }
                s.preparationUndo.forEachIndexed { i, choice ->
                    Text(choice.label)
                    FaroV5ProductDetailLink("Deshacer preparación", { port.submitUndo(choice) },
                        Modifier.testTag("cocina-prep-undo-$i"), enabled = enabled)
                }
            }
        }
        if (mode.isNotEmpty() && s.draft == null && !s.recovery)
            FaroV5ProductDetailLink("Volver", { mode = "" }, enabled = enabled)
    }
}

private fun foodUnitLabel(unit: String): String = when (unit) {
    "UNIT" -> "unid."
    "PACKAGE" -> "paquetes"
    "GRAM" -> "g"
    "KILOGRAM" -> "kg"
    "MILLILITER" -> "ml"
    "LITER" -> "l"
    else -> unit
}
private fun foodQuantity(value: Long?, unit: String?): String = if (value == null || unit == null) "Sin medición vigente"
    else java.math.BigDecimal.valueOf(value, 3).stripTrailingZeros().toPlainString().replace('.', ',') + " " + foodUnitLabel(unit)

@Composable
private fun KitchenFoodEditor(s: FaroV5KitchenReviewState, port: FaroV5KitchenReviewPort) {
    var selection by remember(s.snapshot, s.draft) { mutableStateOf<FaroV5KitchenFoodChoice?>(null) }
    var measure by remember(s.snapshot, s.draft) { mutableStateOf(false) }
    var amount by remember(s.snapshot, s.draft) { mutableStateOf("") }
    var unit by remember(s.snapshot, s.draft) { mutableStateOf("") }
    val selected = selection
    val enabled = !s.busy
    FaroV5ProductCard(Modifier.testTag("cocina-food-editor"), dense = true) {
        FaroV5ProductSectionTitle("Sobrantes")
        if (s.message.isNotBlank()) Text(s.message, Modifier.testTag("cocina-menu-message"))
        if (s.busy) Text("Verificando…")
        when {
            s.recovery -> FaroV5ProductDetailLink("Consultar recibo", port::checkReceipt,
                Modifier.testTag("cocina-menu-receipt"), enabled = enabled)
            s.draft != null -> {
                Text("Revisá el cambio", style = MaterialTheme.typography.titleMedium)
                Text(s.draft, Modifier.testTag("cocina-menu-draft"))
                if (s.approved) FaroV5ProductDetailLink("Confirmar cambio DEV", port::confirm,
                    Modifier.testTag("cocina-menu-confirm"), enabled = enabled)
                else FaroV5ProductDetailLink("Aprobar cambio", port::approve,
                    Modifier.testTag("cocina-menu-approve"), enabled = enabled)
                FaroV5ProductDetailLink("Cerrar revisión", port::discard,
                    Modifier.testTag("cocina-menu-discard"), enabled = enabled)
            }
            s.snapshot == null -> Text("No hay datos verificados.")
            selected != null -> {
                Text(selected.title, style = MaterialTheme.typography.titleSmall)
                if (measure) {
                    Text("Unidad de la medición")
                    listOf("UNIT", "GRAM", "KILOGRAM", "MILLILITER", "LITER", "PACKAGE").forEach { u ->
                        FaroV5ProductDetailLink((if (unit == u) "Seleccionado: " else "Elegir: ") + foodUnitLabel(u),
                            { unit = u }, Modifier.testTag("cocina-food-unit-$u"), enabled = enabled)
                    }
                } else Text("Disponible: " + foodQuantity(selected.remaining, selected.unit))
                OutlinedTextField(amount, { amount = it.take(24) }, label = { Text("Cantidad medida") },
                    singleLine = true, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("cocina-food-amount"))
                val valid = Regex("[0-9]+([.,][0-9]{1,3})?").matches(amount) &&
                    runCatching { amount.replace(',', '.').toBigDecimal().movePointRight(3).intValueExact() > 0 }.getOrDefault(false)
                FaroV5ProductDetailLink(if (measure) "Revisar medición" else "Revisar uso", {
                    port.submitFood(if (measure) FaroV5KitchenFoodEdit.Measure(selected, unit, amount)
                        else FaroV5KitchenFoodEdit.Use(selected, amount))
                    selection = null
                }, Modifier.testTag("cocina-food-review"), enabled = enabled && valid && (!measure || unit.isNotEmpty()))
                FaroV5ProductDetailLink("Volver", { selection = null; amount = ""; unit = "" }, enabled = enabled)
            }
            else -> {
                if (s.preparedFood.isEmpty()) Text("Sin preparaciones confirmadas.")
                s.preparedFood.forEachIndexed { i, row ->
                    HorizontalDivider()
                    Text(row.title)
                    Text(foodQuantity(row.remaining, row.unit), Modifier.testTag("cocina-food-balance-$i"))
                    if (row.lotRef == null && row.revision < Long.MAX_VALUE)
                        FaroV5ProductDetailLink("Registrar sobrante medido", {
                            measure = true; selection = row; amount = ""; unit = ""
                        }, Modifier.testTag("cocina-food-measure-$i"), enabled = enabled)
                    else if ((row.remaining ?: 0L) > 0L && row.revision < Long.MAX_VALUE)
                        FaroV5ProductDetailLink("Usar preparado", {
                            measure = false; selection = row; amount = ""; unit = row.unit.orEmpty()
                        }, Modifier.testTag("cocina-food-use-$i"), enabled = enabled)
                    row.undo?.let {
                        FaroV5ProductDetailLink(if (it.measured) "Deshacer medición" else "Deshacer uso",
                            { port.submitFood(FaroV5KitchenFoodEdit.Undo(row)) },
                            Modifier.testTag("cocina-food-undo-$i"), enabled = enabled)
                    }
                }
            }
        }
    }
}

@Composable
private fun KitchenOverview(p: FaroV5KitchenProductPreview?, open: (String, List<String>) -> Unit, connected: Boolean) {
    KitchenPair(
        left = { m ->
            KitchenMetric("Listo para comer", p?.readyPortions.display("porciones"),
                p?.readyCount.display(if (connected) "preparaciones con saldo medido" else "preparaciones"), Icons.Outlined.List, m.testTag("cocina-ready-metric"))
        },
        right = { m ->
            KitchenMetric("Próxima jornada", p?.nextDay ?: Unknown,
                p?.nextCount.display(if (connected) "planificadas" else "preparaciones"), Icons.Outlined.DateRange, m.testTag("cocina-next-metric"))
        },
    )
    KitchenCard("¿Qué podemos comer?", Icons.Outlined.List, "Ver opciones ›",
        { open("Opciones de Cocina", rowsText(p?.suggestions)) }, "cocina-suggestions") {
        KitchenRows(p?.suggestions)
    }
    KitchenCard("Atención", Icons.Outlined.Info, "Ver todas ›",
        { open("Atención", rowsText(p?.attention, connected)) }, "cocina-attention") {
        KitchenRows(p?.attention, showStatus = true, empty = if (connected) "Sin faltantes verificados" else "Sin elementos en la muestra")
    }
    KitchenCard("Almacenamiento", Icons.Outlined.List, "Ver espacios ›",
        { open("Espacios", p?.storage?.map(::spaceText)?.ifEmpty { listOf("Sin espacios en la muestra") } ?: listOf(NoSource)) },
        "cocina-storage") {
        KitchenSpaces(p?.storage, compact = true)
    }
    KitchenSupplyCard(p, open, connected)
    KitchenOverviewActions { open("Recetario", rowsText(p?.recipes, connected)) }
}

@Composable
private fun KitchenSupplyCard(p: FaroV5KitchenProductPreview?, open: (String, List<String>) -> Unit, connected: Boolean) {
    KitchenCard("Abastecimiento", Icons.Outlined.ShoppingCart, "SmartCompra ›", {
        val rows = if (connected) p?.supplyRows else null
        val lines = if (rows == null) rowsText(p?.supply?.let { listOf(it) })
        else if (rows.isEmpty()) rowsText(p?.supply?.let { listOf(it) }, true)
        else rows.flatMap { listOfNotNull(it.title, it.detail, it.trailing) } + "La recepción pendiente no es stock disponible."
        open("Abastecimiento", lines + "Sugerencia de abastecimiento. No ejecuta compras.")
    }, "cocina-supply") {
        Text("Próxima compra sugerida", style = MaterialTheme.typography.titleSmall)
        KitchenRows(p?.supply?.let { listOf(it) }, rowIcon = Icons.Outlined.ShoppingCart)
    }
}

@Composable
private fun KitchenPlanning(p: FaroV5KitchenProductPreview?, open: (String, List<String>) -> Unit, connected: Boolean) {
    KitchenCard(p?.weekTitle ?: "Calendario semanal", Icons.Outlined.DateRange, "Ver calendario ›",
        { open("Calendario", p?.let { snapshot -> snapshot.weekDays?.let { it + listOfNotNull(snapshot.weekCaption) + (if (connected) rowsText(snapshot.calendarPlans, true) else emptyList()) } } ?: listOf(NoSource)) },
        "cocina-calendar") {
        val days = p?.weekDays
        if (days == null) KitchenMissing(NoSource)
        else {
            val stacked = LocalDensity.current.fontScale >= 1.5f
            if (stacked) {
                days.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                        group.forEach { day -> Text(day, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    days.forEach { day -> Text(day, style = MaterialTheme.typography.labelMedium) }
                }
            }
            Text(p?.weekCaption ?: Unknown, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    KitchenCard("Próxima jornada", Icons.Outlined.DateRange, "Ver detalles ›",
        { open("Próxima jornada", rowsText(p?.planned, connected)) }, "cocina-planned") {
        KitchenPair(
            left = { m -> Column(m) { Text("Producción prevista"); KitchenValue(p?.plannedPortions.display("porciones")) } },
            right = { m -> Column(m) { Text("Tiempo estimado"); KitchenValue(p?.plannedTime ?: Unknown) } },
        )
        Text(p?.nextCount.display(if (connected) "planificadas" else "preparaciones"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        KitchenRows(p?.planned, rowIcon = Icons.Outlined.DateRange, empty = if (connected) "Sin planes verificados" else "Sin elementos en la muestra")
    }
    KitchenCard("Cobertura estimada", Icons.Outlined.Info, "Más info ›",
        { open("Cobertura", if (connected) listOf(p?.coverage ?: NoSource) + rowsText(p?.ingredientForecast, true)
            else listOf(p?.coverage ?: NoSource, "Según existencias y consumo habitual.")) }, "cocina-coverage") {
        KitchenValue(p?.coverage ?: Unknown)
        Text(if (connected) "Previsión de ingredientes de los planes" else "Según existencias y consumo habitual",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (connected) KitchenRows(p?.ingredientForecast, empty = "Sin necesidades verificadas")
    }
    KitchenCard("Capacidad proyectada", Icons.Outlined.List, "Ver espacios ›",
        { open("Capacidad proyectada", listOf(p?.projected?.let(::spaceText) ?: NoSource)) }, "cocina-projected") {
        KitchenSpace(p?.projected ?: FaroV5KitchenPreviewSpace("Almacenamiento", null))
        Text("Después de cocinar", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    KitchenCard("Recetario", Icons.Outlined.List, "Explorar ›",
        { open("Recetario", rowsText(p?.recipes, connected)) }, "cocina-recipes") {
        Text(if (connected) "Recetas vigentes" else "Mis recetas · Favoritas · Sugerencias IA", style = MaterialTheme.typography.bodyMedium)
        if (connected) KitchenRows(p?.recipes, empty = "Sin recetas verificadas")
        else if (p?.recipes == null) KitchenMissing(NoSource)
    }
    KitchenDisabledActions(listOf("Nueva preparación o jornada"))
}

@Composable
private fun KitchenInventory(
    p: FaroV5KitchenProductPreview?, query: String, onQuery: (String) -> Unit,
    filter: Int, onFilter: (Int) -> Unit, open: (String, List<String>) -> Unit, connected: Boolean,
    foodActions: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(query, { onQuery(it.take(120)) }, modifier = Modifier.fillMaxWidth().testTag("cocina-search"),
        label = { Text("Buscar alimentos o preparaciones") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) }, singleLine = true)
    FaroV5ProductTabs(listOf("Todos", "Preparaciones", "Alimentos"), filter, onFilter, tagPrefix = "cocina-filter")
    fun filtered(items: List<FaroV5KitchenPreviewRow>?): List<FaroV5KitchenPreviewRow>? =
        items?.filter { row -> query.isBlank() ||
            listOfNotNull(row.title, row.detail, row.trailing).any { it.contains(query, ignoreCase = true) } }
    if (filter != 2) {
        val rows = filtered(p?.readyItems)
        KitchenCard("Listo para consumir", Icons.Outlined.List, "Ver todo ›",
            { open("Listo para consumir", rowsText(rows, connected)) }, "cocina-ready-items") {
            KitchenPair(
                left = { m -> Column(m) { KitchenValue(p?.readyPortions.display("porciones"), compact = true) } },
                right = { m -> Column(m) { KitchenValue(p?.readyCount.display(if (connected) "medidas con saldo" else "preparaciones"), compact = true) } },
            )
            KitchenRows(rows, empty = if (query.isNotBlank()) "Sin coincidencias" else if (connected) "Sin elementos verificados" else "Sin elementos en la muestra", rowIcon = Icons.Outlined.CheckCircle)
        }
    }
    foodActions?.invoke()
    if (filter == 0 && query.isBlank()) {
        KitchenCard("Espacios de almacenamiento", Icons.Outlined.List, "Ver espacios ›",
            { open("Espacios", p?.storage?.map(::spaceText)?.ifEmpty { listOf("Sin espacios en la muestra") } ?: listOf(NoSource)) },
            "cocina-inventory-spaces") {
            KitchenSpaces(p?.storage, compact = false)
            FaroV5ProductAction("Configurar", {}, Modifier.fillMaxWidth().testTag("cocina-disabled-configurar"), enabled = false)
        }
    }
    if (filter != 1) {
        val rows = filtered(p?.foods)
        KitchenCard("Todos los alimentos", Icons.Outlined.List, "Ver stock ›",
            { open("Alimentos", rowsText(rows, connected)) }, "cocina-foods") {
            Text(if (connected) "Existencias verificadas por unidad" else "Ingredientes por tipo y ubicación", color = MaterialTheme.colorScheme.onSurfaceVariant)
            KitchenRows(rows, empty = if (query.isNotBlank()) "Sin coincidencias" else if (connected) "Sin elementos verificados" else "Sin elementos en la muestra")
        }
    }
    if (connected && filter != 1) {
        val rows = filtered(p?.recipes)
        KitchenCard("Recetario", Icons.Outlined.List, "Explorar ›",
            { open("Recetario", rowsText(rows, true)) }, "cocina-inventory-recipes") {
            KitchenRows(rows, empty = if (query.isBlank()) "Sin recetas verificadas" else "Sin coincidencias")
        }
    }
    if (filter == 0 && query.isBlank()) {
        KitchenCard("Conservación", Icons.Outlined.Info, "Ver detalle ›",
            { open("Conservación", rowsText(p?.preservation)) }, "cocina-preservation") {
            KitchenRows(p?.preservation, showStatus = true)
        }
        KitchenDisabledActions(listOf("Registrar ingreso"))
    }
}

@Composable
private fun KitchenPair(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (LocalDensity.current.fontScale >= 1.5f || maxWidth < 300.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                left(Modifier.fillMaxWidth()); right(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                left(Modifier.weight(1f)); right(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KitchenValue(value: String, compact: Boolean = false) {
    Text(value, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun KitchenMetric(title: String, value: String, sub: String, icon: ImageVector, modifier: Modifier) {
    FaroV5ProductCard(modifier, featured = true, dense = true) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(FaroV5Spacing.spacious))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        }
        KitchenValue(value)
        Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun KitchenBadge(icon: ImageVector, tone: FaroV5ProductIndicatorTone? = null) {
    FaroV5ProductIconBadge(tone = tone) { tint ->
        Icon(icon, contentDescription = null, tint = tint,
            modifier = Modifier.size(FaroV5Spacing.spacious))
    }
}

@Composable
private fun KitchenCard(
    title: String, icon: ImageVector, link: String, onLink: () -> Unit, tag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    FaroV5ProductCard(Modifier.testTag(tag), dense = true) {
        val heading: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(FaroV5Spacing.spacious))
                FaroV5ProductSectionTitle(title)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (LocalDensity.current.fontScale >= 1.5f || maxWidth < 300.dp) {
                Column {
                    heading(Modifier.fillMaxWidth())
                    FaroV5ProductDetailLink(link, onLink, Modifier.testTag("$tag-link"), compact = true)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    heading(Modifier.weight(1f))
                    FaroV5ProductDetailLink(link, onLink, Modifier.testTag("$tag-link"), compact = true)
                }
            }
        }
        content()
    }
}

@Composable
private fun KitchenMissing(label: String) {
    FaroV5ProductStatusLabel(label, FaroV5ProductIndicatorTone.UNAVAILABLE,
        icon = { tint -> Icon(Icons.Outlined.Info, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp)) })
}

@Composable
private fun KitchenRows(rows: List<FaroV5KitchenPreviewRow>?, showStatus: Boolean = false, empty: String = "Sin elementos en la muestra", rowIcon: ImageVector = Icons.Outlined.List) {
    if (rows == null) { KitchenMissing(NoSource); return }
    if (rows.isEmpty()) { Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    rows.forEachIndexed { i, row ->
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
            KitchenBadge(if (showStatus) Icons.Outlined.Info else rowIcon,
                if (showStatus) row.tone else null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                Text(row.title, style = MaterialTheme.typography.titleMedium)
                if (showStatus && row.tone != null) {
                    FaroV5ProductStatusLabel(row.detail, row.tone)
                } else Text(row.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                row.trailing?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun KitchenSpace(space: FaroV5KitchenPreviewSpace, modifier: Modifier = Modifier, centered: Boolean = false) {
    val percent = space.occupiedPercent?.takeIf { it in 0..100 }
    if (centered) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
            Box(contentAlignment = Alignment.Center) {
                FaroV5ProductRing(percent?.div(100f))
                if (percent != null) Text("$percent%", style = MaterialTheme.typography.labelLarge)
            }
            Text(space.name, style = MaterialTheme.typography.labelLarge)
            if (percent == null) Text("Sin dato", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium)) {
            FaroV5ProductRing(percent?.div(100f))
            Column(Modifier.weight(1f)) {
                Text(space.name, style = MaterialTheme.typography.titleMedium)
                Text(percent?.let { "$it% ocupado · ${100-it}% libre" } ?: "Sin dato",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun KitchenSpaces(spaces: List<FaroV5KitchenPreviewSpace>?, compact: Boolean) {
    if (spaces == null) Text("Tipos de espacio · sin confirmar", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val rows = spaces ?: StorageTypes.map { FaroV5KitchenPreviewSpace(it, null) }
    if (rows.isEmpty()) { Text("Sin espacios en la muestra"); return }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (compact && LocalDensity.current.fontScale < 1.5f && maxWidth >= 275.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
                rows.chunked(3).forEach { part ->
                    Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                        part.forEach { KitchenSpace(it, Modifier.weight(1f), centered = true) }
                    }
                }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
            rows.forEach { KitchenSpace(it, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun KitchenOverviewActions(openRecipes: () -> Unit) {
    val actions = listOf("Recetas", "Planificar", "Registrar")
    val item: @Composable (String, Modifier) -> Unit = { label, modifier ->
        val enabled = label == "Recetas"
        FaroV5ProductAction(label, if (enabled) openRecipes else ({}),
            modifier.testTag(if (enabled) "cocina-open-recipes" else "cocina-disabled-$label"), enabled = enabled)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (LocalDensity.current.fontScale >= 1.5f || maxWidth < 320.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
                actions.forEach { item(it, Modifier.fillMaxWidth()) }
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
            actions.forEach { item(it, Modifier.weight(1f)) }
        }
    }
    Text("Acciones disponibles cuando se conecte Cocina.",
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun KitchenDisabledActions(labels: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.compact)) {
        labels.forEach { label ->
            FaroV5ProductAction(label, {}, Modifier.fillMaxWidth().testTag("cocina-disabled-$label"), enabled = false)
        }
        Text("Acciones disponibles cuando se conecte Cocina.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
