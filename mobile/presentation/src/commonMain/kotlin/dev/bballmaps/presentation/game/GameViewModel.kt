package dev.bballmaps.presentation.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.Game
import dev.bballmaps.domain.model.GameAnswer
import dev.bballmaps.domain.model.Play
import dev.bballmaps.domain.model.PlayFilter
import dev.bballmaps.domain.usecase.DescribeGameScreenUseCase
import dev.bballmaps.domain.usecase.FilterPlaysUseCase
import dev.bballmaps.domain.usecase.GetGameUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The last Ask answer applied to this game. */
data class AskState(
    val question: String = "",
    val answer: String? = null,
)

data class GameUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val game: Game? = null,
    val filter: PlayFilter = PlayFilter(),
    /** The plays [filter] lets through, in game order. */
    val visiblePlays: List<Play> = emptyList(),
    /** Plays the last answer pointed at; their shots get a ring and the rest dim. */
    val highlightIds: Set<String> = emptySet(),
    val selectedId: String? = null,
    val ask: AskState = AskState(),
    /** Bumped when the list should scroll to [scrollToId]. */
    val scrollRequest: Int = 0,
    val scrollToId: String? = null,
)

class GameViewModel(
    private val gameId: String,
    private val getGame: GetGameUseCase,
    private val filterPlays: FilterPlaysUseCase,
    private val describeScreen: DescribeGameScreenUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    init { load() }

    fun retry() = load()

    fun setFilter(filter: PlayFilter) = _state.update { it.withFilter(filter) }

    fun select(playId: String?, scroll: Boolean = false) = _state.update {
        if (scroll && playId != null) it.copy(selectedId = playId, scrollToId = playId, scrollRequest = it.scrollRequest + 1)
        else it.copy(selectedId = playId)
    }

    fun clearAnswer() {
        _state.update { it.withFilter(PlayFilter()).copy(ask = AskState(), highlightIds = emptySet()) }
    }

    /** Applies an answer from the Ask sheet: filters, highlighted plays, and the play to scroll to. */
    fun applyAnswer(question: String, a: GameAnswer) {
        val highlights = a.highlightPlayIds.toSet()
        val plays = _state.value.game?.plays.orEmpty()
        val target = a.focusPlayId ?: plays.firstOrNull { it.id in highlights }?.id ?: a.highlightPlayIds.firstOrNull()
        _state.update {
            it.withFilter(a.filter).copy(
                ask = AskState(question = question, answer = a.answer.ifBlank { "Done." }),
                highlightIds = highlights,
                selectedId = a.focusPlayId,
                scrollToId = target,
                scrollRequest = it.scrollRequest + 1,
            )
        }
    }

    /** The screen in words, for the Ask sheet; null until the game has loaded. */
    fun describe(): String? {
        val s = _state.value
        val game = s.game ?: return null
        return describeScreen(game, s.filter, s.highlightIds, s.ask.question)
    }

    private fun GameUiState.withFilter(filter: PlayFilter) =
        copy(filter = filter, visiblePlays = game?.let { filterPlays(it, filter) }.orEmpty())

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = getGame(gameId)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, game = r.value).withFilter(it.filter) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message) }
            }
        }
    }
}
