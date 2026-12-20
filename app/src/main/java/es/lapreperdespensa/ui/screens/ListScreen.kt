package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.PanelShape
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.PantryFilterChip
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand
import es.lapreperdespensa.ui.theme.Terracotta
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
    var editing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val productsFlow = remember(query, type, reserve, page) { repository.products(query, type, reserve, page) }
    val countFlow = remember(query, type, reserve) { repository.count(query, type, reserve) }
    val products by productsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val count by countFlow.collectAsStateWithLifecycle(initialValue = 0)
    val scope = rememberCoroutineScope()
    val title = when (mode) {
        "subtract" -> "Restar cantidad"
        "delete" -> "Eliminar producto"
        "search" -> "Buscar producto"
        else -> "Tu inventario"
    }
    val section = when (mode) {
        "subtract" -> "SALIDA"
        "delete" -> "ELIMINAR"
        "search" -> "BÚSQUEDA"
        else -> "INVENTARIO"
    }

    PantryPage(title, "DESPENSA / $section", onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (mode == "browse") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Inventario", "Movimientos", "Eliminados").forEach { option ->
                        PantryFilterChip(option, selected = table == option,
                            onClick = { table = option; selected = null })
                    }
                }
                if (table != "Inventario") {
                    if (table == "Movimientos") HistoryContent(repository) else DeletedContent(repository)
                    Spacer(Modifier.padding(bottom = 16.dp))
                    return@Column
                }
            }
            SectionHeading(
                if (mode == "subtract") "¿Qué se ha usado?" else if (mode == "delete") "Encuentra el producto" else "Encuentra lo que necesitas",
                "Busca por nombre, descripción o código.",
            )
            OutlinedTextField(
                query, { query = it; page = 0; selected = null },
                label = { Text("Buscar producto") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { scanner = !scanner }, shape = FieldShape) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                Text("  Escanear código o QR")
            }
            if (scanner) BarcodeScanner(
                onResult = { query = it; page = 0; selected = null; scanner = false },
                onCancel = { scanner = false },
            )
            if (mode == "browse" || mode == "search") {
                Text("CATEGORÍA", style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (listOf("") + types).forEach { option ->
                        PantryFilterChip(option.ifBlank { "Todas" }, selected = type == option,
                            onClick = { type = option; page = 0; selected = null })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(null to "Todo", false to "Diario", true to "Reserva").forEach { (value, label) ->
                        PantryFilterChip(label, selected = reserve == value,
                            onClick = { reserve = value; page = 0; selected = null })
                    }
                }
            }
            Text("$count PRODUCTOS · PÁGINA ${page + 1}", style = MaterialTheme.typography.labelSmall, color = Muted)
            if (products.isEmpty()) {
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Aquí aún no hay nada", style = MaterialTheme.typography.titleMedium)
                        Text("Prueba otra búsqueda o añade un producto desde el menú.", color = Muted)
                    }
                }
            }
            products.forEach { product -> ProductCard(product, onClick = { selected = product }) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = page > 0, onClick = { page--; selected = null }, shape = FieldShape) { Text("Anterior") }
                OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++; selected = null }, shape = FieldShape) { Text("Siguiente") }
            }
            selected?.let { product ->
                val batchesFlow = remember(product.id) { repository.batches(product.id) }
                val batches by batchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LabelPill("DETALLE DEL PRODUCTO")
                        Text(product.name, style = MaterialTheme.typography.titleLarge)
                        Text(product.description.ifEmpty { "Sin descripción" }, color = Muted)
                        Text("Código: ${product.barcode ?: "Sin código"}", style = MaterialTheme.typography.bodyMedium)
                        Text("${product.quantity} unidades · ${if (product.reserve) "Reserva" else "Diario"}",
                            style = MaterialTheme.typography.titleMedium, color = Forest)
                        batches.filter { it.quantity > 0 }.forEach { batch ->
                            Text("Lote ${batch.id.take(8)} · ${batch.quantity} uds. · ${batch.expiresOn ?: "Sin fecha"}",
                                style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        if (mode == "subtract") {
                            Button(enabled = product.quantity > 0, onClick = { confirm = true }, shape = FieldShape) {
                                Text("Restar 1 unidad")
                            }
                        }
                        if (mode == "delete") {
                            Button(onClick = { confirm = true }, shape = FieldShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Terracotta)) {
                                Text("Eliminar producto completo")
                            }
                        }
                        if (mode == "browse" || mode == "search") {
                            OutlinedButton(onClick = { editing = true }, shape = FieldShape) {
                                Text("Editar producto")
                            }
                        }
                        TextButton(onClick = { selected = null }) { Text("Cerrar detalle") }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.padding(bottom = 16.dp))
        }
    }
    val target = selected
    if (confirm && target != null) {
        AlertDialog(
            onDismissRequest = { confirm = false; if (mode == "subtract") { query = ""; selected = null } },
            title = { Text("Confirmar operación") },
            text = { Text(if (mode == "delete") "¿Eliminar «${target.name}» completo? Quedará en el historial."
                else "¿Restar una unidad de «${target.name}» (primero el lote que antes caduca)?") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        try {
                            val ok = if (mode == "delete") repository.delete(target.id, actor) else repository.subtract(target.id, actor)
                            message = if (ok) "Cambio guardado en el historial" else "El producto ya no tiene existencias o se eliminó"
                        } catch (e: Exception) { message = "No se pudo guardar: ${e.message}" }
                        selected = null
                        query = ""
                    }
                }) { Text("Sí, confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false; selected = null; query = "" }) { Text("No, buscar otro") }
            },
        )
    }
    if (editing && target != null) {
        EditProductDialog(
            repository, target, actor,
            onDismiss = { editing = false },
            onSaved = { result ->
                editing = false
                selected = null
                message = result
            },
        )
    }
}

