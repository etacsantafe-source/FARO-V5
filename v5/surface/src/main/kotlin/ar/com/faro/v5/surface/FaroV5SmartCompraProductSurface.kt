package ar.com.faro.v5.surface

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import java.text.NumberFormat
import java.util.Locale

// Presentation-only sample. Never a source of owner state, persisted purchases or inventory.
enum class FaroV5SmartCompraSampleState { AVAILABLE, LOW, MISSING }
data class FaroV5SmartCompraSampleRow(
    val label: String, val amount: String, val state: FaroV5SmartCompraSampleState = FaroV5SmartCompraSampleState.AVAILABLE,
)
data class FaroV5SmartCompraSampleQuote(val store: String, val amountArs: Long, val comparableBasket: String)
data class FaroV5SmartCompraProductPreview(
    val itemCount: Int? = null, val quotedCount: Int? = null, val partialArs: Long? = null,
    val comparableCount: Int? = null, val quotes: List<FaroV5SmartCompraSampleQuote> = emptyList(),
    val receiptsPending: Int? = null, val shortageCount: Int? = null, val recent: String? = null,
    val total: Int? = null, val available: Int? = null, val missing: Int? = null,
    val list: List<FaroV5SmartCompraSampleRow> = emptyList(),
    val inventory: List<FaroV5SmartCompraSampleRow> = emptyList(),
)

/** Read-only product projection. Evidence provenance is distinct from presentation samples. */
data class FaroV5SmartCompraStockRow(
    val item: String, val unit: String, val physical: Long, val reserved: Long, val available: Long, val pending: Long,
)
data class FaroV5SmartCompraNeedRow(
    val item: String, val unit: String, val required: Long, val available: Long, val missingNow: Long,
    val pending: Long, val missingAfterReceipt: Long, val requiresLotValidation: Boolean,
)
data class FaroV5SmartCompraMovement(
    val ref: String, val origin: String?, val item: String, val unit: String, val type: String,
    val quantity: Long, val atUtc: String, val revision: Long,
)
data class FaroV5SmartCompraPurchaseRow(
    val ref: String, val item: String, val unit: String, val bought: Long, val received: Long,
    val pending: Long, val atUtc: String, val events: List<FaroV5SmartCompraMovement>,
)
data class FaroV5SmartCompraReadSnapshot(
    val cutUtc: String, val stock: List<FaroV5SmartCompraStockRow>, val needs: List<FaroV5SmartCompraNeedRow>,
    val purchases: List<FaroV5SmartCompraPurchaseRow>, val movements: List<FaroV5SmartCompraMovement>,
)
sealed interface FaroV5SmartCompraReadState {
    data object Inactive : FaroV5SmartCompraReadState
    data object Idle : FaroV5SmartCompraReadState
    data object Loading : FaroV5SmartCompraReadState
    data object Unavailable : FaroV5SmartCompraReadState
    data class Ready(val snapshot: FaroV5SmartCompraReadSnapshot) : FaroV5SmartCompraReadState
}
data class FaroV5HistoricalBasketRow(
    val merchant: String, val totalMinor: Long, val covered: Int, val locality: String,
    val currency: String, val payment: String, val sources: List<String>,
)
data class FaroV5CommerceState(
    val selected: List<String> = listOf("arroz", "porotos"),
    val needConfirmed: Boolean = false, val evidenceConfirmed: Boolean = false,
    val loading: Boolean = false, val unavailable: Boolean = false,
    val products: List<String> = emptyList(), val rows: List<FaroV5HistoricalBasketRow> = emptyList(),
    val watermark: String? = null, val asOfUtc: String? = null,
)
interface FaroV5SmartCompraReadPort {
    val state: StateFlow<FaroV5SmartCompraReadState>
    fun enter()
    fun leave()
    fun consult()
    val commerceState: StateFlow<FaroV5CommerceState>? get() = null
    fun selectCommerce(items: List<String>) {}
    fun confirmCommerceNeed() {}
    fun confirmCommerceEvidence() {}
    fun clearCommerce() {}
}

data class FaroV5SmartCompraWritePurchase(
    val ref: String, val item: String, val unit: String, val bought: Long, val received: Long, val pending: Long,
)
data class FaroV5SmartCompraWriteReceipt(val id: String, val kind: String, val purchaseRef: String,
    val canUndo: Boolean = false, val reversed: Boolean = false, val originalReceiptId: String? = null)
data class FaroV5SmartCompraWriteState(
    val open: Boolean = false, val busy: Boolean = false, val blocked: Boolean = false,
    val purchases: List<FaroV5SmartCompraWritePurchase> = emptyList(),
    val receipts: List<FaroV5SmartCompraWriteReceipt> = emptyList(),
    val review: String? = null, val message: String = "",
)
interface FaroV5SmartCompraWritePort {
    val state: StateFlow<FaroV5SmartCompraWriteState>
    fun enter()
    fun leave()
    fun openProfile()
    fun closeProfile()
    fun purchase(item: String, amount: String, unit: String)
    fun receive(ref: String, amount: String)
    fun undo(receiptId: String)
    fun confirm()
}

