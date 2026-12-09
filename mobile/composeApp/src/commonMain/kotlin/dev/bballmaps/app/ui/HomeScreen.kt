package dev.bballmaps.app.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.data.TargetKind
import dev.bballmaps.app.data.pct
import dev.bballmaps.app.data.seasonLabel
import dev.bballmaps.app.graphql.SearchQuery
import dev.bballmaps.app.graphql.TeamsQuery
import dev.bballmaps.app.graphql.TopPlayersQuery
import dev.bballmaps.app.graphql.fragment.PlayerFields
import dev.bballmaps.app.graphql.fragment.TeamFields
import dev.bballmaps.app.graphql.type.Conference
import kotlinx.coroutines.delay

private fun TeamFields.toTarget() =
    ChartTarget(TargetKind.TEAM, id, displayName, "Team shot chart", logoUrl, color)

private fun PlayerFields.toTarget() = ChartTarget(
    TargetKind.PLAYER, id, fullName,
    listOfNotNull(team?.abbreviation, position, jersey?.let { "#$it" }).joinToString(" · "),
    headshotUrl, team?.color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    api: Api,
    teams: TeamsQuery.Data?,
    error: String?,
    onRetry: () -> Unit,
    onOpen: (ChartTarget) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(0) }
    var results by remember { mutableStateOf<SearchQuery.Search?>(null) }
    var searching by remember { mutableStateOf(false) }
    val season = teams?.currentSeason ?: 2027

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = null
            return@LaunchedEffect
        }
        delay(300) // debounce
        searching = true
        results = runCatching { api.search(q) }.getOrNull()
        searching = false
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("Bball Maps", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("${seasonLabel(season)} season", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search players or teams") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            trailingIcon = if (query.isNotEmpty()) {
                { TextButton(onClick = { query = "" }) { Text("Clear") } }
            } else null,
        )
        Spacer(Modifier.height(12.dp))

        when {
            error != null && teams == null -> ErrorState(error, onRetry)
            query.trim().length >= 2 -> SearchResults(results, searching, onOpen)
            else -> {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Teams", "Players").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = tab == i,
                            onClick = { tab = i },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (tab == 0) TeamsGrid(teams?.teams.orEmpty().map { it.teamFields }, onOpen)
                else PlayersList(api, season, onOpen)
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
private fun TeamsGrid(teams: List<TeamFields>, onOpen: (ChartTarget) -> Unit) {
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
                        .clickable { onOpen(t.toTarget()) }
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
private fun PlayersList(api: Api, season: Int, onOpen: (ChartTarget) -> Unit) {
    val state by produceState<Result<List<TopPlayersQuery.TopPlayer>>?>(null, season) {
        value = runCatching { api.topPlayers(season) }
    }
    val result = state
    when {
        result == null -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        result.isFailure -> Text(result.exceptionOrNull()?.message ?: "Couldn't load players", modifier = Modifier.padding(16.dp))
        else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text("Most shots this season", fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            }
            items(result.getOrThrow(), key = { it.player.playerFields.id }) { row ->
                PlayerRow(row.player.playerFields, trailing = "${row.attempts} FGA", trailing2 = pct(row.fgPct)) {
                    onOpen(row.player.playerFields.toTarget())
                }
            }
        }
    }
}

@Composable
private fun SearchResults(results: SearchQuery.Search?, searching: Boolean, onOpen: (ChartTarget) -> Unit) {
    if (results == null) {
        if (searching) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (results.teams.isEmpty() && results.players.isEmpty()) {
        Text("No players or teams match.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        if (results.teams.isNotEmpty()) {
            item { SectionLabel("Teams") }
            items(results.teams, key = { "t" + it.teamFields.id }) { t ->
                val f = t.teamFields
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(f.toTarget()) }.padding(vertical = 10.dp),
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
            items(results.players, key = { "p" + it.playerFields.id }) { p ->
                PlayerRow(p.playerFields) { onOpen(p.playerFields.toTarget()) }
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
private fun PlayerRow(p: PlayerFields, trailing: String? = null, trailing2: String? = null, onClick: () -> Unit) {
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
