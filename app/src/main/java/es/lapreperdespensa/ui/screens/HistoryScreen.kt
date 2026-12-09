package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
fun HistoryScreen(repository: InventoryRepository, onHome: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HistoryContent(repository)
        OutlinedButton(onClick = onHome) { Text("Volver al menú") }
    }
}

@Composable
fun HistoryContent(repository: InventoryRepository) {
    var page by remember { mutableIntStateOf(0) }
    val flow = remember(page) { repository.events(page) }
    val events by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Historial", style = MaterialTheme.typography.headlineSmall)
        Text("Altas, salidas y productos eliminados · página ${page + 1}")
        events.forEach { event ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${event.action} · ${event.snapshot}", style = MaterialTheme.typography.titleSmall)
                    Text("Cambio ${event.delta} · ${event.actorName}")
                    Text(Instant.ofEpochMilli(event.occurredAt).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }) { Text("Anterior") }
            OutlinedButton(enabled = events.size == 20, onClick = { page++ }) { Text("Siguiente") }
        }
    }
}
