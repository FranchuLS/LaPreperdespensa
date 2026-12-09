package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.ProductWithQuantity
import es.lapreperdespensa.ui.components.BarcodeScanner
import kotlinx.coroutines.launch

@Composable
fun ListScreen(repository: InventoryRepository, actor: Member, mode: String, onHome: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var reserve by remember { mutableStateOf<Boolean?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var scanner by remember { mutableStateOf(false) }
    var table by remember { mutableStateOf("Inventario") }
    var selected by remember { mutableStateOf<ProductWithQuantity?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val productsFlow = remember(query, type, reserve, page) { repository.products(query, type, reserve, page) }
    val countFlow = remember(query, type, reserve) { repository.count(query, type, reserve) }
    val products by productsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val count by countFlow.collectAsStateWithLifecycle(initialValue = 0)
    val scope = rememberCoroutineScope()
    val title = when (mode) {
        "subtract" -> "Restar una unidad"
        "delete" -> "Ver y eliminar"
        "search" -> "Buscar producto"
        else -> "Inventario"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (mode == "browse") {
            Text("Elegir tabla")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Inventario", "Movimientos", "Eliminados").forEach { option ->
                    FilterChip(selected = table == option, onClick = { table = option; selected = null },
                        label = { Text(option) })
                }
            }
            if (table != "Inventario") {
                if (table == "Movimientos") HistoryContent(repository) else DeletedContent(repository)
                OutlinedButton(onClick = onHome) { Text("Volver al menú") }
                return@Column
            }
        }
        OutlinedTextField(query, { query = it; page = 0; selected = null },
            label = { Text("Nombre, descripción o código") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { scanner = !scanner }) { Text("Escanear código / QR") }
        if (scanner) BarcodeScanner(onResult = { query = it; page = 0; selected = null; scanner = false }, onCancel = { scanner = false })
        if (mode == "browse" || mode == "search") {
            Text("Tipo: ${type.ifEmpty { "Todos" }}")
            (listOf("") + types).forEach { option ->
                FilterChip(selected = type == option, onClick = { type = option; page = 0; selected = null },
                    label = { Text(option.ifBlank { "Todos" }) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Todos", false to "Diario", true to "Reserva").forEach { (value, label) ->
                    FilterChip(selected = reserve == value, onClick = { reserve = value; page = 0; selected = null }, label = { Text(label) })
                }
            }
        }
        Text("$count productos · página ${page + 1}")
        if (products.isEmpty()) Text("No hay coincidencias en esta página.")
        products.forEach { product ->
            Card(onClick = { selected = product }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text("${product.quantity} unidades · ${product.type} · ${if (product.reserve) "Reserva" else "Diario"}")
                    if (product.description.isNotBlank()) Text(product.description)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page--; selected = null }) { Text("Anterior") }
            OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++; selected = null }) { Text("Siguiente") }
        }
        selected?.let { product ->
            val batchesFlow = remember(product.id) { repository.batches(product.id) }
            val batches by batchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Detalle: ${product.name}", style = MaterialTheme.typography.titleLarge)
                    Text(product.description.ifEmpty { "Sin descripción" })
                    Text("Código: ${product.barcode ?: "Sin código"}")
                    Text("Total: ${product.quantity} · ${if (product.reserve) "Reserva" else "Diario"}")
                    batches.filter { it.quantity > 0 }.forEach { batch ->
                        Text("Lote ${batch.id.take(8)}: ${batch.quantity} uds. · caduca ${batch.expiresOn ?: "sin fecha"}")
                    }
                    if (mode == "subtract") {
                        Button(enabled = product.quantity > 0, onClick = { confirm = true }) { Text("Restar 1 unidad") }
                    }
                    if (mode == "delete") {
                        Button(onClick = { confirm = true }) { Text("Eliminar producto completo") }
                    }
                    TextButton(onClick = { selected = null }) { Text("Cerrar detalle") }
                }
            }
        }
        if (message.isNotBlank()) Text(message)
        OutlinedButton(onClick = onHome) { Text("Volver al menú") }
    }
    val target = selected
    if (confirm && target != null) {
        AlertDialog(onDismissRequest = { confirm = false; if (mode == "subtract") { query = ""; selected = null } },
            title = { Text("Confirmar operación") },
            text = { Text(if (mode == "delete") "¿Eliminar «${target.name}» completo? Quedará en el historial." else "¿Restar una unidad de «${target.name}» (primero el lote que antes caduca)?") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        try {
                            val ok = if (mode == "delete") repository.delete(target.id, actor) else repository.subtract(target.id, actor)
                            message = if (ok) "Cambio guardado en el historial" else "El producto ya no tiene existencias o se eliminó"
                        } catch (e: Exception) {
                            message = "No se pudo guardar: ${e.message}"
                        }
                        selected = null
                        query = ""
                    }
                }) { Text("Sí, confirmar") }
            }, dismissButton = {
                TextButton(onClick = { confirm = false; selected = null; query = "" }) { Text("No, buscar otro") }
            })
    }
}
