package es.lapreperdespensa.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.Product
import es.lapreperdespensa.ui.components.BarcodeScanner
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.PantryFilterChip
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand
import java.time.LocalDate
import kotlinx.coroutines.launch

val types = listOf("Alimentación", "Limpieza", "Herramienta", "Baterías", "Otros")

@Composable
fun AddScreen(repository: InventoryRepository, actor: Member, onHome: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    var type by remember { mutableStateOf(types.first()) }
    var reserve by remember { mutableStateOf(false) }
    var barcode by remember { mutableStateOf("") }
    var expiresOn by remember { mutableStateOf<String?>(null) }
    var scanner by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var match by remember { mutableStateOf<Product?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    PantryPage("Añadir producto", "INVENTARIO / NUEVA ENTRADA", onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SectionHeading("Nueva entrada", "Organiza lo que tienes en casa, lote a lote.")
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    LabelPill("01 · PRODUCTO")
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre del producto *") },
                        singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(description, { description = it }, label = { Text("Descripción") },
                        minLines = 2, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit).take(7) },
                        label = { Text("Unidades *") }, singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelPill("02 · CLASIFICACIÓN")
                    Text("Tipo de producto", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { option ->
                            PantryFilterChip(option, selected = type == option, onClick = { type = option })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reserva de emergencia", style = MaterialTheme.typography.titleMedium)
                            Text("Separado del consumo diario", style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        Switch(reserve, { reserve = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Paper, checkedTrackColor = Forest,
                                uncheckedTrackColor = Sand, uncheckedThumbColor = Muted,
                                uncheckedBorderColor = Sand,
                            ))
                    }
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabelPill("03 · IDENTIFICACIÓN Y FECHA")
                    OutlinedTextField(barcode, { barcode = it }, label = { Text("Código de barras o QR") },
                        singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(onClick = { scanner = !scanner }, shape = FieldShape) { Text("Escanear código") }
                    if (scanner) BarcodeScanner(onResult = { barcode = it; scanner = false }, onCancel = { scanner = false })
                    Text("Caducidad del lote", style = MaterialTheme.typography.titleMedium)
                    Text(expiresOn ?: "Sin fecha de caducidad", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            DatePickerDialog(context, { _, year, month, day ->
                                expiresOn = LocalDate.of(year, month + 1, day).toString()
                            }, today.year, today.monthValue - 1, today.dayOfMonth).show()
                        }, shape = FieldShape) { Text("Elegir fecha") }
                        if (expiresOn != null) TextButton(onClick = { expiresOn = null }) { Text("Quitar") }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
            MainAction("Guardar en la despensa", enabled = !saving && name.isNotBlank() && (quantity.toIntOrNull() ?: 0) > 0, onClick = {
                saving = true
                scope.launch {
                    try {
                        val existing = repository.activeByBarcode(barcode)
                        if (existing != null) {
                            match = existing
                        } else {
                            repository.add(name, description, type, reserve, barcode, quantity.toInt(), expiresOn, actor)
                            name = ""; description = ""; quantity = "1"; barcode = ""; expiresOn = null
                            message = "Producto y lote guardados en el historial"
                        }
                    } catch (e: Exception) { message = "Error: ${e.message}" }
                    finally { saving = false }
                }
            })
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 20.dp))
        }
    }
    match?.let { existing ->
        AlertDialog(onDismissRequest = { match = null },
            title = { Text("Código ya registrado") },
            text = { Text("El código pertenece a «${existing.name}». ¿Añadir ${quantity} unidades como lote nuevo con fecha ${expiresOn ?: "sin caducidad"}? Se conservan nombre, categoría y tipo de inventario existentes.") },
            confirmButton = {
                TextButton(onClick = {
                    match = null
                    scope.launch {
                        try {
                            if (repository.addBatch(existing.id, quantity.toInt(), expiresOn, actor)) {
                                name = ""; description = ""; quantity = "1"; barcode = ""; expiresOn = null
                                message = "Nuevo lote añadido a ${existing.name}"
                            } else message = "El producto fue eliminado; vuelve a buscar"
                        } catch (e: Exception) { message = e.message ?: "No se pudo guardar" }
                    }
                }) { Text("Añadir lote") }
            },
            dismissButton = { TextButton(onClick = { match = null }) { Text("Cancelar") } })
    }
}
