package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError

import android.app.DatePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.Member
import es.lapreperdespensa.data.Product
import es.lapreperdespensa.data.ProductWithQuantity
import es.lapreperdespensa.ui.components.BarcodeScanner
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.PantryFilterChip
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.components.productTypeLabel
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import java.time.LocalDate
import kotlinx.coroutines.launch

val types = listOf("Alimentación", "Limpieza", "Herramienta", "Baterías", "Otros")

@Composable
fun AddScreen(repository: InventoryRepository, actor: Member, onHome: () -> Unit) {
    val context = LocalContext.current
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
    var scannedMatch by remember { mutableStateOf<Product?>(null) }
    var batchChoice by remember { mutableStateOf<Product?>(null) }
    var replenishQuery by remember { mutableStateOf("") }
    var replenishTarget by remember { mutableStateOf<ProductWithQuantity?>(null) }
    val replenishFlow = remember(replenishQuery) { repository.products(replenishQuery, "", null, 0) }
    val replenishResults by replenishFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    fun clearForm() {
        name = ""; description = ""; quantity = "1"; barcode = ""; expiresOn = null
    }
    PantryPage(stringResource(R.string.add_page_title), stringResource(R.string.add_breadcrumb), onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SectionHeading(stringResource(R.string.add_section_title), stringResource(R.string.add_section_subtitle))
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.add_scan_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.add_scan_subtitle),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    OutlinedButton(onClick = { scanner = !scanner }, shape = FieldShape) { Text(stringResource(R.string.add_scan_button)) }
                    if (scanner) BarcodeScanner(onResult = { scanned ->
                        barcode = scanned
                        scanner = false
                        message = ""
                        scope.launch {
                            try {
                                scannedMatch = repository.activeByBarcode(scanned)
                            } catch (e: Exception) {
                                message = context.getString(R.string.add_scan_error, context.userError(e, R.string.error_unknown))
                            }
                        }
                    }, onCancel = { scanner = false })
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    LabelPill(stringResource(R.string.add_replenish_pill))
                    Text(stringResource(R.string.add_replenish_hint),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    OutlinedTextField(
                        replenishQuery, { replenishQuery = it },
                        label = { Text(stringResource(R.string.add_replenish_search_label)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth(),
                    )
                    if (replenishQuery.isNotBlank() && replenishTarget == null) {
                        if (replenishResults.isEmpty()) {
                            Text(stringResource(R.string.add_replenish_empty),
                                style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        replenishResults.take(5).forEach { candidate ->
                            OutlinedButton(
                                onClick = {
                                    replenishTarget = candidate
                                    replenishQuery = ""
                                    message = ""
                                },
                                modifier = Modifier.fillMaxWidth(), shape = FieldShape,
                            ) {
                                Text(stringResource(R.string.add_replenish_result, candidate.name, candidate.quantity, productTypeLabel(candidate.type)))
                            }
                        }
                    }
                    replenishTarget?.let { target ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.add_replenishing, target.name),
                                    style = MaterialTheme.typography.titleMedium, color = Forest)
                                Text(stringResource(R.string.add_replenish_new_batch),
                                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                            }
                            TextButton(onClick = { replenishTarget = null }) { Text(stringResource(R.string.add_remove)) }
                        }
                    }
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    LabelPill(stringResource(R.string.add_pill_product))
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.add_field_name)) },
                        enabled = replenishTarget == null,
                        singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.add_field_description)) },
                        enabled = replenishTarget == null,
                        minLines = 2, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(quantity, { quantity = it.filter(Char::isDigit).take(7) },
                        label = { Text(stringResource(R.string.add_field_quantity)) }, singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                }
            }
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelPill(stringResource(R.string.add_pill_classification))
                    Text(stringResource(R.string.add_type_heading), style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { option ->
                            PantryFilterChip(productTypeLabel(option), selected = type == option, onClick = { type = option })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.add_reserve_heading), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.add_reserve_subtitle), style = MaterialTheme.typography.bodyMedium, color = Muted)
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
                    LabelPill(stringResource(R.string.add_pill_id_date))
                    OutlinedTextField(barcode, { barcode = it }, label = { Text(stringResource(R.string.add_field_barcode)) },
                        singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.add_expiry_heading), style = MaterialTheme.typography.titleMedium)
                    Text(expiresOn ?: stringResource(R.string.add_no_expiry_date), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            DatePickerDialog(context, { _, year, month, day ->
                                expiresOn = LocalDate.of(year, month + 1, day).toString()
                            }, today.year, today.monthValue - 1, today.dayOfMonth).show()
                        }, shape = FieldShape) { Text(stringResource(R.string.add_pick_date)) }
                        if (expiresOn != null) TextButton(onClick = { expiresOn = null }) { Text(stringResource(R.string.add_remove)) }
                    }
                }
            }
            if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
            MainAction(
                label = if (replenishTarget != null) stringResource(R.string.add_save_replenish) else stringResource(R.string.add_save_pantry),
                enabled = !saving && (replenishTarget != null || name.isNotBlank()) &&
                    (quantity.toIntOrNull() ?: 0) > 0,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            val target = replenishTarget
                            if (target != null) {
                                if (repository.addBatch(target.id, quantity.toInt(), expiresOn, actor)) {
                                    replenishTarget = null
                                    clearForm()
                                    message = context.getString(R.string.add_msg_batch_added, target.name)
                                } else message = context.getString(R.string.add_msg_product_gone)
                            } else {
                                val existing = repository.activeByBarcode(barcode)
                                if (existing != null) {
                                    match = existing
                                } else {
                                    repository.add(name, description, type, reserve, barcode, quantity.toInt(), expiresOn, actor)
                                    clearForm()
                                    message = context.getString(R.string.add_msg_saved)
                                }
                            }
                        } catch (e: Exception) { message = context.getString(R.string.add_msg_error, context.userError(e, R.string.add_msg_save_failed)) }
                        finally { saving = false }
                    }
                },
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 20.dp))
        }
    }
    scannedMatch?.let { existing ->
        AlertDialog(
            onDismissRequest = { scannedMatch = null },
            title = { Text(stringResource(R.string.add_dialog_have_title, existing.name)) },
            text = { Text(stringResource(R.string.add_dialog_have_text)) },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MainAction(stringResource(R.string.add_dialog_pick_batch), onClick = {
                        scannedMatch = null
                        batchChoice = existing
                    })
                    OutlinedButton(onClick = {
                        name = existing.name
                        description = existing.description
                        type = existing.type
                        reserve = existing.reserve
                        quantity = "1"
                        expiresOn = null
                        scannedMatch = null
                    }, modifier = Modifier.fillMaxWidth(), shape = FieldShape) {
                        Text(stringResource(R.string.add_dialog_continue_manual))
                    }
                    TextButton(onClick = { scannedMatch = null }) { Text(stringResource(R.string.list_cancel)) }
                }
            },
        )
    }
    batchChoice?.let { existing ->
        val batchesFlow = remember(repository, existing.id) { repository.batches(existing.id) }
        val batches by batchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
        AlertDialog(
            onDismissRequest = { batchChoice = null },
            title = { Text(stringResource(R.string.add_dialog_choose_batch, existing.name)) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.add_dialog_choose_batch_text))
                    if (batches.isEmpty()) Text(stringResource(R.string.add_dialog_no_batches))
                    batches.forEach { batch ->
                        OutlinedButton(
                            enabled = !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    try {
                                        if (repository.addOneToBatch(existing.id, batch.id, actor)) {
                                            clearForm()
                                             message = context.getString(R.string.add_msg_unit_added, existing.name)
                                         } else message = context.getString(R.string.add_msg_batch_gone)
                                    } catch (e: Exception) { message = context.userError(e, R.string.add_msg_save_failed) }
                                    finally { saving = false; batchChoice = null }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(), shape = FieldShape,
                        ) {
                             Text(stringResource(R.string.add_batch_line, batch.expiresOn ?: stringResource(R.string.add_no_expiry_lower), batch.quantity, batch.id.take(8)))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    name = existing.name
                    description = existing.description
                    type = existing.type
                    reserve = existing.reserve
                    quantity = "1"
                    expiresOn = null
                    batchChoice = null
                }) { Text(stringResource(R.string.add_dialog_new_batch_manual)) }
            },
            dismissButton = { TextButton(onClick = { batchChoice = null }) { Text(stringResource(R.string.list_cancel)) } },
        )
    }
    match?.let { existing ->
        AlertDialog(onDismissRequest = { match = null },
             title = { Text(stringResource(R.string.add_dialog_registered_title)) },
             text = { Text(stringResource(R.string.add_dialog_registered_text, existing.name, quantity, expiresOn ?: stringResource(R.string.add_no_expiry_lower))) },
            confirmButton = {
                TextButton(onClick = {
                    match = null
                    scope.launch {
                        try {
                            if (repository.addBatch(existing.id, quantity.toInt(), expiresOn, actor)) {
                                clearForm()
                                 message = context.getString(R.string.add_msg_batch_added, existing.name)
                            } else message = context.getString(R.string.add_msg_product_deleted)
                        } catch (e: Exception) { message = context.userError(e, R.string.add_msg_save_failed) }
                    }
                 }) { Text(stringResource(R.string.add_dialog_add_batch)) }
            },
            dismissButton = { TextButton(onClick = { match = null }) { Text(stringResource(R.string.list_cancel)) } })
    }
}
