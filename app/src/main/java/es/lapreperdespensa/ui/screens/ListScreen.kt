package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R
import es.lapreperdespensa.i18n.userError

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
import androidx.compose.ui.platform.LocalContext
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
import es.lapreperdespensa.ui.components.productTypeLabel
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand
import es.lapreperdespensa.ui.theme.Terracotta
import kotlinx.coroutines.launch

@Composable
fun ListScreen(repository: InventoryRepository, actor: Member, mode: String, onHome: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var reserve by remember { mutableStateOf<Boolean?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var scanner by remember { mutableStateOf(false) }
    var table by remember { mutableIntStateOf(0) }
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
        "subtract" -> stringResource(R.string.list_title_subtract)
        "delete" -> stringResource(R.string.list_title_delete)
        "search" -> stringResource(R.string.list_search_label)
        else -> stringResource(R.string.list_title_inventory)
    }
    val section = when (mode) {
        "subtract" -> stringResource(R.string.list_section_subtract)
        "delete" -> stringResource(R.string.list_section_delete)
        "search" -> stringResource(R.string.list_section_search)
        else -> stringResource(R.string.list_section_inventory)
    }

    PantryPage(title, stringResource(R.string.list_breadcrumb, section), onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (mode == "browse") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(R.string.list_tab_inventory, R.string.list_tab_history, R.string.list_tab_deleted).forEachIndexed { index, label ->
                        PantryFilterChip(stringResource(label), selected = table == index,
                            onClick = { table = index; selected = null })
                    }
                }
                if (table != 0) {
                    if (table == 1) HistoryContent(repository) else DeletedContent(repository)
                    Spacer(Modifier.padding(bottom = 16.dp))
                    return@Column
                }
            }
            SectionHeading(
                if (mode == "subtract") stringResource(R.string.list_heading_used) else if (mode == "delete") stringResource(R.string.list_heading_find_product) else stringResource(R.string.list_heading_find_anything),
                stringResource(R.string.list_search_hint),
            )
            OutlinedTextField(
                query, { query = it; page = 0; selected = null },
                label = { Text(stringResource(R.string.list_search_label)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { scanner = !scanner }, shape = FieldShape) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                Text(stringResource(R.string.list_scan_button))
            }
            if (scanner) BarcodeScanner(
                onResult = { query = it; page = 0; selected = null; scanner = false },
                onCancel = { scanner = false },
            )
            if (mode == "browse" || mode == "search") {
                Text(stringResource(R.string.list_category_label), style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (listOf("") + types).forEach { option ->
                        PantryFilterChip(if (option.isEmpty()) stringResource(R.string.list_all_categories) else productTypeLabel(option), selected = type == option,
                            onClick = { type = option; page = 0; selected = null })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(null to stringResource(R.string.list_reserve_all), false to stringResource(R.string.list_pill_daily), true to stringResource(R.string.list_pill_reserve)).forEach { (value, label) ->
                        PantryFilterChip(label, selected = reserve == value,
                            onClick = { reserve = value; page = 0; selected = null })
                    }
                }
            }
            Text(stringResource(R.string.list_count_page, count, page + 1), style = MaterialTheme.typography.labelSmall, color = Muted)
            if (products.isEmpty()) {
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(stringResource(R.string.list_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.list_empty_text), color = Muted)
                    }
                }
            }
            products.forEach { product -> ProductCard(product, onClick = { selected = product }) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = page > 0, onClick = { page--; selected = null }, shape = FieldShape) { Text(stringResource(R.string.list_prev)) }
                OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++; selected = null }, shape = FieldShape) { Text(stringResource(R.string.list_next)) }
            }
            selected?.let { product ->
                val batchesFlow = remember(product.id) { repository.batches(product.id) }
                val batches by batchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LabelPill(stringResource(R.string.list_detail_pill))
                        Text(product.name, style = MaterialTheme.typography.titleLarge)
                        Text(product.description.ifEmpty { stringResource(R.string.list_no_description) }, color = Muted)
                        Text(stringResource(R.string.list_barcode_line, product.barcode ?: stringResource(R.string.list_no_barcode)), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.list_stock_line, product.quantity, if (product.reserve) stringResource(R.string.list_pill_reserve) else stringResource(R.string.list_pill_daily)),
                            style = MaterialTheme.typography.titleMedium, color = Forest)
                        batches.filter { it.quantity > 0 }.forEach { batch ->
                            Text(stringResource(R.string.list_batch_line, batch.id.take(8), batch.quantity, batch.expiresOn ?: stringResource(R.string.list_no_expiry)),
                                style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        if (mode == "subtract") {
                            Button(enabled = product.quantity > 0, onClick = { confirm = true }, shape = FieldShape) {
                                Text(stringResource(R.string.list_subtract_one))
                            }
                        }
                        if (mode == "delete") {
                            Button(onClick = { confirm = true }, shape = FieldShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Terracotta)) {
                                Text(stringResource(R.string.list_delete_full))
                            }
                        }
                        if (mode == "browse" || mode == "search") {
                            OutlinedButton(onClick = { editing = true }, shape = FieldShape) {
                                Text(stringResource(R.string.list_edit))
                            }
                        }
                        TextButton(onClick = { selected = null }) { Text(stringResource(R.string.list_close_detail)) }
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
            title = { Text(stringResource(R.string.list_confirm_title)) },
            text = { Text(if (mode == "delete") stringResource(R.string.list_confirm_delete, target.name)
                else stringResource(R.string.list_confirm_subtract, target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    scope.launch {
                        try {
                            val ok = if (mode == "delete") repository.delete(target.id, actor) else repository.subtract(target.id, actor)
                            message = if (ok) context.getString(R.string.list_msg_saved) else context.getString(R.string.list_msg_no_stock)
                        } catch (e: Exception) { message = context.getString(R.string.list_msg_save_failed, context.userError(e, R.string.error_unknown)) }
                        selected = null
                        query = ""
                    }
                }) { Text(stringResource(R.string.list_confirm_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false; selected = null; query = "" }) { Text(stringResource(R.string.list_confirm_no)) }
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
                Text(product.description.ifEmpty { productTypeLabel(product.type) }, style = MaterialTheme.typography.bodyMedium,
                    color = Muted, maxLines = 2)
                LabelPill(if (product.reserve) stringResource(R.string.list_pill_reserve) else stringResource(R.string.list_pill_daily))
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text("${product.quantity}", style = MaterialTheme.typography.headlineMedium, color = Forest)
                Text(stringResource(R.string.list_uds), style = MaterialTheme.typography.bodyMedium, color = Muted)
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
    val context = LocalContext.current
    var name by remember(product.id) { mutableStateOf(product.name) }
    var description by remember(product.id) { mutableStateOf(product.description) }
    var type by remember(product.id) { mutableStateOf(product.type) }
    var reserve by remember(product.id) { mutableStateOf(product.reserve) }
    var barcode by remember(product.id) { mutableStateOf(product.barcode ?: "") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.list_edit_title, product.name)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.list_edit_note),
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.list_field_name)) },
                    singleLine = true, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.list_field_description)) },
                    minLines = 2, shape = FieldShape, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.list_category_label), style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    types.forEach { option ->
                        PantryFilterChip(productTypeLabel(option), selected = type == option, onClick = { type = option })
                    }
                }
                Text(stringResource(R.string.list_inventory_type_label), style = MaterialTheme.typography.labelSmall, color = Muted)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(false to stringResource(R.string.list_pill_daily), true to stringResource(R.string.list_pill_reserve)).forEach { (value, label) ->
                        PantryFilterChip(label, selected = reserve == value, onClick = { reserve = value })
                    }
                }
                OutlinedTextField(barcode, { barcode = it }, label = { Text(stringResource(R.string.list_field_barcode)) },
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
                            ) context.getString(R.string.list_msg_updated)
                            else context.getString(R.string.list_msg_unavailable)
                        } catch (e: Exception) { context.getString(R.string.list_msg_save_failed, context.userError(e, R.string.error_unknown)) }
                        saving = false
                        onSaved(result)
                    }
                },
            ) { Text(stringResource(R.string.list_save_changes)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.list_cancel)) } },
    )
}
