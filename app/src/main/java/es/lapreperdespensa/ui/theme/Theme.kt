package es.lapreperdespensa.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(primary = Color(0xFF376447), secondary = Color(0xFF775D34), surface = Color(0xFFF9F8F1))
private val Dark = darkColorScheme(primary = Color(0xFFA3D4AE), secondary = Color(0xFFE5C493))

@Composable
fun PreperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Light, content = content)
}
