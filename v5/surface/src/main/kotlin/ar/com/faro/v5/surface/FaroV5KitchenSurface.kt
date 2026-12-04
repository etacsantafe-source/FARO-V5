package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

sealed interface FaroV5KitchenUiState {
    data object Loading : FaroV5KitchenUiState
    data class Hidden(val reason: String) : FaroV5KitchenUiState
    data class Ready(
        val recipes: List<String>, val menus: List<String>, val forecast: List<String>,
        val preparationCount: Int, val receiptCount: Int,
        val recipeChoices: List<FaroV5KitchenRecipeChoice> = emptyList(),
        val mealChoices: List<FaroV5KitchenMealChoice> = emptyList(),
    ) : FaroV5KitchenUiState
}

data class FaroV5KitchenRecipeChoice(
    val key: String, val revision: Long, val title: String, val servings: Int, val ingredients: String,
)
data class FaroV5KitchenMealChoice(val key: String, val revision: Long, val label: String)

sealed interface FaroV5KitchenEdit {
    data class Save(val base: FaroV5KitchenRecipeChoice?, val title: String, val servings: String, val ingredients: String) :
        FaroV5KitchenEdit
    data class Delete(val base: FaroV5KitchenRecipeChoice) : FaroV5KitchenEdit
    data class Plan(val base: FaroV5KitchenRecipeChoice, val date: String, val servings: String) : FaroV5KitchenEdit
    data class Cancel(val base: FaroV5KitchenMealChoice) : FaroV5KitchenEdit
}

data class FaroV5KitchenOperatorUi(
    val live: Boolean = true, val busy: Boolean = false, val message: String = "",
    val draft: String? = null, val approved: Boolean = false, val recovery: Boolean = false,
)

data class FaroV5KitchenOperatorActions(
    val submit: (FaroV5KitchenEdit) -> Unit, val approve: () -> Unit,
    val confirm: () -> Unit, val checkReceipt: () -> Unit, val discard: () -> Unit,
)

