package es.lapreperdespensa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Muted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(repository: InventoryRepository, onHome: () -> Unit) {
    PantryPage("Historial", "DESPENSA / ACTIVIDAD", onHome) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            HistoryContent(repository)
        }
    }
}

@Composable
fun HistoryContent(repository: InventoryRepository) {
    var page by remember { mutableIntStateOf(0) }
    val flow = remember(page) { repository.events(page) }
    val events by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val pending by remember(repository) { repository.pendingSyncOperationsFlow() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val conflicts by remember(repository) { repository.conflicts() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingIds = pending.map { it.id }.toSet()
    val conflictsById = conflicts.associateBy { it.operationId }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Cada cambio cuenta", "Movimientos de los últimos dos meses.")
        Text("Los eventos anteriores se conservan para auditoría, pero no se muestran aquí.",
            style = MaterialTheme.typography.bodyMedium, color = Muted)
        Text("MOVIMIENTOS · PÁGINA ${page + 1}", style = MaterialTheme.typography.labelSmall, color = Muted)
        if (events.isEmpty()) SoftPanel(Modifier.fillMaxWidth()) { Text("Aún no hay movimientos registrados.") }
        events.forEach { event ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelPill(when (event.action) {
                        "ADD" -> "NUEVA ENTRADA"
                        "ADD_BATCH" -> "REPOSICIÓN"
                        "SUBTRACT" -> "SALIDA"
                        "EDIT" -> "EDICIÓN"
                        "EXPIRE" -> "CADUCADO"
                        else -> "ELIMINADO"
                    })
                    if (event.id in pendingIds) {
                        Text("PENDIENTE DE CONFIRMACIÓN DEL CENTRAL", color = MaterialTheme.colorScheme.primary)
                    }
                    conflictsById[event.id]?.let {
                        Text("CONFLICTO · ${it.reason}. Este movimiento no se aplicó en el central.",
                            color = MaterialTheme.colorScheme.error)
                    }
                    Text(event.snapshot.substringBefore(" · "), style = MaterialTheme.typography.titleMedium)
                    Text(event.snapshot.substringAfter(" · ", ""), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text("${if (event.delta > 0) "+" else ""}${event.delta} uds. · ${event.actorName}",
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(Instant.ofEpochMilli(event.occurredAt).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }, shape = FieldShape) { Text("Anterior") }
            OutlinedButton(enabled = events.size == 20, onClick = { page++ }, shape = FieldShape) { Text("Siguiente") }
        }
    }
}
