package es.lapreperdespensa.ui.screens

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
        SectionHeading("Productos eliminados", "El historial no se borra al retirar un producto.")
        Text("$count PRODUCTOS · PÁGINA ${page + 1}", style = MaterialTheme.typography.labelSmall, color = Muted)
        if (products.isEmpty()) SoftPanel(Modifier.fillMaxWidth()) { Text("Todavía no hay productos eliminados.") }
        products.forEach { product ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    LabelPill("ELIMINADO", color = Terracotta, background = androidx.compose.ui.graphics.Color(0xFFF9E7DD))
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text("${product.type} · ${product.description}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text("Código: ${product.barcode ?: "Sin código"}", style = MaterialTheme.typography.bodyMedium)
                    Text("Eliminado por ${product.deletedBy} · " +
                        Instant.ofEpochMilli(product.deletedAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }, shape = FieldShape) { Text("Anterior") }
            OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++ }, shape = FieldShape) { Text("Siguiente") }
        }
    }
}
