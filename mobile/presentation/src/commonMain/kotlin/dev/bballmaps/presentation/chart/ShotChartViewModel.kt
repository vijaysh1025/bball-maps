package dev.bballmaps.presentation.chart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.getOrNull
import dev.bballmaps.domain.model.ChartFilter
import dev.bballmaps.domain.model.ChartTarget
import dev.bballmaps.domain.model.ChartView
import dev.bballmaps.domain.model.GameSummary
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Shot
import dev.bballmaps.domain.model.ShotChart
import dev.bballmaps.domain.model.TargetKind
import dev.bballmaps.domain.usecase.GetRecentGamesUseCase
import dev.bballmaps.domain.usecase.GetRosterUseCase
import dev.bballmaps.domain.usecase.GetShotChartUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChartUiState(
    val filter: ChartFilter = ChartFilter(),
    val view: ChartView = ChartView.DOTS,
    val loading: Boolean = true,
    val error: String? = null,
    val chart: ShotChart? = null,
    val selected: Shot? = null,
    /** "Break down a game": empty until loaded, and when the target has none. */
    val recentGames: List<GameSummary> = emptyList(),
    /** The team's roster on a team chart, for the player filter. */
    val roster: List<Player> = emptyList(),
)

/** What [ShotChartViewModel] is opened with. */
data class ShotChartArgs(
    val target: ChartTarget,
    val season: Int,
    val filter: ChartFilter = ChartFilter(),
    val view: ChartView = ChartView.DOTS,
)

class ShotChartViewModel(
    private val args: ShotChartArgs,
    private val getShotChart: GetShotChartUseCase,
    private val getRecentGames: GetRecentGamesUseCase,
    private val getRoster: GetRosterUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(ChartUiState(filter = args.filter, view = args.view))
    val state: StateFlow<ChartUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            val games = getRecentGames(args.target, args.season).getOrNull().orEmpty()
            _state.update { it.copy(recentGames = games) }
        }
        if (args.target.kind == TargetKind.TEAM) viewModelScope.launch {
            val roster = getRoster(args.target.id).getOrNull().orEmpty()
            _state.update { it.copy(roster = roster) }
        }
    }

    fun setFilter(filter: ChartFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter, selected = null) }
        load()
    }

    fun setView(view: ChartView) = _state.update { it.copy(view = view) }

    fun select(shot: Shot?) = _state.update { it.copy(selected = shot) }

    fun retry() = load()

    private fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = getShotChart(args.target, args.season, _state.value.filter)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, chart = r.value) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message) }
            }
        }
    }
}
