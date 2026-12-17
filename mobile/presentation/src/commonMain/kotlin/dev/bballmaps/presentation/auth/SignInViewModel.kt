package dev.bballmaps.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bballmaps.core.AppResult
import dev.bballmaps.domain.model.Access
import dev.bballmaps.domain.usecase.RequestCodeUseCase
import dev.bballmaps.domain.usecase.VerifyCodeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignInUiState(
    val email: String = "",
    val code: String = "",
    /** True once a code was sent: the screen asks for it. */
    val codeSent: Boolean = false,
    /** The code itself while the server has no email yet (local testing). */
    val devCode: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
)

class SignInViewModel(
    private val requestCode: RequestCodeUseCase,
    private val verifyCode: VerifyCodeUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    fun setEmail(v: String) = _state.update { it.copy(email = v, error = null) }

    fun setCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), error = null) }

    fun sendCode() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            when (val r = requestCode(_state.value.email)) {
                is AppResult.Success -> _state.update { it.copy(busy = false, codeSent = true, devCode = r.value.devCode, code = "") }
                is AppResult.Failure -> _state.update { it.copy(busy = false, error = r.error.message) }
            }
        }
    }

    fun changeEmail() = _state.update { it.copy(codeSent = false, code = "", devCode = null, error = null) }

    fun verify(onSignedIn: (Access) -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            when (val r = verifyCode(_state.value.email, _state.value.code)) {
                is AppResult.Success -> {
                    _state.update { it.copy(busy = false) }
                    onSignedIn(r.value)
                }
                is AppResult.Failure -> _state.update { it.copy(busy = false, error = r.error.message) }
            }
        }
    }
}
