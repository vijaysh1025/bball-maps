package dev.bballmaps.presentation.common

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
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

private val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "Thu, Dec 18 · 7:30 PM" in the phone's time zone, from an ISO-8601 instant. Falls back to [fallback]. */
fun tipOffLabel(isoInstant: String, fallback: String = isoInstant): String = runCatching {
    val t = Instant.parse(isoInstant).toLocalDateTime(TimeZone.currentSystemDefault())
    val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
    val ampm = if (t.hour < 12) "AM" else "PM"
    "${weekdays[t.dayOfWeek.ordinal]}, ${months[t.monthNumber - 1]} ${t.dayOfMonth} · $h12:${t.minute.toString().padStart(2, '0')} $ampm"
}.getOrDefault(fallback)

/** "Dec 18, 3:05 PM" for when something happened, in the phone's time zone. */
fun momentLabel(isoInstant: String?): String = isoInstant?.let {
    runCatching {
        val t = Instant.parse(it).toLocalDateTime(TimeZone.currentSystemDefault())
        val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
        "${months[t.monthNumber - 1]} ${t.dayOfMonth}, $h12:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "AM" else "PM"}"
    }.getOrDefault(it)
} ?: ""
