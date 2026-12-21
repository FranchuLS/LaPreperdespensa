package es.lapreperdespensa.ui.components

import androidx.compose.ui.res.stringResource
import es.lapreperdespensa.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import es.lapreperdespensa.ui.theme.Cream
import es.lapreperdespensa.ui.theme.Forest
import es.lapreperdespensa.ui.theme.Muted
import es.lapreperdespensa.ui.theme.Paper
import es.lapreperdespensa.ui.theme.Sand

val PanelShape = RoundedCornerShape(24.dp)
val FieldShape = RoundedCornerShape(18.dp)

@Composable
fun PantryPage(title: String, subtitle: String, onHome: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Cream).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, top = 14.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onHome, modifier = Modifier.background(Paper, CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_back_to_menu), tint = Forest)
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(subtitle.uppercase(), style = MaterialTheme.typography.labelSmall, color = Muted)
                Text(title, style = MaterialTheme.typography.headlineSmall)
            }
        }
        content()
    }
}

@Composable
fun SectionHeading(title: String, caption: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (caption != null) Text(caption, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}

@Composable
fun LabelPill(text: String, color: Color = Forest, background: Color = Color(0xFFE1EDE2)) {
    Box(Modifier.background(background, CircleShape).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
fun SoftPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        shape = PanelShape,
        colors = CardDefaults.cardColors(containerColor = Paper),
        border = BorderStroke(1.dp, Sand),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Box(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun MainAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun PantryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Color(0xFFDFEBDE),
            selectedLabelColor = Forest,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = Sand, selectedBorderColor = Color(0xFFDFEBDE),
        ),
    )
}
