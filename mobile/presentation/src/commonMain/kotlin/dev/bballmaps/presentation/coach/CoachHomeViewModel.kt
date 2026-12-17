package dev.bballmaps.presentation.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.getOrNull
import dev.bballmaps.domain.model.AccountLink
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.usecase.DecideLinkUseCase
import dev.bballmaps.domain.usecase.GetPendingLinksUseCase
import dev.bballmaps.domain.usecase.GetUpcomingGamesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CoachHomeUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val games: List<ScheduledGame> = emptyList(),
    /** Players (and, for an admin, coaches) asking to be linked. */
    val pending: List<AccountLink> = emptyList(),
) {
    val nextGame: ScheduledGame? get() = games.firstOrNull()
    val laterGames: List<ScheduledGame> get() = games.drop(1)
}

/** The coach's game picker, with link requests waiting on them. */
class CoachHomeViewModel(
    private val teamId: String,
    private val getUpcomingGames: GetUpcomingGamesUseCase,
    private val getPendingLinks: GetPendingLinksUseCase,
    private val decideLink: DecideLinkUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(CoachHomeUiState())
    val state: StateFlow<CoachHomeUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val pending = getPendingLinks().getOrNull().orEmpty()
            when (val r = getUpcomingGames(teamId)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, games = r.value, pending = pending) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message, pending = pending) }
            }
        }
    }

    fun decide(link: AccountLink, approve: Boolean) {
        viewModelScope.launch {
            when (val r = decideLink(link.id, approve)) {
                is AppResult.Success -> _state.update { s -> s.copy(pending = s.pending.filterNot { it.id == link.id }) }
                is AppResult.Failure -> _state.update { it.copy(error = r.error.message) }
            }
        }
    }
}
