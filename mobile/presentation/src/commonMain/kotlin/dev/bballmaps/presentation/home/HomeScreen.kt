package dev.bballmaps.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.Conference
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.model.Team
import dev.bballmaps.domain.model.toChartTarget
import dev.bballmaps.presentation.common.pct
import dev.bballmaps.presentation.common.seasonLabel
import dev.bballmaps.presentation.splash.LeagueUiState
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    league: League?,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (ChartTarget) -> Unit,
    vm: HomeViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsState()
    val query = state.query
    val tab = state.tab
    val season = league?.currentSeason ?: LeagueUiState.DEFAULT_SEASON
    LaunchedEffect(season) { vm.loadTopPlayers(season) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("Bball Maps", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("${seasonLabel(season)} season", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query,
            onValueChange = vm::setQuery,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search players or teams") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            trailingIcon = if (query.isNotEmpty()) {
                { TextButton(onClick = { vm.setQuery("") }) { Text("Clear") } }
            } else null,
        )
        Spacer(Modifier.height(12.dp))

        when {
            error != null && league == null -> ErrorState(error, onRetry)
            state.showingSearch -> SearchResultsList(state.results, state.searching, onOpen)
            else -> {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Teams", "Players").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = tab == i,
                            onClick = { vm.setTab(i) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (tab == 0) TeamsGrid(league?.teams.orEmpty(), onOpen)
                else PlayersList(state.topPlayers, onOpen)
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Can't load data", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Text("Is the backend running on port 8080?", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun TeamsGrid(teams: List<Team>, onOpen: (ChartTarget) -> Unit) {
    val groups = listOf("East" to Conference.EAST, "West" to Conference.WEST)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(92.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((label, conf) in groups) {
            val inConf = teams.filter { it.conference == conf }.sortedBy { it.location }
            if (inConf.isEmpty()) continue
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(label, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
            }
            items(inConf, key = { it.id }) { t ->
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onOpen(t.toChartTarget()) }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(model = t.logoUrl, contentDescription = t.displayName, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(t.shortName, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PlayersList(state: TopPlayersState, onOpen: (ChartTarget) -> Unit) {
    when (state) {
        TopPlayersState.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        is TopPlayersState.Failed -> Text(state.message, modifier = Modifier.padding(16.dp))
        is TopPlayersState.Loaded -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text("Most shots this season", fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            }
            items(state.players, key = { it.player.id }) { row ->
                PlayerRow(row.player, trailing = "${row.attempts} FGA", trailing2 = pct(row.fgPct)) {
                    onOpen(row.player.toChartTarget())
                }
            }
        }
    }
}

@Composable
private fun SearchResultsList(results: SearchResults?, searching: Boolean, onOpen: (ChartTarget) -> Unit) {
    if (results == null) {
        if (searching) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (results.isEmpty) {
        Text("No players or teams match.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        if (results.teams.isNotEmpty()) {
            item { SectionLabel("Teams") }
            items(results.teams, key = { "t" + it.id }) { f ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(f.toChartTarget()) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(f.logoUrl, f.displayName, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(f.displayName, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (results.players.isNotEmpty()) {
            item { SectionLabel("Players") }
            items(results.players, key = { "p" + it.id }) { p ->
                PlayerRow(p) { onOpen(p.toChartTarget()) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) = Text(
    text, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
)

@Composable
private fun PlayerRow(p: Player, trailing: String? = null, trailing2: String? = null, onClick: () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = p.headshotUrl,
                contentDescription = p.fullName,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.fullName, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(p.team?.abbreviation, p.position).joinToString(" · "),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trailing != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(trailing, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    trailing2?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    }
}