private fun pesos(value: Long): String = "$ " + NumberFormat.getIntegerInstance(Locale("es", "AR")).format(value)
private fun countText(value: Int?): String = value?.takeIf { it >= 0 }?.let { "$it productos" } ?: "No disponible"

@Composable
fun FaroV5SmartCompraProductSurface(preview: FaroV5SmartCompraProductPreview? = null,
    readPort: FaroV5SmartCompraReadPort? = null, writePort: FaroV5SmartCompraWritePort? = null) {
    val mutation = if (preview == null) writePort else null
    val writeState = mutation?.state?.collectAsState()?.value
    LaunchedEffect(mutation, writeState?.open) {
        if (mutation != null) {
            if (writeState?.open == true) readPort?.leave()
            else readPort?.enter()
        }
    }
    if (writeState?.open == true && mutation != null) {
        SmartCompraWriteSurface(writeState, mutation)
        return
    }
    val openWrite: (() -> Unit)? = mutation?.let { { it.openProfile() } }
    // Explicit test samples cannot trigger an authenticated read or replace a denied read.
    val port = if (preview == null) readPort else null
    val readState = if (port != null) port.state.collectAsState().value else null
    if (readState is FaroV5SmartCompraReadState.Ready && port != null) {
        SmartCompraConnected(readState.snapshot, port, openWrite)
        return
    }
    var tab by remember(preview) { mutableIntStateOf(0) }
    var detail by remember(preview) { mutableStateOf<Pair<String, String>?>(null) }
    var query by remember(preview) { mutableStateOf("") }
    var filter by remember(preview) { mutableIntStateOf(0) }
    val checked = remember(preview) { mutableStateListOf<Int>() }
    val scroll = rememberScrollState()
    LaunchedEffect(tab) { scroll.scrollTo(0) }
    val count = preview?.itemCount?.takeIf { it >= 0 }
    val quoted = preview?.quotedCount?.takeIf { count != null && it in 1..count }
    val estimate = preview?.partialArs?.takeIf { it >= 0 && quoted != null }
    val comparison = preview?.quotes.orEmpty()
    val comparable = preview?.comparableCount?.takeIf { count != null && it in 1..count }
    val comparisonReady = comparable != null && comparison.size >= 2 &&
        comparison.all { it.amountArs >= 0 && it.store.isNotBlank() && it.comparableBasket.isNotBlank() } &&
        comparison.map { it.store }.distinct().size == comparison.size &&
        comparison.map { it.comparableBasket }.distinct().size == 1
    val total = preview?.total?.takeIf { it > 0 }
    val available = preview?.available
    val missing = preview?.missing
    val complete = total != null && available != null && missing != null &&
        available in 0..total && missing == total - available
    val openDetail: (String, String?) -> Unit = { title, content ->
        detail = title to (content ?: "Sin fuente conectada. Conexión funcional pendiente.")
    }

    Column(
        Modifier.fillMaxSize().testTag("smartcompra-m3").verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        FaroV5ProductTabs(listOf("Resumen", "Compras", "Inventario"), tab, { tab = it },
            tagPrefix = "smartcompra-tab")
        Text(if (preview == null) "Conexión pendiente · No hay datos de SmartCompra disponibles."
            else "Vista de prueba · Datos sintéticos. No representan tus compras.",
            modifier = Modifier.testTag("smartcompra-source"), style = MaterialTheme.typography.bodySmall)
        if (port != null) {
            when (readState) {
                FaroV5SmartCompraReadState.Loading -> Text("Consultando fuente DEV…", Modifier.testTag("smartcompra-m4a-loading"))
                FaroV5SmartCompraReadState.Unavailable -> Text("Fuente DEV no disponible o no autenticada",
                    Modifier.testTag("smartcompra-m4a-unavailable"))
                else -> Unit
            }
            if (readState != FaroV5SmartCompraReadState.Loading)
                FaroV5ProductDetailLink("Consultar SmartCompra DEV ›", port::consult,
                    Modifier.testTag("smartcompra-m4a-consult"))
        }
        if (openWrite != null) FaroV5ProductDetailLink("Operaciones DEV ›", openWrite,
            Modifier.testTag("smartcompra-write-open"))
        Column(Modifier.fillMaxWidth().testTag("smartcompra-panel-$tab"),
            verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
            when (tab) {
                0 -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-next"), featured = true) {
                        SmartCompraHero("Tu próxima compra", countText(count), basket = true)
                        Text(estimate?.let(::pesos) ?: "No disponible", style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.testTag("smartcompra-estimate"))
                        Text(if (estimate == null) "Estimación sin datos verificados"
                            else if (quoted == count) "$quoted de $count precios disponibles"
                            else "Estimación parcial · $quoted de $count precios",
                            style = MaterialTheme.typography.bodySmall)
                        if (count != null && count > 0 && quoted != null) {
                            SmartCompraBar(quoted.toFloat() / count, Modifier.testTag("smartcompra-coverage"))
                            Text("$quoted/$count precios", style = MaterialTheme.typography.bodySmall)
                        } else Text("Cobertura de precios no disponible", style = MaterialTheme.typography.bodySmall)
                        FaroV5ProductDetailLink("Abrir lista ›", { tab = 1 }, Modifier.testTag("smartcompra-list-open"))
                    }
                    FaroV5ProductSectionTitle("Hoy necesita atención")
                    SmartCompraRow("Faltantes", preview?.shortageCount?.takeIf { it >= 0 }?.let { "$it productos faltantes" }
                        ?: "Sin fuente conectada", "smartcompra-alert-missing",
                        if (preview?.shortageCount?.let { it > 0 } == true) FaroV5ProductIndicatorTone.PREVENTIVE else
                            if (preview == null) FaroV5ProductIndicatorTone.UNAVAILABLE else null) {
                        filter = 2; query = ""; tab = 2
                    }
                    SmartCompraRow("Recepciones", preview?.receiptsPending?.takeIf { it >= 0 }?.let { "$it recepción pendiente" }
                        ?: "Sin fuente conectada", "smartcompra-receipts", if (preview == null)
                            FaroV5ProductIndicatorTone.UNAVAILABLE else null) {
                        openDetail("Recepciones pendientes", preview?.receiptsPending?.let {
                            "$it recepción pendiente · Ejemplo. La recepción no está conectada."
                        })
                    }
                    FaroV5ProductSectionTitle("Actividad reciente")
                    SmartCompraRow("Compras registradas", preview?.recent ?: "Sin fuente conectada", "smartcompra-activity") {
                        openDetail("Historial de compras", preview?.recent)
                    }
                    FaroV5ProductDetailLink("Ver historial ›", { openDetail("Historial de compras", preview?.recent) },
                        Modifier.testTag("smartcompra-history"))
                }
                1 -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-shopping"), featured = true) {
                        SmartCompraHero("Lista inteligente", countText(count), basket = false)
                        Text("Planificá tu compra con los productos que necesitás reponer.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (preview == null || preview.list.isEmpty()) Text("Sin lista verificada")
                    else preview.list.forEachIndexed { index, row ->
                        Row(Modifier.fillMaxWidth().heightIn(min = FaroV5Minimums.interactiveTarget),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = index in checked, onCheckedChange = { if (it) {
                                if (index !in checked) checked.add(index)
                            } else checked.remove(index) }, modifier = Modifier.testTag("smartcompra-check-$index"))
                            Text("${row.label} ${row.amount}", Modifier.weight(1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (preview != null && count != null && preview.list.size < count && preview.list.isNotEmpty())
                        Text("${preview.list.size} de $count renglones de ejemplo", style = MaterialTheme.typography.bodySmall)
                    FaroV5ProductSectionTitle("Comparar precios")
                    if (!comparisonReady) Text("Precios comparables no disponibles", Modifier.testTag("smartcompra-comparison-unknown"))
                    else {
                        Text("$comparable productos comparables · misma canasta", style = MaterialTheme.typography.bodySmall)
                        val max = comparison.maxOf { it.amountArs }
                        comparison.forEachIndexed { index, quote ->
                            Text("${quote.store} · ${pesos(quote.amountArs)}", style = MaterialTheme.typography.titleSmall)
                            SmartCompraBar(if (max > 0) (quote.amountArs.toDouble() / max).toFloat() else 0f,
                                Modifier.testTag("smartcompra-quote-$index"))
                        }
                    }
                    FaroV5ProductDetailLink("Revisar compra ›", { openDetail("Revisión de compra",
                        "Vista informativa. Review y Apply no conectados; ninguna operación realizada.") },
                        Modifier.testTag("smartcompra-review"))
                }
                else -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-stock"), featured = true) {
                        FaroV5ProductSectionTitle("Tu inventario")
                        Text(if (complete) "$total productos totales" else "Cobertura de inventario no disponible",
                            modifier = Modifier.testTag("smartcompra-stock-coverage"))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium)) {
                            FaroV5ProductRing(if (complete) available!!.toFloat() / total!! else null,
                                Modifier.size(if (LocalDensity.current.fontScale >= 1.5f) 70.dp else 98.dp)
                                    .testTag("smartcompra-ring"))
                            Column(Modifier.weight(1f)) {
                                Text(if (complete) "$available disponibles" else "Disponibles: sin dato")
                                Text(if (complete) "$missing faltantes" else "Faltantes: sin dato")
                            }
                        }
                    }
                    FaroV5ProductSectionTitle("Productos")
                    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("smartcompra-search"),
                        label = { Text("Buscar producto") }, singleLine = true)
                    FaroV5ProductTabs(listOf("Todos", "Stock bajo", "Faltantes"), filter, { filter = it },
                        tagPrefix = "smartcompra-filter")
                    val rows = preview?.inventory.orEmpty().filter {
                        it.label.contains(query.trim(), ignoreCase = true) && when (filter) {
                            1 -> it.state == FaroV5SmartCompraSampleState.LOW
                            2 -> it.state == FaroV5SmartCompraSampleState.MISSING
                            else -> true
                        }
                    }
                    if (preview == null || preview.inventory.isEmpty()) Text("Sin inventario verificado")
                    else if (rows.isEmpty()) Text("Sin coincidencias en la muestra")
                    else rows.forEach { row ->
                        val tone = if (row.state != FaroV5SmartCompraSampleState.AVAILABLE)
                            FaroV5ProductIndicatorTone.PREVENTIVE else null
                        SmartCompraRow(row.label, row.amount, "smartcompra-product-${row.label}", tone) {
                            openDetail(row.label, "${row.amount} · Ejemplo de presentación; lotes no conectados.")
                        }
                    }
                    FaroV5ProductDetailLink("Ver lotes y movimientos ›", {
                        openDetail("Lotes y movimientos", null)
                    }, Modifier.testTag("smartcompra-lots"))
                }
            }
        }
    }
    detail?.let { (title, message) ->
        AlertDialog(onDismissRequest = { detail = null },
            title = { Text(title) }, text = { Text(message, Modifier.testTag("smartcompra-detail")) },
            confirmButton = { FaroV5ProductDetailLink("Cerrar", { detail = null }, Modifier.testTag("smartcompra-detail-close")) })
    }
}

