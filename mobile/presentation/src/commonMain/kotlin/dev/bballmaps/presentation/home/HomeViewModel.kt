package dev.bballmaps.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.getOrNull
import dev.bballmaps.domain.model.PlayerVolume
import dev.bballmaps.domain.model.SearchResults
import dev.bballmaps.domain.usecase.GetTopPlayersUseCase
import dev.bballmaps.domain.usecase.SearchUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The players tab: loading, the list, or why it failed. */
sealed interface TopPlayersState {
    data object Loading : TopPlayersState
    data class Loaded(val players: List<PlayerVolume>) : TopPlayersState
    data class Failed(val message: String) : TopPlayersState
}

data class HomeUiState(
    val query: String = "",
    val tab: Int = 0,
    val searching: Boolean = false,
    /** Null while there is no search, or it hasn't answered yet. */
    val results: SearchResults? = null,
    val topPlayers: TopPlayersState = TopPlayersState.Loading,
) {
    val showingSearch: Boolean get() = SearchUseCase.isSearchable(query)
}

class HomeViewModel(
    private val search: SearchUseCase,
    private val getTopPlayers: GetTopPlayersUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()
    private var searchJob: Job? = null
    private var playersSeason: Int? = null

    fun setTab(tab: Int) = _state.update { it.copy(tab = tab) }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        searchJob?.cancel()
        if (!SearchUseCase.isSearchable(query)) {
            _state.update { it.copy(results = null, searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // debounce
            _state.update { it.copy(searching = true) }
            val results = search(query)?.getOrNull()
            _state.update { it.copy(results = results, searching = false) }
        }
    }

    /** Loads the players tab for [season], once per season. */
    fun loadTopPlayers(season: Int) {
        if (playersSeason == season) return
        playersSeason = season
        _state.update { it.copy(topPlayers = TopPlayersState.Loading) }
        viewModelScope.launch {
            val next = when (val r = getTopPlayers(season)) {
                is AppResult.Success -> TopPlayersState.Loaded(r.value)
                is AppResult.Failure -> TopPlayersState.Failed(r.error.message)
            }
            _state.update { it.copy(topPlayers = next) }
        }
    }
}
