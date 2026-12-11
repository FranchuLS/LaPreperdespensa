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

    PantryPage("Alertas", "DESPENSA / CADUCIDADES", onHome) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeading("A tiempo para actuar", "Lotes que caducan en los próximos 30 días.")
            if (batches.isEmpty()) {
                SoftPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Todo al día", style = MaterialTheme.typography.titleMedium)
                        Text("No hay lotes próximos a caducar.", color = Muted)
                    }
                }
            }
            levels.forEach { level ->
                val group = batches.filter { ExpiryWindow.level(LocalDate.parse(it.expiresOn), today) == level }
                if (group.isNotEmpty()) {
                    val (title, tint, background) = level.appearance()
                    Text("$title · ${group.size} LOTES", style = MaterialTheme.typography.labelSmall, color = tint)
                    group.forEach { batch ->
                        SoftPanel(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(batch.productName, style = MaterialTheme.typography.titleMedium)
                                    Text("${batch.quantity} uds. · Caduca ${batch.expiresOn}",
                                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                                }
                                val remaining = ChronoUnit.DAYS.between(today, LocalDate.parse(batch.expiresOn))
                                LabelPill(if (remaining == 0L) "HOY" else "$remaining DÍAS", tint, background)
                            }
                        }
                    }
                }
            }
            Text(
                "Cada lote se retira del stock al día siguiente de caducar. El movimiento queda en el historial.",
                style = MaterialTheme.typography.bodyMedium, color = Muted,
            )
        }
    }
}

private fun ExpiryLevel.appearance(): Triple<String, Color, Color> = when (this) {
    ExpiryLevel.YELLOW -> Triple("AMARILLO · 30 DÍAS", Color(0xFF795600), Color(0xFFFFEDB1))
    ExpiryLevel.ORANGE -> Triple("NARANJA · 15 DÍAS", Color(0xFF995022), Color(0xFFFFE0C8))
    ExpiryLevel.RED -> Triple("ROJO · 7 DÍAS", Color(0xFFA6322D), Color(0xFFF9DEDA))
    ExpiryLevel.PURPLE -> Triple("MORADO · 2 DÍAS", Color(0xFF71418B), Color(0xFFEEDFF6))
}