private fun stockQuantity(n: Long, unit: String): String {
    val v = java.math.BigDecimal.valueOf(n, 3).stripTrailingZeros().toPlainString().replace('.', ',')
    return "$v ${when (unit) {
        "UNIT" -> "unid."; "PACKAGE" -> "paquetes"; "GRAM" -> "g"; "KILOGRAM" -> "kg"
        "MILLILITER" -> "ml"; "LITER" -> "L"; else -> unit
    }}"
}
private fun stockTitle(item: String) = item.replaceFirstChar { it.uppercase() }
private fun stockDetail(row: FaroV5SmartCompraStockRow) =
    "Disponible: ${stockQuantity(row.available, row.unit)} · Físico: ${stockQuantity(row.physical, row.unit)} · " +
        "Reservado: ${stockQuantity(row.reserved, row.unit)} · Pendiente de recepción: ${stockQuantity(row.pending, row.unit)}"
private fun needDetail(row: FaroV5SmartCompraNeedRow) =
    "Necesario: ${stockQuantity(row.required, row.unit)} · Disponible: ${stockQuantity(row.available, row.unit)} · " +
        "Faltan: ${stockQuantity(row.missingNow, row.unit)} · Pendiente: ${stockQuantity(row.pending, row.unit)} · " +
        "Si se recibe, faltan: ${stockQuantity(row.missingAfterReceipt, row.unit)}" +
        if (row.requiresLotValidation) " · Validación por lote pendiente" else ""

