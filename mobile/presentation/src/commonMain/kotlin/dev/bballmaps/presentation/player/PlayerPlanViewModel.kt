package dev.bballmaps.presentation.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.usecase.OpenPlayerPlanUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerPlanUiState(val loading: Boolean = true, val error: String? = null, val plan: GamePlan? = null)

/** The submitted plan, from the player's side. Opening it tells the coach it was seen. */
class PlayerPlanViewModel(private val gameId: String, private val openPlan: OpenPlayerPlanUseCase) : ViewModel() {
    private val _state = MutableStateFlow(PlayerPlanUiState())
    val state: StateFlow<PlayerPlanUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = openPlan(gameId)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, plan = r.value) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message) }
            }
        }
    }
}
