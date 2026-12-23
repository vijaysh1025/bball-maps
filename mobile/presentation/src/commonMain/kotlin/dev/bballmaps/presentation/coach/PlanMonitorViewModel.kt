package dev.bballmaps.presentation.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.usecase.GetCoachPlanUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanMonitorUiState(val loading: Boolean = true, val error: String? = null, val plan: GamePlan? = null)

/** Who has opened the submitted plan. */
class PlanMonitorViewModel(private val gameId: String, private val getPlan: GetCoachPlanUseCase) : ViewModel() {
    private val _state = MutableStateFlow(PlanMonitorUiState())
    val state: StateFlow<PlanMonitorUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = getPlan(gameId)) {
                is AppResult.Success -> _state.update { it.copy(loading = false, plan = r.value) }
                is AppResult.Failure -> _state.update { it.copy(loading = false, error = r.error.message) }
            }
        }
    }
}
