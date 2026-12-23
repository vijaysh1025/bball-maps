package dev.bballmaps.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.core.getOrNull
import dev.bballmaps.domain.model.Coach
import dev.bballmaps.domain.model.Player
import dev.bballmaps.domain.model.Role
import dev.bballmaps.domain.model.Team
import dev.bballmaps.domain.usecase.GetCoachesUseCase
import dev.bballmaps.domain.usecase.GetRosterUseCase
import dev.bballmaps.domain.usecase.RequestLinkUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LinkUiState(
    val role: Role? = null,
    val team: Team? = null,
    val loadingPeople: Boolean = false,
    val roster: List<Player> = emptyList(),
    val coaches: List<Coach> = emptyList(),
    /** The player or listed coach picked; null with a typed [name] for unlisted staff. */
    val personId: String? = null,
    val name: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

/** Picking who you are: coach or player, your team, then yourself. */
class LinkAccountViewModel(
    private val getRoster: GetRosterUseCase,
    private val getCoaches: GetCoachesUseCase,
    private val requestLink: RequestLinkUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(LinkUiState())
    val state: StateFlow<LinkUiState> = _state.asStateFlow()

    fun setRole(role: Role?) = _state.update { LinkUiState(role = role) }

    fun setTeam(team: Team?) {
        _state.update { it.copy(team = team, personId = null, name = "", roster = emptyList(), coaches = emptyList(), error = null) }
        if (team == null) return
        viewModelScope.launch {
            _state.update { it.copy(loadingPeople = true) }
            val roster = getRoster(team.id).getOrNull().orEmpty()
            val coaches = getCoaches(team.id).getOrNull().orEmpty()
            _state.update { it.copy(loadingPeople = false, roster = roster, coaches = coaches) }
        }
    }

    fun pick(personId: String?) = _state.update { it.copy(personId = personId, error = null) }

    fun setName(v: String) = _state.update { it.copy(name = v, personId = null, error = null) }

    fun submit(onDone: () -> Unit) {
        val s = _state.value
        val role = s.role ?: return
        val team = s.team ?: return
        if (s.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            when (val r = requestLink(role, team.id, s.personId, s.name.takeIf { s.personId == null })) {
                is AppResult.Success -> {
                    _state.update { it.copy(busy = false) }
                    onDone()
                }
                is AppResult.Failure -> _state.update { it.copy(busy = false, error = r.error.message) }
            }
        }
    }
}
