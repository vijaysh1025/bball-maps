package dev.bballmaps.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.zoneLabel
import dev.bballmaps.app.graphql.GameQuery
import dev.bballmaps.app.graphql.type.HomeAway

private val AwayColor = Cold
private val HomeColor = Orange

private sealed interface ListRow {
    val key: String
    data class Period(val period: Int) : ListRow { override val key = "period-$period" }
    data class PlayRow(val play: GameQuery.Play, val index: Int) : ListRow { override val key = play.id }
}

private fun periodLabel(p: Int) = if (p > 4) "OT${p - 4}" else "Q$p"

@Composable
fun GameScreen(api: Api, gameId: String, onBack: () -> Unit) {
    val vm = viewModel(key = "game-$gameId") { GameViewModel(gameId, api) }
    val state by vm.state.collectAsState()
    val game = state.game
    val homeId = game?.gameFields?.homeTeam?.teamFields?.id
    val awayAbbr = game?.gameFields?.awayTeam?.teamFields?.abbreviation ?: "AWAY"
    val homeAbbr = game?.gameFields?.homeTeam?.teamFields?.abbreviation ?: "HOME"
    fun teamColor(teamId: String?) = if (teamId == homeId) HomeColor else AwayColor

    val plays = state.visiblePlays
    val rows = remember(plays) {
        buildList {
            var period = -1
            plays.forEachIndexed { i, p ->
                if (p.period != period) { period = p.period; add(ListRow.Period(period)) }
                add(ListRow.PlayRow(p, i))
            }
        }
    }
    val shots = remember(plays, homeId) {
        plays.mapNotNull { p -> p.shot?.let { CourtShot(p.id, it.x.toFloat(), it.y.toFloat(), it.made, teamColor(p.teamId)) } }
    }
    // shotsBefore[i] = how many shots are in plays[0..i]
    val shotsThrough = remember(plays) {
        var n = 0
        IntArray(plays.size) { i -> if (plays[i].shot != null) n++; n }
    }

    val listState = rememberLazyListState()
    val currentRows by rememberUpdatedState(rows)
    // The court shows every shot up to the last play on screen, so scrolling down plays the game forward.
    val cursor by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            (last downTo 0).firstNotNullOfOrNull { (currentRows.getOrNull(it) as? ListRow.PlayRow)?.index } ?: -1
        }
    }
    val revealed = if (cursor < 0) 0 else shotsThrough.getOrElse(cursor) { shots.size }
    val cursorPlay = plays.getOrNull(cursor)

    LaunchedEffect(state.scrollRequest) {
        val id = state.scrollToId ?: return@LaunchedEffect
        val idx = rows.indexOfFirst { it.key == id }
        if (idx >= 0) {
            // land the play in the lower part of the list so it is the newest shot on the court
            listState.animateScrollToItem((idx - 4).coerceAtLeast(0))
        } else if (rows.isNotEmpty()) {
            listState.animateScrollToItem(rows.size - 1)
        }
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back", fontSize = 16.sp) }
            Spacer(Modifier.weight(1f))
            game?.let { Text(it.gameFields.date, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Scoreboard(awayAbbr, homeAbbr, game, cursorPlay)
        Spacer(Modifier.height(8.dp))

        Box(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp))) {
            GameCourt(
                shots = shots,
                revealed = revealed,
                highlightIds = state.highlightIds,
                selectedId = state.selectedId,
                onTap = { vm.select(it, scroll = true) },
            )
            if (state.loading || state.ask.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        when {
            state.error != null -> Column(Modifier.padding(16.dp)) {
                Text(state.error!!, color = MaterialTheme.colorScheme.error)
                Button(onClick = vm::retry) { Text("Retry") }
            }
            game != null -> {
                AskBar(state.ask, vm::ask, vm::clearAnswer)
                Filters(state, awayAbbr, homeAbbr, vm::setFilter)
                if (game.plays.isEmpty()) {
                    Text(
                        "No play-by-play stored for this game yet. Run `ingest reprocess` on the backend.",
                        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (plays.isEmpty()) {
                    Text("No plays match these filters.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
                    items(rows, key = { it.key }) { row ->
                        when (row) {
                            is ListRow.Period -> PeriodHeader(row.period)
                            is ListRow.PlayRow -> PlayItem(
                                play = row.play,
                                color = teamColor(row.play.teamId),
                                abbr = if (row.play.teamId == homeId) homeAbbr else awayAbbr,
                                highlighted = row.play.id in state.highlightIds,
                                selected = row.play.id == state.selectedId,
                                onClick = { vm.select(if (state.selectedId == row.play.id) null else row.play.id) },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Scoreboard(awayAbbr: String, homeAbbr: String, game: GameQuery.Game?, at: GameQuery.Play?) {
    val away = at?.awayScore ?: 0
    val home = at?.homeScore ?: 0
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamScore(awayAbbr, away, AwayColor)
        Text(" – ", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TeamScore(homeAbbr, home, HomeColor)
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(at?.let { "${periodLabel(it.period)} ${it.clock}" } ?: "Tip-off", fontWeight = FontWeight.SemiBold)
            game?.gameFields?.let { g ->
                Text("Final ${g.awayScore ?: "–"}–${g.homeScore ?: "–"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TeamScore(abbr: String, score: Int, color: Color) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    Spacer(Modifier.width(6.dp))
    Text("$abbr $score", fontSize = 24.sp, fontWeight = FontWeight.Bold)
}

private val suggestions = listOf(
    "How did the winners close it out?",
    "Show the biggest run",
    "Every made three",
    "Misses in the fourth quarter",
)

@Composable
private fun AskBar(ask: AskState, onAsk: (String) -> Unit, onClear: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun send(q: String = text) {
        if (q.isBlank() || ask.loading) return
        focus.clearFocus()
        onAsk(q)
        text = ""
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Ask the chart, e.g. \"Curry's threes in the 4th\"") },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { send() }),
            trailingIcon = {
                if (ask.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else TextButton(onClick = { send() }, enabled = text.isNotBlank()) { Text("Ask") }
            },
        )
        AnimatedVisibility(ask.answer == null && ask.error == null && !ask.loading) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                suggestions.forEach { s -> SuggestionChip(onClick = { send(s) }, label = { Text(s) }) }
            }
        }
        AnimatedVisibility(ask.answer != null || ask.error != null || ask.loading) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("“${ask.question}”", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            ask.loading -> "Reading the play-by-play…"
                            ask.error != null -> ask.error
                            else -> ask.answer ?: ""
                        },
                        fontSize = 14.sp,
                        color = if (ask.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                TextButton(onClick = onClear) { Text("Clear") }
            }
        }
    }
}

@Composable
private fun Filters(state: GameUiState, awayAbbr: String, homeAbbr: String, onChange: (PlayFilter) -> Unit) {
    val f = state.filter
    var playerMenu by remember { mutableStateOf(false) }
    val homeId = state.game?.gameFields?.homeTeam?.teamFields?.id
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(null to "Both", HomeAway.AWAY to awayAbbr, HomeAway.HOME to homeAbbr).forEach { (v, label) ->
            FilterChip(selected = f.team == v, onClick = { onChange(f.copy(team = v, playerId = null)) }, label = { Text(label) })
        }
        Box {
            val name = state.players.firstOrNull { it.id == f.playerId }?.name
            FilterChip(selected = name != null, onClick = { playerMenu = true }, label = { Text(name ?: "Player ▾") })
            DropdownMenu(expanded = playerMenu, onDismissRequest = { playerMenu = false }) {
                DropdownMenuItem(text = { Text("All players") }, onClick = { onChange(f.copy(playerId = null)); playerMenu = false })
                state.players.sortedWith(compareBy<GamePlayer>({ it.teamId == homeId }, { it.name })).forEach { p ->
                    DropdownMenuItem(
                        text = { Text("${if (p.teamId == homeId) homeAbbr else awayAbbr} · ${p.name}") },
                        onClick = { onChange(f.copy(playerId = p.id, team = null)); playerMenu = false },
                    )
                }
            }
        }
        FilterChip(selected = f.made == true, onClick = { onChange(f.copy(made = if (f.made == true) null else true)) }, label = { Text("Makes") })
        FilterChip(selected = f.made == false, onClick = { onChange(f.copy(made = if (f.made == false) null else false)) }, label = { Text("Misses") })
        FilterChip(selected = f.shotsOnly, onClick = { onChange(f.copy(shotsOnly = !f.shotsOnly)) }, label = { Text("Shots only") })
        // filters only the Ask bar sets: shown so they can be removed one by one
        if (f.periods.isNotEmpty()) {
            InputChip(selected = true, onClick = { onChange(f.copy(periods = emptyList())) },
                label = { Text(f.periods.joinToString(" ") { periodLabel(it) } + "  ✕") })
        }
        f.pointsAttempted?.let { pts ->
            InputChip(selected = true, onClick = { onChange(f.copy(pointsAttempted = null)) }, label = { Text("${pts}PT  ✕") })
        }
        if (f.zones.isNotEmpty()) {
            InputChip(selected = true, onClick = { onChange(f.copy(zones = emptyList())) },
                label = { Text(f.zones.joinToString(", ") { zoneLabel(it) } + "  ✕") })
        }
    }
}

@Composable
private fun PeriodHeader(period: Int) {
    Text(
        if (period > 4) "Overtime ${period - 4}" else "Quarter $period",
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 8.dp),
        fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PlayItem(
    play: GameQuery.Play,
    color: Color,
    abbr: String,
    highlighted: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            highlighted -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            else -> Color.Transparent
        },
    )
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(play.clock, Modifier.width(44.dp), fontSize = 12.sp, color = muted)
        Box(Modifier.size(width = 3.dp, height = 28.dp).clip(RoundedCornerShape(2.dp)).background(if (play.teamId == null) Color.Transparent else color))
        Spacer(Modifier.width(8.dp))
        ShotMark(play, color)
        Column(Modifier.weight(1f)) {
            Text(
                play.text,
                fontSize = 14.sp,
                fontWeight = if (play.scoringPlay) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            play.shot?.let { s ->
                Text(
                    listOfNotNull(abbr, zoneLabel(s.zone.rawValue), s.distanceFt?.let { "$it ft" }).joinToString(" · "),
                    fontSize = 11.sp, color = muted,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("${play.awayScore}–${play.homeScore}", fontSize = 12.sp, color = if (play.scoringPlay) MaterialTheme.colorScheme.onSurface else muted)
    }
}

/** Same marks as the court: a filled dot for a make, a ring for a miss. Free throws get a small one. */
@Composable
private fun ShotMark(play: GameQuery.Play, color: Color) {
    val size = if (play.pointsAttempted == 1) 7.dp else 10.dp
    Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterStart) {
        if (play.shootingPlay) {
            if (play.scoringPlay) Box(Modifier.size(size).clip(CircleShape).background(color))
            else Box(Modifier.size(size).border(2.dp, color, CircleShape))
        }
    }
}
