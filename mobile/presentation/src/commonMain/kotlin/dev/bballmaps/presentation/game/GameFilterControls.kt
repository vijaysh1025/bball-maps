package dev.bballmaps.presentation.game

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bballmaps.designsystem.ActiveFilter
import dev.bballmaps.designsystem.ChoiceChips
import dev.bballmaps.designsystem.FilterBar
import dev.bballmaps.designsystem.FilterSection
import dev.bballmaps.designsystem.FilterSheet
import dev.bballmaps.presentation.common.periodChip
import dev.bballmaps.domain.model.GamePlayer
import dev.bballmaps.domain.model.HomeAway
import dev.bballmaps.domain.model.PlayFilter

/** Filters for the single-game screen: team, player, result, quarter, shot type. */
@Composable
fun GameFilterControls(
    filter: PlayFilter,
    players: List<GamePlayer>,
    homeTeamId: String?,
    awayAbbr: String,
    homeAbbr: String,
    onChange: (PlayFilter) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val f = filter
    val homeId = homeTeamId
    val playerName = players.firstOrNull { it.id == f.playerId }?.name
    val active = buildList {
        f.team?.let { add(ActiveFilter(if (it == HomeAway.HOME) homeAbbr else awayAbbr) { onChange(f.copy(team = null)) }) }
        playerName?.let { add(ActiveFilter(it) { onChange(f.copy(playerId = null)) }) }
        f.made?.let { add(ActiveFilter(if (it) "Makes" else "Misses") { onChange(f.copy(made = null)) }) }
        if (f.shotsOnly) add(ActiveFilter("Shots only") { onChange(f.copy(shotsOnly = false)) })
        if (f.periods.isNotEmpty()) add(ActiveFilter(f.periods.joinToString(" ") { periodChip(it) }) { onChange(f.copy(periods = emptyList())) })
        f.pointsAttempted?.let { add(ActiveFilter("${it}PT") { onChange(f.copy(pointsAttempted = null)) }) }
        if (f.zones.isNotEmpty()) add(ActiveFilter(f.zones.joinToString(", ") { it.label }) { onChange(f.copy(zones = emptyList())) })
    }
    FilterBar(active, idleHint = "Every play, both teams", onOpen = { open = true }, modifier = Modifier.padding(vertical = 6.dp))
    if (open) {
        FilterSheet(onDismiss = { open = false }, onReset = { onChange(PlayFilter()) }) {
            FilterSection("Team") {
                ChoiceChips(
                    listOf(null to "Both", HomeAway.AWAY to awayAbbr, HomeAway.HOME to homeAbbr),
                    f.team,
                ) { onChange(f.copy(team = it, playerId = null)) }
            }
            FilterSection("Result") {
                ChoiceChips(listOf(null to "All", true to "Makes", false to "Misses"), f.made) { onChange(f.copy(made = it)) }
                FilterChip(selected = f.shotsOnly, onClick = { onChange(f.copy(shotsOnly = !f.shotsOnly)) }, label = { Text("Shots only") })
            }
            FilterSection("Quarter") {
                ChoiceChips(listOf(null to "All", 1 to "Q1", 2 to "Q2", 3 to "Q3", 4 to "Q4", 5 to "OT"), f.periods.singleOrNull()) {
                    onChange(f.copy(periods = listOfNotNull(it)))
                }
            }
            FilterSection("Shot type") {
                ChoiceChips(listOf(null to "All", 2 to "2PT", 3 to "3PT"), f.pointsAttempted) { onChange(f.copy(pointsAttempted = it)) }
            }
            // players grouped by team, away first
            for ((label, teamPlayers) in players.partition { it.teamId != homeId }.toList().zip(listOf(awayAbbr, homeAbbr))
                .map { (ps, abbr) -> abbr to ps }) {
                if (teamPlayers.isEmpty()) continue
                FilterSection("$label players") {
                    teamPlayers.forEach { p ->
                        FilterChip(
                            selected = f.playerId == p.id,
                            onClick = { onChange(f.copy(playerId = if (f.playerId == p.id) null else p.id, team = null)) },
                            label = { Text(p.name) },
                        )
                    }
                }
            }
        }
    }
}
