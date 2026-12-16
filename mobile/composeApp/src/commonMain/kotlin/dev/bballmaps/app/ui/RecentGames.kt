package dev.bballmaps.app.ui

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.data.TargetKind
import dev.bballmaps.app.graphql.GamesQuery

/** "Break down a game": the target's latest games. Tapping one opens the single-game screen. */
@Composable
fun RecentGames(api: Api, target: ChartTarget, season: Int, onOpenGame: (String) -> Unit) {
    var games by remember(target, season) { mutableStateOf<List<GamesQuery.Game>?>(null) }
    LaunchedEffect(target, season) {
        games = runCatching {
            api.games(
                season,
                teamId = target.id.takeIf { target.kind == TargetKind.TEAM },
                playerId = target.id.takeIf { target.kind == TargetKind.PLAYER },
            )
        }.getOrElse { emptyList() }
    }
    val list = games ?: return
    if (list.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    Text("Break down a game", fontWeight = FontWeight.SemiBold)
    Text("Play-by-play with an animated shot chart", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        list.forEach { g ->
            val f = g.gameFields
            val away = f.awayTeam?.teamFields
            val home = f.homeTeam?.teamFields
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
