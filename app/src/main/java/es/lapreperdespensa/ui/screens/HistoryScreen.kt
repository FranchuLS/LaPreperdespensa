package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import es.lapreperdespensa.i18n.userReason
import es.lapreperdespensa.R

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
import es.lapreperdespensa.ui.components.productTypeLabel
import es.lapreperdespensa.ui.theme.Muted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(repository: InventoryRepository, onHome: () -> Unit) {
    PantryPage(stringResource(R.string.history_title), stringResource(R.string.history_subtitle), onHome) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            HistoryContent(repository)
        }
    }
}

@Composable
fun HistoryContent(repository: InventoryRepository) {
    val context = LocalContext.current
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
        SectionHeading(stringResource(R.string.history_section_title), stringResource(R.string.history_section_caption))
        Text(stringResource(R.string.history_audit_note),
            style = MaterialTheme.typography.bodyMedium, color = Muted)
        Text(stringResource(R.string.history_page_info, page + 1), style = MaterialTheme.typography.labelSmall, color = Muted)
        if (events.isEmpty()) SoftPanel(Modifier.fillMaxWidth()) { Text(stringResource(R.string.history_empty)) }
        events.forEach { event ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelPill(when (event.action) {
                        "ADD" -> stringResource(R.string.history_action_add)
                        "ADD_BATCH" -> stringResource(R.string.history_action_add_batch)
                        "SUBTRACT" -> stringResource(R.string.list_section_subtract)
                        "EDIT" -> stringResource(R.string.history_action_edit)
                        "EXPIRE" -> stringResource(R.string.history_action_expire)
                        else -> stringResource(R.string.history_action_delete)
                    })
                    if (event.id in pendingIds) {
                        Text(stringResource(R.string.history_pending), color = MaterialTheme.colorScheme.primary)
                    }
                    conflictsById[event.id]?.let {
                        Text(stringResource(R.string.history_conflict, context.userReason(it.reason)),
                            color = MaterialTheme.colorScheme.error)
                    }
                    Text(event.snapshot.substringBefore(" · "), style = MaterialTheme.typography.titleMedium)
                    val details = event.snapshot.substringAfter(" · ", "")
                    val expiry = Regex("^Caducidad: (\\d{4}-\\d{2}-\\d{2}) · (\\d+) uds\\. retiradas$").matchEntire(details)
                    val description = if (event.action == "EXPIRE" && expiry != null) {
                        stringResource(R.string.history_expired_detail, expiry.groupValues[1], expiry.groupValues[2].toInt())
                    } else {
                        val classification = details.substringAfterLast(" · ", "")
                        val kind = details.substringBeforeLast(" · ", "").substringAfterLast(" · ", "")
                        if (classification == "Reserva" || classification == "Diario") {
                            val base = details.substringBeforeLast(" · ").substringBeforeLast(" · ")
                            stringResource(R.string.history_product_detail, base, productTypeLabel(kind),
                                if (classification == "Reserva") stringResource(R.string.list_pill_reserve) else stringResource(R.string.list_pill_daily))
                        } else details
                    }
                    Text(description, style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(stringResource(R.string.history_delta_line, if (event.delta > 0) "+" else "", event.delta,
                        if (event.actorId == "system:expiry") stringResource(R.string.history_system_actor) else event.actorName),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Text(Instant.ofEpochMilli(event.occurredAt).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")),
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = page > 0, onClick = { page-- }, shape = FieldShape) { Text(stringResource(R.string.list_prev)) }
            OutlinedButton(enabled = events.size == 20, onClick = { page++ }, shape = FieldShape) { Text(stringResource(R.string.list_next)) }
        }
    }
}
