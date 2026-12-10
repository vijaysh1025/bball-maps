package dev.bballmaps.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.zoneLabel
import dev.bballmaps.app.graphql.GameQuery
import dev.bballmaps.app.graphql.type.HomeAway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which plays the list (and so the court) shows. Every field null or empty means "all". */
data class PlayFilter(
    val team: HomeAway? = null,
    val playerId: String? = null,
    val made: Boolean? = null,
    val shotsOnly: Boolean = false,
    val periods: List<Int> = emptyList(),
    val pointsAttempted: Int? = null,
    val zones: List<String> = emptyList(),
) {
    val isEmpty get() = this == PlayFilter()
}

/** A player who appears in the play-by-play, with the team they played for in this game. */
data class GamePlayer(val id: String, val name: String, val teamId: String)

data class AskState(
    val loading: Boolean = false,
    val question: String = "",
    val answer: String? = null,
    val error: String? = null,
)

data class GameUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val game: GameQuery.Game? = null,
    val filter: PlayFilter = PlayFilter(),
    /** Plays the last answer pointed at; their shots get a ring and the rest dim. */
    val highlightIds: Set<String> = emptySet(),
    val selectedId: String? = null,
    val ask: AskState = AskState(),
    /** Bumped when the list should scroll to [scrollToId]. */
    val scrollRequest: Int = 0,
    val scrollToId: String? = null,
) {
    val plays: List<GameQuery.Play> = game?.plays.orEmpty()

    val players: List<GamePlayer> = plays
        .mapNotNull { p -> if (p.athleteId != null && p.athleteName != null && p.teamId != null) GamePlayer(p.athleteId, p.athleteName, p.teamId) else null }
        .distinctBy { it.id }
        .sortedBy { it.name }

    val visiblePlays: List<GameQuery.Play> = plays.filter { matches(it) }

    private fun matches(p: GameQuery.Play): Boolean {
        val f = filter
        val g = game ?: return true
        if (f.team != null) {
            val teamId = if (f.team == HomeAway.HOME) g.gameFields.homeTeam?.teamFields?.id else g.gameFields.awayTeam?.teamFields?.id
            if (p.teamId != teamId) return false
        }
        if (f.playerId != null && p.athleteId != f.playerId) return false
        if (f.periods.isNotEmpty() && p.period !in f.periods && !(5 in f.periods && p.period > 4)) return false
        val shot = p.shot
        if (f.shotsOnly && !p.shootingPlay) return false
        if (f.made != null && (!p.shootingPlay || p.scoringPlay != f.made)) return false
        if (f.pointsAttempted != null && shot?.pointsAttempted != f.pointsAttempted) return false
        if (f.zones.isNotEmpty() && shot?.zone?.rawValue !in f.zones) return false
        return true
    }
}

class GameViewModel(private val gameId: String, private val api: Api) : ViewModel() {
    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()
    private var askJob: Job? = null

    init { load() }

    fun retry() = load()

    fun setFilter(filter: PlayFilter) = _state.update { it.copy(filter = filter) }

    fun select(playId: String?, scroll: Boolean = false) = _state.update {
        if (scroll && playId != null) it.copy(selectedId = playId, scrollToId = playId, scrollRequest = it.scrollRequest + 1)
        else it.copy(selectedId = playId)
    }

    fun clearAnswer() {
        askJob?.cancel()
        _state.update { it.copy(ask = AskState(), highlightIds = emptySet(), filter = PlayFilter()) }
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isEmpty()) return
        askJob?.cancel()
        askJob = viewModelScope.launch {
            _state.update { it.copy(ask = AskState(loading = true, question = q)) }
            try {
                val a = api.askGame(gameId, q, describe(_state.value))
                val filter = PlayFilter(
                    team = a.team,
                    playerId = a.playerId,
                    made = a.made,
                    periods = a.periods,
                    pointsAttempted = a.pointsAttempted,
                    zones = a.zones.map { it.rawValue },
                )
                val highlights = a.highlightPlayIds.toSet()
                val target = a.focusPlayId
                    ?: _state.value.plays.firstOrNull { it.id in highlights }?.id
                _state.update {
                    it.copy(
                        ask = AskState(question = q, answer = a.answer.ifBlank { "Done." }),
                        filter = filter,
                        highlightIds = highlights,
                        selectedId = a.focusPlayId,
                        scrollToId = target,
                        scrollRequest = it.scrollRequest + 1,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(ask = AskState(question = q, error = e.message ?: "Couldn't ask right now")) }
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val game = api.game(gameId)
                _state.update { it.copy(loading = false, game = game) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: "Something went wrong") }
            }
        }
    }

    /** The current screen in words, so Claude can handle follow-ups like "now only threes". */
    private fun describe(s: GameUiState): String? {
        val f = s.filter
        if (f.isEmpty && s.highlightIds.isEmpty()) return null
        val parts = buildList {
            f.team?.let { add("team ${it.rawValue}") }
            f.playerId?.let { id -> add("player ${s.players.firstOrNull { it.id == id }?.name ?: ""} ($id)") }
            f.made?.let { add(if (it) "makes only" else "misses only") }
            if (f.shotsOnly) add("shots only")
            if (f.periods.isNotEmpty()) add("periods ${f.periods.joinToString()}")
            f.pointsAttempted?.let { add("${it}-point attempts") }
            if (f.zones.isNotEmpty()) add("zones ${f.zones.joinToString { zoneLabel(it) }}")
            if (s.highlightIds.isNotEmpty()) add("${s.highlightIds.size} highlighted plays")
            s.ask.question.takeIf { it.isNotBlank() }?.let { add("after the question \"$it\"") }
        }
        return parts.joinToString("; ")
    }
}
