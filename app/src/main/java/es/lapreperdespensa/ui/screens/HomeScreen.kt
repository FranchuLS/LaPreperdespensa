package es.lapreperdespensa.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.lapreperdespensa.R
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.i18n.AppLocales
import es.lapreperdespensa.ui.components.LabelPill
import es.lapreperdespensa.ui.components.MainAction
import es.lapreperdespensa.ui.components.PanelShape
import es.lapreperdespensa.ui.components.SectionHeading
import es.lapreperdespensa.ui.theme.Cream
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.ForestDeep
import es.lapreperdespensa.ui.theme.Moss
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand
import es.lapreperdespensa.ui.theme.Terracotta
import java.time.LocalDate

@Composable
fun HomeScreen(repository: InventoryRepository, name: String, role: String, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    val countFlow = remember(repository) { repository.count("", "", null) }
    val count by countFlow.collectAsStateWithLifecycle(initialValue = 0)
    val alertsFlow = remember(repository) { repository.alerts(LocalDate.now()) }
    val alerts by alertsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val pending by remember(repository) { repository.pendingSyncOperationsFlow() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val conflicts by remember(repository) { repository.conflicts() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var languageDialog by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Cream).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Forest, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = Paper, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.padding(start = 11.dp).weight(1f)) {
                Text(stringResource(R.string.home_brand_label), style = MaterialTheme.typography.labelSmall, color = Forest)
                Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            LabelPill(if (role == "central") stringResource(R.string.home_role_central) else stringResource(R.string.home_role_client), color = Moss)
        }
        Box(
            Modifier.fillMaxWidth().height(205.dp).background(
                Brush.linearGradient(listOf(ForestDeep, Forest, Moss)), PanelShape,
            ),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.65f, center = Offset(size.width, 0f))
                drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.32f, center = Offset(size.width * 0.94f, size.height))
            }
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.home_greeting, name.uppercase()), style = MaterialTheme.typography.labelSmall, color = Color(0xFFD8E9D7))
                Text(stringResource(R.string.home_headline), style = MaterialTheme.typography.displaySmall, color = Paper)
                Text(stringResource(R.string.home_products_count, count), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE1E9DA))
            }
        }
        Spacer(Modifier.height(27.dp))
        SectionHeading(stringResource(R.string.home_section_today), stringResource(R.string.home_section_today_caption))
        Spacer(Modifier.height(17.dp))
        MainAction(stringResource(R.string.home_action_add), onClick = { onNavigate("add") }, icon = Icons.Rounded.Add)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionTile(stringResource(R.string.home_tile_subtract_title), stringResource(R.string.home_tile_subtract_caption), Icons.Rounded.RemoveCircleOutline, Terracotta,
                modifier = Modifier.weight(1f), onClick = { onNavigate("subtract") })
            ActionTile(stringResource(R.string.home_tile_search_title), stringResource(R.string.home_tile_search_caption), Icons.Rounded.Search, Forest,
                modifier = Modifier.weight(1f), onClick = { onNavigate("search") })
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionTile(stringResource(R.string.home_tile_browse_title), stringResource(R.string.home_tile_browse_caption), Icons.Rounded.Inventory2, Forest,
                modifier = Modifier.weight(1f), onClick = { onNavigate("browse") })
            ActionTile(stringResource(R.string.home_tile_delete_title), stringResource(R.string.home_tile_delete_caption), Icons.Rounded.DeleteOutline, Terracotta,
                modifier = Modifier.weight(1f), onClick = { onNavigate("delete") })
        }
        Spacer(Modifier.height(27.dp))
        SectionHeading(stringResource(R.string.home_section_space), stringResource(R.string.home_section_space_caption))
        Spacer(Modifier.height(12.dp))
        if (role == "client") {
            Text(stringResource(R.string.home_sync_status, pending.size, conflicts.size),
                color = if (conflicts.isEmpty()) Forest else Terracotta)
            Spacer(Modifier.height(9.dp))
        }
        UtilityRow(stringResource(R.string.home_util_alerts, alerts.size), Icons.Rounded.NotificationsActive) { onNavigate("alerts") }
        Spacer(Modifier.height(9.dp))
        UtilityRow(stringResource(R.string.home_util_history), Icons.Rounded.History) { onNavigate("history") }
        Spacer(Modifier.height(9.dp))
        UtilityRow(stringResource(R.string.home_util_members), Icons.Rounded.Group) { onNavigate("members") }
        Spacer(Modifier.height(9.dp))
        UtilityRow(stringResource(R.string.home_util_sync), Icons.Rounded.Sync) { onNavigate("sync") }
        Spacer(Modifier.height(9.dp))
        UtilityRow(stringResource(R.string.language_row), Icons.Rounded.Language) { languageDialog = true }
        Spacer(Modifier.height(9.dp))
        UtilityRow(stringResource(R.string.home_util_logout), Icons.AutoMirrored.Rounded.Logout, accent = true, onClick = onLogout)
        Spacer(Modifier.height(28.dp))
    }
    if (languageDialog) {
        val context = LocalContext.current
        val current = AppLocales.language(context)
        val options = listOf(
            AppLocales.SYSTEM to stringResource(R.string.language_system),
            "es" to stringResource(R.string.language_es),
            "en" to stringResource(R.string.language_en),
            "fr" to stringResource(R.string.language_fr),
            "de" to stringResource(R.string.language_de),
            "it" to stringResource(R.string.language_it),
            "pt" to stringResource(R.string.language_pt),
            "gl" to stringResource(R.string.language_gl),
        )
        AlertDialog(
            onDismissRequest = { languageDialog = false },
            title = { Text(stringResource(R.string.language_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { (code, label) ->
                        TextButton(onClick = {
                            AppLocales.setLanguage(context, code)
                            (context.applicationContext as? es.lapreperdespensa.PreperApp)?.let { app ->
                                app.syncCoordinator.resetLocalizedStatus()
                                // The status itself is a resource; an old exception is not.
                                app.centralRuntime.error.value = null
                            }
                            languageDialog = false
                            (context as? Activity)?.recreate()
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (code == current) stringResource(R.string.home_language_selected, label) else label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { languageDialog = false }) { Text(stringResource(R.string.language_close)) }
            },
        )
    }
}

@Composable
private fun ActionTile(
    title: String, caption: String, icon: ImageVector, tint: Color,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Card(
        onClick = onClick, modifier = modifier.height(158.dp), shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = Paper),
        border = BorderStroke(1.dp, Sand),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier.size(40.dp).background(tint.copy(alpha = 0.11f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(caption, style = MaterialTheme.typography.labelSmall, color = tint)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun UtilityRow(title: String, icon: ImageVector, accent: Boolean = false, onClick: () -> Unit) {
    Card(
        onClick = onClick, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Paper), border = BorderStroke(1.dp, Sand),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = if (accent) Terracotta else Forest, modifier = Modifier.size(21.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 14.dp).weight(1f))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
        }
    }
}