/** Child of SmartCompra. An absent operator leaves the verified read path unchanged. */
@Composable
fun FaroV5KitchenSurface(
    state: FaroV5KitchenUiState, modifier: Modifier = Modifier, operator: FaroV5KitchenOperatorUi? = null,
    actions: FaroV5KitchenOperatorActions? = null,
) {
    // Lazy list items may be recycled at 200% font scale while checking receipt history.
    // Keep the editor state above that lifetime, but never save it across Activity recreation.
    val editor = remember(actions) { KitchenEditorFields() }
    LaunchedEffect(operator?.live, operator?.draft, state is FaroV5KitchenUiState.Hidden) {
        if (operator?.live != true || state is FaroV5KitchenUiState.Hidden) {
            editor.reset()
        } else if (operator?.draft != null) {
            editor.hadReview = true
        } else if (editor.hadReview) {
            editor.reset()
        }
    }
    LazyColumn(modifier.fillMaxSize().testTag("kitchen:list"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { KitchenHeading("Cocina") }
        when (state) {
            FaroV5KitchenUiState.Loading -> item { Text("Abriendo Cocina DEV…") }
            is FaroV5KitchenUiState.Hidden -> item { Text(state.reason) }
            is FaroV5KitchenUiState.Ready -> {
                if (operator?.live == true && actions != null) {
                    item { KitchenOperatorForm(state, operator, actions, editor) }
                } else {
                    item { Text("Vista de sólo lectura. No modifica el inventario.") }
                }
                item { KitchenHeading("Recetas") }
                if (state.recipes.isEmpty()) item { Text("No hay recetas confirmadas.") }
                items(state.recipes) { Text(it) }
                item { KitchenHeading("Menús") }
                if (state.menus.isEmpty()) item { Text("No hay menús vigentes en los próximos siete días.") }
                items(state.menus) { Text(it) }
                item { KitchenHeading("Faltantes estimados") }
                if (state.forecast.isEmpty()) item { Text("No hay ingredientes requeridos en este período.") }
                items(state.forecast) { Text(it) }
                item { KitchenHeading("Preparaciones e historial") }
                item { Text("Preparaciones registradas: " + state.preparationCount) }
                item { Text("Recibos confirmados: " + state.receiptCount) }
            }
        }
    }
}

@Composable
private fun KitchenHeading(title: String) {
    Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}


private class KitchenEditorFields {
    var mode by mutableStateOf("")
    var selected by mutableStateOf<FaroV5KitchenRecipeChoice?>(null)
    var title by mutableStateOf("")
    var servings by mutableStateOf("")
    var ingredients by mutableStateOf("")
    var date by mutableStateOf("")
    var hadReview = false

    fun reset() {
        mode = ""; selected = null; title = ""; servings = ""; ingredients = ""; date = ""; hadReview = false
    }
}

@Composable
private fun KitchenOperatorForm(
    ready: FaroV5KitchenUiState.Ready, state: FaroV5KitchenOperatorUi, actions: FaroV5KitchenOperatorActions,
    editor: KitchenEditorFields,
) = with(editor) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KitchenHeading("Editar Cocina (DEV)")
        if (state.message.isNotBlank()) Text(state.message)
        val draft = state.draft
        if (draft != null) {
            KitchenHeading("Revisá el cambio")
            Text(draft)
            when {
                state.recovery -> Button(actions.checkReceipt, enabled = !state.busy) { Text("Consultar recibo") }
                state.approved -> Button(actions.confirm, enabled = !state.busy) { Text("Confirmar cambio DEV") }
                else -> Button(actions.approve, enabled = !state.busy) { Text("Aprobar cambio") }
            }
            if (!state.recovery) TextButton(actions.discard, enabled = !state.busy) { Text("Cerrar revisión") }
        } else when (mode) {
            "" -> {
                Button(enabled = !state.busy, onClick = {
                    selected = null; title = ""; servings = ""; ingredients = ""; mode = "save"
                }) { Text("Nueva receta") }
                TextButton(enabled = !state.busy, onClick = { mode = "recipes" }) { Text("Elegir receta") }
                TextButton(enabled = !state.busy, onClick = { mode = "menus" }) { Text("Elegir menú") }
            }
            "recipes" -> {
                if (ready.recipeChoices.isEmpty()) Text("No hay recetas para editar.")
                for (choice in ready.recipeChoices) {
                    Text(choice.title)
                    TextButton(enabled = !state.busy, onClick = {
                        selected = choice; title = choice.title; servings = choice.servings.toString()
                        ingredients = choice.ingredients; mode = "save"
                    }) { Text("Editar " + choice.title) }
                    TextButton(enabled = !state.busy, onClick = {
                        selected = choice; date = ""; servings = choice.servings.toString(); mode = "plan"
                    }) { Text("Planificar " + choice.title) }
                    TextButton(enabled = !state.busy, onClick = {
                        actions.submit(FaroV5KitchenEdit.Delete(choice))
                    }) { Text("Eliminar " + choice.title) }
                }
            }
            "menus" -> {
                if (ready.mealChoices.isEmpty()) Text("No hay menús vigentes para cancelar.")
                for (choice in ready.mealChoices) {
                    TextButton(enabled = !state.busy, onClick = {
                        actions.submit(FaroV5KitchenEdit.Cancel(choice))
                    }) { Text("Cancelar " + choice.label) }
                }
            }
            "save" -> {
                OutlinedTextField(title, { if (it.length <= 160) title = it }, label = { Text("Nombre de la receta") },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(servings, { if (it.length <= 5) servings = it }, label = { Text("Porciones") },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ingredients, { if (it.length <= 6000) ingredients = it },
                    label = { Text("Ingredientes y cantidades") },
                    supportingText = { Text("Una línea por ingrediente: arroz; 1,5; kg. Unidades: u, g, kg, ml, l, paquetes. Lote opcional al final.") },
                    minLines = 2, maxLines = 6, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                Button(enabled = !state.busy, onClick = {
                    actions.submit(FaroV5KitchenEdit.Save(selected, title, servings, ingredients))
                }) { Text("Revisar receta") }
            }
            "plan" -> {
                OutlinedTextField(date, { if (it.length <= 10) date = it }, label = { Text("Fecha: AAAA-MM-DD") },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(servings, { if (it.length <= 5) servings = it }, label = { Text("Porciones") },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                Button(enabled = !state.busy && selected != null, onClick = {
                    selected?.let { actions.submit(FaroV5KitchenEdit.Plan(it, date, servings)) }
                }) { Text("Revisar menú") }
            }
        }
        if (draft == null && mode.isNotBlank()) {
            TextButton(onClick = { mode = ""; selected = null }, enabled = !state.busy) { Text("Volver a Cocina") }
        }
    }
}
