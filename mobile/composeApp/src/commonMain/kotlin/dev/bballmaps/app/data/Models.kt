package dev.bballmaps.app.data

import kotlin.math.roundToInt

enum class TargetKind { TEAM, PLAYER }

/** What the shot chart is about: picked on the home screen. */
data class ChartTarget(
    val kind: TargetKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    val colorHex: String?,
)

fun pct(v: Double): String = "${(v * 1000).roundToInt() / 10.0}%"

/** "2027" -> "2026–27" */
fun seasonLabel(season: Int): String = "${season - 1}–${(season % 100).toString().padStart(2, '0')}"

fun zoneLabel(zone: String): String = when (zone) {
    "RESTRICTED_AREA" -> "Restricted area"
    "PAINT" -> "Paint (non-RA)"
    "MIDRANGE" -> "Midrange"
    "LEFT_CORNER_3" -> "Left corner 3"
    "RIGHT_CORNER_3" -> "Right corner 3"
    "ABOVE_BREAK_3" -> "Above the break 3"
    "BACKCOURT" -> "Backcourt"
    else -> zone
}

/** Parses ESPN's hex colour (no #) into ARGB. */
fun parseHex(hex: String?): Long? =
    hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it }
