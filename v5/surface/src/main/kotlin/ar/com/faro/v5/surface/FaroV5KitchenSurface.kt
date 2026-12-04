package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

sealed interface FaroV5KitchenUiState {
    data object Loading : FaroV5KitchenUiState
    data class Hidden(val reason: String) : FaroV5KitchenUiState
    data class Ready(
        val recipes: List<String>, val menus: List<String>, val forecast: List<String>,
        val preparationCount: Int, val receiptCount: Int,
    ) : FaroV5KitchenUiState
}

/** Child content of SmartCompra. A view of confirmed data, never an Apply surface. */
@Composable
fun FaroV5KitchenSurface(state: FaroV5KitchenUiState, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { KitchenHeading("Cocina") }
        when (state) {
            FaroV5KitchenUiState.Loading -> item { Text("Abriendo Cocina DEV…") }
            is FaroV5KitchenUiState.Hidden -> item { Text(state.reason) }
            is FaroV5KitchenUiState.Ready -> {
                item { Text("Vista de sólo lectura. No modifica el inventario.") }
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
