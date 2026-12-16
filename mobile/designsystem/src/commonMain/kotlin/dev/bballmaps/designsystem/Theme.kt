package dev.bballmaps.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Court lines: a bright pale steel so they read clearly on the navy floor. */
val CourtLine = Color(0xFFC3D4E4)

/** Made shots, and zones hotter than the league. Spring green. */
val Make = Color(0xFF4ADE80)
/** Missed shots on the team chart: a grey-blue that sits back on the navy court. */
val Miss = Color(0xFF7487A3)
/** Zones colder than the league. */
val Cold = Color(0xFF7FA7D9)
/** The rim, the one bit of basketball orange left on the court. */
val Rim = Color(0xFFFF8A3D)
/** Team colors on the game breakdown, kept apart from the navy court and from each other. */
val HomeTeam = Color(0xFFFFB547)
val AwayTeam = Color(0xFF7CC4FF)

private val Steel = Color(0xFF9DB4C8)
private val Navy = Color(0xFF0B1220)

// Midnight Navy: deep blue-grey surfaces, a navy court with pale steel lines, spring-green makes.
private val dark = darkColorScheme(
    primary = Make,
    onPrimary = Navy,
    primaryContainer = Color(0xFF26354D),
    onPrimaryContainer = Color(0xFFDCE7F2),
    secondary = Make,
    onSecondary = Navy,
    // selected chips, tabs and the Filters button: a deep green so the choice is obvious on navy
    secondaryContainer = Color(0xFF1F4D35),
    onSecondaryContainer = Color(0xFFC4F5D5),
    tertiary = Color(0xFF8FB8F0),
    background = Navy,
    onBackground = Color(0xFFE8EEF5),
    surface = Color(0xFF141C2B),
    onSurface = Color(0xFFE8EEF5),
    surfaceVariant = Color(0xFF1A2436),
    onSurfaceVariant = Steel,
    surfaceContainerLowest = Navy,
    surfaceContainerLow = Color(0xFF111827),
    surfaceContainer = Color(0xFF141C2B),
    surfaceContainerHigh = Color(0xFF1B2537),
    surfaceContainerHighest = Color(0xFF232F44),
    outline = Color(0xFF34435A),
    outlineVariant = Color(0xFF253247),
    error = Color(0xFFFF8A7A),
)

/** The app is always dark, whatever the phone's setting. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = dark, content = content)
}