private fun purchaseAmounts(row: FaroV5SmartCompraPurchaseRow) =
    "Comprado: ${stockQuantity(row.bought, row.unit)} · Recibido neto: ${stockQuantity(row.received, row.unit)} · Pendiente: ${stockQuantity(row.pending, row.unit)}"
private fun movementText(row: FaroV5SmartCompraMovement): String {
    val label = when (row.type) {
        "RECEIPT" -> "Recepción"; "RECEIPT_UNDO" -> "Reversa de recepción"
        "RESERVE" -> "Reserva"; "RELEASE" -> "Liberación de reserva"
        "CONSUME" -> "Consumo"; "CONSUME_UNDO" -> "Reversa de consumo"
        else -> "Evento no reconocido"
    }
    return "$label: ${stockQuantity(row.quantity, row.unit)} · ${row.atUtc} · Evento ${row.ref}" +
        (row.origin?.let { " · Origen $it" } ?: "")
}
private fun purchaseDetail(row: FaroV5SmartCompraPurchaseRow) =
    "Compra ${row.ref} · ${row.atUtc}\n${purchaseAmounts(row)}\n" +
        (if (row.events.isEmpty()) "Sin recepciones verificadas" else row.events.joinToString("\n", transform = ::movementText)) +
        "\nDatos sintéticos de inventario, no recibo de Apply"

