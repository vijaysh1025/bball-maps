package dev.bballmaps.presentation.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.GameSummary

/** "Break down a game": the target's latest games. Tapping one opens the single-game screen. */
@Composable
fun RecentGames(games: List<GameSummary>, onOpenGame: (String) -> Unit) {
    if (games.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    Text("Break down a game", fontWeight = FontWeight.SemiBold)
    Text("Play-by-play with an animated shot chart", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        games.forEach { f ->
            val away = f.awayTeam
            val home = f.homeTeam
            Row(
                Modifier.fillMaxWidth().clickable { onOpenGame(f.id) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(f.date, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
                Text(
                    "${away?.abbreviation ?: "?"} ${f.awayScore ?: ""} @ ${home?.abbreviation ?: "?"} ${f.homeScore ?: ""}",
                    fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1.4f),
                )
                Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
