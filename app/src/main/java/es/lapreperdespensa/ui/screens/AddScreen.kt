package es.lapreperdespensa.ui.screens

import android.app.DatePickerDialog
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Añadir producto", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Nombre *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { description = it }, label = { Text("Descripción") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit).take(7) }, label = { Text("Cantidad *") }, modifier = Modifier.fillMaxWidth())
        Text("Tipo")
        types.forEach { option ->
            FilterChip(selected = type == option, onClick = { type = option }, label = { Text(option) })
        }
        Row { Text("Reserva de emergencias", modifier = Modifier.weight(1f)); Switch(reserve, { reserve = it }) }
        OutlinedTextField(barcode, { barcode = it }, label = { Text("Código de barras / QR") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { scanner = !scanner }) { Text("Escanear código") }
        if (scanner) BarcodeScanner(onResult = { barcode = it; scanner = false }, onCancel = { scanner = false })
        Text("Caducidad: ${expiresOn ?: "Sin fecha"}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                DatePickerDialog(context, { _, year, month, day ->
                    expiresOn = LocalDate.of(year, month + 1, day).toString()
                }, today.year, today.monthValue - 1, today.dayOfMonth).show()
            }) { Text("Elegir fecha") }
            OutlinedButton(onClick = { expiresOn = null }) { Text("Quitar fecha") }
        }
        if (message.isNotBlank()) Text(message)
        Button(enabled = !saving && name.isNotBlank() && (quantity.toIntOrNull() ?: 0) > 0, onClick = {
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
        }) { Text("Guardar producto") }
        OutlinedButton(onClick = onHome) { Text("Volver al menú") }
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
