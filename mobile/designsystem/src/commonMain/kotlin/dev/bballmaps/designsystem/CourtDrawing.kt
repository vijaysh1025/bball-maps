package dev.bballmaps.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

// Drawing the court: shared by the season chart and the single-game court.

/** Feet. Baseline at the top, so the view looks like a broadcast camera behind the basket. */
const val COURT_W = 50f
const val COURT_H = 47f
/** Margin around the court, in feet, so the boundary lines draw whole. */
const val COURT_PAD = 1.2f
const val VIEW_W = COURT_W + 2 * COURT_PAD
const val VIEW_H = COURT_H + 2 * COURT_PAD
private const val HOOP_X = 25f
private const val HOOP_Y = 5.25f
private const val THREE_R = 23.75f
private const val CORNER_Y = 14.2f

/**
 * ESPN locations are whole feet, so raw dots stack on a 1-ft grid. Spread each one by up
 * to ±0.45 ft, using a hash of the shot id so the same shot always lands in the same place.
 */
fun jitter(id: String, salt: Int): Float {
    var h = salt * 31 + 7
    for (ch in id) h = h * 31 + ch.code
    h = h xor (h ushr 16)
    return ((h and 0xFFFF) / 65535f - 0.5f) * 0.9f
}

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
fun DrawScope.drawCourtBackdrop(base: Color) {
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
fun DrawScope.drawGlow(color: Color, center: Offset, radius: Float, alpha: Float) {
    if (alpha <= 0f || radius <= 0f) return
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.28f * alpha), color.copy(alpha = 0.08f * alpha), Color.Transparent), center = center, radius = radius),
        radius = radius, center = center,
    )
}

/** Draws the court lines, [progress] of the way through tracing them (1 = the full court). */
fun DrawScope.drawCourtLines(k: Float, line: Color, progress: Float = 1f) {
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
        drawPath(drawn, color.copy(alpha = color.alpha * 0.03f), style = Stroke(style.width * 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(drawn, color.copy(alpha = color.alpha * 0.08f), style = Stroke(style.width * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(drawn, color, style = style)
    }
}
