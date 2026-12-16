package dev.bballmaps.presentation.chart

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.bballmaps.designsystem.COURT_H
import dev.bballmaps.designsystem.COURT_PAD
import dev.bballmaps.designsystem.Cold
import dev.bballmaps.designsystem.CourtLine
import dev.bballmaps.designsystem.Make
import dev.bballmaps.designsystem.Miss
import dev.bballmaps.designsystem.VIEW_H
import dev.bballmaps.designsystem.VIEW_W
import dev.bballmaps.designsystem.COURT_W
import dev.bballmaps.designsystem.drawCourtBackdrop
import dev.bballmaps.designsystem.drawCourtLines
import dev.bballmaps.designsystem.drawGlow
import dev.bballmaps.designsystem.jitter
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.Shot
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.model.ZoneSplit
import dev.bballmaps.presentation.common.OnChartExit
import dev.bballmaps.presentation.common.pct
import kotlin.math.hypot

/** Where each zone's FG% badge sits, in court feet. */
private val zoneAnchors = mapOf(
    ShotZone.RESTRICTED_AREA to Offset(25f, 8.5f),
    ShotZone.PAINT to Offset(25f, 16f),
    ShotZone.MIDRANGE to Offset(9.5f, 18f),
    ShotZone.LEFT_CORNER_3 to Offset(3.5f, 6f),
    ShotZone.RIGHT_CORNER_3 to Offset(46.5f, 6f),
    ShotZone.ABOVE_BREAK_3 to Offset(25f, 34f),
)


@Composable
fun Court(
    shots: List<Shot>,
    zones: List<ZoneSplit>,
    league: Map<ShotZone, Double>,
    view: ChartView,
    selectedId: String?,
    onTap: (Shot?) -> Unit,
    modifier: Modifier = Modifier,
    /** True while new shots load: the old ones erase right away instead of waiting for the data. */
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val lineColor = CourtLine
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
                val anchor = zoneAnchors[z.zone] ?: continue
                val diff = z.fgPct - (league[z.zone] ?: z.fgPct)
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

private fun shotPoint(s: Shot, k: Float) =
    Offset((s.x.toFloat() + jitter(s.id, 1)) * k, (s.y.toFloat() + jitter(s.id, 2)) * k)
