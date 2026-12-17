package dev.bballmaps.presentation.coach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.AssignmentDraft
import dev.bballmaps.domain.model.GamePlan
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Position
import dev.bballmaps.domain.usecase.GetCoachPlanUseCase
import dev.bballmaps.domain.usecase.GetRosterUseCase
import dev.bballmaps.domain.usecase.SaveAssignmentsUseCase
import dev.bballmaps.domain.usecase.SubmitPlanUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssignmentsUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val ours: List<Player> = emptyList(),
    val theirs: List<Player> = emptyList(),
    /** One row per player of ours, in roster order. */
    val drafts: List<AssignmentDraft> = emptyList(),
    val plan: GamePlan? = null,
    val saving: Boolean = false,
    /** Edits not yet saved. */
    val dirty: Boolean = false,
    val notice: String? = null,
) {
    val names: Map<String, String> get() = (ours + theirs).associate { it.id to it.fullName }
    fun opponent(id: String?): Player? = id?.let { i -> theirs.firstOrNull { it.id == i } }
}

data class AssignmentsArgs(val gameId: String, val teamId: String, val opponentId: String)

/** The coach's board: each of our players gets a position and the opponents they defend. */
class AssignmentsViewModel(
    private val args: AssignmentsArgs,
    private val getRoster: GetRosterUseCase,
    private val getPlan: GetCoachPlanUseCase,
    private val saveAssignments: SaveAssignmentsUseCase,
    private val submitPlan: SubmitPlanUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(AssignmentsUiState())
    val state: StateFlow<AssignmentsUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val ours = getRoster(args.teamId)
            val theirs = getRoster(args.opponentId)
            val plan = getPlan(args.gameId)
            val failure = listOf(ours, theirs, plan).filterIsInstance<AppResult.Failure>().firstOrNull()
            if (failure != null) {
                _state.update { it.copy(loading = false, error = failure.error.message) }
                return@launch
            }
            val oursList = (ours as AppResult.Success).value
            val saved = (plan as AppResult.Success).value?.assignments.orEmpty().associateBy { it.player.id }
            val drafts = oursList.map { p ->
                saved[p.id]?.let { a -> AssignmentDraft(p.id, a.position, a.primaryOpponent?.id, a.secondaryOpponent?.id) }
                    ?: AssignmentDraft(p.id)
            }
            _state.update {
                it.copy(
                    loading = false, ours = oursList, theirs = (theirs as AppResult.Success).value,
                    drafts = drafts, plan = plan.value, dirty = false,
                )
            }
        }
    }

    fun setPosition(playerId: String, position: Position?) = edit(playerId) { it.copy(position = position) }

    fun setPrimary(playerId: String, opponentId: String?) = edit(playerId) {
        // a primary that was the secondary moves up; the secondary clears
        it.copy(primaryOpponentId = opponentId, secondaryOpponentId = it.secondaryOpponentId.takeIf { s -> s != opponentId && opponentId != null })
    }

    fun setSecondary(playerId: String, opponentId: String?) = edit(playerId) { it.copy(secondaryOpponentId = opponentId) }

    fun clear(playerId: String) = edit(playerId) { AssignmentDraft(it.playerId) }

    private fun edit(playerId: String, change: (AssignmentDraft) -> AssignmentDraft) = _state.update { s ->
        s.copy(drafts = s.drafts.map { if (it.playerId == playerId) change(it) else it }, dirty = true, notice = null, error = null)
    }

    fun save() = run(submit = false) {}

    fun submit(onSubmitted: () -> Unit) = run(submit = true, onSubmitted)

    private fun run(submit: Boolean, then: () -> Unit) {
        val s = _state.value
        if (s.saving) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, notice = null) }
            val r = if (submit) submitPlan(args.gameId, s.drafts, s.names) else saveAssignments(args.gameId, s.drafts, s.names)
            when (r) {
                is AppResult.Success -> {
                    _state.update {
                        it.copy(saving = false, plan = r.value, dirty = false, notice = if (submit) "Plan sent to players" else "Draft saved")
                    }
                    then()
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.message) }
            }
        }
    }
}
