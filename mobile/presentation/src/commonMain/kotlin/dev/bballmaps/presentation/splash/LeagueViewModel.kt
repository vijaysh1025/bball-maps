package dev.bballmaps.presentation.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.League
import dev.bballmaps.domain.usecase.GetLeagueUseCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

data class LeagueUiState(
    val loading: Boolean = true,
    val league: League? = null,
    val error: String? = null,
) {
    /** The season on show; the latest one we know of until the server says. */
    val season: Int get() = league?.currentSeason ?: DEFAULT_SEASON

    companion object {
        const val DEFAULT_SEASON = 2027
    }
}

/**
 * The season and its teams, shared by the splash and home screens. Never waits more than about
 * four seconds on the network: Home shows an error with Retry if the server is down.
 */
class LeagueViewModel(private val getLeague: GetLeagueUseCase) : ViewModel() {
    private val _state = MutableStateFlow(LeagueUiState())
    val state: StateFlow<LeagueUiState> = _state.asStateFlow()

    init { load() }

    fun retry() = load()

    private fun load() {
        _state.value = LeagueUiState(loading = true, league = _state.value.league)
        viewModelScope.launch {
            val started = TimeSource.Monotonic.markNow()
            val result = withTimeoutOrNull(TIMEOUT_MS) { getLeague() }
            // keep the splash up long enough to read
            val shown = started.elapsedNow().inWholeMilliseconds
            if (shown < MIN_SPLASH_MS) delay(MIN_SPLASH_MS - shown)
            _state.value = when (result) {
                is AppResult.Success -> LeagueUiState(loading = false, league = result.value)
                is AppResult.Failure -> LeagueUiState(loading = false, league = _state.value.league, error = result.error.message)
                null -> LeagueUiState(loading = false, league = _state.value.league, error = "Couldn't load teams")
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 4_000L
        const val MIN_SPLASH_MS = 900L
    }
}
