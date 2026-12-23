package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.flow.StateFlow

/** This locates a read profile; it is not a permission or a persisted snapshot. */
enum class FaroV5SupplyProfile { READ, MENU }

sealed interface FaroV5SmartCompraSupplyState {
    data object Inactive : FaroV5SmartCompraSupplyState
    data object Idle : FaroV5SmartCompraSupplyState
    data object Loading : FaroV5SmartCompraSupplyState
    data object Unavailable : FaroV5SmartCompraSupplyState
    data class Ready(val rows: List<FaroV5KitchenPreviewRow>, val summary: String, val cut: String) : FaroV5SmartCompraSupplyState
}

interface FaroV5SmartCompraSupplyPort {
    val state: StateFlow<FaroV5SmartCompraSupplyState>
    fun enter(profile: FaroV5SupplyProfile)
    fun leave()
    fun consult()
}

/** A contextual read-only destination, not an order, list persistence, or stock authority. */
@Composable
fun FaroV5SmartCompraSupplySurface(port: FaroV5SmartCompraSupplyPort) {
    val state = port.state.collectAsState().value
    Column(
        Modifier.fillMaxSize().testTag("smartcompra-cocina-supply")
            .verticalScroll(rememberScrollState()).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        FaroV5ProductCard(dense = true) {
            FaroV5ProductSectionTitle("Abastecimiento desde Cocina")
            Text("Sugerencia DEV · Datos sintéticos · No es una compra.", style = MaterialTheme.typography.bodySmall)
            when (state) {
                FaroV5SmartCompraSupplyState.Inactive -> Text("Volvé a Cocina y abrí de nuevo el abastecimiento.")
                FaroV5SmartCompraSupplyState.Idle -> Text("Consultá para verificar los faltantes actuales.")
                FaroV5SmartCompraSupplyState.Loading -> Text("Verificando abastecimiento…")
                FaroV5SmartCompraSupplyState.Unavailable -> Text("No hay datos verificados de abastecimiento.")
                is FaroV5SmartCompraSupplyState.Ready -> {
                    Text(state.summary, modifier = Modifier.testTag("smartcompra-supply-summary"))
                    Text("Corte UTC: ${state.cut}", style = MaterialTheme.typography.bodySmall)
                    state.rows.forEach { row ->
                        Text(row.title, style = MaterialTheme.typography.titleSmall)
                        Text(row.detail)
                        row.trailing?.let { Text(it) }
                    }
                    Text("La recepción pendiente no es stock disponible.")
                }
            }
            if (state != FaroV5SmartCompraSupplyState.Inactive && state != FaroV5SmartCompraSupplyState.Loading)
                FaroV5ProductDetailLink("Consultar faltantes DEV", { port.consult() }, Modifier.testTag("smartcompra-supply-consult"))
        }
    }
}
