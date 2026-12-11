package dev.bballmaps.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A filter that is on, shown as a removable chip next to the Filters button. */
data class ActiveFilter(val label: String, val onRemove: () -> Unit)

/**
 * One row instead of rows of chips: a Filters button that opens a bottom sheet, followed by the
 * filters that are on, each removable with a tap.
 */
@Composable
fun FilterBar(active: List<ActiveFilter>, idleHint: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(onClick = onOpen) {
            Text(if (active.isEmpty()) "☰  Filters" else "☰  Filters · ${active.size}")
        }
        if (active.isEmpty()) {
            Text(idleHint, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            active.forEach { f -> InputChip(selected = true, onClick = f.onRemove, label = { Text("${f.label}  ✕") }) }
        }
    }
}

/** The sheet the Filters button opens. Changes apply as you tap; Done just closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(onDismiss: () -> Unit, onReset: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onReset) { Text("Reset") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSection(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(14.dp))
    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** A single-choice group of chips. */
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    options.forEach { (v, label) ->
        FilterChip(selected = selected == v, onClick = { onSelect(v) }, label = { Text(if (selected == v) "✓ $label" else label) })
    }
}

private fun periodName(p: Int) = if (p >= 5) "OT" else "Q$p"

/** Filters for the team and player season charts. */
@Composable
fun ChartFilterControls(filter: ChartFilter, onChange: (ChartFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val active = buildList {
        filter.made?.let { add(ActiveFilter(if (it) "Makes" else "Misses") { onChange(filter.copy(made = null)) }) }
        filter.lastNGames?.let { add(ActiveFilter("Last $it") { onChange(filter.copy(lastNGames = null)) }) }
        filter.period?.let { add(ActiveFilter(periodName(it)) { onChange(filter.copy(period = null)) }) }
    }
    Spacer(Modifier.height(8.dp))
    FilterBar(active, idleHint = "All shots · Season · All quarters", onOpen = { open = true })
    if (open) {
        FilterSheet(onDismiss = { open = false }, onReset = { onChange(ChartFilter()) }) {
            FilterSection("Result") {
                ChoiceChips(listOf(null to "All shots", true to "Makes", false to "Misses"), filter.made) { onChange(filter.copy(made = it)) }
            }
            FilterSection("Games") {
                ChoiceChips(listOf(null to "Season", 10 to "Last 10", 5 to "Last 5"), filter.lastNGames) { onChange(filter.copy(lastNGames = it)) }
            }
            FilterSection("Quarter") {
                ChoiceChips(listOf(null to "All", 1 to "Q1", 2 to "Q2", 3 to "Q3", 4 to "Q4", 5 to "OT"), filter.period) {
                    onChange(filter.copy(period = it))
                }
            }
        }
    }
}

/** Filters for the single-game screen: team, player, result, quarter, shot type. */
@Composable
fun GameFilterControls(state: GameUiState, awayAbbr: String, homeAbbr: String, onChange: (PlayFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val f = state.filter
    val homeId = state.game?.gameFields?.homeTeam?.teamFields?.id
    val playerName = state.players.firstOrNull { it.id == f.playerId }?.name
    val active = buildList {
        f.team?.let { add(ActiveFilter(if (it.rawValue == "HOME") homeAbbr else awayAbbr) { onChange(f.copy(team = null)) }) }
        playerName?.let { add(ActiveFilter(it) { onChange(f.copy(playerId = null)) }) }
        f.made?.let { add(ActiveFilter(if (it) "Makes" else "Misses") { onChange(f.copy(made = null)) }) }
        if (f.shotsOnly) add(ActiveFilter("Shots only") { onChange(f.copy(shotsOnly = false)) })
        if (f.periods.isNotEmpty()) add(ActiveFilter(f.periods.joinToString(" ") { periodName(it) }) { onChange(f.copy(periods = emptyList())) })
        f.pointsAttempted?.let { add(ActiveFilter("${it}PT") { onChange(f.copy(pointsAttempted = null)) }) }
        if (f.zones.isNotEmpty()) add(ActiveFilter(f.zones.joinToString(", ") { dev.bballmaps.app.data.zoneLabel(it) }) { onChange(f.copy(zones = emptyList())) })
    }
    FilterBar(active, idleHint = "Every play, both teams", onOpen = { open = true }, modifier = Modifier.padding(vertical = 6.dp))
    if (open) {
        FilterSheet(onDismiss = { open = false }, onReset = { onChange(PlayFilter()) }) {
            FilterSection("Team") {
                ChoiceChips(
                    listOf(null to "Both", dev.bballmaps.app.graphql.type.HomeAway.AWAY to awayAbbr, dev.bballmaps.app.graphql.type.HomeAway.HOME to homeAbbr),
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
            for ((label, teamPlayers) in state.players.partition { it.teamId != homeId }.toList().zip(listOf(awayAbbr, homeAbbr))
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
