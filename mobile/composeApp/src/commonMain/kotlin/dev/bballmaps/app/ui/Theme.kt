package dev.bballmaps.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Orange = Color(0xFFD9531A)
val OrangeLight = Color(0xFFFF7D42)
val Wood = Color(0xFFF5E6CF)
val WoodDark = Color(0xFF2A2118)
val Teal = Color(0xFF0F5F69)
val Cold = Color(0xFF3B7DD8)

private val light = lightColorScheme(
    primary = Orange,
    onPrimary = Color.White,
    secondary = Teal,
    secondaryContainer = Color(0xFFFBD9C6),
    onSecondaryContainer = Color(0xFF3A1D0C),
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Wood,
    onSurfaceVariant = Color(0xFF655B52),
    outline = Color(0xFFDCCFBE),
    onBackground = Color(0xFF17130F),
    onSurface = Color(0xFF17130F),
)

private val dark = darkColorScheme(
    primary = OrangeLight,
    onPrimary = Color.Black,
    secondary = Color(0xFF63C3CC),
    secondaryContainer = Color(0xFF5A2A12),
    onSecondaryContainer = Color(0xFFFFE3CF),
    background = Color(0xFF131110),
    surface = Color(0xFF1B1815),
    surfaceVariant = WoodDark,
    onSurfaceVariant = Color(0xFFA99F95),
    outline = Color(0xFF3B332B),
    onBackground = Color(0xFFF2ECE5),
    onSurface = Color(0xFFF2ECE5),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
