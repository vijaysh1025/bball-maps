package dev.bballmaps.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Orange = Color(0xFFD9531A)
val OrangeLight = Color(0xFFFF7D42)
val Wood = Color(0xFFF5E6CF)
val WoodDark = Color(0xFF2A2118)
val Teal = Color(0xFF0F5F69)
val Cold = Color(0xFF3B7DD8)

// Arena at night: near-black surfaces, a dark hardwood court, and bright orange for makes.
private val dark = darkColorScheme(
    primary = OrangeLight,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF5A2A12),
    onPrimaryContainer = Color(0xFFFFE3CF),
    secondary = Color(0xFF63C3CC),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF3A2416),
    onSecondaryContainer = Color(0xFFFFE3CF),
    tertiary = Color(0xFF8FB8F0),
    background = Color(0xFF0D0E10),
    onBackground = Color(0xFFF2ECE5),
    surface = Color(0xFF15171A),
    onSurface = Color(0xFFF2ECE5),
    surfaceVariant = WoodDark,
    onSurfaceVariant = Color(0xFFB3A99F),
    surfaceContainerLowest = Color(0xFF0D0E10),
    surfaceContainerLow = Color(0xFF15171A),
    surfaceContainer = Color(0xFF1B1D21),
    surfaceContainerHigh = Color(0xFF222429),
    surfaceContainerHighest = Color(0xFF2A2D32),
    outline = Color(0xFF3B352F),
    outlineVariant = Color(0xFF2C2824),
    error = Color(0xFFFF8A7A),
)

/** The app is always dark, whatever the phone's setting. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = dark, content = content)
}
