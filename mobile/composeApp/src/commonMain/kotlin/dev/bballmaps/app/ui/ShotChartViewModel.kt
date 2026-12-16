package dev.bballmaps.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apollographql.apollo.api.Optional
import dev.bballmaps.app.data.Api
import dev.bballmaps.app.data.ChartTarget
import dev.bballmaps.app.data.TargetKind
import dev.bballmaps.app.graphql.ShotChartQuery
import dev.bballmaps.app.graphql.type.SeasonType
import dev.bballmaps.app.graphql.type.ShotFilterInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ChartView { DOTS, ZONES }

/** What the user picked with the chips. `period` 5 means any overtime. */
data class ChartFilter(
    val made: Boolean? = null,
    val period: Int? = null,
    val lastNGames: Int? = null,
)

data class ChartUiState(
    val filter: ChartFilter = ChartFilter(),
    val view: ChartView = ChartView.DOTS,
    val loading: Boolean = true,
    val error: String? = null,
    val chart: ShotChartQuery.ShotChart? = null,
    val selected: ShotChartQuery.Shot? = null,
)

class ShotChartViewModel(
    private val target: ChartTarget,
    private val season: Int,
    private val api: Api,
    initialFilter: ChartFilter = ChartFilter(),
    initialView: ChartView = ChartView.DOTS,
) : ViewModel() {
    private val _state = MutableStateFlow(ChartUiState(filter = initialFilter, view = initialView))
    val state: StateFlow<ChartUiState> = _state.asStateFlow()
    private var job: Job? = null

    init { load() }

    fun setFilter(filter: ChartFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter, selected = null) }
        load()
    }

    fun setView(view: ChartView) = _state.update { it.copy(view = view) }

    fun select(shot: ShotChartQuery.Shot?) = _state.update { it.copy(selected = shot) }

    fun retry() = load()

    private fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val chart = api.shotChart(input(_state.value.filter))
                _state.update { it.copy(loading = false, chart = chart) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: "Something went wrong") }
            }
        }
    }

    private fun input(f: ChartFilter) = ShotFilterInput(
        season = season,
        seasonType = Optional.present(SeasonType.REGULAR),
        playerId = Optional.presentIfNotNull(target.id.takeIf { target.kind == TargetKind.PLAYER }),
        teamId = Optional.presentIfNotNull(target.id.takeIf { target.kind == TargetKind.TEAM }),
        made = Optional.presentIfNotNull(f.made),
        periods = Optional.presentIfNotNull(f.period?.let { if (it >= 5) listOf(5, 6, 7, 8) else listOf(it) }),
        lastNGames = Optional.presentIfNotNull(f.lastNGames),
    )
}
