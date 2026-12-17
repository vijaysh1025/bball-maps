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
import dev.bballmaps.domain.usecase.SuggestAssignmentsUseCase
import dev.bballmaps.domain.usecase.SuggestedBoard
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
    /** One row per player of ours: recent starters first, then the bench. */
    val drafts: List<AssignmentDraft> = emptyList(),
    val plan: GamePlan? = null,
    val saving: Boolean = false,
    /** Edits not yet saved. */
    val dirty: Boolean = false,
    val notice: String? = null,
    /** Recent starters on each side, from the last 10 games; empty when unknown. */
    val ourStarters: Set<String> = emptySet(),
    val theirStarters: Set<String> = emptySet(),
    /** A suggested board to pre-fill from, when one could be built. */
    val suggestion: SuggestedBoard? = null,
    /** The board on screen is the untouched suggestion. */
    val prefilled: Boolean = false,
) {
    fun isStarter(id: String) = id in ourStarters || id in theirStarters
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
    private val suggest: SuggestAssignmentsUseCase,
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
            // A suggestion is a help, not a requirement: the board still loads without one.
            val board = (suggest(args.teamId, args.opponentId) as? AppResult.Success)?.value
            val rank = board?.drafts?.mapIndexed { i, d -> d.playerId to i }?.toMap().orEmpty()
            val oursList = (ours as AppResult.Success).value.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            val theirRank = board?.theirStarters.orEmpty()
            val theirsList = (theirs as AppResult.Success).value.sortedBy { if (it.id in theirRank) 0 else 1 }
            val saved = (plan as AppResult.Success).value?.assignments.orEmpty().associateBy { it.player.id }
            val prefill = saved.isEmpty() && board != null
            val drafts = oursList.map { p ->
                saved[p.id]?.let { a -> AssignmentDraft(p.id, a.position, a.primaryOpponent?.id, a.secondaryOpponent?.id) }
                    ?: (if (prefill) board!!.drafts.firstOrNull { it.playerId == p.id }?.forRoster(theirsList) else null)
                    ?: AssignmentDraft(p.id)
            }
            _state.update {
                it.copy(
                    loading = false, ours = oursList, theirs = theirsList,
                    drafts = drafts, plan = plan.value, dirty = prefill,
                    ourStarters = board?.ourStarters.orEmpty(), theirStarters = board?.theirStarters.orEmpty(),
                    suggestion = board, prefilled = prefill,
                    notice = if (prefill) PREFILL_NOTICE else null,
                )
            }
        }
    }

    /** Replaces the board with the suggestion from recent starts and positions. */
    fun applySuggestion() {
        val s = _state.value
        val board = s.suggestion ?: return
        val drafts = s.ours.map { p -> board.drafts.firstOrNull { it.playerId == p.id }?.forRoster(s.theirs) ?: AssignmentDraft(p.id) }
        _state.update { it.copy(drafts = drafts, dirty = true, prefilled = true, notice = PREFILL_NOTICE, error = null) }
    }

    /** Empties every row. */
    fun clearAll() = _state.update { s ->
        s.copy(drafts = s.ours.map { AssignmentDraft(it.id) }, dirty = true, prefilled = false, notice = null, error = null)
    }

    fun setPosition(playerId: String, position: Position?) = edit(playerId) { it.copy(position = position) }

    fun setPrimary(playerId: String, opponentId: String?) = edit(playerId) {
        // a primary that was the secondary moves up; the secondary clears
        it.copy(primaryOpponentId = opponentId, secondaryOpponentId = it.secondaryOpponentId.takeIf { s -> s != opponentId && opponentId != null })
    }

    fun setSecondary(playerId: String, opponentId: String?) = edit(playerId) { it.copy(secondaryOpponentId = opponentId) }

    fun clear(playerId: String) = edit(playerId) { AssignmentDraft(it.playerId) }

    private fun edit(playerId: String, change: (AssignmentDraft) -> AssignmentDraft) = _state.update { s ->
        s.copy(drafts = s.drafts.map { if (it.playerId == playerId) change(it) else it }, dirty = true, prefilled = false, notice = null, error = null)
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
                        it.copy(saving = false, plan = r.value, dirty = false, prefilled = false, notice = if (submit) "Plan sent to players" else "Draft saved")
                    }
                    then()
                }
                is AppResult.Failure -> _state.update { it.copy(saving = false, error = r.error.message) }
            }
        }
    }
}

private const val PREFILL_NOTICE = "Pre-filled from recent starts and listed positions. Review before you submit."

/** Drops suggested opponents who aren't on the opponent's current roster. */
private fun AssignmentDraft.forRoster(theirs: List<Player>): AssignmentDraft {
    val ids = theirs.map { it.id }.toSet()
    return copy(
        primaryOpponentId = primaryOpponentId?.takeIf { it in ids },
        secondaryOpponentId = secondaryOpponentId?.takeIf { it in ids },
    )
}
