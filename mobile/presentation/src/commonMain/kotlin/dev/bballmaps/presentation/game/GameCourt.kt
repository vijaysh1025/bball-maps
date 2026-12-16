package dev.bballmaps.presentation.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.bballmaps.designsystem.COURT_H
import dev.bballmaps.designsystem.COURT_PAD
import dev.bballmaps.designsystem.CourtLine
import dev.bballmaps.designsystem.VIEW_H
import dev.bballmaps.designsystem.VIEW_W
import dev.bballmaps.designsystem.drawCourtBackdrop
import dev.bballmaps.designsystem.drawCourtLines
import dev.bballmaps.designsystem.drawGlow
import dev.bballmaps.designsystem.jitter
import dev.bballmaps.presentation.common.OnChartExit
import kotlin.math.hypot
import kotlin.math.min

/** One field-goal attempt on the game court, in court feet. */
data class CourtShot(
    val playId: String,
    val x: Float,
    val y: Float,
    val made: Boolean,
    val color: Color,
)

/**
 * The single-game court. [shots] are in game order; the first [revealed] of them are on the
 * floor. When [revealed] grows (the list scrolled down) the new shots drop in one after another
 * with a bounce, and the newest one sends out a ripple. When it shrinks they fade away.
 */
@Composable
fun GameCourt(
    shots: List<CourtShot>,
    revealed: Int,
    highlightIds: Set<String>,
    selectedId: String?,
    onTap: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val lineColor = CourtLine
    val ringColor = colors.onSurface

    // 0 = not on the floor, 1 = landed. Snapshot map so the Canvas redraws as entries appear.
    val progress = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    val ripple = remember { Animatable(1f) }
    // Lines trace themselves on entry; leaving fades the shots and erases the lines.
    val lines = remember { Animatable(0f) }
    val presence = remember { Animatable(1f) }
    LaunchedEffect(Unit) { lines.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    OnChartExit(restore = {
        coroutineScope {
            launch { lines.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
            launch { presence.animateTo(1f, tween(300)) }
        }
    }) {
        coroutineScope {
            launch { presence.animateTo(0f, tween(260)) }
            launch { delay(100); lines.animateTo(0f, tween(380, easing = FastOutSlowInEasing)) }
        }
    }
    val shown = shots.take(revealed.coerceIn(0, shots.size))
    val shownIds = shown.map { it.playId }
    val latest = shown.lastOrNull()?.playId

    LaunchedEffect(shownIds) {
        // This effect restarts on every scroll step and cancels the animations it started, which can
        // leave a shot part-way. So decide from where each shot *is*, not where it was heading.
        val visible = shownIds.toSet()
        for ((id, anim) in progress.toList()) if (id !in visible && anim.value != 0f) {
            launch { anim.animateTo(0f, tween(180)) }
        }
        val arriving = shownIds.filter { id -> progress[id]?.let { it.value == 0f } ?: true }
        val step = if (arriving.isEmpty()) 0L else min(45L, 700L / arriving.size)
        for (id in shownIds) {
            val anim = progress.getOrPut(id) { Animatable(0f) }
            if (anim.value == 1f && !anim.isRunning) continue
            // new shots drop in one after another; a big jump (fling, new filter) stays under ~0.7 s
            val wait = arriving.indexOf(id).takeIf { it >= 0 }?.let { it * step } ?: 0L
            launch {
                delay(wait)
                anim.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }
    LaunchedEffect(latest) {
        if (latest == null) return@LaunchedEffect
        ripple.snapTo(0f)
        ripple.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }

    val currentShots = rememberUpdatedState(shown)
    Canvas(
        modifier.fillMaxWidth().aspectRatio(VIEW_W / VIEW_H)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val k = size.width / VIEW_W
                    val fx = pos.x / k - COURT_PAD
                    val fy = pos.y / k - COURT_PAD
                    val nearest = currentShots.value.minByOrNull { hypot(it.x - fx, it.y - fy) }
                    onTap(nearest?.takeIf { hypot(it.x - fx, it.y - fy) < 3f }?.playId)
                }
            },
    ) {
        val k = size.width / VIEW_W
        drawCourtBackdrop(colors.surfaceVariant)
        // the court sits inside a small margin, so the boundary lines and corners aren't clipped
        translate(COURT_PAD * k, COURT_PAD * k) {
        drawCourtLines(k, lineColor, lines.value)
        // shots wait for the lines to be mostly drawn, and leave before them
        val shotsAlpha = presence.value * ((lines.value - 0.5f) / 0.5f).coerceIn(0f, 1f)
        if (shotsAlpha <= 0f) return@Canvas

        val dimOthers = highlightIds.isNotEmpty()
        // draw every shot that is on the floor or still fading out; misses first so makes sit on top
        for (s in shots.sortedBy { it.made }) {
            val p = progress[s.playId]?.value ?: continue
            if (p <= 0.001f) continue
            val c = Offset((s.x + jitter(s.playId, 1)) * k, (s.y + jitter(s.playId, 2)) * k)
            if (c.y > COURT_H * k) continue
            val focus = !dimOthers || s.playId in highlightIds
            val alpha = p.coerceIn(0f, 1f) * shotsAlpha * if (focus) 1f else 0.22f
            // drops from above: big and faint, then lands at full size (spring overshoots a little)
            val scale = 1f + (1f - p) * 1.6f
            if (s.made) {
                drawGlow(s.color, c, radius = k * 0.58f * scale * 2.4f, alpha = alpha)
                drawCircle(s.color.copy(alpha = 0.9f * alpha), radius = k * 0.58f * scale, center = c)
            }
            else drawCircle(s.color.copy(alpha = 0.85f * alpha), radius = k * 0.48f * scale, center = c, style = Stroke(k * 0.2f))
            if (dimOthers && s.playId in highlightIds) {
                drawCircle(ringColor.copy(alpha = alpha), radius = k * 1.05f, center = c, style = Stroke(k * 0.18f))
            }
            if (s.playId == latest && ripple.value < 1f) {
                val r = ripple.value
                drawCircle(s.color.copy(alpha = (1f - r) * 0.8f * shotsAlpha), radius = k * (0.6f + r * 3f), center = c, style = Stroke(k * 0.22f))
            }
            if (s.playId == selectedId) {
                drawCircle(ringColor.copy(alpha = shotsAlpha), radius = k * 1.3f, center = c, style = Stroke(k * 0.26f))
            }
        }
        }
    }
}
