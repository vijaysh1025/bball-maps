package dev.bballmaps.presentation.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.ScheduledGame

/** The next game, large: opponent logo and name, home or away, tip-off. */
@Composable
fun NextGameCard(game: ScheduledGame, teamId: String, label: String = "Next game", footer: String? = null, onClick: () -> Unit) {
    val opponent = game.opponentOf(teamId)
    Panel(onClick = onClick) {
        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(opponent, 64.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${if (game.isHome(teamId)) "vs" else "@"} ${opponent?.displayName ?: "TBD"}",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(tipOffLabel(game.startTime, game.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
                footer?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
            }
            Text("›", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A later game in a list. */
@Composable
fun GameRowItem(game: ScheduledGame, teamId: String, onClick: () -> Unit) {
    val opponent = game.opponentOf(teamId)
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamLogo(opponent, 32.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${if (game.isHome(teamId)) "vs" else "@"} ${opponent?.shortName ?: "TBD"}", fontWeight = FontWeight.Medium)
                Text(tipOffLabel(game.startTime, game.date), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
