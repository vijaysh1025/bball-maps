package dev.bballmaps.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.Access
import dev.bballmaps.domain.usecase.GetAccessUseCase
import dev.bballmaps.domain.usecase.RemoveMyLinkUseCase
import dev.bballmaps.domain.usecase.SignOutUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SessionUiState(
    /** Null while finding out who is signed in. */
    val access: Access? = null,
    val error: String? = null,
)

/** Who is signed in and what they may see. Every screen's access follows from this. */
class SessionViewModel(
    private val getAccess: GetAccessUseCase,
    private val signOutUseCase: SignOutUseCase,
    private val removeMyLink: RemoveMyLinkUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(SessionUiState())
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = when (val r = getAccess()) {
                is AppResult.Success -> SessionUiState(r.value)
                is AppResult.Failure -> SessionUiState(_state.value.access, r.error.message)
            }
        }
    }

    /** After signing in or asking for a link: the screens change to match at once. */
    fun set(access: Access) {
        _state.value = SessionUiState(access)
    }

    fun signOut() {
        viewModelScope.launch {
            signOutUseCase()
            _state.value = SessionUiState(Access.SignedOut)
        }
    }

    /** Drops a pending or rejected link so the user can pick again. */
    fun startOver() {
        viewModelScope.launch {
            removeMyLink()
            refresh()
        }
    }
}
