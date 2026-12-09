package es.lapreperdespensa.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Forest = Color(0xFF244C3A)
val ForestDeep = Color(0xFF183D30)
val Moss = Color(0xFF47705A)
val Cream = Color(0xFFF8F5EC)
val Paper = Color(0xFFFFFDF7)
val Sand = Color(0xFFECE5D6)
val Terracotta = Color(0xFFB9684B)
val Ink = Color(0xFF24382C)
val Muted = Color(0xFF6D796F)

private val Colors = lightColorScheme(
    primary = Forest,
    onPrimary = Paper,
    primaryContainer = Color(0xFFDCECDD),
    onPrimaryContainer = ForestDeep,
    secondary = Terracotta,
    onSecondary = Paper,
    secondaryContainer = Color(0xFFF9E7DD),
    onSecondaryContainer = Color(0xFF603C2D),
    background = Cream,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Paper,
    surfaceContainer = Paper,
    surfaceContainerHigh = Cream,
    surfaceContainerHighest = Sand,
    surfaceBright = Paper,
    surfaceDim = Sand,
    outline = Color(0xFFCACDBF),
    outlineVariant = Sand,
    error = Color(0xFFAB3D35),
)

private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 1.sp),
)

@Composable
fun PreperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, content = content)
}