@Composable
private fun ProductCard(product: ProductWithQuantity, onClick: () -> Unit) {
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = Paper),
        border = BorderStroke(1.dp, Sand),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(product.name, style = MaterialTheme.typography.titleMedium)
                Text(product.description.ifEmpty { product.type }, style = MaterialTheme.typography.bodyMedium,
                    color = Muted, maxLines = 2)
                LabelPill(if (product.reserve) "RESERVA" else "DIARIO")
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text("${product.quantity}", style = MaterialTheme.typography.headlineMedium, color = Forest)
                Text("uds.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
        }
    }
}

/** Metadata only: stock and batches are never touched by an edit. */
@Composable
private fun EditProductDialog(
    repository: InventoryRepository,
    product: ProductWithQuantity,
    actor: Member,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    var name by remember(product.id) { mutableStateOf(product.name) }
    var description by remember(product.id) { mutableStateOf(product.description) }
    var type by remember(product.id) { mutableStateOf(product.type) }
    var reserve by remember(product.id) { mutableStateOf(product.reserve) }
    var barcode by remember(product.id) { mutableStateOf(product.barcode ?: "") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Editar «${product.name}»") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Solo cambian los datos del producto; el stock y los lotes no se tocan.",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                OutlinedTextField(name, { name = it }, label = { Text("Nombre *") },
                    singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Descripción") },
                    minLines = 2, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                Text("CATEGORÍA", style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    types.forEach { option ->
                        PantryFilterChip(option, selected = type == option, onClick = { type = option })
                    }
                }
                Text("TIPO DE INVENTARIO", style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to "Diario", true to "Reserva").forEach { (value, label) ->
                        PantryFilterChip(label, selected = reserve == value, onClick = { reserve = value })
                    }
                }
                OutlinedTextField(barcode, { barcode = it }, label = { Text("Código de barras o QR") },
                    singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && name.isNotBlank(),
                onClick = {
                    saving = true
                    scope.launch {
                        val result = try {
                            if (repository.update(product.id, name, description, type, reserve,
                                    barcode.ifBlank { null }, actor)
                            ) "Producto actualizado · cambio en el historial"
                            else "El producto ya no está disponible"
                        } catch (e: Exception) { "No se pudo guardar: ${e.message}" }
                        saving = false
                        onSaved(result)
                    }
                },
            ) { Text("Guardar cambios") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
