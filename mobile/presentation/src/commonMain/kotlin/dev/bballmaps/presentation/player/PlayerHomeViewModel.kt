package dev.bballmaps.presentation.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.getOrNull
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.toChartTarget
import dev.bballmaps.domain.usecase.GetShotChartUseCase
import dev.bballmaps.domain.usecase.GetUpcomingGamesUseCase
import dev.bballmaps.domain.usecase.PeekPlayerPlanUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerHomeUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val games: List<ScheduledGame> = emptyList(),
    /** The coach's submitted plan for the next game, if there is one. */
    val plan: GamePlan? = null,
    /** The next opponent's last 10 games. */
    val opponentRecent: ShotChart? = null,
) {
    val nextGame: ScheduledGame? get() = games.firstOrNull()
}

data class PlayerHomeArgs(val teamId: String, val season: Int)

/** The player's next game: the opponent's recent form, and the plan once the coach submits it. */
class PlayerHomeViewModel(
    private val args: PlayerHomeArgs,
    private val getUpcomingGames: GetUpcomingGamesUseCase,
    private val peekPlan: PeekPlayerPlanUseCase,
    private val getShotChart: GetShotChartUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(PlayerHomeUiState())
    val state: StateFlow<PlayerHomeUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = getUpcomingGames(args.teamId)) {
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message) }
                is AppResult.Success -> {
                    val next = r.value.firstOrNull()
                    val plan = next?.let { peekPlan(it.id).getOrNull() }
                    val opponent = next?.opponentOf(args.teamId)
                    val recent = opponent?.let { getShotChart(it.toChartTarget(), args.season, ChartFilter(lastNGames = 10)).getOrNull() }
                    _state.update { it.copy(loading = false, games = r.value, plan = plan, opponentRecent = recent) }
                }
            }
        }
    }
}
