package es.lapreperdespensa.ui.screens

import androidx.compose.ui.res.stringResource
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.PantryPage
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.components.SoftPanel
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.util.ExpiryLevel
import es.lapreperdespensa.util.ExpiryWindow
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun AlertsScreen(repository: InventoryRepository, onHome: () -> Unit) {
    val today = remember { LocalDate.now() }
    val flow = remember(repository, today) { repository.alerts(today) }
    val batches by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val levels = listOf(ExpiryLevel.PURPLE, ExpiryLevel.RED, ExpiryLevel.ORANGE, ExpiryLevel.YELLOW)

    PantryPage(stringResource(R.string.alerts_title), stringResource(R.string.alerts_subtitle), onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeading(stringResource(R.string.alerts_section_title), stringResource(R.string.alerts_section_caption))
            if (batches.isEmpty()) {
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(stringResource(R.string.alerts_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.alerts_empty_body), color = Muted)
                    }
                }
            }
            levels.forEach { level ->
                val group = batches.filter { ExpiryWindow.level(LocalDate.parse(it.expiresOn), today) == level }
                if (group.isNotEmpty()) {
                    val (title, tint, background) = level.appearance()
                    Text(stringResource(R.string.alerts_level_count, title, group.size), style = MaterialTheme.typography.labelSmall, color = tint)
                    group.forEach { batch ->
                        SoftPanel(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(batch.productName, style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.alerts_batch_line, batch.quantity, batch.expiresOn),
                                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                                }
                                val remaining = ChronoUnit.DAYS.between(today, LocalDate.parse(batch.expiresOn))
                                LabelPill(if (remaining == 0L) stringResource(R.string.alerts_remaining_today) else stringResource(R.string.alerts_remaining_days, remaining), tint, background)
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.alerts_footer),
                style = MaterialTheme.typography.bodyMedium, color = Muted,
            )
        }
    }
}

@Composable
private fun ExpiryLevel.appearance(): Triple<String, Color, Color> = when (this) {
    ExpiryLevel.YELLOW -> Triple(stringResource(R.string.alerts_level_yellow), Color(0xFF795600), Color(0xFFFFEDB1))
    ExpiryLevel.ORANGE -> Triple(stringResource(R.string.alerts_level_orange), Color(0xFF995022), Color(0xFFFFE0C8))
    ExpiryLevel.RED -> Triple(stringResource(R.string.alerts_level_red), Color(0xFFA6322D), Color(0xFFF9DEDA))
    ExpiryLevel.PURPLE -> Triple(stringResource(R.string.alerts_level_purple), Color(0xFF71418B), Color(0xFFEEDFF6))
}
