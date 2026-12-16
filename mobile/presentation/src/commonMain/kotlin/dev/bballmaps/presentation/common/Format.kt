package dev.bballmaps.presentation.common

import kotlin.math.roundToInt

fun pct(v: Double): String = "${(v * 1000).roundToInt() / 10.0}%"

/** "2027" -> "2026–27" */
fun seasonLabel(season: Int): String = "${season - 1}–${(season % 100).toString().padStart(2, '0')}"

/** Parses ESPN's hex colour (no #) into ARGB. */
fun parseHex(hex: String?): Long? =
    hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000 or it }

/** Q1..Q4, OT for 5 and up: the label on a quarter chip. */
fun periodChip(p: Int) = if (p >= 5) "OT" else "Q$p"

/** Q1..Q4, OT1, OT2...: where a play happened. */
fun periodLabel(p: Int) = if (p > 4) "OT${p - 4}" else "Q$p"