/** Same B layout and primitives, no sample field is used for an authenticated read. */
@Composable
private fun SmartCompraHistoricalComparison(port: FaroV5SmartCompraReadPort) {
    val state = port.commerceState?.collectAsState()?.value
    if (state == null) {
        Text("Precios comparables no disponibles", Modifier.testTag("smartcompra-comparison-unknown"))
        return
    }
    if (state.rows.isEmpty()) Text("Precios comparables no disponibles", Modifier.testTag("smartcompra-comparison-unknown"))
    Text("Canasta histórica sintética DEV independiente · No son ofertas actuales ni la lista de Cocina.",
        style = MaterialTheme.typography.bodySmall)
    listOf("arroz", "porotos").forEach { item ->
        val chosen = item in state.selected
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = chosen, onCheckedChange = { on ->
                val next = if (on) (state.selected + item).distinct() else state.selected - item
                port.selectCommerce(next)
            }, modifier = Modifier.testTag("smartcompra-commerce-select-$item"))
            Text(if (item == "arroz") "Arroz" else "Porotos")
        }
    }
    FaroV5ProductDetailLink(if (state.needConfirmed) "Necesidades autorizadas" else "Autorizar necesidades DEV",
        port::confirmCommerceNeed, Modifier.testTag("smartcompra-commerce-need"))
    FaroV5ProductDetailLink(if (state.evidenceConfirmed) "Precios autorizados" else "Autorizar precios históricos DEV",
        port::confirmCommerceEvidence, Modifier.testTag("smartcompra-commerce-evidence"))
    if (state.loading) Text("Verificando fuentes…")
    if (state.unavailable) Text("Fuente comercial no disponible o no autenticada",
        Modifier.testTag("smartcompra-commerce-denied"))
    if (state.watermark != null) {
        Text("Corte UTC: ${state.asOfUtc} · Fuente verificada ${state.watermark.take(12)}",
            Modifier.testTag("smartcompra-commerce-source"), style = MaterialTheme.typography.bodySmall)
        state.products.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        val comparable = state.rows.filter { it.covered == state.selected.size }
        for ((_, peers) in comparable.groupBy { Triple(it.currency, it.locality, it.payment) }) {
            val max = peers.maxOf { it.totalMinor }
            for (row in peers.sortedBy { it.totalMinor }) {
                Text("${row.merchant} · ${row.currency} ${java.math.BigDecimal.valueOf(row.totalMinor, 2).toPlainString()}",
                    Modifier.testTag("smartcompra-commerce-total-${row.merchant}"))
                Text("${row.covered}/${state.selected.size} renglones · ${row.locality} · ${row.payment}",
                    style = MaterialTheme.typography.bodySmall)
                if (peers.size > 1 && max > 0L) SmartCompraBar(row.totalMinor.toFloat() / max)
                row.sources.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        state.rows.filter { it.covered < state.selected.size }.forEach { row ->
            Text("${row.merchant}: cobertura parcial ${row.covered}/${state.selected.size}; sin total de canasta",
                Modifier.testTag("smartcompra-commerce-partial"))
        }
        if (comparable.isEmpty()) Text("Sin canasta completa comparable")
        FaroV5ProductDetailLink("Cerrar consulta", port::clearCommerce, Modifier.testTag("smartcompra-commerce-close"))
    }
}

@Composable
private fun SmartCompraConnected(snapshot: FaroV5SmartCompraReadSnapshot, port: FaroV5SmartCompraReadPort,
    openWrite: (() -> Unit)? = null) {
    var tab by remember(snapshot) { mutableIntStateOf(0) }
    var filter by remember(snapshot) { mutableIntStateOf(0) }
    var query by remember(snapshot) { mutableStateOf("") }
    var detail by remember(snapshot) { mutableStateOf<Pair<String, String>?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(tab) {
        scroll.scrollTo(0)
        if (tab != 1) port.clearCommerce()
    }
    LaunchedEffect(detail) { if (detail != null) scroll.scrollTo(0) }
    val stock = snapshot.stock
    val needs = snapshot.needs
    val needCount = if (needs.size == 1) "1 renglón con faltante" else "${needs.size} renglones con faltante"
    val available = stock.count { it.available > 0L }
    val pending = snapshot.purchases.filter { it.pending > 0L }
    val needKeys = needs.map { it.item to it.unit }.toSet()
    Column(Modifier.fillMaxSize().testTag("smartcompra-m3").verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
        FaroV5ProductTabs(listOf("Resumen", "Compras", "Inventario"), tab, { tab = it; detail = null },
            tagPrefix = "smartcompra-tab")
        Text("Lectura DEV verificada · Datos sintéticos", Modifier.testTag("smartcompra-m4a-connected"),
            style = MaterialTheme.typography.bodySmall)
        Text("Corte UTC: ${snapshot.cutUtc}", Modifier.testTag("smartcompra-m4a-cut"),
            style = MaterialTheme.typography.bodySmall)
        FaroV5ProductDetailLink("Actualizar consulta ›", port::consult, Modifier.testTag("smartcompra-m4a-refresh"))
        if (openWrite != null) FaroV5ProductDetailLink("Operaciones DEV ›", openWrite,
            Modifier.testTag("smartcompra-write-open"))
        // Inline detail keeps native window focus and disappears atomically with the snapshot.
        detail?.let { (title, body) ->
            FaroV5ProductCard(Modifier.testTag("smartcompra-m4a-detail")) {
                FaroV5ProductSectionTitle(title)
                Text(body, Modifier.testTag("smartcompra-m4a-detail-body"))
                FaroV5ProductDetailLink("Cerrar", { detail = null }, Modifier.testTag("smartcompra-m4a-close"))
            }
        }
        Column(Modifier.fillMaxWidth().testTag("smartcompra-panel-$tab"),
            verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
            when (tab) {
                0 -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-next"), featured = true) {
                        SmartCompraHero("Tu próxima compra", needCount, basket = true)
                        Text("Previsión de 7 días · No es una orden de compra")
                        Text("Estimación sin datos verificados", Modifier.testTag("smartcompra-estimate"))
                        FaroV5ProductDetailLink("Abrir lista ›", { tab = 1; detail = null }, Modifier.testTag("smartcompra-list-open"))
                    }
                    FaroV5ProductSectionTitle("Hoy necesita atención")
                    SmartCompraRow("Faltantes del plan", if (needs.size == 1) "1 renglón" else "${needs.size} renglones", "smartcompra-alert-missing",
                        if (needs.isNotEmpty()) FaroV5ProductIndicatorTone.PREVENTIVE else null) {
                        tab = 1; detail = null
                    }
                    SmartCompraRow("Pendientes de recepción", "${pending.size} compras con cantidad pendiente",
                        "smartcompra-receipts", if (pending.isNotEmpty()) FaroV5ProductIndicatorTone.PREVENTIVE else null) {
                        detail = "Cantidades pendientes por compra" to if (pending.isEmpty()) "Sin cantidades pendientes verificadas"
                            else pending.joinToString("\n") { "${stockTitle(it.item)} · ${it.ref}: ${stockQuantity(it.pending, it.unit)}" }
                    }
                    FaroV5ProductSectionTitle("Actividad reciente")
                    SmartCompraRow("Compras registradas", "${snapshot.purchases.size} compras verificadas", "smartcompra-activity", null) {
                        detail = "Historial de compras" to if (snapshot.purchases.isEmpty()) "Sin compras verificadas"
                            else snapshot.purchases.joinToString("\n\n", transform = ::purchaseDetail)
                    }
                    snapshot.purchases.take(3).forEach { row ->
                        SmartCompraRow(stockTitle(row.item), purchaseAmounts(row), "smartcompra-purchase-${row.ref}",
                            if (row.pending > 0) FaroV5ProductIndicatorTone.PREVENTIVE else null) {
                            detail = stockTitle(row.item) to purchaseDetail(row)
                        }
                    }
                }
                1 -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-shopping"), featured = true) {
                        SmartCompraHero("Lista inteligente", needCount, basket = false)
                        Text("Sugerencias de abastecimiento del plan; no crean compras.")
                    }
                    if (needs.isEmpty()) Text("Sin faltantes confirmados en la ventana consultada")
                    needs.forEach { row ->
                        SmartCompraRow(stockTitle(row.item), needDetail(row), "smartcompra-need-${row.item}-${row.unit}",
                            FaroV5ProductIndicatorTone.PREVENTIVE) {
                            detail = stockTitle(row.item) to needDetail(row)
                        }
                    }
                    FaroV5ProductSectionTitle("Comparar precios")
                    SmartCompraHistoricalComparison(port)
                    Text("Review y Apply no conectados", Modifier.testTag("smartcompra-m4a-no-apply"))
                }
                else -> {
                    FaroV5ProductCard(Modifier.testTag("smartcompra-stock"), featured = true) {
                        FaroV5ProductSectionTitle("Tu inventario")
                        Text("${stock.size} renglones de producto y unidad", Modifier.testTag("smartcompra-stock-coverage"))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium)) {
                            FaroV5ProductRing(if (stock.isNotEmpty()) available.toFloat() / stock.size else null,
                                Modifier.size(if (LocalDensity.current.fontScale >= 1.5f) 70.dp else 98.dp))
                            Column(Modifier.weight(1f)) {
                                Text("$available con disponible")
                                Text("${stock.size - available} sin disponible")
                            }
                        }
                    }
                    FaroV5ProductSectionTitle("Productos")
                    OutlinedTextField(query, { query = it; detail = null }, Modifier.fillMaxWidth().testTag("smartcompra-search"),
                        label = { Text("Buscar producto") }, singleLine = true)
                    FaroV5ProductTabs(listOf("Todos", "Falta para plan", "Sin disponible"), filter,
                        { filter = it; detail = null }, tagPrefix = "smartcompra-filter")
                    val rows = stock.filter {
                        it.item.contains(query.trim(), ignoreCase = true) && when (filter) {
                            1 -> (it.item to it.unit) in needKeys
                            2 -> it.available == 0L
                            else -> true
                        }
                    }
                    if (stock.isEmpty()) Text("Inventario vacío confirmado")
                    else if (rows.isEmpty()) Text("Sin coincidencias en el inventario consultado")
                    rows.forEach { row ->
                        SmartCompraRow(stockTitle(row.item), stockDetail(row), "smartcompra-stock-${row.item}-${row.unit}",
                            if ((row.item to row.unit) in needKeys) FaroV5ProductIndicatorTone.PREVENTIVE else null) {
                            val movements = snapshot.movements.filter { it.item == row.item && it.unit == row.unit }
                            detail = stockTitle(row.item) to (stockDetail(row) + "\nHistorial de movimientos\n" +
                                if (movements.isEmpty()) "Sin movimientos verificados" else movements.joinToString("\n", transform = ::movementText))
                        }
                    }
                    Text("Movimientos verificados por producto y unidad", Modifier.testTag("smartcompra-m4b-history"))
                }
            }
        }
    }
}

