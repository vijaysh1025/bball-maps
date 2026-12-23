package dev.bballmaps.presentation.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.ScheduledGame
import dev.bballmaps.domain.usecase.GetCoachPlanUseCase
import dev.bballmaps.domain.usecase.GetScheduledGameUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GamePrepUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val game: ScheduledGame? = null,
    val plan: GamePlan? = null,
)

/** One game's prep: the game and where its plan stands. */
class GamePrepViewModel(
    private val gameId: String,
    private val getGame: GetScheduledGameUseCase,
    private val getPlan: GetCoachPlanUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(GamePrepUiState())
    val state: StateFlow<GamePrepUiState> = _state.asStateFlow()

    // loaded by the screen each time it shows, so it is fresh after editing the plan

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val game = getGame(gameId)
            val plan = getPlan(gameId)
            _state.update {
                it.copy(
                    loading = false,
                    game = (game as? AppResult.Success)?.value ?: it.game,
                    plan = (plan as? AppResult.Success)?.value ?: it.plan,
                    error = (game as? AppResult.Failure)?.error?.message ?: (plan as? AppResult.Failure)?.error?.message,
                )
            }
        }
    }
}
