package dev.bballmaps.presentation.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.domain.model.Team
import dev.bballmaps.presentation.common.ErrorRetry
import dev.bballmaps.presentation.common.GameRowItem
import dev.bballmaps.presentation.common.Loading
import dev.bballmaps.presentation.common.NextGameCard
import dev.bballmaps.presentation.common.Panel
import dev.bballmaps.presentation.common.PlayerAvatar
import dev.bballmaps.presentation.common.SectionTitle
import dev.bballmaps.presentation.common.pct
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The player's home: the next game and its opponent, and the coach's plan once it is submitted. */
@Composable
fun PlayerHomeScreen(
    link: AccountLink,
    season: Int,
    onScout: (Team) -> Unit,
    onOpenPlan: (String) -> Unit,
    onExplore: () -> Unit,
    onSignOut: () -> Unit,
) {
    val teamId = link.team?.id ?: return
    val vm = koinViewModel<PlayerHomeViewModel>(key = "player-home-$teamId-$season") { parametersOf(PlayerHomeArgs(teamId, season)) }
    val state by vm.state.collectAsState()
    // fresh each time it shows: the coach may have submitted the plan meanwhile
    LaunchedEffect(Unit) { vm.load() }
    val next = state.nextGame
    val opponent = next?.opponentOf(teamId)

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExplore) { Text("Explore league") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSignOut) { Text("Sign out") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerAvatar(link.player, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(link.displayName, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(link.team?.displayName.orEmpty(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            state.loading && next == null -> Loading()
            state.error != null && next == null -> ErrorRetry(state.error!!, vm::load)
            next == null -> Text("No upcoming games found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val plan = state.plan
                NextGameCard(next, teamId, footer = if (plan != null) "Your game plan is ready" else null) {
                    if (plan != null) onOpenPlan(next.id) else opponent?.let(onScout)
                }
                Spacer(Modifier.height(12.dp))
                if (plan != null) {
                    Button(onClick = { onOpenPlan(next.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(plan.myAssignment?.primaryOpponent?.let { "Your plan: you're on ${it.fullName}" } ?: "Open your game plan")
                    }
                } else {
                    Text("Your coach hasn't sent a plan for this game yet.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                opponent?.let { team ->
                    SectionTitle("${team.shortName}: last 10 games", "Field goals only; tap Scout for the full chart and play-by-play")
                    state.opponentRecent?.let { RecentForm(it) }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { onScout(team) }, modifier = Modifier.fillMaxWidth()) { Text("Scout the ${team.shortName}") }
                }
                if (state.games.size > 1) {
                    SectionTitle("Later")
                    state.games.drop(1).forEach { g ->
                        GameRowItem(g, teamId) { g.opponentOf(teamId)?.let(onScout) }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** Shooting at a glance, and the zones where they beat the league by the most. */
@Composable
private fun RecentForm(chart: ShotChart) {
    val t = chart.totals
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat(if (t.attempts == 0) "–" else pct(t.fgPct), "FG%")
            Stat(if (t.threeAttempts == 0) "–" else pct(t.fg3Pct), "3P%")
            Stat(if (t.attempts == 0) "–" else pct(t.efgPct), "eFG%")
            Stat(if (chart.games == 0) "–" else "${t.attempts / chart.games}", "FGA/game")
        }
        val hot = chart.zones
            .filter { it.zone != ShotZone.BACKCOURT && it.attempts >= 10 }
            .sortedByDescending { it.fgPct - (chart.leagueFgPct[it.zone] ?: 0.0) }
            .take(2)
        if (hot.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Hottest: " + hot.joinToString { "${it.zone.label} ${pct(it.fgPct)}" },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
