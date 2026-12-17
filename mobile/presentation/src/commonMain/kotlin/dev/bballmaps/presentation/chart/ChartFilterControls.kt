package dev.bballmaps.presentation.chart

import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.bballmaps.designsystem.ActiveFilter
import dev.bballmaps.designsystem.ChoiceChips
import dev.bballmaps.designsystem.FilterBar
import dev.bballmaps.designsystem.FilterSection
import dev.bballmaps.designsystem.FilterSheet
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.ShotZone
import dev.bballmaps.presentation.common.periodChip

/**
 * Filters for the team and player season charts. [players] is the team's roster on a team chart,
 * for narrowing it to one player; empty on a player chart.
 */
@Composable
fun ChartFilterControls(filter: ChartFilter, onChange: (ChartFilter) -> Unit, players: List<Player> = emptyList()) {
    var open by remember { mutableStateOf(false) }
    val active = buildList {
        filter.playerName?.let { add(ActiveFilter(it) { onChange(filter.copy(playerId = null, playerName = null)) }) }
        filter.made?.let { add(ActiveFilter(if (it) "Makes" else "Misses") { onChange(filter.copy(made = null)) }) }
        filter.lastNGames?.let { add(ActiveFilter(if (it == 1) "Last game" else "Last $it") { onChange(filter.copy(lastNGames = null)) }) }
        filter.period?.let { add(ActiveFilter(periodChip(it)) { onChange(filter.copy(period = null)) }) }
        filter.zones.forEach { z -> add(ActiveFilter(z.label) { onChange(filter.copy(zones = filter.zones - z)) }) }
        filter.assisted?.let { add(ActiveFilter(if (it) "Assisted" else "Unassisted") { onChange(filter.copy(assisted = null)) }) }
    }
    Spacer(Modifier.height(8.dp))
    FilterBar(active, idleHint = "All shots · Season · All quarters", onOpen = { open = true })
    if (open) {
        FilterSheet(onDismiss = { open = false }, onReset = { onChange(ChartFilter()) }) {
            FilterSection("Games") {
                ChoiceChips(listOf(null to "Season", 10 to "Last 10", 5 to "Last 5", 1 to "Last game"), filter.lastNGames) {
                    onChange(filter.copy(lastNGames = it))
                }
            }
            if (players.isNotEmpty()) {
                FilterSection("Player") {
                    ChoiceChips(listOf<Pair<String?, String>>(null to "Whole team") + players.map { it.id to it.fullName }, filter.playerId) { id ->
                        onChange(filter.copy(playerId = id, playerName = players.firstOrNull { it.id == id }?.fullName))
                    }
                }
            }
            FilterSection("Result") {
                ChoiceChips(listOf(null to "All shots", true to "Makes", false to "Misses"), filter.made) { onChange(filter.copy(made = it)) }
            }
            FilterSection("Assists") {
                ChoiceChips(listOf(null to "All", true to "Assisted", false to "Unassisted"), filter.assisted) {
                    onChange(filter.copy(assisted = it))
                }
            }
            FilterSection("Zones") {
                ShotZone.entries.filter { it != ShotZone.UNKNOWN && it != ShotZone.BACKCOURT }.forEach { z ->
                    val on = z in filter.zones
                    FilterChip(
                        selected = on,
                        onClick = { onChange(filter.copy(zones = if (on) filter.zones - z else filter.zones + z)) },
                        label = { Text(if (on) "✓ ${z.label}" else z.label) },
                    )
                }
            }
            FilterSection("Quarter") {
                ChoiceChips(listOf(null to "All", 1 to "Q1", 2 to "Q2", 3 to "Q3", 4 to "Q4", 5 to "OT"), filter.period) {
                    onChange(filter.copy(period = it))
                }
            }
        }
    }
}
