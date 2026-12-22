package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.ui.components.FieldShape
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.components.productTypeLabel
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Terracotta
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DeletedContent(repository: InventoryRepository) {
    var page by remember { mutableIntStateOf(0) }
    val flow = remember(page) { repository.deletedProducts(page) }
    val countFlow = remember { repository.deletedCount() }
    val products by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val count by countFlow.collectAsStateWithLifecycle(initialValue = 0)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(stringResource(R.string.deleted_section_title), stringResource(R.string.deleted_section_caption))
        Text(stringResource(R.string.deleted_page_info, count, page + 1), style = MaterialTheme.typography.labelSmall, color = Muted)
        if (products.isEmpty()) SoftPanel(Modifier.fillMaxWidth()) { Text(stringResource(R.string.deleted_empty)) }
        products.forEach { product ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    LabelPill(stringResource(R.string.history_action_delete), color = Terracotta, background = androidx.compose.ui.graphics.Color(0xFFF9E7DD))
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.deleted_item_info, productTypeLabel(product.type), product.description), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(stringResource(R.string.deleted_barcode, product.barcode ?: stringResource(R.string.deleted_barcode_none)), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.deleted_removed_by, product.deletedBy,
                        Instant.ofEpochMilli(product.deletedAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }, shape = FieldShape) { Text(stringResource(R.string.list_prev)) }
            OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++ }, shape = FieldShape) { Text(stringResource(R.string.list_next)) }
        }
    }
}
