package dev.bballmaps.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.translate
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
/** Margin around the court, in feet, so the boundary lines draw whole. */
internal const val COURT_PAD = 1.2f
internal const val VIEW_W = COURT_W + 2 * COURT_PAD
internal const val VIEW_H = COURT_H + 2 * COURT_PAD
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
    /** True while new shots load: the old ones erase right away instead of waiting for the data. */
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val lineColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
    val missColor = Miss
    val measurer = rememberTextMeasurer()
    val badgeStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)

    // Entry: the lines trace themselves, then shots sweep out from the rim. A new set of shots
    // (filters changed) first erases the old ones back toward the rim. Leaving erases everything.
    val lines = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(shots) }
    LaunchedEffect(Unit) { lines.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    LaunchedEffect(shots) {
        if (shown !== shots) {
            if (reveal.value > 0f && shown.isNotEmpty()) reveal.animateTo(0f, tween(260, easing = LinearEasing))
            shown = shots
        }
        if (shots.isNotEmpty()) {
            if (lines.value < 0.4f) delay(250)
            reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    val latestShots by rememberUpdatedState(shots)
    LaunchedEffect(loading) {
        if (loading) {
            if (shown.isNotEmpty() && reveal.value > 0f) reveal.animateTo(0f, tween(260, easing = LinearEasing))
        } else {
            // the load can bring back the very same list, which doesn't restart the effect above: redraw it
            delay(50)
            if (reveal.value == 0f && !reveal.isRunning && shown === latestShots && shown.isNotEmpty()) {
                reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            }
        }
    }
    OnChartExit(restore = {
        // the screen stayed (an Ask answer that only changed filters): draw everything back
        coroutineScope {
            launch { lines.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
            launch {
                delay(250)
                if (latestShots.isNotEmpty()) reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            }
        }
    }) {
        coroutineScope {
            launch { reveal.animateTo(0f, tween(300, easing = LinearEasing)) }
            launch { delay(120); lines.animateTo(0f, tween(380, easing = FastOutSlowInEasing)) }
        }
    }

    Canvas(
        modifier.fillMaxWidth().aspectRatio(VIEW_W / VIEW_H)
            .pointerInput(shots, view) {
                detectTapGestures { pos ->
                    if (view != ChartView.DOTS) return@detectTapGestures
                    val k = size.width / VIEW_W
                    val fx = pos.x / k - COURT_PAD
                    val fy = pos.y / k - COURT_PAD
                    val nearest = shots.minByOrNull { hypot(it.x.toFloat() - fx, it.y.toFloat() - fy) }
                    onTap(nearest?.takeIf { hypot(it.x.toFloat() - fx, it.y.toFloat() - fy) < 2.5f })
                }
            },
    ) {
        val k = size.width / VIEW_W
        drawCourtBackdrop(colors.surfaceVariant)
        // the court sits inside a small margin, so the boundary lines and corners aren't clipped
        translate(COURT_PAD * k, COURT_PAD * k) {
        drawCourtLines(k, lineColor, lines.value)

        val dotAlpha = if (view == ChartView.ZONES) 0.18f else 1f
        val p = reveal.value
        // misses first so makes sit on top
        for (s in shown.sortedBy { it.made }) {
            val c = shotPoint(s, k)
            if (c.y > COURT_H * k) continue
            // near the rim first, out to the arc and beyond last; erasing runs the other way
            val d = (hypot(s.x.toFloat() - 25f, s.y.toFloat() - 5.25f) / 30f).coerceIn(0f, 1f)
            val t = ((p - d * 0.6f) / 0.4f).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val r = 0.4f + 0.6f * t
            if (s.made) {
                drawGlow(Make, c, radius = k * 0.34f * r * 2.6f, alpha = dotAlpha * t)
                drawCircle(Make.copy(alpha = 0.85f * dotAlpha * t), radius = k * 0.34f * r, center = c)
            }
            else drawCircle(missColor.copy(alpha = 0.7f * dotAlpha * t), radius = k * 0.3f * r, center = c, style = Stroke(k * 0.1f))
        }
        if (view == ChartView.DOTS && p > 0.99f) shown.firstOrNull { it.id == selectedId }?.let { s ->
            drawCircle(colors.onSurface, radius = k * 0.9f, center = shotPoint(s, k), style = Stroke(k * 0.18f))
        }

        if (view == ChartView.ZONES) {
            for (z in zones) {
                val anchor = zoneAnchors[z.zone.rawValue] ?: continue
                val diff = z.fgPct - (league[z.zone.rawValue] ?: z.fgPct)
                val bg = when {
                    z.attempts < 5 -> Color(0xFF5E6E85)
                    diff > 0.03 -> Make
                    diff < -0.03 -> Cold
                    else -> Color(0xFF5E6E85)
                }
                val layout = measurer.measure("${pct(z.fgPct)}\n${z.makes}/${z.attempts}", badgeStyle)
                val pad = k * 0.6f
                val w = layout.size.width + pad * 2
                val h = layout.size.height + pad
                val cx = (anchor.x * k).coerceIn(w / 2, COURT_W * k - w / 2)
                val topLeft = Offset(cx - w / 2, anchor.y * k - h / 2)
                drawRoundRect(bg.copy(alpha = p), topLeft, Size(w, h), CornerRadius(h / 3))
                drawText(layout, topLeft = Offset(topLeft.x + pad, topLeft.y + pad / 2), alpha = p)
            }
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

/**
 * The court markings as separate strokes, in the order they are drawn in. Each is traced from its
 * start, so [progress] 0..1 "draws" the court and running it backwards erases it.
 */
private fun courtStrokes(k: Float): List<Pair<Path, Boolean>> {
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    fun oval(cx: Float, cy: Float, r: Float) = Rect(o(cx - r, cy - r), Size(2 * r * k, 2 * r * k))
    fun line(vararg xy: Float) = Path().apply { moveTo(xy[0] * k, xy[1] * k); for (i in 2 until xy.size step 2) lineTo(xy[i] * k, xy[i + 1] * k) }
    val out = mutableListOf<Pair<Path, Boolean>>() // path, is rim
    out += Path().apply { addArc(oval(HOOP_X, HOOP_Y, 0.75f), -90f, 359.9f) } to true                 // rim
    out += line(22f, 4f, 28f, 4f) to false                                                       // backboard
    out += Path().apply { addArc(oval(HOOP_X, HOOP_Y, 4f), 0f, 180f) } to false                        // restricted area
    out += line(17f, 0f, 17f, 19f, 33f, 19f, 33f, 0f) to false                            // key
    out += Path().apply { addArc(oval(25f, 19f, 6f), 180f, 359.9f) } to false                         // free-throw circle
    out += line(3f, 0f, 3f, CORNER_Y) to false                                                   // left corner
    out += line(47f, 0f, 47f, CORNER_Y) to false                                                 // right corner
    out += Path().apply { addArc(oval(HOOP_X, HOOP_Y, THREE_R), 157.86f, -135.72f) } to false          // arc, left to right
    out += Path().apply { addArc(oval(25f, 47f, 6f), 180f, 180f) } to false                            // center circle
    // boundary: a closed rectangle so all four corners join square (an open path left one rounded)
    out += Path().apply { addRect(Rect(Offset.Zero, Size(COURT_W * k, COURT_H * k))) } to false
    return out
}

/**
 * No box behind the court: a soft pool of [base] that is strongest in the middle and fades
 * out before the edges, so the chart floats on the page.
 */
internal fun DrawScope.drawCourtBackdrop(base: Color) {
    drawRect(
        Brush.radialGradient(
            0f to base.copy(alpha = 0.7f),
            0.45f to base.copy(alpha = 0.45f),
            0.75f to base.copy(alpha = 0.06f),
            1f to Color.Transparent,
            center = Offset(size.width / 2, size.height / 2),
            radius = size.width * 0.62f,
        ),
    )
}

/** A soft halo of [color] behind a shot, fading to nothing at [radius]. */
internal fun DrawScope.drawGlow(color: Color, center: Offset, radius: Float, alpha: Float) {
    if (alpha <= 0f || radius <= 0f) return
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.42f * alpha), color.copy(alpha = 0.12f * alpha), Color.Transparent), center = center, radius = radius),
        radius = radius, center = center,
    )
}

/** Draws the court lines, [progress] of the way through tracing them (1 = the full court). */
internal fun DrawScope.drawCourtLines(k: Float, line: Color, progress: Float = 1f) {
    if (progress <= 0f) return
    val stroke = Stroke(width = k * 0.42f, cap = StrokeCap.Round, join = StrokeJoin.Miter)
    val strokes = courtStrokes(k)
    val measure = PathMeasure()
    strokes.forEachIndexed { i, (path, rim) ->
        // each stroke starts a little after the one before, so the court builds up rather than all at once
        val start = i * 0.05f
        val local = ((progress - start) / (1f - 0.05f * (strokes.size - 1))).coerceIn(0f, 1f)
        if (local <= 0f) return@forEachIndexed
        val style = if (rim) Stroke(k * 0.45f, cap = StrokeCap.Round) else stroke
        val color = if (rim) Rim else line
        val drawn = if (local >= 1f) path else Path().also { seg ->
            measure.setPath(path, false)
            measure.getSegment(0f, measure.length * local, seg, true)
        }
        // glow: two wide, faint passes under the line
        drawPath(drawn, color.copy(alpha = color.alpha * 0.10f), style = Stroke(style.width * 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(drawn, color.copy(alpha = color.alpha * 0.22f), style = Stroke(style.width * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(drawn, color, style = style)
    }
}
