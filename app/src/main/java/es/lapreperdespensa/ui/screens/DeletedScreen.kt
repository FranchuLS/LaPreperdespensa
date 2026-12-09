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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Productos eliminados", style = MaterialTheme.typography.titleLarge)
        Text("$count productos · página ${page + 1}")
        if (products.isEmpty()) Text("Todavía no hay productos eliminados.")
        products.forEach { product ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium)
                    Text("${product.type} · ${product.description}")
                    Text("Código: ${product.barcode ?: "Sin código"}")
                    Text("Eliminado por ${product.deletedBy} · " +
                        Instant.ofEpochMilli(product.deletedAt).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }) { Text("Anterior") }
            OutlinedButton(enabled = (page + 1) * 20 < count, onClick = { page++ }) { Text("Siguiente") }
        }
    }
}
