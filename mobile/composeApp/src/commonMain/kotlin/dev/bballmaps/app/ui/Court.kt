package dev.bballmaps.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.bballmaps.app.data.pct
import dev.bballmaps.app.graphql.ShotChartQuery
import kotlin.math.hypot

/** Feet. Baseline at the top, so the view looks like a broadcast camera behind the basket. */
internal const val COURT_W = 50f
internal const val COURT_H = 47f
private const val HOOP_X = 25f
private const val HOOP_Y = 5.25f
private const val THREE_R = 23.75f
private const val CORNER_Y = 14.2f

/** Where each zone's FG% badge sits, in court feet. */
private val zoneAnchors = mapOf(
    "RESTRICTED_AREA" to Offset(25f, 8.5f),
    "PAINT" to Offset(25f, 16f),
    "MIDRANGE" to Offset(9.5f, 18f),
    "LEFT_CORNER_3" to Offset(3.5f, 6f),
    "RIGHT_CORNER_3" to Offset(46.5f, 6f),
    "ABOVE_BREAK_3" to Offset(25f, 34f),
)

@Composable
fun Court(
    shots: List<ShotChartQuery.Shot>,
    zones: List<ShotChartQuery.Zone>,
    league: Map<String, Double>,
    view: ChartView,
    selectedId: String?,
    onTap: (ShotChartQuery.Shot?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val lineColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
    val missColor = colors.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val badgeStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)

    Canvas(
        modifier.fillMaxWidth().aspectRatio(COURT_W / COURT_H)
            .pointerInput(shots, view) {
                detectTapGestures { pos ->
                    if (view != ChartView.DOTS) return@detectTapGestures
                    val k = size.width / COURT_W
                    val fx = pos.x / k
                    val fy = pos.y / k
                    val nearest = shots.minByOrNull { hypot(it.x.toFloat() - fx, it.y.toFloat() - fy) }
                    onTap(nearest?.takeIf { hypot(it.x.toFloat() - fx, it.y.toFloat() - fy) < 2.5f })
                }
            },
    ) {
        val k = size.width / COURT_W
        drawRect(colors.surfaceVariant)
        drawCourtLines(k, lineColor)

        val dotAlpha = if (view == ChartView.ZONES) 0.18f else 1f
        // misses first so makes sit on top
        for (s in shots.sortedBy { it.made }) {
            val c = shotPoint(s, k)
            if (c.y > size.height) continue
            if (s.made) drawCircle(Orange.copy(alpha = 0.85f * dotAlpha), radius = k * 0.34f, center = c)
            else drawCircle(missColor.copy(alpha = 0.7f * dotAlpha), radius = k * 0.3f, center = c, style = Stroke(k * 0.1f))
        }
        if (view == ChartView.DOTS) shots.firstOrNull { it.id == selectedId }?.let { s ->
            drawCircle(colors.onSurface, radius = k * 0.9f, center = shotPoint(s, k), style = Stroke(k * 0.18f))
        }

        if (view == ChartView.ZONES) {
            for (z in zones) {
                val anchor = zoneAnchors[z.zone.rawValue] ?: continue
                val diff = z.fgPct - (league[z.zone.rawValue] ?: z.fgPct)
                val bg = when {
                    z.attempts < 5 -> Color(0xFF8A8079)
                    diff > 0.03 -> Orange
                    diff < -0.03 -> Cold
                    else -> Color(0xFF8A8079)
                }
                val layout = measurer.measure("${pct(z.fgPct)}\n${z.makes}/${z.attempts}", badgeStyle)
                val pad = k * 0.6f
                val w = layout.size.width + pad * 2
                val h = layout.size.height + pad
                val cx = (anchor.x * k).coerceIn(w / 2, size.width - w / 2)
                val topLeft = Offset(cx - w / 2, anchor.y * k - h / 2)
                drawRoundRect(bg, topLeft, Size(w, h), CornerRadius(h / 3))
                drawText(layout, topLeft = Offset(topLeft.x + pad, topLeft.y + pad / 2))
            }
        }
    }
}

/**
 * ESPN locations are whole feet, so raw dots stack on a 1-ft grid. Spread each one by up
 * to ±0.45 ft, using a hash of the shot id so the same shot always lands in the same place.
 */
internal fun jitter(id: String, salt: Int): Float {
    var h = salt * 31 + 7
    for (ch in id) h = h * 31 + ch.code
    h = h xor (h ushr 16)
    return ((h and 0xFFFF) / 65535f - 0.5f) * 0.9f
}

private fun shotPoint(s: ShotChartQuery.Shot, k: Float) =
    Offset((s.x.toFloat() + jitter(s.id, 1)) * k, (s.y.toFloat() + jitter(s.id, 2)) * k)

internal fun DrawScope.drawCourtLines(k: Float, line: Color) {
    val stroke = Stroke(width = k * 0.28f)
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    fun sz(w: Float, h: Float) = Size(w * k, h * k)

    drawRect(line, o(0f, 0f), sz(COURT_W, COURT_H), style = stroke)
    drawRect(line, o(17f, 0f), sz(16f, 19f), style = stroke)                       // key
    drawCircle(line, 6f * k, o(25f, 19f), style = stroke)                           // free-throw circle
    drawLine(line, o(22f, 4f), o(28f, 4f), k * 0.45f)                                // backboard
    drawCircle(Orange, 0.75f * k, o(HOOP_X, HOOP_Y), style = Stroke(k * 0.32f))      // rim
    drawArc(line, 0f, 180f, false, o(HOOP_X - 4f, HOOP_Y - 4f), sz(8f, 8f), style = stroke) // restricted area
    // three-point line: straight corners, then the arc between them
    drawLine(line, o(3f, 0f), o(3f, CORNER_Y), stroke.width)
    drawLine(line, o(47f, 0f), o(47f, CORNER_Y), stroke.width)
    drawArc(line, 22.14f, 135.72f, false, o(HOOP_X - THREE_R, HOOP_Y - THREE_R), sz(THREE_R * 2, THREE_R * 2), style = stroke)
    drawArc(line, 180f, 180f, false, o(19f, 41f), sz(12f, 12f), style = stroke)     // center circle
}