/** The DEV writer is a separate, explicitly labelled view, never merged with the immutable READ projection. */
@Composable
private fun SmartCompraWriteSurface(state: FaroV5SmartCompraWriteState, port: FaroV5SmartCompraWritePort) {
    var tab by remember { mutableIntStateOf(1) }
    var item by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var unitIndex by remember { mutableIntStateOf(0) }
    var receiveRef by remember { mutableStateOf<String?>(null) }
    var receiveAmount by remember { mutableStateOf("") }
    val units = listOf("UNIT", "PACKAGE", "KILOGRAM", "GRAM", "LITER", "MILLILITER")
    val scroll = rememberScrollState()
    val enabled = !state.busy && !state.blocked && state.review == null
    LaunchedEffect(tab, state.review) { scroll.scrollTo(0) }
    LaunchedEffect(state.receipts.size) {
        if (state.receipts.isNotEmpty()) { item = ""; amount = ""; receiveAmount = ""; receiveRef = null }
    }
    Column(Modifier.fillMaxSize().testTag("smartcompra-write-profile").verticalScroll(scroll).padding(FaroV5Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
        Text("Operaciones DEV aisladas", Modifier.testTag("smartcompra-write-label"), style = MaterialTheme.typography.titleLarge)
        Text("Datos sintéticos · Inventario separado · Sin pagos ni stock real")
        FaroV5ProductDetailLink("Volver a lectura ›", port::closeProfile, Modifier.testTag("smartcompra-write-close"))
        FaroV5ProductTabs(listOf("Resumen", "Compras", "Inventario"), tab, { tab = it }, tagPrefix = "smartcompra-write-tab")
        if (state.busy) Text("Verificando…", Modifier.testTag("smartcompra-write-busy"))
        if (state.message.isNotBlank()) Text(state.message, Modifier.testTag("smartcompra-write-message"),
            color = if (state.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (state.blocked) Text("Escritura bloqueada. No se repetirán operaciones.", Modifier.testTag("smartcompra-write-blocked"))
        state.review?.let { review ->
            FaroV5ProductCard(Modifier.testTag("smartcompra-write-review"), featured = true) {
                FaroV5ProductSectionTitle("Revisá antes de confirmar")
                Text(review)
                FaroV5ProductDetailLink("Confirmar operación DEV", port::confirm, Modifier.testTag("smartcompra-write-confirm"),
                    enabled = !state.busy && !state.blocked)
            }
        }
        when (tab) {
            0 -> {
                FaroV5ProductCard(featured = true) {
                    Text("Compras registradas: ${state.purchases.size}", Modifier.testTag("smartcompra-write-count"))
                    Text("Recibos verificados: ${state.receipts.size}")
                }
                FaroV5ProductDetailLink("Registrar compra ›", { tab = 1 })
            }
            1 -> {
                FaroV5ProductSectionTitle("Registrar compra")
                OutlinedTextField(item, { item = it }, Modifier.fillMaxWidth().testTag("smartcompra-write-item"),
                    label = { Text("Producto sintético") }, enabled = enabled, singleLine = true)
                OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth().testTag("smartcompra-write-amount"),
                    label = { Text("Cantidad") }, enabled = enabled, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                Text("Unidad")
                FaroV5ProductTabs(listOf("Unid.", "Paquete", "kg"), if (unitIndex < 3) unitIndex else -1,
                    { if (enabled) unitIndex = it }, tagPrefix = "smartcompra-write-unit")
                FaroV5ProductTabs(listOf("g", "L", "ml"), if (unitIndex >= 3) unitIndex - 3 else -1,
                    { if (enabled) unitIndex = it + 3 }, tagPrefix = "smartcompra-write-unit-more")
                FaroV5ProductDetailLink("Revisar compra", { port.purchase(item, amount, units[unitIndex]) },
                    Modifier.testTag("smartcompra-write-submit"), enabled = enabled && item.isNotBlank() && amount.isNotBlank())
            }
            else -> {
                FaroV5ProductSectionTitle("Inventario de operaciones DEV")
                if (state.purchases.isEmpty() && !state.blocked && !state.busy) Text("Sin compras confirmadas")
                state.purchases.forEach { row ->
                    FaroV5ProductCard(Modifier.testTag("smartcompra-write-purchase-${row.ref}")) {
                        Text(stockTitle(row.item), style = MaterialTheme.typography.titleMedium)
                        Text("Comprado: ${stockQuantity(row.bought, row.unit)}")
                        Text("Físico: ${stockQuantity(row.received, row.unit)}")
                        Text("Pendiente: ${stockQuantity(row.pending, row.unit)}")
                        if (row.pending > 0 && enabled)
                            FaroV5ProductDetailLink("Registrar recepción ›", { receiveRef = row.ref; receiveAmount = "" },
                                Modifier.testTag("smartcompra-write-receive-${row.ref}"))
                        if (receiveRef == row.ref && enabled) {
                            OutlinedTextField(receiveAmount, { receiveAmount = it },
                                Modifier.fillMaxWidth().testTag("smartcompra-write-receive-amount"),
                                label = { Text("Cantidad a recibir (${row.unit})") }, singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                            FaroV5ProductDetailLink("Revisar recepción", { port.receive(row.ref, receiveAmount) },
                                Modifier.testTag("smartcompra-write-receive-submit"), enabled = receiveAmount.isNotBlank())
                        }
                    }
                }
            }
        }
        if (state.receipts.isNotEmpty()) {
            FaroV5ProductSectionTitle("Recibos COMMITTED verificados")
            state.receipts.asReversed().forEachIndexed { index, receipt ->
                FaroV5ProductCard(Modifier.testTag("smartcompra-write-receipt-$index")) {
                    Text(receipt.kind + " · " + receipt.purchaseRef)
                    Text("Recibo: " + receipt.id, Modifier.testTag("smartcompra-write-receipt-id-$index"))
                    if (receipt.reversed) Text("Recepción revertida", Modifier.testTag("smartcompra-write-reversed-$index"))
                    receipt.originalReceiptId?.let { Text("Recibo original: $it") }
                    if (receipt.canUndo && enabled) FaroV5ProductDetailLink("Deshacer recepción", { port.undo(receipt.id) },
                        Modifier.testTag("smartcompra-write-undo-$index"))
                }
            }
        }
    }
}

@Composable
private fun SmartCompraHero(title: String, value: String, basket: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.medium)) {
        Column(Modifier.weight(1f)) {
            FaroV5ProductSectionTitle(title)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
        if (LocalDensity.current.fontScale < 1.5f) {
            val tint = MaterialTheme.colorScheme.primary
            Canvas(Modifier.size(64.dp)) {
                val w = size.width
                val h = size.height
                val stroke = 2.dp.toPx()
                if (basket) {
                    drawLine(tint, Offset(w*.10f,h*.36f), Offset(w*.90f,h*.36f),stroke)
                    drawLine(tint, Offset(w*.15f,h*.36f), Offset(w*.28f,h*.83f),stroke)
                    drawLine(tint, Offset(w*.85f,h*.36f), Offset(w*.72f,h*.83f),stroke)
                    drawLine(tint, Offset(w*.28f,h*.83f), Offset(w*.72f,h*.83f),stroke)
                    drawLine(tint, Offset(w*.30f,h*.36f), Offset(w*.53f,h*.08f),stroke)
                    drawLine(tint, Offset(w*.70f,h*.36f), Offset(w*.53f,h*.08f),stroke)
                    for (i in 1..3) drawLine(tint,Offset(w*(.25f+i*.125f),h*.46f),Offset(w*(.25f+i*.125f),h*.73f),stroke)
                } else {
                    drawRect(tint, Offset(w*.18f,h*.12f), Size(w*.64f,h*.77f), style = Stroke(stroke))
                    drawRect(tint, Offset(w*.36f,h*.06f), Size(w*.28f,h*.15f), style = Stroke(stroke))
                    for (i in 0..2) {
                        val y = h*(.37f+i*.18f)
                        drawLine(tint,Offset(w*.29f,y),Offset(w*.36f,y+h*.05f),stroke)
                        drawLine(tint,Offset(w*.36f,y+h*.05f),Offset(w*.46f,y-h*.05f),stroke)
                        drawLine(tint,Offset(w*.54f,y),Offset(w*.72f,y),stroke)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartCompraBar(proportion: Float, modifier: Modifier = Modifier) {
    val clamped = proportion.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(FaroV5Spacing.medium).clip(RoundedCornerShape(FaroV5Corner.control))
        .background(MaterialTheme.colorScheme.outlineVariant)) {
        if (clamped > 0f) Box(Modifier.fillMaxWidth(clamped).fillMaxHeight()
            .clip(RoundedCornerShape(FaroV5Corner.control)).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun SmartCompraRow(title: String, detail: String, tag: String,
    tone: FaroV5ProductIndicatorTone? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = FaroV5Minimums.interactiveTarget).testTag(tag)
        .clickable(onClick = onClick).padding(vertical = FaroV5Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FaroV5Spacing.small)) {
        FaroV5ProductIconBadge(tone = tone) { color ->
            Icon(if (tone != null) Icons.Default.Info else if (tag == "smartcompra-activity")
                Icons.Default.ShoppingCart else Icons.Default.List, contentDescription = null, tint = color)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Text("›", color = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
