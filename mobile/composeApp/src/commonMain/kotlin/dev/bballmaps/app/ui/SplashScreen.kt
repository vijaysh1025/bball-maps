package dev.bballmaps.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.graphql.TeamsQuery
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlin.time.TimeSource

/**
 * Warms the cache with the team list, then moves on. Never waits more than about
 * four seconds on the network: Home shows an error with Retry if the server is down.
 */
@Composable
fun SplashScreen(api: Api, onReady: (TeamsQuery.Data?, String?) -> Unit) {
    LaunchedEffect(Unit) {
        val started = TimeSource.Monotonic.markNow()
        val result = runCatching { withTimeout(4_000) { api.teams() } }
        val shown = started.elapsedNow().inWholeMilliseconds
        if (shown < 900) delay(900 - shown)
        onReady(result.getOrNull(), result.exceptionOrNull()?.let { it.message ?: "Couldn't load teams" })
    }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF0742F), Color(0xFFC9461A)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Basketball(Modifier.size(120.dp))
            Spacer(Modifier.height(28.dp))
            Text("Bball Maps", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
            Text("Shot charts for every team", color = Color(0xFFFFE3CF), fontSize = 15.sp)
            Spacer(Modifier.height(48.dp))
            LinearProgressIndicator(
                modifier = Modifier.width(140.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f),
            )
        }
    }
}

@Composable
private fun Basketball(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = center
        val seam = Color(0xFF3A1D0C)
        drawCircle(Color(0x33000000), r, c + Offset(r * 0.06f, r * 0.1f))
        drawCircle(Color(0xFFF7A35C), r, c)
        val stroke = Stroke(width = r * 0.06f)
        drawCircle(seam, r, c, style = stroke)
        drawLine(seam, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke.width)
        drawLine(seam, Offset(c.x, c.y - r), Offset(c.x, c.y + r), stroke.width)
        val left = Path().apply {
            moveTo(c.x - r * 0.7f, c.y - r * 0.7f)
            quadraticTo(c.x - r * 0.15f, c.y, c.x - r * 0.7f, c.y + r * 0.7f)
        }
        val right = Path().apply {
            moveTo(c.x + r * 0.7f, c.y - r * 0.7f)
            quadraticTo(c.x + r * 0.15f, c.y, c.x + r * 0.7f, c.y + r * 0.7f)
        }
        drawPath(left, seam, style = stroke)
        drawPath(right, seam, style = stroke)
        drawArc(Color.White.copy(alpha = 0.25f), 200f, 60f, false, c - Offset(r * 0.8f, r * 0.8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * 0.08f))
    }
}
